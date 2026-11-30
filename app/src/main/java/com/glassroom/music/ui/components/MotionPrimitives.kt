package com.glassroom.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Geometric Play <-> Pause vector morph rendered directly in Canvas at 60/120fps.
 * Splits the Play triangle into two Pause bars and merges them back seamlessly.
 */
@Composable
fun MorphingPlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 460f
        ),
        label = "play_pause_morph"
    )

    val leftPath = remember { Path() }
    val rightPath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val t = progress.coerceIn(0f, 1f)

        fun lerpF(a: Float, b: Float): Float = a + (b - a) * t

        // Left polygon: left half of Play triangle -> left Pause bar
        leftPath.reset()
        leftPath.moveTo(w * lerpF(0.24f, 0.21f), h * lerpF(0.16f, 0.18f))
        leftPath.lineTo(w * lerpF(0.56f, 0.42f), h * lerpF(0.34f, 0.18f))
        leftPath.lineTo(w * lerpF(0.56f, 0.42f), h * lerpF(0.66f, 0.82f))
        leftPath.lineTo(w * lerpF(0.24f, 0.21f), h * lerpF(0.84f, 0.82f))
        leftPath.close()

        // Right polygon: right half of Play triangle -> right Pause bar
        rightPath.reset()
        rightPath.moveTo(w * lerpF(0.545f, 0.58f), h * lerpF(0.33f, 0.18f))
        rightPath.lineTo(w * lerpF(0.86f, 0.79f), h * lerpF(0.50f, 0.18f))
        rightPath.lineTo(w * lerpF(0.86f, 0.79f), h * lerpF(0.50f, 0.82f))
        rightPath.lineTo(w * lerpF(0.545f, 0.58f), h * lerpF(0.67f, 0.82f))
        rightPath.close()

        drawPath(path = leftPath, color = tint)
        drawPath(path = rightPath, color = tint)
    }
}

/**
 * Tactile Favorite Heart with pop-bounce + radial sparkle/ring burst when liked.
 * Zero Canvas overhead when idle.
 */
@Composable
fun AnimatedFavoriteHeart(
    isFavorite: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val heartColor by animateColorAsState(
        targetValue = if (isFavorite) activeColor else inactiveColor,
        animationSpec = tween(durationMillis = 220),
        label = "fav_heart_color"
    )

    var prevFavorite by remember { mutableStateOf(isFavorite) }
    val burstProgress = remember { Animatable(0f) }
    val popScale = remember { Animatable(1f) }

    LaunchedEffect(isFavorite) {
        if (isFavorite && !prevFavorite) {
            burstProgress.snapTo(0f)
            popScale.snapTo(0.82f)
            popScale.animateTo(
                targetValue = 1.28f,
                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing)
            )
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else if (!isFavorite && prevFavorite) {
            popScale.snapTo(0.9f)
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        prevFavorite = isFavorite
    }

    LaunchedEffect(isFavorite) {
        if (isFavorite) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
        } else {
            burstProgress.snapTo(0f)
        }
    }

    val containerSize = iconSize * 1.75f
    Box(
        modifier = modifier.size(containerSize),
        contentAlignment = Alignment.Center
    ) {
        val bp = burstProgress.value
        if (bp > 0.01f && bp < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension * 0.48f

                // Expanding shockwave ring
                val ringAlpha = (1f - bp).coerceIn(0f, 1f) * 0.55f
                val ringRadius = maxR * (0.35f + 0.65f * bp)
                val strokeW = (2.4.dp.toPx() * (1f - bp)).coerceAtLeast(0.4f)
                drawCircle(
                    color = activeColor.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // 6 radial sparkle particles
                val particleCount = 6
                val particleAlpha = (1f - bp * bp).coerceIn(0f, 1f) * 0.9f
                val particleRadius = (2.2.dp.toPx() * (1f - bp * 0.6f)).coerceAtLeast(0.6f)
                val travel = maxR * (0.42f + 0.68f * bp)
                for (i in 0 until particleCount) {
                    val angleRad = (i * (360.0 / particleCount) - 30.0) * PI / 180.0
                    val px = center.x + (cos(angleRad) * travel).toFloat()
                    val py = center.y + (sin(angleRad) * travel).toFloat()
                    drawCircle(
                        color = activeColor.copy(alpha = particleAlpha),
                        radius = particleRadius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = "Favorit",
            tint = heartColor,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
        )
    }
}

/**
 * Veloura Signature Sonic Line Visualizer:
 * Dual-harmonic luminous wave that breathes organically while playing and settles into
 * a calm horizon line when paused (zero infinite animation overhead when paused).
 */
@Composable
fun SonicLineVisualizer(
    isPlaying: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.06f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "sonic_line_amp"
    )

    val phase: Float = if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "sonic_line_wave")
        val p by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sonic_phase"
        )
        p
    } else {
        0f
    }

    val primaryPath = remember { Path() }
    val secondaryPath = remember { Path() }
    val secondaryBrush = remember(primaryColor, secondaryColor) {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                secondaryColor.copy(alpha = 0.42f),
                primaryColor.copy(alpha = 0.36f),
                Color.Transparent
            )
        )
    }
    val primaryBrush = remember(primaryColor, secondaryColor) {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                primaryColor.copy(alpha = 0.85f),
                secondaryColor.copy(alpha = 0.90f),
                Color.Transparent
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f
        val maxAmp = (h * 0.42f) * amplitude
        val steps = 64

        primaryPath.reset()
        secondaryPath.reset()

        for (i in 0..steps) {
            val u = i.toFloat() / steps.toFloat()
            val x = u * w
            // Hann window taper so wave dissolves cleanly at both left & right edges
            val envelope = sin(u * PI).toFloat().let { it * it }

            val y1 = midY + maxAmp * envelope * (
                0.62f * sin(u * 4.0 * PI + phase).toFloat() +
                    0.38f * sin(u * 9.0 * PI - phase * 1.6f).toFloat()
                )
            val y2 = midY + maxAmp * 0.72f * envelope * (
                0.55f * sin(u * 5.0 * PI - phase * 1.25f + 1.1f).toFloat() +
                    0.45f * cos(u * 7.0 * PI + phase * 0.85f).toFloat()
                )

            if (i == 0) {
                primaryPath.moveTo(x, y1)
                secondaryPath.moveTo(x, y2)
            } else {
                primaryPath.lineTo(x, y1)
                secondaryPath.lineTo(x, y2)
            }
        }

        drawPath(
            path = secondaryPath,
            brush = secondaryBrush,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = primaryPath,
            brush = primaryBrush,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Staggered fade + slide-up entrance wrapper for cards in Library and Playlist screens.
 * Runs entirely in the draw phase via graphicsLayer (zero layout/recomposition overhead per frame).
 */
@Composable
fun StaggeredEntranceBox(
    index: Int,
    triggerKey: Any = Unit,
    modifier: Modifier = Modifier,
    delayStepMs: Int = 42,
    maxStaggerIndex: Int = 8,
    durationMs: Int = 340,
    slideDistanceDp: Dp = 20.dp,
    content: @Composable () -> Unit
) {
    val progress = remember(triggerKey) { Animatable(0f) }
    val slideDistancePx = with(LocalDensity.current) { slideDistanceDp.toPx() }

    LaunchedEffect(triggerKey) {
        val staggerDelay = index.coerceIn(0, maxStaggerIndex) * delayStepMs
        if (staggerDelay > 0) {
            delay(staggerDelay.toLong())
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = durationMs,
                easing = FastOutSlowInEasing
            )
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * slideDistancePx
        }
    ) {
        content()
    }
}
