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
| `launch_app` | 設定ファイルの `launchApps` に書いたアプリだけを起動する。書かなければ、近接センサーチェッカーだけ([起動できるアプリの設定](#起動できるアプリの設定launchapps))。`launchApps` を空にすると、このツールは出ない | `app`(string、必須。`launchApps` の `name` のどれか) |

- `launch_app` は「起動を要求しました」と返します。Android は、アプリの起動を OS に依頼すると、アプリの画面が表示されるのを待たずに、依頼が済んだ時点で処理を戻します。そのため、依頼した後に画面が実際に表示されたか(起動の途中でアプリが失敗していないか)は、この結果からは分かりません。
  分かるのは、依頼の時点で分かる失敗(アプリが入っていない、クラス名の間違い、起動を許可されていない画面)だけで、これらは、エラーとして返ります。
- 音量の操作は「操作を送信しました」と返します。THINKLET SDK は、音量を変えられない状態でも例外を出さないためです。
- `speak_text` は、Josee TTS が無く、端末の既定のエンジンも日本語に対応していないとき、インストールを促すエラーを返します。

## セットアップ

### 前提

- Android Studio Quail 2(2026.1.2)以降(Android Gradle Plugin 9.3 に対応するバージョン)、JDK 17 以上、Android SDK 36(Build Tools 36.0.0)。Gradle は wrapper が取得します
- **GitHub アカウントと、personal access token (classic)**: THINKLET SDK を GitHub Packages から取得するために必要です
- 端末に **Josee TTS**(読み上げを使う場合)

### 1. THINKLET SDK の認証(`github.properties`)

THINKLET SDK は GitHub Packages で配布されています。取得には、`read:packages` のスコープを持つ **personal access token (classic)** が必要です
(fine-grained token は GitHub Packages でサポートされていません)。
発行の手順は、[GitHub のドキュメント](https://docs.github.com/ja/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens#creating-a-personal-access-token-classic)、
および [THINKLET 開発者向けドキュメント](https://fairydevicesrd.github.io/thinklet.app.developer/docs/startGuide/buildMultiMic#thinklet-app-sdk-%E3%81%AE%E5%B0%8E%E5%85%A5) を参照してください。

`github.properties.sample` を `github.properties` にコピーして、値を埋めます。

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
> ビルドの組み合わせ(AGP 9.3.1、Gradle 9.5.0、Kotlin 2.4.21、Hilt 2.60.1、KSP 2.3.14)で、動作を確認しています。Kotlin 2.4.21 が正式に対応する AGP は 9.3.1 までなので、AGP はこのバージョンにそろえています。
> 各ライブラリのバージョンは `gradle/libs.versions.toml` で管理しています。MCP Kotlin SDK 0.16.0 が Kotlin 標準ライブラリ 2.4 を要求するため、Kotlin 2.4 を使っています。Hilt 2.59 以降は AGP 9 が必須です。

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

**端末の再起動後は、自動では起動しません。** THINKLET の `key_config`(キーに割り当てる動作の設定)で、Actuator の起動をキーに割り当てておくことが可能です。再起動後も、画面を操作せずに、そのキーで起動し直せます(設定の方法は、[THINKLET のキーコンフィグの資料](https://fairydevicesrd.github.io/thinklet.app.developer/docs/keyConfig/)を参照してください)。

`adb` でも操作できます。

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
| `launchApps` | `launch_app` で起動を許すアプリ。書き方は [起動できるアプリの設定](#起動できるアプリの設定launchapps)。省略すると、近接センサーチェッカーだけ |

- **ファイルが無い**: 認証なしで起動します。
- **ファイルはあるが不正**(壊れた JSON、空のファイル、短い・空のトークン、`null` のトークン、**未知のキー(`authtoken` などの打ち間違い)**など): **サーバーを起動しません**。画面と logcat に理由が出ます。認証を意図した設定が壊れているときに、気づかず認証なしで公開しないためです。
- 設定ファイルの置き場所(外部ストレージ)を確保できないときも、起動しません。
- 平文の HTTP なので、トークンは、同じネットワーク上で盗聴される可能性があります。信頼できないネットワークでは、次の `adb forward` を使ってください。

### `adb forward` で接続する

USB でつないだ PC からだけ接続するなら、ネットワークに公開せずに済みます。

```bash
adb forward tcp:9000 tcp:9000
# 接続先: http://localhost:9000/mcp
```

## 起動できるアプリの設定(`launchApps`)

`launch_app` は、`actuator_config.json` の `launchApps` に書いたアプリだけを起動します。任意のパッケージを指定して起動することはできません。
書き方は、THINKLET の Launcher の設定(`key_config`)の `action-param` に合わせています。

```json
{
  "launchApps": [
    {
      "name": "proximity-checker",
      "description": "近接センサーの反応を確かめるアプリ",
      "action-param": {
        "package-name": "ai.fd.thinklet.app.proximitychecker",
        "class-name": ".MainActivity",
        "flags": ["FLAG_ACTIVITY_NEW_TASK", "FLAG_ACTIVITY_CLEAR_TOP"]
      }
    }
  ]
}
```

| キー | 説明 |
|---|---|
| `name` | **必須**。`launch_app` の `app` に指定する名前。小文字の英数字で始まり、英数字・ハイフン・アンダースコアで 32 文字まで。重複不可 |
| `description` | 任意。MCP クライアントに見える説明(200 文字まで、改行不可) |
| `action-param.package-name` | **必須**。起動するアプリのパッケージ名(ドットを含む) |
| `action-param.class-name` | 任意。起動する画面のクラス名。完全修飾名か、先頭が `.` の相対名(`package-name` を前に付けて展開します)。省略すると、アプリの起動用の画面を使います |
| `action-param.action-name` | 任意。Intent の action。`class-name` が必要です |
| `action-param.extras` | 任意。16 件まで。`key-name`、`key-type`(`String` または `int`。省略は `String`)、`key-value`(`int` は、文字列でなく数値) |
| `action-param.flags` | 任意。`FLAG_ACTIVITY_*` の 18 種(`FLAG_ACTIVITY_NEW_TASK`、`FLAG_ACTIVITY_CLEAR_TOP` など) |

- **書かなければ既定**: 近接センサーチェッカー(`proximity-checker`)だけです。`"launchApps": []` と書くと、起動できるアプリはなくなり、`launch_app` ツールも出ません。
- **不正なら起動しません**: 未知のキー(打ち間違い)、重複した `name`、使えない `flags` などは、サーバーを起動せず、画面と logcat に、項目の位置つきで理由を出します(例: `launchApps[1](name=proximity-checker): action-param.flags[0] ...`)。
- `FLAG_ACTIVITY_NEW_TASK` は、サービスから起動するために必須なので、書かなくても、常に付きます。
- **反映には、アプリの再起動と、MCP クライアントの再接続が要ります**(設定は、起動時にだけ読みます。ツールの一覧は、接続のときに取得されます)。

### `key_config` との違い

`key_config` の `action-param` をほぼそのまま使えますが、次の点が違います。

- `flags` は、`FLAG_ACTIVITY_*` の 18 種だけです。`key_config` の資料にある `FLAG_RECEIVER_*`、`FLAG_GRANT_*` などは、Activity の起動では別の意味になるため、不正にします。
- `class-name` は省略できます(`key_config` の資料には、省略の記載がありません)。
- `action-name` は、`class-name` と一緒に書きます。
- 外側の枠(`key-name`、`key-event`、`key-action`)は要りません。`name` と `description` を足します。

### 注意

- **`flags` を付けないと、すでに動いているアプリの画面が、呼ぶたびに積まれることがあります。** THINKLET LC01 で、近接センサーチェッカーを 4 回呼ぶと、`class-name` の有無にかかわらず、画面が 4 つ積まれました(別のアプリでは、`class-name` を省くと積まれないものもあり、アプリによって挙動が違います)。`FLAG_ACTIVITY_SINGLE_TOP`(動いている画面を再利用)か、`FLAG_ACTIVITY_CLEAR_TOP`(毎回作り直し)を付けると、1 つのままでした。使うアプリで確かめてください。
- 相対名(`.MainActivity`)の展開は、`package-name` を前に付けるだけです。アプリの `namespace` と `applicationId` が違うときは、完全修飾名で書いてください。
- **起動するだけで、録画などを始めるアプリ**(カメラのレコーダーなど)を許可すると、ネットワークから、無断で録画を始められる経路になります。設定や初期化に関わるアプリも、許可しないでください。許可するのは、必要なアプリだけにしてください。
- 起動のエラーは、`launch_app` の結果に出ます。「起動できる画面が見つかりません」は、アプリが入っていないか、クラス名の間違いです。「起動を許可されていません」は、相手の画面が非公開(`exported` でない)かもしれません。

### THINKLET アプリの例

公開されているアプリ(いずれも MIT ライセンス)の例です。パッケージ名とクラス名は、各リポジトリの `AndroidManifest.xml` と `build.gradle.kts` で確認しました(アプリの更新で、変わる可能性があります)。

| アプリ | リポジトリ | `package-name` | `class-name` |
|---|---|---|---|
| 近接センサーチェッカー | [thinklet.app.proximity-checker](https://github.com/FairyDevicesRD/thinklet.app.proximity-checker) | `ai.fd.thinklet.app.proximitychecker` | `.MainActivity` |
| Video Recorder | [thinklet.video.recorder](https://github.com/FairyDevicesRD/thinklet.video.recorder) | `com.example.fd.video.recorder` | `.MainActivity` |
| squid.run | [thinklet.squid.run](https://github.com/FairyDevicesRD/thinklet.squid.run) | `ai.fd.thinklet.app.squid.run` | `.MainActivity` |

録画や配信のアプリ(Video Recorder、squid.run)を許可するときは、起動しただけで、録画や配信が始まるかを確認し、上の注意を読んでください。

## MCP クライアントからの接続

接続先は `http://<THINKLET 端末の IP アドレス>:9000/mcp` です(Streamable HTTP)。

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
> thinklet-actuator-mcp で、設定した proximity-checker を起動して
```

### Claude Code のスキル

`.claude/skills/` に、機能別のスキルを置いています(`/volume` のように、スラッシュで呼び出せます。MCP サーバーが `thinklet-actuator-mcp` という名前で登録されている前提です)。

| スキル | 内容 |
|---|---|
| `/volume up`、`/volume down` | 音量の操作 |
| `/speak こんにちは` | テキストの読み上げ |
| `/launch-app proximity-checker` | `launch_app` で、設定したアプリの起動(`/launch-app` だけなら、起動できるアプリの一覧) |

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
