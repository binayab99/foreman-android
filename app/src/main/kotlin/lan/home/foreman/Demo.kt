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
        return Reply(200, JSONObject((special(method, path, query, body) ?: plain(method, path, query, body)).toString()), "1")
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
