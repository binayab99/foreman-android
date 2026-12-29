package lan.home.foreman

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LinksTest {
    private val home = "http://192.168.1.5:7777"; private val away = "https://silo.example.org"
    private val both = Addresses(home, away, "me")
    private var answers = mapOf(home to "me", away to "me")
    private val asked = ArrayList<String>()
    private fun links(a: Addresses = both) = Links(a, {}, { asked += it; answers[it] ?: throw Unreached("no", false) })

    @Test fun prefersPrivateAndFallsBack() = runBlocking {
        val l = links(); assertEquals(home, l.address())
        answers = mapOf(away to "me"); assertEquals("kept until something changes", home, l.address())
        l.recheck(); assertEquals(away, l.address())
        answers = mapOf(home to "me", away to "me"); l.recheck(); assertEquals(home, l.address())
    }
    @Test fun neverUsesAStranger() = runBlocking {
        answers = mapOf(home to "someone else", away to "me")
        assertEquals(away, links().address())
        val e = runCatching { links(both.copy(use = Use.Private)).address() }.exceptionOrNull()
        assertTrue(e is Unreached && !e.sent)
    }
    @Test fun aChosenAddressIsTheOnlyOneAsked() = runBlocking {
        assertEquals(away, links(both.copy(use = Use.Public)).address()); assertEquals(listOf(away), asked)
    }
    @Test fun saysWhenNeitherAnswers() = runBlocking { answers = emptyMap(); assertTrue(runCatching { links().address() }.exceptionOrNull() is Unreached) }
    @Test fun oneAddressNeedsNoChecking() = runBlocking { assertEquals(home, links(Addresses.of(home, "")).address()); assertTrue(asked.isEmpty()) }
    @Test fun tellsPrivateFromPublic() {
        for (h in listOf("10.0.0.1", "172.16.0.1", "192.168.0.9", "100.64.0.1", "nas", "nas.local", "fd00::1", "localhost")) assertTrue(h, isPrivateHost(h))
        for (h in listOf("172.32.0.1", "100.128.0.1", "8.8.8.8", "silo.example.org", "2001:db8::1")) assertFalse(h, isPrivateHost(h))
        assertEquals("fd00::1", hostOf("http://[fd00::1]:7777"))
    }
    @Test fun publicIsAlwaysEncrypted() {
        assertEquals("https://silo.example.org", cleanPublic("http://silo.example.org/admin")); assertEquals("https://silo.example.org", cleanServer("silo.example.org"))
        assertTrue(runCatching { cleanPublic("192.168.1.5") }.isFailure)
    }
    @Test fun survivesStorage() { val a = both.copy(use = Use.Public); assertEquals(a, Addresses.parse(a.toJson())) }
}
