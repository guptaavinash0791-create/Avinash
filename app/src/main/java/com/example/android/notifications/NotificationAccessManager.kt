package com.example.android.notifications

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.PermissionDomain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSummary(
    val appPackage: String,
    val title: String,
    val preview: String
)

/**
 * User-authorized NotificationListenerService.
 * Never persists private notifications to disk; only inspects active notifications in memory
 * when the user explicitly requests notification reading.
 */
class MikasaNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _instance = this
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _instance = null
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    fun readActiveSummaries(limit: Int = 5): List<NotificationSummary> {
        val active = runCatching { activeNotifications }.getOrNull() ?: return emptyList()
        return active
            .filter { it.packageName != packageName && !it.isOngoing }
            .take(limit)
            .mapNotNull { sbn ->
                val extras = sbn.notification?.extras ?: return@mapNotNull null
                val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()
                if (title.isBlank() && text.isBlank()) null
                else NotificationSummary(
                    appPackage = sbn.packageName,
                    title = title.ifBlank { sbn.packageName },
                    preview = text.take(100)
                )
            }
    }

    companion object {
        @Volatile
        private var _instance: MikasaNotificationListenerService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): MikasaNotificationListenerService? = _instance
    }
}

class NotificationAccessManager(
    private val permissionManager: AndroidPermissionManager
) {
    fun isNotificationAccessEnabled(): Boolean = permissionManager.isNotificationAccessEnabled()

    fun openNotificationSettings(): Boolean =
        permissionManager.openPermissionSettings(PermissionDomain.NOTIFICATIONS)

    fun getPurposeExplanation(): String =
        "Notification access sirf tab use hota hai jab aap Mikasa se unread notifications padhne ko kehte ho. Private notifications kabhi permanently store nahi hoti."

    fun readCurrentNotifications(limit: Int = 5): List<NotificationSummary> {
        if (!isNotificationAccessEnabled()) return emptyList()
        return MikasaNotificationListenerService.getInstance()?.readActiveSummaries(limit).orEmpty()
    }
}
