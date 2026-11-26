package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.BuildConfig
import ai.fd.thinklet.app.actuator.domain.model.ActuatorConfig
import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository
import ai.fd.thinklet.app.actuator.domain.repository.ServerStatusRepository
import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import android.util.Log
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MCPサーバーを管理するクラス
 *
 * 通信は Streamable HTTP(ステートレス)。ツールの登録は [createActuatorMcpServer]、
 * アクセス条件の検査は [actuatorMcpModule] に任せ、ここでは起動・停止と状態の公開だけを行う。
 */
@Singleton
class McpServerManager @Inject constructor(
    private val volumeUpUseCase: VolumeUpUseCase,
    private val volumeDownUseCase: VolumeDownUseCase,
    private val speakTextUseCase: SpeakTextUseCase,
    private val launchAppUseCase: LaunchAppUseCase,
    private val configRepository: ConfigRepository
) : ServerStatusRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val logger = AndroidMcpLogger()

    private val _status = MutableStateFlow<ServerStatus>(ServerStatus.Stopped)
    override val status: StateFlow<ServerStatus> = _status.asStateFlow()

    // lock で保護する
    private var serverEngine: EmbeddedServer<*, *>? = null

    companion object {
        private const val TAG = "McpServerManager"
        const val SERVER_PORT = 9000
    }

    /**
     * MCPサーバーを起動する
     * すでに起動中、または稼働中なら何もしない。結果は [status] で通知する。
     */
    fun startServer() {
        synchronized(lock) {
            if (_status.value is ServerStatus.Starting || _status.value is ServerStatus.Running) {
                Log.w(TAG, "Server already running")
                return
            }
            _status.value = ServerStatus.Starting
        }

        scope.launch {
            val config = when (val loaded = configRepository.load()) {
                is ConfigLoadResult.Loaded -> loaded.config
                ConfigLoadResult.NotFound -> ActuatorConfig()
                is ConfigLoadResult.Invalid -> {
                    // 認証を意図した設定が壊れているとき、気づかず認証なしで公開しないよう、起動しない
                    fail("設定ファイル(actuator_config.json)が不正です: ${loaded.reason}")
                    return@launch
                }
            }
            val access = McpAccessConfig(
                authToken = config.authToken,
                allowedHosts = config.allowedHosts.toSet()
            )
            if (access.authToken == null) {
                Log.w(TAG, "認証なしで起動します。同じネットワークの誰でも、この端末を操作できます。" +
                    "actuator_config.json に authToken を設定してください")
            }

            try {
                val engine = embeddedServer(CIO, host = "0.0.0.0", port = SERVER_PORT) {
                    actuatorMcpModule(access) {
                        createActuatorMcpServer(
                            volumeUp = volumeUpUseCase,
                            volumeDown = volumeDownUseCase,
                            speakText = speakTextUseCase,
                            launchApp = launchAppUseCase,
                            serverVersion = BuildConfig.VERSION_NAME,
                            logger = logger
                        )
                    }
                }
                // 待ち受けの開始に失敗(ポートが使用中など)すると、ここで例外になる
                engine.start(wait = false)

                val keep = synchronized(lock) {
                    // 起動中に stopServer() が呼ばれていたら、起動したサーバーは捨てる
                    if (_status.value is ServerStatus.Starting) {
                        serverEngine = engine
                        _status.value = ServerStatus.Running(authEnabled = access.authToken != null)
                        true
                    } else {
                        false
                    }
                }
                if (keep) {
                    Log.i(TAG, "listening on port $SERVER_PORT, path $MCP_PATH, auth=${if (access.authToken != null) "on" else "off"}")
                } else {
                    engine.stop(1000, 2000)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start MCP server", e)
                fail("ポート${SERVER_PORT}で待ち受けを開始できませんでした: ${e.message}")
            }
        }
    }

    /**
     * MCPサーバーを停止する
     * 停止の完了を待たない(メインスレッドを止めないため)。
     */
    fun stopServer() {
        val engine = synchronized(lock) {
            val current = serverEngine
            serverEngine = null
            _status.value = ServerStatus.Stopped
            current
        }
        if (engine != null) {
            scope.launch {
                try {
                    engine.stop(1000, 2000)
                    Log.i(TAG, "MCP server stopped")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to stop MCP server", e)
                }
            }
        }
    }

    private fun fail(reason: String) {
        Log.e(TAG, reason)
        synchronized(lock) {
            serverEngine = null
            _status.value = ServerStatus.Failed(reason)
        }
    }

    /** Android の Log に出力する [McpLogger] */
    private class AndroidMcpLogger : McpLogger {
        override fun d(message: String) {
            Log.d(TAG, message)
        }

        override fun i(message: String) {
            Log.i(TAG, message)
        }

        override fun w(message: String) {
            Log.w(TAG, message)
        }

        override fun e(message: String, throwable: Throwable?) {
            Log.e(TAG, message, throwable)
        }
    }
}
