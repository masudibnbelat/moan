// Location: app/src/main/java/com/masud/moan/spy/ScreenRecordStarterActivity.kt
// Transparent starter for screen recording from the floating
// ball (2026-11-27). No UI, no panel: it fires the system's
// own screen-capture dialog directly and finishes, so starting
// a recording during a video call does not open any activity
// that would shrink the call — only the system dialog appears,
// and the call comes back to full screen by itself when the
// recording starts. The dialog itself is Android's rule and
// cannot be skipped (once per recording).
// Launched by: ball long-press (FloatingBallService) and the
// ball panel's Screen Record button (which finishes first).
// Mutual exclusion lives here too (a camera recording blocks
// it; Camera Live / Screen Stream stop first), so every entry
// point behaves the same.
package com.masud.moan.spy

import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.masud.moan.thirdeye.CameraLiveService
import com.masud.moan.thirdeye.ScreenStreamService

class ScreenRecordStarterActivity : ComponentActivity() {

    // The system asks once per recording, with its own dialog
    // (Android's rule - the "Start now" step cannot be
    // skipped). OK = the service starts with the granted
    // token, using the mic + quality saved in the Spy
    // settings. Cancel = toast, then close.
    private val screenRecordLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            SpyScreenRecordService.start(
                this,
                result.resultCode,
                result.data!!,
                SpyService.savedMicEnabled(this),
                SpyService.savedQuality(this)
            )
        } else {
            Toast.makeText(
                this,
                "Screen recording was not allowed.",
                Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Works from the lock screen too, like the ball.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) setShowWhenLocked(true)
        // Toggle: a running screen recording stops instead.
        if (SpyScreenRecordService.isRecording || SpyScreenRecordService.isStarting) {
            SpyScreenRecordService.stop(this)
            finish()
            return
        }
        // Two recordings at once would be a mess, so while a
        // camera recording runs this refuses.
        if (SpyService.isRecording || SpyService.isStarting) {
            Toast.makeText(
                this,
                "Stop the camera recording first.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
            return
        }
        // Mutual exclusion: stop Camera Live and Screen Stream
        // before starting, so only one live stream runs at a
        // time. Both calls are guarded and safe when nothing
        // is running.
        try {
            CameraLiveService.stop(this)
        } catch (_: Exception) {
        }
        try {
            ScreenStreamService.stop(this)
        } catch (_: Exception) {
        }
        val manager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        try {
            screenRecordLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Screen recording is not available on this phone.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }
}
