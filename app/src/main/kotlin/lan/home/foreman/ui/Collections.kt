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
import kotlinx.coroutines.delay

private const val ALL = "/admin/collections"
private const val ROWS = "/admin/sections"
private val syncs = listOf("" to "Never", "daily" to "Every day", "weekly" to "Every week", "monthly" to "Every month")
private val typeNames = mapOf("manual" to "Picked by hand", "smart" to "Filled by rules", "mdblist" to "MDBList", "tmdb" to "TMDB", "tmdb_list" to "TMDB list", "tmdb_collection" to "TMDB")
private fun typeName(x: JSONObject) = typeNames[x.s("collection_type")] ?: words(x.s("collection_type"))
private fun fromList(x: JSONObject) = x.s("collection_type") !in listOf("manual", "smart", "")

@Composable
fun CollectionsPage() {
    val app = LocalApp.current
    var at by rememberSaveable { mutableStateOf("") }
    val libs = load("libs") { it.all("/libraries") }
    val id = at.ifEmpty { libs.data?.firstOrNull()?.s("id").orEmpty() }
    val l = if (id.isEmpty()) null else load("c$id") { it.json("$ALL?library_id=${enc(id)}") }
    Page("Collections", if (libs.data == null) libs else l, head = {
        item(key = "pick") {
            val all = libs.data.orEmpty()
            if (all.isNotEmpty()) SettingsSectionCard { SettingsIndexedDropdownRow("Library", asIs(all.firstOrNull { it.s("id") == id }?.s("name").orEmpty()), all.map { asIs(it.s("name")) }, all.indexOfFirst { it.s("id") == id }, { at = all[it].s("id") }) }
        }
    }) {
        val j = l?.data ?: return@Page; val all = j.list()
        val groups = listOf(obj("id" to "", "name" to "")) + j.list("groups").sortedBy { it.i("sort_order") }
        if (all.isEmpty()) empty("No collections here", "Add one below, by hand or from a ready-made list.", Icons.Outlined.CollectionsBookmark)
        groups.forEach { g ->
            val some = all.filter { it.s("group_id") == g.s("id") }.sortedBy { it.i("sort_order") }
            if (some.isNotEmpty()) item(key = "g" + g.s("id")) {
                SettingsSection(asIs(g.s("name")).ifEmpty { if (groups.size > 1) "Without a group" else null }) {
                    some.forEach { x -> SettingsNavigationRow(asIs(x.s("title")), description = dots(typeName(x), "Hidden".takeIf { x.s("visibility") == "hidden" }, "Last sync failed".takeIf { fromList(x) && x.s("last_sync_status") in listOf("failed", "error") }), value = "%,d".format(x.i("item_count")), onClick = { app.go("collection", x.s("id")) }) }
                    if (some.size > 1) SettingsButtonRow("Change the order", { app.go("order", "$ALL/order?library_id=${enc(id)}" + g.s("id").let { if (it.isEmpty()) "" else "&group_id=" + enc(it) }, "$ALL?library_id=${enc(id)}", id, g.s("id")) }, labelColor = SiloAccent.Blue)
                }
            }
        }
        item(key = "add") {
            SettingsSection("Add") {
                SettingsNavigationRow("Pick titles by hand", icon = Icons.Outlined.TouchApp, iconTint = SiloAccent.Mint, showChevron = false, onClick = {
                    app.ask("New collection", listOf(Input("t", "Name", required = true)), "Create") { a, v -> val new = a.send("POST", ALL, obj("title" to v["t"]!!.trim(), "library_id" to id, "collection_type" to "manual", "visibility" to "visible")).json; l.reload(); app.go("collection", new.s("id")) }
                })
                SettingsNavigationRow("Choose a ready-made list", description = "Popular, top rated, trending and more", icon = Icons.Outlined.AutoAwesome, iconTint = SiloAccent.Violet, onClick = { app.go("templates", id) })
                SettingsNavigationRow("From the web", description = "A public list on MDBList or TMDB", icon = Icons.Outlined.Link, iconTint = SiloAccent.Blue, showChevron = false, onClick = {
                    app.ask("List from the web", listOf(Input("u", "Address of the list", required = true, hint = "It starts with https://mdblist.com/lists/ or https://www.themoviedb.org/list/."), Input("t", "Name", required = true), Input("s", "Update it", "daily", Kind.Choice, syncs)), "Add") { a, v ->
                        val u = v["u"]!!.trim(); val kind = if ("mdblist.com" in u) "mdblist" else if ("themoviedb.org" in u) "tmdb-list" else throw IllegalArgumentException("Only lists on mdblist.com and themoviedb.org work.")
                        a.send("POST", "$ALL/import/$kind", obj("title" to v["t"]!!.trim(), "url" to u, "library_id" to id, "sync_schedule" to v["s"])); l.reload(); app.say("Collection added")
                    }
                })
            }
        }
    }
}

