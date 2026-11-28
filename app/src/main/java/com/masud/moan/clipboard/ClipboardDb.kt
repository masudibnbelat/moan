// Location: app/src/main/java/com/masud/moan/clipboard/ClipboardDb.kt
// Port of the CalNyx clipboard store (ClipboardDatabase +
// ClipboardDao, 2026-11-06), re-implemented on plain SQLite:
// Moan has no Room/KSP, so the Room Database + DAO surface is
// reproduced here on SQLiteOpenHelper with identical table,
// columns and queries. One row per copy event. Same text twice
// = two rows, by design. Fully offline, file "clipboard.db".
package com.masud.moan.clipboard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ClipboardDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "clipboard.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE clipboard_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "type TEXT NOT NULL DEFAULT 'TEXT', " +
                "text TEXT NOT NULL DEFAULT '', " +
                "imagePath TEXT, " +
                "note TEXT, " +
                "createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v1 (Moan) had only id / text / createdAt. Add the
            // CalNyx columns, keeping every existing row: old rows
            // are TEXT rows, updatedAt backfilled from createdAt.
            db.execSQL("ALTER TABLE clipboard_items ADD COLUMN type TEXT NOT NULL DEFAULT 'TEXT'")
            db.execSQL("ALTER TABLE clipboard_items ADD COLUMN imagePath TEXT")
            db.execSQL("ALTER TABLE clipboard_items ADD COLUMN note TEXT")
            db.execSQL("ALTER TABLE clipboard_items ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE clipboard_items SET updatedAt = createdAt")
        }
    }

    fun insert(item: ClipboardItem): Long {
        val values = ContentValues().apply {
            put("type", item.type)
            put("text", item.text)
            put("imagePath", item.imagePath)
            put("note", item.note)
            put("createdAt", item.createdAt)
            put("updatedAt", item.updatedAt)
        }
        return writableDatabase.insert("clipboard_items", null, values)
    }

    fun update(item: ClipboardItem) {
        val values = ContentValues().apply {
            put("type", item.type)
            put("text", item.text)
            put("imagePath", item.imagePath)
            put("note", item.note)
            put("createdAt", item.createdAt)
            put("updatedAt", item.updatedAt)
        }
        writableDatabase.update("clipboard_items", values, "id = ?", arrayOf(item.id.toString()))
    }

    fun getAll(): List<ClipboardItem> {
        readableDatabase.query(
            "clipboard_items", null, null, null, null, null,
            "createdAt DESC"
        ).use { cursor -> return readItems(cursor) }
    }

    fun search(query: String): List<ClipboardItem> {
        readableDatabase.query(
            "clipboard_items", null,
            "text LIKE ? OR note LIKE ?",
            arrayOf("%$query%", "%$query%"), null, null,
            "createdAt DESC"
        ).use { cursor -> return readItems(cursor) }
    }

    fun deleteById(id: Long) {
        writableDatabase.delete("clipboard_items", "id = ?", arrayOf(id.toString()))
    }

    fun deleteOlderThan(cutoff: Long): Int {
        return writableDatabase.delete(
            "clipboard_items", "createdAt < ?", arrayOf(cutoff.toString())
        )
    }

    fun deleteAll() {
        writableDatabase.delete("clipboard_items", null, null)
    }

    fun imagePathsOlderThan(cutoff: Long): List<String> {
        val paths = mutableListOf<String>()
        readableDatabase.query(
            "clipboard_items", arrayOf("imagePath"),
            "createdAt < ? AND imagePath IS NOT NULL",
            arrayOf(cutoff.toString()), null, null, null
        ).use {
            val col = it.getColumnIndexOrThrow("imagePath")
            while (it.moveToNext()) {
                it.getString(col)?.let { path -> paths.add(path) }
            }
        }
        return paths
    }

    fun countByImagePath(path: String): Int {
        readableDatabase.query(
            "clipboard_items", arrayOf("COUNT(*)"),
            "imagePath = ?", arrayOf(path), null, null, null
        ).use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    private fun readItems(cursor: android.database.Cursor): List<ClipboardItem> {
        val items = mutableListOf<ClipboardItem>()
        val idCol = cursor.getColumnIndexOrThrow("id")
        val typeCol = cursor.getColumnIndexOrThrow("type")
        val textCol = cursor.getColumnIndexOrThrow("text")
        val imageCol = cursor.getColumnIndexOrThrow("imagePath")
        val noteCol = cursor.getColumnIndexOrThrow("note")
        val createdCol = cursor.getColumnIndexOrThrow("createdAt")
        val updatedCol = cursor.getColumnIndexOrThrow("updatedAt")
        while (cursor.moveToNext()) {
            items.add(
                ClipboardItem(
                    id = cursor.getLong(idCol),
                    type = cursor.getString(typeCol) ?: "TEXT",
                    text = cursor.getString(textCol) ?: "",
                    imagePath = cursor.getString(imageCol),
                    note = cursor.getString(noteCol),
                    createdAt = cursor.getLong(createdCol),
                    updatedAt = cursor.getLong(updatedCol)
                )
            )
        }
        return items
    }
}
