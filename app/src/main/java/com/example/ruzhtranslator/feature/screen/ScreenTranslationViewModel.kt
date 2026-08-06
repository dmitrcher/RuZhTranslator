package com.example.ruzhtranslator.feature.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ScreenTranslationViewModel @Inject constructor(
    val coordinator: ScreenTranslationCoordinator
) : ViewModel() {

    val state: StateFlow<ScreenTranslationState> = coordinator.state

    fun startScreenTranslation(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            return
        }

        if (state.value.isCapturing) {
            // Already active, prevent infinite permission dialog loop
            return
        }

        val permissionIntent = Intent(context, MediaProjectionPermissionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(permissionIntent)
    }

    fun captureAndTranslateNow() {
        viewModelScope.launch {
            coordinator.translateScreen()
        }
    }

    fun stop() {
        coordinator.stop()
    }

    class Factory(
        private val coordinator: ScreenTranslationCoordinator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScreenTranslationViewModel(coordinator) as T
        }
    }
}
