package im.veasna.lite

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import im.veasna.lite.data.Engine

class VeasnaApp : Application() {
    lateinit var engine: Engine
        private set

    override fun onCreate() {
        super.onCreate()
        engine = Engine(this)
        Notifier.channels(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                engine.foreground = true
                engine.launch { engine.messenger.wake(); engine.updateLeaseRank() }
            }

            override fun onStop(owner: LifecycleOwner) {
                engine.foreground = false
            }
        })
    }
}
