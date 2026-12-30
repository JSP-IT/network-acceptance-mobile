package fi.jspit.networkacceptance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluateTest {
    private val day = 24 * 60 * 60 * 1000L
    private val dns = Check(Kind.DNS, "n", "a.example")
    private val tcp = Check(Kind.TCP, "p", "192.0.2.1", 22)
    private val web = Check(Kind.HTTPS, "w", "a.example")

    private fun verdict(c: Check, m: Measurement, expected: Verdict, vararg reasons: Reason) = assertEquals(Evaluation(expected, reasons.toList()), evaluate(c, m))

    @Test
    fun `what works as expected passes`() {
        verdict(dns, Measurement(Outcome.OK, 0, 5, listOf("192.0.2.1")), Verdict.PASS)
        verdict(tcp, Measurement(Outcome.OK, 0, 5), Verdict.PASS)
        verdict(web, Measurement(Outcome.OK, 0, 5, status = 200), Verdict.PASS)
        verdict(web.copy(status = null), Measurement(Outcome.OK, 0, 5, status = 503), Verdict.PASS)
    }

    @Test
    fun `every wrong thing is told`() {
        val m = Measurement(Outcome.OK, 0, 900, status = 302, certificate = Certificate("CN=a", "CN=b", 0, 10 * day))
        verdict(web.copy(maxMillis = 500, minCertificateDays = 30), m, Verdict.FAIL, Reason.WRONG_STATUS, Reason.TOO_SLOW, Reason.CERTIFICATE_ENDS_SOON)
        verdict(web.copy(status = 302, maxMillis = 900, minCertificateDays = 10), m, Verdict.PASS)
        verdict(web, Measurement(Outcome.TLS_FAILED, 0, 5), Verdict.FAIL, Reason.CERTIFICATE_INVALID)
        for (o in listOf(Outcome.REFUSED, Outcome.TIMEOUT, Outcome.UNREACHABLE)) verdict(tcp, Measurement(o, 0), Verdict.FAIL, Reason.NOT_REACHED)
    }

    @Test
    fun `an answer may have only the allowed addresses`() {
        val c = dns.copy(addresses = listOf("192.0.2.1", "192.0.2.2"))
        verdict(c, Measurement(Outcome.OK, 0, 5, listOf("192.0.2.2")), Verdict.PASS)
        verdict(c, Measurement(Outcome.OK, 0, 5, listOf("192.0.2.2", "198.51.100.1")), Verdict.FAIL, Reason.WRONG_ADDRESS)
        verdict(c, Measurement(Outcome.OK, 0, 5), Verdict.FAIL, Reason.WRONG_ADDRESS)
    }

    @Test
    fun `a blocked port passes only when it was really tried`() {
        val blocked = tcp.copy(reachable = false)
        for (o in listOf(Outcome.REFUSED, Outcome.TIMEOUT, Outcome.UNREACHABLE)) verdict(blocked, Measurement(o, 0), Verdict.PASS)
        verdict(blocked, Measurement(Outcome.OK, 0), Verdict.FAIL, Reason.SHOULD_BE_BLOCKED)
        verdict(web.copy(reachable = false), Measurement(Outcome.TLS_FAILED, 0), Verdict.FAIL, Reason.SHOULD_BE_BLOCKED, Reason.CERTIFICATE_INVALID)
        verdict(blocked, Measurement(Outcome.NO_NETWORK, 0), Verdict.INCONCLUSIVE, Reason.NO_NETWORK)
        verdict(blocked, Measurement(Outcome.NAME_NOT_FOUND, 0), Verdict.INCONCLUSIVE, Reason.NAME_NOT_FOUND)
        verdict(blocked, Measurement(Outcome.ERROR, 0), Verdict.INCONCLUSIVE, Reason.ERROR)
        verdict(dns.copy(reachable = false), Measurement(Outcome.NAME_NOT_FOUND, 0), Verdict.PASS)
        verdict(dns.copy(reachable = false), Measurement(Outcome.TIMEOUT, 0), Verdict.INCONCLUSIVE, Reason.NOT_REACHED)
    }

    @Test
    fun `accepted only when everything passed`() {
        fun results(vararg v: Verdict) = v.map { Result(tcp, null, Evaluation(it)) }.totals()
        assertTrue(results(Verdict.PASS, Verdict.PASS).accepted)
        assertFalse(results(Verdict.PASS, Verdict.INCONCLUSIVE).accepted)
        assertFalse(results(Verdict.PASS, Verdict.NOT_RUN).accepted)
        assertFalse(results().accepted)
        assertEquals(Totals(1, 1, 2), results(Verdict.PASS, Verdict.FAIL, Verdict.NOT_RUN, Verdict.INCONCLUSIVE))
    }

    @Test
    fun `days left are rounded down`() {
        val c = Certificate("", "", 0, 10 * day)
        assertEquals(10, c.daysLeft(0))
        assertEquals(9, c.daysLeft(1))
        assertEquals(-1, c.daysLeft(10 * day + 1))
    }
}
