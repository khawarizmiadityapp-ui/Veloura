package com.glassroom.music.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.domain.model.SmartPlaylistBundle
import com.glassroom.music.domain.model.SmartPlaylistType
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import com.glassroom.music.domain.repository.PlaylistRepository
import com.glassroom.music.ui.components.GlassButton
import com.glassroom.music.ui.components.GlassIconButton
import com.glassroom.music.ui.components.GlassSongCard
import com.glassroom.music.ui.components.StaggeredEntranceBox
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig
import kotlinx.coroutines.launch

internal fun smartPlaylistStyle(type: SmartPlaylistType): Triple<Color, Color, ImageVector> {
    return when (type) {
        SmartPlaylistType.MOST_PLAYED -> Triple(Color(0xFF4F46E5), Color(0xFF9333EA), Icons.Filled.Whatshot)
        SmartPlaylistType.RECENTLY_ADDED -> Triple(Color(0xFF0284C7), Color(0xFF06B6D4), Icons.Filled.NewReleases)
        SmartPlaylistType.NEVER_PLAYED -> Triple(Color(0xFF0F766E), Color(0xFF10B981), Icons.Filled.History)
        SmartPlaylistType.FREQUENTLY_SKIPPED -> Triple(Color(0xFFDC2626), Color(0xFFD97706), Icons.Filled.FastForward)
        SmartPlaylistType.HIDDEN_GEMS -> Triple(Color(0xFF7E22CE), Color(0xFFEC4899), Icons.Filled.AutoAwesome)
    }
}

@Composable
fun SmartPlaylistDetailScreen(
    smartPlaylistId: String,
    insightsRepository: ListeningInsightsRepository,
    playlistRepository: PlaylistRepository,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    currentPlayingTrack: Track?,
    isPlaying: Boolean,
    onTrackMoreClick: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allSmart by insightsRepository.observeSmartPlaylists().collectAsState(initial = emptyList())
    val type = remember(smartPlaylistId) { SmartPlaylistType.fromId(smartPlaylistId) ?: SmartPlaylistType.MOST_PLAYED }
    val bundle: SmartPlaylistBundle = remember(allSmart, type) {
        allSmart.firstOrNull { it.type == type } ?: SmartPlaylistBundle(type, emptyList())
    }
    val (startColor, endColor, icon) = remember(type) { smartPlaylistStyle(type) }
    val glassConfig = LocalGlassConfig.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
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
                    text = "Smart Playlist",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.accentPrimary
                )
                Text(
                    text = type.title,
                    style = GlassTypography.headlineMedium.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Gradient Glass Hero Header
            item(key = "smart_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(startColor, endColor)))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
                        .padding(18.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = type.title,
                                    style = GlassTypography.headlineMedium.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = type.subtitle,
                                    style = GlassTypography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = Color.White.copy(alpha = 0.86f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "${bundle.tracks.size} lagu • Diperbarui otomatis dari SQLite lokal",
                            style = GlassTypography.labelSmall,
                            color = Color.White.copy(alpha = 0.80f)
                        )

                        if (bundle.tracks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassButton(
                                    text = "Putar Semua",
                                    icon = Icons.Filled.PlayArrow,
                                    isPrimary = true,
                                    onClick = { onPlayAll(bundle.tracks) },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassButton(
                                    text = "Acak",
                                    icon = Icons.Filled.Shuffle,
                                    isPrimary = false,
                                    onClick = { onPlayAll(bundle.tracks.shuffled()) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (bundle.tracks.isEmpty()) {
                item(key = "smart_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(glassConfig.cardBrush)
                                    .border(1.dp, glassConfig.borderBrush, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = glassConfig.textTertiary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Belum ada lagu di ${type.title}",
                                style = GlassTypography.titleMedium,
                                color = glassConfig.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Daftar ini terisi otomatis seiring kebiasaan dengarmu di Veloura.",
                                style = GlassTypography.bodyMedium,
                                color = glassConfig.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = bundle.tracks,
                    key = { idx, track -> "smart_${type.id}_${track.id}_$idx" }
                ) { index, track ->
                    StaggeredEntranceBox(index = index, triggerKey = type.id) {
                        GlassSongCard(
                            track = track,
                            isPlaying = currentPlayingTrack?.id == track.id && isPlaying,
                            isSelected = currentPlayingTrack?.id == track.id,
                            onClick = { onPlayTrack(track, bundle.tracks) },
                            onFavoriteClick = {
                                scope.launch { playlistRepository.toggleFavorite(track) }
                            },
                            onMoreClick = { onTrackMoreClick(track) }
                        )
                    }
                }
            }
        }
    }
}
