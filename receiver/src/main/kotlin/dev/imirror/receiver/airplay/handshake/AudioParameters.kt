// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake

object AudioParameters {
    val sampleRates = setOf(8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000)
    fun validate(sampleRate: Int, channels: Int, codec: Int, framesPerPacket: Int) {
        require(sampleRate in sampleRates) { "Unsupported sample rate: $sampleRate" }
        require(channels in 1..2) { "Only mono/stereo audio is implemented" }
        require(codec in setOf(2, 4, 8)) { "Unsupported audio codec type: $codec" }
        require(framesPerPacket in 1..4096) { "Invalid audio samples per packet: $framesPerPacket" }
    }
}
