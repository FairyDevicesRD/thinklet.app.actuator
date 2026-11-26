package ai.fd.thinklet.app.actuator.data.service

import ai.fd.thinklet.app.actuator.R
import ai.fd.thinklet.app.actuator.data.mcp.McpServerManager
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * MCPサーバーをフォアグラウンドサービスとして実行するサービス
 *
 * 実装の詳細はMcpServerManagerとRepositoryに委譲
 */
@AndroidEntryPoint
class McpServerService : LifecycleService() {

    @Inject lateinit var mcpServerManager: McpServerManager

    @Inject lateinit var ttsRepository: TtsRepository

    private val CHANNEL_ID = "McpServerServiceChannel"

    companion object {
        private const val TAG = "McpServerService"
        private const val ACTION_STOP = "ai.fd.thinklet.app.actuator.ACTION_STOP"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "McpServerService onCreate() called")
        createNotificationChannel()

        // TTSサービスを初期化
        initializeTtsService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        Log.i(TAG, "onStartCommand() called, action = ${intent?.action}")

        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Stop action received, stopping service")
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(1, createNotification())
        Log.i(TAG, "Foreground service started")

        // MCPサーバー起動
        mcpServerManager.startServer()

        return START_STICKY
    }

    private fun createNotification(): Notification {
        val stopIntent = Intent(this, McpServerService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent =
            PendingIntent.getService(
                this,
                0,
                stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MCP Server")
            .setContentText("サーバーがポート${McpServerManager.SERVER_PORT}で実行中です。")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .addAction(R.drawable.ic_launcher_foreground, "停止", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val serviceChannel =
            NotificationChannel(
                CHANNEL_ID,
                "MCP Server Channel",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(serviceChannel)
    }

    private fun initializeTtsService() {
        lifecycleScope.launch {
            ttsRepository
                .initialize()
                .onSuccess { Log.i(TAG, "TTS service initialized successfully") }
                .onFailure { e -> Log.e(TAG, "Failed to initialize TTS service", e) }
        }
    }

    override fun onDestroy() {
        Log.i(TAG, "onDestroy() called, stopping MCP server")
        // 停止は非同期。完了は McpServerManager がログに出す
        mcpServerManager.stopServer()
        // Repository はサービスより長く生きるので、TTSエンジンはここで解放する(次の起動で再び初期化される)
        ttsRepository.release()
        super.onDestroy()
    }
}
