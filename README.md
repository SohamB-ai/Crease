<div align="center">

# Crease

**A 100% offline-first, tactile Android reader for Novels, Manga, and Manhwa.**

[![Platform](https://img.shields.io/badge/Android-10%2B%20(API%2029–35)-24BB86?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about/versions/10)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Offline](https://img.shields.io/badge/Network%20Permissions-Zero%20(100%25%20Offline)-1E172A?style=for-the-badge)](#privacy--zero-network-design)
[![Release](https://img.shields.io/github/v/release/SohamB-ai/Crease?style=for-the-badge&color=C2A8FF&labelColor=1E172A)](https://github.com/SohamB-ai/Crease/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-FFB703?style=for-the-badge)](LICENSE)

*Reads your local **PDF**, **CBZ**, and **EPUB** files straight from storage — zero file copying, zero accounts, zero internet access.*

[Download APK (`releases/Crease-v2.0.0.apk`)](https://github.com/SohamB-ai/Crease/raw/main/releases/Crease-v2.0.0.apk) · [GitHub Releases](https://github.com/SohamB-ai/Crease/releases) · [Architecture](#architecture) · [Build from Source](#build-from-source) · [Contributing](CONTRIBUTING.md)

</div>

---

## Download & Try (APK)

Want to try Crease on your Android device right away without building from source?

| Artifact | File Path / Download Link | Notes |
| --- | --- | --- |
| **Prebuilt Release APK (in repo)** | [`releases/Crease-v2.0.0.apk`](releases/Crease-v2.0.0.apk) · [Direct Download](https://github.com/SohamB-ai/Crease/raw/main/releases/Crease-v2.0.0.apk) | R8-minified & resource-shrunk APK (`v2.0.0`, `6.2 MB`, `minSdk 29` / Android 10+) |
| **GitHub Releases** | [`github.com/SohamB-ai/Crease/releases`](https://github.com/SohamB-ai/Crease/releases/latest) | Tagged release builds (`Crease-v2.0.0.apk`) & release notes |
| **Local Release Build Output** | `app/build/outputs/apk/release/app-release.apk` | Generated locally by `./gradlew assembleRelease` |
| **Local Debug Build Output** | `app/build/outputs/apk/debug/app-debug.apk` | Generated locally by `./gradlew assembleDebug` |

> **SHA-256 (`releases/Crease-v2.0.0.apk`):** `679fe36f2f31a7652475fc29158ff0c4de10b00447f35021c172337b2d465b27`

### Quick Install on Android
1. Download [`releases/Crease-v2.0.0.apk`](https://github.com/SohamB-ai/Crease/raw/main/releases/Crease-v2.0.0.apk) directly onto your Android 10+ phone or tablet.
2. Open the downloaded `.apk` and allow installation from your browser/file manager if prompted.
3. Or install via ADB from your computer:
   ```bash
   adb install -r releases/Crease-v2.0.0.apk
   ```

---

## What Makes Crease Different?

Most mobile readers feel either like bloated file managers or sterile PDF viewers. **Crease** is crafted around **tactile paper editorial minimalism**:

- **Zero Copying, Zero Cloud:** Uses Android's Storage Access Framework (`SAF`) with persistent read URI permissions so your books stay right where you put them (internal storage, SD card, or USB-C OTG drive).
- **Zero Network Permissions:** `android.permission.INTERNET` is never declared, and transitive WorkManager network permissions are explicitly stripped from `AndroidManifest.xml`.
- **Smart Mode Auto-Detection:** On import, Crease samples interior pages at the pixel level (`DetectReadingModeUseCase`) to automatically distinguish **Novels (Book)**, **Manga**, and **Manhwa**, while letting you switch modes anytime.

---

## Features

### Three Specialized Reading Modes
| Mode | Supported Formats | Reading Experience |
| --- | --- | --- |
| **Book (LTR)** | `PDF`, `EPUB` | Left-to-right paging with 3D page curl or slide transition, plus reflowable EPUB typography (adjustable font size & line spacing). |
| **Manga (RTL)** | `PDF`, `CBZ` | Right-to-left paging, automatic two-page spread splitting (`MangaSpreadSplitter`), and optional **One-Handed Right-Tap Next**. |
| **Manhwa (Vertical)** | `PDF`, `CBZ` | Seamless vertical webtoon scroll strip with automatic white-margin cropping (`AutoMarginCropper`). |

### Tactile Craft & Controls
- **3D GPU Page Curl:** Single-pass **AGSL `RuntimeShader`** cylindrical page curl on Android 13+ (API 33+) with a smooth Canvas fallback on Android 10–12 (API 29–32).
- **Paper Grain & Spine Shadow:** Subtle procedural paper grain overlay and center spine shading for a physical book feel.
- **Velocity-Aware Audio Foley & Haptics:** Real paper-turn foley (`SoundPool`) and micro-haptic feedback tuned to tap/drag velocity.
- **Ribbon Bookmark & Quick-Peek:**
  - Pull down from the top edge inside any book to hook the **Red Satin Ribbon Bookmark** onto that page.
  - Long-press the bookmark button to browse all saved bookmarks.
  - Scrub across pages/chapters and use the floating **Quick-Peek "Snap Back"** pill to jump right back to where you started.
- **Ergonomic Navigation:** Configurable edge tap zones, pinch / double-tap zoom up to `3.5×`, hardware **Volume Button** page turning, orientation lock, and keep-screen-on toggle.

### Eye Comfort & Sanctuary
- **5 Reader Themes:** `Original`, `Warm Cream`, `Soft Sepia`, `Matte E-Ink`, and `OLED Charcoal` powered by hardware-accelerated 4×5 `ColorMatrix` filters (`BlueLightMatrixFactory`).
- **Kelvin Warmth Slider (2700K – 6500K):** Smoothly attenuates blue/green wavelengths without washing out full-color Manhwa artwork, with optional **Auto-Sunset Warmth** scheduling.
- **Auto-DND Sanctuary:** Automatically silences notifications while you read and restores your exact Do Not Disturb mode the moment you exit the reader.

### Library, Continuity & Pocket Guide
- **Bookshelf & Custom Shelves:** Search, sort (`Recently Read`, `Title A–Z`, `Recently Added`), filter by format/mode, organize into custom shelves/collections, and prevent duplicate imports via partial file hashing (`PartialFileHasher`).
- **Watched Folders & USB-C OTG Drives:** Import a folder once and re-sync new `PDF`, `CBZ`, or `EPUB` additions without creating duplicates.
- **Continue Reading Widget:** Built with **Jetpack Glance** for 1-tap deep linking from your home screen straight into your current book and page, complete with estimated reading time left.
- **Portable JSON Backups:** Export and restore your reading progress, bookmarks, reading sessions, custom shelves, and preferences as lightweight JSON.
- **In-App Pocket Guide:** Interactive tap-zone tester and quick-start manual built right into the app.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Language** | Kotlin `2.1.21` (Java 17 bytecode) |
| **UI** | Jetpack Compose (BOM `2025.06.01`), Material 3, bundled **Bricolage Grotesque** font |
| **Navigation** | Type-safe Navigation Compose (`2.9.0`) with Kotlinx Serialization |
| **DI** | Hilt (`2.56.2`) with KSP (`2.1.21-2.0.2`) |
| **Persistence** | Room SQLite (`2.7.2`) + Preferences DataStore (`1.1.7`) |
| **Media & Widget** | Coil 3 (`3.1.0`), Jetpack Glance (`1.1.1`), `PdfRenderer`, `SoundPool`, AGSL `RuntimeShader` |
| **Testing** | JUnit 4, `kotlinx-coroutines-test` (28 JVM unit test suites) |

---

## Architecture

Crease follows a strict 3-layer **MVVM + Unidirectional Data Flow (UDF)** architecture with zero `PdfRenderer` or business logic inside Composables:

```text
app/src/main/java/com/crease/reader/
├── data/
│   ├── backup/          # JSON snapshot export & restore (CreaseBackupManager)
│   ├── local/db/        # Room database, entities, DAOs, type converters
│   ├── local/prefs/     # Preferences DataStore
│   ├── local/storage/   # SAF URI persistence, format detection, partial hashing, cover cache
│   └── repository/      # BookRepositoryImpl
├── di/                  # Hilt modules (Database, Preferences, Repository, Tactile, Widget)
├── domain/
│   ├── engine/          # DocumentEngine abstraction & error mapping
│   ├── model/           # Book, Bookmark, ReadingSession, BookCollection, Enums
│   ├── repository/      # Repository & widget updater interfaces
│   └── usecase/         # Reading mode detection, sunset warmth, time-left estimation, folder sync
├── engine/
│   ├── archive/         # Streaming ZIP archive reader
│   ├── cbz/             # CBZ comic engine & natural entry sorting
│   ├── epub/            # EPUB parser & reflowable paginator engine
│   ├── manga/           # Two-page spread splitter
│   ├── pdf/             # Mutex-guarded PdfDocumentEngine, AutoMarginCropper, PageBitmapLruCache
│   ├── tactile/         # PaperFoleyPlayer, HapticFeedbackController, DndSanctuaryManager
│   └── visual/          # BlueLightMatrixFactory, AGSL/Canvas page curl, paper grain & spine shadows
└── ui/
    ├── bookshelf/       # Bookshelf screen, import confirmation, shelves & book management sheets
    ├── guide/           # Interactive Pocket Guide
    ├── navigation/      # Type-safe NavHost & deep-link handling
    ├── reader/          # ReaderScreen, Book/Manga/Manhwa canvases, HUD, ribbon & quick-peek overlays
    ├── settings/        # Settings screen & backup/folder sync controls
    ├── theme/           # Tactile editorial palette, modifiers & Bricolage Grotesque typography
    └── widget/          # Jetpack Glance Continue Reading home-screen widget
```

### Key Engineering Guarantees
- **Thread-Safe PDF Rendering:** `PdfRenderer` is not thread-safe, so all PDF operations are serialized behind a Kotlin `Mutex` on `Dispatchers.IO.limitedParallelism(1)`.
- **OOM-Safe Bitmap Caching:** `PageBitmapLruCache` caps memory at 1/8th of the available JVM heap (clamped between `8 MB` and `128 MB`) and responds to `onTrimMemory` / `onLowMemory`.

---

## Privacy & Zero-Network Design

Crease is strictly offline by architecture and manifest policy:

- **No `INTERNET` permission** anywhere in the app.
- **Transitive permissions removed:** `ACCESS_NETWORK_STATE` and `FOREGROUND_SERVICE` (pulled in by WorkManager/Glance) are explicitly stripped via `tools:node="remove"` in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
- **Only two runtime/system permissions exist:**
  - `VIBRATE` — tactile page-turn haptics.
  - `ACCESS_NOTIFICATION_POLICY` — optional **Auto-DND Sanctuary** while reading.

---

## Build from Source

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`)
- **Android Studio** Ladybug / Meerkat or newer (or CLI Gradle)

### Commands

```bash
# 1. Clone the repository
git clone https://github.com/SohamB-ai/Crease.git
cd Crease

# 2. Run all JVM unit tests
./gradlew testDebugUnitTest

# 3. Build the Debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# 4. Build the Release APK (R8 minified & resource-shrunk)
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

### Release Signing (Optional)
If you want to sign release builds with your own keystore:
1. Copy [`keystore.properties.example`](keystore.properties.example) to `keystore.properties` (git-ignored).
2. Fill in `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
3. Run `./gradlew assembleRelease`. If `keystore.properties` is omitted, release builds automatically fall back to debug signing so anyone can compile and test locally.

---

## Project Docs

Additional product, UX, schema, and engineering specifications are located in [`docs/`](docs/) and [`AGENTS.md`](AGENTS.md).

## Contributing

Contributions are welcome! Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) before opening a pull request or issue.

## License

Crease is released under the [MIT License](LICENSE).
