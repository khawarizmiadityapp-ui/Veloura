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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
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
import com.glassroom.music.domain.model.Playlist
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
    val tracks: List<Track>,
    val playlist: Playlist? = null
)

@Immutable
data class ExploreCategoryItem(
    val title: String,
    val subtitle: String,
    val query: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector,
    val isWideBanner: Boolean = false
)

@Immutable
data class ExploreMoodItem(
    val title: String,
    val subtitle: String,
    val query: String,
    val icon: ImageVector,
    val tint: Color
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
    onCardClick: (HeroBannerSlide) -> Unit = onPlaySlide,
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
                        onClick = { onCardClick(slide) }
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
            ExploreCategoryItem(
                title = "Pop",
                subtitle = "Hits & Tangga Lagu",
                query = "Pop Hits",
                startColor = Color(0xFFD946EF),
                endColor = Color(0xFF7E22CE),
                icon = Icons.Filled.MusicNote
            ),
            ExploreCategoryItem(
                title = "Electronic",
                subtitle = "Synth & Beat",
                query = "Electronic EDM",
                startColor = Color(0xFF06B6D4),
                endColor = Color(0xFF1D4ED8),
                icon = Icons.Filled.Bolt
            )
        )
    }
    val featuredBanner = remember {
        ExploreCategoryItem(
            title = "ROCK ANTHEMS",
            subtitle = "Gitar keras & energi klasik sepanjang masa",
            query = "Rock Anthems",
            startColor = Color(0xFFDC2626),
            endColor = Color(0xFFD97706),
            icon = Icons.Filled.Whatshot,
            isWideBanner = true
        )
    }
    val bottomPair = remember {
        listOf(
            ExploreCategoryItem(
                title = "Hip-Hop",
                subtitle = "Urban & Rap",
                query = "Hip Hop Hits",
                startColor = Color(0xFFEAB308),
                endColor = Color(0xFFC2410C),
                icon = Icons.Filled.Headphones
            ),
            ExploreCategoryItem(
                title = "Indie",
                subtitle = "Chill & Senja",
                query = "Indie Chill",
                startColor = Color(0xFF10B981),
                endColor = Color(0xFF0F766E),
                icon = Icons.Filled.Album
            )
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
                        .height(112.dp)
                )
            }
        }

        ExploreCategoryTile(
            item = featuredBanner,
            onClick = { onSelectCategory(featuredBanner.query) },
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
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
                        .height(112.dp)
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
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 5.dp,
                shape = shape,
                ambientColor = item.endColor.copy(alpha = 0.25f),
                spotColor = item.startColor.copy(alpha = 0.30f)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(item.startColor, item.endColor)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.32f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // Soft decorative glass highlight orb
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 18.dp, y = (-18).dp)
                .size(88.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
        )

        // Tilted subtle watermark icon for visual depth
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (item.isWideBanner) 0.28f else 0.22f),
            modifier = Modifier
                .align(if (item.isWideBanner) Alignment.CenterEnd else Alignment.TopEnd)
                .padding(end = 14.dp, top = if (item.isWideBanner) 0.dp else 12.dp)
                .size(if (item.isWideBanner) 52.dp else 44.dp)
                .graphicsLayer {
                    rotationZ = if (item.isWideBanner) -8f else 14f
                }
        )

        if (item.isWideBanner) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    text = item.title,
                    style = GlassTypography.titleMedium.copy(
                        fontSize = 17.sp,
                        letterSpacing = 0.9.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = GlassTypography.labelSmall.copy(fontSize = 11.5.sp),
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            // Crisp top-left glass icon badge + bottom-left editorial title & subtitle
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 12.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, end = 12.dp, bottom = 12.dp)
            ) {
                Text(
                    text = item.title,
                    style = GlassTypography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = item.subtitle,
                    style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact 2x2 Frosted Glass Mood & Activity Cards for Explore/Search screen.
 */
@Composable
fun ExploreMoodCardsGrid(
    onSelectMood: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val moods = remember {
        listOf(
            ExploreMoodItem("Santai Malam", "Lo-Fi & Soft", "Late Night Chill", Icons.Filled.NightlightRound, Color(0xFF8B5CF6)),
            ExploreMoodItem("Fokus Kerja", "Instrumental", "Focus Study Beats", Icons.AutoMirrored.Filled.MenuBook, Color(0xFF0EA5E9)),
            ExploreMoodItem("Olahraga", "Energi Tinggi", "Workout Pump Up", Icons.Filled.FitnessCenter, Color(0xFFEF4444)),
            ExploreMoodItem("Perjalanan", "Roadtrip Vibes", "Road Trip Songs", Icons.Filled.DirectionsCar, Color(0xFF10B981))
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        moods.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { mood ->
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        elevation = 2.dp,
                        onClick = { onSelectMood(mood.query) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(mood.tint.copy(alpha = if (glassConfig.isDark) 0.24f else 0.14f))
                                    .border(0.8.dp, mood.tint.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = mood.icon,
                                    contentDescription = null,
                                    tint = mood.tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mood.title,
                                    style = GlassTypography.titleMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = glassConfig.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mood.subtitle,
                                    style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = glassConfig.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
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

/**
 * Compact Weekly Listening Insights Preview Card for HomeScreen.
 * Replaces redundant recommendation rows with a genuinely personal local-analytics summary.
 */
@Composable
fun HomeListeningInsightsCard(
    snapshot: com.glassroom.music.domain.model.ListeningInsightsSnapshot,
    onOpenInsights: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val topTrack = snapshot.topTracks.firstOrNull()
    val totalListeningText = remember(snapshot.overview.totalListeningMs) {
        val totalSec = (snapshot.overview.totalListeningMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        when {
            hours > 0L -> "${hours}j ${mins}m"
            mins > 0L -> "${mins}m"
            else -> "${secs}d"
        }
    }

    GlassCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 3.dp,
        onClick = onOpenInsights,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(glassConfig.accentPrimary.copy(alpha = if (glassConfig.isDark) 0.22f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = glassConfig.accentPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Listening Insights",
                            style = GlassTypography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = glassConfig.textPrimary
                        )
                        Text(
                            text = "Ringkasan 7 hari terakhir",
                            style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                            color = glassConfig.textSecondary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Detail",
                        style = GlassTypography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = glassConfig.accentPrimary
                    )
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = glassConfig.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Compact inline metrics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(glassConfig.inactiveTrackColor.copy(alpha = if (glassConfig.isDark) 0.28f else 0.35f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = glassConfig.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = totalListeningText,
                            style = GlassTypography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = glassConfig.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Waktu dengar",
                            style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                            color = glassConfig.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(glassConfig.inactiveTrackColor.copy(alpha = if (glassConfig.isDark) 0.28f else 0.35f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = glassConfig.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "${snapshot.overview.totalQualifiedPlays} putar",
                            style = GlassTypography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = glassConfig.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "${snapshot.overview.uniqueTracks} lagu unik",
                            style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                            color = glassConfig.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (topTrack != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val thumbReq = remember(topTrack.trackId, topTrack.artworkUri) {
                    if (topTrack.artworkUri.isNotBlank()) {
                        ImageRequest.Builder(context)
                            .data(topTrack.artworkUri)
                            .size(112, 112)
                            .crossfade(true)
                            .memoryCacheKey("${topTrack.trackId}_ins")
                            .build()
                    } else null
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glassConfig.activePillBg)
                        .border(0.8.dp, glassConfig.borderSubtle, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(glassConfig.placeholderBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbReq != null) {
                            AsyncImage(
                                model = thumbReq,
                                contentDescription = topTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = glassConfig.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lagu Teratasmu Minggu Ini",
                            style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                            color = glassConfig.accentPrimary
                        )
                        Text(
                            text = "${topTrack.title} • ${topTrack.artist}",
                            style = GlassTypography.bodyMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = glassConfig.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${topTrack.playCount}x",
                        style = GlassTypography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = glassConfig.accentPrimary
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Putar musik untuk mulai melihat statistik dengarmu secara lokal di perangkat ini.",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary
                )
            }
        }
    }
}
