package com.glassroom.music.domain.repository

import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningInsightsSnapshot
import com.glassroom.music.domain.model.PlayEvent
import kotlinx.coroutines.flow.Flow

interface ListeningInsightsRepository {
    fun observeInsights(range: InsightsDateRange): Flow<ListeningInsightsSnapshot>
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
