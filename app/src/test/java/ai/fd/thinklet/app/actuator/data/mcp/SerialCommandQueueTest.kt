package ai.fd.thinklet.app.actuator.data.mcp

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SerialCommandQueueTest {

    @Test
    fun `呼んだ順に実行する(後のコマンドが、短くても追い越さない)`() = runTest {
        val queue = SerialCommandQueue(this)
        val log = mutableListOf<String>()

        queue.submit {
            delay(100)
            log += "A"
        }
        queue.submit {
            delay(1)
            log += "B"
        }
        queue.submit { log += "C" }
        advanceUntilIdle()

        assertEquals(listOf("A", "B", "C"), log)
    }

    @Test
    fun `同時には、1つのコマンドしか実行しない`() = runTest {
        val queue = SerialCommandQueue(this)
        var running = 0
        var maxRunning = 0

        repeat(5) {
            queue.submit {
                running++
                maxRunning = maxOf(maxRunning, running)
                delay(10)
                running--
            }
        }
        advanceUntilIdle()

        assertEquals(1, maxRunning)
    }

    @Test
    fun `停止の直後の起動は、停止が終わってから始まる(同じポートを取り合わない)`() = runTest {
        val queue = SerialCommandQueue(this)
        var portInUse = false
        var startFailedBecausePortInUse = false

        // 停止: ポートを手放すまで、時間がかかる
        portInUse = true
        queue.submit {
            delay(2000)
            portInUse = false
        }
        // 起動: 停止の直後に呼ばれる
        queue.submit { if (portInUse) startFailedBecausePortInUse = true }
        advanceUntilIdle()

        assertTrue("停止が終わる前に、起動が始まった", !startFailedBecausePortInUse)
    }

    @Test
    fun `コマンドが失敗しても、次のコマンドは実行する(失敗は onError に渡す)`() = runTest {
        val errors = mutableListOf<Throwable>()
        val queue = SerialCommandQueue(this, onError = { errors += it })
        val log = mutableListOf<String>()

        queue.submit { throw IllegalStateException("失敗") }
        queue.submit { log += "B" }
        advanceUntilIdle()

        assertEquals(listOf("B"), log)
        assertEquals(1, errors.size)
        assertEquals("失敗", errors.single().message)
    }

    @Test
    fun `コマンドがキャンセルされても、次のコマンドは実行する(onError には渡さない)`() = runTest {
        val errors = mutableListOf<Throwable>()
        val queue = SerialCommandQueue(this, onError = { errors += it })
        val log = mutableListOf<String>()

        val first =
            queue.submit {
                delay(1000)
                log += "A"
            }
        queue.submit { log += "B" }
        first.cancel()
        advanceUntilIdle()

        assertEquals(listOf("B"), log)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `何もないときに呼べば、すぐに実行する`() = runTest {
        val queue = SerialCommandQueue(this)
        var ran = false

        queue.submit { ran = true }
        advanceUntilIdle()

        assertTrue(ran)
    }
}
