package com.example.ruzhtranslator.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history WHERE favorite = 1 ORDER BY timestamp DESC")
    fun getFavorites(): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TranslationHistoryEntity): Long

    @Query("UPDATE translation_history SET favorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAll()
}

@Dao
interface InstalledModelDao {
    @Query("SELECT * FROM installed_models")
    fun getAllModels(): Flow<List<InstalledModelEntity>>

    @Query("SELECT * FROM installed_models WHERE modelId = :modelId")
    suspend fun getModelById(modelId: String): InstalledModelEntity?

    @Query("SELECT * FROM installed_models WHERE modelId = :modelId")
    fun observeModelById(modelId: String): Flow<InstalledModelEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(entity: InstalledModelEntity)

    @Query("DELETE FROM installed_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}
