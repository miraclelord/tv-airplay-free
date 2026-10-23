// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay

import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import io.mockk.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer

/** Simulated codec behavior only: these tests do not decode or display video. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VideoOutputDiagnosticsTest {
    private val codec = mockk<MediaCodec>(relaxed = true)
    private val surface = mockk<Surface>(relaxed = true)
    private lateinit var decoder: VideoDecoder
    private val listener = slot<MediaCodec.OnFrameRenderedListener>()
    private val format = slot<MediaFormat>()

    @Before fun setup() {
        StreamStats.resetStreams()
        mockkStatic(MediaCodec::class)
        every { surface.isValid } returns true
        every { MediaCodec.createDecoderByType("video/avc") } returns codec
        every { codec.configure(capture(format), surface, null, 0) } just Runs
        every { codec.setOnFrameRenderedListener(capture(listener), any()) } just Runs
        every { codec.name } returns "simulated-avc"
        every { codec.dequeueInputBuffer(any()) } returns 0
        every { codec.getInputBuffer(0) } returns ByteBuffer.allocate(4096)
        every { codec.dequeueOutputBuffer(any(), any()) } returns MediaCodec.INFO_TRY_AGAIN_LATER
        decoder = VideoDecoder(surface)
        // Truncated SPS intentionally exercises the validated size-hint fallback.
        decoder.initialize(byteArrayOf(0x67, 0x42, 0, 0x1f), byteArrayOf(0x68, 1), 1920, 1080)
    }

    @After fun cleanup() { decoder.release(); unmockkStatic(MediaCodec::class) }

    @Test fun `configuration uses basic format without vendor tuning keys`() {
        assertFalse(format.captured.containsKey(MediaFormat.KEY_PRIORITY))
        assertFalse(format.captured.containsKey(MediaFormat.KEY_OPERATING_RATE))
        assertFalse(format.captured.containsKey("low-latency"))
        val csd = format.captured.getByteBuffer("csd-0")!!
        assertEquals(1, csd.get(3).toInt())
        assertEquals(0x67, csd.get(4).toInt())
    }

    @Test fun `accepted input never claims decoded or rendered output`() {
        decoder.decodeNalUnit(byteArrayOf(0, 0, 0, 1, 0x65, 1), 1000)
        assertEquals(1L, StreamStats.videoInputBuffers)
        assertEquals(0L, StreamStats.videoOutputBuffers)
        assertEquals(0L, StreamStats.videoRenderSubmitted)
        assertEquals(0L, StreamStats.videoFrameRendered)
    }

    @Test fun `output and Surface callback are counted independently`() {
        every { codec.dequeueOutputBuffer(any(), any()) } returnsMany listOf(0, -1, -1)
        decoder.decodeNalUnit(byteArrayOf(0, 0, 0, 1, 0x65, 1), 1000)
        assertEquals(1L, StreamStats.videoOutputBuffers)
        assertEquals(1L, StreamStats.videoRenderSubmitted)
        assertEquals(0L, StreamStats.videoFrameRendered)
        listener.captured.onFrameRendered(codec, 1000, 1_000_000)
        assertEquals(1L, StreamStats.videoFrameRendered)
        decoder.release()
        listener.captured.onFrameRendered(codec, 1000, 1_000_000)
        assertEquals(1L, StreamStats.videoFrameRendered)
    }

    @Test fun `codec input starvation is counted without claiming input accepted`() {
        every { codec.dequeueInputBuffer(any()) } returns -1
        decoder.decodeNalUnit(byteArrayOf(0, 0, 0, 1, 0x65, 1), 1000)
        assertFalse(decoder.lastInputAccepted)
        assertEquals(1L, StreamStats.videoInputDrops)
        assertEquals(0L, StreamStats.videoInputBuffers)
    }
}
