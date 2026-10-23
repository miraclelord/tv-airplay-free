// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import dev.imirror.receiver.airplay.handshake.AlacDecoder
import java.io.DataInputStream
import java.security.MessageDigest
import org.json.JSONObject

/** Exercises the actual device's AAC codec, ALAC JNI and AudioTrack. Never substitutes host results. */
class AudioSelfTest(private val context: Context) {
    @Volatile private var cancelled = false
    fun cancel() { cancelled = true }
    private fun track(rate: Int, channels: Int): AudioTrack {
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minimum = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { "AudioTrack rejected $rate Hz / $channels channels" }
        return AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(minimum * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
            .also { check(it.state == AudioTrack.STATE_INITIALIZED); it.play() }
    }
    fun run(): String = buildString {
        appendLine("ON-DEVICE AUDIO SELF-TEST — ${System.currentTimeMillis()}")
        appendLine("This is local playback; it does NOT verify Mac AirPlay or audible output.")
        for ((name, action) in listOf("AAC-LC MediaCodec" to ::testAac, "ALAC native JNI" to ::testAlac)) {
            if (cancelled) { appendLine("$name: UNKNOWN / CANCELLED"); break }
            try { appendLine("$name: ${action()}") }
            catch (error: Exception) { appendLine("$name: FAIL / ${error.javaClass.simpleName}: ${error.message}") }
            catch (error: LinkageError) { appendLine("$name: FAIL / native load: ${error.message}") }
        }
        appendLine("HEARD_AUDIO: UNKNOWN — user must independently confirm both tones.")
    }
    private fun testAlac(): String {
        val info = context.assets.open("audio-self-test/manifest.json").bufferedReader().use { JSONObject(it.readText()) }
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0
        DataInputStream(context.assets.open("audio-self-test/tone-alac.packets")).use { input ->
            val magic = ByteArray(8).also { input.readFully(it) }
            check(String(magic, Charsets.US_ASCII) == "TVALAC01")
            val rate = input.readInt(); val channels = input.readInt(); val frameLength = input.readInt(); val count = input.readInt()
            AlacDecoder(rate, channels, frameLength).use { decoder ->
                val output = track(rate, channels)
                try {
                    repeat(count) {
                        if (cancelled) return "UNKNOWN / CANCELLED"
                        val size = input.readInt()
                        check(size in 1..65536)
                        val packet = ByteArray(size).also { input.readFully(it) }
                        val pcm = decoder.decode(packet) ?: error("Native ALAC decoding failed")
                        digest.update(pcm); total += pcm.size
                        PcmWriter.writeFully(pcm, { !cancelled }) { data, offset, bytes ->
                            output.write(data, offset, bytes, AudioTrack.WRITE_BLOCKING)
                        }
                    }
                    Thread.sleep(150)
                } finally { runCatching { output.stop() }; output.release() }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        check(total == info.getInt("expectedAlacPcmBytes") && hash == info.getString("expectedAlacPcmSha256")) {
            "PCM mismatch: $total bytes, SHA256=$hash"
        }
        return "PASS / $total PCM bytes; exact expected SHA256=$hash"
    }
    private fun testAac(): String {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var output: AudioTrack? = null
        var bytes = 0
        val deadline = SystemClock.elapsedRealtime() + 10000
        try {
            context.assets.openFd("audio-self-test/tone-aac.m4a").use {
                extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            val index = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            val format = extractor.getTrackFormat(index)
            extractor.selectTrack(index)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0); codec.start()
            var inputEnded = false
            var outputEnded = false
            val info = MediaCodec.BufferInfo()
            while (!cancelled && !outputEnded) {
                check(SystemClock.elapsedRealtime() < deadline) { "AAC self-test timeout" }
                if (!inputEnded) {
                    val i = codec.dequeueInputBuffer(10000)
                    if (i >= 0) {
                        val buffer = codec.getInputBuffer(i)!!; buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputEnded = true }
                        else { codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0); extractor.advance() }
                    }
                }
                when (val i = codec.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        output?.release()
                        val actual = codec.outputFormat
                        output = track(actual.getInteger(MediaFormat.KEY_SAMPLE_RATE), actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                    }
                    else -> if (i >= 0) {
                        try {
                            if (info.size > 0) {
                                val track = output ?: error("No AAC output format")
                                val buffer = codec.getOutputBuffer(i)!!
                                buffer.position(info.offset); buffer.limit(info.offset + info.size)
                                val pcm = ByteArray(info.size).also { buffer.get(it) }
                                bytes += PcmWriter.writeFully(pcm, { !cancelled }) { data, offset, size ->
                                    track.write(data, offset, size, AudioTrack.WRITE_BLOCKING)
                                }
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        } finally { codec.releaseOutputBuffer(i, false) }
                    }
                }
            }
            if (cancelled) return "UNKNOWN / CANCELLED"
            check(bytes > 0 && outputEnded) { "AAC produced no complete PCM output" }
            Thread.sleep(150)
            return "PASS / $bytes PCM bytes; decoder=${codec.name}; EOS=true"
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }; extractor.release()
            runCatching { output?.stop() }; runCatching { output?.release() }
        }
    }
}
