# サードパーティのソフトウェア

THINKLET Actuator は、次のソフトウェアを使っています。Actuator 自体は [MIT License](LICENSE) です。
ライセンスの全文は、各プロジェクトの配布物を参照してください。

## 1. アプリ(APK)に含まれるライブラリ

| ライブラリ | 用途 | ライセンス |
|---|---|---|
| [MCP Kotlin SDK](https://github.com/modelcontextprotocol/kotlin-sdk)(`io.modelcontextprotocol:kotlin-sdk-server`) | MCPサーバー | MIT License |
| [Ktor](https://ktor.io/)(server-core、server-cio、serialization-kotlinx-json など) | HTTPサーバー | Apache License 2.0 |
| [Kotlin](https://kotlinlang.org/)(stdlib、kotlin-reflect)、[kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)、kotlinx-io、kotlinx-atomicfu、kotlinx-collections-immutable | 言語の標準ライブラリ、非同期処理、JSON | Apache License 2.0 |
| [Dagger / Hilt](https://dagger.dev/hilt/) | 依存性の注入 | Apache License 2.0 |
| [AndroidX](https://developer.android.com/jetpack/androidx)(Core、Lifecycle、Activity、Navigation、Hilt ほか)、[Jetpack Compose](https://developer.android.com/jetpack/compose)(Material 3 を含む) | Android の基盤、UI | Apache License 2.0 |
| [kotlin-logging](https://github.com/oshai/kotlin-logging) | ログ(MCP Kotlin SDK が使用) | Apache License 2.0 |
| [SLF4J](https://www.slf4j.org/)(slf4j-api) | ログの API(MCP Kotlin SDK、Ktor が使用) | MIT License |
| [Typesafe Config](https://github.com/lightbend/config) | 設定(Ktor が使用) | Apache License 2.0 |
| Guava(listenablefuture)、JSpecify、javax.inject / jakarta.inject、JSR 305 | 注釈、補助 | Apache License 2.0(各 POM の表記) |
| [THINKLET App SDK](https://github.com/FairyDevicesRD/thinklet.app.sdk)(`ai.fd.thinklet:sdk-audio`) | 音量の制御 | Fairy Devices の SDK。GitHub Packages から取得して使う(手順は [README](README.md#1-thinklet-sdk-の認証githubproperties))。このリポジトリには含まれない |

依存の一覧は、`./gradlew :app:dependencies --configuration releaseRuntimeClasspath` で確認できます。

## 2. 実行時に使う、別のアプリ(このリポジトリには含まれない): Josee TTS

日本語の読み上げ(`speak_text`)には、オフラインの Text-to-Speech エンジン
**[Josee TTS](https://github.com/FairyDevicesRD/droid.josee.tts)**(Android の `TextToSpeech` エンジンのアプリ)を、
**別に**端末へインストールして使います。Actuator は Josee TTS を同梱せず、Android 標準の `TextToSpeech` API を通して使うだけです。

Josee TTS 自体は MIT License です。Josee TTS は内部で次のソフトウェアを使っています(Josee TTS の README による)。
Josee TTS を再配布する場合は、これらの帰属表示が必要です。

| コンポーネント | 内容 | ライセンス | 著作権 |
|---|---|---|---|
| OpenJTalk | 日本語の音声合成 | Modified BSD License | Copyright (c) 2008-2016, Nagoya Institute of Technology, Department of Computer Science |
| HTS Engine API | HMM ベースの音声合成エンジン | Modified BSD License | Copyright (c) 2001-2014, Nagoya Institute of Technology, Department of Computer Science / Tokyo Institute of Technology |
| HTS Voice "Mei"(`mei_normal.htsvoice`、バージョン 1.5、[MMDAgent](http://www.mmdagent.jp/)) | 日本語の女性音声モデル | **Creative Commons Attribution 3.0** | Copyright (c) 2009-2018, Nagoya Institute of Technology, Department of Computer Science |
| MeCab | 日本語の形態素解析 | Modified BSD License | Copyright (c) 2001-2008, Taku Kudo / Copyright (c) 2004-2008, Nippon Telegraph and Telephone Corporation |
| NAIST Japanese Dictionary(`open_jtalk_dic_utf_8`) | MeCab 用の辞書 | Modified BSD License(NAIST 部分と UniDic 部分) | Copyright (c) 2009, Nara Institute of Science and Technology / Copyright (c) 2011-2017, The UniDic Consortium |
| Flite | 英語の音声合成 | BSD-style license | Copyright (c) 1999-2017, Language Technologies Institute, Carnegie Mellon University |
| CMU US CLB Voice(`cmu_us_clb.flitevox`) | 米国英語の女性音声 | BSD-style license | Copyright (c) 2005-2014, Language Technologies Institute, Carnegie Mellon University |

音声「Mei」は CC BY 3.0 のため、**読み上げた音声を公開する場合(動画、デモの説明資料など)は、クレジット(出典と著作権者)の表示が必要**です。
たとえば「音声合成: Josee TTS(OpenJTalk、HTS Voice "Mei" © Nagoya Institute of Technology、CC BY 3.0)」のように記してください。
