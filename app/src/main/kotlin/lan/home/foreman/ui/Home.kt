package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import lan.home.foreman.*
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*
import org.json.JSONObject

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateDpAsState

/** A line of the overview. [words] are extra search words. */
class Area(val route: String, val title: String, val subtitle: String, val icon: ImageVector, val tint: Color, val words: String = "")

val areas: List<Pair<String, List<Area>>> = listOf(
    "Now" to listOf(
        Area("server", "Server", "Health, resources, restart", Icons.Outlined.MonitorHeart, SiloAccent.Mint, "cpu memory disk gpu version uptime redis postgres"),
        Area("servers", "Servers", "Add, rename, switch or remove", Icons.Outlined.Dns, SiloAccent.Violet, "add another switch change multiple rename remove account"),
        Area("connection", "Connection", "Private or public address", Icons.Outlined.SwapHoriz, SiloAccent.Blue, "network url switch local remote vpn automatic home away https"),
        Area("live", "Playing now", "Watch, pause and stop sessions", Icons.Outlined.PlayCircle, SiloAccent.Violet, "streams sessions transcode message activity"),
        Area("history", "Playback history", "Who watched what", Icons.Outlined.History, SiloAccent.Violet, "watched plays"),
    ),
    "Library" to listOf(
        Area("libraries", "Libraries", "Folders, scans, metadata providers", Icons.Outlined.VideoLibrary, SiloAccent.Blue, "scan refresh paths mount queue"),
        Area("unmatched", "Unmatched titles", "Search and match by hand", Icons.Outlined.QuestionMark, SiloAccent.Amber, "fix match identify"),
        Area("plugins", "Plugins", "Versions, settings, repositories", Icons.Outlined.Extension, SiloAccent.Violet, "catalog install update repository"),
    ),
    "People" to listOf(
        Area("users", "Users", "Accounts, limits, sign-ins", Icons.Outlined.People, SiloAccent.Rose, "accounts password role permissions"),
        Area("invites", "Invitations", "Invitations and invite codes", Icons.Outlined.PersonAdd, SiloAccent.Rose, "invite code signup"),
        Area("requests", "Requests", "Approve or decline", Icons.Outlined.Inbox, SiloAccent.Amber, "requested media approve"),
        Area("issues", "Issues", "Problems people reported", Icons.Outlined.Flag, SiloAccent.Amber, "reports problems"),
        Area("devices", "Devices", "Phones, TVs and browsers in use", Icons.Outlined.Devices, SiloAccent.Rose, "clients"),
    ),
    "Maintenance" to listOf(
        Area("tasks", "Scheduled tasks", "Run, stop and reschedule", Icons.Outlined.Schedule, SiloAccent.Mint, "cron triggers scheduler"),
        Area("jobs", "Jobs", "Work in progress and finished", Icons.Outlined.Checklist, SiloAccent.Mint, "refresh deletion"),
        Area("logs", "Server log", "Errors, warnings and messages", Icons.AutoMirrored.Outlined.Article, SiloAccent.Blue, "debug error"),
        Area("audit", "Audit log", "Who changed what", Icons.Outlined.Policy, SiloAccent.Blue, "changes"),
        Area("backups", "Backups", "Back up now, see copies", Icons.Outlined.Backup, SiloAccent.Blue, "restore copy"),
        Area("nodes", "Stream nodes", "Proxy and transcode servers", Icons.Outlined.Hub, SiloAccent.Violet, "worker transcode proxy drain"),
        Area("apikeys", "API keys", "Create and revoke", Icons.Outlined.Key, SiloAccent.Rose, "tokens"),
    ),
)

