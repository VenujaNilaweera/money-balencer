package com.moneybalancer.app.lock

import android.content.Context
import android.os.SystemClock
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationRequest.Companion.biometricRequest
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.moneybalancer.app.settings.AppSettings

/** Long enough to pick a photo or check a message without having to unlock again. */
private const val AWAY_MS = 30_000

/** Whether the app is locked right now. A freshly started app is, when the lock is turned on. */
class AppLock(private val settings: AppSettings) {
    var isLocked by mutableStateOf(settings.lockOn)
        private set
    private var leftAt: Long? = null

    fun onLeave() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun onReturn() {
        val away = SystemClock.elapsedRealtime() - (leftAt ?: return)
        if (settings.lockOn && away > AWAY_MS) isLocked = true
    }

    fun unlock() {
        isLocked = false
    }
}

/** False when the phone itself has no fingerprint, face, PIN, pattern or password. */
fun canLock(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) ==
        BiometricManager.BIOMETRIC_SUCCESS

/** Asks for the fingerprint, with the phone's PIN, pattern or password as the other way in. */
@Composable
fun rememberIdentityCheck(title: String, onConfirmed: () -> Unit): () -> Unit {
    val confirmed by rememberUpdatedState(onConfirmed)
    val launcher = rememberAuthenticationLauncher { result -> if (result.isSuccess()) confirmed() }
    return {
        launcher.launch(
            biometricRequest(title, Biometric.Fallback.DeviceCredential) {
                setMinStrength(Biometric.Strength.Class2)
                setIsConfirmationRequired(false)
            },
        )
    }
}
