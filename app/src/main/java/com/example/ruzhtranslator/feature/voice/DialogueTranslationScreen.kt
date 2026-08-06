package com.example.ruzhtranslator.feature.voice

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ruzhtranslator.core.model.Language

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueTranslationScreen(
    viewModel: DialogueTranslationViewModel
) {
    val state by viewModel.state.collectAsState()
    val utterances by viewModel.utterances.collectAsState()
    val context = LocalContext.current
    var pendingLanguageToListen by remember { mutableStateOf<Language?>(null) }
    var pendingIsPushToTalk by remember { mutableStateOf(false) }

    val isRussianActive = when (val s = state) {
        is ConversationState.Listening -> s.language == Language.RUSSIAN
        is ConversationState.Recognizing -> s.language == Language.RUSSIAN
        else -> false
    }

    val isChineseActive = when (val s = state) {
        is ConversationState.Listening -> s.language == Language.CHINESE_SIMPLIFIED || s.language == Language.CHINESE_TRADITIONAL
        is ConversationState.Recognizing -> s.language == Language.CHINESE_SIMPLIFIED || s.language == Language.CHINESE_TRADITIONAL
        else -> false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingLanguageToListen?.let { lang ->
                viewModel.startListening(lang, isPushToTalk = pendingIsPushToTalk)
            }
        } else {
            Toast.makeText(context, "Для распознавания речи требуется разрешение на использование микрофона", Toast.LENGTH_LONG).show()
        }
        pendingLanguageToListen = null
    }

    fun requestMicAndListen(language: Language, isPushToTalk: Boolean = false) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        pendingIsPushToTalk = isPushToTalk
        if (hasPermission) {
            viewModel.startListening(language, isPushToTalk = isPushToTalk)
        } else {
            pendingLanguageToListen = language
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Разговорный режим") },
                actions = {
                    if (utterances.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clear() }) {
                            Text("Очистить")
                        }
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
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Status banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = when (state) {
                    is ConversationState.Listening, is ConversationState.Recognizing -> MaterialTheme.colorScheme.errorContainer
                    is ConversationState.Translating -> MaterialTheme.colorScheme.secondaryContainer
                    is ConversationState.Speaking -> MaterialTheme.colorScheme.tertiaryContainer
                    is ConversationState.Error -> MaterialTheme.colorScheme.errorContainer
                    ConversationState.Idle -> MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = when (val s = state) {
                        ConversationState.Idle -> "Нажмите для авто-режима или удерживайте кнопку для записи"
                        is ConversationState.Listening -> if (s.isPushToTalk) "● Запись идет... Отпустите кнопку для перевода." else "Слушаем речь (${s.language.getDisplayName()}). Говорите..."
                        is ConversationState.Recognizing -> if (s.isPushToTalk) "● Распознаём записанную речь..." else "Распознаём сказанную речь..."
                        is ConversationState.Translating -> "Перевод: \"${s.sourceText}\""
                        is ConversationState.Speaking -> "Озвучивание перевода..."
                        is ConversationState.Error -> "Состояние: ${s.message}"
                    },
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Dialogue history feed
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(utterances) { item ->
                    DialogueItemCard(item = item, onReplay = { viewModel.replay(item) })
                }
            }

            // Two microphone action buttons (Russian vs Chinese)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Russian speaker button
                Column(
                    modifier = Modifier.width(130.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isRussianActive) Color(0xFFE53935) else MaterialTheme.colorScheme.primary,
                        shadowElevation = if (isRussianActive) 8.dp else 2.dp
                    ) {
                        com.example.ruzhtranslator.ui.components.VoiceInputButton(
                            onShortClick = {
                                if (isRussianActive || state !is ConversationState.Idle) {
                                    viewModel.stop()
                                } else {
                                    requestMicAndListen(Language.RUSSIAN, isPushToTalk = false)
                                }
                            },
                            onHoldStart = {
                                requestMicAndListen(Language.RUSSIAN, isPushToTalk = true)
                            },
                            onHoldRelease = {
                                viewModel.stopAndProcess()
                            },
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(
                                imageVector = if (isRussianActive) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = "Русский микрофон (удерживайте для записи)",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isRussianActive) "● Идёт запись" else "Русский (удерживайте)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isRussianActive) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Chinese speaker button
                Column(
                    modifier = Modifier.width(130.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isChineseActive) Color(0xFFE53935) else MaterialTheme.colorScheme.secondary,
                        shadowElevation = if (isChineseActive) 8.dp else 2.dp
                    ) {
                        com.example.ruzhtranslator.ui.components.VoiceInputButton(
                            onShortClick = {
                                if (isChineseActive || state !is ConversationState.Idle) {
                                    viewModel.stop()
                                } else {
                                    requestMicAndListen(Language.CHINESE_SIMPLIFIED, isPushToTalk = false)
                                }
                            },
                            onHoldStart = {
                                requestMicAndListen(Language.CHINESE_SIMPLIFIED, isPushToTalk = true)
                            },
                            onHoldRelease = {
                                viewModel.stopAndProcess()
                            },
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(
                                imageVector = if (isChineseActive) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = "Китайский микрофон (удерживайте для записи)",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isChineseActive) "● Идёт запись" else "Китайский (удерживайте)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isChineseActive) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogueItemCard(
    item: DialogueUtterance,
    onReplay: () -> Unit
) {
    val isRussian = item.speakerLanguage == Language.RUSSIAN
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isRussian) Alignment.Start else Alignment.End
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isRussian) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            SelectionContainer {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.speakerLanguage.getDisplayName(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                val fullText = "${item.originalText}\n${item.translatedText}"
                                clipboardManager.setText(AnnotatedString(fullText))
                                Toast.makeText(context, "Текст скопирован в буфер обмена", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Копировать текст",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = item.originalText,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = Color.Gray.copy(alpha = 0.3f))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = item.translatedText,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onReplay, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Озвучить")
                        }
                    }
                }
            }
        }
    }
}
