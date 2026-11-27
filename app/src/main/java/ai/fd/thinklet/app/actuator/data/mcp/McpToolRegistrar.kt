package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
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
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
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

/**
 * Actuator のツールを登録した MCP サーバーを作る
 *
 * 各ツールは UseCase を呼び出すだけで、ビジネスロジックは持たない。ステートレスな通信なので、サーバーからの通知は使わない(listChanged = false)。
 *
 * `launch_app` は、[launchApps] に書かれたアプリだけを起動する。空なら、ツールを登録しない。
 */
internal fun createActuatorMcpServer(
    volumeUp: VolumeUpUseCase,
    volumeDown: VolumeDownUseCase,
    speakText: SpeakTextUseCase,
    launchApp: LaunchAppUseCase,
    launchApps: List<LaunchApp>,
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

    if (launchApps.isNotEmpty()) {
        registerLaunchApp(server, launchApp, launchApps, logger)
    }

    logger.i("All tools registered (${server.tools.size} tools)")
    return server
}

/**
 * `launch_app` を登録する
 *
 * サーバーは入力スキーマを検証しないので、許可リストの強制は、ここで行う(`enum` は、クライアントへの案内)。
 */
private fun registerLaunchApp(
    server: Server,
    launchApp: LaunchAppUseCase,
    launchApps: List<LaunchApp>,
    logger: McpLogger,
) {
    val byName = launchApps.associateBy { it.name }
    val listing =
        launchApps.joinToString("、") { app ->
            if (app.description != null) "${app.name}(${app.description})" else app.name
        }
    server.addTool(
        name = "launch_app",
        description = "許可されたアプリを起動します。パラメータ: app (string)。起動できるアプリ: $listing",
        inputSchema =
            ToolSchema(
                properties =
                    buildJsonObject {
                        put(
                            "app",
                            buildJsonObject {
                                put("type", "string")
                                put("description", "起動するアプリの名前")
                                put("enum", buildJsonArray { launchApps.forEach { add(it.name) } })
                            },
                        )
                    },
                required = listOf("app"),
            ),
    ) { request ->
        // 文字列以外(null や数値)は、指定されていないものとして扱う
        val name =
            (request.arguments?.get("app") as? JsonPrimitive)?.takeIf { it.isString }?.content
        val app = name?.let { byName[it] }
        if (app == null) {
            // 利用者の入力が悪いだけなので、警告の 1 行にする。入力の値は、ログに出さない
            logger.w("launch_app: unknown or missing app")
            return@addTool errorResult("起動できるアプリを指定してください: ${byName.keys.joinToString()}")
        }

        logger.i("launch_app tool called: ${app.name}")
        launchApp(app)
            .fold(
                onSuccess = { textResult("起動を要求しました: ${app.name}") },
                onFailure = { e ->
                    logger.e("launch_app: Failed (${app.name})", e)
                    errorResult(e)
                },
            )
    }
}

private fun textResult(message: String) = CallToolResult(content = listOf(TextContent(message)))

private fun errorResult(message: String) =
    CallToolResult(content = listOf(TextContent("エラー: $message")), isError = true)

private fun errorResult(e: Throwable) = errorResult(e.message ?: e.javaClass.simpleName)
