package lan.home.foreman

import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.time.Instant

/** The address of the server simulated inside the app, for trying it without a Silo server. */
const val DEMO_SERVER = "demo://simulated-server"

fun demoSession() = Session(DEMO_SERVER, "demo", "", "demo")

/** The demo can also be opened by signing in as demo with the password demo, at the address demo or none. */
fun opensDemo(server: String, user: String, password: String) = server.trim().lowercase() in listOf("", "demo") && user.trim().lowercase() == "demo" && password == "demo"

/**
 * A pretend Silo server. It answers what this app asks like the real one, from made-up data in demo.json, and keeps
 * changes in memory until the app is closed. It never uses the network.
 */
class Demo(text: String, private val now: () -> Instant = Instant::now) {
    private val data = fresh(JSONObject(text)) as JSONObject
    private val lists = data.o("lists")
    private val secrets = HashSet<String>()
    private var ids = 100
    private var moved = now()

    /** Times are written as minutes from now, such as "@-30". */
    private fun fresh(v: Any): Any = when (v) {
        is JSONObject -> v.apply { keys().asSequence().toList().forEach { k -> put(k, fresh(get(k))) } }
        is JSONArray -> v.apply { for (n in 0 until length()) put(n, fresh(get(n))) }
        is String -> if (v.startsWith("@")) at(v.drop(1).toLong()) else v
        else -> v
    }

    private fun at(minutes: Long = 0) = now().plusSeconds(minutes * 60).toString()
    private fun rows(path: String) = lists.getJSONArray(path)
    private fun row(path: String, id: String) = rows(path).objects().firstOrNull { key(it) == id } ?: gone()
    private fun key(o: JSONObject) = o.s("session_id").ifEmpty { o.s("content_id") }.ifEmpty { o.s("id") }
    private fun gone(): Nothing = throw ApiError(404, "This no longer exists.")
    private fun drop(path: String, test: (JSONObject) -> Boolean) { lists.put(path, JSONArray(rows(path).objects().filterNot(test))) }
    private fun add(path: String, o: JSONObject, first: Boolean = true) = o.also { lists.put(path, JSONArray(if (first) listOf(o) + rows(path).objects() else rows(path).objects() + o)) }
    private fun merge(into: JSONObject, from: JSONObject) = into.also { from.keys().forEach { k -> into.put(k, from.get(k)) } }
    private fun page(items: List<JSONObject>) = obj("items" to items, "page" to obj("has_more" to false), "total" to items.size)
    private fun job(kind: String, library: String) = add("/admin/jobs", obj("id" to "j${ids++}", "kind" to kind, "state" to "running", "library_name" to library, "created_at" to at(), "finished_at" to "", "terminal" to false, "cancelable" to true, "progress" to obj("current" to 0, "total" to 40)))

    /** Playback, tasks and jobs go on while the app looks. */
    private fun advance() {
        val seconds = (now().epochSecond - moved.epochSecond).coerceAtLeast(0)
        if (seconds == 0L) return
        moved = moved.plusSeconds(seconds)
        rows("/admin/sessions").objects().filter { !it.b("is_paused") }.forEach { it.put("position_seconds", (it.d("position_seconds") + seconds) % it.d("file_duration")) }
        rows("/admin/jobs").objects().filter { !it.b("terminal") }.forEach { j ->
            val p = j.o("progress"); p.put("current", minOf(p.i("total"), p.i("current") + seconds * 2))
            if (p.i("current") == p.i("total")) merge(j, obj("state" to "completed", "terminal" to true, "cancelable" to false, "finished_at" to at()))
        }
        rows("/admin/tasks").objects().filter { it.s("state") == "running" }.forEach { t ->
            t.put("progress", t.d("progress") + seconds * 8)
            if (t.d("progress") >= 100) finish(t, "completed")
        }
    }

    private fun finish(t: JSONObject, status: String) {
        val run = obj("started_at" to t.s("started_at"), "completed_at" to at(), "duration_ms" to 12_500, "status" to status, "error_message" to "")
        merge(t, obj("state" to "idle", "progress" to 0, "last_execution" to run)); t.put("history", JSONArray(listOf(run) + t.list("history")))
    }

