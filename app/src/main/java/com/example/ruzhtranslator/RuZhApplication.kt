package com.example.ruzhtranslator

import android.app.Application
import com.example.ruzhtranslator.core.model.ModelProvisioningManager
import com.example.ruzhtranslator.core.resource.ResourceBudgetManager
import com.example.ruzhtranslator.core.util.AppLogger
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class RuZhApplication : Application() {

    val appContainer: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    @Inject
    lateinit var modelProvisioningManager: ModelProvisioningManager

    @Inject
    lateinit var resourceBudgetManager: ResourceBudgetManager

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppLogger.i("RuZhApplication", "Приложение запущено. Версия Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                modelProvisioningManager.provisionRequiredModels()
            } catch (e: Exception) {
                AppLogger.e("RuZhApplication", "Ошибка оффлайн-подготовки моделей: ${e.message}", e)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::resourceBudgetManager.isInitialized) {
            resourceBudgetManager.onTrimMemory(level)
        }
    }
}
