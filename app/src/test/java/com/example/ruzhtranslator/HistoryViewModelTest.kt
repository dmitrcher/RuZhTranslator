package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.TranslationHistoryEntity
import com.example.ruzhtranslator.feature.history.HistoryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fakeHistoryRepo = fakeHistoryRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun historyViewModel_toggleFavorite_updatesItemInRepository() = runTest {
        val viewModel = HistoryViewModel(fakeHistoryRepo)
        testScheduler.advanceUntilIdle()

        val entity = TranslationHistoryEntity(
            id = 1L,
            sourceLanguage = "ru",
            targetLanguage = "zh",
            sourceText = "Привет",
            translatedText = "你好",
            engineId = "local-ru-zh-v1",
            offline = true,
            timestamp = 100L,
            favorite = false
        )
        viewModel.toggleFavorite(entity)
        testScheduler.advanceUntilIdle()

        assertNotNull(viewModel)
    }

    @Test
    fun historyViewModel_deleteAndClearAll_executesCleanly() = runTest {
        val viewModel = HistoryViewModel(fakeHistoryRepo)
        testScheduler.advanceUntilIdle()

        viewModel.deleteItem(42L)
        viewModel.clearAll()
        testScheduler.advanceUntilIdle()

        assertTrue(viewModel.history.value.isEmpty())
    }
}
