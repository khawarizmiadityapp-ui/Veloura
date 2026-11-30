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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.domain.model.Lyrics
import com.glassroom.music.ui.components.GlassButton
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig

@Composable
fun GlassLyricsView(
    lyrics: Lyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    containerHeight: Dp = 350.dp
) {
    val glassConfig = LocalGlassConfig.current

    val fadeEdgeBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.12f to Color.Black,
            0.85f to Color.Black,
            1.0f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .clip(RoundedCornerShape(28.dp))
            .background(brush = glassConfig.cardBrush)
            .border(
                width = 1.dp,
                brush = glassConfig.borderBrush,
                shape = RoundedCornerShape(28.dp)
            )
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = glassConfig.accentPrimary,
                        strokeWidth = 2.8.dp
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

                val activeLineIndex = remember(lyrics.lines, currentPositionMs) {
                    val idx = lyrics.lines.indexOfLast { it.timestampMs <= currentPositionMs }
                    idx.coerceAtLeast(0)
                }

                LaunchedEffect(activeLineIndex) {
                    if (activeLineIndex in lyrics.lines.indices) {
                        listState.animateScrollToItem(
                            index = (activeLineIndex - 2).coerceAtLeast(0),
                            scrollOffset = 0
                        )
                    }
                }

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
                    contentPadding = PaddingValues(top = 28.dp, bottom = 72.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = lyrics.lines,
                        key = { index, line -> "lyric_${index}_${line.timestampMs}" }
                    ) { index, line ->
                        val isActive = index == activeLineIndex
                        val isPast = index < activeLineIndex

                        val targetAlpha = when {
                            isActive -> 1.0f
                            isPast -> if (glassConfig.isDark) 0.28f else 0.30f
                            else -> if (glassConfig.isDark) 0.56f else 0.52f
                        }

                        val animatedAlpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            label = "lyric_alpha"
                        )

                        val animatedScale by animateFloatAsState(
                            targetValue = if (isActive) 1.02f else 0.98f,
                            animationSpec = spring(
                                dampingRatio = 0.82f,
                                stiffness = 360f
                            ),
                            label = "lyric_scale"
                        )

                        Text(
                            text = line.text,
                            color = glassConfig.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                            lineHeight = 29.sp,
                            letterSpacing = (-0.3).sp,
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = animatedAlpha
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    onSeek(line.timestampMs)
                                }
                                .padding(vertical = 2.dp)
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
                        .padding(vertical = 22.dp)
                ) {
                    Text(
                        text = lyrics.plainLyrics ?: "",
                        color = glassConfig.textPrimary.copy(alpha = 0.88f),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 30.sp,
                        letterSpacing = (-0.2).sp
                    )
                }
            }
        }
    }
}
