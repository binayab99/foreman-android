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

private const val PREPARE = "/admin/downloads/preparations"
private const val STORE = "/admin/downloads/storage"
private val states = listOf("" to "All", "in_use" to "In use", "cached" to "Kept for later", "expired" to "Expired")
private val orders = listOf("size" to "Size", "last_used" to "Last used", "created" to "Prepared")
private val gone = mapOf("cache_expired" to "Not used for a while", "budget" to "Over the space limit", "disk_ceiling" to "Disk too full", "admin_delete" to "Deleted by an administrator", "untracked" to "Left-over files", "missing" to "File was missing", "revoked" to "Taken back", "device_removed" to "Device removed")

private fun titleOf(x: JSONObject) = x.s("series_name").ifEmpty { x.s("media_title") }.ifEmpty { x.s("title") } + (if (x.i("episode_number") > 0) " S%02dE%02d".format(x.i("season_number"), x.i("episode_number")) else "") + if (x.i("year") > 0) " (${x.i("year")})" else ""

/** Says how a batch went when the server left something undone. */
private fun check(r: JSONObject) {
    val bad = r.list("results").map { it.s("outcome") }.filter { it in listOf("not_found", "not_applicable", "in_use", "not_ready", "failed") }
    if (bad.isNotEmpty()) throw ApiError(0, when (bad.first()) { "in_use" -> "A download needs this file right now."; "not_found" -> "This no longer exists."; "failed" -> "The file could not be deleted."; else -> "This is not possible in its current state." })
}

/** Files made ready for downloading to devices: the work, the files and the space. */
@Composable
fun DownloadsPage() {
    val app = LocalApp.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var state by rememberSaveable { mutableIntStateOf(0) }
    var order by rememberSaveable { mutableIntStateOf(0) }
    val path = "$STORE/files?limit=50&sort=${orders[order].first}" + if (state == 0) "" else "&state=" + states[state].first
    val queue = if (tab == 0) load("queue", 4_000) { it.json("$PREPARE?limit=100") } else null
    val files = if (tab == 1) loadPages(path) else null
    val space = if (tab == 2) load("space", 15_000) { a -> a.json(STORE) to a.json("$STORE/events?limit=30").list() } else null
    val l = queue ?: files ?: space!!
    Page("Prepared downloads", l, head = {
        item(key = "tabs") { SettingsChoices(listOf("Queue", "Files", "Storage"), tab, true) { tab = it } }
        if (tab == 1) item(key = "sort") {
            SettingsSectionCard {
                SettingsIndexedDropdownRow("Show", states[state].second, states.map { it.second }, state, { state = it })
                SettingsIndexedDropdownRow("Order by", orders[order].second, orders.map { it.second }, order, { order = it })
            }
        }
    }) {
        queue?.data?.let { queue(app, queue, it) }
        files?.data?.let { p ->
            if (p.items.isEmpty()) empty("No prepared files", "A file is prepared when someone downloads a title in another quality.", Icons.Outlined.Download)
            else item(key = "files") {
                SettingsSection(null, footer = "Tap a file to delete it. Devices keep the copies they have finished downloading.") {
                    p.items.forEach { x ->
                        SettingsRow(asIs(titleOf(x)), value = bytes(x.i("bytes")), description = dots(states.firstOrNull { it.first == x.s("state") }?.second, x.s("resolution"), x.s("video_codec").uppercase(), x.s("location_name")) + "\n" + dots("used " + ago(x.s("last_used_at")), x.i("waiting").takeIf { it > 0 }?.let { "$it waiting" }, x.i("finished").takeIf { it > 0 }?.let { "$it downloaded" }), onClick = {
                            val busy = x.s("state") == "in_use"
                            app.confirm("Delete this file?", asIs(titleOf(x)) + ", " + bytes(x.i("bytes")) + if (busy) "\nA download still needs it. It is prepared again after this." else "", "Delete") { a ->
                                check(a.send("POST", "$STORE/files/delete", obj("ids" to listOf(x.s("id")), "include_in_use" to busy)).json); files.reload(); app.say("File deleted")
                            }
                        })
                    }
                }
            }
            more(app, files, path)
        }
        space?.data?.let { (s, events) -> storage(app, space, s, events) }
    }
}

