package dev.glassshell.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A finger-following panel (0 = closed, 1 = open) with velocity-aware spring settling.
 * [openSign] is +1 if dragging down opens it (shade) and -1 if dragging up opens it (drawer).
 */
@Stable
class PanelState(private val scope: CoroutineScope, private val openSign: Int, private val onSettled: (Boolean) -> Unit = {}) {
    private val anim = Animatable(0f)
    private var dragValue = 0f
    var heightPx = 1f

    val progress: Float get() = anim.value
    val isOpenOrOpening: Boolean get() = anim.targetValue > 0.5f || anim.value > 0.01f

    /** dy in screen pixels (positive = finger moving down). */
    fun dragBy(dy: Float) {
        dragValue = (dragValue + openSign * dy / heightPx).coerceIn(0f, 1f)
        scope.launch { anim.snapTo(dragValue) }
    }

    /** vy in px/s, positive = finger moving down. */
    fun settle(vy: Float) {
        val v = openSign * vy
        val target = when {
            v > 900f -> 1f
            v < -900f -> 0f
            dragValue > 0.35f -> 1f
            else -> 0f
        }
        animateTo(target, v / heightPx)
    }

    fun open() = animateTo(1f, 0f)
    fun close() = animateTo(0f, 0f)
    fun snapClosed() { dragValue = 0f; scope.launch { anim.snapTo(0f) } }

    private fun animateTo(target: Float, velocity: Float) {
        dragValue = target
        scope.launch {
            anim.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 480f), velocity)
            onSettled(target == 1f)
        }
    }

    /** Lets scrollable content inside the panel hand over-scroll to the panel (pull to close). */
    val nestedScroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // While partially closed, finger moving in the "open" direction re-opens before content scrolls.
            if (source == NestedScrollSource.UserInput && dragValue < 1f && openSign * available.y > 0f) {
                dragBy(available.y); return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && openSign * available.y < 0f) {
                dragBy(available.y); return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (dragValue < 1f) { settle(available.y); return available }
            return Velocity.Zero
        }
    }
}