/** Ready-made lists the server knows. */
@Composable
fun TemplatesPage(library: String) {
    val app = LocalApp.current; val here = LocalEntry.current
    var typed by rememberSaveable { mutableStateOf("") }
    val l = load { it.json("$ALL/templates").list("categories") }
    Page("Ready-made lists", l, head = { item(key = "search") { SettingsSearchField(typed, { typed = it }, placeholder = "Search lists") } }) {
        val q = Query(typed); var any = false
        l.data?.forEach { c ->
            val some = c.list("templates").filter { !it.b("requires_profile") && it.s("source") in listOf("mdblist", "tmdb", "tmdb_list") && (q.isEmpty || q.hits(Hay(it.s("title"), it.s("description"), c.s("label")))) }
            if (some.isNotEmpty()) { any = true; item(key = c.s("category")) {
                SettingsSection(c.s("label")) {
                    some.forEach { x ->
                        SettingsNavigationRow(x.s("title"), description = x.s("description").ifEmpty { null }, value = typeNames[x.s("source")], showChevron = false, onClick = {
                            app.ask("Add this list?", listOf(Input("t", "Name", x.s("title"), required = true), Input("s", "Update it", x.s("default_sync_schedule").ifEmpty { "daily" }, Kind.Choice, syncs)), "Add") { a, v ->
                                val from = x.o(x.s("source")); val body = obj("title" to v["t"]!!.trim(), "library_id" to library, "sync_schedule" to v["s"])
                                for (k in listOf("url", "preset", "media_type", "time_window")) if (from.s(k).isNotEmpty()) body.put(k, from.s(k))
                                if (x.i("default_limit") > 0) body.put("limit", x.i("default_limit"))
                                a.send("POST", "$ALL/import/" + x.s("source").replace('_', '-'), body); app.say("Collection added"); app.close(here)
                            }
                        })
                    }
                }
            } }
        }
        if (!any) empty("Nothing found")
    }
}

