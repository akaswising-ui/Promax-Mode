package com.promax.mode.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.promax.mode.model.BoosterMode
import com.promax.mode.system.BoosterEngine
import com.promax.mode.system.DeviceCompatibility
import com.promax.mode.system.TelemetryReader
import com.promax.mode.data.SessionTracker
import java.util.concurrent.Executors

class OverlayForegroundService : Service() {
    companion object {
        const val EXTRA_PACKAGE = "target_package"
        const val EXTRA_INTERVAL = "hud_interval"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_SHOW_OVERLAY = "show_overlay"
        const val EXTRA_MODE = "game_mode"
        const val ACTION_END_SESSION = "com.promax.mode.action.END_SESSION"
        private const val CHANNEL_ID = "game_space_hud"
        private const val NOTIFICATION_ID = 7301
    }

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var windowManager: WindowManager
    private var handleView: TextView? = null
    private var sidebar: View? = null
    private var metricsView: TextView? = null
    private var bulletView: TextView? = null
    private var modeView: TextView? = null
    private val modeButtons = linkedMapOf<BoosterMode, TextView>()
    private var brightnessLocked = false
    private var originalBrightnessMode = -1
    private var lockView: View? = null
    private var filterView: View? = null
    private var targetPackage = ""
    private var sessionMode = BoosterMode.BALANCED
    private var showOverlayRequested = true
    private var bulletEnabled = false
    private var filterMode = 0
    private var interval = 2000L
    private var lastSeen = System.currentTimeMillis()
    private var lastEventQueryEnd = 0L
    private var lastForegroundPackage = ""
    private var workerBusy = false
    private var stopped = false
    private val usedTools = linkedSetOf<String>()