@Composable
fun Home() {
    val app = LocalApp.current; val api = app.api!!
    val catalog = rememberCatalog()
    val info = load("status", 15_000) { a ->
        val status = a.json("/admin/server/status")
        val stats = runCatching { a.json("/admin/stats") }.getOrNull()
        val asks = runCatching { a.json("/admin/requests/counts") }.getOrNull()
        val unmatched = runCatching { a.json("/libraries/unmatched-items?limit=1").i("total") }.getOrNull()
        val plugins = runCatching { a.all("/admin/plugins/installations") }.getOrNull()
        listOf(status, stats ?: JSONObject(), asks ?: JSONObject(), obj("unmatched" to (unmatched ?: 0), "updates" to (plugins?.count { hasUpdate(it) && !it.b("updates_paused") } ?: 0), "failed" to (plugins?.count { it.o("runtime").s("state") == "failed" } ?: 0)))
    }
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val q = remember(query) { Query(query) }
    fun hit(vararg t: String?) = q.isEmpty || q.hits(Hay(*t))
    // Names on this server are read when a search begins.
    val things = if (q.isEmpty) null else load("things") { readThings(it) }
    val here = things?.data
    val fieldIndex = remember(here?.settings) { Index.fields(catalog, here?.settings) }
    val partIndex = remember { Index.parts() }
    val thingIndex = remember(here) { here?.let { Index.things(it) } }
    val results = remember(q, fieldIndex, thingIndex) { listOf("On this server" to thingIndex?.find(q).orEmpty(), "In the pages" to partIndex.find(q), "Settings" to fieldIndex.find(q)) }
    var opened by rememberSaveable(query) { mutableStateOf("") }
    val c = LocalContext.current

    val (status, stats, asks, extra) = info.data ?: List(4) { JSONObject() }
    val counts = mapOf(
        "live" to stats.i("active_streams"), "requests" to asks.i("needs_approval"), "unmatched" to extra.i("unmatched"),
        "plugins" to extra.i("updates"), "users" to stats.i("total_users"),
    )
    Page("Administration", actions = { SupportHeart(app::say) { app.burst = it }; ServerMenu(app) }, state = state, hero = true) {
        item(key = "card") { ServerCard(app, status, info.error, info.data != null) }
        item(key = "search") { SettingsSearchField(query, { query = it }, placeholder = "Search pages and settings") }
        if (q.isEmpty && info.data != null) {
            val alerts = buildList {
                if (status.b("restart_required")) add("Restart needed" to (status.strings("restart_required_reasons").ifEmpty { listOf(status.s("restart_required_reason")) }.joinToString("\n") { reason(it) }.ifBlank { "Some saved settings take effect after a restart." }))
                val h = status.o("health")
                for (n in listOf("postgres", "redis")) h.o(n).let { if (it.b("configured") && it.has("ok") && !it.b("ok")) add(words(n) + " is not answering" to "Streams and saving may fail until it is back.") }
                if (extra.i("failed") > 0) add(count(extra.i("failed"), "plugin") + " stopped working" to "Open Plugins to see the reason.")
            }
            if (alerts.isNotEmpty()) item(key = "alerts") { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { alerts.forEach { SettingsStatusBanner(it.first, it.second) } } }
        }
        var found = false
        areas.forEach { (head, list) ->
            // The card above opens the server page already; its line is only for finding it by a search.
            val shown = list.filter { hit(it.title, it.subtitle, it.words, head) && (!q.isEmpty || it.route != "server") }
            if (shown.isNotEmpty()) {
                found = true
                item(key = head) {
                    SettingsSection(head) {
                        shown.forEach { a ->
                            val n = counts[a.route]?.takeIf { it > 0 }
                            SettingsNavigationRow(a.title, description = a.subtitle, icon = a.icon, iconTint = a.tint, onClick = { app.go(a.route) },
                                value = if (a.route == "connection") linkName(api.links) else if (a.route == "servers") app.servers.size.takeIf { it > 1 }?.toString() else n?.let { if (a.route == "plugins") count(it, "update") else "%,d".format(it) })
                        }
                    }
                }
            }
        }
        val pages = catalog.filter { p -> hit(p.title, p.subtitle, "settings") }
        if (pages.isNotEmpty() || hit("All other settings")) {
            found = true
            item(key = "settings") {
                SettingsSection("Server settings") {
                    pages.forEach { p -> SettingsNavigationRow(p.title, description = p.subtitle, icon = p.icon, iconTint = p.tint, onClick = { app.go("settings", p.id) }) }
                    if (hit("All other settings raw advanced")) SettingsNavigationRow("All other settings", description = "Everything without a page of its own", icon = Icons.Outlined.Tune, iconTint = SiloAccent.Mint, onClick = { app.go("rawsettings") })
                }
            }
        }
        if (!q.isEmpty) {
            results.forEach { (head, list) ->
                if (list.isNotEmpty()) {
                    found = true
                    item(key = "r$head") {
                        val few = if (head in opened || list.size <= 10) list else list.take(8)
                        SettingsSection(head) {
                            few.forEach { r -> SettingsNavigationRow(r.title, description = r.detail, onClick = { if (r.url) openWeb(c, app, r.route) else app.go(r.route, *r.args.toTypedArray()) }) }
                            if (few.size < list.size) SettingsButtonRow("Show all ${list.size}", { opened += head }, labelColor = SiloAccent.Blue)
                        }
                    }
                }
            }
            if (hit("Sign out logout account")) { found = true; signOut(app) }
            if (here == null && things?.error == null) item(key = "wait") { Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) { Spinner() } }
            else if (!found) item(key = "none") { Text("Nothing found for “${query.trim()}”.", style = SettingsTextStyles.rowLabel, color = SiloSecondaryText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp)) }
            if (here?.missing == true) item(key = "missing") { Note("The server did not answer everything, so some of its settings or names may be missing here.") }
        } else {
            item(key = "end") {
                SettingsSectionCard {
                    SettingsNavigationRow("Only in the web interface", description = "Collections, home rows, live TV and more", icon = Icons.Outlined.Public, iconTint = SiloAccent.Blue, onClick = { app.go("web") })
                    SettingsNavigationRow("About Foreman", icon = Icons.Outlined.Info, iconTint = SiloAccent.Mint, onClick = { app.go("about") })
                }
            }
            signOut(app)
        }
        item(key = "host") { Text(api.links.shown.substringAfter("://"), style = SettingsTextStyles.rowDescription, color = TheatreGlassColors.TertiaryText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    }
}