    @Synchronized fun answer(method: String, address: String, body: JSONObject = JSONObject()): Reply {
        advance()
        val path = address.substringBefore('?')
        val query = address.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        // A copy, as over a network: what a page holds must not change under it.
        return Reply(200, JSONObject((special(method, path, query, body) ?: more(method, path, query, body) ?: plain(method, path, query, body)).toString()), "1")
    }

    private fun special(m: String, path: String, q: Map<String, String>, body: JSONObject): JSONObject? {
        val p = path.trim('/').split('/').map { URLDecoder.decode(it, "UTF-8") }
        val done = JSONObject()
        when (path) {
            "/system/identity" -> return obj("server_id" to "demo")
            "/account/me" -> return obj("username" to "demo")
            "/admin/server/status" -> return data.o("status")
            "/admin/server/restart" -> { merge(data.o("status"), obj("restart_required" to false, "restart_required_reasons" to emptyList<String>(), "started_at" to at())); return done }
            "/admin/system/build" -> return data.o("build")
            "/admin/system/resources" -> { data.o("resources").o("system").put("cpu_pct", 18 + now().epochSecond % 17); return data.o("resources") }
            "/admin/stats" -> return merge(data.o("stats"), obj("active_streams" to rows("/admin/sessions").length(), "total_users" to rows("/admin/users").length()))
            "/admin/requests/counts" -> return obj("needs_approval" to rows("/admin/requests").objects().count { it.s("view") == "needs_approval" })
            "/admin/request-settings" -> return if (m == "PUT") merge(data.o("request_settings"), body) else data.o("request_settings")
            "/admin/settings/effective" -> return data.o("settings")
            "/admin/settings/restart-keys" -> return obj("keys" to data.strings("restart_keys"), "prefixes" to emptyList<String>())
            "/admin/settings/sensitive-status" -> return obj("configured" to secrets.toList(), "managed_by_env" to emptyList<String>(), "managed_by_env_vars" to JSONObject())
            "/admin/settings" -> return if (m == "PUT") save(body.o("values")) else done
            "/admin/filesystem/browse" -> {
                val at = q["path"].orEmpty().trimEnd('/')
                return page(data.strings("folders").filter { it.substringBeforeLast('/') == at }.map { obj("name" to it.substringAfterLast('/'), "path" to it) }).put("parent", at.substringBeforeLast('/').ifEmpty { "/" })
            }
            "/scan" -> { row("/libraries", body.s("library_id")).let { it.put("last_scanned_at", at()); job("library_scan", it.s("name")) }; return done }
            "/scan/cancel" -> {
                val name = row("/libraries", body.s("library_id")).s("name")
                val running = rows("/admin/jobs").objects().filter { it.s("kind") == "library_scan" && !it.b("terminal") && it.s("library_name") == name }
                running.forEach(::cancel); return obj("cancelled" to running.size)
            }
            "/libraries/metadata-match-queue" -> return page(rows("/libraries").objects().map { obj("library_id" to it.s("id"), "pending_count" to 0) })
            "/admin/backups" -> {
                if (m == "GET") return merge(page(rows(path).objects()), data.o("backups"))
                data.o("backups").put("last_success_at", at())
                return add(path, obj("id" to "b${ids++}", "status" to "complete", "created_at" to at(), "kind" to "manual", "size_bytes" to 48_200_000, "silo_version" to "demo", "key_matches" to true))
            }
        }
        val id = p.getOrElse(2) { "" }; val what = p.getOrElse(3) { "" }
        when {
            path.startsWith("/libraries/") && p[1] != "unmatched-items" -> {
                val lib = row("/libraries", p[1]); val waiting = rows("/libraries/unmatched-items").objects().filter { it.s("library_id") == p[1] && !it.b("ignored") }
                return when (p.getOrElse(2) { "" }) {
                    "" -> { if (m != "DELETE") return null; drop("/libraries") { it === lib }; job("library_deletion", lib.s("name")) }
                    "metadata-match-queue" -> if (m == "GET") obj("pending_count" to 0, "parked_count" to waiting.size, "raw_files" to waiting.map { obj("file_path" to it.s("title") + ".mkv", "state" to "parked", "attempt_count" to 3, "last_error" to "No provider knows this title") }) else done
                    "providers" -> { if (m == "PUT") lib.put("levels", providers(body.list("levels"))); if (lib.has("levels")) obj("levels" to lib.list("levels")) else obj("levels" to listOf(obj("content_level" to "", "entries" to data.list("providers")))) }
                    "refresh-metadata" -> job("metadata_refresh", lib.s("name"))
                    "check-mount" -> obj("roots" to lib.strings("paths").map { obj("path" to it, "reachable" to true, "suspect_empty" to false) })
                    else -> gone()
                }
            }
            path.startsWith("/libraries/unmatched-items/") -> { row("/libraries/unmatched-items", p[2]).put("ignored", m == "PUT"); return done }
            path.startsWith("/admin/items/") -> {
                val item = row("/libraries/unmatched-items", id)
                return when (p.last()) {
                    "hints" -> obj("title" to item.s("title").replace(Regex("[._]|1080p|HD|s\\d+e\\d+"), " ").trim().replace(Regex(" +"), " "), "year" to item.i("year"))
                    "search" -> obj("candidates" to data.list("candidates").filter { c -> body.s("title").lowercase().split(' ').any { it.length > 2 && it in c.s("title").lowercase() } })
                    else -> { drop("/libraries/unmatched-items") { it === item }; done }
                }
            }
            path.startsWith("/admin/sessions/") -> {
                val s = row("/admin/sessions", id)
                when (what) { "pause" -> s.put("is_paused", true); "resume" -> s.put("is_paused", false); "stop", "terminate" -> drop("/admin/sessions") { it === s } }
                return done
            }
            path.startsWith("/admin/tasks/") -> {
                val t = row("/admin/tasks", id)
                when (what) {
                    "history" -> return page(t.list("history"))
                    "run" -> merge(t, obj("state" to "running", "progress" to 0, "started_at" to at()))
                    "cancel" -> finish(t, "cancelled")
                    "triggers" -> if (m == "PUT") t.put("triggers", body.getJSONArray("triggers"))
                }
                return t
            }
            path.startsWith("/admin/jobs/") -> { cancel(row("/admin/jobs", id)); return done }
            path.startsWith("/admin/users/") && what == "login-sessions" -> {
                val one = p.getOrElse(4) { "" }
                if (m == "DELETE") drop("/login-sessions") { it.s("user_id") == id && (one.isEmpty() || it.s("id") == one) }
                return page(rows("/login-sessions").objects().filter { it.s("user_id") == id })
            }
            what == "password-reset" -> return obj("delivery_status" to "not_requested", "reset_url" to "https://example.org/reset/demo", "expires_at" to at(60))
            path.startsWith("/admin/issues/") && what == "replies" -> { talk(row("/admin/issues", id), obj("author_name" to "demo", "body" to body.s("body"))); return done }
            path.startsWith("/admin/issues/") && m == "PATCH" -> { val i = row("/admin/issues", id); i.put("status", body.s("status")); talk(i, obj("author_name" to "demo", "status_to" to body.s("status"), "body" to body.s("note"))); return i }
            path.startsWith("/admin/requests/") -> {
                val r = row("/admin/requests", id)
                val (view, status) = when (what) { "approve", "retry" -> "in_progress" to "searching"; "decline" -> "done" to "declined"; else -> "done" to "cancelled" }
                return merge(r, obj("view" to view, "status" to status, "outcome_reason" to body.s("reason"), "last_error" to ""))
            }
            path.startsWith("/admin/nodes/") && what.isNotEmpty() -> { val n = row("/admin/nodes", id); if (what == "drain") merge(n, obj("drain_requested" to true, "drain_state" to "draining")) else if (what == "resume") n.put("drain_requested", false); return n }
            path == "/admin/plugins/installations" && m == "POST" -> {
                val c = row("/admin/plugins/catalog", body.s("plugin_id"))
                return add(path, obj("id" to "${ids++}", "plugin_id" to c.s("plugin_id"), "presentation" to c.o("presentation"), "version" to c.s("version"), "available_version" to c.s("version"), "enabled" to true, "update_policy" to "notify", "repository_name" to c.s("repository_name"), "runtime" to obj("state" to "stopped", "resident" to false)))
            }
            path.startsWith("/admin/plugins/installations/") -> {
                val x = row("/admin/plugins/installations", p[3])
                when (p.getOrElse(4) { "" }) {
                    "" -> return null
                    "update" -> x.put("version", x.s("available_version"))
                    "restart" -> x.put("runtime", obj("state" to "stopped", "resident" to false, "last_error" to ""))
                    "task-bindings" -> x.list("task_bindings").first { it.s("capability_id") == p[5] }.put("enabled", body.b("enabled"))
                    "config" -> {
                        if (p.size > 5) return obj("success" to true, "message" to "The simulated source answers.")
                        val old = x.list("global_configs").firstOrNull { it.s("key") == body.s("key") } ?: JSONObject()
                        val hidden = x.list("global_config_schema").first { it.s("key") == body.s("key") }.o("admin_form").list("fields").filter { it.b("secret") }.map { it.s("key") }
                        val given = body.o("value"); val have = (old.strings("configured_secrets") + hidden.filter { given.has(it) }).distinct(); hidden.forEach(given::remove)
                        x.put("global_configs", JSONArray(x.list("global_configs").filter { it !== old } + obj("key" to body.s("key"), "value" to given, "configured_secrets" to have)))
                    }
                }
                return x
            }
            m == "POST" && path == "/admin/api-keys" -> return JSONObject(add(path, obj("id" to "${ids++}", "label" to body.s("label"), "key_prefix" to "sa_demo", "username" to "demo", "last_used_at" to "")).toString()).put("key", "sa_demo_not_a_real_key")
            m == "POST" && path == "/admin/invitations" -> { add(path, merge(obj("id" to "${ids++}", "status" to "pending", "expires_at" to at(10_080), "invited_by_name" to "demo"), body)); return obj("claim_url" to "https://example.org/invitation/demo", "delivery_status" to "not_requested") }
            m == "POST" && path == "/admin/users" -> { body.remove("password"); return add(path, merge(merge(JSONObject(row(path, "2").toString()), obj("id" to "${ids++}", "last_active_at" to "", "created_at" to at())), body), false) }
            m == "POST" && path == "/libraries" -> return add(path, merge(merge(JSONObject(rows(path).getJSONObject(0).toString()), obj("id" to "${ids++}", "sort_order" to ids, "last_scanned_at" to "")), body), false)
        }
        return null
    }

