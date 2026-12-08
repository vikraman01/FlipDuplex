package com.vikraman.flipduplex

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.print.PrintManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vikraman.flipduplex.duplex.DuplexPlan
import com.vikraman.flipduplex.duplex.PageOrder
import com.vikraman.flipduplex.duplex.PageSide
import com.vikraman.flipduplex.printing.PdfPassPrintAdapter

class MainActivity : ComponentActivity() {
    private var selectedPdf by mutableStateOf<Uri?>(null)
    private var pdfName by mutableStateOf<String?>(null)
    private var pageCount by mutableIntStateOf(0)
    private var status by mutableStateOf("Choose a PDF to begin.")
    private var backOrder by mutableStateOf(PageOrder.REVERSE)
    private var frontPassStarted by mutableStateOf(false)

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            selectedPdf = uri
            pdfName = uri.lastPathSegment ?: "Selected PDF"
            pageCount = PdfPassPrintAdapter.countPages(this, uri)
            frontPassStarted = false
            status = if (pageCount > 0) "$pageCount pages ready." else "Could not read this PDF."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF2456A6))) {
                Surface(Modifier.fillMaxSize()) {
                    FlipDuplexScreen(
                        pdfName = pdfName,
                        pageCount = pageCount,
                        status = status,
                        backOrder = backOrder,
                        frontPassStarted = frontPassStarted,
                        onChoose = { openPdf.launch(arrayOf("application/pdf")) },
                        onPrintFront = { printPass(PageSide.FRONT) },
                        onPrintBack = { printPass(PageSide.BACK) },
                        onBackOrder = { backOrder = it }
                    )
                }
            }
        }
    }

    private fun printPass(side: PageSide) {
        val uri = selectedPdf ?: return
        if (pageCount <= 0) return
        val order = if (side == PageSide.FRONT) PageOrder.NORMAL else backOrder
        val pages = DuplexPlan.pages(pageCount, side, order)
        if (pages.isEmpty()) {
            status = "There are no pages in this pass."
            return
        }
        val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        manager.print(
            "FlipDuplex - ${side.name.lowercase()} sides",
            PdfPassPrintAdapter(this, uri, pages),
            null
        )
        if (side == PageSide.FRONT) {
            frontPassStarted = true
            status = "Front-side print dialog opened. Finish printing, reinsert the stack, then print backs."
        } else {
            status = "Back-side print dialog opened. Check the completed stack."
        }
    }
}

@Composable
private fun FlipDuplexScreen(
    pdfName: String?,
    pageCount: Int,
    status: String,
    backOrder: PageOrder,
    frontPassStarted: Boolean,
    onChoose: () -> Unit,
    onPrintFront: () -> Unit,
    onPrintBack: () -> Unit,
    onBackOrder: (PageOrder) -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("FlipDuplex", style = MaterialTheme.typography.headlineLarge)
        Text("Print on both sides", style = MaterialTheme.typography.titleLarge)
        Text("Choose a PDF. Print the first sides, turn the paper stack, then print the backs.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1  Choose document", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onChoose, modifier = Modifier.fillMaxWidth()) { Text("Choose a PDF") }
                if (pdfName != null) {
                    Text(pdfName, style = MaterialTheme.typography.bodyMedium)
                    Text("$pageCount pages")
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2  Print front sides", style = MaterialTheme.typography.titleMedium)
                Text("Pages: ${DuplexPlan.displayPages(pageCount, PageSide.FRONT, PageOrder.NORMAL).joinToString()}")
                Button(onClick = onPrintFront, enabled = pageCount > 0, modifier = Modifier.fillMaxWidth()) {
                    Text("Print front sides")
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3  Turn the paper", style = MaterialTheme.typography.titleMedium)
                Text("After the first print job finishes, remove the complete stack. Follow your printer's paper-feed direction and keep the page order unchanged.")
                Text("Back-side page order")
                Row {
                    FilterChip(
                        selected = backOrder == PageOrder.REVERSE,
                        onClick = { onBackOrder(PageOrder.REVERSE) },
                        label = { Text("Reverse") }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = backOrder == PageOrder.NORMAL,
                        onClick = { onBackOrder(PageOrder.NORMAL) },
                        label = { Text("Normal") }
                    )
                }
                Button(
                    onClick = onPrintBack,
                    enabled = pageCount > 1 && frontPassStarted,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Print back sides") }
            }
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Text("Documents stay on this device. Printing is handled by Android's installed print service.", style = MaterialTheme.typography.bodySmall)
    }
}
