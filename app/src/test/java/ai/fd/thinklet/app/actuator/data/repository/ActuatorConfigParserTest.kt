package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ActuatorConfigParserTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    // 実際のトークンではない、明らかなダミー(gitleaks に、秘密と誤検出されにくい、低いエントロピーの値)
    private val validToken = "test-token-for-unit-tests-only"

    private fun loaded(text: String): ConfigLoadResult.Loaded {
        val result = ActuatorConfigParser.parse(text)
        assertTrue("Loaded を期待したが $result", result is ConfigLoadResult.Loaded)
        return result as ConfigLoadResult.Loaded
    }

    private fun invalid(text: String): ConfigLoadResult.Invalid {
        val result = ActuatorConfigParser.parse(text)
        assertTrue("Invalid を期待したが $result", result is ConfigLoadResult.Invalid)
        return result as ConfigLoadResult.Invalid
    }

    @Test
    fun `正常な設定を読み込む`() {
        val config = loaded("""{"authToken": "$validToken", "allowedHosts": ["thinklet.local"]}""").config

        assertEquals(validToken, config.authToken)
        assertEquals(listOf("thinklet.local"), config.allowedHosts)
    }

    @Test
    fun `キーが無ければ認証なしで許可ホストも空`() {
        val config = loaded("{}").config

        assertEquals(null, config.authToken)
        assertEquals(emptyList<String>(), config.allowedHosts)
    }

    @Test
    fun `未知のキーは不正として扱う(打ち間違いで、認証なしにならないように)`() {
        val reason = invalid("""{"authToken": "$validToken", "future": 1}""").reason

        assertTrue(reason.contains("future"))
    }

    @Test
    fun `authTokenの打ち間違いは不正として扱う`() {
        invalid("""{"authtoken": "$validToken"}""")
        invalid("""{"AuthToken": "$validToken"}""")
        invalid("""{"token": "$validToken"}""")
        invalid("""{"auth_token": "$validToken"}""")
        invalid("""{"authToken ": "$validToken"}""")
        invalid("""{"allowedhosts": ["thinklet.local"]}""")
    }

    @Test
    fun `authTokenがnullや数値や配列のときは不正として扱う(認証なしに倒れない)`() {
        invalid("""{"authToken": null}""")
        invalid("""{"authToken": 1234567890123456}""")
        invalid("""{"authToken": ["$validToken"]}""")
        invalid("""{"authToken": true}""")
    }

    @Test
    fun `allowedHostsが文字列の配列でないときは不正として扱う`() {
        invalid("""{"allowedHosts": "thinklet.local"}""")
        invalid("""{"allowedHosts": [1]}""")
        invalid("""{"allowedHosts": [null]}""")
        invalid("""{"allowedHosts": {}}""")
    }

    @Test
    fun `不正の理由に、トークンの値を含めない`() {
        val reasons = listOf(
            invalid("""{"authToken": "short", "x": 1}""").reason,
            invalid("""{"authToken": "$validToken", "x": 1}""").reason,
            invalid("""{"authToken": "$validToken\n"}""").reason,
            invalid("""{"authToken": "${validToken}x y"}""").reason
        )

        reasons.forEach { assertFalse(it.contains(validToken)) }
    }

    @Test
    fun `ルートがオブジェクトでないときは不正として扱う`() {
        invalid("""["$validToken"]""")
        invalid(""""$validToken"""")
        invalid("42")
        invalid("null")
    }

    @Test
    fun `置き場所を確保できないときは、設定なしではなく不正として扱う`() {
        val result = UnavailableConfigRepository("外部ストレージを使えません").load()

        assertTrue(result is ConfigLoadResult.Invalid)
    }

    @Test
    fun `許可ホストは小文字にそろえる`() {
        val config = loaded("""{"allowedHosts": ["Thinklet.LOCAL"]}""").config

        assertEquals(listOf("thinklet.local"), config.allowedHosts)
    }

    @Test
    fun `空のファイルは不正として扱う(認証なしに倒れない)`() {
        invalid("")
        invalid("   \n")
    }

    @Test
    fun `壊れたJSONは不正として扱う`() {
        invalid("{")
        invalid("""{"authToken": }""")
        invalid("not json")
        invalid("[]")
        invalid("""{"authToken": 12345678901234567890}""")
    }

    @Test
    fun `全角の引用符などで壊れた手書きのJSONは不正として扱う`() {
        invalid("{“authToken”: “$validToken”}")
    }

    @Test
    fun `空のトークンは不正として扱う`() {
        invalid("""{"authToken": ""}""")
        invalid("""{"authToken": "                "}""")
    }

    @Test
    fun `短いトークンは不正として扱う`() {
        val reason = invalid("""{"authToken": "short"}""").reason

        assertTrue(reason.contains("16"))
    }

    @Test
    fun `ちょうど最小の長さのトークンは受け付ける`() {
        val token = "a".repeat(ActuatorConfigParser.MIN_TOKEN_LENGTH)

        assertEquals(token, loaded("""{"authToken": "$token"}""").config.authToken)
    }

    @Test
    fun `空白や制御文字を含むトークンは不正として扱う`() {
        invalid("""{"authToken": "test-token with-space-in-it"}""")
        invalid("""{"authToken": "test-token-for-unit-tests\n"}""")
        invalid("""{"authToken": "test-token-for-unit-tests\t"}""")
        invalid("""{"authToken": "あいうえおかきくけこさしすせそたち"}""")
    }

    @Test
    fun `不正な許可ホストは不正として扱う`() {
        invalid("""{"allowedHosts": [""]}""")
        invalid("""{"allowedHosts": ["a b"]}""")
        invalid("""{"allowedHosts": ["evil.com/x"]}""")
        invalid("""{"allowedHosts": ["host:9000"]}""")
        invalid("""{"allowedHosts": ["a@b"]}""")
    }

    @Test
    fun `ファイルが無いときは未設定として扱う`() {
        val repository = ConfigRepositoryImpl(File(temporaryFolder.root, "none.json"))

        assertEquals(ConfigLoadResult.NotFound, repository.load())
    }

    @Test
    fun `ファイルがあれば内容を読み込む`() {
        val file = temporaryFolder.newFile("actuator_config.json")
        file.writeText("""{"authToken": "$validToken"}""")

        val result = ConfigRepositoryImpl(file).load()

        assertEquals(validToken, (result as ConfigLoadResult.Loaded).config.authToken)
    }

    @Test
    fun `空のファイルは不正になる`() {
        val file = temporaryFolder.newFile("actuator_config.json")

        assertTrue(ConfigRepositoryImpl(file).load() is ConfigLoadResult.Invalid)
    }

    @Test
    fun `UTF-8のBOM付きでも読める`() {
        val file = temporaryFolder.newFile("actuator_config.json")
        file.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + """{"authToken": "$validToken"}""".toByteArray())

        assertTrue(ConfigRepositoryImpl(file).load() is ConfigLoadResult.Loaded)
    }

    @Test
    fun `読めないもの(ディレクトリ)は不正になる`() {
        val directory = temporaryFolder.newFolder("actuator_config.json")

        assertTrue(ConfigRepositoryImpl(directory).load() is ConfigLoadResult.Invalid)
    }
}
