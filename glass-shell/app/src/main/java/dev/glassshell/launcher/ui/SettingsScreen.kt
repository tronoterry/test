package dev.glassshell.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.ShellSettings
import dev.glassshell.launcher.system.PermissionState
import kotlin.math.roundToInt

class SettingsActions(
    val back: () -> Unit,
    val update: ((ShellSettings) -> ShellSettings) -> Unit,
    val setDefaultHome: () -> Unit,
    val notifications: () -> Unit,
    val accessibility: () -> Unit,
    val writeSettings: () -> Unit,
    val dnd: () -> Unit,
    val restricted: () -> Unit,
    val unhide: (String) -> Unit,
    val systemSettings: () -> Unit,
)

@Composable
fun SettingsScreen(
    s: ShellSettings,
    perms: PermissionState,
    hiddenApps: List<AppEntry>,
    iconFor: (String) -> ImageBitmap?,
    a: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    Column(modifier.fillMaxSize().background(Color(0xE6101216)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable(onClick = a.back), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White)
            }
            Text("Glass Shell", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(glass) {
                    Header("Setup")
                    PermRow("Default home app", "Makes Home open Glass Shell", perms.isDefaultHome, a.setDefaultHome)
                    PermRow("Notification access", "Live notification shade, quick reply, icon dots", perms.notifications, a.notifications)
                    PermRow("Accessibility (gestures)", "Double-tap to lock, Recents, Screenshot", perms.accessibility, a.accessibility)
                    PermRow("Modify system settings", "Brightness slider and auto-rotate tile", perms.writeSettings, a.writeSettings)
                    PermRow("Do Not Disturb access", "DND tile", perms.dndAccess, a.dnd)
                    Text(
                        "One UI blocks notification access and accessibility for sideloaded apps until you open " +
                            "App info → ⋮ → Allow restricted settings.",
                        color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                    TextButton(onClick = a.restricted) { Text("Open App info", color = Color.White) }
                }
            }
            item {
                Card(glass) {
                    Header("Home screen")
                    SliderRow("Grid columns", s.columns.toFloat(), 3f..6f, 2, "${s.columns}") { v ->
                        a.update { it.copy(columns = v.roundToInt()) }
                    }
                    SliderRow("Icon size", s.iconScale, 0.8f..1.3f, 0, "${(s.iconScale * 100).roundToInt()}%") { v ->
                        a.update { it.copy(iconScale = v) }
                    }
                    SwitchRow("Show app labels", s.showLabels) { v -> a.update { it.copy(showLabels = v) } }
                    SwitchRow("Notification dots", s.notificationDots) { v -> a.update { it.copy(notificationDots = v) } }
                    SwitchRow("Double-tap to lock", s.doubleTapLock) { v -> a.update { it.copy(doubleTapLock = v) } }
                    SwitchRow("24-hour clock", s.clock24h) { v -> a.update { it.copy(clock24h = v) } }
                }
            }
            item {
                Card(glass) {
                    Header("Glass")
                    SliderRow("Glass intensity", s.glass, 0f..1f, 0, "${(s.glass * 100).roundToInt()}%") { v ->
                        a.update { it.copy(glass = v) }
                    }
                    Text("Wallpaper blur behind the shade and drawer is turned off by One UI in Power saving mode.",
                        color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                }
            }
            item {
                Card(glass) {
                    Header("Hidden apps")
                    if (hiddenApps.isEmpty()) Text("None. Long-press an app → Hide.", color = Color.White.copy(alpha = 0.7f))
                }
            }
            items(hiddenApps, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp), glass).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    iconFor(app.key)?.let { Image(it, null, Modifier.size(34.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { a.unhide(app.key) }) { Text("Unhide", color = Color.White) }
                }
            }
            item {
                Card(glass) {
                    Header("About")
                    Text("Glass Shell 1.0: a touch-first, glass-style home screen built for the Galaxy A56.",
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    TextButton(onClick = a.systemSettings) { Text("Open system settings", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun Card(glass: GlassStyle, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), glass, 1.2f).padding(16.dp)) { content() }
}

@Composable
private fun Header(t: String) {
    Text(t, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun PermRow(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null,
            tint = if (ok) Color(0xFF7CE0A3) else Color(0xFFFFB86B),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White)
            Text(sub, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
        if (!ok) Text("Grant", color = Color.White, fontWeight = FontWeight.Medium,
            modifier = Modifier.background(Color.White.copy(alpha = 0.15f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun SwitchRow(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF15171C), checkedTrackColor = Color.White,
            uncheckedThumbColor = Color.White.copy(alpha = 0.8f), uncheckedTrackColor = Color.White.copy(alpha = 0.15f),
            uncheckedBorderColor = Color.Transparent,
        ))
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, display: String, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row {
            Text(title, color = Color.White, modifier = Modifier.weight(1f))
            Text(display, color = Color.White.copy(alpha = 0.7f))
        }
        Slider(value, onChange, valueRange = range, steps = steps, colors = SliderDefaults.colors(
            thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
        ))
        Spacer(Modifier.height(2.dp))
    }
}
