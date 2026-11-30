package com.glassroom.music.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glassroom.music.ui.theme.LocalGlassConfig

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundBrush: Brush? = null,
    borderColor: Color? = null,
    borderBrush: Brush? = null,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 4.dp,
    isSelected: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    val effectiveBrush = backgroundBrush ?: if (isSelected) glassConfig.activePlayingCardBrush else glassConfig.cardBrush
    val effectiveBorderBrush = borderBrush
        ?: if (borderColor != null) SolidColor(borderColor)
        else if (isSelected) glassConfig.activePlayingBorderBrush
        else glassConfig.borderBrush

    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteractionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed && onClick != null -> 0.98f
            isSelected -> 1.012f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "glass_card_press"
    )
    val liftDp by animateDpAsState(
        targetValue = if (isSelected) (-3).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_card_lift"
    )
    val baseElevation = if (glassConfig.isPaper) (elevation * 0.6f) else elevation
    val animatedElevation by animateDpAsState(
        targetValue = if (isSelected) {
            baseElevation + if (glassConfig.isPaper) 4.dp else 7.dp
        } else {
            baseElevation
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_card_elevation"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = resolvedInteractionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .zIndex(if (isSelected) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = liftDp.toPx()
            }
            .shadow(
                elevation = animatedElevation,
                shape = shape,
                ambientColor = glassConfig.shadowAmbient,
                spotColor = if (isSelected) glassConfig.accentPrimary.copy(alpha = 0.28f) else glassConfig.shadowSpot
            )
            .clip(shape)
            .background(brush = effectiveBrush, shape = shape)
            .border(
                width = if (isSelected) 1.25.dp else borderWidth,
                brush = effectiveBorderBrush,
                shape = shape
            )
            .then(clickModifier)
    ) {
        content()
    }
}
