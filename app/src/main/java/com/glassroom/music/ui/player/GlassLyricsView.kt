package com.glassroom.music.ui.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.domain.model.Lyrics
import com.glassroom.music.ui.components.GlassButton
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig
import kotlin.math.abs

// Compensate typical Android audio HAL / Bluetooth output latency (~380ms)
// so synced lyrics land right on the audible vocal instead of slightly early.
private const val DEFAULT_LYRICS_SYNC_DELAY_MS = 380L
private const val LYRICS_OFFSET_STEP_MS = 500L
private const val LYRICS_OFFSET_MIN_MS = -5_000L
private const val LYRICS_OFFSET_MAX_MS = 5_000L

@Composable
fun GlassLyricsView(
    lyrics: Lyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    containerHeight: Dp? = 350.dp
) {
    val glassConfig = LocalGlassConfig.current

    val fadeEdgeBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.16f to Color.Black,
            0.82f to Color.Black,
            1.0f to Color.Transparent
        )
    }

    val activeGlowShadow = remember(glassConfig.isDark, glassConfig.accentPrimary) {
        if (glassConfig.isDark) {
            Shadow(
                color = Color.White.copy(alpha = 0.72f),
                offset = Offset.Zero,
                blurRadius = 24f
            )
        } else {
            Shadow(
                color = glassConfig.accentPrimary.copy(alpha = 0.34f),
                offset = Offset.Zero,
                blurRadius = 16f
            )
        }
    }

    val sizeModifier = if (containerHeight != null) {
        modifier
            .fillMaxWidth()
            .height(containerHeight)
    } else {
        modifier.fillMaxWidth()
    }

    Box(
        modifier = sizeModifier.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = glassConfig.accentPrimary,
                        strokeWidth = 2.6.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Mencari lirik lagu...",
                        style = GlassTypography.bodyMedium,
                        color = glassConfig.textSecondary
                    )
                }
            }

            lyrics == null || (lyrics.lines.isEmpty() && lyrics.plainLyrics.isNullOrBlank()) -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(glassConfig.inactiveTrackColor),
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
                        text = "Lirik belum tersedia",
                        style = GlassTypography.titleMedium,
                        color = glassConfig.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tidak dapat menemukan lirik untuk lagu ini",
                        style = GlassTypography.labelSmall,
                        color = glassConfig.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassButton(
                        text = "Coba Lagi",
                        onClick = onRetry
                    )
                }
            }

            lyrics.isSynced && lyrics.lines.isNotEmpty() -> {
                val listState = rememberLazyListState()
                val leadingContextLines = if (containerHeight == null) 3 else 2
                var userSyncOffsetMs by remember(lyrics) { mutableLongStateOf(0L) }

                // Negative default delay prevents lyrics from jumping slightly ahead of audio output.
                // Negative userSyncOffsetMs delays lyrics further; positive advances lyrics.
                val effectivePositionMs = (currentPositionMs - DEFAULT_LYRICS_SYNC_DELAY_MS + userSyncOffsetMs)
                    .coerceAtLeast(0L)

                val activeLineIndex = remember(lyrics.lines, effectivePositionMs) {
                    lyrics.lines.indexOfLast { it.timestampMs <= effectivePositionMs }
                }

                LaunchedEffect(activeLineIndex) {
                    if (activeLineIndex in lyrics.lines.indices) {
                        listState.animateScrollToItem(
                            index = (activeLineIndex - leadingContextLines).coerceAtLeast(0),
                            scrollOffset = 0
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = fadeEdgeBrush,
                                    blendMode = BlendMode.DstIn
                                )
                            },
                        contentPadding = PaddingValues(top = 48.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        itemsIndexed(
                            items = lyrics.lines,
                            key = { index, line -> "lyric_${index}_${line.timestampMs}" }
                        ) { index, line ->
                            val isActive = index == activeLineIndex
                            val isPast = activeLineIndex >= 0 && index < activeLineIndex
                            val distance = if (activeLineIndex >= 0) abs(index - activeLineIndex) else index + 1

                            val targetAlpha = when {
                                isActive -> 1.0f
                                isPast -> when (distance) {
                                    1 -> if (glassConfig.isDark) 0.28f else 0.30f
                                    2 -> if (glassConfig.isDark) 0.18f else 0.22f
                                    else -> if (glassConfig.isDark) 0.12f else 0.16f
                                }
                                else -> when (distance) {
                                    1 -> if (glassConfig.isDark) 0.52f else 0.48f
                                    2 -> if (glassConfig.isDark) 0.38f else 0.36f
                                    else -> if (glassConfig.isDark) 0.26f else 0.24f
                                }
                            }

                            val animatedAlpha by animateFloatAsState(
                                targetValue = targetAlpha,
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                                label = "lyric_alpha"
                            )

                            val animatedScale by animateFloatAsState(
                                targetValue = if (isActive) 1.05f else 0.96f,
                                animationSpec = spring(
                                    dampingRatio = 0.80f,
                                    stiffness = 340f
                                ),
                                label = "lyric_scale"
                            )

                            Text(
                                text = line.text,
                                style = TextStyle(
                                    color = if (isActive && glassConfig.isDark) Color.White else glassConfig.textPrimary,
                                    fontSize = if (isActive) 19.5.sp else 16.5.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    lineHeight = if (isActive) 27.sp else 23.sp,
                                    letterSpacing = if (isActive) (-0.2).sp else 0.sp,
                                    textAlign = TextAlign.Center,
                                    shadow = if (isActive) activeGlowShadow else null
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = animatedAlpha
                                        scaleX = animatedScale
                                        scaleY = animatedScale
                                        transformOrigin = TransformOrigin.Center
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        onSeek((line.timestampMs - userSyncOffsetMs).coerceAtLeast(0L))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Subtle Sync Fine-Tune Pill (-0.5s / reset / +0.5s)
                    val pillShape = RoundedCornerShape(50)
                    val offsetSecLabel = when {
                        userSyncOffsetMs == 0L -> "Sync"
                        userSyncOffsetMs > 0L -> "+${String.format(java.util.Locale.US, "%.1f", userSyncOffsetMs / 1000f)}s"
                        else -> "${String.format(java.util.Locale.US, "%.1f", userSyncOffsetMs / 1000f)}s"
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 6.dp)
                            .clip(pillShape)
                            .background(brush = glassConfig.cardBrush)
                            .border(0.8.dp, glassConfig.borderBrush, pillShape)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "-0.5s",
                            style = GlassTypography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = glassConfig.textSecondary,
                            modifier = Modifier
                                .clip(pillShape)
                                .clickable {
                                    userSyncOffsetMs = (userSyncOffsetMs - LYRICS_OFFSET_STEP_MS)
                                        .coerceAtLeast(LYRICS_OFFSET_MIN_MS)
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                        Text(
                            text = offsetSecLabel,
                            style = GlassTypography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (userSyncOffsetMs != 0L) glassConfig.accentPrimary else glassConfig.textTertiary,
                            modifier = Modifier
                                .clip(pillShape)
                                .clickable { userSyncOffsetMs = 0L }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "+0.5s",
                            style = GlassTypography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = glassConfig.textSecondary,
                            modifier = Modifier
                                .clip(pillShape)
                                .clickable {
                                    userSyncOffsetMs = (userSyncOffsetMs + LYRICS_OFFSET_STEP_MS)
                                        .coerceAtMost(LYRICS_OFFSET_MAX_MS)
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            else -> {
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = fadeEdgeBrush,
                                blendMode = BlendMode.DstIn
                            )
                        }
                        .verticalScroll(scrollState)
                        .padding(horizontal = 10.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = lyrics.plainLyrics ?: "",
                        color = glassConfig.textPrimary.copy(alpha = 0.85f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 28.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
