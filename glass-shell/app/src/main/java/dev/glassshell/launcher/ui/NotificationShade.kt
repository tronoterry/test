package dev.glassshell.launcher.ui

import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glassshell.launcher.data.NotifAction
import dev.glassshell.launcher.data.NotifItem
import dev.glassshell.launcher.system.QsState

class ShadeActions(
    val wifi: () -> Unit,
    val internet: () -> Unit,
    val bluetooth: () -> Unit,
    val torch: () -> Unit,
    val rotation: () -> Unit,
    val dnd: () -> Unit,
    val lock: () -> Unit,
    val screenshot: () -> Unit,
    val recents: () -> Unit,
    val systemShade: () -> Unit,
    val shellSettings: () -> Unit,
    val systemSettings: () -> Unit,
    val brightness: (Float) -> Unit,
    val autoBrightness: () -> Unit,
    val openNotif: (NotifItem) -> Unit,
    val action: (NotifAction) -> Unit,
    val reply: (NotifAction, String) -> Unit,
    val dismiss: (String) -> Unit,
    val dismissAll: () -> Unit,
    val grantNotifications: () -> Unit,
)

@Composable
fun NotificationShade(
    qs: QsState,
    canWriteSettings: Boolean,
    connected: Boolean,
    notifs: List<NotifItem>,
    panel: PanelState,
    iconFor: (String) -> ImageBitmap?,
    labelFor: (String) -> String,
    a: ShadeActions,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    val groups = remember(notifs) { notifs.groupBy { it.packageName }.toList() }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier.fillMaxSize().statusBarsPadding().imePadding().nestedScroll(panel.nestedScroll),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "qs") {
            Column(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), glass, emphasis = 1.3f).padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val now = rememberMinuteClock()
                    val ctx = LocalContext.current
                    Text(
                        DateUtils.formatDateTime(ctx, now, DateUtils.FORMAT_SHOW_TIME),
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        DateUtils.formatDateTime(ctx, now, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                        color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    if (qs.battery >= 0) Text("${qs.battery}%${if (qs.charging) " ⚡" else ""}", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                    IconBtn(Icons.Outlined.Tune, "Launcher settings", a.shellSettings)
                    IconBtn(Icons.Outlined.Settings, "System settings", a.systemSettings)
                }
                Spacer(Modifier.height(12.dp))
                val tiles = listOf(
                    Tile("Wi-Fi", Icons.Outlined.Wifi, qs.wifi, a.wifi, a.wifi),
                    Tile("Mobile data", Icons.Outlined.SignalCellularAlt, qs.mobileData, a.internet, a.internet),
                    Tile("Bluetooth", Icons.Outlined.Bluetooth, qs.bluetooth, a.bluetooth, a.bluetooth),
                    Tile("Torch", Icons.Outlined.FlashlightOn, qs.torch, a.torch, a.torch),
                    Tile("Rotate", Icons.Outlined.ScreenRotation, qs.autoRotate, a.rotation, a.rotation),
                    Tile("Do not disturb", Icons.Outlined.DoNotDisturbOn, qs.dnd, a.dnd, a.dnd),
                    Tile("Screenshot", Icons.Outlined.Screenshot, false, a.screenshot, a.screenshot),
                    Tile("Lock", Icons.Outlined.Lock, false, a.lock, a.systemShade),
                )
                tiles.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { QsTile(it, Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.BrightnessLow, null, tint = Color.White.copy(alpha = 0.8f))
                    Slider(
                        value = qs.brightness,
                        onValueChange = { if (canWriteSettings) a.brightness(it) else a.autoBrightness() },
                        enabled = true,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White, activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Box(
                        Modifier.size(40.dp)
                            .background(if (qs.autoBrightness) Color.White else Color.White.copy(alpha = 0.12f), CircleShape)
                            .clickable(onClick = a.autoBrightness),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.BrightnessAuto, "Auto brightness",
                            tint = if (qs.autoBrightness) Color(0xFF15171C) else Color.White)
                    }
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = a.recents) {
                        Icon(Icons.Outlined.ViewCarousel, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Recents", color = Color.White)
                    }
                    TextButton(onClick = a.systemShade) { Text("More tiles", color = Color.White) }
                }
            }
        }

        if (!connected) {
            item(key = "grant") {
                Column(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), glass).clickable(onClick = a.grantNotifications).padding(18.dp)
                ) {
                    Text("Show notifications here", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Allow notification access for Glass Shell. Sideloaded? First allow restricted settings in App info ⋮.",
                        color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                }
            }
        } else if (notifs.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.NotificationsOff, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("No notifications", color = Color.White.copy(alpha = 0.7f))
                }
            }
        } else {
            item(key = "hdr") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                    Text("Notifications", style = onWallpaper(MaterialTheme.typography.titleSmall), modifier = Modifier.weight(1f))
                    TextButton(onClick = a.dismissAll) { Text("Clear all", color = Color.White) }
                }
            }
            groups.forEach { (pkg, items) ->
                val isOpen = expanded[pkg] == true
                val shown = if (isOpen) items else items.take(2)
                item(key = "g_$pkg") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp)
                            .clickable(enabled = items.size > 2) { expanded[pkg] = !isOpen },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        iconFor(pkg)?.let { Image(it, null, Modifier.size(18.dp)) }
                        Spacer(Modifier.width(8.dp))
                        Text(labelFor(pkg), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (items.size > 2) Text(
                            if (isOpen) "  · show less" else "  · +${items.size - 2} more",
                            color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                        )
                    }
                }
                items(shown, key = { it.key }) { n -> NotifCard(n, a, Modifier.animateItem()) }
            }
        }
        item(key = "pad") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        item(key = "handle") {
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 4.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
            }
        }
    }
}

