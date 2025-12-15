# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## プロジェクト概要

ActuatorはAndroid上でMCPサーバーを実行するアプリケーションです。MCP Kotlin SDKとKtorを使用して、THINKLET端末のハードウェア機能（音量制御など）をMCPツールとして外部に公開します。

- **MCPサーバー名**: THINKLET Actuator
- **パッケージ名**: `ai.fd.thinklet.app.actuator`
- **minSdk**: 27 (Android 8.1)
- **targetSdk/compileSdk**: 36
- **ビルドツール**: Gradle with Kotlin DSL
- **UIフレームワーク**: Jetpack Compose with Material3

## ビルドとテストコマンド

### ビルド
```bash
./gradlew build
```

### デバッグAPKのビルド
```bash
./gradlew assembleDebug
```

### リリースAPKのビルド
```bash
./gradlew assembleRelease
```

### テスト実行
```bash
# ユニットテスト
./gradlew test

# 特定のテストクラスを実行
./gradlew test --tests ai.fd.thinklet.app.actuator.ExampleUnitTest

# Instrumentedテスト (エミュレータまたは実機が必要)
./gradlew connectedAndroidTest
```

### クリーン
```bash
./gradlew clean
```

## アーキテクチャ

### コアコンポーネント

1. **MainActivity** (`app/src/main/java/ai/fd/thinklet/app/actuator/MainActivity.kt`)
   - アプリのエントリーポイント
   - `McpServerService`をフォアグラウンドサービスとして起動
   - Jetpack Composeを使用したシンプルなUI

2. **McpServerService** (`app/src/main/java/ai/fd/thinklet/app/actuator/McpServerService.kt`)
   - MCPサーバーを実行するフォアグラウンドサービス
   - Ktor CIOエンジンでHTTPサーバーを起動 (ポート8080)
   - SSEエンドポイントを提供してMCPクライアントと通信
   - THINKLET SDK (`VolumeControl`) を使用した音量制御ツールを提供
     - `volume_up`: 音量を1段階上げる
     - `volume_down`: 音量を1段階下げる

### 主要な依存関係

- **MCP Kotlin SDK** (`io.modelcontextprotocol:kotlin-sdk:0.8.1`): MCPサーバー実装
- **Ktor Server** (CIO, SSE): HTTPサーバーとServer-Sent Events
- **THINKLET SDK** (`ai.fd.thinklet:sdk-audio:0.1.6`): 音量制御機能
- **Jetpack Compose**: UI構築
- **AndroidX Core/Lifecycle**: Android基本ライブラリ

### パーミッション

以下のパーミッションが`AndroidManifest.xml`で宣言されています:
- `INTERNET`: ネットワーク通信
- `ACCESS_NETWORK_STATE`: ネットワーク状態の確認
- `FOREGROUND_SERVICE`: フォアグラウンドサービスの実行
- `FOREGROUND_SERVICE_DATA_SYNC`: データ同期タイプのフォアグラウンドサービス

## 開発上の注意点

### MCPサーバーの拡張

新しいMCPツールを追加する場合は、`McpServerService.kt`の`startServer()`メソッド内で`addTool()`を呼び出します。

#### シンプルなツール（パラメータなし）

```kotlin
addTool(
    name = "tool_name",
    description = "ツールの説明",
) { _ ->
    // ツールの実装
    CallToolResult(content = listOf(TextContent("結果")))
}
```

#### パラメータ付きツール

パラメータが必要な場合は、`inputSchema`に`buildJsonObject`を使用してJSON Schemaを定義します：

```kotlin
addTool(
    name = "tool_name",
    description = "ツールの説明。パラメータ: param (string)",
    inputSchema = Tool.Input(
        properties = buildJsonObject {
            putJsonObject("param") {
                put("type", "string")
                put("description", "パラメータの説明")
            }
        },
        required = listOf("param")
    )
) { request ->
    val param = request.arguments?.get("param")?.jsonPrimitive?.content
    // ツールの実装
    CallToolResult(content = listOf(TextContent("結果: $param")))
}
```

**注意**: 現在の実装では、シンプルさを優先してパラメータなしのツール（`volume_up`/`volume_down`）を採用しています。

### フォアグラウンドサービス

Android 8.0以降では、バックグラウンドでの長時間実行にはフォアグラウンドサービスが必要です。`McpServerService`は通知を表示してフォアグラウンドで実行されます。

### Composeテーマ

UIテーマは`app/src/main/java/ai/fd/thinklet/app/actuator/ui/theme/`配下で定義されています:

- `Theme.kt`: `ActuatorTheme`コンポーザブルとカラースキーム
- `Color.kt`: カラー定義
- `Type.kt`: タイポグラフィ定義

## カスタムコマンド

### /gen-commit-msg

日本語のコミットメッセージを生成します。ステージされた変更を分析し、以下の形式でメッセージを提供します:

- 簡潔版 (50文字以内)
- 詳細版 (箇条書き付き)
- 機能別版

詳細は`.claude/commands/gen-commit-msg.md`を参照してください。

## Gradle設定

バージョンカタログ (`gradle/libs.versions.toml`) を使用して依存関係を管理しています。新しい依存関係を追加する場合は、このファイルに定義を追加し、`app/build.gradle.kts`で参照します。
