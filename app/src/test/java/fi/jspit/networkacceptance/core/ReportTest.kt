package fi.jspit.networkacceptance.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** A run with invented data that shows every kind of result. */
fun sampleRun(): Run {
    val at = 1_798_617_600_000L // 30 December 2026, 08:00 UTC
    val day = 24 * 60 * 60 * 1000L
    fun result(c: Check, m: Measurement?) = if (m == null) notRun(c) else Result(c, m, evaluate(c, m))
    return Run(
        7, 1, "New office, network", "Example Oy, Tampere", "Test Person", "Order 1234, Example Oy", at, at + 4000,
        NetworkInfo(Transport.WIFI, addresses = listOf("192.0.2.57/24"), gateways = listOf("192.0.2.1"), dnsServers = listOf("192.0.2.1"), wifiName = "Example-Office", wifiFrequencyMhz = 5180, wifiSignalDbm = -52, wifiSpeedMbps = 866),
        listOf(
            result(Check(Kind.DNS, "File server name", "files.example", addresses = listOf("192.0.2.20")), Measurement(Outcome.OK, at, 14, listOf("192.0.2.20"))),
            result(Check(Kind.HTTPS, "Customer portal", "portal.example", minCertificateDays = 30), Measurement(Outcome.OK, at, 182, status = 200, certificate = Certificate("CN=portal.example", "CN=Example CA,O=Example", at - 80 * day, at + 12 * day))),
            result(Check(Kind.TCP, "Database closed to the office", "192.0.2.30", 5432, reachable = false), Measurement(Outcome.TIMEOUT, at, 5000)),
            result(Check(Kind.TCP, "Printer", "192.0.2.41", 9100), null),
        ),
        "The certificate of the portal is renewed in January.",
    )
}

class ReportTest {
    private val helsinki = ZoneId.of("Europe/Helsinki")

    @Test
    fun `json has everything in a stable form`() {
        val json = Json.parseToJsonElement(sampleRun().toJson("0.1.0", helsinki)).jsonObject
        assertEquals("network-acceptance-report/1", json["format"]!!.jsonPrimitive.content)
        assertEquals("2026-12-30T10:00:00+02:00", json["startedAt"]!!.jsonPrimitive.content)
        assertEquals("""{"passed":2,"failed":1,"open":1}""", json["totals"].toString())
        val results = json["results"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("PASS", "FAIL", "PASS", "NOT_RUN"), results.map { it["verdict"]!!.jsonPrimitive.content })
        assertEquals("""["CERTIFICATE_ENDS_SOON"]""", results[1]["reasons"].toString())
        assertEquals("12", results[1]["measured"]!!.jsonObject["certificate"]!!.jsonObject["daysLeft"]!!.jsonPrimitive.content)
        assertFalse("measured" in results[3])
    }

    @Test
    fun `what is left out is not in the report`() {
        val run = sampleRun()
        val little = run.reduced(ExportOptions(tester = false, network = false, wifiName = true, addresses = false)).toJson("0.1.0", helsinki)
        listOf("Test Person", "Example-Office", "192.0.2.57", "192.0.2.1\"", "5180").forEach { assertFalse(it, it in little) }
        assertTrue("the tested addresses stay", "192.0.2.30:5432" in little)
        assertFalse("the Wi-Fi name needs a choice", "Example-Office" in run.reduced(ExportOptions()).toJson("0.1.0", helsinki))
        assertTrue("Example-Office" in run.reduced(ExportOptions(wifiName = true)).toJson("0.1.0", helsinki))
    }

    @Test
    fun `file names are plain`() {
        assertEquals("new-office-network-2026-12-30-1000.pdf", sampleRun().fileName("pdf", helsinki))
        assertEquals("session-2026-12-30-1000.json", sampleRun().copy(sessionName = "../..").fileName("json", helsinki))
    }
}
