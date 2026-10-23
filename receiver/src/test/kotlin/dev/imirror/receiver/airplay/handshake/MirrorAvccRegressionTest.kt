// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.airplay.handshake

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class MirrorAvccRegressionTest {
    @Test fun `in place conversion reuses the decrypted buffer after full validation`() {
        val a = byteArrayOf(0x65, 7, 8)
        val b = byteArrayOf(0x61, 9, 10)
        val input = avcc(a) + avcc(b)
        assertSame(input, MirrorCrypto.avccToAnnexBInPlace(input))
        assertArrayEquals(MirrorCrypto.START_CODE+a+MirrorCrypto.START_CODE+b, input)
    }
    @Test fun `failed in place conversion leaves the entire buffer untouched`() {
        val input = avcc(byteArrayOf(0x65,1)) + byteArrayOf(0,0,0,9,0x61)
        val before = input.copyOf()
        assertArrayEquals(byteArrayOf(), MirrorCrypto.avccToAnnexBInPlace(input))
        assertArrayEquals(before, input)
    }
    private fun avcc(nal: ByteArray) = ByteBuffer.allocate(4 + nal.size).putInt(nal.size).put(nal).array()

    @Test fun `unaligned encrypted packets retain CTR alignment and whole access units`() {
        val key = ByteArray(16) { it.toByte() }
        val secret = ByteArray(32) { (it + 20).toByte() }
        val id = -17L // unsigned stream connection ID
        fun hash(bytes: ByteArray) = java.security.MessageDigest.getInstance("SHA-512").digest(bytes)
        val shared = hash(key + secret).copyOf(16)
        val unsigned = java.lang.Long.toUnsignedString(id)
        val encrypt = Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(hash("AirPlayStreamKey$unsigned".toByteArray() + shared).copyOf(16), "AES"),
                IvParameterSpec(hash("AirPlayStreamIV$unsigned".toByteArray() + shared).copyOf(16)))
        }
        val decrypt = MirrorCrypto.streamCipher(key, secret, id)
        for (size in listOf(17, 51, 128, 23)) {
            val nal = ByteArray(size) { it.toByte() }.also { it[0] = 0x65 }
            val encrypted = encrypt.update(avcc(nal))
            assertArrayEquals(MirrorCrypto.START_CODE + nal, MirrorCrypto.avccToAnnexB(decrypt.update(encrypted)))
        }
    }

    @Test fun `truncated second NAL rejects the entire access unit`() {
        val data = avcc(byteArrayOf(0x65, 1, 2)) + byteArrayOf(0, 0, 0, 9, 0x61)
        assertArrayEquals(byteArrayOf(), MirrorCrypto.avccToAnnexB(data))
    }

    @Test fun `forbidden header and trailing junk are rejected`() {
        assertArrayEquals(byteArrayOf(), MirrorCrypto.avccToAnnexB(avcc(byteArrayOf(-1, 1))))
        assertArrayEquals(byteArrayOf(), MirrorCrypto.avccToAnnexB(avcc(byteArrayOf(0x65, 1)) + byteArrayOf(0)))
    }

    @Test fun `multiple valid NAL units retain their boundaries`() {
        val a = byteArrayOf(0x06, 1, 2)
        val b = byteArrayOf(0x65, 3, 4)
        assertArrayEquals(MirrorCrypto.START_CODE + a + MirrorCrypto.START_CODE + b, MirrorCrypto.avccToAnnexB(avcc(a) + avcc(b)))
    }
}
