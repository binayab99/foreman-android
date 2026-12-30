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
import java.net.URI

internal fun pluginName(p: JSONObject) = p.o("presentation").s("display_name").ifEmpty { p.s("plugin_id") }
fun hasUpdate(p: JSONObject) = p.s("available_version").let { it.isNotEmpty() && it != p.s("version") }
private const val INSTALLED = "/admin/plugins/installations"

@Composable
fun PluginsPage() {
    val app = LocalApp.current
    val l = load("main", 20_000) { it.all(INSTALLED) }
    Page("Plugins", l) {
        val all = l.data ?: return@Page
        val updates = all.filter { hasUpdate(it) && !it.b("updates_paused") }
        if (updates.isNotEmpty()) item(key = "updates") {
            SettingsSectionCard {
                SettingsNavigationRow("Update " + count(updates.size.toLong(), "plugin"), icon = Icons.Outlined.SystemUpdateAlt, iconTint = SiloAccent.Mint, showChevron = false, description = updates.joinToString(", ") { pluginName(it) }, onClick = {
                    app.act("Updated") { a -> try { each(updates, ::pluginName) { a.send("POST", "$INSTALLED/${it.s("id")}/update") } } finally { l.reload() } }
                })
            }
        }
        item(key = "list") {
            SettingsSection("Installed") {
                all.sortedBy { pluginName(it).lowercase() }.forEach { p ->
                    val state = p.o("runtime").s("state"); val bad = state == "failed" || state == "backoff"
                    SettingsNavigationRow(asIs(pluginName(p)), icon = Icons.Outlined.Extension, iconTint = if (bad) SiloAccent.Rose else if (p.b("enabled")) SiloAccent.Violet else SiloSecondaryText,
                        description = if (bad) p.o("runtime").s("last_error").ifEmpty { "Not working" } else dots(p.s("version"), p.s("repository_name")),
                        value = if (!p.b("enabled")) "Off" else if (hasUpdate(p)) "Update" else null, onClick = { app.go("plugin", p.s("id")) })
                }
            }
        }
        item(key = "more") {
            SettingsSectionCard {
                SettingsNavigationRow("Browse the catalog", icon = Icons.Outlined.AddCircleOutline, iconTint = SiloAccent.Mint, onClick = { app.go("catalog") })
                SettingsNavigationRow("Repositories", icon = Icons.Outlined.Source, iconTint = SiloAccent.Blue, onClick = { app.go("repos") })
            }
        }
    }
}

@Composable
fun PluginPage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current; val base = "$INSTALLED/$id"
    val l = load("main", 10_000) { a -> a.all(INSTALLED).firstOrNull { it.s("id") == id } ?: throw ApiError(404, "This plugin is no longer installed.") }
    val p = l.data
    Page(asIs(p?.let(::pluginName).orEmpty()), l) {
        val x = l.data ?: return@Page; val run = x.o("runtime"); val fail = x.optJSONObject("update_failure")
        fun set(vararg v: Pair<String, Any?>) = app.act { a -> a.send("PUT", base, obj(*v)); l.reload() }
        if (run.s("last_error").isNotEmpty() && run.s("state") in listOf("failed", "backoff")) item(key = "err") { SettingsStatusBanner("Not working", run.s("last_error")) }
        if (fail != null) item(key = "fail") { SettingsStatusBanner("Update to ${fail.s("version")} failed", fail.s("reason")) }
        item(key = "main") {
            SettingsSection(null, footer = x.o("presentation").s("summary").ifEmpty { null }) {
                SettingsSwitchRow("Enabled", x.b("enabled"), { set("enabled" to it) })
                SettingsRow("Version", value = x.s("version"))
                if (hasUpdate(x)) SettingsNavigationRow("Update to ${x.s("available_version")}", labelColor = SiloAccent.Blue, showChevron = false, onClick = { app.act("Updated") { a -> try { a.send("POST", "$base/update") } finally { l.reload() } } })
                val policies = listOf("auto" to "Automatic", "notify" to "Tell me", "off" to "Off", "manual" to "By hand")
                SettingsIndexedDropdownRow("Updates", policies.firstOrNull { it.first == x.s("update_policy") }?.second ?: words(x.s("update_policy")), policies.map { it.second }, policies.indexOfFirst { it.first == x.s("update_policy") }, { set("update_policy" to policies[it].first) })
                // Plugins that are not resident are started per call, so "stopped" is their normal state.
                SettingsRow("State", value = if (!run.b("resident") && run.s("state") == "stopped") "Starts when needed" else words(run.s("state")))
                SettingsRow("From", value = x.s("repository_name").ifEmpty { "Uploaded file" })
                SettingsNavigationRow("Restart plugin", showChevron = false, enabled = x.b("enabled"), onClick = { app.act("Restarted") { a -> a.send("POST", "$base/restart"); l.reload() } })
            }
        }
        val conf = x.list("global_config_schema")
        if (conf.isNotEmpty()) item(key = "conf") {
            SettingsSection("Settings") {
                conf.forEach { s ->
                    val have = x.list("global_configs").firstOrNull { it.s("key") == s.s("key") }
                    SettingsNavigationRow(s.s("title").ifEmpty { words(s.s("key")) }, description = s.s("description"), value = if (have == null || (have.o("value").length() == 0 && have.strings("configured_secrets").isEmpty())) (if (s.b("required")) "Needed" else "Not set") else null, onClick = { app.go("pluginconfig", id, s.s("key")) })
                }
            }
        }
        val tasks = x.list("task_bindings")
        if (tasks.isNotEmpty()) item(key = "tasks") {
            SettingsSection("Scheduled work") {
                tasks.forEach { t ->
                    val name = x.list("capabilities").firstOrNull { it.s("id") == t.s("capability_id") }?.s("display_name").orEmpty()
                    SettingsSwitchRow(name.ifEmpty { words(t.s("capability_id")) }, t.b("enabled"), { on -> app.act { a -> a.send("PUT", "$base/task-bindings/${enc(t.s("capability_id"))}", obj("enabled" to on)); l.reload() } }, description = trigger(t.o("trigger")))
                }
            }
        }
        item(key = "del") {
            SettingsSectionCard { SettingsButtonRow("Uninstall", { app.confirm("Uninstall ${pluginName(x)}?", "Its settings are removed too. Titles it matched keep their metadata.", "Uninstall") { a -> a.send("DELETE", base); app.say("Uninstalled"); app.close(here) } }) }
        }
    }
}

