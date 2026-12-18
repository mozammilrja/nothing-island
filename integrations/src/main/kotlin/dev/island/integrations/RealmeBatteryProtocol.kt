package dev.island.integrations

import dev.island.model.EarbudBattery
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Read-only realme RFCOMM queries. The owner closes the socket on timeout.
 * Wire format: https://github.com/MageshwarSV/QuickBuds/blob/main/docs/PROTOCOL.md
 */
internal object RealmeBatteryProtocol {
    private const val HEADER_SIZE = 7 // reserved, command, sequence, payload length
    private const val MAX_FRAME_SIZE = 512
    private const val MAX_FRAMES = 12

    @Throws(IOException::class)
    fun query(input: InputStream, output: OutputStream): EarbudBattery? {
        // Send both requests up front. Some firmware does not answer the handshake.
        output.write(byteArrayOf(0xAA.toByte(), 7, 0, 0, 0, 1, 1, 0, 0))
        output.write(byteArrayOf(0xAA.toByte(), 7, 0, 0, 6, 1, 0xF0.toByte(), 0, 0))
        output.flush()

        val stream = DataInputStream(input)
        repeat(MAX_FRAMES) {
            if (stream.read() != 0xAA) return null
            // Frame length is unsigned LEB128. The size limit allows at most two bytes.
            val first = stream.readUnsignedByte()
            val size = if (first < 128) first else (first and 127) or (stream.readUnsignedByte() shl 7)
            if (size !in HEADER_SIZE..MAX_FRAME_SIZE) return null
            val frame = ByteArray(size)
            stream.readFully(frame)
            if (frame.u16(0) != 0 || frame.u16(5) != size - HEADER_SIZE || size == HEADER_SIZE) return@repeat
            val prefix = frame[HEADER_SIZE].toInt()
            val start = when (frame.u16(2)) {
                0x8106 -> if (prefix == 0) HEADER_SIZE + 1 else HEADER_SIZE // optional success status
                0x0204 -> if (prefix == 1) HEADER_SIZE + 1 else return@repeat // battery event
                else -> return@repeat
            }
            return levels(frame, start)
        }
        return null
    }

    private fun ByteArray.u16(i: Int) = (this[i].toInt() and 255) or ((this[i + 1].toInt() and 255) shl 8)

    private fun levels(frame: ByteArray, start: Int): EarbudBattery? {
        val count = frame.getOrNull(start)?.toInt() ?: return null
        if (count !in 1..3 || frame.size != start + 1 + count * 2) return null
        val values = arrayOfNulls<Int>(3)
        repeat(count) { index ->
            val offset = start + 1 + index * 2
            val part = frame[offset].toInt() - 1
            if (part !in values.indices || values[part] != null) return null
            // The high bit means charging. realme can return zero with the lid closed.
            values[part] = frame[offset + 1].toInt() and 0x7F
        }
        val levels = values.map { value -> value?.takeIf { it in 1..100 } }
        if (levels.all { it == null }) return null
        return EarbudBattery(levels[0], levels[1], levels[2])
    }
}
