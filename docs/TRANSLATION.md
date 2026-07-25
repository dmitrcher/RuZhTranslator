# Translation Engines & Routing (TRANSLATION.md)

## Routing Strategy

`TranslationRouter` evaluates requests based on `EngineMode`:
- `LOCAL_ONLY`: Routes to `LocalTranslationEngine`. If local offline models/dictionaries are unavailable, returns `ModelNotInstalledException` rather than fallback to network.
- `ONLINE_ONLY`: Routes to `OpenAiCompatibleTranslationEngine`. Requires Privacy Mode to be `OFF` and API Key configured in Keystore.
- `AUTO`: Prefers `LocalTranslationEngine`. If local model is not installed and user has enabled cloud fallback, uses `OpenAiCompatibleTranslationEngine`.

## Russian ↔ Simplified Chinese Nuances
- Direct Ru ↔ Zh neural translation is supported by cloud models (e.g. `gpt-4o-mini` / `deepseek-chat`).
- Local ML Kit or ONNX models may route Russian ↔ English ↔ Chinese internally if direct pair model weights are absent.
- The router preserves numerical expressions, line breaks, and punctuation across translations.
