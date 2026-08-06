package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.ModelInstallState
import com.example.ruzhtranslator.core.model.ModelUiItem
import com.example.ruzhtranslator.feature.modelmanager.ModelManager
import com.example.ruzhtranslator.feature.modelmanager.ModelManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FakeModelManager : ModelManager {
    val downloadedModels = mutableListOf<String>()
    val deletedModels = mutableListOf<String>()
    val verifiedModels = mutableListOf<String>()

    override fun observeAllModels(): Flow<List<ModelUiItem>> = MutableStateFlow(emptyList())
    override fun observeModel(modelId: String): Flow<ModelInstallState> = MutableStateFlow(ModelInstallState.NotInstalled)
    override suspend fun download(modelId: String) { downloadedModels.add(modelId) }
    override suspend fun verify(modelId: String): Boolean { verifiedModels.add(modelId); return true }
    override suspend fun delete(modelId: String) { deletedModels.add(modelId) }
    override suspend fun repair(modelId: String) { download(modelId) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ModelManagerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fakeModelManager = FakeModelManager()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun modelManagerViewModel_downloadModel_invokesModelManager() = runTest {
        val viewModel = ModelManagerViewModel(fakeModelManager)
        testScheduler.advanceUntilIdle()

        viewModel.downloadModel("nllb-200-ru-zh")
        testScheduler.advanceUntilIdle()

        assertTrue(fakeModelManager.downloadedModels.contains("nllb-200-ru-zh"))
    }

    @Test
    fun modelManagerViewModel_deleteModel_invokesModelManager() = runTest {
        val viewModel = ModelManagerViewModel(fakeModelManager)
        testScheduler.advanceUntilIdle()

        viewModel.deleteModel("nllb-200-ru-zh")
        testScheduler.advanceUntilIdle()

        assertTrue(fakeModelManager.deletedModels.contains("nllb-200-ru-zh"))
    }

    @Test
    fun modelManagerViewModel_verifyModel_invokesModelManager() = runTest {
        val viewModel = ModelManagerViewModel(fakeModelManager)
        testScheduler.advanceUntilIdle()

        viewModel.verifyModel("nllb-200-ru-zh")
        testScheduler.advanceUntilIdle()

        assertTrue(fakeModelManager.verifiedModels.contains("nllb-200-ru-zh"))
    }
}
