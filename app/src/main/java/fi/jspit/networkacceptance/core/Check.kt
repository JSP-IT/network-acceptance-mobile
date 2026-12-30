package fi.jspit.networkacceptance.core

import kotlinx.serialization.Serializable
import java.net.IDN
import java.net.URI

enum class Kind { DNS, TCP, HTTPS }

/**
 * One thing to test and what is expected of it. A check has exactly one host: the application has no address ranges,
 * lists or wildcards on purpose, so that it cannot be used to look for systems.
 */
@Serializable
data class Check(
    val kind: Kind,
    val name: String,
    /** A host name or an IP address, in ASCII. */
    val host: String,
    val port: Int = 443,
    /** Only for HTTPS. */
    val path: String = "/",
    /** False when the test should fail, for example when a firewall must block the port. */
    val reachable: Boolean = true,
    /** Only for DNS: the answer may have only these. Empty accepts any answer. */
    val addresses: List<String> = emptyList(),
    /** Only for HTTPS. Null accepts any status. */
    val status: Int? = 200,
    val maxMillis: Int? = null,
    /** Only for HTTPS: how many days the certificate must still be valid. */
    val minCertificateDays: Int? = null,
) {
    /** What is tested, for people. */
    val target: String
        get() = when (kind) {
            Kind.DNS -> host
            Kind.TCP -> "${bracketed(host)}:$port"
            Kind.HTTPS -> url
        }

    val url: String get() = "https://${bracketed(host)}${if (port == 443) "" else ":$port"}$path"
}

private fun bracketed(host: String) = if (':' in host) "[$host]" else host

/** The most checks in one session. Together with the pause between tests it keeps the load on a network small. */
const val MAX_CHECKS = 50

/** The fields of the editor as the user typed them. */
data class CheckInput(
    val kind: Kind = Kind.TCP,
    val name: String = "",
    val target: String = "",
    val port: String = "",
    val reachable: Boolean = true,
    val addresses: String = "",
    val status: String = "200",
    val maxMillis: String = "",
    val minCertificateDays: String = "",
) {
    companion object {
        fun of(check: Check) = CheckInput(
            kind = check.kind,
            name = check.name,
            target = if (check.kind == Kind.HTTPS) check.url else check.host,
            port = if (check.kind == Kind.TCP) check.port.toString() else "",
            reachable = check.reachable,
            addresses = check.addresses.joinToString(", "),
            status = check.status?.toString().orEmpty(),
            maxMillis = check.maxMillis?.toString().orEmpty(),
            minCertificateDays = check.minCertificateDays?.toString().orEmpty(),
        )
    }
}

enum class Field { TARGET, PORT, ADDRESSES, STATUS, MAX_MILLIS, CERTIFICATE_DAYS }

sealed interface Validated {
    data class Ok(val check: Check) : Validated

    data class Invalid(val fields: Set<Field>) : Validated
}

/** Turns the typed fields into a check, or tells which of them are wrong. */
fun CheckInput.validate(): Validated {
    val wrong = mutableSetOf<Field>()

    fun number(text: String, range: IntRange, field: Field): Int? {
        if (text.isBlank()) return null
        val value = text.trim().toIntOrNull()?.takeIf { it in range }
        if (value == null) wrong += field
        return value
    }

    val https = if (kind == Kind.HTTPS) httpsAddress(target) else null
    val host = if (kind == Kind.HTTPS) https?.host else cleanHost(target)
    // The name of a DNS test is what is asked, so an address makes no sense there.
    if (host == null || kind == Kind.DNS && isAddress(host)) wrong += Field.TARGET
    val port = if (kind == Kind.TCP) number(port, 1..65535, Field.PORT) else https?.port ?: 443
    if (kind == Kind.TCP && port == null) wrong += Field.PORT

    val answers = if (kind == Kind.DNS && reachable) addresses.split(',', ' ', ';', '\n').filter { it.isNotBlank() } else emptyList()
    if (answers.size > 20 || answers.any { !isAddress(it) }) wrong += Field.ADDRESSES
    val worksOverHttps = kind == Kind.HTTPS && reachable
    val status = if (worksOverHttps) number(status, 100..599, Field.STATUS) else null
    val days = if (worksOverHttps) number(minCertificateDays, 0..3650, Field.CERTIFICATE_DAYS) else null
    val limit = if (reachable) number(maxMillis, 1..60_000, Field.MAX_MILLIS) else null

    if (wrong.isNotEmpty() || host == null) return Validated.Invalid(wrong)
    val check = Check(
        kind = kind, name = "", host = host, port = port ?: 443, path = https?.path ?: "/", reachable = reachable,
        addresses = answers.mapNotNull(::canonicalAddress).distinct(), status = status, maxMillis = limit, minCertificateDays = days,
    )
    return Validated.Ok(check.copy(name = name.oneLine(80).ifBlank { check.target }))
}

/** Text from a field on one line, without control characters. */
fun String.oneLine(max: Int): String =
    map { if (it.isISOControl() || it.isWhitespace()) ' ' else it }.joinToString("").trim().replace(Regex(" {2,}"), " ").take(max)

private data class HttpsAddress(val host: String, val port: Int, val path: String)

