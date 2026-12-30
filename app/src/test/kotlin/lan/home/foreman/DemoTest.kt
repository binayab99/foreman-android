package lan.home.foreman

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant

class DemoTest {
    private var time = Instant.parse("2026-01-10T12:00:00Z")
    private val demo = Demo(File("src/main/resources/demo.json").readText()) { time }
    private fun get(p: String) = demo.answer("GET", p).json
    private fun send(m: String, p: String, vararg b: Pair<String, Any?>) = demo.answer(m, p, obj(*b)).json
    private fun ids(p: String) = get(p).list().map { it.s("id") }

    @Test fun everyPageHasSomething() {
        for (p in listOf("/libraries", "/admin/users?limit=100", "/admin/plugins/installations", "/admin/plugins/catalog", "/admin/plugins/repositories", "/admin/tasks", "/admin/nodes", "/admin/jobs?limit=50", "/admin/logs/app?limit=100&level=warn", "/admin/logs/audit?limit=100&method=PUT", "/admin/api-keys", "/admin/invitations", "/admin/invite-codes", "/admin/requests?limit=30&view=needs_approval", "/admin/issues?limit=50&status=open", "/admin/devices?limit=50", "/admin/sessions?limit=100", "/admin/playback-history?limit=50", "/libraries/unmatched-items?limit=50", "/admin/backups", "/admin/filesystem/browse?limit=200&path=%2F", "/admin/users/2/login-sessions", "/admin/tasks/scan/history?limit=20"))
            assertTrue(p, get(p).list().isNotEmpty())
        assertEquals("2026-01-10T11:59:00Z", get("/admin/users/1").s("last_active_at"))
        for (p in listOf("/admin/server/status", "/admin/system/resources", "/admin/system/build", "/admin/stats", "/admin/request-settings", "/libraries/1/providers", "/libraries/1/metadata-match-queue?limit=1", "/admin/issues/i1", "/system/identity")) assertTrue(p, get(p).length() > 0)
    }

    @Test fun everySettingIsThere() {
        val have = get("/admin/settings/effective")
        val fields = JSONArray(File("src/main/assets/settings.json").readText()).objects().flatMap { p -> p.list("groups").flatMap { it.list("fields") } }
        for (f in fields) if (f.s("type") != "secret") {
            assertTrue(f.s("key"), have.has(f.s("key")))
            assertNull(f.s("key"), lan.home.foreman.ui.problemWith(f.s("type"), have.s(f.s("key"))))
            assertNull(f.s("key"), lan.home.foreman.ui.outOfRange(f.s("desc"), have.s(f.s("key"))))
        } else assertFalse(have.has(f.s("key")))
        assertTrue(send("PUT", "/admin/settings", "values" to obj("playback.hw_accel" to "none", "mdblist.api_key" to "x")).b("restart_required"))
        assertEquals("none", get("/admin/settings/effective").s("playback.hw_accel")); assertFalse(get("/admin/settings/effective").has("mdblist.api_key"))
        assertEquals(listOf("mdblist.api_key"), get("/admin/settings/sensitive-status").strings("configured"))
        assertTrue(get("/admin/server/status").b("restart_required")); send("POST", "/admin/server/restart"); assertFalse(get("/admin/server/status").b("restart_required"))
    }

