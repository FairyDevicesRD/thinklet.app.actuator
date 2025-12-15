package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import android.util.Log
import io.ktor.server.application.*
import io.ktor.server.cio.CIO
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import io.ktor.server.sse.*
import io.modelcontextprotocol.kotlin.sdk.server.*
import io.modelcontextprotocol.kotlin.sdk.types.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject

/**
 * MCPサーバーを管理するクラス
 * UseCaseを使用してMCPツールを実装
 */
class McpServerManager @Inject constructor(
    private val volumeUpUseCase: VolumeUpUseCase,
    private val volumeDownUseCase: VolumeDownUseCase,
    private val speakTextUseCase: SpeakTextUseCase,
    private val launchAppUseCase: LaunchAppUseCase
) {
    private var serverEngine: EmbeddedServer<*, *>? = null

    companion object {
        private const val TAG = "McpServerManager"
        const val SERVER_PORT = 9000
    }

    /**
     * MCPサーバーを起動する
     */
    fun startServer() {
        if (serverEngine != null) {
            Log.w(TAG, "Server already running")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Creating embedded server on 0.0.0.0:$SERVER_PORT")
                serverEngine = embeddedServer(CIO, port = SERVER_PORT, host = "0.0.0.0") {
                    install(SSE)
                    Log.d(TAG, "SSE plugin installed")

                    routing {
                        Log.d(TAG, "Routing block entered")
                        mcp {
                            Log.d(TAG, "mcp block entered")
                            Server(
                                serverInfo = Implementation("THINKLET Actuator", "1.0.0"),
                                options = ServerOptions(
                                    capabilities = ServerCapabilities(
                                        tools = ServerCapabilities.Tools(listChanged = true)
                                    )
                                )
                            ) {
                                Log.i(TAG, "MCP Server initialized (inside Server lambda)")

                                // volume_upツールを登録
                                Log.d(TAG, "Registering tool: volume_up")
                                addTool(
                                    name = "volume_up",
                                    description = "THINKLETの音量を1段階上げます"
                                ) { _ ->
                                    Log.i(TAG, "volume_up tool called")
                                    runBlocking {
                                        volumeUpUseCase()
                                            .onSuccess { Log.d(TAG, "volume_up: Volume increased") }
                                            .onFailure { e -> Log.e(TAG, "volume_up: Failed", e) }
                                    }
                                    CallToolResult(content = listOf(TextContent("音量を1段階上げました")))
                                }
                                Log.d(TAG, "Tool registered: volume_up")

                                // volume_downツールを登録
                                Log.d(TAG, "Registering tool: volume_down")
                                addTool(
                                    name = "volume_down",
                                    description = "THINKLETの音量を1段階下げます"
                                ) { _ ->
                                    Log.i(TAG, "volume_down tool called")
                                    runBlocking {
                                        volumeDownUseCase()
                                            .onSuccess { Log.d(TAG, "volume_down: Volume decreased") }
                                            .onFailure { e -> Log.e(TAG, "volume_down: Failed", e) }
                                    }
                                    CallToolResult(content = listOf(TextContent("音量を1段階下げました")))
                                }
                                Log.d(TAG, "Tool registered: volume_down")

                                // speak_textツールを登録
                                Log.d(TAG, "Registering tool: speak_text")
                                addTool(
                                    name = "speak_text",
                                    description = "指定されたテキストを音声で読み上げます。パラメータ: text (string)",
                                    inputSchema = ToolSchema(
                                        properties = buildJsonObject {
                                            put("text", buildJsonObject {
                                                put("type", "string")
                                                put("description", "読み上げるテキスト")
                                            })
                                        },
                                        required = listOf("text")
                                    )
                                ) { request ->
                                    Log.i(TAG, "speak_text tool called")
                                    val text = request.arguments?.get("text")?.jsonPrimitive?.content

                                    if (text.isNullOrEmpty()) {
                                        Log.w(TAG, "speak_text: Text is null or empty")
                                        return@addTool CallToolResult(
                                            content = listOf(TextContent("エラー: テキストが指定されていません")),
                                            isError = true
                                        )
                                    }

                                    val result = runBlocking { speakTextUseCase(text) }
                                    result
                                        .onSuccess { Log.d(TAG, "speak_text: Success") }
                                        .onFailure { e ->
                                            Log.e(TAG, "speak_text: Failed", e)
                                            return@addTool CallToolResult(
                                                content = listOf(TextContent("エラー: ${e.message}")),
                                                isError = true
                                            )
                                        }

                                    CallToolResult(content = listOf(TextContent("テキストを読み上げました: $text")))
                                }
                                Log.d(TAG, "Tool registered: speak_text")

                                // launch_proximity_checkerツールを登録
                                Log.d(TAG, "Registering tool: launch_proximity_checker")
                                addTool(
                                    name = "launch_proximity_checker",
                                    description = "近接センサーチェッカーアプリを起動します"
                                ) { _ ->
                                    Log.i(TAG, "launch_proximity_checker tool called")
                                    val result = runBlocking {
                                        launchAppUseCase("ai.fd.thinklet.app.proximitychecker")
                                    }
                                    result
                                        .onSuccess { Log.d(TAG, "launch_proximity_checker: Success") }
                                        .onFailure { e ->
                                            Log.e(TAG, "launch_proximity_checker: Failed", e)
                                            return@addTool CallToolResult(
                                                content = listOf(TextContent("エラー: ${e.message}")),
                                                isError = true
                                            )
                                        }

                                    CallToolResult(content = listOf(TextContent("近接センサーチェッカーアプリを起動しました")))
                                }
                                Log.d(TAG, "Tool registered: launch_proximity_checker")

                                Log.i(TAG, "All tools registered (4 tools)")
                            }
                        }
                    }
                    Log.i(TAG, "Starting Ktor server...")
                }.start(wait = true)
                Log.i(TAG, "MCP Server started successfully on port $SERVER_PORT")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start MCP server", e)
            }
        }
    }

    /**
     * MCPサーバーを停止する
     */
    fun stopServer() {
        serverEngine?.stop(1000, 2000)
        serverEngine = null
        Log.i(TAG, "MCP server stopped")
    }

}
