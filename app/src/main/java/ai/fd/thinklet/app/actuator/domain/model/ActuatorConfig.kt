package ai.fd.thinklet.app.actuator.domain.model

/**
 * Actuator の設定
 *
 * 端末の `actuator_config.json` から読み込む(画面を持たない THINKLET では、adb push で置く)。
 *
 * @property authToken MCPサーバーへの接続に求めるトークン(Bearer)。null なら認証なし
 * @property allowedHosts Host ヘッダーで追加で許可するホスト名。IPアドレスと localhost は、設定しなくても許可される
 * @property launchApps `launch_app` ツールで起動を許すアプリ。書かなければ [DEFAULT_LAUNCH_APPS]、空なら起動を許すアプリなし
 */
data class ActuatorConfig(
    val authToken: String? = null,
    val allowedHosts: List<String> = emptyList(),
    val launchApps: List<LaunchApp> = DEFAULT_LAUNCH_APPS,
)

/** 設定ファイルの読み込み結果 */
sealed interface ConfigLoadResult {
    /** 設定ファイルが無い。設定なし(認証なし)として扱う */
    data object NotFound : ConfigLoadResult

    /** 読み込めた */
    data class Loaded(val config: ActuatorConfig) : ConfigLoadResult

    /**
     * ファイルはあるが、読めない、または内容が不正
     *
     * 認証を意図した設定が壊れているときに、気づかず認証なしで公開しないよう、サーバーは起動しない
     */
    data class Invalid(val reason: String) : ConfigLoadResult
}
