// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake
import org.junit.Test

class AudioParametersTest {
    @Test fun `accepts realtime stereo ALAC and AAC configurations`() {
        AudioParameters.validate(44100, 2, 2, 352)
        AudioParameters.validate(48000, 2, 8, 480)
        AudioParameters.validate(44100, 1, 4, 1024)
    }
    @Test(expected = IllegalArgumentException::class) fun `bounds native PCM allocation`() {
        AudioParameters.validate(44100, 200, 2, Int.MAX_VALUE)
    }
    @Test(expected = IllegalArgumentException::class) fun `rejects unknown codec instead of decoding it as AAC ELD`() {
        AudioParameters.validate(44100, 2, 999, 352)
    }
    @Test(expected = IllegalArgumentException::class) fun `rejects incorrect sample rate fallback`() {
        AudioStreamServer.buildAacEldAsc(12345, 2)
    }
}
