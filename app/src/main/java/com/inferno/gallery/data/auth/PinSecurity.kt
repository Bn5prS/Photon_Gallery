package com.inferno.gallery.data.auth

import android.content.SharedPreferences
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Shared PIN hashing and lockout rules for App Lock and Private Space.
 *
 * The two features keep separate preference files and keys, so the storage keys are
 * passed in instead of being owned by this object.
 */
internal object PinSecurity {
    private const val PBKDF2_ITERATIONS = 10_000
    private const val MAX_ATTEMPTS = 5
    private const val LOCKOUT_DURATION_MS = 30_000L

    fun hashPin(pin: String, saltHex: String): String {
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateSaltHex(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return salt.joinToString("") { "%02x".format(it) }
    }

    fun remainingLockoutSeconds(prefs: SharedPreferences, lockoutKey: String): Int {
        val until = prefs.getLong(lockoutKey, 0L)
        val remainingMs = until - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    /**
     * Updates the failed-attempt counter and returns whether the PIN matched.
     * A correct PIN clears both the counter and any active lockout.
     */
    fun recordAttempt(
        prefs: SharedPreferences,
        matched: Boolean,
        failedAttemptsKey: String,
        lockoutKey: String
    ): Boolean {
        if (matched) {
            prefs.edit()
                .remove(failedAttemptsKey)
                .remove(lockoutKey)
                .apply()
        } else {
            val attempts = prefs.getInt(failedAttemptsKey, 0) + 1
            val editor = prefs.edit().putInt(failedAttemptsKey, attempts)
            if (attempts >= MAX_ATTEMPTS) {
                editor.putLong(lockoutKey, System.currentTimeMillis() + LOCKOUT_DURATION_MS)
                editor.putInt(failedAttemptsKey, 0)
            }
            editor.apply()
        }
        return matched
    }
}
