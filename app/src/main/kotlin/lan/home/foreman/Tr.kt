package lan.home.foreman

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale

/** The languages the app speaks, each by its own name. */
val languages = listOf("en" to "English", "de" to "Deutsch", "es" to "Español", "fr" to "Français")

/**
 * English to another language. The English text itself is the key. In a key and its translation, {n} stands for a number,
 * {t} for text that is translated too, {a} for a time such as "5 min ago", and {x} for a name that stays as it is; a second one of a kind is {n2} and so on.
 */
class Words(entries: Map<String, String>) {
    /** The expression is made when a text first begins and ends like the key: there are many, and most are never needed. */
    private class Pattern(key: String, val to: String) {
        private val slots = slot.findAll(key).toList()
        private val head = key.substring(0, slots.first().range.first); private val tail = key.substring(slots.last().range.last + 1)
        private val from by lazy { regex(key) }
        val weight = slot.replace(key, "").length; val names = slots.map { it.groupValues[1] }
        fun match(text: String) = if (text.startsWith(head) && text.endsWith(tail)) from.matchEntire(text) else null
    }
    private val exact = entries.filterKeys { '{' !in it }
    private val patterns = entries.filterKeys { '{' in it }.map { (k, v) -> Pattern(k, v) }.sortedByDescending { it.weight } // "Delete {x}?" before "Delete {x}".
    private val known = object : LinkedHashMap<String, String>(256, 0.75f, true) { override fun removeEldestEntry(e: Map.Entry<String, String>) = size > 2000 }

    @Synchronized fun of(text: String): String = known[text] ?: find(text).also { known[text] = it }

    private fun find(text: String): String {
        if (OWN in text) {
            for (between in listOf("\n", " · ")) if (between in text) return text.split(between).joinToString(between) { find(it) }
            if (text[0] == OWN) return plain(text)
        }
        exact[text]?.let { return it }
        for (between in listOf("\n", " · ")) if (between in text) return text.split(between).joinToString(between) { find(it) }
        for (p in patterns) {
            val m = p.match(text) ?: continue
            return p.names.foldIndexed(p.to) { n, out, name -> val v = m.groupValues[n + 1]; out.replace("{$name}", if (name[0] in "ta") find(v) else v) }
        }
        return text
    }

    companion object {
        val slot = Regex("\\{([ntax]\\d?)\\}")
        private fun regex(key: String): Regex {
            var at = 0; val out = StringBuilder()
            for (m in slot.findAll(key)) {
                out.append(Regex.escape(key.substring(at, m.range.first)))
                out.append(when (m.value[1]) { 'n' -> "(\\d[\\d.,:'’\u00a0\u202f]*)"; 'a' -> "(just now|in a moment|[^\\n]*\\d[^\\n]*)"; else -> "(.+?)" })
                at = m.range.last + 1
            }
            if (at < key.length) out.append(Regex.escape(key.substring(at)))
            return Regex(out.toString(), RegexOption.DOT_MATCHES_ALL)
        }
    }
}

/** The language in use. Null shows everything in English, as it is written in the code. */
object Tr {
    private var words by mutableStateOf<Words?>(null)
    private val system: Locale = Locale.getDefault()

    /** [chosen] is empty to follow the phone. */
    fun use(c: Context, chosen: String) {
        Locale.setDefault(if (chosen.isEmpty()) system else Locale.forLanguageTag(chosen))
        val lang = chosen.ifEmpty { system.language }
        words = if (lang == "en" || languages.none { it.first == lang }) null else runCatching { Words(read(c.assets.open("lang/$lang.json").use { it.readBytes().decodeToString() })) }.getOrNull()
    }

    fun read(text: String): Map<String, String> = JSONObject(text).let { j -> j.keys().asSequence().associateWith { j.getString(it) } }
    fun of(text: String): String = words?.of(text) ?: plain(text)
}

fun tr(text: String): String = Tr.of(text)

/** Marks a name from the server, such as a library called "Movies", which must not be translated. The mark is never shown. */
private const val OWN = '\u2060'
fun asIs(name: String): String = if (name.isEmpty()) name else OWN + name
private fun plain(text: String) = text.filter { it != OWN }
