// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.settings

import dev.imirror.receiver.airplay.PlaybackGain
import dev.imirror.receiver.airplay.handshake.AudioLatencyBudget
import dev.imirror.receiver.ui.VideoViewport
import org.junit.Assert.*
import org.junit.Test

class PresentationSettingsTest {
    @Test fun `legacy high resolution preference migrates without loss`() {
        assertEquals("1440p", AppSettings(forceHighResolution = true).effectiveResolution)
        assertEquals("1080p", AppSettings().effectiveResolution)
        assertEquals(1280, AppSettings(forceHighResolution = true, mirrorResolution = "720p").mirrorWidth)
        assertEquals(720, AppSettings(mirrorResolution = "720p").mirrorHeight)
        assertEquals(2560, AppSettings(mirrorResolution = "1440p").mirrorWidth)
    }
    @Test fun `invalid persisted presentation settings fall back predictably`() {
        assertEquals("1080p", AppSettings(mirrorResolution = "bad").effectiveResolution)
        assertEquals("fit", AppSettings(aspectMode = "bad").effectiveAspect)
    }
    @Test fun `local mute survives sender gain changes and unmute restores level`() {
        val muted = PlaybackGain.local(70, true)
        assertEquals(0f, PlaybackGain.combined(1f, muted), 0f)
        assertEquals(0f, PlaybackGain.combined(0.5f, muted), 0f)
        assertEquals(0.35f, PlaybackGain.combined(0.5f, PlaybackGain.local(70, false)), 0.001f)
        assertEquals(0f, PlaybackGain.local(-4, false), 0f)
        assertEquals(1f, PlaybackGain.local(105, false), 0f)
    }
    @Test fun `fit keeps full portrait image and crop covers landscape display`() {
        assertEquals(608 to 1080, VideoViewport.size(1080,1920,1920,1080,"fit"))
        assertEquals(1920 to 3413, VideoViewport.size(1080,1920,1920,1080,"crop"))
        assertEquals(1920 to 1080, VideoViewport.size(1080,1920,1920,1080,"fill"))
    }
    @Test fun `forced ratios and unavailable geometry are bounded`() {
        assertEquals(1440 to 1080, VideoViewport.size(1920,1080,1920,1080,"4:3"))
        assertEquals(800 to 450, VideoViewport.size(1920,1080,800,600,"16:9"))
        assertEquals(-1 to -1, VideoViewport.size(1920,1080,0,0,"fit"))
    }
    @Test fun `queue time budget accounts for negotiated packet duration`() {
        assertEquals(23, AudioLatencyBudget.capacity(44100,480))
        assertEquals(32, AudioLatencyBudget.capacity(44100,352))
        assertEquals(12, AudioLatencyBudget.capacity(48000,1024))
        assertTrue(AudioLatencyBudget.queuedMs(23,44100,480) in 250..261)
        assertTrue(AudioLatencyBudget.capacity(192000,1) <= 64)
    }
}
