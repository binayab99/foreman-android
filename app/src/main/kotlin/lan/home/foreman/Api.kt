package lan.home.foreman

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

/** [ours] when the Silo server itself said so, rather than something in front of it such as a proxy. */
open class ApiError(val code: Int, message: String, val ours: Boolean = true) : Exception(message)
/** No answer came. [sent] when the server may still have received the request. */
class Unreached(message: String, val sent: Boolean, val slow: Boolean = false) : ApiError(0, message)
class Reply(val code: Int, val json: JSONObject, val etag: String?)

fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

/** Adds the scheme when none was typed (https:// for public addresses), and drops a path such as /admin that was pasted along. */
fun cleanServer(typed: String): String {
    val t = typed.trim()
    require(t.isNotEmpty()) { "Enter the server address." }
    val u = try { URL(if ("://" in t) t else if (isPrivateHost(hostOf(t))) "http://$t" else "https://$t") } catch (e: Exception) { throw IllegalArgumentException("That is not a valid address.") }
    require(u.protocol == "http" || u.protocol == "https") { "The address must start with http:// or https://." }
    require(u.host.isNotBlank() && ' ' !in u.host) { "That is not a valid address." }
    return u.protocol + "://" + u.authority.substringAfterLast('@')
}

/** Talks to one Silo server's /api/v2. */
class Api(val session: Session, val links: Links, private val save: (Session) -> Unit, private val signedOut: () -> Unit) {
    private val refreshing = Mutex()

    suspend fun get(path: String): Reply = call("GET", path)
    suspend fun json(path: String): JSONObject = get(path).json

    suspend fun send(method: String, path: String, body: JSONObject? = null, etag: String? = null): Reply = call(method, path, body, etag)

    /** For edits the server only takes with the version they are based on: reads that version first. */
    suspend fun guarded(method: String, path: String, body: JSONObject? = null, readFrom: String = path): Reply {
        val tag = get(readFrom).etag ?: throw ApiError(0, "The server did not say which version this is, so nothing was changed.")
        return send(method, path, body, tag)
    }

    /** Every page of a list, for lists that are short by nature. */
    suspend fun all(path: String): List<JSONObject> {
        val out = ArrayList<JSONObject>(); var cursor = ""
        for (n in 0 until 20) {
            val j = json(path + (if (cursor.isEmpty()) "" else (if ('?' in path) "&" else "?") + "cursor=" + enc(cursor)))
            out += j.list()
            val p = j.o("page"); cursor = p.s("next_cursor")
            if (!p.b("has_more") || cursor.isEmpty()) break
        }
        return out
    }

    private suspend fun call(method: String, path: String, body: JSONObject? = null, etag: String? = null): Reply {
        val used = session.access
        try {
            return routed(method, path, body, used, etag)
        } catch (e: ApiError) {
            if (e.code != 401 || !e.ours) throw e
            if (session.refresh.isEmpty()) {
                signedOut()
                throw ApiError(401, "The server no longer accepts this API key.")
            }
            refreshing.withLock { if (session.access == used) refresh() }
            return routed(method, path, body, session.access, etag)
        }
    }

    /** Sends to the address that works now. If it stopped working, tries once more over the other, unless a change might then be made twice. */
    suspend fun routed(method: String, path: String, body: JSONObject? = null, token: String = "", etag: String? = null): Reply {
        try {
            return raw(links.address(), method, path, body, token, etag)
        } catch (e: Unreached) {
            links.recheck()
            if (!links.addresses.both || e.slow || (e.sent && method != "GET")) throw e
            return raw(links.address(), method, path, body, token, etag)
        }
    }

