package ai.fd.thinklet.app.actuator

import ai.fd.thinklet.sdk.audio.VolumeControl
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import io.ktor.server.sse.*
import io.modelcontextprotocol.kotlin.sdk.server.*
import io.modelcontextprotocol.kotlin.sdk.types.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class McpServerService : LifecycleService() {
    private var serverEngine: EmbeddedServer<*, *>? = null
    private lateinit var volumeCtrl: VolumeControl

    // 通知チャンネルID
    private val CHANNEL_ID = "McpServerServiceChannel"

    companion object {
        private const val TAG = "McpServerService"
        private const val ACTION_STOP = "ai.fd.thinklet.app.actuator.ACTION_STOP"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "McpServerService onCreate() called")
        createNotificationChannel()

        // VolumeControlを初期化
        Log.d(TAG, "Initializing VolumeControl")
        volumeCtrl = VolumeControl(this, lifecycle)
        volumeCtrl.enable()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
            .setContentText("サーバーがポート8080で実行中です。")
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
                Log.d(TAG, "Creating embedded server on 0.0.0.0:8080")
                serverEngine = embeddedServer(CIO, port = 8080, host = "0.0.0.0") {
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
                                        val intent = packageManager.getLaunchIntentForPackage(packageName)

                                        if (intent != null) {
                                            // Intentフラグを設定
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

                                            // アプリを起動
                                            applicationContext.startActivity(intent)
                                            Log.d(TAG, "launch_proximity_checker: App launched successfully")

                                            CallToolResult(
                                                content = listOf(TextContent("近接センサーチェッカーアプリを起動しました"))
                                            )
                                        } else {
                                            Log.w(TAG, "launch_proximity_checker: App not found or not launchable")
                                            CallToolResult(
                                                content = listOf(TextContent("エラー: アプリが見つからないか起動できません")),
                                                isError = true
                                            )
                                        }
                                    } catch (e: Exception) {
                                        Log.e(TAG, "launch_proximity_checker: Failed to launch app", e)
                                        CallToolResult(
                                            content = listOf(TextContent("エラー: アプリの起動に失敗しました - ${e.message}")),
                                            isError = true
                                        )
                                    }
                                }
                                Log.d(TAG, "Tool registered: launch_proximity_checker")
                                Log.i(TAG, "All tools registered (3 tools)")
                            }
                        }
                    }
                    Log.i(TAG, "Starting Ktor server...")
                }.start(wait = true)
                Log.i(TAG, "MCP Server started successfully on port 8080")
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


    override fun onDestroy() {
        Log.i(TAG, "onDestroy() called, stopping MCP server")
        serverEngine?.stop(1000, 2000)
        Log.i(TAG, "MCP server stopped")
        super.onDestroy()
    }
}
