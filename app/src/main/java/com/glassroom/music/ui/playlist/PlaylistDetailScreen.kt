package com.glassroom.music.ui.playlist

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.data.local.OfflineAudioManager
import com.glassroom.music.domain.model.ImportStatus
import com.glassroom.music.domain.model.SpotifyImportState
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.MusicRepository
import com.glassroom.music.domain.repository.PlaylistRepository
import com.glassroom.music.ui.components.*
import com.glassroom.music.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    playlistRepository: PlaylistRepository,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    currentPlayingTrack: Track?,
    isPlaying: Boolean,
    onTrackMoreClick: ((Track) -> Unit)? = null,
    musicRepository: MusicRepository? = null,
    offlineAudioManager: OfflineAudioManager? = null,
    onShowMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val playlistWithTracks by playlistRepository.getPlaylistWithTracks(playlistId).collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()
    val glassConfig = LocalGlassConfig.current

    val downloadedIds by (offlineAudioManager?.downloadedTrackIds
        ?: kotlinx.coroutines.flow.flowOf(emptySet<String>())).collectAsState(initial = emptySet())
    val batchProgress by (offlineAudioManager?.batchProgress
        ?: kotlinx.coroutines.flow.flowOf(null)).collectAsState(initial = null)

    LaunchedEffect(offlineAudioManager) {
        offlineAudioManager?.batchCompletionEvents?.collect { summary ->
            onShowMessage?.invoke(summary)
        }
    }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("Default") }
    var isReorderMode by remember { mutableStateOf(false) }
    var syncState by remember { mutableStateOf<SpotifyImportState?>(null) }
    var syncJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { syncJob?.cancel() }
    }

    val playlist = playlistWithTracks?.playlist
    val tracks = playlistWithTracks?.tracks ?: emptyList()

    var recommendedTracks by remember(playlistId) { mutableStateOf<List<Track>>(emptyList()) }
    var isLoadingRecommendations by remember(playlistId) { mutableStateOf(false) }
    var recommendationRefreshKey by remember(playlistId) { mutableIntStateOf(0) }

    val existingTrackIds = remember(tracks) { tracks.map { it.id }.toSet() }
    val visibleRecommended = remember(recommendedTracks, existingTrackIds) {
        recommendedTracks.filter { it.id !in existingTrackIds }
    }

    LaunchedEffect(playlistId, recommendationRefreshKey, playlist != null, tracks.isEmpty()) {
        if (musicRepository == null || playlist == null) return@LaunchedEffect
        isLoadingRecommendations = true
        val seedSnapshot = tracks
        val currentIds = seedSnapshot.map { it.id }.toSet()
        val fetched = withContext(Dispatchers.IO) {
            val candidates = mutableListOf<Track>()
            val seedArtists = seedSnapshot
                .map { it.artist.substringBefore(",").substringBefore("ft.").substringBefore("feat.").trim() }
                .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                .distinct()
                .shuffled()
                .take(2)

            for (artist in seedArtists) {
                val res = musicRepository.search("artists similar to $artist songs", "songs").getOrNull().orEmpty()
                candidates.addAll(res)
                if (candidates.size < 6) {
                    val res2 = musicRepository.search("$artist radio songs", "songs").getOrNull().orEmpty()
                    candidates.addAll(res2)
                }
            }

            if (candidates.none { it.id !in currentIds }) {
                val homeRecs = musicRepository.getRecommendations().getOrNull()
                if (homeRecs != null) {
                    candidates.addAll(homeRecs["madeForYou"].orEmpty())
                    candidates.addAll(homeRecs["trending"].orEmpty())
                    candidates.addAll(homeRecs["popular"].orEmpty())
                }
            }

            val deduped = candidates
                .filter { cand ->
                    cand.id !in currentIds &&
                        cand.title.isNotBlank() &&
                        seedSnapshot.none { existing ->
                            com.glassroom.music.playback.AutoplayRecommendationSelector.isSameSongTitle(
                                cand.title, cand.artist, existing.title, existing.artist
                            )
                        }
                }
                .distinctBy { cand ->
                    com.glassroom.music.playback.AutoplayRecommendationSelector
                        .normalizeTitle(cand.title, cand.artist)
                        .ifBlank { cand.id }
                }
            val normalLen = deduped.filter { it.duration <= 720 }
            val pool = if (normalLen.size >= 4) normalLen else deduped
            pool.shuffled().take(8)
        }
        recommendedTracks = fetched
        isLoadingRecommendations = false
    }

    val spotifySyncTarget = remember(playlist) {
        if (playlist == null || !playlist.isSpotifyImport) {
            null
        } else {
            val descUrl = Regex("""https?://(?:open\.)?spotify\.[^\s)]+""", RegexOption.IGNORE_CASE)
                .find(playlist.description)?.value
            when {
                descUrl != null -> descUrl
                Regex("""^[a-zA-Z0-9]{22}$""").matches(playlist.id) -> playlist.id
                else -> null
            }
        }
    }

    val displayedTracks = remember(tracks, searchQuery, sortMode, isReorderMode) {
        val filtered = if (!isReorderMode && searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true)
            }
        } else {
            tracks
        }

        if (isReorderMode) {
            filtered
        } else {
            when (sortMode) {
                "Judul" -> filtered.sortedBy { it.title.lowercase() }
                "Artis" -> filtered.sortedBy { it.artist.lowercase() }
                "Durasi" -> filtered.sortedBy { it.duration }
                else -> filtered
            }
        }
    }

    val sortOptions = listOf("Default", "Judul", "Artis", "Durasi")

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Navigation TopBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                contentDescription = "Kembali"
            )
            if (playlist != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (musicRepository != null && spotifySyncTarget != null) {
                        GlassIconButton(
                            icon = Icons.Filled.Sync,
                            onClick = {
                                if (syncJob?.isActive == true) return@GlassIconButton
                                syncJob = coroutineScope.launch {
                                    musicRepository.importSpotifyPlaylist(spotifySyncTarget).collect { state ->
                                        syncState = state
                                        if (state.status == ImportStatus.SUCCESS) {
                                            onShowMessage?.invoke("Playlist disinkronkan (${state.totalTracks} lagu)")
                                            syncState = null
                                        } else if (state.status == ImportStatus.ERROR) {
                                            onShowMessage?.invoke(state.errorMessage ?: "Gagal menyinkronkan playlist")
                                            syncState = null
                                        }
                                    }
                                }
                            },
                            contentDescription = "Sinkronkan Playlist Spotify",
                            tint = glassConfig.accentSecondary
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Filled.Edit,
                        onClick = { showEditDialog = true },
                        contentDescription = "Edit Playlist"
                    )
                    GlassIconButton(
                        icon = Icons.Filled.Delete,
                        onClick = { showDeleteConfirmDialog = true },
                        contentDescription = "Hapus Playlist",
                        tint = Color(0xFFEF4444)
                    )
                }
            }
        }

        if (playlist == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Playlist tidak ditemukan",
                    style = GlassTypography.bodyLarge,
                    color = glassConfig.textSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 150.dp)
            ) {
                // Playlist Artwork & Metadata Header
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        val headerArtInteraction = remember { MutableInteractionSource() }
                        val isHeaderArtPressed by headerArtInteraction.collectIsPressedAsState()
                        val headerArtScale by animateFloatAsState(
                            targetValue = if (isHeaderArtPressed) 1.045f else 1f,
                            animationSpec = spring(
                                dampingRatio = 0.65f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "playlist_header_art_scale"
                        )
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = headerArtScale
                                    scaleY = headerArtScale
                                }
                                .size(180.dp)
                                .shadow(
                                    elevation = if (glassConfig.isPaper) 10.dp else 16.dp,
                                    shape = RoundedCornerShape(26.dp),
                                    ambientColor = glassConfig.shadowAmbient
                                )
                                .clip(RoundedCornerShape(26.dp))
                                .background(glassConfig.placeholderBrush)
                                .border(
                                    width = 1.dp,
                                    brush = glassConfig.borderBrush,
                                    shape = RoundedCornerShape(26.dp)
                                )
                                .clickable(
                                    interactionSource = headerArtInteraction,
                                    indication = null,
                                    onClick = {}
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (playlist.artwork.isNotBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(playlist.artwork)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = playlist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = glassConfig.textSecondary,
                                    modifier = Modifier.size(54.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = playlist.name,
                            style = GlassTypography.headlineLarge,
                            color = glassConfig.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (playlist.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = playlist.description,
                                style = GlassTypography.bodyMedium,
                                color = glassConfig.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${tracks.size} lagu",
                                style = GlassTypography.labelSmall,
                                color = glassConfig.textTertiary
                            )
                            if (playlist.isSpotifyImport) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xCC10B981))
                                        .border(0.8.dp, Color(0x80FFFFFF), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Impor Spotify",
                                        style = GlassTypography.labelSmall,
                                        color = Color.White,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Play All and Shuffle All Buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlassButton(
                                text = "Putar Semua",
                                icon = Icons.Filled.PlayArrow,
                                isPrimary = true,
                                onClick = {
                                    if (displayedTracks.isNotEmpty()) onPlayAll(displayedTracks)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = "Acak",
                                icon = Icons.Filled.Shuffle,
                                isPrimary = false,
                                onClick = {
                                    if (displayedTracks.isNotEmpty()) onPlayAll(displayedTracks.shuffled())
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Batch Offline Download Bar
                        if (offlineAudioManager != null && musicRepository != null && tracks.isNotEmpty()) {
                            val offlineCount = remember(tracks, downloadedIds) {
                                tracks.count { it.id in downloadedIds }
                            }
                            val remainingCount = (tracks.size - offlineCount).coerceAtLeast(0)
                            val activeBatch = batchProgress?.takeIf { it.playlistId == playlistId }

                            Spacer(modifier = Modifier.height(10.dp))
                            if (activeBatch != null) {
                                GlassCard(
                                    shape = RoundedCornerShape(16.dp),
                                    elevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Mengunduh ${activeBatch.completed}/${activeBatch.total}: ${activeBatch.currentTitle}",
                                                style = GlassTypography.labelSmall,
                                                color = glassConfig.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Batal",
                                                style = GlassTypography.labelSmall,
                                                color = Color(0xFFEF4444),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { offlineAudioManager.cancelBatchDownload() }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = {
                                                activeBatch.completed.toFloat() / activeBatch.total.coerceAtLeast(1).toFloat()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = glassConfig.accentPrimary,
                                            trackColor = glassConfig.inactiveTrackColor
                                        )
                                    }
                                }
                            } else if (remainingCount == 0) {
                                GlassCard(
                                    shape = RoundedCornerShape(16.dp),
                                    elevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DownloadDone,
                                            contentDescription = null,
                                            tint = glassConfig.accentSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Semua ${tracks.size} lagu tersimpan offline",
                                            style = GlassTypography.labelLarge,
                                            color = glassConfig.accentSecondary
                                        )
                                    }
                                }
                            } else {
                                GlassButton(
                                    text = if (offlineCount > 0) {
                                        "Unduh Sisa Offline ($remainingCount lagu)"
                                    } else {
                                        "Unduh Semua Offline (${tracks.size} lagu)"
                                    },
                                    icon = Icons.Filled.Download,
                                    isPrimary = false,
                                    onClick = {
                                        offlineAudioManager.startBatchDownload(playlistId, tracks, musicRepository)
                                        onShowMessage?.invoke("Mulai mengunduh $remainingCount lagu di latar belakang")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Spotify Sync Inline Progress
                        syncState?.let { state ->
                            if (state.status == ImportStatus.READING_PLAYLIST || state.status == ImportStatus.SEARCHING_MATCHES) {
                                Spacer(modifier = Modifier.height(14.dp))
                                GlassCard(
                                    shape = RoundedCornerShape(16.dp),
                                    elevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = if (state.status == ImportStatus.READING_PLAYLIST) {
                                                "Membaca playlist terbaru dari Spotify..."
                                            } else {
                                                "Menyinkronkan ${state.matchedTracks}/${state.totalTracks}: ${state.currentSearchingTitle}"
                                            },
                                            style = GlassTypography.labelSmall,
                                            color = glassConfig.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { state.progressPercent },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = glassConfig.accentSecondary,
                                            trackColor = glassConfig.inactiveTrackColor
                                        )
                                    }
                                }
                            }
                        }

                        // Search & Sort / Reorder Toolbar
                        if (tracks.size >= 4 || searchQuery.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            GlassSearchBar(
                                query = searchQuery,
                                onQueryChange = {
                                    if (isReorderMode) isReorderMode = false
                                    searchQuery = it
                                },
                                placeholder = "Cari lagu atau artis di playlist..."
                            )
                        }

                        if (tracks.size >= 2) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(sortOptions) { option ->
                                    GlassChip(
                                        text = option,
                                        isSelected = !isReorderMode && sortMode == option,
                                        onClick = {
                                            isReorderMode = false
                                            sortMode = option
                                        }
                                    )
                                }
                                item {
                                    GlassChip(
                                        text = if (isReorderMode) "Selesai Urut" else "Atur Urutan",
                                        isSelected = isReorderMode,
                                        onClick = {
                                            isReorderMode = !isReorderMode
                                            if (isReorderMode) {
                                                searchQuery = ""
                                                sortMode = "Default"
                                            }
                                        }
                                    )
                                }
                            }

                            if (!isReorderMode && sortMode != "Default" && searchQuery.isBlank() && displayedTracks.size > 1) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Simpan urutan $sortMode sebagai urutan default",
                                        style = GlassTypography.labelSmall,
                                        color = glassConfig.accentPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val orderedIds = displayedTracks.map { it.id }
                                                coroutineScope.launch {
                                                    playlistRepository.reorderPlaylistTracks(playlistId, orderedIds)
                                                    sortMode = "Default"
                                                    onShowMessage?.invoke("Urutan playlist disimpan")
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (displayedTracks.isEmpty() && searchQuery.isNotBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tidak ada lagu yang cocok dengan \"$searchQuery\"",
                                style = GlassTypography.bodyMedium,
                                color = glassConfig.textSecondary
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = displayedTracks,
                        key = { index, track -> "detail_track_${track.id}_$index" }
                    ) { index, track ->
                        StaggeredEntranceBox(
                            index = index,
                            triggerKey = "${playlistId}_${sortMode}_${isReorderMode}",
                            modifier = Modifier
                                .animateItem()
                                .padding(vertical = 4.dp)
                        ) {
                            if (isReorderMode) {
                                PlaylistReorderRow(
                                    track = track,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < displayedTracks.lastIndex,
                                    onMoveUp = {
                                        val mutable = tracks.toMutableList()
                                        if (index > 0 && index in mutable.indices) {
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index - 1, moved)
                                            coroutineScope.launch {
                                                playlistRepository.reorderPlaylistTracks(
                                                    playlistId,
                                                    mutable.map { it.id }
                                                )
                                            }
                                        }
                                    },
                                    onMoveDown = {
                                        val mutable = tracks.toMutableList()
                                        if (index < mutable.lastIndex && index in mutable.indices) {
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index + 1, moved)
                                            coroutineScope.launch {
                                                playlistRepository.reorderPlaylistTracks(
                                                    playlistId,
                                                    mutable.map { it.id }
                                                )
                                            }
                                        }
                                    }
                                )
                            } else {
                                GlassSongCard(
                                    track = track,
                                    isPlaying = currentPlayingTrack?.id == track.id && isPlaying,
                                    isSelected = currentPlayingTrack?.id == track.id,
                                    onClick = { onPlayTrack(track, displayedTracks) },
                                    onFavoriteClick = {
                                        coroutineScope.launch {
                                            playlistRepository.toggleFavorite(track)
                                        }
                                    },
                                    onMoreClick = {
                                        if (onTrackMoreClick != null) {
                                            onTrackMoreClick(track)
                                        } else {
                                            coroutineScope.launch {
                                                playlistRepository.removeTrackFromPlaylist(playlistId, track.id)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Spotify-style Recommended Songs section at the bottom of the playlist
                if (musicRepository != null && !isReorderMode && searchQuery.isBlank()) {
                    item(key = "rec_header") {
                        Spacer(modifier = Modifier.height(26.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(glassConfig.borderSubtle)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lagu yang Direkomendasikan",
                                    style = GlassTypography.headlineMedium.copy(fontSize = 18.sp),
                                    color = glassConfig.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (tracks.isNotEmpty()) {
                                        "Berdasarkan isi playlist ini"
                                    } else {
                                        "Mulai tambahkan lagu ke playlist ini"
                                    },
                                    style = GlassTypography.labelSmall,
                                    color = glassConfig.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            GlassIconButton(
                                icon = Icons.Filled.Refresh,
                                onClick = {
                                    if (!isLoadingRecommendations) {
                                        recommendationRefreshKey++
                                    }
                                },
                                size = 36.dp,
                                iconSize = 18.dp,
                                tint = glassConfig.accentPrimary,
                                contentDescription = "Segarkan Rekomendasi"
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (isLoadingRecommendations && visibleRecommended.isEmpty()) {
                        items(3, key = { idx -> "rec_skeleton_$idx" }) {
                            Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                GlassSongSkeleton()
                            }
                        }
                    } else if (visibleRecommended.isNotEmpty()) {
                        itemsIndexed(
                            items = visibleRecommended,
                            key = { _, recTrack -> "rec_track_${recTrack.id}" }
                        ) { index, recTrack ->
                            StaggeredEntranceBox(
                                index = index,
                                triggerKey = "rec_${playlistId}_${recommendationRefreshKey}",
                                modifier = Modifier
                                    .animateItem()
                                    .padding(vertical = 4.dp)
                            ) {
                                PlaylistRecommendedRow(
                                    track = recTrack,
                                    isPlaying = currentPlayingTrack?.id == recTrack.id && isPlaying,
                                    isSelected = currentPlayingTrack?.id == recTrack.id,
                                    onPlay = { onPlayTrack(recTrack, visibleRecommended) },
                                    onAddToPlaylist = {
                                        coroutineScope.launch {
                                            playlistRepository.addTrackToPlaylist(playlistId, recTrack)
                                            onShowMessage?.invoke("\"${recTrack.title}\" ditambahkan ke playlist")
                                        }
                                    }
                                )
                            }
                        }

                        item(key = "rec_refresh_footer") {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                GlassChip(
                                    text = if (isLoadingRecommendations) "Memuat..." else "Segarkan Rekomendasi",
                                    isSelected = false,
                                    onClick = {
                                        if (!isLoadingRecommendations) {
                                            recommendationRefreshKey++
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && playlist != null) {
        var editingName by remember(playlist.name) { mutableStateOf(playlist.name) }
        var editingDesc by remember(playlist.description) { mutableStateOf(playlist.description) }

        GlassDialog(onDismissRequest = { showEditDialog = false }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Edit Playlist",
                    style = GlassTypography.headlineMedium,
                    color = glassConfig.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(glassConfig.inputSurfaceColor)
                        .border(1.dp, glassConfig.borderBrush, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (editingName.isEmpty()) {
                        Text(
                            text = "Nama playlist...",
                            style = GlassTypography.bodyLarge,
                            color = glassConfig.textTertiary
                        )
                    }
                    BasicTextField(
                        value = editingName,
                        onValueChange = { editingName = it },
                        singleLine = true,
                        textStyle = GlassTypography.bodyLarge.copy(color = glassConfig.textPrimary),
                        cursorBrush = SolidColor(glassConfig.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(glassConfig.inputSurfaceColor)
                        .border(1.dp, glassConfig.borderBrush, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (editingDesc.isEmpty()) {
                        Text(
                            text = "Deskripsi (opsional)",
                            style = GlassTypography.bodyLarge,
                            color = glassConfig.textTertiary
                        )
                    }
                    BasicTextField(
                        value = editingDesc,
                        onValueChange = { editingDesc = it },
                        singleLine = true,
                        textStyle = GlassTypography.bodyLarge.copy(color = glassConfig.textPrimary),
                        cursorBrush = SolidColor(glassConfig.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(
                        text = "Batal",
                        onClick = { showEditDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Simpan",
                        isPrimary = true,
                        onClick = {
                            val trimmed = editingName.trim()
                            if (trimmed.isNotEmpty()) {
                                showEditDialog = false
                                coroutineScope.launch {
                                    playlistRepository.renamePlaylist(
                                        playlistId,
                                        trimmed,
                                        editingDesc.trim()
                                    )
                                    onShowMessage?.invoke("Playlist diperbarui")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showDeleteConfirmDialog && playlist != null) {
        GlassDialog(onDismissRequest = { showDeleteConfirmDialog = false }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Hapus Playlist?",
                    style = GlassTypography.headlineMedium,
                    color = glassConfig.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Playlist \"${playlist.name}\" dan ${tracks.size} lagu di dalamnya akan dihapus dari perpustakaanmu.",
                    style = GlassTypography.bodyMedium,
                    color = glassConfig.textSecondary
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(
                        text = "Batal",
                        onClick = { showDeleteConfirmDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Hapus",
                        isPrimary = true,
                        onClick = {
                            showDeleteConfirmDialog = false
                            coroutineScope.launch {
                                playlistRepository.deletePlaylist(playlistId)
                                onBack()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistReorderRow(
    track: Track,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(glassConfig.placeholderBrush)
                    .border(0.8.dp, glassConfig.borderBrush, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (track.thumbnail.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(track.thumbnail)
                            .crossfade(true)
                            .memoryCacheKey(track.id)
                            .build(),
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
                    style = GlassTypography.titleMedium,
                    color = glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = GlassTypography.bodyMedium,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .alpha(if (canMoveUp) 1f else 0.3f)
                        .clip(CircleShape)
                        .background(glassConfig.inactiveTrackColor)
                        .clickable(enabled = canMoveUp, onClick = onMoveUp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Naikkan",
                        tint = glassConfig.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .alpha(if (canMoveDown) 1f else 0.3f)
                        .clip(CircleShape)
                        .background(glassConfig.inactiveTrackColor)
                        .clickable(enabled = canMoveDown, onClick = onMoveDown),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Turunkan",
                        tint = glassConfig.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRecommendedRow(
    track: Track,
    isPlaying: Boolean,
    isSelected: Boolean = isPlaying,
    onPlay: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    val context = LocalContext.current
    val rowInteraction = remember { MutableInteractionSource() }
    val isRowPressed by rowInteraction.collectIsPressedAsState()
    val artScale by animateFloatAsState(
        targetValue = if (isRowPressed) 1.07f else if (isSelected) 1.02f else 1f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "rec_art_scale"
    )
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

    GlassCard(
        isSelected = isSelected,
        interactionSource = rowInteraction,
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        elevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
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
                if (track.thumbnail.isNotBlank()) {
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
                    style = GlassTypography.titleMedium,
                    color = if (isPlaying) glassConfig.accentPrimary else glassConfig.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = GlassTypography.bodyMedium,
                    color = glassConfig.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(glassConfig.activePillBg)
                    .border(1.dp, glassConfig.accentPrimary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onAddToPlaylist)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Tambah ke Playlist",
                    tint = glassConfig.accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Tambah",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.accentPrimary,
                    fontSize = 11.sp
                )
            }
        }
    }
}
