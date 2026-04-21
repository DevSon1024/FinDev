# FileHub Android

Android 文件管理与搜索应用，内置本地 Web 服务器，支持即时文件搜索和预览。同一网络内的任意浏览器均可访问您的 Android 设备文件。

## 功能特性

- **即时文件搜索** — 支持字符串、模糊、正则三种搜索模式
- **原生 C++ 索引器** — NDK 驱动的高性能文件索引（arm64-v8a、x86_64）
- **文件预览** — 支持 PDF、图片、视频、音频、Office 文档、Markdown、代码
- **局域网访问** — 同一 Wi-Fi 网络下的任意设备均可浏览和搜索文件
- **Basic 认证** — 可选的用户名/密码保护局域网访问
- **后台媒体播放** — 应用切换到后台时继续播放音视频
- **FileObserver** — 文件变化时自动刷新索引（可配置）
- **二维码** — 扫码即可在其他设备上打开
- **深色/浅色主题**

## 环境要求

- Android 8.0+（API 26+）
- Android NDK（从源码构建时需要）

## 安装

### 使用发布版 APK

从 [Releases](https://github.com/filehub1/android/releases) 下载最新 APK 安装即可。

### 从源码构建

**前置条件：**
- Android Studio（最新版）
- 通过 SDK Manager 安装 Android NDK
- JDK 17+

**构建步骤：**

1. 克隆仓库：
   ```bash
   git clone https://github.com/filehub1/android.git
   cd filehub
   ```

2. 构建 Web 前端：
   ```bash
   cd server
   npm install
   npm run build
   ```

3. 将前端资源复制到 Android：
   ```bash
   # Windows
   powershell -File scratch/copy-frontend.ps1

   # 或手动将 server/dist/renderer/ 复制到 android/app/src/main/assets/web/
   ```

4. 用 Android Studio 打开 `android/` 目录，在设备或模拟器上运行。

**构建发布版 APK：**
```bash
cd android
./gradlew assembleRelease
# APK 路径：android/app/build/outputs/apk/release/app-release.apk
```

## 权限说明

| 权限 | 用途 |
|------|------|
| `MANAGE_EXTERNAL_STORAGE` | 读取所有文件用于索引（Android 11+） |
| `READ_EXTERNAL_STORAGE` | 读取文件（Android 10 及以下） |
| `INTERNET` | 本地 HTTP 服务器提供 Web UI |

首次启动时应用会请求存储权限。Android 11+ 会跳转到系统设置页面，需手动授予"所有文件访问权限"。

## 使用方法

1. 启动应用 — 自动启动本地 Web 服务器
2. 按提示授予存储权限
3. 应用在后台开始索引文件
4. 在应用内浏览器中打开 Web UI，或通过应用显示的局域网地址在其他设备访问

### 搜索

- 在搜索框中输入关键词，结果即时显示
- 点击切换按钮切换搜索模式：**字符串** / **模糊** / **正则**
- 开启"在路径中搜索"可匹配完整文件路径

### 局域网访问

1. 进入应用**设置**
2. 开启**局域网访问**
3. 可选：设置用户名和密码
4. 在其他设备上扫描二维码或输入 URL

### 设置项说明

| 设置项 | 默认值 | 说明 |
|--------|--------|------|
| 索引目录 | `/storage/emulated/0` | 需要索引的目录 |
| 排除规则 | — | 跳过的文件/目录规则 |
| 主题 | 深色 | UI 主题 |
| 局域网访问 | 关闭 | 允许其他设备访问 |
| 局域网用户名 | — | Basic 认证用户名 |
| 局域网密码 | — | Basic 认证密码 |
| 后台媒体播放 | 开启 | 应用切后台时继续播放媒体 |
| 文件观察器 | 开启 | 文件变化时自动刷新索引 |
| XLSX 最大大小（MB） | 50 | Excel 预览的最大文件大小 |

## 架构说明

```
android/app/src/main/
├── cpp/
│   ├── CMakeLists.txt          # NDK 构建配置
│   └── file_indexer.cpp        # C++ 文件索引器（dirent + stat）
└── java/com/exiahuang/filehub/
    ├── MainActivity.kt         # WebView 宿主
    ├── FileApiServer.kt        # 基于 NanoHTTPD 的 REST API 服务器
    ├── FileIndexer.kt          # 原生索引器的 Kotlin 封装
    ├── FileIndexerNative.kt    # JNI 桥接
    ├── FileWatcher.kt          # FileObserver + ContentObserver
    └── PreviewHelper.kt        # 文件预览逻辑
```

## 许可证

MIT


## Downloads

[![Release](https://img.shields.io/github/v/release/filehub1/android?include_prereleases&label=release)](https://github.com/filehub1/android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/filehub1/android/total)](https://github.com/filehub1/android/releases/latest)

## QR Code

Scan to download:

![QR Code](android-qr.png)
