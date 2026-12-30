package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
private val days = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
fun trigger(t: JSONObject): String = when (t.s("type")) {
    "interval" -> "Every " + span(t.i("interval_ms"))
    "daily" -> "Daily at " + t.s("time_of_day")
    "weekly" -> "${days.getOrElse(t.i("day_of_week").toInt()) { "Weekly" }}s at " + t.s("time_of_day")
    "startup" -> "When the server starts"
    else -> "No schedule"
}
private fun statusWord(s: String) = when (s) { "completed", "succeeded" -> "Done"; else -> words(s) }

@Composable
fun TasksPage() {
    val app = LocalApp.current
    val l = load("main", 5_000) { it.all("/admin/tasks") }
    Page("Scheduled tasks", l) {
        val all = l.data ?: return@Page
        val running = all.filter { it.s("state") != "idle" }
        if (running.isNotEmpty()) item(key = "run") {
            SettingsSection("Running now") { running.forEach { t -> Column { SettingsNavigationRow(t.s("name"), value = "%.0f %%".format(part(t) * 100), onClick = { app.go("task", t.s("key")) }); Bar(part(t), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), running = true) } } }
        }
        all.filter { it.s("state") == "idle" }.groupBy { it.s("category") }.forEach { (c, list) ->
            item(key = "c$c") {
                SettingsSection(words(c)) {
                    list.sortedBy { it.s("name") }.forEach { t ->
                        val last = t.o("last_execution")
                        SettingsNavigationRow(t.s("name"), description = dots(if (last.length() == 0) "Never ran" else "Ran " + ago(last.s("completed_at")), if (t.s("next_run_at").isEmpty()) null else "next " + ago(t.s("next_run_at"))), value = if (last.s("status") == "failed") "Failed" else null, onClick = { app.go("task", t.s("key")) })
                    }
                }
            }
        }
    }
}
/** The server reports progress from 0 to 100; older ones from 0 to 1. */
private fun part(t: JSONObject) = t.d("progress").let { if (it > 1) it / 100 else it }.toFloat().coerceIn(0f, 1f)

@Composable
fun TaskPage(key: String) {
    val app = LocalApp.current; val base = "/admin/tasks/${enc(key)}"
    val l = load("main", 5_000) { a -> (a.all("/admin/tasks").firstOrNull { it.s("key") == key } ?: throw ApiError(404, "This task no longer exists.")) to a.json("$base/history?limit=20").list() }
    val t = l.data?.first
    Page(t?.s("name").orEmpty(), l) {
        val (x, runs) = l.data ?: return@Page
        val idle = x.s("state") == "idle"; val triggers = x.list("triggers")
        item(key = "do") {
            SettingsSection(null, footer = x.s("description")) {
                if (idle) SettingsNavigationRow("Run now", icon = Icons.Outlined.PlayArrow, iconTint = SiloAccent.Mint, showChevron = false, onClick = { app.act("Started") { a -> a.send("POST", "$base/run"); l.reload() } })
                else {
                    Column { SettingsRow(words(x.s("state")), value = "%.0f %%".format(part(x) * 100), description = "Started " + ago(x.s("started_at")))
                    Bar(part(x), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), running = true) }
                    SettingsDestructiveRow("Stop", { app.act("Stopping") { a -> a.send("POST", "$base/cancel"); l.reload() } }, enabled = x.s("state") == "running")
                }
            }
        }
        if (!x.b("manual_only")) item(key = "when") {
            SettingsSection("Schedule", footer = if (triggers.isEmpty()) "Without a schedule the task only runs when you start it." else "Tap a line to remove it.") {
                triggers.forEachIndexed { n, g ->
                    SettingsRow(trigger(g), description = g.i("max_runtime_ms").takeIf { it > 0 }?.let { "Stops after " + span(it) }, onClick = { app.confirm("Remove this schedule?", trigger(g), "Remove") { a -> a.guarded("PUT", "$base/triggers", obj("triggers" to triggers.filterIndexed { k, _ -> k != n })); l.reload() } })
                }
                SettingsNavigationRow("Add schedule", labelColor = SiloAccent.Blue, onClick = {
                    app.ask("Add schedule", listOf(
                        Input("type", "Run", "daily", Kind.Choice, listOf("daily" to "Every day", "weekly" to "Every week", "interval" to "Again and again", "startup" to "At server start")),
                        Input("day", "Day (every week)", "0", Kind.Choice, days.mapIndexed { n, d -> "$n" to d }),
                        Input("time", "Time (every day or week)", "04:00", hint = "24-hour server time"),
                        Input("hours", "Hours between runs (again and again)", "6", Kind.Number),
                    ), "Add") { a, v ->
                        val g = obj("type" to v["type"])
                        if (v["type"] == "daily" || v["type"] == "weekly") { require(Regex("([01]\\d|2[0-3]):[0-5]\\d").matches(v["time"]!!.trim())) { "Enter the time like 04:00." }; g.put("time_of_day", v["time"]!!.trim()) }
                        if (v["type"] == "weekly") g.put("day_of_week", v["day"]!!.toInt())
                        if (v["type"] == "interval") { val h = v["hours"]!!.trim().toDoubleOrNull(); require(h != null && h >= 1 / 60.0) { "Enter how many hours." }; g.put("interval_ms", (h * 3_600_000).toLong()) }
                        a.guarded("PUT", "$base/triggers", obj("triggers" to triggers + g)); l.reload()
                    }
                })
            }
        }
        if (runs.isNotEmpty()) item(key = "runs") {
            SettingsSection("Last runs") { runs.forEach { r -> SettingsRow(time(r.s("started_at")), description = dots("took " + span(r.i("duration_ms")), r.s("error_message")), value = statusWord(r.s("status"))) } }
        }
    }
}

