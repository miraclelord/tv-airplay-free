// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay

import dev.imirror.receiver.airplay.handshake.PlistCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real host TCP and wire framing, on an API 29 framework simulation; no Mac/media claims. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ReceiverSocketTest {
    @Test fun `wire OPTIONS info and unsupported audio do not fake playback`() {
        val ready = CountDownLatch(1)
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        var bufferedStarted = false
        val handler = RtspHandler(context = RuntimeEnvironment.getApplication(),
            audioEnabled = true, videoSurfaceProvider = { null },
            onStreamingStarted = {}, onStreamingStopped = {},
            onBufferedAudioStart = { bufferedStarted = true; 1234 },
            receiverName = "TV AirPlay Free", onServerReady = { ready.countDown() })
        try {
            handler.start(scope)
            assertTrue("RTSP listener must bind before discovery", ready.await(5, TimeUnit.SECONDS))
            Socket("127.0.0.1", 7000).use { socket ->
                socket.soTimeout = 5000
                fun exchange(method: String, uri: String, body: ByteArray = ByteArray(0)): Pair<String, ByteArray> {
                    val request = "$method $uri RTSP/1.0\r\nCSeq: 42\r\nContent-Type: application/x-apple-binary-plist\r\nContent-Length: ${body.size}\r\n\r\n"
                    socket.getOutputStream().apply { write(request.toByteArray(Charsets.US_ASCII)); write(body); flush() }
                    val input = socket.getInputStream()
                    val header = StringBuilder()
                    while (!header.endsWith("\r\n\r\n")) {
                        val value = input.read(); check(value >= 0) { "Unexpected RTSP EOF" }
                        header.append(value.toChar()); check(header.length < 32768)
                    }
                    val size = Regex("(?i)Content-Length: (\\d+)").find(header)?.groupValues?.get(1)?.toInt() ?: 0
                    val response = ByteArray(size)
                    var offset = 0
                    while (offset < size) { val n = input.read(response, offset, size - offset); check(n > 0); offset += n }
                    return header.toString() to response
                }
                val options = exchange("OPTIONS", "*")
                assertTrue(options.first.startsWith("RTSP/1.0 200"))
                assertTrue(options.first.contains("CSeq: 42"))
                val (_, infoBody) = exchange("GET", "/info")
                val info = PlistCodec.decode(infoBody)
                assertEquals("TV AirPlay Free", info["name"])
                handler.setNextDisplaySize(1280, 720)
                val changed = PlistCodec.decode(exchange("GET", "/info").second)
                val display = (changed["displays"] as List<*>).first() as Map<*, *>
                assertEquals(1280L, display["width"])
                assertEquals(720L, display["height"])
                val unsupported = exchange("SETUP", "/stream", PlistCodec.encode(mapOf("streams" to listOf(mapOf("type" to 103L)))))
                assertTrue(unsupported.first.startsWith("RTSP/1.0 461"))
                assertFalse(bufferedStarted)
                val invalid = exchange("SETUP", "/stream", PlistCodec.encode(mapOf("streams" to listOf(
                    mapOf("type" to 96L, "ct" to 2L, "channels" to 99L, "sr" to 44100L, "spf" to 352L)))))
                assertTrue(invalid.first.startsWith("RTSP/1.0 400"))
            }
        } finally { handler.stop(); scope.cancel() }
    }
}
