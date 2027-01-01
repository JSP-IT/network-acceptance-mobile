package fi.jspit.networkacceptance.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Proxy
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocketFactory
import kotlin.concurrent.thread

/** Runs one check. The only interface through which the application uses the network. */
fun interface Prober {
    suspend fun probe(check: Check, timeoutMillis: Int): Measurement
}

/**
 * Makes one attempt per check with the ordinary functions of the system: a name lookup, a TCP connection that is closed
 * at once, or one HTTPS request. Certificates are always checked by the system. [socketFactory] is for tests, which have
 * certificates of their own; null is the system's.
 */
class NetworkProber(
    private val userAgent: String = "NetworkAcceptance",
    private val hasNetwork: () -> Boolean = { true },
    private val socketFactory: SSLSocketFactory? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : Prober {
    override suspend fun probe(check: Check, timeoutMillis: Int): Measurement {
        val at = clock()
        if (!hasNetwork()) return Measurement(Outcome.NO_NETWORK, at)
        val started = System.nanoTime()
        fun elapsed() = (System.nanoTime() - started) / 1_000_000
        val running = Running()
        // The lookup of a name cannot be interrupted. It gets a thread of its own, which is left behind on a timeout.
        val result = CompletableDeferred<Measurement>()
        thread(isDaemon = true, name = "probe") {
            result.complete(
                try {
                    when (check.kind) {
                        Kind.DNS -> dns(check, at, ::elapsed)
                        Kind.TCP -> tcp(check, at, timeoutMillis, running, ::elapsed)
                        Kind.HTTPS -> https(check, at, timeoutMillis, running, ::elapsed)
                    }
                } catch (e: IOException) {
                    failure(e, at, elapsed())
                } catch (_: RuntimeException) {
                    Measurement(Outcome.ERROR, at, elapsed())
                },
            )
        }
        try {
            return withTimeoutOrNull(timeoutMillis.toLong()) { result.await() } ?: Measurement(Outcome.TIMEOUT, at, elapsed())
        } catch (e: CancellationException) {
            throw e
        } finally {
            running.close()
        }
    }

    /** Closes the connection of a test that was cancelled or took too long, also when it is only being opened. */
    private class Running {
        private var close: (() -> Unit)? = null
        private var closed = false

        fun set(action: () -> Unit) {
            val now = synchronized(this) {
                close = action
                closed
            }
            if (now) action()
        }

        fun close() {
            val action = synchronized(this) {
                closed = true
                close
            } ?: return
            // Closing can use the network, which Android does not allow on the main thread.
            thread(isDaemon = true, name = "probe-close") {
                try {
                    action()
                } catch (_: Exception) {
                    // It is closed or was never open.
                }
            }
        }
    }

    private fun dns(check: Check, at: Long, elapsed: () -> Long): Measurement {
        val answer = InetAddress.getAllByName(check.host)
        val millis = elapsed()
        return Measurement(Outcome.OK, at, millis, answer.mapNotNull(::text).distinct().sorted())
    }

    private fun tcp(check: Check, at: Long, timeout: Int, running: Running, elapsed: () -> Long): Measurement {
        val address = InetAddress.getByName(check.host)
        // Only whether the port answers is tested: nothing is sent.
        // nosemgrep: kotlin.lang.security.unencrypted-socket.unencrypted-socket
        Socket(Proxy.NO_PROXY).use { socket ->
            running.set { socket.close() }
            socket.connect(InetSocketAddress(address, check.port), timeout)
            return Measurement(Outcome.OK, at, elapsed(), listOfNotNull(text(address)))
        }
    }

    private fun https(check: Check, at: Long, timeout: Int, running: Running, elapsed: () -> Long): Measurement {
        val connection = URL(check.url).openConnection(Proxy.NO_PROXY) as HttpsURLConnection
        running.set { connection.disconnect() }
        try {
            socketFactory?.let { connection.sslSocketFactory = it }
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Connection", "close")
            val status = connection.responseCode
            val millis = elapsed()
            if (status < 0) return Measurement(Outcome.ERROR, at, millis)
            return Measurement(
                Outcome.OK, at, millis, status = status, tls = connection.cipherSuite,
                certificate = (connection.serverCertificates.firstOrNull() as? X509Certificate)?.describe(),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun failure(e: IOException, at: Long, millis: Long): Measurement = when {
        e is UnknownHostException -> Measurement(Outcome.NAME_NOT_FOUND, at, millis)
        e is SocketTimeoutException -> Measurement(Outcome.TIMEOUT, at, millis)
        e is SSLException && certificateProblem(e, at) != null -> {
            val (problem, certificate) = certificateProblem(e, at)!!
            Measurement(Outcome.TLS_FAILED, at, millis, certificate = certificate?.describe(), certificateProblem = problem)
        }
        e is SSLException -> Measurement(Outcome.TLS_FAILED, at, millis)
        e is NoRouteToHostException || e.says("EHOSTUNREACH") || e.says("ENETUNREACH") || e.says("unreachable") -> Measurement(Outcome.UNREACHABLE, at, millis)
        e.says("ETIMEDOUT") || e.says("timed out") -> Measurement(Outcome.TIMEOUT, at, millis)
        e is ConnectException -> Measurement(Outcome.REFUSED, at, millis)
        else -> Measurement(Outcome.ERROR, at, millis)
    }

    private fun Throwable.says(text: String) = causes().any { it.message?.contains(text, ignoreCase = true) == true }

    /** Reads why the system refused a certificate. The check itself is never repeated or loosened. */
    private fun certificateProblem(e: SSLException, at: Long): Pair<CertificateProblem, X509Certificate?>? {
        val causes = e.causes().toList()
        val certificate = causes.filterIsInstance<CertPathValidatorException>().firstNotNullOfOrNull { it.certPath?.certificates?.firstOrNull() as? X509Certificate }
        val problem = when {
            causes.any { it is CertificateExpiredException } || certificate != null && certificate.notAfter.time < at -> CertificateProblem.EXPIRED
            causes.any { it is CertificateNotYetValidException } || certificate != null && certificate.notBefore.time > at -> CertificateProblem.NOT_YET_VALID
            e is SSLPeerUnverifiedException || causes.any { it is CertificateException && (it.message?.contains("subject alternative", true) == true || it.message?.contains("No name matching", true) == true) } -> CertificateProblem.WRONG_NAME
            causes.any { it is CertPathValidatorException || it is java.security.cert.CertPathBuilderException || it.message?.contains("trust anchor", true) == true } -> CertificateProblem.UNTRUSTED
            causes.any { it is CertificateException } -> CertificateProblem.OTHER
            else -> return null
        }
        return problem to certificate
    }

    private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { it.cause }.take(10)

    private fun X509Certificate.describe() = Certificate(subjectX500Principal.name.oneLine(300), issuerX500Principal.name.oneLine(300), notBefore.time, notAfter.time)

    private fun text(address: InetAddress): String? = address.hostAddress?.substringBefore('%')?.let(::canonicalAddress)
}
