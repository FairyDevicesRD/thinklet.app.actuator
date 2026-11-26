package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.data.tts.UtteranceTracker
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.UUID

/**
 * TTSリポジトリの実装
 * Android標準の TextToSpeech を、Josee TTS(オフラインの日本語TTSエンジン)を指定して使う。
 * システムの既定のエンジンは変えない。
 *
 * - 初期化と再初期化は [initMutex] で直列化する(TextToSpeech が2つできないように)
 * - 読み上げは [speakMutex] で直列化し、自分の番になってから完了を待つ
 * - 完了は UtteranceProgressListener(binder スレッドから呼ばれる)で受け取り、[UtteranceTracker] で振り分ける
 */
internal class TtsRepositoryImpl(
    private val context: Context
) : TtsRepository {
    private val initMutex = Mutex()
    private val speakMutex = Mutex()
    private val tracker = UtteranceTracker()

    @Volatile
    private var tts: TextToSpeech? = null

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            utteranceId?.let(tracker::complete)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            utteranceId?.let { tracker.fail(it, "音声の合成または再生に失敗しました") }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            utteranceId?.let { tracker.fail(it, "音声の合成または再生に失敗しました(エラーコード: $errorCode)") }
        }

        // stop() で止められた発話には、onDone も onError も来ない
        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            utteranceId?.let { tracker.fail(it, "読み上げが中断されました") }
        }
    }

    override suspend fun initialize(): Result<Unit> = runSuspendCatching {
        ensureReady()
        Unit
    }

    override suspend fun speak(text: String): Result<Unit> = runSuspendCatching {
        speakMutex.withLock {
            speakOnce(text, canRetry = true)
        }
    }

    override fun release() {
        val engine = tts
        tts = null
        engine?.shutdown()
        tracker.failAll("TTSが解放されました")
        Log.i(TAG, "TTS released")
    }

    /**
     * 読み上げを依頼し、完了まで待つ
     * エンジンが死んでいて依頼が拒否されたとき(Josee の更新や再インストールの後など)は、
     * エンジンを作り直して、1回だけやり直す。
     */
    private suspend fun speakOnce(text: String, canRetry: Boolean) {
        val engine = ensureReady()
        val utteranceId = UUID.randomUUID().toString()
        // コールバックの取りこぼしを避けるため、speak() の前に登録する
        val done = tracker.register(utteranceId)

        val accepted = engine.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
        if (accepted != TextToSpeech.SUCCESS) {
            tracker.cancel(utteranceId)
            discard(engine)
            if (canRetry) {
                Log.w(TAG, "speak() was rejected; recreating the TTS engine and retrying once")
                return speakOnce(text, canRetry = false)
            }
            throw IllegalStateException("読み上げを依頼できませんでした。TTSエンジンの状態を確認してください")
        }

        try {
            withTimeout(SPEAK_TIMEOUT_MS) { done.await() }.getOrThrow()
        } catch (e: TimeoutCancellationException) {
            stopAndForget(engine, utteranceId)
            throw IllegalStateException("読み上げが${SPEAK_TIMEOUT_MS / 1000}秒以内に終わりませんでした")
        } catch (e: CancellationException) {
            // 呼び出し側がキャンセルした(クライアントの切断など)
            stopAndForget(engine, utteranceId)
            throw e
        }
    }

    private fun stopAndForget(engine: TextToSpeech, utteranceId: String) {
        tracker.cancel(utteranceId)
        engine.stop()
    }

    /** 初期化済みのエンジンを返す。まだなら、初期化する */
    private suspend fun ensureReady(): TextToSpeech = initMutex.withLock {
        tts ?: createEngine().also { tts = it }
    }

    /** 動かなくなったエンジンを捨てる(次の [ensureReady] で作り直される) */
    private suspend fun discard(engine: TextToSpeech) = initMutex.withLock {
        if (tts === engine) {
            tts = null
        }
        engine.shutdown()
    }

    private suspend fun createEngine(): TextToSpeech {
        // OnInitListener は、コンストラクタの中で同期的に呼ばれることがある。
        // リスナーの中では engine に触れず、結果を受け取るだけにする。
        val initStatus = CompletableDeferred<Int>()
        val engine = TextToSpeech(
            context.applicationContext,
            { status -> initStatus.complete(status) },
            JOSEE_ENGINE
        )

        val status = try {
            withTimeout(INIT_TIMEOUT_MS) { initStatus.await() }
        } catch (e: TimeoutCancellationException) {
            engine.shutdown()
            throw IllegalStateException("TTSエンジンの初期化が${INIT_TIMEOUT_MS / 1000}秒以内に終わりませんでした")
        } catch (e: CancellationException) {
            engine.shutdown()
            throw e
        }

        if (status != TextToSpeech.SUCCESS) {
            val message = unavailableMessage(engine)
            engine.shutdown()
            throw IllegalStateException(message)
        }

        val language = engine.setLanguage(Locale.JAPANESE)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Josee が未導入だと、端末の既定のエンジン(日本語に非対応のものが多い)に切り替わり、ここで失敗する
            val message = unavailableMessage(engine)
            engine.shutdown()
            throw IllegalStateException(message)
        }

        if (!isJoseeInstalled(engine)) {
            Log.w(TAG, "Josee TTS is not installed; using the device's default TTS engine")
        }

        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        engine.setOnUtteranceProgressListener(progressListener)
        Log.i(TAG, "TTS ready")
        return engine
    }

    private fun isJoseeInstalled(engine: TextToSpeech): Boolean =
        engine.engines.any { it.name == JOSEE_ENGINE }

    /** エンジンが使えないときの、利用者向けの説明 */
    private fun unavailableMessage(engine: TextToSpeech): String =
        if (isJoseeInstalled(engine)) {
            "TTSエンジン(Josee TTS)で日本語を使えません"
        } else {
            "日本語のTTSエンジンが見つかりません。Josee TTS($JOSEE_ENGINE)をインストールしてください"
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

        /** Josee TTS のエンジンのパッケージ名 */
        const val JOSEE_ENGINE = "ai.fd.josee.app.tts"

        /** エンジンの初期化を待つ上限(エンジンのサービスに接続できないと、通知が来ない) */
        const val INIT_TIMEOUT_MS = 10_000L

        /** 読み上げの完了を待つ上限(MCPクライアントのタイムアウトより短くする) */
        const val SPEAK_TIMEOUT_MS = 45_000L
    }
}
