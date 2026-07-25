package com.example.ruzhtranslator.core.database

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationResult
import kotlinx.coroutines.flow.Flow

class TranslationHistoryRepository(
    private val dao: TranslationHistoryDao
) {
    val allHistory: Flow<List<TranslationHistoryEntity>> = dao.getAllHistory()
    val favoriteHistory: Flow<List<TranslationHistoryEntity>> = dao.getFavorites()

    suspend fun saveTranslation(
        sourceText: String,
        sourceLang: Language,
        targetLang: Language,
        result: TranslationResult
    ) {
        if (sourceText.isBlank() || result.translatedText.isBlank()) return
        val entity = TranslationHistoryEntity(
            timestamp = System.currentTimeMillis(),
            sourceLanguage = sourceLang.name,
            targetLanguage = targetLang.name,
            sourceText = sourceText,
            translatedText = result.translatedText,
            engineId = result.engineId,
            offline = result.isOffline
        )
        dao.insert(entity)
    }

    suspend fun toggleFavorite(id: Long, currentFavorite: Boolean) {
        dao.setFavorite(id, !currentFavorite)
    }

    suspend fun deleteHistory(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}

class ModelRepository(
    private val dao: InstalledModelDao
) {
    val installedModels: Flow<List<InstalledModelEntity>> = dao.getAllModels()

    suspend fun getInstalledModel(modelId: String): InstalledModelEntity? {
        return dao.getModelById(modelId)
    }

    fun observeInstalledModel(modelId: String): Flow<InstalledModelEntity?> {
        return dao.observeModelById(modelId)
    }

    suspend fun saveInstalledModel(model: InstalledModelEntity) {
        dao.insertOrUpdate(model)
    }

    suspend fun deleteInstalledModel(modelId: String) {
        dao.deleteById(modelId)
    }
}
