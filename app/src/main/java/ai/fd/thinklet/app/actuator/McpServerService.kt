package ai.fd.thinklet.app.actuator

import ai.fd.mimi.client.engine.MimiNetworkEngine
import ai.fd.mimi.client.engine.ktor.Ktor
import ai.fd.mimi.client.service.nict.tts.MimiNictTtsService
import ai.fd.mimi.client.service.token.MimiTokenScopes
import ai.fd.mimi.client.service.token.MimiTokenService
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO as ClientCIO
import ai.fd.thinklet.sdk.audio.VolumeControl
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import io.ktor.server.application.*
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import io.ktor.server.sse.*
import io.modelcontextprotocol.kotlin.sdk.server.*
import io.modelcontextprotocol.kotlin.sdk.types.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class McpServerService : LifecycleService() {
    private var serverEngine: EmbeddedServer<*, *>? = null
    private lateinit var volumeCtrl: VolumeControl
    private var ttsService: MimiNictTtsService? = null

    // 通知チャンネルID
    private val CHANNEL_ID = "McpServerServiceChannel"

    companion object {
        private const val TAG = "McpServerService"
        private const val ACTION_STOP = "ai.fd.thinklet.app.actuator.ACTION_STOP"
        private const val SERVER_PORT = 9000  // MCPサーバーのポート番号
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "McpServerService onCreate() called")
        createNotificationChannel()

        // VolumeControlを初期化
        Log.d(TAG, "Initializing VolumeControl")
        volumeCtrl = VolumeControl(this, lifecycle)
        volumeCtrl.enable()

        // TTSサービスを初期化
        initializeTtsService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        Log.i(TAG, "onStartCommand() called, action = ${intent?.action}")

        // 停止アクションの処理
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Stop action received, stopping service")
            stopSelf()
            return START_NOT_STICKY
        }

        // 停止ボタン用のPendingIntentを作成
        val stopIntent = Intent(this, McpServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 通知を作成
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MCP Server")
            .setContentText("サーバーがポート${SERVER_PORT}で実行中です。")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .addAction(R.drawable.ic_launcher_foreground, "停止", stopPendingIntent)
            .setOngoing(true)
            .build()

        // フォアグラウンドサービスを開始
        startForeground(1, notification)
        Log.i(TAG, "Foreground service started")

        // サーバーが既に起動していなければ起動
        if (serverEngine == null) {
            Log.i(TAG, "Starting MCP server...")
            startServer()
        } else {
            Log.d(TAG, "MCP server already running")
        }
        return START_STICKY
    }


    private fun startServer() {
        // Ktorサーバーを非同期で起動
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d(TAG, "Creating embedded server on 0.0.0.0:${SERVER_PORT}")
                serverEngine = embeddedServer(ServerCIO, port = SERVER_PORT, host = "0.0.0.0") {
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
                                        tools = ServerCapabilities.Tools(
                                            listChanged = true
                                        )
                                    )
                                )
                            ) {
                                Log.i(TAG, "MCP Server initialized (inside Server lambda)")

                                // volume_upツールを登録
                                Log.d(TAG, "Registering tool: volume_up")
                                addTool(
                                    name = "volume_up",
                                    description = "THINKLETの音量を1段階上げます",
                                ) { _ ->
                                    Log.i(TAG, "volume_up tool called")

                                    volumeCtrl.stepUp(enableLoop = false)
                                    Log.d(TAG, "volume_up: Volume increased")

                                    CallToolResult(
                                        content = listOf(TextContent("音量を1段階上げました"))
                                    )
                                }
                                Log.d(TAG, "Tool registered: volume_up")

                                // volume_downツールを登録
                                Log.d(TAG, "Registering tool: volume_down")
                                addTool(
                                    name = "volume_down",
                                    description = "THINKLETの音量を1段階下げます",
                                ) { _ ->
                                    Log.i(TAG, "volume_down tool called")

                                    volumeCtrl.stepDown(enableLoop = false)
                                    Log.d(TAG, "volume_down: Volume decreased")

                                    CallToolResult(
                                        content = listOf(TextContent("音量を1段階下げました"))
                                    )
                                }
                                Log.d(TAG, "Tool registered: volume_down")

                                // launch_proximity_checkerツールを登録
                                Log.d(TAG, "Registering tool: launch_proximity_checker")
                                addTool(
                                    name = "launch_proximity_checker",
                                    description = "近接センサーチェッカーアプリを起動します",
                                ) { _ ->
                                    Log.i(TAG, "launch_proximity_checker tool called")

                                    try {
                                        // パッケージマネージャーでアプリの起動Intentを取得
                                        val packageManager = applicationContext.packageManager
                                        val packageName = "ai.fd.thinklet.app.proximitychecker"

                                        // アプリのランチャーIntentを取得
                                        val intent =
                                            packageManager.getLaunchIntentForPackage(packageName)

                                        if (intent != null) {
                                            // Intentフラグを設定
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

                                            // アプリを起動
                                            applicationContext.startActivity(intent)
                                            Log.d(
                                                TAG,
                                                "launch_proximity_checker: App launched successfully"
                                            )

                                            CallToolResult(
                                                content = listOf(TextContent("近接センサーチェッカーアプリを起動しました"))
                                            )
                                        } else {
                                            Log.w(
                                                TAG,
                                                "launch_proximity_checker: App not found or not launchable"
                                            )
                                            CallToolResult(
                                                content = listOf(TextContent("エラー: アプリが見つからないか起動できません")),
                                                isError = true
                                            )
                                        }
                                    } catch (e: Exception) {
                                        Log.e(
                                            TAG,
                                            "launch_proximity_checker: Failed to launch app",
                                            e
                                        )
                                        CallToolResult(
                                            content = listOf(TextContent("エラー: アプリの起動に失敗しました - ${e.message}")),
                                            isError = true
                                        )
                                    }
                                }
                                Log.d(TAG, "Tool registered: launch_proximity_checker")

                                // speak_textツールを登録
                                Log.d(TAG, "Registering tool: speak_text")
                                addTool(
                                    name = "speak_text",
                                    description = "指定されたテキストを音声で読み上げます。パラメータ: text (string)",
                                    inputSchema = ToolSchema(
                                        properties = buildJsonObject {
                                            put(
                                                "text",
                                                buildJsonObject {
                                                    put("type", "string")
                                                    put("description", "読み上げるテキスト")
                                                }
                                            )
                                        },
                                        required = listOf("text")
                                    )
                                ) { request ->
                                    Log.i(TAG, "speak_text tool called")

                                    val text =
                                        request.arguments?.get("text")?.jsonPrimitive?.content

                                    if (text.isNullOrEmpty()) {
                                        Log.w(TAG, "speak_text: Text is null or empty")
                                        return@addTool CallToolResult(
                                            content = listOf(TextContent("エラー: テキストが指定されていません")),
                                            isError = true
                                        )
                                    }

                                    if (ttsService == null) {
                                        Log.w(TAG, "speak_text: TTS service not initialized")
                                        return@addTool CallToolResult(
                                            content = listOf(TextContent("エラー: TTSサービスが初期化されていません")),
                                            isError = true
                                        )
                                    }

                                    try {
                                        Log.d(TAG, "speak_text: Requesting TTS for text: $text")
                                        val result = ttsService!!.requestTts(text)
                                        val audioBinary = result.getOrNull()?.audioBinary

                                        if (audioBinary != null) {
                                            Log.d(
                                                TAG,
                                                "speak_text: TTS data received, playing audio"
                                            )
                                            playAudio(audioBinary)
                                            CallToolResult(
                                                content = listOf(TextContent("テキストを読み上げました: $text"))
                                            )
                                        } else {
                                            Log.e(
                                                TAG,
                                                "speak_text: Failed to get audio data: ${result.exceptionOrNull()}"
                                            )
                                            CallToolResult(
                                                content = listOf(
                                                    TextContent(
                                                        "エラー: 音声データの取得に失敗しました - ${
                                                            result.exceptionOrNull()?.message
                                                        }"
                                                    )
                                                ),
                                                isError = true
                                            )
                                        }
                                    } catch (e: Exception) {
                                        Log.e(TAG, "speak_text: Exception occurred", e)
                                        CallToolResult(
                                            content = listOf(TextContent("エラー: ${e.message}")),
                                            isError = true
                                        )
                                    }
                                }
                                Log.d(TAG, "Tool registered: speak_text")
                                Log.i(TAG, "All tools registered (4 tools)")
                            }
                        }
                    }
                    Log.i(TAG, "Starting Ktor server...")
                }.start(wait = true)
                Log.i(TAG, "MCP Server started successfully on port ${SERVER_PORT}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start MCP server", e)
            }
        }
    }

    // 通知チャンネルを作成するメソッド
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "MCP Server Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    // TTSサービスを初期化するメソッド
    private fun initializeTtsService() {
        lifecycleScope.launch {
            try {
                Log.d(TAG, "Initializing TTS service")

                // 1. HttpClientとKtorネットワークエンジンを作成
                val httpClient = HttpClient(ClientCIO) {}
                val engineFactory = MimiNetworkEngine.Ktor(httpClient)

                // 2. トークンサービスを作成してアクセストークンを取得
                val tokenService = MimiTokenService(engineFactory)
                val tokenResult = tokenService.issueClientAccessToken(
                    applicationId = BuildConfig.MIMI_APPLICATION_ID,
                    clientId = BuildConfig.MIMI_CLIENT_ID,
                    clientSecret = BuildConfig.MIMI_CLIENT_SECRET,
                    scopes = setOf(MimiTokenScopes.Tts)
                )

                val token = tokenResult.getOrNull()?.accessToken
                if (token != null) {
                    // 3. TTSサービスを初期化
                    ttsService = MimiNictTtsService(engineFactory, token)
                    Log.i(TAG, "TTS service initialized successfully")
                } else {
                    Log.e(TAG, "Failed to get access token: ${tokenResult.exceptionOrNull()}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize TTS service", e)
            }
        }
    }

    // 音声を再生するメソッド
    private suspend fun playAudio(data: ByteArray) {
        try {
            Log.d(TAG, "Playing audio data (${data.size} bytes)")

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(16000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(data.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            audioTrack.write(data, 0, data.size)
            audioTrack.play()
            Log.d(TAG, "Audio playback started")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play audio", e)
            throw e
        }
    }

    override fun onDestroy() {
        Log.i(TAG, "onDestroy() called, stopping MCP server")
        serverEngine?.stop(1000, 2000)
        Log.i(TAG, "MCP server stopped")
        super.onDestroy()
    }
}