@Composable
fun CollectionPage(id: String) {
    val here = LocalEntry.current; val app = LocalApp.current; val path = "$ALL/${enc(id)}"
    val l = load { it.json(path) }
    val x = l.data; val hand = x?.s("collection_type") == "manual"
    val titles = if (x == null || x.s("collection_type") == "smart") null else loadPages("$path/items?limit=100")
    Page(asIs(x?.s("title").orEmpty()), l) {
        x ?: return@Page
        suspend fun put(a: Api, vararg p: Pair<String, Any?>) { a.guarded("PATCH", path, obj(*p)); l.reload() }
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> put(a, *p) }
        item(key = "about") {
            SettingsSectionCard {
                SettingsNavigationRow("Name", value = asIs(x.s("title")), onClick = { app.ask("Name", listOf(Input("v", "Name", x.s("title"), required = true))) { a, v -> put(a, "title" to v["v"]!!.trim()) } })
                SettingsNavigationRow("Description", description = asIs(x.s("description")).ifEmpty { "Not set" }, onClick = { app.ask("Description", listOf(Input("v", "Description", x.s("description"), Kind.Long))) { a, v -> put(a, "description" to v["v"]!!.trim()) } })
                SettingsRow("Type", value = typeName(x), description = if (x.s("collection_type") == "smart") "Its rules are changed in the web interface." else null)
                SettingsRow("Titles", value = "%,d".format(x.i("item_count")))
                SettingsSwitchRow("Shown to everyone", x.s("visibility") != "hidden", { set("visibility" to if (it) "visible" else "hidden") }, description = "Switched off, only administrators see it.")
                SettingsSwitchRow("Hide watched titles", x.b("hide_watched"), { set("hide_watched" to it) })
            }
        }
        if (fromList(x)) item(key = "sync") {
            SettingsSection("Updates", footer = x.s("last_sync_message").ifEmpty { x.s("source_url") }.ifEmpty { null }) {
                val s = syncs.indexOfFirst { it.first == x.s("sync_schedule") }
                SettingsIndexedDropdownRow("Update it", syncs.getOrNull(s)?.second ?: words(x.s("sync_schedule")), syncs.map { it.second }, s, { set("sync_schedule" to syncs[it].first) })
                SettingsRow("Last update", value = ago(x.s("last_sync_at")).ifEmpty { "Never" }, description = if (x.s("last_sync_status").isEmpty()) null else words(x.s("last_sync_status")))
                SettingsNavigationRow("Update now", showChevron = false, onClick = { app.act { a -> val r = a.send("POST", "$path/sync").json; app.say("${r.i("items_added")} added, ${r.i("items_removed")} removed"); l.reload(); titles?.reload() } })
            }
        }
        val p = titles?.data
        if (p != null) {
            item(key = "titles") {
                SettingsSection("Titles", footer = if (hand && p.items.isNotEmpty()) "Tap a title to take it out." else null) {
                    if (p.items.isEmpty()) SettingsProse("It is empty.")
                    p.items.forEach { t ->
                        val name = asIs(t.s("title").ifEmpty { t.s("media_item_id") })
                        SettingsRow(name, onClick = if (!hand) null else ({ app.confirm("Take this title out?", name, "Take out") { a -> a.send("DELETE", "$path/items/${enc(t.s("media_item_id"))}"); titles.reload(); l.reload() } }))
                    }
                    if (hand) SettingsButtonRow("Add titles", { app.go("addtitles", id, x.s("library_id").ifEmpty { x.strings("library_ids").firstOrNull().orEmpty() }) }, labelColor = SiloAccent.Blue)
                    if (hand && p.items.size > 1 && p.next.isEmpty()) SettingsButtonRow("Change the order", { app.go("order", "$path/items/order", "$path/items?limit=100", "", "") }, labelColor = SiloAccent.Blue)
                }
            }
            more(app, titles, "$path/items?limit=100")
        }
        item(key = "delete") {
            SettingsSectionCard { SettingsButtonRow("Delete collection", { app.confirm("Delete this collection?", asIs(x.s("title")) + "\nThe titles in it stay on the server.", "Delete") { a -> a.guarded("DELETE", path); app.say("Collection deleted"); app.close(here) } }) }
        }
    }
}

@Composable
fun AddTitlesPage(id: String, library: String) {
    val app = LocalApp.current
    var typed by rememberSaveable { mutableStateOf("") }
    var q by rememberSaveable { mutableStateOf("") }
    val added = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(typed) { if (typed.trim() != q) { delay(400); q = typed.trim() } }
    val path = "/admin/metadata/items?limit=50" + (if (library.isEmpty()) "" else "&library_id=" + enc(library)) + if (q.isEmpty()) "" else "&q=" + enc(q)
    val l = loadPages(path)
    Page("Add titles", l, head = { item(key = "search") { SettingsSearchField(typed, { typed = it }, placeholder = "Search titles") } }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty("Nothing found")
        else item(key = "list") {
            SettingsSectionCard {
                p.items.forEach { x ->
                    val t = x.s("content_id")
                    SettingsRow(asIs(x.s("title")) + if (x.i("year") > 0) " (${x.i("year")})" else "", value = if (added[t] == true) "Added" else null, description = if (x.s("type") == "series") "Series" else "Movie", onClick = if (added[t] == true) null else ({
                        app.act { a -> val r = a.send("PATCH", "$ALL/${enc(id)}/items", obj("add" to listOf(obj("content_id" to t)))).json; if (r.i("unmatched") > 0) app.say("The server did not take this title.") else added[t] = true }
                    }))
                }
            }
        }
        more(app, l, path)
    }
}

