package dev.glassshell.launcher.system

import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.role.RoleManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.Immutable
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.NotifAction
import dev.glassshell.launcher.service.ShellAccessibilityService
import dev.glassshell.launcher.service.ShellNotificationService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class QsState(
    val wifi: Boolean = false,
    val bluetooth: Boolean = false,
    val mobileData: Boolean = false,
    val torch: Boolean = false,
    val autoRotate: Boolean = false,
    val dnd: Boolean = false,
    val brightness: Float = 0.5f,
    val autoBrightness: Boolean = false,
    val battery: Int = -1,
    val charging: Boolean = false,
)

@Immutable
data class PermissionState(
    val isDefaultHome: Boolean = false,
    val notifications: Boolean = false,
    val accessibility: Boolean = false,
    val writeSettings: Boolean = false,
    val dndAccess: Boolean = false,
)

class SystemControls(context: Context) {
    private val ctx = context.applicationContext
    private val camera = ctx.getSystemService(CameraManager::class.java)
    private val wifi = ctx.getSystemService(WifiManager::class.java)
    private val bt = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private val conn = ctx.getSystemService(ConnectivityManager::class.java)
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val alarms = ctx.getSystemService(AlarmManager::class.java)
    private val roles = ctx.getSystemService(RoleManager::class.java)

    private val torchCamId: String? = runCatching {
        camera.cameraIdList.firstOrNull { id ->
            val c = camera.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()
    @Volatile private var torchOn = false

    private val _qs = MutableStateFlow(QsState())
    val qs: StateFlow<QsState> = _qs

    init {
        camera.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchCamId) { torchOn = enabled; refresh() }
            }
        }, Handler(Looper.getMainLooper()))
    }

    fun refresh() {
        val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0) l * 100 / s else -1
        } ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val caps = conn.getNetworkCapabilities(conn.activeNetwork)
        val cr = ctx.contentResolver
        _qs.value = QsState(
            wifi = wifi?.isWifiEnabled == true,
            bluetooth = runCatching { bt?.isEnabled == true }.getOrDefault(false),
            mobileData = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true ||
                runCatching { Settings.Global.getInt(cr, "mobile_data") == 1 }.getOrDefault(false),
            torch = torchOn,
            autoRotate = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1,
            dnd = nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL,
            brightness = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f,
            autoBrightness = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
            battery = level,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        )
    }

    fun permissions(): PermissionState = PermissionState(
        isDefaultHome = roles.isRoleHeld(RoleManager.ROLE_HOME),
        notifications = nm.isNotificationListenerAccessGranted(ComponentName(ctx, ShellNotificationService::class.java)),
        accessibility = ShellAccessibilityService.enabled.value,
        writeSettings = Settings.System.canWrite(ctx),
        dndAccess = nm.isNotificationPolicyAccessGranted,
    )

    fun nextAlarm(): Long? = alarms.nextAlarmClock?.triggerTime

    // ---- Actions ----

    fun toggleTorch() {
        val id = torchCamId ?: return toast("No flashlight found")
        runCatching { camera.setTorchMode(id, !torchOn) }
    }

    fun toggleRotation(): Boolean {
        if (!Settings.System.canWrite(ctx)) { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri())); return false }
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, if (_qs.value.autoRotate) 0 else 1)
        refresh(); return true
    }

    fun setBrightness(v: Float) {
        if (!Settings.System.canWrite(ctx)) return
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (v.coerceIn(0.01f, 1f) * 255).toInt())
        _qs.value = _qs.value.copy(brightness = v, autoBrightness = false)
    }

    fun toggleAutoBrightness() {
        if (!Settings.System.canWrite(ctx)) { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri())); return }
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (_qs.value.autoBrightness) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        refresh()
    }

    fun toggleDnd() {
        if (!nm.isNotificationPolicyAccessGranted) { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); return }
        nm.setInterruptionFilter(
            if (_qs.value.dnd) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        refresh()
    }

    fun wifiPanel() = open(Intent(Settings.Panel.ACTION_WIFI))
    fun internetPanel() = open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
    fun bluetoothSettings() = open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    fun systemSettings() = open(Intent(Settings.ACTION_SETTINGS))
    fun batterySettings() = open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
    fun alarmApp() = open(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))

    fun openNotificationAccess() = open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    fun openAccessibility() = open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    fun openWriteSettings() = open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri()))
    fun openDndAccess() = open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    fun openOwnAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri()))
    fun openHomeSettings() = open(Intent(Settings.ACTION_HOME_SETTINGS))

    fun webSearch(query: String) = open(Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", query))

    fun launch(app: AppEntry, view: View?, bounds: Rect?) {
        val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        val opts: Bundle? = if (view != null && bounds != null) {
            val loc = IntArray(2).also { view.getLocationOnScreen(it) }
            ActivityOptions.makeScaleUpAnimation(view, bounds.left - loc[0], bounds.top - loc[1], bounds.width(), bounds.height()).toBundle()
        } else null
        runCatching { la.startMainActivity(app.component, app.user, bounds, opts) }
            .onFailure { toast("Can't open ${app.label}") }
    }

    fun appInfo(app: AppEntry) {
        val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        runCatching { la.startAppDetailsActivity(app.component, app.user, null, null) }
    }

    fun uninstall(app: AppEntry) {
        open(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
            .putExtra(Intent.EXTRA_USER, app.user))
    }

    fun sendPending(pi: PendingIntent?, fillIn: Intent? = null) {
        pi ?: return
        val opts = ActivityOptions.makeBasic().apply {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
        }.toBundle()
        runCatching { pi.send(ctx, 0, fillIn, null, null, null, opts) }
            .onFailure { toast("Action no longer available") }
    }

    fun reply(action: NotifAction, text: String) {
        val inputs = action.remoteInputs.toTypedArray()
        if (inputs.isEmpty()) return
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        sendPending(action.intent, intent)
    }

    fun haptic(view: View?) = view?.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)

    private fun pkgUri() = Uri.parse("package:${ctx.packageName}")

    fun open(intent: Intent) {
        runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast("Not available on this device") }
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}
