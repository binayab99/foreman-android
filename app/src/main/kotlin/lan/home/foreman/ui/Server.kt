package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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

@Composable
fun ServerPage() {
    val app = LocalApp.current
    val l = load("main", 5_000) { a ->
        listOf(a.json("/admin/server/status"), a.json("/admin/system/resources"), runCatching { a.json("/admin/system/build") }.getOrDefault(JSONObject()), runCatching { a.json("/admin/stats") }.getOrDefault(JSONObject()))
    }
    Page("Server", l) {
        val (status, res, build, stats) = l.data ?: return@Page
        val h = status.o("health")
        if (status.b("restart_required")) item(key = "restart") { SettingsStatusBanner("Restart needed", status.strings("restart_required_reasons").joinToString("\n") { reason(it) }.ifBlank { "Some saved settings take effect after a restart." }) }
        item(key = "status") {
            SettingsSection("Status") {
                SettingsRow("Started", value = ago(status.s("started_at")))
                SettingsRow("Version", value = build.s("display"))
                listOf("postgres" to "Database", "redis" to "Redis").forEach { (k, name) ->
                    val c = h.o(k)
                    if (c.b("configured")) SettingsRow(name, value = if (c.has("ok") && !c.b("ok")) "Not answering" else "%.1f ms".format(c.d("latency_ms")))
                }
                SettingsNavigationRow("Last 24 hours", value = dots(count(h.i("errors_24h"), "error"), count(h.i("warnings_24h"), "warning")), onClick = { app.go("logs") })
            }
        }
        val s = res.optJSONObject("system")
        if (s != null) item(key = "load") {
            SettingsSection("Load", footer = if (res.b("stale")) "These readings are out of date." else null) {
                Meter("Processor", s.i("cpu_pct") / 100f, "${s.i("cpu_pct")} %", dots(count(s.i("cores"), "core"), "load %.2f".format(s.d("load1"))))
                Meter("Memory", if (s.i("mem_total_mb") > 0) s.i("mem_used_mb").toFloat() / s.i("mem_total_mb") else 0f, "%.1f of %.1f GB".format(s.i("mem_used_mb") / 1024.0, s.i("mem_total_mb") / 1024.0))
                res.list("gpu").forEach { g ->
                    val p = maxOf(g.i("render_busy_pct"), g.i("video_busy_pct"), g.i("total_busy_pct"))
                    Meter("Graphics " + g.s("device").substringAfterLast('/'), p / 100f, "$p %", dots(g.s("vendor"), count(g.i("sessions"), "session")))
                }
                SettingsRow("Network", value = "↓ ${bytes(s.i("net_rx_bps"))}/s\n↑ ${bytes(s.i("net_tx_bps"))}/s")
            }
        }
        val disks = s?.list("disks").orEmpty()
        if (disks.isNotEmpty()) item(key = "disks") {
            SettingsSection("Disks") {
                disks.forEach { d ->
                    val t = d.d("total_gb")
                    Meter(d.s("path").ifEmpty { words(d.s("role")) }, if (t > 0) (d.d("used_gb") / t).toFloat() else 0f,
                        if (d.b("unavailable")) "Not available" else "%.0f of %.0f GB".format(d.d("used_gb"), t), if (d.b("scratch")) "Temporary files" else null)
                }
            }
        }
        item(key = "content") {
            SettingsSection("Content") {
                SettingsRow("Titles", value = "%,d".format(stats.i("total_items")))
                SettingsRow("Files", value = "%,d".format(stats.i("total_files")))
                SettingsRow("Size", value = bytes(stats.i("total_storage_bytes")))
                SettingsRow("Accounts", value = "%,d".format(stats.i("total_users")))
            }
        }
        item(key = "do") {
            SettingsSection(null, footer = "A restart ends all playback for a moment.") {
                SettingsButtonRow("Restart server", { app.confirm("Restart the server?", "Everyone who is watching gets interrupted.", "Restart") { a -> a.send("POST", "/admin/server/restart", obj()); app.say("Restarting. The server is back in a moment.") } })
            }
        }
    }
}

fun linkName(l: Links) = if (l.isPrivate(l.shown)) "Private" else "Public"

