package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
class SettingField(val key: String, val label: String, val type: String, val desc: String?, val unit: String?, val scale: Double, val options: List<Pair<String, String>>, val advanced: Boolean)
class SettingGroup(val title: String, val footer: String?, val fields: List<SettingField>)
class SettingPage(val id: String, val title: String, val subtitle: String, val icon: ImageVector, val tint: Color, val groups: List<SettingGroup>)

private var parsed: List<SettingPage>? = null

/** The settings pages, made from the Silo web interface's own pages; see tools/README.md. */
@Composable
fun rememberCatalog(): List<SettingPage> {
    val c = LocalContext.current
    return remember {
        parsed ?: JSONArray(c.assets.open("settings.json").use { it.readBytes().decodeToString() }).objects().map { p ->
            SettingPage(p.s("id"), p.s("title"), p.s("subtitle"),
                when (p.s("icon")) { "settings" -> Icons.Outlined.Settings; "lock" -> Icons.Outlined.Lock; "shield" -> Icons.Outlined.Shield; "library" -> Icons.Outlined.VideoLibrary; "play" -> Icons.Outlined.PlayCircle; "download" -> Icons.Outlined.Download; "search" -> Icons.Outlined.Search; "ai" -> Icons.Outlined.AutoAwesome; "palette" -> Icons.Outlined.Palette; "bell" -> Icons.Outlined.Notifications; "mail" -> Icons.Outlined.Mail; "devices" -> Icons.Outlined.Devices; "storage" -> Icons.Outlined.Storage; "backup" -> Icons.Outlined.Backup; else -> Icons.AutoMirrored.Outlined.Article },
                when (p.s("accent")) { "violet" -> SiloAccent.Violet; "mint" -> SiloAccent.Mint; "amber" -> SiloAccent.Amber; "rose" -> SiloAccent.Rose; else -> SiloAccent.Blue },
                p.list("groups").map { g ->
                    SettingGroup(g.s("title"), g.s("footer").ifEmpty { null }, g.list("fields").map { f ->
                        SettingField(f.s("key"), f.s("label"), f.s("type"), f.s("desc").ifEmpty { null }, f.s("unit").ifEmpty { null }, f.d("scale").let { if (it == 0.0) 1.0 else it },
                            f.optJSONArray("options")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).run { getString(0) to getString(1) } } }.orEmpty(), f.b("adv"))
                    })
                })
        }.also { parsed = it }
    }
}

/** Every setting as the server uses it now, plus what may not be changed here. */
class Settings(val values: JSONObject, val etag: String?, val secrets: Set<String>, val fixed: Map<String, String>, private val restart: Set<String>, private val prefixes: List<String>) {
    fun needsRestart(k: String) = k in restart || prefixes.any { k.startsWith(it) }
}

internal suspend fun readSettings(a: Api): Settings {
    // The version comes first: if someone saves in between, our own save is refused instead of overwriting theirs.
    val tag = a.get("/admin/settings").etag
    val now = a.json("/admin/settings/effective"); val rk = a.json("/admin/settings/restart-keys"); val ss = a.json("/admin/settings/sensitive-status")
    val vars = ss.o("managed_by_env_vars")
    return Settings(now, tag, ss.strings("configured").toSet(), ss.strings("managed_by_env").associateWith { vars.s(it) }, rk.strings("keys").toSet(), rk.strings("prefixes"))
}

/** Returns why [v] cannot be saved, or null. */
fun problemWith(type: String, v: String): String? = when (type) {
    "number" -> if (v.isBlank() || v.trim().toLongOrNull() != null || v.trim().toDoubleOrNull() != null) null else "Enter a number."
    "decimal", "limit" -> if (v.isBlank() || v.trim().toDoubleOrNull() != null) null else "Enter a number."
    "duration" -> if (v.isBlank() || Regex("(\\d+(\\.\\d+)?(ms|s|m|h))+").matches(v.trim())) null else "Enter a length of time such as 30m, 24h or 1h30m."
    else -> null
}

/** Between the stored value of a limit (bytes, for example) and the one people type (GB). */
fun scaleDown(v: String, by: Double): String = if (by == 1.0) v else v.toDoubleOrNull()?.let { d -> java.math.BigDecimal(d / by).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() } ?: v
fun scaleUp(v: String, by: Double): String = if (by == 1.0) v.trim() else v.trim().toDoubleOrNull()?.let { Math.round(it * by).toString() } ?: v

