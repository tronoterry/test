package dev.glassshell.launcher.ui

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.ShellSettings
import dev.glassshell.launcher.system.QsState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/** Wall-clock time that ticks exactly on the minute (no per-second recomposition). */
@Composable
fun rememberMinuteClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 20)
        }
    }
    return now
}

@Composable
fun ClockHeader(
    settings: ShellSettings,
    qs: QsState,
    nextAlarm: Long?,
    onClock: () -> Unit,
    onBattery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = rememberMinuteClock()
    val time = remember(now, settings.clock24h) {
        SimpleDateFormat(if (settings.clock24h) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    }
    val date = remember(now) { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)) }
    val alarm = remember(nextAlarm, settings.clock24h) {
        nextAlarm?.let { SimpleDateFormat(if (settings.clock24h) "EEE HH:mm" else "EEE h:mm a", Locale.getDefault()).format(Date(it)) }
    }
    Column(modifier.padding(horizontal = 28.dp)) {
        Text(
            time,
            style = onWallpaper(MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp)),
            modifier = Modifier.clickable(onClick = onClock),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(date, style = onWallpaper(MaterialTheme.typography.titleMedium))
            if (qs.battery >= 0) {
                Spacer(Modifier.width(12.dp))
                Row(Modifier.clickable(onClick = onBattery), verticalAlignment = Alignment.CenterVertically) {
                    if (qs.charging) Icon(Icons.Outlined.BatteryChargingFull, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("${qs.battery}%", style = onWallpaper(MaterialTheme.typography.titleMedium))
                }
            }
        }
        if (alarm != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Outlined.Alarm, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(alarm, style = onWallpaper(MaterialTheme.typography.bodyMedium))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppPager(
    apps: List<AppEntry>,
    settings: ShellSettings,
    pagerState: PagerState,
    iconFor: (String) -> ImageBitmap?,
    iconVersion: Int,
    badges: Map<String, Int>,
    onLaunch: (AppEntry, Rect?) -> Unit,
    menuFor: (AppEntry) -> AppMenuActions,
    modifier: Modifier = Modifier,
    onPageCount: (Int) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val iconSize = (54 * settings.iconScale).dp
        val cellH = iconSize + (if (settings.showLabels) 34.dp else 16.dp)
        val rows = (maxHeight / cellH).toInt().coerceIn(1, 8)
        val perPage = (rows * settings.columns).coerceAtLeast(1)
        val pages = ceil(apps.size / perPage.toFloat()).toInt().coerceAtLeast(1)
        LaunchedEffect(pages) { onPageCount(pages) }
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            key = { it },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val slice = remember(apps, page, perPage) { apps.drop(page * perPage).take(perPage) }
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.Top) {
                slice.chunked(settings.columns).forEach { rowApps ->
                    Row(Modifier.fillMaxWidth().height(cellH)) {
                        rowApps.forEach { app ->
                            androidx.compose.runtime.key(app.key) {
                                AppIcon(
                                    app = app,
                                    icon = if (iconVersion >= 0) iconFor(app.key) else null,
                                    iconSize = iconSize,
                                    showLabel = settings.showLabels,
                                    badge = settings.notificationDots && (badges[app.packageName] ?: 0) > 0,
                                    onLaunch = onLaunch,
                                    menu = menuFor(app),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(settings.columns - rowApps.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by animateDpAsState(if (i == current) 18.dp else 6.dp, label = "dot")
            val c by animateColorAsState(if (i == current) Color.White else Color.White.copy(alpha = 0.45f), label = "dotc")
            Box(Modifier.height(6.dp).width(w).background(c, CircleShape))
        }
    }
}

@Composable
fun Dock(
    apps: List<AppEntry>,
    settings: ShellSettings,
    iconFor: (String) -> ImageBitmap?,
    iconVersion: Int,
    badges: Map<String, Int>,
    onLaunch: (AppEntry, Rect?) -> Unit,
    menuFor: (AppEntry) -> AppMenuActions,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .glass(RoundedCornerShape(30.dp), glass)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (apps.isEmpty()) {
            Text(
                "Long-press any app → Pin to dock",
                style = onWallpaper(MaterialTheme.typography.bodyMedium),
                modifier = Modifier.padding(vertical = 22.dp),
            )
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                apps.forEach { app ->
                    androidx.compose.runtime.key(app.key) {
                        AppIcon(
                            app = app,
                            icon = if (iconVersion >= 0) iconFor(app.key) else null,
                            iconSize = (54 * settings.iconScale).dp,
                            showLabel = false,
                            badge = settings.notificationDots && (badges[app.packageName] ?: 0) > 0,
                            onLaunch = onLaunch,
                            menu = menuFor(app),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SetupCard(missing: List<String>, onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .glass(RoundedCornerShape(22.dp), glass, emphasis = 1.4f)
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Finish setting up Glass Shell", style = onWallpaper(MaterialTheme.typography.titleSmall))
            Text("Needs: ${missing.joinToString()}", style = onWallpaper(MaterialTheme.typography.bodySmall), maxLines = 2)
        }
        TextButton(onClick = onOpen) { Text("Set up", color = Color.White) }
        Icon(
            Icons.Outlined.Close, "Dismiss", tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(36.dp).clickable(onClick = onDismiss).padding(8.dp),
        )
    }
}
