// Location: app/src/main/java/com/masud/moan/ui/theme/ThemePrefs.kt
// Theme choice, saved on the phone (SharedPreferences).
// One source of truth for the whole app — this is what was
// broken before: every screen read the theme from a different
// place (system theme in MainActivity, isSystemInDarkTheme()
// default in Spy / Third Eye, hardcoded dark=false in
// Clipboard, own Clip* colours in Clipboard), so the same app
// showed different dark shades on different pages and no
// button could change any of them.
//   - Default: follow the system theme.
//   - Sun / moon button (top-right, every page) or the drawer
//     theme row: saves an explicit choice, which then wins
//     over the system theme on every page, in every screen,
//     until the user changes it again.
package com.masud.moan.ui.theme

import android.content.Context

object ThemePrefs {
    private const val PREFS = "moan_theme"
    private const val KEY_MANUAL = "manual"
    private const val KEY_DARK = "dark"

    fun isDark(context: Context, systemDark: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (!prefs.getBoolean(KEY_MANUAL, false)) systemDark
        else prefs.getBoolean(KEY_DARK, systemDark)
    }

    fun setDark(context: Context, dark: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MANUAL, true)
            .putBoolean(KEY_DARK, dark)
            .apply()
    }
}
