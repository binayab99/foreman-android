package lan.home.foreman.ui

import lan.home.foreman.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import lan.home.foreman.*
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject as J
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility

val libraryTypes = listOf("movies" to "Movies", "series" to "Series", "mixed" to "Mixed", "audiobooks" to "Audiobooks", "ebooks" to "E-books", "manga" to "Manga", "podcasts" to "Podcasts")
private fun typeName(t: String) = libraryTypes.firstOrNull { it.first == t }?.second ?: words(t)

@Composable
fun LibrariesPage() {
    val app = LocalApp.current
    val l = load("main", 10_000) { a -> a.all("/libraries") to a.all("/libraries/metadata-match-queue").associateBy { it.s("library_id") } }
    Page("Libraries", l) {
        val (libs, queue) = l.data ?: return@Page
        if (libs.isEmpty()) empty("No libraries yet", "Add one to start.", Icons.Outlined.VideoLibrary)
        else item(key = "libs") {
            SettingsSectionCard {
                libs.sortedBy { it.i("sort_order") }.forEach { x ->
                    val waiting = queue[x.s("id")]?.i("pending_count") ?: 0
                    val icon = when (x.s("type")) { "audiobooks", "podcasts" -> Icons.Outlined.Headphones; "ebooks", "manga" -> Icons.AutoMirrored.Outlined.MenuBook; "series" -> Icons.Outlined.Tv; else -> Icons.Outlined.Movie }
                    SettingsNavigationRow(asIs(x.s("name")), icon = icon, iconTint = if (x.s("scan_warning_code").isNotEmpty()) SiloAccent.Rose else SiloAccent.Blue,
                        value = if (!x.b("enabled")) "Off" else null, onClick = { app.go("library", x.s("id")) },
                        description = x.s("scan_warning_message").ifEmpty { dots(typeName(x.s("type")), if (x.s("last_scanned_at").isEmpty()) "never scanned" else "scanned " + ago(x.s("last_scanned_at")), if (waiting > 0) "%,d in the match queue".format(waiting) else null) })
                }
            }
        }
        item(key = "do") {
            SettingsSectionCard {
                SettingsNavigationRow("Scan all libraries", icon = Icons.Outlined.Radar, iconTint = SiloAccent.Mint, showChevron = false, enabled = libs.isNotEmpty(), onClick = {
                    app.act("Scans started") { a -> each(libs.filter { it.b("enabled") }, { it.s("name") }) { a.send("POST", "/scan", obj("library_id" to it.s("id"))) } }
                })
                SettingsNavigationRow("Add library", icon = Icons.Outlined.Add, iconTint = SiloAccent.Mint, onClick = { app.go("folders", "", "/") })
            }
        }
    }
}

