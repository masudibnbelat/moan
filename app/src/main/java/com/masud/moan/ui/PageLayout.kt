// Location: app/src/main/java/com/masud/moan/ui/PageLayout.kt
// Shared page layout for EVERY tool page (2026-11-27 fix).
// Before this, every page built its own header, its own top
// margin, its own drawer-swipe detector and its own colours,
// so the pages looked different, sat at different heights,
// and the drawer only worked on some of them.
//
// One layout now, used by all pages:
//   - drawerSwipe(): ONE detector, applied ONCE in MainActivity
//     around the whole Scaffold (top bar included), so it works
//     on every page. A swipe to the RIGHT that STARTS at the
//     left edge opens the drawer (standard Android drawer
//     gesture: swipe from the left side). Drags starting
//     elsewhere never open it — that keeps text-field cursor
//     drags working. No per-screen detector any more — the old ones
//     fought the drawer's own edge swipe and each other, and
//     Spy had none at all.
//     SWIPE FIX (2026-11-27): the detector reads pointer
//     events in the INITIAL pass (awaitPointerEvent,
//     PointerEventPass.Initial), BEFORE any child can consume
//     them. The old detectHorizontalDragGestures ran in the
//     Main pass, where clickable cards, lists and text fields
//     eat the down event first — so the swipe never reached
//     the detector and the drawer did not open. In the
//     Initial pass the drawer gesture is seen first; only the
//     single move that crosses the threshold is consumed,
//     so taps and cursor drags still work.
//   - PageHeader(): heading CENTRED at the top, subtitle
//     centred under it. Small top gap only (the Scaffold
//     already adds the top-bar height — screens must NOT add
//     statusBarsPadding() again, that double padding was why
//     pages sat too far down).
//   - SectionLabel(): one small section label style, so every
//     page's sections are divided the same way.
//   - OptionPills(): one pill-row style (quality, camera,
//     record mode) — same look on Spy, Screen Share and
//     Camera Live.
//   - ShareCopyRow(): one copy-row style (link / Room ID /
//     password) — the same row on Screen Share and Camera
//     Live, so the two pages stop looking messy and different.
// All sizes are % of minDim / screen width. All colours come
// from MaterialTheme.colorScheme (the single theme in
// Theme.kt / Color.kt), so dark and light mode both work.
package com.masud.moan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// One drawer swipe for the whole app. Applied once, in
// MainActivity, around the Scaffold. It fires ONLY on a
// RIGHTWARD drag that STARTS within 13% of the screen width
// from the left edge, and travels more than 6.7% — the
// standard Android drawer gesture ("swipe from the left
// side"). % of the screen width, like every other size here:
// no fixed dp. Drags starting anywhere else are never
// consumed here: cursor moves in text fields (Clipboard
// search, passwords, Room ID), list scrolling and sliders
// all keep working.
// The detector runs in the INITIAL pointer pass, so it sees
// the gesture before clickable cards, lists and text fields
// can eat it (the Main-pass version never fired, which is
// why the swipe did not open the drawer). Only the move
// that crosses the threshold is consumed — a plain tap
// still reaches the child under the finger.
// No Modifier.composed here on purpose: it is deprecated,
// and this @Composable function reads the screen size
// directly instead — same gesture, no deprecated API.
@Composable
fun Modifier.drawerSwipe(onOpenDrawer: () -> Unit): Modifier {
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val edgePx = with(LocalDensity.current) { (screenW * 0.13f).toPx() }
    val thresholdPx = with(LocalDensity.current) { (screenW * 0.067f).toPx() }
    return pointerInput(onOpenDrawer) {
        awaitPointerEventScope {
            var startX = -1f
            var totalDx = 0f
            var activeId: PointerId? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                for (change in event.changes) {
                    if (change.changedToDown()) {
                        // First finger only — a second finger
                        // joining mid-drag does not restart it.
                        if (activeId == null) {
                            startX = change.position.x
                            totalDx = 0f
                            activeId = change.id
                        }
                    } else if (!change.pressed) {
                        // Up or cancel: pressed is false for both.
                        if (change.id == activeId) {
                            startX = -1f
                            totalDx = 0f
                            activeId = null
                        }
                    } else if (change.id == activeId && startX >= 0f) {
                        totalDx += change.position.x - change.previousPosition.x
                        if (startX <= edgePx && totalDx > thresholdPx) {
                            onOpenDrawer()
                            change.consume()
                            startX = -1f
                            totalDx = 0f
                            activeId = null
                        }
                    }
                }
            }
        }
    }
}

// Centred page heading: title in the middle, subtitle centred
// under it. Every page uses this — no more left-aligned icon
// + title headers in different sizes on different pages.
@Composable
fun PageHeader(title: String, subtitle: String, minDim: Dp) {
    val colorScheme = MaterialTheme.colorScheme
    // Gentle entrance: fade + a small drop from above, once
    // per page open. Light (200ms) on purpose.
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { -it / 8 },
        label = "page-header"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(minDim * 0.004f)
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = (minDim * 0.055f).value.sp,
                color = colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = subtitle,
                fontSize = (minDim * 0.033f).value.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// One small section label, same on every page.
@Composable
fun SectionLabel(text: String, minDim: Dp) {
    Text(
        text = text,
        fontSize = (minDim * 0.038f).value.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// One row of equal option pills (quality, camera, record
// mode). Selected pill is filled, the rest are outlined.
@Composable
fun OptionPills(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    minDim: Dp,
    enabled: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val buttonBg = colorScheme.onBackground
    val buttonText = colorScheme.background
    Row(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            if (index > 0) Spacer(modifier = Modifier.width(minDim * 0.022f))
            val isSelected = option == selected
            Box(
                modifier = Modifier.weight(1f)
                    .clip(RoundedCornerShape(minDim * 0.035f))
                    .background(if (isSelected) buttonBg else colorScheme.surface)
                    .border(
                        1.dp,
                        if (isSelected) buttonBg else colorScheme.outline,
                        RoundedCornerShape(minDim * 0.035f)
                    )
                    .clickable(enabled = enabled) { onSelect(option) }
                    .padding(vertical = minDim * 0.036f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    option,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (minDim * 0.038f).value.sp,
                    color = if (isSelected) buttonText else colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// One compact copy row (label + value + copy button), same on
// Screen Share and Camera Live.
@Composable
fun ShareCopyRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
    minDim: Dp,
    onPageColor: Color,
    labelColor: Color,
    rowBg: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(minDim * 0.016f))
            .background(rowBg)
            .padding(horizontal = minDim * 0.028f, vertical = minDim * 0.012f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                fontSize = (minDim * 0.03f).value.sp,
                color = labelColor
            )
            Text(
                value,
                fontSize = (minDim * 0.036f).value.sp,
                fontWeight = FontWeight.SemiBold,
                color = onPageColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(minDim * 0.022f))
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(minDim * 0.089f)
        ) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                modifier = Modifier.size(minDim * 0.044f),
                tint = onPageColor
            )
        }
    }
}
