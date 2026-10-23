// SPDX-License-Identifier: GPL-3.0-only
// TV AirPlay Free addition: partial AudioTrack writes must not discard the PCM tail.
package dev.imirror.receiver.airplay

object PcmWriter {
    fun writeFully(pcm: ByteArray, keepRunning: () -> Boolean,
                   write: (ByteArray, Int, Int) -> Int): Int {
        var offset = 0
        var emptyWrites = 0
        while (offset < pcm.size && keepRunning()) {
            val n = write(pcm, offset, pcm.size - offset)
            check(n >= 0) { "AudioTrack.write failed: $n" }
            check(n <= pcm.size - offset) { "AudioTrack returned an invalid byte count" }
            if (n == 0) {
                check(++emptyWrites <= 20) { "AudioTrack made no progress" }
                Thread.sleep(5)
            } else {
                offset += n
                emptyWrites = 0
            }
        }
        return offset
    }
}