/** Accepts https:// addresses, also without the scheme. No user name, query or fragment: those could hold secrets. */
private fun httpsAddress(text: String): HttpsAddress? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 500 || trimmed.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
    val address = if ("://" in trimmed) trimmed else "https://$trimmed"
    if (!address.startsWith("https://", ignoreCase = true)) return null
    val rest = address.substring("https://".length)
    val authority = rest.substringBefore('/')
    val path = rest.substring(authority.length).ifEmpty { "/" }
    if (path.any { it == '?' || it == '#' } || authority.any { it == '@' || it == '?' || it == '#' }) return null
    val hostText: String
    val portText: String?
    if (authority.startsWith("[")) {
        if (']' !in authority) return null
        hostText = authority.substringBefore(']') + "]"
        val after = authority.substringAfter(']')
        if (after.isNotEmpty() && !after.startsWith(":")) return null
        portText = after.removePrefix(":").ifEmpty { null }
    } else {
        hostText = authority.substringBefore(':')
        portText = if (':' in authority) authority.substringAfter(':') else null
    }
    val host = cleanHost(hostText) ?: return null
    val port = if (portText == null) 443 else portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val encoded = runCatching { URI("https", "x", path, null).rawPath }.getOrNull() ?: return null
    // Already encoded characters stay as they are.
    return HttpsAddress(host, port, if ('%' in path) runCatching { URI("https://x$path").rawPath }.getOrNull() ?: return null else encoded)
}

private val label = Regex("[a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?")

/** One host name or address in ASCII, or null. Ranges such as 192.0.2.0/24 or 192.0.2.1-9 and wildcards are refused. */
fun cleanHost(text: String): String? {
    val trimmed = text.trim().removeSuffix(".")
    val inner = if (trimmed.startsWith("[") && trimmed.endsWith("]")) trimmed.substring(1, trimmed.length - 1) else trimmed
    if (':' in inner) return canonicalAddress(inner)?.takeIf(::usable)
    if (inner.isEmpty() || inner.length > 253 || inner != trimmed) return null
    // All digits and dots: an address or nothing. 192.168.1 would otherwise mean 192.168.0.1.
    if (inner.all { it.isDigit() || it == '.' }) return canonicalAddress(inner)?.takeIf(::usable)
    val ascii = runCatching { IDN.toASCII(inner, IDN.ALLOW_UNASSIGNED) }.getOrNull()?.lowercase() ?: return null
    val labels = ascii.split('.')
    // A last part of digits is never a name, but some systems read 0x7f.1 as an address.
    if (labels.any { !label.matches(it) } || labels.last().first().isDigit()) return null
    return ascii.takeIf { it.length <= 253 }
}

fun isAddress(text: String): Boolean = canonicalAddress(text) != null

/** An IPv4 or IPv6 address in one written form, or null. Never asks a name server. */
fun canonicalAddress(text: String): String? {
    val t = text.trim()
    if (':' !in t) {
        val parts = t.split('.')
        val ok = parts.size == 4 && parts.all { p -> p.length in 1..3 && p.all { it in '0'..'9' } && p.toInt() <= 255 && (p == "0" || p[0] != '0') }
        return if (ok) t else null
    }
    return ipv6(t)
}

private fun ipv6(text: String): String? {
    if (text.any { it !in "0123456789abcdefABCDEF:." } || text.length > 45) return null
    val halves = text.split("::")
    if (halves.size > 2) return null

    fun groups(part: String, last: Boolean): List<Int>? {
        if (part.isEmpty()) return emptyList()
        val pieces = part.split(':')
        val out = mutableListOf<Int>()
        pieces.forEachIndexed { i, piece ->
            if ('.' in piece) {
                if (!last || i != pieces.lastIndex) return null
                val v4 = canonicalAddress(piece)?.split('.')?.map { it.toInt() } ?: return null
                out += v4[0] * 256 + v4[1]
                out += v4[2] * 256 + v4[3]
            } else {
                out += piece.takeIf { it.length in 1..4 }?.toIntOrNull(16) ?: return null
            }
        }
        return out
    }

    val head = groups(halves[0], last = halves.size == 1) ?: return null
    val tail = if (halves.size == 2) groups(halves[1], last = true) ?: return null else emptyList()
    val missing = 8 - head.size - tail.size
    if (if (halves.size == 2) missing < 1 else missing != 0) return null
    val all = head + List(missing) { 0 } + tail
    // The longest run of zeros, at least two, becomes "::" (RFC 5952).
    var best = 0 until 0
    var i = 0
    while (i < 8) {
        var j = i
        while (j < 8 && all[j] == 0) j++
        if (j - i > maxOf(1, best.count())) best = i until j
        i = maxOf(j, i + 1)
    }
    val hex = all.map { it.toString(16) }
    return if (best.isEmpty()) hex.joinToString(":") else hex.take(best.first).joinToString(":") + "::" + hex.drop(best.last + 1).joinToString(":")
}

/** Leaves out the addresses that mean many computers or none. */
private fun usable(address: String): Boolean {
    if (':' in address) return address != "::" && !address.startsWith("ff")
    val first = address.substringBefore('.').toInt()
    return first != 0 && first < 224
}
