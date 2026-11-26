package ai.fd.thinklet.app.actuator.data.tts

/**
 * 読み上げエンジン(Android の TextToSpeech)を、薄く包んだインターフェース
 *
 * Android に依存しない [SpeechCoordinator] から使い、偽のエンジンで、状態管理の競合をテストできるようにする。
 */
internal interface TtsEngine {
    /**
     * 読み上げを依頼する
     *
     * 完了は、[TtsEngineFactory.create] に渡された [UtteranceTracker] に通知される。
     *
     * @return 依頼を受け付けたら true。エンジンが死んでいるなどで、拒否されたら false
     */
    fun speak(text: String, utteranceId: String): Boolean

    /** 読み上げを止める */
    fun stop()

    /** エンジンを解放する */
    fun shutdown()
}

/** 読み上げエンジンを作る */
internal interface TtsEngineFactory {
    /**
     * 初期化済みのエンジンを作る
     *
     * 読み上げの完了(成功・失敗・中断)は、[tracker] に通知すること。
     *
     * @throws Exception エンジンを使えないとき(利用者に見せる理由をメッセージに入れる)
     */
    suspend fun create(tracker: UtteranceTracker): TtsEngine
}
