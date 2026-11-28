// Location: app/src/main/java/com/masud/moan/thirdeye/ThirdEyeScreen.kt
// DESIGN (2026-11-28): each section has one clean header — a
// big icon in a circle + a bold title, nothing else (title
// only, no subtitles — same rule as every page). Both headers
// use the same style now, so the page reads as one list and
// Screen Share / Camera Live differ by icon and title only.
// (2026-11-22 they had subtitles and different filled/tonal
// circles, which made the two sections look inconsistent.)
// NEW FILE - the "Third Eye" hub drawer screen (2026-11-21).
// Lives in the NEW thirdeye/ folder (after the rename script moved
// the recorder to spy/ and Screen Stream here from network/).
// The hub holds, in this order:
//   1. Screen Share (ScreenStreamScreen) - Share on top, Watch below
//   2. Camera Live (CameraLiveScreen) - Share my camera, Watch a camera
// Colours come from the theme (Color.kt) only, all sizes are
// % of the window, English only, 1.dp borders only.
// Leftward swipe anywhere opens the drawer (universal rule).
package com.masud.moan.thirdeye

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat

@Composable
fun ThirdEyeScreen(
    darkTheme: Boolean
) {
    // All colours come from the theme (Color.kt). darkTheme is used
    // below for the status / navigation bar icon colours.
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val onPageColor = colorScheme.onBackground
    val cardBg = colorScheme.surfaceContainer
    val cardBorder = colorScheme.outline
    val thumbBg = colorScheme.surfaceVariant

    // Status bar + navigation bar match the page background:
    // same fix as the live NetworkScreen / recorder.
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

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(pageBg)
            .navigationBarsPadding()
    ) {
        val screenW = maxWidth
        val screenH = maxHeight
        val minDim = minOf(screenW, screenH)

        val padX = screenW * 0.05f
        val padY = screenH * 0.008f
        val gap = screenH * 0.02f


        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = padX, vertical = padY),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            // 1. Screen Share ON TOP (user's order). The Share-first
            // card order inside ScreenStreamScreen comes from
            // Task B's live ScreenStreamScreen.kt - apply it too.
            Column(
                verticalArrangement = Arrangement.spacedBy(minDim * 0.012f)
            ) {
                ThirdEyeSectionHeader(
                    icon = Icons.Default.ScreenShare,
                    title = "Screen Share",
                    minDim = minDim,
                    screenW = screenW,
                    onPageColor = onPageColor,
                    cardBorder = cardBorder,
                    thumbBg = thumbBg
                )
                ScreenStreamScreen(
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onPageColor = onPageColor,
                    thumbBg = thumbBg,
                    minDim = minDim
                )
            }

            // 2. Camera Live BELOW it - with a clear break between
            // the two sections: a bigger gap plus a thin divider,
            // so Screen Share and Camera Live read as two separate
            // sections, not one long list of similar cards.
            Box(
                modifier = Modifier.fillMaxWidth().height(1.dp).background(cardBorder)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(minDim * 0.012f)
            ) {
                ThirdEyeSectionHeader(
                    icon = Icons.Default.Videocam,
                    title = "Camera Live",
                    minDim = minDim,
                    screenW = screenW,
                    onPageColor = onPageColor,
                    cardBorder = cardBorder,
                    thumbBg = thumbBg
                )
                CameraLiveScreen(
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onPageColor = onPageColor,
                    thumbBg = thumbBg,
                    minDim = minDim
                )
            }

            Spacer(modifier = Modifier.height(screenH * 0.01f))
        }
    }
}

// One section header: a big icon in a circle + a bold title,
// nothing else (title only — no subtitles anywhere in the
// app). Both sections use the SAME style now: tonal circle
// with a 1.dp border. The two sections differ by icon and
// title only, so the page reads as one clean list instead
// of two different-looking blocks. Sizes are % only,
// colours from the theme only.
@Composable
private fun ThirdEyeSectionHeader(
    icon: ImageVector,
    title: String,
    minDim: Dp,
    screenW: Dp,
    onPageColor: Color,
    cardBorder: Color,
    thumbBg: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(screenW * 0.15f)
                .clip(CircleShape)
                .background(thumbBg)
                .border(1.dp, cardBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = onPageColor,
                modifier = Modifier.size(screenW * 0.15f * 0.55f)
            )
        }
        Spacer(modifier = Modifier.width(screenW * 0.03f))
        Text(
            title,
            fontWeight = FontWeight.Bold,
            fontSize = (minDim * 0.042f).value.sp,
            color = onPageColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
