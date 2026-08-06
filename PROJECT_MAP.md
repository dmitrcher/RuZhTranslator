# Техническая карта проекта RuZhTranslator

Дата анализа: 2026-08-06  
Путь проекта: `/Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator`  
Проанализированная ветка Git: `main`  
Проанализированный commit: `3b1a412298f29f6221d30e2990cd252fc7a9377f`  
Статус рабочей директории: есть незакоммиченные изменения  
Основные языки: Kotlin 2.0.21, Java 17  
Основные платформы: Android (minSdk 26, targetSdk 35, compileSdk 35, ARM64-v8a)

---

## 1. Краткое описание проекта

**RuZhTranslator** — это автономное специализированное Android-приложение для двунаправленного перевода между русским и китайским (упрощённым) языками.

### Основные решаемые задачи
1. **Текстовый перевод:** Мгновенный текстовый перевод в онлайн-режиме (через OpenAI-совместимый API), полностью локальном нейросетевом режиме NLLB ONNX или гибридном режиме с автоматическим переключением.
2. **Экранный перевод:** Распознавание текста с экрана в реальном времени через MediaProjection API, обработка ML Kit OCR (для русского и китайского языков) и отрисовка переведённого текста во внешнем `WindowManager` оверлее поверх других приложений.
3. **Голосовой диалоговый перевод (Walkie-Talkie):** Двунаправленный голосовой диалог с распознаванием речи (Vosk / Sherpa-ONNX / Android System ASR) и локальным синтезом речи (Piper ONNX / MeloTTS ONNX).
4. **Управление локальными моделями:** Автономное скачивание, проверка целостности SHA-256 и регистрация локальных нейросетевых моделей в файловой системе устройства с помощью Android WorkManager.

---

## 2. Текущий статус проекта

### Полностью реализовано и работает
- **Pure DI через `AppContainer`:** Без использования Hilt/Dagger, легковесное внедрение зависимостей через lazy-свойства.
- **Оффлайн NLLB ONNX переводчик (`LocalTranslationEngine` / `NllbOnnxTranslator`):** Прямое исполнение тензоров ONNX для локального текстового перевода без словарей-заглушек.
- **Оффлайн ASR (`AsrEngines.kt`):** Интеграция Sherpa-ONNX (`libsherpa-onnx-1.13.4.aar`) и Vosk fallback для русского и китайского языков.
- **Оффлайн TTS (`PiperTtsBackend` & `MeloTtsBackend`):** Прямой синтез речи в PCM-буфер с последующим воспроизведением через `AudioTrack` в `AudioPlayer`.
- **MediaProjection & Overlay System (`ScreenCaptureService`, `OverlayControllers`):** Захват экрана Android и отображение оверлея над окнами сторонних приложений.
- **Защита секретов (`AndroidKeystoreSecretStore`):** Шифрование API-ключей OpenAI в Android Keystore.
- **Хранение данных:** База данных Room (`AppDatabase`) для истории перевода и реестра установленных моделей.

---

## 3. Дерево проекта

```text
RuZhTranslator/
├── AGENTS.md                          # Корневые правила операционной деятельности AI-агентов
├── DOCUMENTATION.md                   # Главная архитектурная документация проекта
├── build.gradle.kts                   # Корневой Gradle скрипт сборки
├── settings.gradle.kts                # Настройки включённых Gradle-модулей
├── gradle.properties                  # Свойства окружения Gradle
├── gradlew / gradlew.bat              # Gradle Wrapper обёртки
├── app/                               # Основной Android приложение модуль
│   ├── build.gradle.kts               # Конфигурация сборки приложения, зависимости и NDK
│   ├── libs/                          # Локальные нативные бинарные библиотеки
│   │   └── sherpa-onnx-1.13.4.aar     # Библиотека Sherpa-ONNX для автономного ASR
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml    # Манифест приложения (Services, Activities, Permissions)
│   │   │   ├── assets/                # Встроенные ассеты и каталоги моделей
│   │   │   │   └── model_catalog.json # Каталог встроенных оффлайн-моделей NLLB, ASR и TTS
│   │   │   └── java/com/example/ruzhtranslator/
│   │   │       ├── MainActivity.kt    # Точка входа в Compose UI
│   │   │       ├── RuZhApplication.kt # Точка входа в процесс Android приложения
│   │   │       ├── AppContainer.kt    # Главный Pure DI контейнер зависимостей
│   │   │       ├── core/              # Ядро системы (DB, settings, model, resource, security)
│   │   │       ├── engine/            # Движки обработки (translation, asr, tts, ocr, capture)
│   │   │       ├── feature/           # Компоненты фичей и ViewModels UI
│   │   │       ├── service/           # Android сервисы (ScreenCaptureService, OverlayControllers)
│   │   │       └── ui/                # Компоненты UI (NavHost, Theme, Common Buttons)
│   │   ├── test/                      # Юнит-тесты JVM на JUnit4
│   │   └── androidTest/               # Инструментальные тесты Android (POCO F4 GT / Device)
└── gradle/
    └── libs.versions.toml             # Версии зависимостей и плагинов
```

