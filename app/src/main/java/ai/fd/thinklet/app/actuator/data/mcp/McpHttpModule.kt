package ai.fd.thinklet.app.actuator.data.mcp

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.ApplicationRequest
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import java.security.MessageDigest

/** MCPのエンドポイントのパス */
internal const val MCP_PATH = "/mcp"

/**
 * MCPサーバーへのアクセス条件
 *
 * @property authToken 求めるトークン(Bearer)。null なら認証なし
 * @property allowedHosts Host ヘッダーで追加で許可するホスト名
 */
internal data class McpAccessConfig(
    val authToken: String? = null,
    val allowedHosts: Set<String> = emptySet(),
)

/**
 * Actuator の MCP サーバーを、Ktor のアプリケーションに組み込む
 *
 * 通信は Streamable HTTP のステートレス版(POST のみ、応答は JSON)。 ツールは状態を持たないので、セッションの期限切れや上限を気にしなくてよい。 アクセス条件(Host
 * / Origin / トークン)は、ツールを実行する前に検査する。
 */
internal fun Application.actuatorMcpModule(access: McpAccessConfig, serverFactory: () -> Server) {
    installMcpAccessGuard(access)

    // ツールは状態を持たないので、1つの Server を全ての要求で共有する
    val server = serverFactory()
    mcpStatelessStreamableHttp(
        path = MCP_PATH,
        // SDK の保護は localhost しか許可しないので、自前の検査(HostPolicy)に置き換える
        enableDnsRebindingProtection = false,
    ) {
        server
    }
}

/** 要求を拒否する理由 */
private class Denial(
    val status: HttpStatusCode,
    val message: String,
    val challenge: Boolean = false,
)

/**
 * アクセス条件を検査して、満たさない要求を、ルーティングの前に拒否する
 *
 * 検査の順序は、Host → Origin → トークン。拒否したらそこで処理を終える(ツールは実行されない)。
 */
internal fun Application.installMcpAccessGuard(access: McpAccessConfig) {
    val expectedDigest = access.authToken?.let { sha256(it) }
    // 要求ごとに作り直さないよう、許可ホストは、起動時に一度だけ、小文字の集合にする
    val allowedHosts = access.allowedHosts.mapTo(HashSet()) { it.lowercase() }

    intercept(ApplicationCallPipeline.Plugins) {
        val denial = inspect(call.request, allowedHosts, expectedDigest)
        if (denial != null) {
            if (denial.challenge) {
                call.response.header(HttpHeaders.WWWAuthenticate, "Bearer")
            }
            call.respondText(denial.message, status = denial.status)
            // 後続の処理(ルーティング)に進まない
            finish()
        }
    }
}

private fun inspect(
    request: ApplicationRequest,
    allowedHosts: Set<String>,
    expectedDigest: ByteArray?,
): Denial? {
    val headers = request.headers

    if (!HostPolicy.isAllowedHost(headers.getAll(HttpHeaders.Host).orEmpty(), allowedHosts)) {
        return Denial(HttpStatusCode.Forbidden, "Forbidden: host not allowed")
    }

    if (!HostPolicy.isAllowedOrigin(headers.getAll(HttpHeaders.Origin).orEmpty())) {
        return Denial(HttpStatusCode.Forbidden, "Forbidden: origin not allowed")
    }

    if (expectedDigest != null) {
        val presented = bearerToken(headers.getAll(HttpHeaders.Authorization).orEmpty())
        // 長さの違いも漏らさないよう、ハッシュにしてから、時間が一定の比較をする
        if (presented == null || !MessageDigest.isEqual(sha256(presented), expectedDigest)) {
            return Denial(HttpStatusCode.Unauthorized, "Unauthorized", challenge = true)
        }
    }

    return null
}

/** `Authorization: Bearer <token>` からトークンを取り出す(スキーム名は大文字小文字を区別しない) */
private fun bearerToken(authorizationHeaders: List<String>): String? {
    val header = authorizationHeaders.singleOrNull() ?: return null
    val separator = header.indexOf(' ')
    if (separator <= 0) return null
    if (!header.substring(0, separator).equals("Bearer", ignoreCase = true)) return null
    return header.substring(separator + 1).trim().ifEmpty { null }
}

private fun sha256(value: String): ByteArray =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
