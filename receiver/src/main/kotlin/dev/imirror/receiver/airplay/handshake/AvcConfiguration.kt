// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake

/** Parses avcC records while checking every network-controlled count and length. */
object AvcConfiguration {
    fun parse(data: ByteArray): Pair<ByteArray, ByteArray> {
        require(data.size >= 7 && data[0].toInt() == 1) { "Invalid avcC header" }
        require((data[4].toInt() and 3) == 3) { "Only four-byte AVCC NAL lengths are supported" }
        var offset = 6
        fun takeNal(): ByteArray {
            require(offset + 2 <= data.size) { "Truncated avcC NAL length" }
            val size = ((data[offset].toInt() and 255) shl 8) or (data[offset + 1].toInt() and 255)
            offset += 2
            require(size > 0 && size <= data.size - offset) { "Invalid avcC NAL size" }
            return data.copyOfRange(offset, offset + size).also { offset += size }
        }
        val count = data[5].toInt() and 31
        require(count > 0) { "Missing SPS" }
        var sps: ByteArray? = null
        repeat(count) { val nal = takeNal(); if (sps == null) sps = nal }
        require(offset < data.size) { "Missing PPS count" }
        val ppsCount = data[offset++].toInt() and 255
        require(ppsCount > 0) { "Missing PPS" }
        var pps: ByteArray? = null
        repeat(ppsCount) { val nal = takeNal(); if (pps == null) pps = nal }
        require((sps!![0].toInt() and 31) == 7 && (pps!![0].toInt() and 31) == 8) { "Invalid parameter set types" }
        return sps!! to pps!!
    }
}
