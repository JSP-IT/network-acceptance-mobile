package fi.jspit.networkacceptance.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.sampleRun
import fi.jspit.networkacceptance.device.PdfReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/** The pages are drawn here on pictures. Robolectric has no PDF writer, so SmokeTest writes the real file on a phone. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfReportTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.of("Europe/Helsinki")

    /** The lowest row above the footer that has something on it. */
    private fun lastRow(draw: (Canvas) -> Unit): Int {
        val page = Bitmap.createBitmap(PdfReport.PAGE_WIDTH, PdfReport.PAGE_HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        draw(Canvas(page))
        val row = IntArray(page.width)
        return (page.height - 53 downTo 0).firstOrNull { y ->
            page.getPixels(row, 0, page.width, 0, y, page.width, 1)
            row.any { it != Color.WHITE }
        } ?: -1
    }

    @Test
    fun `one page for a small run and more for a large one`() {
        val run = sampleRun()
        val report = PdfReport(context.resources, "0.1.0", zone)
        assertTrue(lastRow(report.pages(run).single()) > 300)
        val large = run.copy(results = List(12) { run.results }.flatten(), conclusion = "A line of text.\n".repeat(60))
        val pages = report.pages(large)
        assertTrue(pages.size >= 4)
        // Nothing runs into the footer.
        pages.map(::lastRow).forEach { assertTrue("$it", it in 1..PdfReport.PAGE_HEIGHT - 62) }
    }

    @Test
    @Config(qualifiers = "fi")
    fun `words follow the language`() {
        val texts = Texts(context.resources, zone)
        val r = sampleRun().results
        assertEquals("ei yhteyttä", texts.expected(r[2].check))
        assertEquals("ei vastausta aikarajassa", texts.measured(r[2].check, r[2].measurement))
        assertEquals("Verkon vastaanottotesti", context.getString(R.string.app_name))
        assertTrue(texts.certificate(r[1].measurement!!)!!.contains("myöntäjä Example CA"))
    }
}
