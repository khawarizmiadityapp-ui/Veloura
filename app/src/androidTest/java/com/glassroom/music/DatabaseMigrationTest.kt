package com.glassroom.music

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glassroom.music.data.local.GlassroomDbHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private class LegacyV2DbHelper(context: Context, dbName: String) :
        SQLiteOpenHelper(context, dbName, null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE tracks (id TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT, thumbnail TEXT, duration INTEGER DEFAULT 0, source TEXT DEFAULT 'youtube', streamReference TEXT)")
            db.execSQL("CREATE TABLE playlists (id TEXT PRIMARY KEY, name TEXT NOT NULL, description TEXT, artwork TEXT, source TEXT DEFAULT 'local', createdAt INTEGER DEFAULT 0, isFavorite INTEGER DEFAULT 0)")
            db.execSQL("CREATE TABLE playlist_tracks (id INTEGER PRIMARY KEY AUTOINCREMENT, playlistId TEXT NOT NULL, trackId TEXT NOT NULL, position INTEGER DEFAULT 0, UNIQUE(playlistId, trackId))")
            db.execSQL("CREATE TABLE favorite_tracks (trackId TEXT PRIMARY KEY, addedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE history_tracks (trackId TEXT PRIMARY KEY, playedAt INTEGER NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    @Test
    fun upgradeV2ToV3_preservesExistingUserTablesAndCreatesPlayEvents() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(GlassroomDbHelper.DATABASE_NAME)

        // Seed a legacy v2 database with existing user data
        val legacy = LegacyV2DbHelper(context, GlassroomDbHelper.DATABASE_NAME)
        legacy.writableDatabase.use { db ->
            db.insert("tracks", null, ContentValues().apply {
                put("id", "t_keep")
                put("title", "Starboy")
                put("artist", "The Weeknd")
                put("duration", 230)
            })
            db.insert("playlists", null, ContentValues().apply {
                put("id", "pl_keep")
                put("name", "My Chill Mix")
            })
            db.insert("favorite_tracks", null, ContentValues().apply {
                put("trackId", "t_keep")
                put("addedAt", 1700000000000L)
            })
        }
        legacy.close()

        // Open with v3 GlassroomDbHelper to trigger onUpgrade(2 -> 3)
        val upgraded = GlassroomDbHelper(context)
        upgraded.writableDatabase.use { db ->
            // Existing playlist & favorite must survive untouched
            db.rawQuery("SELECT COUNT(*) FROM playlists WHERE id = 'pl_keep'", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            db.rawQuery("SELECT COUNT(*) FROM favorite_tracks WHERE trackId = 't_keep'", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            // New play_events table must exist and accept inserts
            val insertedId = db.insert(
                GlassroomDbHelper.TABLE_PLAY_EVENTS,
                null,
                ContentValues().apply {
                    put("track_id", "t_keep")
                    put("title", "Starboy")
                    put("artist", "The Weeknd")
                    put("started_at", 1700000000000L)
                    put("listened_duration_ms", 45000L)
                    put("track_duration_ms", 230000L)
                    put("completed", 0)
                    put("finalized", 1)
                    put("created_at", 1700000000000L)
                }
            )
            assertTrue(insertedId > 0L)
        }
        upgraded.close()
    }
}
