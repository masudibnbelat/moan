// Location: app/src/main/java/com/masud/moan/hardcore/HardcoreScreen.kt
// Hardcore, ported from CalNyx HardcoreScreen (rotate-sync,
// 2026-11-22): Power Menu / Lock Screen, Orientation Up / Down /
// Auto / Normal in one row. The Floating Ball moved to its own
// Balls page (2026-11-28). Same layout order, compact % sizes
// so the whole page fits without long scrolling.
package com.masud.moan.hardcore

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masud.moan.applock.AppLockManager
import com.masud.moan.ui.PageHeader
import com.masud.moan.ui.SectionLabel
import com.masud.moan.applock.AppLockService

@Composable
fun HardcoreScreen(
    darkTheme: Boolean
) {
    // All colours come from the theme (Color.kt) - see the note at
    // the top of this file. darkTheme is still used below for the
    // status / navigation bar icon colours.
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val cardBg = colorScheme.surfaceContainer
    val cardBorder = colorScheme.outline
    val onPageColor = colorScheme.onBackground
    val thumbBg = colorScheme.surfaceVariant
    var note by remember { mutableStateOf<String?>(null) }
    // STATUS BAR + NAVIGATION BAR match the page background: the
    // top strip (clock, battery, WiFi, network) must be the same
    // colour as the page below it, in both themes — it was showing
    // the system default (white in light mode) instead of the page
    // colour. Same fix as Blue Film V8 / Moan V2.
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
                        fontSize = (minDim * 0.036f).value.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = windowW * 0.044f, vertical = windowH * 0.01f)
                    )
                }
                ControlTab(
                    darkTheme = darkTheme,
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
private fun ControlTab(
    darkTheme: Boolean,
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
    // The saved mode is the truth: OrientationService enforces
    // it everywhere (overlay + system setting), even if the
    // system setting alone differs. So the selected button is
    // correct after the app was closed and reopened.
    var orientation by remember { mutableStateOf(MoanControlPrefs.getOrientationMode(context)) }
    // One call does everything: saves the mode, writes the system
    // setting (if WRITE_SETTINGS is granted), and starts / stops
    // the overlay service that enforces it outside the app. No
    // permission wait any more - the overlay enforces the mode
    // even without WRITE_SETTINGS, as long as overlay permission
    // is granted. The guard is refreshed too, so it tracks the
    // new mode even before the next resume. Shared by all 4
    // orientation cards below.
    fun applyOrientation(mode: String) {
        orientation = mode
        if (OrientationService.apply(context, mode)) {
            try {
                OrientationGuard.refresh(context)
            } catch (_: Exception) {
            }
            onNote(null)
        } else {
            onNote("Orientation saved but not enforced - allow overlay permission (Floating Ball) or Modify system settings for Moan.")
        }
    }

    val accessibilityOn = AppLockManager.isAccessibilityEnabled(context)
    // When the user comes back from the overlay Settings page,
    // start the ball automatically if permission is now granted.
    // Also restarts it if the system / OEM killed it while ON.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Every time this screen is shown, make sure the
                // orientation guard is registered and the saved
                // mode is applied. This is the re-registration
                // point if the process was restarted while the
                // user was outside the app.
                // SYNC (2026-11-22): re-read the saved mode
                // too, so a mode changed from the BALL shows
                // here as well - without this the card would
                // keep showing the old mode until the screen
                // was recreated.
                orientation = MoanControlPrefs.getOrientationMode(context)
                try {
                    OrientationGuard.refresh(context)
                } catch (_: Exception) {
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(start = minDim * 0.028f, end = minDim * 0.028f, top = minDim * 0.01f, bottom = minDim * 0.028f),
        verticalArrangement = Arrangement.spacedBy(minDim * 0.016f)
    ) {
        // POWER
        SectionLabel("Power", minDim)
        // POWER - two square cards: Power Menu and Lock Screen
        // (Network Switcher moved to the Network screen).
        // aspectRatio(1f), the same square as the four
        // orientation cards below — all six cards are the
        // same size (2026-11-28 fix41).
        Row(horizontalArrangement = Arrangement.spacedBy(minDim * 0.022f), modifier = Modifier.fillMaxWidth()) {
            PowerCard(
                title = "Power Menu",
                icon = Icons.Default.PowerSettingsNew,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = {
                    if (!accessibilityOn) {
                        onNote("Turn on Accessibility for Moan first.")
                    } else if (AppLockService.requestPowerDialog()) {
                        onNote(null)
                    } else {
                        onNote("Power Menu did not open on this phone.")
                    }
                }
            )
            PowerCard(
                title = "Lock Screen",
                icon = Icons.Default.Lock,
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = {
                    if (!accessibilityOn) {
                        onNote("Turn on Accessibility for Moan first.")
                    } else if (AppLockService.requestLockScreen()) {
                        onNote(null)
                    } else {
                        onNote("Lock Screen did not work on this phone.")
                    }
                }
            )
        }
        // Screen Orientation - 2x2 GRID (2026-11-28): two square
        // cards per row, big icons. Four in one row was cramped
        // and the icons were too small to read. Square =
        // aspectRatio(1f), so every card is the same shape on
        // any screen. Selected card = filled (inverted text),
        // others = card bg. Sob size minDim-er % - jekono
        // screen-e ar rotate korleo design vangbe na.
        SectionLabel("Screen Orientation", minDim)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(minDim * 0.022f)
        ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(minDim * 0.022f),
            modifier = Modifier.fillMaxWidth()
        ) {
            OrientationModeCard(
                label = "Up 0°",
                icon = Icons.Default.ArrowUpward,
                selected = orientation == "up",
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                selectedContent = colorScheme.background,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = { applyOrientation("up") }
            )
            OrientationModeCard(
                label = "Down 180°",
                icon = Icons.Default.ArrowDownward,
                selected = orientation == "down",
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                selectedContent = colorScheme.background,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = { applyOrientation("down") }
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(minDim * 0.022f),
            modifier = Modifier.fillMaxWidth()
        ) {
            OrientationModeCard(
                label = "Auto",
                icon = Icons.Default.Autorenew,
                selected = orientation == "auto",
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                selectedContent = colorScheme.background,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = { applyOrientation("auto") }
            )
            OrientationModeCard(
                label = "Normal",
                icon = Icons.Default.ScreenRotation,
                selected = orientation == "normal",
                cardBg = cardBg,
                cardBorder = cardBorder,
                onPageColor = onPageColor,
                selectedContent = colorScheme.background,
                thumbBg = thumbBg,
                minDim = minDim,
                modifier = Modifier.weight(1f).aspectRatio(1f),
                onClick = { applyOrientation("normal") }
            )
        }
        }
        Spacer(modifier = Modifier.height(minDim * 0.016f))
    }
}

