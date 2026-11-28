// Location: app/src/main/java/com/masud/moan/network/WhatsAppOpenerActivity.kt
// WHATSAPP OPENER (2026-11-28 fix40) — ported from CalNyx.
// Picks up a phone number tapped in ANY other app (Messenger,
// Signal, WhatsApp, Telegram, browser, ...) and opens that
// number's WhatsApp chat.
//
// Declared in the manifest with intent filters for tel:
// (VIEW + DIAL) and for wa.me links, so Android offers Moan
// in the chooser when a number is tapped anywhere — the
// chooser shows Moan's icon with the label "Open in
// WhatsApp". This activity has no UI: it extracts the
// number, opens WhatsApp through WhatsAppHelper, and
// finishes. If the number is missing or invalid, it just
// finishes silently.
//
// Note: tapping a number will now show a chooser (Phone vs
// Moan). Pick Moan when you want WhatsApp, Phone when you
// want to call. That is how the reference "Open in WhatsApp"
// app works too.
package com.masud.moan.network

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity

class WhatsAppOpenerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = extractNumber(intent)
        if (number != null) {
            WhatsAppHelper.openChat(this, number)
        }
        finish()
    }

    // tel:01712345678 -> "01712345678". A wa.me link, if one
    // ever reaches here, gives its last path segment.
    private fun extractNumber(intent: Intent?): String? {
        val data: Uri = intent?.data ?: return null
        return when (data.scheme) {
            "tel" -> data.schemeSpecificPart
            "http", "https" -> data.lastPathSegment
            else -> null
        }
    }
}
