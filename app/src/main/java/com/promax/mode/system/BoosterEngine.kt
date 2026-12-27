package com.promax.mode.system
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.promax.mode.model.GameProfile

object BoosterEngine {
    private const val SESSION = "active_game_session"
    fun prepare(context: Context, packageName: String, profile: GameProfile) {
        val prefs = context.getSharedPreferences(SESSION, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("saved", false)) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val filter = runCatching { manager.currentInterruptionFilter }
                .getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
            val brightness = runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrDefault(-1)
            val mode = runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
            }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            prefs.edit().putBoolean("saved", true).putInt("dnd", filter)
                .putInt("brightness", brightness).putInt("brightnessMode", mode).apply()
        }
        prefs.edit().putString("package", packageName).putLong("started", System.currentTimeMillis()).apply()
        if (profile.dndEnabled) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.isNotificationPolicyAccessGranted) {
                runCatching { manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE) }
            }
        }
        if (Settings.System.canWrite(context)) {
            val value = (profile.brightness.coerceIn(0.25f, 1f) * 255f).toInt()
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            }
        }
    }
    fun restore(context: Context) {
        val prefs = context.getSharedPreferences(SESSION, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("saved", false)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.isNotificationPolicyAccessGranted) {
            runCatching { manager.setInterruptionFilter(prefs.getInt("dnd", NotificationManager.INTERRUPTION_FILTER_ALL)) }
        }
        val brightness = prefs.getInt("brightness", -1)
        if (brightness >= 0 && Settings.System.canWrite(context)) {
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    prefs.getInt("brightnessMode", Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC))
            }
        }
        prefs.edit().clear().apply()
    }
    fun toggleDnd(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.isNotificationPolicyAccessGranted) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val next = if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE)
            NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_NONE
        runCatching { manager.setInterruptionFilter(next) }
        return true
    }
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val value = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return value == AppOpsManager.MODE_ALLOWED
    }
}
