package lan.home.foreman

import lan.home.foreman.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SearchTest {
    private val icon = androidx.compose.ui.graphics.vector.ImageVector.Builder("x", androidx.compose.ui.unit.Dp(1f), androidx.compose.ui.unit.Dp(1f), 1f, 1f).build()
    private val catalog = JSONArray(File("src/main/assets/settings.json").readText()).objects().map { p ->
        SettingPage(p.s("id"), p.s("title"), p.s("subtitle"), icon, androidx.compose.ui.graphics.Color.Red, p.list("groups").map { g ->
            SettingGroup(g.s("title"), null, g.list("fields").map { f ->
                SettingField(f.s("key"), f.s("label"), f.s("type"), f.s("desc"), f.s("unit"), 1.0, f.optJSONArray("options")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).run { getString(0) to getString(1) } } }.orEmpty(), f.b("adv"))
            })
        })
    }
    private val all = catalog.flatMap { p -> p.groups.flatMap { g -> g.fields.map { Triple(p, g, it) } } }
    private fun hits(q: String, vararg t: String) = Query(q).hits(Hay(*t))

    @Test fun spelling() {
        assertTrue(hits("wifi", "Use Wi-Fi")); assertTrue(hits("sign-in", "Sign in")); assertTrue(hits("login", "Sign-in")); assertTrue(hits("libraries", "Library folder"))
        assertTrue(hits("library", "Libraries")); assertTrue(hits("transcode", "Transcoding")); assertTrue(hits("café", "Cafe")); assertTrue(hits("  Reset   LINK ", "Make a reset link"))
        assertTrue(hits("ai", "AI features")); assertFalse(hits("ai", "Email")); assertFalse(hits("backup zebra", "Backup")); assertTrue(Query(" - ").isEmpty)
    }

    /** Every setting is found by its own name, its key, and its name with its page. */
    @Test fun everySetting() {
        val index = Index.fields(catalog, null)
        for ((p, g, f) in all) for (q in listOf(f.label, f.key, p.title + " " + f.label, g.title + " " + f.label))
            assertTrue("$q -> ${f.key}", index.find(Query(q)).any { f.key in it.args })
        assertTrue(index.find(Query("e")).size > 40)
    }

    @Test fun nameComesFirst() {
        for ((_, _, f) in all) { val r = Index.fields(catalog, null).find(Query(f.label)); assertTrue(f.label, Query(f.label).hits(Hay(r.first().title))) }
    }

    @Test fun otherSettingsAndMissingOnes() {
        val key = all.first { it.third.type == "toggle" }.third.key
        val st = Settings(JSONObject().put("odd.new_thing", "true").put(key, "true"), null, emptySet(), emptyMap(), emptySet(), emptyList())
        val index = Index.fields(catalog, st)
        assertEquals("rawsettings", index.find(Query("new thing")).first().route)
        val gone = all.first { it.third.type == "toggle" && !onServer(it.third, st) }.third
        assertTrue(index.find(Query(gone.key)).none { gone.key in it.args })
    }

    @Test fun partsAndNames() {
        val parts = Index.parts()
        for (s in spots) assertTrue(s.title, parts.find(Query(s.title)).any { it.title == s.title })
        for ((t, _) in webAreas) assertTrue(t, parts.find(Query(t)).any { it.url && it.title == t })
        for (q in listOf("add library", "reset password", "new user", "trickplay", "live tv", "about", "delete library", "reboot")) assertTrue(q, parts.find(Query(q)).isNotEmpty())
        val t = Things(null, listOf(obj("id" to "1", "name" to "Concerts")), listOf(obj("id" to "2", "username" to "sam", "email" to "sam@example.org")),
            listOf(JSONObject("""{"id":"3","plugin_id":"x.y","global_config_schema":[{"key":"api_token","title":"","description":"Secret"}]}""")), listOf(obj("key" to "scan", "name" to "Nightly look")), emptyList(), false)
        val names = Index.things(t)
        for ((q, route) in listOf("concerts" to "library", "sam@example.org" to "user", "x.y" to "plugin", "api token" to "pluginconfig", "nightly" to "task")) assertEquals(q, route, names.find(Query(q)).first().route)
    }

    /** A page name here that [Screen] does not know would open About. */
    @Test fun routesExist() {
        val code = File("src/main/kotlin/lan/home/foreman/ui/Home.kt").readText()
        for (r in spots.map { it.route } - "about") assertTrue(r, "\"$r\" ->" in code)
    }
}
