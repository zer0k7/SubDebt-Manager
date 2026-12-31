package com.subdebt.nativeapp.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.subdebt.nativeapp.data.DomainEventKind
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainReportSnapshot
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.io.OutputStream

object PdfReportGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val LINE_HEIGHT = 15f
    private const val COL_TYPE_X = MARGIN + 70f
    private const val COL_DESC_X = MARGIN + 146f
    private const val COL_DESC_WIDTH = 240f
    private const val AMOUNT_RIGHT_X = PAGE_WIDTH - MARGIN
    private const val MAX_DESC_LINES = 2
    private const val MAX_FALLBACK_CHARS = 56

    fun writeReportPdf(
        snapshot: DomainReportSnapshot,
        maskSensitive: Boolean,
        output: OutputStream,
    ) {
        val doc = PdfDocument()
        val titlePaint =
            Paint().apply {
                textSize = 18f
                isFakeBoldText = true
                color = Color.BLACK
            }
        val headPaint =
            Paint().apply {
                textSize = 10.5f
                isFakeBoldText = true
                color = Color.DKGRAY
            }
        val bodyPaint =
            Paint().apply {
                textSize = 9.5f
                color = Color.BLACK
            }
        val amountPaint =
            Paint().apply {
                textSize = 9.5f
                color = Color.BLACK
                textAlign = Paint.Align.RIGHT
            }
        val amountHeadPaint =
            Paint().apply {
                textSize = 10.5f
                isFakeBoldText = true
                color = Color.DKGRAY
                textAlign = Paint.Align.RIGHT
            }
        val mutedPaint =
            Paint().apply {
                textSize = 9f
                color = Color.GRAY
            }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var y = MARGIN + 18f

        fun drawFooter(
            c: Canvas,
            num: Int,
        ) {
            val footer = "SubDebt Offline Statement · ${snapshot.dateFrom} to ${snapshot.dateTo} · Page $num"
            c.drawText(footer, MARGIN, (PAGE_HEIGHT - 22).toFloat(), mutedPaint)
        }

        fun drawTableHeader(
            c: Canvas,
            startY: Float,
        ): Float {
            c.drawText("Date", MARGIN, startY, headPaint)
            c.drawText("Type", COL_TYPE_X, startY, headPaint)
            c.drawText("Description", COL_DESC_X, startY, headPaint)
            c.drawText("Amount (${snapshot.currency})", AMOUNT_RIGHT_X, startY, amountHeadPaint)
            c.drawLine(MARGIN, startY + 4f, AMOUNT_RIGHT_X, startY + 4f, mutedPaint)
            return startY + LINE_HEIGHT + 5f
        }

        fun nextPage() {
            drawFooter(canvas, pageNum)
            doc.finishPage(page)
            pageNum += 1
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = doc.startPage(pageInfo)
            canvas = page.canvas
            y = MARGIN + 18f
            y = drawTableHeader(canvas, y)
        }

        val periodLabel =
            "Period: ${DisplayFormatters.formatIsoDate(snapshot.dateFrom)} to " +
                DisplayFormatters.formatIsoDate(snapshot.dateTo)
        canvas.drawText("SubDebt Financial Statement", MARGIN, y, titlePaint)
        y += 20f
        canvas.drawText(periodLabel, MARGIN, y, bodyPaint)
        y += LINE_HEIGHT
        canvas.drawText("Self-recorded offline ledger. Not bank-verified.", MARGIN, y, mutedPaint)
        y += 22f

        val money = { minor: Long ->
            if (maskSensitive) "••••" else DisplayFormatters.formatMinorDisplay(minor, snapshot.currency)
        }
        canvas.drawText("Opening balance: ${money(snapshot.openingBalanceMinor)}", MARGIN, y, bodyPaint)
        y += LINE_HEIGHT
        val incomeLine =
            "Income: ${money(snapshot.incomeMinor)}    " +
                "Gross expense: ${money(snapshot.grossExpenseMinor)}    " +
                "Refunds: ${money(snapshot.refundsMinor)}"
        canvas.drawText(incomeLine, MARGIN, y, bodyPaint)
        y += LINE_HEIGHT
        val closingLine =
            "Net spent: ${money(snapshot.netSpentMinor)}    " +
                "Fees: ${money(snapshot.feesMinor)}    " +
                "Closing balance: ${money(snapshot.closingBalanceMinor)}"
        canvas.drawText(closingLine, MARGIN, y, bodyPaint)
        y += 22f

        y = drawTableHeader(canvas, y)
        for (ev in snapshot.events) {
            val description = formatDescription(ev, maskSensitive)
            val lines = wrapDescription(description, bodyPaint, COL_DESC_WIDTH, MAX_DESC_LINES)
            val rowHeight = lines.size * LINE_HEIGHT
            if (y + rowHeight > PAGE_HEIGHT - 56f) nextPage()
            val signedAmount = signedAmountForPdf(ev)
            canvas.drawText(ev.effectiveDate, MARGIN, y, bodyPaint)
            canvas.drawText(ev.kind.label.take(12), COL_TYPE_X, y, bodyPaint)
            canvas.drawText(money(signedAmount), AMOUNT_RIGHT_X, y, amountPaint)
            lines.forEachIndexed { idx, line ->
                canvas.drawText(line, COL_DESC_X, y + idx * LINE_HEIGHT, bodyPaint)
            }
            y += rowHeight + 2f
        }
        if (snapshot.events.isEmpty()) {
            canvas.drawText("No entries recorded in this period.", MARGIN, y, mutedPaint)
        }
        drawFooter(canvas, pageNum)
        doc.finishPage(page)
        try {
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    private fun signedAmountForPdf(ev: DomainFinancialEvent): Long =
        when (ev.kind) {
            DomainEventKind.INCOME, DomainEventKind.REFUND -> ev.grossAmountMinor
            DomainEventKind.EXPENSE, DomainEventKind.SHARED_BILL -> -ev.userShareMinor
            else -> ev.accountDeltaMinor ?: ev.grossAmountMinor
        }

    private fun formatDescription(
        ev: DomainFinancialEvent,
        maskSensitive: Boolean,
    ): String {
        if (maskSensitive) return ev.kind.label
        val combined =
            listOfNotNull(ev.merchant, ev.note, ev.category)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(" · ")
        return combined.ifBlank { ev.kind.label }
    }

    private fun wrapDescription(
        text: String,
        paint: Paint,
        maxWidth: Float,
        maxLines: Int,
    ): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty() && lines.size < maxLines) {
            val measured = paint.breakText(remaining, true, maxWidth, null)
            val count = if (measured > 0) measured else minOf(remaining.length, MAX_FALLBACK_CHARS)
            if (count >= remaining.length) {
                lines.add(remaining)
                remaining = ""
            } else if (lines.size == maxLines - 1) {
                val clipped = remaining.take((count - 1).coerceAtLeast(1)).trimEnd()
                lines.add("$clipped…")
                remaining = ""
            } else {
                val slice = remaining.take(count)
                val lastBreak = slice.lastIndexOf(' ')
                val splitAt = if (lastBreak > count / 2) lastBreak else count
                lines.add(remaining.take(splitAt).trimEnd())
                remaining = remaining.drop(splitAt).trimStart()
            }
        }
        return lines
    }
}
