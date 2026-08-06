package com.example.ruzhtranslator.feature.modelmanager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.model.ModelInstallState
import com.example.ruzhtranslator.core.model.ModelUiItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ModelManagerViewModel @Inject constructor(
    private val modelManager: ModelManager
) : ViewModel() {

    val models: StateFlow<List<ModelUiItem>> = modelManager.observeAllModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun downloadModel(modelId: String) {
        viewModelScope.launch {
            modelManager.download(modelId)
        }
    }

    fun downloadAllModels() {
        viewModelScope.launch {
            models.value.forEach { item ->
                modelManager.download(item.descriptor.id)
            }
        }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch {
            modelManager.delete(modelId)
        }
    }

    fun verifyModel(modelId: String) {
        viewModelScope.launch {
            modelManager.verify(modelId)
        }
    }

    class Factory(
        private val modelManager: ModelManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ModelManagerViewModel(modelManager) as T
        }
    }
}
