package ai.fd.thinklet.app.actuator.ui

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus

/** MainActivityのUI状態を表すデータクラス */
data class MainUiState(
    val ipAddress: String = "Unknown",
    /** 主なアドレス以外の IPv4 アドレス(VPN など)。`tun0: 10.0.0.2` の形 */
    val otherAddresses: List<String> = emptyList(),
    val port: Int = 9000,
    val serverStatus: ServerStatus = ServerStatus.Stopped,
)
