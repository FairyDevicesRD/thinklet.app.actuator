package ai.fd.thinklet.app.actuator.domain.usecase.volume

import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository
import javax.inject.Inject

/**
 * 音量を1段階下げるユースケース
 */
class VolumeDownUseCase @Inject constructor(
    private val volumeRepository: VolumeRepository
) {
    suspend operator fun invoke(): Result<Unit> {
        return volumeRepository.stepDown()
    }
}
