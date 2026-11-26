package ai.fd.thinklet.app.actuator.domain.usecase.tts

import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import javax.inject.Inject

/**
 * テキストを音声で読み上げるユースケース
 *
 * 入力の検査だけを行う。TTSエンジンの初期化は Repository が必要に応じて行う。
 */
class SpeakTextUseCase @Inject constructor(
    private val ttsRepository: TtsRepository
) {
    suspend operator fun invoke(text: String): Result<Unit> {
        if (text.isBlank()) {
            return Result.failure(
                IllegalArgumentException("テキストが空です")
            )
        }

        // MCPの応答は読み上げの完了まで返らない。クライアントのタイムアウトに当たらないよう、長さを制限する
        if (text.length > MAX_TEXT_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    "テキストが長すぎます(${text.length}文字)。${MAX_TEXT_LENGTH}文字以内にしてください"
                )
            )
        }

        return ttsRepository.speak(text)
    }

    companion object {
        /** 1回の読み上げで受け付ける最大文字数 */
        const val MAX_TEXT_LENGTH = 300
    }
}
