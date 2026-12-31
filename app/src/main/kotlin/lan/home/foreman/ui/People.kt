package lan.home.foreman.ui

import lan.home.foreman.tr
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
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

/** Shows something that is only shown once, such as a new key, with a Copy button. */
fun once(app: App, context: Context, title: String, text: String, note: String) {
    app.form = Form(title, listOf(Input("v", "", text, Kind.Long)), "Copy", note, false, keep = true) {
        val clip = ClipData.newPlainText(title, text)
        // Keeps the value out of Android's clipboard preview.
        clip.description.extras = PersistableBundle().apply { putBoolean(if (android.os.Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true) }
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        app.say("Copied")
    }
}

@Composable
fun UsersPage() {
    val app = LocalApp.current
    val l = load { it.all("/admin/users?limit=100") }
    var q by rememberSaveable { mutableStateOf("") }
    Page("Users", l) {
        val all = l.data ?: return@Page
        if (all.size > 8) item(key = "q") { SettingsSearchField(q, { q = it }) }
        val shown = all.filter { (it.s("username") + " " + it.s("email")).contains(q.trim(), true) }
        item(key = "list") {
            SettingsSectionCard {
                shown.forEach { u ->
                    SettingsNavigationRow(asIs(u.s("username")), icon = if (u.s("role") == "admin") Icons.Outlined.AdminPanelSettings else Icons.Outlined.Person, iconTint = if (!u.b("enabled")) SiloSecondaryText else SiloAccent.Rose,
                        description = dots(u.s("email"), if (u.s("last_active_at").isEmpty()) "never active" else "active " + ago(u.s("last_active_at"))),
                        value = if (!u.b("enabled")) "Disabled" else if (u.b("is_owner")) "Owner" else if (u.s("role") == "admin") "Admin" else null, onClick = { app.go("user", u.s("id")) })
                }
            }
        }
        item(key = "add") {
            SettingsSectionCard {
                SettingsNavigationRow("Add user", icon = Icons.Outlined.PersonAdd, iconTint = SiloAccent.Mint, onClick = {
                    app.ask("Add user", listOf(
                        Input("username", "Username", required = true), Input("email", "Email", required = true), Input("password", "Password", kind = Kind.Password, required = true),
                        Input("admin", "Administrator", "false", Kind.Toggle), Input("change", "Must choose a new password", "true", Kind.Toggle),
                    ), "Add") { a, v ->
                        a.send("POST", "/admin/users", obj("username" to v["username"]!!.trim(), "email" to v["email"]!!.trim(), "password" to v["password"], "role" to if (v["admin"] == "true") "admin" else "user", "create_default_profile" to true, "require_password_change" to (v["change"] == "true")))
                        app.say("User added"); l.reload()
                    }
                })
                SettingsNavigationRow("Invite someone", icon = Icons.Outlined.Mail, iconTint = SiloAccent.Mint, onClick = { app.go("invites") })
            }
        }
    }
}

val qualities = listOf("" to "No limit", "2160p" to "4K", "1080p" to "1080p", "720p" to "720p", "480p" to "480p")
val permissionNames = listOf("marker_edit" to "Edit skip markers", "metadata_curation" to "Edit titles and metadata")

@Composable
fun UserPage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current; val c = LocalContext.current
    val base = "/admin/users/${enc(id)}"
    val l = load { a ->
        val u = a.get(base)
        Triple(u, a.all("/libraries"), a.all("$base/login-sessions"))
    }
    val groups = load("groups") { it.all("/admin/access-groups") }.data.orEmpty()
    val u = l.data?.first?.json
    Page(asIs(u?.s("username").orEmpty()), l) {
        val (reply, libs, sessions) = l.data ?: return@Page
        val x = reply.json; val now = x.o("effective_policy")
        suspend fun put(a: Api, vararg p: Pair<String, Any?>) { a.send("PUT", base, obj(*p), reply.etag); l.reload() }
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> try { put(a, *p) } catch (e: ApiError) { l.reload(); throw e } }
        item(key = "id") {
            SettingsSection("Account", footer = if (x.b("is_owner")) "This is the owner's account." else null) {
                if (x.s("role") != "admin" && groups.isNotEmpty()) {
                    val at = groups.indexOfFirst { it.s("id") == x.s("access_group_id") }
                    SettingsIndexedDropdownRow("Access group", groups.getOrNull(at)?.s("name")?.let(::asIs) ?: "None", groups.map { asIs(it.s("name")) }, at, { set("access_group_id" to groups[it].s("id")) })
                }
                SettingsNavigationRow("Username", value = asIs(x.s("username")), onClick = { app.ask("Username", listOf(Input("v", "Username", x.s("username"), required = true))) { a, v -> put(a, "username" to v["v"]!!.trim()) } })
                SettingsNavigationRow("Email", value = asIs(x.s("email")), onClick = { app.ask("Email", listOf(Input("v", "Email", x.s("email")))) { a, v -> put(a, "email" to v["v"]!!.trim()) } })
                SettingsSwitchRow("Can sign in", x.b("enabled"), { on ->
                    if (on) set("enabled" to true) else app.confirm("Disable ${x.s("username")}?", "They are signed out and cannot sign in until you enable the account again.", "Disable") { a -> put(a, "enabled" to false) }
                }, enabled = !x.b("is_owner"))
                SettingsSwitchRow("Administrator", x.s("role") == "admin", { on -> app.confirm(if (on) "Make administrator?" else "Remove administrator rights?", if (on) "They can change everything on this server." else "They keep their account and profiles.", if (on) "Make administrator" else "Remove", !on) { a -> put(a, "role" to if (on) "admin" else "user") } }, enabled = !x.b("is_owner"))
                SettingsRow("Last active", value = ago(x.s("last_active_at")).ifEmpty { "Never" })
                SettingsRow("Created", value = ago(x.s("created_at")))
            }
        }
        item(key = "allowed") {
            // null means "whatever the access group says", so the choice has three values.
            @Composable fun three(label: String, key: String, first: Boolean = false) {
                val own = if (x.isNull(key)) 0 else if (x.b(key)) 1 else 2
                SettingsIndexedDropdownRow(label, if (own == 0) "Default (" + (if (now.b(key)) "yes" else "no") + ")" else if (own == 1) "Yes" else "No", listOf("Use default", "Yes", "No"), own, { set(key to when (it) { 0 -> null; 1 -> true; else -> false }) })
            }
            SettingsSection("Allowed", footer = "“Default” follows the account's access group.") {
                three("Downloads", "download_allowed", true)
                three("Video transcoding", "transcode_allowed")
                three("Audio transcoding", "audio_transcode_allowed")
                three("Converted downloads", "download_transcode_allowed")
                three("Requests", "requests_allowed")
                val given = x.strings("permissions")
                permissionNames.forEach { (k, name) -> SettingsSwitchRow(name, k in given, { on -> set("permissions" to if (on) given + k else given - k) }) }
            }
        }
        item(key = "limits") {
            @Composable fun limit(label: String, key: String, first: Boolean = false, unit: String = "") {
                val eff = now.i(key); val effText = if (eff <= 0) "no limit" else "%,d".format(eff) + unit
                SettingsNavigationRow(label, value = if (x.isNull(key)) "Default ($effText)" else effText.replaceFirstChar { it.uppercase() }, onClick = {
                    app.ask(label, listOf(Input("v", "Limit" + if (unit.isEmpty()) "" else " in$unit", if (x.isNull(key)) "" else x.s(key), Kind.Number, hint = "Empty follows the access group. 0 means no limit."))) { a, v ->
                        val t = v["v"].orEmpty().trim(); require(t.isEmpty() || t.toLongOrNull()?.let { it >= 0 } == true) { "Enter a whole number." }
                        put(a, key to t.toLongOrNull())
                    }
                })
            }
            SettingsSection("Limits") {
                limit("Streams at once", "max_streams", true)
                limit("Transcodes at once", "max_transcodes")
                limit("Profiles", "max_profiles")
                limit("Speed away from home", "max_remote_stream_bitrate_kbps", unit = " kbps")
                limit("Speed at home", "max_local_stream_bitrate_kbps", unit = " kbps")
                val quality = qualities
                val own = if (x.isNull("max_playback_quality")) null else x.s("max_playback_quality")
                fun name(q: String) = quality.firstOrNull { it.first == q }?.second ?: q
                SettingsIndexedDropdownRow("Highest quality", own?.let(::name) ?: "Default (${name(now.s("max_playback_quality")).lowercase()})", listOf("Use default") + quality.map { it.second }, if (own == null) 0 else quality.indexOfFirst { it.first == own } + 1,
                    { set("max_playback_quality" to if (it == 0) null else quality[it - 1].first) })
            }
        }
        item(key = "libs") {
            val own = if (x.isNull("library_ids")) null else x.strings("library_ids")
            SettingsSection("Libraries", footer = if (own != null && own.isEmpty()) "No library is switched on, so this account sees nothing." else null) {
                SettingsSwitchRow("Use default access", own == null, { on -> set("library_ids" to if (on) null else libs.map { it.s("id") }) }, description = "Follow the access group.")
                if (own != null) libs.forEach { b -> SettingsSwitchRow(asIs(b.s("name")), b.s("id") in own, { on -> set("library_ids" to if (on) own + b.s("id") else own - b.s("id")) }, nested = true) }
            }
        }
        item(key = "security") {
            SettingsSection("Password") {
                SettingsNavigationRow("Set a password", onClick = {
                    app.ask("Set a password", listOf(Input("p", "New password", kind = Kind.Password, required = true), Input("change", "Must choose their own at next sign-in", "true", Kind.Toggle))) { a, v -> put(a, "password" to v["p"], "require_password_change" to (v["change"] == "true")); app.say("Password changed") }
                })
                SettingsNavigationRow("Make a reset link", onClick = {
                    app.ask("Password reset", listOf(Input("d", "Send it", "link", Kind.Choice, listOf("link" to "Show me the link", "email" to "By email"))), "Create") { a, v ->
                        val r = a.send("POST", "$base/password-reset", obj("delivery" to v["d"])).json
                        if (r.s("reset_url").isNotEmpty()) once(app, c, "Reset link", r.s("reset_url"), "Works until ${time(r.s("expires_at"))}. It is shown only now.")
                        else app.say(if (r.s("delivery_status") == "sent") "Email sent" else "The email could not be sent. Check the mail settings.")
                    }
                })
            }
        }
        item(key = "sessions") {
            SettingsSection("Signed in on", footer = if (sessions.isEmpty()) null else "Tap a device to sign it out.") {
                if (sessions.isEmpty()) SettingsProse("No device is signed in.")
                sessions.forEach { s ->
                    SettingsRow(asIs(s.s("device_name")).ifEmpty { words(s.s("device_platform")).ifEmpty { "Unknown device" } }, description = dots(words(s.s("device_platform")), s.s("ip_address")), value = if (s.b("current")) "This app" else ago(s.s("last_seen_at").ifEmpty { s.s("created_at") }), onClick = {
                        app.confirm("Sign this device out?", s.s("device_name"), "Sign out") { a -> a.send("DELETE", "$base/login-sessions/${enc(s.s("id"))}"); l.reload() }
                    })
                }
                if (sessions.size > 1) SettingsDestructiveRow("Sign out everywhere", { app.confirm("Sign out everywhere?", "Every device of ${x.s("username")} must sign in again.", "Sign out") { a -> a.send("DELETE", "$base/login-sessions"); l.reload() } })
            }
        }
        if (!x.b("is_owner")) item(key = "delete") {
            SettingsSectionCard {
                SettingsButtonRow("Delete user", {
                    app.ask("Delete ${x.s("username")}?", listOf(Input("n", "Type the username to confirm", required = true)), "Delete", "Their profiles, watch history and settings are gone for good.") { a, v ->
                        require(v["n"]?.trim() == x.s("username")) { "The username does not match." }
                        a.send("DELETE", base, etag = reply.etag); app.say("User deleted"); app.close(here)
                    }
                })
            }
        }
    }
}

