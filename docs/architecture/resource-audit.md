# Resource Audit Report (RuZhTranslator)

## 1. Executive Summary

This document presents a comprehensive resource audit of the **RuZhTranslator** codebase prior to architectural refactoring. It analyzes ownership, scopes, lifecycle, concurrency risks, and resource management across ONNX Runtime, ML Kit OCR, ASR/TTS engines, MediaProjection screen capture, AudioTrack/AudioRecord PCM streams, and Coroutine Scopes.

---

## 2. Resource Inventory & Lifecycle Analysis

| Resource | Current Creation Site | Owner / Scope | Disposal / Cleanup | Concurrency & Leak Risks |
| :--- | :--- | :--- | :--- | :--- |
| **`OrtEnvironment` & `OrtSession`** | `LocalTranslationEngine` (lazy/per-request) | App-wide Singleton via `DefaultAppContainer` | None (no `close()` call on engine tear-down) | Native ONNX heap leak risk; lack of sequential decoding locks across coroutines |
| **`MlKitRussianOcrEngine`** | `DefaultAppContainer.russianOcrEngine` | Singleton | `close()` exists on engine, but never invoked during app lifecycle | Unclosed ML Kit Native C++ models if Overlay service stops |
| **`MlKitChineseOcrEngine`** | `DefaultAppContainer.chineseOcrEngine` | Singleton | `close()` exists on engine, but never invoked during app lifecycle | Chinese model native memory retained in background |
| **`MediaProjection` & `VirtualDisplay`** | `ScreenCaptureService` / `MediaProjectionScreenshotter` | Foreground Service | Explicit `stop()` / `release()` in service `onDestroy` | Orientation change / unhandled service teardown can leak `VirtualDisplay` |
| **`ImageReader` & `Image`** | `MediaProjectionScreenshotter` | Service / Capture component | `image.close()` on acquired image | No conflated buffer queue; frame accumulation risk under high UI frame rates |
| **`AudioRecord`** | `AudioCaptureManager` | `VoiceTranslationCoordinator` | `stop()` / `release()` on capture stop | Worker thread loop cancellation race condition |
| **`AudioTrack` / `PcmAudioPlayer`** | `PcmAudioPlayer` inside `TtsCoordinator` | Voice Coordinator | `stop()` and `release()` after play | Rapid repeated TTS playback re-creates `AudioTrack` without buffer pooling |
| **`SpeechRecognizer` (Android ASR)** | `AndroidSystemAsrEngine` | AsrRouter / Voice Coordinator | `destroy()` in `close()` | Must be created & destroyed on Main thread; risk of callback leaks |
| **`PiperTtsBackend` & `MeloTtsBackend`** | `TtsCoordinator` | Singleton | Native C++/ONNX heap | Re-created without central budget check during memory pressure |
| **`CoroutineScope`** | Global / ViewModel scopes | Ad-hoc scopes | Cancelled with ViewModel | Unscoped background operations run on `Dispatchers.Default` without rate limiting |

---

## 3. High-Risk Findings & Architectural Constraints

1. **Unbounded Singleton Lifetime in `AppContainer`**: Heavy neural engines (OCR, ASR, TTS, NMT) are instantiated as singletons inside `DefaultAppContainer` and remain in memory for the lifetime of the process.
2. **Missing Feature Scopes**: No explicit session scopes (`TranslationSessionScope`, `VoiceSessionScope`, `OverlaySessionScope`) exist to release resources when screen translation or voice dialog is closed.
3. **No Request ID / Stale Result Protection**: Rapid typing or fast screen capture can process outdated inputs and publish stale translations over newer ones.
4. **Lack of Conflated OCR Pipeline**: `MediaProjection` frame capture produces images without a conflated channel, risking backlog and memory growth during fast screen updates.
5. **Absence of Central Resource Budget Manager**: The app does not track memory pressure (`onTrimMemory`) or enforce limits on total active heavy models.

---

## 4. Proposed Mitigation & Refactoring Roadmap

- **Phase 1**: Introduce `CloseableRegistry`, `AppDispatchers`, and `ResourceBudgetManager`.
- **Phase 2**: Implement explicit `FeatureScope` hierarchy (`TranslationSessionScope`, `VoiceSessionScope`, `OverlaySessionScope`).
- **Phase 3**: Enforce request IDs and conflated pipelines for OCR and Voice.
- **Phase 4**: Complete ONNX Encoder/Decoder pipeline split with INT8/FP16 backend selection.
- **Phase 5**: Enhance Glossary, Protected Spans, VAD, and Streaming TTS.
