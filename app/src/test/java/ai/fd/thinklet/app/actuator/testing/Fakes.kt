package ai.fd.thinklet.app.actuator.testing

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository

/** テスト用の偽の音量 Repository。呼ばれた回数を記録する */
class FakeVolumeRepository(private val result: Result<Unit> = Result.success(Unit)) :
    VolumeRepository {
    var stepUpCalls = 0
    var stepDownCalls = 0

    override suspend fun stepUp(): Result<Unit> {
        stepUpCalls++
        return result
    }

    override suspend fun stepDown(): Result<Unit> {
        stepDownCalls++
        return result
    }
}

/** テスト用の偽の TTS Repository。読み上げたテキストを記録する */
class FakeTtsRepository(private val result: Result<Unit> = Result.success(Unit)) : TtsRepository {
    val spoken = mutableListOf<String>()

    override suspend fun initialize(): Result<Unit> = Result.success(Unit)

    override suspend fun speak(text: String): Result<Unit> {
        spoken += text
        return result
    }

    override fun release() = Unit
}

/** テスト用の偽のアプリ起動 Repository。起動を依頼された [LaunchApp] を記録する */
class FakeAppLauncherRepository(private val result: Result<Unit> = Result.success(Unit)) :
    AppLauncherRepository {
    val launched = mutableListOf<LaunchApp>()

    override suspend fun launchApp(app: LaunchApp): Result<Unit> {
        launched += app
        return result
    }
}
