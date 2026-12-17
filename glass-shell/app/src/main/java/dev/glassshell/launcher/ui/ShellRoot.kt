package dev.glassshell.launcher.ui

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glassshell.launcher.ShellViewModel
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.NotificationHub
import dev.glassshell.launcher.service.ShellAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ShellRoot(
    vm: ShellViewModel,
    blurSupported: Boolean,
    onBlur: (Int) -> Unit,
    requestHomeRole: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val settings by vm.prefs.state.collectAsStateWithLifecycle()
    val allApps by vm.repo.apps.collectAsStateWithLifecycle()
    val visible by vm.visibleApps.collectAsStateWithLifecycle()
    val iconVersion by vm.repo.iconVersion.collectAsStateWithLifecycle()
    val qs by vm.controls.qs.collectAsStateWithLifecycle()
    val perms by vm.perms.collectAsStateWithLifecycle()
    val accent by vm.accent.collectAsStateWithLifecycle()
    val notifs by NotificationHub.items.collectAsStateWithLifecycle()
    val connected by NotificationHub.connected.collectAsStateWithLifecycle()
    val badges by vm.notificationCounts.collectAsStateWithLifecycle()
    val a11y by ShellAccessibilityService.enabled.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var settingsOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val searchFocus = remember { FocusRequester() }

    val drawer = remember {
        PanelState(scope, openSign = -1) { open ->
            if (!open) { query = ""; keyboard?.hide(); focusManager.clearFocus(); scope.launch { gridState.scrollToItem(0) } }
        }
    }
    val shade = remember { PanelState(scope, openSign = +1) }

    var pageCount by remember { mutableIntStateOf(1) }
    val pager = rememberPagerState { pageCount }

    // ---- Derived lists ----
    val byKey = remember(allApps) { allApps.associateBy { it.key } }
    val dockApps = remember(settings.dock, byKey) { settings.dock.mapNotNull { byKey[it] } }
    val homeApps = remember(visible, settings.dock) { val d = settings.dock.toSet(); visible.filter { it.key !in d } }
    val recentApps = remember(settings.recent, byKey, settings.hidden) {
        settings.recent.filter { it !in settings.hidden }.mapNotNull { byKey[it] }
    }
    val hiddenApps = remember(settings.hidden, byKey) { settings.hidden.mapNotNull { byKey[it] }.sortedBy { it.label } }

    val iconFor: (String) -> androidx.compose.ui.graphics.ImageBitmap? = remember { { vm.repo.icon(it) } }
    val launch: (AppEntry, Rect?) -> Unit = remember {
        { app, bounds ->
            vm.controls.launch(app, view, bounds)
            vm.prefs.recordLaunch(app.key)
        }
    }
    val currentDock by rememberUpdatedState(settings.dock)
    val menuCache = remember(settings.dock) { HashMap<String, AppMenuActions>() }
    val menuFor: (AppEntry) -> AppMenuActions = { app ->
        menuCache.getOrPut(app.key) {
            AppMenuActions(
                isPinned = app.key in currentDock,
                onTogglePin = { vm.togglePin(app.key) },
                onHide = { vm.hide(app.key) },
                onInfo = { vm.controls.appInfo(app) },
                onUninstall = { vm.controls.uninstall(app) },
            )
        }
    }

    // ---- Lifecycle: refresh on resume, reset when leaving home ----
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSystemState() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        drawer.snapClosed(); shade.snapClosed(); settingsOpen = false; query = ""
    }
    val shadeVisible by remember { derivedStateOf { shade.progress > 0.001f } }
    val drawerVisible by remember { derivedStateOf { drawer.progress > 0.001f } }

    // Poll cheap system state only while the shade is visible.
    LaunchedEffect(shadeVisible) {
        while (shadeVisible) { vm.controls.refresh(); delay(1500) }
    }
    // Wallpaper blur follows panel progress (quantised to avoid per-frame window relayouts).
    LaunchedEffect(Unit) {
        snapshotFlow { max(max(drawer.progress, shade.progress), if (settingsOpen) 1f else 0f) }
            .map { (it * 15).roundToInt() * 4 } // 0..60 px in 4 px steps
            .distinctUntilChanged()
            .collect(onBlur)
    }
    LaunchedEffect(Unit) {
        vm.homeEvents.collect {
            when {
                settingsOpen -> settingsOpen = false
                shade.isOpenOrOpening -> shade.close()
                drawer.isOpenOrOpening -> drawer.close()
                else -> pager.animateScrollToPage(0)
            }
        }
    }

    BackHandler(enabled = settingsOpen || drawerVisible || shadeVisible) {
        when {
            settingsOpen -> settingsOpen = false
            shadeVisible -> shade.close()
            else -> drawer.close()
        }
    }

    val scrimMax = if (blurSupported) 0.32f else 0.62f
    val missing = buildList {
        if (!perms.isDefaultHome) add("default home")
        if (!perms.notifications) add("notifications")
        if (!a11y) add("gestures")
    }

    CompositionLocalProvider(LocalGlass provides GlassStyle(settings.glass, accent)) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { drawer.heightPx = it.height.toFloat(); shade.heightPx = it.height.toFloat() }
                .drawBehind {
                    val p = max(drawer.progress, shade.progress)
                    if (p > 0f) drawRect(Color.Black.copy(alpha = p * scrimMax))
                }
        ) {
            // ---------------- Home ----------------
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = max(drawer.progress, shade.progress)
                        alpha = 1f - p
                        scaleX = 1f - 0.06f * p; scaleY = scaleX
                    }
                    .pointerInput(Unit) {
                        val tracker = VelocityTracker()
                        var target: PanelState? = null
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking(); target = null },
                            onVerticalDrag = { change, dy ->
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (target == null) target = if (dy > 0) shade else drawer
                                target?.dragBy(dy)
                                change.consume()
                            },
                            onDragEnd = { target?.settle(tracker.calculateVelocity().y); target = null },
                            onDragCancel = { target?.settle(0f); target = null },
                        )
                    }
                    .pointerInput(settings.doubleTapLock, a11y) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (settings.doubleTapLock) {
                                    if (!ShellAccessibilityService.lock()) vm.controls.toast("Enable Glass Shell gestures in Accessibility to lock")
                                }
                            },
                            onLongPress = { vm.controls.haptic(view); settingsOpen = true },
                        )
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Spacer(Modifier.height(36.dp))
                ClockHeader(settings, qs, vm.controls.nextAlarm(), vm.controls::alarmApp, vm.controls::batterySettings)
                Spacer(Modifier.height(16.dp))
                if (!settings.onboarded && missing.isNotEmpty()) {
                    SetupCard(missing, onOpen = { settingsOpen = true }, onDismiss = { vm.prefs.update { it.copy(onboarded = true) } })
                    Spacer(Modifier.height(8.dp))
                }
                AppPager(
                    apps = homeApps, settings = settings, pagerState = pager, iconFor = iconFor, iconVersion = iconVersion,
                    badges = badges, onLaunch = launch, menuFor = menuFor,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                    onPageCount = { pageCount = it },
                )
                PageDots(pageCount, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
                Dock(dockApps, settings, iconFor, iconVersion, badges, launch, menuFor, Modifier.padding(bottom = 10.dp))
            }

            // ---------------- App drawer ----------------
            if (drawerVisible) {
                AppDrawer(
                    apps = visible, recent = recentApps, settings = settings, query = query, onQuery = { query = it },
                    gridState = gridState, panel = drawer, focus = searchFocus, iconFor = iconFor, iconVersion = iconVersion,
                    badges = badges, onLaunch = launch, onWebSearch = { vm.controls.webSearch(it) }, menuFor = menuFor,
                    modifier = Modifier.graphicsLayer {
                        val p = drawer.progress
                        translationY = (1f - p) * size.height * 0.5f
                        alpha = p
                    },
                )
            }

            // ---------------- Notification shade ----------------
            if (shadeVisible) {
                val c = vm.controls
                val actions = remember {
                    ShadeActions(
                        wifi = c::wifiPanel, internet = c::internetPanel, bluetooth = c::bluetoothSettings,
                        torch = c::toggleTorch, rotation = { c.toggleRotation() }, dnd = c::toggleDnd,
                        lock = { shade.snapClosed(); if (!ShellAccessibilityService.lock()) c.openAccessibility() },
                        screenshot = {
                            shade.snapClosed()
                            scope.launch { delay(350); if (!ShellAccessibilityService.screenshot()) c.openAccessibility() }
                        },
                        recents = { if (!ShellAccessibilityService.recents()) c.openAccessibility() },
                        systemShade = { if (!ShellAccessibilityService.systemQuickSettings()) c.openAccessibility() },
                        shellSettings = { shade.close(); settingsOpen = true },
                        systemSettings = c::systemSettings,
                        brightness = c::setBrightness, autoBrightness = c::toggleAutoBrightness,
                        openNotif = { n -> c.sendPending(n.contentIntent) },
                        action = { act -> c.sendPending(act.intent) },
                        reply = { act, text -> c.reply(act, text) },
                        dismiss = NotificationHub::dismiss, dismissAll = NotificationHub::dismissAll,
                        grantNotifications = c::openNotificationAccess,
                    )
                }
                NotificationShade(
                    qs = qs, canWriteSettings = perms.writeSettings, connected = connected, notifs = notifs, panel = shade,
                    iconFor = { vm.repo.iconForPackage(it) }, labelFor = { vm.repo.labelForPackage(it) ?: it }, a = actions,
                    modifier = Modifier.graphicsLayer {
                        val p = shade.progress
                        translationY = -(1f - p) * size.height * 0.3f
                        alpha = p
                    },
                )
            }

            // ---------------- Settings ----------------
            AnimatedVisibility(
                visible = settingsOpen,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 },
            ) {
                val c = vm.controls
                SettingsScreen(
                    s = settings, perms = perms.copy(accessibility = a11y), hiddenApps = hiddenApps, iconFor = iconFor,
                    a = SettingsActions(
                        back = { settingsOpen = false },
                        update = vm.prefs::update,
                        setDefaultHome = requestHomeRole,
                        notifications = c::openNotificationAccess,
                        accessibility = c::openAccessibility,
                        writeSettings = c::openWriteSettings,
                        dnd = c::openDndAccess,
                        restricted = c::openOwnAppInfo,
                        unhide = vm::unhide,
                        systemSettings = c::systemSettings,
                    ),
                )
            }
        }
    }
}
