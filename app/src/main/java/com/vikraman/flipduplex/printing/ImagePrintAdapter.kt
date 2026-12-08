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

/** Creates a single-page, aspect-fit PDF from a selected local image. */
class ImagePrintAdapter(
    private val context: Context,
    private val imageUri: Uri
) : PrintDocumentAdapter() {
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
            PrintDocumentInfo.Builder("flipduplex-photo.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build(),
            true
        )
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        if (pages.none { 0 in it.start..it.end }) {
            callback.onWriteFinished(emptyArray())
            return
        }
        val document = PdfDocument()
        var bitmap: Bitmap? = null
        try {
            if (cancellationSignal.isCanceled) {
                callback.onWriteCancelled()
                return
            }
            bitmap = context.contentResolver.openInputStream(imageUri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: throw IllegalStateException("Unable to open the selected image.")
            val pageWidth = 595
            val pageHeight = 842
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val margin = 28
            val availableWidth = pageWidth - margin * 2
            val availableHeight = pageHeight - margin * 2
            val scale = minOf(
                availableWidth.toFloat() / bitmap.width.coerceAtLeast(1),
                availableHeight.toFloat() / bitmap.height.coerceAtLeast(1)
            )
            val drawWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val drawHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val left = (pageWidth - drawWidth) / 2
            val top = (pageHeight - drawHeight) / 2
            page.canvas.drawColor(android.graphics.Color.WHITE)
            page.canvas.drawBitmap(bitmap, null, Rect(left, top, left + drawWidth, top + drawHeight), null)
            document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange(0, 0)))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Unable to prepare photo for printing.")
        } finally {
            bitmap?.recycle()
            document.close()
        }
    }
}
