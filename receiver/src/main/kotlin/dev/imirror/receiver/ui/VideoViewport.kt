// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.ui

import kotlin.math.roundToInt

/** View geometry only; never changes the encoded stream or restarts MediaCodec. */
object VideoViewport {
    fun size(videoW: Int, videoH: Int, containerW: Int, containerH: Int, mode: String): Pair<Int, Int> {
        if (containerW <= 0 || containerH <= 0) return -1 to -1
        if (mode == "fill" || videoW <= 0 || videoH <= 0) return containerW to containerH
        val ratio = when (mode) { "16:9" -> 16.0 / 9; "4:3" -> 4.0 / 3; else -> videoW.toDouble() / videoH }
        val wider = ratio > containerW.toDouble() / containerH
        val fitWidth = if (mode == "crop") !wider else wider
        return if (fitWidth) containerW to (containerW / ratio).roundToInt().coerceAtLeast(1)
        else (containerH * ratio).roundToInt().coerceAtLeast(1) to containerH
    }
}
