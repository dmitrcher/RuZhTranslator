package com.example.ruzhtranslator.feature.text

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ruzhtranslator.RuZhApplication
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.ui.theme.RuZhTranslatorTheme
import kotlinx.coroutines.launch

class ProcessTextActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString() ?: ""
        val app = application as RuZhApplication
        val container = app.appContainer

        setContent {
            RuZhTranslatorTheme {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    var translation by remember { mutableStateOf("") }
                    var isTranslating by remember { mutableStateOf(true) }
                    var errorMsg by remember { mutableStateOf<String?>(null) }
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(selectedText) {
                        if (selectedText.isNotBlank()) {
                            try {
                                val req = TranslationRequest(
                                    text = selectedText,
                                    sourceLanguage = Language.CHINESE_SIMPLIFIED,
                                    targetLanguage = Language.RUSSIAN
                                )
                                val res = container.translationRouter.translate(req)
                                translation = res.translatedText
                            } catch (e: Exception) {
                                errorMsg = e.message ?: "Ошибка перевода"
                            } finally {
                                isTranslating = false
                            }
                        } else {
                            isTranslating = false
                        }
                    }

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Быстрый перевод RuZh",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(text = "Оригинал: $selectedText", style = MaterialTheme.typography.bodySmall)

                        if (isTranslating) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else if (errorMsg != null) {
                            Text(text = "Ошибка: $errorMsg", color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(text = translation, style = MaterialTheme.typography.bodyLarge)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("RuZh Translation", translation))
                                Toast.makeText(this@ProcessTextActivity, "Скопировано", Toast.LENGTH_SHORT).show()
                                finish()
                            }) {
                                Text("Копировать")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = { finish() }) {
                                Text("Закрыть")
                            }
                        }
                    }
                }
            }
        }
    }
}
