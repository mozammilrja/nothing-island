package dev.island.integrations

import dev.island.model.EarbudBattery
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException

class RealmeBatteryProtocolTest {
    private fun hex(text: String) = text.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    private fun query(bytes: ByteArray) = RealmeBatteryProtocol.query(bytes.inputStream(), ByteArrayOutputStream())

    @Test fun `sends only handshake and battery read before waiting for any response`() {
        val output = ByteArrayOutputStream()
        val reply = hex("AA 0F 00 00 06 81 F0 08 00 00 03 03 32 01 E4 02 59")
        val input = object : ByteArrayInputStream(reply) {
            override fun read(): Int {
                assertEquals(18, output.size())
                return super.read()
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int) = super.read(buffer, offset, minOf(length, 2))
        }
        assertEquals(EarbudBattery(100, 89, 50), RealmeBatteryProtocol.query(input, output))
        assertArrayEquals(hex("AA 07 00 00 00 01 01 00 00 AA 07 00 00 06 01 F0 00 00"), output.toByteArray())
    }

    @Test fun `skips a long handshake and handles a partial reply without status`() {
        val handshake = hex("AA 83 01 00 00 00 81 01 7C 00") + ByteArray(124)
        val reply = hex("AA 0A 00 00 06 81 F0 03 00 01 02 56")
        assertEquals(EarbudBattery(right = 86), query(handshake + reply))
    }

    @Test fun `distinguishes battery events from other pushes and hides unavailable values`() {
        val wear = hex("AA 0B 00 00 04 02 FF 04 00 02 01 01 03")
        val battery = hex("AA 0F 00 00 04 02 FF 08 00 01 03 01 C8 02 FF 03 00")
        assertEquals(EarbudBattery(left = 72), query(wear + battery))
        assertNull(query(hex("AA 0D 00 00 06 81 F0 06 00 00 02 01 80 02 65")))
    }

    @Test fun `rejects mismatched lengths counts duplicate components and failures`() {
        val header = hex("AA 0D 00 00 06 81 F0")
        assertNull(query(header + hex("04 00 00 02 01 64 02 50")))
        assertNull(query(header + hex("06 00 00 03 01 64 02 50")))
        assertNull(query(header + hex("06 00 00 02 01 64 01 50")))
        assertNull(query(header + hex("06 00 01 02 01 64 02 50")))
    }

    @Test fun `stops on oversized frames and limits unrelated traffic`() {
        assertNull(query(hex("AA 81 04")))
        assertNull(query(hex("AA 80 80")))
        val unrelated = hex("AA 08 00 00 00 81 01 01 00 00")
        val stream = ByteArray(1000) { unrelated[it % unrelated.size] }.inputStream()
        assertNull(RealmeBatteryProtocol.query(stream, ByteArrayOutputStream()))
        assertEquals(880, stream.available())
    }

    @Test(expected = EOFException::class)
    fun `propagates a truncated frame`() {
        query(hex("AA 0F 00 00 06 81 F0 08 00 00 03 01 64"))
    }
}
