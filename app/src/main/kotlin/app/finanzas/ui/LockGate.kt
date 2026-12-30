package app.finanzas.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finanzas.R
import app.finanzas.security.AppLock
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import app.finanzas.ui.components.BrandMark
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSpacing

/** Shows no data until authentication succeeds (UI-02). The lock screen shows no amounts or counts. */
@Composable
fun LockGate(lock: AppLock) {
    val locked by lock.locked.collectAsStateWithLifecycle()
    // Keeps the route and scroll positions while locked. No data stays composed behind the lock.
    val session = rememberSaveableStateHolder()
    if (locked) {
        LockScreen(onUnlocked = lock::unlock)
    } else {
        session.SaveableStateProvider("session") { AppRoot() }
    }
}

object DeviceSecurity {
    /** Strong biometric or credential on API 30+; weak biometric or credential below (androidx.biometric rules). */
    val authenticators: Int =
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.R
        ) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }

    fun canAuthenticate(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun isDeviceSecure(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Prompts for biometric or device credential. Without a secure lock (D17) it proceeds directly. */
    fun authenticate(activity: FragmentActivity, title: String, onResult: (Boolean) -> Unit) {
        if (!canAuthenticate(activity) && !isDeviceSecure(activity)) {
            onResult(true)
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                AppLog.error(DiagnosticCode.AUTH_FAILED)
                onResult(false)
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(authenticators).build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}

@Composable
private fun LockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val hostActivity = LocalActivity.current as? FragmentActivity
    val spacing = LocalSpacing.current
    val canAuth = remember { DeviceSecurity.canAuthenticate(context) || DeviceSecurity.isDeviceSecure(context) }
    var failed by remember { mutableStateOf(false) }
    val title = stringResource(R.string.lock_prompt_title)
    val prompt = {
        val activity = hostActivity
        if (activity != null) {
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    failed = false
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    AppLog.error(DiagnosticCode.AUTH_FAILED)
                    failed = true
                }
            }
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setAllowedAuthenticators(DeviceSecurity.authenticators)
                .build()
            BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
        }
    }
    if (canAuth) LaunchedEffect(Unit) { prompt() }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            BrandMark(Modifier.padding(top = spacing.xl).size(spacing.xxxl))
            if (canAuth) {
                Text(
                    stringResource(R.string.lock_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(stringResource(R.string.lock_body), style = MaterialTheme.typography.bodyLarge)
                if (failed) Text(stringResource(R.string.lock_failed), color = MaterialTheme.colorScheme.error)
                Button(onClick = prompt, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
                    Text(stringResource(R.string.lock_unlock))
                }
            } else {
                // D17: no secure lock on the device; continue only after explicit acknowledgement, every launch.
                Text(
                    stringResource(R.string.lock_insecure_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = spacing.xl)
                )
                WarningBanner(stringResource(R.string.lock_insecure_body))
                OutlinedButton(onClick = onUnlocked, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)) {
                    Text(stringResource(R.string.lock_insecure_continue))
                }
            }
        }
    }
}
