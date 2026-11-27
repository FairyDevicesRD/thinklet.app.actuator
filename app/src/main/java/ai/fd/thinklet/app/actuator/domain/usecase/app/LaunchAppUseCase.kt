package ai.fd.thinklet.app.actuator.domain.usecase.app

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import javax.inject.Inject

/** 他のアプリを起動するユースケース */
class LaunchAppUseCase
@Inject
constructor(private val appLauncherRepository: AppLauncherRepository) {
    suspend operator fun invoke(app: LaunchApp): Result<Unit> {
        return appLauncherRepository.launchApp(app)
    }
}
