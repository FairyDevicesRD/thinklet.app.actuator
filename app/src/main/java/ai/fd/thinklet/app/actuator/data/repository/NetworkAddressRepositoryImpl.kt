package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LocalAddress
import ai.fd.thinklet.app.actuator.domain.repository.NetworkAddressRepository
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 端末の IPv4 アドレスを、[NetworkInterface] から集める実装
 *
 * 動いている(up)、ループバックでない、IPv4 のアドレスだけを返す。Wi-Fi を最優先にする(VPN やモバイル回線の IP が先頭に来ないように)。
 */
internal class NetworkAddressRepositoryImpl : NetworkAddressRepository {
    override fun localAddresses(): List<LocalAddress> =
        try {
            val found =
                NetworkInterface.getNetworkInterfaces()
                    ?.toList()
                    .orEmpty()
                    .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                    .flatMap { networkInterface ->
                        networkInterface.inetAddresses
                            .toList()
                            .filterIsInstance<Inet4Address>()
                            .filter { !it.isLoopbackAddress }
                            .mapNotNull { it.hostAddress }
                            .map { LocalAddress(networkInterface.name, it) }
                    }
            sortLocalAddresses(found)
        } catch (e: java.net.SocketException) {
            emptyList()
        }
}

/**
 * アドレスを、接続に使う価値の高い順に並べる(Wi-Fi、有線、その他、モバイル回線)
 *
 * 同じ順位の中では、元の順序を保つ。
 */
internal fun sortLocalAddresses(addresses: List<LocalAddress>): List<LocalAddress> =
    addresses.sortedBy { rank(it.interfaceName) }

private fun rank(interfaceName: String): Int {
    val name = interfaceName.lowercase()
    return when {
        name.startsWith("wlan") -> 0
        name.startsWith("eth") -> 1
        name.startsWith("rmnet") || name.startsWith("ccmni") -> 3
        else -> 2
    }
}
