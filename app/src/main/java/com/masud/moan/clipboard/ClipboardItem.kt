// Location: app/src/main/java/com/masud/moan/clipboard/ClipboardItem.kt
// Port of CalNyx ClipboardItem (2026-11-06), package renamed to
// com.masud.moan.clipboard. Room annotations removed: Moan uses
// plain SQLite (ClipboardDb.kt), no Room/KSP — same fields, same
// defaults, same rules. One row per copy event. The SAME text
// copied twice = TWO rows (no UNIQUE constraint on text, by design).
// Newest first is done by the query (ORDER BY createdAt DESC).
// type is "TEXT" or "IMAGE". For a pure image row, text is ""
// and imagePath points at a JPEG inside filesDir/clipboard_images/.
// note is an optional caption, editable from the card (images only
// use it as their caption; text rows keep it null).
package com.masud.moan.clipboard

data class ClipboardItem(
    val id: Long = 0L,
    val type: String = "TEXT", // "TEXT" or "IMAGE"
    val text: String = "",
    val imagePath: String? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
