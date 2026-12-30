package lan.home.foreman

import lan.home.foreman.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant

class TrTest {
    private val dictionaries = languages.map { it.first }.filter { it != "en" }.associateWith { Tr.read(File("src/main/assets/lang/$it.json").readText()) }
    private fun missing(texts: Collection<String>) { for ((l, d) in dictionaries) assertEquals(l, emptyList<String>(), texts.filter { it.isNotBlank() && it !in d }.distinct()) }

    @Test fun samePlaceholders() {
        val keys = dictionaries.values.first().keys
        for ((l, d) in dictionaries) {
            assertEquals(l, keys, d.keys)
            for ((k, v) in d) { assertEquals("$l: $k", Words.slot.findAll(k).map { it.value }.sorted().toList(), Words.slot.findAll(v).map { it.value }.sorted().toList()); assertTrue("$l: $k", v.isNotBlank()) }
        }
    }

    @Test fun pagesAndSearch() = missing(areas.flatMap { (head, list) -> list.flatMap { listOf(it.title, it.subtitle) } + head } + spots.flatMap { listOf(it.title, it.page) } + webAreas.map { it.first } + newsKinds.map { it.second })

    /** A library called "Series" keeps its name in the search, while what it is gets translated. */
    @Test fun namesInTheSearch() {
        val w = Words(dictionaries.getValue("es"))
        val found = Index.things(Things(null, listOf(JSONObject("""{"id":"1","name":"Series"}""")), emptyList(), emptyList(), emptyList(), emptyList(), false)).find(Query("series")).single()
        assertEquals("Series", w.of(found.title)); assertEquals("Biblioteca", w.of(found.detail))
    }

    @Test fun settings() {
        val found = mutableListOf<String>()
        fun JSONArray.each(f: (org.json.JSONObject) -> Unit) = (0 until length()).forEach { f(getJSONObject(it)) }
        JSONArray(File("src/main/assets/settings.json").readText()).each { p ->
            found += p.s("title"); found += p.s("subtitle")
            p.getJSONArray("groups").each { g -> found += g.s("title"); found += g.s("footer"); g.getJSONArray("fields").each { f ->
                found += f.s("label"); found += f.s("desc"); f.optJSONArray("options")?.let { o -> (0 until o.length()).forEach { found += o.getJSONArray(it).getString(1) } }
            } }
        }
        assertTrue(found.size > 400)
        missing(found.filter { it.any(Char::isLetter) && "://" !in it })
    }

    /** Every sentence written in the code of the pages has a translation. */
    @Test fun textsInTheCode() {
        val skip = setOf("Foreman", "TMDB", "All other settings raw advanced", "Sign out logout account", "MMM yyyy", "Default (", "Reset Playback Overrides") // Names, search words, a date, a part of a text, and one from a comment or default nobody sees.
        val texts = (File("src/main/kotlin/lan/home/foreman/ui").walk().filter { it.extension == "kt" } + listOf("App", "Watch", "Widget", "Lock").map { File("src/main/kotlin/lan/home/foreman/$it.kt") })
            .flatMap { f -> f.readLines().filter { "@Suppress" !in it }.flatMap { l -> Regex("\"([A-Z][^\"\\\\$%]*[a-z][^\"\\\\$%]*)\"").findAll(l.replace(Regex("\\\$\\{[^}]*\\}"), "\\$")).map { it.groupValues[1] } } }
            .filter { it !in skip && !it.endsWith(" ") && !it.startsWith("Spot") }.toList()
        assertTrue(texts.size > 600)
        missing(texts)
    }

    @Test fun composed() {
        val de = Words(dictionaries.getValue("de")); val fr = Words(dictionaries.getValue("fr")); val es = Words(dictionaries.getValue("es"))
        val now = Instant.parse("2026-06-10T12:00:00Z")
        assertEquals("Läuft, gestartet vor 5 Min.", de.of("Running, started " + ago("2026-06-10T11:55:00Z", now)))
        assertEquals("dans 3 j", fr.of(ago("2026-06-13T12:00:00Z", now)))
        assertEquals("visto por última vez hace 2 h", es.of("last seen " + ago("2026-06-10T10:00:00Z", now)))
        assertEquals("1 Wiedergabe · 45 % direkt", de.of(dots(count(1, "play"), "45 % direct")))
        assertEquals("¿Eliminar Movies?", es.of("Delete Movies?")); assertEquals("Eliminar Movies", es.of("Delete Movies"))
        assertEquals("Standard (kein Limit)", de.of("Default (no limit)"))
        assertEquals("Alle 6 Std.", de.of("Every 6 h")); assertEquals("Every Friend", de.of("Every Friend"))
        assertEquals("3 von 12", de.of("3 of 12")); assertEquals("1,2 GB von 4 TB", de.of("1,2 GB of 4 TB"))
        assertEquals("Some film", fr.of("Some film"))
        assertEquals("Filme", de.of("Movies")); assertEquals("Movies", de.of(asIs("Movies"))); assertEquals("Movies · vor 5 Min.", de.of(dots(asIs("Movies"), "5 min ago"))); assertEquals("Movies", tr(asIs("Movies")))
    }
}
