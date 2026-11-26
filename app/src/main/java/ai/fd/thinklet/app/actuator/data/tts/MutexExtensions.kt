package ai.fd.thinklet.app.actuator.data.tts

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 制限時間つきでロックを取り、[action] を実行して、必ず解放する
 *
 * `withTimeoutOrNull { lock(); true } ?: false` のように、結果で取得の成否を判断すると、
 * ロックを取った直後にタイムアウトが重なったとき、結果が捨てられて「取れなかった」と誤認し、
 * 解放しないまま例外にしてしまう(以後、そのロックを誰も取れなくなる)。
 * タイムアウトは非同期で、ブロックの終わりの直前でも起きうるため。
 * そこで、**取得の事実は、`lock()` の直後に(中断なしで)記録**し、その記録で解放を判断する。
 *
 * @param timeoutMillis ロックを待つ上限
 * @param onTimeout 上限までにロックを取れなかったときに呼ぶ(例外を投げる)
 * @param action ロックを持っている間に実行する処理
 */
internal suspend fun <T> Mutex.withLockOrTimeout(
    timeoutMillis: Long,
    onTimeout: () -> Nothing,
    action: suspend () -> T
): T {
    var held = false
    try {
        withTimeoutOrNull(timeoutMillis) {
            lock()
            // lock() から戻った直後。ここまでは中断しないので、キャンセルは割り込めない
            held = true
        }
    } catch (e: Throwable) {
        // 呼び出し側のキャンセルなどで、ブロックの終わりで例外になった。取っていたなら、解放する
        if (held) unlock()
        throw e
    }
    if (!held) onTimeout()

    try {
        return action()
    } finally {
        unlock()
    }
}
