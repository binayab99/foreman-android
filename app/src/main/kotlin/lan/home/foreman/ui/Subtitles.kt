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

import java.util.Locale
import kotlinx.coroutines.delay

private const val PROVIDERS = "/admin/subtitle-providers"
private val providerNames = mapOf("opensubtitles" to "OpenSubtitles", "subdl" to "SubDL", "subsource" to "SubSource")
private val kinds = mapOf("transcribe" to "From speech", "translate" to "Translation", "transcribe_translate" to "From speech, translated")
private fun language(code: String) = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifEmpty { code }.replaceFirstChar { it.uppercase() }
private fun titleOf(x: JSONObject) = x.s("title") + if (x.i("episode") > 0) " S%02dE%02d".format(x.i("season"), x.i("episode")) else ""

@Composable
fun SubtitlesPage() {
    val app = LocalApp.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var typed by rememberSaveable { mutableStateOf("") }
    var q by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(typed) { if (typed.trim() != q) { delay(400); q = typed.trim() } }
    val path = "/admin/subtitles?limit=50" + if (q.isEmpty()) "" else "&q=" + enc(q)
    val files = if (tab == 0) loadPages(path) else null
    val jobs = if (tab == 1) load("jobs", 5_000) { a -> a.all("/admin/subtitle-jobs") to a.json("/admin/subtitle-jobs/history?period=month") } else null
    val sources = if (tab == 2) load("sources") { it.json(PROVIDERS).list("providers") } else null
    Page("Subtitles", files ?: jobs ?: sources, head = {
        item(key = "tabs") { SettingsChoices(listOf("Files", "Jobs", "Sources"), tab, true) { tab = it } }
        if (tab == 0) item(key = "search") { SettingsSearchField(typed, { typed = it }, placeholder = "Search titles") }
    }) {
        files?.data?.let { p ->
            if (p.items.isEmpty()) empty(if (q.isEmpty()) "No subtitles stored" else "Nothing found", null, Icons.Outlined.Subtitles)
            else item(key = "files") {
                SettingsSection(if (q.isEmpty()) dots(count(p.extra.i("provider_downloads"), "download"), count(p.extra.i("uploads"), "upload")) else count(p.extra.i("total"), "file"), footer = "Tap a file to delete it.") {
                    p.items.forEach { x ->
                        val from = providerNames[x.s("provider")] ?: words(x.s("provider"))
                        SettingsRow(asIs(x.s("media_title")).ifEmpty { x.s("release_name") }, value = language(x.s("language")), description = dots(from, x.s("format").uppercase(), "Hearing impaired".takeIf { x.b("hearing_impaired") }, x.s("downloaded_by").ifEmpty { x.s("uploader_username") }, ago(x.s("created_at"))) + x.s("release_name").let { if (it.isEmpty()) "" else "\n$it" }, onClick = {
                            app.confirm("Delete these subtitles?", x.s("media_title") + ", " + language(x.s("language")), "Delete") { a -> a.guarded("DELETE", "/admin/subtitles/${enc(x.s("id"))}"); files.reload(); app.say("Subtitles deleted") }
                        })
                    }
                }
            }
            more(app, files, path)
        }
        jobs?.data?.let { (now, past) ->
            if (now.isEmpty()) item(key = "none") { SettingsSection("In progress") { SettingsProse("No subtitles are being made.") } }
            else item(key = "now") {
                SettingsSection("In progress", footer = "Tap a job to stop it.") {
                    now.forEach { x ->
                        val part = x.d("progress").let { if (it > 1) it / 100 else it }
                        Column {
                            SettingsRow(asIs(titleOf(x)), value = if (x.s("status") == "pending") "Waiting" else "%.0f %%".format(part * 100), description = dots(kinds[x.s("kind")], language(x.s("language")), x.s("requester")), onClick = {
                                app.confirm("Stop this job?", asIs(titleOf(x)), "Stop") { a -> a.send("POST", "/admin/subtitle-jobs/${enc(x.s("id"))}/cancel"); jobs.reload() }
                            })
                            if (x.s("status") == "running") Bar(part.toFloat(), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), running = true)
                        }
                    }
                }
            }
            val recent = past.list("recent")
            item(key = "month") { SettingsSection("Last month") { SettingsRow("Finished", value = "%,d".format(past.i("completed"))); SettingsRow("Failed", value = "%,d".format(past.i("failed"))) } }
            if (recent.isNotEmpty()) item(key = "past") {
                SettingsSection("Finished lately") { recent.forEach { x -> SettingsRow(asIs(titleOf(x)), value = if (x.s("status") == "failed") "Failed" else ago(x.s("updated_at")), description = dots(kinds[x.s("kind")], language(x.s("language")), x.s("requester"))) } }
            }
        }
        sources?.data?.forEach { x ->
            val id = x.s("provider_name"); val name = providerNames[id] ?: words(id); val at = "$PROVIDERS/${enc(id)}"; val login = id == "opensubtitles"
            item(key = id) {
                SettingsSection(name) {
                    val ready = x.b("has_api_key") || x.b("has_credentials")
                    SettingsSwitchRow("Enabled", x.b("enabled"), { on -> app.act { a -> a.guarded("PUT", at, obj("enabled" to on)); sources.reload() } }, enabled = ready || x.b("enabled"), description = if (ready) null else "Enter the sign-in details first.")
                    SettingsNavigationRow("Sign-in details", value = if (ready) "Saved" else "Not set", onClick = {
                        val hint = if (ready) "Saved. Leave empty to keep it." else null
                        app.ask(name, listOfNotNull(Input("api_key", "API key", kind = Kind.Password, hint = hint), if (login) Input("username", "Username", hint = hint) else null, if (login) Input("password", "Password", kind = Kind.Password, hint = hint) else null)) { a, v ->
                            val given = v.filterValues { it.isNotBlank() }; require(given.isNotEmpty()) { "Nothing was entered." }
                            a.guarded("PUT", at, obj("enabled" to (x.b("enabled") || !ready), *given.map { it.key to it.value.trim() }.toTypedArray())); sources.reload(); app.say("Saved")
                        }
                    })
                    SettingsNavigationRow("Test connection", showChevron = false, enabled = ready, onClick = { app.act { a -> val r = a.send("POST", "$at/test", obj()).json; app.say(if (r.b("success")) "It works" else r.s("error").ifEmpty { "It does not work" }) } })
                    if (ready) SettingsDestructiveRow("Remove the sign-in details", { app.confirm("Remove the sign-in details?", "$name is switched off.", "Remove") { a -> a.guarded("PUT", at, obj("enabled" to false, "clear_credentials" to true)); sources.reload() } })
                }
            }
        }
    }
}
