package app.finanzas.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide lock state (docs/12 F13). Locked at process start and after five minutes in
 * the background. Observes ProcessLifecycleOwner so activity recreation does not relock.
 */
class AppLock(private val clock: () -> Long = System::currentTimeMillis) : DefaultLifecycleObserver {
    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()
    private var backgroundAtMs: Long? = null

    override fun onStop(owner: LifecycleOwner) {
        backgroundAtMs = clock()
    }

    override fun onStart(owner: LifecycleOwner) {
        val since = backgroundAtMs ?: return
        if (shouldRelock(since, clock())) _locked.value = true
    }

    fun unlock() {
        backgroundAtMs = null
        _locked.value = false
    }

    companion object {
        const val TIMEOUT_MS = 5L * 60L * 1000L

        fun shouldRelock(backgroundAtMs: Long, nowMs: Long): Boolean = nowMs - backgroundAtMs >= TIMEOUT_MS
    }
}
