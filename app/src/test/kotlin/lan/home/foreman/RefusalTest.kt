package lan.home.foreman

import lan.home.foreman.ui.saved
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/** Who may end a sign-in: the Silo server, and nothing in front of it. */
class RefusalTest {
    private lateinit var server: ServerSocket
    private var status = 401; private var refresh = 403
    private var body = ""; private var refreshBody = ""
    private var ended = 0
    private val silo = """{"title":"Invalid token","detail":"no"}"""; private val proxy = "<html>Checking your browser</html>"

    @Before fun start() {
        server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            while (true) try {
                server.accept().use { c ->
                    val r = c.getInputStream().bufferedReader(); val first = r.readLine() ?: return@use; var length = 0
                    while (true) { val l = r.readLine(); if (l.isNullOrEmpty()) break; if (l.startsWith("Content-Length:", true)) length = l.substringAfter(':').trim().toInt() }
                    repeat(length) { r.read() }
                    val renew = "/auth/refresh" in first; val b = if (renew) refreshBody else body
                    c.getOutputStream().write("HTTP/1.1 ${if (renew) refresh else status} No\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b".toByteArray())
                }
            } catch (e: SocketException) { if (server.isClosed) break }
        }
    }
    @After fun stop() = server.close()

    private fun ask(renewable: Boolean) = runBlocking {
        val at = "http://127.0.0.1:${server.localPort}"
        val api = Api(Session(at, "a", if (renewable) "r" else "", "me"), Links(Addresses.of(at, "")), {}, { ended++ })
        runCatching { api.json("/admin/server/status") }.exceptionOrNull() as ApiError
    }

    @Test fun aProxyDoesNotEndTheSignIn() {
        body = proxy; assertFalse(ask(false).ours); assertFalse(ask(true).ours)
        body = silo; refreshBody = proxy; ask(true)
        assertEquals(0, ended)
    }
    @Test fun theServerDoes() {
        body = silo; ask(false); assertEquals(1, ended)
        refreshBody = silo; ask(true); assertEquals(2, ended)
    }
    @Test fun oneFailureDoesNotStopTheRest() = runBlocking {
        val done = ArrayList<Int>()
        val e = runCatching { each(listOf(1, 2, 3), { "no. $it" }) { if (it == 1) throw ApiError(409, "busy"); done += it } }.exceptionOrNull()
        assertEquals(listOf(2, 3), done); assertEquals("no. 1: busy", e?.message)
    }
    @Test fun savingKeepsWhatWasTypedMeanwhile() {
        val edits = mutableMapOf("a" to "1", "b" to "2"); val sent = edits.toMap(); edits["b"] = "3"
        edits.saved(sent); assertEquals(mapOf("b" to "3"), edits)
    }
}
