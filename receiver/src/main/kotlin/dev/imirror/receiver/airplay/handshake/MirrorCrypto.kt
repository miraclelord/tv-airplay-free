package dev.imirror.receiver.airplay.handshake

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * MirrorCrypto — key derivation and helpers for the AirPlay mirroring video stream.
 *
 * The stream is AES-128-CTR encrypted. RPiPlay's per-packet `og`/`nextDecryptCount`
 * bookkeeping (lib/mirror_buffer.c) reduces to a single continuous CTR keystream over the
 * concatenated video payloads (every full-block chunk leaves the cipher block-aligned, so
 * `aes_ctr_start_fresh_block` is always a no-op) — so one [Cipher] with sequential
 * `update()` per payload is exactly equivalent.
 *
 * Reference: RPiPlay lib/mirror_buffer.c (mirror_buffer_init_aes / mirror_buffer_decrypt).
 */
object MirrorCrypto {

    /**
     * Builds the AES-128-CTR cipher that decrypts the mirror video stream.
     *
     * key = SHA512("AirPlayStreamKey"+id ‖ eaeskey)[:16],
     * iv  = SHA512("AirPlayStreamIV"+id ‖ eaeskey)[:16],
     * where eaeskey = SHA512(aesKey ‖ ecdhSecret)[:16] and id is the unsigned decimal
     * streamConnectionID.
     */
    fun streamCipher(aesKey: ByteArray, ecdhSecret: ByteArray, streamConnectionId: Long): Cipher {
        val eaeskey = sha512(aesKey + ecdhSecret).copyOf(16)
        val id = java.lang.Long.toUnsignedString(streamConnectionId)
        val key = sha512("AirPlayStreamKey$id".toByteArray(Charsets.US_ASCII) + eaeskey).copyOf(16)
        val iv = sha512("AirPlayStreamIV$id".toByteArray(Charsets.US_ASCII) + eaeskey).copyOf(16)
        return Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        }
    }

    /**
     * Converts AVCC (4-byte big-endian length-prefixed) NAL units — the format of a decrypted
     * mirror video payload — into Annex-B (00 00 00 01 start codes) that MediaCodec expects.
     */
    fun avccToAnnexB(data: ByteArray?): ByteArray {
        return avccToAnnexBInPlace(data?.copyOf())
    }

    /** The CTR output buffer is owned by the reader; replace length fields without extra frame copies. */
    fun avccToAnnexBInPlace(data: ByteArray?): ByteArray {
        if (data == null || data.isEmpty()) return byteArrayOf()
        var i = 0
        while (i + 4 <= data.size) {
            val len = ((data[i].toInt() and 0xFF) shl 24) or
                ((data[i + 1].toInt() and 0xFF) shl 16) or
                ((data[i + 2].toInt() and 0xFF) shl 8) or
                (data[i + 3].toInt() and 0xFF)
            i += 4
            // Reject the entire access unit, rather than feeding a truncated prefix to MediaCodec.
            if (len <= 0 || len > data.size - i) return byteArrayOf()
            val header = data[i].toInt() and 255
            if (header and 128 != 0 || header and 31 !in 1..23) return byteArrayOf()
            i += len
        }
        if (i != data.size) return byteArrayOf()
        // Validate everything before writing, so malformed input stays untouched.
        i = 0
        while (i < data.size) {
            val len = ((data[i].toInt() and 255) shl 24) or ((data[i+1].toInt() and 255) shl 16) or
                ((data[i+2].toInt() and 255) shl 8) or (data[i+3].toInt() and 255)
            START_CODE.copyInto(data, i)
            i += 4 + len
        }
        return data
    }

    val START_CODE = byteArrayOf(0, 0, 0, 1)

    /** Audio stream AES key: SHA-512(aesKey ‖ ecdhSecret)[:16] (the IV is the raw SETUP eiv). */
    fun audioKey(aesKey: ByteArray, ecdhSecret: ByteArray): ByteArray =
        sha512(aesKey + ecdhSecret).copyOf(16)

    private fun sha512(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(b)
}
