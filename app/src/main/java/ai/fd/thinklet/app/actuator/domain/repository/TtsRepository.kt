package ai.fd.thinklet.app.actuator.domain.repository

/**
 * TTS（音声合成）を行うリポジトリインターフェース
 */
interface TtsRepository {
    /**
     * 初期化が完了しているかどうか
     */
    val isInitialized: Boolean

    /**
     * TTSサービスを初期化する
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun initialize(): Result<Unit>

    /**
     * テキストを音声で読み上げる
     * @param text 読み上げるテキスト
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun speak(text: String): Result<Unit>
}
