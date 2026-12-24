package com.voltikhealth.app.ui.common

import android.content.res.Resources
import android.graphics.Canvas as PdfCanvas
import android.graphics.Paint
import android.graphics.Path as PdfPath
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.withTranslation
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseUnit
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.inText
import com.voltikhealth.app.domain.number
import com.voltikhealth.app.domain.shareText
import com.voltikhealth.app.domain.text as unitText
import com.voltikhealth.app.domain.typicalDay
import java.io.OutputStream

/**
 * A report on one A4 page, drawn on the phone: nothing leaves it until the person sends the
 * file. Black on white with the brand's colours only where they mean something.
 */
class ReportPdf(private val res: Resources, private val units: GlucoseUnit) {
    private var y = 0f

    fun write(r: Report, who: String, technical: Boolean, out: OutputStream) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create())
        draw(page.canvas, r, who, technical)
        doc.finishPage(page)
        doc.writeTo(out)
        doc.close()
    }

    internal fun draw(c: PdfCanvas, r: Report, who: String, technical: Boolean) {
        c.drawColor(android.graphics.Color.WHITE)
        y = MARGIN
        text(c, "Voltik", 20f, bold = true, color = AQUA)
        text(c, res.getString(R.string.pdf_title) + ", " + r.title, 18f, bold = true)
        if (who.isNotBlank()) text(c, who, 12f, color = GREY)
        y += 14
        val s = r.stats
        val numbers = listOf(
            "${s.timeInRangePct}%" to res.getString(R.string.kpi_tir), units.unitText(s.meanMgDl) to res.getString(R.string.pdf_mean),
            "${s.lowEpisodes}" to res.getString(R.string.kpi_lows), "${s.highEpisodes}" to res.getString(R.string.kpi_highs),
        )
        val w = (WIDTH - 2 * MARGIN) / 4
        numbers.forEachIndexed { i, (value, label) ->
            c.drawText(value, MARGIN + i * w, y + 16, paint(if (value.length > 8) 14f else 18f, true, INK))
            StaticLayout.Builder.obtain(label, 0, label.length, TextPaint(paint(10f, false, GREY)), (w - 8).toInt()).build().let { l -> c.withTranslation(MARGIN + i * w, y + 22) { l.draw(this) } }
        }
        y += 58
        ranges(c, s)
        if (r.typicalDay.isNotEmpty()) typical(c, r.typicalDay)
        text(c, res.getString(R.string.report_iris_summary), 13f, bold = true)
        y += 2
        (if (technical) r.technical else r.simple).forEach { text(c, units.inText(it).replace("**", ""), 11f); y += 4 }
        y = maxOf(y + 8, HEIGHT - MARGIN - 34)
        text(c, res.getString(R.string.pdf_note), 9f, color = GREY)
    }

    private fun paint(size: Float, bold: Boolean, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        this.color = color
    }

    private fun text(c: PdfCanvas, t: String, size: Float, bold: Boolean = false, color: Int = INK) {
        val l = StaticLayout.Builder.obtain(t, 0, t.length, TextPaint(paint(size, bold, color)), (WIDTH - 2 * MARGIN).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        c.withTranslation(MARGIN, y) { l.draw(this) }
        y += l.height + 2
    }

    /** One bar with every range, and each one written with its share. */
    private fun ranges(c: PdfCanvas, s: PeriodStats) {
        val below = s.belowPct ?: return; val above = s.abovePct ?: return
        val veryLow = s.veryLowPct ?: 0; val veryHigh = s.veryHighPct ?: 0
        text(c, res.getString(R.string.file_ranges), 13f, bold = true)
        y += 4
        val parts = listOfNotNull(
            if (s.veryLowPct != null) Triple("<${units.number(54)}", veryLow, DEEP_RED) else null,
            Triple(if (s.veryLowPct != null) "${units.number(54)}–${units.number(69)}" else "<${units.number(70)}", below - veryLow, RED),
            Triple("${units.number(70)}–${units.number(180)}", s.timeInRangePct, AQUA),
            Triple(if (s.veryHighPct != null) "${units.number(181)}–${units.number(250)}" else ">${units.number(180)}", above - veryHigh, AMBER),
            if (s.veryHighPct != null) Triple(">${units.number(250)}", veryHigh, DEEP_AMBER) else null,
        )
        val full = WIDTH - 2 * MARGIN
        var x = MARGIN
        parts.forEach { (_, pct, color) -> val w = full * pct / 100f; c.drawRect(x, y, x + w, y + 16, Paint().apply { this.color = color }); x += w }
        y += 32
        val w = full / parts.size
        parts.forEachIndexed { i, (label, pct, color) ->
            c.drawRect(MARGIN + i * w, y - 8, MARGIN + i * w + 8, y, Paint().apply { this.color = color })
            c.drawText(shareText(pct, if (color == RED && below == 0) s.lowEpisodes else if (color == AMBER && above == 0) s.highEpisodes else 0), MARGIN + i * w + 12, y, paint(11f, true, INK))
            c.drawText("$label ${units.label}", MARGIN + i * w, y + 13, paint(8.5f, false, GREY))
        }
        y += 30
    }

    private fun typical(c: PdfCanvas, day: List<List<Int>>) {
        text(c, res.getString(R.string.file_typical), 13f, bold = true)
        text(c, res.getString(R.string.file_typical_sub), 9f, color = GREY)
        y += 6
        val h = 150f; val left = MARGIN + 28; val right = WIDTH - MARGIN
        val top = if (day.any { it[4] > 250 }) 350f else 250f
        fun px(i: Int) = left + (right - left) * i / (day.size - 1)
        fun py(v: Int) = y + h * (1 - (v.toFloat().coerceIn(40f, top) - 40f) / (top - 40f))
        c.drawRect(left, py(180), right, py(70), Paint().apply { color = 0xFFE9F8F4.toInt() })
        fun band(lo: Int, hi: Int, color: Int) {
            val p = PdfPath()
            day.forEachIndexed { i, v -> if (i == 0) p.moveTo(px(i), py(v[hi])) else p.lineTo(px(i), py(v[hi])) }
            day.indices.reversed().forEach { p.lineTo(px(it), py(day[it][lo])) }
            p.close()
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        }
        band(0, 4, 0x557DB9EC); band(1, 3, 0x997DB9EC.toInt())
        val line = PdfPath()
        day.forEachIndexed { i, v -> if (i == 0) line.moveTo(px(i), py(v[2])) else line.lineTo(px(i), py(v[2])) }
        c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; style = Paint.Style.STROKE; strokeWidth = 2f })
        val small = paint(9f, false, GREY)
        listOf(70, 180).forEach { v ->
            c.drawLine(left, py(v), right, py(v), Paint().apply { color = 0xFFB9C4D0.toInt(); strokeWidth = .7f })
            c.drawText(units.number(v), MARGIN, py(v) + 3, small)
        }
        listOf(0, 6, 12, 18, 24).forEach { hr -> c.drawText("${hr}h", px(hr) - if (hr == 24) 14 else 5, y + h + 12, small) }
        y += h + 26
    }

    private companion object {
        const val WIDTH = 595
        const val HEIGHT = 842
        const val MARGIN = 44f
        const val INK = 0xFF0B2545.toInt()
        const val GREY = 0xFF5B6B7C.toInt()
        const val AQUA = 0xFF1EA885.toInt()
        const val RED = 0xFFE5695E.toInt()
        const val DEEP_RED = 0xFF9E1C14.toInt()
        const val AMBER = 0xFFF2B04C.toInt()
        const val DEEP_AMBER = 0xFFB86A00.toInt()
    }
}
