package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * MCPサーバーのログ出力先
 *
 * Android の Log に直接依存しないようにして、JVM の単体テストができるようにする。
 */
internal interface McpLogger {
    fun d(message: String)

    fun i(message: String)

    fun w(message: String)

    fun e(message: String, throwable: Throwable? = null)
}

/** 何も出力しないログ(テスト用) */
internal object NoopMcpLogger : McpLogger {
    override fun d(message: String) = Unit

    override fun i(message: String) = Unit

    override fun w(message: String) = Unit

    override fun e(message: String, throwable: Throwable?) = Unit
}

/** 近接センサーチェッカーアプリのパッケージ名 */
internal const val PROXIMITY_CHECKER_PACKAGE = "ai.fd.thinklet.app.proximitychecker"

/**
 * Actuator のツールを登録した MCP サーバーを作る
 *
 * 各ツールは UseCase を呼び出すだけで、ビジネスロジックは持たない。ステートレスな通信なので、サーバーからの通知は使わない(listChanged = false)。
 */
internal fun createActuatorMcpServer(
    volumeUp: VolumeUpUseCase,
    volumeDown: VolumeDownUseCase,
    speakText: SpeakTextUseCase,
    launchApp: LaunchAppUseCase,
    serverVersion: String,
    logger: McpLogger,
): Server {
    val server =
        Server(
            serverInfo = Implementation("THINKLET Actuator", serverVersion),
            options =
                ServerOptions(
                    capabilities =
                        ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))
                ),
        )

    server.addTool(name = "volume_up", description = "THINKLETの音量を1段階上げます") { _ ->
        logger.i("volume_up tool called")
        volumeUp()
            .fold(
                onSuccess = {
                    // THINKLET SDK は、音量を変えられない状態でも例外を出さないため、成功を断定しない
                    textResult("音量を上げる操作を送信しました")
                },
                onFailure = { e ->
                    logger.e("volume_up: Failed", e)
                    errorResult(e)
                },
            )
    }

    server.addTool(name = "volume_down", description = "THINKLETの音量を1段階下げます") { _ ->
        logger.i("volume_down tool called")
        volumeDown()
            .fold(
                onSuccess = { textResult("音量を下げる操作を送信しました") },
                onFailure = { e ->
                    logger.e("volume_down: Failed", e)
                    errorResult(e)
                },
            )
    }

    server.addTool(
        name = "speak_text",
        description =
            "指定されたテキストを音声で読み上げます(読み上げが終わるまで応答しません。" +
                "${SpeakTextUseCase.MAX_TEXT_LENGTH}文字まで)。パラメータ: text (string)",
        inputSchema =
            ToolSchema(
                properties =
                    buildJsonObject {
                        put(
                            "text",
                            buildJsonObject {
                                put("type", "string")
                                put("description", "読み上げるテキスト")
                            },
                        )
                    },
                required = listOf("text"),
            ),
    ) { request ->
        logger.i("speak_text tool called")
        // 文字列以外(null や数値)は、テキストが指定されていないものとして扱う
        val text =
            (request.arguments?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content

        if (text.isNullOrEmpty()) {
            logger.w("speak_text: Text is null or empty")
            return@addTool errorResult("テキストが指定されていません")
        }

        speakText(text)
            .fold(
                onSuccess = { textResult("テキストを読み上げました: $text") },
                onFailure = { e ->
                    // 入力の検証エラー(長すぎるなど)は、利用者の入力が悪いだけ。
                    // 障害ではないので、警告の 1 行にして、スタックトレースは出さない
                    if (e is IllegalArgumentException) {
                        logger.w("speak_text: invalid input: ${e.message}")
                    } else {
                        logger.e("speak_text: Failed", e)
                    }
                    errorResult(e)
                },
            )
    }

    server.addTool(name = "launch_proximity_checker", description = "近接センサーチェッカーアプリを起動します") { _ ->
        logger.i("launch_proximity_checker tool called")
        launchApp(PROXIMITY_CHECKER_PACKAGE)
            .fold(
                onSuccess = { textResult("近接センサーチェッカーアプリを起動しました") },
                onFailure = { e ->
                    logger.e("launch_proximity_checker: Failed", e)
                    errorResult(e)
                },
            )
    }

    logger.i("All tools registered (4 tools)")
    return server
}

private fun textResult(message: String) = CallToolResult(content = listOf(TextContent(message)))

private fun errorResult(message: String) =
    CallToolResult(content = listOf(TextContent("エラー: $message")), isError = true)

private fun errorResult(e: Throwable) = errorResult(e.message ?: e.javaClass.simpleName)
