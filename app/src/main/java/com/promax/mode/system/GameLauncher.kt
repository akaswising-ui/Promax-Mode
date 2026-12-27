package com.promax.mode.system
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import com.promax.mode.data.ProfileStore
import com.promax.mode.model.GameInfo
import com.promax.mode.service.OverlayForegroundService

object GameLauncher {
    fun launch(activity: Activity, game: GameInfo, store: ProfileStore): Boolean {
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(game.packageName)
        if (launchIntent == null) {
            Toast.makeText(activity, "This app has no launch activity.", Toast.LENGTH_SHORT).show()
            return false
        }
        val profile = store.getProfile(game.packageName)
        BoosterEngine.prepare(activity, game.packageName, profile)
        if (Settings.canDrawOverlays(activity)) {
            val service = Intent(activity, OverlayForegroundService::class.java)
                .putExtra(OverlayForegroundService.EXTRA_PACKAGE, game.packageName)
                .putExtra(OverlayForegroundService.EXTRA_INTERVAL, profile.hudIntervalMs)
            runCatching { activity.startForegroundService(service) }
                .onFailure { Toast.makeText(activity, "HUD could not start. Check overlay access.", Toast.LENGTH_LONG).show() }
        } else Toast.makeText(activity, "Grant Display over other apps to enable HUD.", Toast.LENGTH_LONG).show()
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(launchIntent)
        return true
    }
}
