package com.promax.mode.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Runtime capability detection for Android devices from different OEMs.
 *
 * This deliberately detects public Android capabilities instead of relying on
 * private OEM APIs. OEM-specific labels are informational only; permissions
 * and feature availability are always checked at runtime.
 */
data class DeviceCompatibility(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val isLowRamDevice: Boolean,
    val primaryAbi: String,
    val overlayPermissionGranted: Boolean,
    val usageAccessGranted: Boolean,
    val writeSettingsGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val notificationListenerGranted: Boolean
) {
    val deviceLabel: String
        get() = listOf(manufacturer, model).filter { it.isNotBlank() }
            .joinToString(" ").ifBlank { "Android device" }

    val supportedCapabilities: List<String>
        get() = buildList {
            if (overlayPermissionGranted) add("Floating overlay")
            if (usageAccessGranted) add("Game/app detection")
            if (writeSettingsGranted) add("Brightness and system settings")
            if (batteryOptimizationIgnored) add("Background execution exemption")
            if (notificationListenerGranted) add("Notification filtering")
        }

    val missingCapabilities: List<String>
        get() = buildList {
            if (!overlayPermissionGranted) add("Display over other apps")
            if (!usageAccessGranted) add("Usage access")
            if (!writeSettingsGranted) add("Modify system settings")
            if (!batteryOptimizationIgnored) add("Battery optimization exemption")
            if (!notificationListenerGranted) add("Notification access")
        }

    companion object {
        fun inspect(context: Context): DeviceCompatibility {
            val appContext = context.applicationContext
            val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val usageGranted = runCatching { hasUsageAccess(appContext) }.getOrDefault(false)
            val listenerGranted = runCatching { hasNotificationListenerAccess(appContext) }
                .getOrDefault(false)

            return DeviceCompatibility(
                manufacturer = Build.MANUFACTURER.orEmpty().trim().ifBlank { "Unknown" },
                model = Build.MODEL.orEmpty().trim().ifBlank { "Android" },
                androidRelease = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                isLowRamDevice = runCatching { activityManager.isLowRamDevice }.getOrDefault(false),
                primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                overlayPermissionGranted = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(appContext)
                    else true
                }.getOrDefault(false),
                usageAccessGranted = usageGranted,
                writeSettingsGranted = runCatching {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(appContext)
                }.getOrDefault(false),
                batteryOptimizationIgnored = runCatching {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                        powerManager.isIgnoringBatteryOptimizations(appContext.packageName)
                }.getOrDefault(true),
                notificationListenerGranted = listenerGranted
            )
        }

        private fun hasUsageAccess(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            return mode == android.app.AppOpsManager.MODE_ALLOWED
        }

        private fun hasNotificationListenerAccess(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return enabled.contains(context.packageName, ignoreCase = true)
        }

        fun openOverlaySettings(context: Context) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openUsageAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openWriteSettings(context: Context) {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openNotificationListenerSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openBatterySettings(context: Context) {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}
