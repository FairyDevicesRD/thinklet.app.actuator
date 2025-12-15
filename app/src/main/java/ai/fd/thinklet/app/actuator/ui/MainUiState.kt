package ai.fd.thinklet.app.actuator.ui

/**
 * MainActivityのUI状態を表すデータクラス
 */
data class MainUiState(
    val ipAddress: String = "Unknown",
    val port: Int = 9000,
    val isServerRunning: Boolean = true
)
