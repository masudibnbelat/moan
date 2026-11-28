// Location: app/src/main/java/com/masud/moan/clipboard/ClipboardBootReceiver.kt
// Port of CalNyx ClipboardBootReceiver (2026-11-06), package renamed
// to com.masud.moan.clipboard. Logic identical.
// On BOOT_COMPLETED: restarts the clipboard listener service and
// prunes expired rows, so auto-save resumes after a reboot
// without the user having to open Moan first.
// Note: on some OEM builds a foreground service started from a
// boot receiver is delayed or refused — in that case listening
// still resumes the first time the user opens Moan (MainActivity
// starts the service, and the screen's checkNow() catches any
// copy made meanwhile).
// NOTE: this receiver must also be declared in AndroidManifest.xml
// (it is not yet — that file is outside the clipboard/ scope).
package com.masud.moan.clipboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClipboardBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        ClipboardService.start(context.applicationContext)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ClipboardRepository(context.applicationContext).pruneExpired()
            } catch (_: Exception) {
            }
        }
    }
}
