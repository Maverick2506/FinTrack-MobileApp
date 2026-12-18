package com.example.security

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricAvailability {
    /** Fingerprint, face unlock, or secure device credential is enrolled and ready to verify. */
    READY,
    /** Device supports biometrics/security, but the user has not enrolled a fingerprint, face, or screen lock yet. */
    NONE_ENROLLED,
    /** Device has no biometric hardware or security sensors. */
    NO_HARDWARE,
    /** Hardware is temporarily unavailable or requires a security update. */
    UNAVAILABLE
}

/**
 * Wraps AndroidX BiometricManager and BiometricPrompt with API-level safe authenticator flags
 * supporting Fingerprint (Strong), Face Unlock (Strong/Weak), and OS Device Credential fallback.
 */
object BiometricAuthManager {

    /**
     * Authenticator bitmask compatible with both API 30+ and API 26–29.
     * On API 30+, combining BIOMETRIC_STRONG | BIOMETRIC_WEAK | DEVICE_CREDENTIAL enables
     * fingerprint, face unlock, and PIN/pattern/password fallback cleanly.
     * On API 26–29, BiometricPrompt disallows BIOMETRIC_STRONG + DEVICE_CREDENTIAL together,
     * so BIOMETRIC_WEAK | DEVICE_CREDENTIAL is used per AndroidX Biometric specification.
     */
    fun allowedAuthenticators(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }

    fun checkAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(allowedAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.READY
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricAvailability.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricAvailability.UNAVAILABLE
            else -> BiometricAvailability.UNAVAILABLE
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock FinTrack",
        subtitle: String = "Use your fingerprint, face, or device passcode to access your finances",
        onSuccess: () -> Unit,
        onError: (message: String, isUserCancellation: Boolean) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                val friendlyMessage = when (errorCode) {
                    BiometricPrompt.ERROR_LOCKOUT ->
                        "Too many failed attempts. Wait 30 seconds or use your device passcode."
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
                        "Biometrics locked by Android. Unlock with your device PIN or password."
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL ->
                        "No fingerprint, face, or screen lock is set up on this device."
                    else -> if (cancelled) {
                        "Verification cancelled. Tap below to try again."
                    } else {
                        errString.toString().ifBlank { "Authentication failed. Please try again." }
                    }
                }
                onError(friendlyMessage, cancelled)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // Android keeps the prompt open for retries; no terminal state change here.
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators())
            .setConfirmationRequired(false)
            .build()

        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Unable to launch biometric prompt.", false)
        }
    }

    fun buildEnrollIntent(): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
            putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, allowedAuthenticators())
        }
    } else {
        Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
}
