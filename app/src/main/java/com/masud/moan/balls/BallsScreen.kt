// Location: app/src/main/java/com/masud/moan/balls/BallsScreen.kt
// BALLS (2026-11-28): the floating ball's own page, moved out of
// Hardcore. Every ball setting lives here: on/off, size, opacity,
// colour (White / Dark), tuck on/off, reset position, auto-hide
// (fullscreen / games) — plus a live preview that shows exactly
// what the ball looks like right now. Hiding the ball is done
// here (the Floating Ball switch), never from the ball panel.
// % sizes only, colours only from the theme. Cards fade + rise in
// one after another (50ms apart), like the Home cards.
package com.masud.moan.balls

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.masud.moan.applock.AppLockManager
import com.masud.moan.hardcore.FloatingBallService
import com.masud.moan.hardcore.MoanControlPrefs
import com.masud.moan.ui.OptionPills
import com.masud.moan.ui.SectionLabel
import com.masud.moan.ui.theme.BallHairline
import com.masud.moan.ui.theme.GreyBg
import com.masud.moan.ui.theme.GreyRaised

@Composable
fun BallsScreen(
    darkTheme: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val cardBg = colorScheme.surfaceContainer
    val cardBorder = colorScheme.outline
    val onPageColor = colorScheme.onBackground
    val thumbBg = colorScheme.surfaceVariant
    var note by remember { mutableStateOf<String?>(null) }
    // STATUS BAR + NAVIGATION BAR match the page background,
    // same as the other screens.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            window.statusBarColor = pageBg.toArgb()
            window.navigationBarColor = pageBg.toArgb()
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val windowW = maxWidth
        val windowH = maxHeight
        val minDim = minOf(windowW, windowH)
        Surface(modifier = Modifier.fillMaxSize(), color = pageBg, contentColor = onPageColor) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (note != null) {
                    Text(
                        text = note ?: "",
                        fontSize = (minDim * 0.034f).value.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = windowW * 0.044f, vertical = windowH * 0.01f)
                    )
                }
                BallsTab(
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onPageColor = onPageColor,
                    thumbBg = thumbBg,
                    minDim = minDim,
                    onNote = { note = it }
                )
            }
        }
    }
}

