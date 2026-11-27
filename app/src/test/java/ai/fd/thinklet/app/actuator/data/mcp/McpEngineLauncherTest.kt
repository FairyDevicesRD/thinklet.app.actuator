package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.domain.model.DEFAULT_LAUNCH_APPS
import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import ai.fd.thinklet.app.actuator.testing.FakeAppLauncherRepository
import ai.fd.thinklet.app.actuator.testing.FakeTtsRepository
import ai.fd.thinklet.app.actuator.testing.FakeVolumeRepository
import java.net.BindException
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * 実際のソケットを使って、エンジンの起動と、起動の失敗を確認する
 *
 * (testApplication はソケットを使わないので、待ち受けの失敗は再現できない)
 */
class McpEngineLauncherTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fixture = FakeVolumeRepository()
    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private val backgroundErrors = CopyOnWriteArrayList<Throwable>()
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        // 未捕捉の例外(Android ではアプリが終了する)を記録する
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        scope.cancel()
    }

    private fun createServer() =
        createActuatorMcpServer(
            volumeUp = VolumeUpUseCase(fixture),
            volumeDown = VolumeDownUseCase(fixture),
            speakText = SpeakTextUseCase(FakeTtsRepository()),
            launchApp = LaunchAppUseCase(FakeAppLauncherRepository()),
            launchApps = DEFAULT_LAUNCH_APPS,
            serverVersion = "test",
            logger = NoopMcpLogger,
        )

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    private fun post(port: Int, body: String): Pair<Int, String> {
        val connection = URL("http://127.0.0.1:$port/mcp").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json, text/event-stream")
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code < 400) connection.inputStream else connection.errorStream
            return code to stream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun `実際のソケットで起動し、ツールを呼べる`() = runBlocking {
        val port = freePort()
        val engine =
            launchMcpEngine(
                scope = scope,
                port = port,
                host = "127.0.0.1",
                access = McpAccessConfig(),
                serverFactory = ::createServer,
                onBackgroundError = { backgroundErrors += it },
            )

        try {
            val (code, body) =
                post(
                    port,
                    """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"volume_up","arguments":{}}}""",
                )

            assertEquals(200, code)
            assertTrue(body.contains("\"result\""))
            assertEquals(1, fixture.stepUpCalls)
        } finally {
            engine.stopSuspend(0, 0)
        }
        assertTrue(backgroundErrors.isEmpty())
    }

    @Test
    fun `実際のソケットでも、トークンが無いと401でツールは実行されない`() = runBlocking {
        val port = freePort()
        val engine =
            launchMcpEngine(
                scope = scope,
                port = port,
                host = "127.0.0.1",
                // 実際のトークンではない、明らかなダミー
                access = McpAccessConfig(authToken = "test-token-for-unit-tests-only"),
                serverFactory = ::createServer,
                onBackgroundError = { backgroundErrors += it },
            )

        try {
            val (code, _) =
                post(
                    port,
                    """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"volume_up","arguments":{}}}""",
                )

            assertEquals(401, code)
            assertEquals(0, fixture.stepUpCalls)
        } finally {
            engine.stopSuspend(0, 0)
        }
    }

    @Test
    fun `ポートが使用中のときは、例外で失敗し、未捕捉の例外を出さない`() = runBlocking {
        ServerSocket(0).use { occupied ->
            val port = occupied.localPort

            try {
                launchMcpEngine(
                    scope = scope,
                    port = port,
                    host = "0.0.0.0",
                    access = McpAccessConfig(),
                    serverFactory = ::createServer,
                    onBackgroundError = { backgroundErrors += it },
                )
                fail("ポートが使用中なので、起動は失敗するはず")
            } catch (e: Throwable) {
                // Ktor は、待ち受けの失敗を JobCancellationException で包んで投げる。
                // 呼び出し側がキャンセルされていないのに CancellationException のままだと、呼び出し側は
                // 「キャンセルされた」と取り違えて握りつぶし、起動の失敗を状態に反映できない(実機で、画面が Starting のまま止まった)。
                // そのため、キャンセルではない、起動の失敗として投げ直す
                assertFalse("CancellationException のまま投げている: $e", e is CancellationException)

                // 一番の原因が、利用者に伝わる(JobCancellationException のままではない)
                val root = generateSequence<Throwable>(e) { it.cause }.last()
                assertTrue("原因が BindException ではない: $root", root is BindException)
                assertFalse(e.rootCauseMessage().contains("is cancelling"))
            }

            // バックグラウンドのコルーチンの例外が、ハンドラーに渡ること
            repeat(50) {
                if (backgroundErrors.isNotEmpty()) return@repeat
                Thread.sleep(20)
            }
            assertNotNull(backgroundErrors.firstOrNull())
            assertTrue("未捕捉の例外が出た: $uncaught", uncaught.isEmpty())
        }
    }

    @Test
    fun `起動に失敗した後も、同じスコープで、別のポートに起動できる`() = runBlocking {
        ServerSocket(0).use { occupied ->
            runCatching {
                launchMcpEngine(
                    scope = scope,
                    port = occupied.localPort,
                    host = "0.0.0.0",
                    access = McpAccessConfig(),
                    serverFactory = ::createServer,
                    onBackgroundError = { backgroundErrors += it },
                )
            }
        }

        val port = freePort()
        val engine =
            launchMcpEngine(
                scope = scope,
                port = port,
                host = "127.0.0.1",
                access = McpAccessConfig(),
                serverFactory = ::createServer,
                onBackgroundError = { backgroundErrors += it },
            )

        try {
            assertEquals(
                200,
                post(port, """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""").first,
            )
        } finally {
            engine.stopSuspend(0, 0)
        }
    }

    @Test
    fun `rootCauseMessageは、原因の連鎖の最後のメッセージを返す`() {
        val error =
            IllegalStateException(
                "外側",
                IllegalArgumentException("中", BindException("Address already in use")),
            )

        assertEquals("Address already in use", error.rootCauseMessage())
    }

    @Test
    fun `rootCauseMessageは、メッセージが無いときはクラス名を返す`() {
        assertEquals("IllegalStateException", IllegalStateException().rootCauseMessage())
    }
}
