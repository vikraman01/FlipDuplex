package com.vikraman.flipduplex.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import com.vikraman.flipduplex.duplex.DuplexPlan
import java.io.FileOutputStream

/** Builds a temporary PDF containing only the pages assigned to one manual-duplex pass. */
class PdfPassPrintAdapter(
    private val context: Context,
    private val source: Uri,
    private val sourcePages: List<Int>,
    private val rotatePages180: Boolean = false,
    private val pagesPerSheet: Int = 1,
    private val grayscale: Boolean = false,
    private val booklet: Boolean = false
) : PrintDocumentAdapter() {
    private val slotsPerSheet = if (booklet) 2 else pagesPerSheet.coerceIn(1, 4)
    private val outputPageCount = kotlin.math.ceil(sourcePages.size.toDouble() / slotsPerSheet).toInt()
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
        val info = PrintDocumentInfo.Builder("flipduplex-pass.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(outputPageCount)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        val requested = (0 until outputPageCount).filter { index -> pages.any { index in it.start..it.end } }
        if (requested.isEmpty()) { callback.onWriteFinished(emptyArray()); return }
        val document = PdfDocument()
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
            isDither = true
            if (grayscale) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        try {
            context.contentResolver.openFileDescriptor(source, "r")?.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    // A one-page booklet can have a deliberately blank reverse side.
                    // Use page 0 only to obtain sheet dimensions; all slots remain blank.
                    val firstSourcePage = sourcePages.firstOrNull { it >= 0 } ?: 0
                    require(firstSourcePage in 0 until renderer.pageCount) { "No valid source page is available for this print pass." }
                    val first = renderer.openPage(firstSourcePage)
                    val pageWidth = first.width.coerceAtLeast(1)
                    val pageHeight = first.height.coerceAtLeast(1)
                    val (sheetWidth, sheetHeight) = if (booklet) {
                        DuplexPlan.bookletSheetDimensions(pageWidth, pageHeight)
                    } else {
                        pageWidth to pageHeight
                    }
                    first.close()
                    val columns = if (slotsPerSheet == 1) 1 else 2
                    val rows = if (slotsPerSheet <= 2) 1 else 2
                    val cellWidth = sheetWidth / columns
                    val cellHeight = sheetHeight / rows
                    val written = mutableListOf<PageRange>()
                    for (outputIndex in requested) {
                        if (cancellationSignal.isCanceled) {
                            callback.onWriteCancelled()
                            return
                        }
                        val info = PdfDocument.PageInfo.Builder(sheetWidth, sheetHeight, outputIndex + 1).create()
                        val output = document.startPage(info)
                        val canvas = output.canvas
                        var cancelledOnPage = false
                        if (rotatePages180) {
                            canvas.save()
                            canvas.rotate(180f, sheetWidth / 2f, sheetHeight / 2f)
                        }
                        try {
                            canvas.drawColor(android.graphics.Color.WHITE)
                            for (slot in 0 until slotsPerSheet) {
                                if (cancellationSignal.isCanceled) {
                                    cancelledOnPage = true
                                    break
                                }
                                val sourceIndex = outputIndex * slotsPerSheet + slot
                                if (sourceIndex >= sourcePages.size) break
                                val sourcePage = sourcePages[sourceIndex]
                                if (sourcePage < 0) continue
                                renderer.openPage(sourcePage).use { page ->
                                    val w = page.width.coerceAtLeast(1)
                                    val h = page.height.coerceAtLeast(1)
                                    val (bitmapWidth, bitmapHeight) = PdfRenderDimensions.fit(w, h)
                                    val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
                                    try {
                                        bitmap.eraseColor(android.graphics.Color.WHITE)
                                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        val col = if (slotsPerSheet == 1) 0 else slot % columns
                                        val row = if (slotsPerSheet <= 2) 0 else slot / columns
                                        val scale = minOf(cellWidth.toFloat() / w, cellHeight.toFloat() / h)
                                        val dw = (w * scale).toInt().coerceAtLeast(1)
                                        val dh = (h * scale).toInt().coerceAtLeast(1)
                                        val left = col * cellWidth + (cellWidth - dw) / 2
                                        val top = row * cellHeight + (cellHeight - dh) / 2
                                        canvas.drawBitmap(bitmap, null, android.graphics.Rect(left, top, left + dw, top + dh), bitmapPaint)
                                    } finally {
                                        bitmap.recycle()
                                    }
                                }
                            }
                        } finally {
                            if (rotatePages180) canvas.restore()
                            document.finishPage(output)
                        }
                        if (cancelledOnPage) {
                            callback.onWriteCancelled()
                            return
                        }
                        written.add(PageRange(outputIndex, outputIndex))
                    }
                    FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
                    callback.onWriteFinished(written.toTypedArray())
                }
            } ?: throw IllegalStateException("Unable to open the selected PDF.")
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Unable to create print document.")
        } finally { document.close() }
    }

    companion object {
        fun countPages(context: Context, uri: Uri): Int = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                PdfRenderer(descriptor).use { it.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
