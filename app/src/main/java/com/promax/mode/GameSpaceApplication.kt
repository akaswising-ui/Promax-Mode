package com.promax.mode

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.promax.mode.system.SessionMaintenanceWorker
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class GameSpaceApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        val maintenance = PeriodicWorkRequestBuilder<SessionMaintenanceWorker>(
            24,
            TimeUnit.HOURS
        ).build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            SessionMaintenanceWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            maintenance
        )
    }
}
