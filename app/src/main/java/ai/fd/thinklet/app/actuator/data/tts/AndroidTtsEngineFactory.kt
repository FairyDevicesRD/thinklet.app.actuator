package ai.fd.thinklet.app.actuator.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android 標準の TextToSpeech で、読み上げエンジンを作る
 *
 * Josee TTS(オフラインの日本語・英語のエンジン。`ai.fd.josee.app.tts`)を指定して使う。システムの既定のエンジンは変えない。
 *
 * **Josee TTS が入っていないとき**は、Android が、端末の既定のエンジンに切り替える。
 * 既定のエンジンが日本語に対応していれば、そのエンジンで読み上げる(対応していなければ、導入を促すエラーにする)。
 * そのエンジンは、ネットワークを使って合成することがある。オフラインで動くのは、Josee を使うときだけ。 黙って切り替わらないよう、使うエンジンの名前を、警告のログに出す。
 */
internal class AndroidTtsEngineFactory(private val context: Context) : TtsEngineFactory {

    override suspend fun create(tracker: UtteranceTracker): TtsEngine {
        // OnInitListener は、コンストラクタの中で同期的に呼ばれることがある。
        // リスナーの中では engine に触れず、結果を受け取るだけにする。
        val initStatus = CompletableDeferred<Int>()
        val tts =
            TextToSpeech(
                context.applicationContext,
                { status -> initStatus.complete(status) },
                JOSEE_ENGINE,
            )

        val status =
            try {
                withTimeoutOrNull(INIT_TIMEOUT_MS) { initStatus.await() }
            } catch (e: CancellationException) {
                tts.shutdown()
                throw e
            }
        if (status == null) {
            tts.shutdown()
            throw IllegalStateException("TTSエンジンの初期化が${INIT_TIMEOUT_MS / 1000}秒以内に終わりませんでした")
        }

        if (status != TextToSpeech.SUCCESS) {
            val message =
                if (isJoseeInstalled(tts)) {
                    "TTSエンジン(Josee TTS)を初期化できませんでした"
                } else {
                    notInstalledMessage()
                }
            tts.shutdown()
            throw IllegalStateException(message)
        }

        val language = tts.setLanguage(Locale.JAPANESE)
        if (
            language == TextToSpeech.LANG_MISSING_DATA ||
                language == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            // Josee が未導入で、既定のエンジン(THINKLET では Pico など)が日本語に対応していないと、ここで失敗する
            val message =
                if (isJoseeInstalled(tts)) {
                    "TTSエンジン(Josee TTS)で日本語を使えません"
                } else {
                    notInstalledMessage()
                }
            tts.shutdown()
            throw IllegalStateException(message)
        }

        if (!isJoseeInstalled(tts)) {
            Log.w(
                TAG,
                "Josee TTS is not installed; using the device's default TTS engine (${tts.defaultEngine}). " +
                    "It may use the network. Install Josee TTS ($JOSEE_ENGINE) for offline speech.",
            )
        }

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        tts.setOnUtteranceProgressListener(ProgressListener(tracker))
        Log.i(TAG, "TTS ready")
        return AndroidTtsEngine(tts)
    }

    private fun isJoseeInstalled(tts: TextToSpeech): Boolean =
        tts.engines.any { it.name == JOSEE_ENGINE }

    /** Josee TTS が入っていないときの、利用者向けの説明 */
    private fun notInstalledMessage(): String =
        "日本語のTTSエンジンが見つかりません。Josee TTS($JOSEE_ENGINE)をインストールしてください"

    /** 読み上げの完了を [UtteranceTracker] に通知する(binder スレッドから呼ばれる) */
    private class ProgressListener(private val tracker: UtteranceTracker) :
        UtteranceProgressListener() {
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

    private class AndroidTtsEngine(private val tts: TextToSpeech) : TtsEngine {
        override fun speak(text: String, utteranceId: String): Boolean =
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId) == TextToSpeech.SUCCESS

        override fun stop() {
            tts.stop()
        }

        override fun shutdown() {
            tts.shutdown()
        }
    }

    private companion object {
        const val TAG = "TtsRepository"

        /** Josee TTS のエンジンのパッケージ名 */
        const val JOSEE_ENGINE = "ai.fd.josee.app.tts"

        /** エンジンの初期化を待つ上限(エンジンのサービスに接続できないと、通知が来ない) */
        const val INIT_TIMEOUT_MS = 10_000L
    }
}
