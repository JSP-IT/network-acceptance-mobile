package fi.jspit.networkacceptance.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.core.Certificate
import fi.jspit.networkacceptance.core.CertificateProblem
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.ExportOptions
import fi.jspit.networkacceptance.core.Kind
import fi.jspit.networkacceptance.core.Measurement
import fi.jspit.networkacceptance.core.NetworkInfo
import fi.jspit.networkacceptance.core.Outcome
import fi.jspit.networkacceptance.core.Prober
import fi.jspit.networkacceptance.core.Result
import fi.jspit.networkacceptance.core.Run
import fi.jspit.networkacceptance.core.Transport
import fi.jspit.networkacceptance.core.evaluate
import fi.jspit.networkacceptance.core.reduced
import fi.jspit.networkacceptance.core.toJson
import fi.jspit.networkacceptance.data.AcceptanceDatabase
import fi.jspit.networkacceptance.data.SessionEntity
import fi.jspit.networkacceptance.data.ThemeMode
import fi.jspit.networkacceptance.device.PdfReport
import fi.jspit.networkacceptance.ui.theme.AppTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.util.TimeZone

/**
 * Draws the pictures of the README into docs/screenshots, and in Finnish into docs/screenshots/fi. Skipped in ordinary
 * test runs: `./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"`. All data is invented.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val output = System.getProperty("networkacceptance.screenshots")
    private val at = 1_798_617_600_000L
    private val day = 24 * 60 * 60 * 1000L
    private lateinit var db: AcceptanceDatabase
    private lateinit var container: AppContainer
    private lateinit var nav: NavHostController
    private var sessionId = 0L
    private var runId = 0L

    @Before
    fun setUp() {
        assumeTrue("Pictures are drawn only with -Pscreenshots", output != null)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Helsinki"))
        db = AcceptanceDatabase.open(context, null)
        // The third test never ends, for the picture of a running session.
        container = AppContainer(context, db, prober = Prober { c, _ -> samples(false).firstOrNull { it.first.target == c.target && c.kind != Kind.TCP }?.second ?: awaitCancellation() }, clock = { at })
    }

    @After fun tearDown() {
        if (::db.isInitialized) db.close()
    }

    private fun samples(fi: Boolean): List<Pair<Check, Measurement>> {
        fun t(en: String, suomi: String) = if (fi) suomi else en
        val authority = "CN=Example CA,O=Example"
        return listOf(
            Check(Kind.DNS, t("Name of the file server", "Tiedostopalvelimen nimi"), "files.example", addresses = listOf("192.0.2.20")) to Measurement(Outcome.OK, at, 14, listOf("192.0.2.20")),
            Check(Kind.HTTPS, t("Customer portal", "Asiakasportaali"), "portal.example", path = "/health", maxMillis = 1000, minCertificateDays = 30) to
                Measurement(Outcome.OK, at, 182, status = 200, certificate = Certificate("CN=portal.example", authority, at - 20 * day, at + 214 * day)),
            Check(Kind.TCP, t("Database is closed to the office", "Tietokanta on suljettu toimistolta"), "192.0.2.30", 5432, reachable = false) to Measurement(Outcome.TIMEOUT, at, 5000),
            Check(Kind.HTTPS, t("Printer management", "Tulostimen hallinta"), "printer.example") to
                Measurement(Outcome.TLS_FAILED, at, 41, certificate = Certificate("CN=printer.example", "CN=printer.example", at - 800 * day, at - 70 * day), certificateProblem = CertificateProblem.EXPIRED),
            Check(Kind.TCP, t("Printer", "Tulostin"), "192.0.2.41", 9100) to Measurement(Outcome.OK, at, 6, listOf("192.0.2.41")),
        )
    }

    private fun run(fi: Boolean) = Run(
        0, sessionId, if (fi) "Uusi toimisto, verkko" else "New office, network", if (fi) "Esimerkki Oy, Tampere" else "Example Ltd, Tampere", if (fi) "Maija Testaaja" else "Mary Tester",
        if (fi) "Tilaus 1234, Esimerkki Oy" else "Order 1234, Example Ltd", at, at + 7000,
        NetworkInfo(Transport.WIFI, addresses = listOf("192.0.2.57/24"), gateways = listOf("192.0.2.1"), dnsServers = listOf("192.0.2.1"), wifiFrequencyMhz = 5180, wifiSignalDbm = -52, wifiSpeedMbps = 866),
        samples(fi).map { (c, m) -> Result(c, m, evaluate(c, m)) },
        if (fi) "Tulostimen varmenne on uusittava ennen hyväksyntää. Muuten verkko toimii sovitusti." else "The certificate of the printer must be renewed before acceptance. Otherwise the network works as agreed.",
    )

    private fun data(fi: Boolean) = runBlocking {
        val r = container.repository
        val example = run(fi)
        val old = r.save(SessionEntity(name = if (fi) "Varaston Wi-Fi" else "Warehouse Wi-Fi", site = example.site, tester = example.tester, authorization = example.authorization, timeoutSeconds = 5, createdAt = 0))
        r.saveRun(example.copy(sessionId = old, startedAt = at - 9 * day, results = example.results.filter { it.evaluation.verdict.name == "PASS" }))
        sessionId = r.save(SessionEntity(name = example.sessionName, site = example.site, tester = example.tester, authorization = example.authorization, timeoutSeconds = 5, createdAt = 0))
        samples(fi).forEach { r.addCheck(sessionId, it.first) }
        runId = r.saveRun(example.copy(sessionId = sessionId))
    }

    private fun show(route: String, dark: Boolean = false) {
        rule.setContent {
            nav = rememberNavController()
            AppTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { AppNavigation(container, nav) }
        }
        rule.waitForIdle()
        if (route != "sessions") rule.runOnIdle { nav.navigate(route) }
    }

    private fun capture(name: String, fi: Boolean, ready: String) {
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag(ready)).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        captureScreenRoboImage(target(name, fi).path)
    }

    private fun target(name: String, fi: Boolean) = File(if (fi) File(output, "fi") else File(output!!), "$name.png").apply { parentFile!!.mkdirs() }

    private fun sessions(fi: Boolean) {
        data(fi)
        show("sessions")
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(run(fi).sessionName)).fetchSemanticsNodes().isNotEmpty() }
        capture("01-sessions", fi, "newSession")
    }

    private fun session(fi: Boolean) {
        data(fi)
        show("session/$sessionId")
        capture("02-session", fi, "addCheck")
    }

    private fun check(fi: Boolean) {
        data(fi)
        val id = runBlocking { container.repository.checks(sessionId).first()[1].id }
        show("session/$sessionId/check/$id")
        capture("03-test", fi, "days")
    }

    private fun start(fi: Boolean) {
        data(fi)
        show("session/$sessionId")
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("start")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithTag("start").performClick()
        capture("04-start", fi, "allowed")
    }

    private fun result(fi: Boolean) {
        data(fi)
        show("run/$runId")
        capture("05-results", fi, "export")
    }

    private fun dark(fi: Boolean) {
        data(fi)
        show("run/$runId", dark = true)
        capture("06-results-dark", fi, "export")
    }

    private fun export(fi: Boolean) {
        data(fi)
        show("run/$runId")
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("export")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("export").performClick()
        capture("07-share", fi, "includeAddresses")
    }

    /** The first page of the PDF report, drawn on a picture. */
    private fun pdf(fi: Boolean) {
        val bitmap = Bitmap.createBitmap(PdfReport.PAGE_WIDTH * 2, PdfReport.PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val canvas = Canvas(bitmap).apply { scale(2f, 2f) }
        PdfReport(context.resources, "0.1.0", ZoneId.of("Europe/Helsinki")).pages(run(fi).reduced(ExportOptions())).first()(canvas)
        target("08-report", fi).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun sessions() = sessions(false)
    @Test @Config(qualifiers = FI) fun sessionsFi() = sessions(true)
    @Test fun session() = session(false)
    @Test @Config(qualifiers = FI) fun sessionFi() = session(true)
    @Test fun check() = check(false)
    @Test @Config(qualifiers = FI) fun checkFi() = check(true)
    @Test fun start() = start(false)
    @Test @Config(qualifiers = FI) fun startFi() = start(true)
    @Test fun result() = result(false)
    @Test @Config(qualifiers = FI) fun resultFi() = result(true)
    @Test @Config(qualifiers = "w411dp-h891dp-night-xxhdpi") fun dark() = dark(false)
    @Test @Config(qualifiers = "fi-w411dp-h891dp-night-xxhdpi") fun darkFi() = dark(true)
    @Test fun export() = export(false)
    @Test @Config(qualifiers = FI) fun exportFi() = export(true)
    @Test fun pdf() = pdf(false)

    /** The example for docs/report-format.md. */
    @Test fun json() = File(output!!).resolveSibling("example-report.json").writeText(run(false).reduced(ExportOptions()).toJson("0.1.0", ZoneId.of("Europe/Helsinki")))
    @Test @Config(qualifiers = FI) fun pdfFi() = pdf(true)
}

private const val FI = "fi-w411dp-h891dp-xxhdpi"
