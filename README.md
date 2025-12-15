# THINKLET Actuator

THINKLET ActuatorはAndroid上でMCPサーバーを実行するアプリケーションです。THINKLET端末のハードウェア機能（音量制御など）、音声合成（TTS）、他のTHINKLETアプリの起動機能をMCPツールとして外部に公開します。

## 概要

- **アプリ名**: Actuator
- **パッケージ名**: `ai.fd.thinklet.app.actuator`
- **MCPサーバー名**: THINKLET Actuator
- **バージョン**: 1.0.0
- **minSdk**: 27 (Android 8.1)
- **targetSdk/compileSdk**: 36

## 主な機能

### MCPツール

THINKLET Actuatorは以下のMCPツールを提供します：

| ツール名 | 説明 | パラメータ |
|---------|------|-----------|
| `volume_up` | THINKLETの音量を1段階上げます | なし |
| `volume_down` | THINKLETの音量を1段階下げます | なし |
| `launch_proximity_checker` | 近接センサーチェッカーアプリを起動します | なし |
| `speak_text` | 指定されたテキストを音声で読み上げます | `text` (string, 必須): 読み上げるテキスト |

### アーキテクチャ

- **MCPサーバー**: ポート9000でHTTPサーバーとして起動
- **通信方式**: SSE (Server-Sent Events)
- **サービス**: フォアグラウンドサービスとして常駐

## 技術スタック

### コアライブラリ

- **MCP Kotlin SDK** (`io.modelcontextprotocol:kotlin-sdk:0.8.1`): MCPサーバー実装
- **Ktor Server** (CIO, SSE): HTTPサーバーとServer-Sent Events
- **Ktor Client** (CIO): mimi API通信用HTTPクライアント
- **Mimi Client Kotlin SDK** (`ai.fd.mimi.client:0.0.1`): 音声合成API
  - `engine-ktor`: Ktorベースのネットワークエンジン
  - `service-token`: アクセストークン管理
  - `service-nict-tts`: NICT TTS (Text-to-Speech) サービス
- **THINKLET SDK** (`ai.fd.thinklet:sdk-audio:0.1.6`): 音量制御機能
- **Jetpack Compose**: UI構築
- **AndroidX Lifecycle**: ライフサイクル管理

### ビルドツール

- Gradle with Kotlin DSL
- Android Gradle Plugin 8.8.0

## セットアップ

### 前提条件

- Android Studio Ladybug以降
- JDK 17以降
- Android SDK 36
- Mimi API認証情報（TTS機能を使用する場合）

### 認証情報の設定

TTS機能を使用するには、`local.properties`にMimi APIの認証情報を追加してください：

```properties
# Mimi API認証情報
MIMI_APPLICATION_ID=your_application_id
MIMI_CLIENT_ID=your_client_id
MIMI_CLIENT_SECRET=your_client_secret
```

### ビルド方法

```bash
# クリーンビルド
./gradlew clean build

# デバッグAPKのビルド
./gradlew assembleDebug

# リリースAPKのビルド
./gradlew assembleRelease
```

### インストール

```bash
# デバッグAPKをインストール
./gradlew installDebug
```

## 使用方法

### アプリの起動

1. THINKLET端末にアプリをインストール
2. アプリを起動すると、自動的にMCPサーバーがポート9000で起動します
3. 通知バーに「MCP Server」の通知が表示されます

### MCPクライアントからの接続

MCPサーバーは以下のエンドポイントで接続できます：

```txt
http://<THINKLET端末のIPアドレス>:9000/sse
```

#### Claude Codeでの接続設定

`.mcp.json`に以下の設定を追加：

```json
{
  "mcpServers": {
    "thinklet-actuator-mcp": {
      "url": "http://<THINKLET端末のIPアドレス>:9000/sse"
    }
  }
}
```

### ツールの使用例

```bash
# Claude Codeから
> thinklet-actuator-mcpで音量を上げて
音量を1段階上げました

> thinklet-actuator-mcpで音量を下げて
音量を1段階下げました

> thinklet-actuator-mcpで近接センサーチェッカーアプリを起動して
近接センサーチェッカーアプリを起動しました

> thinklet-actuator-mcpで「こんにちは、世界」と発話させて
テキストを読み上げました: こんにちは、世界
```

### Claude Codeスラッシュコマンド

より簡単に使えるよう、機能別のスラッシュコマンドが用意されています：

#### `/volume` - 音量調整

THINKLET端末の音量を制御します。

```bash
# 音量を上げる
/volume up

# 音量を下げる
/volume down
```

#### `/speak` - テキスト読み上げ

Mimi NICT TTSを使用してテキストを音声で読み上げます。

```bash
# 日本語テキストを読み上げ
/speak こんにちは、世界

# 長いテキストも読み上げ可能
/speak これはテストメッセージです
```

#### `/launch-app` - アプリ起動

他のTHINKLETアプリケーションを起動します。

```bash
# 近接センサーチェッカーアプリを起動
/launch-app proximity

# 利用可能なアプリを確認
/launch-app
```

**注意**: これらのスラッシュコマンドを使用するには、thinklet-actuator-mcpサーバーが実行中である必要があります（デフォルト: http://localhost:9000）。

## 開発情報

### プロジェクト構造

```txt
app/src/main/java/ai/fd/thinklet/app/actuator/
├── MainActivity.kt           # アプリのエントリーポイント
├── McpServerService.kt       # MCPサーバーサービス
└── ui/theme/                 # Composeテーマ
    ├── Color.kt
    ├── Theme.kt
    └── Type.kt
```

### 主要コンポーネント

#### MainActivity

- アプリのエントリーポイント
- `McpServerService`をフォアグラウンドサービスとして起動
- Jetpack Composeを使用したシンプルなUI

#### McpServerService

- MCPサーバーを実行するフォアグラウンドサービス
- Ktor Server CIOエンジンでHTTPサーバーを起動
- SSEエンドポイントを提供してMCPクライアントと通信
- THINKLET SDK (`VolumeControl`) を使用した音量制御
- Mimi Client Kotlin SDK を使用した音声合成（TTS）
  - Ktor Client CIOエンジンでmimi APIと通信
  - `MimiTokenService`でアクセストークンを管理
  - `MimiNictTtsService`でテキストを音声データに変換
  - `AudioTrack`でPCM音声データを再生（16kHz, 16bit, Mono）
- Intentを使用した他のTHINKLETアプリの起動機能

### パーミッション

以下のパーミッションが必要です：

- `INTERNET`: ネットワーク通信
- `ACCESS_NETWORK_STATE`: ネットワーク状態の確認
- `FOREGROUND_SERVICE`: フォアグラウンドサービスの実行
- `FOREGROUND_SERVICE_DATA_SYNC`: データ同期タイプのフォアグラウンドサービス
