package ai.fd.thinklet.app.actuator.domain.usecase.app

import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import javax.inject.Inject

/**
 * 他のアプリを起動するユースケース
 */
class LaunchAppUseCase @Inject constructor(
    private val appLauncherRepository: AppLauncherRepository
) {
    suspend operator fun invoke(packageName: String): Result<Unit> {
        return appLauncherRepository.launchApp(packageName)
    }
}
