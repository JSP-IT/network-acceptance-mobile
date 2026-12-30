package fi.jspit.networkacceptance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckTest {
    private fun ok(input: CheckInput) = (input.validate() as Validated.Ok).check

    private fun wrong(input: CheckInput) = (input.validate() as Validated.Invalid).fields

    @Test
    fun `one host and nothing more is accepted`() {
        mapOf(
            "server.example" to "server.example", " Server.Example. " to "server.example", "192.0.2.10" to "192.0.2.10",
            "työmaa.example" to "xn--tymaa-kua.example", "nas" to "nas", "_sip.example" to "_sip.example",
            "2001:DB8:0:0:0:0:0:1" to "2001:db8::1", "[2001:db8::1]" to "2001:db8::1", "::ffff:192.0.2.1" to "::ffff:c000:201",
        ).forEach { (typed, host) -> assertEquals(typed, host, cleanHost(typed)) }
    }

    @Test
    fun `ranges, lists, wildcards and group addresses are refused`() {
        listOf(
            "192.0.2.0/24", "192.0.2.1-20", "192.0.2.*", "192.0.2.1,192.0.2.2", "192.0.2.1 192.0.2.2", "*.example", "192.0.2", "192.0.2.256",
            "192.0.02.1", "0x7f.1", "0x7f000001", "3221225994", "224.0.0.1", "255.255.255.255", "0.0.0.0", "ff02::1", "::", "2001:db8::/64", "2001:db8::1::2", "1:2:3",
            "", " ", "-a.example", "a..example", "user@host", "host:80", "a/b", "[server.example]", "a".repeat(64) + ".example",
        ).forEach { assertNull(it, cleanHost(it)) }
    }

    @Test
    fun `addresses have one written form`() {
        assertEquals("2001:db8::1:0:0:1", canonicalAddress("2001:db8:0:0:1:0:0:1"))
        assertEquals("2001:0:0:1::1", canonicalAddress("2001:0:0:1:0:0:0:1"))
        assertEquals("::", canonicalAddress("0:0:0:0:0:0:0:0"))
        assertEquals("1:0:2:3:4:5:6:7", canonicalAddress("1:0:2:3:4:5:6:7"))
        assertNull(canonicalAddress("1:2:3:4:5:6:7:8:9"))
        assertNull(canonicalAddress("fe80::1%wlan0"))
    }

    @Test
    fun `web addresses`() {
        fun url(text: String) = ok(CheckInput(Kind.HTTPS, target = text)).url
        assertEquals("https://portal.example/", url("portal.example"))
        assertEquals("https://portal.example/health", url("HTTPS://Portal.Example:443/health"))
        assertEquals("https://portal.example:8443/a%20b/%C3%A4", url("https://portal.example:8443/a%20b/%C3%A4"))
        assertEquals("https://[2001:db8::1]:8443/", url("https://[2001:db8::1]:8443"))
        listOf(
            "http://portal.example", "ftp://portal.example", "https://user:pw@portal.example", "https://portal.example/?token=1", "https://portal.example/#a",
            "https://portal.example:0", "https://portal.example:99999", "https://", "https://192.0.2.0/24/../..\\x", "https://a b.example", "https://portal.example/%zz", "https://[::1]x",
        ).forEach { assertEquals(it, setOf(Field.TARGET), wrong(CheckInput(Kind.HTTPS, target = it))) }
    }

    @Test
    fun `each wrong field is named`() {
        assertEquals(setOf(Field.TARGET, Field.PORT), wrong(CheckInput(Kind.TCP, target = "10.0.0.0/8", port = "1-1024")))
        assertEquals(setOf(Field.PORT), wrong(CheckInput(Kind.TCP, target = "nas", port = "")))
        assertEquals(setOf(Field.TARGET), wrong(CheckInput(Kind.DNS, target = "192.0.2.1")))
        assertEquals(setOf(Field.ADDRESSES), wrong(CheckInput(Kind.DNS, target = "a.example", addresses = "192.0.2.0/24")))
        assertEquals(
            setOf(Field.STATUS, Field.MAX_MILLIS, Field.CERTIFICATE_DAYS),
            wrong(CheckInput(Kind.HTTPS, target = "a.example", status = "20", maxMillis = "0", minCertificateDays = "-1")),
        )
    }

    @Test
    fun `fields of another kind are forgotten`() {
        val c = ok(CheckInput(Kind.TCP, target = "nas", port = "445", reachable = false, status = "xx", maxMillis = "xx", addresses = "xx"))
        assertEquals(Check(Kind.TCP, "nas:445", "nas", 445, reachable = false, status = null), c)
        assertEquals("nas:445", c.target)
    }

    @Test
    fun `the editor shows a saved check again`() {
        listOf(
            CheckInput(Kind.DNS, "Name", "a.example", addresses = "192.0.2.1, 2001:db8::1", maxMillis = "50"),
            CheckInput(Kind.TCP, "Port", "2001:db8::1", "22", reachable = false),
            CheckInput(Kind.HTTPS, "Web", "https://a.example:8443/x", status = "", minCertificateDays = "30"),
        ).forEach { assertEquals(ok(it), ok(CheckInput.of(ok(it)))) }
    }

    @Test
    fun `names lose control characters`() {
        assertEquals("a b", ok(CheckInput(Kind.TCP, " a\u0000\n b ", "nas", "1")).name)
        assertTrue(ok(CheckInput(Kind.TCP, "x".repeat(500), "nas", "1")).name.length == 80)
    }
}
