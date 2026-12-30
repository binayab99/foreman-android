package lan.home.foreman

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One page on the stack. [cache] keeps what it loaded, so going back shows it at once. */
class Entry(val route: String, val id: Int) {
    val cache = HashMap<String, Any>()
    val name get() = route.substringBefore(':')
    val args get() = route.split(':').drop(1).map { java.net.URLDecoder.decode(it, "UTF-8") }
}

enum class Kind { Text, Number, Password, Long, Toggle, Choice }

/** One input of a [Form]. [options] are value to label. */
class Input(
    val key: String, val label: String, val value: String = "", val kind: Kind = Kind.Text,
    val options: List<Pair<String, String>> = emptyList(), val hint: String? = null, val required: Boolean = false,
)

class Form(
    val title: String, val inputs: List<Input>, val button: String, val message: String?, val destructive: Boolean,
    /** Shows something that cannot be shown again, so only its buttons close it. */
    val keep: Boolean = false,
    val submit: suspend (Map<String, String>) -> Unit,
) {
    /** What is typed. Kept here so that it outlives the lock screen. */
    val values = androidx.compose.runtime.mutableStateMapOf<String, String>().apply { inputs.forEach { put(it.key, it.value) } }
}

class App(val scope: CoroutineScope, private val store: ServerStore, val prefs: Prefs) {
    var api by mutableStateOf<Api?>(null); private set
    var notice by mutableStateOf<String?>(null)
    val stack = mutableStateListOf<Entry>()
    val snacks = SnackbarHostState()
    var form by mutableStateOf<Form?>(null)
    /** Unsaved settings of the open page: leaving asks first. */
    var unsaved by mutableIntStateOf(0)
    /** Where the confetti of the heart starts, while it plays. */
    var burst by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    var working by mutableIntStateOf(0); private set
    var servers by mutableStateOf(store.load()); private set
    /** The server in use. When it is signed out, [api] is null and the sign-in page asks for it. */
    var current by mutableStateOf(store.current); private set
    /** The sign-in page is open for another server, over the one in use. */
    var adding by mutableStateOf(false)
    val server get() = servers.firstOrNull { it.id == current }
    /** One per server for as long as the app runs: a second one would renew the same sign-in twice, which ends it. */
    private val apis = HashMap<String, Api>()
    private var ids = 0

    /** Shows the lock screen instead of the pages. */
    var locked by mutableStateOf(prefs.lock)
    /** When the app went out of sight, by the clock that also runs while the phone sleeps. */
    var leftAt = 0L
    fun unlock() { locked = false }

    /** Set while the app is on screen. */
    var screen: MainActivity? = null
    var pickFile: ((String) -> Unit)? = null
    var askToTell: (() -> Unit)? = null
    private var onFile: ((android.net.Uri) -> Unit)? = null
    private var onAllowed: ((Boolean) -> Unit)? = null
    fun saveAs(name: String, then: (android.net.Uri) -> Unit) { onFile = then; runCatching { pickFile?.invoke(name) }.onFailure { say("This phone has no app to choose a place for the file.") } }
    fun picked(u: android.net.Uri?) { val f = onFile; onFile = null; if (u != null) f?.invoke(u) }
    fun mayTell(then: (Boolean) -> Unit) { onAllowed = then; askToTell?.invoke() }
    fun allowed(yes: Boolean) { onAllowed?.invoke(yes); onAllowed = null }

    /** Two columns: the overview stays on the left, and pages open next to it. */
    var wide by mutableStateOf(false)
    /** What is next to the overview while no other page is open. */
    var side = Entry("server", ids++); private set
    private var snack: Job? = null

    /** The server the app opens with. Empty for the one used last. */
    var first by mutableStateOf(store.first); private set
    fun openWith(id: String) { first = id; store.first = id }

    init { servers.opening(first, current)?.let { switchTo(it.id) } }

