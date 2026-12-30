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

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private class View(val key: String, val name: String)
private val views = listOf(View("activity", "Playback"), View("titles", "Titles"), View("people", "People"), View("library", "Libraries"), View("devices", "Players"), View("bandwidth", "Data sent"), View("problems", "Playback problems"), View("ai", "AI usage"))
private val ranges = listOf("7d" to "7 days", "30d" to "30 days", "90d" to "90 days", "1y" to "1 year", "all" to "All time")
private fun percent(v: Double) = "%.0f %%".format(v * 100)
private fun hours(s: Long) = if (s < 3600) "${s / 60} min" else "%,d h".format(s / 3600)
private fun day(d: String, unit: String): String = runCatching { LocalDate.parse(d).format(DateTimeFormatter.ofPattern(if (unit == "month") "MMM yyyy" else "d MMM")) }.getOrDefault(d)

/** Names for what the server gives as short codes. */
private val codes = mapOf(
    "video_codec_unsupported" to "Video format not supported", "video_capability_unconfirmed" to "Video support not confirmed", "dynamic_range_unsupported" to "HDR not supported", "resolution_limit" to "Resolution limit",
    "bandwidth_limit" to "Not enough bandwidth", "buffering" to "Buffering", "bandwidth_cap" to "Bandwidth limit", "server_bitrate_limit" to "Speed limit of the server", "quality_selected" to "Lower quality chosen",
    "subtitle_burn_in" to "Subtitles burned in", "direct_play_failed" to "Direct play failed", "audio_codec_unsupported" to "Audio format not supported", "audio_channels_unsupported" to "Audio channels not supported",
    "device_workaround" to "Workaround for the device", "audio_track_selection" to "Other audio track chosen", "container_unsupported" to "File type not supported", "subtitle_unsupported" to "Subtitles not supported",
    "failed_start" to "Did not start", "ended_before_picture" to "Ended before a picture", "heavy_buffering" to "Heavy buffering", "fault" to "Server error", "not_supported" to "Not supported", "policy" to "Not allowed",
    "subtitle_translation" to "Subtitle translation", "metadata_translation" to "Description translation", "transcription" to "Subtitles from speech", "embeddings" to "Recommendations", "dialogue_recap" to "Recaps", "dialogue_ask" to "Questions about a title",
    "direct" to "Direct play", "remux" to "Repackaged", "transcode" to "Transcoded",
)
private fun named(k: String) = codes[k] ?: words(k).ifEmpty { "Unknown" }

@Composable
fun InsightsPage() {
    var at by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(1) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val sorts = listOf("plays" to "Plays", "watch_time" to "Watch time", "viewers" to "Viewers")
    val v = views[at].key
    val path = "/admin/insights/$v?range=${ranges[range].first}&tz=${enc(ZoneId.systemDefault().id)}" + (if (v == "titles") "&limit=10&sort=${sorts[sort].first}" else "") + (if (v == "people") "&limit=50&sort=watch_time&dir=desc" else "")
    val l = load(path) { it.json(path) }
    Page("Insights", l, head = {
        item(key = "pick") {
            SettingsSectionCard {
                SettingsIndexedDropdownRow("Show", views[at].name, views.map { it.name }, at, { at = it })
                SettingsIndexedDropdownRow("Period", ranges[range].second, ranges.map { it.second }, range, { range = it })
                if (v == "titles") SettingsIndexedDropdownRow("Order by", sorts[sort].second, sorts.map { it.second }, sort, { sort = it })
            }
        }
    }) {
        val j = l.data ?: return@Page
        when (v) {
            "activity" -> activity(j); "titles" -> titles(j, sorts[sort].first); "people" -> people(j); "library" -> library(j)
            "devices" -> players(j); "bandwidth" -> bandwidth(j); "problems" -> problems(j); else -> ai(j)
        }
    }
}

private fun LazyListScope.nothing() = empty("Nothing recorded", "There is no data for this period.", Icons.Outlined.Insights)

