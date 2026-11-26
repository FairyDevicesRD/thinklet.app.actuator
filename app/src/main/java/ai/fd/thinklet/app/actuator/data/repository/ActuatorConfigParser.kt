package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ActuatorConfig
import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 設定ファイル(actuator_config.json)の内容を解析する
 *
 * 認証を意図した設定が壊れているときに、気づかず認証なしで起動しないよう、
 * 少しでも不正なら [ConfigLoadResult.Invalid] を返す(呼び出し側は、サーバーを起動しない)。
 * Android に依存しないので、JVM の単体テストができる。
 */
internal object ActuatorConfigParser {
    /** トークンの最小の長さ。`openssl rand -hex 32` のような、推測されにくい値を想定する */
    const val MIN_TOKEN_LENGTH = 16

    // UTF-8 の BOM(U+FEFF)。ソースに文字そのものを書くと lint に怒られるので、数値で指定する
    private val BYTE_ORDER_MARK = Char(0xFEFF)

    // 将来のキーの追加に備えて、未知のキーは無視する
    private val json = Json { ignoreUnknownKeys = true }

    // ホスト名として使える文字(小文字の英数字、ハイフン、ドット)
    private val hostNameRegex = Regex("^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$")

    @Serializable
    private data class ConfigFile(
        val authToken: String? = null,
        val allowedHosts: List<String> = emptyList()
    )

    fun parse(text: String): ConfigLoadResult {
        // 手書きのファイルや一部のエディタが付ける BOM を取り除く
        val body = if (text.startsWith(BYTE_ORDER_MARK)) text.substring(1) else text
        if (body.isBlank()) {
            return ConfigLoadResult.Invalid("ファイルが空です")
        }

        val file = try {
            json.decodeFromString<ConfigFile>(body)
        } catch (e: IllegalArgumentException) {
            // SerializationException も IllegalArgumentException の一種
            val detail = e.message?.lineSequence()?.firstOrNull().orEmpty()
            return ConfigLoadResult.Invalid("JSONとして読めません: $detail")
        }

        val token = file.authToken
        if (token != null) {
            validateToken(token)?.let { return ConfigLoadResult.Invalid(it) }
        }

        val hosts = file.allowedHosts.map { it.lowercase() }
        hosts.firstOrNull { !hostNameRegex.matches(it) }?.let {
            return ConfigLoadResult.Invalid("allowedHosts に使えない値があります: \"$it\"(ホスト名だけを書いてください)")
        }

        return ConfigLoadResult.Loaded(ActuatorConfig(authToken = token, allowedHosts = hosts))
    }

    /** 問題があれば、その理由を返す */
    private fun validateToken(token: String): String? = when {
        token.isBlank() ->
            "authToken が空です(認証を使わないなら、authToken のキーごと削除してください)"
        token.length < MIN_TOKEN_LENGTH ->
            "authToken が短すぎます(${token.length}文字)。${MIN_TOKEN_LENGTH}文字以上にしてください"
        // HTTPヘッダーに載せるので、空白、制御文字、ASCII以外は使えない
        token.any { it !in '!'..'~' } ->
            "authToken に使えない文字があります(空白、制御文字、ASCII以外は使えません)"
        else -> null
    }
}