@Composable
fun InvitesPage() {
    val app = LocalApp.current; val c = LocalContext.current
    val l = load { a -> a.all("/admin/invitations") to a.all("/admin/invite-codes") }
    Page("Invitations", l) {
        val (inv, codes) = l.data ?: return@Page
        item(key = "inv") {
            SettingsSection("Invitations", footer = "An invitation is for one person.") {
                inv.forEach { i ->
                    val open = i.s("status") == "pending"
                    SettingsRow(i.s("email").ifEmpty { i.s("note").ifEmpty { "Invitation link" } }, description = dots(if (i.s("role") == "admin") "Administrator" else null, if (open) "ends " + ago(i.s("expires_at")) else null, "by " + i.s("invited_by_name")), value = words(i.s("status")),
                        onClick = if (!open) null else ({ app.confirm("Revoke this invitation?", "The link stops working.", "Revoke") { a -> a.send("DELETE", "/admin/invitations/${enc(i.s("id"))}"); l.reload() } }))
                }
                SettingsNavigationRow("New invitation", labelColor = SiloAccent.Blue, onClick = {
                    app.ask("New invitation", listOf(
                        Input("email", "Email"), Input("send", "Send", "link", Kind.Choice, listOf("link" to "I pass on the link", "email" to "By email")),
                        Input("note", "Note", hint = "Only administrators see it."), Input("admin", "Administrator", "false", Kind.Toggle),
                    ), "Create") { a, v ->
                        require(v["send"] != "email" || !v["email"].isNullOrBlank()) { "Enter the email address to send to." }
                        val b = obj("delivery" to v["send"], "role" to if (v["admin"] == "true") "admin" else "user", "create_profile" to true)
                        v["email"]?.trim()?.takeIf { it.isNotEmpty() }?.let { b.put("email", it) }; v["note"]?.trim()?.takeIf { it.isNotEmpty() }?.let { b.put("note", it) }
                        val r = a.send("POST", "/admin/invitations", b).json; l.reload()
                        if (r.s("delivery_status") == "sent") app.say("Invitation sent") else once(app, c, "Invitation link", r.s("claim_url"), if (v["send"] == "email") "The email could not be sent. Pass on this link instead." else "Pass this link on. It is shown only now.")
                    }
                })
            }
        }
        item(key = "codes") {
            SettingsSection("Invite codes", footer = "A code works for several people, when public sign-ups are on.") {
                codes.forEach { i ->
                    val path = "/admin/invite-codes/${enc(i.s("id"))}"
                    SettingsRow(i.s("code"), description = dots(i.s("label"), "used ${i.i("use_count")} of ${i.i("max_uses")}"), onClick = {
                        app.ask("Invite code", listOf(Input("label", "Label", i.s("label")), Input("max", "How many people", i.s("max_uses"), Kind.Number, required = true))) { a, v ->
                            val max = v["max"]!!.trim().toIntOrNull(); require(max != null && max > 0) { "Enter a whole number above 0." }
                            a.send("PUT", path, obj("label" to v["label"].orEmpty().trim(), "max_uses" to max)); l.reload()
                        }
                    }) {
                        IconButton({ app.confirm("Delete this code?", i.s("code"), "Delete") { a -> a.send("DELETE", path); l.reload() } }, IconButtonDefaults.shapes()) { Icon(Icons.Outlined.Delete, tr("Delete ${i.s("code")}"), tint = TheatreGlassColors.SecondaryText) }
                        SettingsSwitch(i.b("enabled"), { on -> app.act { a -> a.send("PUT", path, obj("enabled" to on)); l.reload() } })
                    }
                }
                SettingsNavigationRow("New code", labelColor = SiloAccent.Blue, onClick = {
                    app.ask("New invite code", listOf(Input("code", "Code", (1..8).map { "ABCDEFGHJKMNPQRSTUVWXYZ23456789"[java.security.SecureRandom().nextInt(31)] }.joinToString(""), required = true), Input("label", "Label"), Input("max", "How many people", "1", Kind.Number, required = true)), "Create") { a, v ->
                        val max = v["max"]!!.trim().toIntOrNull(); require(max != null && max > 0) { "Enter a whole number above 0." }
                        a.send("POST", "/admin/invite-codes", obj("code" to v["code"]!!.trim(), "label" to v["label"].orEmpty().trim(), "max_uses" to max)); l.reload()
                    }
                })
            }
        }
    }
}

