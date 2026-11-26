package ai.fd.thinklet.app.actuator.domain.model

/** MCPサーバーの状態 */
sealed interface ServerStatus {
    /** 停止している */
    data object Stopped : ServerStatus

    /** 起動中 */
    data object Starting : ServerStatus

    /**
     * 稼働中
     *
     * @property authEnabled トークン認証が有効かどうか
     */
    data class Running(val authEnabled: Boolean) : ServerStatus

    /**
     * 起動できなかった
     *
     * @property reason 利用者に見せる理由
     */
    data class Failed(val reason: String) : ServerStatus
}
