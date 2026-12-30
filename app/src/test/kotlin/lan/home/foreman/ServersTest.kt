package lan.home.foreman

import kotlinx.coroutines.runBlocking
import lan.home.foreman.ui.swiped
import org.junit.Assert.*
import org.junit.Test

class ServersTest {
    private val lan = "http://192.168.1.5:7777"; private val vpn = "http://100.64.0.1:7777"; private val web = "https://silo.example.org"
    private val a = Saved("a", "", "ann", Addresses(lan, web, "A")); private val b = Saved("b", "Cabin", "ben", Addresses(lan, "", "B"))
    private val both = listOf(a, b)

    @Test fun identityDecidesNotTheAddress() {
        assertEquals(b, both.known(lan, "B")); assertEquals(a, both.known(vpn, "A"))
        assertNull("a third server on a third network", both.known(lan, "C"))
        assertNull("either could be meant", both.known(lan, "")); assertEquals(a, both.known(web, ""))
    }
    @Test fun aSwipeSkipsServersThatNeedASignIn() {
        val c = Saved("c", "", "cat", Addresses(web, "", "C"), Session(web, "t", "", "cat"))
        assertEquals(listOf(a, c), listOf(a, b, c).swiped("a")); assertEquals(listOf(c), listOf(a, b, c).swiped("c"))
    }
    @Test fun addressCountsForServersFromBeforeIdentities() {
        val old = a.copy(addresses = Addresses.of(lan, ""))
        assertEquals(old, listOf(old).known(lan, "A")); assertEquals("A", old.addresses.seen(lan, "A").identity)
    }
    @Test fun aSecondAddressIsAdded() {
        assertEquals(Addresses(lan, web, "B"), b.addresses.seen(web, "B")); assertEquals(Addresses(vpn, web, "A"), a.addresses.seen(vpn, "A"))
        assertEquals("an unreachable choice is undone", Use.Auto, a.addresses.copy(use = Use.Private).seen(web, "A").use)
        assertEquals(Use.Public, a.addresses.copy(use = Use.Public).seen(web, "A").use)
    }
    @Test fun aSingleAddressIsCheckedToo() = runBlocking {
        val l = Links(b.addresses, {}, { "A" }); val e = runCatching { l.address() }.exceptionOrNull()
        assertTrue(e is Unreached && !e.sent)
        assertEquals(lan, Links(b.addresses, {}, { "B" }).address())
    }
    @Test fun survivesStorageWithoutTheSignIn() {
        val s = b.copy(session = Session(lan, "secret-token", "secret-refresh", "ben")); val text = s.toJson().toString()
        assertFalse("secret" in text); assertEquals(b, Saved.parse("b", text, null))
        assertEquals("silo.example.org", a.name); assertEquals("Cabin", b.name); assertEquals("192.168.1.5:7777", b.host)
    }
    @Test fun opensTheChosenServerOrTheLast() {
        assertEquals(b, both.opening("b", "a")); assertEquals(a, both.opening("", "a")); assertEquals(b, both.opening("gone", "b"))
        assertEquals(a, both.opening("", "")); assertNull(emptyList<Saved>().opening("a", "a"))
    }
}
