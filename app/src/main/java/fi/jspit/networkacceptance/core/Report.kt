package fi.jspit.networkacceptance.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class Transport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }

/** What the phone tells about its own connection. Values that Android does not give are null. */
@Serializable
data class NetworkInfo(
    val transport: Transport,
    val vpn: Boolean = false,
    val addresses: List<String> = emptyList(),
    val gateways: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val privateDns: Boolean = false,
    val proxy: Boolean = false,
    /** Only with the user's permission. */
    val wifiName: String? = null,
    val wifiFrequencyMhz: Int? = null,
    val wifiSignalDbm: Int? = null,
    val wifiSpeedMbps: Int? = null,
)

/** A finished or interrupted run with everything that was true when it was made. */
data class Run(
    val id: Long,
    val sessionId: Long,
    val sessionName: String,
    val site: String,
    val tester: String,
    val authorization: String,
    val startedAt: Long,
    val finishedAt: Long,
    val network: NetworkInfo,
    val results: List<Result>,
    val conclusion: String,
)

/** What the user leaves out of a report before sharing it. */
data class ExportOptions(val tester: Boolean = true, val network: Boolean = true, val wifiName: Boolean = false, val addresses: Boolean = true)

/** The run without the parts that the user does not want to share. */
fun Run.reduced(o: ExportOptions): Run = copy(
    tester = if (o.tester) tester else "",
    network = when {
        !o.network -> NetworkInfo(network.transport)
        else -> network.copy(
            wifiName = network.wifiName.takeIf { o.wifiName },
            addresses = if (o.addresses) network.addresses else emptyList(),
            gateways = if (o.addresses) network.gateways else emptyList(),
            dnsServers = if (o.addresses) network.dnsServers else emptyList(),
        )
    },
    results = if (o.addresses) results else results.map { r -> r.copy(measurement = r.measurement?.copy(addresses = emptyList())) },
)

const val REPORT_FORMAT = "network-acceptance-report/1"

@Serializable
private data class ReportFile(
    val format: String,
    val application: String,
    val session: SessionPart,
    val startedAt: String,
    val finishedAt: String,
    val network: NetworkInfo,
    val totals: TotalsPart,
    val results: List<ResultPart>,
    val conclusion: String?,
    val notice: String,
)

@Serializable
private data class SessionPart(val name: String, val site: String?, val tester: String?, val authorization: String)

@Serializable
private data class TotalsPart(val passed: Int, val failed: Int, val open: Int)

@Serializable
private data class ResultPart(
    val name: String,
    val kind: Kind,
    val target: String,
    val expected: ExpectedPart,
    val verdict: Verdict,
    val reasons: List<Reason>,
    val measured: MeasuredPart?,
)

@Serializable
private data class ExpectedPart(val reachable: Boolean, val addresses: List<String>?, val status: Int?, val maxMillis: Int?, val minCertificateDays: Int?)

@Serializable
private data class MeasuredPart(
    val outcome: Outcome,
    val at: String,
    val millis: Long?,
    val addresses: List<String>?,
    val status: Int?,
    val cipherSuite: String?,
    val certificate: CertificatePart?,
    val certificateProblem: CertificateProblem?,
)

@Serializable
private data class CertificatePart(val subject: String, val issuer: String, val validFrom: String, val validTo: String, val daysLeft: Long)

@OptIn(ExperimentalSerializationApi::class)
private val reportJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    encodeDefaults = true
    explicitNulls = false
}

/** The JSON report. Times have the offset of the phone's time zone. */
fun Run.toJson(applicationVersion: String, zone: ZoneId): String {
    fun time(ms: Long) = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).atZone(zone))
    val totals = results.totals()
    return reportJson.encodeToString(
        ReportFile(
            format = REPORT_FORMAT,
            application = "Network Acceptance $applicationVersion",
            session = SessionPart(sessionName, site.ifBlank { null }, tester.ifBlank { null }, authorization),
            startedAt = time(startedAt),
            finishedAt = time(finishedAt),
            network = network,
            totals = TotalsPart(totals.pass, totals.fail, totals.open),
            results = results.map { r ->
                val c = r.check
                ResultPart(
                    name = c.name, kind = c.kind, target = c.target,
                    expected = ExpectedPart(c.reachable, c.addresses.ifEmpty { null }, c.status.takeIf { c.kind == Kind.HTTPS && c.reachable }, c.maxMillis, c.minCertificateDays),
                    verdict = r.evaluation.verdict, reasons = r.evaluation.reasons,
                    measured = r.measurement?.let { m ->
                        MeasuredPart(
                            m.outcome, time(m.at), m.millis, m.addresses.ifEmpty { null }, m.status, m.tls,
                            m.certificate?.let { CertificatePart(it.subject, it.issuer, time(it.validFrom), time(it.validTo), it.daysLeft(m.at)) },
                            m.certificateProblem,
                        )
                    },
                )
            },
            conclusion = conclusion.ifBlank { null },
            notice = "Measured by one phone at one moment. Not signed and not proof of when or where the tests were made.",
        ),
    ) + "\n"
}

/** A file name from the session's name and the time of the run. */
fun Run.fileName(extension: String, zone: ZoneId): String {
    val name = sessionName.lowercase().map { if (it.isLetterOrDigit()) it else '-' }.joinToString("").replace(Regex("-+"), "-").trim('-').take(40).ifEmpty { "session" }
    return "$name-${DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm").format(Instant.ofEpochMilli(startedAt).atZone(zone))}.$extension"
}
