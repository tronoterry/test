package dev.glassshell.launcher.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class ShellSettings(
    val columns: Int = 4,
    val iconScale: Float = 1f,
    val showLabels: Boolean = true,
    val glass: Float = 0.6f,
    val clock24h: Boolean = true,
    val doubleTapLock: Boolean = true,
    val notificationDots: Boolean = true,
    val dock: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val recent: List<String> = emptyList(),
    val onboarded: Boolean = false,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("shell", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<ShellSettings> = _state

    private fun load() = ShellSettings(
        columns = sp.getInt("columns", 4),
        iconScale = sp.getFloat("iconScale", 1f),
        showLabels = sp.getBoolean("showLabels", true),
        glass = sp.getFloat("glass", 0.6f),
        clock24h = sp.getBoolean("clock24h", true),
        doubleTapLock = sp.getBoolean("doubleTapLock", true),
        notificationDots = sp.getBoolean("dots", true),
        dock = sp.getString("dock", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        hidden = sp.getStringSet("hidden", emptySet())!!.toSet(),
        recent = sp.getString("recent", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        onboarded = sp.getBoolean("onboarded", false),
    )

    fun update(block: (ShellSettings) -> ShellSettings) {
        _state.update(block)
        val s = _state.value
        sp.edit()
            .putInt("columns", s.columns)
            .putFloat("iconScale", s.iconScale)
            .putBoolean("showLabels", s.showLabels)
            .putFloat("glass", s.glass)
            .putBoolean("clock24h", s.clock24h)
            .putBoolean("doubleTapLock", s.doubleTapLock)
            .putBoolean("dots", s.notificationDots)
            .putString("dock", s.dock.joinToString("\n"))
            .putStringSet("hidden", s.hidden)
            .putString("recent", s.recent.joinToString("\n"))
            .putBoolean("onboarded", s.onboarded)
            .apply()
    }

    fun recordLaunch(key: String) = update { s ->
        s.copy(recent = (listOf(key) + s.recent.filter { it != key }).take(MAX_RECENT))
    }

    companion object { const val MAX_DOCK = 5; const val MAX_RECENT = 10 }
}