/** The settings form a plugin describes itself. */
@Composable
fun PluginConfigPage(id: String, key: String) {
    val app = LocalApp.current; val base = "$INSTALLED/$id/config"
    val l = load { a -> a.all(INSTALLED).firstOrNull { it.s("id") == id } ?: throw ApiError(404, "This plugin is no longer installed.") }
    val edits = changes()
    val x = l.data
    val schema = x?.list("global_config_schema")?.firstOrNull { it.s("key") == key }
    val have = x?.list("global_configs")?.firstOrNull { it.s("key") == key }
    val fields = schema?.o("admin_form")?.list("fields").orEmpty()
    fun current(f: JSONObject): String = edits[f.s("key")] ?: (have?.o("value")?.takeIf { it.has(f.s("key")) }?.s(f.s("key")) ?: f.s("default_value"))
    fun kind(f: JSONObject) = f.s("control").lowercase()
    fun body(): JSONObject {
        // Start from what is stored, so fields this app does not show keep their value.
        val v = JSONObject((have?.o("value") ?: JSONObject()).toString())
        fields.forEach { f ->
            val k = f.s("key"); val t = edits[k]
            if (f.b("secret")) { if (t.isNullOrEmpty()) v.remove(k) else v.put(k, t); return@forEach }
            val now = current(f)
            when (kind(f)) {
                "switch" -> v.put(k, now == "true")
                "number", "slider" -> if (now.isBlank()) v.remove(k) else { val d = now.trim().toDoubleOrNull(); require(d != null) { "${f.s("label")} must be a number." }; v.put(k, if (d % 1.0 == 0.0) d.toLong() else d) }
                "multi_select" -> if (t != null) v.put(k, JSONArray(t.split('\n').filter { it.isNotEmpty() }))
                else -> if (t != null || now.isNotEmpty()) v.put(k, now)
            }
        }
        return obj("key" to key, "value" to v)
    }
    Unsaved(edits.size)
    Page(schema?.s("title")?.ifEmpty { null } ?: words(key), l, bottom = {
        SaveBar(edits.size, count(edits.size.toLong(), "change"), { edits.clear() }) { app.act("Saved") { a -> val sent = edits.toMap(); a.send("PUT", base, body()); edits.saved(sent); l.reload() } }
    }) {
        x ?: return@Page
        if (fields.isEmpty()) { item { Note("This plugin has no form the app can show. Change its settings in the web interface.") }; return@Page }
        fun visible(f: JSONObject): Boolean = f.list("show_when").all { c ->
            val other = fields.firstOrNull { it.s("key") == c.s("field").ifEmpty { c.s("field_key") } } ?: return@all true
            val v = current(other)
            when { c.has("equals") -> v == c.s("equals"); c.has("values") -> v in c.strings("values"); c.has("value") -> v == c.s("value"); else -> true }
        }
        item(key = "form") {
            SettingsSection(null, footer = schema?.s("description")?.ifEmpty { null }) {
                fields.filter(::visible).forEach { f ->
                    val k = f.s("key"); val now = current(f); val label = f.s("label").ifEmpty { words(k) }; val desc = f.s("description").ifEmpty { null }
                    val options = f.list("options").map { it.s("value") to it.s("label").ifEmpty { it.s("value") } }
                    when {
                        kind(f) == "switch" -> SettingsSwitchRow(label, now == "true", { edits[k] = it.toString() }, description = desc, overridden = k in edits)
                        kind(f) == "multi_select" || f.b("dynamic_options") -> SettingsRow(label, description = "Change this one in the web interface.")
                        options.isNotEmpty() -> SettingsIndexedDropdownRow(label, options.firstOrNull { it.first == now }?.second ?: now, options.map { it.second }, options.indexOfFirst { it.first == now }, { edits[k] = options[it].first }, description = desc, overridden = k in edits)
                        else -> {
                            val stored = f.b("secret") && have?.strings("configured_secrets")?.contains(k) == true
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Field(if (f.b("secret")) edits[k].orEmpty() else now, { edits[k] = it }, label + if (f.b("required")) " (needed)" else "", kind = if (f.b("secret")) Kind.Password else if (kind(f) in listOf("number", "slider")) Kind.Number else if (f.b("multiline")) Kind.Long else Kind.Text,
                                    hint = dots(if (stored) "Saved. Leave empty to keep it." else null, desc).ifEmpty { null })
                            }
                        }
                    }
                }
            }
        }
        if (x.b("connection_check_supported")) item(key = "test") {
            SettingsSectionCard { SettingsButtonRow("Test connection", { app.act { a -> val r = a.send("POST", "$base/test", body()).json; app.say(r.s("message").ifEmpty { if (r.b("success")) "It works" else "It does not work" }) } }, labelColor = SiloAccent.Blue) }
        }
    }
}