@Composable
fun LibraryPage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current
    val l = load("main", 10_000) { a -> (a.all("/libraries").firstOrNull { it.s("id") == id } ?: throw ApiError(404, "This library no longer exists.")) to a.json("/libraries/$id/metadata-match-queue?limit=1") }
    val lib = l.data?.first
    Page(asIs(lib?.s("name").orEmpty()), l) {
        val (x, queue) = l.data ?: return@Page
        fun set(vararg p: Pair<String, Any?>) = app.act { a -> a.send("PATCH", "/libraries/$id", obj(*p)); l.reload() }
        if (x.s("scan_warning_code").isNotEmpty()) item(key = "warn") { SettingsStatusBanner("Problem with the last scan", x.s("scan_warning_message").ifEmpty { words(x.s("scan_warning_code")) }) }
        item(key = "do") {
            SettingsSection(null) {
                SettingsNavigationRow("Scan now", description = if (x.s("last_scanned_at").isEmpty()) "Never scanned" else "Last scan " + ago(x.s("last_scanned_at")), icon = Icons.Outlined.Radar, iconTint = SiloAccent.Mint, showChevron = false,
                    onClick = { app.act("Scan started") { a -> a.send("POST", "/scan", obj("library_id" to id)) } })
                SettingsNavigationRow("Refresh metadata", icon = Icons.Outlined.Refresh, iconTint = SiloAccent.Mint, showChevron = false, onClick = {
                    app.ask("Refresh metadata", listOf(Input("mode", "How", "quick", Kind.Choice, listOf("quick" to "Quick", "full" to "Full"), "Full asks the providers again for every title and can take long.")), "Start") { a, v -> a.send("POST", "/libraries/$id/refresh-metadata", obj("mode" to v["mode"])); app.say("Refresh started. See Jobs for progress.") }
                })
                SettingsNavigationRow("Stop scan", icon = Icons.Outlined.Stop, iconTint = SiloAccent.Amber, showChevron = false, onClick = { app.act { a -> val n = a.send("POST", "/scan/cancel", obj("library_id" to id)).json.i("cancelled"); app.say(if (n > 0) "Scan stopped" else "No scan was running") } })
                SettingsNavigationRow("Check folders", icon = Icons.Outlined.FolderOpen, showChevron = false, onClick = {
                    app.act { a ->
                        val r = a.send("POST", "/libraries/$id/check-mount").json
                        val bad = r.list("roots").filter { !it.b("reachable") || it.b("suspect_empty") }
                        app.say(if (bad.isEmpty()) "All folders can be read" else bad.joinToString("\n") { it.s("path") + ": " + if (it.b("reachable")) "looks empty" else it.s("error_message").ifEmpty { "not reachable" } })
                        l.reload()
                    }
                })
            }
        }
        item(key = "match") {
            SettingsSection("Metadata") {
                SettingsNavigationRow("Metadata providers", description = "Which are asked, and in what order", icon = Icons.Outlined.Extension, iconTint = SiloAccent.Violet, onClick = { app.go("providers", id, x.s("name")) })
                SettingsNavigationRow("Match queue", description = dots("%,d waiting".format(queue.i("pending_count")), "%,d set aside".format(queue.i("parked_count"))), icon = Icons.AutoMirrored.Outlined.PlaylistAddCheck, iconTint = SiloAccent.Violet, onClick = { app.go("queue", id) })
                SettingsNavigationRow("Metadata language", value = x.s("metadata_language").ifEmpty { "Default" }, icon = Icons.Outlined.Translate, iconTint = SiloAccent.Violet, onClick = {
                    app.ask("Metadata language", listOf(Input("v", "Language code", x.s("metadata_language"), hint = "For example en or ja. Empty uses the server's default."))) { a, v -> a.send("PATCH", "/libraries/$id", obj("metadata_language" to v["v"].orEmpty().trim())); l.reload() }
                })
            }
        }
        item(key = "options") {
            SettingsSection("Options") {
                SettingsSwitchRow("Library enabled", x.b("enabled"), { set("enabled" to it) }, description = "Off hides it from everyone and stops scans.")
                SettingsSwitchRow("Real-time monitoring", x.b("realtime_monitoring"), { set("realtime_monitoring" to it) })
                SettingsSwitchRow("Detect intros", x.b("intro_detection_enabled"), { set("intro_detection_enabled" to it) })
                if (x.b("chapter_thumbnails_supported")) SettingsSwitchRow("Chapter thumbnails", x.b("chapter_thumbnails_enabled"), { set("chapter_thumbnails_enabled" to it) })
                if (x.b("trickplay_supported")) {
                    SettingsSwitchRow("Seek previews", x.b("trickplay_enabled"), { set("trickplay_enabled" to it) })
                    if (x.b("trickplay_enabled")) SettingsSwitchRow("Make missing seek previews", x.b("trickplay_generate"), { set("trickplay_generate" to it) }, nested = true)
                }
                SettingsSwitchRow("Box sets", x.b("box_sets_enabled"), { set("box_sets_enabled" to it) }, description = "Group films of one series.")
                if (x.b("box_sets_enabled")) SettingsSwitchRow("Box sets in search", x.b("box_sets_in_search"), { set("box_sets_in_search" to it) }, nested = true)
                SettingsSwitchRow("Translate descriptions", x.b("auto_translate_metadata"), { set("auto_translate_metadata" to it) })
            }
        }
        item(key = "folders") {
            val paths = x.strings("paths")
            SettingsSection("Folders", footer = if (paths.size > 1) "Tap a folder to remove it from the library. The files stay." else null) {
                paths.forEach { p ->
                    SettingsRow(p, onClick = if (paths.size < 2) null else ({
                        app.confirm("Remove this folder?", "$p\n\nIts titles leave the library. The files on disk are not touched.", "Remove") { a -> a.send("PATCH", "/libraries/$id", obj("paths" to (paths - p))); l.reload() }
                    }))
                }
                SettingsNavigationRow("Add folder", labelColor = SiloAccent.Blue, onClick = { app.go("folders", id, paths.firstOrNull()?.substringBeforeLast('/')?.ifEmpty { "/" } ?: "/") })
            }
        }
        item(key = "rename") {
            SettingsSectionCard {
                SettingsNavigationRow("Rename", value = asIs(x.s("name")), onClick = { app.ask("Rename library", listOf(Input("n", "Name", x.s("name"), required = true))) { a, v -> a.send("PATCH", "/libraries/$id", obj("name" to v["n"]!!.trim())); l.reload() } })
                SettingsRow("Type", value = typeName(x.s("type")))
                SettingsDestructiveRow("Delete library", {
                    app.ask("Delete ${x.s("name")}?", listOf(Input("n", "Type the library's name to confirm", required = true)), "Delete", "Its titles and their metadata leave the server. The files on disk are not touched.") { a, v ->
                        require(v["n"]?.trim() == x.s("name")) { "The name does not match." }
                        a.send("DELETE", "/libraries/$id"); app.say("Library is being deleted. See Jobs for progress."); app.close(here)
                    }
                })
            }
        }
    }
}

