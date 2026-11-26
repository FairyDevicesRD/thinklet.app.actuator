package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 設定ファイルの読み込み(置き場所の検査を含む)のテスト
 *
 * 「設定なし(認証なし)」になるのは、置き場所が使えて、そこにファイルが無いときだけ。
 * 置き場所を使えないときは、認証を意図した設定が読めていないだけかもしれないので、起動させない(Invalid)。
 */
class ConfigRepositoryImplTest {

    @get:Rule val temporaryFolder = TemporaryFolder()

    private val validToken = "test-token-for-unit-tests-only"

    private fun repository(directory: () -> File?) = ConfigRepositoryImpl(directory)

    private fun writeConfig(text: String): File {
        val file = File(temporaryFolder.root, ConfigRepositoryImpl.FILE_NAME)
        file.writeText(text)
        return file
    }

    @Test
    fun `置き場所が使えて、ファイルが無いときは、未設定として扱う`() {
        val result = repository { temporaryFolder.root }.load()

        assertEquals(ConfigLoadResult.NotFound, result)
    }

    @Test
    fun `ファイルがあれば内容を読み込む`() {
        writeConfig("""{"authToken": "$validToken"}""")

        val result = repository { temporaryFolder.root }.load()

        assertEquals(validToken, (result as ConfigLoadResult.Loaded).config.authToken)
    }

    @Test
    fun `空のファイルは不正になる`() {
        writeConfig("")

        assertTrue(repository { temporaryFolder.root }.load() is ConfigLoadResult.Invalid)
    }

    @Test
    fun `UTF-8のBOM付きでも読める`() {
        val file = File(temporaryFolder.root, ConfigRepositoryImpl.FILE_NAME)
        file.writeBytes(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                """{"authToken": "$validToken"}""".toByteArray()
        )

        assertTrue(repository { temporaryFolder.root }.load() is ConfigLoadResult.Loaded)
    }

    @Test
    fun `設定ファイルの名前のディレクトリがあるときは不正になる`() {
        temporaryFolder.newFolder(ConfigRepositoryImpl.FILE_NAME)

        assertTrue(repository { temporaryFolder.root }.load() is ConfigLoadResult.Invalid)
    }

    // --- 置き場所を使えないとき(認証なしに倒れない) ---

    @Test
    fun `置き場所を確保できない(null)ときは、設定なしではなく不正として扱う`() {
        val result = repository { null }.load()

        assertTrue("Invalid を期待したが $result", result is ConfigLoadResult.Invalid)
    }

    @Test
    fun `置き場所のディレクトリが存在しないときは、ファイルが無いのではなく不正として扱う`() {
        val missing = File(temporaryFolder.root, "no-such-directory")

        val result = repository { missing }.load()

        assertTrue("Invalid を期待したが $result", result is ConfigLoadResult.Invalid)
    }

    @Test
    fun `置き場所がディレクトリではなくファイルのときは不正として扱う`() {
        val notDirectory = temporaryFolder.newFile("not-a-directory")

        assertTrue(repository { notDirectory }.load() is ConfigLoadResult.Invalid)
    }

    @Test
    fun `置き場所を読めないときは不正として扱う`() {
        val locked = temporaryFolder.newFolder("locked")
        // 権限を変えられない環境(Windows、root での実行)では、このテストは意味を持たないので飛ばす
        val changed = locked.setReadable(false) && !locked.canRead()
        org.junit.Assume.assumeTrue("読み取り権限を外せない環境", changed)

        try {
            assertTrue(repository { locked }.load() is ConfigLoadResult.Invalid)
        } finally {
            locked.setReadable(true)
        }
    }

    @Test
    fun `置き場所は、読み込みのたびに求める(ストレージが後から使えなくなっても検出する)`() {
        writeConfig("""{"authToken": "$validToken"}""")
        var available: File? = temporaryFolder.root
        val repository = repository { available }

        assertTrue(repository.load() is ConfigLoadResult.Loaded)

        // ストレージが外れた。以前のパスを覚えていて、「ファイルが無い = 認証なし」にならないこと
        available = null
        assertTrue(repository.load() is ConfigLoadResult.Invalid)
    }

    @Test
    fun `置き場所を求めるときの権限の例外も、不正として扱う`() {
        val result = repository { throw SecurityException("denied") }.load()

        assertTrue(result is ConfigLoadResult.Invalid)
    }
}