@Composable
fun CatalogPage() {
    val app = LocalApp.current
    val l = load { a -> a.all("/admin/plugins/catalog") to a.all(INSTALLED).map { it.s("plugin_id") }.toSet() }
    var q by rememberSaveable { mutableStateOf("") }
    Page("Plugin catalog", l) {
        val (all, have) = l.data ?: return@Page
        item(key = "q") { SettingsSearchField(q, { q = it }) }
        val shown = all.filter { (pluginName(it) + it.s("plugin_id") + it.o("presentation").s("summary")).contains(q.trim(), true) }
        if (shown.isEmpty()) empty("Nothing found", null, Icons.Outlined.Extension)
        shown.groupBy { it.s("repository_name") }.forEach { (repo, list) ->
            item(key = "r$repo") {
                SettingsSection(repo.ifEmpty { "Other" }, footer = if (list.first().s("source_kind") == "external") "Not reviewed by the Silo project." else null) {
                    list.sortedBy { pluginName(it).lowercase() }.forEach { p ->
                        val got = p.s("plugin_id") in have
                        SettingsNavigationRow(asIs(pluginName(p)), description = dots(p.s("version"), p.o("presentation").s("summary")), value = if (got) "Installed" else null, showChevron = !got, enabled = !got, onClick = {
                            app.confirm("Install ${pluginName(p)}?", dots(p.s("version"), "from " + repo) + if (p.s("source_kind") == "external") "\n\nA plugin runs on your server. Install it only if you trust its author." else "", "Install", destructive = false) { a ->
                                a.send("POST", INSTALLED, obj("repository_id" to p.s("repository_id"), "plugin_id" to p.s("plugin_id"), "version" to p.s("version"))); app.say("Installed"); l.reload()
                            }
                        })
                    }
                }
            }
        }
    }
}

@Composable
fun ReposPage() {
    val app = LocalApp.current; val base = "/admin/plugins/repositories"
    val l = load { it.all(base) }
    Page("Repositories", l) {
        val all = l.data ?: return@Page
        item(key = "list") {
            SettingsSection(null, footer = "Tap a repository to rename or remove it.") {
                all.forEach { r ->
                    val path = "$base/${enc(r.s("id"))}"
                    SettingsRow(asIs(r.s("display_name")), description = r.s("url").removePrefix("https://"), onClick = if (r.b("managed")) null else ({
                        app.ask("Repository", listOf(Input("name", "Name", r.s("display_name"), required = true), Input("url", "Address", r.s("url"), required = true), Input("del", "Remove this repository", "false", Kind.Toggle, hint = "Installed plugins stay, without updates."))) { a, v ->
                            if (v["del"] == "true") a.send("DELETE", path) else a.send("PUT", path, obj("display_name" to v["name"]!!.trim(), "url" to v["url"]!!.trim()))
                            l.reload()
                        }
                    })) { SettingsSwitch(r.b("enabled"), { on -> app.act { a -> a.send("PUT", path, obj("enabled" to on)); l.reload() } }) }
                }
                SettingsNavigationRow("Add repository", labelColor = SiloAccent.Blue, onClick = {
                    app.ask("Add repository", listOf(Input("url", "Address", required = true, hint = "A GitHub repository or the address of a plugin list."), Input("name", "Name")), "Add") { a, v ->
                        val url = v["url"]!!.trim()
                        a.send("POST", base, obj("url" to url, "display_name" to v["name"]!!.trim().ifEmpty { runCatching { URI(url).path.trim('/').removeSuffix(".git") }.getOrNull()?.ifEmpty { null } ?: url }, "enabled" to true)); l.reload()
                    }
                })
            }
        }
    }
}