    /** Insights, downloads, subtitles, collections, home rows, Autoscan and access groups. */
    private fun more(m: String, path: String, q: Map<String, String>, body: JSONObject): JSONObject? {
        val p = path.trim('/').split('/').map { URLDecoder.decode(it, "UTF-8") }; val done = JSONObject(); val last = p.last()
        fun order(all: List<JSONObject>, sort: String): JSONObject {
            if (m == "PUT") body.strings("ordered_ids").forEachIndexed { n, id -> all.firstOrNull { it.s("id") == id }?.put(sort, n) }
            return obj("ordered_ids" to all.sortedBy { it.i(sort) }.map { it.s("id") }, "has_more" to false)
        }
        when {
            path.startsWith("/admin/insights/") -> return insights(last, mapOf("7d" to 7, "30d" to 30, "90d" to 90, "1y" to 365)[q["range"]] ?: 365)
            path.startsWith("/admin/backups/") && last == "download-links" -> return obj("items" to listOf(obj("name" to "backup.tar", "size_bytes" to 40, "url" to "/demo/backup.tar", "expires_at" to at(10))))
            path.startsWith("/admin/downloads/preparations/") -> {
                val ids = body.strings("ids"); val some = rows("/admin/downloads/preparations").objects().filter { it.s("id") in ids }
                when (last) { "pause" -> some.forEach { it.put("state", "paused").remove("progress") }; "resume" -> some.forEach { it.put("state", "queued") }; "cancel" -> drop("/admin/downloads/preparations") { it.s("id") in ids } }
                return obj("results" to ids.map { obj("id" to it, "outcome" to "applied") })
            }
            path == "/admin/downloads/storage" -> return data.o("download_storage")
            path == "/admin/downloads/storage/files/delete" -> { val ids = body.strings("ids"); drop("/admin/downloads/storage/files") { it.s("id") in ids }; return obj("results" to ids.map { obj("id" to it, "outcome" to "deleted") }) }
            path.startsWith("/admin/downloads/storage/locations/") -> {
                val x = data.o("download_storage").list("locations")[0]
                if (p[p.size - 2] == "untracked") { val n = x.i("untracked_bytes"); merge(x, obj("untracked_files" to 0, "untracked_bytes" to 0)); return obj("bytes" to n) }
                val old = rows("/admin/downloads/storage/files").objects().filter { it.s("state") == "expired" }; drop("/admin/downloads/storage/files") { it in old }
                return obj("freed_bytes" to old.sumOf { it.i("bytes") })
            }
            path == "/admin/subtitles" -> return plain(m, path, q, body).also { it.put("provider_downloads", rows(path).objects().count { x -> x.s("provider") != "upload" }).put("uploads", rows(path).objects().count { x -> x.s("provider") == "upload" }) }
            path == "/admin/subtitle-jobs/history" -> return data.o("subtitle_history")
            path.startsWith("/admin/subtitle-jobs/") -> { drop("/admin/subtitle-jobs") { it.s("id") == p[2] }; return done }
            path == "/admin/subtitle-providers" -> return obj("providers" to data.list("subtitle_providers"))
            path.startsWith("/admin/subtitle-providers/") -> {
                val x = data.list("subtitle_providers").first { it.s("provider_name") == p[2] }
                if (last == "test") return obj("success" to true)
                if (m == "PUT") { x.put("enabled", body.b("enabled")); if (body.b("clear_credentials")) merge(x, obj("has_api_key" to false, "has_credentials" to false)) else if (body.s("api_key").isNotEmpty()) x.put("has_api_key", true) }
                return x
            }
            path == "/admin/autoscan/status" -> return merge(obj("accepted_scans" to 0, "active_scans" to 0, "running_scans" to 0, "latest_event_at" to rows("/admin/autoscan/events").getJSONObject(0).s("completed_at")), data.o("autoscan"))
            path == "/admin/autoscan/settings" -> return if (m == "PUT") merge(data.o("autoscan"), body) else data.o("autoscan")
            path == "/admin/autoscan/trigger" -> { rows("/admin/autoscan/sources").objects().filter { it.b("enabled") }.forEach { it.put("last_run_at", at()) }; return done }
            path == "/admin/autoscan/connections/test" -> return obj("ok" to true, "version" to "demo")
            path.startsWith("/admin/autoscan/sources/") && p.size > 4 -> {
                val x = row("/admin/autoscan/sources", p[3])
                if (p[4] == "rewrite-suggestions") return obj("proposed" to listOf(obj("from" to "/downloads/tv", "to" to "/media/series", "match_depth" to 1)))
                return merge(x, obj("webhook_configured" to true, "webhook_url" to "/hooks/autoscan/demo${ids++}"))
            }
            path == "/admin/access-groups" && m == "GET" -> { rows(path).objects().forEach { g -> g.put("member_count", rows("/admin/users").objects().count { it.s("access_group_id") == g.s("id") }) }; return null }
            path.startsWith("/admin/access-groups/") && m == "PUT" && body.b("is_default") -> { rows("/admin/access-groups").objects().forEach { it.put("is_default", false) }; return null }
            path.startsWith("/admin/access-groups/") && m == "DELETE" -> { val base = rows("/admin/access-groups").objects().first { it.b("is_default") }.s("id"); rows("/admin/users").objects().filter { it.s("access_group_id") == last }.forEach { it.put("access_group_id", base) }; return null }
            path == "/admin/collections" && m == "GET" -> return plain(m, path, q, body).put("groups", JSONArray())
            path == "/admin/collections" || path.startsWith("/admin/collections/import/") -> return add("/admin/collections", merge(obj("id" to "k${ids++}", "collection_type" to last.replace('-', '_'), "visibility" to "visible", "sort_order" to ids, "item_count" to 0), body), false).also { if (m == "POST" && last != "collections") it.put("last_sync_at", at()).put("last_sync_status", "completed") }
            path == "/admin/collections/templates" -> return obj("categories" to data.list("templates"))
            path == "/admin/collections/order" -> return order(rows("/admin/collections").objects().filter { it.s("library_id") == (q["library_id"] ?: body.s("library_id")) }, "sort_order")
            path.startsWith("/admin/collections/") && p.size > 3 -> {
                val c = row("/admin/collections", p[2]); val all = data.o("collection_items"); fun items() = all.list(c.s("id"))
                if (p[3] == "sync") { merge(c, obj("last_sync_at" to at(), "last_sync_status" to "completed")); return obj("items_added" to 0, "items_removed" to 0) }
                if (last == "order") { if (m == "PUT") all.put(c.s("id"), JSONArray(body.strings("ordered_ids").mapNotNull { id -> items().firstOrNull { it.s("media_item_id") == id } })); return obj("ordered_ids" to items().map { it.s("media_item_id") }, "has_more" to false) }
                if (m == "DELETE") all.put(c.s("id"), JSONArray(items().filter { it.s("media_item_id") != last }))
                if (m == "PATCH") body.list("add").map { it.s("content_id") }.filter { id -> items().none { it.s("media_item_id") == id } }.forEach { id -> all.put(c.s("id"), JSONArray(items() + obj("media_item_id" to id, "title" to row("/admin/metadata/items", id).s("title")))) }
                if (m != "GET") c.put("item_count", items().size)
                return page(items())
            }
            path == "/admin/sections/order" -> return order(rows("/admin/sections").objects().filter { it.s("scope") == (q["scope"] ?: "home") && (q["library_id"] == null || it.s("library_id") == q["library_id"]) }, "position")
            path == "/admin/sections" && m == "POST" -> return add(path, merge(obj("id" to "h${ids++}", "position" to ids, "featured" to false, "web_only" to false), body), false)
            path == "/sections/recipes" -> return obj("categories" to data.list("recipes"))
        }
        return null
    }

