package ai.fd.thinklet.app.actuator.domain.repository

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * MCPサーバーの状態を提供するリポジトリインターフェース
 */
interface ServerStatusRepository {
    /** サーバーの現在の状態 */
    val status: StateFlow<ServerStatus>
}
