package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import android.content.ActivityNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchFailureMessageTest {
    private val withClass =
        LaunchApp(
            name = "a",
            packageName = "com.example.app",
            className = "com.example.app.ui.MainActivity",
        )
    private val withoutClass = LaunchApp(name = "b", packageName = "com.example.app")

    @Test
    fun `画面が見つからないときは、展開後のクラス名を添える`() {
        val message = launchFailureMessage(withClass, ActivityNotFoundException())

        assertTrue(message, message.contains("起動できる画面が見つかりません"))
        assertTrue(message, message.contains("com.example.app.ui.MainActivity"))
    }

    @Test
    fun `クラス名がないときは、パッケージ名を添える`() {
        val message = launchFailureMessage(withoutClass, ActivityNotFoundException())

        assertTrue(message, message.contains("com.example.app"))
    }

    @Test
    fun `許可されないときは、exported でない可能性を案内する`() {
        val message = launchFailureMessage(withClass, SecurityException("denied"))

        assertTrue(message, message.contains("起動を許可されていません"))
        assertTrue(message, message.contains("exported"))
    }

    @Test
    fun `その他の例外は、元のメッセージを使う`() {
        assertEquals("だめ", launchFailureMessage(withClass, IllegalStateException("だめ")))
    }

    @Test
    fun `メッセージのない例外は、クラス名を使う`() {
        assertEquals(
            "IllegalStateException",
            launchFailureMessage(withClass, IllegalStateException()),
        )
    }
}