    /** Made-up numbers that look the same each time: more on weekends and in the evening. */
    private fun insights(what: String, days: Int): JSONObject {
        val today = now().atZone(java.time.ZoneOffset.UTC).toLocalDate(); val unit = if (days > 90) "month" else if (days > 30) "week" else "day"; val step = when (unit) { "month" -> 30; "week" -> 7; else -> 1 }
        val dates = (0 until days step step).map { today.minusDays(it.toLong()) }.reversed()
        val plays = dates.map { d -> (if (unit == "day") 5 + (if (d.dayOfWeek.value > 5) 6 else 0) else 6 * step) + (d.toEpochDay() * 7 % 5).toInt() }; val all = plays.sum()
        fun title(id: String, name: String, year: Int, n: Int) = obj("content_id" to id, "title" to name, "year" to year, "plays" to n * days / 30 + 1, "viewers" to 1 + n % 4, "watch_seconds" to (n * days / 30 + 1) * 3600, "completed_plays" to n * days / 60)
        fun top(vararg v: Pair<String, Int>, key: String = "key", count: String = "sessions") = v.map { obj(key to it.first, count to maxOf(1, it.second * days / 30)) }
        return when (what) {
            "activity" -> obj("bucket_unit" to unit, "buckets" to dates.zip(plays) { d, n -> obj("label_date" to d.toString(), "plays" to n, "transcode" to n / 5, "remux" to n / 4, "direct" to n - n / 5 - n / 4) },
                "heatmap" to (0..6).flatMap { d -> (0..23).map { h -> obj("day_of_week" to d, "hour" to h, "plays" to (if (h in 18..23) (h - 16) % 6 + 2 else if (h in 7..17 && (d == 0 || d == 6)) h % 3 + 1 else if (h in 7..9) 1 else 0)) } },
                "summary" to obj("plays" to all, "watch_seconds" to all * 3100, "unique_accounts" to 4, "peak_concurrent_streams" to 3, "peak_concurrent_at" to at(-1700), "completion_rate" to 0.71, "direct_plays" to plays.sumOf { it - it / 5 - it / 4 }, "remux_plays" to plays.sumOf { it / 4 }, "transcode_plays" to plays.sumOf { it / 5 }))
            "titles" -> obj("movies" to listOf(title("m1", "Big Buck Bunny", 2008, 21), title("m2", "Sintel", 2010, 16), title("m3", "Tears of Steel", 2012, 12), title("m7", "Sprite Fright", 2021, 7)), "shows" to listOf(title("t1", "Pioneer One", 2010, 34), title("t2", "Open Shorts", 2016, 19)),
                "libraries" to listOf(obj("name" to "Series", "plays" to 53 * days / 30 + 1, "viewers" to 4, "watch_seconds" to 95_000L * days / 30), obj("name" to "Movies", "plays" to 56 * days / 30 + 1, "viewers" to 4, "watch_seconds" to 190_000L * days / 30)), "least_finished" to listOf(obj("title" to "Elephants Dream", "year" to 2006, "plays" to 5, "completed_plays" to 1)))
            "people" -> obj("accounts" to listOf("sam" to 46, "kim" to 31, "demo" to 22, "alex" to 9).map { (n, v) -> obj("username" to n, "plays" to v * days / 30 + 1, "watch_seconds" to (v * days / 30 + 1) * 3000, "direct_rate" to 0.9 - v / 200.0, "completion_rate" to 0.7, "last_seen_at" to at(-v * 9L), "top_client" to if (v > 40) "Silo for TV" else "Silo for Android") })
            "library" -> obj("summary" to obj("titles" to 1284, "played_titles" to minOf(900, 70 + days * 2), "never_started" to 512, "added_titles" to days / 2 + 3, "added_played" to days / 4 + 1, "median_days_to_first_play" to 2.5),
                "libraries" to listOf(obj("name" to "Movies", "titles" to 640, "played_titles" to minOf(400, 40 + days)), obj("name" to "Series", "titles" to 210, "played_titles" to minOf(150, 20 + days))),
                "genres" to top("Animation" to 40, "Science fiction" to 28, "Comedy" to 22, "Drama" to 15, "Documentary" to 8, count = "plays"), "decades" to top("2020s" to 35, "2010s" to 52, "2000s" to 26, count = "plays"),
                "recently_added_unplayed" to listOf(obj("title" to "Charge", "year" to 2022, "library_name" to "Movies", "added_at" to at(-3000)), obj("title" to "Spring", "year" to 2019, "library_name" to "Movies", "added_at" to at(-9000))))
            "devices" -> obj("summary" to obj("total_sessions" to all, "direct_sessions" to all * 6 / 10, "remux_sessions" to all * 2 / 10, "transcode_sessions" to all - all * 6 / 10 - all * 2 / 10, "hw_transcode_sessions" to all / 6),
                "matrix" to listOf(Triple("Silo for TV", "android_tv", 0.82), Triple("Silo for Android", "android", 0.74), Triple("Silo web", "web", 0.41)).mapIndexed { n, (c, f, r) -> obj("client_name" to c, "device_platform" to f, "direct_rate" to r, "total_sessions" to all / (n + 2) + 1) },
                "adaptation_reasons" to top("video_codec_unsupported" to 14, "bandwidth_limit" to 9, "audio_codec_unsupported" to 7, "quality_selected" to 4, key = "reason"), "delivered_resolutions" to top("1080p" to 70, "2160p" to 25, "720p" to 18))
            "bandwidth" -> (today.toEpochDay() - days + 1..today.toEpochDay()).map { d -> java.time.LocalDate.ofEpochDay(d) }.map { d -> val n = 5 + (if (d.dayOfWeek.value > 5) 6 else 0) + d.toEpochDay() * 7 % 5; obj("date" to d.toString(), "egress_bytes" to n * 2_400_000_000, "peak_egress_kbps" to 14_000 + n * 2_300) }.let { pts ->
                val sum = pts.sumOf { it.i("egress_bytes") }
                obj("points" to pts, "has_remote_nodes" to true, "sources" to listOf(obj("name" to "This server", "egress_bytes" to sum * 7 / 10), obj("name" to "attic", "egress_bytes" to sum * 3 / 10)),
                    "summary" to obj("total_egress_bytes" to sum, "avg_daily_bytes" to sum / days, "peak_egress_kbps" to pts.maxOf { it.i("peak_egress_kbps") }, "peak_egress_at" to at(-2900), "download_egress_bytes" to sum / 12, "local_sessions" to all * 7 / 10, "remote_sessions" to all * 3 / 10))
            }
            "problems" -> obj("totals" to obj("failed_starts" to 2, "ended_before_picture" to 1, "heavy_buffering" to 3, "refused_starts" to obj("fault" to 0, "not_supported" to 1, "policy" to 1)),
                "groups" to listOf(obj("key" to "Silo web", "sessions" to 24, "failed_starts" to 2, "heavy_buffering" to 2), obj("key" to "Silo for Android", "sessions" to 40, "heavy_buffering" to 1, "ended_before_picture" to 1)),
                "problems" to listOf(obj("kind" to "heavy_buffering", "title" to "Tears of Steel", "user_name" to "kim", "client_name" to "Silo web", "device_model" to "Firefox", "ended_at" to at(-800), "stall_count" to 6, "stall_total_ms" to 41_000), obj("kind" to "failed_start", "series_title" to "Pioneer One", "season_number" to 1, "episode_number" to 3, "user_name" to "sam", "client_name" to "Silo web", "device_model" to "Chrome", "ended_at" to at(-3100))),
                "refusals" to listOf(obj("kind" to "policy", "reason" to "policy", "title" to "Sintel", "user_name" to "alex", "client_name" to "Silo for Android", "count" to 2, "last_at" to at(-5000))))
            "ai" -> obj("summary" to obj("requests" to 9 * days, "input_tokens" to 21_000L * days, "output_tokens" to 7_500L * days, "audio_seconds" to 600L * days),
                "points" to (days - 1 downTo 0).map { val d = today.minusDays(it.toLong()); val n = 1 + (d.toEpochDay() % 4); obj("date" to d.toString(), "input_tokens" to 9_000 * n, "output_tokens" to 3_200 * n) },
                "features" to listOf(obj("feature" to "subtitle_translation", "total_tokens" to 19_000L * days, "requests" to 5 * days), obj("feature" to "metadata_translation", "total_tokens" to 9_500L * days, "requests" to 4 * days)), "models" to listOf(obj("model" to "demo-model", "provider_name" to "Demo provider", "total_tokens" to 28_500L * days)))
            else -> gone()
        }
    }

