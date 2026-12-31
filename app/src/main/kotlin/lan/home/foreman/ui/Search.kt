package lan.home.foreman.ui

import lan.home.foreman.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.text.Normalizer

/** Something a page holds: a button, a switch or a list. The search opens [route] for it. */
class Spot(val title: String, val page: String, val words: String, val route: String, vararg val args: String)

/** What the pages hold, apart from the server settings, which come from the catalogue and the server. Keep it in step with the pages. */
val spots = listOf(
    Spot("Restart server", "Server", "reboot stop start", "server"),
    Spot("Load and disks", "Server", "cpu processor memory ram gpu network disk space storage usage", "server"),
    Spot("Version and start time", "Server", "uptime started build update", "server"),
    Spot("Number of titles, files and accounts", "Server", "content size total statistics stats", "server"),
    Spot("Add a server", "Servers", "new another", "servers"),
    Spot("Rename or remove a server", "Servers", "name delete forget phone", "servers"),
    Spot("Open the app with", "Servers", "default start first last used launch", "servers"),
    Spot("Private and public address", "Connection", "change edit url ip domain https local remote", "connection"),
    Spot("Pause, stop or message a player", "Playing now", "control session end resume seek kick stream send", "live"),
    Spot("Add library", "Libraries", "new create folder", "libraries"),
    Spot("Scan all libraries", "Libraries", "rescan refresh find new files", "libraries"),
    Spot("Refresh metadata", "Libraries", "posters images descriptions update", "libraries"),
    Spot("Metadata providers", "Libraries", "order agents sources plugins", "libraries"),
    Spot("Metadata language", "Libraries", "translate", "libraries"),
    Spot("Match queue", "Libraries", "waiting parked set aside files", "libraries"),
    Spot("Real-time monitoring", "Libraries", "watch folders automatic changes", "libraries"),
    Spot("Detect intros", "Libraries", "skip intro credits markers", "libraries"),
    Spot("Chapter thumbnails", "Libraries", "images pictures", "libraries"),
    Spot("Seek previews", "Libraries", "trickplay scrubbing thumbnails", "libraries"),
    Spot("Box sets", "Libraries", "collections film series group", "libraries"),
    Spot("Translate descriptions", "Libraries", "language automatic", "libraries"),
    Spot("Library folders", "Libraries", "paths add remove directory mount", "libraries"),
    Spot("Rename, disable or delete a library", "Libraries", "remove enabled name", "libraries"),
    Spot("Ignore a title", "Unmatched titles", "skip hide", "unmatched"),
    Spot("Plugin catalog", "Plugins", "browse install new", "catalog"),
    Spot("Plugin repositories", "Plugins", "add source github address url", "repos"),
    Spot("Update plugins", "Plugins", "upgrade version", "plugins"),
    Spot("Restart, disable or uninstall a plugin", "Plugins", "remove delete enabled", "plugins"),
    Spot("Add user", "Users", "new create account person", "users"),
    Spot("Set a password", "Users", "change reset", "users"),
    Spot("Make a reset link", "Users", "password forgot email", "users"),
    Spot("Administrator rights", "Users", "admin role owner", "users"),
    Spot("Block or delete a user", "Users", "disable can sign in remove account", "users"),
    Spot("Username and email", "Users", "rename change account", "users"),
    Spot("What a user may do", "Users", "allowed permissions downloads transcoding requests", "users"),
    Spot("Limits of a user", "Users", "streams transcodes profiles bitrate speed quality 4k maximum", "users"),
    Spot("Libraries of a user", "Users", "access share allowed", "users"),
    Spot("Sign out a user's device", "Users", "sessions signed in logout", "users"),
    Spot("New invitation", "Invitations", "invite someone create link email", "invites"),
    Spot("New invite code", "Invitations", "create sign-up register", "invites"),
    Spot("Take requests", "Requests", "enable disable switch off", "requests"),
    Spot("Approve automatically", "Requests", "auto approval", "requests"),
    Spot("Always ask for 4K and HD", "Requests", "dual quality both", "requests"),
    Spot("Request from watchlists", "Requests", "automatic", "requests"),
    Spot("Request limit per person", "Requests", "maximum quota days", "requests"),
    Spot("Reply to, resolve or close a report", "Issues", "answer fix", "issues"),
    Spot("Run or stop a task", "Scheduled tasks", "start now cancel", "tasks"),
    Spot("Add or remove a schedule", "Scheduled tasks", "time daily weekly interval trigger", "tasks"),
    Spot("Back up now", "Backups", "backup database start create", "backups"),
    Spot("Delete a backup", "Backups", "remove copy", "backups"),
    Spot("Check, pause or enable a node", "Stream nodes", "drain finish stop health", "nodes"),
    Spot("New API key", "API keys", "create token", "apikeys"),
    Spot("Revoke an API key", "API keys", "delete remove token", "apikeys"),
    Spot("Download a backup", "Backups", "save copy phone file export", "backups"),
    Spot("Most watched titles", "Insights", "top popular movies series statistics", "insights"),
    Spot("When people watch", "Insights", "hours days heatmap busy", "insights"),
    Spot("Data sent", "Insights", "bandwidth traffic network speed", "insights"),
    Spot("Playback problems", "Insights", "buffering failed errors refused", "insights"),
    Spot("Why files are converted", "Insights", "transcode reasons players devices", "insights"),
    Spot("New collection", "Collections", "create add list", "collections"),
    Spot("Collections from MDBList and TMDB", "Collections", "import list trending popular ready-made", "collections"),
    Spot("Update a collection now", "Collections", "sync refresh", "collections"),
    Spot("Add a home row", "Home rows", "section create recommended trending", "homerows"),
    Spot("Order of home rows", "Home rows", "reorder move sort", "homerows"),
    Spot("Delete subtitles", "Subtitles", "remove file", "subtitles"),
    Spot("Subtitle sources", "Subtitles", "opensubtitles subdl subsource api key provider test", "subtitles"),
    Spot("Subtitles being made", "Subtitles", "ai translate speech transcribe jobs stop", "subtitles"),
    Spot("Pause or cancel a prepared download", "Prepared downloads", "stop resume queue", "downloads"),
    Spot("Clean up prepared files", "Prepared downloads", "delete free space storage", "downloads"),
    Spot("Check for new files now", "Autoscan", "trigger scan poll", "autoscan"),
    Spot("Add an Autoscan source", "Autoscan", "sonarr radarr webhook connection", "autoscan"),
    Spot("Path rules of a source", "Autoscan", "rewrite folder mapping", "autoscan"),
    Spot("Move a user to another group", "Access groups", "member change", "groups"),
    Spot("Limits of a group", "Access groups", "streams transcodes profiles bitrate quality 4k", "groups"),
    Spot("Theme", "App settings", "appearance light dark mode night day black white", "appsettings"),
    Spot("Wallpaper colors", "App settings", "dynamic material you theme colour", "appsettings"),
    Spot("Notifications", "App settings", "alerts notify server down failed push", "appsettings"),
    Spot("App lock", "App settings", "fingerprint face pin biometric security password", "appsettings"),
    Spot("Language", "App settings", "translation german spanish french deutsch espanol francais english", "appsettings"),
    Spot("Home screen widget", "App settings", "shortcut launcher", "appsettings"),
    Spot("Status of all servers", "Servers", "overview online running", "servers"),
    Spot("About Foreman", "This app", "version licence license credits source", "about"),
)

