package app.finanzas

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import app.finanzas.ui.LockGate
import app.finanzas.ui.theme.FinanzasTheme

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // FLAG_SECURE on by default: no screenshots or recents thumbnails (docs/03, docs/11).
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val lock = (application as FinanzasApp).container.appLock
        setContent {
            FinanzasTheme {
                LockGate(lock)
            }
        }
    }
}
