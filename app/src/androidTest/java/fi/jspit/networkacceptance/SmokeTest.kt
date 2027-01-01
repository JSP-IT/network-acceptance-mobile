package fi.jspit.networkacceptance

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.networkacceptance.core.CertificateProblem
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.Kind
import fi.jspit.networkacceptance.core.NetworkProber
import fi.jspit.networkacceptance.core.Outcome
import fi.jspit.networkacceptance.core.Verdict
import fi.jspit.networkacceptance.device.NetworkReader
import fi.jspit.networkacceptance.device.PdfReport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

/** The real application on an emulated phone, against servers inside the same phone. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val local = InetAddress.getByName("127.0.0.1")

    private fun click(tag: String, scroll: Boolean = false) {
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(tag).run { if (scroll) performScrollTo() else this }.performClick()
    }

    private fun type(tag: String, text: String) {
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
    }

    @Test
    fun testsAPortAndWritesAReport() {
        // A port to test, on the phone itself.
        // nosemgrep: kotlin.lang.security.unencrypted-socket.unencrypted-socket
        ServerSocket(0, 5, local).use { server ->
            click("newSession")
            type("name", "Smoke")
            type("authorization", "Own phone")
            click("save", scroll = true)
            click("addCheck")
            type("target", "127.0.0.1")
            type("port", server.localPort.toString())
            click("save", scroll = true)
            rule.waitUntil(20_000) { runBlocking { appContainer().repository.sessions.first().firstOrNull()?.let { appContainer().repository.checks(it.session.id).first().size } == 1 } }
            click("start")
            click("allowed")
            click("confirmStart")
            rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("export")).fetchSemanticsNodes().isNotEmpty() }
        }
        val repository = appContainer().repository
        val run = runBlocking { repository.runs(repository.sessions.first().first().session.id).first().first() }
        assertEquals(Verdict.PASS, run.results.single().evaluation.verdict)
        val file = File(context.cacheDir, "smoke.pdf").apply { writeBytes(PdfReport(context.resources, "test").write(run)) }
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertEquals(1, it.pageCount) }
    }

    private fun appContainer() = (rule.activity.application as App).container

    /** The words of a refused certificate differ between Java and Android, so the reasons are tested here too. */
    @Test
    fun badCertificatesAreRefused() {
        val authority = HeldCertificate.Builder().certificateAuthority(0).build()
        val trusting = HandshakeCertificates.Builder().addTrustedCertificate(authority.certificate).build().sslSocketFactory()

        fun probe(held: HeldCertificate, trusted: Boolean) = MockWebServer().use { server ->
            server.useHttps(HandshakeCertificates.Builder().heldCertificate(held).build().sslSocketFactory())
            server.enqueue(MockResponse(code = 200))
            server.start(local, 0)
            val prober = NetworkProber(socketFactory = trusting.takeIf { trusted })
            runBlocking { prober.probe(Check(Kind.HTTPS, "w", "127.0.0.1", server.port), 10_000) }
        }

        fun certificate(name: String) = HeldCertificate.Builder().addSubjectAlternativeName(name).signedBy(authority)
        val good = probe(certificate("127.0.0.1").build(), trusted = true)
        assertEquals(Outcome.OK to 200, good.outcome to good.status)
        val unknown = probe(certificate("127.0.0.1").build(), trusted = false)
        assertEquals(Outcome.TLS_FAILED to CertificateProblem.UNTRUSTED, unknown.outcome to unknown.certificateProblem)
        assertNull(unknown.status)
        val expired = probe(certificate("127.0.0.1").validityInterval(0, 86_400_000).build(), trusted = true)
        assertEquals(Outcome.TLS_FAILED to CertificateProblem.EXPIRED, expired.outcome to expired.certificateProblem)
        val otherName = probe(certificate("other.example").build(), trusted = true)
        assertEquals(Outcome.TLS_FAILED to CertificateProblem.WRONG_NAME, otherName.outcome to otherName.certificateProblem)
    }

    @Test
    fun theWifiNameIsNotReadWithoutPermission() {
        assertNull(NetworkReader(context).read(withWifiName = true).wifiName)
    }
}
