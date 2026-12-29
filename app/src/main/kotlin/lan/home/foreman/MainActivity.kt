package lan.home.foreman

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import lan.home.foreman.ui.Root
import lan.home.foreman.ui.theme.SiloTheme

/** Keeps the app's state while Android recreates the activity. */
class AppModel(context: Context) : ViewModel() {
    val app = App(viewModelScope, ServerStore(context))
    private val network = context.getSystemService(ConnectivityManager::class.java)
    private val watch = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) = changed()
        override fun onLost(n: Network) = changed()
        override fun onLinkPropertiesChanged(n: Network, p: LinkProperties) = changed()
        private fun changed() { app.recheck() }
    }
    init { network.registerDefaultNetworkCallback(watch) }
    override fun onCleared() = network.unregisterNetworkCallback(watch)
}

class MainActivity : ComponentActivity() {
    private lateinit var app: App

    override fun onStart() { super.onStart(); app.recheck() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        app = ViewModelProvider(this, viewModelFactory { initializer { AppModel(applicationContext) } })[AppModel::class.java].app
        setContent { SiloTheme { Root(app) } }
    }
}
