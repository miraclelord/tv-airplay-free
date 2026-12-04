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
import java.util.concurrent.atomic.AtomicInteger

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
                val options = socket.exchange("OPTIONS", "*")
                assertTrue(options.first.startsWith("RTSP/1.0 200"))
                assertTrue(options.first.contains("CSeq: 42"))
                val (_, infoBody) = socket.exchange("GET", "/info")
                val info = PlistCodec.decode(infoBody)
                assertEquals("TV AirPlay Free", info["name"])
                handler.setNextDisplaySize(1280, 720)
                val changed = PlistCodec.decode(socket.exchange("GET", "/info").second)
                val display = (changed["displays"] as List<*>).first() as Map<*, *>
                assertEquals(1280L, display["width"])
                assertEquals(720L, display["height"])
                val unsupported = socket.exchange("SETUP", "/stream", streams(103))
                assertTrue(unsupported.first.startsWith("RTSP/1.0 461"))
                assertFalse(bufferedStarted)
                val invalid = socket.exchange("SETUP", "/stream", PlistCodec.encode(mapOf("streams" to listOf(
                    mapOf("type" to 96L, "ct" to 2L, "channels" to 99L, "sr" to 44100L, "spf" to 352L)))))
                assertTrue(invalid.first.startsWith("RTSP/1.0 400"))
            }
        } finally { handler.stop(); scope.cancel() }
    }

    @Test fun `feedback keeps a static mirror alive and silence frees the listener for the next attempt`() {
        withMirrorListener(idleTimeoutMs = 1500) { stopped ->
            connect().use { old ->
                old.expectOk("SETUP", "/stream", streams(110))
                repeat(4) {
                    Thread.sleep(450)
                    old.expectOk("POST", "/feedback")
                    assertEquals(0, stopped.get())
                }

                // Leave both ends open until the receiver times out the silent control connection.
                assertEquals(-1, old.getInputStream().read())
                connect().use { next ->
                    next.expectOk("SETUP", "/stream", streams(110))
                    assertEquals(1, stopped.get())
                }
            }
        }
    }

    @Test fun `partial teardown keeps the mirror alive and full teardown frees the listener after its reply`() {
        withMirrorListener(idleTimeoutMs = 15_000) { stopped ->
            connect().use { old ->
                old.expectOk("SETUP", "/stream", streams(110, 96))
                old.expectOk("TEARDOWN", "/stream", streams(96))
                old.expectOk("POST", "/feedback")
                assertEquals(0, stopped.get())

                val (reply, _) = old.exchange("TEARDOWN", "/stream", streams(110))
                assertTrue(reply, reply.startsWith("RTSP/1.0 200"))
                assertTrue(reply, reply.contains("Connection: close\r\n"))
                assertEquals(-1, old.getInputStream().read())
                connect().use { next ->
                    next.expectOk("SETUP", "/stream", streams(110))
                    assertEquals(1, stopped.get())
                }
            }
        }
    }

    private fun withMirrorListener(idleTimeoutMs: Int, test: (AtomicInteger) -> Unit) {
        val ready = CountDownLatch(1)
        val stopped = AtomicInteger()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val handler = RtspHandler(
            context = RuntimeEnvironment.getApplication(),
            audioEnabled = true,
            videoSurfaceProvider = { null },
            onStreamingStarted = {},
            onStreamingStopped = { stopped.incrementAndGet() },
            onMirrorStreamStart = { 1234 },
            onMirrorAudioStart = { _, _, _, _ -> 1235 to 1236 },
            onServerReady = { ready.countDown() },
            mirrorIdleTimeoutMs = idleTimeoutMs
        )
        try {
            handler.start(scope)
            assertTrue("RTSP listener did not bind", ready.await(5, TimeUnit.SECONDS))
            test(stopped)
        } finally {
            handler.stop()
            scope.cancel()
        }
    }

    private fun connect() = Socket("127.0.0.1", 7000).apply { soTimeout = 5000 }

    private fun streams(vararg types: Int) =
        PlistCodec.encode(mapOf("streams" to types.map { mapOf("type" to it.toLong()) }))

    private fun Socket.expectOk(method: String, uri: String, body: ByteArray = ByteArray(0)) {
        val (header, _) = exchange(method, uri, body)
        assertTrue(header, header.startsWith("RTSP/1.0 200"))
    }

    private fun Socket.exchange(method: String, uri: String, body: ByteArray = ByteArray(0)): Pair<String, ByteArray> {
        val request = "$method $uri RTSP/1.0\r\nCSeq: 42\r\nContent-Type: application/x-apple-binary-plist\r\nContent-Length: ${body.size}\r\n\r\n"
        getOutputStream().apply { write(request.toByteArray(Charsets.US_ASCII)); write(body); flush() }
        val input = getInputStream()
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val value = input.read()
            check(value >= 0) { "Unexpected RTSP EOF" }
            header.append(value.toChar())
            check(header.length < 32768)
        }
        val size = Regex("(?i)Content-Length: (\\d+)").find(header)?.groupValues?.get(1)?.toInt() ?: 0
        val response = ByteArray(size)
        java.io.DataInputStream(input).readFully(response)
        return header.toString() to response
    }
}
