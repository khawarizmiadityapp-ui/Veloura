package com.glassroom.music.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glassroom.music.data.local.PreferencesManager
import com.glassroom.music.domain.model.Playlist
import com.glassroom.music.domain.model.Track
import com.glassroom.music.domain.repository.MusicRepository
import com.glassroom.music.domain.repository.PlaylistRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val selectedCategory: String = "Lagu",
    val isLoading: Boolean = false,
    val results: List<Track> = emptyList(),
    val trendingTracks: List<Track> = emptyList(),
    val matchedPlaylists: List<Playlist> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val selectedArtist: String? = null,
    val selectedArtistTracks: List<Track> = emptyList(),
    val isLoadingArtistTracks: Boolean = false,
    val selectedAlbum: String? = null,
    val errorMessage: String? = null
)

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val preferencesManager: PreferencesManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private var searchJob: Job? = null
    private var artistTracksJob: Job? = null
    private var suppressNextDebouncedQuery: String? = null

    @Volatile
    private var favoriteIds: Set<String> = emptySet()

    @Volatile
    private var savedPlaylists: List<Playlist> = emptyList()

    val categories = listOf("Lagu", "Artis", "Album", "Playlist")

    init {
        viewModelScope.launch {
            playlistRepository.getFavoriteTrackIds().collect { favIds ->
                favoriteIds = favIds
                _uiState.update { state ->
                    state.copy(
                        results = if (state.results.isEmpty()) state.results else state.results.map { it.copy(isFavorite = it.id in favIds) },
                        selectedArtistTracks = if (state.selectedArtistTracks.isEmpty()) state.selectedArtistTracks else state.selectedArtistTracks.map { it.copy(isFavorite = it.id in favIds) }
                    )
                }
            }
        }
        viewModelScope.launch {
            playlistRepository.getAllPlaylists().collect { playlists ->
                savedPlaylists = playlists
                val q = _uiState.value.query
                _uiState.update { state ->
                    state.copy(matchedPlaylists = filterSavedPlaylists(playlists, q))
                }
            }
        }
        viewModelScope.launch {
            preferencesManager?.searchHistoryFlow?.collect { history ->
                _uiState.update { it.copy(searchHistory = history) }
            }
        }
        viewModelScope.launch {
            val recs = musicRepository.getRecommendations().getOrNull()
            val trending = recs?.get("trending").orEmpty()
                .ifEmpty { recs?.get("popular").orEmpty() }
                .take(5)
            if (trending.isNotEmpty()) {
                val favIds = favoriteIds
                _uiState.update {
                    it.copy(trendingTracks = trending.map { t -> t.copy(isFavorite = t.id in favIds) })
                }
            }
        }
        viewModelScope.launch {
            searchQueryFlow
                .debounce(350)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val trimmed = query.trim()
                    if (suppressNextDebouncedQuery != null && trimmed == suppressNextDebouncedQuery) {
                        suppressNextDebouncedQuery = null
                        return@collectLatest
                    }
                    suppressNextDebouncedQuery = null
                    if (query.isNotBlank()) {
                        executeSearch(query, _uiState.value.selectedCategory)
                    } else {
                        searchJob?.cancel()
                        artistTracksJob?.cancel()
                        _uiState.update {
                            it.copy(
                                results = emptyList(),
                                matchedPlaylists = emptyList(),
                                selectedArtist = null,
                                selectedArtistTracks = emptyList(),
                                isLoadingArtistTracks = false,
                                selectedAlbum = null,
                                isLoading = false,
                                errorMessage = null
                            )
                        }
                    }
                }
        }
    }

    fun onQueryChange(query: String) {
        if (suppressNextDebouncedQuery != null && query.trim() != suppressNextDebouncedQuery) {
            suppressNextDebouncedQuery = null
        }
        artistTracksJob?.cancel()
        _uiState.update {
            it.copy(
                query = query,
                selectedArtist = null,
                selectedArtistTracks = emptyList(),
                isLoadingArtistTracks = false,
                selectedAlbum = null,
                errorMessage = null,
                matchedPlaylists = filterSavedPlaylists(savedPlaylists, query)
            )
        }
        searchQueryFlow.value = query
    }

    fun onSearchSubmit() {
        val currentQ = _uiState.value.query.trim()
        if (currentQ.isBlank()) return
        suppressNextDebouncedQuery = currentQ
        searchQueryFlow.value = _uiState.value.query
        recordCurrentSearchQuery()
        executeSearch(currentQ, _uiState.value.selectedCategory)
    }

    fun selectHistoryOrSuggestion(term: String) {
        val trimmed = term.trim()
        suppressNextDebouncedQuery = trimmed
        onQueryChange(term)
        recordQuery(term)
        executeSearch(term, _uiState.value.selectedCategory)
    }

    fun retrySearch() {
        val currentQ = _uiState.value.query.trim()
        if (currentQ.isNotBlank()) {
            executeSearch(currentQ, _uiState.value.selectedCategory)
        }
    }

    fun recordCurrentSearchQuery() {
        recordQuery(_uiState.value.query)
    }

    private fun recordQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        viewModelScope.launch {
            preferencesManager?.addSearchHistory(trimmed)
        }
    }

    fun removeHistoryItem(query: String) {
        viewModelScope.launch {
            preferencesManager?.removeSearchHistory(query)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            preferencesManager?.clearSearchHistory()
        }
    }

    fun onCategorySelect(category: String) {
        artistTracksJob?.cancel()
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedArtist = null,
                selectedArtistTracks = emptyList(),
                isLoadingArtistTracks = false,
                selectedAlbum = null
            )
        }
        val currentQ = _uiState.value.query
        if (currentQ.isNotBlank()) {
            executeSearch(currentQ, category)
        }
    }

    fun selectArtist(artist: String?, initialTracks: List<Track> = emptyList()) {
        artistTracksJob?.cancel()
        if (artist.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    selectedArtist = null,
                    selectedArtistTracks = emptyList(),
                    isLoadingArtistTracks = false
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                selectedArtist = artist,
                selectedArtistTracks = initialTracks,
                isLoadingArtistTracks = initialTracks.size < 6
            )
        }

        // Enrich artist song list so tapping an artist always shows a rich catalog of their songs
        if (initialTracks.size < 6) {
            artistTracksJob = viewModelScope.launch {
                val res = musicRepository.search("$artist songs", "songs")
                if (res.isSuccess) {
                    val favIds = favoriteIds
                    val fetched = filterTracksForCategory(res.getOrNull().orEmpty(), "Lagu")
                        .map { it.copy(isFavorite = it.id in favIds) }
                    val merged = (initialTracks + fetched).distinctBy { it.id }
                    _uiState.update { state ->
                        if (state.selectedArtist == artist) {
                            state.copy(
                                selectedArtistTracks = merged,
                                isLoadingArtistTracks = false
                            )
                        } else {
                            state
                        }
                    }
                } else {
                    _uiState.update { it.copy(isLoadingArtistTracks = false) }
                }
            }
        }
    }

    fun selectAlbum(album: String?) {
        _uiState.update { it.copy(selectedAlbum = album) }
    }

    private fun filterSavedPlaylists(playlists: List<Playlist>, query: String): List<Playlist> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        return playlists.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.description.contains(trimmed, ignoreCase = true)
        }
    }

    private fun toApiCategory(category: String): String {
        return when (category) {
            "Artis" -> "artists"
            "Album" -> "albums"
            "Playlist" -> "playlists"
            else -> "songs"
        }
    }

    private fun buildCategoryQuery(rawQuery: String, category: String): String {
        val q = rawQuery.trim()
        return when (category) {
            "Artis" -> if (q.contains("song", ignoreCase = true) || q.contains("lagu", ignoreCase = true)) q else "$q songs"
            "Album" -> if (q.contains("album", ignoreCase = true)) q else "$q full album"
            "Playlist" -> if (q.contains("playlist", ignoreCase = true) || q.contains("mix", ignoreCase = true)) q else "$q playlist mix"
            else -> q
        }
    }

    private fun filterTracksForCategory(tracks: List<Track>, category: String): List<Track> {
        if (category != "Lagu" && category != "Artis") return tracks
        val normalSongs = tracks.filter { it.duration == 0 || it.duration <= 720 }
        return if (normalSongs.size >= 3) normalSongs else tracks
    }

    private fun executeSearch(query: String, category: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val queryToUse = buildCategoryQuery(query, category)
            val result = musicRepository.search(queryToUse, toApiCategory(category))
            if (result.isSuccess) {
                val favIds = favoriteIds
                val filtered = filterTracksForCategory(result.getOrNull() ?: emptyList(), category)
                    .map { track -> track.copy(isFavorite = track.id in favIds) }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        results = filtered,
                        matchedPlaylists = filterSavedPlaylists(savedPlaylists, query)
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Gagal mencari lagu saat ini"
                    )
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
