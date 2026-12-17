package dev.glassshell.launcher.service

import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.glassshell.launcher.data.NotificationHub

class ShellNotificationService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { runCatching { NotificationHub.publish(activeNotifications, packageName) } }

    private fun scheduleRefresh() {
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, 80) // coalesce bursts (e.g. group updates)
    }

    override fun onListenerConnected() {
        NotificationHub.setConnected(true)
        NotificationHub.dismisser = { key ->
            runCatching { if (key == null) cancelAllNotifications() else cancelNotification(key) }
        }
        scheduleRefresh()
    }

    override fun onListenerDisconnected() {
        NotificationHub.dismisser = null
        NotificationHub.setConnected(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = scheduleRefresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = scheduleRefresh()
}
