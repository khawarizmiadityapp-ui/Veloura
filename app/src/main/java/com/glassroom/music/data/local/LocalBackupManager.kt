package com.glassroom.music.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VelouraBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val tracks: List<BackupTrackRow> = emptyList(),
    val playlists: List<BackupPlaylistRow> = emptyList(),
    val playlistTracks: List<BackupPlaylistTrackRow> = emptyList(),
    val favorites: List<BackupFavoriteRow> = emptyList(),
    val playEvents: List<BackupPlayEventRow> = emptyList()
)

data class BackupTrackRow(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val thumbnail: String,
    val duration: Int,
    val source: String,
    val streamReference: String
)

data class BackupPlaylistRow(
    val id: String,
    val name: String,
    val description: String,
    val artwork: String,
    val source: String,
    val createdAt: Long,
    val isFavorite: Int
)

data class BackupPlaylistTrackRow(
    val playlistId: String,
    val trackId: String,
    val position: Int
)

data class BackupFavoriteRow(
    val trackId: String,
    val addedAt: Long
)

data class BackupPlayEventRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String,
    val startedAt: Long,
    val listenedDurationMs: Long,
    val trackDurationMs: Long,
    val completed: Int,
    val finalized: Int,
    val createdAt: Long
)

data class BackupSummary(
    val playlistCount: Int,
    val favoriteCount: Int,
    val playEventCount: Int
)

/**
 * 100% local offline Backup & Restore manager for Veloura's SQLite database.
 * Uses Android Storage Access Framework (SAF) URIs so no cloud server or extra storage permission is required.
 */
class LocalBackupManager(private val dbHelper: GlassroomDbHelper) {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun exportToUri(context: Context, uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val payload = readDatabaseSnapshot()
            val json = gson.toJson(payload)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext Result.failure(Exception("Tidak dapat membuka file tujuan"))

            Result.success(
                BackupSummary(
                    playlistCount = payload.playlists.size,
                    favoriteCount = payload.favorites.size,
                    playEventCount = payload.playEvents.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext Result.failure(Exception("Tidak dapat membaca file cadangan"))

            val payload = gson.fromJson(json, VelouraBackupPayload::class.java)
                ?: return@withContext Result.failure(Exception("Format file cadangan tidak valid"))

            mergeSnapshotIntoDatabase(payload)

            Result.success(
                BackupSummary(
                    playlistCount = payload.playlists.size,
                    favoriteCount = payload.favorites.size,
                    playEventCount = payload.playEvents.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readDatabaseSnapshot(): VelouraBackupPayload {
        val db = dbHelper.readableDatabase
        val tracks = mutableListOf<BackupTrackRow>()
        db.query(GlassroomDbHelper.TABLE_TRACKS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                tracks.add(
                    BackupTrackRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        artist = c.getString(c.getColumnIndexOrThrow("artist")),
                        album = c.getString(c.getColumnIndexOrThrow("album")) ?: "",
                        thumbnail = c.getString(c.getColumnIndexOrThrow("thumbnail")) ?: "",
                        duration = c.getInt(c.getColumnIndexOrThrow("duration")),
                        source = c.getString(c.getColumnIndexOrThrow("source")) ?: "youtube",
                        streamReference = c.getString(c.getColumnIndexOrThrow("streamReference")) ?: ""
                    )
                )
            }
        }

        val playlists = mutableListOf<BackupPlaylistRow>()
        db.query(GlassroomDbHelper.TABLE_PLAYLISTS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                playlists.add(
                    BackupPlaylistRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        description = c.getString(c.getColumnIndexOrThrow("description")) ?: "",
                        artwork = c.getString(c.getColumnIndexOrThrow("artwork")) ?: "",
                        source = c.getString(c.getColumnIndexOrThrow("source")) ?: "local",
                        createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
                        isFavorite = c.getInt(c.getColumnIndexOrThrow("isFavorite"))
                    )
                )
            }
        }

        val playlistTracks = mutableListOf<BackupPlaylistTrackRow>()
        db.query(GlassroomDbHelper.TABLE_PLAYLIST_TRACKS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                playlistTracks.add(
                    BackupPlaylistTrackRow(
                        playlistId = c.getString(c.getColumnIndexOrThrow("playlistId")),
                        trackId = c.getString(c.getColumnIndexOrThrow("trackId")),
                        position = c.getInt(c.getColumnIndexOrThrow("position"))
                    )
                )
            }
        }

        val favorites = mutableListOf<BackupFavoriteRow>()
        db.query(GlassroomDbHelper.TABLE_FAVORITES, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                favorites.add(
                    BackupFavoriteRow(
                        trackId = c.getString(c.getColumnIndexOrThrow("trackId")),
                        addedAt = c.getLong(c.getColumnIndexOrThrow("addedAt"))
                    )
                )
            }
        }

