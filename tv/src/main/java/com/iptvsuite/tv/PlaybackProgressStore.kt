package com.iptvsuite.tv

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal class PlaybackProgressStore private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NAME (
                video_url TEXT PRIMARY KEY NOT NULL,
                position_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun getPosition(videoUrl: String): Long? =
        readableDatabase.query(
            TABLE_NAME,
            arrayOf(COLUMN_POSITION_MS),
            "$COLUMN_VIDEO_URL = ?",
            arrayOf(videoUrl),
            null,
            null,
            null,
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }

    fun savePosition(videoUrl: String, positionMs: Long) {
        if (positionMs <= 0) return
        val values = ContentValues().apply {
            put(COLUMN_VIDEO_URL, videoUrl)
            put(COLUMN_POSITION_MS, positionMs)
        }
        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_NAME,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        if (rowId == -1L) throw android.database.sqlite.SQLiteException("Could not save playback position")
    }

    /** Forget the saved position (used when a video was watched to the end). */
    fun savePositionOrClear(videoUrl: String) {
        writableDatabase.delete(TABLE_NAME, "$COLUMN_VIDEO_URL = ?", arrayOf(videoUrl))
    }

    companion object {
        const val DATABASE_NAME = "playback_progress.db"
        const val DATABASE_VERSION = 1
        const val TABLE_NAME = "video_progress"
        const val COLUMN_VIDEO_URL = "video_url"
        const val COLUMN_POSITION_MS = "position_ms"

        @Volatile
        private var instance: PlaybackProgressStore? = null

        fun getInstance(context: Context): PlaybackProgressStore =
            instance ?: synchronized(this) {
                instance ?: PlaybackProgressStore(context.applicationContext).also { instance = it }
            }
    }
}
