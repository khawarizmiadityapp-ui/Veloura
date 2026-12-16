package com.glassroom.music.playback

import com.glassroom.music.domain.model.Track
import java.util.Locale
import kotlin.random.Random

/**
 * Smart autoplay candidate filter & selector that prevents:
 * 1. Re-playing different YouTube uploads of the same song ("Lyrics", "Official Audio", "Live", etc.)
 * 2. Getting trapped in an infinite loop of the same artist.
 * 3. Picking 1-hour compilation mixes instead of normal songs.
 */
object AutoplayRecommendationSelector {

    private val NOISE_BRACKET_REGEX = Regex("""[\(\[\{].*?[\)\]\}]""")
    private val FEAT_REGEX = Regex("""\b(feat|ft|featuring)\.?\s+.*$""", RegexOption.IGNORE_CASE)
    private val SUFFIX_NOISE_REGEX = Regex(
        """\b(official\s*(music\s*)?video|official\s*audio|lyric\s*video|lyrics?|audio|live|remastered|hd|4k|hq|mv|visualizer|slowed|reverb|sped\s*up|acoustic|version|edit|mix)\b""",
        RegexOption.IGNORE_CASE
    )
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun normalizeTitle(rawTitle: String, artistHint: String = ""): String {
        var cleaned = rawTitle.lowercase(Locale.ROOT)
        // Strip leading "Artist - Title" prefix if YouTube title includes the artist name
        val primaryArtist = primaryArtistKey(artistHint)
        if (primaryArtist.isNotBlank()) {
            val dashParts = cleaned.split(" - ", " – ", " — ", limit = 2)
            if (dashParts.size == 2 && dashParts[0].contains(primaryArtist)) {
                cleaned = dashParts[1]
            }
        }
        cleaned = NOISE_BRACKET_REGEX.replace(cleaned, " ")
        cleaned = FEAT_REGEX.replace(cleaned, " ")
        cleaned = SUFFIX_NOISE_REGEX.replace(cleaned, " ")
        cleaned = NON_ALNUM_REGEX.replace(cleaned, " ")
        cleaned = MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
        return cleaned
    }

    fun primaryArtistKey(rawArtist: String): String {
        val base = rawArtist
            .substringBefore(",")
            .substringBefore("&")
            .substringBefore(" ft.")
            .substringBefore(" feat.")
            .substringBefore(" x ")
            .replace(Regex("""\s*-\s*topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bvevo\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bofficial\b""", RegexOption.IGNORE_CASE), "")
            .trim()
            .lowercase(Locale.ROOT)
        return MULTI_SPACE_REGEX.replace(NON_ALNUM_REGEX.replace(base, " "), " ").trim()
    }

    fun isSameSongTitle(titleA: String, artistA: String, titleB: String, artistB: String): Boolean {
        val normA = normalizeTitle(titleA, artistA)
        val normB = normalizeTitle(titleB, artistB)
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true
        // Catch cases like "the cure" vs "the cure lady gaga"
        if (normA.length >= 4 && normB.length >= 4) {
            if (normA.contains(normB) || normB.contains(normA)) return true
        }
        return false
    }

    /**
     * Builds discovery-oriented search queries that surface similar artists and related songs
     * rather than duplicate re-uploads of the exact same song title.
     */
    fun buildDiscoveryQueries(seedTrack: Track, turnCounter: Int): List<String> {
        val artist = seedTrack.artist
            .substringBefore(",")
            .substringBefore("ft.")
            .substringBefore("feat.")
            .replace(Regex("""\s*-\s*topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val cleanTitle = seedTrack.title
            .replace(NOISE_BRACKET_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        val queries = mutableListOf<String>()
        if (artist.isNotBlank() && cleanTitle.isNotBlank()) {
            val primaryPool = listOf(
                "songs like $cleanTitle $artist",
                "artists similar to $artist songs",
                "$artist radio playlist songs"
            )
            queries.add(primaryPool[turnCounter.mod(primaryPool.size)])
            queries.add(primaryPool[(turnCounter + 1).mod(primaryPool.size)])
        } else if (artist.isNotBlank()) {
            queries.add("artists similar to $artist songs")
            queries.add("$artist radio songs")
        } else if (cleanTitle.isNotBlank()) {
            queries.add("songs similar to $cleanTitle")
        }
        return queries.distinct()
    }

    /**
     * Selects the best next autoplay track from [candidates] while strictly avoiding
     * duplicate IDs, duplicate song titles (including lyric/live/audio re-uploads),
     * and repetitive same-artist streaks.
     */
    fun selectNextTrack(
        seedTrack: Track,
        recentQueue: List<Track>,
        candidates: List<Track>,
        random: Random = Random.Default
    ): Track? {
        val existingIds = recentQueue.map { it.id }.toSet() + seedTrack.id
        val seedArtistKey = primaryArtistKey(seedTrack.artist)
        val recentArtists = recentQueue.takeLast(3).map { primaryArtistKey(it.artist) }.filter { it.isNotBlank() }

        // Check if we've already played the same artist in the previous track before seedTrack
        val sameArtistStreak = recentQueue.takeLast(2).count {
            seedArtistKey.isNotBlank() && primaryArtistKey(it.artist) == seedArtistKey
        }

        // Filter out already-queued IDs, duplicate titles, and blank titles
        val uniqueCandidates = candidates
            .filter { cand ->
                cand.title.isNotBlank() &&
                    cand.id !in existingIds &&
                    !isSameSongTitle(cand.title, cand.artist, seedTrack.title, seedTrack.artist) &&
                    recentQueue.none { prev -> isSameSongTitle(cand.title, cand.artist, prev.title, prev.artist) }
            }
            .distinctBy { normalizeTitle(it.title, it.artist).ifBlank { it.id } }

        if (uniqueCandidates.isEmpty()) return null

        // Prefer normal song lengths (<= 10 min) over full-album / 1-hour mixes
        val normalDuration = uniqueCandidates.filter { it.duration == 0 || it.duration in 45..600 }
        val pool = if (normalDuration.isNotEmpty()) normalDuration else uniqueCandidates

        // Tier 1: Different artist from seed AND not in recent 3 artists (highest variety)
        val freshArtistPool = pool.filter { cand ->
            val key = primaryArtistKey(cand.artist)
            key.isNotBlank() && key != seedArtistKey && key !in recentArtists
        }
        if (freshArtistPool.isNotEmpty()) {
            val topSlice = freshArtistPool.take(5)
            return topSlice[random.nextInt(topSlice.size)]
        }

        // Tier 2: Different artist from seed (even if heard earlier in queue)
        val differentArtistPool = pool.filter { cand ->
            val key = primaryArtistKey(cand.artist)
            key.isNotBlank() && key != seedArtistKey
        }
        if (differentArtistPool.isNotEmpty()) {
            val topSlice = differentArtistPool.take(4)
            return topSlice[random.nextInt(topSlice.size)]
        }

        // Tier 3: Same artist (different song) — only if we aren't stuck in a streak, or as absolute last resort
        val sameArtistOtherSong = pool.filter { cand ->
            primaryArtistKey(cand.artist) == seedArtistKey
        }
        if (sameArtistStreak < 2 && sameArtistOtherSong.isNotEmpty()) {
            val topSlice = sameArtistOtherSong.take(3)
            return topSlice[random.nextInt(topSlice.size)]
        }

        val fallbackSlice = pool.take(3)
        return fallbackSlice[random.nextInt(fallbackSlice.size)]
    }
}
