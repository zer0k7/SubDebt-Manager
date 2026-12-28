package com.subdebt.nativeapp.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.subdebt.nativeapp.data.DomainReportSnapshot
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.io.OutputStream

object PdfReportGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val LINE_HEIGHT = 16f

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
                textSize = 11f
                isFakeBoldText = true
                color = Color.DKGRAY
            }
        val bodyPaint =
            Paint().apply {
                textSize = 10f
                color = Color.BLACK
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
            c.drawText("SubDebt Offline Statement · Rev ${snapshot.revision} · Page $num", MARGIN, (PAGE_HEIGHT - 22).toFloat(), mutedPaint)
        }

        fun drawTableHeader(
            c: Canvas,
            startY: Float,
        ): Float {
            c.drawText("Date", MARGIN, startY, headPaint)
            c.drawText("Type", MARGIN + 75f, startY, headPaint)
            c.drawText("Description", MARGIN + 150f, startY, headPaint)
            c.drawText("Amount (${snapshot.currency})", MARGIN + 410f, startY, headPaint)
            c.drawLine(MARGIN, startY + 4f, (PAGE_WIDTH - MARGIN), startY + 4f, mutedPaint)
            return startY + LINE_HEIGHT + 4f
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

        canvas.drawText("SubDebt Financial Statement", MARGIN, y, titlePaint)
        y += 20f
        canvas.drawText("Period: ${snapshot.dateFrom} to ${snapshot.dateTo} (As-of revision ${snapshot.revision})", MARGIN, y, bodyPaint)
        y += LINE_HEIGHT
        canvas.drawText("Self-recorded offline ledger. Not bank-verified.", MARGIN, y, mutedPaint)
        y += 22f

        val money = { minor: Long -> if (maskSensitive) "••••" else DisplayFormatters.formatMinorDisplay(minor, snapshot.currency) }
        canvas.drawText("Opening balance: ${money(snapshot.openingBalanceMinor)}", MARGIN, y, bodyPaint)
        y += LINE_HEIGHT
        canvas.drawText(
            "Income: ${money(
                snapshot.incomeMinor,
            )}    Gross expense: ${money(snapshot.grossExpenseMinor)}    Refunds: ${money(snapshot.refundsMinor)}",
            MARGIN,
            y,
            bodyPaint,
        )
        y +=
            LINE_HEIGHT
        canvas.drawText(
            "Net spent: ${money(
                snapshot.netSpentMinor,
            )}    Fees: ${money(snapshot.feesMinor)}    Closing balance: ${money(snapshot.closingBalanceMinor)}",
            MARGIN,
            y,
            bodyPaint,
        )
        y +=
            22f

        y = drawTableHeader(canvas, y)
        for (ev in snapshot.events) {
            if (y > PAGE_HEIGHT - 56f) nextPage()
            val label = if (maskSensitive) ev.kind.label else (ev.note ?: ev.category ?: ev.kind.label).take(36)
            val amt = ev.accountDeltaMinor ?: ev.grossAmountMinor
            canvas.drawText(ev.effectiveDate, MARGIN, y, bodyPaint)
            canvas.drawText(ev.kind.label.take(12), MARGIN + 75f, y, bodyPaint)
            canvas.drawText(label, MARGIN + 150f, y, bodyPaint)
            canvas.drawText(money(amt), MARGIN + 410f, y, bodyPaint)
            y += LINE_HEIGHT
        }
        if (snapshot.events.isEmpty()) {
            canvas.drawText("No entries recorded in this period.", MARGIN, y, mutedPaint)
            y += LINE_HEIGHT
        }
        drawFooter(canvas, pageNum)
        doc.finishPage(page)
        try {
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }
}
