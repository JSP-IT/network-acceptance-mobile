package fi.jspit.networkacceptance.core

import kotlinx.serialization.Serializable

/** What happened, before it is compared with what was expected. */
enum class Outcome { OK, NAME_NOT_FOUND, REFUSED, UNREACHABLE, TIMEOUT, TLS_FAILED, NO_NETWORK, ERROR, CANCELLED }

enum class CertificateProblem { EXPIRED, NOT_YET_VALID, UNTRUSTED, WRONG_NAME, OTHER }

@Serializable
data class Certificate(
    val subject: String,
    val issuer: String,
    /** Milliseconds since 1970. */
    val validFrom: Long,
    val validTo: Long,
)

@Serializable
data class Measurement(
    val outcome: Outcome,
    /** Milliseconds since 1970. */
    val at: Long,
    val millis: Long? = null,
    /** The answer of a DNS test, or the address that a TCP test used. */
    val addresses: List<String> = emptyList(),
    val status: Int? = null,
    val tls: String? = null,
    val certificate: Certificate? = null,
    val certificateProblem: CertificateProblem? = null,
)

/** INCONCLUSIVE: the test could not tell, for example because the phone had no network. It is never a pass. */
enum class Verdict { PASS, FAIL, INCONCLUSIVE, NOT_RUN }

enum class Reason { NOT_REACHED, SHOULD_BE_BLOCKED, WRONG_ADDRESS, WRONG_STATUS, TOO_SLOW, CERTIFICATE_ENDS_SOON, CERTIFICATE_INVALID, NAME_NOT_FOUND, NO_NETWORK, ERROR, CANCELLED }

@Serializable
data class Evaluation(val verdict: Verdict, val reasons: List<Reason> = emptyList())

private const val DAY = 24 * 60 * 60 * 1000L

/** Whole days that a certificate is still valid, counted from [at]. Negative when it has expired. */
fun Certificate.daysLeft(at: Long): Long = Math.floorDiv(validTo - at, DAY)

/** Compares a measurement with the expectation. */
fun evaluate(check: Check, m: Measurement): Evaluation {
    fun inconclusive(reason: Reason) = Evaluation(Verdict.INCONCLUSIVE, listOf(reason))
    when (m.outcome) {
        Outcome.CANCELLED -> return Evaluation(Verdict.NOT_RUN, listOf(Reason.CANCELLED))
        // Without a network everything looks blocked, so nothing may pass or fail because of it.
        Outcome.NO_NETWORK -> return inconclusive(Reason.NO_NETWORK)
        Outcome.ERROR -> return inconclusive(Reason.ERROR)
        else -> Unit
    }
    if (!check.reachable) {
        return when {
            m.outcome == Outcome.OK -> Evaluation(Verdict.FAIL, listOf(Reason.SHOULD_BE_BLOCKED))
            // The server answered and only its certificate was wrong: the connection was not blocked.
            m.outcome == Outcome.TLS_FAILED -> Evaluation(Verdict.FAIL, listOf(Reason.SHOULD_BE_BLOCKED, Reason.CERTIFICATE_INVALID))
            // A misspelled name would also look blocked.
            m.outcome == Outcome.NAME_NOT_FOUND && check.kind != Kind.DNS -> inconclusive(Reason.NAME_NOT_FOUND)
            check.kind == Kind.DNS && m.outcome != Outcome.NAME_NOT_FOUND -> inconclusive(Reason.NOT_REACHED)
            else -> Evaluation(Verdict.PASS)
        }
    }
    val reasons = buildList {
        when (m.outcome) {
            Outcome.OK -> {
                if (check.kind == Kind.DNS && check.addresses.isNotEmpty() && (m.addresses.isEmpty() || !check.addresses.containsAll(m.addresses))) add(Reason.WRONG_ADDRESS)
                if (check.kind == Kind.HTTPS && check.status != null && check.status != m.status) add(Reason.WRONG_STATUS)
                if (check.maxMillis != null && (m.millis == null || m.millis > check.maxMillis)) add(Reason.TOO_SLOW)
                if (check.kind == Kind.HTTPS && check.minCertificateDays != null && (m.certificate == null || m.certificate.daysLeft(m.at) < check.minCertificateDays)) add(Reason.CERTIFICATE_ENDS_SOON)
            }
            Outcome.TLS_FAILED -> add(Reason.CERTIFICATE_INVALID)
            Outcome.NAME_NOT_FOUND -> add(Reason.NAME_NOT_FOUND)
            else -> add(Reason.NOT_REACHED)
        }
    }
    return Evaluation(if (reasons.isEmpty()) Verdict.PASS else Verdict.FAIL, reasons)
}
