# Полная архитектура приложения RuZhTranslator

Приложение построенное по принципам **Clean Architecture** с применением **MVVM**, **Jetpack Compose** и модульной концепции движков (Engines / Routers).

---

## 1. Диаграмма высокой архитектуры (High-Level Architecture)

```mermaid
graph TD
    subgraph Presentation ["Слой представления (UI & ViewModels)"]
        UI_Text["TextTranslationScreen"]
        UI_Voice["DialogueTranslationScreen"]
        UI_Screen["ScreenTranslationOverlay"]
        UI_History["HistoryScreen"]
        UI_Models["ModelManagerScreen"]
        UI_Settings["SettingsScreen"]

        VM_Text["TextTranslationViewModel"]
        VM_Voice["DialogueTranslationViewModel"]
        VM_Screen["ScreenTranslationCoordinator"]
        VM_History["HistoryViewModel"]
        VM_Models["ModelManagerViewModel"]
        VM_Settings["SettingsViewModel"]
    end

    subgraph Routers ["Слой маршутизации и координирования (Engines & Routers)"]
        TR_Router["TranslationRouter"]
        OCR_Router["OcrRouter"]
        ASR_Router["AsrRouter"]
        TTS_Router["TtsRouter"]
        Voice_Coord["VoiceTranslationCoordinator"]
    end

    subgraph ConcreteEngines ["Конкретные реализации движков (Implementations)"]
        Local_NLLB["LocalTranslationEngine (NLLB ONNX / Glossary)"]
        Cloud_Translate["OpenAiCompatibleTranslationEngine"]
        
        MlKit_Ru_OCR["MlKitRussianOcrEngine"]
        MlKit_Zh_OCR["MlKitChineseOcrEngine"]
        Img_Prep["ImagePreprocessor"]

        Ru_ASR["RussianAsrEngine"]
        Zh_ASR["ChineseAsrEngine"]
        Sys_ASR["AndroidSystemAsrEngine"]

        Sys_TTS["AndroidSystemTtsEngine"]
        Local_TTS["LocalTtsEngine (Piper / Melo)"]
        Cloud_TTS["OpenAiCompatibleTtsEngine"]
        PCM_Player["PcmAudioPlayer"]
    end

    subgraph CoreData ["Слой данных и инфраструктуры (Core / Database / Settings)"]
        Room_DB[("AppDatabase (Room)")]
        Repo_Hist["TranslationHistoryRepository"]
        Repo_Model["ModelRepository"]
        Repo_Set["SettingsRepository (DataStore)"]
        Sec_Store["AndroidKeystoreSecretStore"]
    end

    %% Links
    UI_Text --> VM_Text
    UI_Voice --> VM_Voice
    UI_Screen --> VM_Screen

    VM_Text --> TR_Router
    VM_Voice --> Voice_Coord
    Voice_Coord --> ASR_Router
    Voice_Coord --> TR_Router
    Voice_Coord --> TTS_Router
    VM_Screen --> OCR_Router
    VM_Screen --> TR_Router

    TR_Router --> Local_NLLB
    TR_Router --> Cloud_Translate

    OCR_Router --> MlKit_Ru_OCR
    OCR_Router --> MlKit_Zh_OCR
    OCR_Router --> Img_Prep

    ASR_Router --> Ru_ASR
    ASR_Router --> Zh_ASR
    Ru_ASR --> Sys_ASR
    Zh_ASR --> Sys_ASR

    TTS_Router --> Local_TTS
    TTS_Router --> Sys_TTS
    TTS_Router --> Cloud_TTS
    Voice_Coord --> PCM_Player

    VM_Text --> Repo_Hist
    VM_Models --> Repo_Model
    VM_Settings --> Repo_Set
    Repo_Set --> Sec_Store
```

---

## 2. Разбор по модулям и их зонам ответственности

### 1. Слой данных и ядра (`core`)
| Компонент / Пакет | За что отвечает | ключевые файлы |
| :--- | :--- | :--- |
| **`core.model`** | Главные структуры данных приложения | [Models.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/model/Models.kt) (`Language`, `TranslationResult`, `TranslationDiagnostics`, `TranslationError`, `OcrBlock`, `PcmChunk`) |
| **`core.database`** | Локальное хранилище Room (история, установленные модели) | `AppDatabase.kt`, `Entities.kt`, `Daos.kt`, [Repositories.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/database/Repositories.kt) |
| **`core.settings`** | Настройки пользователя (режимы перевода, API-ключи, приватность) | `SettingsRepository.kt` (DataStore) |
| **`core.security`** | Защищенное хранение API-ключей в аппаратном хранилище | `AndroidKeystoreSecretStore.kt` |

