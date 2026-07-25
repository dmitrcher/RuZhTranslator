package com.example.ruzhtranslator.feature.modelmanager

import android.content.Context
import androidx.work.*
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import java.io.File

interface ModelManager {
    fun observeAllModels(): Flow<List<ModelUiItem>>
    fun observeModel(modelId: String): Flow<ModelInstallState>
    suspend fun download(modelId: String)
    suspend fun verify(modelId: String): Boolean
    suspend fun delete(modelId: String)
    suspend fun repair(modelId: String)
}

class DefaultModelManager(
    private val context: Context,
    private val modelRepository: ModelRepository
) : ModelManager {

    private val json = Json { ignoreUnknownKeys = true }

    private val catalog: List<ModelDescriptor> by lazy {
        try {
            val content = context.assets.open("model_catalog.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<ModelDescriptor>>(content)
        } catch (e: Exception) {
            emptyList()
        }
    }

    override fun observeAllModels(): Flow<List<ModelUiItem>> {
        return combine(
            flow { emit(catalog) },
            modelRepository.installedModels
        ) { catalogList, installedList ->
            val map = installedList.associateBy { it.modelId }
            catalogList.map { descriptor ->
                val entity = map[descriptor.id]
                val state = when {
                    entity == null -> ModelInstallState.NotInstalled
                    entity.state == "INSTALLED" -> ModelInstallState.Installed
                    entity.state == "VERIFYING" -> ModelInstallState.Verifying
                    entity.state.startsWith("DOWNLOADING") -> ModelInstallState.Downloading(0.5f)
                    entity.state.startsWith("FAILED") -> ModelInstallState.Failed(entity.state.removePrefix("FAILED: "))
                    else -> ModelInstallState.NotInstalled
                }
                ModelUiItem(descriptor = descriptor, state = state)
            }
        }
    }

    override fun observeModel(modelId: String): Flow<ModelInstallState> {
        return modelRepository.observeInstalledModel(modelId).combine(flow { emit(catalog.find { it.id == modelId }) }) { entity, descriptor ->
            when {
                entity == null -> ModelInstallState.NotInstalled
                entity.state == "INSTALLED" -> ModelInstallState.Installed
                entity.state == "VERIFYING" -> ModelInstallState.Verifying
                entity.state.startsWith("DOWNLOADING") -> ModelInstallState.Downloading(0.5f)
                entity.state.startsWith("FAILED") -> ModelInstallState.Failed(entity.state.removePrefix("FAILED: "))
                else -> ModelInstallState.NotInstalled
            }
        }
    }

    override suspend fun download(modelId: String) {
        val descriptor = catalog.find { it.id == modelId } ?: return
        val workManager = WorkManager.getInstance(context)

        val data = workDataOf(
            DownloadModelWorker.KEY_MODEL_ID to descriptor.id,
            DownloadModelWorker.KEY_DOWNLOAD_URL to descriptor.downloadUrl,
            DownloadModelWorker.KEY_SHA256 to descriptor.sha256,
            DownloadModelWorker.KEY_VERSION to descriptor.version
        )

        val request = OneTimeWorkRequestBuilder<DownloadModelWorker>()
            .setInputData(data)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        workManager.enqueueUniqueWork(
            "download_model_$modelId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    override suspend fun verify(modelId: String): Boolean {
        val entity = modelRepository.getInstalledModel(modelId) ?: return false
        val file = File(entity.path)
        return file.exists() && file.length() > 0
    }

    override suspend fun delete(modelId: String) {
        val entity = modelRepository.getInstalledModel(modelId)
        if (entity != null) {
            val file = File(entity.path)
            if (file.exists()) file.delete()
            val parent = file.parentFile
            if (parent != null && parent.exists()) parent.deleteRecursively()
            modelRepository.deleteInstalledModel(modelId)
        }
    }

    override suspend fun repair(modelId: String) {
        delete(modelId)
        download(modelId)
    }
}
