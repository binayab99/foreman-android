package lan.home.foreman

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Null-safe reads: the server sends both missing fields and explicit nulls. */
fun JSONObject.s(k: String): String = if (isNull(k)) "" else opt(k).toString()
fun JSONObject.i(k: String): Long = if (isNull(k)) 0 else optLong(k)
fun JSONObject.d(k: String): Double = if (isNull(k)) 0.0 else optDouble(k, 0.0)
fun JSONObject.b(k: String): Boolean = !isNull(k) && optBoolean(k)
fun JSONObject.o(k: String): JSONObject = optJSONObject(k) ?: JSONObject()
fun JSONObject.list(k: String = "items"): List<JSONObject> = optJSONArray(k).objects()
fun JSONObject.strings(k: String): List<String> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.get(it).toString() } }.orEmpty()
fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

/** Builds a request body. Nulls are sent as JSON null, because to this API "not set" and "missing" differ. */
fun obj(vararg p: Pair<String, Any?>) = JSONObject().apply {
    p.forEach { (k, v) -> put(k, when (v) { null -> JSONObject.NULL; is Collection<*> -> JSONArray(v); else -> v }) }
}

fun bytes(n: Long): String {
    var v = n.toDouble(); var u = 0
    while (v >= 1000 && u < 5) { v /= 1000; u++ }
    return (if (u == 0 || v >= 100) "%.0f" else "%.1f").format(v) + " " + listOf("B", "kB", "MB", "GB", "TB", "PB")[u]
}

fun clock(seconds: Long): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

fun span(ms: Long): String {
    val s = ms / 1000
    return when {
        ms < 1000 -> "$ms ms"
        s < 60 -> "$s s"
        s < 3600 -> "${s / 60} min" + (s % 60).let { if (it > 0 && s < 600) " $it s" else "" }
        s < 86400 -> "${s / 3600} h" + (s / 60 % 60).let { if (it > 0) " $it min" else "" }
        else -> "${s / 86400} d" + (s / 3600 % 24).let { if (it > 0) " $it h" else "" }
    }
}

fun instant(t: String): Instant? = if (t.isBlank()) null else runCatching { OffsetDateTime.parse(t).toInstant() }.getOrNull()

/** "5 min ago", "in 2 h", or the date once it is more than a week away. */
fun ago(t: String, now: Instant = Instant.now()): String {
    val at = instant(t) ?: return ""
    val d = Duration.between(at, now); val a = d.abs()
    if (a.toDays() >= 7) return at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    val text = when {
        a.seconds < 45 -> return if (d.isNegative) "in a moment" else "just now"
        a.toMinutes() < 60 -> "${maxOf(1, a.toMinutes())} min"
        a.toHours() < 24 -> "${a.toHours()} h"
        else -> "${a.toDays()} d"
    }
    return if (d.isNegative) "in $text" else "$text ago"
}

fun time(t: String): String = instant(t)?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("d MMM, HH:mm:ss")).orEmpty()

/** "needs_approval" to "Needs approval". */
fun words(k: String): String = k.replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.uppercase() }

fun dots(vararg p: String?): String = p.filter { !it.isNullOrBlank() }.joinToString(" · ")
fun count(n: Long, one: String, many: String = one + "s") = "%,d %s".format(n, if (n == 1L) one else many)
