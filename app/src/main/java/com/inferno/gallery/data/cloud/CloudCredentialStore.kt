package com.inferno.gallery.data.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CloudCredentials(
    val username: String = "",
    val password: String = ""
) {
    val isEmpty: Boolean get() = username.isBlank() && password.isBlank()
}

/**
 * Stores Copyparty WebDAV credentials encrypted at rest using an Android Keystore
 * AES-256-GCM hardware-backed key (no deprecated Jetpack Security wrapper needed).
 */
class CloudCredentialStore private constructor(private val appContext: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "photon_cloud_webdav_creds_v1"
        private const val PREFS_NAME = "photon_cloud_secrets"
        private const val KEY_USERNAME_ENC = "username_enc"
        private const val KEY_PASSWORD_ENC = "password_enc"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        @Volatile
        private var INSTANCE: CloudCredentialStore? = null

        fun getInstance(context: Context): CloudCredentialStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CloudCredentialStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrEmpty()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }

    @Synchronized
    fun saveCredentials(username: String, password: String) {
        prefs.edit()
            .putString(KEY_USERNAME_ENC, encrypt(username.trim()))
            .putString(KEY_PASSWORD_ENC, encrypt(password))
            .apply()
    }

    @Synchronized
    fun loadCredentials(): CloudCredentials {
        return CloudCredentials(
            username = decrypt(prefs.getString(KEY_USERNAME_ENC, null)),
            password = decrypt(prefs.getString(KEY_PASSWORD_ENC, null))
        )
    }

    @Synchronized
    fun clearCredentials() {
        prefs.edit().clear().apply()
    }
}