@Composable
fun FolderPage(library: String, start: String) {
    val here = LocalEntry.current
    val app = LocalApp.current
    var path by rememberSaveable { mutableStateOf(start) }
    val l = load(path) { a ->
        val at = "/admin/filesystem/browse?limit=200&path=" + enc(path); val j = a.json(at)
        if (j.o("page").b("has_more")) j.put("items", org.json.JSONArray(a.all(at))) else j
    }
    Page("Choose a folder", l, bottom = {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Small(path)
                SiloButton("Use this folder", {
                    if (library.isNotEmpty()) app.act("Folder added") { a ->
                        val now = a.all("/libraries").first { it.s("id") == library }.strings("paths")
                        a.send("PATCH", "/libraries/$library", obj("paths" to (now + path).distinct())); app.close(here)
                    } else app.ask("New library", listOf(Input("name", "Name", path.substringAfterLast('/'), required = true), Input("type", "Type", "movies", Kind.Choice, libraryTypes)), "Create", path) { a, v ->
                        a.send("POST", "/libraries", obj("name" to v["name"]!!.trim(), "type" to v["type"], "paths" to listOf(path))); app.say("Library created. Set its metadata providers, then scan it."); app.close(here)
                    }
                }, Modifier.fillMaxWidth(), enabled = path != "/")
            }
        }
    }) {
        val j = l.data ?: return@Page
        item(key = path) {
            SettingsSectionCard {
                if (path != "/") SettingsNavigationRow("Up one level", icon = Icons.Outlined.ArrowUpward, showChevron = false, onClick = { path = j.s("parent").ifEmpty { "/" } })
                j.list().forEach { d -> SettingsNavigationRow(asIs(d.s("name")), icon = Icons.Outlined.Folder, iconTint = SiloAccent.Amber, onClick = { path = d.s("path") }) }
                if (j.list().isEmpty()) SettingsProse("No folders in here.")
            }
        }
    }
}

