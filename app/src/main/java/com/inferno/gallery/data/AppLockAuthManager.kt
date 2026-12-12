package com.inferno.gallery.data

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.inferno.gallery.data.auth.BiometricAuth
import com.inferno.gallery.data.auth.PinSecurity

/**
 * Manages the custom 4-digit PIN and strong biometric authentication for App Lock.
 * Credentials are stored separately from Private Space in [PREFS_NAME].
 */
class AppLockAuthManager {

    companion object {
        private const val PREFS_NAME = "photon_app_lock_prefs"
        private const val KEY_PIN_HASH = "app_lock_pin_hash"
        private const val KEY_PIN_SALT = "app_lock_pin_salt"
        private const val KEY_FAILED_ATTEMPTS = "app_lock_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_MS = "app_lock_lockout_until_ms"
    }

    fun isPinConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(KEY_PIN_HASH) && prefs.contains(KEY_PIN_SALT)
    }

    fun savePin(context: Context, pin: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saltHex = PinSecurity.generateSaltHex()
        val hash = PinSecurity.hashPin(pin, saltHex)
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

    fun verifyPin(context: Context, pin: String): Boolean {
        if (getRemainingLockoutSeconds(context) > 0) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltHex = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val matched = PinSecurity.hashPin(pin, saltHex) == storedHash
        return PinSecurity.recordAttempt(prefs, matched, KEY_FAILED_ATTEMPTS, KEY_LOCKOUT_UNTIL_MS)
    }

    fun resetPin(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_UNTIL_MS)
            .apply()
    }

    fun canAuthenticateWithBiometrics(context: Context): Boolean =
        BiometricAuth.canAuthenticateStrong(context)

    /**
     * Triggers strong biometric authentication. Strictly uses BIOMETRIC_STRONG so the
     * system lockscreen credential cannot bypass the app's custom PIN.
     */
    fun authenticateWithBiometrics(
        activity: FragmentActivity,
        title: String = "Unlock Photon Gallery",
        subtitle: String = "Authenticate to access your photos",
        negativeButtonText: String = "Use PIN",
        onSuccess: () -> Unit,
        onNegativeButton: () -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        if (!canAuthenticateWithBiometrics(activity)) {
            onNegativeButton()
            return
        }
        BiometricAuth.authenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            negativeButtonText = negativeButtonText,
            allowDeviceCredential = false,
            onSuccess = onSuccess,
            onNegativeButton = onNegativeButton,
            onFailure = onFailure
        )
    }
}
