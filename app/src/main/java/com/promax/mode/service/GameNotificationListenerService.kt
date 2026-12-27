package com.promax.mode.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class GameNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (packageName !in MESSAGE_PACKAGES) return

        val preferences = getSharedPreferences(PREFS, MODE_PRIVATE)
        val session = getSharedPreferences("active_game_session", MODE_PRIVATE)
        if (!preferences.getBoolean(KEY_ENABLED, false) || !session.getBoolean("saved", false)) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString().orEmpty()

        if (title.isBlank() && body.isBlank()) return

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KEY_TITLE, title.take(MAX_CHARS))
            .putString(KEY_BODY, body.take(MAX_CHARS))
            .putLong(KEY_TIME, System.currentTimeMillis())
            .putString(KEY_PACKAGE, packageName)
            .apply()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (packageName !in MESSAGE_PACKAGES) return
        val preferences = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (preferences.getString(KEY_PACKAGE, null) == packageName) {
            preferences.edit().putLong(KEY_REMOVED_TIME, System.currentTimeMillis()).apply()
        }
    }

    companion object {
        const val PREFS = "game_space_bullet_notifications"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_TIME = "time"
        const val KEY_PACKAGE = "package"
        const val KEY_REMOVED_TIME = "removed_time"
        const val KEY_ENABLED = "bullet_notifications_enabled"
        const val MAX_CHARS = 180

        fun setBulletEnabled(context: android.content.Context, enabled: Boolean) {
            val editor = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
            if (!enabled) {
                editor.remove(KEY_TITLE)
                    .remove(KEY_BODY)
                    .remove(KEY_TIME)
                    .remove(KEY_PACKAGE)
            }
            editor.apply()
        }

        private val MESSAGE_PACKAGES = setOf(
            "com.whatsapp",
            "org.telegram.messenger",
            "com.google.android.apps.messaging",
            "com.facebook.orca",
            "com.instagram.android",
            "org.thoughtcrime.securesms"
        )
    }
}
