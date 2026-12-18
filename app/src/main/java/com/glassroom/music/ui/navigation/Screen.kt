package com.glassroom.music.ui.navigation

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Search : Screen("search")
    data object Library : Screen("library")
    data object Playlists : Screen("playlists")
    data object Settings : Screen("settings")
    data object ListeningInsights : Screen("listening_insights")
    data object SmartPlaylistDetail : Screen("smart_playlist/{smartId}") {
        fun createRoute(smartId: String) = "smart_playlist/$smartId"
    }
    data object PlaylistDetail : Screen("playlist_detail/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist_detail/$playlistId"
    }
}
