package dev.glassshell.launcher.ui

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.ShellSettings
import java.text.Normalizer

private fun String.fold(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/** Ranks: prefix > word-prefix > initials > substring. */
fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = query.trim().fold()
    if (q.isEmpty()) return apps
    return apps.mapNotNull { a ->
        val l = a.label.fold()
        val words = l.split(' ', '-', '_', '.').filter { it.isNotEmpty() }
        val score = when {
            l.startsWith(q) -> 0
            words.any { it.startsWith(q) } -> 1
            words.joinToString("") { it.take(1) }.startsWith(q) -> 2
            l.contains(q) -> 3
            a.packageName.contains(q) -> 4
            else -> return@mapNotNull null
        }
        score to a
    }.sortedBy { it.first }.map { it.second }
}

@Composable
fun AppDrawer(
    apps: List<AppEntry>,
    recent: List<AppEntry>,
    settings: ShellSettings,
    query: String,
    onQuery: (String) -> Unit,
    gridState: LazyGridState,
    panel: PanelState,
    focus: FocusRequester,
    iconFor: (String) -> ImageBitmap?,
    iconVersion: Int,
    badges: Map<String, Int>,
    onLaunch: (AppEntry, Rect?) -> Unit,
    onWebSearch: (String) -> Unit,
    menuFor: (AppEntry) -> AppMenuActions,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    val results = remember(apps, query) { searchApps(apps, query) }
    val iconSize = (50 * settings.iconScale).dp
    Column(modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // Grab handle
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 40.dp, height = 4.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
        }
        // Search field
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .glass(RoundedCornerShape(26.dp), glass, emphasis = 1.2f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search apps", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp)
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = {
                        results.firstOrNull()?.let { onLaunch(it, null) } ?: onWebSearch(query)
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) {
                Icon(Icons.Outlined.Close, "Clear", tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp).clickable { onQuery("") })
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(settings.columns.coerceAtLeast(4)),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(panel.nestedScroll),
        ) {
            if (query.isEmpty() && recent.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h_recent") { SectionLabel("Recent") }
                items(recent.take(settings.columns.coerceAtLeast(4)), key = { "r_" + it.key }) { app ->
                    AppIcon(app, if (iconVersion >= 0) iconFor(app.key) else null, iconSize, settings.showLabels,
                        settings.notificationDots && (badges[app.packageName] ?: 0) > 0, onLaunch, menuFor(app))
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "h_all") { SectionLabel("All apps · ${apps.size}") }
            }
            items(results, key = { it.key }, contentType = { 1 }) { app ->
                AppIcon(app, if (iconVersion >= 0) iconFor(app.key) else null, iconSize, settings.showLabels,
                    settings.notificationDots && (badges[app.packageName] ?: 0) > 0, onLaunch, menuFor(app))
            }
            if (query.isNotBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "web") {
                    Row(
                        Modifier
                            .padding(8.dp)
                            .glass(RoundedCornerShape(20.dp), glass)
                            .clickable { onWebSearch(query) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Public, null, tint = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Text("Search the web for “$query”", color = Color.White)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "nav") {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = onWallpaper(MaterialTheme.typography.labelLarge).copy(color = Color.White.copy(alpha = 0.75f)),
        modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp),
    )
}