/** Up and down for any list whose order the server keeps: collections, the titles in one, and home rows. */
@Composable
fun OrderPage(order: String, names: String, library: String, group: String) {
    val app = LocalApp.current; val here = LocalEntry.current
    val l = load { a -> val r = a.get(order); r to a.all(names).associate { x -> x.s("id").ifEmpty { x.s("media_item_id") } to x.s("title") } }
    var draft by remember { mutableStateOf<List<String>?>(null) }
    Unsaved(if (draft == null) 0 else 1)
    Page("Order", l, bottom = {
        SaveBar(if (draft == null) 0 else 1, "Order changed", { draft = null }) {
            app.act("Saved") { a ->
                val body = obj("ordered_ids" to draft!!); if (library.isNotEmpty()) { body.put("library_id", library); body.put("group_id", group.ifEmpty { JSONObject.NULL }) }
                a.send("PUT", order.substringBefore('?') + if (library.isEmpty() && '?' in order) "?" + order.substringAfter('?') else "", body, l.data!!.first.etag); draft = null; app.close(here)
            }
        }
    }) {
        val (r, named) = l.data ?: return@Page; val ids = draft ?: r.json.strings("ordered_ids")
        if (r.json.b("has_more")) item(key = "long") { Note("This list is too long to order in the app.") }
        else item(key = "list") {
            SettingsSectionCard {
                ids.forEachIndexed { n, id ->
                    fun move(to: Int) { draft = ids.toMutableList().apply { add(to, removeAt(n)) } }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(asIs(named[id] ?: id), Modifier.weight(1f).padding(vertical = 12.dp), style = SettingsTextStyles.rowLabel)
                        IconButton({ move(n - 1) }, IconButtonDefaults.shapes(), enabled = n > 0) { Icon(Icons.Outlined.KeyboardArrowUp, tr("Move up")) }
                        IconButton({ move(n + 1) }, IconButtonDefaults.shapes(), enabled = n < ids.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, tr("Move down")) }
                    }
                }
            }
        }
    }
}

private fun scope(library: String) = if (library.isEmpty()) "scope=home" else "scope=library&library_id=" + enc(library)

@Composable
fun HomeRowsPage() {
    val app = LocalApp.current
    var at by rememberSaveable { mutableStateOf("") }
    val libs = load("libs") { it.all("/libraries") }
    val path = "$ROWS?${scope(at)}"
    val l = load(path) { it.all(path) }
    Page("Home rows", l, head = {
        item(key = "pick") {
            val ids = listOf("") + libs.data.orEmpty().map { it.s("id") }; val names = listOf("Home page") + libs.data.orEmpty().map { asIs(it.s("name")) }; val n = ids.indexOf(at).coerceAtLeast(0)
            SettingsSectionCard { SettingsIndexedDropdownRow("Page", names[n], names, n, { at = ids[it] }) }
        }
    }) {
        val all = l.data?.sortedBy { it.i("position") } ?: return@Page
        if (all.isEmpty()) empty("No rows here", null, Icons.Outlined.ViewStream)
        else item(key = "rows") {
            SettingsSection(null, footer = "From top to bottom, as people see them. Everyone can still change their own page.") {
                all.forEach { x -> SettingsNavigationRow(asIs(x.s("title")).ifEmpty { words(x.s("section_type")) }, value = if (x.b("enabled")) null else "Off", description = dots(words(x.s("section_type")), "Large".takeIf { x.b("featured") }, "Web only".takeIf { x.b("web_only") }), onClick = { app.go("homerow", x.s("id")) }) }
                if (all.size > 1) SettingsButtonRow("Change the order", { app.go("order", "$ROWS/order?${scope(at)}", path, "", "") }, labelColor = SiloAccent.Blue)
            }
        }
        item(key = "add") { SettingsSectionCard { SettingsButtonRow("Add a row", { app.go("addrow", at) }, labelColor = SiloAccent.Blue) } }
    }
}

