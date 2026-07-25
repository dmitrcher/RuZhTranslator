package com.example.ruzhtranslator.service.capture

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.ruzhtranslator.RuZhApplication
import com.example.ruzhtranslator.core.util.AppLogger
import com.example.ruzhtranslator.engine.capture.MediaProjectionScreenshotter
import com.example.ruzhtranslator.service.overlay.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScreenCaptureService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var mediaProjection: MediaProjection? = null
    private var overlayController: OverlayController? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            AppLogger.i("ScreenCaptureService", "MediaProjection.Callback.onStop вызван")
            mainHandler.post {
                stopForegroundAndService()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    try {
                        startForegroundNotification()
                        initMediaProjection(resultCode, resultData)
                        if (Settings.canDrawOverlays(this)) {
                            initOverlay()
                        } else {
                            AppLogger.w("ScreenCaptureService", "Отображение поверх других окон не разрешено в системных настройках")
                        }
                    } catch (e: Exception) {
                        AppLogger.e("ScreenCaptureService", "Ошибка старта службы захвата экрана: ${e.message}", e)
                        stopForegroundAndService()
                    }
                } else {
                    AppLogger.w("ScreenCaptureService", "Пользователь отменил диалог разрешения MediaProjection")
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                stopForegroundAndService()
            }
        }

        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "ruzh_screen_translation_channel"
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Экранный переводчик RuZh",
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP }
        val pendingStop = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("RuZh Переводчик")
            .setContentText("Экранный переводчик активен")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Остановить", pendingStop)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initMediaProjection(resultCode: Int, resultData: Intent) {
        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mpManager.getMediaProjection(resultCode, resultData) ?: run {
            AppLogger.e("ScreenCaptureService", "MediaProjectionManager вернул null")
            stopForegroundAndService()
            return
        }
        this.mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val metrics = resources.displayMetrics
        val screenshotter = MediaProjectionScreenshotter(
            context = this,
            mediaProjection = projection,
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            densityDpi = metrics.densityDpi
        )

        val app = application as RuZhApplication
        app.appContainer.screenTranslationCoordinator.setScreenshotter(screenshotter)
        app.appContainer.screenTranslationCoordinator.onCaptureStarted()
        AppLogger.i("ScreenCaptureService", "MediaProjection успешно инициализирован, isCapturing = true")
    }

    private fun initOverlay() {
        val app = application as RuZhApplication
        val overlay = OverlayController(this) {
            serviceScope.launch {
                app.appContainer.screenTranslationCoordinator.translateScreen()
            }
        }
        this.overlayController = overlay
        overlay.showBubble()
        app.appContainer.screenTranslationCoordinator.setOverlayController(overlay)
    }

    private fun stopForegroundAndService() {
        val app = application as RuZhApplication
        app.appContainer.screenTranslationCoordinator.stop()
        overlayController?.hideBubble()
        overlayController?.clearOverlay()
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {}
        mediaProjection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopForegroundAndService()
    }

    companion object {
        const val ACTION_START = "com.example.ruzhtranslator.action.START_CAPTURE"
        const val ACTION_STOP = "com.example.ruzhtranslator.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "EXTRA_RESULT_DATA"
        private const val NOTIFICATION_ID = 9001
    }
}
