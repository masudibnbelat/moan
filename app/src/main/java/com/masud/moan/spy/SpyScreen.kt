// Location: app/src/main/java/com/masud/moan/spy/SpyScreen.kt
// Ported from CalNyx BlueFilmScreen.kt (V8). Only the package
// name and BlueFilm -> Spy renames changed, plus the Moan
// palette (black/white greys, title in primary colour) and
// % sizing. Logic, strings and behaviour otherwise identical.
// V8 design notes kept from the source:
//  1. STATUS BAR MATCH: the page background is drawn FIRST,
//     before the status/navigation bar padding, so it covers
//     the area behind the status bar too; AND the window's
//     status/navigation bar colors are set to the same page
//     background, with light/dark icons chosen for the theme.
//  2. No "Ready" text on the Record card - the card is just
//     the Start/Stop button (plus the note when there is one).
//     "Recording - mm:ss" and "Starting..." still show while
//     recording / starting.
//  3. Damaged videos are MARKED on their card in red:
//     "Damaged - cannot play", so the user knows BEFORE
//     tapping instead of tapping and getting nothing.
//  4. A failed Play shows a Toast with the exact reason as
//     well as the note - a tap must never silently do nothing.
//  5. Date and size are on separate lines in the grid card.
//  6. DELETE CONFIRM DIALOG: tapping Delete opens a small
//     confirmation dialog - "Delete video?" with the video
//     name, Delete (red) and Cancel.
//  7. FOLDERS AS A GRID: videos live INSIDE folders, never
//     loose on the page. Tap a folder to open it; "+ New
//     folder" creates more folders. Long-press a video card
//     to move it to another folder.
//  8. CAMERA TOGGLE ONLY IN SETTINGS (Back/Front + Quality).
package com.masud.moan.spy

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import com.masud.moan.ui.OptionPills
import com.masud.moan.ui.PageHeader
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.masud.moan.ui.theme.AccentRed
import com.masud.moan.ui.theme.AccentRedDark
import com.masud.moan.ui.SectionLabel
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// combinedClickable (long-press to move) is an experimental
// foundation API - opt in so the build does not fail on it.
// This screen has no drawer button of its own (the drawer
// opens from the top bar / edge swipe in MainActivity),
// same as CalNyx — so there is no onOpenDrawer parameter.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpyScreen(darkTheme: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Colours come from the theme (Color.kt / MaterialTheme) —
    // no hex literals in this file any more. thumbBg is
    // surfaceVariant in both themes.
    val colorScheme = MaterialTheme.colorScheme
    val pageBg = colorScheme.background
    val cardBg = colorScheme.surface
    val primary = colorScheme.onBackground
    val secondary = colorScheme.onSurfaceVariant
    val cardBorder = colorScheme.surfaceVariant
    val thumbBg = colorScheme.surfaceVariant
    val buttonBg = if (darkTheme) colorScheme.onBackground else colorScheme.primary
    val buttonText = colorScheme.onPrimary
    val red = if (darkTheme) AccentRedDark else AccentRed

    // Status bar + navigation bar match the page background:
    // the top strip (clock, battery, WiFi, network) must be
    // the same colour as the page below it, in both themes,
    // with icons light in dark mode and dark in light mode.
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

    var isRecording by remember { mutableStateOf(SpyService.isRecording) }
    var isStarting by remember { mutableStateOf(SpyService.isStarting) }
    var elapsedSec by remember { mutableStateOf(0L) }
    var note by remember { mutableStateOf<String?>(null) }
    var deleteFile by remember { mutableStateOf<File?>(null) }
    var facing by remember { mutableStateOf(SpyService.savedFacing(context)) }
    var quality by remember { mutableStateOf(SpyService.savedQuality(context)) }
    // SCREEN RECORD state (2026-11-27): "camera" or "screen",
    // saved in spy_prefs so the choice survives a restart.
    var recordMode by remember { mutableStateOf(SpyScreenRecordService.savedMode(context)) }
    var micOn by remember { mutableStateOf(SpyService.savedMicEnabled(context)) }
    var showTouches by remember { mutableStateOf(SpyScreenRecordService.savedShowTouches(context)) }
    var isScreenRecording by remember { mutableStateOf(SpyScreenRecordService.isRecording) }
    var isScreenStarting by remember { mutableStateOf(SpyScreenRecordService.isStarting) }
    var screenElapsedSec by remember { mutableStateOf(0L) }
    var folders by remember { mutableStateOf(SpyStore.listFolders(context)) }
    var currentFolder by remember { mutableStateOf<String?>(null) }
    var videos by remember { mutableStateOf<List<File>>(emptyList()) }
    var newFolderName by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var moveFile by remember { mutableStateOf<File?>(null) }
    var renameFile by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }
    val thumbBitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    // Videos whose thumbnail could not be made in the
    // background prep — shown as "Damaged - cannot play"
    // on their card.
    val damagedNames = remember { mutableStateSetOf<String>() }

    fun refreshAll() {
        folders = SpyStore.listFolders(context)
        // The list comes from SQLite (SpyDb, spy.db): sync
        // the folders from disk first, then read the rows.
        // The files are the truth — if SQLite ever fails,
        // the page falls back to the files on disk.
        scope.launch(Dispatchers.IO) {
            try {
                val db = SpyDb(context)
                folders.forEach { db.syncFolder(context, it) }
                val list = if (currentFolder != null) {
                    db.getVideosInFolder(currentFolder!!)
                } else {
                    emptyList()
                }
                withContext(Dispatchers.Main) { videos = list }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    videos = if (currentFolder != null) {
                        SpyStore.listVideosInFolder(context, currentFolder!!)
                    } else {
                        emptyList()
                    }
                }
            }
        }
    }

    fun openFolder(folder: String) {
        currentFolder = folder
        moveFile = null
        renameFile = null
        deleteFile = null
        scope.launch(Dispatchers.IO) {
            try {
                val db = SpyDb(context)
                db.syncFolder(context, folder)
                val list = db.getVideosInFolder(folder)
                withContext(Dispatchers.Main) { videos = list }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    videos = SpyStore.listVideosInFolder(context, folder)
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SpyService.start(context, facing)
            note = null
        } else {
            note = "Camera permission was not given."
        }
    }

    // SCREEN RECORD (2026-11-27): the service already existed
    // (SpyScreenRecordService + SR_*.mp4 in SpyStore) but this
    // page had no way to start it. The system capture dialog
    // appears once per recording (Android's rule).
    val screenRecordLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            SpyScreenRecordService.start(context, result.resultCode, result.data!!, micOn, quality)
            note = null
        } else {
            note = "Screen recording was not allowed."
        }
    }

    fun launchScreenCapture() {
        try {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenRecordLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: Exception) {
            note = "Screen recording is not available on this phone."
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        // Denied mic still records — video only, mic off.
        if (!granted && micOn) {
            micOn = false
            SpyService.saveMicEnabled(context, false)
            note = "Microphone permission was not given — recording without sound."
        }
        // Continue where the request came from. Screen Share
        // goes back to the capture dialog; Front/Back camera
        // continues its start inline here (camera check +
        // start) so this launcher never has to call the
        // startRecording() declared below it.
        if (recordMode == "screen") {
            launchScreenCapture()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            SpyService.start(context, facing)
            note = null
        } else {
            cameraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // SHOW TOUCHES (2026-11-28): turning the toggle on needs
    // "Modify system settings". The toggle opens that screen;
    // on return the switch shows the real permission state.
    val writeSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        showTouches = Settings.System.canWrite(context)
        SpyScreenRecordService.saveShowTouches(context, showTouches)
    }

    fun startScreenRecording() {
        if (isScreenRecording || isScreenStarting) return
        if (micOn && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchScreenCapture()
        }
    }

    fun startRecording() {
        if (isRecording || isStarting) return
        // Mic first: camera records with sound when Mic is on.
        // The audio request returns here (audioLauncher), so a
        // denied mic still records — video only, mic off.
        if (micOn && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            SpyService.start(context, facing)
            note = null
        } else {
            cameraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // External player only. Play is FileProvider +
    // startActivity straight from the file - instant, no
    // temp copy. A failed Play ALWAYS answers with a Toast
    // (visible wherever the user is) as well as the note -
    // a tap must never silently do nothing.
    fun playFile(file: File) {
        scope.launch(Dispatchers.IO) {
            val err = SpyStore.playVideoError(context, file)
            withContext(Dispatchers.Main) {
                val message = when (err) {
                    null -> null
                    "no_file" -> "Video file is missing."
                    "no_fileprovider" -> "FileProvider path is missing. Replace res/xml/file_paths.xml with the merged one."
                    "no_player" -> "No video player app found on this phone."
                    else -> "Player could not be started."
                }
                note = message
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun downloadFile(file: File) {
        note = "Downloading..."
        scope.launch(Dispatchers.IO) {
            val ok = SpyStore.exportToGallery(context, file)
            withContext(Dispatchers.Main) {
                note = if (ok) "Downloaded to Movies / Moan." else "Download failed."
            }
        }
    }

    LaunchedEffect(Unit) {
        var wasRecording = false
        var wasScreenRecording = false
        while (true) {
            val rec = SpyService.isRecording
            val starting = SpyService.isStarting
            if (rec != isRecording) isRecording = rec
            if (starting != isStarting) isStarting = starting
            if (rec) {
                elapsedSec = (System.currentTimeMillis() - SpyService.startedAtMillis) / 1000
            } else if (wasRecording) {
                elapsedSec = 0L
                refreshAll()
                note = "Saved to Spy."
            }
            wasRecording = rec
            val srec = SpyScreenRecordService.isRecording
            val sstarting = SpyScreenRecordService.isStarting
            if (srec != isScreenRecording) isScreenRecording = srec
            if (sstarting != isScreenStarting) isScreenStarting = sstarting
            if (srec) {
                screenElapsedSec = (System.currentTimeMillis() - SpyScreenRecordService.startedAtMillis) / 1000
            } else if (wasScreenRecording) {
                screenElapsedSec = 0L
                refreshAll()
                note = "Screen recording saved to Spy."
            }
            wasScreenRecording = srec
            // Poll fast only while something is recording or
            // starting (the timer needs it); when idle, wake
            // 4x less often — less battery, same behaviour.
            val active = rec || starting || srec || sstarting
            delay(if (active) 500 else 2000)
        }
    }

    // Background prep, once per video: make a thumbnail
    // frame. In the folders view it preps the first video of
    // each folder (the folder cover); inside a folder it
    // preps every video there. Nothing here blocks the UI.
    // A video with no thumbnail is marked damaged on its
    // card, so the user knows BEFORE tapping it.
    LaunchedEffect(videos, folders, currentFolder) {
        withContext(Dispatchers.IO) {
            val db = SpyDb(context)
            val targets = if (currentFolder != null) {
                videos
            } else {
                folders.mapNotNull { db.getVideosInFolder(it).firstOrNull() }
            }
            for (file in targets) {
                val name = SpyStore.displayName(file)
                if (thumbBitmaps.containsKey(name) || damagedNames.contains(name)) continue
                val thumb = SpyStore.prepareThumbnail(context, file)
                if (thumb == null) {
                    withContext(Dispatchers.Main) { damagedNames.add(name) }
                    continue
                }
                val bmp = BitmapFactory.decodeFile(thumb.absolutePath)?.asImageBitmap()
                if (bmp != null) {
                    withContext(Dispatchers.Main) { thumbBitmaps[name] = bmp }
                }
            }
        }
    }

    BoxWithConstraints(
        // Background FIRST, then the bar paddings: the page
        // colour covers the area behind the status bar too,
        // so the top strip matches the page below it.
        modifier = Modifier.fillMaxSize()
            .background(pageBg)
            .navigationBarsPadding()
    ) {
        val screenW = maxWidth
        val screenH = maxHeight
        val minDim = minOf(screenW, screenH)
        val padX = screenW * 0.04f
        val padY = screenH * 0.015f
        val gap = screenH * 0.015f
        val cardPad = screenW * 0.035f
        val thumbH = screenW * 0.30f
        val actionBtn = screenW * 0.10f

        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = padX),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            SectionLabel("Record", minDim)
            // STEP 1 — pick ONE of three. Front / Back camera
            // record with that facing; Screen Share records
            // the screen. The camera choice used to live in the
            // hidden Settings card, so a screen recording still
            // showed camera options — now the camera only
            // appears when a camera mode is picked.
            OptionPills(
                // SHORT TABS (2026-11-28): Front / Back / Screen.
                options = listOf("Front", "Back", "Screen"),
                selected = when {
                    recordMode == "screen" -> "Screen"
                    facing == CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                    else -> "Back"
                },
                onSelect = {
                    when (it) {
                        "Front" -> {
                            recordMode = "camera"
                            facing = CameraCharacteristics.LENS_FACING_FRONT
                            SpyService.saveFacing(context, facing)
                            SpyScreenRecordService.saveMode(context, recordMode)
                        }
                        "Back" -> {
                            recordMode = "camera"
                            facing = CameraCharacteristics.LENS_FACING_BACK
                            SpyService.saveFacing(context, facing)
                            SpyScreenRecordService.saveMode(context, recordMode)
                        }
                        else -> {
                            recordMode = "screen"
                            SpyScreenRecordService.saveMode(context, recordMode)
                        }
                    }
                },
                minDim = minDim,
                enabled = !isRecording && !isStarting && !isScreenRecording && !isScreenStarting
            )

            // STEP 2 — microphone, camera AND screen share.
            // Camera records with sound when Mic is on (the
            // service adds the mic audio track), video only
            // when it is off.
            OptionPills(
                options = listOf("Mic on", "Mic off"),
                selected = if (micOn) "Mic on" else "Mic off",
                onSelect = {
                    micOn = it == "Mic on"
                    SpyService.saveMicEnabled(context, micOn)
                },
                minDim = minDim,
                enabled = !isRecording && !isStarting && !isScreenRecording && !isScreenStarting
            )

            // Quality — one row for camera and screen recording.
            OptionPills(
                options = listOf("720p", "1080p"),
                selected = if (quality == 1080) "1080p" else "720p",
                onSelect = {
                    quality = if (it == "1080p") 1080 else 720
                    SpyService.saveQuality(context, quality)
                },
                minDim = minDim,
                enabled = !isRecording && !isStarting && !isScreenRecording && !isScreenStarting
            )

            // SHOW TOUCHES (2026-11-28): while a screen
            // recording runs, the system draws a small circle
            // at every touch point, so the recording shows
            // where the user tapped. Needs "Modify system
            // settings" — the first time the switch is turned
            // on, that screen opens.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Show touches",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = (minDim * 0.036f).value.sp
                )
                Switch(
                    checked = showTouches,
                    onCheckedChange = { on ->
                        if (on && !Settings.System.canWrite(context)) {
                            try {
                                writeSettingsLauncher.launch(
                                    Intent(
                                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                        Uri.parse("package:" + context.packageName)
                                    )
                                )
                            } catch (_: Exception) {
                                note = "Allow Modify system settings to show touches."
                            }
                        } else {
                            showTouches = on
                            SpyScreenRecordService.saveShowTouches(context, on)
                            if (!on) {
                                try {
                                    Settings.System.putInt(
                                        context.contentResolver,
                                        "show_touches", 0
                                    )
                                } catch (_: Exception) {
                                }
                            }
                        }
                    },
                    enabled = !isRecording && !isStarting && !isScreenRecording && !isScreenStarting
                )
            }

            // RECORD CARD — status + Start/Stop only. Mode,
            // mic and quality are picked above it.
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(minDim * 0.055f))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.055f))
                    .padding(cardPad),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                // No "Ready" text any more - the card is just
                // the Start/Stop button. Recording / Starting
                // still show their status while they run.
                // Recording dot pulses while recording (light
                // infinite fade, 600ms) — the only looping
                // animation in the app, and only while recording.
                val pulse = rememberInfiniteTransition(label = "recording-dot")
                val dotAlpha by pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.3f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "dot-alpha"
                )
                val anyRecording = isRecording || isScreenRecording
                val anyStarting = isStarting || isScreenStarting
                if (anyRecording || anyStarting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isScreenRecording) "Screen recording - ${formatElapsed(screenElapsedSec)}"
                            else if (isRecording) "Recording - ${formatElapsed(elapsedSec)}"
                            else "Starting...",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (minDim * 0.038f).value.sp,
                            color = if (anyRecording) red else primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (anyRecording) {
                            Box(
                                modifier = Modifier.size(screenW * 0.03f)
                                    .clip(CircleShape)
                                    .background(red.copy(alpha = dotAlpha))
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(minDim * 0.022f))
                        .background(buttonBg)
                        .clickable(enabled = !anyStarting) {
                            if (recordMode == "screen") {
                                if (isScreenRecording) SpyScreenRecordService.stop(context)
                                else startScreenRecording()
                            } else {
                                if (isRecording) SpyService.stop(context) else startRecording()
                            }
                        }
                        .padding(vertical = padY * 1.2f),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            when {
                                anyRecording -> Icons.Default.Stop
                                recordMode == "screen" -> Icons.Default.ScreenShare
                                else -> Icons.Default.FiberManualRecord
                            },
                            contentDescription = null,
                            modifier = Modifier.size(screenW * 0.06f),
                            tint = if (anyRecording) red else buttonText
                        )
                        Spacer(modifier = Modifier.width(screenW * 0.025f))
                        Text(
                            when {
                                isScreenRecording -> "Stop Screen Recording"
                                isRecording -> "Stop Recording"
                                recordMode == "screen" -> "Start Screen Recording"
                                else -> "Start Recording"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (minDim * 0.038f).value.sp,
                            color = buttonText,
                            maxLines = 1
                        )
                    }
                }
                if (note != null) {
                    Text(note!!, fontSize = (minDim * 0.034f).value.sp, fontWeight = FontWeight.SemiBold, color = primary,
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }

            // RENAME CARD
            if (renameFile != null) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(minDim * 0.055f))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.055f))
                        .padding(cardPad),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Text("Rename video", fontWeight = FontWeight.Bold, fontSize = (minDim * 0.038f).value.sp, color = primary)
                    BasicTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = primary, fontSize = (minDim * 0.034f).value.sp),
                        decorationBox = { inner ->
                            if (renameText.isEmpty()) {
                                Text("Video name", fontSize = (minDim * 0.034f).value.sp, color = secondary)
                            }
                            inner()
                        },
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(minDim * 0.022f))
                            .background(thumbBg)
                            .padding(horizontal = screenW * 0.03f, vertical = padY)
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.weight(1f)
                                .clip(RoundedCornerShape(minDim * 0.022f))
                                .background(buttonBg)
                                .clickable {
                                    scope.launch(Dispatchers.IO) {
                                        val renamed = SpyStore.renameVideo(context, renameFile!!, renameText)
                                        withContext(Dispatchers.Main) {
                                            if (renamed != null) {
                                                thumbBitmaps.remove(SpyStore.displayName(renameFile!!))
                                                damagedNames.remove(SpyStore.displayName(renameFile!!))
                                                renameFile = null
                                                renameText = ""
                                                refreshAll()
                                                note = "Renamed."
                                            } else {
                                                note = "Could not rename. Use a different name."
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = padY),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Save", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp, color = buttonText)
                        }
                        Spacer(modifier = Modifier.width(screenW * 0.02f))
                        Box(
                            modifier = Modifier.weight(1f)
                                .clip(RoundedCornerShape(minDim * 0.022f))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.022f))
                                .clickable { renameFile = null; renameText = "" }
                                .padding(vertical = padY),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp, color = primary)
                        }
                    }
                }
            }

            // MOVE CARD - opened by long-pressing a video card.
            if (moveFile != null) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(minDim * 0.055f))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.055f))
                        .padding(cardPad),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Text("Move to folder", fontWeight = FontWeight.Bold, fontSize = (minDim * 0.038f).value.sp, color = primary)
                    Text(
                        SpyStore.displayName(moveFile!!),
                        fontSize = (minDim * 0.034f).value.sp, color = secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    folders.filter { it != currentFolder }.forEach { target ->
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(minDim * 0.022f))
                                .background(buttonBg)
                                .clickable {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = SpyStore.moveVideo(context, moveFile!!, target)
                                        withContext(Dispatchers.Main) {
                                            moveFile = null
                                            refreshAll()
                                            note = if (ok) "Moved to $target." else "Move failed."
                                        }
                                    }
                                }
                                .padding(vertical = padY),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(target, fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp,
                                color = buttonText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(minDim * 0.022f))
                            .background(cardBg)
                            .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.022f))
                            .clickable { moveFile = null }
                            .padding(vertical = padY),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp, color = primary)
                    }
                }
            }

            if (currentFolder == null) {
                // FOLDERS GRID VIEW
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Folders",
                        fontWeight = FontWeight.Bold,
                        fontSize = (minDim * 0.042f).value.sp,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${folders.size} folders",
                        fontSize = (minDim * 0.030f).value.sp,
                        color = secondary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(minDim * 0.022f))
                        .background(buttonBg)
                        .clickable { showCreate = !showCreate }
                        .padding(vertical = padY),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (showCreate) "Cancel" else "+ New folder",
                        fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp, color = buttonText)
                }
                if (showCreate) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(minDim * 0.022f))
                            .background(cardBg)
                            .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.022f))
                            .padding(cardPad),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            singleLine = true,
                            textStyle = TextStyle(color = primary, fontSize = (minDim * 0.034f).value.sp),
                            decorationBox = { inner ->
                                if (newFolderName.isEmpty()) {
                                    Text("Folder name", fontSize = (minDim * 0.034f).value.sp, color = secondary)
                                }
                                inner()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(screenW * 0.02f))
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(minDim * 0.022f))
                                .background(buttonBg)
                                .clickable {
                                    if (SpyStore.createFolder(context, newFolderName)) {
                                        newFolderName = ""
                                        showCreate = false
                                        refreshAll()
                                        note = "Folder created."
                                    } else {
                                        note = "Could not create folder. Use a different name."
                                    }
                                }
                                .padding(horizontal = screenW * 0.04f, vertical = padY),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Create", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.034f).value.sp, color = buttonText)
                        }
                    }
                }
                if (folders.isEmpty()) {
                    Text("No folders yet.", fontSize = (minDim * 0.034f).value.sp, color = secondary)
                }
                folders.chunked(2).forEach { rowFolders ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(screenW * 0.02f)
                    ) {
                        rowFolders.forEach { folder ->
                            val first = SpyStore.listVideosInFolder(context, folder).firstOrNull()
                            val cover = first?.let { thumbBitmaps[SpyStore.displayName(it)] }
                            Column(
                                modifier = Modifier.weight(1f)
                                    .clip(RoundedCornerShape(minDim * 0.055f))
                                    .background(cardBg)
                                    .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.055f))
                                    .clickable { openFolder(folder) }
                            ) {
                                if (cover != null) {
                                    Image(
                                        cover,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(thumbH)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxWidth()
                                            .height(thumbH)
                                            .background(thumbBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = secondary,
                                            modifier = Modifier.size(screenW * 0.12f)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .padding(screenW * 0.025f),
                                    verticalArrangement = Arrangement.spacedBy(screenH * 0.004f)
                                ) {
                                    Text(
                                        folder,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (minDim * 0.034f).value.sp,
                                        color = primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${SpyStore.folderCount(context, folder)} videos",
                                        fontSize = (minDim * 0.030f).value.sp,
                                        color = secondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (rowFolders.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                // INSIDE A FOLDER - VIDEOS GRID
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { currentFolder = null; moveFile = null; renameFile = null; deleteFile = null; refreshAll() },
                        modifier = Modifier.size(actionBtn)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back to folders", tint = primary)
                    }
                    Text(
                        currentFolder!!,
                        fontWeight = FontWeight.Bold,
                        fontSize = (minDim * 0.042f).value.sp,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${videos.size} videos",
                        fontSize = (minDim * 0.030f).value.sp,
                        color = secondary,
                        maxLines = 1
                    )
                }
                Text(
                    "Long-press a video to move it to another folder.",
                    fontSize = (minDim * 0.030f).value.sp,
                    color = secondary,
                    maxLines = 2
                )
                if (videos.isEmpty()) {
                    Text("No videos in this folder yet.", fontSize = (minDim * 0.034f).value.sp, color = secondary)
                }
                videos.chunked(2).forEach { rowVideos ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(screenW * 0.02f)
                    ) {
                        rowVideos.forEach { file ->
                            val name = SpyStore.displayName(file)
                            Column(
                                modifier = Modifier.weight(1f)
                                    .clip(RoundedCornerShape(minDim * 0.055f))
                                    .background(cardBg)
                                    .border(1.dp, cardBorder, RoundedCornerShape(minDim * 0.055f))
                                    .combinedClickable(
                                        onClick = { playFile(file) },
                                        onLongClick = { moveFile = file }
                                    )
                            ) {
                                val bmp = thumbBitmaps[name]
                                if (bmp != null) {
                                    Image(
                                        bmp,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(thumbH)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxWidth()
                                            .height(thumbH)
                                            .background(thumbBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Videocam,
                                            contentDescription = null,
                                            tint = secondary,
                                            modifier = Modifier.size(screenW * 0.12f)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .padding(screenW * 0.025f),
                                    verticalArrangement = Arrangement.spacedBy(screenH * 0.004f)
                                ) {
                                    Text(
                                        name,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (minDim * 0.030f).value.sp,
                                        color = primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        SpyStore.displayDate(file),
                                        fontSize = (minDim * 0.028f).value.sp,
                                        color = secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        SpyStore.sizeText(file),
                                        fontSize = (minDim * 0.028f).value.sp,
                                        color = secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (damagedNames.contains(name)) {
                                        Text(
                                            "Damaged - cannot play",
                                            fontSize = (minDim * 0.028f).value.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = red,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { playFile(file) },
                                            modifier = Modifier.size(actionBtn)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = primary)
                                        }
                                        IconButton(
                                            onClick = { downloadFile(file) },
                                            modifier = Modifier.size(actionBtn)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Download to gallery", tint = primary)
                                        }
                                        IconButton(
                                            onClick = {
                                                renameFile = file
                                                renameText = name
                                            },
                                            modifier = Modifier.size(actionBtn)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Rename", tint = primary)
                                        }
                                        IconButton(
                                            onClick = { deleteFile = file },
                                            modifier = Modifier.size(actionBtn)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = red)
                                        }
                                    }
                                }
                            }
                        }
                        if (rowVideos.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(padY))
        }

        // DELETE CONFIRM DIALOG
        if (deleteFile != null) {
            AlertDialog(
                onDismissRequest = { deleteFile = null },
                title = {
                    Text(
                        "Delete video?",
                        fontWeight = FontWeight.Bold,
                        fontSize = (minDim * 0.042f).value.sp,
                        color = primary
                    )
                },
                text = {
                    Text(
                        SpyStore.displayName(deleteFile!!) + " will be deleted.",
                        fontSize = (minDim * 0.034f).value.sp,
                        color = secondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val file = deleteFile!!
                        val name = SpyStore.displayName(file)
                        if (SpyStore.deleteVideo(context, file)) {
                            thumbBitmaps.remove(name)
                            damagedNames.remove(name)
                            note = "Deleted."
                            refreshAll()
                        } else {
                            note = "Delete failed."
                        }
                        deleteFile = null
                    }) {
                        Text("Delete", fontWeight = FontWeight.Bold, fontSize = (minDim * 0.036f).value.sp, color = red)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteFile = null }) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold, fontSize = (minDim * 0.036f).value.sp, color = primary)
                    }
                },
                containerColor = cardBg,
                titleContentColor = primary,
                textContentColor = secondary
            )
        }
    }
}

private fun formatElapsed(totalSec: Long): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}
