package com.huntertraffic.cams.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huntertraffic.cams.data.BundledCameras
import com.huntertraffic.cams.data.Camera
import com.huntertraffic.cams.data.Favourites
import com.huntertraffic.cams.data.LiveTrafficApi
import com.huntertraffic.cams.data.TrafficEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UiState(
    val cameras: List<Camera> = BundledCameras.list.sortedBy { it.title },
    val camerasLive: Boolean = false,
    val events: List<TrafficEvent> = emptyList(),
    val eventsLoading: Boolean = true,
    val eventsError: String? = null,
    val eventsUpdated: Long = 0L,
    val favourites: Set<String> = emptySet(),
)

class TrafficViewModel(app: Application) : AndroidViewModel(app) {
    private val favStore = Favourites(app)
    private val _state = MutableStateFlow(UiState(favourites = favStore.load()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var autoJob: Job? = null

    init {
        refreshCameras()
    }

    /** Polls the hazards feeds while the UI is in the foreground. */
    fun startAutoRefresh() {
        if (autoJob?.isActive == true) return
        autoJob = viewModelScope.launch {
            while (isActive) {
                loadEvents()
                delay(120_000)
            }
        }
    }

    fun stopAutoRefresh() {
        autoJob?.cancel()
        autoJob = null
    }

    fun refreshAll() {
        refreshCameras()
        viewModelScope.launch { loadEvents() }
    }

    private fun refreshCameras() {
        viewModelScope.launch {
            runCatching { LiveTrafficApi.fetchCameras() }
                .onSuccess { cams -> if (cams.isNotEmpty()) _state.update { it.copy(cameras = cams, camerasLive = true) } }
        }
    }

    private suspend fun loadEvents() {
        _state.update { it.copy(eventsLoading = true) }
        runCatching { LiveTrafficApi.fetchEvents() }
            .onSuccess { ev ->
                _state.update { it.copy(events = ev, eventsLoading = false, eventsError = null, eventsUpdated = System.currentTimeMillis()) }
            }
            .onFailure { e ->
                _state.update { it.copy(eventsLoading = false, eventsError = e.message ?: "Couldn't load traffic alerts") }
            }
    }

    fun toggleFavourite(id: String) {
        _state.update {
            val fav = if (id in it.favourites) it.favourites - id else it.favourites + id
            favStore.save(fav)
            it.copy(favourites = fav)
        }
    }
}
