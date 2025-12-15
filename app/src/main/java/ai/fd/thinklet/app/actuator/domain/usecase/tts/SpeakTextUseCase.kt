package ai.fd.thinklet.app.actuator.domain.usecase.tts

import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import javax.inject.Inject

/**
 * テキストを音声で読み上げるユースケース
 */
class SpeakTextUseCase @Inject constructor(
    private val ttsRepository: TtsRepository
) {
    suspend operator fun invoke(text: String): Result<Unit> {
        if (!ttsRepository.isInitialized) {
            return Result.failure(
                IllegalStateException("TTS service is not initialized")
            )
        }

        if (text.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Text cannot be blank")
            )
        }

        return ttsRepository.speak(text)
    }
}
