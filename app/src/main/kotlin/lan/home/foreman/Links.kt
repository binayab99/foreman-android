package lan.home.foreman

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

enum class Use { Auto, Private, Public }

/** Where one server is reached: at home or over a VPN, and from everywhere else. [identity] is what the server calls itself at both. */
data class Addresses(val private: String, val public: String, val identity: String, val use: Use = Use.Auto) {
    val both get() = private.isNotEmpty() && public.isNotEmpty()
    fun has(address: String) = address.isNotEmpty() && (address == private || address == public)
    fun toJson(): String = JSONObject().put("private", private).put("public", public).put("identity", identity).put("use", use.name).toString()

    companion object {
        fun of(address: String, identity: String) = if (isPrivateHost(hostOf(address))) Addresses(address, "", identity) else Addresses("", address, identity)
        fun parse(text: String): Addresses? = runCatching {
            val j = JSONObject(text)
            Addresses(j.s("private"), j.s("public"), j.s("identity"), Use.entries.firstOrNull { it.name == j.s("use") } ?: Use.Auto)
        }.getOrNull()?.takeIf { it.private.isNotEmpty() || it.public.isNotEmpty() }
    }
}

fun hostOf(address: String): String = address.substringAfter("://").substringBefore('/').let { if (it.startsWith("[")) it.substringAfter('[').substringBefore(']') else it.substringBefore(':') }

/** Home networks, VPNs (100.64 to 100.127 is what Tailscale and NetBird hand out) and names that only exist on a local network. */
fun isPrivateHost(host: String): Boolean {
    val h = host.lowercase()
    val p = h.split('.').map { it.toIntOrNull() ?: -1 }
    if (p.size == 4 && p.all { it in 0..255 })
        return p[0] == 10 || p[0] == 127 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254) || (p[0] == 100 && p[1] in 64..127)
    if (':' in h) return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80")
    return '.' !in h || listOf(".local", ".lan", ".home", ".internal", ".home.arpa").any(h::endsWith)
}

/** A public address without https would let anyone on the way read the sign-in. */
fun cleanPublic(typed: String): String {
    val a = cleanServer(typed)
    require(!isPrivateHost(hostOf(a))) { "That is a private address. Enter it as the private one." }
    return "https://" + a.substringAfter("://")
}

/**
 * Decides which address the next request goes to. An address is only used after the server there has shown, without being
 * sent the sign-in, that it is the right one: on another network a different device may have the same private address.
 */
class Links(addresses: Addresses, private val save: (Addresses) -> Unit = {}, private val probe: suspend (String) -> String = ::identityAt) {
    var addresses by mutableStateOf(addresses); private set
    /** The address in use, or used last. */
    var current by mutableStateOf<String?>(null); private set
    @Volatile private var round = 0
    private var decided = -1
    private val deciding = Mutex()

    /** The chosen address, or with Automatic the one in use. */
    val shown get() = addresses.let { a -> (if (!a.both) null else when (a.use) { Use.Private -> a.private; Use.Public -> a.public; Use.Auto -> current }) ?: a.private.ifEmpty { a.public } }
    fun isPrivate(address: String) = address == addresses.private

    fun change(a: Addresses) { addresses = a; if (current?.let(a::has) == false) current = null; save(a); recheck() }

    /** The network changed, or the address stopped answering: decide again before the next request. */
    fun recheck() { round++ }

    suspend fun address(): String = deciding.withLock {
        val c = current
        if (c != null && decided == round) return c
        val now = round
        val a = pick(addresses)
        current = a; decided = now
        a
    }

    private suspend fun pick(a: Addresses): String {
        if (a.identity.isEmpty()) return a.private.ifEmpty { a.public }
        if (!a.both) return a.private.ifEmpty { a.public }.also {
            if (probe(it) != a.identity) throw Unreached("Another server answers at this address, so your sign-in was not sent. If you set the server up anew, remove it under Servers and add it again.", false)
        }
        return when (a.use) {
            Use.Private -> a.private.also { check(it, a, "private", "Automatic or Public") }
            Use.Public -> a.public.also { check(it, a, "public", "Automatic or Private") }
            Use.Auto -> coroutineScope {
                val home = async { runCatching { probe(a.private) == a.identity }.getOrDefault(false) }
                // A request under way cannot be cut short, so the private address gets a head start before the public one is asked too.
                val away = async { delay(700); runCatching { probe(a.public) == a.identity }.getOrDefault(false) }
                if (home.await()) { away.cancel(); a.private }
                else if (away.await()) a.public
                else throw Unreached("Your server answers at neither its private nor its public address.", false)
            }
        }
    }

    private suspend fun check(address: String, a: Addresses, name: String, other: String) {
        val id = try { probe(address) } catch (e: ApiError) { throw Unreached("Your server does not answer at its $name address. Choose $other under Connection.", false) }
        if (id != a.identity) throw Unreached("Another server answers at the $name address, so nothing was sent to it.", false)
    }
}

/** What the server at [address] calls itself. Asked without the sign-in. */
suspend fun identityAt(address: String): String {
    val wait = if (isPrivateHost(hostOf(address))) 3_000 else 8_000
    return Api.raw(address, "GET", "/system/identity", wait = wait).json.s("server_id").ifEmpty { throw ApiError(0, "This address did not answer like a Silo server.") }
}