    /** Where the app reaches this server now, or tries first. */
    fun address(s: Saved): String = apis[s.id]?.links?.shown ?: s.addresses.let { a -> if (a.use == Use.Public && a.both) a.public else a.private.ifEmpty { a.public } }

    /** Shows this server, or its sign-in page when it is signed out. */
    fun switchTo(id: String) {
        val s = servers.firstOrNull { it.id == id } ?: return
        if (current != id) { current = id; store.current = id }
        adding = false; notice = null; form = null; unsaved = 0
        stack.clear(); side = Entry("server", ids++)
        api = s.session?.let { apiOf(s, it) }
        if (api != null) { api!!.links.recheck(); go("home") }
    }

    /** The way the next page comes in after a swipe: -1 from the left, 1 from the right, 0 without moving because the swipe did that already. */
    var turn: Int? = null

    /** Switches after a swipe. Unlike the menu this can happen by accident, so it asks before anything typed is lost. */
    fun swipeTo(id: String, way: Int) = leave { turn = way; switchTo(id) }

    private fun apiOf(s: Saved, session: Session): Api = apis.getOrPut(s.id) {
        lateinit var mine: Api
        // Late answers of a sign-in that was replaced or removed must not touch the new one.
        fun ifMine(block: () -> Unit) { if (apis[s.id] === mine) block() }
        val links = Links(s.addresses, { a -> ifMine { change(s.id) { it.copy(addresses = a) } } })
        mine = Api(session, links, { ifMine { change(s.id) { it.copy(session = session) } } }, { scope.launch { ifMine { end(s.id, "Your sign-in has ended. Sign in again.") } } })
        mine
    }

    /** The connection of any server on the list, or null when it is signed out. */
    fun apiFor(id: String): Api? = servers.firstOrNull { it.id == id }?.let { s -> s.session?.let { apiOf(s, it) } }

    /** Its connection, no longer the server's own, to end the sign-in with. Also when it was not opened since the app started. */
    private fun take(s: Saved): Api? { val a = apis[s.id] ?: s.session?.let { apiOf(s, it) }; apis.remove(s.id); return a }

    private fun change(id: String, how: (Saved) -> Saved) {
        val new = how(servers.firstOrNull { it.id == id } ?: return)
        servers = servers.map { if (it.id == id) new else it }
        store.save(new, servers)
    }

    fun rename(id: String, label: String) = change(id) { it.copy(label = label.trim()) }

    /** Puts the server on the list, or renews it when it is there already, and shows it. */
    fun signIn(s: Session, address: String, identity: String, label: String) {
        val old = servers.known(address, identity)
        if (old != null) {
            take(old)?.let(::logout)
            change(old.id) { it.copy(label = label.trim().ifEmpty { it.label }, user = s.user, addresses = it.addresses.seen(address, identity), session = s) }
            if (adding) say("${servers.first { it.id == old.id }.name} was already on your list. Its sign-in was renewed.")
            switchTo(old.id)
        } else {
            val new = Saved(java.util.UUID.randomUUID().toString(), label.trim(), s.user, Addresses.of(address, identity), s)
            servers = servers + new
            store.save(new, servers)
            switchTo(new.id)
        }
    }

    /** Forgets the sign-in but keeps the server on the list. */
    private fun end(id: String, why: String?) {
        apis.remove(id)
        change(id) { it.copy(session = null) }
        if (id == current) { api = null; stack.clear(); form = null; unsaved = 0; notice = why; adding = false }
    }

    /** An API key stays valid for its other uses; only a password sign-in is ended on the server. */
    private fun logout(a: Api) { if (a.session.refresh.isNotEmpty()) scope.launch { runCatching { a.routed("POST", "/auth/logout", null, a.session.access) } } }

    fun signOut() { val a = api ?: return; end(current, null); logout(a) }

