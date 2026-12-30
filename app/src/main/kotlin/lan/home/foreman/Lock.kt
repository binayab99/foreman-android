package lan.home.foreman

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Whether the app locks when it comes back after [awayMs] out of sight. */
fun locksAfter(on: Boolean, afterSeconds: Int, awayMs: Long) = on && awayMs >= afterSeconds * 1000L

/** Whether this phone has a fingerprint, face or screen lock to ask for. */
fun canLock(c: android.content.Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Asks who is holding the phone. Before Android 11 through the phone's own lock screen, which [ask] opens. */
fun prove(a: Activity, ask: (android.content.Intent) -> Unit, done: () -> Unit) {
    val title = tr("Unlock Foreman")
    if (Build.VERSION.SDK_INT >= 30) BiometricPrompt.Builder(a).setTitle(title).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build()
        .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = done() })
    else @Suppress("DEPRECATION") a.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null)?.let(ask) ?: done()
}