private val accents = Regex("\\p{Mn}+")
private fun plain(t: String) = Normalizer.normalize(t, Normalizer.Form.NFD).replace(accents, "").lowercase()
private val between = Regex("[^\\p{L}\\p{N}]+")
private fun parts(t: String) = plain(t).split(between).filter { it.isNotEmpty() }

/** Other names for what the app calls differently. */
private val alike = mapOf("login" to "signin", "logon" to "signin", "logout" to "signout", "reboot" to "restart", "remove" to "delete", "delete" to "remove", "movie" to "film", "film" to "movie", "mail" to "email", "picture" to "image", "colour" to "color")

/** Cuts endings, so that "libraries" finds "library" and "transcode" finds "transcoding". */
private fun stem(w: String) = listOf("ies", "ing", "ed", "es", "s", "e", "y").firstOrNull { w.endsWith(it) && w.length - it.length >= 4 }?.let { w.removeSuffix(it) } ?: w

/** Text prepared for searching: its words, and each two neighbours as one, so that "wifi" finds "Wi-Fi". */
class Hay(vararg text: String?) {
    private val words = text.filterNotNull().flatMap { t -> parts(t).let { p -> p + p.zipWithNext { a, b -> a + b } } }.toSet()
    // One or two letters, such as "ai" or "4k", only count at the start of a word: they are inside too many others.
    private fun one(w: String) = if (w.length < 3) words.any { it.startsWith(w) } else stem(w).let { s -> words.any { s in it } }
    fun has(w: String) = one(w) || (alike[w] ?: alike[stem(w)])?.let(::one) == true
}

