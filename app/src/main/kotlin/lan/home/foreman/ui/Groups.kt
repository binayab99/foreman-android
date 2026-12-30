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

private const val GROUPS = "/admin/access-groups"

/** Limits shared by several users. */
@Composable
fun GroupsPage() {
    val app = LocalApp.current
    val l = load { it.all(GROUPS) }
    Page("Access groups", l) {
        val all = l.data ?: return@Page
        item(key = "list") {
            SettingsSection(null, footer = "Users follow their group wherever their own page says “Default”. New users start in the default group.") {
                all.forEach { g -> SettingsNavigationRow(asIs(g.s("name")), description = g.s("description").ifEmpty { null }, value = dots(count(g.i("member_count"), "user"), "Default".takeIf { g.b("is_default") }), onClick = { app.go("group", g.s("id")) }) }
                SettingsNavigationRow("Add a group", labelColor = SiloAccent.Blue, showChevron = false, onClick = {
                    app.ask("Add a group", listOf(Input("n", "Name", required = true), Input("d", "Description")), "Create", "It starts with the same rules as the default group.") { a, v ->
                        val new = JSONObject((all.firstOrNull { it.b("is_default") } ?: JSONObject()).toString())
                        for (k in listOf("id", "created_at", "updated_at", "member_count")) new.remove(k)
                        val made = a.send("POST", GROUPS, new.put("name", v["n"]!!.trim()).put("description", v["d"].orEmpty().trim()).put("is_default", false)).json; l.reload(); app.go("group", made.s("id"))
                    }
                })
            }
        }
    }
}

@Composable
fun GroupPage(id: String) {
    val here = LocalEntry.current; val app = LocalApp.current; val path = "$GROUPS/${enc(id)}"
    val l = load { a -> Triple(a.get(path), a.all("/libraries"), a.all("/admin/users?limit=100").filter { it.s("role") != "admin" }) }
    val g = l.data?.first?.json
    Page(asIs(g?.s("name").orEmpty()), l) {
        val (reply, libs, users) = l.data ?: return@Page; val x = reply.json
        suspend fun put(a: Api, vararg p: Pair<String, Any?>) { a.send("PUT", path, obj(*p), reply.etag); l.reload() }
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> try { put(a, *p) } catch (e: ApiError) { l.reload(); throw e } }
        item(key = "id") {
            SettingsSectionCard {
                SettingsNavigationRow("Name", value = asIs(x.s("name")), onClick = { app.ask("Name", listOf(Input("v", "Name", x.s("name"), required = true))) { a, v -> put(a, "name" to v["v"]!!.trim()) } })
                SettingsNavigationRow("Description", value = asIs(x.s("description")), onClick = { app.ask("Description", listOf(Input("v", "Description", x.s("description")))) { a, v -> put(a, "description" to v["v"]!!.trim()) } })
                SettingsSwitchRow("Default group", x.b("is_default"), { set("is_default" to it) }, enabled = !x.b("is_default"), description = "New users start here.")
            }
        }
        item(key = "allowed") {
            SettingsSection("Allowed") {
                listOf("download_allowed" to "Downloads", "transcode_allowed" to "Video transcoding", "audio_transcode_allowed" to "Audio transcoding", "download_transcode_allowed" to "Converted downloads", "requests_allowed" to "Requests")
                    .forEach { (k, n) -> SettingsSwitchRow(n, x.b(k), { set(k to it) }) }
                val own = if (x.isNull("allowed_permissions")) permissionNames.map { it.first } else x.strings("allowed_permissions")
                permissionNames.forEach { (k, n) -> SettingsSwitchRow(n, k in own, { on -> set("allowed_permissions" to if (on) own + k else own - k) }, description = "Users still need it switched on themselves.") }
            }
        }
        item(key = "limits") {
            @Composable fun limit(label: String, key: String, unit: String = "", none: Long = 0) {
                val v = x.i(key)
                SettingsNavigationRow(label, value = if (v == none) "No limit" else "%,d".format(v) + unit, onClick = {
                    app.ask(label, listOf(Input("v", "Limit" + if (unit.isEmpty()) "" else " in$unit", if (v == none) "" else v.toString(), Kind.Number, hint = "Empty means no limit."))) { a, t ->
                        val n = t["v"]!!.trim(); require(n.isEmpty() || (n.toLongOrNull() ?: -1) >= 0) { "Enter a whole number." }; put(a, key to (n.toLongOrNull() ?: none))
                    }
                })
            }
            SettingsSection("Limits") {
                limit("Streams at once", "max_streams"); limit("Transcodes at once", "max_transcodes"); limit("Profiles", "max_profiles")
                limit("Speed away from home", "max_remote_stream_bitrate_kbps", " kbps"); limit("Speed at home", "max_local_stream_bitrate_kbps", " kbps")
                val at = qualities.indexOfFirst { it.first == x.s("max_playback_quality") }
                SettingsIndexedDropdownRow("Highest quality", qualities.getOrNull(at)?.second ?: x.s("max_playback_quality"), qualities.map { it.second }, at, { set("max_playback_quality" to qualities[it].first) })
            }
        }
        item(key = "libs") {
            val own = if (x.isNull("library_ids")) null else x.strings("library_ids")
            SettingsSection("Libraries", footer = if (own != null && own.isEmpty()) "No library is switched on, so this group sees nothing." else null) {
                SettingsSwitchRow("All libraries", own == null, { on -> set("library_ids" to if (on) null else libs.map { it.s("id") }) }, description = "Also those added later.")
                if (own != null) libs.forEach { b -> SettingsSwitchRow(asIs(b.s("name")), b.s("id") in own, { on -> set("library_ids" to if (on) own + b.s("id") else own - b.s("id")) }, nested = true) }
            }
        }
        val inside = users.filter { it.s("access_group_id") == id }; val others = users - inside.toSet()
        fun move(u: JSONObject) = app.act("${u.s("username")} is now in ${x.s("name")}") { a -> a.guarded("PUT", "/admin/users/${enc(u.s("id"))}", obj("access_group_id" to id)); l.reload() }
        item(key = "users") {
            SettingsSection("Users", footer = "Administrators belong to no group.") {
                if (inside.isEmpty()) SettingsProse("Nobody is in this group.")
                inside.forEach { u -> SettingsNavigationRow(asIs(u.s("username")), onClick = { app.go("user", u.s("id")) }) }
                if (others.isNotEmpty()) SettingsNavigationRow("Move a user here", labelColor = SiloAccent.Blue, showChevron = false, onClick = {
                    app.ask("Move a user here", listOf(Input("u", "User", others[0].s("id"), Kind.Choice, others.map { it.s("id") to asIs(it.s("username")) })), "Move") { _, v -> move(others.first { it.s("id") == v["u"] }) }
                })
            }
        }
        if (!x.b("is_default")) item(key = "delete") {
            SettingsSectionCard { SettingsButtonRow("Delete group", { app.confirm("Delete this group?", asIs(x.s("name")) + if (inside.isEmpty()) "" else "\nIts users move to the default group.", "Delete") { a -> a.guarded("DELETE", path); app.close(here) } }) }
        }
    }
}
