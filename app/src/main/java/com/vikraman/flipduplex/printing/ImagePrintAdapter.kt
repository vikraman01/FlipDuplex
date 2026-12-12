package com.vikraman.flipduplex.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import java.io.FileOutputStream
import kotlin.math.ceil

/** Builds a multi-page photo PDF, placing the requested number of photos on each sheet. */
class ImagePrintAdapter(
    private val context: Context,
    private val imageUris: List<Uri>,
    private val pageWidthMils: Int,
    private val pageHeightMils: Int,
    private val photosPerSheet: Int,
    private val marginMils: Int
) : PrintDocumentAdapter() {
    private val slotsPerSheet = photosPerSheet.coerceIn(1, 4)
    private val pageCount = ceil(imageUris.size.toDouble() / slotsPerSheet).toInt()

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
        callback.onLayoutFinished(
            PrintDocumentInfo.Builder("flipduplex-photos.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build(),
            oldAttributes != newAttributes
        )
    }

    private fun decodeSampled(uri: Uri): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalStateException("Could not read an image.")
        var sample = 1
        while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 2400) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalStateException("Unable to open a selected photo.")
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        val requested = (0 until pageCount).filter { page -> pages.any { page in it.start..it.end } }
        if (requested.isEmpty()) {
            callback.onWriteFinished(emptyArray())
            return
        }
        val document = PdfDocument()
        val written = mutableListOf<PageRange>()
        try {
            val width = (pageWidthMils * 72f / 1000f).toInt().coerceAtLeast(1)
            val height = (pageHeightMils * 72f / 1000f).toInt().coerceAtLeast(1)
            val margin = (marginMils * 72f / 1000f).toInt()
            val columns = if (slotsPerSheet == 1) 1 else 2
            val rows = if (slotsPerSheet <= 2) 1 else 2
            val contentWidth = (width - margin * 2).coerceAtLeast(1)
            val contentHeight = (height - margin * 2).coerceAtLeast(1)
            val gapX = if (columns > 1) margin else 0
            val gapY = if (rows > 1) margin else 0
            val cellWidth = ((contentWidth - gapX * (columns - 1)) / columns).coerceAtLeast(1)
            val cellHeight = ((contentHeight - gapY * (rows - 1)) / rows).coerceAtLeast(1)
            requested.forEach { pageIndex ->
                if (cancellationSignal.isCanceled) {
                    callback.onWriteCancelled()
                    return
                }
                val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, pageIndex + 1).create())
                page.canvas.drawColor(android.graphics.Color.WHITE)
                val start = pageIndex * slotsPerSheet
                for (slot in 0 until slotsPerSheet) {
                    if (cancellationSignal.isCanceled) {
                        callback.onWriteCancelled()
                        return
                    }
                    val imageIndex = start + slot
                    if (imageIndex >= imageUris.size) break
                    val bitmap = decodeSampled(imageUris[imageIndex])
                    try {
                        val col = if (slotsPerSheet == 1) 0 else slot % columns
                        val row = if (slotsPerSheet == 1) 0 else slot / columns
                        val left = margin + col * (cellWidth + gapX)
                        val top = margin + row * (cellHeight + gapY)
                        val scale = minOf(cellWidth.toFloat() / bitmap.width, cellHeight.toFloat() / bitmap.height)
                        val drawWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
                        val drawHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
                        val x = left + (cellWidth - drawWidth) / 2
                        val y = top + (cellHeight - drawHeight) / 2
                        page.canvas.drawBitmap(bitmap, null, Rect(x, y, x + drawWidth, y + drawHeight), null)
                    } finally {
                        bitmap.recycle()
                    }
                }
                document.finishPage(page)
                written.add(PageRange(pageIndex, pageIndex))
            }
            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(written.toTypedArray())
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Unable to prepare photos for printing.")
        } finally {
            document.close()
        }
    }
}
