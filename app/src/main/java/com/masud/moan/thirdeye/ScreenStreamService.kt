// Location: app/src/main/java/com/masud/moan/thirdeye/ScreenStreamService.kt
// NEW FILE - live screen streaming to any browser (2026-11-21).
//
// How it works (the relay is server.js in this same delivery):
//   1. MediaProjection captures the screen into an ImageReader
//      (same system capture dialog as screen recording - Android
//      shows it every time, it cannot be skipped).
//   2. Each frame is scaled down and JPEG-encoded on a background
//      thread, then sent as a binary WebSocket frame to the relay.
//   3. The relay forwards frames to every viewer that joined the
//      room with the right password. A viewer only needs a browser:
//      https://<relay>/?room=ABC123
//   4. No STUN / TURN / port forwarding: phone and viewers both
//      connect OUT to the relay, so it works on mobile data and
//      through any NAT. The price is latency (~1-2 s) and the relay
//      must be running (Render free tier sleeps after ~15 min idle,
//      so the first connection after a sleep takes ~30-60 s to wake).
//
// RETRY FIX (2026-11-21): the first build stopped at once when the
// relay was asleep - OkHttp's 10 s connect timeout fired while
// Render was still waking up, and its 10 s read timeout dropped
// the stream whenever no viewer had joined yet (the relay sends
// nothing until someone joins). Now: connect timeout 60 s, NO
// read timeout, and up to 3 reconnects (5 s apart) while starting,
// so a sleeping relay gets time to wake up instead of killing
// the stream. Only after the retries fail does it stop, with a
// note saying the relay may be waking up.
//
// Password is mandatory, at least 2 characters (enforced here and
// on the relay). The password is never in the share link - the
// viewer types it on the page.
//
// DIAGNOSIS (2026-11-21): every connect / failure is logged with
// tag "ScreenStream", so `adb logcat -d -s ScreenStream` shows
// exactly where a stream dies (wrong host, relay asleep, denied
// capture, ...).
//
// Needs in app/build.gradle.kts (dependencies block):
//   implementation("com.squareup.okhttp3:okhttp:4.12.0")
// And in AndroidManifest.xml (inside <application>):
//   <service android:name=".thirdeye.ScreenStreamService"
//       android:foregroundServiceType="mediaProjection"
//       android:exported="false" />
// (FOREGROUND_SERVICE_MEDIA_PROJECTION permission is already needed
//  by ScreenRecordService - if it is declared, do not add it twice.)
//
// Honest limits: the stream stops if the phone locks or the screen
// turns off (MediaProjection ends). Keep the screen on while
// streaming. Sound is NOT streamed - picture only.
package com.masud.moan.thirdeye

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Size
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class ScreenStreamService : Service() {

    companion object {
        const val ACTION_START = "com.masud.moan.thirdeye.SCREEN_STREAM_START"
        const val ACTION_STOP = "com.masud.moan.thirdeye.SCREEN_STREAM_STOP"
        private const val NOTIF_ID = 2003
        private const val CHANNEL_ID = "moan_screen_stream"
        private const val TAG = "ScreenStream"
        private const val MAX_RETRIES = 3
        private const val RETRY_DELAY_MS = 5000L

        @Volatile
        var isStreaming: Boolean = false
            private set

        @Volatile
        var isStarting: Boolean = false
            private set

        // Room code + share link, set when the relay answers "created".
        @Volatile
        var roomCode: String? = null
            private set

        @Volatile
        var streamUrl: String? = null
            private set

        @Volatile
        var viewerCount: Int = 0
            private set

        @Volatile
        var startedAtMillis: Long = 0L
            private set

        // Last failure, for the UI to show once. takeError() reads
        // it and clears it, so it is not shown twice.
        @Volatile
        private var lastError: String? = null

        fun takeError(): String? {
            val e = lastError
            lastError = null
            return e
        }

        fun start(
            context: Context,
            resultCode: Int,
            data: Intent,
            password: String,
            relayUrl: String,
            quality: String
        ) {
            val intent = Intent(context, ScreenStreamService::class.java).apply {
                action = ACTION_START
                putExtra("resultCode", resultCode)
                putExtra("resultData", data)
                putExtra("password", password)
                putExtra("relayUrl", relayUrl)
                putExtra("quality", quality)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            // CRASH FIX (2026-11-28): do NOT start the service
            // just to stop it. startForegroundService() gives the
            // service ~5 s to call startForeground(), but the
            // ACTION_STOP path never does - so stopping a service
            // that was not running kills the whole app with
            // ForegroundServiceDidNotStartInTimeException. This
            // is what killed Camera Live's Start tap: startHost
            // stops Screen Stream + Spy first. (The same fix was
            // already in CameraLiveService.stop() and
            // SpyScreenRecordService.stop() since 2026-11-21;
            // this one was missed.) When nothing is running or
            // starting there is nothing to stop, so skip it.
            if (!isStreaming && !isStarting) return
            val intent = Intent(context, ScreenStreamService::class.java).apply {
                action = ACTION_STOP
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var streamThread: HandlerThread? = null
    private var streamHandler: Handler? = null
    private var client: OkHttpClient? = null
    private var socket: WebSocket? = null

    // True only after the relay answered "created" - frames are
    // sent only then, never into the void.
    @Volatile
    private var wsReady: Boolean = false
    @Volatile
    private var isStopping: Boolean = false

    private var password: String = ""
    private var relayUrl: String = ""
    private var jpegQuality: Int = 60
    private var targetWidth: Int = 720
    private var frameIntervalMs: Long = 166L // ~6 fps
    private var lastSentAt: Long = 0L
    private var retryCount: Int = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // Screen turned off / locked, or the system ended
            // the capture - the stream cannot continue.
            stopStreaming()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopStreaming()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startStreaming(intent)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startStreaming(intent: Intent) {
        if (isStreaming || isStarting) return
        password = intent.getStringExtra("password") ?: ""
        relayUrl = (intent.getStringExtra("relayUrl") ?: "").trim().trimEnd('/')
        val quality = intent.getStringExtra("quality") ?: "Medium"
        when (quality) {
            "Low" -> { targetWidth = 480; jpegQuality = 45; frameIntervalMs = 250L }
            "High" -> { targetWidth = 960; jpegQuality = 75; frameIntervalMs = 125L }
            else -> { targetWidth = 720; jpegQuality = 60; frameIntervalMs = 166L }
        }
        // Foreground FIRST (2026-11-28): this service was started
        // with startForegroundService(), so it MUST call
        // startForeground() before any stopSelf() - the old code
        // validated password / URL / result first and called
        // stopSelf() on failure WITHOUT ever going foreground,
        // which kills the app with
        // ForegroundServiceDidNotStartInTimeException. (CameraLive
        // already does foreground-first in these paths.) The
        // mediaProjection type must also be active before
        // getMediaProjection (Android 14 rule).
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIF_ID, buildNotification())
            }
        } catch (_: Exception) {
            try { startForeground(NOTIF_ID, buildNotification()) } catch (_: Exception) {}
        }
        if (password.length < 2) {
            lastError = "Password must be at least 2 characters."
            stopSelf()
            return
        }
        if (!relayUrl.startsWith("http://") && !relayUrl.startsWith("https://")) {
            lastError = "Set your relay server URL in Settings first."
            stopSelf()
            return
        }
        val resultCode = intent.getIntExtra("resultCode", Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra("resultData", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra("resultData")
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return
        }
        retryCount = 0
        isStarting = true
        Log.i(TAG, "startStreaming relay=$relayUrl quality=$quality")
        val thread = HandlerThread("ScreenStream").apply { start() }
        streamThread = thread
        streamHandler = Handler(thread.looper)
        streamHandler?.post { startStreamingInternal(resultCode, data) }
    }

    private fun startStreamingInternal(resultCode: Int, data: Intent) {
        try {
            val manager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, data) ?: run {
                isStarting = false
                Log.e(TAG, "getMediaProjection returned null")
                lastError = "Screen capture was not allowed."
                cleanup()
                stopSelf()
                return
            }
            mediaProjection = projection
            try {
                projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {
            }
            val metrics = resources.displayMetrics
            val size = chooseStreamSize(targetWidth)
            val reader = ImageReader.newInstance(
                size.width, size.height, PixelFormat.RGBA_8888, 2
            )
            imageReader = reader
            reader.setOnImageAvailableListener({ r -> onFrameAvailable(r) }, streamHandler)
            virtualDisplay = projection.createVirtualDisplay(
                "MoanScreenStream",
                size.width,
                size.height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                null
            ) ?: run {
                isStarting = false
                lastError = "Could not start screen capture."
                cleanup()
                stopSelf()
                return
            }
            connectSocket()
        } catch (_: Exception) {
            isStarting = false
            lastError = "Could not start screen capture."
            cleanup()
            stopSelf()
        }
    }

    // Stream size: the screen's own aspect, scaled so the width
    // fits the quality setting. Even dimensions, like video.
    private fun chooseStreamSize(targetW: Int): Size {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val scale = if (screenW > targetW) targetW.toFloat() / screenW.toFloat() else 1f
        var outW = (screenW * scale).toInt()
        var outH = (screenH * scale).toInt()
        if (outW % 2 == 1) outW--
        if (outH % 2 == 1) outH--
        return Size(maxOf(outW, 2), maxOf(outH, 2))
    }

    private fun connectSocket() {
        // Timeouts for a relay that may be waking up (Render free
        // tier sleeps after ~15 min idle): 60 s to connect, and NO
        // read timeout - the relay sends nothing until a viewer
        // joins, and a 10 s read timeout would drop a healthy
        // stream with no viewers yet.
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        client = httpClient
        val request = Request.Builder()
            .url(ScreenStreamPrefs.wsUrl(relayUrl))
            .build()
        Log.i(TAG, "connecting to " + ScreenStreamPrefs.wsUrl(relayUrl))
        socket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== socket) return
                retryCount = 0
                Log.i(TAG, "socket open, asking relay for a room")
                // Ask the relay for a room. The password goes in
                // this message only - never in the share link.
                try {
                    webSocket.send(
                        JSONObject()
                            .put("type", "create")
                            .put("password", password)
                            .toString()
                    )
                } catch (_: Exception) {
                    onSocketFailure()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== socket) return
                try {
                    val msg = JSONObject(text)
                    when (msg.optString("type")) {
                        "created" -> {
                            val code = msg.optString("room")
                            if (code.isEmpty()) {
                                fail("Relay did not return a room code.")
                                return
                            }
                            retryCount = 0
                            roomCode = code
                            Log.i(TAG, "created room=$code")
                            streamUrl = ScreenStreamPrefs.streamLink(relayUrl, code, password)
                            viewerCount = 0
                            startedAtMillis = System.currentTimeMillis()
                            isStarting = false
                            isStreaming = true
                            wsReady = true
                            updateNotification()
                        }
                        "viewers" -> {
                            viewerCount = msg.optInt("count", viewerCount)
                        }
                        "error" -> {
                            Log.e(TAG, "relay error: " + msg.optString("message"))
                            fail(msg.optString("message", "Relay error."))
                        }
                    }
                } catch (_: Exception) {
                    // A bad message is not a reason to kill the stream.
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // The relay never sends us frames - ignore.
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== socket) return
                if (!isStreaming && !isStarting) return
                Log.e(TAG, "socket failed: " + t.message + " http=" + (response?.code ?: -1), t)
                onSocketFailure()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== socket) return
                Log.w(TAG, "socket closed code=$code reason=$reason")
                if (isStarting) {
                    onSocketFailure()
                } else if (isStreaming) {
                    stopStreaming()
                }
            }
        })
    }

    // A socket failure while STARTING is usually the relay waking
    // up: retry a few times instead of stopping at once. A failure
    // mid-stream still stops it - the link is already out, and a
    // silent reconnect would leave viewers hanging.
    private fun onSocketFailure() {
        if (isStreaming) {
            fail("Connection to the relay server was lost.")
            return
        }
        if (isStarting && retryCount < MAX_RETRIES && !isStopping) {
            retryCount++
            Log.w(TAG, "retrying in 5s (attempt $retryCount/$MAX_RETRIES)")
            closeSocket()
            streamHandler?.postDelayed(
                { if (!isStreaming && !isStopping) connectSocket() },
                RETRY_DELAY_MS
            )
        } else {
            fail("Could not reach the relay server. It may be waking up - wait a minute and try again.")
        }
    }

    private fun closeSocket() {
        try { socket?.close(1000, null) } catch (_: Exception) {}
        socket = null
        try { client?.dispatcher?.executorService?.shutdown() } catch (_: Exception) {}
        client = null
    }

    private fun fail(message: String) {
        lastError = message
        Log.e(TAG, "fail: $message")
        streamHandler?.post { stopStreaming() } ?: stopStreaming()
    }

    private fun onFrameAvailable(reader: ImageReader) {
        if (!wsReady) {
            // Not joined yet - drop the frame, keep the reader clear.
            try { reader.acquireLatestImage()?.close() } catch (_: Exception) {}
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastSentAt < frameIntervalMs) {
            try { reader.acquireLatestImage()?.close() } catch (_: Exception) {}
            return
        }
        val image: Image = try {
            reader.acquireLatestImage() ?: return
        } catch (_: Exception) {
            return
        }
        lastSentAt = now
        try {
            val bytes = imageToJpeg(image) ?: return
            try { socket?.send(ByteString.of(*bytes)) } catch (_: Exception) {}
        } finally {
            try { image.close() } catch (_: Exception) {}
        }
    }

    // Image -> JPEG bytes. The plane's row stride can be wider
    // than the image (padding), so the bitmap is built at the
    // row width and cropped to the real width.
    private fun imageToJpeg(image: Image): ByteArray? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowWidth = if (pixelStride > 0) rowStride / pixelStride else image.width
            val bitmap = Bitmap.createBitmap(
                rowWidth, image.height, Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            val cropped = if (rowWidth != image.width) {
                Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            cropped.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            if (cropped !== bitmap) cropped.recycle()
            bitmap.recycle()
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun stopStreaming() {
        synchronized(this) {
            if (isStopping) return
            isStopping = true
        }
        wsReady = false
        closeSocket()
        cleanup()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        isStopping = false
        stopSelf()
    }

    private fun cleanup() {
        try { streamHandler?.removeCallbacksAndMessages(null) } catch (_: Exception) {}
        try { imageReader?.close() } catch (_: Exception) {}
        imageReader = null
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { mediaProjection?.unregisterCallback(projectionCallback) } catch (_: Exception) {}
        try { mediaProjection?.stop() } catch (_: Exception) {}
        mediaProjection = null
        try { streamThread?.quitSafely() } catch (_: Exception) {}
        streamThread = null
        streamHandler = null
        isStreaming = false
        isStarting = false
        wsReady = false
        retryCount = 0
        roomCode = null
        streamUrl = null
        viewerCount = 0
        startedAtMillis = 0L
    }

    override fun onDestroy() {
        if (isStreaming || isStarting) {
            wsReady = false
            try { socket?.close(1000, null) } catch (_: Exception) {}
            cleanup()
        }
        super.onDestroy()
    }

    private fun updateNotification() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification())
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Screen stream", NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            nm.createNotificationChannel(channel)
        }
        val stopIntent = Intent(this, ScreenStreamService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = roomCode?.let { "Room $it - tap Stop to end the stream." }
            ?: "Connecting to the relay server..."
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle("Moan - Streaming screen")
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(0, "Stop", stopPending)
            .build()
    }
}
