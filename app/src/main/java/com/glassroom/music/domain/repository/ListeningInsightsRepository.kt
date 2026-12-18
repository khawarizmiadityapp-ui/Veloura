package com.glassroom.music.domain.repository

import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningInsightsSnapshot
import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.SmartPlaylistBundle
import kotlinx.coroutines.flow.Flow

interface ListeningInsightsRepository {
    fun observeInsights(range: InsightsDateRange): Flow<ListeningInsightsSnapshot>
    fun observeSmartPlaylists(): Flow<List<SmartPlaylistBundle>>
    suspend fun insertPlayEvent(event: PlayEvent): Long
    suspend fun updatePlayEventProgress(
        eventId: Long,
        listenedDurationMs: Long,
        trackDurationMs: Long,
        completed: Boolean,
        finalized: Boolean
    )
    suspend fun deletePlayEvent(eventId: Long)
    suspend fun recoverInterruptedSessions()
}
