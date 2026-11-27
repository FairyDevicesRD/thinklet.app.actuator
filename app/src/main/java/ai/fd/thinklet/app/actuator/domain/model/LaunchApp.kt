package ai.fd.thinklet.app.actuator.domain.model

/**
 * 起動を許すアプリ(設定ファイルの `launchApps` の 1 項目)
 *
 * `launch_app` ツールは、ここに書かれたアプリだけを起動する。形は、THINKLET の Launcher の設定(`key_config`)の `action-param`
 * に合わせている。
 *
 * @property name ツールの引数(`app`)に使う名前。MCP のクライアントには、この名前の一覧が見える
 * @property packageName 起動するアプリのパッケージ名
 * @property description 名前の説明(任意)。ツールの説明に並べる
 * @property className 起動する画面のクラス名。**展開済みの完全修飾名**だけを持つ(相対名は、設定の読み込みで展開する)。null なら、アプリの起動用の画面を使う
 * @property action Intent に付ける action(任意)。[className] が必要
 * @property extras Intent に付ける extra
 * @property flags Intent に付ける flags。`FLAG_ACTIVITY_NEW_TASK` は、指定がなくても、常に付く
 */
data class LaunchApp(
    val name: String,
    val packageName: String,
    val description: String? = null,
    val className: String? = null,
    val action: String? = null,
    val extras: List<LaunchExtra> = emptyList(),
    val flags: Set<LaunchFlag> = emptySet(),
)

/** Intent に付ける extra(THINKLET の `key_config` と同じく、String と Int だけ) */
data class LaunchExtra(val key: String, val value: LaunchExtraValue)

/** [LaunchExtra] の値 */
sealed interface LaunchExtraValue {
    data class Text(val value: String) : LaunchExtraValue

    data class Number(val value: Int) : LaunchExtraValue
}

/**
 * Activity の起動で使える Intent の flags
 *
 * THINKLET の `key_config` の資料に載っている別名のうち、`FLAG_ACTIVITY_*` の 18 種。別名は、そのまま [name]。 資料に載っている、残りの 12
 * 種(`FLAG_RECEIVER_*`、`FLAG_GRANT_*` など)は、Activity の起動では別の意味になるため、使えない。
 */
enum class LaunchFlag {
    FLAG_ACTIVITY_CLEAR_TASK,
    FLAG_ACTIVITY_SINGLE_TOP,
    FLAG_ACTIVITY_BROUGHT_TO_FRONT,
    FLAG_ACTIVITY_CLEAR_TOP,
    FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
    FLAG_ACTIVITY_FORWARD_RESULT,
    FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
    FLAG_ACTIVITY_MULTIPLE_TASK,
    FLAG_ACTIVITY_NEW_DOCUMENT,
    FLAG_ACTIVITY_NEW_TASK,
    FLAG_ACTIVITY_NO_ANIMATION,
    FLAG_ACTIVITY_NO_HISTORY,
    FLAG_ACTIVITY_NO_USER_ACTION,
    FLAG_ACTIVITY_PREVIOUS_IS_TOP,
    FLAG_ACTIVITY_REORDER_TO_FRONT,
    FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
    FLAG_ACTIVITY_RETAIN_IN_RECENTS,
    FLAG_ACTIVITY_TASK_ON_HOME,
}

/**
 * `launchApps` を書かなかったときの既定(近接センサーのアプリだけ)
 *
 * 他のアプリが前面に出て、カメラなどを占有することを避けるため、センサーだけを使うアプリにしている。 以前の `launch_proximity_checker`
 * と同じ挙動(起動用の画面を、`NEW_TASK` と `CLEAR_TOP` で起動する)。
 */
val DEFAULT_LAUNCH_APPS: List<LaunchApp> =
    listOf(
        LaunchApp(
            name = "proximity-checker",
            packageName = "ai.fd.thinklet.app.proximitychecker",
            description = "近接センサーの反応を確かめるアプリ",
            flags = setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK, LaunchFlag.FLAG_ACTIVITY_CLEAR_TOP),
        )
    )
