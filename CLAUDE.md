# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

TrustID is a multi-module Android SDK for Malaysian identity verification. It performs on-device document scanning (MyKad + other Malaysian IDs), OCR extraction, and 3-step face liveness verification — all processing happens locally with no external data transmission.

## Module Structure

```
trustid-sdk-core/    # Data models (ScanState, ScanResult, DocumentType, Document, Gender)
trustid-sdk-camera/  # CameraX wrapper (CameraManager, FaceDetectionAnalyzer)
trustid-sdk-ml/      # ML inference (DocumentDetector, OCREngine, FaceMatcher, parsers)
trustid-sdk-ui/      # Compose UI (ScanScreen, FaceVerificationScreen + ViewModels)
trustid-sdk/         # Facade module re-exporting all modules via Maven publishing
sample-app/          # Reference integration app
```

**Dependency chain**: `trustid-sdk` → `ui` → `core` + `camera` + `ml`

## Build Commands

```bash
./gradlew assembleDebug                    # Build all modules
./gradlew :sample-app:installDebug         # Install sample app
./gradlew test                             # Unit tests (all modules)
./gradlew connectedAndroidTest             # Instrumented tests (requires connected device)
./gradlew :trustid-sdk-ml:test             # Test specific module
./gradlew detekt                           # Static analysis (auto-applied to all subprojects)
```

## Tech Stack

- **Android**: min SDK 23, target 34, Kotlin 1.9.22, JVM 17, Gradle 8.2.2
- **Camera**: CameraX 1.3.1 — YUV_420_888 frames, applies `imageInfo.rotationDegrees` internally
- **ML**: TensorFlow Lite 2.14.0, ML Kit Face/Text Recognition 16.x
- **UI**: Jetpack Compose (BOM 2024.02.00), Material3, Hilt DI 2.50
- **Models**: `optimized_document_classification_model.tflite` (4.6MB) and `optimized_document_validation_model.tflite` (4.5MB) in `trustid-sdk-ml/src/main/assets/`

## Verification Pipeline (3-Stage)

1. **Document Detection**: TFLite 7-class model (MYKAD, PASSPORT, MYKAS, MYPR, MYTENTERA, IMM13, UNKNOWN)
2. **OCR Extraction**: ML Kit text recognition → document-specific parsers
3. **Face Verification**: 3-step liveness (Center → Left → Right), 3-step turn using ML Kit face detection

## Key Architecture Details

### Two separate ScanViewModel classes
- `trustid-sdk-ui/.../ScanViewModel.kt` — SDK-level ViewModel, **has hardcoded MyKad demo data** in the `capture()` method; does not use real OCR for MyKad
- `sample-app/.../ScanViewModel.kt` — Sample app's own ViewModel with real OCR parsing via `MyKadParser` and other document parsers; this is the production-quality path

### Camera → Detection Data Flow
1. `CameraManager` converts YUV_420_888 → Bitmap, applies `image.imageInfo.rotationDegrees` rotation
2. `sample-app/ScanViewModel.processFrame()` calls `cropToCardAspectRatio()` (85.6:54 ratio), then passes to `DocumentDetector.detect()`
3. `DocumentDetector.preprocessImage()` crops to 90% width with 1.54 aspect ratio (matching UI overlay), shifted 5% up, then scales to model input size — **no additional rotation is applied** (rotation is done by CameraManager only)
4. After `CONSECUTIVE_DETECTIONS_REQUIRED = 5` consecutive detections above threshold, auto-capture triggers OCR and parsing

### Detection Thresholds (DocumentDetector.kt)
```kotlin
NON_UNKNOWN_THRESHOLD = 0.10f      // Min confidence for valid detection
UNKNOWN_DOMINANCE_LIMIT = 0.60f    // Reject if UNKNOWN > 60%
// Ambiguity check (top-2 gap) was REMOVED — model produces uniformly close scores
MIN_VALID_CONFIDENCE = 0.10f       // sample-app ScanViewModel additional check
```

