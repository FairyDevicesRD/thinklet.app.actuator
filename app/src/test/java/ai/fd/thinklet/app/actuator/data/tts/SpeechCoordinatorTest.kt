package ai.fd.thinklet.app.actuator.data.tts

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechCoordinatorTest {

    /** 偽のエンジン。依頼を記録し、完了は、テストが tracker に通知する */
    private class FakeEngine(var accept: Boolean) : TtsEngine {
        val spoken = mutableListOf<Pair<String, String>>() // テキストと、発話ID
        var stopCount = 0
        var isShutdown = false

        override fun speak(text: String, utteranceId: String): Boolean {
            if (!accept) return false
            spoken += text to utteranceId
            return true
        }

        override fun stop() {
            stopCount++
        }

        override fun shutdown() {
            isShutdown = true
        }
    }

    private class FakeFactory : TtsEngineFactory {
        lateinit var tracker: UtteranceTracker
        val engines = mutableListOf<FakeEngine>()

        /** 設定すると、create() をここで止める(初期化の途中を再現する) */
        var gate: CompletableDeferred<Unit>? = null
        var failWith: Throwable? = null

        /** 新しく作るエンジンが、依頼を受け付けるか(既定)。 */
        var acceptNewEngines = true

        /** 先頭から順に、作るエンジンごとの設定。使い切ったら、[acceptNewEngines] に従う */
        val acceptPlan = mutableListOf<Boolean>()

        override suspend fun create(tracker: UtteranceTracker): TtsEngine {
            this.tracker = tracker
            gate?.await()
            failWith?.let { throw it }
            val accept = if (acceptPlan.isNotEmpty()) acceptPlan.removeAt(0) else acceptNewEngines
            return FakeEngine(accept).also { engines += it }
        }
    }

    private fun TestScope.speakAsync(
        coordinator: SpeechCoordinator,
        text: String,
    ): Deferred<Result<Unit>> = async { runCatching { coordinator.speak(text) } }

    private fun complete(
        factory: FakeFactory,
        engine: FakeEngine,
        index: Int = engine.spoken.lastIndex,
    ) {
        factory.tracker.complete(engine.spoken[index].second)
    }

    private fun Result<Unit>.message() = exceptionOrNull()?.message.orEmpty()

    // --- 基本 ---

    @Test
    fun `読み上げは、完了の通知まで待つ`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val job = speakAsync(coordinator, "こんにちは")
        runCurrent()

        val engine = factory.engines.single()
        assertEquals("こんにちは", engine.spoken.single().first)
        assertFalse("完了の通知の前に、戻ってきた", job.isCompleted)

        complete(factory, engine)
        runCurrent()
        assertTrue(job.await().isSuccess)
    }

    @Test
    fun `失敗の通知は、理由つきの失敗になる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val job = speakAsync(coordinator, "こんにちは")
        runCurrent()
        factory.tracker.fail(factory.engines.single().spoken.single().second, "合成に失敗しました")
        runCurrent()

        assertEquals("合成に失敗しました", job.await().message())
    }

    @Test
    fun `完了しないときは、上限で失敗にして、読み上げを止める`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory, speakTimeoutMillis = 45_000)

        val job = speakAsync(coordinator, "こんにちは")
        runCurrent()
        advanceTimeBy(45_001)
        runCurrent()

        assertTrue(job.await().message().contains("45秒"))
        assertEquals(1, factory.engines.single().stopCount)
    }

    @Test
    fun `上限で失敗した後も、次の読み上げはできる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory, speakTimeoutMillis = 1000)

        val first = speakAsync(coordinator, "一つ目")
        runCurrent()
        advanceTimeBy(1001)
        runCurrent()
        assertTrue(first.await().isFailure)

        val second = speakAsync(coordinator, "二つ目")
        runCurrent()
        val engine = factory.engines.single()
        complete(factory, engine)
        runCurrent()

        assertTrue(second.await().isSuccess)
        assertEquals(listOf("一つ目", "二つ目"), engine.spoken.map { it.first })
    }

    // --- 初期化 ---

    @Test
    fun `同時に初期化と読み上げを呼んでも、エンジンは1つだけ作る`() = runTest {
        val factory = FakeFactory().apply { gate = CompletableDeferred() }
        val coordinator = SpeechCoordinator(factory)

        val init1 = async { runCatching { coordinator.initialize() } }
        val init2 = async { runCatching { coordinator.initialize() } }
        val speak = speakAsync(coordinator, "こんにちは")
        runCurrent()
        factory.gate!!.complete(Unit)
        runCurrent()
        complete(factory, factory.engines.single())
        runCurrent()

        assertTrue(init1.await().isSuccess && init2.await().isSuccess && speak.await().isSuccess)
        assertEquals(1, factory.engines.size)
    }

    @Test
    fun `初期化に失敗したら理由つきで失敗にし、次の呼び出しで、やり直せる`() = runTest {
        val factory =
            FakeFactory().apply { failWith = IllegalStateException("Josee TTSをインストールしてください") }
        val coordinator = SpeechCoordinator(factory)

        val failed = speakAsync(coordinator, "こんにちは")
        runCurrent()
        assertEquals("Josee TTSをインストールしてください", failed.await().message())

        factory.failWith = null
        val retry = speakAsync(coordinator, "こんにちは")
        runCurrent()
        complete(factory, factory.engines.single())
        runCurrent()

        assertTrue(retry.await().isSuccess)
    }

    // --- 待ち行列 ---

    @Test
    fun `同時に呼ばれたら、順番に読み上げる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val first = speakAsync(coordinator, "一つ目")
        val second = speakAsync(coordinator, "二つ目")
        runCurrent()
        val engine = factory.engines.single()
        assertEquals("先に依頼されるのは、一つ目だけ", listOf("一つ目"), engine.spoken.map { it.first })

        complete(factory, engine, 0)
        runCurrent()
        assertEquals(listOf("一つ目", "二つ目"), engine.spoken.map { it.first })
        complete(factory, engine, 1)
        runCurrent()

        assertTrue(first.await().isSuccess && second.await().isSuccess)
    }

    @Test
    fun `前の読み上げを待つ時間が上限を超えたら、失敗にする(クライアントのタイムアウトを超えない)`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory, queueTimeoutMillis = 10_000)

        val first = speakAsync(coordinator, "一つ目") // 完了しない
        runCurrent()
        val second = speakAsync(coordinator, "二つ目")
        runCurrent()
        advanceTimeBy(10_001)
        runCurrent()

        assertTrue(second.await().message().contains("10秒"))
        val engine = factory.engines.single()
        assertEquals("二つ目は、エンジンに依頼されていない", listOf("一つ目"), engine.spoken.map { it.first })
        assertFalse(first.isCompleted)
    }

    @Test
    fun `待ち時間で諦めた後も、ロックは残らず、前の読み上げが終われば、次の読み上げができる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory, queueTimeoutMillis = 10_000)

        val first = speakAsync(coordinator, "一つ目")
        runCurrent()
        val second = speakAsync(coordinator, "二つ目")
        runCurrent()
        advanceTimeBy(10_001)
        runCurrent()
        assertTrue(second.await().isFailure)

        val engine = factory.engines.single()
        complete(factory, engine, 0)
        runCurrent()
        assertTrue(first.await().isSuccess)

        val third = speakAsync(coordinator, "三つ目")
        runCurrent()
        complete(factory, engine)
        runCurrent()
        assertTrue("三つ目が、ブロックされた(ロックがリークしている)", third.await().isSuccess)
    }

    @Test
    fun `呼び出し側がキャンセルしたら、読み上げを止めて、次の読み上げはできる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val first = speakAsync(coordinator, "一つ目")
        runCurrent()
        first.cancel()
        runCurrent()
        val engine = factory.engines.single()
        assertEquals(1, engine.stopCount)

        val second = speakAsync(coordinator, "二つ目")
        runCurrent()
        complete(factory, engine)
        runCurrent()
        assertTrue(second.await().isSuccess)
    }

    // --- 解放(release) ---

    @Test
    fun `解放すると、読み上げ中の要求も、待ち行列の要求も、失敗にする`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val speaking = speakAsync(coordinator, "読み上げ中")
        runCurrent()
        val queued = speakAsync(coordinator, "待ち行列")
        runCurrent()

        coordinator.release()
        runCurrent()

        assertTrue(speaking.await().message().contains("解放"))
        assertTrue(queued.await().message().contains("解放"))
    }

    @Test
    fun `解放より前に入った要求は、ロックを取れた後でも、話し始めない`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val speaking = speakAsync(coordinator, "読み上げ中")
        runCurrent()
        val queued = speakAsync(coordinator, "待ち行列")
        runCurrent()
        coordinator.release()
        advanceUntilIdle()

        assertTrue(speaking.await().isFailure)
        assertTrue(queued.await().isFailure)
        // 待ち行列にいた要求が、解放の後で、新しいエンジンを作って話し始めてはいけない
        assertEquals("エンジンは、最初の1つだけ", 1, factory.engines.size)
        assertEquals(listOf("読み上げ中"), factory.engines.single().spoken.map { it.first })
        assertTrue("解放されたエンジンが、残っている", factory.engines.single().isShutdown)
    }

    @Test
    fun `解放の後に入った要求は、エンジンを作り直して、話せる`() = runTest {
        val factory = FakeFactory()
        val coordinator = SpeechCoordinator(factory)

        val first = speakAsync(coordinator, "解放の前")
        runCurrent()
        complete(factory, factory.engines.single())
        runCurrent()
        assertTrue(first.await().isSuccess)

        coordinator.release()
        assertTrue(factory.engines[0].isShutdown)

        val second = speakAsync(coordinator, "解放の後")
        runCurrent()
        assertEquals("エンジンが作り直される", 2, factory.engines.size)
        complete(factory, factory.engines[1])
        runCurrent()

        assertTrue(second.await().isSuccess)
        assertEquals(listOf("解放の後"), factory.engines[1].spoken.map { it.first })
    }

    @Test
    fun `初期化の途中で解放されたら、作ったエンジンは残さず、要求は失敗にする`() = runTest {
        val factory = FakeFactory().apply { gate = CompletableDeferred() }
        val coordinator = SpeechCoordinator(factory)

        val job = speakAsync(coordinator, "こんにちは")
        runCurrent() // create() の途中で止まっている
        assertTrue(factory.engines.isEmpty())

        coordinator.release() // 初期化の途中で、解放
        factory.gate!!.complete(Unit)
        runCurrent()

        assertTrue(job.await().message().contains("解放"))
        val created = factory.engines.single()
        assertTrue("解放後に作られたエンジンが、shutdown されていない", created.isShutdown)
        assertTrue(created.spoken.isEmpty())
    }

    @Test
    fun `初期化の途中の解放の後でも、新しい要求は、新しいエンジンで話せる`() = runTest {
        val factory = FakeFactory().apply { gate = CompletableDeferred() }
        val coordinator = SpeechCoordinator(factory)

        val stale = speakAsync(coordinator, "古い要求")
        runCurrent()
        coordinator.release()
        factory.gate!!.complete(Unit)
        runCurrent()
        assertTrue(stale.await().isFailure)

        val fresh = speakAsync(coordinator, "新しい要求")
        runCurrent()
        val engine = factory.engines.last()
        assertEquals(listOf("新しい要求"), engine.spoken.map { it.first })
        assertFalse(engine.isShutdown)
        complete(factory, engine)
        runCurrent()

        assertTrue(fresh.await().isSuccess)
    }

    @Test
    fun `解放を、何度呼んでも、エンジンがなくても、問題ない`() = runTest {
        val coordinator = SpeechCoordinator(FakeFactory())

        coordinator.release()
        coordinator.release()
    }

    // --- 再試行 ---

    @Test
    fun `依頼が拒否されたら、エンジンを捨てて作り直し、1回だけやり直す`() = runTest {
        // 最初のエンジンは拒否し、作り直したエンジンは受け付ける
        val factory = FakeFactory().apply { acceptPlan += false }
        val coordinator = SpeechCoordinator(factory)

        val first = speakAsync(coordinator, "一回目")
        runCurrent()
        // 作り直しは、同じ呼び出しの中で起きる
        assertEquals(2, factory.engines.size)
        assertTrue("拒否されたエンジンが、shutdown されていない", factory.engines[0].isShutdown)
        assertEquals(listOf("一回目"), factory.engines[1].spoken.map { it.first })

        complete(factory, factory.engines[1])
        runCurrent()
        assertTrue(first.await().isSuccess)
    }

    @Test
    fun `作り直したエンジンにも拒否されたら、失敗にする(再試行は1回だけ)`() = runTest {
        val factory = FakeFactory().apply { acceptNewEngines = false }
        val coordinator = SpeechCoordinator(factory)

        val job = speakAsync(coordinator, "こんにちは")
        advanceUntilIdle()

        assertTrue(job.await().message().contains("依頼できませんでした"))
        assertEquals("元のエンジンと、作り直した1つだけ", 2, factory.engines.size)
        assertTrue(factory.engines.all { it.isShutdown || it === factory.engines.last() })
    }

    @Test
    fun `再試行の途中で解放されたら、再試行しない`() = runTest {
        val factory = FakeFactory().apply { acceptNewEngines = false }
        val coordinator = SpeechCoordinator(factory)

        val job = speakAsync(coordinator, "こんにちは")
        runCurrent()
        // 拒否 → 破棄 → 作り直し の途中でも、解放の後に入った要求ではないので、失敗にする
        coordinator.release()
        advanceUntilIdle()

        assertNotNull(job.await().exceptionOrNull())
    }
}