@Composable
fun ProvidersPage(id: String, name: String) {
    val app = LocalApp.current
    // Levels as [name, entries]; edited here and saved as a whole, because the order is part of it.
    val l = load { a -> a.json("/libraries/$id/providers").list("levels").map { it.s("content_level") to it.list("entries").sortedBy { e -> e.i("priority") } } }
    @Suppress("UNCHECKED_CAST", "UnrememberedMutableState") // remembered by the page's own cache
    var draft by LocalEntry.current.cache.getOrPut("draft") { mutableStateOf<List<Pair<String, List<J>>>?>(null) } as MutableState<List<Pair<String, List<J>>>?>
    Unsaved(if (draft == null) 0 else 1)
    val shown = draft ?: l.data
    fun edit(level: Int, f: (List<J>) -> List<J>) { draft = shown!!.mapIndexed { n, x -> if (n == level) x.first to f(x.second) else x } }
    Page("Metadata providers", l, bottom = {
        SaveBar(if (draft == null) 0 else 1, "Order or switches changed", { draft = null }) {
            app.act("Saved") { a ->
                val sent = draft!!
                val levels = sent.map { (level, es) -> obj("content_level" to level, "entries" to es.mapIndexed { n, e -> obj("plugin_installation_id" to e.s("plugin_installation_id"), "capability_id" to e.s("capability_id"), "priority" to n, "enabled" to e.b("enabled")) }) }
                a.send("PUT", "/libraries/$id/providers", obj("levels" to levels)); l.reload(); if (draft === sent) draft = null
            }
        }
    }) {
        shown ?: return@Page
        item(key = "note") { Note("$name asks the enabled providers from top to bottom.") }
        shown.forEachIndexed { at, (level, entries) ->
            item(key = level) {
                SettingsSection(if (shown.size > 1 || level.isNotEmpty()) words(level) else null) {
                    entries.forEachIndexed { n, e ->
                        SettingsRow(e.s("provider_slug").ifEmpty { e.s("capability_id") }, description = if (e.b("local")) "Files next to the video" else null) {
                            IconButton({ edit(at) { x -> x.toMutableList().apply { add(n - 1, removeAt(n)) } } }, IconButtonDefaults.shapes(), enabled = n > 0) { Icon(Icons.Outlined.KeyboardArrowUp, tr("Move ${e.s("provider_slug")} up")) }
                            IconButton({ edit(at) { x -> x.toMutableList().apply { add(n + 1, removeAt(n)) } } }, IconButtonDefaults.shapes(), enabled = n < entries.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, tr("Move ${e.s("provider_slug")} down")) }
                            SettingsSwitch(e.b("enabled"), { on -> edit(at) { x -> x.mapIndexed { k, y -> if (k == n) J(y.toString()).put("enabled", on) else y } } })
                        }
                    }
                }
            }
        }
    }
}

/** "Unsaved changes" with Discard and Save, pinned under a page. */
@Composable
fun SaveBar(count: Int, text: String, onDiscard: () -> Unit, onSave: () -> Unit) {
    val app = LocalApp.current; val motion = MaterialTheme.motionScheme
    var shown by remember { mutableStateOf(text) }
    if (count > 0) shown = text
    AnimatedVisibility(count > 0, enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()), exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec())) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            // It would take all the height it can get, so it is told how much it needs.
            HorizontalFloatingToolbar(expanded = true, Modifier.widthIn(max = 560.dp).height(64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(), contentPadding = PaddingValues(start = 20.dp, end = 8.dp)) {
                // With large letters only the buttons fit; the changed rows are marked anyway.
                if (LocalDensity.current.fontScale > 1.3f) Spacer(Modifier.weight(1f))
                else Text(shown, style = SettingsTextStyles.rowDescription, modifier = Modifier.weight(1f).align(Alignment.CenterVertically))
                TextButton(onDiscard, ButtonDefaults.shapes(), Modifier.align(Alignment.CenterVertically), enabled = count > 0 && app.working == 0, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) { Text("Discard") }
                Spacer(Modifier.width(4.dp))
                Button(onSave, ButtonDefaults.shapes(), Modifier.align(Alignment.CenterVertically), enabled = count > 0 && app.working == 0) { Text("Save") }
            }
        }
    }
}

@Composable
fun QueuePage(id: String) {
    val app = LocalApp.current
    val l = load("main", 10_000) { it.json("/libraries/$id/metadata-match-queue?limit=50") }
    Page("Match queue", l) {
        val q = l.data ?: return@Page
        item(key = "sum") {
            SettingsSection(null, footer = "Set aside means every provider failed to recognise it. Match those by hand under Unmatched titles.") {
                SettingsRow("Waiting", value = "%,d".format(q.i("pending_count")))
                SettingsRow("Set aside", value = "%,d".format(q.i("parked_count")))
                SettingsNavigationRow("Try again now", labelColor = SiloAccent.Blue, showChevron = false, onClick = { app.act("Everything in the queue is tried again") { a -> a.send("POST", "/libraries/$id/metadata-match-queue/retry"); l.reload() } })
                SettingsDestructiveRow("Empty the queue", { app.confirm("Empty the queue?", "Files that were not matched stay unmatched until you try again.", "Empty") { a -> a.send("POST", "/libraries/$id/metadata-match-queue/cancel"); l.reload() } })
            }
        }
        val rows = q.list("movies") + q.list("series") + q.list("raw_files")
        if (rows.isNotEmpty()) item(key = "rows") {
            SettingsSection("Files") {
                rows.forEach { r ->
                    val file = r.s("file_path").ifEmpty { r.s("observed_root_path") }
                    SettingsRow(file.substringAfterLast('/'), description = dots(words(r.s("state")), r.i("attempt_count").takeIf { it > 0 }?.let { count(it, "try", "tries") }, r.s("last_error")))
                }
            }
        }
    }
}

