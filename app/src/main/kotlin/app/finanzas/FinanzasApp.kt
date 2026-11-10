package app.finanzas

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner

class FinanzasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(container.appLock)
    }
}
