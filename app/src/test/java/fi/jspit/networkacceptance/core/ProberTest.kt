package fi.jspit.networkacceptance.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

/** Real connections to disposable servers on this computer. */
class ProberTest {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).commonName("Test CA").build()
    private val trusting = HandshakeCertificates.Builder().addTrustedCertificate(authority.certificate).build()
    private val server = MockWebServer()
    private val prober = NetworkProber(socketFactory = trusting.sslSocketFactory())

    @After fun stop() = server.close()

    private fun probe(check: Check, timeout: Int = 5000, with: NetworkProber = prober) = runBlocking { with.probe(check, timeout) }

    private fun certificate(name: String = "localhost", build: HeldCertificate.Builder.() -> Unit = {}) =
        HeldCertificate.Builder().commonName("server").addSubjectAlternativeName(name).signedBy(authority).apply(build).build()

    private fun serve(held: HeldCertificate, response: MockResponse = MockResponse(code = 200)): Check {
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(held, authority.certificate).build().sslSocketFactory())
        server.enqueue(response)
        server.start(InetAddress.getByName("localhost"), 0)
        return Check(Kind.HTTPS, "web", "localhost", server.port, "/health")
    }

    @Test
    fun `https tells the status and the certificate`() {
        val m = probe(serve(certificate { duration(90, TimeUnit.DAYS) }))
        assertEquals(Outcome.OK, m.outcome)
        assertEquals(200, m.status)
        assertEquals("CN=Test CA", m.certificate?.issuer)
        assertTrue(m.certificate!!.daysLeft(m.at) in 89..90)
        val request = server.takeRequest()
        assertEquals("GET /health", "${request.method} ${request.url.encodedPath}")
        assertNull(request.headers["Cookie"])
    }

    @Test
    fun `redirects are results, not followed`() {
        val m = probe(serve(certificate(), MockResponse.Builder().code(302).addHeader("Location", "/elsewhere").build()))
        assertEquals(302, m.status)
        assertEquals(1, server.requestCount)
    }

    private fun refused(held: HeldCertificate, problem: CertificateProblem, with: NetworkProber = prober) {
        val m = probe(serve(held), with = with)
        assertEquals(Outcome.TLS_FAILED, m.outcome)
        assertEquals(problem, m.certificateProblem)
        assertNull(m.status)
        assertEquals("no request may go out", 0, server.requestCount)
    }

    @Test fun `an expired certificate`() = refused(certificate { validityInterval(0, 86_400_000) }, CertificateProblem.EXPIRED)

    @Test fun `a certificate from the future`() {
        val later = System.currentTimeMillis() + 86_400_000L
        refused(certificate { validityInterval(later, later * 2) }, CertificateProblem.NOT_YET_VALID)
    }

    @Test fun `an unknown issuer`() = refused(certificate(), CertificateProblem.UNTRUSTED, NetworkProber())

    @Test fun `another name`() {
        // The Java of the tests checks the name after the handshake, and Android too: both end without a request.
        refused(certificate("other.example"), CertificateProblem.WRONG_NAME)
    }

    @Test
    fun `tcp open and refused`() {
        val port = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { listening ->
            val m = probe(Check(Kind.TCP, "p", "127.0.0.1", listening.localPort))
            assertEquals(Outcome.OK, m.outcome)
            assertEquals(listOf("127.0.0.1"), m.addresses)
            listening.localPort
        }
        assertEquals(Outcome.REFUSED, probe(Check(Kind.TCP, "p", "127.0.0.1", port)).outcome)
    }

    @Test
    fun `a silent server is a timeout`() {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { silent ->
            val began = System.nanoTime()
            assertEquals(Outcome.TIMEOUT, probe(Check(Kind.HTTPS, "w", "127.0.0.1", silent.localPort), timeout = 300).outcome)
            assertTrue((System.nanoTime() - began) / 1_000_000 < 3000)
        }
    }

    @Test
    fun `cancelling closes the connection`() = runBlocking {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { silent ->
            val job = async(Dispatchers.IO) { prober.probe(Check(Kind.HTTPS, "w", "127.0.0.1", silent.localPort), 30_000) }
            val connection = withContext(Dispatchers.IO) { silent.accept() }
            delay(100)
            job.cancel()
            connection.soTimeout = 5000
            // The rest of the greeting, and then the end of the stream.
            withContext(Dispatchers.IO) { runCatching { while (connection.getInputStream().read() >= 0) Unit }.exceptionOrNull().let { assertFalse("still open", it is java.net.SocketTimeoutException) } }
        }
    }

    @Test
    fun names() {
        val m = probe(Check(Kind.DNS, "n", "localhost"))
        assertEquals(Outcome.OK, m.outcome)
        assertTrue(m.addresses.toString(), "127.0.0.1" in m.addresses || "::1" in m.addresses)
        assertEquals(Outcome.NAME_NOT_FOUND, probe(Check(Kind.DNS, "n", "missing.invalid")).outcome)
    }

    @Test
    fun `without a network nothing is tried`() {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { listening ->
            val m = probe(Check(Kind.TCP, "p", "127.0.0.1", listening.localPort), with = NetworkProber(hasNetwork = { false }))
            assertEquals(Outcome.NO_NETWORK, m.outcome)
        }
    }
}
