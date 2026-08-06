package com.example.ruzhtranslator.feature.text

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ruzhtranslator.BuildConfig
import com.example.ruzhtranslator.R
import com.example.ruzhtranslator.core.model.Language

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextTranslationScreen(
    viewModel: TextTranslationViewModel,
    onNavigateToHistory: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showDebugTelemetry by remember { mutableStateOf(false) }

    var pendingIsPushToTalk by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startListening(isPushToTalk = pendingIsPushToTalk)
        } else {
            Toast.makeText(context, "Для распознавания речи требуется разрешение на использование микрофона", Toast.LENGTH_LONG).show()
        }
    }

    fun requestMicAndListen(isPushToTalk: Boolean = false) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        pendingIsPushToTalk = isPushToTalk
        if (hasPermission) {
            viewModel.startListening(isPushToTalk = isPushToTalk)
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.history))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Language selector bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LanguageButton(
                    language = state.sourceLanguage,
                    onClick = {
                        val next = if (state.sourceLanguage == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
                        viewModel.setSourceLanguage(next)
                    }
                )
                IconButton(onClick = { viewModel.swapLanguages() }) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Поменять языки местами")
                }
                LanguageButton(
                    language = state.targetLanguage,
                    onClick = {
                        val next = if (state.targetLanguage == Language.CHINESE_SIMPLIFIED) Language.RUSSIAN else Language.CHINESE_SIMPLIFIED
                        viewModel.setTargetLanguage(next)
                    }
                )
            }

            // Input card
            OutlinedTextField(
                value = state.sourceText,
                onValueChange = { viewModel.onSourceTextChange(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                placeholder = {
                    val label = when {
                        state.isPushToTalk -> "● Запись идет (удерживайте микрофон)... Отпустите для перевода"
                        state.isListening -> "Слушаем ваш голос (${state.sourceLanguage.getDisplayName()})..."
                        state.isRecognizing -> "Распознаём сказанную речь..."
                        else -> "Введите текст или удерживайте микрофон для записи..."
                    }
                    Text(label)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.isListening || state.isRecognizing) {
                            IconButton(onClick = { viewModel.stopListening() }) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Остановить запись",
                                    tint = Color(0xFFE53935)
                                )
                            }
                        } else {
                            com.example.ruzhtranslator.ui.components.VoiceInputButton(
                                onShortClick = { requestMicAndListen(isPushToTalk = false) },
                                onHoldStart = { requestMicAndListen(isPushToTalk = true) },
                                onHoldRelease = { viewModel.stopListeningAndProcess() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Голосовой ввод (удерживайте для записи, нажмите для авто-режима)",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (state.sourceText.isNotEmpty()) {
                            IconButton(onClick = { viewModel.clearText() }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить")
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            // Translate button
            Button(
                onClick = { viewModel.translate() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isTranslating && state.sourceText.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (state.isTranslating) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Переводим...")
                } else {
                    Icon(Icons.Default.Translate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Перевести")
                }
            }

            // Error alert
            AnimatedVisibility(visible = state.errorMessage != null) {
                state.errorMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Output result card
            AnimatedVisibility(visible = state.translatedText.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    SelectionContainer {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.isOffline) "⚡ Локальный перевод" else "🌐 Онлайн перевод",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { viewModel.speakTranslation() }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Озвучить перевод",
                                            tint = if (state.isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("Translation", state.translatedText)
                                        clipboard.setPrimaryClip(clip)
                                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Копировать")
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.translatedText,
                                style = MaterialTheme.typography.bodyLarge
                            )

                            // Debug Telemetry card (shown for Debug builds)
                            if (BuildConfig.DEBUG && state.diagnostics != null) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                TextButton(
                                    onClick = { showDebugTelemetry = !showDebugTelemetry },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("📊 Диагностика перевода", style = MaterialTheme.typography.labelMedium)
                                        Icon(
                                            imageVector = if (showDebugTelemetry) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showDebugTelemetry) {
                                    state.diagnostics?.let { diag ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text("Движок: ${diag.selectedBackend}", style = MaterialTheme.typography.labelSmall)
                                            Text("Модель: ${diag.modelId ?: "н/д"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Языковая пара: ${diag.sourceLanguageCode} -> ${diag.targetLanguageCode}", style = MaterialTheme.typography.labelSmall)
                                            Text("Модель загружена: ${if (diag.modelLoaded) "Да" else "Нет"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Глоссарий использован: ${if (diag.glossaryApplied) "Да (${diag.glossaryEntriesApplied.joinToString()})" else "Нет"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Облачный Fallback: ${if (diag.fallbackUsed) "Да (${diag.fallbackFrom} -> ${diag.fallbackTo})" else "Нет"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Время выполнения: ${diag.latencyMs} мс", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageButton(
    language: Language,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(language.getDisplayName())
    }
}