class Query(text: String) {
    private val words = parts(text)
    val isEmpty get() = words.isEmpty()
    fun hits(h: Hay) = words.all(h::has)
    /** All words are found, and at least one in the thing itself rather than in the name of its page. */
    fun hits(own: Hay, around: Hay) = words.all { own.has(it) || around.has(it) } && words.any(own::has)
}

/** One line of the results. */
class Found(val title: String, val detail: String, val route: String, val args: List<String>, val url: Boolean = false)

/** Everything that can be found, prepared once. */
class Index(private val all: List<Item>) {
    class Item(val found: Found, val name: Hay, val own: Hay, val around: Hay)

    /** The best first: those with the words in their name. */
    fun find(q: Query): List<Found> = if (q.isEmpty) emptyList() else all.filter { q.hits(it.own, it.around) }.sortedBy { if (q.hits(it.name)) 0 else if (q.hits(it.name, it.around)) 1 else 2 }.map { it.found }

    companion object {
        fun item(title: String, detail: String, words: String, around: String, route: String, vararg args: String, url: Boolean = false) =
            Item(Found(title, detail, route, args.toList(), url), Hay(title, tr(title)), Hay(title, words, tr(title)), Hay(around, tr(around)))
        fun fields(pages: List<SettingPage>, st: Settings?): Index = Index(
            pages.flatMap { p -> p.groups.flatMap { g -> g.fields.filter { st == null || onServer(it, st) }.map { fieldItem(it, g, p.title, "settings", p.id, it.key) } } } +
                st?.let { rawGroups(it, pages) }.orEmpty().flatMap { g -> g.fields.map { fieldItem(it, g, "All other settings", "rawsettings", it.key) } }
        )
        private fun fieldItem(f: SettingField, g: SettingGroup, page: String, route: String, vararg args: String) =
            item(f.label, dots(page, g.title.takeIf { it != page }), listOf(f.desc.orEmpty(), f.key, f.unit.orEmpty(), f.options.joinToString(" ") { it.second }).joinToString(" "), page + " " + g.title, route, *args)
        fun parts() = Index(spots.map { item(it.title, it.page, it.words, it.page, it.route, *it.args) } + webAreas.map { (t, path) -> item(t, "Opens in the browser", "", "web interface", path, url = true) })
        fun things(t: Things) = Index(
            t.libraries.map { item(asIs(it.s("name")), "Library", it.s("type"), "libraries", "library", it.s("id")) } +
                t.users.map { item(asIs(it.s("username")), dots("User", it.s("email")), it.s("email"), "users", "user", it.s("id")) } +
                t.plugins.flatMap { p ->
                    listOf(item(asIs(pluginName(p)), "Plugin", p.s("plugin_id"), "plugins", "plugin", p.s("id"))) +
                        p.list("global_config_schema").map { item(it.s("title").ifEmpty { words(it.s("key")) }, "Plugin " + pluginName(p), it.s("description") + " " + it.s("key"), "plugins settings " + pluginName(p), "pluginconfig", p.s("id"), it.s("key")) }
                } +
                t.tasks.map { item(it.s("name"), "Scheduled task", it.s("description") + " " + it.s("key"), "scheduled tasks " + it.s("category"), "task", it.s("key")) } +
                t.nodes.map { item(asIs(it.s("name")), "Stream node", it.s("url"), "stream nodes", "nodes") }
        )
    }
}

/** What is on this server by name. [missing] is set when some of it could not be read. */
class Things(val settings: Settings?, val libraries: List<JSONObject>, val users: List<JSONObject>, val plugins: List<JSONObject>, val tasks: List<JSONObject>, val nodes: List<JSONObject>, val missing: Boolean)

suspend fun readThings(a: Api): Things = coroutineScope {
    var missing = false
    suspend fun <T> part(none: T, read: suspend () -> T): T = try { read() } catch (e: CancellationException) { throw e } catch (e: Exception) { missing = true; none }
    val settings = async { part(null) { readSettings(a) } }
    fun list(path: String) = async { part(emptyList()) { a.all(path) } }
    val lists = listOf("/libraries", "/admin/users?limit=100", "/admin/plugins/installations", "/admin/tasks", "/admin/nodes").map(::list).map { it.await() }
    Things(settings.await(), lists[0], lists[1], lists[2], lists[3], lists[4], missing)
}
