# Contributing to Crease

Thank you for your interest in contributing to **Crease**! Every contribution—bug reports, documentation improvements, tests, and pull requests—helps make offline reading better.

## Core Principles

Before writing code, please keep Crease's non-negotiable engineering principles in mind (see [AGENTS.md](AGENTS.md) for the full list):

1. **100% Offline-First:** Never add `android.permission.INTERNET` or any network/telemetry SDKs. Crease must remain completely offline.
2. **Zero-Copy Storage:** Never copy user documents into app-private storage; always use Storage Access Framework (SAF) persistent URI permissions.
3. **Architecture:** Follow strict 3-layer MVVM + Unidirectional Data Flow (`ui/`, `domain/`, `data/`, `engine/`). Keep business logic and `PdfRenderer` calls out of Composables.
4. **Thread-Safe PDF Rendering:** Guard `PdfRenderer` access behind `DocumentEngine` with a Kotlin `Mutex` on a single-threaded IO dispatcher (`Dispatchers.IO.limitedParallelism(1)`).
5. **Visual Identity:** Respect Crease's tactile editorial design tokens in `ui/theme/` instead of generic Material defaults.

## Development Setup

### Prerequisites
- **Android Studio** Ladybug / Meerkat or newer (JDK 17)
- **Android SDK** Platform 35 (`compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`)

### Building & Testing Locally

```bash
# Clone the repository
git clone https://github.com/SohamB-ai/Crease.git
cd Crease

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build release APK (uses debug signing fallback if keystore.properties is absent)
./gradlew assembleRelease
```

## Pull Request Process

1. Fork the repository and create a feature branch from `main` (`git checkout -b feat/your-feature`).
2. Keep changes focused and well-scoped.
3. Add or update unit tests under `app/src/test/` for any domain, engine, or ViewModel logic you modify.
4. Verify both `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` pass locally.
5. Open a Pull Request describing the motivation, changes, and verification steps.

## Reporting Bugs & Requesting Features

- Check existing [Issues](https://github.com/SohamB-ai/Crease/issues) before opening a new one.
- Use the provided issue templates and include your Android version, device model, document format (`PDF`, `CBZ`, or `EPUB`), and reproduction steps.
