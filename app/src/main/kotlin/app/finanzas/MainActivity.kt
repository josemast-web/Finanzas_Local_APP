package app.finanzas

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finanzas.ui.LockGate
import app.finanzas.ui.theme.FinanzasTheme
import kotlinx.coroutines.flow.map

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // FLAG_SECURE on by default: no screenshots or recents thumbnails (docs/03, docs/11).
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FinanzasApp).container
        setContent {
            val flow = remember { container.settings.settings.map { it.options } }
            val options by flow.collectAsStateWithLifecycle(initialValue = null)
            FinanzasTheme(options ?: app.finanzas.domain.UserOptions()) {
                LockGate(container.appLock)
            }
        }
    }
}
