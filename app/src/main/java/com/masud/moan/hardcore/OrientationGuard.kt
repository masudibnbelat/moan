// Location: app/src/main/java/com/masud/moan/hardcore/OrientationGuard.kt
// Orientation guard, ported from CalNyx OrientationGuard
// (rotate-sync, 2026-11-22): watches the system rotation setting
// and puts the saved mode back. Watches Normal too (0 deg).
package com.masud.moan.hardcore

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings

object OrientationGuard {

    private var observer: ContentObserver? = null

    private fun savedMode(context: Context): String =
        MoanControlPrefs.getOrientationMode(context)

    // Re-apply the saved mode now, and (un)register the watcher.
    // Call this whenever the mode changes and whenever a host
    // service starts. Safe to call many times.
    fun refresh(context: Context) {
        val appContext = context.applicationContext
        val mode = savedMode(appContext)
        if (mode == "auto") {
            stop(appContext)
            return
        }
        if (mode == "normal") {
            // NORMAL = (auto-rotate OFF, USER_ROTATION 0).
            // Put (0, 0) back if the system reset it, then
            // keep watching - the realme reset happens ~2s
            // after leaving the app, and the ball / Hardcore
            // screen are not around to re-apply it then.
            val (auto, userRot) = readSystemValues(appContext)
            if (auto != 0 || userRot != 0) {
                setMode(appContext, "normal")
            }
            start(appContext)
            return
        }
        if (readMode(appContext) != mode) {
            setMode(appContext, mode)
        }
        start(appContext)
    }

    fun stop(context: Context) {
        val appContext = context.applicationContext
        observer?.let {
            try {
                appContext.contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {
            }
            observer = null
        }
    }

    private fun start(context: Context) {
        if (observer != null) return
        val appContext = context.applicationContext
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val mode = savedMode(appContext)
                if (mode == "auto") return
                if (mode == "normal") {
                    // Compare RAW values: readMode() maps
                    // (0, 0) to "up", which would make the
                    // guard write on every single change.
                    // After setMode the values are (0, 0),
                    // so the next onChange does nothing.
                    val (auto, userRot) = readSystemValues(appContext)
                    if (auto != 0 || userRot != 0) {
                        setMode(appContext, "normal")
                    }
                    return
                }
                // Something (system / another app / quick tile)
                // changed the rotation - put the saved mode back.
                // No loop: after setMode the value already equals
                // the saved mode, so the next onChange does nothing.
                if (readMode(appContext) != mode) {
                    setMode(appContext, mode)
                }
            }
        }
        try {
            val resolver = appContext.contentResolver
            resolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false, obs
            )
            resolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.USER_ROTATION),
                false, obs
            )
            // Broad net as well: any change to the system
            // settings table fires the check, so a reset done
            // through any URI is still caught. The check itself
            // is two cheap reads and only writes on mismatch.
            resolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true, obs
            )
            observer = obs
        } catch (_: Exception) {
            observer = null
        }
    }

    // Read the current system mode. Same logic as
    // MoanControlScreen.readOrientationMode.
    private fun readMode(context: Context): String {
        return try {
            val resolver = context.contentResolver
            val auto = Settings.System.getInt(
                resolver, Settings.System.ACCELEROMETER_ROTATION, 1
            )
            if (auto == 1) "auto"
            else when (Settings.System.getInt(
                resolver, Settings.System.USER_ROTATION, 0
            )) {
                2 -> "down"
                else -> "up"
            }
        } catch (_: Exception) {
            savedMode(context)
        }
    }

    // The raw system values: (ACCELEROMETER_ROTATION,
    // USER_ROTATION). Normal is (0, 0) - the same numbers as
    // "up", so the mode string alone cannot tell them apart;
    // the SAVED mode decides what (0, 0) means.
    private fun readSystemValues(context: Context): Pair<Int, Int> {
        return try {
            val resolver = context.contentResolver
            val auto = Settings.System.getInt(
                resolver, Settings.System.ACCELEROMETER_ROTATION, 1
            )
            val userRot = Settings.System.getInt(
                resolver, Settings.System.USER_ROTATION, 0
            )
            auto to userRot
        } catch (_: Exception) {
            1 to 0
        }
    }

    // Write the system setting. Same as MoanControlScreen.
    private fun setMode(context: Context, mode: String): Boolean {
        if (!Settings.System.canWrite(context)) return false
        return try {
            val resolver = context.contentResolver
            when (mode) {
                "up" -> {
                    Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
                    Settings.System.putInt(resolver, Settings.System.USER_ROTATION, 0)
                }
                "down" -> {
                    Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
                    Settings.System.putInt(resolver, Settings.System.USER_ROTATION, 2)
                }
                "normal" -> {
                    // NORMAL = the phone's own default: 0 deg,
                    // auto-rotate OFF. Video players can still
                    // force landscape - they do not touch this.
                    Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
                    Settings.System.putInt(resolver, Settings.System.USER_ROTATION, 0)
                }
                else -> {
                    Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
