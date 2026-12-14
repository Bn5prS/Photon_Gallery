package com.inferno.gallery.data

import android.content.Context
import android.os.Environment
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.inferno.gallery.data.db.VaultMediaEntity
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages Private Space encrypted vault storage inside app-private storage (`filesDir/vault`),
 * with read-only legacy fallback for `.PhotonPrivateSpace` during upgrade migrations.
 */
object VaultPersistentStorage {

    private const val LEGACY_EXTERNAL_DIR_NAME = ".PhotonPrivateSpace"
    private const val VAULT_DIR_NAME = "vault"
    private const val AUTH_FILE_NAME = "vault_auth.json"
    private const val MANIFEST_FILE_NAME = "vault_manifest.enc"
    private val MANIFEST_MAGIC = "PVMNF1".toByteArray(Charsets.US_ASCII)
    private const val PBKDF2_ITERATIONS = 10_000
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val BIO_WRAP_KEY_ALIAS = "photon_vault_bio_dek_wrap"

    @Volatile
    var activeDek: SecretKey? = null

    data class WrappedDek(
        val saltBase64: String,
        val ivBase64: String,
        val cipherBase64: String
    )

    data class BioWrappedDek(
        val ivBase64: String,
        val cipherBase64: String
    )

    data class PersistentAuthRecord(
        val pinHash: String? = null,
        val pinSalt: String? = null,
        val pinWrappedDek: WrappedDek? = null,
        val recoveryHash: String? = null,
        val recoverySalt: String? = null,
        val recoveryWrappedDek: WrappedDek? = null
    )

    fun clearActiveDek() {
        activeDek = null
    }

    /**
     * Read-only lookup for legacy `.PhotonPrivateSpace` on external storage so previously hidden
     * items can be migrated cleanly into app-private storage if still readable.
     */
    fun getLegacyExternalVaultDir(): File? {
        return try {
            val extRoot = Environment.getExternalStorageDirectory() ?: return null
            val dir = File(extRoot, LEGACY_EXTERNAL_DIR_NAME)
            if (dir.exists() && dir.isDirectory && dir.canRead()) dir else null
        } catch (_: Throwable) {
            null
        }
    }

    fun getOrCreateVaultDir(context: Context): File =
        getVaultDirOrNull(context) ?: File(context.cacheDir, VAULT_DIR_NAME).apply { mkdirs() }

    private fun getVaultDirOrNull(context: Context): File? = try {
        val base = context.filesDir ?: return null
        File(base, VAULT_DIR_NAME).apply { mkdirs() }
    } catch (_: Throwable) {
        null
    }

    fun hasPersistentAuth(context: Context? = null): Boolean {
        val record = readAuthRecord(context) ?: return false
        return !record.pinHash.isNullOrBlank() && !record.pinSalt.isNullOrBlank()
    }

    fun hasPersistentRecoveryCode(context: Context? = null): Boolean {
        val record = readAuthRecord(context) ?: return false
        return !record.recoveryHash.isNullOrBlank() && !record.recoverySalt.isNullOrBlank()
    }

    fun generateDek(): SecretKey {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return SecretKeySpec(bytes, "AES")
    }

