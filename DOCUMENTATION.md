# RuZhTranslator — Project Documentation

> **Last updated:** 2026-07-30  
> This document is automatically updated after every significant code change.

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Architecture](#2-architecture)
3. [Core Models](#3-core-models)
4. [Translation Pipeline](#4-translation-pipeline)
5. [TTS Pipeline](#5-tts-pipeline)
6. [ASR Pipeline](#6-asr-pipeline)
7. [OCR & Screen Translation](#7-ocr--screen-translation)
8. [Overlay Layout Engine](#8-overlay-layout-engine)
9. [Settings](#9-settings)
10. [History](#10-history)
11. [Test Coverage Map](#11-test-coverage-map)
12. [Known Limitations & TODOs](#12-known-limitations--todos)

---

## 1. Project Overview

**RuZhTranslator** is an offline-first Russian ↔ Chinese translation application for Android. It supports text translation, voice input with speech recognition, real-time screen OCR translation via system overlay, and TTS (text-to-speech) output.

### Key Features

| Feature | Status | Mode |
|---|---|---|
| Text translation (manual input) | ✅ Implemented | Local + Cloud fallback |
| Voice input → auto-translate | ✅ Implemented | ASR → TranslationRouter |
| Screen OCR overlay translation | ✅ Implemented | Local OCR + Translation |
| Russian TTS (Piper ONNX) | ✅ Implemented | On-device |
| Chinese TTS (MeloTTS ONNX) | ✅ Implemented | On-device |
| Translation history | ✅ Implemented | Room DB |
| Privacy mode | ✅ Implemented | Blocks all network |
| Cloud fallback (Google GTX) | ✅ Implemented | Auto mode |
| OpenAI-compatible API | ✅ Implemented | Optional API key |

---

## 2. Architecture

```
┌──────────────────────────────────────────────────────────┐
│                        UI Layer                          │
│  TextTranslationScreen   DialogueTranslationScreen       │
│  ScreenTranslationScreen SettingsScreen  HistoryScreen   │
└────────────────────────┬─────────────────────────────────┘
                         │ ViewModel
┌────────────────────────▼─────────────────────────────────┐
│                    Feature Layer                         │
│  TextTranslationViewModel   DialogueTranslationViewModel │
│  VoiceTranslationCoordinator  ScreenTranslationCoordinator│
└──┬───────────────────────────────────────────────────────┘
   │
┌──▼────────────────────────────────────────────────────────┐
│                    Engine Layer                           │
│                                                           │
│  Translation:  TranslationRouter                         │
│    ├── LocalTranslationEngine (Glossary + NLLB ONNX)     │
│    └── OpenAiCompatibleTranslationEngine (Cloud/GTX)     │
│                                                           │
│  ASR:          AsrRouter                                  │
│    ├── RussianAsrEngine (Sherpa-ONNX + System fallback)  │
│    └── ChineseAsrEngine (Sherpa-ONNX + System fallback)  │
│                                                           │
│  TTS:          TtsCoordinator                             │
│    ├── PiperTtsBackend  (Russian, 22050 Hz)              │
│    └── MeloTtsBackend   (Chinese, 44100 Hz)              │
│                                                           │
│  OCR:          OcrRouter                                  │
│    ├── MlKitRussianOcrEngine                             │
│    └── MlKitChineseOcrEngine                             │
└──┬────────────────────────────────────────────────────────┘
   │
┌──▼────────────────────────────────────────────────────────┐
│                     Data Layer                            │
│  SettingsRepository (DataStore)                          │
│  ModelRepository    (Room DB)                            │
│  TranslationHistoryRepository (Room DB)                  │
│  SecretStore        (Android Keystore)                   │
└───────────────────────────────────────────────────────────┘
```

### Dependency Injection

All dependencies are wired via `DefaultAppContainer` (manual DI, no Hilt/Dagger). The container is instantiated in `RuZhApplication` and injected into `Activity`/`ViewModel` via `ViewModelProvider.Factory`.

---

## 3. Core Models

Defined in `core/model/Models.kt`.

### Language

```kotlin
enum class Language {
    RUSSIAN,           // toCode() = "ru",    toNllbCode() = "rus_Cyrl"
    CHINESE_SIMPLIFIED,// toCode() = "zh",    toNllbCode() = "zho_Hans"
    CHINESE_TRADITIONAL// toCode() = "zh-TW", toNllbCode() = "zho_Hant"
}
```

### LanguageDetector

**File:** `core/util/LanguageDetector.kt`

- `detectLanguage(text: String): Language?` — analyzes Unicode code points (`Character.UnicodeBlock.CYRILLIC` vs `CJK_UNIFIED_IDEOGRAPHS`) to identify text script.
- Automatically adjusts source and target languages in `TextTranslationViewModel` and `VoiceTranslationCoordinator` to prevent directional language mismatches.

### EngineMode

```kotlin
enum class EngineMode {
    LOCAL_ONLY,   // Only local ONNX / glossary
    ONLINE_ONLY,  // Only cloud API (blocked if privacy mode)
    AUTO          // Local first, cloud fallback if local fails
}
```

### TranslationRequest

```kotlin
data class TranslationRequest(
    val text: String,
    val sourceLanguage: Language,
    val targetLanguage: Language,
    val mode: EngineMode = EngineMode.AUTO
)
```

### TranslationResult (sealed)

```kotlin
sealed interface TranslationResult {
    data class Success(translatedText, engineId, isOffline, latencyMs, diagnostics)
    data class Failure(error: TranslationError, userMessage, engineId, isOffline, latencyMs, diagnostics)
}
```

### TranslationError

| Error | Meaning |
|---|---|
| `MODEL_NOT_INSTALLED` | ONNX model file not present on device |
| `MODEL_CORRUPTED` | ONNX model file failed checksum |
| `TOKENIZER_NOT_FOUND` | Tokenizer vocab file missing |
| `TOKENIZATION_FAILED` | Input could not be tokenized |
| `ENCODER_FAILED` / `DECODER_FAILED` | ONNX inference error |
| `DETOKENIZATION_FAILED` | Output token decoding error |
| `UNSUPPORTED_LANGUAGE_PAIR` | Language pair not supported |
| `SEQUENCE_TOO_LONG` | Input exceeds max token limit |
| `OUT_OF_MEMORY` | Device RAM insufficient |
| `ONLINE_API_UNAVAILABLE` | Cloud API unreachable or HTTP error |
| `PRIVACY_MODE_BLOCKED_FALLBACK` | Network blocked by privacy mode setting |
| `API_KEY_MISSING` | No OpenAI API key configured |

---

## 4. Translation Pipeline

```
User input / ASR result
        │
        ▼
TranslationRequest (text, sourceLang, targetLang, mode)
        │
        ▼
TranslationRouter.translate(request)
        │
        ├─ [Privacy mode ON] ──────────→ LocalTranslationEngine only
        │
        ├─ [LOCAL_ONLY] ───────────────→ LocalTranslationEngine
        │
        ├─ [ONLINE_ONLY] ──────────────→ OpenAiCompatibleTranslationEngine
        │                                (blocked if cloudAllowed=false)
        │
        └─ [AUTO] ─────────────────────→ LocalTranslationEngine
                │                              │ Success? → return
                │                              ↓ Failure?
                └──────────────────────→ OpenAiCompatibleTranslationEngine
                                               │ has API key? → OpenAI API
                                               └─ no key → Free GTX endpoint
```

### LocalTranslationEngine

**File:** `engine/translation/LocalTranslationEngine.kt`

1. Checks if the language pair is supported (`RUSSIAN ↔ CHINESE_SIMPLIFIED`).
2. **Glossary lookup** (DefaultTranslationGlossary) — fast O(1) dictionary for ~25 common words per direction.
3. **NLLB ONNX model** — checks if the model file is installed on disk. If not → returns `MODEL_NOT_INSTALLED` failure.
4. Diagnostic metadata attached to every result.

**Engine ID:** `"local-ru-zh-v1"`

### ASR Speech Recognition Pipeline

**File:** `engine/asr/AsrEngines.kt`, `engine/asr/AsrEngine.kt`

- Supported engines: `AndroidSystemAsrEngine` (primary), `RussianAsrEngine` & `ChineseAsrEngine` (ONNX Sherpa fallbacks).
- Speech output flows into `onSpeechRecognized` -> `translationRouter.translate()` -> `ttsCoordinator.speakTranslatedText()`.
- **Push-to-Talk (Hold-to-Record) & Tap-to-Talk**:
  - **Holding button down**: Speech recording proceeds continuously while the button is held down. Releasing the button stops recording immediately and starts speech recognition and translation.
  - **Short Tap (< 250ms)**: Standard speech recognition — listens until the speaker finishes talking (silence detection), then starts recognition and translation.
- **Top Build Information Header**:
  - Displays dynamic build metadata (`Сборка №1 (v1.0.0) • YYYY-MM-DD HH:mm:ss`) generated in `BuildConfig` at the top of the application screen.

### DefaultTranslationGlossary

**File:** `engine/translation/TranslationGlossary.kt`

- Stores ~25 Russian → Chinese and ~22 Chinese → Russian word mappings.
- Performs a case-insensitive, trimmed exact-match lookup.
- Returning `GlossaryResult(translatedText, matchedEntries)` on hit, `null` on miss.
- Can be replaced by `DisabledTranslationGlossary` for isolated unit tests.

### OpenAiCompatibleTranslationEngine

**File:** `engine/translation/OpenAiCompatibleTranslationEngine.kt`

Two translation paths:
1. **OpenAI-compatible API** — used when an API key is stored in the Android Keystore (`openai_api_key` alias).
2. **Free Google GTX endpoint** — used when no API key is present: `https://translate.googleapis.com/translate_a/single?client=gtx&...`

**Engine ID:** `"openai-compatible"` / `"online-free-web"`

### TranslationBatcher

**File:** `engine/translation/TranslationBatcher.kt`

Used by the screen OCR overlay to translate multiple text regions in parallel:
- Accepts a `List<SemanticTextRegion>` from OCR.
- Uses a `ConcurrentHashMap` cache keyed by `(sourceText, srcLang, tgtLang, engineId)`.
- On router failure, falls back to returning the source text unchanged.
- Cache is invalidated between OCR refresh cycles via `clearCache()`.

---

## 5. TTS Pipeline

```
translatedText + language
        │
        ▼
TtsCoordinator.speakTranslatedText(text, language)
        │
        ├─ [Empty text guard] → no-op
        ├─ splitIntoChunks(text, maxChunkSize=180)
        │
        ├─ [Chinese/Traditional] → MeloTtsBackend (44100 Hz ONNX)
        └─ [Russian]             → PiperTtsBackend (22050 Hz ONNX)
                │
                ▼ GeneratedAudio (FloatArray + sampleRate)
                │
        AudioArtifacts.analyze(audio) → validate (fatal errors only)
                │
                ▼
        AudioPlayer.play(audio, backendLabel) → AudioTrack
```

### TtsCoordinator

**File:** `engine/tts/TtsCoordinator.kt`

- `speakTranslatedText(text, language)` — entry point; cancels current job and starts new.
- `splitIntoChunks(text, maxChunkSize=180)` — splits at sentence punctuation (`. ! ? ; 。 ！ ？ \n`) then at commas/spaces if needed.
- `stop()` — cancels ongoing job, stops AudioPlayer, signals backends to cancel.
- TtsState flow: `Idle → Initializing → Synthesizing → Playing → Idle` (or `Stopped`/`Error`).

### AudioArtifacts

**File:** `engine/tts/AudioArtifacts.kt`

- `analyze(audio: GeneratedAudio)` — computes RMS, min, max, duration, NaN count, Infinity count, zero count.
- **Fatal errors** (throw): empty samples, invalid sample rate, all NaN/Infinity.
- **Non-fatal warnings** (log only): RMS outside recommended range, duration outside expected range.

### Model Specs

| Backend | Sample Rate | Model Size | SHA-256 (first 16 chars) |
|---|---|---|---|
| Piper (Russian) | 22,050 Hz | ~60 MB | `75c9f1117d5e4a62` |
| Melo (Chinese) | 44,100 Hz | ~163 MB | `bf30582eb1b01225` |

---

## 6. ASR Pipeline

```
AudioCaptureManager (microphone PCM stream)
        │
        ▼
AsrRouter.getEngine(language)
        │
        ├─ Language.RUSSIAN         → RussianAsrEngine
        └─ Language.CHINESE_SIMPLIFIED → ChineseAsrEngine
                │
                ▼ Flow<AsrPartialResult>
                │   partialResult.isFinal == false → update "recognizing" UI
                │   partialResult.isFinal == true  → call onSpeechRecognized(text, lang)
                │
                ▼
TextTranslationViewModel.onSpeechRecognized(text, sourceLang)
        │ sets sourceText, calculates targetLang, calls translate()
        ▼
TranslationRouter.translate(...)
```

### AsrPartialResult

```kotlin
data class AsrPartialResult(
    val text: String,
    val isFinal: Boolean,
    val confidence: Float? = null
)
```

Engines fall back to Android System Speech Recognition when Sherpa-ONNX models are not installed.

---

## 7. OCR & Screen Translation

```
ScreenCaptureService (MediaProjection API)
        │ Bitmap frames
        ▼
OcrRouter
        ├─ MlKitRussianOcrEngine (ML Kit Latin/Cyrillic)
        └─ MlKitChineseOcrEngine (ML Kit Chinese)
        │
        ▼ List<OcrBlock>
        │
SemanticRegionBuilder
        │ groups OCR lines into SemanticTextRegion clusters
        ▼
TranslationBatcher.translateBatch(regions, srcLang, tgtLang)
        │ parallel async translation with in-memory cache
        ▼ List<TranslatedRegion>
        │
TranslationLayoutEngine.layout(region, request)
        │ picks EXACT_REPLACEMENT / EXPANDED_REPLACEMENT / CALLOUT_CARD / SUBTITLE
        ▼ List<RenderRegion>
        │
OverlayControllers (Android WindowManager View layers)
```

### Render Modes

| Mode | Description |
|---|---|
| `EXACT_REPLACEMENT` | Text fits in the exact source bounds |
| `ADAPTIVE_REPLACEMENT` | Text fits after adaptive size reduction |
| `EXPANDED_REPLACEMENT` | Bounds expanded up to configured ratio |
| `CALLOUT_CARD` | Dark card placed beside or near the source |
| `SUBTITLE` | Full-width strip at screen bottom |

---

## 8. Overlay Layout Engine

### OverlayDensityEvaluator

**File:** `service/overlay/layout/OverlayDensityEvaluator.kt`

- Returns `isOvercrowded=true` when:
  - More than 15 render regions exist, OR
  - Combined region area exceeds 45% of the overlay surface.

### TextSizeFitter

**File:** `service/overlay/layout/TextSizeFitter.kt`

- Binary search between `minimumSizePx` and `maximumSizePx`.
- Uses Android `StaticLayout` to measure actual wrapped text height.
- Returns `TextFitResult(fittedTextSizePx, lineCount, totalHeightPx, overflowed)`.

### BackgroundMasking

**File:** `service/overlay/layout/BackgroundMasking.kt`

- `BackgroundColorSampler.sampleColor(bitmap, bounds)` — samples border pixels of the source text region to determine the dominant background color.
- `TextContrastResolver.calculateContrastingTextColor(bgColor)` — applies the W3C perceived luminance formula:
  - Luminance > 0.5 → `Color.BLACK`
  - Luminance ≤ 0.5 → `#FFD700` (Gold)

### SourceTextMetricsEstimator

**File:** `service/overlay/layout/SourceTextMetricsEstimator.kt`

- Estimates font height in pixels from OCR symbol/element/line heights.
- Falls back through: symbol heights → element heights → line heights → `32f` default.

---

## 9. Settings

**File:** `core/settings/SettingsRepository.kt`

Settings are persisted in Android DataStore under the name `"ruzh_settings"`.

| Key | Type | Default | Description |
|---|---|---|---|
| `source_language` | String | `RUSSIAN` | Source language enum name |
| `target_language` | String | `CHINESE_SIMPLIFIED` | Target language enum name |
| `engine_mode` | String | `AUTO` | Translation engine mode |
| `selected_local_translator` | String | `local-ru-zh-v1` | Local engine model ID |
| `selected_online_translator` | String | `openai-compatible` | Cloud engine ID |
| `selected_ru_asr` | String | `asr-ru-sherpa` | Russian ASR model |
| `selected_zh_asr` | String | `asr-zh-sherpa` | Chinese ASR model |
| `selected_ru_tts` | String | `tts-ru-piper` | Russian TTS model |
| `selected_zh_tts` | String | `tts-zh-melo` | Chinese TTS model |
| `speech_rate` | Float | `1.0f` | TTS playback speed |
| `auto_tts` | Boolean | `false` | Auto-speak after translation |
| `cloud_allowed` | Boolean | `true` | Allow cloud translation fallback |
| `cloud_image_allowed` | Boolean | `false` | Allow sending images to cloud |
| `cloud_audio_allowed` | Boolean | `false` | Allow sending audio to cloud |
| `openai_endpoint` | String | `https://api.openai.com/v1` | OpenAI API base URL |
| `openai_model` | String | `gpt-4o-mini` | OpenAI model name |
| `save_history` | Boolean | `true` | Save translations to DB |
| `save_source_text` | Boolean | `true` | Include source text in history |
| `privacy_mode` | Boolean | `false` | Block all network requests |
| `debug_logging` | Boolean | `false` | Verbose debug logging |

The OpenAI API key is stored separately in the **Android Keystore** via `AndroidKeystoreSecretStore` under the alias `"openai_api_key"`.

### Key Methods

| Method | Description |
|---|---|
| `updateSourceLanguage(lang)` | Atomically writes source language |
| `updateTargetLanguage(lang)` | Atomically writes target language |
| `updateLanguages(src, tgt)` | Atomically writes both in one DataStore edit |
| `swapLanguages()` | Read-modify-write swap of source ↔ target |
| `updateEngineMode(mode)` | Updates translation engine mode |
| `updatePrivacyMode(enabled)` | Enables/disables privacy mode |
| `updateCloudAllowed(allowed)` | Enables/disables cloud fallback |
| `getApiKey()` | Reads API key from Keystore |
| `saveApiKey(key)` | Saves API key to Keystore |
| `deleteApiKey()` | Deletes API key from Keystore |

---

## 10. History

**File:** `core/database/TranslationHistoryRepository.kt`

Translation results are optionally saved to a Room database.

### TranslationHistoryEntity

| Column | Type | Description |
|---|---|---|
| `id` | Long (PK autoincrement) | Row identifier |
| `sourceText` | String | Original input text |
| `translatedText` | String | Translation result |
| `sourceLanguage` | String | Source language code |
| `targetLanguage` | String | Target language code |
| `engineId` | String | Which engine produced result |
| `isOffline` | Boolean | Was translation offline? |
| `latencyMs` | Long | Translation latency |
| `timestamp` | Long | Unix timestamp (ms) |
| `favorite` | Boolean | User-starred |

### DAO Methods

| Method | Description |
|---|---|
| `getAllHistory()` | Flow of all history, newest first |
| `getFavorites()` | Flow of favorited items only |
| `insert(entity)` | Insert new history item |
| `setFavorite(id, flag)` | Toggle favorite |
| `deleteById(id)` | Delete single item |
| `clearAll()` | Wipe entire history |

---

## 11. Test Coverage Map

| Test File | Classes Covered | Test Count |
|---|---|---|
| `LocalTranslationEngineTest.kt` | `LocalTranslationEngine`, `Language` (NLLB codes) | 7 |
| `TranslationRouterTest.kt` | `TranslationRouter`, `LocalTranslationEngine` | 2 |
| `VoiceTranslationTest.kt` | `TextTranslationViewModel`, `TranslationRouter` | 10 |
| `TtsEngineTest.kt` | `AudioArtifacts.analyze`, `ModelSpecs` | 3 |
| `AsrEngineTest.kt` | ASR engine basic wiring | varies |
| `OcrPipelineTest.kt` | OCR pipeline basic wiring | varies |
| **`GlossaryTest.kt`** *(new)* | `DefaultTranslationGlossary`, `DisabledTranslationGlossary` | 9 |
| **`TranslationRouterExtTest.kt`** *(new)* | `TranslationRouter` (all modes + privacy) | 9 |
| **`TranslationBatcherTest.kt`** *(new)* | `TranslationBatcher` (cache, batch, failure) | 7 |
| **`TtsCoordinatorTest.kt`** *(new)* | `TtsCoordinator.splitIntoChunks`, state mgmt | 8 |
| **`AudioArtifactsExtTest.kt`** *(new)* | `AudioArtifacts.analyze` (NaN, Inf, RMS, duration) | 6 |
| **`SettingsRepositoryTest.kt`** *(new)* | `FakeSettingsRepository` (all update methods) | 13 |
| **`EnumCoverageTest.kt`** *(new)* | All enums + sealed classes | 14 |
| **`OverlayLayoutTest.kt`** *(new)* | `OverlayDensityEvaluator`, `TextContrastResolver`, `BackgroundColorSampler` | 10 |
| **`TestHelpers.kt`** *(new)* | Shared fakes: `FakeSettingsRepository`, `FakeModelDao`, `FakeTtsCoordinator`, `TestHistoryDao`, `FakeSecretStore` | — |

**Total estimated: ~98+ unit tests** (33 original + ~65 new)

---

## 12. Known Limitations & TODOs

| ID | Area | Description |
|---|---|---|
| L-01 | Translation | NLLB ONNX neural model is not yet implemented. All local translation uses the word-level glossary (25 words) or falls back to cloud. |
| L-02 | Translation | Free Google GTX API is unofficial and may change without notice. |
| L-03 | TTS | `TextSizeFitter` unit tests require Android runtime (StaticLayout). Tests are only in `androidTest`. |
| L-04 | ASR | Sherpa-ONNX ASR model files are not bundled; app falls back to Android System Speech Recognition. |
| L-05 | OCR | Screen translation requires `SYSTEM_ALERT_WINDOW` and `CAPTURE_VIDEO_OUTPUT` permissions; may require user grant on every session. |
| L-06 | Privacy | `cloudImageAllowed` and `cloudAudioAllowed` are stored but not yet enforced in the OCR/ASR pipelines. |
| L-07 | Glossary | `DefaultTranslationGlossary` is an in-memory singleton. Multi-thread concurrent writes to `isEnabled` are not synchronized. |
| L-08 | History | History database does not support export/import. |

---

*End of documentation. Update this file after every architectural change, new engine, or feature addition.*
