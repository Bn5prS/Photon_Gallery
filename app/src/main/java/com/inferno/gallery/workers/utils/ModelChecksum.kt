package com.inferno.gallery.workers.utils

import java.io.File
import java.security.MessageDigest

/**
 * Verifies downloaded model files against their published SHA-256 checksum.
 * Runs on the worker's IO dispatcher; callers are responsible for threading.
 */
internal object ModelChecksum {

    fun verify(file: File, expectedSha256: String): Boolean {
        if (expectedSha256.isBlank()) return true
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var read = input.read(buffer)
                while (read > 0) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            actual.equals(expectedSha256, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }
}