    /** Copies what a short-lived link of the server gives. The link itself is the permission, so no sign-in is sent along. Blocks. */
    suspend fun download(link: String, out: java.io.OutputStream): Long {
        val at = links.address()
        if (at == DEMO_SERVER) { val text = "This is a pretend backup from the demo.\n".toByteArray(); out.write(text); return text.size.toLong() }
        val c = URL(if ("://" in link) link else at + "/" + link.trimStart('/')).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 60_000; c.instanceFollowRedirects = false
            if (c.responseCode != 200) throw ApiError(c.responseCode, "The download was refused with error ${c.responseCode}.")
            val size = c.contentLengthLong; val n = c.inputStream.use { from ->
                val part = ByteArray(1 shl 16); var n = 0L
                while (true) { kotlinx.coroutines.currentCoroutineContext().ensureActive(); val r = from.read(part); if (r < 0) break; out.write(part, 0, r); n += r }
                n
            }
            if (size >= 0 && n != size) throw ApiError(0, "The download stopped before it was complete.")
            return n
        } catch (e: IOException) { throw ApiError(0, "The download failed: " + (e.message ?: e.javaClass.simpleName)) } finally { c.disconnect() }
    }

    private suspend fun refresh() {
        try {
            val r = routed("POST", "/auth/refresh", obj("refresh_token" to session.refresh)).json
            session.access = r.s("access_token")
            r.s("refresh_token").takeIf { it.isNotEmpty() }?.let { session.refresh = it }
            save(session)
        } catch (e: ApiError) {
            // Only a refusal by the server ends the session. One that is busy or restarting, or a proxy that wants something, does not.
            if (e.ours && (e.code == 400 || e.code == 401 || e.code == 403)) {
                signedOut()
                throw ApiError(401, "Your sign-in has ended. Sign in again.")
            }
            throw e
        }
    }

    companion object {
        suspend fun raw(server: String, method: String, path: String, body: JSONObject? = null, token: String = "", etag: String? = null, wait: Int = 0): Reply = withContext(Dispatchers.IO) {
            if (server == DEMO_SERVER) return@withContext Demo.reply(method, path, body)
            val c = URL("$server/api/v2$path").openConnection() as HttpURLConnection
            var connected = false
            try {
                c.requestMethod = method
                c.connectTimeout = if (wait > 0) wait else 10_000
                c.readTimeout = if (wait > 0) wait else 60_000
                c.instanceFollowRedirects = false // A redirect could take the token to another host.
                c.useCaches = false
                c.setRequestProperty("Accept", "application/json")
                c.setRequestProperty("X-Silo-Device-Name", "Foreman on " + Build.MODEL.orEmpty().filter { it in ' '..'~' })
                c.setRequestProperty("X-Silo-Device-Platform", "android")
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                if (etag != null) c.setRequestProperty("If-Match", etag)
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                }
                c.connect()
                connected = true
                if (body != null) {
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
                if (code in 300..399) throw ApiError(code, "The server redirects to ${c.getHeaderField("Location")}. Use that address instead.")
                if (code >= 400) throw ApiError(code, problem(code, text), runCatching { JSONObject(text) }.isSuccess)
                val json = when {
                    text.isBlank() -> JSONObject()
                    text.trimStart().startsWith("[") -> JSONObject().put("items", JSONArray(text))
                    else -> try { JSONObject(text) } catch (e: Exception) { throw ApiError(code, "This address did not answer like a Silo server.") }
                }
                Reply(code, json, c.getHeaderField("ETag"))
            } catch (e: IOException) {
                val slow = connected && e is SocketTimeoutException
                throw Unreached(if (slow && wait == 0) "The server has not answered within a minute. It may still be working on it." else "Could not reach the server: " + (e.message ?: e.javaClass.simpleName), connected, slow)
            } finally {
                c.disconnect()
            }
        }

        fun problem(code: Int, text: String): String {
            val j = runCatching { JSONObject(text) }.getOrNull() ?: return if (code == 401 || code == 403) "Something in front of the server, such as a proxy, refused this (error $code)." else "The server answered with error $code."
            val nested = j.optJSONObject("error") ?: j
            val main = listOf("detail", "message", "title").firstNotNullOfOrNull { nested.s(it).takeIf(String::isNotBlank) }
                ?: j.s("error").takeIf { it.isNotBlank() } ?: "The server answered with error $code."
            val parts = nested.list("errors").mapNotNull { e ->
                dots(e.s("location").substringAfterLast('.'), e.s("message").ifEmpty { e.s("detail") }).takeIf { it.isNotBlank() }
            }
            return if (code == 412) "This was changed somewhere else in the meantime. Pull down to reload, then try again."
            else (listOf(main) + parts).distinct().joinToString("\n")
        }
    }
}
