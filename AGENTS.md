# Crease — Android Engineering Rules (AGENTS.md)

## Product Summary
Crease is a 100% offline-first, tactile Android reader (Kotlin + Jetpack Compose) for Novels (LTR), Manga (RTL), and Manhwa (seamless vertical scroll) sourced from local PDFs.
All architecture, schema, UX, and milestone details live in `docs/`. Always inspect the relevant doc before implementing a phase.

## Non-Negotiable Technical Constraints
- **Platform:** Android native only (`minSdk = 29`, `targetSdk = 35`), package `com.crease.reader`.
- **Stack:** Kotlin 2.1+, Jetpack Compose (Material 3), Hilt with KSP (never kapt), Room (SQLite), Preferences DataStore, Navigation Compose, Coil 3.
- **Privacy:** Zero network permissions. NEVER add `android.permission.INTERNET` to `AndroidManifest.xml`.
- **Architecture:** Strict 3-layer MVVM + Unidirectional Data Flow (`ui/`, `domain/`, `data/`, `engine/`). No business logic or `PdfRenderer` calls inside Composables.
- **PDF Engine Rules:**
  - Always access PDFs behind the `DocumentEngine` interface (`domain/engine/`).
  - `PdfRenderer` is NOT thread-safe: guard all page operations behind a Kotlin `Mutex` on a single-threaded IO dispatcher (`Dispatchers.IO.limitedParallelism(1)`).
  - Never copy user PDFs into app-private storage; always persist SAF URI permissions.
  - Cap bitmap `LruCache` safely to avoid OOM on 300+ page comics.
- **Visual Direction:** Warm, tactile Stitch editorial minimalism. Paper-like tones (warm butter cream `#FFFBF2`, espresso ink `#231D1A`, tangerine accent `#FF6B4A`, soft stone borders `#DCD0BE`, format accents Marigold `#FFB703` / Berry `#FF4D79` / Mint `#1FC28B`). Avoid generic Material purple/blue defaults.

## Build & Workflow Rules
1. **Strict Single-Phase Execution:** Implement ONLY the phase explicitly requested. Do not scaffold or implement features from later phases early unless explicitly listed in the current phase deliverables.
2. **Gradle Hygiene:** Use Gradle Version Catalog (`gradle/libs.versions.toml`) with compatible stable versions of AGP, Kotlin, KSP, Hilt, Compose BOM, and Room.
3. **Verify Before Finishing:** After writing code, run `./gradlew assembleDebug` (and `./gradlew testDebugUnitTest` when unit tests exist) and fix all compiler/KSP errors before reporting completion.
4. **Handoff Summary:** At the end of each phase, report: files created/modified, build verification status, and any manual step needed on a physical Android device.