package ai.fd.thinklet.app.actuator.ui

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus

/**
 * MainActivityのUI状態を表すデータクラス
 */
data class MainUiState(
    val ipAddress: String = "Unknown",
    val port: Int = 9000,
    val serverStatus: ServerStatus = ServerStatus.Stopped
)
