# RuZhTranslator — Target Modular Architecture (Stage 7 Final Documentation)

> **Document Version:** 1.0  
> **Status:** Approved Target Architecture Specification

---

## 1. Modular Architecture Overview

```text
:app
 ├── Application (RuZhApplication @HiltAndroidApp)
 ├── MainActivity (@AndroidEntryPoint)
 ├── ProcessTextActivity
 └── ScreenCaptureService (Foreground Service)

:feature (Compose Screens, ViewModels, UDF)
 ├── text (TextTranslationScreen, TextTranslationViewModel)
 ├── voice (DialogueTranslationScreen, DialogueTranslationViewModel)
 ├── screen (ScreenTranslationScreen, ScreenTranslationViewModel)
 ├── modelmanager (ModelManagerScreen, ModelManagerViewModel)
 ├── settings (SettingsScreen, SettingsViewModel)
 └── diagnostics (DiagnosticsScreen, DiagnosticsViewModel)

:engine:vision (ML Kit OCR, Layout & Geometry)
:engine:speech (System ASR/TTS, Sherpa/Piper/Melo Adapters, PCM Pipelines)
:engine:translation (NLLB ONNX Adapter, OpenAI API Client, Tokenizer)

:data (Room DB, DataStore, SecretStore, ModelInstaller, OkHttp, Mappers)
:domain (Interfaces, UseCases, TranslationPolicy, CloudAccessPolicy)
:core:common (AppDispatchers, Clock, AppLogger, Redactor)
:core:model (Domain Data Classes, Enums, Typed Failures)
:core:testing (Test Fixtures & Test Doubles)
```

---

## 2. Dependency Graph Rules

```text
:app -> :feature, :data, :engine:translation, :engine:speech, :engine:vision
:feature -> :domain, :core:model, :core:common
:engine:* -> :domain, :core:model, :core:common
:data -> :domain, :core:model, :core:common
:domain -> :core:model, :core:common
:core:model -> (no dependencies)
:core:common -> :core:model
```

---

## 3. Key Architectural Principles Enforced

1. **Strict Privacy Mode Prohibition**:  
   `DefaultCloudAccessPolicy` enforces that when `privacyModeEnabled == true`, zero HTTP requests leave the device, regardless of API key presence or settings.

2. **Honest ML Runtime Reporting**:  
   If model weights/artifacts are absent or corrupt, engines report `Unavailable` or `ModelNotInstalled`. No dummy dictionaries, zero-PCM buffers, or fake transcripts are emitted.

3. **Atomic Model Installation**:  
   `ModelInstaller` downloads into temporary `.part` files, verifies SHA-256 checksums and file sizes, runs runtime smoke checks, and renames directory atomically before marking state as `INSTALLED`.

4. **Hilt Constructor Injection**:  
   All ViewModels, Workers, Services, and Repositories obtain dependencies via Hilt dependency injection, eliminating manual Service Locators and `AppContainer`.

5. **Physical Device Verification Protocol**:  
   Final acceptance includes unit/contract test suites, MockWebServer zero-request verification, and on-device validation of microphone PCM recording, screen capture overlay, and audio playback.
