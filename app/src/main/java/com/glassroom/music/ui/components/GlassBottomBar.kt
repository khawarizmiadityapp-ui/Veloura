package com.glassroom.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.ui.theme.*

data class BottomNavItem(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val BottomNavItems = listOf(
    BottomNavItem("home", "Beranda", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem("search", "Cari", Icons.Filled.Search, Icons.Outlined.Search),
    BottomNavItem("library", "Koleksi", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    BottomNavItem("playlists", "Playlist", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    BottomNavItem("settings", "Setelan", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun GlassBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val itemCount = BottomNavItems.size
    val selectedIndex = remember(currentRoute) {
        BottomNavItems.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    }

    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFingerX by remember { mutableFloatStateOf(0f) }
    var previewIndex by remember { mutableStateOf<Int?>(null) }

    val latestOnNavigate by rememberUpdatedState(onNavigate)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    val activeIndex = previewIndex ?: selectedIndex
    val slotWidthPx = if (itemCount > 0) rowWidthPx / itemCount.toFloat() else 0f

    // Continuous sliding indicator X position: tracks finger while scrubbing, springs to tab when settled
    val targetIndicatorCenterX = if (slotWidthPx > 0f) {
        if (isScrubbing) {
            scrubFingerX.coerceIn(slotWidthPx * 0.5f, rowWidthPx - slotWidthPx * 0.5f)
        } else {
            (activeIndex + 0.5f) * slotWidthPx
        }
    } else {
        0f
    }

    val animatedIndicatorCenterX by animateFloatAsState(
        targetValue = targetIndicatorCenterX,
        animationSpec = if (isScrubbing) {
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
        } else {
            spring(dampingRatio = 0.74f, stiffness = 420f)
        },
        label = "nav_sliding_pill_x"
    )

    val indicatorScaleX by animateFloatAsState(
        targetValue = if (isScrubbing) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 450f),
        label = "nav_pill_scale_x"
    )
    val indicatorScaleY by animateFloatAsState(
        targetValue = if (isScrubbing) 1.08f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 450f),
        label = "nav_pill_scale_y"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (glassConfig.isPaper) 10.dp else 16.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = glassConfig.shadowAmbient,
                    spotColor = glassConfig.shadowSpot
                )
                .clip(RoundedCornerShape(32.dp))
                .background(brush = glassConfig.miniPlayerBrush)
                .border(
                    width = 1.dp,
                    brush = glassConfig.borderBrush,
                    shape = RoundedCornerShape(32.dp)
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowWidthPx = it.width.toFloat() }
                    .pointerInput(itemCount) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (rowWidthPx <= 0f) return@awaitEachGesture

                            val slotW = rowWidthPx / itemCount.toFloat()
                            val downIdx = (down.position.x / slotW).toInt().coerceIn(0, itemCount - 1)
                            var currentHoverIdx = downIdx
                            var lastNavigatedIdx = latestSelectedIndex

                            isScrubbing = true
                            scrubFingerX = down.position.x
                            previewIndex = downIdx

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break

                                    if (!change.pressed) {
                                        if (currentHoverIdx != lastNavigatedIdx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnNavigate(BottomNavItems[currentHoverIdx].route)
                                        }
                                        break
                                    }

                                    if (change.positionChanged()) {
                                        change.consume()
                                        scrubFingerX = change.position.x.coerceIn(0f, rowWidthPx)
                                        val nextIdx = (scrubFingerX / slotW).toInt().coerceIn(0, itemCount - 1)
                                        if (nextIdx != currentHoverIdx) {
                                            currentHoverIdx = nextIdx
                                            previewIndex = nextIdx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (nextIdx != lastNavigatedIdx) {
                                                lastNavigatedIdx = nextIdx
                                                latestOnNavigate(BottomNavItems[nextIdx].route)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                isScrubbing = false
                                previewIndex = null
                            }
                        }
                    }
            ) {
                // Sliding Liquid Glass Indicator Pill behind the active/scrubbed tab
                if (slotWidthPx > 0f) {
                    val pillWidthPx = (slotWidthPx * 0.88f).coerceAtLeast(with(density) { 48.dp.toPx() })
                    val pillWidthDp = with(density) { pillWidthPx.toDp() }
                    val pillBrush = when {
                        glassConfig.isPaper -> Brush.verticalGradient(
                            listOf(
                                glassConfig.activePillBg.copy(alpha = if (isScrubbing) 0.34f else 0.24f),
                                glassConfig.activePillBg.copy(alpha = if (isScrubbing) 0.18f else 0.12f)
                            )
                        )
                        glassConfig.isDark -> Brush.verticalGradient(
                            listOf(
                                glassConfig.accentPrimary.copy(alpha = if (isScrubbing) 0.34f else 0.22f),
                                Color.White.copy(alpha = if (isScrubbing) 0.14f else 0.08f)
                            )
                        )
                        else -> Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isScrubbing) 0.85f else 0.65f),
                                glassConfig.accentPrimary.copy(alpha = if (isScrubbing) 0.24f else 0.16f)
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(pillWidthDp)
                            .height(52.dp)
                            .graphicsLayer {
                                translationX = animatedIndicatorCenterX - (pillWidthPx * 0.5f)
                                scaleX = indicatorScaleX
                                scaleY = indicatorScaleY
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(brush = pillBrush)
                            .border(
                                width = if (isScrubbing) 1.2.dp else 0.9.dp,
                                color = if (isScrubbing) {
                                    glassConfig.accentPrimary.copy(alpha = 0.55f)
                                } else {
                                    glassConfig.activePillBorder
                                },
                                shape = RoundedCornerShape(24.dp)
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomNavItems.forEachIndexed { index, item ->
                        val isSelected = index == activeIndex

                        val targetColor = if (isSelected) {
                            glassConfig.accentPrimary
                        } else {
                            glassConfig.textTertiary
                        }

                        val iconColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(durationMillis = 180),
                            label = "icon_color"
                        )

                        val scale by animateFloatAsState(
                            targetValue = when {
                                isSelected && isScrubbing -> 1.14f
                                isSelected -> 1.04f
                                else -> 0.96f
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_scale"
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.title,
                                tint = iconColor,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = item.title,
                                fontSize = 10.sp,
                                style = GlassTypography.labelSmall,
                                color = iconColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
