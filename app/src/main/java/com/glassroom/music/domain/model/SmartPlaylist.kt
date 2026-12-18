package com.glassroom.music.domain.model

import androidx.compose.runtime.Immutable
import java.util.concurrent.TimeUnit

enum class SmartPlaylistType(
    val id: String,
    val title: String,
    val subtitle: String
) {
    MOST_PLAYED("most_played", "Most Played", "Lagu yang paling sering kamu putar"),
    RECENTLY_ADDED("recently_added", "Recently Added", "Baru ditambahkan ke favorit & playlist"),
    NEVER_PLAYED("never_played", "Never Played", "Tersimpan, tapi belum pernah diputar"),
    FREQUENTLY_SKIPPED("frequently_skipped", "Frequently Skipped", "Lagu yang paling sering dilewati cepat"),
    HIDDEN_GEMS("hidden_gems", "Hidden Gems", "Lagu favorit yang jarang atau lama tak diputar");

    companion object {
        fun fromId(id: String): SmartPlaylistType? = entries.firstOrNull { it.id == id }
    }
}

@Immutable
data class SavedLibraryTrackEntry(
    val track: Track,
    val addedAt: Long
)

@Immutable
data class SmartPlaylistBundle(
    val type: SmartPlaylistType,
    val tracks: List<Track>
) {
    val coverArtwork: String
        get() = tracks.firstOrNull { it.thumbnail.isNotBlank() }?.thumbnail.orEmpty()
}

/**
 * Pure Kotlin generator for all 5 local-SQLite Smart Playlists.
 * Automatically updates from `play_events`, `favorite_tracks`, and `playlist_tracks`
 * without requiring any cloud backend or additional database tables.
 */
object SmartPlaylistGenerator {

    private const val QUICK_SKIP_MAX_MS = 20_000L
    private const val HIDDEN_GEM_STALE_DAYS = 14L

    fun generateAll(
        savedEntries: List<SavedLibraryTrackEntry>,
        playEvents: List<PlayEvent>,
        favoriteIds: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartPlaylistBundle> {
        val savedById = savedEntries.associateBy { it.track.id }

        fun enrichTrack(track: Track): Track = track.copy(isFavorite = track.id in favoriteIds)

        fun trackFromEvents(trackId: String, events: List<PlayEvent>): Track {
            savedById[trackId]?.track?.let { return enrichTrack(it) }
            val latest = events.maxBy { it.startedAt }
            return Track(
                id = trackId,
                title = latest.title,
                artist = latest.artist,
                thumbnail = events.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri.orEmpty(),
                duration = (events.maxOfOrNull { it.trackDurationMs }?.div(1000L) ?: 0L).toInt(),
                isFavorite = trackId in favoriteIds
            )
        }

        val eventsByTrack = playEvents.groupBy { it.trackId }
        val qualifiedEventsByTrack = playEvents.filter { it.isQualified }.groupBy { it.trackId }

        // 1. Most Played: top tracks ranked by qualified play count, tie-broken by listening duration
        val mostPlayed = qualifiedEventsByTrack.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<PlayEvent>>> { it.value.size }
                    .thenByDescending { entry ->
                        eventsByTrack[entry.key]?.sumOf { it.listenedDurationMs } ?: 0L
                    }
            )
            .take(25)
            .map { (trackId, events) -> trackFromEvents(trackId, events) }

        // 2. Recently Added: most recently added to favorites or local playlists
        val recentlyAdded = savedEntries
            .sortedByDescending { it.addedAt }
            .distinctBy { it.track.id }
            .take(25)
            .map { enrichTrack(it.track) }

        // 3. Never Played: saved in favorites/playlists, zero qualified plays
        val playedTrackIds = qualifiedEventsByTrack.keys
        val neverPlayed = savedEntries
            .filter { it.track.id !in playedTrackIds }
            .sortedByDescending { it.addedAt }
            .distinctBy { it.track.id }
            .take(25)
            .map { enrichTrack(it.track) }

        // 4. Frequently Skipped: tracks skipped early (< 20s and not completed) most often
        val frequentlySkipped = eventsByTrack.entries
            .mapNotNull { (trackId, events) ->
                val skipCount = events.count { ev ->
                    !ev.completed && ev.listenedDurationMs in 1L..QUICK_SKIP_MAX_MS && !ev.isQualified
                }
                if (skipCount >= 2) trackId to Pair(skipCount, events) else null
            }
            .sortedByDescending { it.second.first }
            .take(25)
            .map { (trackId, pair) -> trackFromEvents(trackId, pair.second) }

        // 5. Hidden Gems: saved/favorite tracks with low play count (1..2) OR not played in > 14 days
        val staleCutoffMs = nowMs - TimeUnit.DAYS.toMillis(HIDDEN_GEM_STALE_DAYS)
        val hiddenGems = savedEntries
            .distinctBy { it.track.id }
            .mapNotNull { entry ->
                val qEvents = qualifiedEventsByTrack[entry.track.id].orEmpty()
                if (qEvents.isEmpty()) return@mapNotNull null
                val lastPlayedAt = qEvents.maxOf { it.startedAt }
                val isRarelyPlayed = qEvents.size in 1..2
                val isStale = lastPlayedAt < staleCutoffMs
                if (isRarelyPlayed || isStale) {
                    Triple(entry.track, qEvents.size, lastPlayedAt)
                } else {
                    null
                }
            }
            .sortedWith(
                compareBy<Triple<Track, Int, Long>> { it.second }
                    .thenBy { it.third }
            )
            .take(25)
            .map { enrichTrack(it.first) }

        return listOf(
            SmartPlaylistBundle(SmartPlaylistType.MOST_PLAYED, mostPlayed),
            SmartPlaylistBundle(SmartPlaylistType.RECENTLY_ADDED, recentlyAdded),
            SmartPlaylistBundle(SmartPlaylistType.NEVER_PLAYED, neverPlayed),
            SmartPlaylistBundle(SmartPlaylistType.FREQUENTLY_SKIPPED, frequentlySkipped),
            SmartPlaylistBundle(SmartPlaylistType.HIDDEN_GEMS, hiddenGems)
        )
    }
}
