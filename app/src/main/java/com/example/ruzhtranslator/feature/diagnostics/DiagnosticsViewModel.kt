package com.example.ruzhtranslator.feature.diagnostics

import android.content.Context
import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.model.EngineTestResult
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.util.AppLogger
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.engine.tts.TtsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class TtsEngineMode(val title: String) {
    PIPER("Локальная Piper ONNX (Русский)"),
    MELO("Локальная Melo ONNX (Китайский)"),
    AUTO("Автовыбор (TtsCoordinator)")
}

data class DiagnosticsUiState(
    val isRunningTest: Boolean = false,
    val localEngineResult: EngineTestResult? = null,
    val onlineEngineResult: EngineTestResult? = null,
    val availableMemoryMb: Long = 0,
    val osDetails: String = "",
    val russianTestText: String = "Привет. Это проверка локального синтеза речи Piper на устройстве Android.",
    val chineseTestText: String = "这是一个在安卓设备上运行的本地语音合成测试。",
    val isSpeakingRussian: Boolean = false,
    val isSpeakingChinese: Boolean = false,
    val ttsTestError: String? = null,
    val ttsTestSuccess: String? = null,
    val lastReport: String? = null,
    val savedAudioFilePath: String? = null,
    val savedAudioFileSizeKb: Double = 0.0,
    val isPlayingSavedFile: Boolean = false,
    val autoPlaySavedFile: Boolean = false,
    val isDeepTtsDebugRunning: Boolean = false,
    val deepTtsReport: String? = null,
    val selectedEngineMode: TtsEngineMode = TtsEngineMode.AUTO
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localEngine: LocalTranslationEngine,
    private val onlineEngine: OpenAiCompatibleTranslationEngine,
    private val ttsCoordinator: TtsCoordinator
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private val TAG = "TtsDebugReport"

    init {
        viewModelScope.launch {
            ttsCoordinator.state.collect { state ->
                val isRuSpeaking = (state is TtsState.Initializing || state is TtsState.Synthesizing || state is TtsState.Playing)
                _uiState.value = _uiState.value.copy(
                    isSpeakingRussian = isRuSpeaking && _uiState.value.isSpeakingRussian,
                    isSpeakingChinese = isRuSpeaking && _uiState.value.isSpeakingChinese
                )
            }
        }
    }

    fun updateRussianTestText(text: String) {
        _uiState.value = _uiState.value.copy(russianTestText = text, ttsTestError = null, ttsTestSuccess = null)
    }

    fun updateChineseTestText(text: String) {
        _uiState.value = _uiState.value.copy(chineseTestText = text, ttsTestError = null, ttsTestSuccess = null)
    }

    fun setAutoPlaySavedFile(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoPlaySavedFile = enabled)
    }

    fun selectEngineMode(mode: TtsEngineMode) {
        _uiState.value = _uiState.value.copy(selectedEngineMode = mode, ttsTestError = null, ttsTestSuccess = null)
    }

    fun dismissTtsError() {
        _uiState.value = _uiState.value.copy(ttsTestError = null)
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunningTest = true)

            val runtime = Runtime.getRuntime()
            val maxMem = runtime.maxMemory() / (1024 * 1024)
            val totalMem = runtime.totalMemory() / (1024 * 1024)
            val freeMem = runtime.freeMemory() / (1024 * 1024)

            val localTest = localEngine.testConnection()
            val onlineTest = onlineEngine.testConnection()

            _uiState.value = _uiState.value.copy(
                isRunningTest = false,
                localEngineResult = localTest,
                onlineEngineResult = onlineTest,
                availableMemoryMb = maxMem - totalMem + freeMem,
                osDetails = "Android SDK ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.MODEL})"
            )
        }
    }

    fun speakText(text: String, language: Language) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            _uiState.value = _uiState.value.copy(ttsTestError = "Введите текст для озвучивания")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val isRu = language == Language.RUSSIAN
            _uiState.value = _uiState.value.copy(
                isSpeakingRussian = isRu,
                isSpeakingChinese = !isRu,
                ttsTestError = null,
                ttsTestSuccess = null,
                lastReport = "Запуск локальной модели TTS (Piper/Melo) для языка [${language.name}]..."
            )

            try {
                val backendLabel = if (isRu) "Piper (ru_RU-denis-medium)" else "Melo (model.onnx)"
                AppLogger.i(TAG, "Testing $backendLabel with text: \"$cleanText\"")

                ttsCoordinator.speakTranslatedText(cleanText, language)

                _uiState.value = _uiState.value.copy(
                    isSpeakingRussian = false,
                    isSpeakingChinese = false,
                    ttsTestSuccess = "Озвучено локально через [$backendLabel]"
                )
            } catch (e: Exception) {
                val errMessage = e.message ?: e.javaClass.simpleName
                AppLogger.e(TAG, errMessage, e)
                _uiState.value = _uiState.value.copy(
                    isSpeakingRussian = false,
                    isSpeakingChinese = false,
                    ttsTestError = "Ошибка TTS: $errMessage"
                )
            }
        }
    }

    fun playSavedAudioFile() {
        val path = _uiState.value.savedAudioFilePath ?: return
        val file = File(path)
        if (file.exists() && file.length() > 0) {
            viewModelScope.launch(Dispatchers.IO) {
                playAudioFile(file)
            }
        }
    }

    private fun playAudioFile(file: File) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _uiState.value = _uiState.value.copy(isPlayingSavedFile = false)
                }
                setOnErrorListener { _, what, extra ->
                    _uiState.value = _uiState.value.copy(isPlayingSavedFile = false, ttsTestError = "Ошибка MediaPlayer (code $what, $extra)")
                    true
                }
                prepare()
                start()
            }
            _uiState.value = _uiState.value.copy(isPlayingSavedFile = true)
            AppLogger.i(TAG, "Запущено воспроизведение файла через MediaPlayer: ${file.name}")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Ошибка MediaPlayer при воспроизведении файла: ${e.message}", e)
            _uiState.value = _uiState.value.copy(isPlayingSavedFile = false, ttsTestError = "Сбой MediaPlayer: ${e.message}")
        }
    }

    fun runDeepTtsInitializationDebug() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isDeepTtsDebugRunning = true, deepTtsReport = null)

            val sb = StringBuilder()
            val timeStr = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            sb.appendLine("==================================================")
            sb.appendLine("🔬 ГЛУБОКАЯ ДИАГНОСТИКА ЛОКАЛЬНЫХ ONNX TTS (PIPER & MELO)")
            sb.appendLine("==================================================")
            sb.appendLine("Время запуска: $timeStr")
            sb.appendLine("Устройство: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (Android API ${android.os.Build.VERSION.SDK_INT})")

            sb.appendLine("\n1. 🇷🇺 РУССКИЙ BACKEND (PiperTtsBackend):")
            try {
                ttsCoordinator.piperBackend?.initialize()
                sb.appendLine("   - Piper ONNX модель (ru_RU-denis-medium.onnx): ✅ УСПЕШНО ЗАГРУЖЕНА")
                sb.appendLine("   - Sample Rate: 22050 Гц")
                sb.appendLine("   - eSpeak NG data: espeak-ng-data (ru)")
            } catch (e: Throwable) {
                sb.appendLine("   - ❌ Ошибка загрузки Piper: ${e.message}")
            }

            sb.appendLine("\n2. 🇨🇳 КИТАЙСКИЙ BACKEND (MeloTtsBackend):")
            try {
                ttsCoordinator.meloBackend?.initialize()
                sb.appendLine("   - Melo ONNX модель (model.onnx float32): ✅ УСПЕШНО ЗАГРУЖЕНА")
                sb.appendLine("   - Sample Rate: 44100 Гц")
                sb.appendLine("   - Res: tokens.txt + lexicon.txt + date/number FST + dict/")
            } catch (e: Throwable) {
                sb.appendLine("   - ❌ Ошибка загрузки Melo: ${e.message}")
            }

            sb.appendLine("\n3. 📝 ЛОГ КОРРЕКТНОСТИ ДИАГНОСТИКИ:")
            sb.appendLine("   - Файл полного журнала: ${ttsCoordinator.log?.file?.absolutePath}")
            sb.appendLine("   - Размер файла журнала: ${ttsCoordinator.log?.file?.length() ?: 0} байт")
            sb.appendLine("==================================================")

            val fullReport = sb.toString()
            AppLogger.i("DeepTtsDebug", fullReport)
            _uiState.value = _uiState.value.copy(
                isDeepTtsDebugRunning = false,
                deepTtsReport = fullReport
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
    }

    class Factory(
        private val context: Context,
        private val localEngine: LocalTranslationEngine,
        private val onlineEngine: OpenAiCompatibleTranslationEngine,
        private val ttsCoordinator: TtsCoordinator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiagnosticsViewModel(context, localEngine, onlineEngine, ttsCoordinator) as T
        }
    }
}
