# TrustID Android SDK: Technical Roadmap 2024

Author: [Lead Engineer / Staff AI Agent]
Status: Draft
Last Updated: April 2026

## Overview
This document outlines the strategic technical direction for the TrustID Android SDK. Our goal is to provide the most robust, secure, and developer-friendly eKYC experience in the Southeast Asian market.

---

## 🎯 Strategic Pillars

### 1. Robustness & Accuracy (The "Spatial" Initiative)
Currently, we have implemented **Spatial Parsing** for MyKad. In 2024, we will expand this to all document types.
- [ ] **Adaptive Thresholding**: Implement local Otsu's binarization in `ImagePreprocessor` to handle low-light and high-glare environments.
- [ ] **Multi-Model Fusion**: Integrate a secondary TFLite model for character-level verification to complement Google ML Kit.
- [ ] **Auto-Crop 2.0**: Move beyond text-union cropping to edge-detection based cropping for better document isolation.

### 2. Security & Privacy (The "Zero-Leak" Commitment)
Given the sensitive nature of PII (Personally Identifiable Information), security is paramount.
- [ ] **On-Device Encryption**: Ensure all cached images are encrypted using the Android Keystore System.
- [ ] **Memory Hardening**: Implement `Disposable` patterns for all Bitmaps and ByteBuffers to ensure zero-trace after processing.
- [ ] **Privacy Module**: Provide a utility to automatically "mask" sensitive fields (like Religion) before the data leaves the SDK.

### 3. Developer Experience (The "One-Line" Integration)
- [ ] **Custom Logger**: (✅ COMPLETED) Pluggable logging for enterprise integrators.
- [ ] **Compose Support**: (✅ IN PROGRESS) Finalize the Jetpack Compose UI components in `trustid-sdk-ui`.
- [ ] **Binary Stability**: Implement strict ABI checks to ensure backward compatibility for core library users.

### 4. Biometric Excellence
- [ ] **Passive Liveness**: Implement blink and mouth-movement detection without requiring invasive user actions.
- [ ] **Face Matching 3.0**: Move to a more modern embedding model with >99% accuracy on diverse skin tones.

---

## 🚀 Execution Phases

| Phase | Focus | Key Deliverable |
| :--- | :--- | :--- |
| **Q2 2024** | OCR & Spatial Parsing | Robust MyKad/Passport extraction |
| **Q3 2024** | Security & Compliance | Keystore integration & GDPR compliance docs |
| **Q4 2024** | Biometrics & Liveness | Advanced face matching & passive liveness |

---

> [!TIP]
> **Leadership Note**: This roadmap is designed to transition TrustID from a functional library to a market-leading security product. We prioritize accuracy and security over feature-bloat.
