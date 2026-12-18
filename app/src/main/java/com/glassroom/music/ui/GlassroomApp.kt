package com.glassroom.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.glassroom.music.GlassroomApplication
import com.glassroom.music.domain.model.Track
import com.glassroom.music.ui.components.GlassBottomBar
import com.glassroom.music.ui.components.GlassMiniPlayer
import com.glassroom.music.ui.components.LocalDownloadedTrackIds
import com.glassroom.music.ui.components.LocalDownloadingTrackIds
import com.glassroom.music.ui.components.TrackOptionsSheet
import com.glassroom.music.ui.components.shareTrack
import com.glassroom.music.ui.home.HomeScreen
import com.glassroom.music.ui.home.HomeViewModel
import com.glassroom.music.ui.insights.ListeningInsightsScreen
import com.glassroom.music.ui.insights.ListeningInsightsViewModel
import com.glassroom.music.ui.library.LibraryScreen
import com.glassroom.music.ui.library.LibraryViewModel
import com.glassroom.music.ui.navigation.Screen
import com.glassroom.music.ui.player.FullPlayerScreen
import com.glassroom.music.ui.playlist.PlaylistDetailScreen
import com.glassroom.music.ui.playlist.PlaylistViewModel
import com.glassroom.music.ui.playlist.PlaylistsScreen
import com.glassroom.music.ui.playlist.SmartPlaylistDetailScreen
import com.glassroom.music.ui.search.SearchScreen
import com.glassroom.music.ui.search.SearchViewModel
import com.glassroom.music.ui.settings.SettingsScreen
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GlassroomApp(
    app: GlassroomApplication,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Home.route

    val playerManager = app.container.playerManager
    val currentTrack by playerManager.currentTrack.collectAsState()
    val isPlaying by playerManager.isPlaying.collectAsState()
    val isLoading by playerManager.isLoading.collectAsState()
    val playbackError by playerManager.playbackError.collectAsState()

    var isFullPlayerExpanded by remember { mutableStateOf(false) }

    // Intercept back button when Full Player is expanded
    BackHandler(enabled = isFullPlayerExpanded) {
        isFullPlayerExpanded = false
    }

    val coroutineScope = rememberCoroutineScope()
    val glassConfig = LocalGlassConfig.current
    val isCurrentFavorite by (currentTrack?.let {
        app.container.playlistRepository.isFavorite(it.id)
    } ?: kotlinx.coroutines.flow.flowOf(false)).collectAsState(initial = false)

    val allPlaylists by app.container.playlistRepository.getAllPlaylists()
        .collectAsState(initial = emptyList())
    val downloadedIds by app.container.offlineAudioManager.downloadedTrackIds.collectAsState()
    val downloadingIds by app.container.offlineAudioManager.downloadingTrackIds.collectAsState()
    var selectedTrackOptions by remember { mutableStateOf<Pair<Track, String?>?>(null) }
    var existingPlaylistIdsForTrack by remember { mutableStateOf<Set<String>>(emptySet()) }
    var actionFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var pendingLibraryTab by remember { mutableStateOf<String?>(null) }
    var pendingSearchQuery by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun navigateToTopLevelRoute(route: String) {
        if (route == Screen.Home.route) {
            val popped = navController.popBackStack(Screen.Home.route, inclusive = false)
            if (!popped) {
                navController.navigate(Screen.Home.route) {
                    popUpTo(navController.graph.startDestinationId) { inclusive = true }
                    launchSingleTop = true
                }
            }
            return
        }
        navController.navigate(route) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToOfflineLibrary() {
        pendingLibraryTab = "Offline"
        navigateToTopLevelRoute(Screen.Library.route)
    }

    fun navigateToArtistSearch(artistName: String) {
        val clean = artistName.trim()
        if (clean.isBlank()) return
        isFullPlayerExpanded = false
        pendingSearchQuery = clean
        navigateToTopLevelRoute(Screen.Search.route)
    }

    fun handleToggleOfflineDownload(track: Track) {
        if (track.id in downloadingIds) {
            actionFeedbackMessage = "Sedang mengunduh ${track.title}..."
            return
        }
        coroutineScope.launch {
            if (track.id in downloadedIds) {
                app.container.offlineAudioManager.deleteOfflineTrack(track.id)
                actionFeedbackMessage = "Unduhan offline dihapus"
            } else {
                actionFeedbackMessage = "Mengunduh \"${track.title}\"..."
                val result = app.container.offlineAudioManager.downloadTrack(
                    track = track,
                    musicRepository = app.container.musicRepository
                )
                actionFeedbackMessage = if (result.isSuccess) {
                    "\"${track.title}\" tersimpan untuk offline"
                } else {
                    "Gagal mengunduh: ${result.exceptionOrNull()?.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    LaunchedEffect(selectedTrackOptions) {
        existingPlaylistIdsForTrack = selectedTrackOptions?.first?.let { track ->
            app.container.playlistRepository.getPlaylistIdsContainingTrack(track.id)
        } ?: emptySet()
    }

    LaunchedEffect(actionFeedbackMessage) {
        if (actionFeedbackMessage != null) {
            delay(2400L)
            actionFeedbackMessage = null
        }
    }

    LaunchedEffect(playbackError, isFullPlayerExpanded) {
        if (playbackError != null && !isFullPlayerExpanded) {
            delay(4500L)
            playerManager.clearPlaybackError()
        }
    }

    CompositionLocalProvider(
        LocalDownloadedTrackIds provides downloadedIds,
        LocalDownloadingTrackIds provides downloadingIds
    ) {
        SharedTransitionLayout(
            modifier = modifier.fillMaxSize()
        ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // Atmospheric ambient backdrop for authentic optical glass refraction
            com.glassroom.music.ui.components.VelouraBackdrop(
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                isFullPlayer = isFullPlayerExpanded,
                isActive = !isFullPlayerExpanded
            )

            // Main Navigation Content with directional tab-aware transitions
            fun tabIndexForRoute(route: String?): Int = when (route) {
                Screen.Home.route -> 0
                Screen.Search.route -> 1
                Screen.Library.route -> 2
                Screen.Playlists.route -> 3
                Screen.Settings.route -> 4
                else -> -1
            }

            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    val fromIdx = tabIndexForRoute(initialState.destination.route)
                    val toIdx = tabIndexForRoute(targetState.destination.route)
                    val dir = if (fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx) -1 else 1
                    slideInHorizontally(
                        initialOffsetX = { dir * (it / 7) },
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
                    ) + scaleIn(
                        initialScale = 0.985f,
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(210))
                },
                exitTransition = {
                    val fromIdx = tabIndexForRoute(initialState.destination.route)
                    val toIdx = tabIndexForRoute(targetState.destination.route)
                    val dir = if (fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx) 1 else -1
                    slideOutHorizontally(
                        targetOffsetX = { dir * (it / 7) },
                        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(170))
                },
                popEnterTransition = {
                    slideInHorizontally(
                        initialOffsetX = { -it / 6 },
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) + scaleIn(
                        initialScale = 0.985f,
                        animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutHorizontally(
                        targetOffsetX = { it / 6 },
                        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(170))
                }
            ) {
                composable(Screen.Home.route) {
                    val homeViewModel: HomeViewModel = viewModel {
                        HomeViewModel(
                            app.container.musicRepository,
                            app.container.playlistRepository,
                            app.container.listeningInsightsRepository
                        )
                    }
                    HomeScreen(
                        viewModel = homeViewModel,
                        onTrackClick = { track, queue ->
                            playerManager.playTrack(track, queue)
                        },
                        onPlaylistClick = { playlist ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(playlist.id))
                        },
                        onNavigateToSearch = {
                            navigateToTopLevelRoute(Screen.Search.route)
                        },
                        currentPlayingTrack = currentTrack,
                        isPlaying = isPlaying,
                        onTrackMoreClick = { track ->
                            selectedTrackOptions = track to null
                        },
                        onNavigateToOffline = ::navigateToOfflineLibrary,
                        onNavigateToInsights = {
                            navController.navigate(Screen.ListeningInsights.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Screen.Search.route) {
                    val searchViewModel: SearchViewModel = viewModel {
                        SearchViewModel(
                            app.container.musicRepository,
                            app.container.playlistRepository,
                            app.container.preferencesManager
                        )
                    }
                    SearchScreen(
                        viewModel = searchViewModel,
                        onTrackClick = { track, queue ->
                            playerManager.playTrack(track, queue)
                        },
                        currentPlayingTrack = currentTrack,
                        isPlaying = isPlaying,
                        onTrackMoreClick = { track ->
                            selectedTrackOptions = track to null
                        },
                        onPlaylistClick = { playlist ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(playlist.id))
                        },
                        requestedQuery = pendingSearchQuery,
                        onRequestedQueryConsumed = { pendingSearchQuery = null }
                    )
                }

                composable(Screen.Library.route) {
                    val libraryViewModel: LibraryViewModel = viewModel {
                        LibraryViewModel(
                            app.container.playlistRepository,
                            app.container.offlineAudioManager
                        )
                    }
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        onTrackClick = { track, queue ->
                            playerManager.playTrack(track, queue)
                        },
                        onPlaylistClick = { playlist ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(playlist.id))
                        },
                        currentPlayingTrack = currentTrack,
                        isPlaying = isPlaying,
                        onTrackMoreClick = { track ->
                            selectedTrackOptions = track to null
                        },
                        requestedTab = pendingLibraryTab,
                        onRequestedTabConsumed = { pendingLibraryTab = null },
                        onNavigateToInsights = {
                            navController.navigate(Screen.ListeningInsights.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Screen.Playlists.route) {
                    val playlistViewModel: PlaylistViewModel = viewModel {
                        PlaylistViewModel(app.container.playlistRepository, app.container.musicRepository)
                    }
                    PlaylistsScreen(
                        viewModel = playlistViewModel,
                        onPlaylistClick = { playlist ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(playlist.id))
                        },
                        insightsRepository = app.container.listeningInsightsRepository,
                        onSmartPlaylistClick = { smartType ->
                            navController.navigate(Screen.SmartPlaylistDetail.createRoute(smartType.id))
                        }
                    )
                }

                composable(
                    route = Screen.SmartPlaylistDetail.route,
                    arguments = listOf(navArgument("smartId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val smartId = backStackEntry.arguments?.getString("smartId") ?: ""
                    SmartPlaylistDetailScreen(
                        smartPlaylistId = smartId,
                        insightsRepository = app.container.listeningInsightsRepository,
                        playlistRepository = app.container.playlistRepository,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { track, queue ->
                            playerManager.playTrack(track, queue)
                        },
                        onPlayAll = { tracks ->
                            playerManager.playQueue(tracks)
                        },
                        currentPlayingTrack = currentTrack,
                        isPlaying = isPlaying,
                        onTrackMoreClick = { track ->
                            selectedTrackOptions = track to null
                        }
                    )
                }

                composable(
                    route = Screen.PlaylistDetail.route,
                    arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val playlistId = backStackEntry.arguments?.getString("playlistId") ?: ""
                    PlaylistDetailScreen(
                        playlistId = playlistId,
                        playlistRepository = app.container.playlistRepository,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { track, queue ->
                            playerManager.playTrack(track, queue)
                        },
                        onPlayAll = { tracks ->
                            playerManager.playQueue(tracks)
                        },
                        currentPlayingTrack = currentTrack,
                        isPlaying = isPlaying,
                        onTrackMoreClick = { track ->
                            selectedTrackOptions = track to playlistId
                        },
                        musicRepository = app.container.musicRepository,
                        offlineAudioManager = app.container.offlineAudioManager,
                        onShowMessage = { msg ->
                            actionFeedbackMessage = msg
                        }
                    )
                }

                composable(Screen.Settings.route) {
                    SettingsScreen(
                        preferencesManager = app.container.preferencesManager,
                        offlineAudioManager = app.container.offlineAudioManager,
                        equalizerController = playerManager.equalizerController,
                        localBackupManager = app.container.localBackupManager,
                        onOpenOfflineLibrary = ::navigateToOfflineLibrary,
                        onShowMessage = { msg ->
                            actionFeedbackMessage = msg
                        }
                    )
                }

                composable(Screen.ListeningInsights.route) {
                    val insightsViewModel: ListeningInsightsViewModel = viewModel {
                        ListeningInsightsViewModel(app.container.listeningInsightsRepository)
                    }
                    ListeningInsightsScreen(
                        viewModel = insightsViewModel,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { track, queue ->
                            playerManager.playTrack(track, queue)
                        }
                    )
                }
            }

            // Floating Bottom Controls: MiniPlayer + BottomBar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Floating MiniPlayer (Visible when track is loaded and FullPlayer is collapsed)
                // When expanding, in-place fade-out keeps coordinates steady for Shared Element artwork travel
                AnimatedVisibility(
                    visible = currentTrack != null && !isFullPlayerExpanded,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 380f)
                    ) + fadeIn(tween(220)),
                    exit = scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(170, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(160))
                ) {
                    currentTrack?.let { track ->
                        GlassMiniPlayer(
                            track = track,
                            isPlaying = isPlaying,
                            currentPositionFlow = playerManager.currentPosition,
                            durationFlow = playerManager.duration,
                            isLoading = isLoading,
                            onPlayPause = { playerManager.togglePlayPause() },
                            onNext = { playerManager.skipNext() },
                            onPrevious = { playerManager.skipPrevious() },
                            onClick = { isFullPlayerExpanded = true },
                            onSwipeUp = { isFullPlayerExpanded = true },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedVisibility
                        )
                    }
                }

                // Glass Bottom Bar (Visible on top-level tabs when player is collapsed)
                val showBottomBar = currentRoute in listOf(
                    Screen.Home.route,
                    Screen.Search.route,
                    Screen.Library.route,
                    Screen.Playlists.route,
                    Screen.Settings.route
                )
                AnimatedVisibility(
                    visible = showBottomBar && !isFullPlayerExpanded,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(160))
                ) {
                    GlassBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = ::navigateToTopLevelRoute
                    )
                }
            }

            // Animated Full Screen Music Player Overlay with Shared Element & fluid expansion
            AnimatedVisibility(
                visible = isFullPlayerExpanded,
                enter = slideInVertically(
                    initialOffsetY = { (it * 0.22f).toInt() },
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f)
                ) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                ) + fadeIn(tween(220)),
                exit = slideOutVertically(
                    targetOffsetY = { (it * 0.28f).toInt() },
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f)
                ) + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = tween(190, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(190))
            ) {
                FullPlayerScreen(
                    playerManager = playerManager,
                    isFavorite = isCurrentFavorite,
                    onToggleFavorite = {
                        currentTrack?.let { t ->
                            coroutineScope.launch {
                                app.container.playlistRepository.toggleFavorite(t)
                            }
                        }
                    },
                    onCollapse = { isFullPlayerExpanded = false },
                    onMoreOptions = { track ->
                        selectedTrackOptions = track to null
                    },
                    isTrackDownloaded = currentTrack?.id in downloadedIds,
                    isTrackDownloading = currentTrack?.id in downloadingIds,
                    onToggleOfflineDownload = { track ->
                        handleToggleOfflineDownload(track)
                    },
                    onArtistClick = ::navigateToArtistSearch,
                    onShareTrack = { track -> shareTrack(context, track) },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@AnimatedVisibility
                )
            }

            // Playback error pill when user is outside FullPlayer
            AnimatedVisibility(
                visible = playbackError != null && !isFullPlayerExpanded,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        horizontal = 24.dp,
                        vertical = if (currentTrack != null) 160.dp else 92.dp
                    )
            ) {
                playbackError?.let { errMsg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(20.dp),
                                ambientColor = glassConfig.shadowAmbient,
                                spotColor = glassConfig.shadowSpot
                            )
                            .clip(RoundedCornerShape(20.dp))
                            .background(brush = glassConfig.miniPlayerBrush)
                            .border(1.dp, androidx.compose.ui.graphics.Color(0x66F43F5E), RoundedCornerShape(20.dp))
                            .clickable { playerManager.clearPlaybackError() }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color(0xFFF43F5E),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = errMsg,
                            style = GlassTypography.labelSmall,
                            color = glassConfig.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Action confirmation feedback pill
            AnimatedVisibility(
                visible = actionFeedbackMessage != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        horizontal = 24.dp,
                        vertical = when {
                            isFullPlayerExpanded -> 24.dp
                            currentTrack != null -> 160.dp
                            else -> 92.dp
                        }
                    )
            ) {
                actionFeedbackMessage?.let { msg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(20.dp),
                                ambientColor = glassConfig.shadowAmbient,
                                spotColor = glassConfig.shadowSpot
                            )
                            .clip(RoundedCornerShape(20.dp))
                            .background(brush = glassConfig.miniPlayerBrush)
                            .border(1.dp, glassConfig.borderBrush, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = glassConfig.accentSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = msg,
                            style = GlassTypography.labelLarge,
                            color = glassConfig.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Shared Track Options & Add-to-Playlist Bottom Sheet
            selectedTrackOptions?.let { (selectedTrack, sourcePlaylistId) ->
                val isSelectedFavorite by app.container.playlistRepository
                    .isFavorite(selectedTrack.id)
                    .collectAsState(initial = selectedTrack.isFavorite)

                TrackOptionsSheet(
                    track = selectedTrack,
                    playlists = allPlaylists,
                    existingPlaylistIds = existingPlaylistIdsForTrack,
                    isFavorite = isSelectedFavorite,
                    sourcePlaylistId = sourcePlaylistId,
                    isDownloaded = selectedTrack.id in downloadedIds,
                    isDownloading = selectedTrack.id in downloadingIds,
                    onToggleOfflineDownload = {
                        handleToggleOfflineDownload(selectedTrack)
                    },
                    onShareTrack = { shareTrack(context, selectedTrack) },
                    onAddToPlaylist = { targetPlaylist ->
                        coroutineScope.launch {
                            app.container.playlistRepository.addTrackToPlaylist(targetPlaylist.id, selectedTrack)
                            actionFeedbackMessage = if (targetPlaylist.id in existingPlaylistIdsForTrack) {
                                "\"${selectedTrack.title}\" sudah ada di ${targetPlaylist.name}"
                            } else {
                                "Ditambahkan ke ${targetPlaylist.name}"
                            }
                        }
                    },
                    onCreatePlaylistAndAdd = { name, description ->
                        coroutineScope.launch {
                            val created = app.container.playlistRepository.createPlaylist(
                                name = name,
                                description = description,
                                source = "local",
                                artwork = selectedTrack.thumbnail
                            )
                            app.container.playlistRepository.addTrackToPlaylist(created.id, selectedTrack)
                            actionFeedbackMessage = "Playlist \"$name\" dibuat & lagu ditambahkan"
                        }
                    },
                    onPlayNext = {
                        playerManager.playNext(selectedTrack)
                        actionFeedbackMessage = "Akan diputar berikutnya"
                    },
                    onAddToQueue = {
                        playerManager.addToQueue(selectedTrack)
                        actionFeedbackMessage = "Ditambahkan ke antrean"
                    },
                    onToggleFavorite = {
                        coroutineScope.launch {
                            val nowFav = app.container.playlistRepository.toggleFavorite(selectedTrack)
                            actionFeedbackMessage = if (nowFav) "Ditambahkan ke Favorit" else "Dihapus dari Favorit"
                        }
                    },
                    onRemoveFromPlaylist = sourcePlaylistId?.let { plId ->
                        {
                            coroutineScope.launch {
                                app.container.playlistRepository.removeTrackFromPlaylist(plId, selectedTrack.id)
                                actionFeedbackMessage = "Dihapus dari playlist"
                            }
                        }
                    },
                    onDismiss = { selectedTrackOptions = null }
                )
            }
        }
        }
    }
}
