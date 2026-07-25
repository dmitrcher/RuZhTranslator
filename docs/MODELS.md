# Local ML Models Documentation (MODELS.md)

## Model Catalog Overview

The application supports local offline inference for ASR (Speech Recognition), TTS (Speech Synthesis), VAD (Voice Activity Detection), and OCR (Optical Character Recognition).

### 1. Speech Recognition (ASR)
- **Russian ASR (`asr-ru-sherpa`)**:
  - Model architecture: sherpa-onnx Zipformer / Whisper-tiny Russian ONNX.
  - Runtime: `sherpa-onnx` JNI / ONNX Runtime.
  - Files required: `encoder.onnx`, `decoder.onnx`, `tokens.txt`.
- **Chinese ASR (`asr-zh-sherpa`)**:
  - Model architecture: sherpa-onnx Zipformer Chinese ONNX.
  - Runtime: `sherpa-onnx` JNI / ONNX Runtime.
  - Files required: `encoder.onnx`, `decoder.onnx`, `tokens.txt`.

### 2. Speech Synthesis (TTS)
- **Russian TTS (`tts-ru-piper`)**:
  - Model architecture: Piper Russian (ru_RU-denis-medium / ru_RU-dmitri-medium) ONNX.
  - Runtime: `piper-onnx` / `sherpa-onnx`.
- **Chinese TTS (`tts-zh-melo`)**:
  - Model architecture: MeloTTS / sherpa-onnx Chinese TTS ONNX.
  - Runtime: `sherpa-onnx`.
- **System Fallback**: Android native `TextToSpeech` engine is used when local neural models are not yet downloaded.

### 3. Voice Activity Detection (VAD)
- **Silero VAD (`vad-silero-v4`)**:
  - Runtime: ONNX Runtime / sherpa-onnx.
  - Purpose: Detect speech start and end boundaries during dialogue.

### 4. Text Recognition (OCR)
- **ML Kit Text Recognition (V2)**:
  - Russian Cyrillic Script Recognizer (`TextRecognition.getClient(LatinScriptParams / Cyrillic)`).
  - Chinese Script Recognizer (`TextRecognition.getClient(ChineseTextRecognizerOptions)`).

## License & Compliance
- **Silero VAD**: MIT License.
- **Piper TTS**: MIT / Apache 2.0.
- **ML Kit**: Google ML Kit Terms of Service (On-device execution).
- Models disabled by default in `model_catalog.json` pending user file download or offline bundle placement in `files/models/<model-id>/`.
