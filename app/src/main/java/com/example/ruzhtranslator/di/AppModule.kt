package com.example.ruzhtranslator.di

import android.content.Context
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.InstalledModelDao
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.database.TranslationHistoryDao
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.dispatchers.AppDispatchers
import com.example.ruzhtranslator.core.resource.DefaultResourceBudgetManager
import com.example.ruzhtranslator.core.resource.ResourceBudgetManager
import com.example.ruzhtranslator.core.security.AndroidKeystoreSecretStore
import com.example.ruzhtranslator.core.security.SecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDispatchers(): AppDispatchers = AppDispatchers()

    @Provides
    @Singleton
    fun provideResourceBudgetManager(): ResourceBudgetManager = DefaultResourceBudgetManager()

    @Provides
    @Singleton
    fun provideSecretStore(
        @ApplicationContext context: Context
    ): SecretStore = AndroidKeystoreSecretStore(context)

    @Provides
    @Singleton
    fun provideSettingsRepository(
        @ApplicationContext context: Context,
        secretStore: SecretStore
    ): SettingsRepository = SettingsRepository(context, secretStore)

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context
    ): AppDatabase = AppDatabase.getInstance(context)

    @Provides
    @Singleton
    fun provideTranslationHistoryDao(
        database: AppDatabase
    ): TranslationHistoryDao = database.translationHistoryDao()

    @Provides
    @Singleton
    fun provideInstalledModelDao(
        database: AppDatabase
    ): InstalledModelDao = database.installedModelDao()

    @Provides
    @Singleton
    fun provideTranslationHistoryRepository(
        dao: TranslationHistoryDao
    ): TranslationHistoryRepository = TranslationHistoryRepository(dao)

    @Provides
    @Singleton
    fun provideModelRepository(
        dao: InstalledModelDao
    ): ModelRepository = ModelRepository(dao)
}
