package fi.jspit.networkacceptance.ui

import android.content.res.Resources
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.CertificateProblem
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.Kind
import fi.jspit.networkacceptance.core.Measurement
import fi.jspit.networkacceptance.core.NetworkInfo
import fi.jspit.networkacceptance.core.Outcome
import fi.jspit.networkacceptance.core.Reason
import fi.jspit.networkacceptance.core.Totals
import fi.jspit.networkacceptance.core.Transport
import fi.jspit.networkacceptance.core.Verdict
import fi.jspit.networkacceptance.core.daysLeft
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The words for results, shared by the screens and the PDF. */
class Texts(private val res: Resources, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val locale = res.configuration.locales[0]
    private val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)

    fun date(ms: Long): String = dates.format(Instant.ofEpochMilli(ms).atZone(zone))

    fun time(ms: Long): String = times.format(Instant.ofEpochMilli(ms).atZone(zone))

    fun kind(kind: Kind): String = res.getString(
        when (kind) {
            Kind.DNS -> R.string.kind_dns_short
            Kind.TCP -> R.string.kind_tcp_short
            Kind.HTTPS -> R.string.kind_https_short
        },
    )

    fun verdict(verdict: Verdict): String = res.getString(
        when (verdict) {
            Verdict.PASS -> R.string.verdict_pass
            Verdict.FAIL -> R.string.verdict_fail
            Verdict.INCONCLUSIVE -> R.string.verdict_inconclusive
            Verdict.NOT_RUN -> R.string.verdict_not_run
        },
    )

    fun totals(t: Totals): String = res.getString(R.string.totals, t.pass, t.fail, t.open)

    fun reason(reason: Reason): String = res.getString(
        when (reason) {
            Reason.NOT_REACHED -> R.string.reason_not_reached
            Reason.SHOULD_BE_BLOCKED -> R.string.reason_should_be_blocked
            Reason.WRONG_ADDRESS -> R.string.reason_wrong_address
            Reason.WRONG_STATUS -> R.string.reason_wrong_status
            Reason.TOO_SLOW -> R.string.reason_too_slow
            Reason.CERTIFICATE_ENDS_SOON -> R.string.reason_cert_soon
            Reason.CERTIFICATE_INVALID -> R.string.reason_cert_invalid
            Reason.NAME_NOT_FOUND -> R.string.reason_name_not_found
            Reason.NO_NETWORK -> R.string.reason_no_network
            Reason.ERROR -> R.string.reason_error
            Reason.CANCELLED -> R.string.reason_cancelled
        },
    )

    fun expected(c: Check): String = buildList {
        if (!c.reachable) {
            add(res.getString(if (c.kind == Kind.DNS) R.string.exp_not_found else R.string.exp_blocked))
        } else {
            when {
                c.kind == Kind.DNS && c.addresses.isNotEmpty() -> add(res.getString(R.string.exp_only, c.addresses.joinToString(", ")))
                c.kind == Kind.DNS -> add(res.getString(R.string.exp_found))
                c.kind == Kind.TCP -> add(res.getString(R.string.exp_connects))
                c.status != null -> add(res.getString(R.string.exp_status, c.status))
                else -> add(res.getString(R.string.exp_answers))
            }
            c.maxMillis?.let { add(res.getString(R.string.exp_max, it)) }
            c.minCertificateDays?.let { add(res.getQuantityString(R.plurals.exp_days, it, it)) }
        }
    }.joinToString(", ")

    fun measured(check: Check, m: Measurement?): String {
        if (m == null) return res.getString(R.string.out_none)
        val what = when (m.outcome) {
            Outcome.OK -> when (check.kind) {
                Kind.DNS -> if (m.addresses.isEmpty()) res.getString(R.string.out_found_plain) else res.getString(R.string.out_found, m.addresses.joinToString(", "))
                Kind.TCP -> m.addresses.firstOrNull()?.let { res.getString(R.string.out_connected_to, it) } ?: res.getString(R.string.out_connected)
                Kind.HTTPS -> res.getString(R.string.out_status, m.status ?: 0)
            }
            Outcome.NAME_NOT_FOUND -> res.getString(R.string.out_name_not_found)
            Outcome.REFUSED -> res.getString(R.string.out_refused)
            Outcome.UNREACHABLE -> res.getString(R.string.out_unreachable)
            Outcome.TIMEOUT -> res.getString(R.string.out_timeout)
            Outcome.TLS_FAILED -> m.certificateProblem?.let(::problem) ?: res.getString(R.string.out_tls_failed)
            Outcome.NO_NETWORK -> res.getString(R.string.out_no_network)
            Outcome.ERROR -> res.getString(R.string.out_error)
            Outcome.CANCELLED -> res.getString(R.string.out_cancelled)
        }
        return if (m.outcome == Outcome.OK && m.millis != null) "$what, ${res.getString(R.string.millis, m.millis)}" else what
    }

    private fun problem(p: CertificateProblem): String = res.getString(
        when (p) {
            CertificateProblem.EXPIRED -> R.string.problem_expired
            CertificateProblem.NOT_YET_VALID -> R.string.problem_not_yet
            CertificateProblem.UNTRUSTED -> R.string.problem_untrusted
            CertificateProblem.WRONG_NAME -> R.string.problem_name
            CertificateProblem.OTHER -> R.string.problem_other
        },
    )

    fun certificate(m: Measurement): String? {
        val c = m.certificate ?: return null
        val left = c.daysLeft(m.at)
        val validity = if (left < 0) res.getString(R.string.cert_expired, date(c.validTo)) else res.getQuantityString(R.plurals.cert_valid, left.toInt(), date(c.validTo), left.toInt())
        return listOf(validity, res.getString(R.string.cert_subject, commonName(c.subject)), res.getString(R.string.cert_issuer, commonName(c.issuer))).joinToString(", ")
    }

    /** The CN part of a certificate name, or all of it. */
    private fun commonName(name: String): String = Regex("(?:^|,)CN=((?:\\\\.|[^,\\\\])+)").find(name)?.groupValues?.get(1)?.replace("\\", "") ?: name

    fun transport(t: Transport): String = res.getString(
        when (t) {
            Transport.WIFI -> R.string.transport_wifi
            Transport.CELLULAR -> R.string.transport_cellular
            Transport.ETHERNET -> R.string.transport_ethernet
            Transport.OTHER -> R.string.transport_other
            Transport.NONE -> R.string.transport_none
        },
    )

    /** Label and value of everything that is known about the connection. */
    fun network(n: NetworkInfo, withMissingName: Boolean): List<Pair<String, String>> = buildList {
        fun row(label: Int, value: String?) {
            if (!value.isNullOrBlank()) add(res.getString(label) to value)
        }
        add(res.getString(R.string.network) to listOfNotNull(transport(n.transport), res.getString(R.string.net_vpn).takeIf { n.vpn }).joinToString(", "))
        if (n.transport == Transport.WIFI) row(R.string.net_wifi_name, n.wifiName ?: res.getString(R.string.net_wifi_name_missing).takeIf { withMissingName })
        if (n.wifiSignalDbm != null && n.wifiFrequencyMhz != null) row(R.string.net_signal, res.getString(R.string.net_signal_value, n.wifiSignalDbm, n.wifiFrequencyMhz))
        n.wifiSpeedMbps?.let { row(R.string.net_speed, res.getString(R.string.net_speed_value, it)) }
        row(R.string.net_addresses, n.addresses.joinToString(", "))
        row(R.string.net_gateways, n.gateways.joinToString(", "))
        row(R.string.net_dns, (n.dnsServers + listOfNotNull(res.getString(R.string.net_private_dns).takeIf { n.privateDns })).joinToString(", "))
    }
}
