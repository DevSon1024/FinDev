<p align="center">
  <img src="Screenshots/FinDev-App-Icon.svg" alt="FinDev App Icon" width="96" height="96" />
</p>

<h1 align="center">FinDev</h1>

<p align="center">
  A fast, native Android file search, browser, and multi-format viewer built with <strong>Kotlin</strong>, <strong>Jetpack Compose</strong>, <strong>Material 3 Expressive</strong>, and a <strong>C++ NDK file indexer</strong>.
</p>

---

## Screenshots

| Search & Extension Picker | Native Storage Browser | Indexer & Settings | Help & FAQ |
| :---: | :---: | :---: | :---: |
| <img src="Screenshots/1_SearchScreen.jpg" alt="Search Screen" width="210" /> | <img src="Screenshots/2_BrowserScreen.jpg" alt="Browse Screen" width="210" /> | <img src="Screenshots/3_IndexerStatusScreen.jpg" alt="Indexer Status Screen" width="210" /> | <img src="Screenshots/4_FAQScreen.jpg" alt="FAQ Screen" width="210" /> |

---

## Features

- **Native C++ File Indexer (`file_indexer.cpp`)**
  - Direct POSIX directory traversal (`opendir`, `readdir`, `lstat` with symlink skipping) for `arm64-v8a` and `x86_64`
  - Thread-safe `std::shared_mutex` with build-and-swap indexing and throttled live JNI progress callbacks
  - Binary `index.bin` disk snapshot cache for instant ~20 ms startup without draining battery
  - Incremental `FileWatcher` (`FileObserver` + recent `MediaStore` delta) lifecycle-scoped to `onStart()` / `onStop()`
- **Instant Paginated Search & Extension Filtering**
  - **Tokens** (multi-keyword) and **Fuzzy** (subsequence) modes + **Match Path** toggle
  - Inline `.ext` shorthand (`.pdf`, `.apk`) and `ext:kt,java` operator combined with keywords
  - Interactive **Extension Picker** (`ModalBottomSheet`) with live file counts and search filter
  - Paginated results (`100` items per page) with a floating pill pagination island
- **Extension-Aware File Icons (`FileTypeIcon`)**
  - Color-coded squircle icons with micro-badges (`APK`, `AAB`, `SO`, `EXE`), document badges (`PDF`, `DOC`, `XLS`, `PPT`), and monospace developer badges (`KT`, `JAVA`, `C++`, `PY`, `JS`, `TS`, `JSON`, `XML`, `SQL`, `MD`, etc.)
- **Built-In In-App Viewer** (no heavy external media dependencies):
  - **Video:** Android `VideoView` + `MediaController`
  - **Audio:** `MediaPlayer` with live seekbar
  - **PDF:** Page-by-page `PdfRenderer` with pinch-to-zoom
  - **Images:** Pinch-to-zoom and pan image viewer
  - **Text / Code / Office:** Charset-detected text, source code, `.docx`, and `.pptx` extraction
  - **In-App Browser Mode:** Embedded `WebView` for `.html`, `.svg`, and `.mhtml`, plus `FileProvider` open/share actions
- **Material 3 Expressive & Theme-Aware UX**
  - Dynamic color (Android 12+), `MotionScheme.expressive()`, unified pull-to-center `ContainedLoadingIndicator`, compact `56dp` bottom navigation bar, and `DayNight` splash/window background (`Theme.FinDev`)
  - Deferred `MANAGE_EXTERNAL_STORAGE` prompt so users can explore the app before granting storage access
---

## Requirements

- **Android:** 8.0+ (API 26+), Target SDK 35
- **Build Tools:** JDK 17+ (tested on JDK 23), Gradle 9.6.0, Android NDK & CMake

## Build from Source

1. Clone the repository and open it in Android Studio (or build from CLI):
   ```bash
   ./gradlew assembleDebug
   ```
2. Build a release APK:
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

## Permissions

| Permission | Purpose |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` | Index and open all files on Android 11+ (requested on demand via banner) |
| `READ_EXTERNAL_STORAGE` | Index and open files on Android 10 and below (`maxSdkVersion="32"`) |

## Project Structure

```text
FinDev/
├── Screenshots/
│   ├── FinDev-App-Icon.svg             # App logo
│   ├── 1_SearchScreen.jpg
│   ├── 2_BrowserScreen.jpg
│   ├── 3_IndexerStatusScreen.jpg
│   └── 4_FAQScreen.jpg
├── gradle/
│   ├── libs.versions.toml              # Centralized dependency & plugin catalog
│   └── wrapper/gradle-wrapper.properties # Gradle 9.6.0 wrapper
├── build.gradle.kts
├── settings.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── assets/
        │   └── faq.json                # Editable JSON FAQ data
        ├── cpp/
        │   ├── CMakeLists.txt          # NDK CMake build configuration
        │   └── file_indexer.cpp        # Native C++ indexer, snapshot & paginated search
        ├── res/
        │   ├── drawable/               # Adaptive launcher icon foreground & background
        │   ├── values/                 # Light colors & Theme.FinDev
        │   ├── values-night/           # Dark launch background color
        │   └── values-v31/             # Android 12+ splash background theme
        └── java/com/devson/findev/
            ├── MainActivity.kt         # Edge-to-edge ComponentActivity & lifecycle
            ├── FileIndexerNative.kt    # JNI bridge to libfilehub.so
            ├── FileIndexer.kt          # Kotlin wrapper for native indexer
            ├── FileWatcher.kt          # Incremental FileObserver + MediaStore delta
            ├── PreviewHelper.kt        # Text, charset & OOXML extraction
            ├── data/
            │   └── FileRepository.kt   # Coroutine repository, snapshot & SharedPreferences
            ├── model/
            │   └── FileItem.kt         # @Immutable models, extensions & preview states
            ├── util/
            │   └── FileUtils.kt        # Formatting, MIME lookup & FileProvider intents
            └── ui/
                ├── FinDevApp.kt        # Compact bottom bar, NavHost & viewer overlay
                ├── theme/
                │   └── Theme.kt        # MaterialExpressiveTheme
                ├── components/
                │   ├── FileComponents.kt # Unified pull-to-center loader, docks & picker sheet
                │   └── FileIcon.kt     # Extension-aware FileTypeIcon & FileIconSpec
                └── screens/
                    ├── SearchScreen.kt
                    ├── BrowseScreen.kt
                    ├── FileViewerScreen.kt
                    ├── IndexerStatusScreen.kt
                    └── FaqScreen.kt
```

## Credits & Acknowledgements

- **Original Concept & C++ Indexer**: FinDev's native C++ file indexing engine (`file_indexer.cpp`), JNI bridge architecture, `FileWatcher`, and `PreviewHelper` foundation are based on the original **[FileHub Android](https://github.com/filehub1/android)** project (`com.exiahuang.filehub`) by **exiahuang**.
- **FinDev Evolution**: Redesigned as a standalone native Kotlin, Jetpack Compose, and Material 3 Expressive Android application (`com.devson.findev`) with extension-aware icons, paginated search, disk snapshot caching, in-app file viewing, and JSON-driven FAQ.

## License

[MIT](LICENSE)
