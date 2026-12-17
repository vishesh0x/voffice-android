package `in`.visheshraghuvanshi.voffice.core

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/**
 * App lock: when it is on, the app asks for the fingerprint, face or screen lock of the device when it starts and when it comes back
 * after [GRACE_MS] away. The system's own prompt does the check (framework BiometricPrompt, no extra library); the app keeps no PIN.
 */
object AppLock {
    /** Short trips away (a file picker, the camera, a quick look at a message) do not lock the app. */
    const val GRACE_MS = 60_000L

    /** True when the device has a screen lock, so the system can check who is there. Without one the lock cannot be turned on. */
    fun canUse(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Shows the system prompt; [onResult] gets true when the user passed it, false when they cancelled or it failed for good. */
    fun authenticate(activity: Activity, title: String, onResult: (Boolean) -> Unit) {
        val prompt = BiometricPrompt.Builder(activity).setTitle(title).apply {
            if (Build.VERSION.SDK_INT >= 30) setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") setDeviceCredentialAllowed(true)
        }.build()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onResult(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onResult(false)
        }
        runCatching { prompt.authenticate(CancellationSignal(), activity.mainExecutor, callback) }.onFailure { onResult(false) }
    }
}
