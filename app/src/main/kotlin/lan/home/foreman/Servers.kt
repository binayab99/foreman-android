package lan.home.foreman

import org.json.JSONObject

/** One server on the list. Without a [session] it is signed out, but still knows how it is reached. */
data class Saved(val id: String, val label: String, val user: String, val addresses: Addresses, val session: Session? = null) {
    /** With the port, because one machine may run several servers. */
    val host get() = addresses.public.ifEmpty { addresses.private }.substringAfter("://")
    val name get() = label.ifEmpty { host }

    /** Everything but the sign-in, which is stored encrypted. */
    fun toJson(): JSONObject = JSONObject().put("label", label).put("user", user).put("addresses", addresses.toJson())

    companion object {
        fun parse(id: String, text: String, session: Session?): Saved? = runCatching {
            val j = JSONObject(text)
            Saved(id, j.s("label"), j.s("user"), Addresses.parse(j.s("addresses"))!!, session)
        }.getOrNull()
    }
}

/**
 * The server on the list that answers at [address] as [identity]. What it calls itself decides, because servers on
 * different networks can have the same private address. The address counts only when one side did not say.
 */
fun List<Saved>.known(address: String, identity: String): Saved? =
    (if (identity.isEmpty()) null else firstOrNull { it.addresses.identity == identity })
        ?: filter { it.addresses.has(address) && (identity.isEmpty() || it.addresses.identity.isEmpty()) }.singleOrNull()

/** The server to open the app with: the chosen one, or the one used [last]. */
fun List<Saved>.opening(chosen: String, last: String): Saved? = firstOrNull { it.id == chosen } ?: firstOrNull { it.id == last } ?: firstOrNull()

/** These addresses, with the one that was just seen working in its place. */
fun Addresses.seen(address: String, identity: String): Addresses {
    val at = Addresses.of(address, identity)
    val new = copy(private = if (has(address)) private else at.private.ifEmpty { private }, public = if (has(address)) public else at.public.ifEmpty { public }, identity = identity.ifEmpty { this.identity })
    val reachable = !new.both || use == Use.Auto || address == if (use == Use.Private) new.private else new.public
    return if (reachable) new else new.copy(use = Use.Auto)
}
