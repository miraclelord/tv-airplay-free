// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake

import android.view.Surface
import dev.imirror.receiver.airplay.VideoDecoder
import io.mockk.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Actual loopback TCP and cipher; simulated decoder startup, no hardware decoding. */
class MirrorStartupRegressionTest {
    @Test fun `slow codec startup preserves the only IDR and all following reference frames`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val surface = mockk<Surface>(relaxed = true)
        val decoder = mockk<VideoDecoder>(relaxed = true)
        every { decoder.isHealthy } returns true
        every { decoder.lastInputAccepted } returns true
        val initializing = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        every { decoder.initialize(any(), any(), any(), any()) } answers {
            initializing.countDown()
            check(unblock.await(3, TimeUnit.SECONDS))
        }
        val received = Collections.synchronizedList(mutableListOf<Int>())
        val done = CountDownLatch(30)
        every { decoder.decodeNalUnit(any(), any()) } answers {
            val nal = firstArg<ByteArray>()
            received.add(nal[5].toInt() and 255)
            done.countDown()
        }
        val key = ByteArray(16) { it.toByte() }
        val secret = ByteArray(32) { (it + 17).toByte() }
        val server = MirrorStreamServer(key, secret, 7, { surface }, decoderFactory = { decoder })
        try {
            server.start(scope)
            Socket("127.0.0.1", server.dataPort).use { socket ->
                val out = socket.getOutputStream()
                fun packet(type: Int, data: ByteArray) {
                    val header = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN).putInt(data.size).putShort(type.toShort()).array()
                    out.write(header); out.write(data); out.flush()
                }
                packet(1, byteArrayOf(1, 66, 0, 31, -1, -31, 0, 2, 0x67, 1, 1, 0, 2, 0x68, 2))
                assertTrue(initializing.await(3, TimeUnit.SECONDS))
                val encrypt = MirrorCrypto.streamCipher(key, secret, 7) // CTR XOR is symmetric.
                repeat(30) { n ->
                    val nal = byteArrayOf(if (n == 0) 0x65 else 0x61, n.toByte(), 1, 2, 3)
                    packet(0, encrypt.update(ByteBuffer.allocate(nal.size + 4).putInt(nal.size).put(nal).array()))
                }
                // Keep initialization blocked long enough for the reader to fill the 12-item queue.
                Thread.sleep(300)
                unblock.countDown()
                assertTrue("all frames must reach the decoder in order; actual=$received", done.await(4, TimeUnit.SECONDS))
                assertEquals((0 until 30).toList(), received.toList())
            }
        } finally { unblock.countDown(); server.stop(); scope.cancel() }
    }
}
