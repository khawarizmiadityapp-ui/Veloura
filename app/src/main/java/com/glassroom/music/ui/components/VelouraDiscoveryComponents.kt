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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig

@Immutable
data class HeroBannerSlide(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String,
    val accentStart: Color,
    val accentEnd: Color,
    val tracks: List<Track>
)

@Immutable
data class ExploreCategoryItem(
    val title: String,
    val query: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector? = null,
    val isWideBanner: Boolean = false
)

/**
 * Hero Mix Carousel (inspired by Reference Image 1 top banner):
 * Full-width glass pager with atmospheric artwork on the right, readable gradient scrim,
 * editorial title & subtitle, tactile pill "Putar Sekarang" button, and dot indicators.
 */
@Composable
fun HeroMixBannerCarousel(
    slides: List<HeroBannerSlide>,
    onPlaySlide: (HeroBannerSlide) -> Unit,
    modifier: Modifier = Modifier
) {
    if (slides.isEmpty()) return
    val glassConfig = LocalGlassConfig.current
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 0.985f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "hero_card_scale"
            )
            val shape = RoundedCornerShape(26.dp)

            val imageRequest = remember(slide.id, slide.artworkUrl) {
                if (slide.artworkUrl.isNotBlank()) {
                    ImageRequest.Builder(context)
                        .data(slide.artworkUrl)
                        .size(512, 360)
                        .crossfade(true)
                        .memoryCacheKey("hero_${slide.id}")
                        .build()
                } else {
                    null
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(
                        elevation = if (glassConfig.isPaper) 4.dp else 10.dp,
                        shape = shape,
                        ambientColor = glassConfig.shadowAmbient,
                        spotColor = slide.accentStart.copy(alpha = 0.25f)
                    )
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(slide.accentStart, slide.accentEnd)
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.30f), shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onPlaySlide(slide) }
                    )
            ) {
                // Atmospheric artwork blend on the right half
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = slide.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .fillMaxWidth(0.62f)
                    )
                }

                // Directional scrim so left typography is always ultra-crisp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to slide.accentStart.copy(alpha = 0.96f),
                                0.46f to slide.accentStart.copy(alpha = 0.88f),
                                0.72f to slide.accentEnd.copy(alpha = 0.38f),
                                1.0f to Color.Black.copy(alpha = 0.18f)
                            )
                        )
                )

                // Editorial Text + Tactile Play Pill
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.66f)
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = slide.title,
                        style = GlassTypography.headlineMedium.copy(
                            fontSize = 21.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = slide.subtitle,
                        style = GlassTypography.bodyMedium.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        ),
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Crisp white pill Play Now button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.94f))
                            .clickable(onClick = { onPlaySlide(slide) })
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF141824),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Putar Sekarang",
                            style = GlassTypography.labelLarge.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFF141824)
                        )
                    }
                }

                // Subtle pager dots inside bottom center
                if (slides.size > 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(slides.size) { idx ->
                            val isSelected = pagerState.currentPage == idx
                            val dotWidth by animateDpAsState(
                                targetValue = if (isSelected) 16.dp else 6.dp,
                                animationSpec = spring(dampingRatio = 0.8f),
                                label = "hero_dot_w"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) Color.White else Color.White.copy(alpha = 0.42f)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Frosted Media Tile (inspired by Reference Image 1 "Recently Played"):
 * Rounded glass tile with artwork on top, floating white circular Play badge,
 * and clean 2-line metadata footer.
 */
@Composable
fun GlassMediaTileCard(
    title: String,
    subtitle: String,
    artworkUrl: String,
    cacheKey: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    width: Dp = 124.dp
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "media_tile_scale"
    )
    val artScale by animateFloatAsState(
        targetValue = if (isPressed) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "media_tile_art_scale"
    )
    val shape = RoundedCornerShape(20.dp)

    val imageRequest = remember(cacheKey, artworkUrl) {
        if (artworkUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(artworkUrl)
                .size(280, 280)
                .crossfade(true)
                .memoryCacheKey("${cacheKey}_tile")
                .diskCacheKey(cacheKey)
                .build()
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .width(width)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .shadow(
                elevation = if (glassConfig.isPaper) 2.dp else 6.dp,
                shape = shape,
                ambientColor = glassConfig.shadowAmbient
            )
            .clip(shape)
            .background(brush = if (isPlaying) glassConfig.activePlayingCardBrush else glassConfig.cardBrush)
            .border(
                width = if (isPlaying) 1.2.dp else 1.dp,
                brush = if (isPlaying) glassConfig.activePlayingBorderBrush else glassConfig.borderBrush,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(glassConfig.placeholderBrush),
            contentAlignment = Alignment.Center
        ) {
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = glassConfig.textSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Floating crisp white Play/Equalizer circle badge at bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                    contentDescription = "Putar",
                    tint = Color(0xFF141824),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            style = GlassTypography.titleMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (isPlaying) glassConfig.accentPrimary else glassConfig.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 3.dp)
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = subtitle,
            style = GlassTypography.labelSmall.copy(fontSize = 11.sp),
            color = glassConfig.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
        )
    }
}

/**
 * Grouped Glass Track Panel (inspired by Reference Image 1 "Recommended for you"):
 * Houses multiple tracks inside one unified translucent glass card with crisp dividers,
 * favorite heart, and circular Play button on the right.
 */
@Composable
fun GlassGroupedTrackPanel(
    tracks: List<Track>,
    currentPlayingTrackId: String?,
    isPlaying: Boolean,
    onTrackClick: (Track) -> Unit,
    onFavoriteClick: (Track) -> Unit,
    onMoreClick: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (tracks.isEmpty()) return
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current

    GlassCard(
        shape = RoundedCornerShape(24.dp),
        elevation = 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            tracks.forEachIndexed { index, track ->
                val isTrackPlaying = currentPlayingTrackId == track.id && isPlaying
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val artScale by animateFloatAsState(
                    targetValue = if (isPressed) 1.07f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f),
                    label = "grouped_row_art"
                )
                val cacheKey = track.id.ifBlank { track.thumbnail }
                val imageRequest = remember(cacheKey, track.thumbnail) {
                    if (track.thumbnail.isNotBlank()) {
                        ImageRequest.Builder(context)
                            .data(track.thumbnail)
                            .size(160, 160)
                            .crossfade(true)
                            .memoryCacheKey("${cacheKey}_sm")
                            .diskCacheKey(cacheKey)
                            .build()
                    } else {
                        null
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onTrackClick(track) }
                        )
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                            }
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(glassConfig.placeholderBrush)
                            .border(0.8.dp, glassConfig.borderBrush, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (imageRequest != null) {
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
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = GlassTypography.titleMedium.copy(fontSize = 14.5.sp),
                            color = if (isTrackPlaying) glassConfig.accentPrimary else glassConfig.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            style = GlassTypography.bodyMedium.copy(fontSize = 12.sp),
                            color = glassConfig.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onFavoriteClick(track) }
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

                    Spacer(modifier = Modifier.width(6.dp))

                    // Circular Play Button
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (isTrackPlaying) glassConfig.accentPrimary
                                else glassConfig.activePillBg
                            )
                            .border(0.8.dp, glassConfig.borderBrush, CircleShape)
                            .clickable { onTrackClick(track) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isTrackPlaying) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                            contentDescription = "Putar",
                            tint = if (isTrackPlaying) Color.White else glassConfig.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (onMoreClick != null) {
                        Spacer(modifier = Modifier.width(2.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onMoreClick(track) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Opsi",
                                tint = glassConfig.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (index < tracks.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(0.8.dp)
                            .background(glassConfig.borderSubtle)
                    )
                }
            }
        }
    }
}