        val playEvents = mutableListOf<BackupPlayEventRow>()
        db.query(GlassroomDbHelper.TABLE_PLAY_EVENTS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                playEvents.add(
                    BackupPlayEventRow(
                        trackId = c.getString(c.getColumnIndexOrThrow("track_id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        artist = c.getString(c.getColumnIndexOrThrow("artist")),
                        artworkUri = c.getString(c.getColumnIndexOrThrow("artwork_uri")) ?: "",
                        startedAt = c.getLong(c.getColumnIndexOrThrow("started_at")),
                        listenedDurationMs = c.getLong(c.getColumnIndexOrThrow("listened_duration_ms")),
                        trackDurationMs = c.getLong(c.getColumnIndexOrThrow("track_duration_ms")),
                        completed = c.getInt(c.getColumnIndexOrThrow("completed")),
                        finalized = c.getInt(c.getColumnIndexOrThrow("finalized")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }

        return VelouraBackupPayload(
            tracks = tracks,
            playlists = playlists,
            playlistTracks = playlistTracks,
            favorites = favorites,
            playEvents = playEvents
        )
    }

    private fun mergeSnapshotIntoDatabase(payload: VelouraBackupPayload) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            payload.tracks.forEach { t ->
                val cv = ContentValues().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("thumbnail", t.thumbnail)
                    put("duration", t.duration)
                    put("source", t.source)
                    put("streamReference", t.streamReference)
                }
                db.insertWithOnConflict(GlassroomDbHelper.TABLE_TRACKS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            payload.playlists.forEach { p ->
                val cv = ContentValues().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("artwork", p.artwork)
                    put("source", p.source)
                    put("createdAt", p.createdAt)
                    put("isFavorite", p.isFavorite)
                }
                db.insertWithOnConflict(GlassroomDbHelper.TABLE_PLAYLISTS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            payload.playlistTracks.forEach { pt ->
                val cv = ContentValues().apply {
                    put("playlistId", pt.playlistId)
                    put("trackId", pt.trackId)
                    put("position", pt.position)
                }
                db.insertWithOnConflict(GlassroomDbHelper.TABLE_PLAYLIST_TRACKS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            payload.favorites.forEach { f ->
                val cv = ContentValues().apply {
                    put("trackId", f.trackId)
                    put("addedAt", f.addedAt)
                }
                db.insertWithOnConflict(GlassroomDbHelper.TABLE_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            // Avoid duplicating identical play_events by checking (track_id, started_at)
            payload.playEvents.forEach { ev ->
                val exists = db.query(
                    GlassroomDbHelper.TABLE_PLAY_EVENTS,
                    arrayOf("id"),
                    "track_id = ? AND started_at = ?",
                    arrayOf(ev.trackId, ev.startedAt.toString()),
                    null,
                    null,
                    null
                ).use { it.moveToFirst() }
                if (!exists) {
                    val cv = ContentValues().apply {
                        put("track_id", ev.trackId)
                        put("title", ev.title)
                        put("artist", ev.artist)
                        put("artwork_uri", ev.artworkUri)
                        put("started_at", ev.startedAt)
                        put("listened_duration_ms", ev.listenedDurationMs)
                        put("track_duration_ms", ev.trackDurationMs)
                        put("completed", ev.completed)
                        put("finalized", 1)
                        put("created_at", ev.createdAt)
                    }
                    db.insert(GlassroomDbHelper.TABLE_PLAY_EVENTS, null, cv)
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        dbHelper.notifyPlaylistsChanged()
        dbHelper.notifyFavoritesChanged()
        dbHelper.notifyHistoryChanged()
        dbHelper.notifyInsightsChanged()
    }
}