@Composable
fun JobsPage() {
    val app = LocalApp.current; val path = "/admin/jobs?limit=50"
    val l = load("main", 5_000) { page(it, path) }
    Page("Jobs", l) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("No jobs yet", null, Icons.Outlined.Checklist)
        else item(key = "list") {
            SettingsSectionCard {
                p.items.forEach { j ->
                    val g = j.o("progress"); val done = j.b("terminal")
                    Column {
                        SettingsRow(words(j.s("kind")), value = if (done) statusWord(j.s("state")) else if (g.i("total") > 0) "%,d of %,d".format(g.i("current"), g.i("total")) else statusWord(j.s("state")),
                            description = dots(asIs(j.s("library_name")).ifEmpty { j.s("source_label") }, ago(j.s("finished_at").ifEmpty { j.s("created_at") }), j.o("failure").s("detail").ifEmpty { j.o("failure").s("title") }),
                            onClick = if (!j.b("cancelable")) null else ({ app.confirm("Cancel this job?", words(j.s("kind")), "Cancel job") { a -> a.send("POST", "/admin/jobs/${enc(j.s("id"))}/cancel"); l.reload() } }))
                        if (!done && g.i("total") > 0) Bar(g.i("current").toFloat() / g.i("total"), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), running = true)
                    }
                }
            }
        }
        if (p.next.isNotEmpty()) item { Note("Showing the latest 50.") }
    }
}

private fun levelColor(l: String) = when (l.lowercase()) { "error" -> SiloAccent.Red; "warn" -> SiloAccent.Amber; "debug" -> SiloSecondaryText; else -> SiloAccent.Blue }

