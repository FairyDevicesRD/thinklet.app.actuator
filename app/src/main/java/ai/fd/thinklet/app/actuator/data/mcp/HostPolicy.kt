package ai.fd.thinklet.app.actuator.data.mcp

/**
 * Host / Origin ヘッダーの検査(DNS rebinding 対策)
 *
 * SDK 標準の保護は localhost しか許可しない。Actuator は端末の IP アドレス(DHCP で変わる)で接続されるので、「IP アドレスのリテラルか localhost
 * なら許可、ドメイン名なら拒否」とする。 DNS rebinding は攻撃者のドメイン名を Host に載せる必要があるので、これで防げる。
 * - 名前解決は行わない(`InetAddress.getByName` は DNS を引いてしまう)
 * - 曖昧な IPv4 の表記(16進、8進、短縮形など)は拒否する
 * - Android に依存しないので、JVM の単体テストができる
 */
internal object HostPolicy {
    private const val LOCALHOST = "localhost"
    private const val LOOPBACK_V4 = "127.0.0.1"
    private const val LOOPBACK_V6 = "[::1]"

    // ホストの区切りや認証情報、制御文字など、Host に現れてはいけない文字
    private const val FORBIDDEN_CHARS = "/@?#\\%"

    /**
     * Host ヘッダーを許可するか
     *
     * @param hostHeaders Host ヘッダーの値(複数あれば、拒否する)
     * @param extraAllowedHosts 設定で追加で許可するホスト名。**小文字にそろえた集合**を渡すこと
     *   (要求ごとに呼ばれるので、ここでは正規化せず、そのまま検索する。呼び出し側が、起動時に一度だけ正規化する)
     */
    fun isAllowedHost(
        hostHeaders: List<String>,
        extraAllowedHosts: Set<String> = emptySet(),
    ): Boolean {
        val raw = hostHeaders.singleOrNull() ?: return false
        val host = parseAuthority(raw) ?: return false
        return host == LOCALHOST ||
            isIpv4Literal(host) ||
            isIpv6Literal(host) ||
            host in extraAllowedHosts
    }

    /**
     * Origin ヘッダーを許可するか
     *
     * Origin は、ブラウザが付けるヘッダー。無ければ(ブラウザ以外のクライアント)許可し、あれば localhost 系のときだけ許可する。IP アドレスの Origin
     * でも、外部のサイトからの要求は拒否する。
     */
    fun isAllowedOrigin(originHeaders: List<String>): Boolean {
        if (originHeaders.isEmpty()) return true
        // 複数の Origin ヘッダーは、不正な要求として拒否する
        val raw = originHeaders.singleOrNull()?.lowercase() ?: return false
        val authority =
            when {
                raw.startsWith("http://") -> raw.removePrefix("http://")
                raw.startsWith("https://") -> raw.removePrefix("https://")
                else -> return false
            }
        val host = parseAuthority(authority) ?: return false
        return host == LOCALHOST || host == LOOPBACK_V4 || host == LOOPBACK_V6
    }

    /**
     * `host[:port]` を解析し、小文字にしたホストを返す。不正なら null
     *
     * IPv6 は、角括弧つき(`[::1]`)のまま返す。
     */
    private fun parseAuthority(raw: String): String? {
        if (raw.isEmpty()) return null
        if (raw.any { it.isWhitespace() || it.code < 0x20 || it in FORBIDDEN_CHARS }) return null

        val value = raw.lowercase()
        val host: String
        val port: String?

        if (value.startsWith("[")) {
            val end = value.indexOf(']')
            if (end < 0) return null
            host = value.substring(0, end + 1)
            val rest = value.substring(end + 1)
            port =
                when {
                    rest.isEmpty() -> null
                    rest.startsWith(":") -> rest.substring(1)
                    else -> return null
                }
        } else {
            val colon = value.indexOf(':')
            if (colon < 0) {
                host = value
                port = null
            } else {
                // ホスト名の中に、2つ目のコロンは現れない(IPv6 は角括弧で囲む)
                if (value.indexOf(':', colon + 1) >= 0) return null
                host = value.substring(0, colon)
                port = value.substring(colon + 1)
            }
        }

        if (host.isEmpty()) return null
        if (port != null && !isValidPort(port)) return null
        return host
    }

    private fun isValidPort(port: String): Boolean =
        port.length in 1..5 && port.all { it in '0'..'9' } && port.toInt() in 0..65535

    /** 10進の4つ組(各 0〜255、先頭の 0 なし)だけを、IPv4 として認める */
    private fun isIpv4Literal(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.length in 1..3 &&
                part.all { it in '0'..'9' } &&
                (part.length == 1 || part[0] != '0') &&
                part.toInt() in 0..255
        }
    }

    /** 角括弧で囲まれた、16進とコロン(と IPv4 埋め込みのドット)だけの文字列を、IPv6 として認める */
    private fun isIpv6Literal(host: String): Boolean {
        if (!host.startsWith("[") || !host.endsWith("]")) return false
        val inner = host.substring(1, host.length - 1)
        return inner.contains(':') &&
            inner.all { it in '0'..'9' || it in 'a'..'f' || it == ':' || it == '.' }
    }
}