---

## 4. Архитектура верхнего уровня

В проекте используется классическая **Clean Architecture** в сочетании с паттерном **MVVM** на платформе **Jetpack Compose**.

```mermaid
flowchart TD
    subgraph UI ["UI Layer (Jetpack Compose)"]
        NavHost["RuZhNavHost"]
        Screens["Screens (Text, Dialogue, Screen, Models, Settings)"]
        VMs["ViewModels (TextTranslationViewModel, etc.)"]
    end

    subgraph Core ["Core / DI Layer"]
        AppContainer["AppContainer (DefaultAppContainer)"]
        SettingsRepo["SettingsRepository"]
        ModelRepo["ModelRepository"]
        SecretStore["AndroidKeystoreSecretStore"]
    end

    subgraph Domain ["Engine & Routing Layer"]
        TRouter["TranslationRouter"]
        ASRRouter["AsrRouter"]
        TTSRouter["TtsCoordinator"]
        OCRRouter["OcrRouter"]
    end

    subgraph Data ["Data & Execution Layer"]
        LocalNLLB["LocalTranslationEngine (NllbOnnxTranslator)"]
        OnlineAPI["OpenAiCompatibleTranslationEngine"]
        SherpaASR["SherpaOnnxAsrEngine / VoskAsrEngine"]
        PiperTTS["PiperTtsBackend / MeloTtsBackend"]
        MlKitOCR["MlKitRussianOcrEngine / MlKitChineseOcrEngine"]
        RoomDB["AppDatabase (Room SQLite)"]
    end

    NavHost --> Screens
    Screens --> VMs
    VMs --> AppContainer
    AppContainer --> TRouter
    AppContainer --> ASRRouter
    AppContainer --> TTSRouter
    AppContainer --> OCRRouter
    TRouter --> LocalNLLB
    TRouter --> OnlineAPI
    ASRRouter --> SherpaASR
    TTSRouter --> PiperTTS
    OCRRouter --> MlKitOCR
    LocalNLLB --> ModelRepo
    ModelRepo --> RoomDB
    OnlineAPI --> SettingsRepo
    SettingsRepo --> SecretStore
```

---

## 5. Модули и подсистемы

### 5.1. Подсистема текстового перевода
- **Основные файлы:** [TranslationRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/TranslationRouter.kt), [LocalTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/LocalTranslationEngine.kt), [NllbOnnxTranslator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/onnx/NllbOnnxTranslator.kt), [OpenAiCompatibleTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/OpenAiCompatibleTranslationEngine.kt).
- **Назначение:** Осуществляет маршрутизацию запросов на перевод между локальной ONNX моделью NLLB и внешним сетевым OpenAI-совместимым API с учётом настроек скрытности (Strict Privacy Mode).

### 5.2. Подсистема распознавания речи (ASR)
- **Основные файлы:** [AsrEngines.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/asr/AsrEngines.kt), [AudioCaptureManager.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/asr/AudioCaptureManager.kt), [VoiceActivityDetector.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/asr/VoiceActivityDetector.kt).
- **Назначение:** Осуществляет захват сырого PCM аудиопотока через `AudioRecord`, отслеживает активность голоса (VAD) и преобразует аудио в текст с помощью Sherpa-ONNX или Android SpeechRecognizer.

### 5.3. Подсистема синтеза и воспроизведения речи (TTS)
- **Основные файлы:** [TtsCoordinator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/TtsCoordinator.kt), [PiperTtsBackend.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/PiperTtsBackend.kt), [MeloTtsBackend.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/MeloTtsBackend.kt), [AudioPlayer.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/AudioPlayer.kt), [AudioArtifacts.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/AudioArtifacts.kt).
- **Назначение:** Осуществляет озвучивание текста локальными нейронными моделями Piper (для русского языка) и MeloTTS (для китайского языка), проверяет валидность PCM буферов и воспроизводит звук через `AudioTrack`.

