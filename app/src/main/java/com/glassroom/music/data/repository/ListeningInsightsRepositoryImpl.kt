package com.glassroom.music.data.repository

import com.glassroom.music.data.local.LocalDataSource
import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningInsightsAggregator
import com.glassroom.music.domain.model.ListeningInsightsSnapshot
import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.SmartPlaylistBundle
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class ListeningInsightsRepositoryImpl(
    private val localDataSource: LocalDataSource
) : ListeningInsightsRepository {

    private data class CacheKey(val version: Long, val range: InsightsDateRange)

    private val snapshotCache = ConcurrentHashMap<CacheKey, ListeningInsightsSnapshot>()

    override fun observeInsights(range: InsightsDateRange): Flow<ListeningInsightsSnapshot> {
        return localDataSource.insightsVersionFlow.map { version ->
            val key = CacheKey(version, range)
            snapshotCache[key]?.let { return@map it }

            val events = localDataSource.getAllPlayEvents()
            val computed = withContext(Dispatchers.Default) {
                ListeningInsightsAggregator.aggregate(
                    allEvents = events,
                    range = range
                )
            }
            // Keep cache bounded to current version entries
            if (snapshotCache.size > 12) {
                snapshotCache.clear()
            }
            snapshotCache[key] = computed
            computed
        }
    }

    override fun observeSmartPlaylists(): Flow<List<SmartPlaylistBundle>> {
        return localDataSource.getSmartPlaylistsFlow()
    }

    override suspend fun insertPlayEvent(event: PlayEvent): Long {
        return localDataSource.insertPlayEvent(event)
    }

    override suspend fun updatePlayEventProgress(
        eventId: Long,
        listenedDurationMs: Long,
        trackDurationMs: Long,
        completed: Boolean,
        finalized: Boolean
    ) {
        localDataSource.updatePlayEventProgress(
            eventId = eventId,
            listenedDurationMs = listenedDurationMs,
            trackDurationMs = trackDurationMs,
            completed = completed,
            finalized = finalized
        )
    }

    override suspend fun deletePlayEvent(eventId: Long) {
        localDataSource.deletePlayEvent(eventId)
    }

    override suspend fun recoverInterruptedSessions() {
        localDataSource.recoverInterruptedPlayEvents()
    }
}
