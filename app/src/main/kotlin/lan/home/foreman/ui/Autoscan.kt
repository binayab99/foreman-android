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

private const val SCAN = "/admin/autoscan"
private val modes = mapOf("poll" to "Asks regularly", "webhook" to "Is told by a webhook")
private fun named(plugins: List<JSONObject>, x: JSONObject) = plugins.firstOrNull { it.s("plugin_id") == x.s("plugin_id") && it.s("capability_id") == x.s("capability_id") }

/** Finds new files by asking other programs what they added. */
@Composable
fun AutoscanPage() {
    val app = LocalApp.current
    val l = load("main", 8_000) { a -> a.json("$SCAN/status") to a.all("$SCAN/sources") }
    val more = load("more") { a -> a.json("$SCAN/settings") to a.all("$SCAN/scan-source-plugins") }
    val events = load("events", 8_000) { it.json("$SCAN/events?limit=25").list() }
    Page("Autoscan", l) {
        val (st, sources) = l.data ?: return@Page; val rules = more.data?.first; val plugins = more.data?.second.orEmpty()
        item(key = "now") {
            SettingsSectionCard {
                SettingsSwitchRow("Enabled", st.b("enabled"), { on -> app.act { a -> val s = a.json("$SCAN/settings"); a.send("PUT", "$SCAN/settings", s.put("enabled", on)); l.reload(); more.reload() } }, description = "Scans only the folders where something changed.")
                SettingsRow("Scans", value = dots("${st.i("active_scans")} running", "${st.i("accepted_scans")} waiting"))
                SettingsRow("Last change", value = ago(st.s("latest_event_at")).ifEmpty { "Never" })
                SettingsNavigationRow("Check now", showChevron = false, enabled = st.b("enabled"), description = "Asks every source for changes.", onClick = { app.act("The sources are being asked") { a -> a.send("POST", "$SCAN/trigger"); l.reload(); events.reload() } })
            }
        }
        item(key = "sources") {
            SettingsSection("Sources", footer = if (sources.isEmpty()) "A source tells Silo which files are new, for example Sonarr or Radarr." else null) {
                sources.forEach { x ->
                    val name = named(plugins, x)?.s("display_name") ?: words(x.s("capability_id"))
                    SettingsNavigationRow(asIs(x.s("label")).ifEmpty { name }, description = dots(name, modes[x.s("delivery_mode")]) + x.s("last_error").ifEmpty { x.s("webhook_last_error_message") }.let { if (it.isEmpty()) "" else "\n$it" }, value = if (!x.b("enabled")) "Off" else ago(x.s("last_run_at").ifEmpty { x.s("webhook_last_received_at") }), onClick = { app.go("scansource", x.s("id")) })
                }
                SettingsNavigationRow("Add a source", labelColor = SiloAccent.Blue, showChevron = false, enabled = plugins.isNotEmpty(), onClick = {
                    app.ask("Add a source", listOf(Input("p", "Program", "0", Kind.Choice, plugins.mapIndexed { n, p -> "$n" to asIs(p.s("display_name")) }), Input("label", "Name")), "Add", "It is added switched off, so that you can finish its settings first.") { a, v ->
                        val p = plugins[v["p"]!!.toInt()]
                        val new = a.send("POST", "$SCAN/sources", obj("plugin_id" to p.s("plugin_id"), "capability_id" to p.s("capability_id"), "enabled" to false, "label" to v["label"].orEmpty().trim(), "delivery_mode" to (p.o("descriptor").strings("delivery_modes").firstOrNull() ?: "poll"), "path_rewrites" to emptyList<String>())).json
                        l.reload(); app.go("scansource", new.s("id"))
                    }
                })
            }
        }
        if (rules != null) item(key = "rules") {
            SettingsSection("Timing") {
                fun ask(label: String, key: String, hint: String) = app.ask(label, listOf(Input("v", "Seconds", rules.s(key), Kind.Number, hint = hint, required = true))) { a, v -> val n = v["v"]!!.trim().toLongOrNull(); require(n != null && n >= 0) { "Enter a whole number." }; a.send("PUT", "$SCAN/settings", a.json("$SCAN/settings").put(key, n)); more.reload() }
                SettingsNavigationRow("Wait after a change", value = span(rules.i("debounce_seconds") * 1000), onClick = { ask("Wait after a change", "debounce_seconds", "Several changes in that time become one scan.") })
                SettingsNavigationRow("Ask the sources every", value = span(rules.i("default_poll_interval_seconds") * 1000), onClick = { ask("Ask the sources every", "default_poll_interval_seconds", "A source can have its own time.") })
            }
        }
        events.data?.takeIf { it.isNotEmpty() }?.let { list ->
            item(key = "events") {
                SettingsSection("Recent changes") {
                    list.forEach { e ->
                        val src = sources.firstOrNull { it.s("id") == e.s("source_id") }?.s("label")?.ifEmpty { null }?.let(::asIs) ?: named(plugins, e)?.s("display_name") ?: words(e.s("capability_id"))
                        val files = e.list("changes").take(2).joinToString("") { "\n" + it.s("rewritten_path").ifEmpty { it.s("source_path") } }
                        SettingsRow(src, value = ago(e.s("completed_at")), description = dots(when (e.s("status")) { "success" -> "Done"; "error" -> "Failed"; "unresolved" -> "No library found for it"; else -> words(e.s("status")) }, count(e.i("scans_created"), "scan")) + files + e.s("error_message").let { if (it.isEmpty()) "" else "\n$it" })
                    }
                }
            }
        }
    }
}