@Composable
private fun PowerCard(
    title: String,
    icon: ImageVector,
    cardBg: Color,
    cardBorder: Color,
    onPageColor: Color,
    thumbBg: Color,
    minDim: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Material 3 Card now (was a hand-made background + border +
    // clickable Column): the card itself handles the tap, with the
    // proper Material ripple. BIG (2026-11-20): icon circle +
    // icon + title sob boro kora - sob size minDim-er % -e.
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(minDim * 0.055f),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(vertical = minDim * 0.022f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(minDim * 0.016f, Alignment.CenterVertically)
        ) {
            Box(
                modifier = Modifier.size(minDim * 0.16f).clip(CircleShape)
                    .background(thumbBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, modifier = Modifier.size(minDim * 0.08f))
            }
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.044f).value.sp, color = onPageColor, textAlign = TextAlign.Center)
        }
    }
}

// One big orientation mode card (Up / Down / Auto / Normal): icon circle on top,
// label below - same language as PowerCard. Selected = filled
// (onPageColor bg, background text), unselected = card bg.
@Composable
private fun OrientationModeCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onPageColor: Color,
    selectedContent: Color,
    thumbBg: Color,
    minDim: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(minDim * 0.055f),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) onPageColor else cardBg
        ),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(vertical = minDim * 0.02f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(minDim * 0.014f, Alignment.CenterVertically)
        ) {
            Box(
                modifier = Modifier.size(minDim * 0.14f).clip(CircleShape)
                    .background(thumbBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(minDim * 0.07f), tint = onPageColor)
            }
            Text(
                label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = (minDim * 0.04f).value.sp,
                color = if (selected) selectedContent else onPageColor,
                textAlign = TextAlign.Center
            )
        }
    }
}
