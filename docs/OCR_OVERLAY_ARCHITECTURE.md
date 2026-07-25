# OCR Geometry & Screen Overlay Architecture

## 1. System Overview & Data Flow
The enhanced screen translation pipeline decouples OCR geometry detection, semantic text block grouping, translation batching, layout fitting, background contrast calculation, and region tracking.

```text
CapturedFrame
    ↓
FrameGeometry
    ↓
OcrEngine (MlKitChineseOcrEngine / Extension Point)
    ↓
RawOcrResult (List<OcrLine> via MlKitGeometryMapper)
    ↓
OcrPostProcessor (OcrLineSplitter + WritingDirectionDetector + ReadingOrderResolver)
    ↓
List<ProcessedOcrLine>
    ↓
SemanticRegionBuilder
    ↓
List<SemanticTextRegion>
    ↓
TranslationBatcher
    ↓
List<TranslatedRegion>
    ↓
TranslationLayoutEngine
    ↓
List<RenderRegion>
    ↓
BackgroundMaskGenerator
    ↓
TextRegionTracker
    ↓
OverlayRenderer
```

---

## 2. Component Reference

### Coordinate Systems (`CoordinateSpace`)
- `OCR_IMAGE_PIXELS`: Bitmap pixel grid.
- `NORMALIZED_FRAME`: `0f..1f` normalized relative coordinates.
- `DISPLAY_PIXELS`: Physical screen pixel dimensions.
- `OVERLAY_PIXELS`: Overlay WindowManager container bounds.

### Domain Models
- `GeometryQuad`: 4-point polygon representation for text boxes, supporting arbitrary text angles (`rotationDegrees()`).
- `GeometryRect`: Axis-aligned bounding box with IoU calculation (`intersectionOverUnion()`).
- `OcrSymbol`, `OcrElement`, `OcrLine`: Rich OCR primitives preserving character, element, and line bounds.
- `WritingDirection`: `HORIZONTAL`, `VERTICAL`, `UNKNOWN`.

### OCR Pipeline & Line Splitting
- `MlKitGeometryMapper`: Maps ML Kit corner points to quad polygons, with fallback to bounding box when points are missing/invalid. Calculates rotation angle.
- `OcrLineSplitter`: Splits merged ML Kit OCR lines based on gap distance and character width multipliers (`LineSplitConfig`).
- `WritingDirectionDetector`: Detects horizontal vs vertical Chinese text.
- `ReadingOrderResolver`: Sorts lines into natural visual reading order (top-to-bottom, left-to-right for horizontal; right-to-left for vertical columns).

### Semantic Grouping & Translation Batching
- `SemanticRegionBuilder`: Merges adjacent OCR lines into cohesive paragraphs or UI element blocks (`SemanticTextRegion`), avoiding line-by-line fragmented translations.
- `TranslationBatcher`: Concurrently translates semantic regions while caching results based on text hash and language configuration, handling partial failures gracefully.

### Adaptive Layout Cascade
- `TranslationLayoutEngine`: Sequentially tries fitting translations:
  1. `EXACT_REPLACEMENT`: In-place text swap.
  2. `ADAPTIVE_REPLACEMENT`: Multiline text wrapping inside block.
  3. `EXPANDED_REPLACEMENT`: Moderately expanded bounding box.
  4. `CALLOUT_CARD`: Side card with pointer line when text cannot fit readably.
  5. `SUBTITLE`: Bottom subtitle bar fallback for overcrowded screens.
- `TextSizeFitter`: Binary search sizing using `TextPaint` / `StaticLayout`.
- `BackgroundMaskGenerator` & `TextContrastResolver`: Samples pixel colors around text to render contrasting text with shadow layers.

### Region Tracking
- `TextRegionTracker`: Smooths bounding box coordinates across consecutive screen frames using exponential moving average (`smooth = old * 0.7 + new * 0.3`) to prevent screen flicker.

---

## 3. PaddleOCR & Extension Points
The system architecture exposes `OcrEngine` and `recognizeLines()` interface methods. To integrate PaddleOCR:
1. Implement `PaddleOcrEngine : OcrEngine`.
2. Map model outputs to `OcrLine` using `GeometryQuad`.
3. Plug into `OcrRouter` without modifying the downstream grouping, translation, layout, or overlay renderer components.
