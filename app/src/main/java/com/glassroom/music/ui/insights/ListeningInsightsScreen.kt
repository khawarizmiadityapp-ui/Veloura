package com.glassroom.music.ui.insights

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.domain.model.DailyActivityPoint
import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningOverview
import com.glassroom.music.domain.model.PeriodSummary
import com.glassroom.music.domain.model.RecentPlayEntry
import com.glassroom.music.domain.model.TopArtistStat
import com.glassroom.music.domain.model.TopTrackStat
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.components.GlassCard
import com.glassroom.music.ui.components.GlassChip
import com.glassroom.music.ui.components.GlassIconButton
import com.glassroom.music.ui.components.StaggeredEntranceBox
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ListeningInsightsScreen(
    viewModel: ListeningInsightsViewModel,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassConfig = LocalGlassConfig.current
    val snapshot = uiState.snapshot

    val playableTopTracks = remember(snapshot.topTracks) {
        snapshot.topTracks.map { stat ->
            Track(
                id = stat.trackId,
                title = stat.title,
                artist = stat.artist,
                thumbnail = stat.artworkUri,
                duration = (stat.trackDurationMs / 1000L).toInt().coerceAtLeast(0)
            )
        }
    }

    val playableRecentTracks = remember(snapshot.recentlyPlayed) {
        snapshot.recentlyPlayed
            .distinctBy { it.trackId }
            .map { entry ->
                Track(
                    id = entry.trackId,
                    title = entry.title,
                    artist = entry.artist,
                    thumbnail = entry.artworkUri,
                    duration = (entry.trackDurationMs / 1000L).toInt().coerceAtLeast(0)
                )
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Minimal Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                size = 40.dp,
                iconSize = 20.dp,
                contentDescription = "Kembali"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Listening Insights",
                    style = GlassTypography.headlineMedium.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Statistik dengar lokal di perangkatmu",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Date Range Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InsightsDateRange.entries.forEach { range ->
                GlassChip(
                    text = range.label,
                    isSelected = uiState.selectedRange == range,
                    onClick = { viewModel.selectRange(range) }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (!uiState.isLoading && snapshot.isEmpty) {
            EmptyInsightsState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 148.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // A. Listening Overview (Compact 2x2 Grid)
                item(key = "overview_section") {
                    StaggeredEntranceBox(index = 0, triggerKey = uiState.selectedRange) {
                        ListeningOverviewGrid(overview = snapshot.overview)
                    }
                }

                // D. Listening Activity (Weekly & Monthly Summary + Daily Canvas Bar Chart)
                item(key = "activity_section") {
                    StaggeredEntranceBox(index = 1, triggerKey = uiState.selectedRange) {
                        ListeningActivitySection(
                            dailyActivity = snapshot.dailyActivity,
                            weeklySummary = snapshot.weeklySummary,
                            monthlySummary = snapshot.monthlySummary
                        )
                    }
                }

                // B. Top Tracks (Top 10)
                if (snapshot.topTracks.isNotEmpty()) {
                    item(key = "top_tracks_header") {
                        InsightsSectionTitle(
                            title = "Top Tracks",
                            subtitle = "Paling sering diputar (${uiState.selectedRange.label})"
                        )
                    }
                    itemsIndexed(
                        items = snapshot.topTracks,
                        key = { _, item -> "top_track_${item.trackId}" }
                    ) { index, item ->
                        StaggeredEntranceBox(
                            index = (index + 2).coerceAtMost(8),
                            triggerKey = uiState.selectedRange
                        ) {
                            TopTrackRow(
                                rank = index + 1,
                                stat = item,
                                onClick = {
                                    val target = playableTopTracks.getOrNull(index)
                                    if (target != null) {
                                        onPlayTrack(target, playableTopTracks)
                                    }
                                }
                            )
                        }
                    }
                }

                // C. Top Artists
                if (snapshot.topArtists.isNotEmpty()) {
                    item(key = "top_artists_header") {
                        Spacer(modifier = Modifier.height(4.dp))
                        InsightsSectionTitle(
                            title = "Top Artists",
                            subtitle = "Berdasarkan jumlah putar & durasi"
                        )
                    }
                    itemsIndexed(
                        items = snapshot.topArtists,
                        key = { _, artist -> "top_artist_${artist.artist}" }
                    ) { index, artist ->
                        TopArtistRow(
                            rank = index + 1,
                            stat = artist
                        )
                    }
                }

                // E. Recently Played
                if (snapshot.recentlyPlayed.isNotEmpty()) {
                    item(key = "recent_header") {
                        Spacer(modifier = Modifier.height(4.dp))
                        InsightsSectionTitle(
                            title = "Recently Played",
                            subtitle = "Riwayat sesi pemutaran terakhir"
                        )
                    }
                    itemsIndexed(
                        items = snapshot.recentlyPlayed,
                        key = { _, entry -> "recent_${entry.eventId}_${entry.startedAt}" }
                    ) { _, entry ->
                        RecentPlayRow(
                            entry = entry,
                            onClick = {
                                val target = playableRecentTracks.firstOrNull { it.id == entry.trackId }
                                    ?: Track(
                                        id = entry.trackId,
                                        title = entry.title,
                                        artist = entry.artist,
                                        thumbnail = entry.artworkUri,
                                        duration = (entry.trackDurationMs / 1000L).toInt().coerceAtLeast(0)
                                    )
                                onPlayTrack(target, playableRecentTracks.ifEmpty { listOf(target) })
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsSectionTitle(
    title: String,
    subtitle: String
) {
    val glassConfig = LocalGlassConfig.current
    Column(modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)) {
        Text(
            text = title,
            style = GlassTypography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            ),
            color = glassConfig.textPrimary
        )
        Text(
            text = subtitle,
            style = GlassTypography.labelSmall,
            color = glassConfig.textSecondary
        )
    }
}

@Composable
private fun ListeningOverviewGrid(
    overview: ListeningOverview
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactMetricTile(
                icon = Icons.Filled.Schedule,
                label = "Waktu Dengar",
                value = formatDurationCompact(overview.totalListeningMs),
                modifier = Modifier.weight(1f)
            )
            CompactMetricTile(
                icon = Icons.Filled.PlayArrow,
                label = "Total Putar",
                value = overview.totalQualifiedPlays.toString(),
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactMetricTile(
                icon = Icons.Filled.LibraryMusic,
                label = "Lagu Unik",
                value = overview.uniqueTracks.toString(),
                modifier = Modifier.weight(1f)
            )
            CompactMetricTile(
                icon = Icons.Filled.Person,
                label = "Artis Unik",
                value = overview.uniqueArtists.toString(),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CompactMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = glassConfig.accentPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = GlassTypography.headlineMedium.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = glassConfig.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ListeningActivitySection(
    dailyActivity: List<DailyActivityPoint>,
    weeklySummary: PeriodSummary,
    monthlySummary: PeriodSummary
) {
    val glassConfig = LocalGlassConfig.current
    var selectedBarIndex by remember(dailyActivity) {
        val peakIdx = dailyActivity.indices.maxByOrNull { dailyActivity[it].listeningMs } ?: -1
        mutableIntStateOf(peakIdx)
    }

    val chartProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "insights_chart_reveal"
    )

    GlassCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header + Selected Day Detail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aktivitas Harian",
                        style = GlassTypography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = glassConfig.textPrimary
                    )
                    val inspected = dailyActivity.getOrNull(selectedBarIndex)
                    Text(
                        text = if (inspected != null && inspected.listeningMs > 0L) {
                            "${inspected.label}: ${formatDurationCompact(inspected.listeningMs)} • ${inspected.playCount} putar"
                        } else {
                            "Ketuk batang untuk detail harian"
                        },
                        style = GlassTypography.labelSmall,
                        color = glassConfig.accentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Native Jetpack Compose Canvas Bar Chart
            val maxMs = remember(dailyActivity) {
                (dailyActivity.maxOfOrNull { it.listeningMs } ?: 0L).coerceAtLeast(1L)
            }
            val barColorActive = glassConfig.accentPrimary
            val barColorMuted = glassConfig.accentPrimary.copy(alpha = if (glassConfig.isDark) 0.34f else 0.28f)
            val barColorEmpty = glassConfig.inactiveTrackColor.copy(alpha = 0.45f)
            val guideColor = glassConfig.borderSubtle

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .pointerInput(dailyActivity) {
                        detectTapGestures { offset ->
                            if (dailyActivity.isNotEmpty() && size.width > 0) {
                                val slotW = size.width.toFloat() / dailyActivity.size.toFloat()
                                val tapped = (offset.x / slotW).toInt().coerceIn(0, dailyActivity.lastIndex)
                                selectedBarIndex = tapped
                            }
                        }
                    }
            ) {
                val count = dailyActivity.size
                if (count == 0) return@Canvas

                val chartHeight = size.height - 6.dp.toPx()
                val slotWidth = size.width / count.toFloat()
                val barWidth = (slotWidth * 0.56f).coerceIn(8.dp.toPx(), 24.dp.toPx())
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                // Subtle horizontal baseline & mid guide
                drawLine(
                    color = guideColor,
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = guideColor.copy(alpha = 0.45f),
                    start = Offset(0f, chartHeight * 0.5f),
                    end = Offset(size.width, chartHeight * 0.5f),
                    strokeWidth = 0.7.dp.toPx()
                )

                dailyActivity.forEachIndexed { idx, point ->
                    val ratio = (point.listeningMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
                    val targetH = if (point.listeningMs > 0L) {
                        (chartHeight * ratio * chartProgress).coerceAtLeast(6.dp.toPx())
                    } else {
                        4.dp.toPx()
                    }
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val top = chartHeight - targetH

                    val color = when {
                        point.listeningMs <= 0L -> barColorEmpty
                        idx == selectedBarIndex -> barColorActive
                        else -> barColorMuted
                    }

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, targetH),
                        cornerRadius = corner
                    )
                }
            }

            // X-Axis Labels (show all for 7 days, alternate for 14 days so text never overlaps)
            if (dailyActivity.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    val step = if (dailyActivity.size > 7) 2 else 1
                    dailyActivity.forEachIndexed { idx, point ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (idx % step == 0 || idx == dailyActivity.lastIndex) {
                                Text(
                                    text = point.label,
                                    style = GlassTypography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = if (idx == selectedBarIndex) glassConfig.accentPrimary else glassConfig.textTertiary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Weekly & Monthly Summary Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(glassConfig.borderSubtle)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PeriodSummaryColumn(
                    title = "7 Hari Terakhir",
                    summary = weeklySummary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(glassConfig.borderSubtle)
                )
                PeriodSummaryColumn(
                    title = "30 Hari Terakhir",
                    summary = monthlySummary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PeriodSummaryColumn(
    title: String,
    summary: PeriodSummary,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    Column(modifier = modifier) {
        Text(
            text = title,
            style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
            color = glassConfig.textSecondary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${formatDurationCompact(summary.listeningMs)} • ${summary.playCount} putar",
            style = GlassTypography.titleMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = glassConfig.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TopTrackRow(
    rank: Int,
    stat: TopTrackStat,
    onClick: () -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val imageRequest = remember(stat.trackId, stat.artworkUri) {
        if (stat.artworkUri.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(stat.artworkUri)
                .size(128, 128)
                .crossfade(true)
                .memoryCacheKey("${stat.trackId}_ins")
                .diskCacheKey(stat.trackId)
                .build()
        } else {
            null
        }
    }

    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = 1.dp,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(Locale.US, "%02d", rank),
                style = GlassTypography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (rank <= 3) glassConfig.accentPrimary else glassConfig.textTertiary,
                modifier = Modifier.width(26.dp),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(glassConfig.placeholderBrush)
                    .border(0.8.dp, glassConfig.borderBrush, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = stat.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.title,
                    style = GlassTypography.titleMedium.copy(fontSize = 14.5.sp),
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = stat.artist,
                    style = GlassTypography.bodyMedium.copy(fontSize = 12.sp),
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${stat.playCount}x",
                    style = GlassTypography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = glassConfig.accentPrimary
                )
                Text(
                    text = formatDurationCompact(stat.totalListeningMs),
                    style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                    color = glassConfig.textTertiary
                )
            }
        }
    }
}

@Composable
private fun TopArtistRow(
    rank: Int,
    stat: TopArtistStat
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val imageRequest = remember(stat.artist, stat.artworkUri) {
        if (stat.artworkUri.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(stat.artworkUri)
                .size(128, 128)
                .crossfade(true)
                .memoryCacheKey("artist_${stat.artist}_ins")
                .build()
        } else {
            null
        }
    }

    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(Locale.US, "%02d", rank),
                style = GlassTypography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (rank <= 3) glassConfig.accentPrimary else glassConfig.textTertiary,
                modifier = Modifier.width(26.dp),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(glassConfig.placeholderBrush)
                    .border(0.8.dp, glassConfig.borderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = stat.artist,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.artist,
                    style = GlassTypography.titleMedium.copy(fontSize = 14.5.sp),
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stat.playCount} putar • ${formatDurationCompact(stat.totalListeningMs)}",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentPlayRow(
    entry: RecentPlayEntry,
    onClick: () -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val imageRequest = remember(entry.trackId, entry.artworkUri) {
        if (entry.artworkUri.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(entry.artworkUri)
                .size(128, 128)
                .crossfade(true)
                .memoryCacheKey("${entry.trackId}_ins")
                .diskCacheKey(entry.trackId)
                .build()
        } else {
            null
        }
    }

    GlassCard(
        shape = RoundedCornerShape(16.dp),
        elevation = 1.dp,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(glassConfig.placeholderBrush)
                    .border(0.8.dp, glassConfig.borderBrush, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = GlassTypography.titleMedium.copy(fontSize = 14.sp),
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.artist,
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRelativeTimestamp(entry.startedAt),
                    style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                    color = glassConfig.textSecondary
                )
                Text(
                    text = formatDurationCompact(entry.listenedDurationMs),
                    style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                    color = glassConfig.textTertiary
                )
            }
        }
    }
}

@Composable
private fun EmptyInsightsState(modifier: Modifier = Modifier) {
    val glassConfig = LocalGlassConfig.current
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(brush = glassConfig.cardBrush)
                    .border(1.dp, glassConfig.borderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = glassConfig.accentPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Belum Ada Statistik Dengar",
                style = GlassTypography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = glassConfig.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Putar musik di Veloura untuk mulai mencatat waktu dengar, lagu teratas, dan artis favoritmu secara lokal di perangkat ini.",
                style = GlassTypography.bodyMedium,
                color = glassConfig.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

internal fun formatDurationCompact(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return when {
        hours > 0L -> "${hours}j ${minutes}m"
        minutes > 0L -> "${minutes}m"
        else -> "${seconds}d"
    }
}

private fun formatRelativeTimestamp(timestampMs: Long): String {
    val now = System.currentTimeMillis()
    val diffMs = (now - timestampMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "Baru saja"
        minutes < 60L -> "${minutes}m lalu"
        hours < 24L -> "${hours}j lalu"
        days == 1L -> SimpleDateFormat("'Kemarin', HH:mm", Locale("id", "ID")).format(Date(timestampMs))
        else -> SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(timestampMs))
    }
}
