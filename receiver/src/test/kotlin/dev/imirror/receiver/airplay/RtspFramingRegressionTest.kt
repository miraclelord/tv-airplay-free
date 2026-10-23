// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class RtspFramingRegressionTest {
    private val reader = RtspRequestReader(65536, 65536)
    @Test fun `lowercase headers preserve binary body and following request`() {
        val wire = "SETUP / RTSP/1.0\r\ncontent-length: 4\r\ncseq: 7\r\n\r\nABCDOPTIONS * RTSP/1.0\r\nCSeq: 8\r\n\r\n"
        val input = ByteArrayInputStream(wire.toByteArray())
        val first = reader.read(input)!!
        assertArrayEquals("ABCD".toByteArray(), first.bodyBytes)
        assertEquals("7", first.headers["CSeq"])
        assertEquals("OPTIONS", reader.read(input)!!.method)
    }
    @Test fun `excess blank lines do not recurse or exhaust the stack`() {
        assertNull(reader.read(ByteArrayInputStream("\r\n".repeat(10000).toByteArray())))
    }
}
