// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay

/** Local volume multiplies sender volume, so a sender update can never undo receiver mute. */
object PlaybackGain {
    fun local(percent: Int, muted: Boolean): Float = if (muted) 0f else percent.coerceIn(0, 100) / 100f
    fun combined(sender: Float, local: Float): Float = sender.coerceIn(0f, 1f) * local.coerceIn(0f, 1f)
}