@Composable
private fun SettingRow(f: SettingField, st: Settings, edits: MutableMap<String, String>) {
    val app = LocalApp.current
    val fixed = st.fixed[f.key]; val stored = st.values.s(f.key); val v = edits[f.key] ?: stored; val changed = f.key in edits
    fun set(n: String) { if (n == stored && f.type != "secret") edits.remove(f.key) else edits[f.key] = n }
    val desc = dots(f.desc, if (fixed != null) "Set on the server by ${fixed.ifEmpty { "its environment" }}, so it cannot be changed here." else null, if (st.needsRestart(f.key)) "Needs a restart." else null).ifEmpty { null }
    val unit = f.unit?.let { " $it" }.orEmpty()
    when {
        f.type == "toggle" -> SettingsSwitchRow(f.label, v == "true", { set(it.toString()) }, description = desc, enabled = fixed == null, overridden = changed)
        f.options.isNotEmpty() -> {
            // A value this app does not know stays visible and selectable.
            val all = if (f.options.any { it.first == v }) f.options else f.options + (v to v.ifEmpty { "Not set" })
            SettingsIndexedDropdownRow(f.label, all.first { it.first == v }.second, all.map { it.second }, all.indexOfFirst { it.first == v }, { set(all[it].first) }, description = desc, enabled = fixed == null, overridden = changed)
        }
        else -> {
            val shown = when {
                f.type == "secret" -> if (changed) (if (v.isEmpty()) "Will be removed" else "New value") else if (f.key in st.secrets) "Saved" else "Not set"
                f.type == "limit" && (v.isEmpty() || v == "0") -> "No limit"
                v.isEmpty() -> "Not set"
                else -> scaleDown(v, f.scale) + unit
            }
            val long = shown.length > 24
            SettingsRow(f.label, description = if (long) dots(desc).let { if (it.isEmpty()) shown else "$shown\n$it" } else desc, value = if (long) null else shown, enabled = fixed == null, overridden = changed, onClick = {
                val kind = when (f.type) { "secret" -> Kind.Password; "number", "decimal", "limit" -> Kind.Number; else -> if (v.length > 60) Kind.Long else Kind.Text }
                val inputs = mutableListOf(Input("v", f.unit?.let { "Value in $it" } ?: "Value", if (f.type == "secret") "" else if (f.type == "limit" && v == "0") "" else scaleDown(v, f.scale), kind, hint = when (f.type) { "limit" -> "Empty means no limit."; "duration" -> "For example 30m, 24h or 1h30m."; else -> null }))
                if (f.type == "secret" && f.key in st.secrets) inputs += Input("clear", "Remove the saved value", "false", Kind.Toggle)
                app.ask(f.label, inputs, "Done", f.desc) { _, n ->
                    val t = n["v"].orEmpty().let { if (f.type == "secret") it else it.trim() }
                    (problemWith(f.type, t) ?: outOfRange(f.desc, t))?.let { throw IllegalArgumentException(it) }
                    if (f.type == "secret") { if (n["clear"] == "true") edits[f.key] = "" else if (t.isNotEmpty()) edits[f.key] = t }
                    else set(if (f.type == "limit") scaleUp(t.ifEmpty { "0" }, f.scale) else t)
                }
            })
        }
    }
}

/** Settings an older or newer server does not have are left out; secrets it never sends are kept. */
internal fun onServer(f: SettingField, st: Settings) = f.type == "secret" || st.values.has(f.key) || f.key in st.secrets || listOf("s3.", "backup.s3.", "email.", "discord.").any { f.key.startsWith(it) } || f.key == "understory.enabled" || f.key == "download.artifact_dir"

