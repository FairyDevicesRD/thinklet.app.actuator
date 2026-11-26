package ai.fd.thinklet.app.actuator.data.tts

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UtteranceTrackerTest {

    private val tracker = UtteranceTracker()

    @Test
    fun `完了を通知すると待っている側が成功で再開する`() = runTest {
        val deferred = tracker.register("a")

        tracker.complete("a")

        assertTrue(deferred.await().isSuccess)
    }

    @Test
    fun `エラーを通知すると失敗で再開し、理由が残る`() = runTest {
        val deferred = tracker.register("a")

        tracker.fail("a", "合成に失敗しました")

        val result = deferred.await()
        assertTrue(result.isFailure)
        assertEquals("合成に失敗しました", result.exceptionOrNull()?.message)
    }

    @Test
    fun `登録していないIDへの通知は無視される`() {
        tracker.complete("unknown")
        tracker.fail("unknown", "x")
    }

    @Test
    fun `同じIDへの二重の通知は最初のものだけが有効`() = runTest {
        val deferred = tracker.register("a")

        tracker.complete("a")
        tracker.fail("a", "後からのエラー")

        assertTrue(deferred.await().isSuccess)
    }

    @Test
    fun `複数の発話をIDごとに振り分ける`() = runTest {
        val first = tracker.register("a")
        val second = tracker.register("b")

        tracker.fail("b", "エラー")
        tracker.complete("a")

        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isFailure)
    }

    @Test
    fun `取り消すと以降の通知は無視され、待機中の数が減る`() {
        val deferred = tracker.register("a")

        tracker.cancel("a")
        tracker.complete("a")

        assertFalse(deferred.isCompleted)
        assertEquals(0, tracker.pendingCount)
    }

    @Test
    fun `failAllは待っている発話をすべて失敗にする`() = runTest {
        val first = tracker.register("a")
        val second = tracker.register("b")

        tracker.failAll("解放されました")

        assertEquals("解放されました", first.await().exceptionOrNull()?.message)
        assertEquals("解放されました", second.await().exceptionOrNull()?.message)
        assertEquals(0, tracker.pendingCount)
    }

    @Test
    fun `完了した発話は待機中の数から外れる`() {
        tracker.register("a")
        tracker.register("b")
        assertEquals(2, tracker.pendingCount)

        tracker.complete("a")

        assertEquals(1, tracker.pendingCount)
    }
}
