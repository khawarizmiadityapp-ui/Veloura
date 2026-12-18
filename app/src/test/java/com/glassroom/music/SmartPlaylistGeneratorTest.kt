package com.glassroom.music

import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.SavedLibraryTrackEntry
import com.glassroom.music.domain.model.SmartPlaylistGenerator
import com.glassroom.music.domain.model.SmartPlaylistType
import com.glassroom.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class SmartPlaylistGeneratorTest {

    private fun track(id: String, title: String = "Song $id", artist: String = "Artist $id") = Track(
        id = id,
        title = title,
        artist = artist,
        thumbnail = "https://img.example/$id.jpg",
        duration = 200
    )

    @Test
    fun generatesAllFiveSmartPlaylistsAccurately() {
        val now = 1_750_000_000_000L
        val dayMs = TimeUnit.DAYS.toMillis(1)

        val savedEntries = listOf(
            SavedLibraryTrackEntry(track("t_most"), addedAt = now - 30 * dayMs),
            SavedLibraryTrackEntry(track("t_recent"), addedAt = now - 1_000L),
            SavedLibraryTrackEntry(track("t_never"), addedAt = now - 2 * dayMs),
            SavedLibraryTrackEntry(track("t_gem_rare"), addedAt = now - 5 * dayMs),
            SavedLibraryTrackEntry(track("t_gem_stale"), addedAt = now - 40 * dayMs)
        )

        val events = listOf(
            // t_most: 4 qualified plays (most played, recent, NOT a hidden gem)
            PlayEvent(id = 1, trackId = "t_most", title = "Song t_most", artist = "Artist t_most", startedAt = now - dayMs, listenedDurationMs = 150_000L, trackDurationMs = 200_000L, completed = true),
            PlayEvent(id = 2, trackId = "t_most", title = "Song t_most", artist = "Artist t_most", startedAt = now - 2 * dayMs, listenedDurationMs = 150_000L, trackDurationMs = 200_000L, completed = true),
            PlayEvent(id = 3, trackId = "t_most", title = "Song t_most", artist = "Artist t_most", startedAt = now - 3 * dayMs, listenedDurationMs = 150_000L, trackDurationMs = 200_000L, completed = true),
            PlayEvent(id = 4, trackId = "t_most", title = "Song t_most", artist = "Artist t_most", startedAt = now - 4 * dayMs, listenedDurationMs = 150_000L, trackDurationMs = 200_000L, completed = true),

            // t_gem_rare: 1 qualified play (qualifies as Hidden Gem because rarely played)
            PlayEvent(id = 5, trackId = "t_gem_rare", title = "Song t_gem_rare", artist = "Artist t_gem_rare", startedAt = now - dayMs, listenedDurationMs = 120_000L, trackDurationMs = 200_000L, completed = false),

            // t_gem_stale: 3 qualified plays, all > 20 days ago (qualifies as Hidden Gem because stale > 14d)
            PlayEvent(id = 6, trackId = "t_gem_stale", title = "Song t_gem_stale", artist = "Artist t_gem_stale", startedAt = now - 25 * dayMs, listenedDurationMs = 120_000L, trackDurationMs = 200_000L, completed = true),
            PlayEvent(id = 7, trackId = "t_gem_stale", title = "Song t_gem_stale", artist = "Artist t_gem_stale", startedAt = now - 26 * dayMs, listenedDurationMs = 120_000L, trackDurationMs = 200_000L, completed = true),
            PlayEvent(id = 8, trackId = "t_gem_stale", title = "Song t_gem_stale", artist = "Artist t_gem_stale", startedAt = now - 27 * dayMs, listenedDurationMs = 120_000L, trackDurationMs = 200_000L, completed = true),

            // t_skip: 3 quick skips (< 20s, not completed, not qualified)
            PlayEvent(id = 9, trackId = "t_skip", title = "Skipped Song", artist = "Skip Artist", startedAt = now - 10_000L, listenedDurationMs = 8_000L, trackDurationMs = 200_000L, completed = false),
            PlayEvent(id = 10, trackId = "t_skip", title = "Skipped Song", artist = "Skip Artist", startedAt = now - 20_000L, listenedDurationMs = 5_000L, trackDurationMs = 200_000L, completed = false),
            PlayEvent(id = 11, trackId = "t_skip", title = "Skipped Song", artist = "Skip Artist", startedAt = now - 30_000L, listenedDurationMs = 12_000L, trackDurationMs = 200_000L, completed = false)
        )

        val bundles = SmartPlaylistGenerator.generateAll(
            savedEntries = savedEntries,
            playEvents = events,
            favoriteIds = setOf("t_most", "t_recent"),
            nowMs = now
        ).associateBy { it.type }

        // 1. Most Played
        val mostPlayedIds = bundles.getValue(SmartPlaylistType.MOST_PLAYED).tracks.map { it.id }
        assertEquals(listOf("t_most", "t_gem_stale", "t_gem_rare"), mostPlayedIds)
        assertTrue(bundles.getValue(SmartPlaylistType.MOST_PLAYED).tracks.first().isFavorite)

        // 2. Recently Added (ordered newest first)
        val recentIds = bundles.getValue(SmartPlaylistType.RECENTLY_ADDED).tracks.map { it.id }
        assertEquals("t_recent", recentIds.first())
        assertEquals(5, recentIds.size)

        // 3. Never Played (t_recent & t_never have 0 qualified plays)
        val neverPlayedIds = bundles.getValue(SmartPlaylistType.NEVER_PLAYED).tracks.map { it.id }
        assertEquals(listOf("t_recent", "t_never"), neverPlayedIds)

        // 4. Frequently Skipped
        val skippedIds = bundles.getValue(SmartPlaylistType.FREQUENTLY_SKIPPED).tracks.map { it.id }
        assertEquals(listOf("t_skip"), skippedIds)

        // 5. Hidden Gems (t_gem_rare + t_gem_stale; excludes t_most and never-played tracks)
        val hiddenGemIds = bundles.getValue(SmartPlaylistType.HIDDEN_GEMS).tracks.map { it.id }
        assertEquals(listOf("t_gem_rare", "t_gem_stale"), hiddenGemIds)
    }

    @Test
    fun emptyInputs_returnsFiveEmptySmartPlaylists() {
        val bundles = SmartPlaylistGenerator.generateAll(
            savedEntries = emptyList(),
            playEvents = emptyList(),
            favoriteIds = emptySet()
        )
        assertEquals(5, bundles.size)
        assertTrue(bundles.all { it.tracks.isEmpty() })
    }
}
