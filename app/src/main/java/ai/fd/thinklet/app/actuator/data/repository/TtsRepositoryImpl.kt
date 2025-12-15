package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.mimi.client.engine.MimiNetworkEngine
import ai.fd.mimi.client.service.nict.tts.MimiNictTtsService
import ai.fd.mimi.client.service.token.MimiTokenScopes
import ai.fd.mimi.client.service.token.MimiTokenService
import ai.fd.thinklet.app.actuator.BuildConfig
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * TTSリポジトリの実装
 * Mimi NICT TTS SDKを使用して音声合成を行う
 */
internal class TtsRepositoryImpl(
    private val engineFactory: MimiNetworkEngine.Factory
) : TtsRepository {
    private var ttsService: MimiNictTtsService? = null

    override val isInitialized: Boolean
        get() = ttsService != null

    override suspend fun initialize(): Result<Unit> = runCatching {
        // トークンサービスを作成してアクセストークンを取得
        val tokenService = MimiTokenService(engineFactory)
        val tokenResult = tokenService.issueClientAccessToken(
            applicationId = BuildConfig.MIMI_APPLICATION_ID,
            clientId = BuildConfig.MIMI_CLIENT_ID,
            clientSecret = BuildConfig.MIMI_CLIENT_SECRET,
            scopes = setOf(MimiTokenScopes.Tts)
        )

        val token = tokenResult.getOrThrow().accessToken
        ttsService = MimiNictTtsService(engineFactory, token)
    }

    override suspend fun speak(text: String): Result<Unit> = runCatching {
        val service = ttsService
            ?: throw IllegalStateException("TTS service is not initialized")

        val result = service.requestTts(text)
        val audioBinary = result.getOrThrow().audioBinary

        playAudio(audioBinary)
    }

    /**
     * 音声データを再生する
     * @param data PCM音声データ（16kHz, 16bit, Mono）
     */
    private fun playAudio(data: ByteArray) {
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(16000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(data.size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack.write(data, 0, data.size)
        audioTrack.play()
    }
}
