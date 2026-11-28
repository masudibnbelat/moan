// Location: app/src/main/java/com/masud/moan/spy/SpyStore.kt
// Spy file store — HIDDEN format, NO encryption (2026-11-27,
// user decision: nobody must find the files, but the app
// must stay fast, smooth and light). A recording is plain
// mp4 bytes saved with a .dat extension in the app's
// private storage — gallery and file managers do not see
// it as a video, and internal storage is private to Moan
// anyway. Play is FileProvider straight from the file
// (MIME video/mp4, so players open it), Download copies it
// to Movies/Moan as a normal .mp4. No encrypt step, no
// decrypt step, no temp copies, no extra CPU on big video
// files — recording stops and plays start at once. Play gave
// ZERO feedback on tap (user's video:
// tap on Play, ripple only, no note, no Toast, no player,
// even 1.5s later):
//  1. resolveActivity REMOVED. On Android 11+ the manifest
//     <queries> only declares MAIN/LAUNCHER intents, so
//     resolveActivity() for a video VIEW intent can return
//     null even when VLC / Gallery ARE installed - and the
//     old code then returned "no_player" without ever
//     calling startActivity(). Now startActivity() is
//     called directly in try/catch: if no player exists it
//     throws ActivityNotFoundException and that becomes
//     "no_player". startActivity with an implicit intent is
//     NOT blocked by package visibility, so the player
//     chooser opens at once.
//  Everything else from V6 is kept: folders, thumbnails,
//  Rename, Delete dropping the cached thumbnail.
package com.masud.moan.spy

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SpyStore {

    // Hidden format: plain mp4 bytes, .dat extension — not a
    // media extension, so nothing outside Moan recognises
    // the file as a video.
    const val EXT = ".dat"
    const val DEFAULT_FOLDER = "My Spy"
    private const val DIR = "spy"

    fun dir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    private fun sanitizeName(raw: String): String? {
        val clean = raw.trim()
            .replace(Regex("[/\\\\:*?\"<>|]"), "")
            .replace(Regex("\\s+"), " ")
            .take(40)
            .trim()
        if (clean.isEmpty() || clean == "." || clean == "..") return null
        return clean
    }

    fun folderDir(context: Context, folder: String): File {
        val name = sanitizeName(folder) ?: DEFAULT_FOLDER
        return File(dir(context), name).apply { if (!exists()) mkdirs() }
    }

    // Move loose root .dat files into the permanent folder.
    // Old plain .mp4 recordings (from before the hidden
    // format) become .dat too — same bytes, new name.
    fun ensureMigrated(context: Context) {
        val root = dir(context)
        val target = folderDir(context, DEFAULT_FOLDER)
        root.listFiles()
            ?.filter { it.isFile && it.name.endsWith(EXT) && !it.name.startsWith(".tmp_") }
            ?.forEach { file ->
                var dest = File(target, file.name)
                var i = 1
                while (dest.exists()) {
                    dest = File(target, file.name.removeSuffix(EXT) + "_$i$EXT")
                    i++
                }
                try {
                    if (!file.renameTo(dest)) {
                        file.copyTo(dest, overwrite = false)
                        file.delete()
                    }
                } catch (_: Exception) {}
            }
        dir(context).listFiles()
            ?.filter { it.isDirectory }
            ?.forEach { folderDir ->
                folderDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".mp4") }
                    ?.forEach { file ->
                        val dest = File(folderDir, file.name.removeSuffix(".mp4") + EXT)
                        if (!dest.exists()) {
                            try {
                                if (!file.renameTo(dest)) {
                                    file.copyTo(dest, overwrite = false)
                                    file.delete()
                                }
                            } catch (_: Exception) {}
                        }
                    }
            }
    }

    fun listFolders(context: Context): List<String> {
        ensureMigrated(context)
        folderDir(context, DEFAULT_FOLDER)
        val folders = dir(context).listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
        val rest = folders.filter { it != DEFAULT_FOLDER }
        return listOf(DEFAULT_FOLDER) + rest
    }

    fun folderCount(context: Context, folder: String): Int =
        listVideosInFolder(context, folder).size

    fun listVideosInFolder(context: Context, folder: String): List<File> {
        val files = folderDir(context, folder).listFiles()
            ?.filter { it.isFile && it.name.endsWith(EXT) && it.length() > 0 }
            ?: emptyList()
        return files.sortedByDescending { it.lastModified() }
    }

    // All videos, across all folders.
    fun listVideos(context: Context): List<File> {
        return listFolders(context)
            .flatMap { listVideosInFolder(context, it) }
            .sortedByDescending { it.lastModified() }
    }

    fun createFolder(context: Context, rawName: String): Boolean {
        val name = sanitizeName(rawName) ?: return false
        val f = File(dir(context), name)
        if (f.exists()) return f.isDirectory
        return try {
            f.mkdirs()
        } catch (_: Exception) {
            false
        }
    }

    fun moveVideo(context: Context, file: File, targetFolder: String): Boolean {
        val target = sanitizeName(targetFolder) ?: return false
        if (file.parentFile?.name == target) return false
        if (!file.exists()) return false
        val destDir = folderDir(context, target)
        var dest = File(destDir, file.name)
        var i = 1
        while (dest.exists()) {
            dest = File(destDir, file.name.removeSuffix(EXT) + "_$i$EXT")
            i++
        }
        return try {
            val ok = if (file.renameTo(dest)) true
            else {
                file.copyTo(dest, overwrite = false)
                file.delete()
            }
            if (ok) dropCache(context, file)
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun newVideoFile(context: Context): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(folderDir(context, DEFAULT_FOLDER), "SPY_$stamp$EXT")
    }

    fun newScreenVideoFile(context: Context): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(folderDir(context, DEFAULT_FOLDER), "SR_$stamp$EXT")
    }

    fun displayName(file: File): String =
        file.name.removeSuffix(EXT)

    fun displayDate(file: File): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
            .format(Date(file.lastModified()))

    fun sizeText(file: File): String {
        val bytes = file.length()
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%d KB", bytes / 1024)
    }

    // Drops the cached thumbnail too, so a deleted video never
    // leaves a stale preview behind.
    fun deleteVideo(context: Context, file: File): Boolean {
        return try {
            dropCache(context, file)
            file.delete()
        } catch (_: Exception) {
            false
        }
    }

    private fun dropCache(context: Context, file: File) {
        try { File(context.cacheDir, "thumb_" + displayName(file) + ".jpg").delete() } catch (_: Exception) {}
    }

    fun renameVideo(context: Context, file: File, newNameRaw: String): File? {
        val clean = sanitizeName(newNameRaw) ?: return null
        if (clean == displayName(file)) return file
        val dest = File(file.parentFile, clean + EXT)
        if (dest.exists()) return null
        return try {
            val ok = if (file.renameTo(dest)) true
            else {
                file.copyTo(dest, overwrite = false)
                file.delete()
            }
            if (!ok) return null
            dropCache(context, file)
            dest
        } catch (_: Exception) {
            null
        }
    }

    private fun thumbFile(context: Context, file: File): File =
        File(context.cacheDir, "thumb_" + displayName(file) + ".jpg")

    // Thumbnail straight from the .dat file itself
    // (MediaMetadataRetriever reads the mp4 bytes — the
    // extension does not matter) — no temp copy. Called in
    // the background when the page opens. Returns null when
    // no frame can be read.
    fun prepareThumbnail(context: Context, file: File): File? {
        val thumb = thumbFile(context, file)
        if (thumb.exists() && thumb.length() > 0 && thumb.lastModified() >= file.lastModified()) {
            return thumb
        }
        if (!file.exists() || file.length() <= 0) return null
        return try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val frame = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return null
                val scaled = if (frame.width > 320) {
                    val h = (frame.height * 320.0 / frame.width).toInt()
                    Bitmap.createScaledBitmap(frame, 320, h, true)
                } else {
                    frame
                }
                FileOutputStream(thumb).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                }
                if (scaled !== frame) frame.recycle()
                if (!thumb.exists() || thumb.length() <= 0) null else thumb
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            null
        }
    }

    // External player only. Returns null on success, otherwise
    // one of: "no_file", "no_fileprovider", "no_player",
    // "start_failed". The file plays straight from the app's
    // private storage via FileProvider — no temp copy. The
    // file is a .dat, but its bytes are mp4 and the intent
    // carries MIME video/mp4, so players open it.
    // No resolveActivity() check: on Android 11+ it can return
    // null for a video intent even when players ARE installed
    // (package visibility - the manifest <queries> does not
    // declare a video VIEW intent), which made Play fail
    // without ever trying. startActivity() is called directly;
    // if truly no player exists it throws
    // ActivityNotFoundException and that becomes "no_player".
    fun playVideoError(context: Context, file: File): String? {
        if (!file.exists() || file.length() <= 0) return "no_file"
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            return "no_fileprovider"
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            null
        } catch (e: android.content.ActivityNotFoundException) {
            "no_player"
        } catch (_: Exception) {
            "start_failed"
        }
    }

    fun playVideo(context: Context, file: File): Boolean =
        playVideoError(context, file) == null

    // Copy the file straight to Movies/Moan — no decrypt,
    // no temp.
    fun exportToGallery(context: Context, file: File): Boolean {
        return try {
            if (!file.exists() || file.length() <= 0) return false
            val fileName = displayName(file) + ".mp4"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Moan")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val movies = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "Moan"
                ).apply { if (!exists()) mkdirs() }
                val dest = File(movies, fileName)
                FileInputStream(file).use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                context.sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(dest)))
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