    @Test fun changesStay() {
        send("PATCH", "/libraries/1", "name" to "Films"); assertEquals("Films", get("/libraries").list().first().s("name"))
        send("POST", "/libraries", "name" to "Docs", "type" to "movies", "paths" to listOf("/media/documentaries")); assertEquals(5, ids("/libraries").distinct().size)
        send("DELETE", "/libraries/1"); assertFalse("1" in ids("/libraries"))
        send("PUT", "/admin/users/2", "max_streams" to 3, "download_allowed" to null); assertEquals(3, get("/admin/users/2").i("max_streams"))
        assertEquals("", send("POST", "/admin/users", "username" to "new", "password" to "secret").s("password")); assertEquals(5, ids("/admin/users").distinct().size)
        send("DELETE", "/admin/users/2/login-sessions/ls2"); assertEquals(1, get("/admin/users/2/login-sessions").list().size)
        send("POST", "/admin/requests/r1/approve"); assertTrue("r1" in ids("/admin/requests?view=in_progress")); assertEquals(1, get("/admin/requests/counts").i("needs_approval"))
        send("PATCH", "/admin/issues/i1", "status" to "resolved", "note" to "Done"); assertTrue("i1" in ids("/admin/issues?status=resolved")); assertEquals(1, get("/admin/issues/i1").list("activity").size)
        send("PUT", "/libraries/unmatched-items/u3/ignore"); assertEquals(3, get("/libraries/unmatched-items?limit=1").i("total")); assertEquals(1, get("/libraries/unmatched-items?ignored=true").list().size)
        send("POST", "/admin/plugins/installations", "plugin_id" to "demo.lyrics"); assertEquals(4, ids("/admin/plugins/installations").size)
        send("POST", "/admin/plugins/installations/1/update"); assertFalse(lan.home.foreman.ui.hasUpdate(get("/admin/plugins/installations").list().first { it.s("id") == "1" }))
        send("PUT", "/admin/plugins/installations/1/config", "key" to "main", "value" to obj("api_key" to "k", "language" to "de"))
        get("/admin/plugins/installations").list().first { it.s("id") == "1" }.list("global_configs").single().let { assertEquals("de", it.o("value").s("language")); assertFalse(it.o("value").has("api_key")); assertEquals(listOf("api_key"), it.strings("configured_secrets")) }
        send("PUT", "/libraries/2/providers", "levels" to listOf(obj("content_level" to "", "entries" to listOf(obj("plugin_installation_id" to "2", "enabled" to false))))); assertEquals("Series index", get("/libraries/2/providers").list("levels").single().list("entries").single().s("provider_slug"))
        send("POST", "/admin/sessions/s1/pause"); assertTrue(get("/admin/sessions").list().first { it.s("session_id") == "s1" }.b("is_paused")); send("POST", "/admin/sessions/s1/terminate"); assertEquals(1, get("/admin/stats").i("active_streams"))
    }

    @Test fun matching() {
        val hint = get("/admin/items/u1/match/hints?library_id=1").s("title"); assertEquals("sprite fright", hint)
        assertEquals("Sprite Fright", send("POST", "/admin/items/u1/match/search", "title" to hint).list("candidates").single().s("title"))
        send("POST", "/admin/items/u1/match/apply"); assertThrows(ApiError::class.java) { get("/admin/items/u1/match/hints") }
    }

    @Test fun workGoesOn() {
        send("POST", "/admin/tasks/scan/run"); send("POST", "/scan", "library_id" to "2")
        time = time.plusSeconds(5); assertEquals("running", get("/admin/tasks").list().first().s("state")); assertEquals(315.0, get("/admin/sessions").list().first().d("position_seconds"), 0.1)
        time = time.plusSeconds(20); assertEquals("idle", get("/admin/tasks").list().first().s("state")); assertEquals(2, get("/admin/tasks/scan/history").list().size); assertEquals("completed", get("/admin/jobs").list().first().s("state"))
    }

    @Test fun signingIn() {
        assertTrue(opensDemo("demo", "demo", "demo")); assertTrue(opensDemo("", "Demo ", "demo"))
        assertFalse(opensDemo("https://silo.example.org", "demo", "demo")); assertFalse(opensDemo("demo", "demo", "")); assertFalse(opensDemo("demo", "admin", "demo"))
    }

    /** What a page holds stays as it was read. */
    @Test fun copies() { val a = get("/libraries").list().first(); send("PATCH", "/libraries/1", "name" to "X"); assertEquals("Movies", a.s("name")) }
}
