package ai.fd.thinklet.app.actuator.data.service

import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationTextTest {
    @Test
    fun `起動中は、起動していることを伝える`() {
        assertEquals("サーバーを起動しています…", notificationText(ServerStatus.Starting, 9000))
    }

    @Test
    fun `稼働中は、ポートと認証の有無を伝える`() {
        assertEquals(
            "ポート9000で実行中です(認証: あり)",
            notificationText(ServerStatus.Running(authEnabled = true), 9000),
        )
        assertEquals(
            "ポート9000で実行中です(認証: なし)",
            notificationText(ServerStatus.Running(authEnabled = false), 9000),
        )
    }

    @Test
    fun `失敗したときは、実行中とは言わず、理由を伝える`() {
        val text = notificationText(ServerStatus.Failed("設定ファイルが不正です"), 9000)

        assertTrue(text, text.contains("起動できませんでした"))
        assertTrue(text, text.contains("設定ファイルが不正です"))
        assertFalse(text, text.contains("実行中"))
    }

    @Test
    fun `停止しているときは、実行中とは言わない`() {
        val text = notificationText(ServerStatus.Stopped, 9000)

        assertTrue(text, text.contains("停止"))
        assertFalse(text, text.contains("実行中"))
    }
}
