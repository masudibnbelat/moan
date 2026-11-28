// Location: app/src/main/java/com/masud/moan/hardcore/MoanControlPrefs.kt
package com.masud.moan.hardcore

import android.content.Context

object MoanControlPrefs {

    private const val PREFS = "moan_control_prefs"
    private const val KEY_BALL_ENABLED = "ball_enabled"
    private const val KEY_BALL_SIZE_DP = "ball_size_dp"
    private const val KEY_BALL_OPACITY = "ball_opacity_percent"
    private const val KEY_BALL_X = "ball_x"
    private const val KEY_BALL_Y = "ball_y"
    private const val KEY_BALL_TUCKED = "ball_tucked"
    private const val KEY_BALL_DARK = "ball_dark"
    private const val KEY_BALL_TUCK_ENABLED = "ball_tuck_enabled"
    private const val KEY_BALL_HIDE_FULLSCREEN = "ball_hide_fullscreen"
    private const val KEY_BALL_HIDE_GAMES = "ball_hide_games"
    private const val KEY_ORIENTATION = "orientation_mode"
    private const val KEY_TORCH_ON = "torch_on"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isBallEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_ENABLED, false)

    fun setBallEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_ENABLED, enabled).apply()
    }

    fun getBallSizeDp(context: Context): Int =
        prefs(context).getInt(KEY_BALL_SIZE_DP, 44).coerceIn(32, 64)

    fun setBallSizeDp(context: Context, dp: Int) {
        prefs(context).edit().putInt(KEY_BALL_SIZE_DP, dp.coerceIn(32, 64)).apply()
    }

    fun getBallOpacity(context: Context): Int =
        prefs(context).getInt(KEY_BALL_OPACITY, 70).coerceIn(30, 100)

    fun setBallOpacity(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_BALL_OPACITY, percent.coerceIn(30, 100)).apply()
    }

    fun getBallX(context: Context): Int = prefs(context).getInt(KEY_BALL_X, -1)
    fun getBallY(context: Context): Int = prefs(context).getInt(KEY_BALL_Y, -1)

    fun setBallPosition(context: Context, x: Int, y: Int) {
        prefs(context).edit().putInt(KEY_BALL_X, x).putInt(KEY_BALL_Y, y).apply()
    }

    fun isBallTucked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_TUCKED, false)

    fun setBallTucked(context: Context, tucked: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_TUCKED, tucked).apply()
    }

    // DARK BALL (2026-11-28, Balls page): black ball + white
    // letter, for light wallpapers. White is the default.
    fun isBallDark(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_DARK, false)

    fun setBallDark(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_DARK, dark).apply()
    }

    // TUCK (2026-11-28, Balls page): when off, the ball never
    // tucks into the edge — it rests flush against it. On by default.
    fun isBallTuckEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_TUCK_ENABLED, true)

    fun setBallTuckEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_TUCK_ENABLED, enabled).apply()
    }

    // AUTO-HIDE (2026-11-28 fix37): hide the ball in
    // fullscreen apps / in games. Off by default. Watched
    // by AppLockService; needs Accessibility on.
    fun isBallHideFullscreen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_HIDE_FULLSCREEN, false)

    fun setBallHideFullscreen(context: Context, hide: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_HIDE_FULLSCREEN, hide).apply()
    }

    fun isBallHideGames(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BALL_HIDE_GAMES, false)

    fun setBallHideGames(context: Context, hide: Boolean) {
        prefs(context).edit().putBoolean(KEY_BALL_HIDE_GAMES, hide).apply()
    }

    // Orientation: "up" (0 deg), "down" (180 deg), "normal" (0 deg,
    // no overlay — the phone's own Normal), "auto".
    fun getOrientationMode(context: Context): String =
        prefs(context).getString(KEY_ORIENTATION, "auto") ?: "auto"

    fun setOrientationMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_ORIENTATION, mode).apply()
    }

    fun isTorchOn(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TORCH_ON, false)

    fun setTorchOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_TORCH_ON, on).apply()
    }
}
