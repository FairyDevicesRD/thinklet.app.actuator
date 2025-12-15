# 推奨コマンド

## ビルドコマンド

### プロジェクト全体のビルド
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

### クリーンビルド
```bash
./gradlew clean
./gradlew clean build
```

## テストコマンド

### ユニットテストの実行
```bash
./gradlew test
```

### 特定のテストクラスを実行
```bash
./gradlew test --tests ai.fd.thinklet.app.actuator.ExampleUnitTest
```

### 特定のテストメソッドを実行
```bash
./gradlew test --tests ai.fd.thinklet.app.actuator.ExampleUnitTest.testMethodName
```

### Instrumentedテスト（エミュレータまたは実機が必要）
```bash
./gradlew connectedAndroidTest
```

### テストレポートの生成
```bash
./gradlew test
# レポート: app/build/reports/tests/testDebugUnitTest/index.html
```

## インストールとデプロイ

### デバッグAPKのインストール（実機/エミュレータ）
```bash
./gradlew installDebug
```

### リリースAPKのインストール
```bash
./gradlew installRelease
```

### APKのアンインストール
```bash
./gradlew uninstallDebug
./gradlew uninstallRelease
```

### ビルド + インストール + 実行
```bash
./gradlew installDebug
adb shell am start -n ai.fd.thinklet.app.actuator/.MainActivity
```

## 依存関係管理

### 依存関係の一覧表示
```bash
./gradlew dependencies
```

### 依存関係の更新確認
```bash
./gradlew dependencyUpdates  # プラグインが必要
```

## Gradle情報

### 利用可能なタスクの一覧
```bash
./gradlew tasks
./gradlew tasks --all  # すべてのタスク
```

### Gradleバージョンの確認
```bash
./gradlew --version
```

## ADBコマンド（デバイス操作）

### 接続されているデバイスの確認
```bash
adb devices
```

### ログの表示（アプリのログをフィルタリング）
```bash
adb logcat | grep "ai.fd.thinklet.app.actuator"
adb logcat -s "McpServerService"
```

### アプリの強制停止
```bash
adb shell am force-stop ai.fd.thinklet.app.actuator
```

### アプリデータのクリア
```bash
adb shell pm clear ai.fd.thinklet.app.actuator
```

## カスタムコマンド（Claude Code）

### 日本語コミットメッセージの生成
```bash
/gen-commit-msg
```
ステージされた変更を分析し、日本語のコミットメッセージを生成します。

## macOS/Darwin固有のコマンド

### ファイル検索
```bash
find . -name "*.kt"
find . -type f -name "MainActivity.kt"
```

### テキスト検索
```bash
grep -r "McpServerService" app/src
grep -rn "volume_up\|volume_down" app/src  # 行番号付き
```

### ディレクトリ一覧
```bash
ls -la
ls -R  # 再帰的
```

### ファイル内容の表示
```bash
cat app/build.gradle.kts
head -n 20 settings.gradle.kts
tail -n 50 app/src/main/AndroidManifest.xml
```

## Gitコマンド

### 変更の確認
```bash
git status
git diff
git diff --cached  # ステージされた変更
```

### コミット
```bash
git add .
git commit -m "日本語のコミットメッセージ"
```

### ブランチ操作
```bash
git branch
git checkout -b feature/new-feature
git merge feature/new-feature
```
