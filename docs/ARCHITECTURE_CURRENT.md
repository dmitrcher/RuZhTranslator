# RuZhTranslator — Current Baseline Architecture (Stage 0 Audit)

> **Generated:** 2026-08-06  
> **Commit:** Baseline prior to architectural modernization

---

## 1. Overview & Current Structure

RuZhTranslator is currently structured as a monolithic single-module project (`:app`).

```
:app
 ├── core/
 │    ├── database/ (Room DB: AppDatabase, InstalledModelDao, TranslationHistoryDao)
 │    ├── model/ (Models.kt)
 │    ├── resource/ (ResourceBudgetManager)
 │    ├── security/ (AndroidKeystoreSecretStore)
 │    ├── settings/ (SettingsRepository DataStore)
 │    └── util/ (AppLogger)
 ├── engine/
 │    ├── asr/ (AsrRouter, AsrEngines, VoiceActivityDetector)
 │    ├── ocr/ (OcrRouter, MlKit engines, ImagePreprocessor)
 │    ├── translation/ (LocalTranslationEngine, OpenAiCompatibleTranslationEngine, TranslationRouter)
 │    └── tts/ (TtsCoordinator, PiperTtsBackend, MeloTtsBackend, TtsImplementations)
 ├── feature/
 │    ├── diagnostics/
 │    ├── history/
 │    ├── modelmanager/ (DownloadModelWorker)
 │    ├── screen/ (ScreenTranslationCoordinator)
 │    ├── settings/
 │    ├── text/
 │    └── voice/ (VoiceTranslationCoordinator)
 ├── service/
 │    └── capture/ (ScreenCaptureService)
 └── AppContainer.kt (Global Monolithic Service Locator)
```

---

## 2. Identified Anti-Patterns & Simulated Behaviors to Eliminate

1. **Global Monolithic Composition Root (`AppContainer.kt`)**:  
   `AppContainer` references all database, engine, and feature coordinators, requiring manual forwarding via `ViewModelProvider.Factory` across `RuZhNavHost`.

2. **Simulated Model Fallbacks in `DownloadModelWorker`**:  
   Calls `initializeLocalDemoModel()` on network/download errors, creating dummy weights string `RU_ZH_MODEL_WEIGHTS_BINARY_V1` and marking models as `INSTALLED`.

3. **Infinite Flow Collect in `OpenAiCompatibleTranslationEngine`**:  
   Uses `settingsRepository.settingsFlow.collect` within suspended `translate()`, which can block HTTP requests indefinitely.

4. **Inaccurate Model Catalog (`model_catalog.json`)**:  
   Lists single `.bin` file downloads for multi-part ONNX models without valid SHA-256 hashes or runtime verification probes.

5. **Un-typed String States in Room**:  
   `InstalledModelEntity.state` mixes state codes, progress percentages, and error messages into a single un-typed string.

6. **Tests Preserving Synthetic Fallbacks**:  
   Unit test suites pass dummy file paths (e.g. `/fake/path/model.onnx`) or zero-byte arrays and expect successful results.

---

## 3. Immediate Action Plan

- **Stage 1**: Remove demo model fallback, zero-PCM output, hardcoded ASR status messages, and infinite flow collect.
- **Stage 2**: Modularize codebase into `:core:model`, `:core:common`, `:domain`, `:data`, `:engine:*`, `:feature`, `:app`, `:core:testing`.
- **Stage 3**: Refactor persistence (Room migrations, DataStore domain mappings, MockWebServer API client tests).
- **Stage 4**: Standardize Engine adapters & contracts.
- **Stage 5**: Migrate to Hilt DI and Unidirectional Data Flow (UDF).
- **Stage 6 & 7**: Physical device verification & final architecture audit (`docs/ARCHITECTURE_TARGET.md`).
