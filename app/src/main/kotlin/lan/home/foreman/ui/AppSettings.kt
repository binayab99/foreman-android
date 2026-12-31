package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import lan.home.foreman.*
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign

/** What is set for the app on this phone. */
@Composable
fun AppSettingsPage() {
    val app = LocalApp.current; val c = LocalContext.current; val p = app.prefs
    Page("App settings") {
        item(key = "look") {
            SettingsSection("Appearance", footer = if (wallpaperColors) "Wallpaper colors replace Silo's blue. Green, orange and red keep their meaning." else null) {
                val kinds = listOf("" to "Same as the phone", "light" to "Light", "dark" to "Dark"); val at = kinds.indexOfFirst { it.first == p.theme }.coerceAtLeast(0)
                fun shown() { app.screen?.let { Shade.opening(it, p) }; Widget.show(c) }
                SettingsIndexedDropdownRow("Theme", kinds[at].second, kinds.map { it.second }, at, { p.theme(kinds[it].first); shown() }, icon = Icons.Outlined.DarkMode)
                if (wallpaperColors) SettingsSwitchRow("Use wallpaper colors", p.wallpaper, { p.wallpaper(it); shown() }, icon = Icons.Outlined.Palette)
            }
        }
        item(key = "lang") {
            SettingsSection("Language", footer = "The translations were made by a machine. Text from your server, such as names and errors, stays as it is.") {
                val codes = listOf("") + languages.map { it.first }; val names = listOf(tr("Same as the phone")) + languages.map { asIs(it.second) }; val at = codes.indexOf(p.language).coerceAtLeast(0)
                SettingsIndexedDropdownRow("Language", names[at], names, at, { p.language(codes[it]); Tr.use(c, codes[it]); Watch.shortcuts(c); Watch.channels(c); Widget.show(c) })
            }
        }
        item(key = "lock") {
            SettingsSection("App lock", footer = "Asks for your fingerprint, face or screen lock before the app shows anything. Notifications and the widget stay visible.") {
                SettingsSwitchRow("Lock the app", p.lock, { on ->
                    if (on && !canLock(c)) app.say("Set a screen lock on this phone first.")
                    // Also to switch it off, so that nobody else can.
                    else app.screen?.let { a -> prove(a, { app.say("Lock and unlock your phone, then try again.") }) { p.lock(on); a.hide(on) } }
                }, icon = Icons.Outlined.Fingerprint)
                val waits = listOf(0 to "At once", 60 to "After 1 minute", 300 to "After 5 minutes", 1800 to "After 30 minutes"); val at = waits.indexOfFirst { it.first == p.lockAfter }
                if (p.lock) SettingsIndexedDropdownRow("Lock again", waits.getOrNull(at)?.second.orEmpty(), waits.map { it.second }, at, { p.lockAfter(waits[it].first) }, description = "After you leave the app.")
            }
        }
        item(key = "news") {
            SettingsSection("Notifications", footer = if (p.notify) "The phone looks at your servers itself, about as often as you choose. Android may do it later to save battery. A server on a home address is only checked while you are at home or on your VPN." else "Tells you when a server is down, something failed or somebody asks for a title.") {
                val may = Watch.mayTell(c)
                SettingsSwitchRow("Notify me", p.notify, { on ->
                    fun turn(yes: Boolean) { p.notify(yes); Watch.arrange(c); if (yes) Watch.soon(c) }
                    if (!on || may) turn(on) else app.mayTell { yes -> if (yes) turn(true) else app.say("Android does not let this app notify you. Allow it in the phone's settings.") }
                }, icon = Icons.Outlined.Notifications)
                if (p.notify) {
                    if (!may) SettingsNavigationRow("Blocked by Android", description = "Open the phone's settings to allow notifications.", onClick = { runCatching { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) } })
                    newsKinds.forEach { (k, n) -> SettingsSwitchRow(n, k !in p.quiet, { p.quiet(k, !it) }, nested = true) }
                }
            }
        }
        item(key = "check") {
            SettingsSection("Checks in the background", footer = "They run while notifications are on or the widget is on your home screen.") {
                val times = listOf(15, 30, 60, 180); val at = times.indexOf(p.every)
                SettingsIndexedDropdownRow("Check every", span(p.every * 60_000L), times.map { span(it * 60_000L) }, at, { p.every(times[it]); Watch.arrange(c) })
                SettingsNavigationRow("Check now", showChevron = false, onClick = { app.act { val (up, all) = Watch.round(c, demo = true); app.say(if (up == all) count(up.toLong(), "server") + " checked" else "$up of $all servers answered") } })
            }
        }
        item(key = "widget") {
            val m = remember { android.appwidget.AppWidgetManager.getInstance(c) }
            SettingsSection("Home screen", footer = "Hold the app's icon for shortcuts to Playing now, Requests, Libraries and Server.") {
                SettingsNavigationRow("Add the widget", description = "Shows whether the server runs, who is watching and what waits for you.", showChevron = false, enabled = m.isRequestPinAppWidgetSupported, onClick = { m.requestPinAppWidget(android.content.ComponentName(c, Widget::class.java), null, null) })
            }
        }
    }
}

@Composable
fun LockScreen(open: () -> Unit) {
    LaunchedEffect(Unit) { open() }
    Column(Modifier.fillMaxSize().canvas().systemBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Lock, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimary) }
        Spacer(Modifier.height(24.dp))
        Text("Foreman is locked", style = SettingsTextStyles.accountName, color = SiloOnSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(open, ButtonDefaults.shapes()) { Text("Unlock") }
    }
}
