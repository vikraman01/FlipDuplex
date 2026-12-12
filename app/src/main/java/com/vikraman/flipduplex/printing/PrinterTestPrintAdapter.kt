package com.vikraman.flipduplex.printing

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import java.io.FileOutputStream

/** Generates the two numbered calibration sheets used to discover manual-duplex feed order. */
class PrinterTestPrintAdapter(
    private val labels: List<Int>,
    private val sideLabel: String
) : PrintDocumentAdapter() {
    init {
        require(labels.isNotEmpty()) { "Calibration must contain at least one page." }
        require(sideLabel == "FRONT" || sideLabel == "BACK") { "Calibration side must be FRONT or BACK." }
    }
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: android.os.Bundle?
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("flipduplex-calibration.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(labels.size)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        val requested = labels.indices.filter { index -> pages.any { index in it.start..it.end } }
        if (requested.isEmpty()) {
            callback.onWriteFinished(emptyArray())
            return
        }
        val document = PdfDocument()
        val written = mutableListOf<PageRange>()
        try {
            requested.forEach { index ->
                if (cancellationSignal.isCanceled) {
                    callback.onWriteCancelled()
                    return
                }
                val label = labels[index]
                val info = PdfDocument.PageInfo.Builder(595, 842, index + 1).create()
                val page = document.startPage(info)
                val canvas = page.canvas
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = 250f
                    typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                }
                canvas.drawText(label.toString(), 297.5f, 455f, paint)
                val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = 28f
                }
                canvas.drawText("FLIPDUPLEX CALIBRATION - $sideLabel", 297.5f, 80f, small)
                canvas.drawText("TOP EDGE ↑", 297.5f, 790f, small)
                document.finishPage(page)
                written.add(PageRange(index, index))
            }
            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(written.toTypedArray())
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Could not create calibration pages.")
        } finally {
            document.close()
        }
    }
}
