package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.BuildConfig
import ai.fd.thinklet.app.actuator.domain.model.ActuatorConfig
import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository
import ai.fd.thinklet.app.actuator.domain.repository.NetworkAddressRepository
import ai.fd.thinklet.app.actuator.domain.repository.ServerStatusRepository
import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import android.util.Log
import io.ktor.server.engine.EmbeddedServer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * MCPサーバーを管理するクラス
 *
 * 通信は Streamable HTTP(ステートレス)。ツールの登録は [createActuatorMcpServer]、アクセス条件の検査は
 * [actuatorMcpModule]、エンジンの起動は [launchMcpEngine] に任せ、ここでは起動・停止の順序と、状態の公開だけを行う。
 */
@Singleton
class McpServerManager
@Inject
constructor(
    private val volumeUpUseCase: VolumeUpUseCase,
    private val volumeDownUseCase: VolumeDownUseCase,
    private val speakTextUseCase: SpeakTextUseCase,
    private val launchAppUseCase: LaunchAppUseCase,
    private val configRepository: ConfigRepository,
    private val networkAddressRepository: NetworkAddressRepository,
) : ServerStatusRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val logger = AndroidMcpLogger()

    // 起動と停止を、呼ばれた順に、1つずつ実行する。
    // 停止の直後に起動を呼んでも、停止が終わる(ポートが空く)まで、起動は始まらない
    private val commands =
        SerialCommandQueue(
            scope = scope,
            onError = { Log.e(TAG, "Unexpected error in a server command", it) },
        )

    // lock で保護する
    private val lock = Any()
    private var serverEngine: EmbeddedServer<*, *>? = null

    // startServer() と stopServer() のたびに進める。古い起動の結果が、新しい状態を上書きしないために使う
    private var generation = 0L

    private val _status = MutableStateFlow<ServerStatus>(ServerStatus.Stopped)
    override val status: StateFlow<ServerStatus> = _status.asStateFlow()

    companion object {
        private const val TAG = "McpServerManager"
        const val SERVER_PORT = 9000
    }

    /**
     * MCPサーバーを起動する
     *
     * すでに起動中、または稼働中なら何もしない。結果は [status] で通知する。
     */
    fun startServer() {
        val myGeneration =
            synchronized(lock) {
                if (
                    _status.value is ServerStatus.Starting || _status.value is ServerStatus.Running
                ) {
                    Log.w(TAG, "Server already running")
                    return
                }
                _status.value = ServerStatus.Starting
                ++generation
            }

        commands.submit {
            try {
                start(myGeneration)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // 想定外の例外でも、Starting のまま固まったり、アプリが落ちたりしないよう、失敗として扱う
                Log.e(TAG, "Failed to start MCP server", t)
                fail(myGeneration, "MCPサーバーを起動できませんでした: ${t.rootCauseMessage()}")
            }
        }
    }

    private suspend fun start(myGeneration: Long) {
        val config =
            when (val loaded = configRepository.load()) {
                is ConfigLoadResult.Loaded -> loaded.config
                ConfigLoadResult.NotFound -> ActuatorConfig()
                is ConfigLoadResult.Invalid -> {
                    // 認証を意図した設定が壊れているとき、気づかず認証なしで公開しないよう、起動しない
                    fail(myGeneration, "設定ファイル(actuator_config.json)が不正です: ${loaded.reason}")
                    return
                }
            }
        val access =
            McpAccessConfig(
                authToken = config.authToken,
                allowedHosts = config.allowedHosts.toSet(),
            )
        if (access.authToken == null) {
            Log.w(
                TAG,
                "認証なしで起動します。同じネットワークの誰でも、この端末を操作できます。" +
                    "actuator_config.json に authToken を設定してください",
            )
        }

        Log.i(
            TAG,
            "起動を許すアプリ: " +
                config.launchApps.joinToString { "${it.name}(${it.packageName})" }.ifEmpty { "なし" },
        )

        val engine =
            try {
                launchMcpEngine(
                    scope = scope,
                    port = SERVER_PORT,
                    host = "0.0.0.0",
                    access = access,
                    serverFactory = {
                        createActuatorMcpServer(
                            volumeUp = volumeUpUseCase,
                            volumeDown = volumeDownUseCase,
                            speakText = speakTextUseCase,
                            launchApp = launchAppUseCase,
                            launchApps = config.launchApps,
                            serverVersion = BuildConfig.VERSION_NAME,
                            logger = logger,
                        )
                    },
                    onBackgroundError = { Log.e(TAG, "MCP engine error", it) },
                    logger = logger,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start MCP server", t)
                fail(myGeneration, "ポート${SERVER_PORT}で待ち受けを開始できませんでした: ${t.rootCauseMessage()}")
                return
            }

        val keep =
            synchronized(lock) {
                // 起動している間に stopServer() が呼ばれていたら、起動したサーバーは捨てる
                if (generation == myGeneration && _status.value is ServerStatus.Starting) {
                    serverEngine = engine
                    _status.value = ServerStatus.Running(authEnabled = access.authToken != null)
                    true
                } else {
                    false
                }
            }
        if (keep) {
            Log.i(
                TAG,
                "listening on port $SERVER_PORT, path $MCP_PATH, auth=${if (access.authToken != null) "on" else "off"}",
            )
            // 画面のない運用でも、接続先が分かるように、URL を出す
            val urls =
                networkAddressRepository.localAddresses().joinToString {
                    "http://${it.address}:$SERVER_PORT$MCP_PATH(${it.interfaceName})"
                }
            Log.i(TAG, "接続先: ${urls.ifEmpty { "IP アドレスを取得できません" }}")
        } else {
            engine.stopSuspend(1000, 2000)
        }
    }

    /**
     * MCPサーバーの停止を始める
     *
     * 停止の完了を待たない(メインスレッドを止めないため)。起動と停止は、呼ばれた順に実行されるので、停止の直後に [startServer] を呼んでも、停止が終わってから起動する。
     */
    fun stopServer() {
        val engine =
            synchronized(lock) {
                generation++
                val current = serverEngine
                serverEngine = null
                _status.value = ServerStatus.Stopped
                current
            }
        if (engine != null) {
            commands.submit {
                try {
                    engine.stopSuspend(1000, 2000)
                    Log.i(TAG, "MCP server stopped")
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to stop MCP server", t)
                }
            }
        }
    }

    /** 自分の世代の起動が、まだ有効なときだけ、失敗の状態にする */
    private fun fail(myGeneration: Long, reason: String) {
        Log.e(TAG, reason)
        synchronized(lock) {
            if (generation == myGeneration) {
                serverEngine = null
                _status.value = ServerStatus.Failed(reason)
            }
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