### 5.4. Подсистема распознавания текста на экране (OCR) и оверлейная графика
- **Основные файлы:** [OcrRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/ocr/OcrRouter.kt), [MlKitOcrEngines.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/ocr/MlKitOcrEngines.kt), [ScreenCaptureService.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/capture/ScreenCaptureService.kt), [OverlayControllers.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/overlay/OverlayControllers.kt).
- **Назначение:** Распознавание печатного текста с экрана Android устройства через ML Kit OCR (Latin/Cyrillic и Chinese) и автоматическое наложение плавающих графических блоков поверх экрана.

---

## 6. Каталог исходных файлов

| Файл | Модуль | Назначение | Ключевые объявления | Зависимости |
|---|---|---|---|---|
| [MainActivity.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/MainActivity.kt) | `app` | Главная Activity приложения | `class MainActivity` | `RuZhNavHost`, `RuZhApplication` |
| [RuZhApplication.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/RuZhApplication.kt) | `app` | Точка входа в процесс Android | `class RuZhApplication` | `DefaultAppContainer` |
| [AppContainer.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/AppContainer.kt) | `app` | Pure DI Контейнер зависимостей | `interface AppContainer`, `class DefaultAppContainer` | Все репозитории и движки |
| [AppDatabase.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/database/AppDatabase.kt) | `core.database` | Room База данных | `abstract class AppDatabase` | Room SQLite |
| [Entities.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/database/Entities.kt) | `core.database` | Сущности БД Room | `TranslationHistoryEntity`, `InstalledModelEntity` | Room Annotations |
| [Daos.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/database/Daos.kt) | `core.database` | DAO интерфейсы БД | `TranslationHistoryDao`, `InstalledModelDao` | Room DAO |
| [Repositories.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/database/Repositories.kt) | `core.database` | Репозитории истории и моделей | `TranslationHistoryRepository`, `ModelRepository` | Room DAOs |
| [SettingsRepository.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/settings/SettingsRepository.kt) | `core.settings` | Настройки приложения и DataStore | `class SettingsRepository` | Preferences DataStore |
| [SecretStore.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/security/SecretStore.kt) | `core.security` | Шифрование секретов в Keystore | `interface SecretStore`, `class AndroidKeystoreSecretStore` | Android Keystore |
| [Models.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/model/Models.kt) | `core.model` | Модели данных предметной области | `enum class Language`, `enum class EngineMode`, `data class TranslationRequest` | Kotlinx Serialization |
| [ModelProvisioningManager.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/core/model/ModelProvisioningManager.kt) | `core.model` | Инициализатор ресурсов моделей | `class ModelProvisioningManager` | `ModelRepository`, Assets |
| [TranslationRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/TranslationRouter.kt) | `engine.translation` | Маршрутизатор перевода | `class TranslationRouter` | `LocalTranslationEngine`, `OpenAiCompatibleTranslationEngine` |
| [LocalTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/LocalTranslationEngine.kt) | `engine.translation` | Движок оффлайн перевода NLLB | `class LocalTranslationEngine` | `NllbOnnxTranslator`, `NllbModelBundle` |
| [NllbOnnxTranslator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/onnx/NllbOnnxTranslator.kt) | `engine.translation` | ONNX Руководитель инференса NLLB | `class NllbOnnxTranslator` | ONNX Runtime Java API |
| [OpenAiCompatibleTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/OpenAiCompatibleTranslationEngine.kt) | `engine.translation` | Сетевой OpenAI переводчик | `class OpenAiCompatibleTranslationEngine` | OkHttp |
| [AsrEngines.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/asr/AsrEngines.kt) | `engine.asr` | Реализации ASR движков | `class SherpaOnnxAsrEngine`, `class AndroidSystemAsrEngine` | Sherpa-ONNX, SpeechRecognizer |
| [TtsCoordinator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/TtsCoordinator.kt) | `engine.tts` | Координатор синтеза речи | `class TtsCoordinator` | `PiperTtsBackend`, `MeloTtsBackend`, `AudioPlayer` |
| [PiperTtsBackend.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/PiperTtsBackend.kt) | `engine.tts` | Piper ONNX TTS для русского | `class PiperTtsBackend` | ONNX Runtime |
| [MeloTtsBackend.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/MeloTtsBackend.kt) | `engine.tts` | MeloTTS ONNX для китайского | `class MeloTtsBackend` | ONNX Runtime |
| [AudioPlayer.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/AudioPlayer.kt) | `engine.tts` | Аудиоплеер для PCM потока | `class AudioPlayer` | Android `AudioTrack` |
| [OcrRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/ocr/OcrRouter.kt) | `engine.ocr` | Маршрутизатор распознавания OCR | `class OcrRouter` | ML Kit Text Recognition |
| [ScreenCaptureService.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/capture/ScreenCaptureService.kt) | `service.capture` | Служба захвата экрана | `class ScreenCaptureService` | MediaProjection API |
| [OverlayControllers.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/overlay/OverlayControllers.kt) | `service.overlay` | Контроллеры плавающего окна | `class WindowOverlayController` | WindowManager API |
| [DownloadModelWorker.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/feature/modelmanager/DownloadModelWorker.kt) | `feature.modelmanager` | Фоновый фоновый загрузчик моделей | `class DownloadModelWorker` | WorkManager, OkHttp |

