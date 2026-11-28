// Location: app/src/main/java/com/masud/moan/update/UpdateScreen.kt
// UPDATE PAGE (2026-11-29): the last drawer item. Shows the
// installed version and the latest GitHub release, and
// downloads + installs the APK from inside the app — no
// browser, no manual download. The check result is SHARED
// with the drawer footer (2026-11-29 fix46): the app checks
// once when it opens, so this page shows that result at
// once; "Check for update" re-checks by hand and the footer
// dot follows. The API is unauthenticated (60 requests/hour),
// and the check falls back to the web redirect when the API
// is limited (AppUpdater).
// Design: title only, % sizes, B/W like every other page.
package com.masud.moan.update

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.masud.moan.ui.PageHeader
import com.masud.moan.ui.SectionLabel
import kotlinx.coroutines.launch

@Composable
fun UpdateScreen(
    darkTheme: Boolean,
    updateStatus: AppUpdater.UpdateStatus,
    onCheck: () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val cardBg = colorScheme.surface
    val cardBorder = colorScheme.surfaceVariant
    val onPageColor = colorScheme.onBackground
    val dimColor = colorScheme.onSurfaceVariant

    // STATUS BAR: same block as every other tab — the bar
    // colour matches the page, the icon colour follows the
    // APP theme (dark icons in light mode).
    val view = LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            window.statusBarColor = pageBg.toArgb()
            window.navigationBarColor = pageBg.toArgb()
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val scope = rememberCoroutineScope()
    val currentVersion = remember(context) { AppUpdater.currentVersion(context) }
    // The check result is shared with the drawer footer
    // (fix46): the app checks once when it opens, this page
    // shows that result. Only download messages live here.
    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var busy by remember { mutableStateOf(false) }

    val latestTag = updateStatus.latestTag
    val apkUrl = updateStatus.apkUrl
    val updateAvailable = updateStatus.state == AppUpdater.UpdateState.AVAILABLE &&
        apkUrl != null

    val status = downloadStatus ?: when (updateStatus.state) {
        AppUpdater.UpdateState.CHECKING -> "Checking GitHub..."
        AppUpdater.UpdateState.AVAILABLE -> "Update available: $latestTag"
        AppUpdater.UpdateState.UP_TO_DATE -> "You have the latest version."
        AppUpdater.UpdateState.FAILED ->
            updateStatus.error ?: "Could not check for updates. Try again."
    }

    fun runDownload() {
        val url = apkUrl ?: return
        // Android 8+ blocks installs from an app until the
        // user allows it once ("Install unknown apps"). Send
        // them to that screen instead of failing silently.
        if (!AppUpdater.canInstall(context)) {
            downloadStatus = "Allow Moan to install apps first, then tap Download again."
            AppUpdater.openInstallSettings(context)
            return
        }
        scope.launch {
            busy = true
            progress = 0f
            downloadStatus = "Downloading..."
            val file = AppUpdater.downloadApk(context, url) { p -> progress = p }
            busy = false
            if (file == null) {
                progress = -1f
                downloadStatus = "Download failed. Try again, or open the releases page."
            } else {
                progress = -1f
                downloadStatus = "Downloaded. Opening installer..."
                AppUpdater.installApk(context, file)
            }
        }
    }

    // No check on open any more (fix46): the app checked when
    // it opened, and this page shows that shared result.
    // "Check for update" re-checks by hand.

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minDim = minOf(maxWidth, maxHeight)
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(
                start = minDim * 0.028f,
                end = minDim * 0.028f,
                top = minDim * 0.01f,
                bottom = minDim * 0.028f
            ),
            verticalArrangement = Arrangement.spacedBy(minDim * 0.016f)
        ) {
            PageHeader("Update", "GitHub releases", minDim)

            SectionLabel("Version", minDim)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = minDim * 0.045f, vertical = minDim * 0.035f),
                    verticalArrangement = Arrangement.spacedBy(minDim * 0.02f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Current version",
                            modifier = Modifier.weight(1f),
                            fontSize = (minDim * 0.034f).value.sp,
                            color = onPageColor
                        )
                        Text(
                            "v$currentVersion",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (minDim * 0.034f).value.sp,
                            color = onPageColor
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Latest version",
                            modifier = Modifier.weight(1f),
                            fontSize = (minDim * 0.034f).value.sp,
                            color = onPageColor
                        )
                        Text(
                            latestTag ?: if (updateStatus.state == AppUpdater.UpdateState.CHECKING) "Checking..." else "—",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (minDim * 0.034f).value.sp,
                            color = onPageColor
                        )
                    }
                }
            }

            // Status line: what the check / download found.
            Text(
                status,
                fontSize = (minDim * 0.030f).value.sp,
                color = if (status.startsWith("Download failed") ||
                    status.startsWith("Could not") ||
                    status.startsWith("No internet") ||
                    status.startsWith("No release")
                ) colorScheme.error else dimColor
            )

            // Download progress, while a download runs.
            if (progress >= 0f) {
                Column(verticalArrangement = Arrangement.spacedBy(minDim * 0.012f)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(minDim * 0.016f)
                    )
                    Text(
                        "${(progress * 100).toInt()}%",
                        fontSize = (minDim * 0.028f).value.sp,
                        color = dimColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(minDim * 0.01f))

            Button(
                onClick = { downloadStatus = null; onCheck() },
                enabled = !busy && updateStatus.state != AppUpdater.UpdateState.CHECKING,
                modifier = Modifier.fillMaxWidth().height(minDim * 0.16f),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.onBackground,
                    contentColor = colorScheme.background
                )
            ) {
                Text(
                    "Check for update",
                    fontSize = (minDim * 0.034f).value.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = { runDownload() },
                enabled = updateAvailable && !busy,
                modifier = Modifier.fillMaxWidth().height(minDim * 0.16f),
                shape = RoundedCornerShape(minDim * 0.055f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.onBackground,
                    contentColor = colorScheme.background
                )
            ) {
                Text(
                    "Download & Install",
                    fontSize = (minDim * 0.034f).value.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            TextButton(
                onClick = { AppUpdater.openReleasesPage(context) },
                modifier = Modifier.fillMaxWidth().height(minDim * 0.14f)
            ) {
                Text(
                    "Open releases page",
                    fontSize = (minDim * 0.034f).value.sp,
                    color = onPageColor
                )
            }

            Text(
                "Updates come from GitHub releases (masudibnbelat/moan).",
                fontSize = (minDim * 0.028f).value.sp,
                color = dimColor
            )
        }
    }
}
