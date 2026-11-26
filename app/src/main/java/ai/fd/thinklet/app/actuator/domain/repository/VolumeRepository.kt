package ai.fd.thinklet.app.actuator.domain.repository

/** 音量制御を行うリポジトリインターフェース */
interface VolumeRepository {
    /**
     * 音量を1段階上げる
     *
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun stepUp(): Result<Unit>

    /**
     * 音量を1段階下げる
     *
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun stepDown(): Result<Unit>
}
