package ai.fd.thinklet.app.actuator.data.mcp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostPolicyTest {

    private fun host(value: String, extra: Set<String> = emptySet()) =
        HostPolicy.isAllowedHost(listOf(value), extra)

    // --- Host ---

    @Test
    fun `localhostとIPv4リテラルは、ポートの有無にかかわらず許可する`() {
        assertTrue(host("localhost"))
        assertTrue(host("localhost:9000"))
        assertTrue(host("LOCALHOST:9000"))
        assertTrue(host("127.0.0.1:9000"))
        assertTrue(host("192.168.1.5:9000"))
        assertTrue(host("10.0.0.1"))
        assertTrue(host("0.0.0.0:9000"))
        assertTrue(host("255.255.255.255"))
    }

    @Test
    fun `IPv6リテラルは許可する`() {
        assertTrue(host("[::1]"))
        assertTrue(host("[::1]:9000"))
        assertTrue(host("[fe80::1]:9000"))
        assertTrue(host("[2001:db8::ff00:42:8329]"))
        assertTrue(host("[::ffff:192.168.1.5]:9000"))
    }

    @Test
    fun `ドメイン名は拒否する(DNS rebinding対策)`() {
        assertFalse(host("evil.example.com"))
        assertFalse(host("evil.example.com:9000"))
        assertFalse(host("thinklet.local"))
    }

    @Test
    fun `IPv4に見せかけた名前は拒否する`() {
        assertFalse(host("1.2.3.4.evil.com"))
        assertFalse(host("192.168.1.1.nip.io"))
        assertFalse(host("127.0.0.1.evil.com:9000"))
    }

    @Test
    fun `曖昧なIPv4の表記は拒否する`() {
        assertFalse(host("0x7f.0.0.1"))
        assertFalse(host("0x7f000001"))
        assertFalse(host("2130706433"))
        assertFalse(host("017700000001"))
        assertFalse(host("127.1"))
        assertFalse(host("010.0.0.1"))
        assertFalse(host("256.0.0.1"))
        assertFalse(host("1.2.3"))
        assertFalse(host("1.2.3.4.5"))
        assertFalse(host("1..3.4"))
    }

    @Test
    fun `不正なIPv6の表記は拒否する`() {
        assertFalse(host("[]"))
        assertFalse(host("[evil.com]"))
        assertFalse(host("[1234]"))
        assertFalse(host("[::1"))
        assertFalse(host("[::1]x"))
        assertFalse(host("[::1]:"))
        assertFalse(host("[fe80::1%en0]"))
        assertFalse(host("::1"))
    }

    @Test
    fun `ポートの不正は拒否する`() {
        assertFalse(host("localhost:"))
        assertFalse(host("localhost:abc"))
        assertFalse(host("localhost:-1"))
        assertFalse(host("localhost:65536"))
        assertFalse(host("localhost:123456"))
        assertFalse(host("localhost:9000:1"))
    }

    @Test
    fun `Hostに区切りや空白や認証情報を含むものは拒否する`() {
        assertFalse(host("a@b"))
        assertFalse(host("localhost@evil.com"))
        assertFalse(host("evil.com#localhost"))
        assertFalse(host("localhost/evil"))
        assertFalse(host("localhost?x"))
        assertFalse(host("local host"))
        assertFalse(host(" localhost"))
        assertFalse(host("localhost "))
        assertFalse(host("localhost\\evil"))
        assertFalse(host("localhost\r\nX: y"))
    }

    @Test
    fun `Hostヘッダーが無い、空、複数のときは拒否する`() {
        assertFalse(HostPolicy.isAllowedHost(emptyList()))
        assertFalse(host(""))
        assertFalse(HostPolicy.isAllowedHost(listOf("localhost", "127.0.0.1")))
    }

    @Test
    fun `追加で許可したホスト名は許可する(大文字小文字は区別しない)`() {
        val extra = setOf("thinklet.local")

        assertTrue(host("thinklet.local:9000", extra))
        assertTrue(host("THINKLET.LOCAL", extra))
        assertFalse(host("evil.thinklet.local", extra))
        assertFalse(host("thinklet.local.evil.com", extra))
    }

    // --- Origin ---

    private fun origin(vararg values: String) = HostPolicy.isAllowedOrigin(values.toList())

    @Test
    fun `Originが無いときは許可する(ブラウザ以外のクライアント)`() {
        assertTrue(HostPolicy.isAllowedOrigin(emptyList()))
    }

    @Test
    fun `Originがlocalhost系のときは許可する`() {
        assertTrue(origin("http://localhost"))
        assertTrue(origin("http://localhost:6274"))
        assertTrue(origin("https://localhost:6274"))
        assertTrue(origin("http://127.0.0.1:6274"))
        assertTrue(origin("http://[::1]:6274"))
        assertTrue(origin("HTTP://LOCALHOST:6274"))
    }

    @Test
    fun `Originが外部のサイトのときは、IPアドレスでも拒否する`() {
        assertFalse(origin("https://evil.example.com"))
        assertFalse(origin("http://192.168.1.5:9000"))
        assertFalse(origin("http://localhost.evil.com"))
        assertFalse(origin("http://evil.com/localhost"))
        assertFalse(origin("http://localhost@evil.com"))
    }

    @Test
    fun `Originの形式が不正なときは拒否する`() {
        assertFalse(origin("null"))
        assertFalse(origin(""))
        assertFalse(origin("localhost"))
        assertFalse(origin("ftp://localhost"))
        assertFalse(origin("http://"))
        assertFalse(origin("http://localhost/"))
        assertFalse(origin("http://localhost", "http://localhost"))
    }
}