@Composable
fun RequestsPage() {
    val app = LocalApp.current
    val views = listOf("needs_approval" to "To approve", "in_progress" to "Running", "failed" to "Failed", "done" to "Done")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val path = "/admin/requests?limit=30&view=" + views[tab].first
    val l = loadPages(path)
    val conf = load("settings") { it.get("/admin/request-settings") }
    Page("Requests", l, head = { item(key = "tabs") { SettingsChoices(views.map { it.second }, tab, true) { tab = it } } }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("No requests here", null, Icons.Outlined.Inbox)
        items(p.items, key = { it.s("id") }) { r ->
            fun answer(what: String, done: String) = app.act(done) { a -> a.send("POST", "/admin/requests/${enc(r.s("id"))}/$what", obj()); l.reload() }
            SettingsSectionCard {
                val seasons = r.optJSONArray("seasons")?.let { a -> (0 until a.length()).joinToString(", ") { a.get(it).toString() } }.orEmpty()
                SettingsRow(dots(asIs(r.s("title")), r.i("year").takeIf { it > 0 }?.toString()), value = ago(r.s("created_at")),
                    description = dots(words(r.s("media_type")), if (seasons.isEmpty()) null else "season $seasons", words(r.s("status")), r.s("outcome_reason")) + r.s("last_error").let { if (it.isEmpty()) "" else "\n$it" })
                when (views[tab].first) {
                    "needs_approval" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.weight(1f)) { SettingsButtonRow("Approve", { answer("approve", "Approved") }, labelColor = SiloAccent.Mint) }
                        Box(Modifier.weight(1f)) { SettingsButtonRow("Decline", { app.ask("Decline ${r.s("title")}?", listOf(Input("r", "Reason", hint = "The person who asked can see it.")), "Decline") { a, v -> a.send("POST", "/admin/requests/${enc(r.s("id"))}/decline", obj().apply { v["r"]?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reason", it) } }); l.reload() } }) }
                    }
                    "failed" -> SettingsButtonRow("Try again", { answer("retry", "Trying again") }, labelColor = SiloAccent.Blue)
                    "in_progress" -> SettingsButtonRow("Cancel request", { app.confirm("Cancel this request?", asIs(r.s("title")), "Cancel request") { a -> a.send("POST", "/admin/requests/${enc(r.s("id"))}/cancel", obj()); l.reload() } })
                }
            }
        }
        more(app, l, path)
        conf.data?.let { c ->
            val j = c.json
            fun save(change: J2.() -> Unit) = app.act { a ->
                val n = J2(); for (k in listOf("force_dual_quality", "global_auto_approval_enabled", "global_max_requests", "global_window_days", "requests_enabled", "watchlist_requests")) if (j.has(k)) n.put(k, j.get(k))
                n.change(); a.send("PUT", "/admin/request-settings", n, c.etag); conf.reload()
            }
            item(key = "settings") {
                SettingsSection("Request settings") {
                    SettingsSwitchRow("Take requests", j.b("requests_enabled"), { on -> save { put("requests_enabled", on) } })
                    SettingsSwitchRow("Approve automatically", j.b("global_auto_approval_enabled"), { on -> save { put("global_auto_approval_enabled", on) } })
                    SettingsSwitchRow("Always ask for 4K and HD", j.b("force_dual_quality"), { on -> save { put("force_dual_quality", on) } })
                    if (j.has("watchlist_requests")) SettingsSwitchRow("Request from watchlists", j.b("watchlist_requests"), { on -> save { put("watchlist_requests", on) } })
                    SettingsNavigationRow("Limit per person", value = if (j.i("global_max_requests") <= 0) "No limit" else "${j.i("global_max_requests")} in ${count(j.i("global_window_days"), "day")}", onClick = {
                        app.ask("Limit per person", listOf(Input("n", "Requests", j.s("global_max_requests"), Kind.Number, hint = "0 means no limit."), Input("d", "In how many days", j.s("global_window_days"), Kind.Number))) { _, v ->
                            val n = v["n"]?.trim()?.toIntOrNull(); val d = v["d"]?.trim()?.toIntOrNull(); require(n != null && d != null && n >= 0 && d > 0) { "Enter whole numbers." }
                            save { put("global_max_requests", n); put("global_window_days", d) }
                        }
                    })
                }
            }
        }
    }
}
private typealias J2 = JSONObject

@Composable
fun IssuesPage() {
    val app = LocalApp.current
    val states = listOf("open" to "Open", "resolved" to "Solved", "dismissed" to "Dismissed")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val path = "/admin/issues?limit=50&status=" + states[tab].first
    val l = loadPages(path)
    Page("Issues", l, head = { item(key = "tabs") { SettingsChoices(states.map { it.second }, tab, true) { tab = it } } }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("No issues here", null, Icons.Outlined.Flag)
        else item(key = "list") {
            SettingsSectionCard {
                p.items.forEach { i -> SettingsNavigationRow(asIs(i.o("target").s("title")).ifEmpty { "Issue" }, description = dots(words(i.s("category")), i.s("numbering"), count(i.i("report_count"), "report"), i.s("latest_description").take(120)), value = ago(i.s("updated_at")), onClick = { app.go("issue", i.s("id")) }) }
            }
        }
        more(app, l, path)
    }
}

@Composable
fun IssuePage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current; val base = "/admin/issues/${enc(id)}"
    val l = load { it.get(base) }
    Page("Issue", l) {
        val r = l.data ?: return@Page; val x = r.json
        fun change(status: String, label: String) = app.ask(label, listOf(Input("note", "Note", hint = "The people who reported it can see it.")), label) { a, v ->
            a.send("PATCH", base, obj("status" to status).apply { v["note"]?.trim()?.takeIf { it.isNotEmpty() }?.let { put("note", it) } }, r.etag ?: x.s("etag")); l.reload()
        }
        item(key = "head") {
            SettingsSection(null) {
                SettingsRow(asIs(x.o("target").s("title")), description = dots(words(x.s("category")), x.s("numbering"), x.o("version").s("label")), value = words(x.s("status")))
                x.list("files").forEach { f -> SettingsRow(f.s("file_path").substringAfterLast('/'), description = dots(f.s("library_name"), f.s("resolution"), f.s("video_codec"), if (f.b("present")) null else "file is gone")) }
            }
        }
        item(key = "reports") {
            SettingsSection("Reports") { x.list("reports").forEach { p -> SettingsRow(asIs(p.s("reporter_name")), description = p.s("description").ifEmpty { "No description" } + (if (p.isNull("position_ms")) "" else "\nat " + clock(p.i("position_ms") / 1000)), value = ago(p.s("created_at"))) } }
        }
        val talk = x.list("activity")
        if (talk.isNotEmpty()) item(key = "talk") {
            SettingsSection("Activity") { talk.forEach { t -> SettingsRow(asIs(t.s("author_name")).ifEmpty { words(t.s("author")) }, description = t.s("body").ifEmpty { "Set to " + words(t.s("status_to")).lowercase() }, value = ago(t.s("created_at"))) } }
        }
        item(key = "do") {
            SettingsSectionCard {
                SettingsNavigationRow("Reply", labelColor = SiloAccent.Blue, showChevron = false, onClick = { app.ask("Reply", listOf(Input("b", "Message", kind = Kind.Long, required = true)), "Send") { a, v -> a.send("POST", "$base/replies", obj("body" to v["b"]!!.trim())); l.reload() } })
                if (x.s("status") == "open") {
                    SettingsNavigationRow("Mark as solved", labelColor = SiloAccent.Mint, showChevron = false, onClick = { change("resolved", "Mark as solved") })
                    SettingsNavigationRow("Dismiss", showChevron = false, onClick = { change("dismissed", "Dismiss") })
                } else SettingsNavigationRow("Open again", showChevron = false, onClick = { change("open", "Open again") })
                SettingsDestructiveRow("Delete", { app.confirm("Delete this issue?", "Its reports and messages are gone for good.", "Delete") { a -> a.send("DELETE", base, etag = r.etag ?: x.s("etag")); app.close(here) } })
            }
        }
    }
}

@Composable
fun DevicesPage() {
    val app = LocalApp.current; val path = "/admin/devices?limit=50"
    val l = loadPages(path)
    Page("Devices", l) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("No devices yet", null, Icons.Outlined.Devices)
        else item(key = "list") {
            SettingsSection(null, footer = "To sign a device out, open its user.") {
                p.items.forEach { d ->
                    val kind = d.s("device_platform").lowercase()
                    SettingsNavigationRow(asIs(d.s("device_name")).ifEmpty { words(kind).ifEmpty { "Unknown device" } }, icon = if ("tv" in kind || "roku" in kind) Icons.Outlined.Tv else if ("web" in kind || "browser" in kind) Icons.Outlined.Language else Icons.Outlined.PhoneAndroid, iconTint = SiloAccent.Rose,
                        description = dots(asIs(d.s("username")), words(kind), d.s("client_version")), value = ago(d.s("last_updated")), onClick = { app.go("user", d.s("user_id")) })
                }
            }
        }
        more(app, l, path)
    }
}
