package ai.fd.thinklet.app.actuator.data.mcp

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * コマンドを、**呼ばれた順に**、1つずつ実行するキュー
 *
 * Mutex で排他しても、別々に launch したコルーチンは、呼んだ順に Mutex を取れるとは限らない。 たとえば、サーバーの停止の直後に起動を呼ぶと、起動が先に Mutex
 * を取り、旧サーバーがポートを持ったまま bind に失敗する。そこで、各コマンドが、**直前のコマンドの完了を待ってから**実行する形にする (呼ばれた時点で、直前のジョブを覚えておく)。
 * - 直前のコマンドが、失敗やキャンセルで終わっても、次のコマンドは実行する
 * - コマンドが投げた例外(キャンセル以外)は、[onError] に渡す。スコープの例外ハンドラーに任せて、アプリを落とさない
 *
 * @param scope コマンドを実行するスコープ
 * @param onError コマンドが例外で終わったときの通知先
 */
internal class SerialCommandQueue(
    private val scope: CoroutineScope,
    private val onError: (Throwable) -> Unit = {},
) {
    private val lock = Any()
    private var tail: Job? = null

    /**
     * コマンドを、キューの最後に追加する
     *
     * @return 追加したコマンドのジョブ(待ちたいときや、キャンセルしたいときに使う)
     */
    fun submit(command: suspend () -> Unit): Job =
        synchronized(lock) {
            val previous = tail
            val job =
                scope.launch {
                    // 直前のコマンドが、成功・失敗・キャンセルのどれで終わっても、完了を待つ
                    previous?.join()
                    try {
                        command()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        onError(t)
                    }
                }
            tail = job
            job
        }
}