    private val updateTask = object : Runnable {
        override fun run() {
            if (stopped || workerBusy) return
            workerBusy = true
            worker.execute {
                val snapshot = runCatching { TelemetryReader.read(this@OverlayForegroundService) }.getOrNull()
                val shouldStop = runCatching { shouldEndSession() }.getOrDefault(false)
                val bullet = readLatestBullet()
                handler.post {
                    workerBusy = false
                    if (stopped) return@post
                    if (snapshot != null) renderMetrics(snapshot)
                    renderBullet(bullet)
                    if (shouldStop) {
                        stopSession()
                    } else {
                        handler.postDelayed(this, interval)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Game Assistant", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Active game session and sidebar controls."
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

        val startedAt = getSharedPreferences("active_game_session", MODE_PRIVATE)
            .getLong("started", System.currentTimeMillis())
        lastEventQueryEnd = (startedAt - 1000L).coerceAtLeast(0L)
        lastForegroundPackage = ""
        interval = (intent?.getLongExtra(EXTRA_INTERVAL, 2000L) ?: 2000L).coerceIn(1000L, 5000L)
        showOverlayRequested = intent?.getBooleanExtra(EXTRA_SHOW_OVERLAY, true) ?: true
        sessionMode = runCatching {
            BoosterMode.valueOf(intent?.getStringExtra(EXTRA_MODE) ?: "BALANCED")
        }.getOrDefault(BoosterMode.BALANCED)
        stopped = false

        val endIntent = Intent(this, OverlayForegroundService::class.java).setAction(ACTION_END_SESSION)
        val endPending = PendingIntent.getService(
            this,
            NOTIFICATION_ID,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val compatibility = DeviceCompatibility.inspect(this)
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Game Assistant session active")
            .setContentText("${compatibility.deviceLabel} • Open sidebar or tap End session to restore settings.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setContentIntent(endPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End session", endPending)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (showOverlayRequested && compatibility.overlayPermissionGranted) {
            showEdgeGrip()
        } else if (showOverlayRequested) {
            Toast.makeText(this, "Allow Display over other apps for ${compatibility.deviceLabel} to use the in-game sidebar.", Toast.LENGTH_LONG).show()
        }

        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int, radiusDp: Int = 16) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun text(
        value: String,
        size: Float,
        color: Int = Color.WHITE,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun showEdgeGrip() {
        if (handleView != null) return
        val grip = text("‹", 18f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(0xB828D8CF.toInt(), 12)
            alpha = 0.92f
            var downX = 0f
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (downX - event.rawX > dp(12)) openSidebar() else toggleSidebar()
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
        }
        val params = WindowManager.LayoutParams(
            dp(14),
            dp(96),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.RIGHT
            x = 0
            y = dp(105)
        }
        try {
            windowManager.addView(grip, params)
            handleView = grip
        } catch (_: SecurityException) {
            Toast.makeText(this, "Overlay permission is needed for Game Assistant.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Game Assistant grip could not be displayed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleSidebar() {
        if (sidebar?.visibility == View.VISIBLE) sidebar?.visibility = View.GONE else openSidebar()
    }

    private fun openSidebar() {
        if (sidebar != null) {
            sidebar?.visibility = View.VISIBLE
            return
        }

        modeButtons.clear()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(0xE80B0F19.toInt(), 24)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = text("GAME ASSISTANT", 13f, Color.rgb(64, 235, 217), true)
        heading.layoutParams = LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f)
        header.addView(heading)
        header.addView(text("LIVE SESSION", 8f, 0xFF9DB7C9.toInt(), true))
        header.addView(text("×", 23f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { sidebar?.visibility = View.GONE }
        })
        root.addView(header)

        val subheading = text("SYSTEM MONITOR  •  " + targetPackage, 8f, 0xFF8DA4BB.toInt())
        root.addView(subheading)

        val panels = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(5), 0, dp(5))
        }

        val metricsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(8), dp(7), dp(8))
            background = rounded(0xD91B2B3D.toInt(), 15)
        }
        metricsPanel.addView(text("DEVICE METRICS", 9f, 0xFF67E8DF.toInt(), true))
        metricsView = text(
            "CPU LOAD    —\nGPU LOAD   —\nGAME FPS  —\nRAM             —\nBATTERY     —\nNETWORK   —",
            10f,
            Color.WHITE,
            true
        ).apply {
            setPadding(dp(3), dp(8), dp(3), dp(6))
            setLineSpacing(dp(5).toFloat(), 1f)
        }
        metricsPanel.addView(metricsView)
        panels.addView(metricsPanel, LinearLayout.LayoutParams(0, dp(174), 1.18f))

        val modePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rounded(0xD91B2B3D.toInt(), 15)
        }
        modePanel.addView(text("PERFORMANCE", 9f, 0xFF67E8DF.toInt(), true))
        modeView = text("ACTIVE  •  " + modeTitle(), 8f, 0xFFB7C8D9.toInt(), true).apply {
            setPadding(dp(2), dp(6), dp(2), dp(8))
        }
        modePanel.addView(modeView)
        addModeButton(modePanel, "LOW POWER", BoosterMode.BATTERY_SAVER)
        addModeButton(modePanel, "BALANCED", BoosterMode.BALANCED)
        addModeButton(modePanel, "PRO GAMER", BoosterMode.PERFORMANCE)
        panels.addView(
            modePanel,
            LinearLayout.LayoutParams(0, dp(174), 0.92f).apply { leftMargin = dp(7) }
        )
        root.addView(panels)

        root.addView(text("BRIGHTNESS CONTROL", 9f, 0xFF9FB4CC.toInt(), true))
        val seek = SeekBar(this).apply {
            max = 255
            progress = runCatching {
                Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 190)
            }.getOrDefault(190)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    if (!Settings.System.canWrite(this@OverlayForegroundService)) {
                        BoosterEngine.requestWriteSettings(this@OverlayForegroundService)
                    } else {
                        BoosterEngine.setBrightness(this@OverlayForegroundService, value / 255f)
                        usedTools.add("BRIGHTNESS")
                    }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        }
        root.addView(seek)

        root.addView(text("QUICK TOOLS", 9f, 0xFF9FB4CC.toInt(), true))
        addTileRow(root, listOf(
            "BLOCK ALERTS" to {
                usedTools.add("DND")
                if (!BoosterEngine.toggleDnd(this)) {
                    showToast("Grant Notification Policy access to control Do Not Disturb.")
                }
            },
            "SCREENSHOT" to {
                usedTools.add("SCREENSHOT")
                openCapture("screenshot")
            }
        ))
        addTileRow(root, listOf(
            "RECORD SCREEN" to {
                usedTools.add("SCREEN_RECORDING")
                openCapture("record")
            },
            "TOUCH GUARD" to {
                usedTools.add("TOUCH_LOCK")
                toggleTouchLock()
            }
        ))
        addTileRow(root, listOf(
            "BRIGHTNESS LOCK" to {
                usedTools.add("BRIGHTNESS_LOCK")
                toggleBrightnessLock()
            },
            "CALL RULES" to {
                showToast("Call rejection needs dialer/OEM privileges. DND only silences calls according to Android call rules.")
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        ))
        addTileRow(root, listOf(
            "ROTATION" to {
                usedTools.add("ROTATION")
                if (!BoosterEngine.toggleAutoRotate(this)) {
                    showToast("Allow Modify system settings to control auto-rotation.")
                }
            },
            "GAME FILTER" to {
                usedTools.add("GAME_FILTER")
                cycleFilter()
            }
        ))
        addTileRow(root, listOf(
            "MUSIC PREV" to {
                usedTools.add("MUSIC_PREVIOUS")
                dispatchMediaAction(MediaAction.PREVIOUS)
            },
            "MUSIC PLAY" to {
                usedTools.add("MUSIC_PLAY_PAUSE")
                dispatchMediaAction(MediaAction.PLAY_PAUSE)
            }
        ))
        addTileRow(root, listOf(
            "MUSIC NEXT" to {
                usedTools.add("MUSIC_NEXT")
                dispatchMediaAction(MediaAction.NEXT)
            },
            "BULLET MSG" to {
                bulletEnabled = !bulletEnabled
                GameNotificationListenerService.setBulletEnabled(this, bulletEnabled)
                usedTools.add("BULLET_NOTIFICATIONS")
                if (bulletEnabled && !BoosterEngine.hasNotificationListenerAccess(this)) {
                    openNotificationAccessSettings()
                }
                renderBullet(readLatestBullet())
            }
        ))

        bulletView = text("Bullet notifications are off.", 9f, 0xFFADC0D5.toInt())
        bulletView?.background = rounded(0xFF17263A.toInt(), 10)
        root.addView(bulletView)

        root.addView(
            text(
                "CPU/GPU clocks and external-game FPS are not exposed by normal Android APIs. Call rejection and OEM touch optimisation also require system or dialer privileges.",
                8f,
                0xFFFFC777.toInt()
            )
        )

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        val maxHeight = (resources.displayMetrics.heightPixels - dp(28)).coerceAtLeast(dp(250))
        val panelWidth = dp(350).coerceAtMost(resources.displayMetrics.widthPixels - dp(12))
        val params = WindowManager.LayoutParams(
            panelWidth,
            maxHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.RIGHT
            x = 0
            y = dp(14)
        }

        try {
            windowManager.addView(scroll, params)
            sidebar = scroll
        } catch (_: SecurityException) {
            showToast("Display over other apps permission is required.")
        } catch (_: Exception) {
            showToast("The Game Assistant sidebar could not be opened.")
        }
    }

    private fun addModeButton(parent: LinearLayout, label: String, mode: BoosterMode) {
        val button = text(label, 8f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(
                if (sessionMode == mode) 0xFF087D78.toInt() else 0xFF263B51.toInt(),
                10
            )
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(39)
            )
            params.bottomMargin = dp(6)
            layoutParams = params
            setOnClickListener { selectMode(mode) }
        }
        modeButtons[mode] = button
        parent.addView(button)
    }

    private fun selectMode(mode: BoosterMode) {
        sessionMode = mode
        interval = when (sessionMode) {
            BoosterMode.PERFORMANCE -> 1000L
            BoosterMode.BALANCED -> 2000L
            BoosterMode.BATTERY_SAVER -> 5000L
        }
        modeView?.text = "ACTIVE  •  " + modeTitle()
        modeButtons.forEach { (buttonMode, button) ->
            button.background = rounded(
                if (buttonMode == sessionMode) 0xFF087D78.toInt() else 0xFF263B51.toInt(),
                10
            )
        }
        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
        showToast(modeTitle() + " selected • HUD sampling profile")
    }

    private fun toggleBrightnessLock() {
        if (!Settings.System.canWrite(this)) {
            BoosterEngine.requestWriteSettings(this)
            showToast("Allow Modify system settings, then enable Brightness Lock again.")
            return
        }
        if (!brightnessLocked) {
            originalBrightnessMode = runCatching {
                Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
            }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            val changed = runCatching {
                Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }.getOrDefault(false)
            if (!changed) {
                showToast("Android did not allow manual brightness mode.")
                return
            }
            brightnessLocked = true
            showToast("Auto brightness disabled for this game session.")
        } else {
            restoreBrightnessLock()
            showToast("Original brightness mode restored.")
        }
    }

    private fun restoreBrightnessLock() {
        if (!brightnessLocked) return
        if (Settings.System.canWrite(this) && originalBrightnessMode >= 0) {
            runCatching {
                Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    originalBrightnessMode
                )
            }
        }
        brightnessLocked = false
        originalBrightnessMode = -1
    }

