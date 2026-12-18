package com.callvault.warecorder

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class CallNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!isTargetWhatsAppPackage(sbn.packageName)) return

        val notification = sbn.notification ?: return
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val actions = notification.actions?.mapNotNull { it.title?.toString()?.lowercase() }.orEmpty()
        val combined = "$text ${actions.joinToString(" ")}".lowercase()

        val isCallNotification = notification.category == Notification.CATEGORY_CALL ||
            combined.contains("ongoing voice call") ||
            combined.contains("ongoing video call") ||
            combined.contains("incoming voice call") ||
            combined.contains("incoming video call") ||
            combined.contains("hang up") ||
            (combined.contains("answer") && combined.contains("decline"))

        if (!isCallNotification) return

        val direction = when {
            combined.contains("incoming") || (combined.contains("answer") && combined.contains("decline")) -> "Incoming"
            combined.contains("calling") || combined.contains("dialing") -> "Outgoing"
            else -> null
        }

        CallSessionManager.onCallSignal(
            context = this,
            source = "notification",
            active = true,
            direction = direction,
            contactName = title.ifBlank { null }
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!isTargetWhatsAppPackage(sbn.packageName)) return

        val hasRemainingCallNotification = activeNotifications?.any { active ->
            isTargetWhatsAppPackage(active.packageName) &&
                active.notification?.category == Notification.CATEGORY_CALL
        } ?: false

        if (!hasRemainingCallNotification) {
            CallSessionManager.onCallSignal(
                context = this,
                source = "notification",
                active = false
            )
        }
    }

    private fun isTargetWhatsAppPackage(pkgName: String?): Boolean {
        if (pkgName == "com.whatsapp") return true
        return pkgName == "com.whatsapp.w4b" && RecorderPrefs.isIncludeWaBusiness(this)
    }
}
