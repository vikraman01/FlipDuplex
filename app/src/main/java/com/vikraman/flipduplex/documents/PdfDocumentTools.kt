package com.vikraman.flipduplex.documents

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.OutputStream

/** PDF page operations preserve vector/text content instead of rasterising pages. */
object PdfDocumentTools {
    fun merge(context: Context, sources: List<Uri>, destination: OutputStream) {
        require(sources.size >= 2) { "Select at least two PDF files to merge." }
        PDFBoxResourceLoader.init(context.applicationContext)
        val merger = PDFMergerUtility()
        val target = PDDocument()
        try {
            sources.forEach { uri ->
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalArgumentException("Unable to open one of the selected PDFs.")
                input.use { stream ->
                    PDDocument.load(stream).use { source -> merger.appendDocument(target, source) }
                }
            }
            target.save(destination)
        } finally {
            target.close()
        }
    }

    /** order contains 1-based source page numbers; repeats are allowed intentionally. */
    fun extractOrReorder(context: Context, sourceUri: Uri, order: List<Int>, destination: OutputStream) {
        require(order.isNotEmpty()) { "Enter at least one page number." }
        PDFBoxResourceLoader.init(context.applicationContext)
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalArgumentException("Unable to open the selected PDF.")
        input.use { stream ->
            PDDocument.load(stream).use { source ->
                require(order.all { it in 1..source.numberOfPages }) {
                    "Page numbers must be between 1 and ${source.numberOfPages}."
                }
                PDDocument().use { output ->
                    order.forEach { pageNumber ->
                        output.importPage(source.getPage(pageNumber - 1))
                    }
                    output.save(destination)
                }
            }
        }
    }
}