@Composable
fun LogsPage() {
    val app = LocalApp.current
    val levels = listOf("error" to "Errors", "warn" to "Warnings", "info" to "Info", "" to "All")
    var tab by rememberSaveable { mutableIntStateOf(1) }
    var q by rememberSaveable { mutableStateOf("") }
    val term = settled(q)
    val path = "/admin/logs/app?limit=100" + (if (levels[tab].first.isEmpty()) "" else "&level=" + levels[tab].first) + if (term.isEmpty()) "" else "&q=" + enc(term)
    val l = loadPages(path)
    var open by remember { mutableStateOf<String?>(null) }
    Page("Server log", l, head = {
        item(key = "q") { SettingsSearchField(q, { q = it }) }
        item(key = "tabs") { SettingsChoices(levels.map { it.second }, tab, true) { tab = it } }
    }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("Nothing logged", null, Icons.AutoMirrored.Outlined.Article)
        else itemsIndexed(p.items) { _, e ->
            val id = e.s("id")
            SettingsSectionCard {
                SettingsRow(logTitle(e), labelColor = if (e.s("level") == "error") SiloAccent.Red else SiloOnSurface, onClick = { open = if (open == id) null else id },
                    description = dots(time(e.s("timestamp")), e.s("component")) + (if (e.o("attrs").s("error").isEmpty() || open == id) "" else "\n" + e.o("attrs").s("error").take(160)) + if (open != id) "" else "\n" + e.o("attrs").let { a -> a.keys().asSequence().map { "$it: ${a.s(it)}" }.joinToString("\n") }.ifEmpty { "No more details" }) {
                    Text(e.s("level").uppercase(), style = SettingsTextStyles.badge, color = levelColor(e.s("level")), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        more(app, l, path)
    }
}

/** The server logs every API call under one message; the call itself says more. */
fun logTitle(e: JSONObject): String = e.o("attrs").let { a ->
    if (e.s("message") == "apiv2 request" && a.s("method").isNotEmpty()) "${a.s("method")} ${a.s("path_pattern").removePrefix("/api/v2")} · ${a.s("status")}" else e.s("message")
}

private val routine = listOf("/api/v2/playback", "/api/v2/events", "/api/v2/auth/refresh", "/api/v2/favorites", "/api/v2/settings/values")

/** Whether an audited call changed something an administrator cares about: not a read, a search, or someone simply watching. */
fun isChange(method: String, path: String) = method != "GET" && routine.none { path.startsWith(it) } && listOf("/search", "/query", "/check-mount", "ws-ticket").none { path.endsWith(it) }

/** The audit log takes one method at a time, so the newest changes come from one request for each. */
private suspend fun changes(api: Api): Pages = coroutineScope {
    val all = listOf("POST", "PUT", "PATCH", "DELETE").map { m -> async { api.json("/admin/logs/audit?limit=100&method=$m").list() } }.awaitAll().flatten()
    Pages(all.filter { isChange(it.s("method"), it.s("path")) }.sortedByDescending { it.s("timestamp") }.take(100), "", JSONObject())
}

@Composable
fun AuditPage() {
    val app = LocalApp.current; val path = "/admin/logs/audit?limit=100"
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val l = if (tab == 1) loadPages(path) else load("changes") { a -> changes(a) }
    val names = load("names") { a -> a.all("/admin/users?limit=100").associate { it.s("id") to it.s("username") } }
    var open by remember { mutableStateOf<String?>(null) }
    Page("Audit log", l, head = { item(key = "tabs") { SettingsChoices(listOf("Changes", "Everything"), tab, true) { tab = it } } }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("Nothing recorded", null, Icons.Outlined.Policy)
        else item(key = "list") {
            SettingsSectionCard {
                p.items.forEach { e ->
                    val id = e.s("id"); val who = names.data?.get(e.s("user_id")) ?: if (e.s("user_id").isEmpty()) "Nobody signed in" else "User ${e.s("user_id")}"
                    val changes = e.list("changes").joinToString("\n") { "${it.s("field")}: ${it.s("before").ifEmpty { "empty" }} → ${it.s("after").ifEmpty { "empty" }}" }
                    SettingsRow(e.s("action").ifEmpty { "" }.let { if (it.isEmpty()) e.s("method") + " " + e.s("path").removePrefix("/api/v2") else words(it.replace('.', ' ')) }, value = ago(e.s("timestamp")), onClick = { open = if (open == id) null else id },
                        description = dots(who, e.s("client_ip"), if (e.i("status_code") >= 400) "refused (${e.i("status_code")})" else null) + if (open != id) "" else "\n" + dots(time(e.s("timestamp")), e.s("method") + " " + e.s("path")) + if (changes.isEmpty()) "" else "\n$changes")
                }
            }
        }
        more(app, l, path)
    }
}

@Composable
fun BackupsPage() {
    val app = LocalApp.current
    val l = load("main", 5_000) { it.json("/admin/backups") }
    Page("Backups", l) {
        val b = l.data ?: return@Page; val active = b.optJSONObject("active"); val all = b.list()
        val warn = b.list("warnings")
        if (warn.isNotEmpty()) item(key = "warn") { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { warn.forEach { SettingsStatusBanner(words(it.s("code")), it.s("message")) } } }
        item(key = "do") {
            SettingsSection(null, footer = "Restoring needs the web interface, because it replaces the whole database.") {
                if (active != null) Column {
                    val part = active.d("progress").let { if (it > 1) it / 100 else it }.toFloat()
                    SettingsRow(words(active.s("operation")) + " is running", description = active.s("message"), value = "%.0f %%".format(part * 100))
                    Bar(part, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), running = true)
                } else SettingsNavigationRow("Back up now", icon = Icons.Outlined.Backup, iconTint = SiloAccent.Mint, showChevron = false, enabled = b.b("destination_available") && !b.b("busy"), onClick = { app.act("Backup started") { a -> a.send("POST", "/admin/backups"); l.reload() } })
                SettingsRow("Nightly backups", value = if (b.b("enabled")) "On, keeps ${b.i("keep")}" else "Off")
                SettingsRow("Last good backup", value = ago(b.s("last_success_at")).ifEmpty { "Never" })
                SettingsNavigationRow("Schedule and destination", onClick = { app.go("settings", "backup") })
            }
        }
        if (all.isNotEmpty()) item(key = "list") {
            SettingsSection("Copies") {
                all.forEach { x ->
                    val ok = x.s("status") == "complete"
                    SettingsNavigationRow(time(x.s("created_at")), description = dots(words(x.s("kind")), bytes(x.i("size_bytes")), "Silo " + x.s("silo_version"), if (x.b("key_matches")) null else "made with another key"), value = if (ok) null else words(x.s("status")), onClick = { app.go("backup", x.s("id")) })
                }
            }
        }
    }
}

@Composable
fun BackupPage(id: String) {
    val here = LocalEntry.current; val app = LocalApp.current; val c = LocalContext.current
    val l = load { a -> a.json("/admin/backups").list().firstOrNull { it.s("id") == id } ?: throw ApiError(404, "This backup no longer exists.") }
    val x = l.data; val at = x?.let { instant(it.s("created_at")) }
    Page(x?.let { time(it.s("created_at")) } ?: "Backup", l) {
        x ?: return@Page
        fun save(scope: String, name: String) = app.saveAs(name) { to -> app.act { a -> app.say("Downloading. Keep the app open."); val n = saveBackup(c, a, id, scope, to); app.say("${bytes(n)} saved") } }
        val day = at?.atZone(java.time.ZoneId.systemDefault())?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")).orEmpty()
        item(key = "about") {
            SettingsSectionCard {
                SettingsRow("Status", value = if (x.s("status") == "complete") "Done" else words(x.s("status")))
                SettingsRow("Size", value = bytes(x.i("size_bytes")))
                SettingsRow("Made", value = words(x.s("kind")), description = "Silo " + x.s("silo_version"))
                if (!x.b("key_matches")) SettingsRow("Another key", description = "It was made with another secret key, so this server cannot read the passwords in it.")
            }
        }
        if (x.s("status") == "complete") item(key = "download") {
            SettingsSection("Download to this phone", footer = "A backup holds accounts and settings. Keep the file somewhere safe.") {
                SettingsNavigationRow("Restore set", description = "Settings, accounts and lists. Another Silo server can take it.", icon = Icons.Outlined.Download, iconTint = SiloAccent.Blue, showChevron = false, onClick = { save("restore-set", "silo-$day-restore-set.tar") })
                SettingsNavigationRow("Everything", description = "The whole database, as one zip file.", icon = Icons.Outlined.Download, iconTint = SiloAccent.Violet, showChevron = false, onClick = { save("full", "silo-$day-full.zip") })
            }
        }
        item(key = "delete") { SettingsSectionCard { SettingsButtonRow("Delete backup", {
            app.confirm("Delete this backup?", "${time(x.s("created_at"))}, ${bytes(x.i("size_bytes"))}\nIt cannot be brought back.", "Delete") { a -> a.send("DELETE", "/admin/backups/${enc(id)}"); app.close(here) }
        }) } }
    }
}

/** Writes a backup into the file the user chose, and takes the file away again when that fails. */
private suspend fun saveBackup(c: android.content.Context, a: Api, id: String, scope: String, to: android.net.Uri): Long {
    try {
        val links = a.send("POST", "/admin/backups/${enc(id)}/download-links", obj("scope" to scope)).json.list()
        if (links.isEmpty()) throw ApiError(0, "The server has nothing to download for this backup.")
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var n = 0L
            (c.contentResolver.openOutputStream(to, "wt") ?: throw ApiError(0, "The file could not be written.")).use { file ->
                if (scope != "full") n = a.download(links[0].s("url"), file)
                else java.util.zip.ZipOutputStream(file).use { z -> z.setLevel(0); for (x in links) { z.putNextEntry(java.util.zip.ZipEntry(x.s("name"))); n += a.download(x.s("url"), z); z.closeEntry() } }
            }
            n
        }
    } catch (e: Exception) { runCatching { android.provider.DocumentsContract.deleteDocument(c.contentResolver, to) }; throw e }
}

@Composable
fun NodesPage() {
    val app = LocalApp.current
    val l = load("main", 10_000) { it.all("/admin/nodes") }
    Page("Stream nodes", l) {
        val all = l.data ?: return@Page
        if (all.isEmpty()) empty("No extra nodes", "This server does all the work itself. Nodes are added in the web interface.", Icons.Outlined.Hub)
        items(all, key = { it.s("id") }) { x ->
            val base = "/admin/nodes/${enc(x.s("id"))}"
            fun post(what: String, done: String) = app.act(done) { a -> a.send("POST", "$base/$what"); l.reload() }
            SettingsSection(asIs(x.s("name")), footer = x.s("url")) {
                SettingsRow(words(x.s("type")), value = if (!x.b("enabled")) "Off" else if (x.b("healthy")) "Healthy" else "Not reachable", description = dots(count(x.i("active_jobs"), "job"), "%.1f Mbps".format(x.i("egress_kbps") / 1000.0), "checked " + ago(x.s("last_health_check"))))
                SettingsSwitchRow("Enabled", x.b("enabled"), { on -> app.act { a -> a.guarded("PUT", base, obj("enabled" to on)); l.reload() } }, enabled = "enabled" !in x.strings("env_managed"))
                SettingsNavigationRow("Check now", showChevron = false, onClick = { app.act { a -> val r = a.send("POST", "$base/check").json; app.say(if (r.b("healthy")) "The node answers" else "The node does not answer"); l.reload() } })
                if (x.b("drain_requested")) SettingsNavigationRow("Take new work again", value = words(x.s("drain_state")), showChevron = false, onClick = { post("resume", "The node takes new work") })
                else SettingsNavigationRow("Finish and stop", description = "Running streams end normally, no new ones start.", showChevron = false, onClick = { post("drain", "The node takes no new work") })
            }
        }
    }
}

@Composable
fun ApiKeysPage() {
    val app = LocalApp.current; val c = LocalContext.current
    val l = load { it.all("/admin/api-keys") }
    Page("API keys", l) {
        val all = l.data ?: return@Page
        item(key = "list") {
            SettingsSection(null, footer = "A key can do what its account can do. Tap a key to revoke it.") {
                all.forEach { k ->
                    SettingsRow(asIs(k.s("label")).ifEmpty { k.s("key_prefix") }, description = dots(k.s("key_prefix") + "…", k.s("username"), if (k.s("last_used_at").isEmpty()) "never used" else "used " + ago(k.s("last_used_at"))), value = if (k.s("rate_tier") == "elevated") "Elevated" else null, onClick = {
                        app.confirm("Revoke this key?", "“${k.s("label")}” stops working at once in everything that uses it" + (if (app.api!!.session.access.startsWith(k.s("key_prefix").trimEnd('.', '…', '*')) && k.s("key_prefix").length > 3) ". This app is signed in with it." else "."), "Revoke") { a -> a.guarded("DELETE", "/admin/api-keys/${enc(k.s("id"))}"); l.reload() }
                    })
                }
                SettingsNavigationRow("New key", labelColor = SiloAccent.Blue, onClick = {
                    app.ask("New API key", listOf(Input("label", "What is it for?", required = true)), "Create", "It belongs to your account and has full access.") { a, v ->
                        val k = a.send("POST", "/admin/api-keys", obj("label" to v["label"]!!.trim())).json; l.reload(); once(app, c, "New API key", k.s("key"), "Copy it now. It is not shown again.")
                    }
                })
            }
        }
    }
}
