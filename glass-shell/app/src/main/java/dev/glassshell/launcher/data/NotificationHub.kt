package dev.glassshell.launcher.data

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class NotifAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInputs: List<RemoteInput>,
)

@Immutable
data class NotifItem(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val clearable: Boolean,
    val contentIntent: PendingIntent?,
    val actions: List<NotifAction>,
    val isMedia: Boolean,
)

/** Process-wide bridge between the NotificationListenerService and the UI. */
object NotificationHub {
    private val _items = MutableStateFlow<List<NotifItem>>(emptyList())
    val items: StateFlow<List<NotifItem>> = _items

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    @Volatile var dismisser: ((String?) -> Unit)? = null

    fun setConnected(value: Boolean) { _connected.value = value; if (!value) _items.value = emptyList() }

    fun publish(sbns: Array<android.service.notification.StatusBarNotification>?, ownPackage: String) {
        _items.value = sbns.orEmpty().asSequence()
            .filter { it.packageName != ownPackage }
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .mapNotNull { sbn ->
                val n = sbn.notification
                val ex = n.extras
                val title = (ex.getCharSequence(Notification.EXTRA_TITLE_BIG)
                    ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
                val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                NotifItem(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    title = title,
                    text = text,
                    postTime = sbn.postTime,
                    clearable = sbn.isClearable,
                    contentIntent = n.contentIntent,
                    actions = n.actions.orEmpty().take(3).map { a ->
                        NotifAction(a.title?.toString().orEmpty(), a.actionIntent, a.remoteInputs.orEmpty().toList())
                    },
                    isMedia = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
                )
            }
            .sortedByDescending { it.postTime }
            .toList()
    }

    fun dismiss(key: String) = dismisser?.invoke(key)
    fun dismissAll() = dismisser?.invoke(null)
}
