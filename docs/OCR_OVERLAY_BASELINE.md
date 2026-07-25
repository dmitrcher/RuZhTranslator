# Baseline Audit: OCR & Screen Overlay System

## 1. Existing OCR Components
* **Interfaces & Core Engine**: `OcrEngine.kt`, `MlKitOcrEngines.kt` (`MlKitChineseOcrEngine`, `MlKitRussianOcrEngine`).
* **Router**: `OcrRouter.kt`.
* **Captured Frame**: `Screenshotter.kt`, `MediaProjectionScreenshotter.kt`.
* **Data Model**: `OcrBlock` in `Models.kt` storing text, `BoundingBox(left, top, right, bottom)`, confidence, detected language.

## 2. Existing Overlay Renderer & Coordinate System
* **Overlay Controller**: `OverlayControllers.kt` (`FloatingBubbleController`, `TranslationOverlayRenderer`, `OverlayController`).
* **Coordinates**: Currently maps `OcrBlock.boundingBox` directly into `FrameLayout.LayoutParams` inside `WindowManager` view with `TYPE_APPLICATION_OVERLAY`.
* **Screen Translation Pipeline**: Managed by `ScreenTranslationCoordinator.kt` (`translateScreen()`).

## 3. Identified Gaps & Target Architecture Requirement
1. **Geometry Model**: Need domain-specific geometry models (`GeometryPoint`, `GeometryQuad`, `GeometryRect`, `CoordinateSpace`) detached from Android `Rect` / ML Kit types.
2. **Detailed OCR Data**: Need `OcrSymbol`, `OcrElement`, `OcrLine`, writing direction detection (`WritingDirection`), and line splitter (`OcrLineSplitter`).
3. **Semantic Region Grouping**: Need `SemanticRegionBuilder` to group individual OCR lines into logical paragraphs (`SemanticTextRegion`), avoiding line-by-line mechanical translations.
4. **Translation Batching**: Need `TranslationBatcher` to translate semantic regions in batch while caching and preserving `regionId`.
5. **Adaptive Layout Engine**: Need `TranslationLayoutEngine` implementing a layout cascade (`EXACT_REPLACEMENT`, `ADAPTIVE_REPLACEMENT`, `EXPANDED_REPLACEMENT`, `CALLOUT_CARD`, `SUBTITLE`) with `TextSizeFitter` binary search fitting.
6. **Background Masking & Contrast**: Need `BackgroundMaskGenerator`, `BackgroundColorSampler`, and `TextContrastResolver` for background masking and contrast calculation.
7. **Coordinate System**: Need `CoordinateMapper` to convert between `OCR_IMAGE_PIXELS`, `NORMALIZED_FRAME`, `DISPLAY_PIXELS`, and `OVERLAY_PIXELS`.
8. **Screen Region Tracking**: Need `TextRegionTracker` with smooth interpolation (`TrackState`, `RegionMatchScore`) to prevent screen flicker across frames.

## 4. Baseline Build & Test Status
* `./gradlew :app:assembleDebug` -> `BUILD SUCCESSFUL`
* `./gradlew :app:testDebugUnitTest` -> `BUILD SUCCESSFUL`
