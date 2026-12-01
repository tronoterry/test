package com.huntertraffic.cams

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huntertraffic.cams.data.EventKind
import com.huntertraffic.cams.ui.CameraDetailDialog
import com.huntertraffic.cams.ui.CamerasScreen
import com.huntertraffic.cams.ui.HunterTrafficTheme
import com.huntertraffic.cams.ui.IncidentsScreen
import com.huntertraffic.cams.ui.MapScreen
import com.huntertraffic.cams.ui.TrafficViewModel
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
        }
        enableEdgeToEdge()
        setContent { HunterTrafficTheme { App() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: TrafficViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openCamId by rememberSaveable { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.startAutoRefresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.stopAutoRefresh() }

    val alertCount = state.events.count { it.kind != EventKind.ROADWORK && it.kind != EventKind.EVENT }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hunter Traffic Cams") },
                actions = { IconButton(onClick = vm::refreshAll) { Icon(Icons.Filled.Refresh, "Refresh") } },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Videocam, null) }, label = { Text("Cameras") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.Map, null) }, label = { Text("Map") })
                NavigationBarItem(
                    tab == 2, { tab = 2 },
                    {
                        BadgedBox(badge = { if (alertCount > 0) Badge { Text("$alertCount") } }) {
                            Icon(Icons.Filled.Warning, null)
                        }
                    },
                    label = { Text("Alerts") },
                )
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> CamerasScreen(state.cameras, state.favourites, state.camerasLive, vm::toggleFavourite) { openCamId = it.id }
                1 -> MapScreen(state.cameras, state.events, { openCamId = it.id }, Modifier.fillMaxSize())
                else -> IncidentsScreen(state.events, state.eventsLoading, state.eventsError, state.eventsUpdated)
            }
        }
    }

    state.cameras.firstOrNull { it.id == openCamId }?.let { cam ->
        CameraDetailDialog(
            cam = cam,
            favourite = cam.id in state.favourites,
            onToggleFavourite = { vm.toggleFavourite(cam.id) },
            onDismiss = { openCamId = null },
        )
    }
}
