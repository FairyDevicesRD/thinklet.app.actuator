package ai.fd.thinklet.app.actuator.data.tts

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MutexExtensionsTest {

    private class TimedOut : RuntimeException()

    private fun timedOut(): Nothing = throw TimedOut()

    @Test
    fun `空いているときは、処理を実行して、終わったら解放する`() = runTest {
        val mutex = Mutex()
        var ran = false

        val result =
            mutex.withLockOrTimeout(1000, ::timedOut) {
                assertTrue(mutex.isLocked)
                ran = true
                "結果"
            }

        assertEquals("結果", result)
        assertTrue(ran)
        assertFalse("処理の後も、ロックが残っている", mutex.isLocked)
    }

    @Test
    fun `処理が例外を投げても、解放する`() = runTest {
        val mutex = Mutex()

        val error =
            runCatching {
                    mutex.withLockOrTimeout(1000, ::timedOut) { throw IllegalStateException("失敗") }
                }
                .exceptionOrNull()

        assertEquals("失敗", error?.message)
        assertFalse(mutex.isLocked)
    }

    @Test
    fun `上限までに取れなければ、onTimeout を呼び、処理は実行しない`() = runTest {
        val mutex = Mutex()
        mutex.lock() // 別の誰かが持っている
        var ran = false

        val result = async {
            runCatching { mutex.withLockOrTimeout(1000, ::timedOut) { ran = true } }
        }
        advanceTimeBy(1001)
        runCurrent()

        assertTrue(result.await().exceptionOrNull() is TimedOut)
        assertFalse(ran)
    }

    @Test
    fun `上限で諦めた後に、持っていた人が解放すると、ロックは誰でも取れる(リークしない)`() = runTest {
        val mutex = Mutex()
        mutex.lock()

        val result = async { runCatching { mutex.withLockOrTimeout(1000, ::timedOut) {} } }
        advanceTimeBy(1001)
        runCurrent()
        assertTrue(result.await().exceptionOrNull() is TimedOut)

        mutex.unlock() // 持っていた人が解放
        assertTrue("諦めた呼び出しが、ロックを持ったままになっている", mutex.tryLock())
    }

    @Test
    fun `待っている途中でキャンセルされても、ロックは残らない`() = runTest {
        val mutex = Mutex()
        mutex.lock()

        val job = launch { runCatching { mutex.withLockOrTimeout(10_000, ::timedOut) {} } }
        runCurrent()
        job.cancel()
        advanceUntilIdle()

        mutex.unlock()
        assertTrue(mutex.tryLock())
    }

    @Test
    fun `処理の実行中にキャンセルされても、ロックは残らない`() = runTest {
        val mutex = Mutex()

        val job = launch {
            runCatching { mutex.withLockOrTimeout(1000, ::timedOut) { delay(10_000) } }
        }
        runCurrent()
        assertTrue(mutex.isLocked)
        job.cancel()
        advanceUntilIdle()

        assertFalse(mutex.isLocked)
    }

    /**
     * ロックの取得が、タイムアウトと同時に完了するときの競合
     *
     * (公式ガイドにあるとおり、タイムアウトはブロックの終わりの直前でも起きうる)。取得に 5 ミリ秒かかる Mutex で、上限を 1〜10 ミリ秒に変えて、境界(5
     * ミリ秒)を含めて確かめる。どの場合も、「処理を実行したなら、終わった後に解放されている」「諦めたなら、ロックは残っていない」こと。
     */
    @Test
    fun `取得とタイムアウトが同時でも、ロックは残らない(境界を含めて)`() = runTest {
        for (timeout in 1L..10L) {
            val real = Mutex()
            val slow = SlowMutex(real, acquireMillis = 5)
            var ran = false
            var gaveUp = false

            val job = async {
                runCatching {
                    slow.withLockOrTimeout(
                        timeout,
                        {
                            gaveUp = true
                            throw TimedOut()
                        },
                    ) {
                        ran = true
                    }
                }
            }
            advanceUntilIdle()
            val error = job.await().exceptionOrNull()

            assertTrue("timeout=$timeout: 予期しない例外 $error", error == null || error is TimedOut)
            assertTrue("timeout=$timeout: 実行と諦めが、同時に起きた", ran != gaveUp)
            assertFalse("timeout=$timeout: ロックが残っている", real.isLocked)
        }
    }

    /** lock() に時間がかかる Mutex(取得の完了とタイムアウトを、同じ時刻に重ねるため) */
    private class SlowMutex(private val real: Mutex, private val acquireMillis: Long) :
        Mutex by real {
        override suspend fun lock(owner: Any?) {
            delay(acquireMillis)
            real.lock(owner)
        }
    }

    /**
     * ロックを取った直後に、待っているブロックがキャンセルされる Mutex
     *
     * (レビューで指摘された競合: タイムアウトは非同期で、ロックを取った直後にも起きうる)。 lock()
     * は、取得した状態で、正常に戻る。ブロックの終わりで、CancellationException になる。
     */
    private class CancelAfterAcquireMutex(private val real: Mutex) : Mutex by real {
        override suspend fun lock(owner: Any?) {
            real.lock(owner)
            currentCoroutineContext().job.cancel(CancellationException("取得の直後のキャンセル"))
        }
    }

    @Test
    fun `ロックを取った直後にブロックがキャンセルされても、ロックは残らない(レビューの指摘の再現)`() = runTest {
        val real = Mutex()
        var ran = false

        val error =
            runCatching {
                    CancelAfterAcquireMutex(real).withLockOrTimeout(1000, ::timedOut) { ran = true }
                }
                .exceptionOrNull()

        assertTrue("CancellationException を期待したが $error", error is CancellationException)
        assertFalse("キャンセルされたのに、処理が実行された", ran)
        assertFalse("ロックを取った直後のキャンセルで、ロックが残った(以後、誰もロックを取れない)", real.isLocked)
    }

    @Test
    fun `CancellationException は握りつぶさない`() = runTest {
        val mutex = Mutex()

        val error =
            runCatching {
                    mutex.withLockOrTimeout(1000, ::timedOut) {
                        throw CancellationException("キャンセル")
                    }
                }
                .exceptionOrNull()

        assertTrue(error is CancellationException)
        assertFalse(mutex.isLocked)
    }
}
