package ai.fd.thinklet.app.actuator.data.mcp

import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * MCPサーバーのエンジン(Ktor CIO)を起動する
 *
 * 待ち受けの開始に失敗(ポートが使用中など)すると、Ktor の CIO
 * エンジンは、呼び出し元への例外とは別に、ルートのコルーチンでも例外を投げる。ハンドラーを渡さないと、これが未捕捉の例外になり、Android
 * ではアプリが終了する。そのため、[onBackgroundError] で受け取り、アプリを落とさずに、失敗として扱えるようにする。
 *
 * @param scope サーバーの寿命を持つスコープ(SupervisorJob を持つこと。サーバーの失敗で、スコープごと止まらないように)
 * @param port 待ち受けるポート
 * @param host 待ち受けるアドレス
 * @param onBackgroundError エンジンのバックグラウンドで起きた例外の通知先
 * @throws Throwable 待ち受けを開始できなかったとき(起動途中のエンジンは止めてから、投げる)
 */
internal suspend fun launchMcpEngine(
    scope: CoroutineScope,
    port: Int,
    host: String,
    access: McpAccessConfig,
    serverFactory: () -> Server,
    onBackgroundError: (Throwable) -> Unit,
    logger: McpLogger = NoopMcpLogger,
): EmbeddedServer<*, *> {
    val handler = CoroutineExceptionHandler { _, throwable -> onBackgroundError(throwable) }
    // scope の拡張関数。サーバーの親のコルーチンのコンテキストに、ハンドラーを渡す
    val engine =
        scope.embeddedServer(
            factory = CIO,
            port = port,
            host = host,
            watchPaths = emptyList(),
            parentCoroutineContext = handler,
        ) {
            actuatorMcpModule(access, serverFactory)
        }

    try {
        logger.d("launchMcpEngine: starting on $host:$port")
        // 待ち受けの開始に失敗すると、ここで例外になる
        engine.startSuspend(wait = false)
        logger.d("launchMcpEngine: started")
    } catch (t: Throwable) {
        logger.d(
            "launchMcpEngine: start failed (${t.javaClass.simpleName}); stopping the half-started engine"
        )
        // 起動の途中のセレクターやスレッドを残さない
        runCatching { engine.stop(0, 0) }
        logger.d("launchMcpEngine: half-started engine stopped")

        // Ktor は、待ち受けの失敗(ポートが使用中など)を JobCancellationException で包んで投げる。
        // 呼び出し側のコルーチンがキャンセルされていないのに、そのまま投げると、呼び出し側は
        // 「キャンセルされた」と取り違えて握りつぶし、失敗を状態に反映できない。
        // 呼び出し側が生きているなら、キャンセルではなく、起動の失敗として投げ直す。
        if (t is CancellationException && currentCoroutineContext().isActive) {
            throw IllegalStateException("待ち受けを開始できませんでした: ${t.rootCauseMessage()}", t)
        }
        throw t
    }
    return engine
}

/**
 * 例外の、一番の原因のメッセージを返す
 *
 * Ktor は、待ち受けの失敗を `JobCancellationException: ... is cancelling`
 * で包むので、そのままでは、利用者に原因(ポートが使用中など)が伝わらない。
 */
internal fun Throwable.rootCauseMessage(): String {
    val root = generateSequence(this) { it.cause }.last()
    return root.message ?: root.javaClass.simpleName
}
