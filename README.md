# 🔒 TrustID Android SDK

**Privacy-first, open-source identity verification for Malaysia**

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://developer.android.com)

## 🎯 What is TrustID?

TrustID is an open-source, privacy-first Android SDK designed for secure identity verification in Malaysia. It provides a seamless and cost-effective alternative to commercial solutions, prioritizing data sovereignty and user privacy.

### Key Features
- 🆔 **MyKad Scanning**: Optimized OCR and detection for Malaysian Identity Cards.
- 📸 **Smart Capture**: Real-time quality checks for blur, glare, and exposure.
- 🔒 **Privacy-First**: All processing happens on-device or via self-hosted instances. No data leaves your control.
- ⚡ **Lightweight**: Built with CameraX and ML Kit for high performance and low footprint.
- 🎨 **Modern UI**: Ready-to-use, customizable Jetpack Compose components.

## 📦 Architecture
```
trustid-android-sdk/
├── trustid-sdk-core/      # Core data models and interfaces
├── trustid-sdk-camera/    # CameraX integration
├── trustid-sdk-ml/        # TensorFlow Lite & ML Kit
├── trustid-sdk-ui/        # Jetpack Compose UI
├── trustid-sdk/           # Main SDK (combines all)
└── sample-app/            # Example integration
```

## 🛠️ Development
```bash
# Build
./gradlew build

# Run sample app
./gradlew :sample-app:installDebug

# Run tests
./gradlew test
```

## 🗺️ Roadmap

- [x] Project structure
- [ ] Document scanning (MyKad)
- [ ] OCR extraction
- [ ] Liveness detection
- [ ] Face comparison
- [ ] Multi-document support
- [ ] iOS SDK
- [ ] Cloud service

---

**Built with ❤️ by Afed Digital**
