package im.veasna.lite

import android.app.Application
import android.net.wifi.WifiManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import im.veasna.lite.data.Engine

class VeasnaApp : Application() {
    lateinit var engine: Engine
        private set

    /**
     * Lets the app hear Quick Drop's "I'm here" messages from other devices on the Wi-Fi. Held only
     * while the app is on screen: being found by others needs no lock.
     */
    private val multicast: WifiManager.MulticastLock? by lazy {
        getSystemService(WifiManager::class.java)?.createMulticastLock("veasna-quick-drop")?.apply { setReferenceCounted(false) }
    }

    override fun onCreate() {
        super.onCreate()
        engine = Engine(this)
        Notifier.channels(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                engine.foreground = true
                try { multicast?.acquire() } catch (_: Exception) {}
                engine.launch { engine.messenger.wake(); engine.updateLeaseRank() }
            }

            override fun onStop(owner: LifecycleOwner) {
                engine.foreground = false
                try { multicast?.release() } catch (_: Exception) {}
            }
        })
    }
}
