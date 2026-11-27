package ai.fd.thinklet.app.actuator.domain.model

/**
 * 端末の IPv4 アドレス
 *
 * @property interfaceName ネットワークインターフェースの名前(`wlan0`、`tun0` など)
 * @property address IPv4 アドレス
 */
data class LocalAddress(val interfaceName: String, val address: String)
