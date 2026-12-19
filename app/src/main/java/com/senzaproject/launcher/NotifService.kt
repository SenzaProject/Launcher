package com.senzaproject.launcher

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Menghitung notifikasi aktif per paket untuk badge ikon. */
class NotifService : NotificationListenerService() {
    companion object {
        @Volatile var counts: Map<String, Int> = emptyMap()
    }

    override fun onListenerConnected() { recompute() }
    override fun onNotificationPosted(sbn: StatusBarNotification) { recompute() }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { recompute() }

    private fun recompute() {
        try {
            val m = HashMap<String, Int>()
            val list = activeNotifications ?: return
            for (s in list) {
                if (s.isOngoing) continue
                if ((s.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
                m[s.packageName] = (m[s.packageName] ?: 0) + maxOf(1, s.notification.number)
            }
            counts = m
            Handler(Looper.getMainLooper()).post { Live.refreshBadges() }
        } catch (e: Exception) { }
    }
}
