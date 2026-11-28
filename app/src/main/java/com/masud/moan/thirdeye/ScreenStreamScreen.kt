// Location: app/src/main/java/com/masud/moan/thirdeye/ScreenStreamScreen.kt

// WATCH-LINK FIX (2026-11-22): pasting a link now really opens
// it - the Open button counts the password carried by the link
// (#pw=), not only the typed password box. Before this fix the
// button stayed grey after pasting a link unless the password
// was ALSO typed by hand, because its enabled check only looked
// at the typed box; the LaunchedEffect auto-fill below was the
// only bridge, and it skipped whenever the password box was not
// empty. openWatch() now also takes the link password first
// (same as Camera Live), so a stale typed password can no longer
// break a pasted link.

// FIX (2026-11-21): password minimum is now 4
// (ScreenStreamPrefs.MIN_PASSWORD_LENGTH, same as Camera Live);
// the live Password row shows masked dots only and its copy
// button never copies the password; starting a Screen Stream
// stops Camera Live first (mutual exclusion). Watch sessions
// are in-memory only (Prefs functions keep the same names).

// Screen Stream screen for the Third Eye screen (2026-11-21).
// Called once in ThirdEyeScreen.kt, ABOVE the CameraLiveScreen call
// (Screen Share on top, Camera Live below - user's order).
//
//   ScreenStreamScreen(
//       cardBg = cardBg,
//       cardBorder = cardBorder,
//       onPageColor = onPageColor,
//       thumbBg = thumbBg,
//       minDim = minDim
//   )
//
// Same package as ThirdEyeScreen, so no import is needed for it.
// Two clean cards, % sizes and theme colours like the rest of
// the Network screen, no fixed dp/sp except 1.dp borders:
//
//   2. WATCH A SCREEN - two ways in: paste someone else's link,
//      or type their Room ID - then the password, tap Open, and
//      their screen plays in the app (WebView), full screen, no
//      browser. A pasted link already carries the password (#pw=),
//      so it auto-fills and no separate password entry is needed.
//      The #pw= fragment is never sent to the server in the URL.
//      PERSISTENT WATCH (2026-11-21): the watch is saved, so
//      leaving the app or the Network screen and coming back
//      reopens it by itself, live, until "Stop watching" is
//      tapped. Back / X only hides it - the session stays.
//      (Android pauses the picture while the app is in the
//      background; the session is what survives, and the live
//      screen is back the moment the Network tab opens again.)
//   MINIMAL PASS (2026-11-21): everything made smaller - tighter
//      card padding, gaps, titles, icons, buttons and fonts - so
//      the section takes less room and feels light. Still % sizes
//      only, still Material 3, still theme colours only.
//   1. SHARE MY SCREEN - type a password (mandatory, at least
//      4 characters), tap Start Stream, the phone's screen goes
//      live through the relay server and a link appears to copy
//      and send to anyone. Anyone opening it in any browser watches
//      at once - the link already carries the password (#pw=).
//      Quality (Low / Medium /
//      High) sits right in the card as three small pills - no
//      Settings button, no expander (2026-11-21).
//   LIVE BLOCK REDESIGN (2026-11-21): while streaming, three
//      compact copy rows - Stream link, Room ID, Password - each
//      with its own copy button. "Room" is now called "Room ID"
//      everywhere. Tight spacing, % sizes only, all colours from
//      the theme (colorScheme + the card colours passed in).
//
// RELAY URL IS CODE-ONLY (2026-11-21): the server address lives
// only in ScreenStreamPrefs.DEFAULT_RELAY_URL - it is NEVER
// shown or edited in the app UI, so users never see it. If the
// relay ever moves, change that one line in the code.
// The share link itself must contain the address (that is how
// a browser reaches the stream) - that link is only shown while
// streaming, to be copied and sent.
//
// The system capture dialog appears every time a stream starts
// (Android's rule). The stream stops if the phone locks or the
// screen turns off - keep the screen on while streaming.
// Sound is NOT streamed - picture only.
package com.masud.moan.thirdeye

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.net.URLEncoder
import kotlinx.coroutines.delay
import com.masud.moan.ui.OptionPills
import com.masud.moan.ui.SectionLabel
import com.masud.moan.ui.ShareCopyRow

