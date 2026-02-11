# 🔒 TrustID Android SDK

**Privacy-first, open-source identity verification for Malaysia**

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://developer.android.com)

## 🎯 What is TrustID?

TrustID is a Malaysian-focused KYC verification SDK that provides:

- 📄 **Document Scanning** - MyKad, Passport, MyPR, MyKas, MyTentera, IMM13
- 👁️ **Liveness Detection** - Prevent spoofing attacks
- 🔍 **Face Comparison** - Match document photo with live selfie
- 🔒 **Privacy-First** - Self-hosted option, data sovereignty
- 💰 **Cost-Effective** - 90% cheaper than alternatives like BlinkID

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
