package ai.fd.thinklet.app.actuator.data.tts

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 読み上げの状態管理(初期化、直列化、完了待ち、解放)
 *
 * Android に依存しないので、偽のエンジンで、競合を JVM の単体テストで確認できる。
 * - 初期化は [initMutex] で直列化する(エンジンが2つ作られないように)
 * - 読み上げは [speakMutex] で直列化し、前の読み上げを待つ時間に上限を設ける
 * - [release]
 *   の回数(世代)を数える。**要求が入った時点の世代**を覚え、ロックを取った後、初期化の前、再試行の前に確かめる。解放より前に入った要求は、待ち行列で待っていても、解放の後には話し始めない
 * - 世代の確認と、エンジンの公開は、[release] の世代の更新と、エンジンの切り離しと、同じロック([stateLock])の中で行う。確認と公開の間に [release]
 *   が割り込んで、解放されないエンジンが残ることはない。エンジンの shutdown は、ロックの外で行う
 *
 * @param factory エンジンを作る
 * @param queueTimeoutMillis 前の読み上げが終わるのを待つ上限。これと [speakTimeoutMillis] の合計が、
 *   MCPクライアントのタイムアウト(60秒など)を超えないようにする
 * @param speakTimeoutMillis 読み上げの完了を待つ上限
 */
internal class SpeechCoordinator(
    private val factory: TtsEngineFactory,
    private val queueTimeoutMillis: Long = DEFAULT_QUEUE_TIMEOUT_MILLIS,
    private val speakTimeoutMillis: Long = DEFAULT_SPEAK_TIMEOUT_MILLIS,
) {
    private val tracker = UtteranceTracker()
    private val initMutex = Mutex()
    private val speakMutex = Mutex()

    // 短い区間(確認と代入だけ)を守る。中断する処理は、この中で行わない
    private val stateLock = Any()
    private var engine: TtsEngine? = null
    private var releaseCount = 0

    /** エンジンを初期化する(事前準備)。すでに初期化済みなら、何もしない */
    suspend fun initialize() {
        ensureReady(currentReleaseCount())
    }

    /** テキストを読み上げ、終わるまで待つ。同時に呼ばれたら、順番に読み上げる */
    suspend fun speak(text: String) {
        val requestReleaseCount = currentReleaseCount()
        speakMutex.withLockOrTimeout(
            timeoutMillis = queueTimeoutMillis,
            onTimeout = {
                throw IllegalStateException(
                    "ほかの読み上げが終わるのを${queueTimeoutMillis / 1000}秒待ちましたが、始められませんでした"
                )
            },
        ) {
            speakOnce(text, requestReleaseCount, canRetry = true)
        }
    }

    /**
     * エンジンを解放する
     *
     * 待っている読み上げ(読み上げ中のもの、待ち行列にいるもの)は、すべて失敗になる。解放の後に入った要求は、エンジンを作り直して、話せる。
     */
    fun release() {
        val detached =
            synchronized(stateLock) {
                releaseCount++
                val current = engine
                engine = null
                current
            }
        detached?.shutdown()
        tracker.failAll(RELEASED_MESSAGE)
    }

    private fun currentReleaseCount(): Int = synchronized(stateLock) { releaseCount }

    private suspend fun speakOnce(text: String, requestReleaseCount: Int, canRetry: Boolean) {
        val engine = ensureReady(requestReleaseCount)
        val utteranceId = UUID.randomUUID().toString()
        // コールバックの取りこぼしを避けるため、speak() の前に登録する
        val done = tracker.register(utteranceId)

        if (!engine.speak(text, utteranceId)) {
            tracker.cancel(utteranceId)
            // エンジンが死んでいる(Josee の更新や再インストールの後など)。捨てて、作り直す
            discard(engine)
            if (canRetry) {
                return speakOnce(text, requestReleaseCount, canRetry = false)
            }
            throw IllegalStateException("読み上げを依頼できませんでした。TTSエンジンの状態を確認してください")
        }

        // 外側のタイムアウトと区別できるよう、withTimeout ではなく withTimeoutOrNull で待つ
        val result =
            try {
                withTimeoutOrNull(speakTimeoutMillis) { done.await() }
            } catch (e: CancellationException) {
                // 呼び出し側がキャンセルした(クライアントの切断など)
                stopAndForget(engine, utteranceId)
                throw e
            }
        if (result == null) {
            stopAndForget(engine, utteranceId)
            throw IllegalStateException("読み上げが${speakTimeoutMillis / 1000}秒以内に終わりませんでした")
        }
        result.getOrThrow()
    }

    private fun stopAndForget(engine: TtsEngine, utteranceId: String) {
        tracker.cancel(utteranceId)
        engine.stop()
    }

    /**
     * 初期化済みのエンジンを返す。まだなら、作る
     *
     * 要求が入った後に [release] されていたら、失敗にする。
     */
    private suspend fun ensureReady(requestReleaseCount: Int): TtsEngine =
        initMutex.withLock {
            existingEngine(requestReleaseCount)?.let {
                return@withLock it
            }

            val created = factory.create(tracker)

            val published =
                synchronized(stateLock) {
                    if (releaseCount == requestReleaseCount) {
                        engine = created
                        true
                    } else {
                        false
                    }
                }
            if (!published) {
                // 初期化の途中で release() された。作ったエンジンは残さない
                created.shutdown()
                throw IllegalStateException(RELEASED_MESSAGE)
            }
            created
        }

    /** 作り済みのエンジンを返す。要求の後に [release] されていたら、失敗にする */
    private fun existingEngine(requestReleaseCount: Int): TtsEngine? =
        synchronized(stateLock) {
            if (releaseCount != requestReleaseCount) {
                throw IllegalStateException(RELEASED_MESSAGE)
            }
            engine
        }

    /** 動かなくなったエンジンを捨てる(次の [ensureReady] で作り直される) */
    private fun discard(discarded: TtsEngine) {
        synchronized(stateLock) {
            if (engine === discarded) {
                engine = null
            }
        }
        discarded.shutdown()
    }

    companion object {
        const val DEFAULT_QUEUE_TIMEOUT_MILLIS = 10_000L
        const val DEFAULT_SPEAK_TIMEOUT_MILLIS = 45_000L
        const val RELEASED_MESSAGE = "TTSが解放されました"
    }
}
