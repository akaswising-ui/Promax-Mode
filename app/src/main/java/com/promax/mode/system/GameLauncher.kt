package com.promax.mode.system

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.promax.mode.data.SessionTracker
import com.promax.mode.model.GameInfo
import com.promax.mode.model.GameProfile
import com.promax.mode.service.OverlayForegroundService

object GameLauncher {
    fun launch(
        activity: Activity,
        game: GameInfo,
        profile: GameProfile,
        overlayEnabled: Boolean
    ): Boolean {
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(game.packageName)
        if (launchIntent == null) {
            Toast.makeText(activity, "This app has no launch activity.", Toast.LENGTH_SHORT).show()
            return false
        }

        BoosterEngine.prepare(activity, game.packageName, profile)
        val sessionId = SessionTracker.begin(activity, game.packageName, profile.mode.name)
        val service = Intent(activity, OverlayForegroundService::class.java)
            .putExtra(OverlayForegroundService.EXTRA_PACKAGE, game.packageName)
            .putExtra(OverlayForegroundService.EXTRA_INTERVAL, profile.hudIntervalMs)
            .putExtra(OverlayForegroundService.EXTRA_SESSION_ID, sessionId)
            .putExtra(OverlayForegroundService.EXTRA_MODE, profile.mode.name)
            .putExtra(OverlayForegroundService.EXTRA_SHOW_OVERLAY, overlayEnabled)

        try {
            ContextCompat.startForegroundService(activity, service)
            if (overlayEnabled && !Settings.canDrawOverlays(activity)) {
                Toast.makeText(
                    activity,
                    "HUD permission is missing. The session will still run; enable Display over other apps for the floating panel.",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (_: Exception) {
            SessionTracker.finish(activity, "SERVICE_START_FAILED")
            BoosterEngine.restore(activity)
            Toast.makeText(
                activity,
                "Game monitoring could not start. Brightness and DND were restored.",
                Toast.LENGTH_LONG
            ).show()
        }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            activity.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            SessionTracker.finish(activity, "GAME_LAUNCH_FAILED")
            BoosterEngine.restore(activity)
            Toast.makeText(activity, "The selected game could not be opened.", Toast.LENGTH_LONG).show()
            false
        }
    }
}