@Composable
private fun BallsTab(
    cardBg: Color,
    cardBorder: Color,
    onPageColor: Color,
    thumbBg: Color,
    minDim: Dp,
    onNote: (String?) -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    var ballOn by remember { mutableStateOf(MoanControlPrefs.isBallEnabled(context)) }
    var ballOpacity by remember { mutableStateOf(MoanControlPrefs.getBallOpacity(context)) }
    var ballSize by remember { mutableStateOf(MoanControlPrefs.getBallSizeDp(context)) }
    var ballDark by remember { mutableStateOf(MoanControlPrefs.isBallDark(context)) }
    var tuckOn by remember { mutableStateOf(MoanControlPrefs.isBallTuckEnabled(context)) }
    // AUTO-HIDE (2026-11-28 fix37): hide in fullscreen apps /
    // in games. Off by default.
    var hideFullscreen by remember { mutableStateOf(MoanControlPrefs.isBallHideFullscreen(context)) }
    var hideGames by remember { mutableStateOf(MoanControlPrefs.isBallHideGames(context)) }
    var accessibilityOn by remember { mutableStateOf(AppLockManager.isAccessibilityEnabled(context)) }
    // The preview letter follows the orientation mode (A / U / D
    // / blank) — the same letter the real ball shows.
    var orientation by remember { mutableStateOf(MoanControlPrefs.getOrientationMode(context)) }
    // Ball was requested but overlay permission was missing.
    var ballPending by remember { mutableStateOf(false) }
    // When the user comes back from the overlay Settings page,
    // start the ball automatically if permission is now granted.
    // Also restarts it if the system / OEM killed it while ON.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Re-read the orientation too: it can change
                // from the ball panel, and the preview letter
                // must match the real ball.
                orientation = MoanControlPrefs.getOrientationMode(context)
                accessibilityOn = AppLockManager.isAccessibilityEnabled(context)
                if (ballPending && FloatingBallService.canDrawOverlays(context)) {
                    ballPending = false
                    ballOn = true
                    MoanControlPrefs.setBallEnabled(context, true)
                    FloatingBallService.start(context)
                    onNote(null)
                } else if (ballPending) {
                    ballPending = false
                    ballOn = false
                    MoanControlPrefs.setBallEnabled(context, false)
                    onNote("Overlay permission is still off - ball cannot show.")
                } else if (ballOn && FloatingBallService.canDrawOverlays(context)) {
                    FloatingBallService.start(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val letter = when (orientation) {
        "up" -> "U"
        "down" -> "D"
        "auto" -> "A"
        else -> ""
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(start = minDim * 0.028f, end = minDim * 0.028f, top = minDim * 0.01f, bottom = minDim * 0.028f),
        verticalArrangement = Arrangement.spacedBy(minDim * 0.016f)
    ) {
        // PREVIEW — the ball exactly as it looks right now:
        // real size, real opacity, real colour, real letter.
        SectionLabel("Preview", minDim)
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(250, delayMillis = 0)) +
                slideInVertically(tween(250, delayMillis = 0)) { it / 6 }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(minDim * 0.32f),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(ballSize.dp)
                            .clip(CircleShape)
                            .background(if (ballDark) GreyBg else Color.White)
                            .border(1.dp, if (ballDark) GreyRaised else BallHairline, CircleShape)
                            .alpha(ballOpacity / 100f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            color = if (ballDark) Color.White else Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = (ballSize * 0.42f).sp
                        )
                    }
                }
            }
        }
        // SETTINGS — on/off, colour, tuck, reset position.
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(250, delayMillis = 50)) +
                slideInVertically(tween(250, delayMillis = 50)) { it / 6 }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = minDim * 0.028f, vertical = minDim * 0.016f),
                    verticalArrangement = Arrangement.spacedBy(minDim * 0.011f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Floating Ball", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.038f).value.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = ballOn,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colorScheme.background,
                                checkedTrackColor = colorScheme.onBackground,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = colorScheme.onBackground,
                                uncheckedTrackColor = colorScheme.outline,
                                uncheckedBorderColor = Color.Transparent
                            ),
                            onCheckedChange = { checked ->
                                if (checked && !FloatingBallService.canDrawOverlays(context)) {
                                    // No overlay permission yet: keep the toggle
                                    // ON, remember the request, open Settings.
                                    // ON_RESUME above starts the ball when the
                                    // user comes back with permission granted.
                                    ballPending = true
                                    ballOn = true
                                    MoanControlPrefs.setBallEnabled(context, true)
                                    onNote("Allow Display over other apps, then come back - the ball will start.")
                                    try {
                                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                    }
                                } else {
                                    ballPending = false
                                    ballOn = checked
                                    MoanControlPrefs.setBallEnabled(context, checked)
                                    if (checked) FloatingBallService.start(context) else FloatingBallService.stop(context)
                                    onNote(null)
                                }
                            }
                        )
                    }
                    // COLOUR (2026-11-28, new): White is the
                    // default; Dark is a black ball with a white
                    // letter, for light wallpapers.
                    Text("Colour", fontSize = (minDim * 0.034f).value.sp)
                    OptionPills(
                        options = listOf("White", "Dark"),
                        selected = if (ballDark) "Dark" else "White",
                        onSelect = {
                            ballDark = it == "Dark"
                            MoanControlPrefs.setBallDark(context, ballDark)
                            if (ballOn) FloatingBallService.update(context)
                        },
                        minDim = minDim
                    )
                    // TUCK (2026-11-28, new): when off, the ball
                    // never tucks into the edge — it rests flush
                    // against it instead.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Tuck at edge", fontSize = (minDim * 0.034f).value.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = tuckOn,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colorScheme.background,
                                checkedTrackColor = colorScheme.onBackground,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = colorScheme.onBackground,
                                uncheckedTrackColor = colorScheme.outline,
                                uncheckedBorderColor = Color.Transparent
                            ),
                            onCheckedChange = { checked ->
                                tuckOn = checked
                                MoanControlPrefs.setBallTuckEnabled(context, checked)
                                if (!checked) MoanControlPrefs.setBallTucked(context, false)
                                if (ballOn) FloatingBallService.update(context)
                            }
                        )
                    }
                    // RESET POSITION (2026-11-28, new): back to
                    // the default spot — right edge, middle.
                    Button(
                        onClick = {
                            MoanControlPrefs.setBallPosition(context, -1, -1)
                            MoanControlPrefs.setBallTucked(context, false)
                            if (ballOn) FloatingBallService.resetPosition(context)
                            onNote("Ball moved to the right edge.")
                        },
                        // TALLER (2026-11-28 fix33): the button was
                        // too short for its text.
                        modifier = Modifier.fillMaxWidth().height(minDim * 0.16f),
                        shape = RoundedCornerShape(minDim * 0.055f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.onBackground,
                            contentColor = colorScheme.background
                        )
                    ) {
                        Text("Reset position", fontSize = (minDim * 0.034f).value.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // AUTO-HIDE (2026-11-28 fix37): the ball hides itself
        // in games and in fullscreen apps, and comes back when
        // the user leaves them. Watched by AppLockService, so
        // it needs Accessibility on. Hide ball stays in the
        // app: the Floating Ball switch above is the manual
        // hide — the panel has no Hide button any more.
        SectionLabel("Auto-hide", minDim)
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(250, delayMillis = 75)) +
                slideInVertically(tween(250, delayMillis = 75)) { it / 6 }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = minDim * 0.028f, vertical = minDim * 0.016f),
                    verticalArrangement = Arrangement.spacedBy(minDim * 0.011f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Hide in fullscreen", fontSize = (minDim * 0.034f).value.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = hideFullscreen,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colorScheme.background,
                                checkedTrackColor = colorScheme.onBackground,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = colorScheme.onBackground,
                                uncheckedTrackColor = colorScheme.outline,
                                uncheckedBorderColor = Color.Transparent
                            ),
                            onCheckedChange = { checked ->
                                hideFullscreen = checked
                                MoanControlPrefs.setBallHideFullscreen(context, checked)
                                // Turning a hide off brings the ball
                                // back at once if it was auto-hidden.
                                if (!checked) FloatingBallService.show(context)
                            }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Hide in games", fontSize = (minDim * 0.034f).value.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = hideGames,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colorScheme.background,
                                checkedTrackColor = colorScheme.onBackground,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = colorScheme.onBackground,
                                uncheckedTrackColor = colorScheme.outline,
                                uncheckedBorderColor = Color.Transparent
                            ),
                            onCheckedChange = { checked ->
                                hideGames = checked
                                MoanControlPrefs.setBallHideGames(context, checked)
                                if (!checked) FloatingBallService.show(context)
                            }
                        )
                    }
                    Text(
                        "The ball hides itself in games and fullscreen apps, and comes back when you leave them.",
                        fontSize = (minDim * 0.030f).value.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!accessibilityOn) {
                        Text(
                            "Auto-hide needs Accessibility on for Moan.",
                            fontSize = (minDim * 0.030f).value.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        // SIZE & OPACITY — sliders, moved unchanged from Hardcore.
        SectionLabel("Size & Opacity", minDim)
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(250, delayMillis = 100)) +
                slideInVertically(tween(250, delayMillis = 100)) { it / 6 }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = minDim * 0.028f, vertical = minDim * 0.016f),
                    verticalArrangement = Arrangement.spacedBy(minDim * 0.011f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity", modifier = Modifier.weight(1f), fontSize = (minDim * 0.034f).value.sp)
                        Text("$ballOpacity%", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp)
                    }
                    Slider(
                        value = ballOpacity.toFloat(),
                        onValueChange = { ballOpacity = it.toInt() },
                        onValueChangeFinished = {
                            MoanControlPrefs.setBallOpacity(context, ballOpacity)
                            if (ballOn) {
                                // In-place update only - the old stop() +
                                // start() restart crashed the app.
                                FloatingBallService.update(context)
                            }
                        },
                        valueRange = 30f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = colorScheme.onBackground,
                            activeTrackColor = colorScheme.onBackground,
                            inactiveTrackColor = colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth().height(minDim * 0.05f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ball Size", modifier = Modifier.weight(1f), fontSize = (minDim * 0.034f).value.sp)
                        Text("$ballSize dp", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp)
                    }
                    Slider(
                        value = ballSize.toFloat(),
                        onValueChange = { ballSize = it.toInt() },
                        onValueChangeFinished = {
                            MoanControlPrefs.setBallSizeDp(context, ballSize)
                            if (ballOn) {
                                // In-place update only - the old stop() +
                                // start() restart crashed the app.
                                FloatingBallService.update(context)
                            }
                        },
                        valueRange = 32f..64f,
                        colors = SliderDefaults.colors(
                            thumbColor = colorScheme.onBackground,
                            activeTrackColor = colorScheme.onBackground,
                            inactiveTrackColor = colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth().height(minDim * 0.05f)
                    )
                    Text(
                        "Tap the ball to open the panel. Drag it to move.",
                        fontSize = (minDim * 0.030f).value.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(minDim * 0.016f))
    }
}
