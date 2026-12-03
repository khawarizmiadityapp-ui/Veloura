package com.glassroom.music.domain.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Centralized, configurable qualification thresholds for Veloura Listening Insights.
 * A play qualifies for analytics ranking when listening reaches 30s, or 50% of track
 * duration for shorter tracks.
 */
object ListeningAnalyticsRules {
    const val MIN_QUALIFIED_LISTEN_MS: Long = 30_000L
    const val SHORT_TRACK_THRESHOLD_RATIO: Double = 0.50
    const val COMPLETION_THRESHOLD_RATIO: Double = 0.85
    const val MIN_SHORT_TRACK_FLOOR_MS: Long = 1_000L

    fun requiredListeningMs(trackDurationMs: Long): Long {
        if (trackDurationMs <= 0L) return MIN_QUALIFIED_LISTEN_MS
        val proportional = (trackDurationMs * SHORT_TRACK_THRESHOLD_RATIO).toLong()
            .coerceAtLeast(MIN_SHORT_TRACK_FLOOR_MS)
        return minOf(MIN_QUALIFIED_LISTEN_MS, proportional)
    }

    fun isQualifiedPlay(listenedDurationMs: Long, trackDurationMs: Long): Boolean {
        if (listenedDurationMs <= 0L) return false
        return listenedDurationMs >= requiredListeningMs(trackDurationMs)
    }

    fun isCompletedPlay(listenedDurationMs: Long, trackDurationMs: Long): Boolean {
        if (trackDurationMs <= 0L) return false
        return listenedDurationMs >= (trackDurationMs * COMPLETION_THRESHOLD_RATIO).toLong()
    }
}

enum class InsightsDateRange(val label: String, val days: Int?) {
    LAST_7_DAYS("7 Hari", 7),
    LAST_30_DAYS("30 Hari", 30),
    ALL_TIME("Semua", null)
}

@Immutable
data class PlayEvent(
    val id: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String = "",
    val startedAt: Long,
    val listenedDurationMs: Long,
    val trackDurationMs: Long,
    val completed: Boolean = false,
    val finalized: Boolean = true,
    val createdAt: Long = startedAt
) {
    val isQualified: Boolean
        get() = ListeningAnalyticsRules.isQualifiedPlay(listenedDurationMs, trackDurationMs)
}

@Immutable
data class ListeningOverview(
    val totalListeningMs: Long = 0L,
    val totalQualifiedPlays: Int = 0,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0
)

@Immutable
data class TopTrackStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String,
    val playCount: Int,
    val totalListeningMs: Long,
    val trackDurationMs: Long
)

@Immutable
data class TopArtistStat(
    val artist: String,
    val artworkUri: String,
    val playCount: Int,
    val totalListeningMs: Long
)

@Immutable
data class DailyActivityPoint(
    val dateKey: String,
    val label: String,
    val listeningMs: Long,
    val playCount: Int
)

@Immutable
data class PeriodSummary(
    val listeningMs: Long = 0L,
    val playCount: Int = 0
)

@Immutable
data class RecentPlayEntry(
    val eventId: Long,
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String,
    val startedAt: Long,
    val listenedDurationMs: Long,
    val trackDurationMs: Long,
    val completed: Boolean
)

@Immutable
data class ListeningInsightsSnapshot(
    val range: InsightsDateRange = InsightsDateRange.LAST_7_DAYS,
    val overview: ListeningOverview = ListeningOverview(),
    val topTracks: List<TopTrackStat> = emptyList(),
    val topArtists: List<TopArtistStat> = emptyList(),
    val dailyActivity: List<DailyActivityPoint> = emptyList(),
    val weeklySummary: PeriodSummary = PeriodSummary(),
    val monthlySummary: PeriodSummary = PeriodSummary(),
    val recentlyPlayed: List<RecentPlayEntry> = emptyList()
) {
    val isEmpty: Boolean
        get() = overview.totalListeningMs <= 0L && recentlyPlayed.isEmpty()
}

/**
 * Pure Kotlin analytics aggregator for Listening Insights.
 * Stateless and deterministic (accepts explicit nowMs) so it can run off the main thread
 * and be unit-tested thoroughly.
 */
object ListeningInsightsAggregator {