private data class Tile(val label: String, val icon: ImageVector, val on: Boolean, val onClick: () -> Unit, val onLong: () -> Unit)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QsTile(t: Tile, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(58.dp)
                .background(if (t.on) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                .combinedClickable(onClick = t.onClick, onLongClick = t.onLong),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, t.label, tint = if (t.on) Color(0xFF15171C) else Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text(t.label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun IconBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Color.White)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifCard(n: NotifItem, a: ShadeActions, modifier: Modifier) {
    val glass = LocalGlass.current
    var replyFor by remember(n.key) { mutableStateOf<NotifAction?>(null) }
    var replyText by remember(n.key) { mutableStateOf("") }

    val body: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .glass(RoundedCornerShape(22.dp), glass)
                .clickable { a.openNotif(n) }
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .animateContentSize()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    DateUtils.getRelativeTimeSpanString(n.postTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
            if (n.text.isNotBlank()) {
                Text(n.text, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            if (n.actions.isNotEmpty() && replyFor == null) {
                Row(Modifier.padding(top = 4.dp)) {
                    n.actions.forEach { act ->
                        TextButton(
                            onClick = { if (act.remoteInputs.isNotEmpty()) replyFor = act else a.action(act) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) { Text(act.title, color = Color.White, maxLines = 1) }
                    }
                }
            }
            replyFor?.let { act ->
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        .padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = replyText, onValueChange = { replyText = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (replyText.isNotBlank()) { a.reply(act, replyText); replyText = ""; replyFor = null }
                        }),
                        modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    )
                    Box(
                        Modifier.size(44.dp).clickable {
                            if (replyText.isNotBlank()) { a.reply(act, replyText); replyText = ""; replyFor = null }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = Color.White) }
                }
            }
        }
    }

    if (!n.clearable) {
        Box(modifier) { body() }
        return
    }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v != SwipeToDismissBoxValue.Settled) { a.dismiss(n.key); true } else false
    })
    SwipeToDismissBox(state = state, backgroundContent = {}, modifier = modifier) { body() }
}
