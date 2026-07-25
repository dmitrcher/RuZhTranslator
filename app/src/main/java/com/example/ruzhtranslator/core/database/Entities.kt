package com.example.ruzhtranslator.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val sourceLanguage: String,
    val targetLanguage: String,
    val sourceText: String,
    val translatedText: String,
    val engineId: String,
    val offline: Boolean,
    val favorite: Boolean = false
)

@Entity(tableName = "installed_models")
data class InstalledModelEntity(
    @PrimaryKey val modelId: String,
    val version: String,
    val path: String,
    val installedAt: Long,
    val verifiedAt: Long,
    val sha256: String,
    val totalSize: Long,
    val state: String
)
