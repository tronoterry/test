package dev.glassshell.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val isWorkProfile: Boolean,
)

/**
 * Loads launchable activities for every profile (main, work, Samsung Secure Folder),
 * keeps them in sync via LauncherApps callbacks, and caches icons as ImageBitmaps.
 */
class AppRepository(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)
    private val userManager = appContext.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val iconDpi = appContext.resources.displayMetrics.densityDpi
    private val iconPx = (60 * appContext.resources.displayMetrics.density).toInt()

    private val infoByKey = ConcurrentHashMap<String, LauncherActivityInfo>()
    private val icons = ConcurrentHashMap<String, ImageBitmap>()
    private val _icons = MutableStateFlow(0) // bumps when icons are added
    val iconVersion: StateFlow<Int> = _icons

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private var reloadJob: Job? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = scheduleReload()
        override fun onPackageAdded(packageName: String, user: UserHandle) = scheduleReload(invalidate = packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = scheduleReload(invalidate = packageName)
        override fun onPackagesAvailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = scheduleReload()
        override fun onPackagesUnavailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = scheduleReload()
        override fun onPackagesSuspended(p: Array<out String>, user: UserHandle) = scheduleReload()
        override fun onPackagesUnsuspended(p: Array<out String>, user: UserHandle) = scheduleReload()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        scheduleReload(debounce = false)
    }

    fun keyOf(component: ComponentName, user: UserHandle): String =
        "${component.flattenToShortString()}#${userManager.getSerialNumberForUser(user)}"

    fun icon(key: String): ImageBitmap? = icons[key]

    /** First icon for a package in the main profile (used by the notification shade). */
    fun iconForPackage(pkg: String): ImageBitmap? =
        _apps.value.firstOrNull { it.packageName == pkg && !it.isWorkProfile }?.let { icons[it.key] }

    fun labelForPackage(pkg: String): String? =
        _apps.value.firstOrNull { it.packageName == pkg }?.label

    fun info(key: String): LauncherActivityInfo? = infoByKey[key]

    fun scheduleReload(invalidate: String? = null, debounce: Boolean = true) {
        if (invalidate != null) icons.keys.removeAll { it.startsWith("$invalidate/") }
        reloadJob?.cancel()
        reloadJob = scope.launch {
            if (debounce) delay(250)
            reload()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun reload() {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val mainUser = android.os.Process.myUserHandle()
        val list = ArrayList<AppEntry>(256)
        infoByKey.clear()
        for (user in launcherApps.profiles) {
            if (userManager.isQuietModeEnabled(user)) continue
            for (info in launcherApps.getActivityList(null, user)) {
                val key = keyOf(info.componentName, user)
                infoByKey[key] = info
                list += AppEntry(
                    key = key,
                    label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName },
                    packageName = info.componentName.packageName,
                    component = info.componentName,
                    user = user,
                    isWorkProfile = user != mainUser,
                )
            }
        }
        list.sortWith { a, b -> collator.compare(a.label, b.label) }
        _apps.value = list

        // Decode missing icons with bounded parallelism so first paint stays smooth.
        val missing = list.filter { !icons.containsKey(it.key) }
        val io = Dispatchers.IO.limitedParallelism(4)
        missing.chunked(16).forEach { chunk ->
            withContext(io) {
                chunk.map { entry ->
                    launch {
                        val info = infoByKey[entry.key] ?: return@launch
                        runCatching {
                            val raw = info.getIcon(iconDpi)
                            val d = if (entry.isWorkProfile) appContext.packageManager.getUserBadgedIcon(raw, entry.user) else raw
                            icons[entry.key] = d.toBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888).asImageBitmap()
                        }
                    }
                }
            }
            _icons.value = _icons.value + 1
        }
    }
}
