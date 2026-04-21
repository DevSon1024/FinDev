# FileHub Android

内蔵ローカル Web サーバーによるファイル検索・プレビューを提供する Android アプリです。同一ネットワーク上の任意のブラウザから Android デバイスのファイルにアクセスできます。

## 機能

- **即時ファイル検索** — 文字列・あいまい・正規表現の 3 つの検索モード
- **ネイティブ C++ インデクサー** — NDK による高性能ファイルインデックス（arm64-v8a、x86_64）
- **ファイルプレビュー** — PDF・画像・動画・音声・Office ドキュメント・Markdown・コード
- **LAN アクセス** — 同一 Wi-Fi ネットワーク上の任意デバイスからファイルを閲覧・検索
- **Basic 認証** — LAN アクセスへのオプションのユーザー名/パスワード保護
- **バックグラウンドメディア再生** — アプリがバックグラウンドにある間も音声/動画を再生継続
- **FileObserver** — ファイル変更時にインデックスを自動更新（設定可能）
- **QR コード** — スキャンするだけで他デバイスから即アクセス
- **ダーク/ライトテーマ**

## 動作環境

- Android 8.0+（API 26+）
- Android NDK（ソースからビルドする場合）

## インストール

### リリース APK を使用する場合

[Releases](https://github.com/filehub1/android/releases) から最新の APK をダウンロードしてインストールしてください。

### ソースからビルドする場合

**前提条件：**
- Android Studio（最新版）
- SDK Manager から Android NDK をインストール済み
- JDK 17+

**手順：**

1. リポジトリをクローン：
   ```bash
   git clone https://github.com/filehub1/android.git
   cd filehub
   ```

2. Web フロントエンドをビルド：
   ```bash
   cd server
   npm install
   npm run build
   ```

3. フロントエンドアセットを Android にコピー：
   ```bash
   # Windows
   powershell -File scratch/copy-frontend.ps1

   # または手動で server/dist/renderer/ を android/app/src/main/assets/web/ にコピー
   ```

4. Android Studio で `android/` を開き、デバイスまたはエミュレーターで実行。

**リリース APK のビルド：**
```bash
cd android
./gradlew assembleRelease
# APK: android/app/build/outputs/apk/release/app-release.apk
```

## 権限

| 権限 | 用途 |
|------|------|
| `MANAGE_EXTERNAL_STORAGE` | インデックス用に全ファイルを読み取る（Android 11+） |
| `READ_EXTERNAL_STORAGE` | ファイルの読み取り（Android 10 以下） |
| `INTERNET` | Web UI 用ローカル HTTP サーバー |

初回起動時にストレージ権限を要求します。Android 11+ ではシステム設定にリダイレクトされ、「すべてのファイルへのアクセス」を手動で許可する必要があります。

## 使い方

1. アプリを起動 — ローカル Web サーバーが自動的に起動します
2. プロンプトに従いストレージ権限を付与
3. アプリがバックグラウンドでファイルのインデックスを開始
4. アプリ内ブラウザで Web UI を開くか、アプリに表示される LAN URL から他デバイスでアクセス

### 検索

- 検索ボックスに入力すると即座に結果が表示される
- 切り替えボタンで検索モードを変更：**文字列** / **あいまい** / **正規表現**
- 「パス内を検索」を有効にするとフルパスに対してマッチング

### LAN アクセス

1. アプリの**設定**を開く
2. **LAN アクセス**を有効化
3. 必要に応じてユーザー名とパスワードを設定
4. 他デバイスで QR コードをスキャンするか URL を入力

### 設定項目

| 設定 | デフォルト | 説明 |
|------|-----------|------|
| インデックス対象ディレクトリ | `/storage/emulated/0` | インデックスするディレクトリ |
| 除外パターン | — | スキップするファイル/ディレクトリパターン |
| テーマ | ダーク | UI テーマ |
| LAN アクセス | オフ | 他デバイスからのアクセスを許可 |
| LAN ユーザー名 | — | Basic 認証ユーザー名 |
| LAN パスワード | — | Basic 認証パスワード |
| バックグラウンドメディア再生 | オン | バックグラウンド時もメディアを再生継続 |
| ファイルオブザーバー | オン | ファイル変更時にインデックスを自動更新 |
| XLSX 最大サイズ（MB） | 50 | Excel プレビューの最大ファイルサイズ |

## アーキテクチャ

```
android/app/src/main/
├── cpp/
│   ├── CMakeLists.txt          # NDK ビルド設定
│   └── file_indexer.cpp        # C++ ファイルインデクサー（dirent + stat）
└── java/com/exiahuang/filehub/
    ├── MainActivity.kt         # WebView ホスト
    ├── FileApiServer.kt        # NanoHTTPD ベースの REST API サーバー
    ├── FileIndexer.kt          # ネイティブインデクサーの Kotlin ラッパー
    ├── FileIndexerNative.kt    # JNI ブリッジ
    ├── FileWatcher.kt          # FileObserver + ContentObserver
    └── PreviewHelper.kt        # ファイルプレビューロジック
```

## ライセンス

MIT

## Downloads

[![Release](https://img.shields.io/github/v/release/filehub1/android?include_prereleases&label=release)](https://github.com/filehub1/android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/filehub1/android/total)](https://github.com/filehub1/android/releases/latest)

## QR Code

Scan to download:

![QR Code](android-qr.png)
