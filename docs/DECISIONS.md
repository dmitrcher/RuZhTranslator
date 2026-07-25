# Architecture & Implementation Decisions (DECISIONS.md)

1. **Single Gradle Module (`:app`)**:
   - To maximize build stability and minimize inter-module dependency complexity during initial continuous build, the architecture uses clear package-level decoupling (`core/`, `feature/`, `engine/`, `service/`, `ui/`) inside a single `:app` module.

2. **Manual Dependency Injection (`AppContainer`)**:
   - `AppContainer` (and `DefaultAppContainer`) is used instead of Dagger/Hilt/KSP to eliminate annotation processor codegen friction and enable instant, robust instantiation of repositories and engine routers.

3. **Engine Routing Architecture**:
   - `TranslationRouter`, `AsrRouter`, `TtsRouter`, and `OcrRouter` decouple UI components from direct provider implementations.
   - Modes supported: `LOCAL_ONLY`, `ONLINE_ONLY`, `AUTO`.
   - Security constraints strictly enforced: No online network request is fired if Privacy Mode is enabled or explicit user consent is absent.

4. **Secrets & Key Storage**:
   - `AndroidKeystoreSecretStore` uses AES/GCM encryption via standard Android Keystore to encrypt API keys before persisting in DataStore/SharedPreferences.
   - API keys are never stored in `strings.xml`, `BuildConfig`, logcat, or error messages.

5. **Local ML Models Catalog & Download Management**:
   - Catalog defined in `app/src/main/assets/model_catalog.json`.
   - WorkManager `DownloadModelWorker` handles background downloads into `.part` temporary files, verifies SHA-256 integrity, and moves atomically to `filesDir/models/<model_id>/<version>/`.
   - Models without confirmed downloadable URLs are kept disabled in catalog (`"enabled": false`) with full runtime loader compatibility ready for local offline asset placement.

6. **Screen Translation & MediaProjection**:
   - `ScreenCaptureService` runs as a Foreground Service with `android:foregroundServiceType="mediaProjection"`.
   - Screen overlay managed via WindowManager `TYPE_APPLICATION_OVERLAY`.
   - Image reading handled safely without leaking `Image` or `Bitmap` frames.

7. **Voice & Dialogue Mode**:
   - Audio recorded via `AudioCaptureManager` (AudioRecord with PCM 16-bit Mono).
   - Local VAD & ASR pipeline controlled by explicit state machine (`ConversationState`).
