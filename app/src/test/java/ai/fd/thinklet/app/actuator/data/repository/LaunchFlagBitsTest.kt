package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchFlag
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchFlagBitsTest {

    @Test
    fun `全ての別名が、同じ名前の Intent の定数と一致する`() {
        // 名前で Intent の定数を引き、when の書き間違い(別の定数への割り当て)を見つける
        LaunchFlag.entries.forEach { flag ->
            val expected = Intent::class.java.getField(flag.name).getInt(null)

            assertEquals(flag.name, expected, flag.toBit())
        }
    }

    @Test
    fun `別名ごとに、別のビットになる`() {
        val bits = LaunchFlag.entries.map { it.toBit() }

        assertEquals(bits.size, bits.toSet().size)
    }

    @Test
    fun `空の集合でも、NEW_TASK だけは常に付く`() {
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, emptySet<LaunchFlag>().toFlagBits())
    }

    @Test
    fun `指定した flags と NEW_TASK の、論理和になる`() {
        val bits = setOf(LaunchFlag.FLAG_ACTIVITY_CLEAR_TOP).toFlagBits()

        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK, bits)
    }

    @Test
    fun `NEW_TASK を指定しても、同じ結果`() {
        val bits =
            setOf(LaunchFlag.FLAG_ACTIVITY_NEW_TASK, LaunchFlag.FLAG_ACTIVITY_CLEAR_TASK)
                .toFlagBits()

        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK, bits)
    }

    @Test
    fun `全ての別名を指定すると、全てのビットが立つ`() {
        val bits = LaunchFlag.entries.toSet().toFlagBits()

        LaunchFlag.entries.forEach { assertTrue(it.name, bits and it.toBit() == it.toBit()) }
    }
}
