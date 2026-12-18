package com.glassroom.music

import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningAnalyticsRules
import com.glassroom.music.domain.model.ListeningInsightsAggregator
import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import com.glassroom.music.playback.PlaybackSessionTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class ListeningInsightsTest {

    private class FakeInsightsRepository : ListeningInsightsRepository {
        val events = mutableListOf<PlayEvent>()
        private var nextId = 1L

        override fun observeInsights(range: InsightsDateRange): Flow<com.glassroom.music.domain.model.ListeningInsightsSnapshot> {
            return flowOf(ListeningInsightsAggregator.aggregate(events, range))
        }

        override fun observeSmartPlaylists(): Flow<List<com.glassroom.music.domain.model.SmartPlaylistBundle>> {
            return flowOf(emptyList())
        }

        override suspend fun insertPlayEvent(event: PlayEvent): Long {
            val id = nextId++
            events.add(event.copy(id = id))
            return id
        }

        override suspend fun updatePlayEventProgress(
            eventId: Long,
            listenedDurationMs: Long,
            trackDurationMs: Long,
            completed: Boolean,
            finalized: Boolean
        ) {
            val idx = events.indexOfFirst { it.id == eventId }
            if (idx >= 0) {
                val cur = events[idx]
                events[idx] = cur.copy(
                    listenedDurationMs = listenedDurationMs,
                    trackDurationMs = if (trackDurationMs > 0L) trackDurationMs else cur.trackDurationMs,
                    completed = completed,
                    finalized = finalized
                )
            }
        }

        override suspend fun deletePlayEvent(eventId: Long) {
            events.removeAll { it.id == eventId }
        }

        override suspend fun recoverInterruptedSessions() {
            events.removeAll { !it.finalized && it.listenedDurationMs <= 0L }
            for (i in events.indices) {
                if (!events[i].finalized && events[i].listenedDurationMs > 0L) {
                    events[i] = events[i].copy(finalized = true)
                }
            }
        }
    }

    @Test
    fun qualificationRule_standardAndShortTracks() {
        // Standard 3-minute song requires 30s
        assertFalse(ListeningAnalyticsRules.isQualifiedPlay(29_999L, 180_000L))
        assertTrue(ListeningAnalyticsRules.isQualifiedPlay(30_000L, 180_000L))

        // Short 20-second song requires 50% = 10s
        assertFalse(ListeningAnalyticsRules.isQualifiedPlay(9_999L, 20_000L))
        assertTrue(ListeningAnalyticsRules.isQualifiedPlay(10_000L, 20_000L))

        // Zero duration listened never qualifies
        assertFalse(ListeningAnalyticsRules.isQualifiedPlay(0L, 180_000L))
    }

    @Test
    fun pauseAndResume_doesNotCreateDuplicateSessions_andExcludesPausedOrBufferingTime() = runBlocking {
        val repo = FakeInsightsRepository()
        var mono = 1_000L
        var wall = 1_700_000_000_000L
        val tracker = PlaybackSessionTracker(
            repository = repo,
            monotonicClockMs = { mono },
            wallClockMs = { wall },
            dispatcher = Dispatchers.Unconfined
        )

        val track = Track(id = "t1", title = "Starboy", artist = "The Weeknd", duration = 230)

        // Play for 20s
        tracker.onIsPlayingChangedSync(track, isPlaying = true, knownDurationMs = 230_000L)
        mono += 20_000L
        wall += 20_000L

        // Pause / buffer for 45s (must NOT be counted)
        tracker.onIsPlayingChangedSync(track, isPlaying = false, knownDurationMs = 230_000L)
        mono += 45_000L
        wall += 45_000L

        // Resume for 15s
        tracker.onIsPlayingChangedSync(track, isPlaying = true, knownDurationMs = 230_000L)
        mono += 15_000L
        wall += 15_000L

        // Finalize
        tracker.finalizeCurrentSessionSync(markCompleted = false)

        assertEquals(1, repo.events.size)
        assertEquals(35_000L, repo.events.first().listenedDurationMs)
        assertTrue(repo.events.first().isQualified)
        assertTrue(repo.events.first().finalized)
    }

    @Test
    fun repeatedPlaybackAndTrackTransitions_recordDistinctSessions() = runBlocking {
        val repo = FakeInsightsRepository()
        var mono = 5_000L
        var wall = 1_700_000_000_000L
        val tracker = PlaybackSessionTracker(
            repository = repo,
            monotonicClockMs = { mono },
            wallClockMs = { wall },
            dispatcher = Dispatchers.Unconfined
        )

        val trackA = Track(id = "a", title = "Cruel Summer", artist = "Taylor Swift", duration = 178)
        val trackB = Track(id = "b", title = "Espresso", artist = "Sabrina Carpenter", duration = 175)

        // Listen 1: Track A for 40s
        tracker.onIsPlayingChangedSync(trackA, true, 178_000L)
        mono += 40_000L
        wall += 40_000L
        tracker.finalizeCurrentSessionSync(markCompleted = false)

        // Listen 2: Transition to Track B for 50s
        tracker.onIsPlayingChangedSync(trackB, true, 175_000L)
        mono += 50_000L
        wall += 50_000L
        tracker.finalizeCurrentSessionSync(markCompleted = false)

        // Listen 3: Repeat Track A for 60s
        tracker.onIsPlayingChangedSync(trackA, true, 178_000L)
        mono += 60_000L
        wall += 60_000L
        tracker.finalizeCurrentSessionSync(markCompleted = false)

        assertEquals(3, repo.events.size)
        val snapshot = ListeningInsightsAggregator.aggregate(repo.events, InsightsDateRange.ALL_TIME, nowMs = wall)
        assertEquals(150_000L, snapshot.overview.totalListeningMs)
        assertEquals(3, snapshot.overview.totalQualifiedPlays)
        assertEquals(2, snapshot.overview.uniqueTracks)
        assertEquals(2, snapshot.overview.uniqueArtists)
        assertEquals("a", snapshot.topTracks.first().trackId)
        assertEquals(2, snapshot.topTracks.first().playCount)
        assertEquals(100_000L, snapshot.topTracks.first().totalListeningMs)
    }

    @Test
    fun processTerminationRecovery_preservesNonZeroAndCleansEmptyOrphans() = runBlocking {
        val repo = FakeInsightsRepository()
        repo.insertPlayEvent(
            PlayEvent(
                trackId = "t_alive",
                title = "Yellow",
                artist = "Coldplay",
                startedAt = 1_700_000_000_000L,
                listenedDurationMs = 42_000L,
                trackDurationMs = 269_000L,
                finalized = false
            )
        )
        repo.insertPlayEvent(
            PlayEvent(
                trackId = "t_orphan",
                title = "Skipped Instantly",
                artist = "Unknown",
                startedAt = 1_700_000_010_000L,
                listenedDurationMs = 0L,
                trackDurationMs = 200_000L,
                finalized = false
            )
        )

        repo.recoverInterruptedSessions()

        assertEquals(1, repo.events.size)
        assertEquals("t_alive", repo.events.first().trackId)
        assertTrue(repo.events.first().finalized)
        assertEquals(42_000L, repo.events.first().listenedDurationMs)
    }

    @Test
    fun emptyListeningHistory_returnsCleanZeroSnapshot() {
        val snapshot = ListeningInsightsAggregator.aggregate(
            allEvents = emptyList(),
            range = InsightsDateRange.LAST_7_DAYS
        )
        assertTrue(snapshot.isEmpty)
        assertEquals(0L, snapshot.overview.totalListeningMs)
        assertEquals(0, snapshot.overview.totalQualifiedPlays)
        assertTrue(snapshot.topTracks.isEmpty())
        assertTrue(snapshot.topArtists.isEmpty())
        assertEquals(7, snapshot.dailyActivity.size)
    }

    @Test
    fun weeklyAndMonthlyStatistics_filterByCalendarWindowsAccurately() {
        val now = 1_733_184_000_000L // Fixed deterministic timestamp
        val dayMs = TimeUnit.DAYS.toMillis(1)

        val events = listOf(
            // Today (inside 7d & 30d)
            PlayEvent(
                id = 1, trackId = "t1", title = "Song 1", artist = "Artist A",
                startedAt = now - TimeUnit.HOURS.toMillis(2),
                listenedDurationMs = 60_000L, trackDurationMs = 180_000L
            ),
            // 12 days ago (outside 7d, inside 30d)
            PlayEvent(
                id = 2, trackId = "t2", title = "Song 2", artist = "Artist B",
                startedAt = now - 12 * dayMs,
                listenedDurationMs = 90_000L, trackDurationMs = 180_000L
            ),
            // 45 days ago (outside 7d & 30d, inside ALL_TIME)
            PlayEvent(
                id = 3, trackId = "t3", title = "Song 3", artist = "Artist C",
                startedAt = now - 45 * dayMs,
                listenedDurationMs = 120_000L, trackDurationMs = 180_000L
            )
        )

        val weekSnap = ListeningInsightsAggregator.aggregate(events, InsightsDateRange.LAST_7_DAYS, nowMs = now)
        assertEquals(60_000L, weekSnap.overview.totalListeningMs)
        assertEquals(1, weekSnap.overview.totalQualifiedPlays)
        assertEquals(60_000L, weekSnap.weeklySummary.listeningMs)
        assertEquals(150_000L, weekSnap.monthlySummary.listeningMs)
        assertEquals(2, weekSnap.monthlySummary.playCount)

        val monthSnap = ListeningInsightsAggregator.aggregate(events, InsightsDateRange.LAST_30_DAYS, nowMs = now)
        assertEquals(150_000L, monthSnap.overview.totalListeningMs)
        assertEquals(2, monthSnap.overview.totalQualifiedPlays)

        val allSnap = ListeningInsightsAggregator.aggregate(events, InsightsDateRange.ALL_TIME, nowMs = now)
        assertEquals(270_000L, allSnap.overview.totalListeningMs)
        assertEquals(3, allSnap.overview.totalQualifiedPlays)
    }
}
