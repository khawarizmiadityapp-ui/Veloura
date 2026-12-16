package com.glassroom.music.di

import android.content.Context
import com.glassroom.music.data.local.GlassroomDbHelper
import com.glassroom.music.data.local.LocalBackupManager
import com.glassroom.music.data.local.LocalDataSource
import com.glassroom.music.data.local.OfflineAudioManager
import com.glassroom.music.data.local.PreferencesManager
import com.glassroom.music.data.remote.NetworkClient
import com.glassroom.music.data.repository.ListeningInsightsRepositoryImpl
import com.glassroom.music.data.repository.MusicRepositoryImpl
import com.glassroom.music.data.repository.PlaylistRepositoryImpl
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import com.glassroom.music.domain.repository.MusicRepository
import com.glassroom.music.domain.repository.PlaylistRepository
import com.glassroom.music.playback.PlaybackSessionTracker
import com.glassroom.music.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GlassroomContainer(context: Context) {
    val dbHelper = GlassroomDbHelper(context)
    val localDataSource = LocalDataSource(dbHelper)
    val localBackupManager = LocalBackupManager(dbHelper)
    val preferencesManager = PreferencesManager(context)
    val offlineAudioManager = OfflineAudioManager(context, localDataSource)

    val musicRepository: MusicRepository = MusicRepositoryImpl(localDataSource)
    val playlistRepository: PlaylistRepository = PlaylistRepositoryImpl(localDataSource)
    val listeningInsightsRepository: ListeningInsightsRepository = ListeningInsightsRepositoryImpl(localDataSource)
    val playbackSessionTracker = PlaybackSessionTracker(listeningInsightsRepository)

    val playerManager = PlayerManager(
        context = context,
        musicRepository = musicRepository,
        playlistRepository = playlistRepository,
        preferencesManager = preferencesManager,
        offlineAudioManager = offlineAudioManager,
        sessionTracker = playbackSessionTracker
    )

    init {
        // Apply cached server URL synchronously before initial UI API requests fire
        NetworkClient.updateBaseUrl(preferencesManager.getCachedBackendUrlSync())

        // Synchronize backend URL from preferences on startup
        CoroutineScope(Dispatchers.IO).launch {
            preferencesManager.backendUrlFlow.collect { url ->
                NetworkClient.updateBaseUrl(url)
            }
        }
    }
}