@Composable
fun ScanSourcePage(id: String) {
    val here = LocalEntry.current; val app = LocalApp.current; val c = LocalContext.current; val path = "$SCAN/sources/${enc(id)}"
    val l = load { a -> Triple(a.all("$SCAN/sources").firstOrNull { it.s("id") == id } ?: throw ApiError(404, "This source was removed."), a.all("$SCAN/scan-source-plugins"), a.all("$SCAN/connections")) }
    val x = l.data?.first; val plugin = l.data?.let { named(it.second, it.first) }; val d = plugin?.o("descriptor") ?: JSONObject()
    Page(x?.s("label")?.ifEmpty { null }?.let(::asIs) ?: plugin?.s("display_name") ?: "Source", l) {
        x ?: return@Page; val connections = l.data!!.third
        // The server replaces the whole source, so everything it has goes back with the change.
        suspend fun put(a: Api, vararg p: Pair<String, Any?>) {
            val now = a.all("$SCAN/sources").first { it.s("id") == id }
            val body = obj("connection_id" to now.s("connection_id").ifEmpty { null }, "delivery_mode" to now.s("delivery_mode"), "enabled" to now.b("enabled"), "label" to now.s("label"), "path_rewrites" to now.list("path_rewrites"),
                "poll_interval_seconds" to now.i("poll_interval_seconds").takeIf { it > 0 }, "source_config" to now.o("source_config"))
            p.forEach { (k, v) -> body.put(k, when (v) { null -> JSONObject.NULL; is Collection<*> -> JSONArray(v); else -> v }) }
            a.send("PUT", path, body); l.reload()
        }
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> put(a, *p) }
        val error = x.s("last_error").ifEmpty { x.s("webhook_last_error_message") }
        if (error.isNotEmpty()) item(key = "error") { SettingsStatusBanner("Last error", error) }
        item(key = "main") {
            SettingsSection(null, footer = d.s("summary").ifEmpty { plugin?.s("description")?.ifEmpty { null } }) {
                SettingsSwitchRow("Enabled", x.b("enabled"), { set("enabled" to it) })
                SettingsNavigationRow("Name", value = asIs(x.s("label")), onClick = { app.ask("Name", listOf(Input("v", "Name", x.s("label")))) { a, v -> put(a, "label" to v["v"]!!.trim()) } })
                val can = d.strings("delivery_modes").ifEmpty { listOf(x.s("delivery_mode")) }
                if (can.size > 1) SettingsIndexedDropdownRow("Learns of changes", modes[x.s("delivery_mode")] ?: x.s("delivery_mode"), can.map { modes[it] ?: it }, can.indexOf(x.s("delivery_mode")), { set("delivery_mode" to can[it]) })
                if (x.s("delivery_mode") == "poll") SettingsNavigationRow("Ask every", value = if (x.i("poll_interval_seconds") > 0) span(x.i("poll_interval_seconds") * 1000) else "Default", onClick = {
                    app.ask("Ask every", listOf(Input("v", "Seconds", x.i("poll_interval_seconds").takeIf { it > 0 }?.toString().orEmpty(), Kind.Number, hint = "Empty uses the common time."))) { a, v -> val t = v["v"]!!.trim(); require(t.isEmpty() || (t.toLongOrNull() ?: 0) > 0) { "Enter a whole number." }; put(a, "poll_interval_seconds" to t.toLongOrNull()) }
                })
                val kinds = d.strings("connection_kinds"); val fit = connections.filter { kinds.isEmpty() || it.s("kind") in kinds }
                if (plugin == null || d.s("connection") != "none") {
                    val ids = listOf("") + fit.map { it.s("id") }; val names = listOf("None") + fit.map { asIs(it.s("name")) }
                    SettingsIndexedDropdownRow("Connection", names.getOrElse(ids.indexOf(x.s("connection_id"))) { "None" }, names, ids.indexOf(x.s("connection_id")), { set("connection_id" to ids[it].ifEmpty { null }) }, description = if (d.s("connection") == "required" && x.s("connection_id").isEmpty()) "This source needs one." else null)
                    SettingsNavigationRow("New connection", labelColor = SiloAccent.Blue, showChevron = false, onClick = {
                        app.ask("New connection", listOfNotNull(Input("name", "Name", required = true), if (kinds.size == 1) null else Input("kind", "Program", kinds.firstOrNull() ?: "sonarr", Kind.Choice, kinds.ifEmpty { listOf("sonarr", "radarr") }.map { it to words(it) }), Input("url", "Address", required = true, hint = "For example http://192.168.1.5:8989"), Input("key", "API key", kind = Kind.Password, required = true)), "Test and save") { a, v ->
                            val u = cleanServer(v["url"]!!); val key = v["key"]!!.trim()
                            val t = a.send("POST", "$SCAN/connections/test", obj("base_url" to u, "api_key_ref" to key)).json; require(t.b("ok")) { t.s("error").ifEmpty { "It does not answer." } }
                            val new = a.send("POST", "$SCAN/connections", obj("name" to v["name"]!!.trim(), "kind" to (v["kind"] ?: kinds.first()), "base_url" to u, "api_key_ref" to key)).json; put(a, "connection_id" to new.s("id"))
                        }
                    })
                }
            }
        }
        if (x.s("delivery_mode") == "webhook") item(key = "hook") {
            SettingsSection("Webhook", footer = "Enter this address in the other program. Whoever knows it can start scans.") {
                if (!x.b("webhook_configured")) SettingsNavigationRow("Make an address", showChevron = false, onClick = { app.act { a -> a.send("POST", "$path/webhook"); l.reload() } })
                else {
                    if (x.s("webhook_url").isNotEmpty()) SettingsNavigationRow("Copy the address", showChevron = false, onClick = { once(app, c, "Webhook address", x.s("webhook_url").let { if (it.startsWith("/")) app.api!!.links.shown + it else it }, "Enter it in the other program.") })
                    SettingsRow("Last message", value = ago(x.s("webhook_last_received_at")).ifEmpty { "Never" })
                    SettingsDestructiveRow("Make a new address", { app.confirm("Make a new address?", "The old one stops working at once.", "Make a new one") { a -> a.send("POST", "$path/webhook/rotate"); l.reload() } })
                }
            }
        }
        val fields = d.o("config_form").list("fields"); val have = x.o("source_config")
        val open = fields.filter { f -> f.list("show_when").all { w -> val other = w.s("field"); (if (have.has(other)) have.s(other) else fields.firstOrNull { it.s("key") == other }?.s("default_value").orEmpty()) in w.strings("equals") } }
        if (open.isNotEmpty()) item(key = "config") {
            SettingsSection("Settings of this source") {
                open.forEach { f ->
                    val k = f.s("key"); val label = f.s("label").ifEmpty { words(k) }; val now = if (have.has(k)) have.s(k) else f.s("default_value"); val options = f.list("options").map { it.s("value") to it.s("label") }
                    fun change(v: String) = JSONObject(have.toString()).put(k, v)
                    when {
                        f.s("control").uppercase() == "SWITCH" -> SettingsSwitchRow(label, now == "true", { set("source_config" to change(it.toString())) }, description = f.s("description").ifEmpty { null })
                        f.s("control").uppercase() == "MULTI_SELECT" || f.b("dynamic_options") -> SettingsRow(label, description = "Change this one in the web interface.")
                        options.isNotEmpty() -> SettingsIndexedDropdownRow(label, options.firstOrNull { it.first == now }?.second ?: now, options.map { it.second }, options.indexOfFirst { it.first == now }, { set("source_config" to change(options[it].first)) }, description = f.s("description").ifEmpty { null })
                        else -> SettingsNavigationRow(label, value = if (f.b("secret")) (if (now.isEmpty()) "Not set" else "Saved") else now.take(40), description = f.s("description").ifEmpty { null }, onClick = {
                            app.ask(label, listOf(Input("v", label, if (f.b("secret")) "" else now, if (f.b("secret")) Kind.Password else if (f.b("multiline")) Kind.Long else Kind.Text, hint = f.s("placeholder").ifEmpty { null }))) { a, v -> put(a, "source_config" to change(v["v"]!!.trim())) }
                        })
                    }
                }
            }
        }
        if (!d.b("emits_native_paths")) item(key = "paths") {
            val list = x.list("path_rewrites")
            SettingsSection("Folders", footer = "When the other program sees your files under another path than Silo. Tap one to remove it.") {
                list.forEach { r -> SettingsRow(r.s("from"), description = "→ " + r.s("to"), onClick = { app.confirm("Remove this rule?", r.s("from") + " → " + r.s("to"), "Remove") { a -> put(a, "path_rewrites" to list.filter { it !== r }) } }) }
                SettingsNavigationRow("Add a rule", labelColor = SiloAccent.Blue, showChevron = false, onClick = { app.ask("Add a rule", listOf(Input("from", "Path in the other program", required = true), Input("to", "Path in Silo", required = true)), "Add") { a, v -> put(a, "path_rewrites" to list + obj("from" to v["from"]!!.trim(), "to" to v["to"]!!.trim())) } })
                SettingsNavigationRow("Suggest rules", showChevron = false, onClick = {
                    app.act { a ->
                        val s = a.json("$path/rewrite-suggestions").list("proposed").map { obj("from" to it.s("from"), "to" to it.s("to")) }
                        if (s.isEmpty()) app.say("Nothing to suggest. The folders match already, or none are alike.")
                        else app.confirm("Add these rules?", s.joinToString("\n") { it.s("from") + " → " + it.s("to") }, "Add", destructive = false) { b -> put(b, "path_rewrites" to (list + s).distinctBy { it.s("from") }) }
                    }
                })
            }
        }
        item(key = "delete") { SettingsSectionCard { SettingsButtonRow("Delete source", { app.confirm("Delete this source?", asIs(x.s("label")).ifEmpty { plugin?.s("display_name").orEmpty() }, "Delete") { a -> a.send("DELETE", path); app.close(here) } }) } }
    }
}