/**
 * Explore Browse Categories Bento Grid (inspired by Reference Image 2):
 * 2-column vibrant glass gradient tiles + full-width horizontal featured category banner.
 */
@Composable
fun ExploreCategoryBentoGrid(
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val topPair = remember {
        listOf(
            ExploreCategoryItem("Pop", "Pop Hits", Color(0xFFD946EF), Color(0xFF7E22CE)),
            ExploreCategoryItem("Electronic", "Electronic EDM", Color(0xFF06B6D4), Color(0xFF1D4ED8))
        )
    }
    val featuredBanner = remember {
        ExploreCategoryItem(
            title = "ROCK ANTHEMS",
            query = "Rock Anthems",
            startColor = Color(0xFFDC2626),
            endColor = Color(0xFFD97706),
            icon = Icons.Filled.Whatshot,
            isWideBanner = true
        )
    }
    val bottomPair = remember {
        listOf(
            ExploreCategoryItem("Hip-Hop", "Hip Hop Hits", Color(0xFFEAB308), Color(0xFFC2410C)),
            ExploreCategoryItem("Indie", "Indie Chill", Color(0xFF10B981), Color(0xFF0F766E))
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            topPair.forEach { cat ->
                ExploreCategoryTile(
                    item = cat,
                    onClick = { onSelectCategory(cat.query) },
                    modifier = Modifier
                        .weight(1f)
                        .height(108.dp)
                )
            }
        }

        ExploreCategoryTile(
            item = featuredBanner,
            onClick = { onSelectCategory(featuredBanner.query) },
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            bottomPair.forEach { cat ->
                ExploreCategoryTile(
                    item = cat,
                    onClick = { onSelectCategory(cat.query) },
                    modifier = Modifier
                        .weight(1f)
                        .height(108.dp)
                )
            }
        }
    }
}

@Composable
private fun ExploreCategoryTile(
    item: ExploreCategoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "explore_cat_scale"
    )
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(item.startColor, item.endColor)
                )
            )
            .border(0.9.dp, Color.White.copy(alpha = 0.26f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (item.isWideBanner) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.title,
                    style = GlassTypography.titleMedium.copy(
                        fontSize = 16.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White
                )
                Icon(
                    imageVector = item.icon ?: Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            Text(
                text = item.title,
                style = GlassTypography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
    }
}

/**
 * Ranked Trending Track Pill (inspired by Reference Image 2 "Trending Now"):
 * Clean frosted glass row with circular artwork, title, artist, subtle #rank badge, and options.
 */
@Composable
fun TrendingRankedTrackCard(
    rank: Int,
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val cacheKey = track.id.ifBlank { track.thumbnail }
    val imageRequest = remember(cacheKey, track.thumbnail) {
        if (track.thumbnail.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(track.thumbnail)
                .size(144, 144)
                .crossfade(true)
                .memoryCacheKey("${cacheKey}_sm")
                .diskCacheKey(cacheKey)
                .build()
        } else {
            null
        }
    }

    GlassCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 2.dp,
        isSelected = isPlaying,
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(glassConfig.placeholderBrush)
                    .border(0.8.dp, glassConfig.borderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (imageRequest != null) {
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
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = GlassTypography.titleMedium.copy(fontSize = 14.5.sp),
                    color = if (isPlaying) glassConfig.accentPrimary else glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "#$rank",
                style = GlassTypography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = glassConfig.accentPrimary
            )

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Opsi",
                    tint = glassConfig.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