@Composable
private fun EditPage(title: String, groups: (Settings) -> List<SettingGroup>, focus: String? = null, search: Boolean = false) {
    val app = LocalApp.current
    val l = load { readSettings(it) }
    val edits = changes()
    var all by rememberSaveable { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    Unsaved(edits.size)
    val st = l.data
    val shown = remember(st, q) {
        val query = Query(q)
        st?.let(groups).orEmpty().mapNotNull { g -> g.fields.filter { f -> query.hits(Hay(f.label, f.key, g.title)) }.takeIf { it.isNotEmpty() }?.let { SettingGroup(g.title, g.footer, it) } }
    }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val spot = remember { BringIntoViewRequester() }
    LaunchedEffect(focus, st != null) {
        if (focus == null || st == null || all) return@LaunchedEffect
        val open = shown.any { g -> g.fields.any { it.key == focus && it.advanced } }
        if (open) { all = true; withFrameNanos { } }
        // Groups with nothing but advanced settings are not on the page until those are shown.
        val at = shown.filter { g -> open || g.fields.any { !it.advanced } }.indexOfFirst { g -> g.fields.any { it.key == focus } }
        if (at >= 0) { state.scrollToItem(at + if (search) 1 else 0); withFrameNanos { }; spot.bringIntoView() }
    }
    Page(title, l, state = state, bottom = {
        SaveBar(edits.size, count(edits.size.toLong(), "unsaved change"), { edits.clear() }) {
            val send = edits.toMap()
            app.act { a ->
                val r = a.send("PUT", "/admin/settings", obj("values" to JSONObject(send)), l.data!!.etag).json
                edits.saved(send); app.say(if (r.b("restart_required")) "Saved. Restart the server to apply it." else "Saved"); l.reload()
            }
        }
    }) {
        st ?: return@Page
        if (search) item(key = "q") { SettingsSearchField(q, { q = it }) }
        shown.forEach { g ->
            val hidden = g.fields.filter { it.advanced && it.key !in edits }
            val rows = if (all) g.fields else g.fields - hidden.toSet()
            if (rows.isNotEmpty()) item(key = g.title) {
                SettingsSection(g.title, footer = g.footer) { rows.forEach { f -> if (f.key == focus) Box(Modifier.bringIntoViewRequester(spot)) { SettingRow(f, st, edits) } else SettingRow(f, st, edits) } }
            }
        }
        if (!search && shown.any { g -> g.fields.any { it.advanced } }) item(key = "adv") {
            SettingsSectionCard { SettingsButtonRow(if (all) "Hide advanced settings" else "Show advanced settings", { all = !all }, labelColor = SiloAccent.Blue) }
        }
    }
}

@Composable
fun SettingsFormPage(id: String, focus: String?) {
    val app = LocalApp.current
    val p = rememberCatalog().first { it.id == id }
    EditPage(p.title, { st -> p.groups.map { g -> SettingGroup(g.title, g.footer, g.fields.filter { onServer(it, st) }) } }, focus)
}

private val internalKeys = setOf("setup.completed", "server.identity_id", "diagnostics.server_instance_id", "plugins.approved_community_migrated_plugin_count", "ui.dashboard.hidden_attention", "jellyfin_compat.server_id")

/** What the server has and no page shows. */
internal fun rawGroups(st: Settings, pages: List<SettingPage>): List<SettingGroup> {
    val known = pages.flatMap { p -> p.groups.flatMap { g -> g.fields.map { it.key } } }.toSet()
    return st.values.keys().asSequence().filter { it !in known && it !in internalKeys }.sorted().groupBy { it.substringBefore('.') }.map { (g, keys) ->
        SettingGroup(words(g), null, keys.map { k ->
            val v = st.values.s(k)
            val type = when { k in st.secrets -> "secret"; v == "true" || v == "false" -> "toggle"; v.toDoubleOrNull() != null -> "decimal"; Regex("(\\d+(\\.\\d+)?(ms|s|m|h))+").matches(v) -> "duration"; else -> "text" }
            SettingField(k, words(k.substringAfter('.').replace('.', ' ')), type, k, null, 1.0, emptyList(), false)
        })
    }
}

@Composable
fun RawSettingsPage(focus: String?) {
    val pages = rememberCatalog()
    EditPage("All other settings", { st -> rawGroups(st, pages) }, focus, search = true)
}

private val range = Regex("""\((\d+)–(\d+)|Between (\d+) and (\d+)""")

/** Several settings state their limits only in their description; checks a number against them. */
internal fun outOfRange(desc: String?, text: String): String? {
    val v = text.toDoubleOrNull() ?: return null
    val (low, high) = range.find(desc.orEmpty())?.groupValues?.drop(1)?.filter { it.isNotEmpty() }?.map { it.toDouble() } ?: return null
    return if (v in low..high) null else "Enter a number from %.0f to %.0f.".format(low, high)
}
