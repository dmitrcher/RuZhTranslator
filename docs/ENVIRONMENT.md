# Environment Audit Report

- **Date of Audit**: 2026-07-25
- **OS**: macOS (Darwin arm64)
- **Architecture**: Apple Silicon (arm64)
- **JDK**: OpenJDK 21.0.10 (via Android Studio JBR: `/Applications/Android Studio.app/Contents/jbr/Contents/Home`)
- **Android SDK Path**: `/Users/dmitrijcerednicenko/Library/Android/sdk`
- **Android Platform Installed**: `android-36.1` (Targeting compileSdk = 35 / 36, minSdk = 26)
- **Android Build Tools**: `36.0.0`
- **AGP Version**: 8.7.3 (Compatible with JDK 21 & Gradle 8.11+)
- **Kotlin Version**: 2.0.21 (Compose Compiler integrated)
- **Gradle**: 8.11.1 / 8.12+ (or system Gradle 9.x wrapper setup)
- **Git**: Installed
- **Known Constraints**:
  - JDK 21 in environment requires modern AGP 8.7+ or Gradle 8.5+ compatibility.
  - Native sherpa-onnx / ONNX runtime bindings loaded via JNI / Maven releases for Android arm64 / x86_64.
  - ML Kit Text Recognition fallback used for local OCR (Russian Cyrillic & Chinese).
