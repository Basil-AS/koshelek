package app.koshelek.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/** Thin wrapper around platform BiometricPrompt (API 29+) without GMS or external dependencies. */
object AppLock {
    fun isDeviceSecure(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        return keyguard?.isDeviceSecure == true
    }

    fun authenticate(
        activity: Activity,
        title: String = "Разблокировать Koshelek",
        subtitle: String = "Подтвердите личность для доступа к картам",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ): CancellationSignal {
        val cancellationSignal = CancellationSignal()
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                ) {
                    onError(errString?.toString().orEmpty().ifBlank { "Не удалось подтвердить личность" })
                } else {
                    onError("Вход отменён")
                }
            }
        }

        try {
            builder.build().authenticate(
                cancellationSignal,
                ContextCompat.getMainExecutor(activity),
                callback,
            )
        } catch (error: Exception) {
            onError(error.message ?: "Биометрия временно недоступна")
        }
        return cancellationSignal
    }
}
