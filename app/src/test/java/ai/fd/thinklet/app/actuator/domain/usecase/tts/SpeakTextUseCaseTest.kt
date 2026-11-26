package ai.fd.thinklet.app.actuator.domain.usecase.tts

import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeakTextUseCaseTest {

    private class FakeTtsRepository(
        private val result: Result<Unit> = Result.success(Unit)
    ) : TtsRepository {
        val spoken = mutableListOf<String>()
        override suspend fun initialize(): Result<Unit> = Result.success(Unit)
        override suspend fun speak(text: String): Result<Unit> {
            spoken += text
            return result
        }
        override fun release() = Unit
    }

    @Test
    fun `通常のテキストはRepositoryに渡される`() = runTest {
        val repository = FakeTtsRepository()

        val result = SpeakTextUseCase(repository)("こんにちは")

        assertTrue(result.isSuccess)
        assertEquals(listOf("こんにちは"), repository.spoken)
    }

    @Test
    fun `空文字と空白だけのテキストは失敗し、Repositoryを呼ばない`() = runTest {
        val repository = FakeTtsRepository()

        assertTrue(SpeakTextUseCase(repository)("").isFailure)
        assertTrue(SpeakTextUseCase(repository)("   \n").isFailure)
        assertTrue(repository.spoken.isEmpty())
    }

    @Test
    fun `上限ちょうどの長さは受け付ける`() = runTest {
        val repository = FakeTtsRepository()
        val text = "あ".repeat(SpeakTextUseCase.MAX_TEXT_LENGTH)

        assertTrue(SpeakTextUseCase(repository)(text).isSuccess)
    }

    @Test
    fun `上限を超えるテキストは失敗し、Repositoryを呼ばない`() = runTest {
        val repository = FakeTtsRepository()
        val text = "あ".repeat(SpeakTextUseCase.MAX_TEXT_LENGTH + 1)

        val result = SpeakTextUseCase(repository)(text)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(repository.spoken.isEmpty())
    }

    @Test
    fun `Repositoryの失敗はそのまま伝わる`() = runTest {
        val repository = FakeTtsRepository(Result.failure(IllegalStateException("Josee TTSがありません")))

        val result = SpeakTextUseCase(repository)("こんにちは")

        assertEquals("Josee TTSがありません", result.exceptionOrNull()?.message)
    }
}