    fun aggregate(
        allEvents: List<PlayEvent>,
        range: InsightsDateRange,
        nowMs: Long = System.currentTimeMillis()
    ): ListeningInsightsSnapshot {
        val validEvents = allEvents.filter { it.listenedDurationMs > 0L }

        // Weekly (last 7 calendar days including today) and Monthly (last 30 calendar days including today)
        val weekStartMs = startOfDayDaysAgo(nowMs, 6)
        val monthStartMs = startOfDayDaysAgo(nowMs, 29)

        val weeklyEvents = validEvents.filter { it.startedAt >= weekStartMs }
        val monthlyEvents = validEvents.filter { it.startedAt >= monthStartMs }

        val weeklySummary = PeriodSummary(
            listeningMs = weeklyEvents.sumOf { it.listenedDurationMs },
            playCount = weeklyEvents.count { it.isQualified }
        )
        val monthlySummary = PeriodSummary(
            listeningMs = monthlyEvents.sumOf { it.listenedDurationMs },
            playCount = monthlyEvents.count { it.isQualified }
        )

        // Filter events for the active selected range
        val rangeStartMs = range.days?.let { startOfDayDaysAgo(nowMs, it - 1) }
        val rangeEvents = if (rangeStartMs != null) {
            validEvents.filter { it.startedAt >= rangeStartMs }
        } else {
            validEvents
        }

        val qualifiedEvents = rangeEvents.filter { it.isQualified }

        val overview = ListeningOverview(
            totalListeningMs = rangeEvents.sumOf { it.listenedDurationMs },
            totalQualifiedPlays = qualifiedEvents.size,
            uniqueTracks = qualifiedEvents.map { it.trackId }.distinct().size,
            uniqueArtists = qualifiedEvents
                .map { normalizeArtistName(it.artist) }
                .filter { it.isNotBlank() }
                .distinct()
                .size
        )

        // Top 10 Tracks (ranked by qualified play count, tie-broken by accumulated listening duration)
        val topTracks = qualifiedEvents
            .groupBy { it.trackId }
            .map { (trackId, events) ->
                val latest = events.maxBy { it.startedAt }
                TopTrackStat(
                    trackId = trackId,
                    title = latest.title,
                    artist = latest.artist,
                    artworkUri = events.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri.orEmpty(),
                    playCount = events.size,
                    totalListeningMs = rangeEvents
                        .filter { it.trackId == trackId }
                        .sumOf { it.listenedDurationMs },
                    trackDurationMs = events.maxOfOrNull { it.trackDurationMs } ?: 0L
                )
            }
            .sortedWith(
                compareByDescending<TopTrackStat> { it.playCount }
                    .thenByDescending { it.totalListeningMs }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .take(10)

        // Top Artists (ranked by qualified play count, tie-broken by accumulated listening duration)
        val listeningByArtist = rangeEvents.groupBy { normalizeArtistName(it.artist) }
        val topArtists = qualifiedEvents
            .filter { normalizeArtistName(it.artist).isNotBlank() }
            .groupBy { normalizeArtistName(it.artist) }
            .map { (normArtist, events) ->
                val displayArtist = events.maxBy { it.startedAt }.artist.trim().ifBlank { normArtist }
                val artwork = events.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri.orEmpty()
                val totalMs = listeningByArtist[normArtist]?.sumOf { it.listenedDurationMs } ?: 0L
                TopArtistStat(
                    artist = displayArtist,
                    artworkUri = artwork,
                    playCount = events.size,
                    totalListeningMs = totalMs
                )
            }
            .sortedWith(
                compareByDescending<TopArtistStat> { it.playCount }
                    .thenByDescending { it.totalListeningMs }
                    .thenBy { it.artist.lowercase(Locale.ROOT) }
            )
            .take(8)

        // Daily Activity chart points (always contiguous calendar days for crisp bar chart)
        val chartDays = when (range) {
            InsightsDateRange.LAST_7_DAYS -> 7
            InsightsDateRange.LAST_30_DAYS -> 14
            InsightsDateRange.ALL_TIME -> 14
        }
        val dailyActivity = buildDailyActivity(validEvents, chartDays, nowMs)

        // Recently Played sessions (most recent first, qualified or >= 5s so user sees actual listens)
        val recentlyPlayed = rangeEvents
            .filter { it.isQualified || it.listenedDurationMs >= 5_000L }
            .sortedByDescending { it.startedAt }
            .take(25)
            .map { ev ->
                RecentPlayEntry(
                    eventId = ev.id,
                    trackId = ev.trackId,
                    title = ev.title,
                    artist = ev.artist,
                    artworkUri = ev.artworkUri,
                    startedAt = ev.startedAt,
                    listenedDurationMs = ev.listenedDurationMs,
                    trackDurationMs = ev.trackDurationMs,
                    completed = ev.completed
                )
            }

        return ListeningInsightsSnapshot(
            range = range,
            overview = overview,
            topTracks = topTracks,
            topArtists = topArtists,
            dailyActivity = dailyActivity,
            weeklySummary = weeklySummary,
            monthlySummary = monthlySummary,
            recentlyPlayed = recentlyPlayed
        )
    }

    private fun buildDailyActivity(
        events: List<PlayEvent>,
        dayCount: Int,
        nowMs: Long
    ): List<DailyActivityPoint> {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortDayFmt = SimpleDateFormat(if (dayCount <= 7) "EEE" else "dd/MM", Locale("id", "ID"))

        val grouped = events.groupBy { keyFmt.format(Date(it.startedAt)) }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(dayCount - 1))
        }

        val points = ArrayList<DailyActivityPoint>(dayCount)
        repeat(dayCount) {
            val d = cal.time
            val key = keyFmt.format(d)
            val dayEvents = grouped[key].orEmpty()
            points.add(
                DailyActivityPoint(
                    dateKey = key,
                    label = shortDayFmt.format(d),
                    listeningMs = dayEvents.sumOf { it.listenedDurationMs },
                    playCount = dayEvents.count { it.isQualified }
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return points
    }

    private fun startOfDayDaysAgo(nowMs: Long, daysAgo: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }.timeInMillis
    }

    private fun normalizeArtistName(raw: String): String {
        return raw.trim().lowercase(Locale.ROOT)
    }
}