---

## 7. Каталог ключевых классов и интерфейсов

### `LocalTranslationEngine`
- **Файл:** [LocalTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/LocalTranslationEngine.kt)
- **Назначение:** Осуществляет локальный нейросетевой перевод текстов с использованием модели NLLB ONNX.
- **Жизненный цикл:** Singleton в `AppContainer`. Инициализируется по первому требованию.
- **Потокобезопасность:** Безопасен для вызова из любых потоков благодаря привязке к `Dispatchers.IO` / `inferenceDispatcher`.

### `TranslationRouter`
- **Файл:** [TranslationRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/TranslationRouter.kt)
- **Назначение:** Оркеструет выбор между локальным движком и сетевым OpenAI-совместимым API на основе выбранного пользователем режима (`AUTO`, `LOCAL_ONLY`, `ONLINE_ONLY`) и правила проверки строгого режима приватности.

### `TtsCoordinator`
- **Файл:** [TtsCoordinator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/TtsCoordinator.kt)
- **Назначение:** Оркеструет работу бекендов синтеза речи (`PiperTtsBackend` для русского языка и `MeloTtsBackend` для китайского языка), управляет их инициализацией, валидацией аудиофайлов в `AudioArtifacts` и передачей в `AudioPlayer`.

---

## 8. Граф основных цепочек вызовов

### Сценарий: Текстовый перевод пользователем
```text
User Types Text -> TextTranslationScreen.onTextChanged()
  -> TextTranslationViewModel.translate()
  -> AppContainer.translationRouter.translate(request)
  -> TranslationRouter.route()
  -> LocalTranslationEngine.translate() (или OpenAiCompatibleTranslationEngine)
  -> NllbOnnxTranslator.translate()
  -> Result returned to TextTranslationViewModel
  -> UI State updated -> Compose renders translated text
```

---

## 9. Граф внешних и внутренних зависимостей

```mermaid
graph TD
    App[RuZhTranslator App] --> ONNX[ONNX Runtime Android 1.19.2]
    App --> Sherpa[Sherpa-ONNX AAR 1.13.4]
    App --> MLKit[Google ML Kit Text Recognition]
    App --> Room[AndroidX Room SQLite 2.6.1]
    App --> WorkMgr[AndroidX WorkManager 2.9.1]
    App --> Compose[Jetpack Compose 2024.10.01]
    App --> OkHttp[OkHttp 4.12.0]
```

---

## 10. Состояние и жизненный цикл

| Хранилище состояния | Класс-владелец | Время жизни | Потокобезопасность |
|---|---|---|---|
| Настройки и токены | `SettingsRepository` (DataStore) | Постоянное (диск) | Thread-safe (`Flow` & Mutex) |
| История перевода | `TranslationHistoryRepository` (Room) | Постоянное (диск) | Thread-safe (Room Dispatchers) |
| Реестр моделей | `ModelRepository` (Room) | Постоянное (диск) | Thread-safe (Room Dispatchers) |
| Кеш API ключей | `AndroidKeystoreSecretStore` | Время процесса | Encrypted SharedPrefs + Keystore |
| Состояние синтеза речи | `TtsCoordinator` | Время процесса | `StateFlow` |

---

## 11. Асинхронность и потоки

Проект использует Kotlin Coroutines с явным разделением диспетчеров в `AppDispatchers`:
- **`AppDispatchers.main` (`Dispatchers.Main`):** Перерисовка UI и обработка пользовательских действий в ViewModels.
- **`AppDispatchers.io` (`Dispatchers.IO`):** Файловые операции, сетевые запросы OkHttp, обращения к SQLite Room.
- **`AppDispatchers.inference` (`Executors.newSingleThreadExecutor().asCoroutineDispatcher()`):** Запуск тяжелого ONNX инференса (NLLB, Piper, MeloTTS) на выделенном потоке во избежание блокировки интерфейса.

