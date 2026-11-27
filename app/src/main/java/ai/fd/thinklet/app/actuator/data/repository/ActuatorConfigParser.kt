package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ActuatorConfig
import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.model.DEFAULT_LAUNCH_APPS
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object ActuatorConfigParser {
    /** トークンの最小の長さ。`openssl rand -hex 32` のような、推測されにくい値を想定する */
    const val MIN_TOKEN_LENGTH = 16

    private const val KEY_AUTH_TOKEN = "authToken"
    private const val KEY_ALLOWED_HOSTS = "allowedHosts"
    private val knownKeys = setOf(KEY_AUTH_TOKEN, KEY_ALLOWED_HOSTS, LaunchAppsParser.KEY)

    // UTF-8 の BOM(U+FEFF)。ソースに文字そのものを書くと lint に怒られるので、数値で指定する
    private val BYTE_ORDER_MARK = Char(0xFEFF)

    // ホスト名として使える文字(小文字の英数字、ハイフン、ドット)
    private val hostNameRegex = Regex("^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$")

    fun parse(text: String): ConfigLoadResult {
        // 手書きのファイルや一部のエディタが付ける BOM を取り除く
        val body = if (text.startsWith(BYTE_ORDER_MARK)) text.substring(1) else text
        if (body.isBlank()) {
            return ConfigLoadResult.Invalid("ファイルが空です")
        }

        val root =
            try {
                Json.parseToJsonElement(body)
            } catch (e: IllegalArgumentException) {
                // SerializationException も IllegalArgumentException の一種
                val detail = e.message?.lineSequence()?.firstOrNull().orEmpty()
                return ConfigLoadResult.Invalid("JSONとして読めません: $detail")
            }
        val obj =
            root as? JsonObject ?: return ConfigLoadResult.Invalid("JSONのオブジェクト({ ... })で書いてください")

        // キーの打ち間違い(authtoken、token など)を無視すると、認証を設定したつもりで、認証なしで起動してしまう。
        // そのため、未知のキーは受け付けない
        val unknownKeys = obj.keys - knownKeys
        if (unknownKeys.isNotEmpty()) {
            return ConfigLoadResult.Invalid(
                "未知のキーがあります: ${unknownKeys.joinToString()}。" +
                    "使えるキーは ${knownKeys.joinToString()} です(大文字小文字も区別します)"
            )
        }

        val token =
            when (val element = obj[KEY_AUTH_TOKEN]) {
                null -> null
                is JsonPrimitive ->
                    if (element.isString) {
                        element.content
                    } else {
                        return ConfigLoadResult.Invalid(tokenTypeMessage())
                    }
                else -> return ConfigLoadResult.Invalid(tokenTypeMessage())
            }
        if (token != null) {
            validateToken(token)?.let {
                return ConfigLoadResult.Invalid(it)
            }
        }

        val hosts =
            when (val element = obj[KEY_ALLOWED_HOSTS]) {
                null -> emptyList()
                is JsonArray ->
                    element.map { item ->
                        val primitive = item as? JsonPrimitive
                        if (primitive == null || !primitive.isString) {
                            return ConfigLoadResult.Invalid("$KEY_ALLOWED_HOSTS は、文字列の配列で書いてください")
                        }
                        primitive.content.lowercase()
                    }
                else -> return ConfigLoadResult.Invalid("$KEY_ALLOWED_HOSTS は、文字列の配列で書いてください")
            }
        hosts
            .firstOrNull { !hostNameRegex.matches(it) }
            ?.let {
                return ConfigLoadResult.Invalid("allowedHosts に使えない値があります: \"$it\"(ホスト名だけを書いてください)")
            }

        val launchApps =
            when (val element = obj[LaunchAppsParser.KEY]) {
                null -> DEFAULT_LAUNCH_APPS
                else ->
                    when (val result = LaunchAppsParser.parse(element)) {
                        is LaunchAppsResult.Parsed -> result.apps
                        is LaunchAppsResult.Invalid ->
                            return ConfigLoadResult.Invalid(result.reason)
                    }
            }

        return ConfigLoadResult.Loaded(
            ActuatorConfig(authToken = token, allowedHosts = hosts, launchApps = launchApps)
        )
    }

    private fun tokenTypeMessage() = "authToken は文字列で書いてください(null や数値は不可。認証を使わないなら、キーごと削除してください)"

    /** 問題があれば、その理由を返す */
    private fun validateToken(token: String): String? =
        when {
            token.isBlank() -> "authToken が空です(認証を使わないなら、authToken のキーごと削除してください)"
            token.length < MIN_TOKEN_LENGTH ->
                "authToken が短すぎます(${token.length}文字)。${MIN_TOKEN_LENGTH}文字以上にしてください"
            // HTTPヘッダーに載せるので、空白、制御文字、ASCII以外は使えない
            token.any { it !in '!'..'~' } -> "authToken に使えない文字があります(空白、制御文字、ASCII以外は使えません)"
            else -> null
        }
}
