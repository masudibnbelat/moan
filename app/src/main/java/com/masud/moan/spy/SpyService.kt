// Location: app/src/main/java/com/masud/moan/spy/SpyService.kt
// Ported from CalNyx BlueFilmService.kt. Only the package name
// and BlueFilm -> Spy renames changed; logic identical.
// FIX for "record click hangs":
//  - Camera open + MediaRecorder.prepare() used to run on the
//    main thread (onStartCommand). prepare() can block for a
//    long time and the UI freezes / ANRs.
//  - Now startForeground() runs on the main thread only, then
//    ALL heavy work is posted to the camera HandlerThread.
//  - Added isStarting guard: a second tap while the camera is
//    still opening is ignored instead of opening the camera
//    twice and deadlocking.
//  - Recording state is only set to true in onConfigured,
//    after the session is really running. The screen polls
//    this flag instead of guessing, so it cannot get stuck
//    showing "Recording" when nothing is recording.
//  - Quality config added: 720p (1280x720) or 1080p
//    (1920x1080), saved in spy_prefs as video_quality.
//    If the camera does not offer that exact size, the
//    closest size at or below it is used.
//  - V3: PARTIAL_WAKE_LOCK acquired on start, released on stop,
//    so recording keeps going when the screen turns off / locks.
//    Needs WAKE_LOCK permission in the manifest.
//  - V5: FIX for a stop that could run TWICE at the same
//    time - once from ACTION_STOP on the main thread, once
//    from CameraDevice.onError / onDisconnected on the
//    camera thread. Both saved the same tmp file to the
//    same timestamped name and interleaved it. Now an
//    isStopping guard lets only the first call in.
//    The save writes to dest.tmp, checks dest length == tmp
//    length, retries once if it does not match, and only
//    then renames it to the real name. A bad save leaves
//    nothing in the list. cleanup() also no longer deletes
//    tmpFile while a stop is in progress.
//  - Everything else is unchanged: Camera2 + MediaRecorder,
//    no preview, foreground service type camera, video-only,
//    plain .mp4 save on stop, offline. NO encryption
//    anywhere (2026-11-27, user decision).
package com.masud.moan.spy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.Size
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.masud.moan.hardcore.FloatingBallService
import java.io.File

class SpyService : Service() {

    companion object {
        const val ACTION_START = "com.masud.moan.spy.START"
        const val ACTION_STOP = "com.masud.moan.spy.STOP"
        const val EXTRA_FACING = "camera_facing"
        private const val PREFS = "spy_prefs"
        private const val KEY_FACING = "camera_facing"
        private const val KEY_QUALITY = "video_quality"
        private const val KEY_MIC = "mic_enabled"
        private const val NOTIF_ID = 2001
        private const val CHANNEL_ID = "spy_rec"

        @Volatile
        var isRecording: Boolean = false
            private set

        @Volatile
        var isStarting: Boolean = false
            private set

        @Volatile
        var startedAtMillis: Long = 0L
            private set

        @Volatile
        var currentFacing: Int = CameraCharacteristics.LENS_FACING_BACK
            private set

        fun savedFacing(context: Context): Int {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_FACING, CameraCharacteristics.LENS_FACING_BACK)
        }