private fun LazyListScope.queue(app: App, l: Loader<JSONObject>, j: JSONObject) {
    val all = j.list()
    if (all.isEmpty()) return empty("Nothing is being prepared", "A file is prepared when someone downloads a title in another quality.", Icons.Outlined.Download)
    fun send(what: String, ids: List<String>, done: String) = app.act(done) { a -> val r = a.send("POST", "$PREPARE/$what", obj("ids" to ids)).json; l.reload(); if (ids.size == 1) check(r) }
    listOf("running" to "Running", "queued" to "Waiting", "retrying" to "Trying again", "paused" to "Paused", "failed" to "Failed").forEach { (state, name) ->
        val some = all.filter { it.s("state") == state }
        if (some.isNotEmpty()) item(key = state) {
            SettingsSection(name) {
                some.forEach { x ->
                    val id = x.s("id"); val p = x.optJSONObject("progress"); val part = p?.let { it.d("encoded_seconds") / maxOf(1.0, it.d("duration_seconds")) }
                    Column {
                        SettingsRow(asIs(titleOf(x)), value = part?.let { "%.0f %%".format(it * 100) }, description = dots(x.o("output").s("resolution"), x.o("output").s("video_codec").uppercase(), x.o("worker").s("name"), p?.d("speed")?.takeIf { it > 0 }?.let { "%.1f×".format(it) }) +
                            "\n" + dots(*x.list("requesters").map { r -> r.s("username") }.distinct().toTypedArray()) + x.s("error").let { if (it.isEmpty()) "" else "\n$it" })
                        if (part != null) Bar(part.toFloat(), modifier = Modifier.padding(horizontal = 16.dp), running = true)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                            if (state == "paused") TextButton({ send("resume", listOf(id), "Resumed") }, ButtonDefaults.shapes()) { Text("Resume") }
                            else if (state != "failed") TextButton({ send("pause", listOf(id), "Paused") }, ButtonDefaults.shapes()) { Text("Pause") }
                            TextButton({ app.confirm(if (state == "failed") "Remove this job?" else "Cancel this job?", asIs(titleOf(x)) + (if (state == "failed") "" else "\nDownloads waiting for it fail."), if (state == "failed") "Remove" else "Cancel the job") { a -> check(a.send("POST", "$PREPARE/cancel", obj("ids" to listOf(id))).json); l.reload() } }, ButtonDefaults.shapes()) { Text(if (state == "failed") "Remove" else "Cancel", color = SiloDestructive) }
                        }
                    }
                }
            }
        }
    }
    val live = all.filter { it.s("state") in listOf("running", "queued", "retrying") }.map { it.s("id") }; val held = all.filter { it.s("state") == "paused" }.map { it.s("id") }
    if (live.size > 1 || held.size > 1) item(key = "all") {
        SettingsSectionCard {
            if (live.size > 1) SettingsButtonRow("Pause all", { send("pause", live, "Paused") }, labelColor = SiloAccent.Blue)
            if (held.size > 1) SettingsButtonRow("Resume all", { send("resume", held, "Resumed") }, labelColor = SiloAccent.Blue)
        }
    }
}

private fun LazyListScope.storage(app: App, l: Loader<*>, s: JSONObject, events: List<JSONObject>) {
    s.list("locations").forEach { x ->
        item(key = x.s("key")) {
            val u = x.o("usage"); val used = x.i("in_use_bytes") + x.i("cached_bytes"); val budget = x.i("budget_bytes"); val at = "$STORE/locations/${enc(x.s("key"))}"
            SettingsSection(asIs(x.s("name")).ifEmpty { "This server" }, footer = x.s("dir").ifEmpty { null }) {
                if (!x.b("online")) SettingsRow("Not reachable")
                if (x.b("storage_full")) SettingsStatusBanner("Storage is full", "No new files are prepared here.", Modifier.padding(12.dp))
                Meter("Prepared files", if (budget > 0) used.toFloat() / budget else if (u.i("fs_total_bytes") > 0) used.toFloat() / u.i("fs_total_bytes") else 0f, bytes(used), if (budget > 0) "Limit ${bytes(budget)}" else "No limit")
                if (u.i("fs_total_bytes") > 0) Meter("Disk", u.i("fs_used_bytes").toFloat() / u.i("fs_total_bytes"), "${bytes(u.i("fs_used_bytes"))} of ${bytes(u.i("fs_total_bytes"))}")
                SettingsRow("In use", value = bytes(x.i("in_use_bytes")), description = count(x.i("in_use_files"), "file"))
                SettingsRow("Kept for later", value = bytes(x.i("cached_bytes")), description = count(x.i("cached_files"), "file"))
                SettingsNavigationRow("Clean up now", description = "Deletes expired files and what is over the limit.", showChevron = false, onClick = { app.act { a -> val r = a.send("POST", "$at/cleanup").json; app.say(if (r.i("freed_bytes") > 0) "${bytes(r.i("freed_bytes"))} freed" else "Nothing to clean up"); l.reload() } })
                if (x.i("untracked_files") > 0) SettingsDestructiveRow("Delete left-over files", {
                    app.confirm("Delete left-over files?", "${count(x.i("untracked_files"), "file")}, ${bytes(x.i("untracked_bytes"))}\nThey belong to no download.", "Delete") { a -> val r = a.send("POST", "$at/untracked/delete").json; l.reload(); app.say("${bytes(r.i("bytes"))} freed") }
                }, value = bytes(x.i("untracked_bytes")))
            }
        }
    }
    item(key = "rules") {
        SettingsSection("Rules") {
            SettingsRow("Unused files are kept for", value = span(s.i("cache_hours") * 3_600_000))
            SettingsRow("Freed in 30 days", value = bytes(s.i("freed_last_30_days_bytes")))
        }
    }
    if (events.isNotEmpty()) item(key = "events") {
        SettingsSection("Clean-up history") { events.forEach { e -> SettingsRow(gone[e.s("reason")] ?: words(e.s("reason")), value = ago(e.s("occurred_at")), description = dots(count(e.i("count"), "file"), bytes(e.i("bytes"))) + e.strings("titles").take(3).let { if (it.isEmpty()) "" else "\n" + it.joinToString(", ") }) } }
    }
}
