// Location: app/src/main/java/com/masud/moan/hardcore/OrientationBootReceiver.kt
package com.masud.moan.hardcore

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class OrientationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val mode = MoanControlPrefs.getOrientationMode(context)
        if (mode == "up" || mode == "down" || mode == "normal") {
            OrientationService.apply(context, mode)
        }
        if (MoanControlPrefs.isBallEnabled(context)) {
            FloatingBallService.start(context)
        }
    }
}