---

### 2. Слой движков обработки (`engine`)
Каждое направление (Перевод, OCR, ASR, TTS) построено по единому шаблону: **Интерфейс Движка ➔ Набор Реализаций ➔ Маршрутизатор (Router)**.

#### A. Текстовый перевод (`engine.translation`)
- **`TranslationEngine`** (Interface): Единый контракт для всех сервисов перевода.
- **`LocalTranslationEngine`**: Офлайн-перевод (физические ONNX NLLB-200 модели на диске, либо безопасный словарный прототип `TranslationGlossary`). Возвращает расширенную телеметрию `TranslationDiagnostics`.
- **`OpenAiCompatibleTranslationEngine`**: Облачный перевод через OpenAI-совместимый REST API.
- **`TranslationRouter`**: Оркестратор. Если включен **Privacy Mode**, принудительно направляет запрос только в офлайн. В режиме **AUTO** пытается выполнить офлайн-перевод, а при отсутствии моделей переключается на облако.

#### B. Распознавание текста с экрана / фото (`engine.ocr`)
- **`MlKitRussianOcrEngine`** & **`MlKitChineseOcrEngine`**: Локальное распознавание русского и китайского языков на базе Google ML Kit.
- **`ImagePreprocessor`**: Предварительная подготовка изображения (контраст, бинаризация, масштабирование).
- **`OcrRouter`**: Выбор OCR-движка в зависимости от выбранного языка.

#### C. Распознавание речи (`engine.asr`)
- **`RussianAsrEngine`** & **`ChineseAsrEngine`**: Голосовой ввод (Vosk / ML Kit).
- **`AndroidSystemAsrEngine`**: Системный голосовой ввод Android `SpeechRecognizer`.
- **`AudioCaptureManager`**: Захват аудиопотока с микрофона.
- **`AsrRouter`**: Переключение ASR-движков под язык спикера.

#### D. Синтез речи (`engine.tts`)
- **`AndroidSystemTtsEngine`**: Нативный Android `TextToSpeech` с поддержкой русского и китайского языков.
- **`LocalTtsEngine`**: Локальный нейросетевой синтез (Piper / MeloTTS).
- **`OpenAiCompatibleTtsEngine`**: Облачный TTS API.
- **`TtsRouter`**: Выбор доступного голосового движка.
- **`PcmAudioPlayer`**: Низкоуровневое воспроизведение сырых PCM-аудиопотоков через `AudioTrack`.

---

### 3. Пользовательские экраны и фичи (`feature`)

| Фича | Экран и ViewModel | Главная функция |
| :--- | :--- | :--- |
| **Текстовый перевод** | `TextTranslationScreen` + `TextTranslationViewModel` | Ввод текста, выбор пары языков, вывод результата, отладочная плашка `TranslationDiagnostics`, кнопка озвучивания и копирования |
| **Разговорный режим** | `DialogueTranslationScreen` + `VoiceTranslationCoordinator` | Перевод диалога двух спикеров в реальном времени ("Русский" / "Китайский"), автоматическое озвучивание ответа |
| **Экранный перевод** | `ScreenTranslationOverlay` + `ScreenTranslationCoordinator` | Плавающая кнопка поверх всех окон (MediaProjection API), захват скриншота, OCR распознавание блоков текста и наложение перевода |
| **Менеджер моделей** | `ModelManagerScreen` + `DefaultModelManager` | Загрузка, проверка контрольных сумм SHA-256 и удаление локальных ONNX/ASR/TTS моделей |
| **Настройки** | `SettingsScreen` + `SettingsViewModel` | Выбор режима (`AUTO`, `LOCAL_ONLY`, `ONLINE_ONLY`), настройка Privacy Mode, ввод API-ключа |
| **История** | `HistoryScreen` + `HistoryViewModel` | Просмотр сохранённых переводов, добавление в избранное, очистка истории |

---

## 3. Архитектура внедрения зависимостей (Dependency Injection)

Вся инициализация компонентов централизована в `AppContainer.kt` без тяжёлых фреймворков (Pure DI / Manual Dependency Injection):
```kotlin
class DefaultAppContainer(override val context: Context) : AppContainer {
    override val secretStore by lazy { AndroidKeystoreSecretStore(context) }
    override val settingsRepository by lazy { SettingsRepository(context, secretStore) }
    override val localTranslationEngine by lazy { LocalTranslationEngine(modelRepository) }
    override val translationRouter by lazy { TranslationRouter(localTranslationEngine, onlineTranslationEngine, settingsRepository) }
    // ...
}
```
