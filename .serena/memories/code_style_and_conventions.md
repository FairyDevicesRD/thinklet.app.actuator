# コードスタイルと規約

## 命名規則

### Kotlin命名規則

- **クラス名**: パスカルケース (例: `MainActivity`, `McpServerService`)
- **メソッド名**: キャメルケース (例: `onCreate`, `startServer`, `createNotificationChannel`)
- **変数・プロパティ名**: キャメルケース (例: `serverEngine`, `audioManager`, `serviceIntent`)
- **定数**: アッパースネークケース (例: `CHANNEL_ID`)
- **パッケージ名**: すべて小文字、ドット区切り (例: `ai.fd.thinklet.app.actuator`)

## コメント

- **言語**: 日本語
- コードの意図や重要な処理には日本語コメントを付ける
- 例:
  ```kotlin
  // McpServerService をフォアグラウンドで開始
  // 通知チャンネルID
  // Androidの音量を変更（メインスreadで行う必要などの考慮が必要な場合はHandlerを使用）
  ```

## Kotlinスタイル

- プロパティの型推論を活用
- nullableな型は `?` を使用 (例: `serverEngine: ApplicationEngine?`)
- Android標準の `lateinit` やnullable型を適切に使い分ける
- override メソッドは `override` キーワードを明示

## Jetpack Compose規約

- Composable関数はパスカルケース (例: `Greeting`, `ActuatorTheme`)
- `@Composable` アノテーションを必ず付ける
- プレビュー用には `@Preview` アノテーションを使用

## Androidマニフェスト

- インデント: スペース4つ
- XMLフォーマット: Android Studioの標準フォーマットに従う

## Gradle設定

- Kotlin DSL (`.gradle.kts`) を使用
- バージョンカタログ (`gradle/libs.versions.toml`) で依存関係のバージョンを一元管理
- プラグインは `alias(libs.plugins.xxx)` 形式で参照

## コミットメッセージ

- **言語**: 日本語
- カスタムコマンド `/gen-commit-msg` を使用して生成可能
- 形式:
  - 簡潔版: 50文字以内の要約
  - 詳細版: 箇条書きで詳細を記述
  - 機能別版: 機能に焦点を当てた説明

## Linting/Formatting

- 明示的なlinting/formattingツール (detekt, ktlintなど) の設定は現在なし
- Android Studioの標準フォーマッター (Kotlin公式スタイル) に従う
- コード整形: Android Studio の Code → Reformat Code (Cmd+Option+L) を使用
