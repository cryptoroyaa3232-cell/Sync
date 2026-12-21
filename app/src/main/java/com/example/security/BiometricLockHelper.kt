package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Zero-dependency native BiometricPrompt helper (API 28+) with safe capability checks.
 * Automatically falls back to the PIN keypad on older devices or when biometrics aren't enrolled.
 */
object BiometricLockHelper {

    fun canAuthenticate(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            } else {
                @Suppress("DEPRECATION")
                return runCatching { bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
            }
            runCatching { bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS }.getOrDefault(false)
        } else {
            true
        }
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !canAuthenticate(context)) {
            onError(null)
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onError(null)
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val cancellationSignal = CancellationSignal()
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButton(negativeButtonText, executor) { _, _ ->
                onError(null)
            }
            .build()

        runCatching {
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                        ) {
                            onError(null)
                        } else {
                            onError(errString?.toString())
                        }
                    }

                    override fun onAuthenticationFailed() {
                        // Let the user retry within the system dialog
                    }
                }
            )
        }.onFailure {
            onError(it.message)
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
