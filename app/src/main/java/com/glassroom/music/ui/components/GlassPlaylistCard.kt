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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.domain.model.Playlist
import com.glassroom.music.ui.theme.*

@Composable
fun GlassPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    isSelected: Boolean = false
) {
    val glassConfig = LocalGlassConfig.current

    // Tactile spring press, artwork touch scale, and selected-card visual lift
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.97f
            isSelected -> 1.02f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "playlist_card_press"
    )
    val cardLiftDp by animateDpAsState(
        targetValue = when {
            isSelected -> (-4).dp
            isPressed -> (-1.5).dp
            else -> 0.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "playlist_card_lift"
    )
    val artworkScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.06f
            isSelected -> 1.025f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "playlist_artwork_touch_scale"
    )
    val artworkElevation by animateDpAsState(
        targetValue = when {
            isSelected && glassConfig.isPaper -> 9.dp
            isSelected -> 14.dp
            isPressed && glassConfig.isPaper -> 7.dp
            isPressed -> 11.dp
            glassConfig.isPaper -> 4.dp
            else -> 8.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "playlist_artwork_elevation"
    )

    Column(
        modifier = modifier
            .zIndex(if (isSelected) 1f else 0f)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
                translationY = cardLiftDp.toPx()
            }
            .width(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
    ) {
        // Square Artwork with frosted border, touch scale, and Spotify Import badge
        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = artworkElevation,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = glassConfig.shadowAmbient,
                    spotColor = if (isSelected || isPressed) glassConfig.accentPrimary.copy(alpha = 0.30f) else glassConfig.shadowSpot
                )
                .clip(RoundedCornerShape(22.dp))
                .background(glassConfig.placeholderBrush)
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    brush = if (isSelected) glassConfig.activePlayingBorderBrush else glassConfig.borderBrush,
                    shape = RoundedCornerShape(22.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.artwork.isNotBlank()) {
                val context = LocalContext.current
                val cacheKey = playlist.id.ifBlank { playlist.artwork }
                val imageRequest = remember(cacheKey, playlist.artwork) {
                    ImageRequest.Builder(context)
                        .data(playlist.artwork)
                        .size(360, 360)
                        .crossfade(true)
                        .memoryCacheKey("${cacheKey}_md")
                        .diskCacheKey(cacheKey)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = artworkScale
                            scaleY = artworkScale
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = artworkScale
                            scaleY = artworkScale
                        }
                        .background(glassConfig.placeholderBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = glassConfig.textSecondary,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            // Spotify Import Badge
            if (playlist.isSpotifyImport) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC10B981))
                        .border(0.8.dp, Color(0x80FFFFFF), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Spotify",
                        style = GlassTypography.labelSmall,
                        color = Color.White,
                        fontSize = 9.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Text metadata with clean padding & vertical spacing (never clipped by artwork corners)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = playlist.name,
                style = GlassTypography.titleMedium,
                color = glassConfig.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            val subtitle = if (playlist.description.isNotBlank() && playlist.description != playlist.name) {
                playlist.description
            } else {
                "${playlist.trackCount} lagu"
            }
            Text(
                text = subtitle,
                style = GlassTypography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                ),
                color = glassConfig.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
