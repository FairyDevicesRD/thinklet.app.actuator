package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.data.tts.AndroidTtsEngineFactory
import ai.fd.thinklet.app.actuator.data.tts.SpeechCoordinator
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException

/**
 * TTSリポジトリの実装
 *
 * Android標準の TextToSpeech を、Josee TTS(オフラインの日本語TTSエンジン)を指定して使う
 * ([AndroidTtsEngineFactory])。初期化、直列化、完了待ち、解放の状態管理は、Android に依存しない
 * [SpeechCoordinator] に任せる(JVM の単体テストで、競合を確認している)。
 */
internal class TtsRepositoryImpl(
    context: Context
) : TtsRepository {
    private val coordinator = SpeechCoordinator(AndroidTtsEngineFactory(context))

    override suspend fun initialize(): Result<Unit> = runSuspendCatching {
        coordinator.initialize()
    }

    override suspend fun speak(text: String): Result<Unit> = runSuspendCatching {
        coordinator.speak(text)
    }

    override fun release() {
        coordinator.release()
        Log.i(TAG, "TTS released")
    }

    /** CancellationException を握りつぶさずに、それ以外の例外を Result にする */
    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private companion object {
        const val TAG = "TtsRepository"
    }
}
