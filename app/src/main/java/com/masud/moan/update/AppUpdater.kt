// Location: app/src/main/java/com/masud/moan/update/AppUpdater.kt
// IN-APP UPDATE (2026-11-29): check GitHub releases for a
// newer Moan and install the APK from inside the app — no
// browser, no manual download. The drawer item "Update"
// (last in the drawer) opens UpdateScreen, which drives this.
//
// HOW IT WORKS
// 1. Check: GitHub API
//    https://api.github.com/repos/masudibnbelat/moan/releases/latest
//    (tag_name + the .apk asset's browser_download_url).
//    The API is unauthenticated, so it is limited to 60
//    requests/hour per IP — when it fails (403, network, no
//    JSON), fall back to the web redirect, exactly like
//    CalNyx's updater: GET
//    https://github.com/masudibnbelat/moan/releases/latest
//    with redirects OFF and read the Location header, which
//    ends in /releases/tag/vX.Y.Z. The tag then gives the
//    download URL directly, because `skoll release` uploads
//    the APK as moan-<tag>.apk (release.go: artifact =
//    ~/<repo>-<tag>.apk).
// 2. Download: the APK streams to cacheDir/moan-update.apk
//    (the existing FileProvider cache-path covers it).
// 3. Install: ACTION_VIEW on the FileProvider URI. Android
//    asks "Install unknown apps" the first time —
//    REQUEST_INSTALL_PACKAGES is in the manifest, and
//    canInstall() / openInstallSettings() handle that step.
// No auto-check, no background work: the user taps Check
// (or opens the Update page, which checks once).
package com.masud.moan.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object AppUpdater {

    private const val OWNER = "masudibnbelat"
    private const val REPO = "moan"
    private const val API_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    private const val LATEST_PAGE_URL = "https://github.com/$OWNER/$REPO/releases/latest"
    private const val APK_FILE_NAME = "moan-update.apk"

    // The check result. latestTag is null only when the check
    // failed completely (error explains why).
    data class UpdateCheck(
        val latestTag: String?,
        val apkUrl: String?,
        val error: String?
    )

    // UPDATE STATE (2026-11-29 fix46): the live state the
    // drawer footer shows — yellow while checking, green
    // when up to date, red when an update is available.
    enum class UpdateState { CHECKING, UP_TO_DATE, AVAILABLE, FAILED }

    data class UpdateStatus(
        val state: UpdateState,
        val latestTag: String?,
        val apkUrl: String?,
        val error: String?
    )

    // One check, mapped to the footer state. Never throws
    // (checkLatest() never throws).
    suspend fun checkStatus(currentVersion: String): UpdateStatus {
        val result = checkLatest()
        if (result.error != null) {
            return UpdateStatus(UpdateState.FAILED, null, null, result.error)
        }
        val tag = result.latestTag
            ?: return UpdateStatus(UpdateState.FAILED, null, null, "No release found yet.")
        return if (isNewer(tag, currentVersion)) {
            UpdateStatus(UpdateState.AVAILABLE, tag, result.apkUrl, null)
        } else {
            UpdateStatus(UpdateState.UP_TO_DATE, tag, null, null)
        }
    }

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Redirects OFF on purpose: the Location header IS the
    // answer (/releases/tag/vX.Y.Z).
    private val redirectClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    // The version this APK was built as (versionName), or "?"
    // when PackageManager cannot say.
    fun currentVersion(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
    }

    // "v1.0.2" vs "1.0.1": strip the v, compare part by part
    // as numbers, missing parts count as 0 ("1.0" < "1.0.1").
    // False on any garbage input — never offer a broken update.
    fun isNewer(latest: String, current: String): Boolean {
        val l = latest.trim().trimStart('v', 'V')
        val c = current.trim().trimStart('v', 'V')
        if (l.isEmpty() || c.isEmpty()) return false
        val lp = l.split(".")
        val cp = c.split(".")
        val n = maxOf(lp.size, cp.size)
        for (i in 0 until n) {
            val lv = lp.getOrNull(i)?.toIntOrNull() ?: return false
            val cv = cp.getOrNull(i)?.toIntOrNull() ?: 0
            if (lv != cv) return lv > cv
        }
        return false
    }

    // skoll release uploads the APK as moan-<tag>.apk, so the
    // download URL follows from the tag alone.
    fun apkUrlForTag(tag: String): String {
        return "https://github.com/$OWNER/$REPO/releases/download/$tag/$REPO-$tag.apk"
    }

    // API first, web-redirect fallback. Never throws.
    suspend fun checkLatest(): UpdateCheck = withContext(Dispatchers.IO) {
        // 1. GitHub API.
        try {
            val request = Request.Builder()
                .url(API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Moan-Updater")
                .build()
            apiClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name", "").trim()
                    if (tag.isNotEmpty()) {
                        var apkUrl: String? = null
                        val assets = json.optJSONArray("assets")
                        if (assets != null) {
                            for (i in 0 until assets.length()) {
                                val url = assets.optJSONObject(i)
                                    ?.optString("browser_download_url", "")
                                    .orEmpty()
                                if (url.endsWith(".apk", ignoreCase = true)) {
                                    apkUrl = url
                                    break
                                }
                            }
                        }
                        return@withContext UpdateCheck(
                            latestTag = tag,
                            apkUrl = apkUrl ?: apkUrlForTag(tag),
                            error = null
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to the redirect check below.
        }
        // 2. Web redirect fallback (no API, no rate limit).
        try {
            val request = Request.Builder()
                .url(LATEST_PAGE_URL)
                .header("User-Agent", "Moan-Updater")
                .build()
            redirectClient.newCall(request).execute().use { response ->
                val location = response.header("Location").orEmpty()
                val tag = location.substringAfter("/tag/", "").trim()
                if (tag.isNotEmpty()) {
                    return@withContext UpdateCheck(
                        latestTag = tag,
                        apkUrl = apkUrlForTag(tag),
                        error = null
                    )
                }
            }
            return@withContext UpdateCheck(
                latestTag = null,
                apkUrl = null,
                error = "No release found yet."
            )
        } catch (e: Exception) {
            val message = if (e is java.net.UnknownHostException) {
                "No internet connection."
            } else {
                "Could not check for updates. Try again."
            }
            return@withContext UpdateCheck(
                latestTag = null,
                apkUrl = null,
                error = message
            )
        }
    }

    // Streams the APK to cacheDir. onProgress gets 0..1, or -1
    // when the size is unknown. Returns the file, or null on
    // any failure (a partial file is deleted).
    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, APK_FILE_NAME)
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Moan-Updater")
                .build()
            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                val total = body.contentLength()
                var read = 0L
                body.byteStream().use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            if (total > 0) onProgress(read.toFloat() / total.toFloat())
                        }
                    }
                }
            }
            onProgress(1f)
            file
        } catch (_: Exception) {
            try {
                file.delete()
            } catch (_: Exception) {
            }
            null
        }
    }

    // Can this app install APKs right now (the "Install
    // unknown apps" toggle)? Android 8+.
    fun canInstall(context: Context): Boolean {
        return try {
            context.packageManager.canRequestPackageInstalls()
        } catch (_: Exception) {
            false
        }
    }

    // Opens the system screen where the user allows Moan to
    // install apps ("Allow from this source").
    fun openInstallSettings(context: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.packageName)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    // Hands the downloaded APK to the system installer.
    fun installApk(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "com.masud.moan.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    // Fallback when the download fails: the releases page in
    // the browser, where the APK can be downloaded by hand.
    fun openReleasesPage(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(LATEST_PAGE_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
