package lan.home.foreman

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import lan.home.foreman.ui.LockScreen
import lan.home.foreman.ui.Root
import lan.home.foreman.ui.theme.SiloTheme
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

class MainActivity : ComponentActivity() {
    private lateinit var app: App
    // Here rather than on a page: the app may lock while Android's own screens are open, and the answer must still arrive.
    private val proof = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) app.unlock() }
    private val file = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { app.picked(it) }
    private val allow = registerForActivityResult(ActivityResultContracts.RequestPermission()) { app.allowed(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        app = Hub.app(this)
        // Before the window exists, so that nothing dark flashes between the opening screen and the first page.
        setTheme(Shade.of(app.prefs).style)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        app.screen = this
        app.pickFile = { file.launch(it) }; app.askToTell = { if (Build.VERSION.SDK_INT >= 33) allow.launch(android.Manifest.permission.POST_NOTIFICATIONS) else app.allowed(Watch.mayTell(this)) }
        if (savedInstanceState == null) follow(intent)
        Watch.shortcuts(this); Watch.arrange(this)
        Shade.opening(this, app.prefs); Shade.close(this)
        setContent {
            SiloTheme(app.prefs) {
                // What was typed on a page survives the lock.
                val pages = rememberSaveableStateHolder()
                if (app.locked) LockScreen(::unlock) else pages.SaveableStateProvider("pages") { Root(app) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }
    private fun follow(i: Intent?) { val route = i?.getStringExtra("route") ?: return; app.follow(i.getStringExtra("server").orEmpty(), route) }

    fun unlock() { if (canLock(this)) prove(this, { proof.launch(it) }) { app.unlock() } else app.unlock() }

    /** Keeps the pages out of the list of recent apps while the lock is on. */
    fun hide(on: Boolean) = if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!on) else if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    override fun onStart() {
        super.onStart(); app.recheck(); hide(app.prefs.lock)
        if (app.leftAt > 0 && locksAfter(app.prefs.lock, app.prefs.lockAfter, SystemClock.elapsedRealtime() - app.leftAt)) app.locked = true
        app.leftAt = 0
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) { app.leftAt = SystemClock.elapsedRealtime(); if (app.prefs.lock && app.prefs.lockAfter == 0) app.locked = true }
        if (Widget.used(this)) Watch.soon(this)
    }

    override fun onDestroy() { if (app.screen === this) { app.screen = null; app.pickFile = null; app.askToTell = null }; super.onDestroy() }
}
