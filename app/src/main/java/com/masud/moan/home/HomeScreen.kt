// Location: app/src/main/java/com/masud/moan/home/HomeScreen.kt
package com.masud.moan.home

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.masud.moan.navigation.ToolRoute

// Home — the first screen on app launch.
// Every tool as a small card in a 2-column grid. Tap a card
// to open that tool. Black / white only, English only,
// % sizes only (no fixed dp/sp except 1.dp hairlines).
@Composable
fun HomeScreen(
    darkTheme: Boolean,
    onNavigate: (ToolRoute) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val cardBg = colorScheme.surface
    val cardBorder = colorScheme.surfaceVariant
    val onPageColor = colorScheme.onBackground
    val thumbBg = colorScheme.surfaceVariant
    val tools = ToolRoute.entries.filter { it != ToolRoute.HOME && it != ToolRoute.UPDATE }

    // STATUS BAR (2026-11-28 fix41): Home never set the bar
    // colours, so in LIGHT mode the bar kept enableEdgeToEdge's
    // default (light icons, following the SYSTEM theme) on the
    // light page background — time and icons were invisible.
    // The bar colour matches the page, and the icon colour
    // follows the APP theme (dark icons in light mode).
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(pageBg)) {
        val windowW = maxWidth
        val windowH = maxHeight
        val minDim = minOf(windowW, windowH)
        val pad = windowW * 0.045f
        val gap = windowH * 0.014f
        val scroll = rememberScrollState()

        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = pad, vertical = gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            // Tool cards, 2 per row. Each card fades + rises
            // in, one after another (50ms apart) — a light entrance.
            tools.chunked(2).forEachIndexed { rowIndex, rowTools ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(windowW * 0.03f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowTools.forEachIndexed { colIndex, tool ->
                        val cardIndex = rowIndex * 2 + colIndex
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(tween(250, delayMillis = cardIndex * 50)) +
                                slideInVertically(tween(250, delayMillis = cardIndex * 50)) { it / 6 },
                            modifier = Modifier.weight(1f)
                        ) {
                            ToolCard(
                                tool = tool,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onPageColor = onPageColor,
                                thumbBg = thumbBg,
                                minDim = minDim,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onNavigate(tool) }
                            )
                        }
                    }
                    // Odd row: fill the empty slot so cards stay equal width.
                    if (rowTools.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

        }
    }
}

@Composable
private fun ToolCard(
    tool: ToolRoute,
    cardBg: Color,
    cardBorder: Color,
    onPageColor: Color,
    thumbBg: Color,
    minDim: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.aspectRatio(1.05f),
        shape = RoundedCornerShape(minDim * 0.06f),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        // WATERMARK (2026-11-28 fix34, FINAL): one icon per
        // card, BIG (0.28f) at the top-right, faded to 0.10
        // alpha (fix35), bleeding off the corner — the Card
        // clips it. No small icon, no arrow.
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                tool.icon,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = minDim * 0.04f, y = -minDim * 0.02f)
                    .size(minDim * 0.28f),
                // THEME-AWARE (2026-11-28 fix37): pure White
                // vanished in LIGHT mode (white on a white
                // card). onBackground is near-white in dark
                // mode, near-black in light mode — the icon
                // reads as a watermark in both.
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
            )
            Column(
                modifier = Modifier.fillMaxSize()
                    .padding(minDim * 0.045f),
                verticalArrangement = Arrangement.spacedBy(minDim * 0.02f)
            ) {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    tool.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = (minDim * 0.042f).value.sp,
                    color = onPageColor
                )
                Text(
                    tool.subtitle,
                    fontSize = (minDim * 0.028f).value.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