/** A list as bars, the longest first. */
private fun LazyListScope.ranking(title: String, rows: List<JSONObject>, name: (JSONObject) -> String, value: (JSONObject) -> Double, text: (JSONObject) -> String, footer: String? = null, detail: (JSONObject) -> String? = { null }) {
    val top = rows.maxOfOrNull(value) ?: return
    if (top <= 0) return
    item(key = title) { SettingsSection(title, footer = footer) { rows.forEach { Ranked(name(it), text(it), (value(it) / top).toFloat(), detail(it)) } } }
}

private fun LazyListScope.activity(j: JSONObject) {
    val s = j.o("summary"); if (s.i("plays") == 0L) return nothing()
    val unit = j.s("bucket_unit")
    item(key = "sum") {
        SettingsSection("Summary") {
            SettingsRow("Plays", value = "%,d".format(s.i("plays")))
            SettingsRow("Watch time", value = hours(s.i("watch_seconds")))
            SettingsRow("Accounts", value = "%,d".format(s.i("unique_accounts")))
            SettingsRow("Most at once", value = count(s.i("peak_concurrent_streams"), "stream"), description = time(s.s("peak_concurrent_at")).ifEmpty { null })
            SettingsRow("Watched to the end", value = percent(s.d("completion_rate")))
        }
    }
    item(key = "plays") {
        SettingsSection("Plays", footer = "Tap a column to read it.") {
            Columns(j.list("buckets").map { b -> Bucket(day(b.s("label_date"), unit), listOf(b.d("direct"), b.d("remux"), b.d("transcode"))) }, listOf("Direct play", "Repackaged", "Transcoded")) { "%,.0f".format(it) }
            val all = maxOf(1, s.i("direct_plays") + s.i("remux_plays") + s.i("transcode_plays"))
            listOf("direct", "remux", "transcode").forEach { k -> SettingsRow(named(k), value = "%,d (%s)".format(s.i(k + "_plays"), percent(s.d(k + "_plays") / all))) }
        }
    }
    val heat = j.list("heatmap").associate { (it.i("day_of_week").toInt() to it.i("hour").toInt()) to it.i("plays") }.filterValues { it > 0 }
    if (heat.isNotEmpty()) item(key = "heat") { SettingsSection("When people watch", footer = "Tap a field to read it. Hours are in this phone's time zone.") { Heat(heat) } }
}

private fun LazyListScope.titles(j: JSONObject, sort: String) {
    val lists = listOf("Movies" to j.list("movies"), "Series" to j.list("shows"), "Libraries" to j.list("libraries"))
    if (lists.all { it.second.isEmpty() }) return nothing()
    fun value(x: JSONObject) = when (sort) { "watch_time" -> x.d("watch_seconds"); "viewers" -> x.d("viewers"); else -> x.d("plays") }
    fun text(x: JSONObject) = when (sort) { "watch_time" -> hours(x.i("watch_seconds")); "viewers" -> count(x.i("viewers"), "viewer"); else -> count(x.i("plays"), "play") }
    lists.forEach { (t, rows) -> ranking(t, rows, { asIs(titleOf(it)) }, ::value, ::text) { x -> dots(count(x.i("plays"), "play").takeIf { sort != "plays" }, hours(x.i("watch_seconds")).takeIf { sort != "watch_time" }, count(x.i("viewers"), "viewer").takeIf { sort != "viewers" }) } }
    val left = j.list("least_finished")
    if (left.isNotEmpty()) item(key = "left") { SettingsSection("Seldom finished") { left.forEach { SettingsRow(asIs(titleOf(it)), value = "%,d of %,d finished".format(it.i("completed_plays"), it.i("plays"))) } } }
}
private fun titleOf(x: JSONObject) = x.s("title").ifEmpty { x.s("name") } + if (x.i("year") > 0) " (${x.i("year")})" else ""

private fun LazyListScope.people(j: JSONObject) {
    val rows = j.list("accounts"); if (rows.isEmpty()) return nothing()
    ranking("Watch time", rows, { asIs(it.s("username")) }, { it.d("watch_seconds") }, { hours(it.i("watch_seconds")) }) { x -> dots(count(x.i("plays"), "play"), percent(x.d("direct_rate")) + " direct", "last seen " + ago(x.s("last_seen_at")), x.s("top_client")) }
}

