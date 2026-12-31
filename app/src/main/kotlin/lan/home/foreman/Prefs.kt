package lan.home.foreman

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What is set for the app itself, on this phone only. */
class Prefs(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    /** Empty follows the phone. */
    var language by mutableStateOf(p.getString("language", "").orEmpty()); private set
    /** "light", "dark", or empty to follow the phone. Silo itself is dark, so that is what a new app is. */
    var theme by mutableStateOf(p.getString("theme", "dark").orEmpty()); private set
    /** The colours of the phone's wallpaper instead of Silo's. */
    var wallpaper by mutableStateOf(p.getBoolean("wallpaper", false)); private set
    /** Ask for the fingerprint or the screen lock before the app shows anything. */
    var lock by mutableStateOf(p.getBoolean("lock", false)); private set
    /** How many seconds the app may be out of sight before it locks. */
    var lockAfter by mutableIntStateOf(p.getInt("lockAfter", 60)); private set
    var notify by mutableStateOf(p.getBoolean("notify", false)); private set
    /** Minutes between two looks at the servers. */
    var every by mutableIntStateOf(p.getInt("every", 15)); private set
    /** The kinds of news that are switched off. */
    var quiet by mutableStateOf(p.getStringSet("quiet", emptySet())!!.toSet()); private set

    fun language(v: String) { language = v; p.edit().putString("language", v).apply() }
    fun theme(v: String) { theme = v; p.edit().putString("theme", v).apply() }
    fun wallpaper(v: Boolean) { wallpaper = v; p.edit().putBoolean("wallpaper", v).apply() }
    fun lock(v: Boolean) { lock = v; p.edit().putBoolean("lock", v).commit() }
    fun lockAfter(v: Int) { lockAfter = v; p.edit().putInt("lockAfter", v).apply() }
    fun notify(v: Boolean) { notify = v; p.edit().putBoolean("notify", v).apply() }
    fun every(v: Int) { every = v; p.edit().putInt("every", v).apply() }
    fun quiet(kind: String, off: Boolean) { quiet = if (off) quiet + kind else quiet - kind; p.edit().putStringSet("quiet", quiet).apply() }
}
