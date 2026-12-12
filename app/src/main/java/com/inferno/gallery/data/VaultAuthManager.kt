package com.inferno.gallery.data

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import com.inferno.gallery.R
import com.inferno.gallery.data.auth.BiometricAuth
import com.inferno.gallery.data.auth.PinSecurity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages Master PIN and biometric authentication for Private Space.
 * Session-based: call [lock] to re-lock.
 */
class VaultAuthManager {

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    companion object {
        private const val PREFS_NAME = "photon_vault_prefs"
        private const val KEY_PIN_HASH = "vault_pin_hash"
        private const val KEY_PIN_SALT = "vault_pin_salt"
        private const val KEY_RECOVERY_HASH = "vault_recovery_hash"
        private const val KEY_RECOVERY_SALT = "vault_recovery_salt"
        private const val KEY_BIO_DEK_IV = "vault_bio_dek_iv"
        private const val KEY_BIO_DEK_CIPHER = "vault_bio_dek_cipher"
        private const val KEY_FAILED_ATTEMPTS = "vault_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_MS = "vault_lockout_until_ms"
        private const val RECOVERY_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    }

    private fun hashPinLegacy(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashPinPbkdf2(pin: String, saltHex: String): String =
        PinSecurity.hashPin(pin, saltHex)

    private fun generateSaltHex(): String = PinSecurity.generateSaltHex()

    fun isPinConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(KEY_PIN_HASH) || VaultPersistentStorage.hasPersistentAuth(context)
    }

    private fun storeBioWrappedDek(prefs: android.content.SharedPreferences, dek: SecretKey) {
        val bioWrapped = VaultPersistentStorage.wrapDekForBiometrics(dek) ?: return
        prefs.edit()
            .putString(KEY_BIO_DEK_IV, bioWrapped.ivBase64)
            .putString(KEY_BIO_DEK_CIPHER, bioWrapped.cipherBase64)
            .apply()
    }

