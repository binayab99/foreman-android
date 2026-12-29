package lan.home.foreman

import lan.home.foreman.ui.problemWith
import lan.home.foreman.ui.scaleDown
import lan.home.foreman.ui.scaleUp
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant

class LogicTest {
    @Test fun addresses() {
        assertEquals("http://192.168.1.5:7777", cleanServer(" 192.168.1.5:7777/admin/ "))
        assertEquals("https://silo.example.org", cleanServer("https://silo.example.org/"))
        assertEquals("https://h.example", cleanServer("https://user:pw@h.example/x"))
        for (bad in listOf("", "ftp://x", "http://", "a b")) assertThrows(bad, IllegalArgumentException::class.java) { cleanServer(bad) }
    }
    @Test fun nulls() {
        val j = JSONObject("""{"a":null,"n":3,"l":[{"x":1}]}""")
        assertEquals("", j.s("a")); assertEquals("", j.s("zz")); assertEquals(0, j.i("a")); assertFalse(j.b("a")); assertEquals(1, j.list("l").size)
        assertTrue(obj("k" to null).isNull("k") && obj("k" to null).has("k"))
    }
    @Test fun limits() {
        assertEquals("50000000000", scaleUp("50", 1e9)); assertEquals("50", scaleDown("50000000000", 1e9)); assertEquals("0", scaleUp("0", 1e9)); assertEquals("1.5", scaleDown("1500000000", 1e9))
    }
    @Test fun checks() {
        assertNull(problemWith("duration", "1h30m")); assertNotNull(problemWith("duration", "soon")); assertNotNull(problemWith("number", "x")); assertNull(problemWith("number", ""))
    }
    @Test fun ages() {
        val now = Instant.parse("2026-01-10T12:00:00Z")
        assertEquals("5 min ago", ago("2026-01-10T11:55:00Z", now)); assertEquals("in 2 h", ago("2026-01-10T14:00:00Z", now)); assertEquals("", ago("", now))
    }
    @Test fun problems() {
        assertEquals("Bad\nemail · is taken", Api.problem(422, """{"title":"T","detail":"Bad","errors":[{"location":"body.email","message":"is taken"}]}"""))
        assertEquals("The server answered with error 502.", Api.problem(502, "<html>"))
    }
    @Test fun catalogue() {
        val keys = JSONArray(File("src/main/assets/settings.json").readText()).objects().flatMap { p -> p.list("groups").flatMap { it.list("fields") } }
        assertTrue(keys.size > 200); assertEquals(keys.size, keys.map { it.s("key") }.toSet().size)
        val known = setOf("text", "number", "decimal", "toggle", "select", "limit", "secret", "duration")
        keys.forEach { assertTrue(it.s("key"), it.s("type") in known && it.s("label").isNotBlank()); if (it.s("type") == "select") assertNotNull(it.s("key"), it.optJSONArray("options")) }
    }

    @Test fun auditShowsChangesOnly() {
        assertTrue(lan.home.foreman.ui.isChange("PUT", "/api/v2/libraries/4/providers"))
        assertTrue(lan.home.foreman.ui.isChange("DELETE", "/api/v2/admin/api-keys/3"))
        for ((m, p) in listOf("GET" to "/api/v2/admin/stats", "DELETE" to "/api/v2/playback/1", "POST" to "/api/v2/admin/items/1/match/search")) assertFalse(lan.home.foreman.ui.isChange(m, p))
    }

    @Test fun statedRangesAreKept() {
        val d = "Applies to seek previews (160–640 px)."
        assertNull(lan.home.foreman.ui.outOfRange(d, "320")); assertNotNull(lan.home.foreman.ui.outOfRange(d, "9999"))
        assertNotNull(lan.home.foreman.ui.outOfRange("Between 60 and 600.", "10")); assertNull(lan.home.foreman.ui.outOfRange("Free text", "9999"))
    }
}
