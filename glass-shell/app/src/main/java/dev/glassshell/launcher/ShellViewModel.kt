package dev.glassshell.launcher

import android.app.Application
import android.app.WallpaperManager
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.AppRepository
import dev.glassshell.launcher.data.NotificationHub
import dev.glassshell.launcher.data.Prefs
import dev.glassshell.launcher.system.PermissionState
import dev.glassshell.launcher.system.SystemControls
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShellViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    val prefs = Prefs(app)
    val controls = SystemControls(app)

    private val _perms = MutableStateFlow(PermissionState())
    val perms: StateFlow<PermissionState> = _perms

    /** Fires when the Home button is pressed while we are already in front. */
    val homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val wallpaperManager = WallpaperManager.getInstance(app)
    private val _accent = MutableStateFlow(readAccent())
    val accent: StateFlow<Color> = _accent
    private val colorsListener = WallpaperManager.OnColorsChangedListener { _, _ -> _accent.value = readAccent() }

    /** Visible apps (not hidden), alphabetical. */
    val visibleApps: StateFlow<List<AppEntry>> = combine(repo.apps, prefs.state) { apps, s ->
        apps.filter { it.key !in s.hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notificationCounts: StateFlow<Map<String, Int>> = NotificationHub.items
        .map { list -> list.groupingBy { it.packageName }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        wallpaperManager.addOnColorsChangedListener(colorsListener, Handler(Looper.getMainLooper()))
        refreshSystemState()
        viewModelScope.launch { seedDockIfNeeded() }
    }

    fun refreshSystemState() {
        _perms.value = controls.permissions()
        controls.refresh()
    }

    private fun readAccent(): Color {
        val c = runCatching { wallpaperManager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
        return c?.primaryColor?.toArgb()?.let { Color(it) } ?: Color(0xFF6E7BFF)
    }

    /** First run: pre-fill the dock with phone / messages / browser / camera / settings. */
    private suspend fun seedDockIfNeeded() {
        if (prefs.state.value.dock.isNotEmpty() || prefs.state.value.onboarded) return
        val apps = repo.apps.first { it.isNotEmpty() }
        val pm = getApplication<Application>().packageManager
        fun pkgFor(i: Intent) = pm.resolveActivity(i, 0)?.activityInfo?.packageName?.takeIf { it != "android" }
        val wanted = listOfNotNull(
            pkgFor(Intent(Intent.ACTION_DIAL)),
            Telephony.Sms.getDefaultSmsPackage(getApplication()),
            pkgFor(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            pkgFor(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        ).distinct()
        val dock = wanted.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg && !it.isWorkProfile }?.key }
        if (dock.isNotEmpty()) prefs.update { it.copy(dock = dock.take(Prefs.MAX_DOCK)) }
    }

    fun togglePin(key: String) = prefs.update { s ->
        if (key in s.dock) s.copy(dock = s.dock - key)
        else if (s.dock.size >= Prefs.MAX_DOCK) { controls.toast("Dock is full (${Prefs.MAX_DOCK})"); s }
        else s.copy(dock = s.dock + key)
    }

    fun hide(key: String) = prefs.update { it.copy(hidden = it.hidden + key, dock = it.dock - key) }
    fun unhide(key: String) = prefs.update { it.copy(hidden = it.hidden - key) }

    override fun onCleared() {
        wallpaperManager.removeOnColorsChangedListener(colorsListener)
    }
}