    private fun restoreBioWrappedDek(context: Context): SecretKey? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val iv = prefs.getString(KEY_BIO_DEK_IV, null) ?: return null
        val cipher = prefs.getString(KEY_BIO_DEK_CIPHER, null) ?: return null
        return VaultPersistentStorage.unwrapDekFromBiometrics(iv, cipher)
    }

    fun savePin(context: Context, pin: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saltHex = generateSaltHex()
        val hash = hashPinPbkdf2(pin, saltHex)
        val dek = VaultPersistentStorage.activeDek ?: VaultPersistentStorage.generateDek().also {
            VaultPersistentStorage.activeDek = it
        }
        val wrappedForPin = VaultPersistentStorage.wrapDekWithSecret(pin, dek)
        val existingPersistent = VaultPersistentStorage.readAuthRecord(context)
        VaultPersistentStorage.writeAuthRecord(
            (existingPersistent ?: VaultPersistentStorage.PersistentAuthRecord()).copy(
                pinHash = hash,
                pinSalt = saltHex,
                pinWrappedDek = wrappedForPin
            ),
            context
        )
        storeBioWrappedDek(prefs, dek)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltHex)
            .putString(KEY_PIN_HASH, hash)
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_UNTIL_MS)
            .apply()
    }

    fun getRemainingLockoutSeconds(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return PinSecurity.remainingLockoutSeconds(prefs, KEY_LOCKOUT_UNTIL_MS)
    }

    private fun recordAuthOutcome(prefs: android.content.SharedPreferences, matched: Boolean): Boolean =
        PinSecurity.recordAttempt(prefs, matched, KEY_FAILED_ATTEMPTS, KEY_LOCKOUT_UNTIL_MS)

    fun verifyPin(context: Context, pin: String): Boolean {
        if (getRemainingLockoutSeconds(context) > 0) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val localHash = prefs.getString(KEY_PIN_HASH, null)
        val localSalt = prefs.getString(KEY_PIN_SALT, null)
        val persistent = VaultPersistentStorage.readAuthRecord(context)

        val storedHash = localHash ?: persistent?.pinHash ?: return false
        val saltHex = localSalt ?: persistent?.pinSalt

        val matched = if (saltHex != null) {
            hashPinPbkdf2(pin, saltHex) == storedHash
        } else {
            val legacyMatch = hashPinLegacy(pin) == storedHash
            if (legacyMatch) {
                // Transparently upgrade legacy unsalted SHA-256 PIN to salted PBKDF2
                savePin(context, pin)
            }
            legacyMatch
        }

        if (matched) {
            // Restore DEK into memory from persistent auth or bio wrapper, or create if upgrading
            val unwrapped = persistent?.pinWrappedDek?.let {
                VaultPersistentStorage.unwrapDekWithSecret(pin, it)
            } ?: restoreBioWrappedDek(context)

            if (unwrapped != null) {
                VaultPersistentStorage.activeDek = unwrapped
                storeBioWrappedDek(prefs, unwrapped)
                if (localHash == null) {
                    // Sync persistent auth back into local prefs after Clear Data / Reinstall
                    prefs.edit()
                        .putString(KEY_PIN_HASH, storedHash)
                        .apply {
                            if (saltHex != null) putString(KEY_PIN_SALT, saltHex)
                            if (!persistent?.recoveryHash.isNullOrBlank() && !persistent?.recoverySalt.isNullOrBlank()) {
                                putString(KEY_RECOVERY_HASH, persistent?.recoveryHash)
                                putString(KEY_RECOVERY_SALT, persistent?.recoverySalt)
                            }
                        }
                        .apply()
                }
            } else if (saltHex != null && persistent?.pinWrappedDek == null) {
                // First upgrade from pre-persistent v4.0.0: generate DEK and wrap for persistent storage
                val freshDek = VaultPersistentStorage.generateDek()
                VaultPersistentStorage.activeDek = freshDek
                storeBioWrappedDek(prefs, freshDek)
                VaultPersistentStorage.writeAuthRecord(
                    (persistent ?: VaultPersistentStorage.PersistentAuthRecord()).copy(
                        pinHash = storedHash,
                        pinSalt = saltHex,
                        pinWrappedDek = VaultPersistentStorage.wrapDekWithSecret(pin, freshDek),
                        recoveryHash = prefs.getString(KEY_RECOVERY_HASH, null),
                        recoverySalt = prefs.getString(KEY_RECOVERY_SALT, null)
                    ),
                    context
                )
            }
        }

        return recordAuthOutcome(prefs, matched)
    }

    fun hasRecoveryCode(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return (prefs.contains(KEY_RECOVERY_HASH) && prefs.contains(KEY_RECOVERY_SALT)) ||
            VaultPersistentStorage.hasPersistentRecoveryCode(context)
    }

    /**
     * Generates a 16-character recovery code formatted as XXXX-XXXX-XXXX-XXXX,
     * stores its salted PBKDF2 hash, and returns the plaintext code once for the user to save.
     */
    fun generateAndSaveRecoveryCode(context: Context): String {
        val rng = SecureRandom()
        val raw = StringBuilder(16)
        repeat(16) {
            raw.append(RECOVERY_ALPHABET[rng.nextInt(RECOVERY_ALPHABET.length)])
        }
        val normalized = raw.toString()
        val formatted = normalized.chunked(4).joinToString("-")

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saltHex = generateSaltHex()
        val hash = hashPinPbkdf2(normalized, saltHex)
        val dek = VaultPersistentStorage.activeDek ?: restoreBioWrappedDek(context)
        val wrappedForRecovery = dek?.let { VaultPersistentStorage.wrapDekWithSecret(normalized, it) }
        val existingPersistent = VaultPersistentStorage.readAuthRecord(context)
        VaultPersistentStorage.writeAuthRecord(
            (existingPersistent ?: VaultPersistentStorage.PersistentAuthRecord()).copy(
                recoveryHash = hash,
                recoverySalt = saltHex,
                recoveryWrappedDek = wrappedForRecovery ?: existingPersistent?.recoveryWrappedDek
            ),
            context
        )
        prefs.edit()
            .putString(KEY_RECOVERY_SALT, saltHex)
            .putString(KEY_RECOVERY_HASH, hash)
            .apply()

        return formatted
    }

    fun verifyRecoveryCode(context: Context, input: String): Boolean {
        if (getRemainingLockoutSeconds(context) > 0) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val persistent = VaultPersistentStorage.readAuthRecord(context)
        val storedHash = prefs.getString(KEY_RECOVERY_HASH, null) ?: persistent?.recoveryHash ?: return false
        val saltHex = prefs.getString(KEY_RECOVERY_SALT, null) ?: persistent?.recoverySalt ?: return false

        val normalized = input.uppercase().replace("-", "").replace(" ", "").trim()
        if (normalized.isEmpty()) return false

        val matched = hashPinPbkdf2(normalized, saltHex) == storedHash
        if (matched) {
            val unwrapped = persistent?.recoveryWrappedDek?.let {
                VaultPersistentStorage.unwrapDekWithSecret(normalized, it)
            } ?: restoreBioWrappedDek(context)
            if (unwrapped != null) {
                VaultPersistentStorage.activeDek = unwrapped
                storeBioWrappedDek(prefs, unwrapped)
            }
        }
        return recordAuthOutcome(prefs, matched)
    }

    fun resetPin(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_BIO_DEK_IV)
            .remove(KEY_BIO_DEK_CIPHER)
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_UNTIL_MS)
            .apply()
        VaultPersistentStorage.clearPinFromAuthRecord(context)
    }

    fun unlock() {
        _isAuthenticated.value = true
    }

    /** Lock the vault manually. */
    fun lock() {
        _isAuthenticated.value = false
        VaultPersistentStorage.clearActiveDek()
    }

    /**
     * Returns the allowed authenticators bitmask.
     * When a custom Vault PIN is configured, strictly BIOMETRIC_STRONG is returned.
     * DEVICE_CREDENTIAL must NEVER be allowed when custom PIN is configured,
     * preventing lockscreen PIN / pattern bypass of the vault.
     */
    fun getAllowedAuthenticators(hasCustomPin: Boolean): Int {
        return if (hasCustomPin) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    /**
     * Check if strong biometrics are available and enrolled on the device.
     */
    fun canAuthenticateWithBiometrics(context: Context): Boolean =
        BiometricAuth.canAuthenticateStrong(context)

    /**
     * Trigger biometric authentication on demand.
     * When a custom Vault PIN is configured, DEVICE_CREDENTIAL is NEVER allowed,
     * strictly requiring BIOMETRIC_STRONG to prevent lockscreen PIN bypass.
     */
    fun authenticateWithBiometrics(
        activity: FragmentActivity,
        title: String = "",
        subtitle: String = "",
        negativeButtonText: String = "",
        unlockSession: Boolean = true,
        onSuccess: () -> Unit = {},
        onNegativeButton: () -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        val resolvedTitle = title.ifEmpty { activity.getString(R.string.vault_title) }
        val resolvedSubtitle = subtitle.ifEmpty { activity.getString(R.string.vault_auth_subtitle) }
        val resolvedNegativeText = negativeButtonText.ifEmpty { activity.getString(R.string.auth_use_pin) }
        val hasCustomPin = isPinConfigured(activity)
        val biometricManager = BiometricManager.from(activity)

        if (hasCustomPin) {
            val canBio = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            if (canBio != BiometricManager.BIOMETRIC_SUCCESS) {
                // Biometrics not available/enrolled; fallback to PIN
                onNegativeButton()
                return
            }
        }

        BiometricAuth.authenticate(
            activity = activity,
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            negativeButtonText = resolvedNegativeText,
            allowDeviceCredential = !hasCustomPin,
            onSuccess = {
                if (VaultPersistentStorage.activeDek == null) {
                    VaultPersistentStorage.activeDek = restoreBioWrappedDek(activity)
                }
                if (hasCustomPin && VaultPersistentStorage.activeDek == null) {
                    // DEK cannot be unwrapped with biometrics alone (e.g. after Clear Data or biometric re-enrollment)
                    onNegativeButton()
                } else {
                    if (unlockSession) {
                        _isAuthenticated.value = true
                    }
                    onSuccess()
                }
            },
            onNegativeButton = onNegativeButton,
            onFailure = onFailure
        )
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "",
        subtitle: String = "",
        negativeButtonText: String = "",
        unlockSession: Boolean = true,
        onSuccess: () -> Unit = {},
        onNegativeButton: () -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        authenticateWithBiometrics(
            activity = activity,
            title = title,
            subtitle = subtitle,
            negativeButtonText = negativeButtonText,
            unlockSession = unlockSession,
            onSuccess = onSuccess,
            onNegativeButton = onNegativeButton,
            onFailure = onFailure
        )
    }

    /**
     * Requires a configured Private Space PIN before hiding media, then authenticates with
     * biometrics or delegates to the PIN dialog. Never unlocks the full UI session.
     */
    fun authenticateForHide(
        activity: FragmentActivity,
        itemCount: Int,
        onAuthenticated: () -> Unit,
        onRequirePinDialog: (() -> Unit) -> Unit
    ) {
        if (!isPinConfigured(activity)) {
            android.widget.Toast.makeText(
                activity,
                activity.getString(R.string.vault_setup_pin_first),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val subtitleText = if (itemCount == 1) {
            activity.getString(R.string.vault_move_auth_subtitle_one)
        } else {
            activity.getString(R.string.vault_move_auth_subtitle_many, itemCount)
        }
        authenticateWithBiometrics(
            activity = activity,
            title = activity.getString(R.string.vault_move_auth_title),
            subtitle = subtitleText,
            negativeButtonText = activity.getString(R.string.auth_use_pin),
            unlockSession = false,
            onSuccess = onAuthenticated,
            onNegativeButton = { onRequirePinDialog(onAuthenticated) },
            onFailure = { err ->
                if (err.isNotBlank()) {
                    android.widget.Toast.makeText(activity, err, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}
