package com.promax.mode.service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.promax.mode.system.BoosterEngine
import com.promax.mode.system.TelemetryReader
import com.promax.mode.data.SessionTracker

class OverlayForegroundService : Service() {
    companion object {
        const val EXTRA_PACKAGE = "target_package"
        const val EXTRA_INTERVAL = "hud_interval"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_SHOW_OVERLAY = "show_overlay"
        const val ACTION_END_SESSION = "com.promax.mode.action.END_SESSION"
        private const val CHANNEL_ID = "game_space_hud"
        private const val NOTIFICATION_ID = 7301
    }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var handle: TextView? = null
    private var panel: LinearLayout? = null
    private var metrics: TextView? = null
    private var lockView: View? = null
    private var targetPackage = ""
    private var showOverlayRequested = true
    private val usedTools = linkedSetOf<String>()
    private var interval = 2000L
    private var lastSeen = System.currentTimeMillis()
    private var lastEventQueryEnd = 0L
    private var lastForegroundPackage = ""
    private var stopped = false
    private val updateTask = object : Runnable {
        override fun run() {
            if (stopped) return
            updateMetrics()
            checkGameExit()
            handler.postDelayed(this, interval)
        }
    }
    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Game HUD", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Visible while a Game Space session is active."
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END_SESSION) {
            stopSession()
            return START_NOT_STICKY
        }
        targetPackage = intent?.getStringExtra(EXTRA_PACKAGE)
            ?: getSharedPreferences("active_game_session", MODE_PRIVATE).getString("package", "").orEmpty()
        val sessionStartedAt = getSharedPreferences("active_game_session", MODE_PRIVATE)
            .getLong("started", System.currentTimeMillis())
        lastEventQueryEnd = (sessionStartedAt - 1000L).coerceAtLeast(0L)
        lastForegroundPackage = ""
        interval = (intent?.getLongExtra(EXTRA_INTERVAL, 2000L) ?: 2000L).coerceIn(1000L, 5000L)
        showOverlayRequested = intent?.getBooleanExtra(EXTRA_SHOW_OVERLAY, true) ?: true
        val endSessionIntent = Intent(this, OverlayForegroundService::class.java)
            .setAction(ACTION_END_SESSION)
        val endSessionPendingIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID,
            endSessionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notice = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Game Space session active")
            .setContentText("Tap End session to restore your normal settings.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setContentIntent(endSessionPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End session", endSessionPendingIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIFICATION_ID, notice)
        if (showOverlayRequested && Settings.canDrawOverlays(this)) {
            showOverlay()
        }
        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
        return START_NOT_STICKY
    }
    private fun bg(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
    }
    private fun makeText(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setPadding(16, 10, 16, 10)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun showOverlay() {
        if (handle != null) return
        val mini = makeText("GS", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = bg(Color.rgb(0, 190, 195), 50f)
            setOnClickListener { panel?.let { it.visibility = if (it.visibility == View.VISIBLE) View.GONE else View.VISIBLE } }
        }
        val miniParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 10; y = 220 }
        try { wm.addView(mini, miniParams); handle = mini }
        catch (_: Exception) { stopSession(); return }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(10, 8, 10, 8)
            background = bg(Color.rgb(13, 25, 43), 22f); visibility = View.GONE
        }
        box.addView(makeText("GAME SPACE  •  LIVE HUD", 11f, Color.rgb(70, 231, 232), true))
        metrics = makeText("Reading telemetry…", 11f, Color.WHITE)
        box.addView(metrics)
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(action("DND") { usedTools.add("DND"); BoosterEngine.toggleDnd(this) })
        row1.addView(action("LOCK") { usedTools.add("TOUCH_LOCK"); toggleTouchLock() })
        box.addView(row1)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(action("SHOT") { usedTools.add("SCREENSHOT"); openCapture("screenshot") })
        row2.addView(action("REC") { usedTools.add("SCREEN_RECORDING"); openCapture("record") })
        row2.addView(action("END") { stopSession() })
        box.addView(row2)
        val boxParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 10; y = 275 }
        runCatching { wm.addView(box, boxParams) }.onSuccess { panel = box }
    }
    private fun action(label: String, callback: () -> Unit) = makeText(label, 11f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER; background = bg(Color.rgb(38, 59, 82), 14f)
        setOnClickListener { callback() }
        val p = LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f)
        p.setMargins(4, 4, 4, 4); layoutParams = p
    }
    private fun updateMetrics() {
        val value = TelemetryReader.read(this)
        val temp = value.batteryTemperatureC?.let { String.format("%.1f°C", it) } ?: "—"
        val battery = if (value.batteryPercent >= 0) value.batteryPercent.toString() + "%" else "—"
        metrics?.text = "RAM  " + value.usedRamMb + "/" + value.totalRamMb + " MB" +
            "\nBAT  " + temp + " • " + battery + "\nNET  " + value.network + " • FPS  N/A"
    }
    private fun openCapture(mode: String) {
        val capture = Intent(this, ScreenCaptureActivity::class.java)
            .putExtra("capture_mode", mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(capture) }
            .onFailure { Toast.makeText(this, "Could not open capture permission.", Toast.LENGTH_SHORT).show() }
    }
    private fun toggleTouchLock() {
        if (lockView != null) {
            runCatching { wm.removeView(lockView) }; lockView = null; return
        }
        val unlock = TextView(this).apply {
            text = "TOUCH LOCKED\nTap here to unlock"; textSize = 20f
            setTextColor(Color.WHITE); gravity = Gravity.CENTER; setTypeface(typeface, Typeface.BOLD)
            background = bg(0xCC07101D.toInt(), 0f)
            setOnClickListener { runCatching { wm.removeView(this) }; lockView = null }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        )
        runCatching { wm.addView(unlock, params); lockView = unlock }
            .onFailure { Toast.makeText(this, "Touch lock could not be enabled.", Toast.LENGTH_SHORT).show() }
    }
    private fun checkGameExit() {
        if (targetPackage.isBlank() || !BoosterEngine.hasUsageAccess(this)) return

        val usage = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val queryStart = lastEventQueryEnd.coerceAtLeast(0L).coerceAtMost(now)
        val events = usage.queryEvents(queryStart, now)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val foreground = if (Build.VERSION.SDK_INT >= 29) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (foreground) {
                lastForegroundPackage = event.packageName.orEmpty()
            }
        }

        lastEventQueryEnd = now
        if (lastForegroundPackage == targetPackage) {
            lastSeen = now
        }

        val started = getSharedPreferences("active_game_session", MODE_PRIVATE)
            .getLong("started", now)
        if (now - started > 15000L && now - lastSeen > 20000L) {
            stopSession()
        }
    }

    private fun stopSession() {
        if (stopped) return
        stopped = true; handler.removeCallbacks(updateTask); BoosterEngine.restore(this)
        SessionTracker.finish(this, usedTools.joinToString(","))
        runCatching { lockView?.let { wm.removeView(it) } }
        runCatching { panel?.let { wm.removeView(it) } }
        runCatching { handle?.let { wm.removeView(it) } }
        lockView = null; panel = null; handle = null
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        if (!stopped) {
            BoosterEngine.restore(this)
            SessionTracker.finish(this, usedTools.joinToString(","))
        }
        runCatching { lockView?.let { wm.removeView(it) } }
        runCatching { panel?.let { wm.removeView(it) } }
        runCatching { handle?.let { wm.removeView(it) } }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
