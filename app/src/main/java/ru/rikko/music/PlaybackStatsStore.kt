package ru.rikko.music

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class PlaybackStats(val uri: String, val plays: Int, val skips: Int, val lastPlayed: Long)

/** Private local counters; never writes statistics into media files or the Yandex account. */
class PlaybackStatsStore(context: Context) : SQLiteOpenHelper(context, "vako_playback_stats.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE play_stats(uri TEXT PRIMARY KEY, plays INTEGER NOT NULL DEFAULT 0, " +
            "skips INTEGER NOT NULL DEFAULT 0, last_played INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    @Synchronized
    fun recordPlay(uri: String, whenMs: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val changed = db.update("play_stats", ContentValues().apply {
                put("last_played", whenMs)
            }, "uri=?", arrayOf(uri))
            if (changed == 0) db.insertWithOnConflict("play_stats", null, ContentValues().apply {
                put("uri", uri)
                put("last_played", whenMs)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            db.execSQL("UPDATE play_stats SET plays=plays+1 WHERE uri=?", arrayOf(uri))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun recordSkip(uri: String) {
        writableDatabase.execSQL("UPDATE play_stats SET skips=skips+1 WHERE uri=?", arrayOf(uri))
    }

    fun mostPlayed(limit: Int = 100): List<PlaybackStats> {
        val result = mutableListOf<PlaybackStats>()
        readableDatabase.query("play_stats", arrayOf("uri", "plays", "skips", "last_played"),
            null, null, null, null, "plays DESC, last_played DESC", limit.coerceIn(1, 500).toString()).use { cursor ->
            while (cursor.moveToNext()) result += PlaybackStats(cursor.getString(0), cursor.getInt(1),
                cursor.getInt(2), cursor.getLong(3))
        }
        return result
    }

    fun clear() { writableDatabase.delete("play_stats", null, null) }
}
