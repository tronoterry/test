package com.huntertraffic.cams.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huntertraffic.cams.data.EventKind
import com.huntertraffic.cams.data.TrafficEvent

fun EventKind.colour(): Color = when (this) {
    EventKind.INCIDENT -> Severity.incident
    EventKind.ROADWORK -> Severity.roadwork
    EventKind.FLOOD -> Severity.flood
    EventKind.FIRE -> Severity.fire
    EventKind.EVENT -> Severity.event
}

fun EventKind.icon(): ImageVector = when (this) {
    EventKind.INCIDENT -> Icons.Filled.CarCrash
    EventKind.ROADWORK -> Icons.Filled.Construction
    EventKind.FLOOD -> Icons.Filled.Water
    EventKind.FIRE -> Icons.Filled.LocalFireDepartment
    EventKind.EVENT -> Icons.Filled.Celebration
}

@Composable
fun IncidentsScreen(
    events: List<TrafficEvent>,
    loading: Boolean,
    error: String?,
    updated: Long,
) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = events.filter { filter == null || it.kind.name == filter }

    Column(Modifier.fillMaxSize()) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All (${events.size})") })
            }
            items(EventKind.entries.filter { k -> events.any { it.kind == k } }) { k ->
                FilterChip(
                    selected = filter == k.name,
                    onClick = { filter = k.name },
                    label = { Text("${k.label} (${events.count { it.kind == k }})") },
                    leadingIcon = { Icon(k.icon(), null, tint = k.colour(), modifier = Modifier.size(18.dp)) },
                )
            }
        }
        if (error != null && events.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Couldn't load Live Traffic alerts.\n$error", style = MaterialTheme.typography.bodyLarge)
            }
            return
        }
        if (!loading && events.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No current incidents or roadworks reported in the Hunter. 👍", style = MaterialTheme.typography.bodyLarge)
            }
            return
        }
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown, key = { it.id }) { EventCard(it) }
            item {
                Text(
                    (if (updated > 0) "Checked ${clockTime(updated)} · refreshes every 2 min. " else "") +
                        "Data © Transport for NSW (Live Traffic NSW). Always obey signs and directions on site.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
    }
}

@Composable
private fun EventCard(e: TrafficEvent) {
    var expanded by rememberSaveable(e.id) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { expanded = !expanded }.animateContentSize()) {
        Row(Modifier.padding(12.dp)) {
            Box(
                Modifier.size(40.dp).background(e.kind.colour(), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(e.kind.icon(), null, tint = Color.White) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        e.category, style = MaterialTheme.typography.labelMedium,
                        color = e.kind.colour(), fontWeight = FontWeight.Bold,
                    )
                    if (e.isMajor) Text("  MAJOR", style = MaterialTheme.typography.labelMedium, color = Severity.incident, fontWeight = FontWeight.Bold)
                }
                Text(
                    listOf(e.suburb, e.road).filter { it.isNotBlank() }.joinToString(" — ").ifEmpty { e.headline },
                    style = MaterialTheme.typography.titleSmall,
                )
                if (e.headline.isNotBlank() && !e.headline.equals(e.category, true)) {
                    Text(e.headline, style = MaterialTheme.typography.bodyMedium)
                }
                if (e.advice.isNotBlank()) {
                    Text(e.advice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (expanded && e.details.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(e.details, style = MaterialTheme.typography.bodySmall)
                }
                if (e.lastUpdated > 0) {
                    Text(
                        "Updated ${timeAgo(e.lastUpdated)}" + if (!expanded && e.details.isNotBlank()) " · tap for details" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
