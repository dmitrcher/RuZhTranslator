package com.example.ruzhtranslator.core.model

import android.content.Context
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class ReadyModelPackage(
    val modelId: String,
    val version: String,
    val directory: File,
    val mainFile: File,
    val sha256: String,
    val sizeBytes: Long
)

sealed interface LocalModelState {
    data object NotProvisioned : LocalModelState
    data object Provisioning : LocalModelState
    data class Ready(val modelId: String, val version: String, val directoryPath: String) : LocalModelState
    data class Corrupted(val modelId: String, val reason: String) : LocalModelState
    data class Failed(val modelId: String, val reason: String) : LocalModelState
}

data class ProvisioningReport(
    val totalChecked: Int,
    val readyCount: Int,
    val failedCount: Int,
    val details: Map<String, LocalModelState>
)

class ModelProvisioningManager(
    private val context: Context,
    private val modelRepository: ModelRepository
) {
    private val _modelStates = MutableStateFlow<Map<String, LocalModelState>>(emptyMap())
    val modelStates: StateFlow<Map<String, LocalModelState>> = _modelStates.asStateFlow()

    suspend fun provisionRequiredModels(): ProvisioningReport = withContext(Dispatchers.IO) {
        AppLogger.i("ModelProvisioningManager", "Начало автоматической оффлайн-подготовки моделей...")
        val statesMap = mutableMapOf<String, LocalModelState>()

        // 1. Piper TTS (Russian)
        val piperRes = provisionModel(
            modelId = "tts-ru-piper",
            version = "1.0.0",
            assetPath = "models/piper",
            mainFileName = "ru_RU-denis-medium.onnx",
            expectedBytes = 63149192L,
            expectedSha256 = "75c9f1117d5e4a620a20cb665408adc0828699f4a7a2eb44a233f8c34096be04"
        )
        statesMap["tts-ru-piper"] = piperRes

        // 2. MeloTTS (Chinese)
        val meloRes = provisionModel(
            modelId = "tts-zh-melo",
            version = "1.0.0",
            assetPath = "models/melo",
            mainFileName = "model.onnx",
            expectedBytes = 170429550L,
            expectedSha256 = "bf30582eb1b012250a35b1a4a80e7dfbcf8485e7bb9de0d95efbbeef0e4ad86d"
        )
        statesMap["tts-zh-melo"] = meloRes

        _modelStates.value = statesMap
        val ready = statesMap.values.count { it is LocalModelState.Ready }
        val failed = statesMap.values.count { it is LocalModelState.Failed || it is LocalModelState.Corrupted }

        AppLogger.i("ModelProvisioningManager", "Завершено подготавливание оффлайн-моделей. Готовы: $ready, Сбои: $failed")
        ProvisioningReport(
            totalChecked = statesMap.size,
            readyCount = ready,
            failedCount = failed,
            details = statesMap
        )
    }

    private suspend fun provisionModel(
        modelId: String,
        version: String,
        assetPath: String,
        mainFileName: String,
        expectedBytes: Long,
        expectedSha256: String
    ): LocalModelState = withContext(Dispatchers.IO) {
        val destDir = File(context.filesDir, "models/v1/${modelId.lowercase()}")
        val mainFile = File(destDir, mainFileName)
        val markerFile = File(destDir, ".asset-version")

        try {
            val isAlreadyValid = markerFile.isFile &&
                    markerFile.readText().trim() == expectedSha256 &&
                    mainFile.isFile &&
                    mainFile.length() == expectedBytes

            if (!isAlreadyValid) {
                AppLogger.i("ModelProvisioningManager", "Копирование ресурсов [$modelId] из $assetPath...")
                destDir.mkdirs()
                copyAssetDirectory(assetPath, destDir)
                markerFile.writeText(expectedSha256)
            }

            check(mainFile.isFile) { "Основной файл модели отсутствует: ${mainFile.absolutePath}" }
            check(mainFile.length() == expectedBytes) { "Размер файла ${mainFile.length()} не совпадает с ожидаемым $expectedBytes" }

            val actualSha256 = calculateSha256(mainFile)
            check(actualSha256.equals(expectedSha256, ignoreCase = true)) {
                "Хэш SHA-256 $actualSha256 не совпадает с $expectedSha256"
            }

            val entity = InstalledModelEntity(
                modelId = modelId,
                version = version,
                path = mainFile.absolutePath,
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = actualSha256,
                totalSize = expectedBytes,
                state = "INSTALLED"
            )
            modelRepository.saveInstalledModel(entity)
            AppLogger.i("ModelProvisioningManager", "Модель [$modelId] успешно проверена и зарегистрирована: ${mainFile.absolutePath}")

            LocalModelState.Ready(modelId, version, destDir.absolutePath)
        } catch (e: Exception) {
            AppLogger.e("ModelProvisioningManager", "Ошибка подготовки модели [$modelId]: ${e.message}", e)
            LocalModelState.Failed(modelId, e.message ?: "Ошибка распаковки или проверки хэша")
        }
    }

    private fun copyAssetDirectory(srcPath: String, destDir: File) {
        val files = context.assets.list(srcPath) ?: return
        if (files.isEmpty()) {
            destDir.parentFile?.mkdirs()
            context.assets.open(srcPath).use { input ->
                destDir.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            destDir.mkdirs()
            for (file in files) {
                val subSrc = "$srcPath/$file"
                val subDest = File(destDir, file)
                copyAssetDirectory(subSrc, subDest)
            }
        }
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1024 * 1024).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