    fun remove(id: String) {
        val s = servers.firstOrNull { it.id == id } ?: return
        val a = take(s)
        servers = servers.filter { it.id != id }
        store.remove(id, servers)
        if (first == id) openWith("")
        a?.let(::logout)
        if (id != current) return
        val next = servers.firstOrNull { it.session != null } ?: servers.firstOrNull()
        if (next != null) switchTo(next.id) else { api = null; stack.clear(); current = ""; store.current = "" }
    }

    /** The network changed: every server decides again how it is reached. */
    fun recheck() = apis.values.toList().forEach { it.links.recheck() }

    fun go(route: String, vararg args: String) { stack.add(Entry((listOf(route) + args.map(::enc)).joinToString(":"), ids++)) }

    fun back() = leave { pop() }

    private fun leave(then: () -> Unit) {
        if (unsaved > 0) confirm("Discard changes?", count(unsaved.toLong(), "setting") + " not saved.", "Discard") { unsaved = 0; then() } else then()
    }

    /** Opens a page from the overview. Next to it, the page takes the place of the one that was open. */
    fun open(route: String, vararg args: String) { if (wide && stack.size > 1) leave { while (stack.size > 1) stack.removeAt(stack.lastIndex); go(route, *args) } else go(route, *args) }

    /** Shows a page asked for from outside the app: by a notification, the widget or a shortcut. */
    fun follow(id: String, route: String) {
        val s = servers.firstOrNull { it.id == id.ifEmpty { current } } ?: return
        if (route != "home" && lan.home.foreman.ui.areas.none { (_, list) -> list.any { it.route == route } }) return
        fun show() { if (s.id != current || api == null) switchTo(s.id); if (api == null) return; adding = false; form = null; while (stack.size > 1) stack.removeAt(stack.lastIndex); if (route != "home") go(route) }
        if (api == null) show() else leave { show() }
    }

    /** Closes a page whose work is done, unless it was left in the meantime. */
    fun close(e: Entry) { if (stack.lastOrNull() === e) { unsaved = 0; pop() } }

    private fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Runs one change on the server and says how it went. */
    fun act(done: String? = null, block: suspend (Api) -> Unit) {
        val a = api ?: return
        scope.launch {
            working++
            try { block(a); done?.let(::say) } catch (e: CancellationException) { throw e } catch (e: Exception) { say(explain(e)) } finally { working-- }
        }
    }

    fun say(text: String) {
        snack?.cancel()
        snack = scope.launch { snacks.showSnackbar(tr(text), withDismissAction = text.length > 60, duration = if (text.length > 60) androidx.compose.material3.SnackbarDuration.Long else androidx.compose.material3.SnackbarDuration.Short) }
    }

    fun confirm(title: String, body: String, label: String, destructive: Boolean = true, block: suspend (Api) -> Unit) {
        val a = api ?: return
        form = Form(title, emptyList(), label, body, destructive) { block(a) }
    }

    fun ask(title: String, inputs: List<Input>, button: String = "Save", message: String? = null, block: suspend (Api, Map<String, String>) -> Unit) {
        val a = api ?: return
        form = Form(title, inputs, button, message, false) { block(a, it) }
    }
}

/** Does the same for each, also after one failed, and then says which did. */
suspend fun <T> each(list: List<T>, name: (T) -> String, block: suspend (T) -> Unit) {
    val failed = ArrayList<String>()
    for (x in list) try { block(x) } catch (e: ApiError) { if (e.code == 401) throw e; failed += name(x) + ": " + explain(e) }
    if (failed.isNotEmpty()) throw ApiError(0, failed.joinToString("\n"))
}

fun explain(e: Throwable): String = when (e) {
    is ApiError -> if (e.code == 403) "Not allowed: ${e.message}" else e.message.orEmpty()
    is IllegalArgumentException -> e.message ?: "Check what you entered."
    else -> "Something went wrong: " + (e.message ?: e.javaClass.simpleName)
}

val LocalApp = compositionLocalOf<App> { error("no app") }
val LocalEntry = compositionLocalOf<Entry> { error("no page") }
