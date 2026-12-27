package com.promax.mode.system

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.promax.mode.model.GameProfile
import com.promax.mode.service.GameNotificationListenerService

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
            val brightnessMode = runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
            }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            val autoRotate = runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION)
            }.getOrDefault(1)

            prefs.edit()
                .putBoolean("saved", true)
                .putInt("dnd", filter)
                .putInt("brightness", brightness)
                .putInt("brightnessMode", brightnessMode)
                .putInt("autoRotate", autoRotate)
                .apply()
        }

        prefs.edit()
            .putString("package", packageName)
            .putLong("started", System.currentTimeMillis())
            .apply()

        if (profile.dndEnabled) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (runCatching { manager.isNotificationPolicyAccessGranted }.getOrDefault(false)) {
                runCatching { manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE) }
            }
        }
        setBrightness(context, profile.brightness)
    }

    fun restore(context: Context) {
        val prefs = context.getSharedPreferences(SESSION, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("saved", false)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (runCatching { manager.isNotificationPolicyAccessGranted }.getOrDefault(false)) {
            runCatching {
                manager.setInterruptionFilter(
                    prefs.getInt("dnd", NotificationManager.INTERRUPTION_FILTER_ALL)
                )
            }
        }
        if (Settings.System.canWrite(context)) {
            val brightness = prefs.getInt("brightness", -1)
            if (brightness >= 0) {
                runCatching {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        prefs.getInt("brightnessMode", Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                    )
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.ACCELEROMETER_ROTATION,
                        prefs.getInt("autoRotate", 1)
                    )
                }
            }
        }
        prefs.edit().clear().apply()
    }

    fun toggleDnd(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!runCatching { manager.isNotificationPolicyAccessGranted }.getOrDefault(false)) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return false
        }
        val next = if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
            NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            NotificationManager.INTERRUPTION_FILTER_NONE
        }
        return runCatching {
            manager.setInterruptionFilter(next)
            true
        }.getOrDefault(false)
    }

    fun setBrightness(context: Context, fraction: Float): Boolean {
        if (!Settings.System.canWrite(context)) return false
        val value = (fraction.coerceIn(0.05f, 1f) * 255f).toInt()
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        }.getOrDefault(false)
    }

    fun toggleAutoRotate(context: Context): Boolean {
        if (!Settings.System.canWrite(context)) {
            requestWriteSettings(context)
            return false
        }
        return runCatching {
            val current = Settings.System.getInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (current == 1) 0 else 1
            )
        }.getOrDefault(false)
    }

    fun requestWriteSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val value = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return value == AppOpsManager.MODE_ALLOWED
    }

    fun hasNotificationListenerAccess(context: Context): Boolean {
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        }.getOrDefault("")
        val component = ComponentName(context, GameNotificationListenerService::class.java).flattenToString()
        return enabled.contains(component, ignoreCase = true)
    }
}
