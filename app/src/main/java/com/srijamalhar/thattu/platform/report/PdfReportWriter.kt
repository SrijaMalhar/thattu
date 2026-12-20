package com.srijamalhar.thattu.platform.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.srijamalhar.thattu.core.inspection.Severity
import com.srijamalhar.thattu.core.report.FlatReport
import java.io.File

/**
 * Draws a [FlatReport] onto A4 pages with Android's own PdfDocument: no library, nothing leaves the
 * phone. Page one carries the summary and the seal QR; findings flow across as many pages as needed.
 */
private const val W = 595 // A4 in points
private const val H = 842
private const val M = 40f
private val RED = Color.rgb(185, 28, 28)
private val AMBER = Color.rgb(161, 98, 7)
private val GREEN = Color.rgb(21, 128, 61)
private val GREY = Color.rgb(100, 116, 139)

object PdfReportWriter {

    fun write(report: FlatReport, out: File): File {
        val doc = PdfDocument()
        val pen = Pen(doc)

        pen.text(report.title, 20f, bold = true)
        pen.gap(4f)
        for ((k, v) in report.details) pen.text("$k: $v", 10f)
        pen.gap(10f)

        // Summary chips and the seal QR side by side.
        val top = pen.y
        pen.text("Defects: ${report.defects}    To check: ${report.checks}    Fine: ${report.fine}", 13f, bold = true, color = RED)
        pen.gap(4f)
        pen.text("Defect: likely a real fault (70% or more).  To check: borderline (30 to 70%).  Fine: below 30%.", 8.5f, color = GREY)
        drawQr(pen.canvas, report.sealPayload, W - M - 130f, top - 12f, 130f)
        pen.y = maxOf(pen.y, top + 130f)
        pen.gap(8f)

        for (room in report.rooms) {
            pen.ensure(60f)
            pen.text(room.name, 14f, bold = true)
            pen.rule()
            for (item in room.items) {
                pen.ensure(32f)
                val (label, color) = when (item.severity) {
                    Severity.DEFECT -> "DEFECT" to RED
                    Severity.CHECK -> "CHECK" to AMBER
                    Severity.OK -> "FINE" to GREEN
                }
                pen.columns(listOf(label to 62f, item.what to 130f, item.where to 110f, item.reading to 150f), 9.5f, color)
                pen.text("${item.date} · record ${item.hash}", 7.5f, color = GREY, indent = 62f)
                pen.gap(2f)
            }
            pen.gap(8f)
        }

        pen.ensure(120f)
        pen.text("Why this report can be trusted", 12f, bold = true)
        pen.rule()
        for (line in report.trust) pen.wrapped(line, 8.5f)

        pen.finish()
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }

    private fun drawQr(canvas: Canvas, payload: String, x: Float, y: Float, size: Float) {
        val m = QRCodeWriter().encode(
            payload, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 1),
        )
        val cell = size / m.width
        val black = Paint().apply { color = Color.BLACK }
        for (j in 0 until m.height) for (i in 0 until m.width) {
            if (m[i, j]) canvas.drawRect(x + i * cell, y + j * cell, x + (i + 1) * cell + 0.3f, y + (j + 1) * cell + 0.3f, black)
        }
    }
}

/** A cursor down the page that starts a new page when it runs out of room. */
private class Pen(private val doc: PdfDocument) {
    private var number = 0
    private lateinit var page: PdfDocument.Page
    lateinit var canvas: Canvas
    var y = 0f

    init {
        newPage()
    }

    private fun newPage() {
        if (number > 0) doc.finishPage(page)
        number++
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, number).create())
        canvas = page.canvas
        y = M + 10f
        val foot = paint(7.5f, false, GREY)
        canvas.drawText("Thattu · page $number · verify at ${FlatReport.VERIFY_URL}", M, H - 20f, foot)
    }

    fun finish() = doc.finishPage(page)

    fun ensure(room: Float) {
        if (y + room > H - 40f) newPage()
    }

    fun gap(h: Float) {
        y += h
    }

    fun text(s: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK, indent: Float = 0f) {
        ensure(size + 4f)
        y += size
        canvas.drawText(s, M + indent, y, paint(size, bold, color))
        y += size * 0.35f
    }

    /** Breaks a long line on spaces; a hash with no spaces is broken by characters. */
    fun wrapped(s: String, size: Float) {
        val p = paint(size, false, Color.BLACK)
        val width = W - 2 * M
        var line = ""
        for (word in s.split(" ")) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(next) <= width) {
                line = next
            } else {
                if (line.isNotEmpty()) text(line, size)
                var rest = word
                while (p.measureText(rest) > width) {
                    val n = p.breakText(rest, true, width, null)
                    text(rest.take(n), size)
                    rest = rest.drop(n)
                }
                line = rest
            }
        }
        if (line.isNotEmpty()) text(line, size)
    }

    fun columns(cells: List<Pair<String, Float>>, size: Float, firstColor: Int) {
        ensure(size + 4f)
        y += size
        var x = M
        cells.forEachIndexed { i, (s, w) ->
            val p = paint(size, i == 0, if (i == 0) firstColor else Color.BLACK)
            val n = p.breakText(s, true, w - 6f, null)
            canvas.drawText(if (n < s.length) s.take(maxOf(0, n - 1)) + "…" else s, x, y, p)
            x += w
        }
        y += size * 0.35f
    }

    fun rule() {
        canvas.drawLine(M, y + 2f, W - M, y + 2f, paint(1f, false, GREY))
        y += 8f
    }

    private fun paint(size: Float, bold: Boolean, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}
}