private fun LazyListScope.library(j: JSONObject) {
    val s = j.o("summary"); if (s.i("titles") == 0L) return nothing()
    item(key = "sum") {
        SettingsSection("Summary") {
            SettingsRow("Titles played", value = "%,d of %,d".format(s.i("played_titles"), s.i("titles")))
            SettingsRow("Never started", value = "%,d".format(s.i("never_started")))
            SettingsRow("Added", value = "%,d".format(s.i("added_titles")), description = count(s.i("added_played"), "of them played", "of them played"))
            if (!s.isNull("median_days_to_first_play")) SettingsRow("Until the first play", value = "%.1f d".format(s.d("median_days_to_first_play")), description = "Half of the new titles are played sooner.")
        }
    }
    item(key = "libs") { SettingsSection("Played share") { j.list("libraries").forEach { x -> val p = x.d("played_titles") / maxOf(1, x.i("titles")); Ranked(asIs(x.s("name")), percent(p), p.toFloat(), "%,d of %,d".format(x.i("played_titles"), x.i("titles"))) } } }
    ranking("Genres", j.list("genres").take(10), { it.s("key") }, { it.d("plays") }, { count(it.i("plays"), "play") })
    ranking("Decades", j.list("decades"), { it.s("key") }, { it.d("plays") }, { count(it.i("plays"), "play") })
    val fresh = j.list("recently_added_unplayed")
    if (fresh.isNotEmpty()) item(key = "fresh") { SettingsSection("New and not played yet") { fresh.take(15).forEach { SettingsRow(asIs(titleOf(it)), description = asIs(it.s("library_name")), value = ago(it.s("added_at"))) } } }
}

private fun LazyListScope.players(j: JSONObject) {
    val s = j.o("summary"); if (s.i("total_sessions") == 0L) return nothing()
    item(key = "sum") {
        SettingsSection("Summary") {
            SettingsRow("Sessions", value = "%,d".format(s.i("total_sessions")))
            listOf("direct", "remux", "transcode").forEach { SettingsRow(named(it), value = "%,d".format(s.i(it + "_sessions"))) }
            if (s.i("transcode_sessions") > 0) SettingsRow("Transcoded on the graphics chip", value = "%,d".format(s.i("hw_transcode_sessions")))
        }
    }
    ranking("Players", j.list("matrix").take(20), { it.s("client_name") }, { it.d("total_sessions") }, { count(it.i("total_sessions"), "session") }) { x -> dots(words(x.s("device_platform")), percent(x.d("direct_rate")) + " direct") }
    ranking("Why files were converted", j.list("adaptation_reasons"), { named(it.s("reason")) }, { it.d("sessions") }, { count(it.i("sessions"), "session") })
    ranking("Sent resolution", j.list("delivered_resolutions"), { it.s("key").ifEmpty { "Unknown" } }, { it.d("sessions") }, { count(it.i("sessions"), "session") })
}

private fun LazyListScope.bandwidth(j: JSONObject) {
    val s = j.o("summary"); if (s.i("total_egress_bytes") == 0L) return nothing()
    item(key = "sum") {
        SettingsSection("Summary") {
            SettingsRow("Sent", value = bytes(s.i("total_egress_bytes")))
            SettingsRow("Average per day", value = bytes(s.i("avg_daily_bytes")))
            SettingsRow("Highest speed", value = "%.1f Mbps".format(s.i("peak_egress_kbps") / 1000.0), description = time(s.s("peak_egress_at")).ifEmpty { null })
            SettingsRow("Downloads", value = bytes(s.i("download_egress_bytes")))
            SettingsRow("Sessions at home", value = "%,d".format(s.i("local_sessions")))
            SettingsRow("Sessions away from home", value = "%,d".format(s.i("remote_sessions")))
        }
    }
    val points = j.list("points")
    if (points.isNotEmpty()) {
        item(key = "sent") { SettingsSection("Data sent per day", footer = "Tap a column to read it.") { Columns(points.map { Bucket(day(it.s("date"), "day"), listOf(it.d("egress_bytes"))) }, listOf("Sent")) { bytes(it.toLong()) } } }
        item(key = "speed") { SettingsSection("Highest speed per day") { Columns(points.map { Bucket(day(it.s("date"), "day"), listOf(it.d("peak_egress_kbps"))) }, listOf("Speed")) { "%.1f Mbps".format(it / 1000) } } }
    }
    if (j.b("has_remote_nodes")) ranking("Sent by", j.list("sources"), { asIs(it.s("name")) }, { it.d("egress_bytes") }, { bytes(it.i("egress_bytes")) })
}