private fun LazyListScope.signOut(app: App) = item(key = "out") {
    SettingsSectionCard { SettingsButtonRow("Sign out", { app.confirm("Sign out?", "${app.server?.name} stays on your list, but you need to sign in to it again.", "Sign out") { app.signOut() } }) }
}

fun reason(r: String) = if (r.contains(' ')) r else words(r.replace('.', ' '))

@Composable
private fun ServerCard(app: App, status: JSONObject, error: String?, loaded: Boolean) {
    val (dot, line) = when {
        error != null && !loaded -> SiloAccent.Red to error
        !loaded -> SiloAccent.Blue to "Connecting…"
        error != null -> SiloAccent.Amber to "Not reachable right now"
        status.b("restart_required") -> SiloAccent.Amber to "Restart needed"
        else -> SiloAccent.Mint to "Running, started " + ago(status.s("started_at"))
    }
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 20.dp else 32.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner")
    Surface({ app.go("server") }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, interactionSource = source) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).background(colors.primary, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Dns, null, Modifier.size(34.dp), tint = colors.onPrimary) }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(app.server?.name.orEmpty(), style = SettingsTextStyles.accountName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(app.api?.session?.user.orEmpty(), style = SettingsTextStyles.rowDescription, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
                Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.28f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(dot, CircleShape)); Spacer(Modifier.width(8.dp))
                    Text(line, style = SettingsTextStyles.rowDescription)
                }
            }
        }
    }
}

@Composable
fun Screen(e: Entry) {
    val a = e.args
    when (e.name) {
        "home" -> Home()
        "server" -> ServerPage()
        "servers" -> ServersPage()
        "saved" -> SavedPage(a[0])
        "connection" -> ConnectionPage()
        "live" -> LivePage()
        "session" -> SessionPage(a[0])
        "history" -> HistoryPage()
        "libraries" -> LibrariesPage()
        "library" -> LibraryPage(a[0])
        "providers" -> ProvidersPage(a[0], a[1])
        "queue" -> QueuePage(a[0])
        "folders" -> FolderPage(a[0], a[1])
        "unmatched" -> UnmatchedPage()
        "match" -> MatchPage(a[0], a[1], a[2])
        "users" -> UsersPage()
        "user" -> UserPage(a[0])
        "invites" -> InvitesPage()
        "requests" -> RequestsPage()
        "issues" -> IssuesPage()
        "issue" -> IssuePage(a[0])
        "devices" -> DevicesPage()
        "plugins" -> PluginsPage()
        "plugin" -> PluginPage(a[0])
        "pluginconfig" -> PluginConfigPage(a[0], a[1])
        "catalog" -> CatalogPage()
        "repos" -> ReposPage()
        "tasks" -> TasksPage()
        "task" -> TaskPage(a[0])
        "jobs" -> JobsPage()
        "logs" -> LogsPage()
        "audit" -> AuditPage()
        "backups" -> BackupsPage()
        "nodes" -> NodesPage()
        "apikeys" -> ApiKeysPage()
        "settings" -> SettingsFormPage(a[0], a.getOrNull(1))
        "rawsettings" -> RawSettingsPage(a.getOrNull(0))
        "web" -> WebPage()
        else -> AboutPage()
    }
}
