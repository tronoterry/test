package dev.glassshell.launcher.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Only used for global actions; never reads window content. */
class ShellAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this; _enabled.value = true }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() { instance = null; _enabled.value = false; super.onDestroy() }

    companion object {
        @Volatile private var instance: ShellAccessibilityService? = null
        private val _enabled = MutableStateFlow(false)
        val enabled: StateFlow<Boolean> = _enabled

        fun perform(action: Int): Boolean = instance?.performGlobalAction(action) ?: false
        fun lock() = perform(GLOBAL_ACTION_LOCK_SCREEN)
        fun recents() = perform(GLOBAL_ACTION_RECENTS)
        fun screenshot() = perform(GLOBAL_ACTION_TAKE_SCREENSHOT)
        fun systemQuickSettings() = perform(GLOBAL_ACTION_QUICK_SETTINGS)
    }
}
