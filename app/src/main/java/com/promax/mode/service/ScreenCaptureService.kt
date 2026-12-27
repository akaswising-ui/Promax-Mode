package com.promax.mode.service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        const val EXTRA_MODE = "projection_mode"
        private const val CHANNEL = "game_space_capture"
        private const val ID = 7302
        private const val ACTION_STOP = "com.promax.mode.STOP_CAPTURE"
    }
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var reader: ImageReader? = null
    private var stopping = false
    private val handler = Handler(Looper.getMainLooper())
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { if (!stopping) stopCapture() }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopCapture(); return START_NOT_STICKY }
        createChannel()
        val notice = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(ID, notice)
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
            else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra(EXTRA_RESULT_DATA)
            }
        if (code != android.app.Activity.RESULT_OK || data == null) { stopCapture(); return START_NOT_STICKY }
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = runCatching { manager.getMediaProjection(code, data) }.getOrNull()
        if (projection == null) { stopCapture(); return START_NOT_STICKY }
        projection?.registerCallback(projectionCallback, handler)
        if (intent?.getStringExtra(EXTRA_MODE) == "screenshot") startScreenshot() else startRecording()
        return START_NOT_STICKY
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Game Space capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }
    private fun buildNotification(): Notification {
        val stop = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val pending = PendingIntent.getService(this, ID, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setContentTitle("Game Space screen capture")
            .setContentText("Use Stop to finish recording.").setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true).addAction(Notification.Action.Builder(null, "Stop", pending).build()).build()
    }
    private fun folder(video: Boolean): File {
        val kind = if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        return File(getExternalFilesDir(kind) ?: filesDir, "GameSpace").apply { mkdirs() }
    }
    private fun startScreenshot() {
        val dm = resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = imageReader
        imageReader.setOnImageAvailableListener({ source ->
            val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val paddedWidth = width + (rowStride - pixelStride * width) / pixelStride
                val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
                val file = File(folder(false), "GameSpace_" + System.currentTimeMillis() + ".jpg")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                padded.recycle()
                bitmap.recycle()
                Toast.makeText(this, "Screenshot saved in " + file.parent, Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Log.e("GameSpaceCapture", "Screenshot failed", error)
            } finally { image.close() }
            stopCapture()
        }, handler)
        display = projection?.createVirtualDisplay("GameSpaceScreenshot", width, height, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.surface, null, handler)
        handler.postDelayed({
            if (!stopping && reader != null) {
                Toast.makeText(this, "Screenshot timed out. Try again.", Toast.LENGTH_SHORT).show()
                stopCapture()
            }
        }, 5000L)
    }
    private fun startRecording() {
        val dm = resources.displayMetrics
        val width = (dm.widthPixels / 2) * 2
        val height = (dm.heightPixels / 2) * 2
        val file = File(folder(true), "GameSpace_" + System.currentTimeMillis() + ".mp4")
        val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder = media
        try {
            media.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            media.setVideoSize(width, height)
            media.setVideoFrameRate(30)
            media.setVideoEncodingBitRate(5_000_000)
            media.setOutputFile(file.absolutePath)
            media.prepare()
            display = projection?.createVirtualDisplay("GameSpaceRecorder", width, height, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, media.surface, null, handler)
            media.start()
            Toast.makeText(this, "Recording started. Stop it from the notification.", Toast.LENGTH_LONG).show()
        } catch (error: Exception) {
            Log.e("GameSpaceCapture", "Recording failed", error)
            stopCapture()
            Toast.makeText(this, "Recording failed: " + error.message, Toast.LENGTH_LONG).show()
        }
    }
    private fun stopCapture() {
        if (stopping) return
        stopping = true
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { display?.release() }
        display = null
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { reader?.close() }
        reader = null
        runCatching { projection?.unregisterCallback(projectionCallback) }
        runCatching { projection?.stop() }
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() { stopCapture(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