private fun LazyListScope.problems(j: JSONObject) {
    val t = j.o("totals"); val r = t.o("refused_starts"); val list = j.list("problems"); val refused = j.list("refusals")
    if (list.isEmpty() && refused.isEmpty()) return empty("No problems", "Nothing went wrong in this period.", Icons.Outlined.CheckCircle)
    item(key = "sum") {
        SettingsSection("Summary") {
            listOf("failed_start" to "failed_starts", "ended_before_picture" to "ended_before_picture", "heavy_buffering" to "heavy_buffering").forEach { (n, k) -> SettingsRow(named(n), value = "%,d".format(t.i(k))) }
            SettingsRow("Refused by the server", value = "%,d".format(r.i("fault") + r.i("not_supported") + r.i("policy")))
        }
    }
    ranking("By player", j.list("groups").take(10), { it.s("key").ifEmpty { "Unknown" } }, { bad(it) }, { count(bad(it).toLong(), "problem") }) { count(it.i("sessions"), "session") }
    if (list.isNotEmpty()) item(key = "list") {
        SettingsSection("Sessions with problems") {
            list.take(50).forEach { x ->
                val title = x.s("series_title").ifEmpty { x.s("title") } + if (x.i("episode_number") > 0) " S%02dE%02d".format(x.i("season_number"), x.i("episode_number")) else ""
                SettingsRow(asIs(title).ifEmpty { "Unknown title" }, value = ago(x.s("ended_at")), description = named(x.s("kind")) + "\n" + dots(x.s("user_name"), x.s("client_name"), x.s("device_model")) + if (x.i("stall_count") > 0) "\n" + dots(count(x.i("stall_count"), "stop"), span(x.i("stall_total_ms"))) else "")
            }
        }
    }
    if (refused.isNotEmpty()) item(key = "no") { SettingsSection("Refused by the server") { refused.take(30).forEach { x -> SettingsRow(asIs(x.s("title")).ifEmpty { "Unknown title" }, value = "%,d×".format(maxOf(1, x.i("count"))), description = named(x.s("reason").ifEmpty { x.s("kind") }) + "\n" + dots(x.s("user_name"), x.s("client_name"), ago(x.s("last_at")))) } } }
}
private fun bad(x: JSONObject) = x.d("failed_starts") + x.d("ended_before_picture") + x.d("heavy_buffering") + x.d("refused_starts")

private fun LazyListScope.ai(j: JSONObject) {
    val s = j.o("summary"); if (s.i("requests") == 0L) return nothing()
    item(key = "sum") {
        SettingsSection("Summary") {
            SettingsRow("Requests to the model", value = "%,d".format(s.i("requests")))
            SettingsRow("Tokens read", value = "%,d".format(s.i("input_tokens")))
            SettingsRow("Tokens written", value = "%,d".format(s.i("output_tokens")))
            if (s.d("audio_seconds") > 0) SettingsRow("Audio transcribed", value = hours(s.d("audio_seconds").toLong()))
        }
    }
    val p = j.list("points")
    if (p.isNotEmpty()) item(key = "days") { SettingsSection("Tokens per day", footer = "Tap a column to read it.") { Columns(p.map { Bucket(day(it.s("date"), "day"), listOf(it.d("input_tokens"), it.d("output_tokens"))) }, listOf("Read", "Written")) { "%,.0f".format(it) } } }
    ranking("Used for", j.list("features"), { named(it.s("feature")) }, { it.d("total_tokens") + it.d("audio_seconds") }, { if (it.i("total_tokens") > 0) count(it.i("total_tokens"), "token") else hours(it.d("audio_seconds").toLong()) }) { count(it.i("requests"), "request") }
    ranking("Models", j.list("models"), { it.s("model") }, { it.d("total_tokens") + it.d("audio_seconds") }, { if (it.i("total_tokens") > 0) count(it.i("total_tokens"), "token") else hours(it.d("audio_seconds").toLong()) }) { it.s("provider_name") }
}
