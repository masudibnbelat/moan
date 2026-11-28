// Location: app/src/main/java/com/masud/moan/navigation/ToolRoute.kt
package com.masud.moan.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolRoute(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    HOME("Home", "All tools", Icons.Default.Home),
    MOAN("Moan", "Sound, vibrate, silent", Icons.Default.MusicNote),
    HARDCORE("Hardcore", "Power & orientation", Icons.Default.PowerSettingsNew),
    // OUTLINE CIRCLE (2026-11-28 fix35): the filled Circle
    // read as a solid white disc (a "white bg") as a watermark.
    BALLS("Balls", "Floating ball", Icons.Default.RadioButtonUnchecked),
    NETWORK("Network", "Switcher + WhatsApp", Icons.Default.SignalCellularAlt),
    CLIPBOARD("Clipboard", "Auto-saved copies", Icons.Default.ContentPaste),
    SPY("Spy", "Secret camera recorder", Icons.Default.Videocam),
    // SHORTER (2026-11-28 fix37): "Screen share & camera
    // live" truncated to "camera l..." on the Home card.
    THIRD_EYE("Third Eye", "Screen & camera live", Icons.Default.Visibility)
    // APP LOCK REMOVED (2026-11-28): not needed in Moan.
    // (It stays in CalNyx.)
}
