package ai.fd.thinklet.app.actuator.domain.usecase.server

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import ai.fd.thinklet.app.actuator.domain.repository.ServerStatusRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** MCPサーバーの状態を監視するユースケース */
class ObserveServerStatusUseCase
@Inject
constructor(private val serverStatusRepository: ServerStatusRepository) {
    operator fun invoke(): StateFlow<ServerStatus> = serverStatusRepository.status
}
