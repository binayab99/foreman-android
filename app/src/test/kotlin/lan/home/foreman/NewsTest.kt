package lan.home.foreman

import lan.home.foreman.ui.areas
import org.junit.Assert.*
import org.junit.Test

class NewsTest {
    private fun look(plugins: Map<String, String>? = emptyMap(), requests: Map<String, String>? = emptyMap(), tasks: Map<String, String>? = emptyMap()) = Look(1, false, plugins, tasks, emptyMap(), requests, emptyMap())

    @Test fun firstLookIsQuiet() {
        val (state, news) = compare(null, look(plugins = mapOf("1" to "A"), requests = mapOf("r" to "Sintel")), true, "t")
        assertTrue(news.isEmpty()); assertTrue(state.b("up")); assertEquals(1, state.i("requests"))
    }

    @Test fun onlyWhatIsNew() {
        var state = compare(null, look(requests = mapOf("1" to "Sintel")), true, "t").first
        compare(state, look(requests = mapOf("1" to "Sintel", "2" to "Spring")), true, "t").let { (s, n) -> state = s; assertEquals("Spring", n.single().text); assertEquals("New request", n.single().title); assertEquals("requests", n.single().route) }
        assertTrue(compare(state, look(requests = mapOf("1" to "Sintel", "2" to "Spring")), true, "t").second.isEmpty())
        assertEquals("2 new requests", compare(state, look(requests = mapOf("3" to "A", "4" to "B")), true, "t").second.single().title)
        // A part the server did not answer keeps what was known, so it is not told again.
        val gap = compare(state, look(requests = null), true, "t").first
        assertTrue(compare(gap, look(requests = mapOf("1" to "Sintel", "2" to "Spring")), true, "t").second.isEmpty())
        // What failed, worked and failed again is news again.
        val broken = compare(state, look(plugins = mapOf("p" to "P")), true, "t"); assertEquals("plugins", broken.second.single().kind)
        assertEquals("plugins", compare(compare(broken.first, look(), true, "t").first, look(plugins = mapOf("p" to "P")), true, "t").second.single().kind)
    }

    @Test fun downAfterTwoMisses() {
        var state = compare(null, look(), true, "t").first
        compare(state, null, true, "t").let { (s, n) -> state = s; assertTrue(n.isEmpty()) }
        compare(state, null, true, "t").let { (s, n) -> state = s; assertEquals("Not reachable", n.single().title) }
        compare(state, null, true, "t").let { (s, n) -> state = s; assertTrue(n.isEmpty()) }
        assertEquals("Reachable again", compare(state, look(), true, "t").second.single().title)
        var away = compare(null, look(), true, "t").first
        repeat(3) { compare(away, null, false, "t").let { (s, n) -> away = s; assertTrue(n.isEmpty()) } }
        assertTrue(compare(away, look(), true, "t").second.isEmpty())
    }

    @Test fun networks() {
        fun ip(s: String) = s.split('.').map { it.toInt().toByte() }.toByteArray()
        assertTrue(inside(ip("192.168.1.5"), ip("192.168.1.0"), 24)); assertFalse(inside(ip("192.168.2.5"), ip("192.168.1.0"), 24))
        assertTrue(inside(ip("10.9.1.1"), ip("10.0.0.0"), 8)); assertFalse(inside(ip("10.9.1.1"), ip("0.0.0.0"), 0)); assertFalse(inside(ip("10.9.1.1"), ByteArray(16), 64))
    }

    /** Every notification opens a page the app accepts from outside. */
    @Test fun routes() { val known = areas.flatMap { it.second }.map { it.route }; for (r in listOf("server", "plugins", "tasks", "backups", "requests", "issues", "live", "libraries")) assertTrue(r, r in known) }

    @Test fun locking() { assertTrue(locksAfter(true, 60, 60_000)); assertFalse(locksAfter(true, 60, 59_000)); assertTrue(locksAfter(true, 0, 0)); assertFalse(locksAfter(false, 0, 99_000)) }

    @Test fun shades() {
        assertEquals(Shade.Dark, Shade.of("dark", false)); assertEquals(Shade.Light, Shade.of("light", false)); assertEquals(Shade.Auto, Shade.of("", false))
        assertEquals(Shade.Walldark, Shade.of("dark", true)); assertEquals(Shade.Walllight, Shade.of("light", true)); assertEquals(Shade.Wallauto, Shade.of("", true))
        for (f in listOf<(Shade) -> Int>({ it.style }, { it.bg }, { it.cell }, { it.text }, { it.quiet }, { it.mint }, { it.off })) assertEquals(6, Shade.entries.map(f).toSet().size)
    }

    @Test fun widgetLine() {
        val s = Saved("1", "", "demo", Addresses.of(DEMO_SERVER, "demo"), demoSession())
        assertEquals("Running", Widget.line(s, obj("up" to true)).second); assertEquals("Restart needed", Widget.line(s, obj("up" to true, "restart" to true)).second)
        assertEquals("Not reachable from here", Widget.line(s, obj("up" to false, "fair" to false)).second); assertEquals("Not reachable", Widget.line(s, obj("up" to false, "fair" to true)).second); assertEquals("Signed out", Widget.line(s.copy(session = null), null).second)
    }
}
