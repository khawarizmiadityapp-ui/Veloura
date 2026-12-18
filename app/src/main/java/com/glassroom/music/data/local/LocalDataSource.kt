package com.glassroom.music.data.local

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.glassroom.music.domain.model.PlayEvent
import com.glassroom.music.domain.model.Playlist
import com.glassroom.music.domain.model.PlaylistWithTracks
import com.glassroom.music.domain.model.SavedLibraryTrackEntry
import com.glassroom.music.domain.model.SmartPlaylistBundle
import com.glassroom.music.domain.model.SmartPlaylistGenerator
import com.glassroom.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LocalDataSource(private val dbHelper: GlassroomDbHelper) {

    private fun trackToContentValues(track: Track): ContentValues = ContentValues().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("thumbnail", track.thumbnail)
        put("duration", track.duration)
        put("source", track.source)
        put("streamReference", track.streamUrl)
    }

    private fun playlistToContentValues(playlist: Playlist): ContentValues = ContentValues().apply {
        put("id", playlist.id)
        put("name", playlist.name)
        put("description", playlist.description)
        put("artwork", playlist.artwork)
        put("source", playlist.source)
        put("createdAt", playlist.createdAt)
        put("isFavorite", if (playlist.isFavorite) 1 else 0)
    }

    suspend fun upsertTrack(track: Track) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.insertWithOnConflict(GlassroomDbHelper.TABLE_TRACKS, null, trackToContentValues(track), SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun getTrackById(trackId: String): Track? = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            GlassroomDbHelper.TABLE_TRACKS,
            null,
            "id = ?",
            arrayOf(trackId),
            null,
            null,
            null
        )
        cursor.use {
            if (it.moveToFirst()) mapCursorToTrack(it) else null
        }
    }

    suspend fun getTracksByIds(trackIds: Set<String>): List<Track> = withContext(Dispatchers.IO) {
        if (trackIds.isEmpty()) return@withContext emptyList()
        val db = dbHelper.readableDatabase
        val favIds = readFavoriteTrackIds(db)
        val result = mutableListOf<Track>()
        // Chunk parameters to stay safely below SQLite's 999 bind variable limit
        trackIds.toList().chunked(500).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val cursor = db.rawQuery(
                "SELECT * FROM ${GlassroomDbHelper.TABLE_TRACKS} WHERE id IN ($placeholders)",
                chunk.toTypedArray()
            )
            cursor.use {
                while (it.moveToNext()) {
                    val track = mapCursorToTrack(it)
                    result.add(track.copy(isFavorite = track.id in favIds))
                }
            }
        }
        result
    }

    fun getAllPlaylistsFlow(): Flow<List<Playlist>> {
        return dbHelper.playlistsVersion.map {
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val list = mutableListOf<Playlist>()
                val query = """
                    SELECT p.*, COUNT(pt.trackId) AS trackCount 
                    FROM ${GlassroomDbHelper.TABLE_PLAYLISTS} p
                    LEFT JOIN ${GlassroomDbHelper.TABLE_PLAYLIST_TRACKS} pt ON p.id = pt.playlistId
                    GROUP BY p.id
                    ORDER BY p.createdAt DESC
                """.trimIndent()

                val cursor = db.rawQuery(query, null)
                cursor.use {
                    while (it.moveToNext()) {
                        val count = it.getInt(it.getColumnIndexOrThrow("trackCount"))
                        list.add(mapCursorToPlaylist(it, count))
                    }
                }
                list
            }
        }
    }

    private fun readFavoriteTrackIds(db: SQLiteDatabase): Set<String> {
        val ids = mutableSetOf<String>()
        val cursor = db.query(
            GlassroomDbHelper.TABLE_FAVORITES,
            arrayOf("trackId"),
            null,
            null,
            null,
            null,
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                ids.add(it.getString(0))
            }
        }
        return ids
    }

    fun getFavoriteTrackIdsFlow(): Flow<Set<String>> {
        return dbHelper.favoritesVersion.map {
            withContext(Dispatchers.IO) {
                readFavoriteTrackIds(dbHelper.readableDatabase)
            }
        }
    }

    fun getPlaylistWithTracksFlow(playlistId: String): Flow<PlaylistWithTracks?> {
        return combine(dbHelper.playlistsVersion, dbHelper.favoritesVersion) { _, _ ->
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val playlistCursor = db.query(
                    GlassroomDbHelper.TABLE_PLAYLISTS,
                    null,
                    "id = ?",
                    arrayOf(playlistId),
                    null,
                    null,
                    null
                )
                val playlist = playlistCursor.use {
                    if (it.moveToFirst()) mapCursorToPlaylist(it, 0) else null
                } ?: return@withContext null

                val favIds = readFavoriteTrackIds(db)
                val tracksQuery = """
                    SELECT t.* FROM ${GlassroomDbHelper.TABLE_TRACKS} t
                    INNER JOIN ${GlassroomDbHelper.TABLE_PLAYLIST_TRACKS} pt ON t.id = pt.trackId
                    WHERE pt.playlistId = ?
                    ORDER BY pt.position ASC
                """.trimIndent()

                val tracksCursor = db.rawQuery(tracksQuery, arrayOf(playlistId))
                val tracks = mutableListOf<Track>()
                tracksCursor.use {
                    while (it.moveToNext()) {
                        val t = mapCursorToTrack(it)
                        tracks.add(t.copy(isFavorite = t.id in favIds))
                    }
                }
                PlaylistWithTracks(
                    playlist = playlist.copy(trackCount = tracks.size),
                    tracks = tracks
                )
            }
        }
    }

    suspend fun insertPlaylist(playlist: Playlist) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.insertWithOnConflict(GlassroomDbHelper.TABLE_PLAYLISTS, null, playlistToContentValues(playlist), SQLiteDatabase.CONFLICT_REPLACE)
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun saveImportedPlaylist(playlist: Playlist, tracks: List<Track>) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict(
                GlassroomDbHelper.TABLE_PLAYLISTS,
                null,
                playlistToContentValues(playlist),
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.delete(GlassroomDbHelper.TABLE_PLAYLIST_TRACKS, "playlistId = ?", arrayOf(playlist.id))
            tracks.forEachIndexed { index, track ->
                db.insertWithOnConflict(
                    GlassroomDbHelper.TABLE_TRACKS,
                    null,
                    trackToContentValues(track),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                val ptCv = ContentValues().apply {
                    put("playlistId", playlist.id)
                    put("trackId", track.id)
                    put("position", index)
                }
                db.insertWithOnConflict(
                    GlassroomDbHelper.TABLE_PLAYLIST_TRACKS,
                    null,
                    ptCv,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(GlassroomDbHelper.TABLE_PLAYLIST_TRACKS, "playlistId = ?", arrayOf(playlistId))
            db.delete(GlassroomDbHelper.TABLE_PLAYLISTS, "id = ?", arrayOf(playlistId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun renamePlaylist(playlistId: String, newName: String, newDescription: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("name", newName)
            put("description", newDescription)
        }
        db.update(GlassroomDbHelper.TABLE_PLAYLISTS, cv, "id = ?", arrayOf(playlistId))
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) = withContext(Dispatchers.IO) {
        upsertTrack(track)
        val db = dbHelper.writableDatabase
        
        // Find current max position
        var nextPos = 0
        val posCursor = db.rawQuery(
            "SELECT MAX(position) FROM ${GlassroomDbHelper.TABLE_PLAYLIST_TRACKS} WHERE playlistId = ?",
            arrayOf(playlistId)
        )
        posCursor.use {
            if (it.moveToFirst() && !it.isNull(0)) {
                nextPos = it.getInt(0) + 1
            }
        }

        val cv = ContentValues().apply {
            put("playlistId", playlistId)
            put("trackId", track.id)
            put("position", nextPos)
        }
        db.insertWithOnConflict(GlassroomDbHelper.TABLE_PLAYLIST_TRACKS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete(
            GlassroomDbHelper.TABLE_PLAYLIST_TRACKS,
            "playlistId = ? AND trackId = ?",
            arrayOf(playlistId, trackId)
        )
        dbHelper.notifyPlaylistsChanged()
    }

    suspend fun getPlaylistIdsContainingTrack(trackId: String): Set<String> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val result = mutableSetOf<String>()
        val cursor = db.query(
            GlassroomDbHelper.TABLE_PLAYLIST_TRACKS,
            arrayOf("playlistId"),
            "trackId = ?",
            arrayOf(trackId),
            null,
            null,
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                result.add(it.getString(0))
            }
        }
        result
    }

    suspend fun reorderPlaylistTracks(playlistId: String, trackIdsInOrder: List<String>) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            trackIdsInOrder.forEachIndexed { index, trackId ->
                val cv = ContentValues().apply {
                    put("position", index)
                }
                db.update(
                    GlassroomDbHelper.TABLE_PLAYLIST_TRACKS,
                    cv,
                    "playlistId = ? AND trackId = ?",
                    arrayOf(playlistId, trackId)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        dbHelper.notifyPlaylistsChanged()
    }

    // FAVORITES
    fun getFavoriteTracksFlow(): Flow<List<Track>> {
        return dbHelper.favoritesVersion.map {
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val list = mutableListOf<Track>()
                val query = """
                    SELECT t.* FROM ${GlassroomDbHelper.TABLE_TRACKS} t
                    INNER JOIN ${GlassroomDbHelper.TABLE_FAVORITES} f ON t.id = f.trackId
                    ORDER BY f.addedAt DESC
                """.trimIndent()
                val cursor = db.rawQuery(query, null)
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(mapCursorToTrack(it).copy(isFavorite = true))
                    }
                }
                list
            }
        }
    }

    fun isFavoriteFlow(trackId: String): Flow<Boolean> {
        return dbHelper.favoritesVersion.map {
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val cursor = db.query(
                    GlassroomDbHelper.TABLE_FAVORITES,
                    arrayOf("trackId"),
                    "trackId = ?",
                    arrayOf(trackId),
                    null,
                    null,
                    null
                )
                cursor.use { it.moveToFirst() }
            }
        }
    }

    suspend fun toggleFavorite(track: Track): Boolean = withContext(Dispatchers.IO) {
        upsertTrack(track)
        val db = dbHelper.writableDatabase
        val cursor = db.query(
            GlassroomDbHelper.TABLE_FAVORITES,
            arrayOf("trackId"),
            "trackId = ?",
            arrayOf(track.id),
            null,
            null,
            null
        )
        val isCurrentlyFav = cursor.use { it.moveToFirst() }
        if (isCurrentlyFav) {
            db.delete(GlassroomDbHelper.TABLE_FAVORITES, "trackId = ?", arrayOf(track.id))
        } else {
            val cv = ContentValues().apply {
                put("trackId", track.id)
                put("addedAt", System.currentTimeMillis())
            }
            db.insert(GlassroomDbHelper.TABLE_FAVORITES, null, cv)
        }
        dbHelper.notifyFavoritesChanged()
        !isCurrentlyFav
    }

    // HISTORY
    fun getRecentlyPlayedFlow(): Flow<List<Track>> {
        return combine(dbHelper.historyVersion, dbHelper.favoritesVersion) { _, _ ->
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val favIds = readFavoriteTrackIds(db)
                val list = mutableListOf<Track>()
                val query = """
                    SELECT t.* FROM ${GlassroomDbHelper.TABLE_TRACKS} t
                    INNER JOIN ${GlassroomDbHelper.TABLE_HISTORY} h ON t.id = h.trackId
                    ORDER BY h.playedAt DESC
                    LIMIT 30
                """.trimIndent()
                val cursor = db.rawQuery(query, null)
                cursor.use {
                    while (it.moveToNext()) {
                        val t = mapCursorToTrack(it)
                        list.add(t.copy(isFavorite = t.id in favIds))
                    }
                }
                list
            }
        }
    }

    suspend fun recordPlayed(track: Track) = withContext(Dispatchers.IO) {
        upsertTrack(track)
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("trackId", track.id)
            put("playedAt", System.currentTimeMillis())
        }
        db.insertWithOnConflict(GlassroomDbHelper.TABLE_HISTORY, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        dbHelper.notifyHistoryChanged()
    }

    // PLAY EVENTS (LOCAL LISTENING INSIGHTS)
    val insightsVersionFlow: Flow<Long>
        get() = dbHelper.insightsVersion

    suspend fun insertPlayEvent(event: PlayEvent): Long = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("track_id", event.trackId)
            put("title", event.title)
            put("artist", event.artist)
            put("artwork_uri", event.artworkUri)
            put("started_at", event.startedAt)
            put("listened_duration_ms", event.listenedDurationMs.coerceAtLeast(0L))
            put("track_duration_ms", event.trackDurationMs.coerceAtLeast(0L))
            put("completed", if (event.completed) 1 else 0)
            put("finalized", if (event.finalized) 1 else 0)
            put("created_at", event.createdAt)
        }
        val rowId = db.insert(GlassroomDbHelper.TABLE_PLAY_EVENTS, null, cv)
        if (rowId > 0L) {
            dbHelper.notifyInsightsChanged()
        }
        rowId
    }

    suspend fun updatePlayEventProgress(
        eventId: Long,
        listenedDurationMs: Long,
        trackDurationMs: Long,
        completed: Boolean,
        finalized: Boolean
    ) = withContext(Dispatchers.IO) {
        if (eventId <= 0L) return@withContext
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("listened_duration_ms", listenedDurationMs.coerceAtLeast(0L))
            if (trackDurationMs > 0L) {
                put("track_duration_ms", trackDurationMs)
            }
            put("completed", if (completed) 1 else 0)
            put("finalized", if (finalized) 1 else 0)
        }
        val updated = db.update(
            GlassroomDbHelper.TABLE_PLAY_EVENTS,
            cv,
            "id = ?",
            arrayOf(eventId.toString())
        )
        if (updated > 0) {
            dbHelper.notifyInsightsChanged()
        }
    }

    suspend fun deletePlayEvent(eventId: Long) = withContext(Dispatchers.IO) {
        if (eventId <= 0L) return@withContext
        val db = dbHelper.writableDatabase
        val deleted = db.delete(
            GlassroomDbHelper.TABLE_PLAY_EVENTS,
            "id = ?",
            arrayOf(eventId.toString())
        )
        if (deleted > 0) {
            dbHelper.notifyInsightsChanged()
        }
    }

    /**
     * Safely finalizes sessions left open after an unexpected process termination:
     * - Sessions with accumulated listening duration > 0 are preserved and marked finalized.
     * - Empty 0ms orphan rows are cleaned up.
     */
    suspend fun recoverInterruptedPlayEvents() = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        var changed = false
        try {
            val deleted = db.delete(
                GlassroomDbHelper.TABLE_PLAY_EVENTS,
                "finalized = 0 AND listened_duration_ms <= 0",
                null
            )
            val cv = ContentValues().apply { put("finalized", 1) }
            val updated = db.update(
                GlassroomDbHelper.TABLE_PLAY_EVENTS,
                cv,
                "finalized = 0 AND listened_duration_ms > 0",
                null
            )
            changed = deleted > 0 || updated > 0
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed) {
            dbHelper.notifyInsightsChanged()
        }
    }

    suspend fun getAllPlayEvents(): List<PlayEvent> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<PlayEvent>()
        val cursor = db.query(
            GlassroomDbHelper.TABLE_PLAY_EVENTS,
            null,
            "listened_duration_ms > 0",
            null,
            null,
            null,
            "started_at DESC"
        )
        cursor.use { c ->
            val idxId = c.getColumnIndexOrThrow("id")
            val idxTrackId = c.getColumnIndexOrThrow("track_id")
            val idxTitle = c.getColumnIndexOrThrow("title")
            val idxArtist = c.getColumnIndexOrThrow("artist")
            val idxArtwork = c.getColumnIndexOrThrow("artwork_uri")
            val idxStartedAt = c.getColumnIndexOrThrow("started_at")
            val idxListened = c.getColumnIndexOrThrow("listened_duration_ms")
            val idxTrackDur = c.getColumnIndexOrThrow("track_duration_ms")
            val idxCompleted = c.getColumnIndexOrThrow("completed")
            val idxFinalized = c.getColumnIndexOrThrow("finalized")
            val idxCreatedAt = c.getColumnIndexOrThrow("created_at")

            while (c.moveToNext()) {
                list.add(
                    PlayEvent(
                        id = c.getLong(idxId),
                        trackId = c.getString(idxTrackId),
                        title = c.getString(idxTitle),
                        artist = c.getString(idxArtist),
                        artworkUri = c.getString(idxArtwork) ?: "",
                        startedAt = c.getLong(idxStartedAt),
                        listenedDurationMs = c.getLong(idxListened),
                        trackDurationMs = c.getLong(idxTrackDur),
                        completed = c.getInt(idxCompleted) == 1,
                        finalized = c.getInt(idxFinalized) == 1,
                        createdAt = c.getLong(idxCreatedAt)
                    )
                )
            }
        }
        list
    }

    /**
     * Reactive local Smart Playlists stream combining playlists, favorites, and play_events.
     */
    fun getSmartPlaylistsFlow(): Flow<List<SmartPlaylistBundle>> {
        return combine(
            dbHelper.playlistsVersion,
            dbHelper.favoritesVersion,
            dbHelper.insightsVersion
        ) { _, _, _ ->
            withContext(Dispatchers.IO) {
                val db = dbHelper.readableDatabase
                val favIds = readFavoriteTrackIds(db)
                val savedEntries = readSavedLibraryTrackEntries(db)
                val playEvents = getAllPlayEvents()
                SmartPlaylistGenerator.generateAll(
                    savedEntries = savedEntries,
                    playEvents = playEvents,
                    favoriteIds = favIds
                )
            }
        }
    }

    private fun readSavedLibraryTrackEntries(db: SQLiteDatabase): List<SavedLibraryTrackEntry> {
        val byId = LinkedHashMap<String, SavedLibraryTrackEntry>()

        val favQuery = """
            SELECT t.*, f.addedAt AS savedAt
            FROM ${GlassroomDbHelper.TABLE_TRACKS} t
            INNER JOIN ${GlassroomDbHelper.TABLE_FAVORITES} f ON t.id = f.trackId
            ORDER BY f.addedAt DESC
        """.trimIndent()
        db.rawQuery(favQuery, null).use { c ->
            val savedAtIdx = c.getColumnIndexOrThrow("savedAt")
            while (c.moveToNext()) {
                val track = mapCursorToTrack(c)
                byId[track.id] = SavedLibraryTrackEntry(track = track, addedAt = c.getLong(savedAtIdx))
            }
        }

        val plQuery = """
            SELECT t.*, MAX(p.createdAt) AS savedAt
            FROM ${GlassroomDbHelper.TABLE_TRACKS} t
            INNER JOIN ${GlassroomDbHelper.TABLE_PLAYLIST_TRACKS} pt ON t.id = pt.trackId
            INNER JOIN ${GlassroomDbHelper.TABLE_PLAYLISTS} p ON pt.playlistId = p.id
            GROUP BY t.id
            ORDER BY savedAt DESC
        """.trimIndent()
        db.rawQuery(plQuery, null).use { c ->
            val savedAtIdx = c.getColumnIndexOrThrow("savedAt")
            while (c.moveToNext()) {
                val track = mapCursorToTrack(c)
                val savedAt = c.getLong(savedAtIdx)
                val existing = byId[track.id]
                if (existing == null || savedAt > existing.addedAt) {
                    byId[track.id] = SavedLibraryTrackEntry(track = track, addedAt = savedAt)
                }
            }
        }

        return byId.values.toList()
    }

    private fun mapCursorToTrack(c: Cursor): Track {
        return Track(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            artist = c.getString(c.getColumnIndexOrThrow("artist")),
            album = c.getString(c.getColumnIndexOrThrow("album")) ?: "",
            thumbnail = c.getString(c.getColumnIndexOrThrow("thumbnail")) ?: "",
            duration = c.getInt(c.getColumnIndexOrThrow("duration")),
            source = c.getString(c.getColumnIndexOrThrow("source")) ?: "youtube",
            streamUrl = c.getString(c.getColumnIndexOrThrow("streamReference")) ?: ""
        )
    }

    private fun mapCursorToPlaylist(c: Cursor, trackCount: Int): Playlist {
        return Playlist(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            name = c.getString(c.getColumnIndexOrThrow("name")),
            description = c.getString(c.getColumnIndexOrThrow("description")) ?: "",
            artwork = c.getString(c.getColumnIndexOrThrow("artwork")) ?: "",
            source = c.getString(c.getColumnIndexOrThrow("source")) ?: "local",
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            trackCount = trackCount,
            isFavorite = c.getInt(c.getColumnIndexOrThrow("isFavorite")) == 1
        )
    }
}
