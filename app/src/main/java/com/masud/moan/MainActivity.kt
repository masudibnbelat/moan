// Location: app/src/main/java/com/masud/moan/MainActivity.kt
// FIXES (2026-11-27) — drawer, theme, top bar, page layout:
//   1. DRAWER: the old per-screen swipe detectors are gone.
//      One drawerSwipe() (ui/PageLayout.kt) is applied ONCE
//      here, around the whole Scaffold — top bar included —
//      so a swipe opens the drawer from ANY page: swipe RIGHT
//      from the left edge (standard Android drawer gesture).
//      ModalNavigationDrawer gestures stay enabled too. The
//      menu button (left) also opens it.
//      SWIPE FIX (2026-11-27): the detector now reads the
//      gesture in the INITIAL pointer pass, before clickable
//      cards and lists can eat it — the old Main-pass version
//      never fired, so the swipe did not open the drawer.
//      DRAWER WIDTH (2026-11-28): the sheet is TWO THIRDS
//      of the screen width (Modifier.width(drawerW),
//      drawerW = screenW * 2 / 3 — was half before, the user
//      asked for 2/3), and every size inside it is a % of
//      the drawer width, so it stays right at any ratio.
//      THEME ROW REMOVED (2026-11-28): the drawer footer
//      used to have its own theme switch — the top bar's
//      sun/moon button is the only theme control now.
//      UPDATE FOOTER (2026-11-29 fix46): the footer is now
//      the Update entry — pinned at the bottom of the
//      drawer, always visible, with a live status dot
//      (yellow = checking, green = up to date, red =
//      update available). The app checks once when it
//      opens; the result is shared with the Update page.
//   2. THEME: one source of truth — ThemePrefs. The sun /
//      moon button (top-right, every page) saves an explicit
//      choice, and the SAME darkTheme boolean is passed to
//      MoanTheme AND to every screen, so dark and light mode
//      now actually change every page. Before this, each
//      screen read the theme from a different place and the
//      drawer items used inverted black/white colours.
//   3. TOP BAR: title CENTRED, menu button on the LEFT,
//      sun/moon theme button on the RIGHT (opposite the
//      menu). One top bar for all pages — screens no longer
//      build their own headers.
//   4. TOP MARGIN: screens no longer add statusBarsPadding()
//      on top of the Scaffold's padding — that double padding
//      was why pages sat too far down. Page content now
//      starts just under the top bar, with a small % gap.
package com.masud.moan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.masud.moan.balls.BallsScreen
import com.masud.moan.clipboard.ClipboardScreen
import com.masud.moan.hardcore.HardcoreScreen
import com.masud.moan.home.HomeScreen
import com.masud.moan.navigation.ToolRoute
import com.masud.moan.network.NetworkScreen
import com.masud.moan.spy.SpyScreen
import com.masud.moan.thirdeye.ThirdEyeScreen
import com.masud.moan.update.AppUpdater
import com.masud.moan.update.UpdateScreen
import com.masud.moan.ui.drawerSwipe
import com.masud.moan.ui.theme.MoanTheme
import com.masud.moan.ui.theme.AccentGreen
import com.masud.moan.ui.theme.AccentRed
import com.masud.moan.ui.theme.AccentYellow
import com.masud.moan.ui.theme.ThemePrefs
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // MoanScreen re-reads the real volumes every time the app
    // comes back to the front (e.g. after Do Not Disturb settings).
    private var resumeTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        })
        enableEdgeToEdge()
        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkTheme by remember {
                mutableStateOf(ThemePrefs.isDark(applicationContext, systemDark))
            }
            val toggleTheme: () -> Unit = {
                val next = !darkTheme
                darkTheme = next
                ThemePrefs.setDark(applicationContext, next)
            }
            MoanTheme(darkTheme = darkTheme) {
                ToolsHub(
                    resumeTick = resumeTick,
                    darkTheme = darkTheme,
                    onToggleTheme = toggleTheme
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolsHub(
    resumeTick: Int,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf(ToolRoute.HOME) }
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    // UPDATE STATE (2026-11-29 fix46): checked ONCE when
    // the app opens, shared by the drawer footer and the
    // Update page — one source of truth, one API call.
    val context = LocalContext.current
    var updateStatus by remember {
        mutableStateOf(
            AppUpdater.UpdateStatus(AppUpdater.UpdateState.CHECKING, null, null, null)
        )
    }
    val recheckUpdate: () -> Unit = {
        scope.launch {
            updateStatus = AppUpdater.UpdateStatus(
                AppUpdater.UpdateState.CHECKING, null, null, null
            )
            updateStatus = AppUpdater.checkStatus(AppUpdater.currentVersion(context))
        }
    }
    LaunchedEffect(Unit) { recheckUpdate() }
    val colorScheme = MaterialTheme.colorScheme
    // Drawer sizes are % of the screen width (the app rule:
    // no fixed dp except 1dp hairlines). The drawer sheet is
    // TWO THIRDS of the screen width (2026-11-28); sizes
    // inside it are % of the drawer width, so they stay right
    // at any screen ratio.
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val drawerW = screenW * (2f / 3f)

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                // TWO THIRDS of the screen width, exact Dp
                // (not a fraction of the sheet's container,
                // so it is 2/3 whatever the drawer container is).
                modifier = Modifier.width(drawerW),
                drawerContainerColor = colorScheme.surface,
                drawerContentColor = colorScheme.onBackground
            ) {
                // SCROLLABLE (2026-11-29 fix45): 9 items now
                // (Update last) and the list is taller than
                // the screen — the Update row was cut off at
                // the bottom and unreachable. The whole drawer
                // content scrolls, header included.
                // The list scrolls; the Update footer below
                // stays pinned at the bottom (fix46).
                Column(
                    modifier = Modifier.fillMaxSize()
                        .padding(horizontal = drawerW * 0.09f, vertical = drawerW * 0.07f)
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                    // MINIMAL (2026-11-27): title only — the
                    // waveform logo + "Moan", no subtitle.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = drawerW * 0.07f, bottom = drawerW * 0.09f)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.moan_logo),
                            contentDescription = null,
                            modifier = Modifier.width(drawerW * 0.3f),
                            colorFilter = ColorFilter.tint(colorScheme.onBackground)
                        )
                        Spacer(modifier = Modifier.width(drawerW * 0.05f))
                        Text(
                            "Moan",
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleLarge.fontSize,
                            color = colorScheme.onBackground
                        )
                    }
                    ToolRoute.entries.filter { it != ToolRoute.UPDATE }.forEach { item ->
                        val selected = item == route
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(drawerW * 0.07f))
                                .background(
                                    // INVERTED SELECTED ROW (2026-11-28
                                    // redesign): white row, black text —
                                    // the old grey-on-grey row was
                                    // invisible as selected.
                                    if (selected) colorScheme.onBackground
                                    else colorScheme.surface
                                )
                                .clickable {
                                    route = item
                                    scope.launch { drawerState.close() }
                                }
                                // ROOMIER (2026-11-28 fix33): the
                                // padding did not match the text.
                                .padding(horizontal = drawerW * 0.07f, vertical = drawerW * 0.09f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // PLAIN ICON (2026-11-28 fix33): no circle
                            // behind it, ONE size for every item —
                            // the circles made icons look uneven.
                            Icon(
                                item.icon,
                                contentDescription = null,
                                modifier = Modifier.size(drawerW * 0.11f),
                                tint = if (selected) colorScheme.background
                                else colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.width(drawerW * 0.08f))
                            // MINIMAL (2026-11-27): title only —
                            // the subtitle is gone from every item.
                            Text(
                                item.title,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = (drawerW * 0.075f).value.sp,
                                color = if (selected) colorScheme.background else colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(drawerW * 0.025f))
                    }
                    // No theme row here any more (2026-11-28):
                    // the top bar's sun/moon button is the only
                    // theme control.
                    }
                    // UPDATE FOOTER (2026-11-29 fix46): pinned
                    // at the bottom of the drawer — always
                    // visible, never scrolled away. It is no
                    // longer a scrolling list item (it was cut
                    // off at the bottom of the screen). The dot
                    // + status text show the live update state:
                    // yellow = checking, green = up to date,
                    // red = update available, grey = check
                    // failed. Tapping it opens the Update page.
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colorScheme.surfaceVariant,
                        modifier = Modifier.padding(vertical = drawerW * 0.04f)
                    )
                    val updateSelected = route == ToolRoute.UPDATE
                    val updateDotColor = when (updateStatus.state) {
                        AppUpdater.UpdateState.CHECKING -> AccentYellow
                        AppUpdater.UpdateState.UP_TO_DATE -> AccentGreen
                        AppUpdater.UpdateState.AVAILABLE -> AccentRed
                        AppUpdater.UpdateState.FAILED -> colorScheme.onSurfaceVariant
                    }
                    val updateStatusText = when (updateStatus.state) {
                        AppUpdater.UpdateState.CHECKING -> "Checking..."
                        AppUpdater.UpdateState.UP_TO_DATE -> "Up to date"
                        AppUpdater.UpdateState.AVAILABLE ->
                            "${updateStatus.latestTag} available"
                        AppUpdater.UpdateState.FAILED -> "Check failed"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(drawerW * 0.07f))
                            .background(
                                if (updateSelected) colorScheme.onBackground
                                else colorScheme.surface
                            )
                            .clickable {
                                route = ToolRoute.UPDATE
                                scope.launch { drawerState.close() }
                            }
                            .padding(horizontal = drawerW * 0.07f, vertical = drawerW * 0.09f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(drawerW * 0.11f),
                            tint = if (updateSelected) colorScheme.background
                            else colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.width(drawerW * 0.08f))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ToolRoute.UPDATE.title,
                                fontWeight = if (updateSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = (drawerW * 0.075f).value.sp,
                                color = if (updateSelected) colorScheme.background else colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                updateStatusText,
                                fontSize = (drawerW * 0.055f).value.sp,
                                color = updateDotColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(drawerW * 0.05f))
                        Box(
                            modifier = Modifier.size(drawerW * 0.05f)
                                .clip(CircleShape)
                                .background(updateDotColor)
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            // ONE drawer swipe for the whole app, around the
            // Scaffold — top bar included, every page covered.
            modifier = Modifier.drawerSwipe(openDrawer),
            topBar = {
                TopAppBar(
                    // Title CENTRED; menu on the LEFT, theme
                    // button on the RIGHT (opposite the menu).
                    // Title crossfades when the page changes.
                    title = {
                        AnimatedContent(
                            targetState = route.title,
                            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                            label = "page-title"
                        ) { title ->
                            Text(
                                title,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = openDrawer) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleTheme) {
                            // Sun / moon crossfades on toggle.
                            Crossfade(targetState = darkTheme, label = "theme-icon") { dark ->
                                Icon(
                                    if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colorScheme.background
                    )
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                // Page change: short fade + slight slide from the
                // right. Light on purpose (200ms) — the app must
                // stay fast on a small phone.
                AnimatedContent(
                    targetState = route,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInHorizontally(tween(200)) { it / 12 }) togetherWith
                            fadeOut(tween(150))
                    },
                    label = "page-change"
                ) { targetRoute ->
                    when (targetRoute) {
                    ToolRoute.HOME -> HomeScreen(
                        darkTheme = darkTheme,
                        onNavigate = { route = it }
                    )
                    ToolRoute.MOAN -> MoanScreen(
                        resumeTick = resumeTick,
                        darkTheme = darkTheme
                    )
                    ToolRoute.HARDCORE -> HardcoreScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.BALLS -> BallsScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.NETWORK -> NetworkScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.CLIPBOARD -> ClipboardScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.SPY -> SpyScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.THIRD_EYE -> ThirdEyeScreen(
                        darkTheme = darkTheme
                    )
                    ToolRoute.UPDATE -> UpdateScreen(
                        darkTheme = darkTheme,
                        updateStatus = updateStatus,
                        onCheck = recheckUpdate
                    )
                    }
                }
            }
        }
    }
}
