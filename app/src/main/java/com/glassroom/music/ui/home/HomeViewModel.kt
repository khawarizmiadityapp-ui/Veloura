package com.glassroom.music.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningInsightsSnapshot
import com.glassroom.music.domain.model.Playlist
import com.glassroom.music.domain.model.PlaylistWithTracks
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import com.glassroom.music.domain.repository.MusicRepository
import com.glassroom.music.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

data class HomeUiState(
    val greeting: String = "Selamat malam",
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val popularSongs: List<Track> = emptyList(),
    val madeForYou: List<Track> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val trending: List<Track> = emptyList(),
    val userPlaylists: List<Playlist> = emptyList(),
    val importedPlaylists: List<Playlist> = emptyList(),
    val heroPlaylists: List<PlaylistWithTracks> = emptyList(),
    val weeklyInsights: ListeningInsightsSnapshot = ListeningInsightsSnapshot()
)

class HomeViewModel(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val listeningInsightsRepository: ListeningInsightsRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    @Volatile
    private var favoriteIds: Set<String> = emptySet()

    init {
        updateGreeting()
        observeFavoriteIds()
        loadRecommendations()
        observePlaylists()
        observeRecentlyPlayed()
        observeWeeklyInsights()
    }

    private fun observeWeeklyInsights() {
        val repo = listeningInsightsRepository ?: return
        viewModelScope.launch {
            repo.observeInsights(InsightsDateRange.LAST_7_DAYS).collect { snapshot ->
                _uiState.update { it.copy(weeklyInsights = snapshot) }
            }
        }
    }

    private fun applyFavorites(tracks: List<Track>, favIds: Set<String>): List<Track> {
        return tracks.map { track -> track.copy(isFavorite = track.id in favIds) }
    }

    private fun observeFavoriteIds() {
        viewModelScope.launch {
            playlistRepository.getFavoriteTrackIds().collect { favIds ->
                favoriteIds = favIds
                _uiState.update { state ->
                    state.copy(
                        popularSongs = applyFavorites(state.popularSongs, favIds),
                        madeForYou = applyFavorites(state.madeForYou, favIds),
                        recentlyPlayed = applyFavorites(state.recentlyPlayed, favIds),
                        trending = applyFavorites(state.trending, favIds)
                    )
                }
            }
        }
    }

    private fun updateGreeting() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..18 -> "Selamat sore"
            else -> "Selamat malam"
        }
        _uiState.update { it.copy(greeting = greeting) }
    }

    fun loadRecommendations() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = musicRepository.getRecommendations()
            if (result.isSuccess) {
                val data = result.getOrNull() ?: emptyMap()
                val favIds = favoriteIds
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        popularSongs = applyFavorites(data["popular"] ?: emptyList(), favIds),
                        madeForYou = applyFavorites(data["madeForYou"] ?: emptyList(), favIds),
                        trending = applyFavorites(data["trending"] ?: emptyList(), favIds)
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Gagal memuat rekomendasi beranda. Periksa koneksi internetmu."
                    )
                }
            }
        }
    }

    private fun observePlaylists() {
        viewModelScope.launch {
            playlistRepository.getAllPlaylists().collect { playlists ->
                val user = playlists.filter { !it.isSpotifyImport }
                val imported = playlists.filter { it.isSpotifyImport }
                val heroCandidates = (user + imported)
                    .filter { it.trackCount > 0 }
                    .take(5)
                val resolvedHero = heroCandidates.mapNotNull { pl ->
                    playlistRepository.getPlaylistWithTracks(pl.id)
                        .firstOrNull()
                        ?.takeIf { it.tracks.isNotEmpty() }
                }
                _uiState.update {
                    it.copy(
                        userPlaylists = user,
                        importedPlaylists = imported,
                        heroPlaylists = resolvedHero
                    )
                }
            }
        }
    }

    private fun observeRecentlyPlayed() {
        viewModelScope.launch {
            playlistRepository.getRecentlyPlayedTracks().collect { history ->
                if (history.isNotEmpty()) {
                    _uiState.update { it.copy(recentlyPlayed = applyFavorites(history, favoriteIds)) }
                }
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            playlistRepository.toggleFavorite(track)
        }
    }
}