---

## 12. Инструкции по сборке, запуску и тестированию

### Требования к окружению
- **OS:** macOS / Linux / Windows
- **JDK:** OpenJDK / JetBrains Runtime 17
- **Android SDK:** Compile SDK 35, NDK 26+
- **Устройство:** Смартфон ARM64-v8a (например, Xiaomi POCO F4 GT)

### Команды сборки и проверки
- **Прогон всех JVM юнит-тестов:**
  ```bash
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  ./gradlew testDebugUnitTest
  ```
- **Сборка и установка на подключенное Android устройство:**
  ```bash
  ./gradlew installDebug
  ```
- **Запуск приложения на устройстве через ADB:**
  ```bash
  adb shell am start -n com.example.ruzhtranslator/.MainActivity
  ```
- **Прогон всех инструментальных тестов на устройстве:**
  ```bash
  ./gradlew connectedAndroidTest
  ```

---

## 13. Карта тестового покрытия

В проекте написано 135 единиц JVM юнит-тестов и 21 инструментальный тест:

| Компонент | Файлы тестов | Покрытие |
|---|---|---|
| Текстовый перевод | `LocalTranslationEngineTest.kt`, `NllbOnnxTranslatorTest.kt`, `TranslationRouterTest.kt` | Полное |
| Синтез речи (TTS) | `TtsCoordinatorTest.kt`, `AudioArtifactsExtTest.kt`, `HardwareTtsMatrixTest.kt` | Полное |
| Распознавание речи | `AsrEngineTest.kt`, `VoiceInputFeatureTest.kt` | Полное |
| Оверлей и захват | `OverlayLayoutTest.kt`, `PipelineComponentsTest.kt` | Полное |
| ViewModels & UI State | `TextTranslationViewModelTest.kt`, `DialogueVoiceHoldTest.kt` | Полное |

---

## 14. Рекомендуемый порядок изучения проекта

1. **[RuZhApplication.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/RuZhApplication.kt) & [AppContainer.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/AppContainer.kt):** Понять порядок инициализации зависимостей приложения.
2. **[TranslationRouter.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/TranslationRouter.kt) & [LocalTranslationEngine.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/translation/LocalTranslationEngine.kt):** Изучить механизм маршрутизации и автономного перевода NLLB ONNX.
3. **[TtsCoordinator.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/TtsCoordinator.kt) & [AudioPlayer.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/engine/tts/AudioPlayer.kt):** Изучить архитектуру оффлайн синтеза речи и воспроизведения PCM.
4. **[ScreenCaptureService.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/capture/ScreenCaptureService.kt) & [OverlayControllers.kt](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/app/src/main/java/com/example/ruzhtranslator/service/overlay/OverlayControllers.kt):** Ознакомиться со службой захвата экрана и графического плавающего оверлея.

---

## 15. Сводка для сторонней нейросети (AI Agent Context)

Проект **RuZhTranslator** представляет собой Clean Architecture Android-приложение на Kotlin 2.0 / Jetpack Compose.
- **Главные точки входа:** `MainActivity.kt`, `RuZhApplication.kt`, `AppContainer.kt`.
- **Архитектура DI:** Использован собственный `AppContainer` (без Hilt/Dagger). Все репозитории и движки являются lazy-свойствами `AppContainer`.
- **Локальный нейросетевой инференс:** Осуществляется через `ONNX Runtime Android 1.19.2` и `Sherpa-ONNX 1.13.4`.
- **Правило модификации:** Ни при каких обстоятельствах не заменять реальную бизнес-логику на стабы, заглушки или фальшивые эмуляции успешного результата (согласно правилам `AGENTS.md`).

---

## 16. Машиночитаемый индекс (YAML Index)

```yaml
project:
  name: "RuZhTranslator"
  type: "Android Application"
  languages:
    - "Kotlin 2.0.21"
    - "Java 17"
  frameworks:
    - "Jetpack Compose 2024.10.01"
    - "Room SQLite 2.6.1"
    - "ONNX Runtime Android 1.19.2"
    - "Sherpa-ONNX 1.13.4"
    - "Google ML Kit Text Recognition 16.0.1"
  entry_points:
    - "com.example.ruzhtranslator.MainActivity"
    - "com.example.ruzhtranslator.RuZhApplication"
    - "com.example.ruzhtranslator.service.capture.ScreenCaptureService"
  build_commands:
    - "./gradlew testDebugUnitTest"
    - "./gradlew installDebug"
  known_problems: []
```
