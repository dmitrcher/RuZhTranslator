package com.example.ruzhtranslator.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.model.EngineTestResult
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val isRunningTest: Boolean = false,
    val localEngineResult: EngineTestResult? = null,
    val onlineEngineResult: EngineTestResult? = null,
    val availableMemoryMb: Long = 0,
    val osDetails: String = ""
)

class DiagnosticsViewModel(
    private val localEngine: LocalTranslationEngine,
    private val onlineEngine: OpenAiCompatibleTranslationEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    fun runDiagnostics() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunningTest = true)

            val runtime = Runtime.getRuntime()
            val maxMem = runtime.maxMemory() / (1024 * 1024)
            val totalMem = runtime.totalMemory() / (1024 * 1024)
            val freeMem = runtime.freeMemory() / (1024 * 1024)

            val localTest = localEngine.testConnection()
            val onlineTest = onlineEngine.testConnection()

            _uiState.value = DiagnosticsUiState(
                isRunningTest = false,
                localEngineResult = localTest,
                onlineEngineResult = onlineTest,
                availableMemoryMb = maxMem - totalMem + freeMem,
                osDetails = "Android SDK ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.MODEL})"
            )
        }
    }

    class Factory(
        private val localEngine: LocalTranslationEngine,
        private val onlineEngine: OpenAiCompatibleTranslationEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiagnosticsViewModel(localEngine, onlineEngine) as T
        }
    }
}
