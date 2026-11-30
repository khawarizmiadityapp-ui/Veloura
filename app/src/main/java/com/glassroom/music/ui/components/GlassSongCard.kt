package com.glassroom.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.theme.*

val LocalDownloadedTrackIds = compositionLocalOf<Set<String>> { emptySet() }
val LocalDownloadingTrackIds = compositionLocalOf<Set<String>> { emptySet() }

@Composable
fun GlassSongCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    isSelected: Boolean = isPlaying,
    isOfflineDownloaded: Boolean? = null,
    isOfflineDownloading: Boolean? = null,
    onFavoriteClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val glassConfig = LocalGlassConfig.current
    val resolvedDownloaded = isOfflineDownloaded ?: (track.id in LocalDownloadedTrackIds.current)
    val resolvedDownloading = isOfflineDownloading ?: (track.id in LocalDownloadingTrackIds.current)
    val isHighlighted = isPlaying || isSelected

    // Tactile spring press & selected-card visual lift
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.978f
            isHighlighted -> 1.012f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "song_card_press"
    )
    val cardLiftDp by animateDpAsState(
        targetValue = if (isHighlighted) (-2.5).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "song_card_lift"
    )
    val cardElevation by animateDpAsState(
        targetValue = when {
            isHighlighted && glassConfig.isPaper -> 6.dp
            isHighlighted -> 10.dp
            glassConfig.isPaper -> 1.dp
            else -> 2.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "song_card_elevation"
    )
    val artworkScale by animateFloatAsState(
        targetValue = if (isPressed) 1.07f else if (isHighlighted) 1.02f else 1f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "song_artwork_touch_scale"
    )

    val cardBg = if (isHighlighted) {
        glassConfig.activePlayingCardBrush
    } else {
        glassConfig.cardBrush
    }

    val borderBrush = if (isHighlighted) {
        glassConfig.activePlayingBorderBrush
    } else {
        glassConfig.borderBrush
    }

    Box(
        modifier = modifier
            .zIndex(if (isHighlighted) 1f else 0f)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
                translationY = cardLiftDp.toPx()
            }
            .fillMaxWidth()
            .shadow(
                elevation = cardElevation,
                shape = RoundedCornerShape(20.dp),
                ambientColor = glassConfig.shadowAmbient,
                spotColor = if (isHighlighted) glassConfig.accentPrimary.copy(alpha = 0.28f) else Color.Transparent
            )
            .clip(RoundedCornerShape(20.dp))
            .background(brush = cardBg)
            .border(
                width = if (isHighlighted) 1.25.dp else 1.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Artwork Container with subtle touch scale effect
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = artworkScale
                        scaleY = artworkScale
                    }
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(glassConfig.placeholderBrush)
                    .border(
                        width = 0.8.dp,
                        brush = if (glassConfig.isDark) Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0FFFFFFF)))
                        else Brush.verticalGradient(listOf(glassConfig.borderHighlight, glassConfig.borderSubtle)),
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (track.thumbnail.isNotBlank()) {
                    val context = LocalContext.current
                    val cacheKey = track.id.ifBlank { track.thumbnail }
                    val imageRequest = remember(cacheKey, track.thumbnail) {
                        ImageRequest.Builder(context)
                            .data(track.thumbnail)
                            .size(192, 192)
                            .crossfade(true)
                            .memoryCacheKey("${cacheKey}_sm")
                            .diskCacheKey(cacheKey)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Title & Artist
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = GlassTypography.titleMedium,
                        color = if (isPlaying) glassConfig.accentPrimary else glassConfig.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    // Active Playing Equalizer Indicator
                    if (isPlaying) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = "Currently Playing",
                            tint = glassConfig.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (resolvedDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.6.dp,
                            color = glassConfig.accentPrimary
                        )
                    } else if (resolvedDownloaded) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = "Tersimpan Offline",
                            tint = glassConfig.accentSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = track.artist,
                        style = GlassTypography.bodyMedium,
                        color = glassConfig.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            // Duration
            if (track.duration > 0) {
                Text(
                    text = track.durationFormatted,
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textTertiary,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            // Favorite Button with tactile bounce
            if (onFavoriteClick != null) {
                val favInteractionSource = remember { MutableInteractionSource() }
                val isFavPressed by favInteractionSource.collectIsPressedAsState()
                val favScale by animateFloatAsState(
                    targetValue = if (isFavPressed) 0.85f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    ),
                    label = "fav_scale"
                )

                val heartColor by animateColorAsState(
                    targetValue = if (track.isFavorite) glassConfig.heartActive else glassConfig.textTertiary,
                    animationSpec = tween(durationMillis = 200),
                    label = "heart_color"
                )

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = favScale
                            scaleY = favScale
                        }
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = favInteractionSource,
                            indication = null,
                            onClick = onFavoriteClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedFavoriteHeart(
                        isFavorite = track.isFavorite,
                        activeColor = glassConfig.heartActive,
                        inactiveColor = glassConfig.textTertiary,
                        iconSize = 18.dp
                    )
                }
            }

            // More Options Button
            if (onMoreClick != null) {
                val moreInteractionSource = remember { MutableInteractionSource() }
                val isMorePressed by moreInteractionSource.collectIsPressedAsState()
                val moreScale by animateFloatAsState(
                    targetValue = if (isMorePressed) 0.85f else 1f,
                    label = "more_scale"
                )

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = moreScale
                            scaleY = moreScale
                        }
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = moreInteractionSource,
                            indication = null,
                            onClick = onMoreClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Track Options",
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
