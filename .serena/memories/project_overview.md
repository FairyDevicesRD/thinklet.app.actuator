# プロジェクト概要

## プロジェクトの目的

ActuatorはAndroid上でMCPサーバーを実行するアプリケーションです。THINKLET端末のハードウェア機能（音量制御など）をMCP (Model Context Protocol) ツールとして外部に公開し、AIエージェントやクライアントから制御可能にします。

## 技術スタック

- **言語**: Kotlin 2.0.21
- **ビルドシステム**: Gradle 8.13 with Kotlin DSL
- **Android SDK**:
  - minSdk: 27 (Android 8.1)
  - targetSdk/compileSdk: 36
- **UIフレームワーク**: Jetpack Compose with Material3
- **主要ライブラリ**:
  - MCP Kotlin SDK 0.8.1: MCPサーバー実装
  - Ktor 3.3.3 (CIO, SSE): HTTPサーバーとServer-Sent Events
  - THINKLET SDK 0.1.6 (sdk-audio): 音量制御機能
  - AndroidX Lifecycle, Core, Activity Compose

## パッケージ構成

- ルートパッケージ: `ai.fd.thinklet.app.actuator`
- UI: `ai.fd.thinklet.app.actuator.ui.theme`

## コードベースの構造

### メインコンポーネント

1. **MainActivity**: 
   - アプリのエントリーポイント
   - McpServerServiceをフォアグラウンドサービスとして起動・停止
   - Jetpack Composeを使用したシンプルなUI表示

2. **McpServerService**:
   - MCPサーバーを実行するAndroidフォアグラウンドサービス
   - MCPサーバー名: "THINKLET Actuator" (バージョン 1.0.0)
   - Ktor CIOエンジンでHTTPサーバーを起動 (ポート8080、0.0.0.0でバインド)
   - SSEエンドポイント (`/sse`) を提供
   - MCP Kotlin SDKを使用してツールを登録・提供
   - 現在実装されているツール:
     - `volume_up`: THINKLETの音量を1段階上げる（パラメータなし）
     - `volume_down`: THINKLETの音量を1段階下げる（パラメータなし）
   - THINKLET SDK (`VolumeControl`) を使用した音量制御

3. **UI Theme**:
   - `ui/theme/Theme.kt`: ActuatorTheme、LightColorScheme、DarkColorScheme
   - `ui/theme/Color.kt`: カラー定義
   - `ui/theme/Type.kt`: タイポグラフィ定義

### 重要なパーミッション

- `INTERNET`: ネットワーク通信
- `ACCESS_NETWORK_STATE`: ネットワーク状態の確認
- `FOREGROUND_SERVICE`: フォアグラウンドサービスの実行
- `FOREGROUND_SERVICE_DATA_SYNC`: データ同期タイプのフォアグラウンドサービス

## プロジェクトの開発方針

- Android 8.0以降の長時間実行にはフォアグラウンドサービスを使用
- 日本語でのコメントとコミットメッセージ
- Jetpack Composeを使用したモダンなAndroid UI開発
- シンプルさを優先: 音量制御は相対的な変更（1段階ずつ）で実装
