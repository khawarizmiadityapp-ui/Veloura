package com.glassroom.music.playback

import android.os.SystemClock
import com.glassroom.music.domain.model.ListeningAnalyticsRules
import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Accurate local playback session tracker for Veloura Listening Insights.
 *
 * Guarantees:
 * 1. Only opens a session when the active track actually begins playing (never on preload/queue).
 * 2. Pause & resume continue the same session without creating duplicate rows.
 * 3. Buffering time is excluded because timing only runs while `isPlaying == true`.
 * 4. Track transitions, repeat-one loops, and manual skips finalize the previous session cleanly.
 * 5. Periodic checkpoints + pause/background/stop flushes protect against process termination.
 * 6. Interrupted sessions from a previous killed process are recovered on startup.
 */
class PlaybackSessionTracker(
    private val repository: ListeningInsightsRepository,
    private val monotonicClockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private data class ActiveSession(
        var rowId: Long = -1L,
        val trackId: String,
        val title: String,
        val artist: String,
        val artworkUri: String,
        val startedAtWallMs: Long,
        var trackDurationMs: Long,
        var accumulatedMs: Long = 0L,
        var segmentStartMonotonicMs: Long? = null,
        var lastPersistedMs: Long = 0L
    )

    private var activeSession: ActiveSession? = null

    init {
        scope.launch {
            try {
                repository.recoverInterruptedSessions()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Called when ExoPlayer's `isPlaying` changes for the current track.
     * Note: ExoPlayer automatically sets `isPlaying = false` during `STATE_BUFFERING`,
     * so buffering duration is naturally excluded from accumulated listening time.
     */
    fun onIsPlayingChanged(track: Track?, isPlaying: Boolean, knownDurationMs: Long) {
        val nowMono = monotonicClockMs()
        val nowWall = wallClockMs()
        scope.launch {
            mutex.withLock {
                handlePlayingStateLocked(track, isPlaying, knownDurationMs, nowMono, nowWall)
            }
        }
    }

    /**
     * Called when ExoPlayer reports a refined duration (e.g. upon STATE_READY).
     */
    fun onTrackDurationUpdated(trackId: String?, durationMs: Long) {
        if (trackId.isNullOrBlank() || durationMs <= 0L) return
        scope.launch {
            mutex.withLock {
                val session = activeSession ?: return@withLock
                if (session.trackId == trackId && durationMs > session.trackDurationMs) {
                    session.trackDurationMs = durationMs
                }
            }
        }
    }

    /**
     * Periodic checkpoint invoked while playback is active (e.g. every 10s) or when app enters background.
     */
    fun checkpointActiveSession(force: Boolean = false) {
        val nowMono = monotonicClockMs()
        scope.launch {
            mutex.withLock {
                val session = activeSession ?: return@withLock
                val currentTotal = snapshotAccumulatedMs(session, nowMono)
                if (!force && (currentTotal - session.lastPersistedMs) < CHECKPOINT_INTERVAL_MS) {
                    return@withLock
                }
                if (currentTotal <= 0L) return@withLock
                ensurePersistedRowLocked(session)
                val completed = ListeningAnalyticsRules.isCompletedPlay(currentTotal, session.trackDurationMs)
                repository.updatePlayEventProgress(
                    eventId = session.rowId,
                    listenedDurationMs = currentTotal,
                    trackDurationMs = session.trackDurationMs,
                    completed = completed,
                    finalized = false
                )
                session.lastPersistedMs = currentTotal
            }
        }
    }

    /**
     * Called on track switch, repeat-one restart, natural track end, or stopAndClear().
     * Finalizes the current session so the next track (or a repeat of the same track)
     * will start a fresh session once it actually plays.
     */
    fun finalizeCurrentSession(markCompleted: Boolean = false) {
        val nowMono = monotonicClockMs()
        scope.launch {
            mutex.withLock {
                finalizeActiveSessionLocked(nowMono, markCompleted)
            }
        }
    }

    /**
     * Suspending variant for deterministic unit testing and clean shutdown.
     */
    suspend fun onIsPlayingChangedSync(track: Track?, isPlaying: Boolean, knownDurationMs: Long) {
        val nowMono = monotonicClockMs()
        val nowWall = wallClockMs()
        mutex.withLock {
            handlePlayingStateLocked(track, isPlaying, knownDurationMs, nowMono, nowWall)
        }
    }

    suspend fun finalizeCurrentSessionSync(markCompleted: Boolean = false) {
        val nowMono = monotonicClockMs()
        mutex.withLock {
            finalizeActiveSessionLocked(nowMono, markCompleted)
        }
    }

    private suspend fun handlePlayingStateLocked(
        track: Track?,
        isPlaying: Boolean,
        knownDurationMs: Long,
        nowMono: Long,
        nowWall: Long
    ) {
        if (track == null) {
            finalizeActiveSessionLocked(nowMono, markCompleted = false)
            return
        }

        val resolvedDuration = when {
            knownDurationMs > 0L -> knownDurationMs
            track.duration > 0 -> track.duration * 1000L
            else -> 0L
        }

        val current = activeSession
        if (isPlaying) {
            if (current != null && current.trackId != track.id) {
                finalizeActiveSessionLocked(nowMono, markCompleted = false)
            }

            val session = activeSession ?: ActiveSession(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                artworkUri = track.thumbnail,
                startedAtWallMs = nowWall,
                trackDurationMs = resolvedDuration
            ).also { activeSession = it }

            if (resolvedDuration > session.trackDurationMs) {
                session.trackDurationMs = resolvedDuration
            }
            if (session.segmentStartMonotonicMs == null) {
                session.segmentStartMonotonicMs = nowMono
            }
            // Persist initial open session row once playback actually begins
            ensurePersistedRowLocked(session)
        } else {
            // Pause, buffering, or focus loss: accumulate segment & flush WITHOUT finalizing
            if (current != null && current.trackId == track.id) {
                pauseSegmentLocked(current, nowMono)
                if (resolvedDuration > current.trackDurationMs) {
                    current.trackDurationMs = resolvedDuration
                }
                if (current.accumulatedMs > 0L) {
                    ensurePersistedRowLocked(current)
                    val completed = ListeningAnalyticsRules.isCompletedPlay(
                        current.accumulatedMs,
                        current.trackDurationMs
                    )
                    repository.updatePlayEventProgress(
                        eventId = current.rowId,
                        listenedDurationMs = current.accumulatedMs,
                        trackDurationMs = current.trackDurationMs,
                        completed = completed,
                        finalized = false
                    )
                    current.lastPersistedMs = current.accumulatedMs
                }
            }
        }
    }

    private suspend fun finalizeActiveSessionLocked(nowMono: Long, markCompleted: Boolean) {
        val session = activeSession ?: return
        activeSession = null
        pauseSegmentLocked(session, nowMono)

        if (session.accumulatedMs <= 0L) {
            if (session.rowId > 0L) {
                repository.deletePlayEvent(session.rowId)
            }
            return
        }

        ensurePersistedRowLocked(session)
        val completed = markCompleted || ListeningAnalyticsRules.isCompletedPlay(
            session.accumulatedMs,
            session.trackDurationMs
        )
        repository.updatePlayEventProgress(
            eventId = session.rowId,
            listenedDurationMs = session.accumulatedMs,
            trackDurationMs = session.trackDurationMs,
            completed = completed,
            finalized = true
        )
    }

    private fun pauseSegmentLocked(session: ActiveSession, nowMono: Long) {
        val start = session.segmentStartMonotonicMs ?: return
        val delta = (nowMono - start).coerceAtLeast(0L)
        session.accumulatedMs += delta
        session.segmentStartMonotonicMs = null
    }

    private fun snapshotAccumulatedMs(session: ActiveSession, nowMono: Long): Long {
        val liveDelta = session.segmentStartMonotonicMs?.let { (nowMono - it).coerceAtLeast(0L) } ?: 0L
        return session.accumulatedMs + liveDelta
    }

    private suspend fun ensurePersistedRowLocked(session: ActiveSession) {
        if (session.rowId > 0L) return
        val id = repository.insertPlayEvent(
            PlayEvent(
                trackId = session.trackId,
                title = session.title,
                artist = session.artist,
                artworkUri = session.artworkUri,
                startedAt = session.startedAtWallMs,
                listenedDurationMs = session.accumulatedMs,
                trackDurationMs = session.trackDurationMs,
                completed = false,
                finalized = false,
                createdAt = session.startedAtWallMs
            )
        )
        session.rowId = id
    }

    companion object {
        private const val CHECKPOINT_INTERVAL_MS = 10_000L
    }
}
