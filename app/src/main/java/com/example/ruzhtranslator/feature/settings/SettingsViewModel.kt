package com.example.ruzhtranslator.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.EngineTestResult
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.core.settings.UserSettings
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val onlineEngine: OpenAiCompatibleTranslationEngine
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _testResult = MutableStateFlow<EngineTestResult?>(null)
    val testResult: StateFlow<EngineTestResult?> = _testResult.asStateFlow()

    fun updateEngineMode(mode: EngineMode) {
        viewModelScope.launch { settingsRepository.updateEngineMode(mode) }
    }

    fun updateCloudAllowed(allowed: Boolean) {
        viewModelScope.launch { settingsRepository.updateCloudAllowed(allowed) }
    }

    fun updatePrivacyMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updatePrivacyMode(enabled) }
    }

    fun updateOpenAiEndpoint(endpoint: String) {
        viewModelScope.launch { settingsRepository.updateOpenAiEndpoint(endpoint) }
    }

    fun updateOpenAiModel(model: String) {
        viewModelScope.launch { settingsRepository.updateOpenAiModel(model) }
    }

    fun saveApiKey(apiKey: String) {
        settingsRepository.saveApiKey(apiKey)
    }

    fun deleteApiKey() {
        settingsRepository.deleteApiKey()
    }

    fun testOnlineConnection() {
        viewModelScope.launch {
            _testResult.value = onlineEngine.testConnection()
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val onlineEngine: OpenAiCompatibleTranslationEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, onlineEngine) as T
        }
    }
}
