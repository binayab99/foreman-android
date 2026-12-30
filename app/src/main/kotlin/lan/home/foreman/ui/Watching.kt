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
import java.util.UUID

private fun title(o: JSONObject): String {
    val series = o.s("series_title")
    if (series.isEmpty()) return o.s("media_title")
    val n = if (o.isNull("episode_number")) "" else "S%d E%d".format(o.i("season_number"), o.i("episode_number"))
    return dots(series, n, o.s("media_title").takeIf { it != series })
}

private fun method(o: JSONObject) = when (o.s("effective_play_method").ifEmpty { o.s("play_method") }) { "direct" -> "Direct play"; "remux" -> "Remux"; "transcode" -> "Transcode"; else -> words(o.s("play_method")) }

private suspend fun command(a: Api, id: String, what: String, vararg more: Pair<String, Any?>) {
    // The server drops a command whose number is not higher than the last one; the clock always is.
    a.send("POST", "/admin/sessions/${enc(id)}/$what", obj("command_id" to UUID.randomUUID().toString(), "sequence" to System.currentTimeMillis(), *more))
}

@Composable
fun LivePage() {
    val app = LocalApp.current
    val l = load("main", 5_000) { a -> a.all("/admin/sessions?limit=100").distinctBy { it.s("session_id") } }
    Page("Playing now", l) {
        val all = l.data ?: return@Page
        if (all.isEmpty()) empty("Nobody is watching", "Sessions appear here as soon as something plays.", Icons.Outlined.PlayCircle)
        items(all, key = { it.s("session_id") }) { s ->
            SettingsSectionCard { Column {
                SettingsNavigationRow(asIs(title(s)), description = dots(s.s("username"), s.s("profile_name").takeIf { it != s.s("username") }, s.s("client_label").ifEmpty { s.s("client_name") }),
                    value = if (s.b("is_paused")) "Paused" else method(s), onClick = { app.go("session", s.s("session_id")) })
                val whole = s.i("file_duration")
                if (whole > 0) Bar((s.d("position_seconds") / whole).toFloat(), if (s.b("is_paused")) SiloAccent.Amber else SiloAccent.Blue, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), running = !s.b("is_paused"))
            } }
        }
    }
}

@Composable
fun SessionPage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current
    val l = load("main", 5_000) { a -> a.all("/admin/sessions?limit=100").firstOrNull { it.s("session_id") == id } ?: JSONObject() }
    Page("Session", l) {
        val s = l.data ?: return@Page
        if (s.length() == 0) { empty("This session has ended", null, Icons.Outlined.PlayCircle); return@Page }
        item(key = "what") {
            SettingsSection(null) {
                SettingsRow(asIs(title(s)), description = dots(s.s("username"), s.s("profile_name").takeIf { it != s.s("username") }))
                SettingsRow("Position", value = clock(s.d("position_seconds").toLong()) + if (s.i("file_duration") > 0) " of " + clock(s.i("file_duration")) else "")
                SettingsRow("Started", value = ago(s.s("started_at")))
            }
        }
        item(key = "do") {
            SettingsSection("Control", footer = if (s.b("has_playback_control")) null else "This player does not take commands. Ending the session on the server still works.") {
                val can = s.b("has_playback_control")
                if (s.b("is_paused")) SettingsNavigationRow("Resume", icon = Icons.Outlined.PlayArrow, iconTint = SiloAccent.Mint, enabled = can, showChevron = false, onClick = { app.act("Asked the player to resume") { command(it, id, "resume"); l.reload() } })
                else SettingsNavigationRow("Pause", icon = Icons.Outlined.Pause, iconTint = SiloAccent.Amber, enabled = can, showChevron = false, onClick = { app.act("Asked the player to pause") { command(it, id, "pause"); l.reload() } })
                SettingsNavigationRow("Send a message", icon = Icons.AutoMirrored.Outlined.Message, enabled = can, showChevron = false, onClick = {
                    app.ask("Message on their screen", listOf(Input("m", "Message", kind = Kind.Long, required = true)), "Send") { a, v -> command(a, id, "message", "message" to v["m"].orEmpty().trim()); app.say("Sent") }
                })
                SettingsNavigationRow("Stop playback", icon = Icons.Outlined.Stop, iconTint = SiloAccent.Rose, enabled = can, showChevron = false, onClick = { app.act("Asked the player to stop") { command(it, id, "stop"); l.reload() } })
                SettingsDestructiveRow("End the session", { app.confirm("End this session?", "Playback stops at once. They can start it again.", "End session") { a -> a.send("POST", "/admin/sessions/${enc(id)}/terminate", obj()); app.say("Session ended"); app.close(here) } })
            }
        }
        item(key = "how") {
            fun kbps(k: String) = s.i(k).takeIf { it > 0 }?.let { "%.1f Mbps".format(it / 1000.0) }
            SettingsSection("Stream") {
                SettingsRow("Method", value = method(s))
                SettingsRow("Source", value = dots(s.s("source_video_resolution"), s.s("source_video_codec").uppercase(), s.s("source_audio_codec").uppercase(), kbps("source_bitrate_kbps")))
                val out = dots(s.s("target_resolution"), s.s("target_video_codec").uppercase(), s.s("target_audio_codec").uppercase(), kbps("target_bitrate_kbps"))
                if (out.isNotEmpty()) SettingsRow("Sent as", value = out)
                if (s.s("transcode_hw_accel").isNotEmpty()) SettingsRow("Hardware", value = s.s("transcode_hw_accel"))
                s.strings("adaptation_reasons").takeIf { it.isNotEmpty() }?.let { SettingsRow("Why it is converted", description = it.joinToString(", ") { r -> words(r) }) }
            }
        }
        item(key = "who") {
            SettingsSection("Player") {
                SettingsRow("App", value = dots(s.s("client_name"), s.s("client_version")))
                SettingsRow("Platform", value = words(s.s("device_platform")))
                SettingsRow("Address", value = dots(s.s("client_ip"), words(s.s("stream_location"))))
            }
        }
    }
}

@Composable
fun HistoryPage() {
    val app = LocalApp.current
    var q by rememberSaveable { mutableStateOf("") }
    val term = settled(q)
    val path = "/admin/playback-history?limit=50" + if (term.isEmpty()) "" else "&search=" + enc(term)
    val l = loadPages(path)
    Page("Playback history", l, head = { item(key = "q") { SettingsSearchField(q, { q = it }) } }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("Nothing found", null, Icons.Outlined.History)
        else item(key = "list") {
            SettingsSectionCard {
                p.items.forEach { h ->
                    val seen = if (h.isNull("played_seconds")) null else clock(h.d("played_seconds").toLong())
                    SettingsRow(asIs(title(h)), description = dots(h.s("username").ifEmpty { h.s("profile_name") }, h.s("client_name"), method(h), seen?.let { "$it watched" }), value = ago(h.s("ended_at")))
                }
            }
        }
        more(app, l, path)
    }
}

/** What was typed, once typing has paused. */
@Composable
fun settled(q: String): String {
    var v by rememberSaveable { mutableStateOf(q.trim()) }
    LaunchedEffect(q) { if (q.trim() != v) { kotlinx.coroutines.delay(400); v = q.trim() } }
    return v
}
