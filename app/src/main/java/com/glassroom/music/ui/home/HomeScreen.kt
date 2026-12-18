package com.glassroom.music.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.R
import com.glassroom.music.domain.model.Playlist
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.components.*
import com.glassroom.music.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onTrackClick: (Track, List<Track>) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onNavigateToSearch: () -> Unit,
    currentPlayingTrack: Track?,
    isPlaying: Boolean,
    onTrackMoreClick: (Track) -> Unit = {},
    onNavigateToOffline: () -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassConfig = LocalGlassConfig.current
    var isPullRefreshing by remember { mutableStateOf(false) }

    val heroSlides = remember(
        uiState.heroPlaylists,
        uiState.madeForYou,
        uiState.popularSongs,
        uiState.trending
    ) {
        val heroGradients = listOf(
            Color(0xFF4F46E5) to Color(0xFF9333EA),
            Color(0xFF0284C7) to Color(0xFF6366F1),
            Color(0xFF0D9488) to Color(0xFF2563EB),
            Color(0xFFDB2777) to Color(0xFF7C3AED),
            Color(0xFFD97706) to Color(0xFFEA580C)
        )
        if (uiState.heroPlaylists.isNotEmpty()) {
            uiState.heroPlaylists.mapIndexed { index, item ->
                val (startColor, endColor) = heroGradients[index % heroGradients.size]
                val coverUrl = item.playlist.artwork.ifBlank {
                    item.tracks.firstOrNull { it.thumbnail.isNotBlank() }?.thumbnail.orEmpty()
                }
                val subtitleText = item.playlist.description.ifBlank {
                    "${item.tracks.size} lagu • Dari Playlist Kamu"
                }
                HeroBannerSlide(
                    id = "playlist_${item.playlist.id}",
                    title = item.playlist.name,
                    subtitle = subtitleText,
                    artworkUrl = coverUrl,
                    accentStart = startColor,
                    accentEnd = endColor,
                    tracks = item.tracks,
                    playlist = item.playlist
                )
            }
        } else {
            buildList {
                if (uiState.madeForYou.isNotEmpty()) {
                    add(
                        HeroBannerSlide(
                            id = "good_vibes",
                            title = "Good Vibes\nOnly",
                            subtitle = "Pilihan lagu terbaik untuk momenmu hari ini.",
                            artworkUrl = uiState.madeForYou.first().thumbnail,
                            accentStart = Color(0xFF4F46E5),
                            accentEnd = Color(0xFF9333EA),
                            tracks = uiState.madeForYou
                        )
                    )
                }
                if (uiState.popularSongs.isNotEmpty()) {
                    add(
                        HeroBannerSlide(
                            id = "popular_mix",
                            title = "Paling Hits\nDi Veloura",
                            subtitle = "Lagu favorit yang paling sering diputar.",
                            artworkUrl = uiState.popularSongs.first().thumbnail,
                            accentStart = Color(0xFF0284C7),
                            accentEnd = Color(0xFF6366F1),
                            tracks = uiState.popularSongs
                        )
                    )
                }
                if (uiState.trending.isNotEmpty()) {
                    add(
                        HeroBannerSlide(
                            id = "trending_mix",
                            title = "Trending\nSekarang",
                            subtitle = "Segarkan suasana dengan rilisan populer.",
                            artworkUrl = uiState.trending.first().thumbnail,
                            accentStart = Color(0xFF0D9488),
                            accentEnd = Color(0xFF2563EB),
                            tracks = uiState.trending
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) {
            isPullRefreshing = false
        }
    }

    PullToRefreshBox(
        isRefreshing = isPullRefreshing && uiState.isLoading,
        onRefresh = {
            isPullRefreshing = true
            viewModel.loadRecommendations()
        },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 150.dp)
        ) {
        // Veloura Branded Header with Crystal Logo Badge
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Glass Encapsulated Logo Badge
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(
                                    elevation = if (glassConfig.isPaper) 4.dp else 8.dp,
                                    shape = RoundedCornerShape(18.dp),
                                    ambientColor = glassConfig.shadowAmbient
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(brush = glassConfig.cardBrush)
                                .border(
                                    width = 1.dp,
                                    brush = glassConfig.borderBrush,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_veloura_symbol),
                                contentDescription = "Veloura Logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }

                        Column {
                            Text(
                                text = "VELOURA",
                                style = GlassTypography.titleLarge.copy(
                                    letterSpacing = 2.4.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = glassConfig.textPrimary
                            )
                            Text(
                                text = uiState.greeting,
                                style = GlassTypography.labelSmall,
                                color = glassConfig.textSecondary
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            icon = Icons.Filled.BarChart,
                            onClick = onNavigateToInsights,
                            contentDescription = "Listening Insights"
                        )
                        GlassIconButton(
                            icon = Icons.Filled.Refresh,
                            onClick = { viewModel.loadRecommendations() },
                            contentDescription = "Segarkan Beranda"
                        )
                    }
                }
            }
        }

        // Prominent Search Bar (Instant Tap to Search Screen)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                GlassSearchBar(
                    placeholder = "Cari lagu, artis, atau album...",
                    readOnly = true,
                    onClick = onNavigateToSearch
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Network Error / Offline Shortcut Banner
        if (uiState.errorMessage != null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = glassConfig.accentPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = uiState.errorMessage ?: "",
                                    style = GlassTypography.bodyMedium,
                                    color = glassConfig.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassButton(
                                    text = "Coba Lagi",
                                    onClick = { viewModel.loadRecommendations() },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassButton(
                                    text = "Buka Lagu Offline",
                                    isPrimary = true,
                                    onClick = onNavigateToOffline,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Featured Hero Mix Banner Carousel (User Playlists -> fallback to recommendations)
        if (heroSlides.isNotEmpty()) {
            item(key = "hero_banner_carousel") {
                HeroMixBannerCarousel(
                    slides = heroSlides,
                    onPlaySlide = { slide ->
                        val first = slide.tracks.firstOrNull()
                        if (first != null) {
                            onTrackClick(first, slide.tracks)
                        }
                    },
                    onCardClick = { slide ->
                        val pl = slide.playlist
                        if (pl != null) {
                            onPlaylistClick(pl)
                        } else {
                            val first = slide.tracks.firstOrNull()
                            if (first != null) {
                                onTrackClick(first, slide.tracks)
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Recently Played Section (Compact Glass Media Tiles with floating Play badge)
        if (uiState.recentlyPlayed.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Baru Diputar",
                    subtitle = "Lanjutkan lagu yang terakhir kamu dengar"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = uiState.recentlyPlayed,
                        key = { index, track -> "recent_${track.id}_$index" }
                    ) { _, track ->
                        GlassMediaTileCard(
                            title = track.title,
                            subtitle = track.artist,
                            artworkUrl = track.thumbnail,
                            cacheKey = track.id,
                            isPlaying = currentPlayingTrack?.id == track.id && isPlaying,
                            onClick = { onTrackClick(track, uiState.recentlyPlayed) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Weekly Listening Insights Preview Card (replaces redundant "Untuk Kamu" row)
        item(key = "home_weekly_insights_card") {
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                HomeListeningInsightsCard(
                    snapshot = uiState.weeklyInsights,
                    onOpenInsights = onNavigateToInsights
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // Popular Songs Grouped Glass Panel
        if (uiState.isLoading || uiState.popularSongs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Lagu Populer",
                    subtitle = "Paling sering diputar di Veloura"
                )
            }
            if (uiState.isLoading && uiState.popularSongs.isEmpty()) {
                items(4) {
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                        GlassSongSkeleton()
                    }
                }
            } else {
                item(key = "popular_grouped_panel") {
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                        GlassGroupedTrackPanel(
                            tracks = uiState.popularSongs.take(6),
                            currentPlayingTrackId = currentPlayingTrack?.id,
                            isPlaying = isPlaying,
                            onTrackClick = { track -> onTrackClick(track, uiState.popularSongs) },
                            onFavoriteClick = { track -> viewModel.toggleFavorite(track) },
                            onMoreClick = { track -> onTrackMoreClick(track) }
                        )
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Your Playlists Section
        if (uiState.userPlaylists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Playlist Kamu",
                    subtitle = "Daftar putar & mix pribadi"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = uiState.userPlaylists,
                        key = { index, playlist -> "user_pl_${playlist.id}_$index" }
                    ) { _, playlist ->
                        GlassPlaylistCard(
                            playlist = playlist,
                            onClick = { onPlaylistClick(playlist) },
                            size = 140.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Imported Playlists (from Spotify)
        if (uiState.importedPlaylists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Playlist Impor",
                    subtitle = "Tersinkron dari koleksi Spotify"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = uiState.importedPlaylists,
                        key = { index, playlist -> "imported_pl_${playlist.id}_$index" }
                    ) { _, playlist ->
                        GlassPlaylistCard(
                            playlist = playlist,
                            onClick = { onPlaylistClick(playlist) },
                            size = 140.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Trending Ranked Section (inspired by Reference Image 2 "Trending Now")
        if (uiState.trending.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Trending Sekarang",
                    subtitle = "Tangga lagu terhangat di Veloura"
                )
            }
            itemsIndexed(
                items = uiState.trending.take(6),
                key = { index, track -> "trending_${track.id}_$index" }
            ) { index, track ->
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    TrendingRankedTrackCard(
                        rank = index + 1,
                        track = track,
                        isPlaying = currentPlayingTrack?.id == track.id && isPlaying,
                        onClick = { onTrackClick(track, uiState.trending) },
                        onMoreClick = { onTrackMoreClick(track) }
                    )
                }
            }
        }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val glassConfig = LocalGlassConfig.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = GlassTypography.headlineMedium.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = glassConfig.textPrimary
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = GlassTypography.labelSmall,
                color = glassConfig.textTertiary,
                fontSize = 12.sp
            )
        }
    }
}
