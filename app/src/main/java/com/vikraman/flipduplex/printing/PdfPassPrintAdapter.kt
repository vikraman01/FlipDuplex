package com.vikraman.flipduplex.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import java.io.FileOutputStream

/** Builds a temporary PDF containing only the pages assigned to one manual-duplex pass. */
class PdfPassPrintAdapter(
    private val context: Context,
    private val source: Uri,
    private val sourcePages: List<Int>,
    private val rotatePages180: Boolean = false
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
        val info = PrintDocumentInfo.Builder("flipduplex-pass.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(sourcePages.size)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback
    ) {
        val document = PdfDocument()
        try {
            context.contentResolver.openFileDescriptor(source, "r")?.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val requested = sourcePages.indices.filter { index ->
                        pages.any { index in it.start..it.end }
                    }
                    requested.forEachIndexed { outputIndex, selectedIndex ->
                        if (cancellationSignal.isCanceled) {
                            callback.onWriteCancelled()
                            return
                        }
                        renderer.openPage(sourcePages[selectedIndex]).use { page ->
                            val width = page.width.coerceAtLeast(1)
                            val height = page.height.coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            val transform = Matrix().apply {
                                if (rotatePages180) postRotate(180f, width / 2f, height / 2f)
                            }
                            page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val pageInfo = PdfDocument.PageInfo.Builder(width, height, outputIndex + 1).create()
                            val outputPage = document.startPage(pageInfo)
                            outputPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                            document.finishPage(outputPage)
                            bitmap.recycle()
                        }
                    }
                }
            } ?: throw IllegalStateException("Unable to open the selected PDF.")
            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange(0, sourcePages.size - 1)))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Unable to create print document.")
        } finally {
            document.close()
        }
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
