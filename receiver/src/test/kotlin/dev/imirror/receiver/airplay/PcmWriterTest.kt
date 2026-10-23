// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class PcmWriterTest {
    @Test fun `retains PCM tails across partial writes`() {
        val expected = ByteArray(101) { it.toByte() }
        val output = ByteArrayOutputStream()
        val count = PcmWriter.writeFully(expected, { true }) { data, start, remaining ->
            val n = minOf(7, remaining)
            output.write(data, start, n); n
        }
        assertEquals(101, count)
        assertArrayEquals(expected, output.toByteArray())
    }
    @Test fun `cancellation stops further writes`() {
        var calls = 0
        val count = PcmWriter.writeFully(ByteArray(20), { calls < 2 }) { _, _, _ -> calls++; 3 }
        assertEquals(6, count)
        assertEquals(2, calls)
    }
    @Test(expected = IllegalStateException::class) fun `negative AudioTrack status is reported`() {
        PcmWriter.writeFully(ByteArray(20), { true }) { _, _, _ -> -6 }
    }
    @Test(expected = IllegalStateException::class) fun `permanent zero writes are bounded`() {
        PcmWriter.writeFully(ByteArray(20), { true }) { _, _, _ -> 0 }
    }
}
