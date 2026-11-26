package ai.fd.thinklet.app.actuator.data.tts

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred

/**
 * 発話の完了を、発話IDごとに追跡するクラス
 *
 * TextToSpeech のコールバック(onDone / onError / onStop)は binder スレッドから呼ばれる。発話を依頼した側は [register]
 * で待ち受けを作り、コールバック側が [complete] / [fail] で結果を通知する。 Android に依存しないので、JVM の単体テストができる。
 */
internal class UtteranceTracker {
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Result<Unit>>>()

    /** 待機中の発話の数 */
    val pendingCount: Int
        get() = pending.size

    /**
     * 発話の待ち受けを登録する
     *
     * 発話を依頼する(TextToSpeech.speak を呼ぶ)前に呼ぶこと。呼んだ後だと、完了の通知を取りこぼす
     */
    fun register(id: String): CompletableDeferred<Result<Unit>> {
        val deferred = CompletableDeferred<Result<Unit>>()
        pending[id] = deferred
        return deferred
    }

    /** 発話が正常に完了した(onDone) */
    fun complete(id: String) {
        pending.remove(id)?.complete(Result.success(Unit))
    }

    /** 発話が失敗した、または途中で止められた(onError / onStop) */
    fun fail(id: String, reason: String) {
        pending.remove(id)?.complete(Result.failure(IllegalStateException(reason)))
    }

    /** 待ち受けを取り消す。タイムアウトやキャンセルのとき、以降の通知を無視するために使う */
    fun cancel(id: String) {
        pending.remove(id)
    }

    /** 待っている発話をすべて失敗にする。TTS の解放や作り直しのときに使う */
    fun failAll(reason: String) {
        val ids = pending.keys.toList()
        ids.forEach { fail(it, reason) }
    }
}
