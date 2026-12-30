package lan.home.foreman

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The one [App] of the process. The pages and the checks in the background share it, so that no sign-in is renewed twice at once. */
object Hub {
    private var made: App? = null

    /** Only from the main thread. */
    fun app(context: Context): App = made ?: context.applicationContext.let { c ->
        val prefs = Prefs(c); Tr.use(c, prefs.language)
        App(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), ServerStore(c), prefs).also { app ->
            made = app
            c.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: Network) = app.recheck()
                override fun onLost(n: Network) = app.recheck()
                override fun onLinkPropertiesChanged(n: Network, p: LinkProperties) = app.recheck()
            })
        }
    }
}
