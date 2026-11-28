// Location: app/src/main/java/com/masud/moan/hardcore/FloatingBallService.kt
package com.masud.moan.hardcore

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.masud.moan.ui.theme.BallHairline
import com.masud.moan.ui.theme.GreyBg
import com.masud.moan.ui.theme.GreyRaised
import com.masud.moan.spy.ScreenRecordStarterActivity
import com.masud.moan.spy.SpyScreenRecordService
import com.masud.moan.spy.SpyService

// Totally white ball, no border, shadow only. Tap = panel,
// drag = move. On release it glides (~260ms) to the nearer
// edge — it never rests mid-screen. Dragging it past the edge
// tucks it (2/3 hidden, 1/3 visible); tap on a tucked ball
// only slides it out, never opens the panel.
class FloatingBallService : Service() {

    companion object {
        const val ACTION_START = "com.masud.moan.START_BALL"
        const val ACTION_STOP = "com.masud.moan.STOP_BALL"
        const val ACTION_UPDATE = "com.masud.moan.UPDATE_BALL"
        const val ACTION_RESET_POSITION = "com.masud.moan.RESET_BALL_POSITION"
        private const val NOTIF_ID = 1001
        private const val CHANNEL_ID = "moan_ball"

        fun canDrawOverlays(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }

        fun start(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun update(context: Context) {
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_UPDATE
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        // RESET POSITION (2026-11-28, Balls page): move the ball
        // back to its default spot without restarting the service.
        fun resetPosition(context: Context) {
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_RESET_POSITION
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        // SCREEN RECORD (CalNyx 2026-11-20): bring the ball above the
        // draw overlay, without restarting the service. The
        // recorder calls this after adding its overlay and
        // whenever a tool is picked, so the ball stays tappable
        // while drawing. Plain startService: the service is
        // already running, so this only delivers the intent to
        // onStartCommand.
        private const val ACTION_BRING_TO_FRONT = "com.masud.moan.BRING_BALL_TO_FRONT"

        fun bringToFront(context: Context) {
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_BRING_TO_FRONT
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        // HIDE / SHOW (CalNyx 2026-11-20): the ball is hidden
        // instead of FLAG_SECURE - FLAG_SECURE made the system
        // refuse EVERY screenshot on this phone. hide(context,
        // reshowAfterMs): reshowAfterMs > 0 re-shows the ball
        // after that delay (the Screenshot button: hide, shoot,
        // ball comes back by itself); 0 stays hidden until show().
        // Both are no-ops when the ball is off in settings.
        private const val ACTION_HIDE = "com.masud.moan.HIDE_BALL"
        private const val ACTION_SHOW = "com.masud.moan.SHOW_BALL"
        private const val EXTRA_RESHOW_AFTER_MS = "reshow_after_ms"

        fun hide(context: Context, reshowAfterMs: Long = 0L) {
            if (!MoanControlPrefs.isBallEnabled(context)) return
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_HIDE
                putExtra(EXTRA_RESHOW_AFTER_MS, reshowAfterMs)
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun show(context: Context) {
            if (!MoanControlPrefs.isBallEnabled(context)) return
            val intent = Intent(context, FloatingBallService::class.java).apply {
                action = ACTION_SHOW
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }

    private var windowManager: WindowManager? = null
    private var ballView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null

    // Recording skin: the red dot on the ball, and the
    // long-press toggle (see showBall / the touch listener).
    private var recordDotView: View? = null
    // The visible circle (inner view) — restyled live by styleBall().
    private var ballCircleView: View? = null
    private var longPressRunnable: Runnable? = null
    private var longPressFired = false

    // Delayed re-show for hide(reshowAfterMs). Cancelled on
    // show() and onDestroy().
    private val mainHandler = Handler(Looper.getMainLooper())
    private var reshowRunnable: Runnable? = null

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()

    // TOUCH AREA (2026-11-28): the window is the touch container
    // — the visible circle plus an 8dp transparent ring — so the
    // CIRCLE is p.x + pad. Clamp the circle inside the screen,
    // not the container.
    private fun clampPosition(p: WindowManager.LayoutParams, sizePx: Int) {
        val pad = dpToPx(8)
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        p.x = (p.x + pad).coerceIn(0, (screenW - sizePx).coerceAtLeast(0)) - pad
        p.y = (p.y + pad).coerceIn(0, (screenH - sizePx).coerceAtLeast(0)) - pad
    }

    private fun createNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Ball",
                NotificationManager.IMPORTANCE_LOW
            )
            try {
                (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                    .createNotificationChannel(channel)
            } catch (_: Exception) {
            }
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pending = launchIntent?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Moan")
            .setContentText("Floating Ball is on")
            .setOngoing(true)
        if (pending != null) builder.setContentIntent(pending)
        return builder.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            OrientationGuard.refresh(this)
        } catch (_: Exception) {
        }
        if (intent?.action == ACTION_STOP) {
            removeBall()
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_BRING_TO_FRONT) {
            // Re-add the ball above the draw overlay. No
            // re-foreground: the service is already running.
            bringBallToFront()
            return START_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    createNotification(),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, createNotification())
            }
        } catch (_: Exception) {
            try {
                startForeground(NOTIF_ID, createNotification())
            } catch (_: Exception) {
            }
        }
        if (intent?.action == ACTION_UPDATE) {
            if (ballView != null) applyPrefsToBall() else showBall()
        } else if (intent?.action == ACTION_RESET_POSITION) {
            resetBallPosition()
        } else if (intent?.action == ACTION_HIDE) {
            // Remove the ball now. If a re-show delay was given,
            // put it back after that delay (only if the ball is
            // still on in settings).
            removeBall()
            reshowRunnable?.let { mainHandler.removeCallbacks(it) }
            reshowRunnable = null
            val reshowAfter = intent.getLongExtra(EXTRA_RESHOW_AFTER_MS, 0L)
            if (reshowAfter > 0) {
                val r = Runnable {
                    if (MoanControlPrefs.isBallEnabled(this)) showBall()
                }
                reshowRunnable = r
                mainHandler.postDelayed(r, reshowAfter)
            }
        } else if (intent?.action == ACTION_SHOW) {
            reshowRunnable?.let { mainHandler.removeCallbacks(it) }
            reshowRunnable = null
            if (MoanControlPrefs.isBallEnabled(this)) showBall()
        } else {
            showBall()
        }
        return START_STICKY
    }

    // Orientation letter for the ball (CalNyx rule).
    private fun orientationLetter(): String =
        when (MoanControlPrefs.getOrientationMode(this)) {
            "up" -> "U"
            "down" -> "D"
            "auto" -> "A"
            else -> ""
        }

    // RECORDING SKIN (2026-11-27): true while a camera or
    // screen recording runs — the ball shows a red dot then.
    private fun isAnyRecording(): Boolean =
        SpyService.isRecording || SpyService.isStarting ||
            SpyScreenRecordService.isRecording || SpyScreenRecordService.isStarting

    // Long-press toggle (2026-11-27): stop a running screen
    // recording, or start one through the transparent starter
    // — no panel opens, so a video call never shrinks: only
    // the system's own capture dialog appears, and the call
    // comes back to full screen by itself when the recording
    // starts.
    private fun toggleScreenRecording() {
        try {
            if (SpyScreenRecordService.isRecording || SpyScreenRecordService.isStarting) {
                SpyScreenRecordService.stop(this)
            } else {
                val intent = Intent(this, ScreenRecordStarterActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
            }
        } catch (_: Exception) {
        }
    }

    private fun showBall() {
        if (!canDrawOverlays(this)) return
        if (ballView != null) {
            applyPrefsToBall()
            return
        }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val sizeDp = MoanControlPrefs.getBallSizeDp(this)
        val sizePx = dpToPx(sizeDp)
        // TOUCH AREA (2026-11-28): the ball was only as big as
        // its visible circle (44dp, less when tucked), so taps
        // kept missing it. The window is now 8dp bigger on
        // every side than the circle — the extra ring is
        // transparent but tappable. The circle itself lives in
        // an inner view, centred in the container.
        val touchPadPx = dpToPx(8)
        val containerPx = sizePx + touchPadPx * 2
        val view = FrameLayout(this)
        // DARK BALL (2026-11-28, Balls page): a black ball for
        // light wallpapers — White is the default.
        val darkBall = MoanControlPrefs.isBallDark(this)
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (darkBall) GreyBg.toArgb() else Color.WHITE)
            // 1dp grey hairline: a plain white ball vanishes
            // on a light wallpaper — this keeps it findable.
            setStroke(dpToPx(1), if (darkBall) GreyRaised.toArgb() else BallHairline.toArgb())
        }
        val ball = FrameLayout(this).apply {
            background = bg
            elevation = dpToPx(8).toFloat()
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = false
        }
        view.addView(
            ball,
            FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER)
        )
        ballCircleView = ball
        // Centre letter, like CalNyx: A = Auto, U = Up, D = Down,
        // blank for Normal (the phone's own orientation). The
        // ball is no longer a plain white circle — the letter
        // shows the orientation mode at a glance.
        val letterView = TextView(this).apply {
            text = orientationLetter()
            setTextColor(if (darkBall) Color.WHITE else Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = false
            isFocusable = false
            setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * 0.42f)
        }
        ball.addView(
            letterView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        // RECORDING SKIN (2026-11-27): a red dot at the
        // top-right of the ball while any recording runs —
        // the ball's look changes during a screen share.
        // Hidden otherwise.
        val dotSize = (sizePx * 0.3f).toInt().coerceAtLeast(dpToPx(8))
        val dotLp = FrameLayout.LayoutParams(dotSize, dotSize, Gravity.TOP or Gravity.END)
        dotLp.setMargins(0, (sizePx * 0.08f).toInt(), (sizePx * 0.08f).toInt(), 0)
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#C62828"))
            }
            visibility = if (isAnyRecording()) View.VISIBLE else View.GONE
        }
        ball.addView(dot, dotLp)
        recordDotView = dot
        view.tag = letterView

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val savedX = MoanControlPrefs.getBallX(this)
        val savedY = MoanControlPrefs.getBallY(this)
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val p = WindowManager.LayoutParams(
            containerPx,
            containerPx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (savedX >= 0) savedX else screenW - sizePx - touchPadPx - dpToPx(16)
            y = if (savedY >= 0) savedY else screenH / 2
        }
        clampPosition(p, sizePx)
        params = p
        applyPrefsToBall(view, p)
        // TAP SLOP (2026-11-28): the old code treated ANY move
        // over 8 PIXELS as a drag. A normal finger tap moves
        // more than that, so every tap was a "drag" and the
        // panel never opened. The system's own tap slop
        // (~8dp, ~21px on a 1080p phone) is the right line.
        val touchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downX = event.rawX
                    downY = event.rawY
                    startX = p.x
                    startY = p.y
                    moved = false
                    longPressFired = false
                    // PRESS FEEDBACK (2026-11-28): shrink the
                    // ball a little the instant a finger lands,
                    // so a tap answers at once even though the
                    // panel/toolbar takes a moment to appear.
                    view.animate().scaleX(0.92f).scaleY(0.92f)
                        .setDuration(80).start()
                    // LONG-PRESS (2026-11-27): hold the ball
                    // 600ms to toggle screen recording WITHOUT
                    // opening the panel — so a video call never
                    // shrinks. A drag cancels it; a tap cancels
                    // it too (the tap opens the panel instead).
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    val r = Runnable {
                        if (!MoanControlPrefs.isBallTucked(this) && !moved) {
                            longPressFired = true
                            toggleScreenRecording()
                        }
                    }
                    longPressRunnable = r
                    mainHandler.postDelayed(r, 600)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop) {
                        moved = true
                        longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                        longPressRunnable = null
                    }
                    p.x = startX + dx
                    p.y = startY + dy
                    // Allow dragging past the edge (for tuck); clamp only Y.
                    // The clamp is on the container (circle + ring).
                    val screenH = resources.displayMetrics.heightPixels
                    p.y = p.y.coerceIn(0, (screenH - containerPx).coerceAtLeast(0))
                    try {
                        wm.updateViewLayout(view, p)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.animate().scaleX(1f).scaleY(1f)
                        .setDuration(80).start()
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    longPressRunnable = null
                    if (!moved) {
                        if (longPressFired) {
                            // Long-press already handled this
                            // touch (toggle recording) — no tap.
                            longPressFired = false
                        } else {
                            // TUCK FIX (2026-11-28): a tap on a
                            // tucked ball used to only slide it
                            // out, so the panel needed a second
                            // tap. One tap must open: un-tuck and
                            // keep going to the panel / toolbar
                            // below.
                            if (MoanControlPrefs.isBallTucked(this)) {
                                MoanControlPrefs.setBallTucked(this, false)
                                snapToEdge()
                            }
                            if (isAnyRecording()) {
                            // RECORDING STATE (2026-11-27, fixed
                            // 2026-11-28): tapping the ball while
                            // ANY recording runs — camera or
                            // screen — opens the recording toolbar
                            // (drawing tools + Stop), not the idle
                            // panel. The old code only checked
                            // screen recording, so a tap during a
                            // camera recording wrongly opened the
                            // panel. Idle tap opens the panel.
                            val opened = try {
                                SpyScreenRecordService.openToolbar(this)
                            } catch (_: Exception) {
                                false
                            }
                            if (!opened) {
                                try {
                                    Toast.makeText(
                                        this@FloatingBallService,
                                        "Toolbar could not open.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (_: Exception) {
                                }
                            }
                        } else {
                            try {
                                val panel = Intent(
                                    this@FloatingBallService,
                                    BallPanelActivity::class.java
                                ).apply {
                                    addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                                }
                                startActivity(panel)
                            } catch (_: Exception) {
                                try {
                                    Toast.makeText(
                                        this@FloatingBallService,
                                        "Panel could not open.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (_: Exception) {
                                }
                            }
                        }
                        }
                    } else {
                        snapToEdge()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f)
                        .setDuration(80).start()
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    longPressRunnable = null
                    true
                }
                else -> false
            }
        }
        ballView = view
        try {
            wm.addView(view, p)
        } catch (_: Exception) {
            ballView = null
        }
    }

    // Glide to the nearer edge in ~260ms. If the ball was dragged
    // past its edge, tuck it: 2/3 hidden, 1/3 visible.
    private fun snapToEdge() {
        val view = ballView ?: return
        val p = params ?: return
        val wm = windowManager ?: return
        val sizePx = dpToPx(MoanControlPrefs.getBallSizeDp(this))
        val pad = dpToPx(8)
        val screenW = resources.displayMetrics.widthPixels
        // Positions are container coords; the circle sits pad
        // inside, so work from the circle's left edge.
        val circleLeft = p.x + pad
        val centreX = circleLeft + sizePx / 2
        val leftEdge = centreX * 2 < screenW
        // TUCK (2026-11-28): when the tuck setting is off, the
        // ball never tucks — it rests flush at the edge instead.
        val tucked = MoanControlPrefs.isBallTuckEnabled(this) &&
            (if (leftEdge) circleLeft < 0 else circleLeft + sizePx > screenW)
        val targetX = when {
            tucked && leftEdge -> -(sizePx * 2 / 3) - pad
            tucked -> screenW - sizePx / 3 - pad
            leftEdge -> -pad
            else -> screenW - sizePx - pad
        }
        MoanControlPrefs.setBallTucked(this, tucked)
        snapAnimator?.cancel()
        val animator = ValueAnimator.ofInt(p.x, targetX).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                p.x = it.animatedValue as Int
                try {
                    wm.updateViewLayout(view, p)
                } catch (_: Exception) {
                }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    MoanControlPrefs.setBallPosition(
                        this@FloatingBallService, p.x, p.y
                    )
                }
            })
        }
        snapAnimator = animator
        animator.start()
    }

    private fun applyPrefsToBall() {
        val view = ballView ?: return
        val p = params ?: return
        applyPrefsToBall(view, p)
    }

    private fun applyPrefsToBall(view: View, p: WindowManager.LayoutParams) {
        val sizePx = dpToPx(MoanControlPrefs.getBallSizeDp(this))
        val containerPx = sizePx + dpToPx(8) * 2
        p.width = containerPx
        p.height = containerPx
        view.alpha = MoanControlPrefs.getBallOpacity(this) / 100f
        // Keep the centre letter in step with the mode.
        (view.tag as? TextView)?.text = orientationLetter()
        // DARK BALL: restyle the live ball when the colour
        // setting changes — no restart needed.
        styleBall()
        // Recording skin follows the live state.
        recordDotView?.visibility = if (isAnyRecording()) View.VISIBLE else View.GONE
        // Size changed while tucked: keep it tucked, recomputed
        // for the new size. Otherwise stay fully inside.
        if (MoanControlPrefs.isBallTucked(this) && MoanControlPrefs.isBallTuckEnabled(this)) {
            val pad = dpToPx(8)
            val leftSide = p.x + pad + sizePx / 2 < resources.displayMetrics.widthPixels / 2
            p.x = if (leftSide) -(sizePx * 2 / 3) - pad
            else resources.displayMetrics.widthPixels - sizePx / 3 - pad
            p.y = (p.y + pad).coerceIn(0, (resources.displayMetrics.heightPixels - sizePx).coerceAtLeast(0)) - pad
        } else {
            clampPosition(p, sizePx)
        }
        if (ballView == null) return
        try {
            windowManager?.updateViewLayout(view, p)
        } catch (_: Exception) {
        }
    }

    // DARK BALL (2026-11-28): restyle the live ball when the
    // colour setting changes — no restart needed. Called from
    // applyPrefsToBall, which runs on show and on every update.
    private fun styleBall() {
        val view = ballView ?: return
        val circle = ballCircleView ?: return
        val darkBall = MoanControlPrefs.isBallDark(this)
        (circle.background as? GradientDrawable)?.apply {
            setColor(if (darkBall) GreyBg.toArgb() else Color.WHITE)
            setStroke(dpToPx(1), if (darkBall) GreyRaised.toArgb() else BallHairline.toArgb())
        }
        (view.tag as? TextView)?.setTextColor(if (darkBall) Color.WHITE else Color.BLACK)
    }

    // RESET POSITION (2026-11-28, Balls page): move the ball
    // back to its default spot — right edge, middle — without
    // restarting the service. If the ball is off, just clear
    // the saved spot so the next start uses the default.
    private fun resetBallPosition() {
        MoanControlPrefs.setBallTucked(this, false)
        MoanControlPrefs.setBallPosition(this, -1, -1)
        val view = ballView ?: return
        val p = params ?: return
        val wm = windowManager ?: return
        val sizePx = dpToPx(MoanControlPrefs.getBallSizeDp(this))
        val pad = dpToPx(8)
        p.x = resources.displayMetrics.widthPixels - sizePx - pad - dpToPx(16)
        p.y = resources.displayMetrics.heightPixels / 2
        try {
            wm.updateViewLayout(view, p)
        } catch (_: Exception) {
        }
    }

    private fun removeBall() {
        snapAnimator?.cancel()
        try {
            val view = ballView
            if (view != null) windowManager?.removeView(view)
        } catch (_: Exception) {
        }
        ballView = null
        params = null
        recordDotView = null
        ballCircleView = null
    }

    private fun bringBallToFront() {
        removeBall()
        showBall()
    }

    override fun onDestroy() {
        reshowRunnable?.let { mainHandler.removeCallbacks(it) }
        reshowRunnable = null
        removeBall()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
