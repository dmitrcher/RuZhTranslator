package com.example.ruzhtranslator.feature.screen

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ruzhtranslator.core.util.AppLogger
import com.example.ruzhtranslator.service.capture.ScreenCaptureService

class MediaProjectionPermissionActivity : ComponentActivity() {

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        AppLogger.i("MediaProjectionPermissionActivity", "Результат системного диалога MediaProjection: resultCode=${result.resultCode}")
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            AppLogger.i("MediaProjectionPermissionActivity", "Разрешение на захват экрана получено. Запуск ScreenCaptureService...")
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                AppLogger.i("MediaProjectionPermissionActivity", "Служба ScreenCaptureService успешно вызвана")
            } catch (e: Exception) {
                AppLogger.e("MediaProjectionPermissionActivity", "Ошибка вызова startForegroundService: ${e.message}", e)
            }
        } else {
            AppLogger.w("MediaProjectionPermissionActivity", "Пользователь отменил запрос разрешения на захват экрана")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.i("MediaProjectionPermissionActivity", "Запуск MediaProjectionPermissionActivity onCreate")

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(64, 64, 64, 64)
            gravity = android.view.Gravity.CENTER
            addView(ProgressBar(this@MediaProjectionPermissionActivity))
            addView(TextView(this@MediaProjectionPermissionActivity).apply {
                text = "Подготовка к трансляции экрана..."
                textSize = 16f
                setPadding(0, 32, 0, 0)
            })
        }
        setContentView(layout)

        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            AppLogger.i("MediaProjectionPermissionActivity", "Вызов createScreenCaptureIntent()...")
            projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        } catch (e: Exception) {
            AppLogger.e("MediaProjectionPermissionActivity", "Ошибка вызова createScreenCaptureIntent: ${e.message}", e)
            finish()
        }
    }
}
