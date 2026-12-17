package dev.glassshell.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import dev.glassshell.launcher.ui.ShellRoot
import java.util.function.Consumer

class MainActivity : ComponentActivity() {
    private val vm: ShellViewModel by viewModels()
    private var blurSupported by mutableStateOf(false)
    private var lastBlur = -1

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshSystemState()
    }

    private val blurListener = Consumer<Boolean> { enabled ->
        blurSupported = enabled
        lastBlur = -1
        applyBlur(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        blurSupported = windowManager.isCrossWindowBlurEnabled

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                ShellRoot(
                    vm = vm,
                    blurSupported = blurSupported,
                    onBlur = ::applyBlur,
                    requestHomeRole = ::requestHomeRole,
                )
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, blurListener)
    }

    override fun onDetachedFromWindow() {
        windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        super.onDetachedFromWindow()
    }

    /** Blurs the live wallpaper behind the launcher window (One UI supports cross-window blur). */
    private fun applyBlur(radius: Int) {
        val r = if (blurSupported) radius else 0
        if (r == lastBlur) return
        lastBlur = r
        val attrs = window.attributes
        if (r > 0) {
            attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            attrs.blurBehindRadius = r
        } else {
            attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            attrs.blurBehindRadius = 0
        }
        window.attributes = attrs
    }

    private fun requestHomeRole() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            vm.controls.openHomeSettings()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            vm.homeEvents.tryEmit(Unit)
        }
    }

}
