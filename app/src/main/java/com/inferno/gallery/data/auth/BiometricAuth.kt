package com.inferno.gallery.data.auth

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Thin wrapper around [BiometricPrompt] shared by App Lock and Private Space.
 *
 * Callers own the post-auth work (session flags, vault key unwrapping) and the
 * decision whether device credentials may be used as a fallback.
 */
internal object BiometricAuth {
    fun canAuthenticateStrong(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        allowDeviceCredential: Boolean,
        onSuccess: () -> Unit,
        onNegativeButton: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when {
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON -> onNegativeButton()
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED -> onFailure(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    // The prompt stays open so the user can retry.
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                if (allowDeviceCredential) {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                }
            )
            .apply {
                if (!allowDeviceCredential) setNegativeButtonText(negativeButtonText)
            }
            .build()

        prompt.authenticate(info)
    }
}