@Composable
fun UnmatchedPage() {
    val app = LocalApp.current
    var q by rememberSaveable { mutableStateOf("") }
    var hidden by rememberSaveable { mutableStateOf(false) }
    val term = settled(q)
    val path = "/libraries/unmatched-items?limit=50" + (if (hidden) "&ignored=true" else "") + if (term.isEmpty()) "" else "&q=" + enc(term)
    val l = loadPages(path)
    Page("Unmatched titles", l, head = {
        item(key = "q") { SettingsSearchField(q, { q = it }) }
        item(key = "which") { SettingsChoices(listOf("To match", "Ignored"), if (hidden) 1 else 0, true) { hidden = it == 1 } }
    }) {
        val p = l.data ?: return@Page
        if (p.items.isEmpty()) empty(if (hidden) "Nothing is ignored" else "Everything is matched", null, Icons.Outlined.TaskAlt)
        else item(key = "list") {
            SettingsSection(count(p.extra.i("total"), "title")) {
                p.items.forEach { x ->
                    SettingsNavigationRow(asIs(x.s("title")), description = dots(asIs(x.s("library_name")), words(x.s("content_type")), x.i("year").takeIf { it > 0 }?.toString()), onClick = {
                        if (hidden) app.confirm("Match this again?", asIs(x.s("title")), "Stop ignoring", destructive = false) { a -> a.send("DELETE", "/libraries/unmatched-items/${enc(x.s("content_id"))}/ignore"); l.reload() }
                        else app.go("match", x.s("content_id"), x.s("library_id"), x.s("title"))
                    })
                }
            }
        }
        more(app, l, path)
    }
}

@Composable
fun MatchPage(id: String, library: String, title: String) {
    val here = LocalEntry.current
    val app = LocalApp.current
    val base = "/admin/items/${enc(id)}/match"
    val hints = load("hints") { it.json("$base/hints?library_id=" + enc(library)) }
    var name by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var filled by rememberSaveable { mutableStateOf(false) }
    var found by remember { mutableStateOf<J?>(null) }
    LaunchedEffect(hints.data) { hints.data?.let { if (!filled) { name = it.s("title").ifEmpty { title }; year = it.i("year").takeIf { y -> y > 0 }?.toString().orEmpty(); filled = true } } }
    Page("Match", hints) {
        item(key = "form") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = SettingsTextStyles.accountName, color = SiloOnSurface)
                Field(name, { name = it }, "Title or code")
                Field(year, { year = it }, "Year", kind = Kind.Number)
                SiloButton("Search", { app.act { a ->
                    found = a.send("POST", "$base/search", obj("title" to name.trim(), "library_id" to library, "limit" to 20).apply { year.trim().toIntOrNull()?.let { put("year", it) } }).json
                } }, Modifier.fillMaxWidth(), isLoading = app.working > 0, enabled = name.isNotBlank())
            }
        }
        found?.list("candidates")?.let { all ->
            if (all.isEmpty()) empty("No provider knows this title", "Try fewer words, or check the library's providers.", Icons.Outlined.SearchOff)
            else item(key = "found") {
                SettingsSection("Results", footer = "Tap the right one.") {
                    all.forEach { c ->
                        SettingsNavigationRow(asIs(c.s("title")), value = c.i("year").takeIf { it > 0 }?.toString(),
                            description = dots(c.strings("sources").joinToString(", "), c.s("original_title").takeIf { it != c.s("title") }) + c.s("overview").let { if (it.isEmpty()) "" else "\n" + it.take(160) + if (it.length > 160) "…" else "" },
                            onClick = {
                                app.confirm("Use this match?", dots(asIs(c.s("title")), c.i("year").takeIf { it > 0 }?.toString()), "Match", destructive = false) { a ->
                                    a.send("POST", "$base/apply", obj("library_id" to library, "provider_ids" to c.o("provider_ids"))); app.say("Matched"); app.close(here)
                                }
                            })
                    }
                }
            }
        }
        item(key = "ignore") { SettingsSectionCard { SettingsButtonRow("Ignore this title", { app.act("Ignored") { a -> a.send("PUT", "/libraries/unmatched-items/${enc(id)}/ignore"); app.close(here) } }, labelColor = SiloOnSurface) } }
    }
}