@Composable
fun HomeRowPage(id: String) {
    val here = LocalEntry.current; val app = LocalApp.current; val path = "$ROWS/${enc(id)}"
    val l = load { it.json(path) }; val x = l.data
    Page(x?.s("title")?.let(::asIs)?.ifEmpty { words(x.s("section_type")) } ?: "", l) {
        x ?: return@Page
        suspend fun put(a: Api, vararg p: Pair<String, Any?>) { a.guarded("PATCH", path, obj(*p)); l.reload() }
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> put(a, *p) }
        item(key = "row") {
            SettingsSectionCard {
                SettingsNavigationRow("Title", value = asIs(x.s("title")), onClick = { app.ask("Title", listOf(Input("v", "Title", x.s("title"), required = true))) { a, v -> put(a, "title" to v["v"]!!.trim()) } })
                SettingsRow("Type", value = words(x.s("section_type")))
                SettingsSwitchRow("Shown", x.b("enabled"), { set("enabled" to it) })
                SettingsSwitchRow("Large", x.b("featured"), { set("featured" to it) }, description = "Shows it as the big banner at the top.")
                SettingsSwitchRow("Only on the web", x.b("web_only"), { set("web_only" to it) }, description = "Hidden in the TV and phone apps.")
                SettingsNavigationRow("Titles in the row", value = "%,d".format(x.i("item_limit")), onClick = { app.ask("Titles in the row", listOf(Input("v", "How many", x.s("item_limit"), Kind.Number, required = true))) { a, v -> val n = v["v"]!!.trim().toLongOrNull(); require(n != null && n > 0) { "Enter a whole number." }; put(a, "item_limit" to n) } })
            }
        }
        item(key = "delete") { SettingsSectionCard { SettingsButtonRow("Delete row", { app.confirm("Delete this row?", asIs(x.s("title")), "Delete") { a -> a.guarded("DELETE", path); app.close(here) } }) } }
    }
}

/** The kinds of rows the server offers, with their usual settings. */
@Composable
fun AddRowPage(library: String) {
    val app = LocalApp.current; val here = LocalEntry.current
    val l = load { a -> a.json("/sections/recipes").list("categories") to a.all(if (library.isEmpty()) ALL else "$ALL?library_id=${enc(library)}") }
    Page("Add a row", l) {
        val (categories, collections) = l.data ?: return@Page
        fun add(title: String, type: String, config: JSONObject) = app.act("Row added") { a -> a.send("POST", ROWS, obj("scope" to if (library.isEmpty()) "home" else "library", "section_type" to type, "title" to title, "enabled" to true, "item_limit" to 20, "config" to config).apply { if (library.isNotEmpty()) put("library_id", library) }); app.close(here) }
        categories.forEach { c ->
            // A row picked title by title needs more than a phone form.
            val some = c.list("recipes").filter { it.s("type") != "admin_curated_list" }.flatMap { r -> r.list("presets").map { r.s("type") to it } }
            if (some.isNotEmpty()) item(key = c.s("category")) {
                SettingsSection(words(c.s("category"))) {
                    some.forEach { (type, p) ->
                        SettingsNavigationRow(p.s("display_name"), description = p.s("description_short").ifEmpty { null }, showChevron = false, onClick = {
                            val config = JSONObject(p.o("default_params").toString())
                            when (type) {
                                "collection" -> if (collections.isEmpty()) app.say("There are no collections yet.") else app.ask("Which collection?", listOf(Input("c", "Collection", collections[0].s("id"), Kind.Choice, collections.map { it.s("id") to asIs(it.s("title")) })), "Add") { _, v -> add(collections.first { it.s("id") == v["c"] }.s("title"), type, config.put("library_collection_id", v["c"])) }
                                "collection_posters" -> if (collections.isEmpty()) app.say("There are no collections yet.") else app.ask("Which collections?", collections.map { Input(it.s("id"), asIs(it.s("title")), "false", Kind.Toggle) }, "Add") { _, v ->
                                    val ids = v.filterValues { it == "true" }.keys; require(ids.isNotEmpty()) { "Choose at least one." }; require(ids.size <= 30) { "At most 30 fit in one row." }
                                    add("Collections", type, config.put("collections", JSONArray(ids.map { obj("library_collection_id" to it) })))
                                }
                                else -> add(p.s("display_name"), type, config)
                            }
                        })
                    }
                }
            }
        }
    }
}
