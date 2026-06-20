# TrustID Android SDK

## Project Overview
Malaysian identity verification SDK with MyKad document detection using TensorFlow Lite and 3-step face verification.

## Critical Issue - MyKad Detection
- **Problem**: 5-6% confidence (need 15%+)
- **Root Cause**: Camera rotation (90°) not compensated in preprocessing  
- **Status**: Ready for immediate fix

## Project Structure
```
app/src/main/kotlin/com/trustid/
├── MainActivity.kt                  # ✅ Fixed compilation issue
├── camera/DocumentDetector.kt       # ❌ NEEDS ROTATION FIX
├── ml/MyKadDetector.kt             # TensorFlow Lite inference
└── verification/FaceVerificationFlow.kt
```

## Build Commands
- `./gradlew assembleDebug` - Build debug APK
- `./gradlew test` - Run tests  
- `./gradlew connectedAndroidTest` - Device tests

## Critical Fix Required
**File**: `app/src/main/kotlin/com/trustid/camera/DocumentDetector.kt`
**Action**: Add 270° bitmap rotation before preprocessImage() call
**Expected Result**: MyKad confidence 15%+ (currently 5-6%)

## Code Rules
- **Image Processing**: Always handle camera rotation (current bug area)
- **TensorFlow Lite**: Use [0,1] normalization (already fixed)
- **Face Verification**: 3-step flow (Center → Left → Right)
- **Kotlin**: Follow Android Kotlin Style Guide

## Files - Handle with Care
- `DocumentDetector.kt` - Document detection pipeline (PRIORITY FIX)
- `optimized_document_classification_model.tflite` - ML model (4.7MB)
- `MaxisOCRSDK_0_4_0_40.aar` - External SDK

## Testing Priority
1. Fix rotation in DocumentDetector.kt (add 270° bitmap rotation)
2. Test on physical device with real MyKad  
3. Validate confidence scores reach 15%+

## Dependencies  
- TensorFlow Lite 2.13.0
- CameraX 1.4.0-beta02
- MaxisOCRSDK v0.4.0.40
