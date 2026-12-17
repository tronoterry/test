package com.huntertraffic.cams.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huntertraffic.cams.data.Camera

private const val FAV = "★ Favourites"
private const val ALL = "All"

@Composable
fun CamerasScreen(
    cameras: List<Camera>,
    favourites: Set<String>,
    live: Boolean,
    onToggleFavourite: (String) -> Unit,
    onOpen: (Camera) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(if (favourites.isNotEmpty()) FAV else ALL) }
    val areas = remember(cameras) { cameras.map { it.area }.distinct().sorted() }
    val shown = cameras
        .filter {
            when (filter) {
                ALL -> true
                FAV -> it.id in favourites
                else -> it.area == filter
            }
        }
        .sortedWith(compareByDescending<Camera> { it.id in favourites }.thenBy { it.title })

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(listOf(ALL, FAV) + areas) { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) })
            }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (filter == FAV) "No favourites yet. Tap the ☆ on a camera to pin it here."
                    else "No cameras in this area.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            return
        }
        // A plain scrolling column (not a lazy grid): there are only ~17 cameras, and keeping every
        // camera view alive avoids the destroy/reload flashing a recycling list causes while scrolling.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = (maxWidth / 300.dp).toInt().coerceIn(1, 4)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                shown.chunked(columns).forEach { rowCams ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowCams.forEach { cam ->
                            key(cam.id) {
                                Box(Modifier.weight(1f)) {
                                    CameraCard(cam, cam.id in favourites, { onToggleFavourite(cam.id) }, { onOpen(cam) })
                                }
                            }
                        }
                        repeat(columns - rowCams.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text(
                    (if (live) "" else "Offline camera list. ") +
                        "Images refresh every minute. Camera data © Transport for NSW (Live Traffic NSW).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
    }
}

@Composable
private fun CameraCard(cam: Camera, fav: Boolean, onFav: () -> Unit, onClick: () -> Unit) {
    var updated by remember { mutableLongStateOf(0L) }
    // Plain (unclipped) container: WebView can render blank inside rounded-corner clipping layers,
    // so the image sits in a square box and only the background is drawn rounded.
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp))
            .padding(6.dp),
    ) {
        Box {
            CameraImage(
                url = cam.imageUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                onUpdated = { updated = it },
            )
            // Transparent layer above the WebView so taps open the camera and drags scroll the grid.
            Box(Modifier.matchParentSize().clickable(onClick = onClick))
            if (updated > 0) {
                Text(
                    "Updated ${timeAgo(updated)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Row(
            Modifier.clickable(onClick = onClick).padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(cam.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    cam.view, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onFav) {
                Icon(
                    if (fav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (fav) "Remove favourite" else "Add favourite",
                    tint = if (fav) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
