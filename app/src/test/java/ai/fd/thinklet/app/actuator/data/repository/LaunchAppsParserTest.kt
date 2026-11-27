package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.DEFAULT_LAUNCH_APPS
import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.model.LaunchExtra
import ai.fd.thinklet.app.actuator.domain.model.LaunchExtraValue
import ai.fd.thinklet.app.actuator.domain.model.LaunchFlag
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchAppsParserTest {

    private fun parse(text: String) = LaunchAppsParser.parse(Json.parseToJsonElement(text))

    private fun parsed(text: String): List<LaunchApp> {
        val result = parse(text)
        assertTrue("Parsed を期待したが $result", result is LaunchAppsResult.Parsed)
        return (result as LaunchAppsResult.Parsed).apps
    }

    /** 不正として扱われ、その理由を返す */
    private fun invalid(text: String): String {
        val result = parse(text)
        assertTrue("Invalid を期待したが $result", result is LaunchAppsResult.Invalid)
        return (result as LaunchAppsResult.Invalid).reason
    }

    /** `action-param` だけを変えて、1 件の項目の配列を作る */
    private fun one(actionParam: String, name: String = "app") =
        """[{"name": "$name", "action-param": $actionParam}]"""

    private fun onePackage(packageName: String = "com.example.app", rest: String = "") =
        one("""{"package-name": "$packageName"$rest}""")

    // --- 正常 ---

    @Test
    fun `package-name だけの最小の項目を読める`() {
        val app = parsed(onePackage()).single()

        assertEquals("app", app.name)
        assertEquals("com.example.app", app.packageName)
        assertEquals(null, app.description)
        assertEquals(null, app.className)
        assertEquals(null, app.action)
        assertEquals(emptyList<LaunchExtra>(), app.extras)
        assertEquals(emptySet<LaunchFlag>(), app.flags)
    }

    @Test
    fun `全ての項目を読める`() {
        val app =
            parsed(
                    """
            [{
              "name": "sound-compass",
              "description": "音の方向を表示するアプリ",
              "action-param": {
                "package-name": "ai.fd.thinklet.app.soundcompass",
                "class-name": "ai.fd.thinklet.app.soundcompass.MainActivity",
                "action-name": "com.example.ACTION",
                "extras": [
                  {"key-name": "str", "key-value": "AAA"},
                  {"key-name": "num", "key-type": "int", "key-value": 1920}
                ],
                "flags": ["FLAG_ACTIVITY_NEW_TASK", "FLAG_ACTIVITY_CLEAR_TASK"]
              }
            }]
            """
                )
                .single()

        assertEquals("sound-compass", app.name)
        assertEquals("音の方向を表示するアプリ", app.description)
        assertEquals("ai.fd.thinklet.app.soundcompass", app.packageName)
        assertEquals("ai.fd.thinklet.app.soundcompass.MainActivity", app.className)
        assertEquals("com.example.ACTION", app.action)
        assertEquals(
            listOf(
                LaunchExtra("str", LaunchExtraValue.Text("AAA")),
                LaunchExtra("num", LaunchExtraValue.Number(1920)),
            ),
            app.extras,
        )
        assertEquals(
            setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK, LaunchFlag.FLAG_ACTIVITY_CLEAR_TASK),
            app.flags,
        )
    }

    @Test
    fun `複数の項目を、書いた順に読む`() {
        val apps =
            parsed(
                """
            [
              {"name": "a", "action-param": {"package-name": "com.example.a"}},
              {"name": "b", "action-param": {"package-name": "com.example.b"}}
            ]
            """
            )

        assertEquals(listOf("a", "b"), apps.map { it.name })
    }

    @Test
    fun `空の配列は、起動を許すアプリなしとして読める`() {
        assertEquals(emptyList<LaunchApp>(), parsed("[]"))
    }

    // --- launchApps 全体 ---

    @Test
    fun `配列でない値は不正(null、オブジェクト、文字列、数値)`() {
        listOf("null", "{}", "\"a\"", "1").forEach { assertTrue(it, invalid(it).contains("配列")) }
    }

    @Test
    fun `項目が 32 件までは読め、33 件は不正`() {
        fun items(count: Int) =
            (1..count).joinToString(prefix = "[", postfix = "]") {
                """{"name": "app$it", "action-param": {"package-name": "com.example.a$it"}}"""
            }

        assertEquals(32, parsed(items(32)).size)
        assertTrue(invalid(items(33)).contains("32"))
    }

    @Test
    fun `項目がオブジェクトでないときは不正`() {
        assertTrue(invalid("""["a"]""").contains("launchApps[0]"))
        assertTrue(invalid("[null]").contains("launchApps[0]"))
    }

    // --- name ---

    @Test
    fun `name は、小文字の英数字で始まる、英数字・ハイフン・アンダースコアの 32 文字まで`() {
        listOf("a", "0", "proximity-checker", "sound_compass", "a".repeat(32)).forEach {
            assertEquals(it, parsed(onePackage().replace("\"app\"", "\"$it\"")).single().name)
        }
    }

    @Test
    fun `不正な name は不正`() {
        listOf("", "Sound", "-a", "_a", "a b", "a.b", "日本語", "a".repeat(33)).forEach {
            invalid(onePackage().replace("\"app\"", "\"$it\""))
        }
    }

    @Test
    fun `name が無い、文字列でないときは不正`() {
        invalid("""[{"action-param": {"package-name": "com.example.a"}}]""")
        invalid("""[{"name": 1, "action-param": {"package-name": "com.example.a"}}]""")
        invalid("""[{"name": null, "action-param": {"package-name": "com.example.a"}}]""")
    }

    @Test
    fun `name の重複は不正`() {
        val reason =
            invalid(
                """
            [
              {"name": "a", "action-param": {"package-name": "com.example.a"}},
              {"name": "a", "action-param": {"package-name": "com.example.b"}}
            ]
            """
            )

        assertTrue(reason.contains("重複"))
        assertTrue(reason.contains("launchApps[1]"))
    }

    @Test
    fun `同じパッケージを、別の name で、2 回書ける(extras などを変えたいとき)`() {
        val apps =
            parsed(
                """
            [
              {"name": "a", "action-param": {"package-name": "com.example.a"}},
              {"name": "b", "action-param": {"package-name": "com.example.a",
                  "class-name": "com.example.a.Other"}}
            ]
            """
            )

        assertEquals(2, apps.size)
    }

    // --- description ---

    @Test
    fun `description は、200 文字までの、改行のない文字列`() {
        val ok = "あ".repeat(200)
        val app =
            parsed(
                """[{"name": "a", "description": "$ok", "action-param": {"package-name": "com.example.a"}}]"""
            )

        assertEquals(ok, app.single().description)
    }

    @Test
    fun `不正な description は不正(201 文字、空白だけ、改行、制御文字、文字列でない)`() {
        fun withDescription(json: String) =
            """[{"name": "a", "description": $json, "action-param": {"package-name": "com.example.a"}}]"""

        invalid(withDescription("\"${"あ".repeat(201)}\""))
        invalid(withDescription("\"\""))
        invalid(withDescription("\"   \""))
        invalid(withDescription("\"1行目\\n2行目\""))
        invalid(withDescription("\"a\\tb\""))
        invalid(withDescription("\"a\\u0001b\""))
        invalid(withDescription("1"))
        invalid(withDescription("null"))
    }

    // --- action-param と package-name ---

    @Test
    fun `action-param が無い、オブジェクトでないときは不正`() {
        invalid("""[{"name": "a"}]""")
        invalid("""[{"name": "a", "action-param": null}]""")
        invalid("""[{"name": "a", "action-param": "com.example.a"}]""")
        invalid("""[{"name": "a", "action-param": []}]""")
    }

    @Test
    fun `package-name は、ドットを含む、各部分が英字で始まる名前`() {
        listOf("com.example.app", "ai.fd.thinklet.app.soundcompass", "Com.Example_1.app2", "a.b")
            .forEach { assertEquals(it, parsed(onePackage(it)).single().packageName) }
    }

    @Test
    fun `不正な package-name は不正`() {
        listOf("", "android", "1abc.def", "a..b", "a.", ".a", "a.b-c", "a.b c", "a.日本語", "a._b")
            .forEach { invalid(onePackage(it)) }
    }

    @Test
    fun `package-name が無い、文字列でないときは不正`() {
        invalid(one("{}"))
        invalid(one("""{"package-name": 1}"""))
        invalid(one("""{"package-name": null}"""))
    }

    // --- class-name ---

    @Test
    fun `class-name は、完全修飾名をそのまま読む`() {
        val app =
            parsed(onePackage(rest = """, "class-name": "com.example.app.MainActivity"""")).single()

        assertEquals("com.example.app.MainActivity", app.className)
    }

    @Test
    fun `先頭が点の class-name は、package-name を前に付けて展開する`() {
        val app = parsed(onePackage(rest = """, "class-name": ".MainActivity"""")).single()

        assertEquals("com.example.app.MainActivity", app.className)
    }

    @Test
    fun `先頭が点で、さらに点を含む相対名も展開する`() {
        val app = parsed(onePackage(rest = """, "class-name": ".ui.MainActivity"""")).single()

        assertEquals("com.example.app.ui.MainActivity", app.className)
    }

    @Test
    fun `内部クラスの $ と、日本語のクラス名を通す`() {
        listOf("com.example.Outer\$Inner", "com.example.メイン").forEach {
            val app = parsed(onePackage(rest = """, "class-name": "$it"""")).single()
            assertEquals(it, app.className)
        }
    }

    @Test
    fun `不正な class-name は不正(点のない名前、空の部分、数字始まり、制御文字など)`() {
        listOf(
                "MainActivity",
                "",
                ".",
                "a..b",
                "a.b.",
                "com.example.1Main",
                "com.example.Main Activity",
                "com.example.Main-Activity",
                "com.example.Main\\u0001",
                "com.example.Main\\u0000",
            )
            .forEach { invalid(onePackage(rest = """, "class-name": "$it"""")) }
    }

    @Test
    fun `点のない class-name の理由に、書き方の案内がある`() {
        val reason = invalid(onePackage(rest = """, "class-name": "MainActivity""""))

        assertTrue(reason, reason.contains(".MainActivity"))
    }

    @Test
    fun `class-name が文字列でないときは不正`() {
        invalid(onePackage(rest = """, "class-name": 1"""))
        invalid(onePackage(rest = """, "class-name": null"""))
    }

    // --- action-name ---

    @Test
    fun `action-name は、class-name と一緒に書ける`() {
        val app =
            parsed(
                    onePackage(
                        rest =
                            """, "class-name": "com.example.app.Main", "action-name": "com.example.ACTION_TEST""""
                    )
                )
                .single()

        assertEquals("com.example.ACTION_TEST", app.action)
    }

    @Test
    fun `class-name の無い action-name は不正(起動用の Intent を、中途半端にしないため)`() {
        val reason = invalid(onePackage(rest = """, "action-name": "com.example.ACTION_TEST""""))

        assertTrue(reason, reason.contains("class-name"))
    }

    @Test
    fun `不正な action-name は不正(空、空白、制御文字、文字列でない)`() {
        listOf("\"\"", "\"   \"", "\"a b\"", "\"a\\nb\"", "\"a\\u0001b\"", "1", "null").forEach {
            invalid(
                onePackage(rest = """, "class-name": "com.example.app.Main", "action-name": $it""")
            )
        }
    }

    // --- extras ---

    private fun extras(json: String) =
        onePackage(rest = """, "class-name": "com.example.app.Main", "extras": $json""")

    @Test
    fun `key-type を省略すると String`() {
        val app = parsed(extras("""[{"key-name": "k", "key-value": "v"}]""")).single()

        assertEquals(listOf(LaunchExtra("k", LaunchExtraValue.Text("v"))), app.extras)
    }

    @Test
    fun `key-type が String と int の extras を読める`() {
        val app =
            parsed(
                    extras(
                        """[
                  {"key-name": "s", "key-type": "String", "key-value": "v"},
                  {"key-name": "i", "key-type": "int", "key-value": -5},
                  {"key-name": "max", "key-type": "int", "key-value": 2147483647}
                ]"""
                    )
                )
                .single()

        assertEquals(
            listOf(
                LaunchExtra("s", LaunchExtraValue.Text("v")),
                LaunchExtra("i", LaunchExtraValue.Number(-5)),
                LaunchExtra("max", LaunchExtraValue.Number(Int.MAX_VALUE)),
            ),
            app.extras,
        )
    }

    @Test
    fun `int の extras は、数値だけ(文字列の数字、小数、範囲外、真偽値、null は不正)`() {
        listOf("\"1920\"", "1.5", "1e3", "2147483648", "-2147483649", "true", "null", "[]")
            .forEach {
                invalid(extras("""[{"key-name": "k", "key-type": "int", "key-value": $it}]"""))
            }
    }

    @Test
    fun `String の extras は、文字列だけ(数値、真偽値、null は不正)`() {
        listOf("1", "true", "null", "[]", "{}").forEach {
            invalid(extras("""[{"key-name": "k", "key-value": $it}]"""))
        }
    }

    @Test
    fun `key-type は String と int だけ(大文字小文字も区別する)`() {
        listOf("string", "Int", "INT", "long", "boolean", "").forEach {
            val reason =
                invalid(extras("""[{"key-name": "k", "key-type": "$it", "key-value": "1"}]"""))
            assertTrue(reason, reason.contains("String") && reason.contains("int"))
        }
        invalid(extras("""[{"key-name": "k", "key-type": 1, "key-value": "1"}]"""))
    }

    @Test
    fun `key-name が無い、空、文字列でないときは不正。key-value が無いときも不正`() {
        invalid(extras("""[{"key-value": "v"}]"""))
        invalid(extras("""[{"key-name": "", "key-value": "v"}]"""))
        invalid(extras("""[{"key-name": "   ", "key-value": "v"}]"""))
        invalid(extras("""[{"key-name": 1, "key-value": "v"}]"""))
        invalid(extras("""[{"key-name": "k"}]"""))
    }

    @Test
    fun `key-name の重複は不正(後勝ちで、黙って上書きされないように)`() {
        val reason =
            invalid(
                extras(
                    """[{"key-name": "k", "key-value": "a"}, {"key-name": "k", "key-type": "int", "key-value": 1}]"""
                )
            )

        assertTrue(reason, reason.contains("重複"))
    }

    @Test
    fun `extras は、16 件までは読め、17 件は不正`() {
        fun items(count: Int) =
            (1..count).joinToString(prefix = "[", postfix = "]") {
                """{"key-name": "k$it", "key-value": "v"}"""
            }

        assertEquals(16, parsed(extras(items(16))).single().extras.size)
        assertTrue(invalid(extras(items(17))).contains("16"))
    }

    @Test
    fun `extras が配列でない、項目がオブジェクトでないときは不正`() {
        invalid(extras("{}"))
        invalid(extras("null"))
        invalid(extras("\"k\""))
        invalid(extras("""["k"]"""))
    }

    // --- flags ---

    private fun flags(json: String) = onePackage(rest = """, "flags": $json""")

    @Test
    fun `FLAG_ACTIVITY の 18 種は、すべて読める`() {
        val all = LaunchFlag.entries.joinToString(prefix = "[", postfix = "]") { "\"${it.name}\"" }

        assertEquals(18, LaunchFlag.entries.size)
        assertEquals(LaunchFlag.entries.toSet(), parsed(flags(all)).single().flags)
    }

    @Test
    fun `flags の重複は、1 つにまとめる`() {
        val app = parsed(flags("""["FLAG_ACTIVITY_NEW_TASK", "FLAG_ACTIVITY_NEW_TASK"]""")).single()

        assertEquals(setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK), app.flags)
    }

    @Test
    fun `key_config の資料にある、Activity の起動で使えない 12 種は、専用の理由で不正`() {
        listOf(
                "FLAG_DEBUG_LOG_RESOLUTION",
                "FLAG_EXCLUDE_STOPPED_PACKAGES",
                "FLAG_FROM_BACKGROUND",
                "FLAG_GRANT_PERSISTABLE_URI_PERMISSION",
                "FLAG_GRANT_PREFIX_URI_PERMISSION",
                "FLAG_GRANT_READ_URI_PERMISSION",
                "FLAG_GRANT_WRITE_URI_PERMISSION",
                "FLAG_INCLUDE_STOPPED_PACKAGES",
                "FLAG_RECEIVER_FOREGROUND",
                "FLAG_RECEIVER_NO_ABORT",
                "FLAG_RECEIVER_REGISTERED_ONLY",
                "FLAG_RECEIVER_REPLACE_PENDING",
            )
            .forEach {
                val reason = invalid(flags("[\"$it\"]"))
                assertTrue("$it: $reason", reason.contains("Activity の起動では使えません"))
            }
    }

    @Test
    fun `未知の flags と、文字列でない要素と、配列でない値は不正`() {
        invalid(flags("""["FLAG_ACTIVITY_UNKNOWN"]"""))
        invalid(flags("""["flag_activity_new_task"]"""))
        invalid(flags("""["NEW_TASK"]"""))
        invalid(flags("""[""]"""))
        invalid(flags("[1]"))
        invalid(flags("[null]"))
        invalid(flags("\"FLAG_ACTIVITY_NEW_TASK\""))
        invalid(flags("null"))
    }

    @Test
    fun `空の flags は、読める(NEW_TASK は、起動のときに常に足す)`() {
        assertEquals(emptySet<LaunchFlag>(), parsed(flags("[]")).single().flags)
    }

    // --- 未知のキー ---

    @Test
    fun `未知のキーは不正(項目、action-param、extras の項目)`() {
        val inEntry =
            invalid(
                """[{"name": "a", "unknown": 1, "action-param": {"package-name": "com.example.a"}}]"""
            )
        assertTrue(inEntry, inEntry.contains("unknown"))

        val inParam = invalid(onePackage(rest = """, "packageName": "com.example.a""""))
        assertTrue(inParam, inParam.contains("packageName"))

        val inExtra = invalid(extras("""[{"key-name": "k", "key-value": "v", "keyValue": "x"}]"""))
        assertTrue(inExtra, inExtra.contains("keyValue"))
    }

    @Test
    fun `key_config の外側のキーや、打ち間違いは不正`() {
        invalid("""[{"name": "a", "package-name": "com.example.a"}]""")
        invalid("""[{"name": "a", "action_param": {"package-name": "com.example.a"}}]""")
        invalid("""[{"Name": "a", "action-param": {"package-name": "com.example.a"}}]""")
    }

    // --- 理由に項目の位置が入る ---

    @Test
    fun `理由に、項目の位置と name が入る`() {
        val reason =
            invalid(
                """
            [
              {"name": "ok", "action-param": {"package-name": "com.example.a"}},
              {"name": "broken", "action-param": {"package-name": "com.example.b",
                  "flags": ["FLAG_ACTIVITY_NEW_TASK", "FLAG_ACTIVITY_UNKNOWN"]}}
            ]
            """
            )

        assertTrue(reason, reason.contains("launchApps[1]"))
        assertTrue(reason, reason.contains("name=broken"))
        assertTrue(reason, reason.contains("flags[1]"))
        assertFalse(reason, reason.contains("launchApps[0]"))
    }

    // --- 既定値 ---

    @Test
    fun `既定は、近接センサーのアプリだけで、以前の launch_proximity_checker と同じ起動`() {
        val app = DEFAULT_LAUNCH_APPS.single()

        assertEquals("proximity-checker", app.name)
        assertEquals("ai.fd.thinklet.app.proximitychecker", app.packageName)
        assertEquals(null, app.className)
        assertEquals(
            setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK, LaunchFlag.FLAG_ACTIVITY_CLEAR_TOP),
            app.flags,
        )
    }

    @Test
    fun `既定の項目は、自分の検証に通る(設定に書き写しても、そのまま読める)`() {
        val app = DEFAULT_LAUNCH_APPS.single()
        val json =
            """
            [{
              "name": "${app.name}",
              "description": "${app.description}",
              "action-param": {
                "package-name": "${app.packageName}",
                "flags": [${app.flags.joinToString { "\"${it.name}\"" }}]
              }
            }]
            """

        assertEquals(DEFAULT_LAUNCH_APPS, parsed(json))
    }
}
