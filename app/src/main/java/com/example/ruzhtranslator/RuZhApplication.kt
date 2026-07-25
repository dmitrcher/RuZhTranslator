package com.example.ruzhtranslator

import android.app.Application
import com.example.ruzhtranslator.core.util.AppLogger

class RuZhApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppLogger.i("RuZhApplication", "Приложение запущено. Версия Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appContainer = DefaultAppContainer(this)
    }
}
