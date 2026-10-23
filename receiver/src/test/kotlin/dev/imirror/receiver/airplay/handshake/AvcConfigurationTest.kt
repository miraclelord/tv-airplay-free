// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake
import org.junit.Assert.*
import org.junit.Test

class AvcConfigurationTest {
    @Test fun `extracts SPS and PPS from real avcC layout`() {
        val (sps, pps) = AvcConfiguration.parse(byteArrayOf(1, 100, 0, 40, -1, -31, 0, 2, 0x67, 1, 1, 0, 2, 0x68, 2))
        assertArrayEquals(byteArrayOf(0x67, 1), sps)
        assertArrayEquals(byteArrayOf(0x68, 2), pps)
    }
    @Test(expected = IllegalArgumentException::class) fun `rejects truncated config without zero padding`() {
        AvcConfiguration.parse(byteArrayOf(1, 100, 0, 40, -1, -31, 0, 20, 0x67))
    }
    @Test(expected = IllegalArgumentException::class) fun `rejects unsupported AVCC NAL length size`() {
        AvcConfiguration.parse(byteArrayOf(1, 100, 0, 40, -2, -31, 0, 2, 0x67, 1))
    }
}
