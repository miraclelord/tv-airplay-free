// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake

/** Encoded-packet queue budget; excludes codec, AudioTrack, HDMI and network latency. */
object AudioLatencyBudget {
    fun capacity(sampleRate: Int, framesPerPacket: Int): Int {
        require(sampleRate > 0 && framesPerPacket > 0)
        return ((sampleRate.toLong() * 250 + framesPerPacket * 1000L - 1) /
            (framesPerPacket * 1000L)).toInt().coerceIn(4, 64)
    }
    fun queuedMs(packets: Int, sampleRate: Int, framesPerPacket: Int): Int =
        (packets.toLong() * framesPerPacket * 1000 / sampleRate).toInt()
}