private fun formatElapsed(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}


@Composable
fun ScreenStreamScreen(
    cardBg: Color,
    cardBorder: Color,
    onPageColor: Color,
    thumbBg: Color,
    minDim: Dp
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val buttonBg = onPageColor
    val buttonText = cardBg

    // Relay URL: code-only, from ScreenStreamPrefs. Never shown
    // or edited in the UI - users must never see the server address.
    val relayUrl = ScreenStreamPrefs.savedRelayUrl(context)

    var note by remember { mutableStateOf<String?>(null) }

    // WATCH - someone else's stream.
    var watchUrl by remember { mutableStateOf("") }
    var watchRoomId by remember { mutableStateOf("") }
    var watchPassword by remember { mutableStateOf("") }
    var watchPasswordVisible by remember { mutableStateOf(false) }
    // baseUrl + room + password of the stream being watched.
    // Restored from the saved session, so leaving the app or the
    // Network screen and coming back reopens the watch by itself.
    var viewerOpen by remember { mutableStateOf(ScreenStreamPrefs.loadWatchSession(context)) }

    // SHARE - my stream.
    var sharePassword by remember { mutableStateOf(ScreenStreamPrefs.savedPassword(context)) }
    var sharePasswordVisible by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(ScreenStreamPrefs.savedQuality(context)) }
    var waitingProjection by remember { mutableStateOf(false) }

    // Live state from the service, polled like Third Eye does.
    var isStreaming by remember { mutableStateOf(ScreenStreamService.isStreaming) }
    var isStarting by remember { mutableStateOf(ScreenStreamService.isStarting) }
    var roomCode by remember { mutableStateOf(ScreenStreamService.roomCode) }
    var streamUrl by remember { mutableStateOf(ScreenStreamService.streamUrl) }
    var viewerCount by remember { mutableStateOf(ScreenStreamService.viewerCount) }
    var elapsedSec by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            isStreaming = ScreenStreamService.isStreaming
            isStarting = ScreenStreamService.isStarting
            roomCode = ScreenStreamService.roomCode
            streamUrl = ScreenStreamService.streamUrl
            viewerCount = ScreenStreamService.viewerCount
            if (isStreaming) {
                elapsedSec =
                    (System.currentTimeMillis() - ScreenStreamService.startedAtMillis) / 1000
            } else {
                elapsedSec = 0L
            }
            ScreenStreamService.takeError()?.let { note = it }
            // Fast poll only while streaming or starting.
            delay(if (isStreaming || isStarting) 500 else 2000)
        }
    }

    // PASSWORD-IN-LINK (2026-11-21): pasting a link that carries
    // #pw= auto-fills the password field, so the viewer never
    // types it separately.
    LaunchedEffect(watchUrl) {
        if (watchPassword.isBlank()) {
            ScreenStreamPrefs.parsePasswordFromLink(watchUrl)?.let { watchPassword = it }
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        waitingProjection = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenStreamService.start(
                context, result.resultCode, result.data!!,
                sharePassword, relayUrl, quality
            )
        } else {
            note = "Screen sharing was not allowed."
        }
    }

    fun startStream() {
        // MUTUAL EXCLUSION (2026-11-21): starting a Screen Stream
        // stops Camera Live first - only one can run at a time.
        // Same package, so no import is needed.
        CameraLiveService.stop(context)
        if (sharePassword.length < ScreenStreamPrefs.MIN_PASSWORD_LENGTH) {
            note = "Password must be at least 4 characters."
            return
        }
        if (!relayUrl.startsWith("http://") && !relayUrl.startsWith("https://")) {
            note = "Relay server address is not valid."
            return
        }
        ScreenStreamPrefs.savePassword(context, sharePassword)
        ScreenStreamPrefs.saveQuality(context, quality)
        note = null
        val manager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        waitingProjection = true
        try {
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: Exception) {
            waitingProjection = false
            note = "Screen sharing is not available on this phone."
        }
    }

    fun openWatch() {
        // Two ways in: a pasted link, or a typed Room ID.
        // The link wins when both are filled.
        val code = if (watchUrl.isNotBlank()) {
            ScreenStreamPrefs.parseRoomCode(watchUrl)
        } else {
            val typed = watchRoomId.trim().uppercase()
            if (Regex("^[A-Za-z0-9]{6}$").matches(typed)) typed else null
        }
        if (code == null) {
            note = if (watchUrl.isNotBlank()) "That link has no room code."
            else "Type the 6-letter Room ID."
            return
        }
        // PASSWORD-IN-LINK (2026-11-22): the password carried by
        // the pasted link (#pw=) wins when a link is pasted, so
        // opening a shared link needs no separate password entry.
        // A typed password is only used when the link carries
        // none (or when no link was pasted, only a Room ID).
        // Screen Stream minimum is 4 (2026-11-21 fix - same as
        // Camera Live).
        val effectivePassword = ScreenStreamPrefs.parsePasswordFromLink(watchUrl)
            ?: if (watchPassword.isNotBlank()) watchPassword else ""
        if (effectivePassword.length < ScreenStreamPrefs.MIN_PASSWORD_LENGTH) {
            note = "Password must be at least 4 characters."
            return
        }
        note = null
        val baseUrl = ScreenStreamPrefs.parseBaseUrl(watchUrl, relayUrl)
        ScreenStreamPrefs.saveWatchSession(context, baseUrl, code, effectivePassword)
        viewerOpen = Triple(baseUrl, code, effectivePassword)
    }

    // WATCH-LINK FIX (2026-11-22): the Open button counts the
    // password inside a pasted link too - exactly the check
    // Camera Live already had. A full link alone is enough:
    // link + its #pw= password, no typing needed. Typing a
    // Room ID + password still works the same as before.
    val linkPasswordLength =
        ScreenStreamPrefs.parsePasswordFromLink(watchUrl)?.length ?: 0
    val watchReady = (watchUrl.isNotBlank() || watchRoomId.isNotBlank()) &&
        (watchPassword.length >= ScreenStreamPrefs.MIN_PASSWORD_LENGTH ||
            linkPasswordLength >= ScreenStreamPrefs.MIN_PASSWORD_LENGTH)

    fun copyText(label: String, value: String) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            note = "$label copied."
        } catch (_: Exception) {
            note = "Could not copy."
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(minDim * 0.012f)
    ) {
        if (note != null) {
            Text(
                text = note ?: "",
                fontSize = (minDim * 0.034f).value.sp,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionLabel("Step 1 - Share", minDim)
        // SHARE MY SCREEN - password, then Start Stream.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(minDim * 0.05f),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, cardBorder)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(minDim * 0.022f),
                verticalArrangement = Arrangement.spacedBy(minDim * 0.010f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(minDim * 0.1f).clip(CircleShape).background(buttonBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ScreenShare, contentDescription = null, modifier = Modifier.size(minDim * 0.05f), tint = buttonText)
                    }
                    Spacer(modifier = Modifier.width(minDim * 0.033f))
                    Text("Share my screen", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.042f).value.sp, color = onPageColor, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = sharePassword,
                    onValueChange = { sharePassword = it },
                    label = { Text("Stream password") },
                    placeholder = { Text("At least 4 characters") },
                    singleLine = true,
                    visualTransformation = if (sharePasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { sharePasswordVisible = !sharePasswordVisible }) {
                            Icon(
                                if (sharePasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (sharePasswordVisible) "Hide password" else "Show password",
                                modifier = Modifier.size(minDim * 0.056f)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = onPageColor,
                        unfocusedBorderColor = cardBorder,
                        cursorColor = onPageColor
                    )
                )
                // QUALITY - always visible, three small pills.
                // No Settings button and no expander: this is the
                // only setting, and the pills take very little room.
                Text(
                    "Quality",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (minDim * 0.034f).value.sp,
                    color = onPageColor
                )
                // Same pill row as Camera Live (OptionPills).
                OptionPills(
                    options = listOf("Low", "Medium", "High"),
                    selected = quality,
                    onSelect = { quality = it },
                    minDim = minDim
                )
                Button(
                    onClick = {
                        if (isStreaming || isStarting) ScreenStreamService.stop(context)
                        else startStream()
                    },
                    enabled = !waitingProjection && (isStreaming || isStarting || sharePassword.length >= ScreenStreamPrefs.MIN_PASSWORD_LENGTH),
                    modifier = Modifier.fillMaxWidth().height(minDim * 0.12f),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isStreaming || isStarting) colorScheme.error else buttonBg,
                        contentColor = if (isStreaming || isStarting) Color.White else buttonText
                    )
                ) {
                    Text(
                        when {
                            isStreaming -> "Stop Streaming"
                            isStarting || waitingProjection -> "Starting..."
                            else -> "Start Stream"
                        },
                        fontSize = (minDim * 0.038f).value.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                // Status + error, right under the button where the
                // user is looking - the note at the top of the
                // section is too far up to notice while starting.
                if (isStarting || waitingProjection) {
                    Text(
                        "Connecting to the relay server… If the server was asleep, this can take up to a minute.",
                        fontSize = (minDim * 0.034f).value.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (note != null) {
                    Text(
                        text = note ?: "",
                        fontSize = (minDim * 0.034f).value.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (isStreaming) {
                    Text(
                        "Live  ${formatElapsed(elapsedSec)}  •  Room ID ${roomCode ?: ""}  •  Watching: $viewerCount",
                        fontSize = (minDim * 0.034f).value.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    streamUrl?.let { url ->
                        ShareCopyRow(
                            label = "Stream link",
                            value = url,
                            onCopy = { copyText("Link", url) },
                            minDim = minDim,
                            onPageColor = onPageColor,
                            labelColor = colorScheme.onSurfaceVariant,
                            rowBg = thumbBg
                        )
                    }
                    roomCode?.let { code ->
                        ShareCopyRow(
                            label = "Room ID",
                            value = code,
                            onCopy = { copyText("Room ID", code) },
                            minDim = minDim,
                            onPageColor = onPageColor,
                            labelColor = colorScheme.onSurfaceVariant,
                            rowBg = thumbBg
                        )
                    }
                    // PASSWORD ROW (2026-11-21 fix): masked dots
                    // only - the real password is never shown and
                    // its copy button copies nothing sensitive.
                    ShareCopyRow(
                        label = "Password",
                        value = "•".repeat(sharePassword.length),
                        onCopy = { note = "Password is hidden. Copy the stream link instead." },
                        minDim = minDim,
                        onPageColor = onPageColor,
                        labelColor = colorScheme.onSurfaceVariant,
                        rowBg = thumbBg
                    )
                }
            }
        }

        SectionLabel("Step 2 - Watch", minDim)
        // WATCH A SCREEN - paste a link, type the password, Open.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(minDim * 0.05f),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, cardBorder)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(minDim * 0.022f),
                verticalArrangement = Arrangement.spacedBy(minDim * 0.010f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(minDim * 0.1f).clip(CircleShape).background(thumbBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(minDim * 0.05f), tint = onPageColor)
                    }
                    Spacer(modifier = Modifier.width(minDim * 0.033f))
                    Text("Watch a screen", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.042f).value.sp, color = onPageColor, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = watchUrl,
                    onValueChange = { watchUrl = it },
                    label = { Text("Stream link") },
                    placeholder = { Text("https://…/?room=ABC123#pw=...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = onPageColor,
                        unfocusedBorderColor = cardBorder,
                        cursorColor = onPageColor
                    )
                )
                // - or - Room ID instead of a link.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f).height(1.dp).background(cardBorder)
                    )
                    Text(
                        "or",
                        fontSize = (minDim * 0.030f).value.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = minDim * 0.022f)
                    )
                    Box(
                        modifier = Modifier.weight(1f).height(1.dp).background(cardBorder)
                    )
                }
                OutlinedTextField(
                    value = watchRoomId,
                    onValueChange = { watchRoomId = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) },
                    label = { Text("Room ID") },
                    placeholder = { Text("ABC123") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = onPageColor,
                        unfocusedBorderColor = cardBorder,
                        cursorColor = onPageColor
                    )
                )
                OutlinedTextField(
                    value = watchPassword,
                    onValueChange = { watchPassword = it },
                    label = { Text("Password") },
                    placeholder = { Text("At least 4 characters") },
                    singleLine = true,
                    visualTransformation = if (watchPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { watchPasswordVisible = !watchPasswordVisible }) {
                            Icon(
                                if (watchPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (watchPasswordVisible) "Hide password" else "Show password",
                                modifier = Modifier.size(minDim * 0.056f)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = onPageColor,
                        unfocusedBorderColor = cardBorder,
                        cursorColor = onPageColor
                    )
                )
                Button(
                    onClick = { openWatch() },
                    enabled = watchReady,
                    modifier = Modifier.fillMaxWidth().height(minDim * 0.12f),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonBg,
                        contentColor = buttonText
                    )
                ) {
                    Text(
                        "Open",
                        fontSize = (minDim * 0.038f).value.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                // A hidden watch can be brought back without
                // typing anything: the session is still saved.
                val savedWatch = ScreenStreamPrefs.loadWatchSession(context)
                if (savedWatch != null && viewerOpen == null) {
                    Button(
                        onClick = { viewerOpen = savedWatch },
                        modifier = Modifier.fillMaxWidth().height(minDim * 0.12f),
                        shape = RoundedCornerShape(minDim * 0.055f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonBg,
                            contentColor = buttonText
                        )
                    ) {
                        Text(
                            "Resume watching Room ID ${savedWatch.second}",
                            fontSize = (minDim * 0.038f).value.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // VIEWER - full-screen dialog with the stream in a WebView.
    // The password goes in the URL fragment (#pw=...), so it is
    // never sent to the server as part of the address.
    viewerOpen?.let { (baseUrl, code, pw) ->
        val viewerUrl = try {
            "$baseUrl/?room=$code#pw=" + URLEncoder.encode(pw, "UTF-8")
        } catch (_: Exception) {
            "$baseUrl/?room=$code"
        }
        Dialog(
            // Back / X only HIDES the viewer - the watch session
            // stays saved and reopens when the Network screen is
            // opened again. "Stop watching" below ends it for good.
            onDismissRequest = { viewerOpen = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(minDim * 0.028f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewerOpen = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(minDim * 0.067f))
                    }
                    Text(
                        "Room ID $code",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (minDim * 0.038f).value.sp,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = {
                        try {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(viewerUrl)
                            )
                            context.startActivity(intent)
                        } catch (_: Exception) {
                        }
                    }) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Open in browser", tint = Color.White, modifier = Modifier.size(minDim * 0.05f))
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewClient = WebViewClient()
                            loadUrl(viewerUrl)
                        }
                    },
                    onRelease = { webView ->
                        try {
                            webView.stopLoading()
                            webView.destroy()
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier.fillMaxSize().weight(1f)
                )
                Button(
                    onClick = {
                        ScreenStreamPrefs.clearWatchSession(context)
                        viewerOpen = null
                        note = "Stopped watching."
                    },
                    modifier = Modifier.fillMaxWidth()
                        .padding(minDim * 0.028f)
                        .height(minDim * 0.12f),
                    shape = RoundedCornerShape(minDim * 0.055f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.error,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        "Stop watching",
                        fontSize = (minDim * 0.038f).value.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
