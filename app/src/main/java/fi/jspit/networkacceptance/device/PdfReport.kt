package fi.jspit.networkacceptance.device

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.Result
import fi.jspit.networkacceptance.core.Run
import fi.jspit.networkacceptance.core.Verdict
import fi.jspit.networkacceptance.core.totals
import fi.jspit.networkacceptance.ui.Texts
import java.io.ByteArrayOutputStream
import java.time.ZoneId

/** Draws the report on A4 pages with the PDF writer of Android. Always light, for paper. */
class PdfReport(private val res: Resources, private val version: String, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val texts = Texts(res, zone)

    private class Block(val height: Int, val draw: (Canvas) -> Unit)

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()

    private fun text(text: String, paint: TextPaint, after: Int): Block {
        val l = layout(text, paint, WIDTH)
        return Block(l.height + after) { l.draw(it) }
    }

    private fun row(label: String, value: String, after: Int = 4, indent: Int = 0): Block {
        val left = layout(label, paint(9.5f, GREY), LABEL - 8)
        val right = layout(value, paint(9.5f), WIDTH - LABEL - indent)
        return Block(maxOf(left.height, right.height) + after) { c ->
            c.withTranslation(indent.toFloat(), 0f) { left.draw(this) }
            c.withTranslation((LABEL + indent).toFloat(), 0f) { right.draw(this) }
        }
    }

    private fun result(number: Int, r: Result): Block {
        val color = colorOf(r.evaluation.verdict)
        val rows = buildList {
            add(row(res.getString(R.string.expected), texts.expected(r.check), indent = INDENT))
            add(row(res.getString(R.string.measured), texts.measured(r.check, r.measurement), indent = INDENT))
            r.measurement?.let(texts::certificate)?.let { add(row(res.getString(R.string.certificate), it, indent = INDENT)) }
        }
        val verdictPaint = paint(10f, color, bold = true)
        val verdict = texts.verdict(r.evaluation.verdict)
        val verdictWidth = verdictPaint.measureText(verdict).toInt() + 1
        val head = layout("$number. ${r.check.name}", paint(10.5f, bold = true), WIDTH - INDENT - verdictWidth - 12)
        val target = layout(
            (listOf("${texts.kind(r.check.kind)}  ${r.check.target}") + r.evaluation.reasons.map(texts::reason)).joinToString("  •  "),
            paint(9.5f, GREY), WIDTH - INDENT,
        )
        val height = head.height + 2 + target.height + 5 + rows.sumOf { it.height }
        return Block(height + 10) { c ->
            c.drawRect(0f, 0f, 3f, height.toFloat(), Paint().apply { this.color = color })
            c.withTranslation(INDENT.toFloat(), 0f) { head.draw(this) }
            c.drawText(verdict, (WIDTH - verdictWidth).toFloat(), -verdictPaint.ascent(), verdictPaint)
            c.withTranslation(INDENT.toFloat(), head.height + 2f) { target.draw(this) }
            var y = head.height + 2 + target.height + 5
            rows.forEach { b ->
                c.withTranslation(0f, y.toFloat()) { b.draw(this) }
                y += b.height
            }
        }
    }

    private fun blocks(run: Run): List<Block> = buildList {
        val totals = run.results.totals()
        add(text(res.getString(R.string.pdf_title), paint(9.5f, GREY), 4))
        add(text(run.sessionName, paint(20f, bold = true), 10))
        val resultPaint = paint(12f, if (totals.accepted) PASS else if (totals.fail > 0) FAIL else UNCLEAR, bold = true)
        add(text("${res.getString(if (totals.accepted) R.string.accepted else R.string.not_accepted)}: ${texts.totals(totals)}", resultPaint, 12))
        if (run.site.isNotBlank()) add(row(res.getString(R.string.session_site), run.site))
        if (run.tester.isNotBlank()) add(row(res.getString(R.string.session_tester), run.tester))
        add(row(res.getString(R.string.session_authorization), run.authorization))
        add(row(res.getString(R.string.pdf_started), texts.time(run.startedAt)))
        add(row(res.getString(R.string.pdf_finished), texts.time(run.finishedAt)))
        texts.network(run.network, withMissingName = false).forEach { (label, value) -> add(row(label, value)) }
        if (run.conclusion.isNotBlank()) {
            add(text(res.getString(R.string.conclusion), paint(13f, bold = true), 5).padded(10))
            // Paragraph by paragraph, so that a long one can continue on the next page.
            run.conclusion.lines().forEach { add(text(it.ifBlank { " " }, paint(10f), 3)) }
        }
        add(text(res.getString(R.string.results), paint(13f, bold = true), 8).padded(12))
        run.results.forEachIndexed { i, r -> add(result(i + 1, r)) }
    }

    private fun Block.padded(before: Int) = Block(height + before) { c -> c.withTranslation(0f, before.toFloat()) { draw(this) } }

    /** What to draw on each page, in points from the top left corner of the paper. */
    fun pages(run: Run): List<(Canvas) -> Unit> {
        val pages = mutableListOf(mutableListOf<Block>())
        var y = 0
        blocks(run).forEach { b ->
            if (y + b.height > HEIGHT && pages.last().isNotEmpty()) {
                pages += mutableListOf<Block>()
                y = 0
            }
            pages.last() += b
            y += b.height
        }
        return pages.mapIndexed { i, content ->
            { canvas ->
                canvas.withTranslation(MARGIN.toFloat(), MARGIN.toFloat()) {
                    content.forEach { b ->
                        b.draw(this)
                        translate(0f, b.height.toFloat())
                    }
                }
                footer(canvas, i + 1, pages.size)
            }
        }
    }

    fun write(run: Run): ByteArray {
        val document = PdfDocument()
        try {
            pages(run).forEachIndexed { i, draw ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, i + 1).create())
                draw(page.canvas)
                document.finishPage(page)
            }
            return ByteArrayOutputStream().also(document::writeTo).toByteArray()
        } finally {
            document.close()
        }
    }

    private fun footer(canvas: Canvas, page: Int, pages: Int) {
        val small = paint(8f, GREY)
        canvas.withTranslation(MARGIN.toFloat(), (PAGE_HEIGHT - 50).toFloat()) {
            drawLine(0f, 0f, WIDTH.toFloat(), 0f, Paint().apply { color = LINE })
            withTranslation(0f, 6f) { layout(res.getString(R.string.pdf_notice), small, WIDTH - 90).draw(this) }
            withTranslation(0f, 28f) { layout("${res.getString(R.string.app_name)} $version", small, WIDTH - 90).draw(this) }
            val number = res.getString(R.string.pdf_page, page, pages)
            drawText(number, WIDTH - small.measureText(number), 6 - small.ascent(), small)
        }
    }

    private fun colorOf(v: Verdict) = when (v) {
        Verdict.PASS -> PASS
        Verdict.FAIL -> FAIL
        Verdict.INCONCLUSIVE -> UNCLEAR
        Verdict.NOT_RUN -> GREY
    }

    companion object {
        // A4 in points.
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        private const val MARGIN = 44
        private const val WIDTH = PAGE_WIDTH - 2 * MARGIN
        private const val HEIGHT = PAGE_HEIGHT - MARGIN - 62
        private const val LABEL = 120
        private const val INDENT = 12
        private const val INK = Color.BLACK
        private val GREY = Color.rgb(85, 90, 95)
        private val LINE = Color.rgb(200, 205, 210)
        private val PASS = Color.rgb(27, 107, 58)
        private val FAIL = Color.rgb(179, 38, 30)
        private val UNCLEAR = Color.rgb(122, 79, 0)
    }
}
