// Location: app/src/main/java/com/masud/moan/applock/AppLockManager.kt
// APP LOCK REMOVED (2026-11-28). The locked-packages list,
// sessions, pending package and decoy flags are all gone —
// nothing in Moan locks an app any more (that stays in
// CalNyx). The ONLY thing left is the Accessibility check
// Hardcore and the ball panel use: is the AppLockService
// actually enabled in Settings, so Power Menu / Lock Screen
// / Screenshot can work.
package com.masud.moan.applock

import android.content.Context
import android.provider.Settings
import android.text.TextUtils

object AppLockManager {

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED, 0
            ) != 1
        ) return false
        val services = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expectedShort = "${context.packageName}/.applock.AppLockService"
        val expectedFull = "${context.packageName}/${context.packageName}.applock.AppLockService"
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(services)
        while (splitter.hasNext()) {
            val service = splitter.next()
            if (service == expectedShort || service == expectedFull) return true
        }
        return false
    }
}
