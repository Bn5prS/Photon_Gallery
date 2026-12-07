package com.inferno.gallery.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

class ChunkedGcmCodecTest {

    private fun testAesKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `encryptStream and decryptStream round-trips multi-chunk payloads`() {
        val key = testAesKey()
        // 2.5 MiB payload spans 3 authenticated 1 MiB GCM chunks
        val payload = ByteArray(2 * 1024 * 1024 + 512 * 1024) { (it * 31).toByte() }
        val encrypted = ByteArrayOutputStream()
        ChunkedGcmCodec.encryptStream(ByteArrayInputStream(payload), encrypted, key)

        val decrypted = ByteArrayOutputStream()
        ChunkedGcmCodec.decryptStream(ByteArrayInputStream(encrypted.toByteArray()), decrypted, key)
        assertArrayEquals(payload, decrypted.toByteArray())
    }

    @Test
    fun `encryptOutputStream and decryptInputStream round-trips multi-chunk backups`() {
        val key = testAesKey()
        val payload = ByteArray(2 * 1024 * 1024 + 12345) { (it xor 0x5A).toByte() }
        val encrypted = ByteArrayOutputStream()
        ChunkedGcmCodec.encryptOutputStream(encrypted, key).use { out ->
            out.write(payload)
        }

        val decrypted = ChunkedGcmCodec.decryptInputStream(
            ByteArrayInputStream(encrypted.toByteArray()),
            key
        ).use { it.readBytes() }
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `tampered chunk ciphertext fails GCM authentication`() {
        val key = testAesKey()
        val payload = ByteArray(64 * 1024) { it.toByte() }
        val encrypted = ByteArrayOutputStream()
        ChunkedGcmCodec.encryptStream(ByteArrayInputStream(payload), encrypted, key)

        val bytes = encrypted.toByteArray()
        bytes[bytes.size - 10] = (bytes[bytes.size - 10].toInt() xor 0xFF).toByte()

        assertThrows(AEADBadTagException::class.java) {
            ChunkedGcmCodec.decryptStream(ByteArrayInputStream(bytes), ByteArrayOutputStream(), key)
        }
    }
}
