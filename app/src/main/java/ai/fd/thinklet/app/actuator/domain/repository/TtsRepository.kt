package ai.fd.thinklet.app.actuator.domain.repository

/** TTS（音声合成）を行うリポジトリインターフェース */
interface TtsRepository {
    /**
     * TTSエンジンを初期化する(事前準備)
     *
     * 初回は2秒ほどかかるため、サービスの起動時に呼んでおく。呼ばなくても [speak] が必要に応じて初期化する。すでに初期化済みなら何もしない。
     *
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun initialize(): Result<Unit>

    /**
     * テキストを音声で読み上げ、読み上げが終わるまで待つ
     *
     * 同時に呼ばれた場合は、順番に読み上げる。
     *
     * @param text 読み上げるテキスト
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun speak(text: String): Result<Unit>

    /**
     * TTSエンジンを解放する
     *
     * 読み上げ待ちの呼び出しは、すべて失敗で終わる。解放後に [speak] を呼ぶと、再び初期化される。
     */
    fun release()
}