        fun savedQuality(context: Context): Int {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_QUALITY, 720)
        }

        // MIC BUTTON (2026-11-20, CalNyx): the user's On/Off choice from
        // the Settings card. Default ON, so existing users keep
        // recording with sound exactly as before. Added for the
        // ball panel's quick screen record (SpyService.savedMicEnabled).
        fun savedMicEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_MIC, true)
        }

        fun saveMicEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MIC, enabled).apply()
        }

        fun saveFacing(context: Context, facing: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_FACING, facing).apply()
        }

        fun saveQuality(context: Context, quality: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_QUALITY, quality).apply()
        }

        fun start(context: Context, facing: Int) {
            saveFacing(context, facing)
            val intent = Intent(context, SpyService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FACING, facing)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            // CRASH FIX (2026-11-28): same as ScreenStreamService
            // - do NOT start the service just to stop it, or the
            // app dies with ForegroundServiceDidNotStartInTime-
            // Exception. Camera Live's Start tap and the screen
            // record start both stop Spy first.
            if (!isRecording && !isStarting) return
            val intent = Intent(context, SpyService::class.java).apply {
                action = ACTION_STOP
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaRecorder: MediaRecorder? = null
    private var tmpFile: File? = null

    @Volatile
    private var isStopping: Boolean = false
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var orientationHint = 90
    private var wakeLock: PowerManager.WakeLock? = null

    private val cameraCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            cameraDevice = camera
            createSession()
        }

        override fun onDisconnected(camera: CameraDevice) {
            try { camera.close() } catch (_: Exception) {}
            cameraDevice = null
            isStarting = false
            stopRecording()
        }

        override fun onError(camera: CameraDevice, error: Int) {
            try { camera.close() } catch (_: Exception) {}
            cameraDevice = null
            isStarting = false
            stopRecording()
        }
    }

    private val sessionCallback = object : CameraCaptureSession.StateCallback() {
        override fun onConfigured(session: CameraCaptureSession) {
            captureSession = session
            try {
                val recorder = mediaRecorder ?: return
                val request = cameraDevice?.createCaptureRequest(
                    CameraDevice.TEMPLATE_RECORD
                )?.apply {
                    addTarget(recorder.surface)
                }?.build() ?: return
                session.setRepeatingRequest(request, null, cameraHandler)
                recorder.start()
                isStarting = false
                isRecording = true
                startedAtMillis = System.currentTimeMillis()
                // Recording skin: refresh the ball so the red dot shows.
                // (this@SpyService: plain `this` here is the anonymous
                // session callback, not the Service.)
                try { FloatingBallService.update(this@SpyService) } catch (_: Exception) {}
            } catch (_: Exception) {
                isStarting = false
                stopRecording()
            }
        }

        override fun onConfigureFailed(session: CameraCaptureSession) {
            isStarting = false
            stopRecording()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val facing = intent.getIntExtra(EXTRA_FACING, savedFacing(this))
                currentFacing = facing
                startRecording(facing)
            }
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun chooseCameraId(facing: Int): String? {
        val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in manager.cameraIdList) {
            val chars = manager.getCameraCharacteristics(id)
            if (chars.get(CameraCharacteristics.LENS_FACING) == facing) return id
        }
        return manager.cameraIdList.firstOrNull()
    }

    private fun chooseVideoSize(map: StreamConfigurationMap?, quality: Int): Size {
        val target = if (quality >= 1080) Size(1920, 1080) else Size(1280, 720)
        val sizes = map?.getOutputSizes(MediaRecorder::class.java)
            ?: return target
        if (sizes.contains(target)) return target
        val fitting = sizes.filter { it.width <= target.width && it.height <= target.height }
        return fitting.maxByOrNull { it.width * it.height }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: target
    }

    private fun startRecording(facing: Int) {
        if (isRecording || isStarting) return
        // MUTUAL EXCLUSION (2026-11-27): stop a running screen
        // recording first — camera + screen at once must not
        // happen (same rule as SpyScreenRecordService.start).
        SpyScreenRecordService.stop(this)
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }
        isStarting = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Camera + microphone: the service may record audio
            // when Mic is on (manifest declares both types).
            startForeground(
                NOTIF_ID, buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        // Heavy work OFF the main thread from here on.
        val thread = HandlerThread("SpyCamera").apply { start() }
        cameraThread = thread
        cameraHandler = Handler(thread.looper)
        cameraHandler?.post { startRecordingInternal(facing) }
    }

    private fun startRecordingInternal(facing: Int) {
        try {
            // Keep the CPU awake when the screen turns off / locks,
            // otherwise the recorder can stall on some phones.
            try {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, "Moan:SpyRecord"
                ).apply { acquire(10 * 60 * 1000L) }
            } catch (_: Exception) {}
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = chooseCameraId(facing) ?: run {
                isStarting = false
                cleanup()
                stopSelf()
                return
            }
            val chars = manager.getCameraCharacteristics(cameraId)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val videoSize = chooseVideoSize(map, savedQuality(this))
            val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
            @Suppress("DEPRECATION")
            val rotation = (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .defaultDisplay.rotation
            val deviceDegrees = when (rotation) {
                Surface.ROTATION_0 -> 0
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
            orientationHint = if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                (sensorOrientation + deviceDegrees) % 360
            } else {
                (sensorOrientation - deviceDegrees + 360) % 360
            }
            tmpFile = File(filesDir, "spy/.tmp_${System.currentTimeMillis()}.dat")
                .apply { parentFile?.mkdirs() }
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder = recorder
            // Mic: when Mic is on (and the permission is
            // granted), the recording gets a mic audio track.
            // Audio source goes before the output format, and
            // the audio encoder before the video encoder.
            val micOn = savedMicEnabled(this) &&
                ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            recorder.apply {
                if (micOn) setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                if (micOn) setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(videoSize.width, videoSize.height)
                setVideoFrameRate(30)
                setVideoEncodingBitRate(5_000_000)
                setOrientationHint(orientationHint)
                setOutputFile(tmpFile!!.absolutePath)
                prepare()
            }
            try {
                manager.openCamera(cameraId, cameraCallback, cameraHandler)
            } catch (e: CameraAccessException) {
                isStarting = false
                cleanup()
                stopSelf()
            } catch (e: SecurityException) {
                isStarting = false
                cleanup()
                stopSelf()
            }
        } catch (_: Exception) {
            isStarting = false
            cleanup()
            stopSelf()
        }
    }

    private fun createSession() {
        val recorder = mediaRecorder ?: return
        val device = cameraDevice ?: return
        try {
            @Suppress("DEPRECATION")
            device.createCaptureSession(listOf(recorder.surface), sessionCallback, cameraHandler)
        } catch (_: Exception) {
            isStarting = false
            stopRecording()
        }
    }

    private fun stopRecording() {
        synchronized(this) {
            if (isStopping) return
            isStopping = true
        }
        if (!isRecording) {
            isStarting = false
            isStopping = false
            cleanup()
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
            stopSelf()
            return
        }
        try {
            try { captureSession?.stopRepeating() } catch (_: Exception) {}
            try { captureSession?.close() } catch (_: Exception) {}
            captureSession = null
            try { mediaRecorder?.stop() } catch (_: Exception) {}
            try { mediaRecorder?.reset() } catch (_: Exception) {}
            try { mediaRecorder?.release() } catch (_: Exception) {}
            mediaRecorder = null
            try { cameraDevice?.close() } catch (_: Exception) {}
            cameraDevice = null
            val tmp = tmpFile
            if (tmp != null && tmp.exists() && tmp.length() > 0) {
                try {
                    // Plain .mp4 save — no encryption: copy the
                    // temp to dest.tmp, size-check it, retry
                    // once, then rename. Fast on big files.
                    val dest = SpyStore.newVideoFile(this)
                    val tmpDest = File(dest.parentFile, dest.name + ".tmp")
                    var ok = false
                    for (attempt in 0 until 2) {
                        if (ok) break
                        try {
                            if (tmpDest.exists()) tmpDest.delete()
                            tmp.copyTo(tmpDest, overwrite = true)
                            if (tmpDest.exists() && tmpDest.length() == tmp.length()) {
                                ok = tmpDest.renameTo(dest)
                                if (!ok) tmpDest.delete()
                            } else {
                                tmpDest.delete()
                            }
                        } catch (_: Exception) {
                            tmpDest.delete()
                        }
                    }
                } catch (_: Exception) {}
                tmp.delete()
            }
            tmpFile = null
        } catch (_: Exception) {
        } finally {
            isRecording = false
            isStarting = false
            isStopping = false
            startedAtMillis = 0L
            releaseWakeLock()
            try { cameraThread?.quitSafely() } catch (_: Exception) {}
            cameraThread = null
            cameraHandler = null
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
            stopSelf()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        wakeLock = null
    }

    private fun cleanup() {
        releaseWakeLock()
        try { captureSession?.close() } catch (_: Exception) {}
        captureSession = null
        try { mediaRecorder?.release() } catch (_: Exception) {}
        mediaRecorder = null
        try { cameraDevice?.close() } catch (_: Exception) {}
        cameraDevice = null
        // Never delete the tmp recording while a stop is in
        // progress - stopRecording() owns tmpFile then.
        if (!isRecording && !isStopping) {
            tmpFile?.delete()
            tmpFile = null
        }
        isRecording = false
        isStarting = false
        startedAtMillis = 0L
        try { cameraThread?.quitSafely() } catch (_: Exception) {}
        cameraThread = null
        // Recording skin: refresh the ball so the red dot clears.
        try { FloatingBallService.update(this) } catch (_: Exception) {}
        cameraHandler = null
    }

    override fun onDestroy() {
        if (isRecording || isStarting) cleanup()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Video recording", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
            nm.createNotificationChannel(channel)
        }
        val stopIntent = Intent(this, SpyService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle("Moan - Recording video")
            .setContentText("Camera is recording. Tap Stop to finish.")
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(0, "Stop", stopPending)
            .build()
    }
}
