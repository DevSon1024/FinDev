# FinDev

A native Android file search, browser, and viewer application built with **Kotlin**, **Jetpack Compose**, **Material 3 Expressive**, and a **C++ NDK file indexer**.

## Features

- **Native C++ File Indexer** - Fast device storage indexing (`dirent` + `stat` in `file_indexer.cpp`) for `arm64-v8a` and `x86_64`
- **Instant Search** - Switch between **Tokens** and **Fuzzy** matching, toggle **Match Path**, filter by file category, and include/exclude **Hidden** dotfiles (`.`) with persistent state
- **Native File Browser** - Browse `/storage/emulated/0` with quick-access storage shortcuts, sorting (Name, Modified, Size), and persistent hidden-file visibility
- **Built-In In-App Viewer** (no external media player dependencies):
  - **Video**: Android `VideoView` + `MediaController`
  - **Audio**: `MediaPlayer` with live seekbar
  - **PDF**: Page-by-page `PdfRenderer` with pinch-to-zoom
  - **Images**: Pinch-to-zoom and pan image viewer
  - **Text / Code / Office**: UTF-8 / charset-detected text, code, `.docx`, and `.pptx` extraction
  - **In-App Browser Mode**: Built-in `WebView` viewer for `.html`, `.svg`, and any file fallback, plus `FileProvider` open/share actions
- **Live File Watching** - `FileObserver` + `ContentObserver` keep the index updated after user-triggered scans
- **Material 3 Expressive UI** - Dynamic color (Android 12+), `MotionScheme.expressive()`, unified pull-to-center `ContainedLoadingIndicator` with live scanned count, edge-to-edge layout, and accessible semantics
- **Help & FAQ** - JSON-backed FAQ (`assets/faq.json`) with expandable accordion cards and direct GitHub issue reporting

## Requirements

- **Android**: 8.0+ (API 26+), Target SDK 35
- **Build Tools**: JDK 17+ (tested on JDK 23), Gradle 9.6.0, Android NDK & CMake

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
| `MANAGE_EXTERNAL_STORAGE` | Index and open all files on Android 11+ |
| `READ_EXTERNAL_STORAGE` | Index and open files on Android 10 and below |

## Reset
- I've reset the version code and name to `1` so we can start fresh journey from now on.

## Credits & Acknowledgements

- **Original Concept & C++ Indexer**: FinDev's native C++ file indexing engine (`file_indexer.cpp`), JNI bridge architecture, `FileWatcher`, and `PreviewHelper` foundation are based on the original **[FileHub Android](https://github.com/filehub1/android)** project (`com.exiahuang.filehub`) by **exiahuang**.
- **FinDev Evolution**: Redesigned as a standalone native Kotlin, Jetpack Compose, and Material 3 Expressive Android application (`com.devson.findev`) with in-app file viewing, hidden-file indexing, and persistent state.

## License

[MIT](LICENSE)