    private fun deriveWrappingKey(secret: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun wrapDekWithSecret(secret: String, dek: SecretKey): WrappedDek {
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val key = deriveWrappingKey(secret, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(dek.encoded)
        val encoder = Base64.getEncoder()
        return WrappedDek(
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(cipher.iv),
            cipherBase64 = encoder.encodeToString(encrypted)
        )
    }

    fun unwrapDekWithSecret(secret: String, wrapped: WrappedDek): SecretKey? {
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(wrapped.saltBase64.trim())
            val iv = decoder.decode(wrapped.ivBase64.trim())
            val ciphertext = decoder.decode(wrapped.cipherBase64.trim())
            val key = deriveWrappingKey(secret, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val dekBytes = cipher.doFinal(ciphertext)
            SecretKeySpec(dekBytes, "AES")
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateBioWrapKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            (ks.getKey(BIO_WRAP_KEY_ALIAS, null) as? SecretKey)?.let { return it }
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                BIO_WRAP_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    fun wrapDekForBiometrics(dek: SecretKey): BioWrappedDek? {
        return try {
            val wrapKey = getOrCreateBioWrapKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, wrapKey)
            val encrypted = cipher.doFinal(dek.encoded)
            val encoder = Base64.getEncoder()
            BioWrappedDek(
                ivBase64 = encoder.encodeToString(cipher.iv),
                cipherBase64 = encoder.encodeToString(encrypted)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun unwrapDekFromBiometrics(ivBase64: String, cipherBase64: String): SecretKey? {
        return try {
            val wrapKey = getOrCreateBioWrapKey() ?: return null
            val decoder = Base64.getDecoder()
            val iv = decoder.decode(ivBase64.trim())
            val ciphertext = decoder.decode(cipherBase64.trim())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val dekBytes = cipher.doFinal(ciphertext)
            SecretKeySpec(dekBytes, "AES")
        } catch (_: Throwable) {
            null
        }
    }

    private fun WrappedDek.toJson(): JSONObject = JSONObject().apply {
        put("salt", saltBase64)
        put("iv", ivBase64)
        put("cipher", cipherBase64)
    }

    private fun JSONObject?.toWrappedDek(): WrappedDek? {
        if (this == null) return null
        val salt = optString("salt", "")
        val iv = optString("iv", "")
        val cipher = optString("cipher", "")
        if (salt.isBlank() || iv.isBlank() || cipher.isBlank()) return null
        return WrappedDek(salt, iv, cipher)
    }

    fun readAuthRecord(context: Context? = null): PersistentAuthRecord? {
        val dirs = listOfNotNull(
            context?.let { getVaultDirOrNull(it) },
            getLegacyExternalVaultDir()
        )
        for (dir in dirs) {
            val file = File(dir, AUTH_FILE_NAME)
            if (!file.exists() || !file.canRead()) continue
            try {
                val obj = JSONObject(file.readText(Charsets.UTF_8))
                return PersistentAuthRecord(
                    pinHash = obj.optString("pinHash", "").ifBlank { null },
                    pinSalt = obj.optString("pinSalt", "").ifBlank { null },
                    pinWrappedDek = obj.optJSONObject("pinWrappedDek").toWrappedDek(),
                    recoveryHash = obj.optString("recoveryHash", "").ifBlank { null },
                    recoverySalt = obj.optString("recoverySalt", "").ifBlank { null },
                    recoveryWrappedDek = obj.optJSONObject("recoveryWrappedDek").toWrappedDek()
                )
            } catch (_: Throwable) {
                continue
            }
        }
        return null
    }

    fun writeAuthRecord(record: PersistentAuthRecord, context: Context? = null) {
        val dir = context?.let { getVaultDirOrNull(it) } ?: return
        try {
            val file = File(dir, AUTH_FILE_NAME)
            val obj = JSONObject().apply {
                record.pinHash?.let { put("pinHash", it) }
                record.pinSalt?.let { put("pinSalt", it) }
                record.pinWrappedDek?.let { put("pinWrappedDek", it.toJson()) }
                record.recoveryHash?.let { put("recoveryHash", it) }
                record.recoverySalt?.let { put("recoverySalt", it) }
                record.recoveryWrappedDek?.let { put("recoveryWrappedDek", it.toJson()) }
            }
            file.writeText(obj.toString(), Charsets.UTF_8)
        } catch (e: Throwable) {
            Log.w("VaultPersistentStorage", "Failed writing vault auth record", e)
        }
    }

    fun clearPinFromAuthRecord(context: Context) {
        val dir = getVaultDirOrNull(context) ?: return
        val existing = readAuthRecord(context) ?: return
        if (existing.recoveryHash.isNullOrBlank()) {
            runCatching { File(dir, AUTH_FILE_NAME).delete() }
        } else {
            writeAuthRecord(
                existing.copy(pinHash = null, pinSalt = null, pinWrappedDek = null),
                context
            )
        }
    }

    fun saveEncryptedManifest(context: Context, items: List<VaultMediaEntity>, dek: SecretKey) {
        try {
            val dir = getOrCreateVaultDir(context)
            val array = JSONArray()
            for (item in items) {
                array.put(
                    JSONObject().apply {
                        put("originalUri", item.originalUri)
                        put("originalPath", item.originalPath)
                        put("originalBucket", item.originalBucket)
                        put("originalRelativePath", item.originalRelativePath)
                        put("fileName", item.fileName)
                        put("vaultFileName", item.vaultFileName)
                        put("mimeType", item.mimeType ?: JSONObject.NULL)
                        put("isVideo", item.isVideo)
                        put("durationMs", item.durationMs ?: JSONObject.NULL)
                        put("size", item.size)
                        put("dateAdded", item.dateAdded)
                        put("dateModified", item.dateModified)
                        put("dateHidden", item.dateHidden)
                    }
                )
            }
            val plain = array.toString().toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, dek)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain)

            val outFile = File(dir, MANIFEST_FILE_NAME)
            outFile.outputStream().use { out ->
                out.write(MANIFEST_MAGIC)
                out.write(iv)
                out.write(encrypted)
            }
        } catch (e: Throwable) {
            Log.w("VaultPersistentStorage", "Failed writing encrypted vault manifest", e)
        }
    }

    fun loadEncryptedManifest(context: Context, dek: SecretKey): List<VaultMediaEntity> {
        val dirs = listOfNotNull(
            getOrCreateVaultDir(context),
            getLegacyExternalVaultDir()
        )
        for (dir in dirs) {
            val parsed = runCatching { loadEncryptedManifestFromDir(dir, dek) }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return emptyList()
    }

    private fun loadEncryptedManifestFromDir(dir: File, dek: SecretKey): List<VaultMediaEntity> {
        val file = File(dir, MANIFEST_FILE_NAME)
        if (!file.exists() || !file.canRead()) return emptyList()
        val allBytes = file.readBytes()
        val headerLen = MANIFEST_MAGIC.size + GCM_IV_LEN
        if (allBytes.size <= headerLen) return emptyList()
        if (!allBytes.copyOfRange(0, MANIFEST_MAGIC.size).contentEquals(MANIFEST_MAGIC)) return emptyList()

        val iv = allBytes.copyOfRange(MANIFEST_MAGIC.size, headerLen)
        val ciphertext = allBytes.copyOfRange(headerLen, allBytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, dek, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        val array = JSONArray(plain)
        val result = mutableListOf<VaultMediaEntity>()
        val fallbackLegacyDir = getLegacyExternalVaultDir()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val vaultFileName = obj.getString("vaultFileName")
            val existsInDir = File(dir, vaultFileName).exists() ||
                (fallbackLegacyDir != null && File(fallbackLegacyDir, vaultFileName).exists())
            if (!existsInDir) continue
            val mimeType = if (obj.isNull("mimeType")) null else obj.getString("mimeType")
            val durationMs = if (obj.isNull("durationMs")) null else obj.getLong("durationMs")
            result.add(
                VaultMediaEntity(
                    originalUri = obj.optString("originalUri", ""),
                    originalPath = obj.optString("originalPath", ""),
                    originalBucket = obj.optString("originalBucket", "Gallery"),
                    originalRelativePath = obj.optString("originalRelativePath", ""),
                    fileName = obj.getString("fileName"),
                    vaultFileName = vaultFileName,
                    mimeType = mimeType,
                    isVideo = obj.optBoolean("isVideo", false),
                    durationMs = durationMs,
                    size = obj.optLong("size", 0L),
                    dateAdded = obj.optLong("dateAdded", 0L),
                    dateModified = obj.optLong("dateModified", 0L),
                    dateHidden = obj.optLong("dateHidden", System.currentTimeMillis() / 1000L)
                )
            )
        }
        return result
    }
}
