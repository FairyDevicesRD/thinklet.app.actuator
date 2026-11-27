package ai.fd.thinklet.app.actuator.data.mcp

import ai.fd.thinklet.app.actuator.domain.model.DEFAULT_LAUNCH_APPS
import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.model.LaunchFlag
import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import ai.fd.thinklet.app.actuator.testing.FakeAppLauncherRepository
import ai.fd.thinklet.app.actuator.testing.FakeTtsRepository
import ai.fd.thinklet.app.actuator.testing.FakeVolumeRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpHttpModuleTest {

    /** 出力されたログを記録する(レベルと、例外の有無) */
    private class RecordingMcpLogger : McpLogger {
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<Pair<String, Throwable?>>()

        override fun d(message: String) = Unit

        override fun i(message: String) = Unit

        override fun w(message: String) {
            warnings += message
        }

        override fun e(message: String, throwable: Throwable?) {
            errors += message to throwable
        }
    }

    private class Fixture(
        val logger: McpLogger = NoopMcpLogger,
        ttsResult: Result<Unit> = Result.success(Unit),
        val launchApps: List<LaunchApp> = DEFAULT_LAUNCH_APPS,
        launchResult: Result<Unit> = Result.success(Unit),
    ) {
        val volume = FakeVolumeRepository()
        val tts = FakeTtsRepository(ttsResult)
        val launcher = FakeAppLauncherRepository(launchResult)

        fun createServer() =
            createActuatorMcpServer(
                volumeUp = VolumeUpUseCase(volume),
                volumeDown = VolumeDownUseCase(volume),
                speakText = SpeakTextUseCase(tts),
                launchApp = LaunchAppUseCase(launcher),
                launchApps = launchApps,
                serverVersion = "test",
                logger = logger,
            )
    }

    // 実際のトークンではない、明らかなダミー
    private val token = "test-token-for-unit-tests-only"

    private fun withMcp(
        fixture: Fixture,
        access: McpAccessConfig = McpAccessConfig(),
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application { actuatorMcpModule(access) { fixture.createServer() } }
        block()
    }

    // テストのクライアントは Host ヘッダーを付けない(実際の HTTP/1.1 では必須)ので、明示する。
    // header() は値を追加してしまうので、置き換えには headers[...] を使う
    private suspend fun HttpClient.rpc(
        method: String,
        params: String = "{}",
        id: Int = 1,
        host: String = "localhost",
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse =
        post("/mcp") {
            headers[HttpHeaders.Host] = host
            header(HttpHeaders.Accept, "application/json, text/event-stream")
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":$id,"method":"$method","params":$params}""")
            configure()
        }

    private suspend fun HttpResponse.json(): JsonObject =
        Json.parseToJsonElement(bodyAsText()).jsonObject

    // --- MCP の往復 ---

    @Test
    fun `initializeで、サーバー名とツール機能を返す`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.rpc(
                    "initialize",
                    """{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test","version":"1"}}""",
                )

            assertEquals(HttpStatusCode.OK, response.status)
            val result = response.json()["result"]!!.jsonObject
            assertEquals(
                "THINKLET Actuator",
                result["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content,
            )
            assertNotNull(result["capabilities"]!!.jsonObject["tools"])
        }
    }

    @Test
    fun `tools-listで、既定では4つのツールを返す(launch_appは近接センサーだけ)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response = client.rpc("tools/list")

            assertEquals(HttpStatusCode.OK, response.status)
            val names =
                response.json()["result"]!!.jsonObject["tools"]!!.jsonArray.map {
                    it.jsonObject["name"]!!.jsonPrimitive.content
                }
            assertEquals(
                setOf("volume_up", "volume_down", "speak_text", "launch_app"),
                names.toSet(),
            )
        }
    }

    @Test
    fun `volume_upを呼ぶとRepositoryが1回呼ばれる`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response = client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(1, fixture.volume.stepUpCalls)
            assertEquals(0, fixture.volume.stepDownCalls)
        }
    }

    @Test
    fun `volume_downを呼ぶとRepositoryが1回呼ばれる`() {
        val fixture = Fixture()
        withMcp(fixture) {
            client.rpc("tools/call", """{"name":"volume_down","arguments":{}}""")

            assertEquals(1, fixture.volume.stepDownCalls)
        }
    }

    @Test
    fun `音量の操作が失敗したときは、isErrorで返す`() {
        val fixture = Fixture()
        val failing = FakeVolumeRepository(Result.failure(IllegalStateException("音量を変えられません")))
        testApplication {
            application {
                actuatorMcpModule(McpAccessConfig()) {
                    createActuatorMcpServer(
                        volumeUp = VolumeUpUseCase(failing),
                        volumeDown = VolumeDownUseCase(failing),
                        speakText = SpeakTextUseCase(fixture.tts),
                        launchApp = LaunchAppUseCase(fixture.launcher),
                        launchApps = fixture.launchApps,
                        serverVersion = "test",
                        logger = NoopMcpLogger,
                    )
                }
            }

            val result =
                client
                    .rpc("tools/call", """{"name":"volume_up","arguments":{}}""")
                    .json()["result"]!!
                    .jsonObject

            assertTrue(result["isError"]!!.jsonPrimitive.boolean)
            assertTrue(
                result["content"]!!
                    .jsonArray[0]
                    .jsonObject["text"]!!
                    .jsonPrimitive
                    .content
                    .contains("音量を変えられません")
            )
        }
    }

    @Test
    fun `speak_textは、テキストを読み上げる`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val result =
                client
                    .rpc("tools/call", """{"name":"speak_text","arguments":{"text":"こんにちは"}}""")
                    .json()["result"]!!
                    .jsonObject

            assertEquals(listOf("こんにちは"), fixture.tts.spoken)
            assertTrue(result["isError"]?.jsonPrimitive?.boolean != true)
        }
    }

    @Test
    fun `speak_textは、テキストが無いとisErrorで返し、読み上げない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val result =
                client
                    .rpc("tools/call", """{"name":"speak_text","arguments":{}}""")
                    .json()["result"]!!
                    .jsonObject

            assertTrue(result["isError"]!!.jsonPrimitive.boolean)
            assertTrue(fixture.tts.spoken.isEmpty())
        }
    }

    @Test
    fun `speak_textは、長すぎるテキストをisErrorで返し、読み上げない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val text = "あ".repeat(SpeakTextUseCase.MAX_TEXT_LENGTH + 1)
            val result =
                client
                    .rpc("tools/call", """{"name":"speak_text","arguments":{"text":"$text"}}""")
                    .json()["result"]!!
                    .jsonObject

            assertTrue(result["isError"]!!.jsonPrimitive.boolean)
            assertTrue(fixture.tts.spoken.isEmpty())
        }
    }

    @Test
    fun `入力の検証エラー(長すぎるテキストなど)は、警告の1行で記録し、エラーとスタックトレースは出さない`() {
        val logger = RecordingMcpLogger()
        val fixture = Fixture(logger)
        withMcp(fixture) {
            val text = "あ".repeat(SpeakTextUseCase.MAX_TEXT_LENGTH + 1)
            client.rpc("tools/call", """{"name":"speak_text","arguments":{"text":"$text"}}""")
            client.rpc("tools/call", """{"name":"speak_text","arguments":{}}""")

            // 利用者の入力が悪いだけなので、障害としては扱わない
            assertTrue("エラーとして記録された: ${logger.errors}", logger.errors.isEmpty())
            assertEquals(2, logger.warnings.size)
            assertTrue(
                logger.warnings.any { it.contains(SpeakTextUseCase.MAX_TEXT_LENGTH.toString()) }
            )
        }
    }

    @Test
    fun `本当の障害(TTSの失敗など)は、スタックトレースつきのエラーで記録する`() {
        val logger = RecordingMcpLogger()
        val fixture =
            Fixture(logger, Result.failure(IllegalStateException("Josee TTSをインストールしてください")))
        withMcp(fixture) {
            client.rpc("tools/call", """{"name":"speak_text","arguments":{"text":"こんにちは"}}""")

            assertEquals(1, logger.errors.size)
            assertTrue(logger.errors.single().second is IllegalStateException)
        }
    }

    @Test
    fun `speak_textの失敗は、理由つきのisErrorで返す`() {
        val fixture = Fixture()
        val failingTts =
            FakeTtsRepository(Result.failure(IllegalStateException("Josee TTSをインストールしてください")))
        testApplication {
            application {
                actuatorMcpModule(McpAccessConfig()) {
                    createActuatorMcpServer(
                        volumeUp = VolumeUpUseCase(fixture.volume),
                        volumeDown = VolumeDownUseCase(fixture.volume),
                        speakText = SpeakTextUseCase(failingTts),
                        launchApp = LaunchAppUseCase(fixture.launcher),
                        launchApps = fixture.launchApps,
                        serverVersion = "test",
                        logger = NoopMcpLogger,
                    )
                }
            }

            val result =
                client
                    .rpc("tools/call", """{"name":"speak_text","arguments":{"text":"こんにちは"}}""")
                    .json()["result"]!!
                    .jsonObject

            assertTrue(result["isError"]!!.jsonPrimitive.boolean)
            assertTrue(
                result["content"]!!
                    .jsonArray[0]
                    .jsonObject["text"]!!
                    .jsonPrimitive
                    .content
                    .contains("Josee TTS")
            )
        }
    }

    private val soundCompass =
        LaunchApp(
            name = "sound-compass",
            packageName = "ai.fd.thinklet.app.soundcompass",
            description = "音の方向を表示するアプリ",
            className = "ai.fd.thinklet.app.soundcompass.MainActivity",
            flags = setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK, LaunchFlag.FLAG_ACTIVITY_CLEAR_TASK),
        )

    private suspend fun HttpClient.callLaunchApp(arguments: String): JsonObject =
        rpc("tools/call", """{"name":"launch_app","arguments":$arguments}""")
            .json()["result"]!!
            .jsonObject

    private fun JsonObject.text() =
        this["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content

    private fun JsonObject.isError() = this["isError"]?.jsonPrimitive?.boolean == true

    @Test
    fun `launch_appのappは、設定の名前のenumで、説明に名前と説明が並ぶ`() {
        val fixture = Fixture(launchApps = DEFAULT_LAUNCH_APPS + soundCompass)
        withMcp(fixture) {
            val tool =
                client
                    .rpc("tools/list")
                    .json()["result"]!!
                    .jsonObject["tools"]!!
                    .jsonArray
                    .map { it.jsonObject }
                    .single { it["name"]!!.jsonPrimitive.content == "launch_app" }

            val schema = tool["inputSchema"]!!.jsonObject
            val app = schema["properties"]!!.jsonObject["app"]!!.jsonObject
            assertEquals("string", app["type"]!!.jsonPrimitive.content)
            assertEquals(
                listOf("proximity-checker", "sound-compass"),
                app["enum"]!!.jsonArray.map { it.jsonPrimitive.content },
            )
            assertEquals(
                listOf("app"),
                schema["required"]!!.jsonArray.map { it.jsonPrimitive.content },
            )
            val description = tool["description"]!!.jsonPrimitive.content
            assertTrue(description, description.contains("sound-compass"))
            assertTrue(description, description.contains("音の方向を表示するアプリ"))
        }
    }

    @Test
    fun `launchAppsが空なら、launch_appを登録しない`() {
        val fixture = Fixture(launchApps = emptyList())
        withMcp(fixture) {
            val names =
                client.rpc("tools/list").json()["result"]!!.jsonObject["tools"]!!.jsonArray.map {
                    it.jsonObject["name"]!!.jsonPrimitive.content
                }

            assertEquals(setOf("volume_up", "volume_down", "speak_text"), names.toSet())
        }
    }

    @Test
    fun `launch_proximity_checkerは、もう無い`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val names =
                client.rpc("tools/list").json()["result"]!!.jsonObject["tools"]!!.jsonArray.map {
                    it.jsonObject["name"]!!.jsonPrimitive.content
                }

            assertFalse(names.contains("launch_proximity_checker"))
        }
    }

    @Test
    fun `launch_appは、許可した名前のアプリを、設定のとおりに起動を依頼する`() {
        val fixture = Fixture(launchApps = DEFAULT_LAUNCH_APPS + soundCompass)
        withMcp(fixture) {
            val result = client.callLaunchApp("""{"app":"sound-compass"}""")

            assertFalse(result.isError())
            assertEquals(listOf(soundCompass), fixture.launcher.launched)
            assertEquals("起動を要求しました: sound-compass", result.text())
        }
    }

    @Test
    fun `既定のlaunch_appは、近接センサーのアプリの起動を依頼する(以前と同じ)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            client.callLaunchApp("""{"app":"proximity-checker"}""")

            val launched = fixture.launcher.launched.single()
            assertEquals("ai.fd.thinklet.app.proximitychecker", launched.packageName)
        }
    }

    @Test
    fun `launch_appは、未登録の名前を、使える名前を添えて拒否し、起動しない`() {
        val fixture = Fixture(launchApps = DEFAULT_LAUNCH_APPS + soundCompass)
        withMcp(fixture) {
            val result = client.callLaunchApp("""{"app":"com.android.settings"}""")

            assertTrue(result.isError())
            assertTrue(result.text(), result.text().contains("proximity-checker"))
            assertTrue(result.text(), result.text().contains("sound-compass"))
            assertEquals(emptyList<LaunchApp>(), fixture.launcher.launched)
        }
    }

    @Test
    fun `launch_appは、appが無い、文字列でない、空のときも拒否し、起動しない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            listOf(
                    "{}",
                    """{"app":null}""",
                    """{"app":1}""",
                    """{"app":""}""",
                    """{"app":["proximity-checker"]}""",
                )
                .forEach { assertTrue(it, client.callLaunchApp(it).isError()) }

            assertEquals(emptyList<LaunchApp>(), fixture.launcher.launched)
        }
    }

    @Test
    fun `launch_appは、大文字小文字や前後の空白が違う名前を拒否する(完全一致)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            assertTrue(client.callLaunchApp("""{"app":"Proximity-Checker"}""").isError())
            assertTrue(client.callLaunchApp("""{"app":" proximity-checker"}""").isError())

            assertEquals(emptyList<LaunchApp>(), fixture.launcher.launched)
        }
    }

    @Test
    fun `launch_appは、Repositoryの失敗をエラーとして返す`() {
        val fixture = Fixture(launchResult = Result.failure(IllegalStateException("起動できませんでした")))
        withMcp(fixture) {
            val result = client.callLaunchApp("""{"app":"proximity-checker"}""")

            assertTrue(result.isError())
            assertTrue(result.text(), result.text().contains("起動できませんでした"))
        }
    }

    @Test
    fun `ステートレスなので、GETとDELETEは405を返す`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val get =
                client.get("/mcp") {
                    headers[HttpHeaders.Host] = "localhost"
                    header(HttpHeaders.Accept, "text/event-stream")
                }
            val delete = client.delete("/mcp") { headers[HttpHeaders.Host] = "localhost" }

            assertEquals(HttpStatusCode.MethodNotAllowed, get.status)
            assertEquals(HttpStatusCode.MethodNotAllowed, delete.status)
        }
    }

    @Test
    fun `SSEの古いエンドポイントは提供しない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.get("/sse") {
                    headers[HttpHeaders.Host] = "localhost"
                    header(HttpHeaders.Accept, "text/event-stream")
                }

            assertEquals(HttpStatusCode.NotFound, response.status)
        }
    }

    // --- 認証 ---

    @Test
    fun `トークン未設定のときは、認証なしで呼べる`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = null)) {
            val response = client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(1, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `トークン設定時に、ヘッダーが無いと401で、ツールは実行されない`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val response = client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""")

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals("Bearer", response.headers[HttpHeaders.WWWAuthenticate])
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `トークンが違うと401で、ツールは実行されない`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val response =
                client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""") {
                    header(HttpHeaders.Authorization, "Bearer wrong-token-wrong-token-wrong")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `トークンの前方一致や部分一致では通らない`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val prefix =
                client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""") {
                    header(HttpHeaders.Authorization, "Bearer ${token.dropLast(1)}")
                }
            val longer =
                client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""") {
                    header(HttpHeaders.Authorization, "Bearer ${token}x")
                }

            assertEquals(HttpStatusCode.Unauthorized, prefix.status)
            assertEquals(HttpStatusCode.Unauthorized, longer.status)
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `Bearer以外のスキームや、トークンだけのヘッダーは401`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val basic =
                client.rpc("tools/list") { header(HttpHeaders.Authorization, "Basic $token") }
            val bare = client.rpc("tools/list") { header(HttpHeaders.Authorization, token) }
            val empty = client.rpc("tools/list") { header(HttpHeaders.Authorization, "Bearer ") }

            assertEquals(HttpStatusCode.Unauthorized, basic.status)
            assertEquals(HttpStatusCode.Unauthorized, bare.status)
            assertEquals(HttpStatusCode.Unauthorized, empty.status)
        }
    }

    @Test
    fun `正しいトークンなら通る(スキーム名は大文字小文字を区別しない)`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val upper =
                client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
            val lower =
                client.rpc("tools/call", """{"name":"volume_up","arguments":{}}""") {
                    header(HttpHeaders.Authorization, "bearer $token")
                }

            assertEquals(HttpStatusCode.OK, upper.status)
            assertEquals(HttpStatusCode.OK, lower.status)
            assertEquals(2, fixture.volume.stepUpCalls)
        }
    }

    // --- Host / Origin ---

    @Test
    fun `外部のドメイン名のHostは403で、ツールは実行されない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.rpc(
                    "tools/call",
                    """{"name":"volume_up","arguments":{}}""",
                    host = "evil.example.com",
                )

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `IPアドレスのHostは通る(端末のIPで接続できる)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.rpc(
                    "tools/call",
                    """{"name":"volume_up","arguments":{}}""",
                    host = "192.168.1.5:9000",
                )

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(1, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `設定で許可したホスト名は通る`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(allowedHosts = setOf("thinklet.local"))) {
            val response = client.rpc("tools/list", host = "thinklet.local:9000")

            assertEquals(HttpStatusCode.OK, response.status)
        }
    }

    @Test
    fun `設定で許可したホスト名は、大文字で書かれていても、大文字小文字を区別せずに通る`() {
        val fixture = Fixture()
        // 設定ファイルのパーサーは小文字にそろえるが、McpAccessConfig を直接作る呼び出しでも、同じように動くこと
        withMcp(fixture, McpAccessConfig(allowedHosts = setOf("Thinklet.LOCAL"))) {
            val lower = client.rpc("tools/list", host = "thinklet.local:9000")
            val upper = client.rpc("tools/list", host = "THINKLET.LOCAL")
            val other = client.rpc("tools/list", host = "evil.thinklet.local")

            assertEquals(HttpStatusCode.OK, lower.status)
            assertEquals(HttpStatusCode.OK, upper.status)
            assertEquals(HttpStatusCode.Forbidden, other.status)
        }
    }

    @Test
    fun `外部サイトのOriginは403で、ツールは実行されない(Hostが許可されていても)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.rpc(
                    "tools/call",
                    """{"name":"volume_up","arguments":{}}""",
                    host = "192.168.1.5:9000",
                ) {
                    header(HttpHeaders.Origin, "https://evil.example.com")
                }

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `localhostのOriginは通る(MCP Inspectorなど)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.rpc("tools/list") { header(HttpHeaders.Origin, "http://localhost:6274") }

            assertEquals(HttpStatusCode.OK, response.status)
        }
    }

    @Test
    fun `Hostが拒否されるときは、認証より先に403を返す`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val response = client.rpc("tools/list", host = "evil.example.com")

            assertEquals(HttpStatusCode.Forbidden, response.status)
        }
    }

    @Test
    fun `外部サイトのOriginからのOPTIONS(プリフライト)は403で、CORSのヘッダーを返さない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.options("/mcp") {
                    headers[HttpHeaders.Host] = "localhost"
                    header(HttpHeaders.Origin, "https://evil.example.com")
                    header(HttpHeaders.AccessControlRequestMethod, "POST")
                }

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertTrue(response.headers[HttpHeaders.AccessControlAllowOrigin] == null)
        }
    }

    @Test
    fun `localhostのOriginからのOPTIONSにも、CORSのヘッダーを返さない(CORSを誤って足したら検出する)`() {
        val fixture = Fixture()
        withMcp(fixture) {
            val response =
                client.options("/mcp") {
                    headers[HttpHeaders.Host] = "localhost"
                    header(HttpHeaders.Origin, "http://localhost:6274")
                    header(HttpHeaders.AccessControlRequestMethod, "POST")
                }

            assertTrue(response.headers[HttpHeaders.AccessControlAllowOrigin] == null)
            assertTrue(response.headers[HttpHeaders.AccessControlAllowMethods] == null)
        }
    }

    @Test
    fun `Hostヘッダーが無い要求は403で、ツールは実行されない`() {
        val fixture = Fixture()
        withMcp(fixture) {
            // テストのクライアントは Host を付けない。実際の HTTP/1.1 では必須
            val response =
                client.post("/mcp") {
                    header(HttpHeaders.Accept, "application/json, text/event-stream")
                    contentType(ContentType.Application.Json)
                    setBody(
                        """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"volume_up","arguments":{}}}"""
                    )
                }

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals(0, fixture.volume.stepUpCalls)
        }
    }

    @Test
    fun `Authorizationヘッダーが複数あるときは401`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val response =
                client.rpc("tools/list") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    header(HttpHeaders.Authorization, "Bearer $token")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }
    }

    @Test
    fun `拒否の応答に、トークンの値を含めない`() {
        val fixture = Fixture()
        withMcp(fixture, McpAccessConfig(authToken = token)) {
            val response =
                client.rpc("tools/list") {
                    header(HttpHeaders.Authorization, "Bearer wrong-token-wrong-token-wrong")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertTrue(!response.bodyAsText().contains(token))
            assertTrue(!response.bodyAsText().contains("wrong-token"))
        }
    }

    private suspend fun HttpClient.options(
        path: String,
        configure: HttpRequestBuilder.() -> Unit,
    ): HttpResponse =
        request(path) {
            method = HttpMethod.Options
            configure()
        }
}
