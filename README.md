# FileHub Android

An Android file manager and search app that provides instant file search and preview via a built-in local web server. Access your Android device's files from any browser on the same network.

## Features

- **Instant file search** — String, Fuzzy, and Regex search modes
- **Native C++ indexer** — NDK-powered file indexing for high performance (arm64-v8a, x86_64)
- **File preview** — PDF, images, video, audio, Office documents, Markdown, code
- **LAN access** — Browse and search files from any device on the same Wi-Fi network
- **Basic Auth** — Optional username/password protection for LAN access
- **Background media playback** — Continue playing audio/video when the app is in the background
- **FileObserver** — Automatic index refresh when files change (configurable)
- **QR code** — Scan to open on another device instantly
- **Dark/Light theme**

## Requirements

- Android 8.0+ (API 26+)
- Android NDK (for building from source)

## Installation

### From Release APK

Download the latest APK from [Releases](https://github.com/filehub1/android/releases) and install it.

### Build from Source

**Prerequisites:**
- Android Studio (latest)
- Android NDK installed via SDK Manager
- JDK 17+

**Steps:**

1. Clone the repository:
   ```bash
   git clone https://github.com/filehub1/android.git
   cd filehub
   ```

2. Build the web frontend:
   ```bash
   cd server
   npm install
   npm run build
   ```

3. Copy frontend assets to Android:
   ```bash
   # Windows
   powershell -File scratch/copy-frontend.ps1

   # Or manually copy server/dist/renderer/ to android/app/src/main/assets/web/
   ```

4. Open `android/` in Android Studio and run on device or emulator.

**Build release APK:**
```bash
cd android
./gradlew assembleRelease
# APK: android/app/build/outputs/apk/release/app-release.apk
```

## Permissions

| Permission | Purpose |
|-----------|---------|
| `MANAGE_EXTERNAL_STORAGE` | Read all files for indexing (Android 11+) |
| `READ_EXTERNAL_STORAGE` | Read files (Android 10 and below) |
| `INTERNET` | Local HTTP server for web UI |

On first launch, the app will request storage permission. On Android 11+, you will be redirected to the system settings to grant "All files access".

## Usage

1. Launch the app — it starts a local web server automatically
2. Grant storage permission when prompted
3. The app begins indexing your files in the background
4. Open the web UI in the in-app browser, or access it from another device via the LAN URL shown in the app

### Search

- Type in the search box for instant results
- Switch search mode with the toggle button: **String** / **Fuzzy** / **Regex**
- Enable "Search in path" to match against full file paths

### LAN Access

1. Go to **Settings** in the app
2. Enable **LAN Access**
3. Optionally set a username and password
4. Scan the QR code or enter the URL on another device

### Settings

| Setting | Default | Description |
|---------|---------|-------------|
| Indexed Directories | `/storage/emulated/0` | Directories to index |
| Exclude Patterns | — | File/directory patterns to skip |
| Theme | Dark | UI theme |
| LAN Access | Off | Allow access from other devices |
| LAN Username | — | Basic auth username |
| LAN Password | — | Basic auth password |
| Background Media Playback | On | Keep media playing when app is in background |
| File Observer | On | Auto-refresh index when files change |
| XLSX Max Size (MB) | 50 | Maximum file size for Excel preview |

## Architecture

```
android/app/src/main/
├── cpp/
│   ├── CMakeLists.txt          # NDK build config
│   └── file_indexer.cpp        # C++ file indexer (dirent + stat)
└── java/com/exiahuang/filehub/
    ├── MainActivity.kt         # WebView host
    ├── FileApiServer.kt        # NanoHTTPD-based REST API server
    ├── FileIndexer.kt          # Kotlin wrapper for native indexer
    ├── FileIndexerNative.kt    # JNI bridge
    ├── FileWatcher.kt          # FileObserver + ContentObserver
    └── PreviewHelper.kt        # File preview logic
```

## License

MIT

## Downloads

[![Release](https://img.shields.io/github/v/release/filehub1/android?include_prereleases&label=release)](https://github.com/filehub1/android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/filehub1/android/total)](https://github.com/filehub1/android/releases/latest)

## QR Code

Scan to download:

![QR Code](android-qr.png)