    private fun addTileRow(parent: LinearLayout, tiles: List<Pair<String, () -> Unit>>) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tiles.forEach { item ->
            val tile = text(item.first, 9f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                background = rounded(0xFF243A54.toInt(), 12)
                setOnClickListener { item.second.invoke() }
                val layout = LinearLayout.LayoutParams(0, dp(52), 1f)
                layout.setMargins(dp(3), dp(3), dp(3), dp(3))
                layoutParams = layout
            }
            row.addView(tile)
        }
        parent.addView(row)
    }

    private fun modeTitle(): String = when (sessionMode) {
        BoosterMode.PERFORMANCE -> "PRO GAMER"
        BoosterMode.BALANCED -> "BALANCED"
        BoosterMode.BATTERY_SAVER -> "POWER SAVING"
    }

    private fun cycleMode() {
        val next = when (sessionMode) {
            BoosterMode.PERFORMANCE -> BoosterMode.BALANCED
            BoosterMode.BALANCED -> BoosterMode.BATTERY_SAVER
            BoosterMode.BATTERY_SAVER -> BoosterMode.PERFORMANCE
        }
        selectMode(next)
    }

    private fun renderMetrics(value: com.promax.mode.system.DeviceSnapshot) {
        val temp = value.batteryTemperatureC?.let { String.format("%.1f°C", it) } ?: "—"
        val battery = if (value.batteryPercent >= 0) value.batteryPercent.toString() + "%" else "—"
        val usedRam = value.usedRamMb / 1024f
        val totalRam = value.totalRamMb / 1024f
        metricsView?.text =
            "CPU LOAD     —" +
                "\nGPU LOAD    —" +
                "\nGAME FPS   —" +
                "\nRAM        " + String.format("%.1f/%.1f GB", usedRam, totalRam) +
                "\nBATTERY   " + battery + "  " + temp + (if (value.charging) " ⚡" else "") +
                "\nNETWORK  " + value.network
    }

    private data class BulletMessage(val title: String, val body: String)

    private fun readLatestBullet(): BulletMessage? {
        if (!bulletEnabled || !BoosterEngine.hasNotificationListenerAccess(this)) return null
        val preferences = getSharedPreferences(GameNotificationListenerService.PREFS, MODE_PRIVATE)
        val time = preferences.getLong(GameNotificationListenerService.KEY_TIME, 0L)
        if (time <= 0L || System.currentTimeMillis() - time > 20000L) return null
        return BulletMessage(
            preferences.getString(GameNotificationListenerService.KEY_TITLE, "").orEmpty(),
            preferences.getString(GameNotificationListenerService.KEY_BODY, "").orEmpty()
        )
    }

    private fun renderBullet(message: BulletMessage?) {
        bulletView?.text = when {
            !bulletEnabled -> "Bullet notifications are off."
            !BoosterEngine.hasNotificationListenerAccess(this) -> "Enable Notification Access to show message previews."
            message == null -> "No recent messages."
            else -> (message.title + "\n" + message.body).trim().take(220)
        }
    }

    private fun openNotificationAccessSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { showToast("Open Android Settings > Notification access.") }
    }

    private fun dispatchMediaAction(action: MediaAction) {
        if (!BoosterEngine.hasNotificationListenerAccess(this)) {
            showToast("Enable Notification Access for media controls.")
            openNotificationAccessSettings()
            return
        }
        val sessions = runCatching {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager.getActiveSessions(ComponentName(this, GameNotificationListenerService::class.java))
        }.getOrDefault(emptyList<MediaController>())
        val controller = sessions.firstOrNull()
        if (controller == null) {
            showToast("No active media session was found.")
            return
        }
        runCatching {
            when (action) {
                MediaAction.PREVIOUS -> controller.transportControls.skipToPrevious()
                MediaAction.PLAY_PAUSE -> {
                    val playing = controller.playbackState?.state ==
                        android.media.session.PlaybackState.STATE_PLAYING
                    if (playing) controller.transportControls.pause() else controller.transportControls.play()
                }
                MediaAction.NEXT -> controller.transportControls.skipToNext()
            }
        }.onFailure { showToast("The current media app does not expose this control.") }
    }

    private enum class MediaAction { PREVIOUS, PLAY_PAUSE, NEXT }

    private fun cycleFilter() {
        filterMode = (filterMode + 1) % 4
        removeFilterOverlay()
        if (filterMode == 0) {
            showToast("Game filter: Off")
            return
        }
        val color = when (filterMode) {
            1 -> 0x1800CFFF
            2 -> 0x18FFB347
            else -> 0x24000000
        }.toInt()
        val tint = View(this).apply { setBackgroundColor(color) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        try {
            windowManager.addView(tint, params)
            filterView = tint
            showToast(
                when (filterMode) {
                    1 -> "Game filter: Cool"
                    2 -> "Game filter: Warm"
                    else -> "Game filter: Night dim"
                }
            )
        } catch (_: Exception) {
            filterMode = 0
            showToast("Game filter overlay is unavailable on this screen.")
        }
    }

    private fun removeFilterOverlay() {
        runCatching { filterView?.let { windowManager.removeView(it) } }
        filterView = null
    }

    private fun vibrateTest() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(45L)
                }
            }
        }
    }

    private fun toggleTouchLock() {
        if (lockView != null) {
            runCatching { windowManager.removeView(lockView) }
            lockView = null
            return
        }
        val unlock = TextView(this).apply {
            text = "TOUCH LOCKED\nTap here to unlock"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = rounded(0xCC07101D.toInt(), 0)
            setOnClickListener {
                runCatching { windowManager.removeView(this) }
                lockView = null
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        runCatching {
            windowManager.addView(unlock, params)
            lockView = unlock
        }.onFailure { showToast("Touch lock could not be enabled.") }
    }

    private fun openCapture(mode: String) {
        val capture = Intent(this, ScreenCaptureActivity::class.java)
            .putExtra("capture_mode", mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(capture) }
            .onFailure { showToast("Could not open Android screen-capture consent.") }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun shouldEndSession(): Boolean {
        if (targetPackage.isBlank() || !BoosterEngine.hasUsageAccess(this)) return false
        val usage = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val start = lastEventQueryEnd.coerceAtLeast(0L).coerceAtMost(now)
        val events = usage.queryEvents(start, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val foreground = if (Build.VERSION.SDK_INT >= 29) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (foreground) lastForegroundPackage = event.packageName.orEmpty()
        }
        lastEventQueryEnd = now
        if (lastForegroundPackage == targetPackage) lastSeen = now
        val started = getSharedPreferences("active_game_session", MODE_PRIVATE)
            .getLong("started", now)
        return now - started > 15000L && now - lastSeen > 20000L
    }

    private fun stopSession() {
        if (stopped) return
        stopped = true
        handler.removeCallbacks(updateTask)
        restoreBrightnessLock()
        BoosterEngine.restore(this)
        SessionTracker.finish(this, usedTools.joinToString(","))
        bulletEnabled = false
        GameNotificationListenerService.setBulletEnabled(this, false)
        removeFilterOverlay()
        runCatching { lockView?.let { windowManager.removeView(it) } }
        runCatching { sidebar?.let { windowManager.removeView(it) } }
        runCatching { handleView?.let { windowManager.removeView(it) } }
        lockView = null
        sidebar = null
        handleView = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        worker.shutdownNow()
        if (!stopped) {
            restoreBrightnessLock()
            BoosterEngine.restore(this)
            SessionTracker.finish(this, usedTools.joinToString(","))
        }
        bulletEnabled = false
        GameNotificationListenerService.setBulletEnabled(this, false)
        removeFilterOverlay()
        runCatching { lockView?.let { windowManager.removeView(it) } }
        runCatching { sidebar?.let { windowManager.removeView(it) } }
        runCatching { handleView?.let { windowManager.removeView(it) } }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
