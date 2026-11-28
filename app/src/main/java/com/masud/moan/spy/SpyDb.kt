// Location: app/src/main/java/com/masud/moan/spy/SpyDb.kt
// Spy recordings index on plain SQLite (2026-11-27).
// Offline rule for the whole app: ONLY Screen Share and
// Camera Live use the internet (the relay server). Everything
// else is fully offline:
//   - Clipboard: already plain SQLite (ClipboardDb.kt).
//   - Spy: recordings live as hidden .dat files (plain mp4
//     bytes, .dat extension) in app internal storage;
//     THIS database is the list the Spy page reads — the
//     screen never scans the folders itself. The FILES are
//     still the truth: if a file is deleted, its row is
//     deleted on the next sync; if the database is lost,
//     the files are still there and the index rebuilds.
//   - Moan / Hardcore / Network: no storage at all, they read
//     the phone's own settings (AudioManager, system settings).
// No Room / KSP needed — plain SQLiteOpenHelper, same as
// ClipboardDb.
package com.masud.moan.spy

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

class SpyDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "spy.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE spy_recordings (" +
                "path TEXT PRIMARY KEY, " +
                "name TEXT NOT NULL, " +
                "folder TEXT NOT NULL, " +
                "kind TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, " +
                "sizeBytes INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_spy_folder ON spy_recordings(folder, createdAt DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 is the first version; nothing to migrate yet.
    }

    // SR_ = screen recording, SPY_ = camera recording.
    // (The extension is .dat for both now, so the name
    // prefix is what tells them apart.)
    private fun kindOf(file: File): String =
        if (file.name.startsWith("SR_")) "screen" else "camera"

    // Rebuild the index for one folder from the files on disk.
    // Best-effort: any failure here must never break the Spy
    // page — the caller falls back to the files on disk.
    fun syncFolder(context: Context, folder: String) {
        try {
            val files = SpyStore.listVideosInFolder(context, folder)
            val livePaths = files.map { it.absolutePath }.toSet()
            val db = writableDatabase
            db.beginTransaction()
            try {
                for (file in files) {
                    val values = ContentValues().apply {
                        put("path", file.absolutePath)
                        put("name", SpyStore.displayName(file))
                        put("folder", folder)
                        put("kind", kindOf(file))
                        put("createdAt", file.lastModified())
                        put("sizeBytes", file.length())
                    }
                    db.insertWithOnConflict(
                        "spy_recordings", null, values,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
                // Drop rows whose file no longer exists.
                readableDatabase.query(
                    "spy_recordings", arrayOf("path"),
                    "folder = ?", arrayOf(folder), null, null, null
                ).use { cursor ->
                    val col = cursor.getColumnIndexOrThrow("path")
                    val stale = mutableListOf<String>()
                    while (cursor.moveToNext()) {
                        val path = cursor.getString(col)
                        if (path !in livePaths) stale.add(path)
                    }
                    for (path in stale) {
                        db.delete("spy_recordings", "path = ?", arrayOf(path))
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (_: Exception) {
        }
    }

    // The list the Spy page shows: file paths from SQLite,
    // newest first. Never throws — an empty list on failure.
    fun getVideosInFolder(folder: String): List<File> {
        return try {
            readableDatabase.query(
                "spy_recordings", arrayOf("path"),
                "folder = ?", arrayOf(folder), null, null,
                "createdAt DESC"
            ).use { cursor ->
                val col = cursor.getColumnIndexOrThrow("path")
                val out = mutableListOf<File>()
                while (cursor.moveToNext()) {
                    val f = File(cursor.getString(col))
                    if (f.exists()) out.add(f)
                }
                out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun countInFolder(folder: String): Int {
        return try {
            readableDatabase.query(
                "spy_recordings", arrayOf("COUNT(*)"),
                "folder = ?", arrayOf(folder), null, null, null
            ).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        } catch (_: Exception) {
            0
        }
    }
}
