package com.example.ruzhtranslator.feature.modelmanager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ruzhtranslator.core.model.ModelInstallState
import com.example.ruzhtranslator.core.model.ModelUiItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelManagerScreen(
    viewModel: ModelManagerViewModel
) {
    val models by viewModel.models.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Управление локальными моделями") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { viewModel.downloadAllModels() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.DownloadDone, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Установить / Инициализировать все модели")
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(models) { item ->
                    ModelItemCard(
                        item = item,
                        onDownload = { viewModel.downloadModel(item.descriptor.id) },
                        onDelete = { viewModel.deleteModel(item.descriptor.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelItemCard(
    item: ModelUiItem,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.descriptor.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = item.descriptor.type.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Версия: ${item.descriptor.version} | Лицензия: ${item.descriptor.licenseName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            item.descriptor.comment?.let { comment ->
                Text(
                    text = comment,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (val state = item.state) {
                    ModelInstallState.Installed -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Установлено", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить")
                        }
                    }
                    is ModelInstallState.Downloading -> {
                        LinearProgressIndicator(modifier = Modifier.weight(1f))
                    }
                    ModelInstallState.NotInstalled -> {
                        Button(onClick = onDownload, shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Загрузить")
                        }
                    }
                    is ModelInstallState.Failed -> {
                        Text("Ошибка: ${state.message}", color = MaterialTheme.colorScheme.error)
                        Button(onClick = onDownload, shape = RoundedCornerShape(8.dp)) {
                            Text("Повторить")
                        }
                    }
                    ModelInstallState.Verifying -> {
                        Text("Проверка SHA-256...")
                    }
                }
            }
        }
    }
}