### OCR Reclassification (`sample-app/ScanViewModel.reclassifyByOCRText()`)
After ML detection, OCR text is used to override the ML classification before routing to parsers:
- "KAD PENGENALAN" or IC format `YYMMDD-SS-NNNN` → force `MYKAD`
- `P<MYS` or MRZ `P<XXX` prefix → force `PASSPORT`
This corrects the TFLite model's tendency to confuse MyKad with IMM13/MYKAS (close scores ~0.13 vs 0.12).

### Model Input
- Default size: 224×224 RGB (read dynamically from tensor shape at init — was previously 160×160)
- Normalization: [0, 1] float32
- Output: 7-class probability distribution matching `DocumentType.values()` order

## Face Matching Pipeline

Three new classes in `trustid-sdk-ml/src/main/kotlin/.../ml/face/`:

- **`FaceEmbeddingExtractor`**: Loads `facenet_mobilenet_v1_160.tflite` from assets (160×160 RGB input, 512-dim L2-normalized output). **This model file is not bundled in the repo** — must be provided separately. Call `initialize()` before `extractEmbedding()`.
- **`MyKadFaceExtractor`**: Crops the expected face region (left 5–40%, top 15–85%) from the MyKad bitmap, runs ML Kit face detection, returns the largest detected face with 20% bounding box expansion.
- **`FaceMatcher`**: Orchestrates the above two; computes cosine similarity between MyKad face embedding and each of the 3 live captures, returning `FaceMatchResult.Success` or `FaceMatchResult.Failed`. Confidence is weighted: 60% best match + 25% average + 15% consistency bonus.

`FaceMatchResult` is a sealed class — `isMatch()` returns true if `confidence >= 0.50f`, `getConfidencePercentage()` returns `(confidence * 100).toInt()`.

**Note**: `FaceEmbeddingExtractor` has a latent bug — `initialize()` calls the private `loadModelFile()` which references undefined `MODEL_FILE` constant instead of `MODEL_FILENAME`. The extractor will fail to initialize until this is fixed.

## Known WIP / Demo Stubs

- **`trustid-sdk-ui/ScanViewModel.kt`**: `capture()` builds a `MyKad` with hardcoded demo fields (IC number, name, DOB, etc.) instead of using OCR. Use `sample-app/ScanViewModel.kt` as the reference for real OCR-based capture.
- **`QualityChecker`**: Defined and referenced but minimally integrated; quality checks may pass trivially.
- **`MyKadParser.kt`**: Real parsing logic exists; `sample-app/ScanViewModel.kt` calls it correctly. The SDK-level ViewModel skips it.
- **Face matching not yet wired into UI**: `FaceMatcher` exists in `trustid-sdk-ml` but is not yet called from any ViewModel or screen. The face verification flow still ends after liveness without performing the MyKad vs. live face comparison.

## Code Rules

- **State Management**: Use `ScanState` sealed class, not raw booleans. Auto-capture fires after `CONSECUTIVE_DETECTIONS_REQUIRED = 3` detections.
- **Hilt**: All ViewModels use `@HiltViewModel`, Activities use `@AndroidEntryPoint`. The sample-app instantiates `ScanViewModel` manually via `remember` (no Hilt) because it has constructor args.
- **Coroutines**: ML inference runs on `Dispatchers.Default`, IO on `Dispatchers.IO`. ViewModels use `viewModelScope`.
- **Image preprocessing**: CameraManager already applies rotation via `imageInfo.rotationDegrees`. DocumentDetector also applies 270° rotation. Be aware of this double-rotation when changing either.

## Detekt Configuration

Static analysis config: `config/detekt/detekt.yml`. Key limits: CyclomaticComplexMethod=15, LongMethod=60 lines, TooManyFunctions=11 per class. Warnings-as-errors is disabled; max issues set to 9999 (non-blocking).