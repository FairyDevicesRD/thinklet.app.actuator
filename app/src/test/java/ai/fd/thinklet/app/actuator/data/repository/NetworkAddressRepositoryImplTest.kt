package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LocalAddress
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkAddressRepositoryImplTest {
    private fun a(name: String, address: String = "10.0.0.1") = LocalAddress(name, address)

    @Test
    fun `Wi-Fi、有線、その他の順に並べる`() {
        val sorted = sortLocalAddresses(listOf(a("rndis0"), a("eth0"), a("tun0"), a("wlan0")))

        assertEquals(listOf("wlan0", "eth0", "rndis0", "tun0"), sorted.map { it.interfaceName })
    }

    @Test
    fun `モバイル回線(rmnet)は、最後にする`() {
        val sorted = sortLocalAddresses(listOf(a("rmnet_data0"), a("tun0"), a("wlan0")))

        assertEquals(listOf("wlan0", "tun0", "rmnet_data0"), sorted.map { it.interfaceName })
    }

    @Test
    fun `同じ順位の中では、元の順序を保つ`() {
        val sorted =
            sortLocalAddresses(
                listOf(
                    a("tun1", "10.0.0.2"),
                    a("tun0", "10.0.0.1"),
                    a("wlan1", "192.168.0.2"),
                    a("wlan0", "192.168.0.1"),
                )
            )

        assertEquals(listOf("wlan1", "wlan0", "tun1", "tun0"), sorted.map { it.interfaceName })
    }

    @Test
    fun `空のリストは、空のまま`() {
        assertEquals(emptyList<LocalAddress>(), sortLocalAddresses(emptyList()))
    }

    @Test
    fun `名前の大文字小文字は区別しない`() {
        val sorted = sortLocalAddresses(listOf(a("tun0"), a("WLAN0")))

        assertEquals(listOf("WLAN0", "tun0"), sorted.map { it.interfaceName })
    }
}
