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
        /**
         * 1回の読み上げで受け付ける最大文字数
         *
         * MCPの応答は、読み上げの完了まで返らない。Josee TTS は、実機(THINKLET)で、1文字あたり約0.22秒
         * (110文字で約24秒、154文字で約34秒)かかる。読み上げの完了を待つ上限(45秒)と、
         * 前の読み上げを待つ時間(最大10秒)を足しても、MCPクライアントのタイムアウト(60秒など)を超えず、
         * 上限まで余裕がある長さにしている。長い文は、複数回に分けて呼ぶ。
         */
        const val MAX_TEXT_LENGTH = 150
    }
}