/** The two addresses of one server, and which of them to use. */
@Composable
fun ConnectionPage() {
    val app = LocalApp.current; val api = app.api!!; val links = api.links; val a = links.addresses
    val state = load("state", 15_000) { it.json("/admin/server/status") }
    val stated = load("stated") { it.json("/admin/settings/effective") }
    suspend fun put(typed: String, private: Boolean) {
        val new = if (typed.isBlank()) "" else if (private) cleanServer(typed) else cleanPublic(typed)
        val now = links.addresses
        if (new.isEmpty()) {
            require((if (private) now.public else now.private).isNotEmpty()) { "At least one address is needed." }
            links.change(if (private) now.copy(private = "", use = Use.Auto) else now.copy(public = "", use = Use.Auto))
            app.say("Removed"); state.reload(); return
        }
        val identity = now.identity.ifEmpty { identityAt(links.address()) }
        val found = try { identityAt(new) } catch (e: Unreached) { null }
        require(found == null || found == identity) { "A different Silo server answers there." }
        links.change(if (private) now.copy(private = new, identity = identity) else now.copy(public = new, identity = identity))
        app.say(if (found == null) "Saved. It does not answer right now, and is checked again before it is used." else "Saved. Your server answers there.")
        state.reload()
    }
    fun edit(private: Boolean, start: String) = app.ask(if (private) "Private address" else "Public address",
        listOf(Input("v", "Address", start, hint = if (private) "For example 192.168.1.5:7777" else "For example silo.example.org. Always uses https.")), "Save",
        "Empty removes it.") { _, v -> put(v["v"].orEmpty(), private) }
    Page("Connection") {
        item(key = "now") {
            SettingsSectionCard {
                SettingsRow("Connected through", value = if (state.error != null) "Not connected" else if (links.current == null) "Connecting…" else linkName(links),
                    description = state.error ?: links.current?.substringAfter("://"))
            }
        }
        item(key = "use") {
            SettingsSection("Use", footer = if (!a.both) "Add the second address to switch between them." else when (a.use) {
                Use.Auto -> "The private address when your server answers there, otherwise the public one. Checked again whenever the network changes."
                Use.Private -> "Only the private address: at home or over a VPN."
                Use.Public -> "Only the public address, also at home."
            }) {
                Box(Modifier.padding(12.dp)) { SettingsChoices(listOf("Automatic", "Private", "Public"), a.use.ordinal, a.both) { n -> links.change(a.copy(use = Use.entries[n])); app.act { state.reload() } } }
            }
        }
        item(key = "addresses") {
            val offer = stated.data?.s("server.public_url").orEmpty().takeIf { a.public.isEmpty() }?.let { runCatching { cleanPublic(it) }.getOrNull() }
            SettingsSection("Addresses", footer = "The app first makes sure that your own server answers, and only then sends your sign-in.") {
                SettingsNavigationRow("Private", description = a.private.ifEmpty { "Not set" }, icon = Icons.Outlined.Home, iconTint = SiloAccent.Mint, onClick = { edit(true, a.private) })
                SettingsNavigationRow("Public", description = a.public.ifEmpty { "Not set" }, icon = Icons.Outlined.Public, iconTint = SiloAccent.Blue, onClick = { edit(false, a.public.ifEmpty { offer.orEmpty() }) })
                if (offer != null) SettingsButtonRow("Use ${offer.substringAfter("://")}", { app.act { put(offer, false) } }, labelColor = SiloAccent.Blue)
            }
        }
    }
}

@Composable
fun Meter(label: String, part: Float, value: String, detail: String? = null) {
    Column {
        SettingsRow(label, value = value, description = detail)
        Bar(part, if (part >= 0.9f) TheatreGlassColors.Danger else if (part >= 0.75f) TheatreGlassColors.Warning else SiloAccent.Blue, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
    }
}

/** The parts of the web interface this app has no page for, honestly listed. */
val webAreas = listOf(
    "Insights" to "/admin/insights", "Collections" to "/admin/collections", "Home rows" to "/admin/sections", "Autoscan sources" to "/admin/autoscan", "Discover page" to "/admin/requests/discover",
    "Request servers and routing" to "/admin/settings/requests", "Issue trackers" to "/admin/settings/issues", "Subtitle files" to "/admin/subtitles", "Skip markers" to "/admin/marker-history", "Recommendations" to "/admin/recommendations",
    "Access groups" to "/admin/access-groups", "History import" to "/admin/history-import", "Access policy" to "/admin/policy", "Prepared downloads" to "/admin/downloads", "Live TV" to "/admin/live/channels",
    "Restore a backup" to "/admin/backups", "Diagnostic reports" to "/admin/diagnostics", "Maintenance" to "/admin/maintenance",
)

fun openWeb(c: android.content.Context, app: App, path: String) {
    if (app.api!!.links.shown == DEMO_SERVER) return app.say("The demo has no web interface. With your own server, this opens in the browser.")
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.api!!.links.shown + path))) }.onFailure { app.say("No browser found.") }
}

@Composable
fun WebPage() {
    val app = LocalApp.current; val c = LocalContext.current
    Page("Web interface") {
        item { Note("These areas have no page in the app. They open in your browser, where you sign in separately.") }
        item {
            SettingsSectionCard {
                webAreas.forEach { (t, p) ->
                    SettingsNavigationRow(t, onClick = { openWeb(c, app, p) })
                }
            }
        }
    }
}

const val REPO = "https://github.com/binayab99/foreman-android"
const val PAGES = "https://binayab99.github.io/foreman-android"

@Composable
fun AboutPage() = Page("About") {
    item {
        val app = LocalApp.current; val c = LocalContext.current
        @Composable fun link(name: String, url: String) = SettingsNavigationRow(name, onClick = { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { app.say("No browser found.") } })
        SettingsSectionCard {
            SettingsRow("Foreman", value = BuildConfig.VERSION_NAME)
            SettingsProse("An independent app for administering Silo servers. It is not made or endorsed by the Silo project. Silo is a trademark of Silo Media L.L.C.")
            link("Source code", REPO)
            link("Privacy policy", "$PAGES/privacy.html")
            SettingsProse("The colours and the settings components come from the official Silo Android app (github.com/Silo-Server/silo-android), and the names and explanations of the settings from the Silo web interface. Both are free software under the GNU Affero General Public License, version 3, and so is this app.", title = "Credits and licence")
        }
    }
}
