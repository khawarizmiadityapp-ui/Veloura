package com.glassroom.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.theme.ArtworkColors
import com.glassroom.music.ui.theme.LocalGlassConfig
import com.glassroom.music.ui.theme.rememberAnimatedArtworkColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class PaperGrainSpec(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val alpha: Float,
    val isLightFleck: Boolean
)

@Composable
fun VelouraBackdrop(
    modifier: Modifier = Modifier,
    currentTrack: Track? = null,
    isPlaying: Boolean = false,
    isFullPlayer: Boolean = false,
    isActive: Boolean = true,
    artworkColors: ArtworkColors = rememberAnimatedArtworkColors(track = currentTrack)
) {
    val glassConfig = LocalGlassConfig.current

    // Single unified Glass Aurora orbital phase (only runs when visible, playing, and non-Paper)
    val shouldAnimateAurora = isActive && isPlaying && !glassConfig.isPaper
    val auroraPhase: Float = if (shouldAnimateAurora) {
        val infiniteTransition = rememberInfiniteTransition(label = "veloura_glass_aurora")
        val p by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        )
        p
    } else {
        0f
    }

    val pulse1 = 1.0f + 0.14f * sin(auroraPhase).toFloat()
    val pulse2 = 1.0f + 0.12f * cos(auroraPhase * 1.15f + 1.2f).toFloat()
    val pulse3 = 1.0f + 0.10f * sin(auroraPhase * 0.85f + 2.4f).toFloat()
    val driftX1 = 0.06f * cos(auroraPhase).toFloat()
    val driftY1 = 0.05f * sin(auroraPhase).toFloat()
    val driftX2 = 0.05f * sin(auroraPhase + 1.5f).toFloat()
    val driftY2 = 0.06f * cos(auroraPhase + 0.8f).toFloat()

    // Smooth animation when transitioning into the full player
    val playerBloomTransition by animateFloatAsState(
        targetValue = if (isFullPlayer) 1.0f else 0.0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "full_player_bloom"
    )

    val paperGrains = remember {
        val rng = Random(20261116)
        List(160) {
            PaperGrainSpec(
                nx = rng.nextFloat(),
                ny = rng.nextFloat(),
                radius = 0.7f + rng.nextFloat() * 1.4f,
                alpha = 0.025f + rng.nextFloat() * 0.045f,
                isLightFleck = rng.nextBoolean()
            )
        }
    }

    val baseBackgroundBrush = remember(glassConfig.isPaper, glassConfig.isDark, glassConfig.intensity) {
        when {
            glassConfig.isPaper -> {
                val warmth = glassConfig.intensity.coerceIn(0.2f, 1.0f)
                Brush.verticalGradient(
                    colors = listOf(
                        lerp(Color(0xFFFCF9F2), Color(0xFFF8F2E4), warmth),
                        lerp(Color(0xFFF6EFE2), Color(0xFFEFE4D0), warmth),
                        lerp(Color(0xFFEDE3D1), Color(0xFFE3D5BC), warmth)
                    )
                )
            }
            glassConfig.isDark -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF07090E),
                    Color(0xFF0B0F17),
                    Color(0xFF05070A)
                )
            )
            else -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFF9FAFD),
                    Color(0xFFF1F5F9),
                    Color(0xFFE2E8F0)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush = baseBackgroundBrush)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            val primary = artworkColors.primary
            val secondary = artworkColors.secondary
            val tertiary = artworkColors.tertiary

            if (glassConfig.isPaper) {
                val textureWeight = glassConfig.intensity.coerceIn(0.25f, 1.0f)

                // Soft pastel watercolor washes inspired by artwork (gentle on eyes)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.08f + 0.06f * playerBloomTransition),
                            secondary.copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.82f, height * (0.16f + 0.14f * playerBloomTransition)),
                        radius = width * (0.78f + 0.18f * playerBloomTransition)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.07f),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.14f, height * 0.56f),
                        radius = width * 0.70f
                    )
                )
                if (playerBloomTransition > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.11f * playerBloomTransition),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.5f, height * 0.42f),
                            radius = width * 0.84f
                        )
                    )
                }

                // Subtle cotton paper horizontal press weave hairlines
                val fiberLineColor = Color(0xFF6B5A45).copy(alpha = 0.025f * textureWeight)
                val stepY = 26f
                var y = 12f
                while (y < height) {
                    drawLine(
                        color = fiberLineColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 0.6f
                    )
                    y += stepY
                }

                // Fine cellulose & mineral paper grain flecks
                for (grain in paperGrains) {
                    val baseColor = if (grain.isLightFleck) Color(0xFFFFFDF8) else Color(0xFF5C4B37)
                    drawCircle(
                        color = baseColor.copy(alpha = (grain.alpha * (0.65f + 0.6f * textureWeight)).coerceAtMost(0.08f)),
                        radius = grain.radius,
                        center = Offset(grain.nx * width, grain.ny * height)
                    )
                }
            } else if (glassConfig.isDark) {
                // Orb 1: Dynamic Track Accent Aurora (Top-Right with organic orbital drift)
                val orb1Alpha = (0.42f + 0.16f * playerBloomTransition).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = orb1Alpha),
                            secondary.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(
                            width * (0.85f - 0.10f * playerBloomTransition + driftX1),
                            height * (0.16f + 0.12f * playerBloomTransition + driftY1)
                        ),
                        radius = width * (0.82f + 0.25f * playerBloomTransition) * pulse1
                    )
                )

                // Orb 2: Ambient Secondary Aurora Pool (Center-Left drifting)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.36f),
                            tertiary.copy(alpha = 0.19f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.12f + driftX2), height * (0.48f + driftY2)),
                        radius = width * 0.74f * pulse2
                    )
                )

                // Orb 3: Luminous Tertiary Aurora (Bottom-Right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tertiary.copy(alpha = 0.30f),
                            primary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.76f - driftX1 * 0.8f), height * (0.84f - driftY2 * 0.7f)),
                        radius = width * 0.65f * pulse3
                    )
                )

                // Orb 4: Central Glass Aurora Silk Bloom (Active during Full Player)
                if (playerBloomTransition > 0.01f) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                primary.copy(alpha = 0.18f * playerBloomTransition),
                                secondary.copy(alpha = 0.15f * playerBloomTransition),
                                tertiary.copy(alpha = 0.12f * playerBloomTransition),
                                Color.Transparent
                            ),
                            start = Offset(width * (0.05f + driftX1), height * (0.12f + driftY2)),
                            end = Offset(width * (0.95f - driftX2), height * (0.78f - driftY1))
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.45f * playerBloomTransition),
                                secondary.copy(alpha = 0.22f * playerBloomTransition),
                                Color.Transparent
                            ),
                            center = Offset(width * (0.5f + driftX2 * 0.6f), height * (0.42f + driftY1 * 0.6f)),
                            radius = width * 0.88f * pulse1
                        )
                    )
                }

                // Orb 5: Subtle Specular Top Highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x22FFFFFF),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.5f, height * 0.02f),
                        radius = width * 0.60f
                    )
                )
            } else {
                // Light Mode: White Transparent Glassroom Crystal Atmosphere
                // Orb 1: Dynamic Track Ambient Aurora (Top-Right drifting)
                val lightOrb1Alpha = (0.26f + 0.14f * playerBloomTransition).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = lightOrb1Alpha),
                            secondary.copy(alpha = 0.15f),
                            Color.Transparent
                        ),
                        center = Offset(
                            width * (0.86f - 0.12f * playerBloomTransition + driftX1),
                            height * (0.14f + 0.14f * playerBloomTransition + driftY1)
                        ),
                        radius = width * (0.80f + 0.20f * playerBloomTransition) * pulse1
                    )
                )

                // Orb 2: Warm Secondary Quartz (Center-Left drifting)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.23f),
                            tertiary.copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.10f + driftX2), height * (0.46f + driftY2)),
                        radius = width * 0.72f * pulse2
                    )
                )

                // Orb 3: Aquatic Mint / Soft Frequency (Bottom-Right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tertiary.copy(alpha = 0.21f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.78f - driftX1 * 0.8f), height * (0.80f - driftY2 * 0.7f)),
                        radius = width * 0.60f * pulse3
                    )
                )

                // Orb 4: Central Light Aurora Silk Bloom (Active during Full Player)
                if (playerBloomTransition > 0.01f) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                primary.copy(alpha = 0.12f * playerBloomTransition),
                                secondary.copy(alpha = 0.10f * playerBloomTransition),
                                Color.Transparent
                            ),
                            start = Offset(width * (0.05f + driftX1), height * (0.14f + driftY2)),
                            end = Offset(width * (0.95f - driftX2), height * (0.76f - driftY1))
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.28f * playerBloomTransition),
                                secondary.copy(alpha = 0.12f * playerBloomTransition),
                                Color.Transparent
                            ),
                            center = Offset(width * (0.5f + driftX2 * 0.6f), height * (0.42f + driftY1 * 0.6f)),
                            radius = width * 0.82f * pulse1
                        )
                    )
                }

                // Top Specular Reflection Highlight (Optical crystal light catch)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x73FFFFFF),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.5f, height * 0.03f),
                        radius = width * 0.80f
                    )
                )
            }
        }
    }
}
