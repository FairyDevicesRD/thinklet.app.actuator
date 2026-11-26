# THINKLET Actuator

THINKLET Actuator は、Android 上で [MCP](https://modelcontextprotocol.io/)(Model Context Protocol)サーバーを動かすアプリです。
THINKLET 端末のハードウェア機能(音量の制御)、音声合成(読み上げ)、他のアプリの起動を、MCP のツールとして外部に公開します。
Claude Code などの MCP クライアントから、ネットワーク経由で THINKLET を操作できます。

- 通信は **Streamable HTTP**(`POST /mcp`、ステートレス)
- 読み上げは、オフラインの **Josee TTS**(認証情報やネットワークは不要。Josee TTS が無いときの代替は、[Josee TTS のインストール](#3-josee-tts-のインストール読み上げを使う場合) を参照)
- ツールは、音量の上下、テキストの読み上げ、近接センサーチェッカーの起動

> [!WARNING]
> トークンを設定しないと、**認証なし**で動きます。同じネットワークの誰でも、端末を操作できます。
> 共有の Wi-Fi では、必ず [アクセス制御](#アクセス制御) の設定をしてください。

## 対応端末

**THINKLET(Android 8.1、API 27)専用**です。それ以外の端末は、動作を確認していません。

| 項目 | 値 |
|---|---|
| アプリ名 / パッケージ名 | Actuator / `ai.fd.thinklet.app.actuator` |
| minSdk / targetSdk | 27 / 36 |
| MCP サーバー名 | THINKLET Actuator |
| ポート | 9000 |

## MCP ツール

| ツール名 | 説明 | パラメータ |
|---|---|---|
| `volume_up` | THINKLET の音量を 1 段階上げる | なし |
| `volume_down` | THINKLET の音量を 1 段階下げる | なし |
| `speak_text` | テキストを音声で読み上げる。**読み上げが終わるまで応答しない**(上限 45 秒)。同時に呼ぶと、順番に読み上げ、前の読み上げを待つのは 10 秒まで | `text`(string、必須。**150 文字まで**。Josee TTS で、1 文字あたり約 0.2 秒かかる。長い文は、分けて呼ぶ) |
| `launch_proximity_checker` | 近接センサーチェッカー(`ai.fd.thinklet.app.proximitychecker`)を起動する。固定のアプリだけで、任意のアプリは起動できない | なし |

- 音量の操作は「操作を送信しました」と返します。THINKLET SDK は、音量を変えられない状態でも例外を出さないためです。
- `speak_text` は、Josee TTS が無く、端末の既定のエンジンも日本語に対応していないとき、インストールを促すエラーを返します。

## セットアップ

### 前提

- Android Studio(Android Gradle Plugin 8.13 に対応した版)、JDK 17 以上、Android SDK 36
- **GitHub アカウントと、personal access token (classic)**: THINKLET SDK を GitHub Packages から取得するために必要です
- 端末に **Josee TTS**(読み上げを使う場合)

### 1. THINKLET SDK の認証(`github.properties`)

THINKLET SDK は GitHub Packages で配布されています。取得には、`read:packages` のスコープを持つ **personal access token (classic)** が必要です
(fine-grained token は GitHub Packages でサポートされていません)。
発行の手順は、[GitHub のドキュメント](https://docs.github.com/ja/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens#creating-a-personal-access-token-classic)、
および [THINKLET 開発者向けドキュメント](https://fairydevicesrd.github.io/thinklet.app.developer/) を参照してください。

`github.properties.sample` を `github.properties` にコピーして、値を埋めます(`github.properties` は `.gitignore` 済みです)。

```properties
username=あなたの GitHub のユーザー名
token=発行したトークン
```

環境変数 `GITHUB_ACTOR` / `GITHUB_TOKEN` でも指定できます(`github.properties` が優先されます)。
認証がないと、依存の解決のときに `401 Unauthorized` で失敗します。トークンはパスワードと同様に扱い、コミットしないでください。

### 2. ビルドとインストール

```bash
# デバッグ APK のビルド
./gradlew assembleDebug

# 端末に接続した状態で、インストール
./gradlew installDebug

# テスト(JVM の単体テスト)
./gradlew test
```

> [!NOTE]
> ビルドの組み合わせ(Kotlin 2.3.21、Hilt 2.58、KSP 2.3.12、AGP 8.13.2)には理由があります。
> MCP Kotlin SDK 0.16.0 が要求する Kotlin 標準ライブラリ(2.4)を、Hilt 2.58 が読めないため、標準ライブラリを Kotlin のバージョンに固定しています(`app/build.gradle.kts`)。
> Hilt 2.59 以降は AGP 9 が必須です。AGP 9 へ移行したら、この固定は外せます。

### 3. Josee TTS のインストール(読み上げを使う場合)

[Josee TTS](https://github.com/FairyDevicesRD/droid.josee.tts) は、日本語(OpenJTalk)と英語(Flite)に対応した、完全オフラインの TTS エンジンです。
Android の `TextToSpeech` エンジンのアプリで、**別に**インストールします(このリポジトリには含まれません)。
ビルドと導入の手順は、Josee TTS の README を参照してください。**arm64-v8a のみ**対応です(x86 のエミュレーターでは動きません)。

```bash
# 入っているか確認(package:ai.fd.josee.app.tts と表示されれば OK)
adb shell pm list packages | grep josee
```

- Actuator は、システムの既定の TTS エンジンを変えず、Josee TTS(`ai.fd.josee.app.tts`)を指定して使います。
- **Josee TTS が無いと、端末の既定のエンジンに切り替わります。**
  - 既定のエンジンが日本語に対応していれば、そのエンジンで読み上げます。**そのエンジンが、ネットワークを使って合成することがあります**(読み上げるテキストが、端末の外に送られる場合があります)。オフラインで動くのは、Josee TTS を使うときだけです。また、動作を確認しているのは、Josee TTS だけです。
  - 切り替わったときは、logcat に、使うエンジンの名前を警告で出します(`TtsRepository: Josee TTS is not installed; using the device's default TTS engine (...)`)。
  - THINKLET の既定のエンジン(Pico)は日本語に対応していないので、Josee TTS が無いと、`speak_text` が、インストールを促すエラーになります。
- 音声「Mei」は CC BY 3.0 です。読み上げた音声を公開するときは、クレジットの表示が必要です([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md))。

### 4. 起動

1. アプリ(Actuator)を起動します。MCP サーバーがポート 9000 で始まります。
2. 通知バーに「MCP Server」の通知が出ます。画面に、接続先(`http://<端末の IP>:9000/mcp`)と、認証の有無が表示されます。

THINKLET は画面がほとんど見られないので、`adb` で操作できます。**端末の再起動後は、自動では起動しません**。

```bash
# 起動
adb shell am start -n ai.fd.thinklet.app.actuator/.MainActivity

# 再起動(設定ファイルを変えた後など)
adb shell am force-stop ai.fd.thinklet.app.actuator
adb shell am start -n ai.fd.thinklet.app.actuator/.MainActivity
```

## アクセス制御

### Host と Origin の検査

DNS rebinding(悪意のあるサイトから、ブラウザ経由で LAN 内の端末を操作される攻撃)への対策として、次の検査をしています。

- **Host**: IP アドレス(`192.168.1.5` など)と `localhost` だけ許可します。ドメイン名での接続は拒否します(`403`)。
  `thinklet.local` のような名前で接続したいときは、設定の `allowedHosts` に追加します。
- **Origin**: ブラウザが付ける Origin が、`localhost` 系のときだけ許可します。Origin が無い要求(MCP クライアントなど)は許可します。

### トークン認証(任意)

`actuator_config.json` に `authToken` を設定すると、`Authorization: Bearer <token>` が無い、または違う要求を `401` で拒否します。
未設定なら、認証なしで動きます(起動時にログと画面で警告します)。

設定ファイルの置き場所(アプリを **1 回起動してから**置きます。ディレクトリがアプリの初回起動で作られるためです):

```
/storage/emulated/0/Android/data/ai.fd.thinklet.app.actuator/files/actuator_config.json
```

```json
{
  "authToken": "ここに、推測されにくい文字列(16 文字以上)",
  "allowedHosts": ["thinklet.local"]
}
```

```bash
# トークンの作り方の例
openssl rand -hex 32

# 端末に置く(置いたら、アプリを再起動する)
adb push actuator_config.json /storage/emulated/0/Android/data/ai.fd.thinklet.app.actuator/files/actuator_config.json
adb shell am force-stop ai.fd.thinklet.app.actuator
adb shell am start -n ai.fd.thinklet.app.actuator/.MainActivity
```

| キー | 説明 |
|---|---|
| `authToken` | 接続に求めるトークン。16 文字以上、空白・制御文字・ASCII 以外は不可。キーごと省略すると、認証なし |
| `allowedHosts` | Host として、追加で許可するホスト名(小文字の英数字、ハイフン、ドットだけ) |

- **ファイルが無い**: 認証なしで起動します。
- **ファイルはあるが不正**(壊れた JSON、空のファイル、短い・空のトークン、`null` のトークン、**未知のキー(`authtoken` などの打ち間違い)**など): **サーバーを起動しません**。画面と logcat に理由が出ます。認証を意図した設定が壊れているときに、気づかず認証なしで公開しないためです。
- 設定ファイルの置き場所(外部ストレージ)を確保できないときも、起動しません。
- 平文の HTTP なので、トークンは、同じネットワーク上で盗聴される可能性があります。信頼できないネットワークでは、次の `adb forward` を使ってください。

### `adb forward` で接続する(推奨)

USB でつないだ PC からだけ接続するなら、ネットワークに公開せずに済みます。

```bash
adb forward tcp:9000 tcp:9000
# 接続先: http://localhost:9000/mcp
```

## MCP クライアントからの接続

接続先は `http://<THINKLET 端末の IP アドレス>:9000/mcp` です(Streamable HTTP)。以前の `/sse`(SSE)は、廃止しました。

### Claude Code

```bash
# 認証なしの場合
claude mcp add --transport http thinklet-actuator-mcp http://<端末の IP>:9000/mcp

# トークンを設定している場合
claude mcp add --transport http thinklet-actuator-mcp http://<端末の IP>:9000/mcp \
  --header "Authorization: Bearer <token>"
```

`.mcp.json` に書くなら、[`.mcp.json.sample`](.mcp.json.sample) を参考にしてください(トークンは環境変数で渡せます)。

トークンが違うと、`401` が返ります。クライアントによっては、「認証が必要です」のように表示されます。トークンと `allowedHosts` を確認してください。

### MCP Inspector

```bash
npx -y @modelcontextprotocol/inspector
```

Transport に Streamable HTTP を選び、URL に `http://localhost:9000/mcp`(`adb forward` 経由)を指定します。

### 使用例

```text
> thinklet-actuator-mcp で音量を上げて
> thinklet-actuator-mcp で「こんにちは、世界」と発話させて
> thinklet-actuator-mcp で近接センサーチェッカーを起動して
```

### Claude Code のスラッシュコマンド

`.claude/commands/` に、機能別のコマンドを置いています(MCP サーバーが `thinklet-actuator-mcp` という名前で登録されている前提です)。

| コマンド | 内容 |
|---|---|
| `/volume up`、`/volume down` | 音量の操作 |
| `/speak こんにちは` | テキストの読み上げ |
| `/launch-app proximity` | 近接センサーチェッカーの起動 |

## 開発

MVVM のレイヤード構成で、Hilt で依存性を注入しています。

```txt
app/src/main/java/ai/fd/thinklet/app/actuator/
├── ActuatorApplication.kt              # Hilt Application
├── MainActivity.kt                     # サーバーの状態を表示する画面。サービスを起動する
├── ui/                                 # UI 層(Compose、ViewModel、UI ステート)
├── domain/                             # ドメイン層
│   ├── model/                         # ActuatorConfig、ServerStatus
│   ├── usecase/                       # volume/、tts/、app/、server/
│   └── repository/                    # Repository のインターフェース
├── data/                               # データ層
│   ├── mcp/
│   │   ├── McpServerManager.kt        # サーバーの起動・停止と状態
│   │   ├── McpHttpModule.kt           # Streamable HTTP(ステートレス)+ Host/Origin/トークンの検査
│   │   ├── McpToolRegistrar.kt        # ツールの登録(Android に依存しない)
│   │   └── HostPolicy.kt              # Host/Origin の判定(Android に依存しない)
│   ├── repository/                    # Repository の実装(音量、TTS、アプリ起動、設定)
│   ├── tts/UtteranceTracker.kt        # 読み上げの完了の追跡(Android に依存しない)
│   └── service/McpServerService.kt    # フォアグラウンドサービス
└── di/                                 # Hilt モジュール
```

- **UI 層 → ドメイン層 → データ層**の順に依存します。ViewModel は UseCase を経由します。
- ツールを追加するときは、UseCase(必要なら Repository)を作り、`McpToolRegistrar.kt` に `addTool` を足します。
- テストは JVM の単体テストです(`./gradlew test`)。MCP の往復、認証、Host/Origin の検査は、`testApplication` で確認しています。

### コードスタイル

Kotlin のコードの整形は、[Spotless](https://github.com/diffplug/spotless) に任せています(ktfmt の kotlinlang スタイル)。

```bash
# 整形する(コミットの前に実行してください)
./gradlew spotlessApply

# 検査する(./gradlew build や check にも含まれます)
./gradlew spotlessCheck
```

プルリクエストでは、GitHub Actions(`.github/workflows/spotless.yaml`)が `spotlessCheck` を実行します。
Kotlin のコード(`*.kt`)と、Gradle のビルドスクリプト(`*.gradle.kts`)が対象です。

#### 日本語の KDoc の書き方

KDoc(`/** ... */`)は、ktfmt が、段落ごとに 100 文字で折り返して整形します。日本語は単語の区切りに空白がないため、**次の書き方にすると、整形で崩れません**。

- 要約の行の後に、**空行**を入れる(空行がないと、要約と本文が、1 行に結合される)
- 段落は、**1 行**に書く(複数行に分けると、結合された位置に空白が入ることがある)

```kotlin
/**
 * Host ヘッダーを許可するか
 *
 * 要求ごとに呼ばれるので、ここでは正規化せず、そのまま検索する。
 */
```

表や図など、整形してはいけない例外は、`// spotless:off` と `// spotless:on` で囲むと、整形の対象から外せます。

## ライセンス

[MIT License](LICENSE)

使用しているライブラリと、別にインストールする Josee TTS のライセンスは、[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) を参照してください。
セキュリティについては、[SECURITY.md](SECURITY.md) を参照してください。
