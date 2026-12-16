package com.glassroom.music

import com.glassroom.music.domain.model.Track
import com.glassroom.music.playback.AutoplayRecommendationSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AutoplayRecommendationSelectorTest {

    @Test
    fun blocksDuplicateTitleUploads_likeLyricsAudioLive() {
        val seed = Track(id = "yt_1", title = "The Cure", artist = "Lady Gaga", duration = 211)
        val candidates = listOf(
            Track(id = "yt_2", title = "The Cure (Lyrics)", artist = "Lady Gaga", duration = 212),
            Track(id = "yt_3", title = "Lady Gaga - The Cure (Official Audio)", artist = "Lady GagaVEVO", duration = 211),
            Track(id = "yt_4", title = "The Cure (Live)", artist = "Lady Gaga", duration = 225),
            Track(id = "yt_5", title = "Levitating", artist = "Dua Lipa", duration = 203)
        )

        val picked = AutoplayRecommendationSelector.selectNextTrack(
            seedTrack = seed,
            recentQueue = listOf(seed),
            candidates = candidates,
            random = Random(42)
        )

        assertNotNull(picked)
        assertEquals("yt_5", picked!!.id)
    }

    @Test
    fun prefersDifferentSimilarArtistOverSameArtistLoop() {
        val seed = Track(id = "c1", title = "Boys Don't Cry", artist = "The Cure", duration = 160)
        val candidates = listOf(
            Track(id = "c2", title = "Friday I'm In Love", artist = "The Cure", duration = 215),
            Track(id = "c3", title = "Just Like Heaven", artist = "The Cure", duration = 212),
            Track(id = "s1", title = "There Is a Light That Never Goes Out", artist = "The Smiths", duration = 244),
            Track(id = "d1", title = "Enjoy the Silence", artist = "Depeche Mode", duration = 256)
        )

        val picked = AutoplayRecommendationSelector.selectNextTrack(
            seedTrack = seed,
            recentQueue = listOf(seed),
            candidates = candidates,
            random = Random(7)
        )

        assertNotNull(picked)
        assertNotEquals("the cure", AutoplayRecommendationSelector.primaryArtistKey(picked!!.artist))
    }

    @Test
    fun normalizesTitlesWithNoiseAndBrackets() {
        assertTrue(
            AutoplayRecommendationSelector.isSameSongTitle(
                "The Cure", "Lady Gaga",
                "Lady Gaga - The Cure (Official Lyric Video) [HD]", "Lady Gaga"
            )
        )
        assertFalse(
            AutoplayRecommendationSelector.isSameSongTitle(
                "The Cure", "Lady Gaga",
                "Bad Romance", "Lady Gaga"
            )
        )
    }

    @Test
    fun filtersOutLongOneHourMixesWhenNormalSongsExist() {
        val seed = Track(id = "t1", title = "Yellow", artist = "Coldplay", duration = 269)
        val candidates = listOf(
            Track(id = "mix1", title = "1 Hour Best Indie Mix", artist = "Indie Mixes", duration = 3600),
            Track(id = "s1", title = "Chasing Cars", artist = "Snow Patrol", duration = 267)
        )

        val picked = AutoplayRecommendationSelector.selectNextTrack(
            seedTrack = seed,
            recentQueue = listOf(seed),
            candidates = candidates,
            random = Random(1)
        )

        assertNotNull(picked)
        assertEquals("s1", picked!!.id)
    }
}
