package lan.home.foreman

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.InetAddress

/** What a look at one server found. A list is null when the server did not give it. Each is an id to a name. */
class Look(
    val watching: Long = 0, val restart: Boolean = false,
    val plugins: Map<String, String>? = null, val tasks: Map<String, String>? = null, val backups: Map<String, String>? = null,
    val requests: Map<String, String>? = null, val issues: Map<String, String>? = null,
)

class News(val kind: String, val title: String, val text: String, val route: String)

/** The kinds of news, with their names in the settings. */
val newsKinds = listOf(
    "down" to "Server not reachable", "plugins" to "A plugin stops working", "tasks" to "A task fails",
    "backups" to "A backup fails", "requests" to "New requests", "issues" to "New reports of problems",
)

suspend fun look(a: Api): Look = coroutineScope {
    val status = a.json("/admin/server/status") // Without this the server counts as not reachable.
    fun <T> part(read: suspend () -> T) = async { try { read() } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    val stats = part { a.json("/admin/stats").i("active_streams") }
    val plugins = part { a.all("/admin/plugins/installations").filter { it.b("enabled") && it.o("runtime").s("state") == "failed" }.associate { it.s("id") to it.o("presentation").s("display_name").ifEmpty { it.s("plugin_id") } } }
    val tasks = part { a.all("/admin/tasks").filter { it.o("last_execution").s("status") == "failed" }.associate { it.s("key") + it.o("last_execution").s("completed_at") to it.s("name") } }
    val backups = part { a.json("/admin/backups").list().filter { it.s("status") == "failed" }.associate { it.s("id") to time(it.s("created_at")) } }
    val requests = part { a.json("/admin/requests?limit=30&view=needs_approval").list().associate { it.s("id") to it.s("title") } }
    val issues = part { a.json("/admin/issues?limit=50&status=open").list().associate { it.s("id") to it.o("target").s("title") } }
    Look(stats.await() ?: 0, status.b("restart_required"), plugins.await(), tasks.await(), backups.await(), requests.await(), issues.await())
}

/** Compares with what was seen before and says what is new. Returns what to remember. [fair] is false when this phone cannot tell whether the server runs, as with a home address while away. */
fun compare(old: JSONObject?, look: Look?, fair: Boolean, now: String): Pair<JSONObject, List<News>> {
    val state = JSONObject((old ?: JSONObject()).toString()).put("at", now)
    if (look == null) {
        if (!fair) return state.put("up", false).put("fair", false) to emptyList()
        // Once may be a restart or a gap in the reception; twice in a row is worth a word.
        val misses = state.i("misses") + 1
        state.put("up", false).put("fair", true).put("misses", misses)
        return if (misses == 2L) state to listOf(News("down", "Not reachable", "The server did not answer twice in a row.", "server")) else state to emptyList()
    }
    val news = ArrayList<News>()
    if (state.i("misses") >= 2) news += News("down", "Reachable again", "The server answers again.", "server")
    val seen = state.optJSONObject("seen"); val next = JSONObject()
    fun part(kind: String, found: Map<String, String>?, one: String, many: String, route: String) {
        if (found == null) { seen?.optJSONArray(kind)?.let { next.put(kind, it) }; return }
        next.put(kind, org.json.JSONArray(found.keys.toList()))
        // The first look only learns what there is.
        if (seen?.has(kind) != true) return
        val fresh = found - seen.strings(kind).toSet()
        if (fresh.isNotEmpty()) news += News(kind, if (fresh.size == 1) one else "${fresh.size} $many", fresh.values.filter { it.isNotEmpty() }.joinToString("\n"), route)
    }
    part("plugins", look.plugins, "A plugin stopped working", "plugins stopped working", "plugins")
    part("tasks", look.tasks, "A task failed", "tasks failed", "tasks")
    part("backups", look.backups, "A backup failed", "backups failed", "backups")
    part("requests", look.requests, "New request", "new requests", "requests")
    part("issues", look.issues, "New report of a problem", "new reports of problems", "issues")
    state.put("up", true).put("fair", true).put("misses", 0).put("seen", next).put("watching", look.watching).put("restart", look.restart)
    look.requests?.let { state.put("requests", it.size) }; look.issues?.let { state.put("issues", it.size) }
    return state to news
}

/** Whether [address] is inside a network this phone is part of, given as address and prefix length. */
fun inside(address: ByteArray, net: ByteArray, bits: Int): Boolean {
    if (address.size != net.size || bits <= 0) return false
    for (n in 0 until bits) { val mask = 0x80 shr (n % 8); if ((address[n / 8].toInt() and mask) != (net[n / 8].toInt() and mask)) return false }
    return true
}

/** Looks at the servers now and then, tells the news and refreshes the widget. */
object Watch {
    private const val REGULAR = 1; private const val ONCE = 2
    private fun store(c: Context) = c.getSharedPreferences("watch", Context.MODE_PRIVATE)
    fun last(c: Context, id: String): JSONObject? = store(c).getString(id, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** Starts or stops the regular checks, to match what is switched on. */
    fun arrange(c: Context) {
        val prefs = Hub.app(c).prefs; val jobs = c.getSystemService(JobScheduler::class.java)
        if (!prefs.notify && !Widget.used(c)) { jobs.cancel(REGULAR); return }
        val ms = prefs.every * 60_000L
        if (jobs.getPendingJob(REGULAR)?.intervalMillis == ms) return
        jobs.schedule(JobInfo.Builder(REGULAR, ComponentName(c, WatchJob::class.java)).setPeriodic(ms).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
    }

    /** Once, as soon as Android lets it run. */
    fun soon(c: Context) {
        c.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(ONCE, ComponentName(c, WatchJob::class.java)).setMinimumLatency(0).setOverrideDeadline(1_000).build())
    }

    /** Looks at every server that is signed in. Returns how many answered, and of how many. With [demo] also at the demo. */
    suspend fun round(c: Context, demo: Boolean = false): Pair<Int, Int> = coroutineScope {
        val app = Hub.app(c); val kept = store(c)
        kept.edit().apply { (kept.all.keys - app.servers.map { it.id }.toSet()).forEach(::remove) }.apply()
        val list = app.servers.filter { it.session != null && (demo || !it.addresses.has(DEMO_SERVER) || it.id == app.current) }
        val answers = list.map { s ->
            async {
                val a = app.apiFor(s.id) ?: return@async false
                var ended = false
                val found = try { look(a) } catch (e: CancellationException) { throw e } catch (e: ApiError) { ended = e.code == 401 && e.ours; null } catch (e: Exception) { null }
                if (ended) { if (app.prefs.notify) tell(c, app, s, listOf(News("down", "Signed out", "Your sign-in has ended. Sign in again.", "server"))); return@async false }
                val (state, news) = compare(last(c, s.id), found, found != null || fair(c, s), java.time.Instant.now().toString())
                kept.edit().putString(s.id, state.toString()).apply()
                if (app.prefs.notify) tell(c, app, s, news.filter { it.kind !in app.prefs.quiet })
                found != null
            }
        }.awaitAll()
        Widget.show(c)
        answers.count { it } to list.size
    }

    /** A server that does not answer may simply be out of reach from here. */
    private fun fair(c: Context, s: Saved): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java); val n = cm.activeNetwork ?: return false
        if (s.addresses.public.isNotEmpty()) return cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val host = hostOf(s.addresses.private)
        if (!Regex("[0-9.]+|[0-9a-fA-F:]*:[0-9a-fA-F:]*").matches(host)) return false // A name would have to be looked up first.
        val at = runCatching { InetAddress.getByName(host).address }.getOrNull() ?: return false
        return cm.getLinkProperties(n)?.routes.orEmpty().any { r -> inside(at, r.destination.rawAddress, r.destination.prefixLength) }
    }

    fun mayTell(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel("server", tr("Server problems"), NotificationManager.IMPORTANCE_DEFAULT), NotificationChannel("people", tr("Requests and reports"), NotificationManager.IMPORTANCE_DEFAULT),
    ))

    fun tell(c: Context, app: App, s: Saved, news: List<News>) {
        if (news.isEmpty() || !mayTell(c)) return
        channels(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        for (x in news) nm.notify(s.id, x.kind.hashCode(), Notification.Builder(c, if (x.kind == "requests" || x.kind == "issues") "people" else "server")
            .setSmallIcon(R.drawable.ic_note).setColor(0xFFFFBE78.toInt()).setContentTitle(tr(x.title)).setContentText(tr(x.text).replace("\n", ", ")).setStyle(Notification.BigTextStyle().bigText(tr(x.text)))
            .setSubText(s.name.takeIf { app.servers.size > 1 }).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open(c, s.id, x.route)).build())
    }

    fun openIntent(c: Context, server: String, route: String): Intent = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("server", server).putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun open(c: Context, server: String, route: String): PendingIntent = PendingIntent.getActivity(c, (server + route).hashCode(), openIntent(c, server, route), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** What a long press on the app's icon offers. */
    fun shortcuts(c: Context) = runCatching {
        fun one(route: String, name: String, icon: Int) = ShortcutInfo.Builder(c, route).setShortLabel(tr(name)).setIcon(Icon.createWithResource(c, icon)).setIntent(openIntent(c, "", route)).build()
        c.getSystemService(ShortcutManager::class.java).dynamicShortcuts = listOf(one("live", "Playing now", R.drawable.ic_s_play), one("requests", "Requests", R.drawable.ic_s_inbox), one("libraries", "Libraries", R.drawable.ic_s_library), one("server", "Server", R.drawable.ic_s_server))
    }
}

class WatchJob : JobService() {
    private val running = HashMap<Int, Job>()
    override fun onStartJob(p: JobParameters): Boolean {
        running[p.jobId] = Hub.app(this).scope.launch { try { Watch.round(this@WatchJob) } catch (e: CancellationException) { throw e } catch (e: Exception) { } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { running.remove(p.jobId)?.cancel(); return false }
}
