package dev.glassshell.launcher.ui

import android.graphics.Rect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glassshell.launcher.data.AppEntry

data class AppMenuActions(
    val isPinned: Boolean,
    val onTogglePin: () -> Unit,
    val onHide: () -> Unit,
    val onInfo: () -> Unit,
    val onUninstall: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppEntry,
    icon: ImageBitmap?,
    iconSize: Dp,
    showLabel: Boolean,
    badge: Boolean,
    onLaunch: (AppEntry, Rect?) -> Unit,
    menu: AppMenuActions,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }

    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { onLaunch(app, bounds) },
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); menuOpen = true },
                )
                .padding(horizontal = 2.dp, vertical = 6.dp)
                .semantics { contentDescription = app.label },
        ) {
            Box(
                Modifier
                    .size(iconSize)
                    .onGloballyPositioned { c ->
                        val r = c.boundsInWindow()
                        bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    }
            ) {
                if (icon != null) {
                    Image(icon, null, Modifier.size(iconSize))
                } else {
                    Box(Modifier.size(iconSize).graphicsLayer { alpha = 0.25f }.background(Color.White, CircleShape))
                }
                if (badge) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(11.dp)
                            .background(Color(0xFFFF5A5F), CircleShape)
                    )
                }
            }
            if (showLabel) {
                Spacer(Modifier.height(5.dp))
                Text(
                    app.label,
                    style = onWallpaper(MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
        AppMenu(menuOpen, { menuOpen = false }, menu)
    }
}

@Composable
private fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, a: AppMenuActions) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xF21C1F26),
    ) {
        @Composable
        fun item(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, action: () -> Unit) =
            DropdownMenuItem(
                text = { Text(text, color = Color.White) },
                leadingIcon = { Icon(icon, null, tint = Color.White.copy(alpha = 0.85f)) },
                onClick = { onDismiss(); action() },
            )
        item(if (a.isPinned) "Remove from dock" else "Pin to dock", Icons.Outlined.PushPin, a.onTogglePin)
        item("Hide", Icons.Outlined.VisibilityOff, a.onHide)
        item("App info", Icons.Outlined.Info, a.onInfo)
        item("Uninstall", Icons.Outlined.Delete, a.onUninstall)
    }
}

