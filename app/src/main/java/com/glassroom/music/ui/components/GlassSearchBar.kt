package com.glassroom.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.ui.theme.*

@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val glassConfig = LocalGlassConfig.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = GlassTypography.labelSmall,
                        color = glassConfig.textTertiary
                    )
                }
                Text(
                    text = title,
                    style = GlassTypography.headlineLarge,
                    color = glassConfig.textPrimary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions
            )
        }
    }
}

@Composable
fun GlassSearchBar(
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    placeholder: String = "Cari lagu, artis, album...",
    readOnly: Boolean = false,
    onClick: (() -> Unit)? = null,
    onSearch: () -> Unit = {}
) {
    val glassConfig = LocalGlassConfig.current
    var isFocused by remember { mutableStateOf(false) }

    val focusScale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "search_focus_scale"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isFocused) 1.1f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "search_icon_scale"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isFocused) glassConfig.accentPrimary else glassConfig.textSecondary,
        animationSpec = tween(220),
        label = "search_icon_tint"
    )
    val focusElevation by animateDpAsState(
        targetValue = if (isFocused) 12.dp else if (glassConfig.isPaper) 3.dp else 6.dp,
        animationSpec = tween(220),
        label = "search_elevation"
    )

    val clickModifier = if (onClick != null || readOnly) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {
            onClick?.invoke()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
            }
            .shadow(
                elevation = focusElevation,
                shape = RoundedCornerShape(24.dp),
                ambientColor = if (isFocused) glassConfig.accentPrimary.copy(alpha = 0.3f) else glassConfig.shadowAmbient,
                spotColor = if (isFocused) glassConfig.accentPrimary.copy(alpha = 0.25f) else glassConfig.shadowSpot
            )
            .clip(RoundedCornerShape(24.dp))
            .background(brush = glassConfig.miniPlayerBrush)
            .border(
                width = if (isFocused) 1.4.dp else 1.dp,
                brush = if (isFocused) {
                    Brush.horizontalGradient(
                        listOf(
                            glassConfig.accentPrimary.copy(alpha = 0.75f),
                            glassConfig.accentSecondary.copy(alpha = 0.65f)
                        )
                    )
                } else {
                    glassConfig.borderBrush
                },
                shape = RoundedCornerShape(24.dp)
            )
            .then(clickModifier)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (readOnly || onClick != null) {
                    Text(
                        text = placeholder,
                        style = GlassTypography.bodyLarge,
                        color = glassConfig.textTertiary
                    )
                } else {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = GlassTypography.bodyLarge,
                            color = glassConfig.textTertiary
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = GlassTypography.bodyLarge.copy(color = glassConfig.textPrimary),
                        cursorBrush = SolidColor(glassConfig.accentPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                    )
                }
            }
            AnimatedVisibility(
                visible = !readOnly && onClick == null && query.isNotEmpty(),
                enter = scaleIn(initialScale = 0.7f) + fadeIn(tween(150)),
                exit = scaleOut(targetScale = 0.7f) + fadeOut(tween(120))
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Clear",
                    tint = glassConfig.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") }
                )
            }
        }
    }
}

@Composable
fun GlassChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val bgBrush = if (isSelected) {
        glassConfig.primaryButtonBrush
    } else {
        glassConfig.chipUnselectedBrush
    }
    val textColor = if (isSelected) Color.White else glassConfig.textSecondary
    val borderBrush = if (isSelected) {
        if (glassConfig.isPaper) {
            Brush.verticalGradient(
                listOf(
                    Color(0x40FFFFFF),
                    Color(0x33000000)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.6f),
                    Color.White.copy(alpha = 0.2f)
                )
            )
        }
    } else {
        glassConfig.borderBrush
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (glassConfig.isPaper) (if (isSelected) 2.dp else 1.dp) else (if (isSelected) 4.dp else 2.dp),
                shape = RoundedCornerShape(20.dp),
                ambientColor = glassConfig.shadowAmbient
            )
            .clip(RoundedCornerShape(20.dp))
            .background(brush = bgBrush)
            .border(width = 1.dp, brush = borderBrush, shape = RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = GlassTypography.labelLarge,
            color = textColor,
            fontSize = 13.sp
        )
    }
}
