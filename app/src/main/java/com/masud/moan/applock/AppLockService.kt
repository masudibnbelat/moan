// Location: app/src/main/java/com/masud/moan/applock/AppLockService.kt
// Accessibility service — APP LOCK REMOVED (2026-11-28).
// This service NO LONGER watches apps or blocks anything:
// the App Lock page is gone from Moan (it stays in CalNyx).
// What remains, because Hardcore and the ball panel still
// need it, is the Accessibility hook for the three global
// actions — Power dialog, Lock screen, official Screenshot —
// plus the OrientationGuard refresh on connect. The service
// must still be enabled in Settings > Accessibility for
// Power Menu / Lock Screen / Screenshot to work.
// (PowerService is a separate service; untouched.)
//
// AUTO-HIDE (2026-11-28 fix37): the service also watches
// the foreground app (TYPE_WINDOW_STATE_CHANGED) and hides
// the floating ball in games and in fullscreen apps, when
// those switches are on in the Balls page. The ball comes
// back by itself when the user leaves the app. This needs
// canRetrieveWindowContent (for the fullscreen bounds check)
// and FLAG_RETRIEVE_INTERACTIVE_WINDOWS (for the window
// list) — see app_lock_service_config.xml. Nothing is
// blocked or recorded: the package name is only compared
// against the game category and the window bounds.
package com.masud.moan.applock

import com.masud.moan.hardcore.FloatingBallService
import com.masud.moan.hardcore.MoanControlPrefs
import com.masud.moan.hardcore.OrientationGuard

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityWindowInfo
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent

class AppLockService : AccessibilityService() {

    companion object {
        private var instance: AppLockService? = null

        // Hardcore calls these. False = Accessibility not on /
        // service not running. True = action was sent.
        fun requestPowerDialog(): Boolean {
            return try {
                instance?.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
                ) == true
            } catch (_: Exception) {
                false
            }
        }

        fun requestLockScreen(): Boolean {
            return try {
                instance?.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
                ) == true
            } catch (_: Exception) {
                false
            }
        }

        // Ball panel calls this. Uses the phone's OFFICIAL
        // screenshot (Android 9+). False = Accessibility off
        // or Android 8 and below.
        fun requestOfficialScreenshot(): Boolean {
            return try {
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return false
                instance?.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                ) == true
            } catch (_: Exception) {
                false
            }
        }
    }

    // True while the ball is hidden by auto-hide (not by the
    // user turning it off). Only then may this service show
    // it again — it never touches a ball the user hid himself.
    private var ballAutoHidden = false

    // Game check cache: a PackageManager call on every window
    // change would be wasteful, and a package's category
    // never changes while it is installed.
    private val gameCache = mutableMapOf<String, Boolean>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // Orientation guard: re-apply the saved rotation mode
        // (up / down) if the system reset it, and keep watching
        // while a locked mode is saved. No-op in Auto mode.
        try {
            OrientationGuard.refresh(this)
        } catch (_: Exception) {
        }
        // NO serviceInfo override here (fix38): the service's
        // capabilities come from app_lock_service_config.xml
        // (event types, flags, canRetrieveWindowContent).
        // Setting serviceInfo in code REPLACES the XML — and
        // canRetrieveWindowContent cannot be assigned from
        // Kotlin (the compiler treats it as a val), so an
        // override here would silently drop the fullscreen
        // check's window access.
    }

    // AUTO-HIDE (2026-11-28 fix37): on every foreground-app
    // change, hide the ball in games / fullscreen apps (if
    // those switches are on in the Balls page) and show it
    // again when the user leaves them.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // Inside Moan itself the ball always stays: the user
        // is configuring it (Balls page, ball panel).
        if (pkg == packageName) {
            if (ballAutoHidden) {
                ballAutoHidden = false
                FloatingBallService.show(this)
            }
            return
        }
        val hideFullscreen = MoanControlPrefs.isBallHideFullscreen(this)
        val hideGames = MoanControlPrefs.isBallHideGames(this)
        if (!hideFullscreen && !hideGames) {
            if (ballAutoHidden) {
                ballAutoHidden = false
                FloatingBallService.show(this)
            }
            return
        }
        val shouldHide = (hideGames && isGame(pkg)) ||
            (hideFullscreen && isFullscreen())
        if (shouldHide && !ballAutoHidden) {
            ballAutoHidden = true
            FloatingBallService.hide(this)
        } else if (!shouldHide && ballAutoHidden) {
            ballAutoHidden = false
            FloatingBallService.show(this)
        }
    }

    // A game = the Play Store category. Sideloaded games may
    // report CATEGORY_UNDEFINED — those are not hidden.
    private fun isGame(pkg: String): Boolean {
        gameCache[pkg]?.let { return it }
        val result = try {
            packageManager.getApplicationInfo(pkg, 0).category ==
                ApplicationInfo.CATEGORY_GAME
        } catch (_: Exception) {
            false
        }
        gameCache[pkg] = result
        return result
    }

    // Fullscreen = the foreground window covers the whole
    // display AND no system window (status bar / nav bar) is
    // visible. The bounds alone are not enough: edge-to-edge
    // apps also cover the display without being fullscreen,
    // so the status-bar check keeps the ball from hiding at
    // random. Best-effort: if window content is unavailable
    // this returns false (ball stays).
    private fun isFullscreen(): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return false
        return try {
            val r = Rect()
            root.getBoundsInScreen(r)
            val dm = resources.displayMetrics
            val coversDisplay = r.top == 0 && r.bottom >= dm.heightPixels &&
                r.left == 0 && r.right >= dm.widthPixels
            if (!coversDisplay) return false
            val wins = try {
                windows
            } catch (_: Exception) {
                null
            }
            // No window list at all (flag missing, empty list)
            // -> trust the bounds alone.
            if (wins.isNullOrEmpty()) return true
            wins.none { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        } catch (_: Exception) {
            false
        } finally {
            try {
                root.recycle()
            } catch (_: Exception) {
            }
        }
    }

    override fun onDestroy() {
        if (instance == this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}
}