    private fun cancel(j: JSONObject) { merge(j, obj("state" to "cancelled", "terminal" to true, "cancelable" to false, "finished_at" to at())) }
    private fun talk(i: JSONObject, line: JSONObject) { i.put("activity", JSONArray(i.list("activity") + line.put("created_at", at()))); i.put("updated_at", at()) }

    /** The app sends only the order and the switches back; the names are looked up again. */
    private fun providers(levels: List<JSONObject>) = JSONArray(levels.map { l -> obj("content_level" to l.s("content_level"), "entries" to l.list("entries").map { e -> merge(JSONObject(data.list("providers").first { it.s("plugin_installation_id") == e.s("plugin_installation_id") }.toString()), e) }) })

    private fun save(values: JSONObject): JSONObject {
        val restart = values.keys().asSequence().filter { it in data.strings("restart_keys") }.toList()
        for (k in values.keys()) if (data.o("settings").has(k)) data.o("settings").put(k, values.s(k)) else if (values.s(k).isEmpty()) secrets -= k else secrets += k
        if (restart.isNotEmpty()) merge(data.o("status"), obj("restart_required" to true, "restart_required_reasons" to restart))
        return obj("restart_required" to restart.isNotEmpty())
    }

    /** What works the same for every list: reading, adding, changing and removing. */
    private fun plain(m: String, path: String, q: Map<String, String>, body: JSONObject): JSONObject {
        if (lists.has(path)) {
            if (m == "POST") return add(path, merge(obj("id" to "${ids++}", "enabled" to true), body), false)
            val words = (q["q"] ?: q["search"]).orEmpty().lowercase()
            return page(rows(path).objects().filter { o ->
                (words.isEmpty() || words in o.toString().lowercase()) &&
                    (path != "/admin/downloads/storage/files" || q["state"] == null || o.s("state") == q["state"]) &&
                    (q["library_id"] == null || !path.startsWith("/admin/") || q["library_id"] == o.s("library_id") || q["library_id"] in o.strings("library_ids")) &&
                    (path != "/admin/sections" || q["scope"] == null || q["scope"] == o.s("scope")) &&
                    listOf("level", "method", "view", "status").all { k -> q[k] == null || o.s(k) == q[k] } &&
                    (path != "/libraries/unmatched-items" || o.b("ignored") == (q["ignored"] == "true"))
            })
        }
        val list = path.substringBeforeLast('/'); if (!lists.has(list)) throw ApiError(404, "The demo cannot do this.")
        val o = row(list, URLDecoder.decode(path.substringAfterLast('/'), "UTF-8"))
        if (m == "DELETE") drop(list) { it === o } else if (m != "GET") merge(o, body)
        return o
    }

    companion object {
        private val shared by lazy { Demo(Demo::class.java.getResource("/demo.json")!!.readText()) }
        suspend fun reply(method: String, path: String, body: JSONObject?): Reply { delay(120); return shared.answer(method, path, JSONObject((body ?: JSONObject()).toString())) }
    }
}
