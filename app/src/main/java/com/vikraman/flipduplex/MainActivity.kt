package com.vikraman.flipduplex

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.print.PrintManager
import android.print.PrintAttributes
import android.print.PrintJob
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import com.vikraman.flipduplex.documents.PdfDocumentTools
import com.vikraman.flipduplex.documents.PdfPageSelection
import java.io.OutputStream
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.vikraman.flipduplex.duplex.*
import com.vikraman.flipduplex.printing.PdfPassPrintAdapter
import com.vikraman.flipduplex.printing.ImagePrintAdapter
import com.vikraman.flipduplex.printing.PrinterTestPrintAdapter

class MainActivity : ComponentActivity() {
    private var selectedPdf by mutableStateOf<Uri?>(null)
    private var pdfName by mutableStateOf<String?>(null)
    private val selectedImages = mutableStateListOf<Uri>()
    private var imageName by mutableStateOf<String?>(null)
    private var photoPaper by mutableStateOf("A4")
    private var photoLandscape by mutableStateOf(false)
    private var photosPerSheet by mutableIntStateOf(1)
    private var photoMargin by mutableIntStateOf(5)
    private val printHistory = mutableStateListOf<String>()
    private var pageCount by mutableIntStateOf(0)
    private var pdfLoadGeneration = 0
    private var pageRange by mutableStateOf("All pages")
    private var pdfPagesPerSheet by mutableIntStateOf(1)
    private var duplexCopies by mutableIntStateOf(1)
    private var grayscalePdf by mutableStateOf(false)
    private var bookletMode by mutableStateOf(false)
    private val pageThumbnails = mutableStateListOf<Pair<Int, Bitmap>>()
    private val selectedPreviewPages = mutableStateListOf<Int>()
    private val visualPageOrder = mutableStateListOf<Int>()
    private val pageRotations = mutableStateMapOf<Int, Int>()
    private val deletedPdfPages = mutableStateListOf<Int>()
    private var status by mutableStateOf("Choose a PDF to begin.")
    private var backOrder by mutableStateOf(PageOrder.REVERSE)
    private var frontPassStarted by mutableStateOf(false)
    private var frontPassJob: PrintJob? = null
    private var frontPassOverrideAllowed by mutableStateOf(false)
    private var frontPassSnapshot: DuplexPassSettings? = null
    private var frontPassInvalidationReason by mutableStateOf<String?>(null)
    private var wizardOpen by mutableStateOf(false)
    private var wizardStep by mutableIntStateOf(0)
    private var guideStep by mutableIntStateOf(0)
    private var exitChoice by mutableStateOf(PaperExit.FRONT)
    private var inputChoice by mutableStateOf(PaperInput.BACK)
    private var outputChoice by mutableStateOf(OutputSide.PRINTED_SIDE_UP)
    private var backOrientation by mutableStateOf(BackOrientation.RIGHT_WAY_UP)
    private var backTestNumber by mutableIntStateOf(4)
    private var calibrated by mutableStateOf(false)
    private var currentPage by mutableStateOf("home")
    private var profileName by mutableStateOf("My printer")
    private val savedProfiles = mutableStateListOf<String>()
    private var printPresetName by mutableStateOf("College notes")
    private var pageOrderInput by mutableStateOf("1-5")
    private var pendingPdfOperation by mutableStateOf("extract")
    private var pendingExportPages: List<Int> = emptyList()
    private var pendingMergeUris: List<Uri> = emptyList()
    private val savedPrintPresets = mutableStateListOf<String>()

    private val prefs by lazy { getSharedPreferences("printer_profile", Context.MODE_PRIVATE) }

    private val openImages = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            selectedImages.clear()
            uris.forEach { uri ->
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                selectedImages.add(uri)
            }
            imageName = "${uris.size} photo(s) selected"
            status = "${uris.size} photo(s) ready to print."
        }
    }

    private val chooseMergePdfs = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.size >= 2) {
            uris.forEach { uri ->
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            pendingMergeUris = uris
            pendingPdfOperation = "merge"
            createPdfOutput.launch("merged-document.pdf")
        } else if (uris.isNotEmpty()) {
            status = "Select at least two PDFs to merge."
        }
    }

    private val createPdfOutput = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destination ->
        if (destination != null) {
            val operation = pendingPdfOperation
            val sources = pendingMergeUris.toList()
            val source = selectedPdf
            val pages = PdfPageSelection.parseSequence(pageOrderInput, pageCount)
            val selectionPages = pendingExportPages.toList()
            lifecycleScope.launch {
                status = "Preparing PDF…"
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        contentResolver.openOutputStream(destination)?.use { output ->
                            when (operation) {
                                "merge" -> PdfDocumentTools.merge(this@MainActivity, sources, output)
                                "visual" -> {
                                    val uri = source ?: error("Choose a PDF first.")
                                    val order = visualPageOrder.toList() + ((visualPageOrder.size + 1)..pageCount).toList()
                                    PdfDocumentTools.extractOrReorder(this@MainActivity, uri, order, output)
                                }
                                "edit" -> {
                                    val uri = source ?: error("Choose a PDF first.")
                                    PdfDocumentTools.editPages(this@MainActivity, uri, deletedPdfPages.toSet(), pageRotations.toMap(), output)
                                }
                                "selection-original" -> {
                                    val uri = source ?: error("Choose a PDF first.")
                                    PdfDocumentTools.extractOrReorder(this@MainActivity, uri, selectionPages, output)
                                }
                                else -> {
                                    val uri = source ?: error("Choose a PDF first.")
                                    PdfDocumentTools.extractOrReorder(this@MainActivity, uri, pages ?: error("Enter a valid page selection."), output)
                                }
                            }
                        } ?: error("Unable to create the output file.")
                    }
                }
                status = result.fold(
                    {
                        when (operation) {
                            "merge" -> "Merged ${sources.size} PDFs and saved the new document."
                            "visual" -> "Saved the visually reordered PDF."
                            "edit" -> "Saved the edited PDF with rotations and removed pages applied."
                            "selection-original" -> "Exported ${selectionPages.size} selected page(s) without 300-DPI rasterisation. Original text and vector content were preserved."
                            else -> "Created PDF with ${pages?.size ?: 0} page(s), preserving the entered order."
                        }
                    },
                    { "PDF operation failed: ${it.message ?: "Unknown error"}" }
                )
            }
        }
    }

    private val exportHistory = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { destination ->
        if (destination != null) {
            val snapshot = printHistory.toList()
            val result = runCatching {
                contentResolver.openOutputStream(destination)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write("FlipDuplex print history")
                    writer.newLine()
                    snapshot.forEach { entry ->
                        writer.write(entry)
                        writer.newLine()
                    }
                } ?: error("Unable to create the export file.")
            }
            status = result.fold(
                { "Exported ${snapshot.size} print-history entr(y/ies)." },
                { "History export failed: ${it.message ?: "Unknown error"}" }
            )
        }
    }

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (uri == selectedPdf) {
                status = "This PDF is already selected."
                return@registerForActivityResult
            }
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            selectedPdf = uri
            pdfName = uri.lastPathSegment ?: "Selected PDF"
            pdfLoadGeneration += 1
            val loadGeneration = pdfLoadGeneration
            // Keep the front-pass snapshot: selecting another PDF should produce a
            // clear override warning, not make the back pass inaccessible.
            pageCount = 0
            pageThumbnails.forEach { if (!it.second.isRecycled) it.second.recycle() }
            pageThumbnails.clear()
            selectedPreviewPages.clear()
            visualPageOrder.clear()
            pageRotations.clear()
            deletedPdfPages.clear()
            pageRange = "All pages"
            status = "Opening PDF and preparing page previews…"

            lifecycleScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val thumbnails = mutableListOf<Pair<Int, Bitmap>>()
                    try {
                        val count = contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                            PdfRenderer(descriptor).use { renderer ->
                                val totalPages = renderer.pageCount
                                for (index in 0 until minOf(totalPages, 20)) {
                                    currentCoroutineContext().ensureActive()
                                    renderer.openPage(index).use { page ->
                                        val scale = minOf(
                                            144f / page.width.coerceAtLeast(1),
                                            192f / page.height.coerceAtLeast(1)
                                        )
                                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                        try {
                                            bitmap.eraseColor(android.graphics.Color.WHITE)
                                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                            thumbnails.add((index + 1) to bitmap)
                                        } catch (error: Throwable) {
                                            bitmap.recycle()
                                            throw error
                                        }
                                    }
                                }
                                totalPages
                            }
                        } ?: error("Unable to open this PDF.")
                        count to thumbnails
                    } catch (error: Throwable) {
                        thumbnails.forEach { (_, bitmap) ->
                            if (!bitmap.isRecycled) bitmap.recycle()
                        }
                        throw error
                    }
                    }
                }

                if (loadGeneration != pdfLoadGeneration || selectedPdf != uri) {
                    loaded.getOrNull()?.second?.forEach { (_, bitmap) ->
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                    return@launch
                }

                loaded.fold(
                    onSuccess = { (count, thumbnails) ->
                        pageCount = count
                        visualPageOrder.addAll((1..minOf(count, 20)).toList())
                        pageThumbnails.addAll(thumbnails)
                        status = if (count > 0) {
                            "$count pages ready. Previews available for the first ${minOf(count, 20)} pages."
                        } else {
                            "This PDF contains no pages."
                        }
                    },
                    onFailure = { error ->
                        pageCount = 0
                        status = "Could not read this PDF: ${error.message ?: "Unsupported or damaged file."}"
                    }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        calibrated = prefs.getBoolean("calibrated", false)
        prefs.getString("history", "")?.lineSequence()?.filter { it.isNotBlank() }?.take(12)?.forEach { printHistory.add(it) }
        prefs.getStringSet("profiles", emptySet())?.sorted()?.forEach { savedProfiles.add(it) }
        prefs.getStringSet("printPresets", emptySet())?.sorted()?.forEach { savedPrintPresets.add(it) }
        profileName = prefs.getString("activeProfile", "My printer") ?: "My printer"
        backOrder = if (prefs.getString("backOrder", "REVERSE") == "NORMAL") PageOrder.NORMAL else PageOrder.REVERSE
        exitChoice = if (prefs.getString("exit", "FRONT") == "TOP") PaperExit.TOP else PaperExit.FRONT
        inputChoice = if (prefs.getString("input", "BACK") == "FRONT") PaperInput.FRONT else PaperInput.BACK
        outputChoice = if (prefs.getString("output", "PRINTED_SIDE_UP") == "BLANK_SIDE_UP") OutputSide.BLANK_SIDE_UP else OutputSide.PRINTED_SIDE_UP
        if (prefs.contains("profile:$profileName")) loadPrinterProfile(profileName)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF2456A6))) {
                Surface(Modifier.fillMaxSize()) {
                    if (wizardOpen) {
                        CalibrationWizard(
                            step = wizardStep,
                            guideStep = guideStep,
                            exit = exitChoice,
                            input = inputChoice,
                            output = outputChoice,
                            orientation = backOrientation,
                            backNumber = backTestNumber,
                            onExit = { exitChoice = it },
                            onInput = { inputChoice = it },
                            onOutput = { outputChoice = it },
                            onGuide = { guideStep = it },
                            onStartTest = { printCalibrationPass(front = true) },
                            onPrintBackTest = { printCalibrationPass(front = false) },
                            onOrientation = { backOrientation = it },
                            onBackNumber = { backTestNumber = it },
                            onNext = { wizardStep = (wizardStep + 1).coerceAtMost(4) },
                            onBack = { if (wizardStep == 2 && guideStep > 0) guideStep-- else wizardStep = (wizardStep - 1).coerceAtLeast(0) },
                            onFinish = { saveCalibration() },
                            onClose = { wizardOpen = false }
                        )
                    } else {
                        when (currentPage) {
                            "home" -> FlipLauncherScreen(
                                onPrint = { currentPage = "print" },
                                onOpenFile = { currentPage = "print"; openPdf.launch(arrayOf("application/pdf")) },
                                onChoosePhotos = { currentPage = "print"; openImages.launch(arrayOf("image/*")) },
                                onHistory = { currentPage = "history" },
                                onSettings = { currentPage = "settings" },
                                onAbout = { currentPage = "about" }
                            )
                            "history" -> SimpleFlipPage("History", onBack = { currentPage = "home" }) {
                                var confirmClearHistory by remember { mutableStateOf(false) }
                                if (printHistory.isEmpty()) Text("No print jobs yet.")
                                else {
                                    printHistory.forEach { entry ->
                                        ListItem(headlineContent = { Text(entry) }, leadingContent = { Text("◷") })
                                        HorizontalDivider()
                                    }
                                    Text("History records jobs submitted to Android's print service, not confirmed completed prints.", style = MaterialTheme.typography.bodySmall)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { exportHistory.launch("flipduplex-print-history.txt") },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Export history") }
                                        OutlinedButton(
                                            onClick = { confirmClearHistory = true },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Clear history") }
                                    }
                                    if (confirmClearHistory) {
                                        AlertDialog(
                                            onDismissRequest = { confirmClearHistory = false },
                                            title = { Text("Clear print history?") },
                                            text = { Text("This permanently removes all saved print-history entries from this device.") },
                                            confirmButton = {
                                                TextButton(onClick = {
                                                    printHistory.clear()
                                                    prefs.edit().remove("history").apply()
                                                    confirmClearHistory = false
                                                    status = "Print history cleared."
                                                }) { Text("Clear history") }
                                            },
                                            dismissButton = {
                                                TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") }
                                            }
                                        )
                                    }
                                }
                            }
                            "settings" -> SimpleFlipPage("Settings", onBack = { currentPage = "home" }) {
                                ListItem(headlineContent = { Text("Active printer") }, supportingContent = { Text(profileName) })
                                ListItem(headlineContent = { Text("Printer calibration") }, supportingContent = { Text(if (calibrated) "Setup saved" else "Setup required") })
                                Button(onClick = { invalidateFrontPass("Printer calibration was opened."); wizardStep = 0; guideStep = 0; wizardOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Calibrate printer") }
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { currentPage = "network" }, modifier = Modifier.fillMaxWidth()) { Text("Connect to Wi-Fi printer") }
                                Text("Direct IPP capability checks use plain HTTP only for private/local-network addresses. Use a trusted Wi-Fi network; Android Print Service remains the printing fallback.", style = MaterialTheme.typography.bodySmall)
                                Text("Manage printer profiles and paper-feed preferences from the Print screen.", style = MaterialTheme.typography.bodySmall)
                            }
                            "network" -> NetworkPrinterScreen(onBack = { currentPage = "settings" })
                            "about" -> SimpleFlipPage("About", onBack = { currentPage = "home" }) {
                                Text("FlipDuplex", style = MaterialTheme.typography.headlineSmall)
                                Text("Print on both sides using a simple manual-duplex workflow.")
                                HorizontalDivider()
                                Text("Files stay on this phone. No account, no ads.")
                                Text("Printing is handled by Android's print service. FlipDuplex guides paper handling; it does not control the printer directly.", style = MaterialTheme.typography.bodySmall)
                            }
                            else -> FlipDuplexScreen(
                            onHome = { currentPage = "home" },
                            pdfName = pdfName,
                            pageCount = pageCount,
                            pageRange = pageRange,
                            pdfPagesPerSheet = pdfPagesPerSheet,
                            grayscalePdf = grayscalePdf,
                            bookletMode = bookletMode,
                            onBookletMode = { bookletMode = it; if (it) pdfPagesPerSheet = 1 },
                            onGrayscalePdf = { grayscalePdf = it },
                            onPdfPagesPerSheet = { pdfPagesPerSheet = it },
                            pageThumbnails = pageThumbnails.toList(),
                            selectedPreviewPages = selectedPreviewPages.toSet(),
                            onTogglePreviewPage = { page ->
                                val startNewSelection = pageRange == "All pages" && selectedPreviewPages.isEmpty()
                                val selection = if (startNewSelection) {
                                    mutableSetOf(page)
                                } else {
                                    (parsePageRange(pageRange, pageCount) ?: emptySet()).toMutableSet().apply {
                                        if (!add(page)) remove(page)
                                    }
                                }
                                pageRange = formatPageSelection(selection, pageCount)
                                selectedPreviewPages.clear()
                                selectedPreviewPages.addAll(selection.filter { it <= 20 })
                            },
                            onClearPreviewSelection = {
                                selectedPreviewPages.clear()
                                pageRange = "All pages"
                            },
                            onPageRangeChange = { pageRange = it; selectedPreviewPages.clear() },
                            visualPageOrder = visualPageOrder.toList(),
                            onMoveVisualPage = { page, delta ->
                                val index = visualPageOrder.indexOf(page)
                                val target = index + delta
                                if (index >= 0 && target in visualPageOrder.indices) {
                                    val item = visualPageOrder.removeAt(index)
                                    visualPageOrder.add(target, item)
                                }
                            },
                            onSaveVisualOrder = {
                                if (selectedPdf == null || pageCount == 0) status = "Choose a PDF first."
                                else {
                                    pendingPdfOperation = "visual"
                                    createPdfOutput.launch("reordered-document.pdf")
                                }
                            },
                            pageRotations = pageRotations.toMap(),
                            deletedPdfPages = deletedPdfPages.toSet(),
                            onRotatePdfPage = { page -> pageRotations[page] = ((pageRotations[page] ?: 0) + 90) % 360 },
                            onToggleDeletedPdfPage = { page -> if (deletedPdfPages.contains(page)) deletedPdfPages.remove(page) else deletedPdfPages.add(page) },
                            onSaveEditedPdf = {
                                if (selectedPdf == null || pageCount == 0) status = "Choose a PDF first."
                                else if (deletedPdfPages.size >= pageCount) status = "Keep at least one page."
                                else {
                                    pendingPdfOperation = "edit"
                                    createPdfOutput.launch("edited-document.pdf")
                                }
                            },
                            pageOrderInput = pageOrderInput,
                            onPageOrderInput = { pageOrderInput = it },
                            onMergePdfs = { chooseMergePdfs.launch(arrayOf("application/pdf")) },
                            onCreatePagePdf = {
                                if (selectedPdf == null) {
                                    status = "Choose a PDF first."
                                } else if (PdfPageSelection.parseSequence(pageOrderInput, pageCount) == null) {
                                    status = "Enter a valid page sequence, for example 3, 1, 2, 5-8."
                                } else {
                                    pendingPdfOperation = "extract"
                                    createPdfOutput.launch("selected-pages.pdf")
                                }
                            },
                            onExportCurrentSelection = {
                                // This export uses the dedicated PDF tools field, not the print range.
                                // Require an explicit range so a blank field can never export the whole textbook by accident.
                                val selected = if (pageOrderInput.isBlank()) null
                                    else PdfPageSelection.parseSequence(pageOrderInput, pageCount)
                                if (selected == null || selected.isEmpty()) {
                                    status = "Enter valid page number(s) in 'Page order / pages to extract' before exporting (for example, 428-438)."
                                } else {
                                    pendingPdfOperation = "selection-original"
                                    pendingExportPages = selected.toList()
                                    createPdfOutput.launch("selected-pages-original-quality.pdf")
                                }
                            },
                            onPagePreset = { preset ->
                                val pages = when (preset) {
                                    "odd" -> (1..pageCount).filter { it % 2 == 1 }
                                    "even" -> (1..pageCount).filter { it % 2 == 0 }
                                    else -> (1..pageCount).toList()
                                }
                                pageRange = when {
                                    preset == "all" -> "All pages"
                                    pages.isEmpty() -> "No pages selected"
                                    else -> pages.joinToString(",")
                                }
                                selectedPreviewPages.clear()
                                selectedPreviewPages.addAll(pages.filter { it <= 20 })
                            },
                            status = status,
                            backOrder = backOrder,
                            copies = duplexCopies,
                            onCopiesChange = { duplexCopies = it.coerceIn(1, 20) },
                            frontPassStarted = frontPassStarted,
                            frontPassInvalidationReason = frontPassInvalidationReason,
                            frontPassDifferences = currentFrontPassDifferences(),
                            calibrated = calibrated,
                            paperExit = exitChoice,
                            paperInput = inputChoice,
                            outputSide = outputChoice,
                            backOrientation = backOrientation,
                            imageName = imageName,
                            photoPaper = photoPaper,
                            photoLandscape = photoLandscape,
                            photosPerSheet = photosPerSheet,
                            photoMargin = photoMargin,
                            history = printHistory.toList(),
                            profileName = profileName,
                            savedProfiles = savedProfiles.toList(),
                            printPresetName = printPresetName,
                            savedPrintPresets = savedPrintPresets.toList(),
                            onPrintPresetNameChange = { printPresetName = it },
                            onSavePrintPreset = { savePrintPreset() },
                            onSelectPrintPreset = { loadPrintPreset(it) },
                            onProfileNameChange = { profileName = it },
                            onSaveProfile = { savePrinterProfile() },
                            onSelectProfile = { loadPrinterProfile(it) },
                            onChoose = { openPdf.launch(arrayOf("application/pdf")) },
                            onChooseImage = { openImages.launch(arrayOf("image/*")) },
                            onPhotoPaper = { photoPaper = it },
                            onPhotoLandscape = { photoLandscape = it },
                            onPhotosPerSheet = { photosPerSheet = it },
                            onPhotoMargin = { photoMargin = it },
                            onPrintImage = { printSelectedImage() },
                            onPrintSingle = { printSingleSided() },
                            onPrintFront = { printPass(PageSide.FRONT) },
                            onPrintBack = { printPass(PageSide.BACK) },
                            onConfirmFrontPrint = { confirmFrontPassFinished() },
                            onInvalidateFrontPass = { reason -> invalidateFrontPass(reason) },
                            onBackOrder = { backOrder = it },
                            onCalibrate = { invalidateFrontPass("Printer calibration was opened."); wizardStep = 0; guideStep = 0; wizardOpen = true }
                        )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        pageThumbnails.forEach { (_, bitmap) ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        pageThumbnails.clear()
        super.onDestroy()
    }

    private fun submitPrintJob(
        title: String,
        adapter: android.print.PrintDocumentAdapter,
        attributes: PrintAttributes? = null
    ): PrintJob? {
        return try {
            val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(title, adapter, attributes)
        } catch (error: Exception) {
            status = "Unable to open Android's print dialog: ${error.message ?: "Unknown error"}"
            null
        }
    }

    private fun currentDuplexPassSettings() = DuplexPassSettings(
        documentId = selectedPdf?.toString().orEmpty(),
        documentLabel = pdfName ?: "No PDF selected",
        pageSelection = pageRange,
        pageCount = pageCount,
        pagesPerSheet = pdfPagesPerSheet,
        copies = duplexCopies,
        grayscale = grayscalePdf,
        booklet = bookletMode,
        backOrientation = backOrientation,
        paperExit = exitChoice,
        paperInput = inputChoice,
        outputSide = outputChoice
    )

    private fun invalidateFrontPass(reason: String) {
        if (frontPassStarted || frontPassJob != null || frontPassSnapshot != null) {
            frontPassInvalidationReason = reason
        }
        frontPassStarted = false
        frontPassJob = null
        frontPassOverrideAllowed = false
    }

    private fun currentFrontPassDifferences(): List<String> =
        frontPassSnapshot?.differencesFrom(currentDuplexPassSettings()).orEmpty()

    /** Allow the reverse pass only after Android confirms the front job and its settings still match. */
    private fun confirmFrontPassFinished(): Boolean {
        if (!frontPassStarted) {
            status = frontPassInvalidationReason
                ?: "The front pass is no longer valid. Print the front sides again."
            return false
        }
        val job = frontPassJob
        if (job == null) {
            invalidateFrontPass("The front print job could not be tracked.")
            status = "The front print job could not be tracked. Start the front pass again."
            return false
        }
        return when {
            job.isCompleted -> {
                val differences = currentFrontPassDifferences()
                status = if (differences.isEmpty()) {
                    "Front pass completed. You can now reload the paper and continue."
                } else {
                    "Front pass completed, but settings have changed. Review the warning before printing backs; you can continue if the paper stack is still correct."
                }
                true
            }
            job.isCancelled -> {
                frontPassOverrideAllowed = true
                frontPassInvalidationReason = "Android reports that the front print job was cancelled. Some pages may already have printed. Check the paper stack carefully before deciding whether to continue."
                status = "Front print job cancelled. You can restart the fronts or review the warning and continue with the backs if the printed stack is usable."
                true
            }
            job.isFailed -> {
                frontPassOverrideAllowed = true
                frontPassInvalidationReason = "Android reports that the front print job failed. The printer may have printed some pages before the failure. Check the paper stack carefully before deciding whether to continue."
                status = "Front print job failed. You can restart the fronts or review the warning and continue with the backs if the printed stack is usable."
                true
            }
            job.isBlocked -> {
                status = "The front print job is blocked by the printer service. Resolve the issue before continuing."
                false
            }
            else -> {
                status = "Android's print service has not marked the front pass complete yet. Wait for printing to finish, then continue."
                false
            }
        }
    }

    private fun printSelectedImage() {
        if (selectedImages.isEmpty()) return
        invalidateFrontPass("A photo print job was started instead of the duplex pass.")
        val sizes = mapOf("A4" to (8270 to 11690), "A5" to (5830 to 8270), "4×6" to (4000 to 6000))
        val base = sizes[photoPaper] ?: sizes.getValue("A4")
        val width = if (photoLandscape) base.second else base.first
        val height = if (photoLandscape) base.first else base.second
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize("FLIPDUPLEX_$photoPaper", photoPaper, width, height))
            .setResolution(PrintAttributes.Resolution("photo", "Photo", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        if (submitPrintJob(
                "FlipDuplex photos",
                ImagePrintAdapter(this, selectedImages.toList(), width, height, photosPerSheet, (photoMargin * 39.37f).toInt()),
                attributes
            ) == null
        ) return
        addHistory("Photos · ${selectedImages.size} image(s)")
        status = "Photo print dialog opened. Check paper size and orientation in the print screen."
    }

    private fun addHistory(entry: String) {
        printHistory.add(0, "${java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())} · $entry")
        while (printHistory.size > 12) printHistory.removeAt(printHistory.lastIndex)
        prefs.edit().putString("history", printHistory.joinToString("\n")).apply()
    }

    private fun printCalibrationPass(front: Boolean) {
        invalidateFrontPass("A printer calibration test was started.")
        val pages = if (front) listOf(3, 1) else listOf(2, 4)
        if (submitPrintJob(
                if (front) "FlipDuplex calibration - front test" else "FlipDuplex calibration - back test",
                PrinterTestPrintAdapter(pages, if (front) "FRONT" else "BACK")
            ) == null
        ) return
        status = if (front) "Calibration front test sent to Android print service." else "Calibration back test sent to Android print service."
    }

    private fun savePrintPreset() {
        val cleanName = printPresetName.trim().take(40)
        if (cleanName.isBlank()) {
            status = "Enter a name for the print preset."
            return
        }
        val encoded = listOf(
            pdfPagesPerSheet.coerceIn(1, 4).toString(),
            grayscalePdf.toString(),
            bookletMode.toString(),
            photoPaper,
            photoLandscape.toString(),
            photosPerSheet.coerceIn(1, 4).toString(),
            photoMargin.coerceIn(0, 15).toString()
        ).joinToString("|")
        val names = (prefs.getStringSet("printPresets", emptySet()) ?: emptySet()).toMutableSet().apply { add(cleanName) }
        prefs.edit()
            .putString("printPreset:$cleanName", encoded)
            .putStringSet("printPresets", names)
            .apply()
        if (!savedPrintPresets.contains(cleanName)) savedPrintPresets.add(cleanName)
        printPresetName = cleanName
        status = "Saved print preset: $cleanName"
    }

    private fun loadPrintPreset(name: String) {
        val values = prefs.getString("printPreset:$name", null)?.split("|") ?: return
        if (values.size != 7) {
            status = "This print preset is incomplete and could not be loaded."
            return
        }
        val nextBookletMode = values[2].toBooleanStrictOrNull() ?: false
        val nextPagesPerSheet = if (nextBookletMode) 1 else values[0].toIntOrNull()?.coerceIn(1, 4) ?: 1
        val nextGrayscalePdf = values[1].toBooleanStrictOrNull() ?: false
        pdfPagesPerSheet = nextPagesPerSheet
        grayscalePdf = nextGrayscalePdf
        bookletMode = nextBookletMode
        photoPaper = values[3].takeIf { it in setOf("A4", "A5", "4×6") } ?: "A4"
        photoLandscape = values[4].toBooleanStrictOrNull() ?: false
        photosPerSheet = values[5].toIntOrNull()?.coerceIn(1, 4) ?: 1
        photoMargin = values[6].toIntOrNull()?.coerceIn(0, 15) ?: 5
        printPresetName = name
        status = "Applied print preset: $name. Page selection and printer calibration were left unchanged."
    }

    private fun savePrinterProfile() {
        val cleanName = profileName.trim().take(40)
        if (cleanName.isBlank()) { status = "Enter a printer profile name."; return }
        val encoded = listOf(exitChoice.name, inputChoice.name, outputChoice.name, backOrientation.name, backOrder.name).joinToString("|")
        val names = (prefs.getStringSet("profiles", emptySet()) ?: emptySet()).toMutableSet().apply { add(cleanName) }
        prefs.edit()
            .putString("profile:$cleanName", encoded)
            .putStringSet("profiles", names)
            .putString("activeProfile", cleanName)
            .putString("backOrder", backOrder.name)
            .putString("exit", exitChoice.name)
            .putString("input", inputChoice.name)
            .putString("output", outputChoice.name)
            .putString("backOrientation", backOrientation.name)
            .putBoolean("profileCalibrated:$cleanName", calibrated)
            .putBoolean("calibrated", calibrated)
            .apply()
        if (!savedProfiles.contains(cleanName)) savedProfiles.add(cleanName)
        profileName = cleanName
        status = "Saved printer profile: $cleanName"
    }

    private fun loadPrinterProfile(name: String) {
        val values = prefs.getString("profile:$name", null)?.split("|") ?: return
        if (values.size < 5) return
        exitChoice = runCatching { PaperExit.valueOf(values[0]) }.getOrDefault(PaperExit.FRONT)
        inputChoice = runCatching { PaperInput.valueOf(values[1]) }.getOrDefault(PaperInput.BACK)
        outputChoice = runCatching { OutputSide.valueOf(values[2]) }.getOrDefault(OutputSide.PRINTED_SIDE_UP)
        backOrientation = runCatching { BackOrientation.valueOf(values[3]) }.getOrDefault(BackOrientation.RIGHT_WAY_UP)
        backOrder = runCatching { PageOrder.valueOf(values[4]) }.getOrDefault(PageOrder.REVERSE)
        profileName = name
        calibrated = prefs.getBoolean("profileCalibrated:$name", prefs.getBoolean("calibrated", false))
        prefs.edit()
            .putString("activeProfile", name)
            .putString("backOrder", backOrder.name)
            .putString("exit", exitChoice.name)
            .putString("input", inputChoice.name)
            .putString("output", outputChoice.name)
            .putString("backOrientation", backOrientation.name)
            .putBoolean("calibrated", calibrated)
            .apply()
        status = "Loaded printer profile: $name"
    }

    private fun saveCalibration() {
        invalidateFrontPass("Printer calibration settings were changed.")
        backOrder = if (backTestNumber == 4) PageOrder.REVERSE else PageOrder.NORMAL
        prefs.edit()
            .putBoolean("calibrated", true)
            .putString("backOrder", backOrder.name)
            .putString("exit", exitChoice.name)
            .putString("input", inputChoice.name)
            .putString("output", outputChoice.name)
            .putString("backOrientation", backOrientation.name)
            .apply()
        calibrated = true
        savePrinterProfile()
        wizardOpen = false
        status = "Printer setup saved. Run a small test print before an important document."
    }

    private fun parsePageRange(input: String, totalPages: Int): Set<Int>? {
        if (input.isBlank() || input.trim().equals("All pages", ignoreCase = true)) return (1..totalPages).toSet()
        val result = linkedSetOf<Int>()
        return try {
            input.split(",").forEach { part ->
                val token = part.trim()
                if (token.isEmpty()) return null
                if (token.contains("-")) {
                    val bounds = token.split("-").map { it.trim().toInt() }
                    if (bounds.size != 2 || bounds[0] < 1 || bounds[1] < bounds[0] || bounds[1] > totalPages) return null
                    result.addAll(bounds[0]..bounds[1])
                } else {
                    val page = token.toInt()
                    if (page !in 1..totalPages) return null
                    result.add(page)
                }
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) { null }
    }

    private fun printSingleSided() {
        invalidateFrontPass("A single-sided print job was started instead of the duplex pass.")
        val uri = selectedPdf ?: return
        if (pageCount <= 0) return
        val allowedPages = parsePageRange(pageRange, pageCount)
        if (allowedPages == null) {
            status = "Invalid page range. Use formats like 1-5, 8, 10-12."
            return
        }
        val pages = allowedPages.sorted().map { it - 1 }
        if (pages.isEmpty()) {
            status = "There are no pages selected for printing."
            return
        }
        if (submitPrintJob(
                "FlipDuplex - single-sided pages",
                PdfPassPrintAdapter(
                    this,
                    uri,
                    pages,
                    rotatePages180 = false,
                    pagesPerSheet = pdfPagesPerSheet,
                    grayscale = grayscalePdf,
                    booklet = false
                )
            ) == null
        ) return
        addHistory("${pdfName ?: "PDF"} · single-sided · pages ${allowedPages.sorted().joinToString()}")
        status = "Single-sided print dialog opened for ${allowedPages.size} selected page(s)."
    }

    private fun printPass(side: PageSide): Boolean {
        if (side == PageSide.BACK && !frontPassStarted) {
            status = frontPassInvalidationReason ?: "The front-side pass is no longer valid. Print the front sides again before printing backs."
            return false
        }
        if (side == PageSide.BACK &&
            frontPassJob?.isCompleted != true &&
            !frontPassOverrideAllowed
        ) {
            status = "Android has not confirmed that the front print job completed. Wait for it to finish before printing backs."
            return false
        }
        val uri = selectedPdf
        if (uri == null || pageCount <= 0) {
            status = "Choose a readable PDF before starting a print pass."
            return false
        }
        val order = if (side == PageSide.FRONT) PageOrder.NORMAL else backOrder
        val allowedPages = parsePageRange(pageRange, pageCount)
        if (allowedPages == null) {
            status = "Invalid page range. Use formats like 1-5, 8, 10-12."
            return false
        }
        if (!bookletMode && !DuplexPlan.hasPagesOnBothSides(allowedPages)) {
            status = "Manual duplex needs at least one odd and one even page. Use single-sided printing for an odd-only or even-only selection."
            return false
        }
        val pages = if (bookletMode) {
            DuplexPlan.bookletImposition(allowedPages.sorted().map { it - 1 }, side, order)
        } else DuplexPlan.pagesForSelection(pageCount, side, order, allowedPages, pdfPagesPerSheet)
        if (pages.isEmpty()) {
            status = "There are no pages in this pass."
            return false
        }
        val passPages = List(duplexCopies.coerceIn(1, 20)) { pages }.flatten()
        val submittedJob = submitPrintJob(
            "FlipDuplex - ${side.name.lowercase()} sides (${duplexCopies} ${if (duplexCopies == 1) "copy" else "copies"})",
            PdfPassPrintAdapter(
                this,
                uri,
                passPages,
                rotatePages180 = side == PageSide.BACK && prefs.getString("backOrientation", "RIGHT_WAY_UP") == "UPSIDE_DOWN",
                pagesPerSheet = pdfPagesPerSheet,
                grayscale = grayscalePdf,
                booklet = bookletMode
            )
        )
        if (submittedJob == null) {
            if (side == PageSide.FRONT) {
                invalidateFrontPass("The front print job could not be submitted.")
            }
            return false
        }
        addHistory("${pdfName ?: "PDF"} · ${side.name.lowercase()} sides · ${duplexCopies} ${if (duplexCopies == 1) "copy" else "copies"}")
        if (side == PageSide.FRONT) {
            frontPassJob = submittedJob
            frontPassSnapshot = currentDuplexPassSettings()
            frontPassInvalidationReason = null
            frontPassOverrideAllowed = false
            frontPassStarted = true
            status = "Front-side print dialog opened. The back pass unlocks only after Android reports this job complete."
        } else {
            frontPassStarted = false
            frontPassJob = null
            frontPassOverrideAllowed = false
            frontPassSnapshot = null
            frontPassInvalidationReason = null
            status = "Back-side print dialog opened. This duplex pass is now consumed; start a new front pass before printing backs again."
        }
        return true
    }
}

@Composable
private fun FlipDuplexScreen(
    onHome: () -> Unit,
    pdfName: String?,
    pageCount: Int,
    pageRange: String,
    pdfPagesPerSheet: Int,
    onPdfPagesPerSheet: (Int) -> Unit,
    grayscalePdf: Boolean,
    onGrayscalePdf: (Boolean) -> Unit,
    bookletMode: Boolean,
    onBookletMode: (Boolean) -> Unit,
    pageThumbnails: List<Pair<Int, Bitmap>>,
    visualPageOrder: List<Int>,
    onMoveVisualPage: (Int, Int) -> Unit,
    onSaveVisualOrder: () -> Unit,
    pageRotations: Map<Int, Int>,
    deletedPdfPages: Set<Int>,
    onRotatePdfPage: (Int) -> Unit,
    onToggleDeletedPdfPage: (Int) -> Unit,
    onSaveEditedPdf: () -> Unit,
    selectedPreviewPages: Set<Int>,
    onTogglePreviewPage: (Int) -> Unit,
    onClearPreviewSelection: () -> Unit,
    onPageRangeChange: (String) -> Unit,
    onPagePreset: (String) -> Unit,
    pageOrderInput: String,
    onPageOrderInput: (String) -> Unit,
    onMergePdfs: () -> Unit,
    onCreatePagePdf: () -> Unit,
    onExportCurrentSelection: () -> Unit,
    status: String,
    backOrder: PageOrder,
    copies: Int,
    onCopiesChange: (Int) -> Unit,
    frontPassStarted: Boolean,
    frontPassInvalidationReason: String?,
    frontPassDifferences: List<String>,
    onInvalidateFrontPass: (String) -> Unit,
    calibrated: Boolean,
    paperExit: PaperExit,
    paperInput: PaperInput,
    outputSide: OutputSide,
    backOrientation: BackOrientation,
    imageName: String?,
    photoPaper: String,
    photoLandscape: Boolean,
    photosPerSheet: Int,
    photoMargin: Int,
    history: List<String>,
    profileName: String,
    savedProfiles: List<String>,
    printPresetName: String,
    savedPrintPresets: List<String>,
    onPrintPresetNameChange: (String) -> Unit,
    onSavePrintPreset: () -> Unit,
    onSelectPrintPreset: (String) -> Unit,
    onProfileNameChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onChoose: () -> Unit,
    onChooseImage: () -> Unit,
    onPhotoPaper: (String) -> Unit,
    onPhotoLandscape: (Boolean) -> Unit,
    onPhotosPerSheet: (Int) -> Unit,
    onPhotoMargin: (Int) -> Unit,
    onPrintImage: () -> Unit,
    onPrintSingle: () -> Unit,
    onPrintFront: () -> Boolean,
    onPrintBack: () -> Boolean,
    onConfirmFrontPrint: () -> Boolean,
    onBackOrder: (PageOrder) -> Unit,
    onCalibrate: () -> Unit
) {
    val navy = androidx.compose.ui.graphics.Color(0xFF142B4A)
    val blue = MaterialTheme.colorScheme.primary
    var selectedTool by remember { mutableStateOf("print") }
    fun requestDuplexChange(
        @Suppress("UNUSED_PARAMETER") label: String,
        @Suppress("UNUSED_PARAMETER") invalidateBeforeApply: Boolean = false,
        action: () -> Unit
    ) {
        action()
    }
    val bookletSheets = remember(pageRange, pageCount, bookletMode) {
        if (bookletMode) buildBookletPreview(pageRange, pageCount) else emptyList()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onHome) { Text("←  Home") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("FLIPDUPLEX", style = MaterialTheme.typography.labelLarge, color = blue)
                Text("Print smarter.", style = MaterialTheme.typography.headlineMedium)
                Text("Manual duplex made simple", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Text("FD", Modifier.padding(horizontal = 15.dp, vertical = 12.dp), style = MaterialTheme.typography.titleLarge, color = navy)
            }
        }

        Card(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (calibrated) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(if (calibrated) "✓" else "!", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(profileName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (calibrated) "Printer setup saved · " + backOrder.name.lowercase() + " back order"
                        else "Printer setup needs calibration",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { requestDuplexChange("printer calibration") { onCalibrate() } }) {
                    Text(if (calibrated) "Review" else "Set up")
                }
            }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("print" to "Print", "pdf" to "PDF tools", "duplex" to "Duplex", "printer" to "Printer").forEach { (key, label) ->
                FilterChip(selected = selectedTool == key, onClick = { selectedTool = key }, label = { Text(label, maxLines = 1, softWrap = false) })
            }
        }
        if (selectedTool == "printer") {
        SectionHeading("Print presets", "Save reusable PDF and photo layout settings")
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = printPresetName,
                    onValueChange = onPrintPresetNameChange,
                    label = { Text("Preset name") },
                    placeholder = { Text("e.g. College notes, Booklet, Photo prints") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onSavePrintPreset, modifier = Modifier.fillMaxWidth()) {
                    Text("Save current print settings")
                }
                if (savedPrintPresets.isNotEmpty()) {
                    Text("APPLY A SAVED PRESET", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        savedPrintPresets.forEach { name ->
                            OutlinedButton(
                                onClick = { requestDuplexChange("print preset") { onSelectPrintPreset(name) } },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(name, modifier = Modifier.weight(1f)) }
                        }
                    }
                } else {
                    Text("No presets saved yet. Save your current layout to reuse it next time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Presets include PDF pages-per-sheet, grayscale, booklet mode and photo layout. They do not change the selected document, page range or printer calibration.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionHeading("Printer profiles", "Save paper-feed settings for each printer")
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = profileName, onValueChange = onProfileNameChange,
                    label = { Text("Printer name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onSaveProfile, modifier = Modifier.fillMaxWidth()) { Text("Save current settings") }
                if (savedProfiles.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        savedProfiles.forEach { name ->
                            FilterChip(selected = name == profileName, onClick = { requestDuplexChange("printer profile") { onSelectProfile(name) } }, label = { Text(name) })
                        }
                    }
                }
            }
        }

        }
        if (selectedTool == "print") {
            SectionHeading("Print", "Choose a document or photos, then select a print mode.")

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                            Text("PDF", Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Document", style = MaterialTheme.typography.titleMedium)
                            Text(pdfName ?: "No PDF selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            if (pageCount > 0) Text("$pageCount pages", style = MaterialTheme.typography.labelMedium, color = blue)
                        }
                    }
                    Button(
                        onClick = { requestDuplexChange("selected PDF", invalidateBeforeApply = false) { onChoose() } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (pdfName == null) "Choose PDF" else "Change PDF") }
                    Text(
                        if (pageCount == 0) "Choose a PDF to enable page selection, PDF editing and printing."
                        else "Ready for single-sided or guided duplex printing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                            Text("IMG", Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Photo printing", style = MaterialTheme.typography.titleMedium)
                            Text(imageName ?: "No photos selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(onClick = onChooseImage, modifier = Modifier.fillMaxWidth()) {
                        Text(if (imageName == null) "Choose photos" else "Change photos")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Photo layout", style = MaterialTheme.typography.titleSmall)
                    Text("Paper size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("A4", "A5", "4×6").forEach { size ->
                            FilterChip(selected = photoPaper == size, onClick = { onPhotoPaper(size) }, label = { Text(size) })
                        }
                    }
                    Text("Orientation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !photoLandscape, onClick = { onPhotoLandscape(false) }, label = { Text("Portrait") })
                        FilterChip(selected = photoLandscape, onClick = { onPhotoLandscape(true) }, label = { Text("Landscape") })
                    }
                    Text("Photos per sheet", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 4).forEach { count ->
                            FilterChip(selected = photosPerSheet == count, onClick = { onPhotosPerSheet(count) }, label = { Text("$count") })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Margins", style = MaterialTheme.typography.bodyMedium)
                        Text("$photoMargin mm", style = MaterialTheme.typography.labelLarge, color = blue)
                    }
                    Slider(value = photoMargin.toFloat(), onValueChange = { onPhotoMargin(it.toInt()) }, valueRange = 0f..15f, steps = 14)
                    Button(onClick = onPrintImage, enabled = imageName != null, modifier = Modifier.fillMaxWidth()) {
                        Text("Print selected photos")
                    }
                }
            }

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Single-sided PDF printing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Print the selected PDF pages on one side only. For front-and-back printing, use the Duplex tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onPrintSingle, enabled = pageCount > 0, modifier = Modifier.fillMaxWidth()) {
                        Text("Print PDF · single-sided")
                    }
                }
            }
        }

        if (selectedTool == "pdf") {
            val oddPageRange = (1..pageCount).filter { it % 2 == 1 }.joinToString(",")
            val evenPageRange = (1..pageCount).filter { it % 2 == 0 }.joinToString(",")
            SectionHeading("PDF tools", "Preview, organise, edit and export pages without changing the original file.")

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                        Text("PDF", Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(pdfName ?: "No PDF selected", style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text(
                            if (pageCount > 0) "$pageCount pages · ready for PDF tools" else "Choose a PDF to enable these tools",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (pageCount == 0) TextButton(onClick = onChoose) { Text("Choose") }
                }
            }

            SectionHeading("Page preview", "Select pages and adjust their order visually.")
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pageThumbnails.isEmpty()) {
                        Text("Page previews will appear here after you choose a PDF. The first 20 pages are previewed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(visualPageOrder.mapNotNull { number -> pageThumbnails.firstOrNull { it.first == number } }, key = { it.first }) { item ->
                                val selected = selectedPreviewPages.isEmpty() || selectedPreviewPages.contains(item.first)
                                Card(
                                    modifier = Modifier.width(104.dp).clickable { requestDuplexChange("page selection") { onTogglePreviewPage(item.first) } },
                                    colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                                    border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        androidx.compose.foundation.Image(
                                            bitmap = item.second.asImageBitmap(),
                                            contentDescription = "PDF page " + item.first,
                                            modifier = Modifier.fillMaxWidth().height(132.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                        Text("Position " + (visualPageOrder.indexOf(item.first) + 1) + " · Page " + item.first, style = MaterialTheme.typography.labelMedium)
                                        Text(if (selected) "Included" else "Excluded", style = MaterialTheme.typography.labelSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = { onMoveVisualPage(item.first, -1) }, enabled = visualPageOrder.indexOf(item.first) > 0) { Text("←") }
                                            TextButton(onClick = { onMoveVisualPage(item.first, 1) }, enabled = visualPageOrder.indexOf(item.first) in 0 until visualPageOrder.lastIndex) { Text("→") }
                                        }
                                    }
                                }
                            }
                        }
                        if (pageCount > pageThumbnails.size) {
                            Text("Showing the first " + pageThumbnails.size + " of " + pageCount + " pages. Use page numbers below for later pages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { requestDuplexChange("page selection") { onClearPreviewSelection() } }, enabled = selectedPreviewPages.isNotEmpty()) { Text("Clear selection") }
                            TextButton(onClick = onSaveVisualOrder, enabled = pageCount > 1) { Text("Save page order") }
                        }
                    }
                }
            }

            SectionHeading("Edit pages", "Rotate pages or remove unwanted pages. The source PDF remains unchanged.")
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pageThumbnails.isEmpty()) {
                        Text("Choose a PDF to view page-level edit controls.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        pageThumbnails.forEach { item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Page " + item.first, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text((pageRotations[item.first] ?: 0).toString() + "°")
                                TextButton(onClick = { onRotatePdfPage(item.first) }) { Text("Rotate") }
                                TextButton(onClick = { onToggleDeletedPdfPage(item.first) }) { Text(if (deletedPdfPages.contains(item.first)) "Restore" else "Remove") }
                            }
                            if (item.first != pageThumbnails.lastOrNull()?.first) HorizontalDivider()
                        }
                        if (pageCount > pageThumbnails.size) Text("Individual controls are available for the first " + pageThumbnails.size + " pages; later pages remain unchanged.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(deletedPdfPages.size.toString() + " page(s) marked for removal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onSaveEditedPdf, enabled = pageCount > 0 && deletedPdfPages.size < pageCount, modifier = Modifier.fillMaxWidth()) {
                        Text("Save edited PDF")
                    }
                }
            }

            SectionHeading("Page layout and print preparation", "Choose how PDF pages are arranged when printing.")
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pages per sheet", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 4).forEach { count ->
                            FilterChip(selected = pdfPagesPerSheet == count, onClick = { requestDuplexChange("pages per sheet") { onPdfPagesPerSheet(count) } }, enabled = !bookletMode, label = { Text(if (count == 1) "1 page" else "$count pages") })
                        }
                    }
                    Text(
                        if (bookletMode) "Booklet mode places two portrait pages side by side on landscape sheets."
                        else when (pdfPagesPerSheet) { 1 -> "One PDF page per sheet."; 2 -> "Two pages side by side on each sheet."; else -> "Four pages in a 2 × 2 grid on each sheet." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!bookletMode && pdfPagesPerSheet > 1) Text("Pages are reduced to fit. Check the print preview before printing small text.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text("Booklet layout") },
                        supportingContent = { Text("Automatically reorder pages for folding; blank pages are added when needed.") },
                        trailingContent = { Switch(checked = bookletMode, onCheckedChange = { value -> requestDuplexChange("booklet mode") { onBookletMode(value) } }) }
                    )
                    if (bookletMode) {
                        if (pageCount <= 0) {
                            Text("Choose a PDF to preview the booklet layout.", style = MaterialTheme.typography.bodySmall)
                        } else if (bookletSheets.isEmpty()) {
                            Text("Enter a valid page range to see the booklet preview.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(bookletSheets.size.toString() + " landscape sheet(s) · " + (bookletSheets.size * 2) + " sides", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            bookletSheets.forEachIndexed { index, sheet ->
                                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Sheet " + (index + 1), style = MaterialTheme.typography.titleSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            BookletPreviewSide("FRONT", sheet.frontLeft, sheet.frontRight, Modifier.weight(1f))
                                            BookletPreviewSide("BACK", sheet.backLeft, sheet.backRight, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text("Grayscale printing") },
                        supportingContent = { Text("Prepare a black-and-white print pass. Actual ink savings depend on printer settings.") },
                        trailingContent = { Switch(checked = grayscalePdf, onCheckedChange = { value -> requestDuplexChange("grayscale setting") { onGrayscalePdf(value) } }) }
                    )
                }
            }

            SectionHeading("Page selection", "Choose which pages are used for printing.")
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pageRange,
                        onValueChange = { value -> requestDuplexChange("page selection") { onPageRangeChange(value) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Pages to print") },
                        placeholder = { Text("All pages or 1-5, 8, 10-12") },
                        supportingText = { Text("Use commas for separate pages and hyphens for ranges.") },
                        singleLine = true,
                        enabled = pageCount > 0
                    )
                    Text(
                        if (pageCount > 0) "Document contains $pageCount pages."
                        else "Choose a PDF to enable page selection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = pageRange.equals("All pages", ignoreCase = true), onClick = { requestDuplexChange("page selection") { onPagePreset("all") } }, enabled = pageCount > 0, label = { Text("All") })
                        FilterChip(selected = pageCount > 0 && pageRange == oddPageRange, onClick = { requestDuplexChange("page selection") { onPagePreset("odd") } }, enabled = pageCount > 0, label = { Text("Odd") })
                        FilterChip(selected = pageCount > 0 && pageRange == evenPageRange, onClick = { requestDuplexChange("page selection") { onPagePreset("even") } }, enabled = pageCount > 0, label = { Text("Even") })
                    }
                }
            }

            SectionHeading("Create and export PDFs", "Extract, reorder or merge pages without rasterising the original text and vectors.")
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(
                        value = pageOrderInput,
                        onValueChange = onPageOrderInput,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Pages to export / order") },
                        placeholder = { Text("Example: 428-438 or 3, 1, 2") },
                        supportingText = { Text("Use page numbers from the PDF, comma-separated or as ranges. Order matters for reordered exports.") },
                        singleLine = true,
                        enabled = pageCount > 0
                    )
                    OutlinedButton(
                        onClick = onExportCurrentSelection,
                        enabled = pageCount > 0 && pageOrderInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Export entered pages · original quality")
                    }
                    Button(onClick = onCreatePagePdf, enabled = pageCount > 0, modifier = Modifier.fillMaxWidth()) {
                        Text("Create reordered / extracted PDF")
                    }
                    HorizontalDivider()
                    Text("Combine two or more PDFs into one document.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = onMergePdfs, modifier = Modifier.fillMaxWidth()) {
                        Text("Select PDFs to merge")
                    }
                }
            }
        }

        if (selectedTool == "duplex") {
        DuplexWorkflowScreen(
            pageCount = pageCount, pageRange = pageRange,
            onPageRangeChange = { value -> requestDuplexChange("page selection") { onPageRangeChange(value) } },
            onPagePreset = { preset -> requestDuplexChange("page selection") { onPagePreset(preset) } },
            frontPassStarted = frontPassStarted,
            frontPassInvalidationReason = frontPassInvalidationReason,
            frontPassDifferences = frontPassDifferences,
            onInvalidateFrontPass = onInvalidateFrontPass,
            paperExit = paperExit,
            paperInput = paperInput,
            outputSide = outputSide,
            backOrientation = backOrientation, backOrder = backOrder,
            copies = copies, onCopiesChange = onCopiesChange,
            grayscale = grayscalePdf, pagesPerSheet = pdfPagesPerSheet, bookletMode = bookletMode,
            onGrayscaleChange = { value -> requestDuplexChange("grayscale setting") { onGrayscalePdf(value) } },
            onPagesPerSheetChange = { value -> requestDuplexChange("pages per sheet") { onPdfPagesPerSheet(value) } },
            onBookletChange = { value -> requestDuplexChange("booklet mode") { onBookletMode(value) } },
            onBackOrder = onBackOrder, onPrintFront = onPrintFront,
            onPrintBack = onPrintBack, onConfirmFrontPrint = onConfirmFrontPrint,
            onSingleSided = onPrintSingle
        )

        }
        Card(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Activity", style = MaterialTheme.typography.titleSmall)
                Text(status, style = MaterialTheme.typography.bodySmall)
                if (history.isNotEmpty()) {
                    Text("Recent submissions", style = MaterialTheme.typography.labelMedium)
                    history.take(3).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2) }
                    Text("History records jobs sent to Android's print service, not confirmed completed prints.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text("Files remain on this device. Printing is handled by Android's print service.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class BookletSheetPreview(
    val frontLeft: Int?,
    val frontRight: Int?,
    val backLeft: Int?,
    val backRight: Int?
)

private fun buildBookletPreview(pageRange: String, totalPages: Int): List<BookletSheetPreview> {
    if (totalPages <= 0) return emptyList()
    val selected = linkedSetOf<Int>()
    try {
        if (pageRange.isBlank() || pageRange.trim().equals("All pages", ignoreCase = true)) {
            selected.addAll(1..totalPages)
        } else {
            pageRange.split(",").forEach { part ->
                val token = part.trim()
                if (token.isEmpty()) return emptyList()
                if (token.contains("-")) {
                    val bounds = token.split("-").map { it.trim().toInt() }
                    if (bounds.size != 2 || bounds[0] < 1 || bounds[1] < bounds[0] || bounds[1] > totalPages) return emptyList()
                    selected.addAll(bounds[0]..bounds[1])
                } else {
                    val page = token.toInt()
                    if (page !in 1..totalPages) return emptyList()
                    selected.add(page)
                }
            }
        }
    } catch (_: Exception) {
        return emptyList()
    }
    if (selected.isEmpty()) return emptyList()
    val pages = selected.sorted().toMutableList()
    while (pages.size % 4 != 0) pages.add(-1)
    return (0 until pages.size / 4).map { sheet ->
        val base = sheet * 4
        val last = pages.lastIndex
        BookletSheetPreview(
            frontLeft = pages[last - base].takeIf { it > 0 },
            frontRight = pages[base].takeIf { it > 0 },
            backLeft = pages[base + 1].takeIf { it > 0 },
            backRight = pages[last - base - 1].takeIf { it > 0 }
        )
    }
}

@Composable
private fun BookletPreviewSide(title: String, leftPage: Int?, rightPage: Int?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(leftPage, rightPage).forEach { page ->
                Surface(
                    modifier = Modifier.weight(1f).height(76.dp),
                    shape = MaterialTheme.shapes.small,
                    color = if (page == null) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Text(if (page == null) "Blank" else "Page", style = MaterialTheme.typography.labelSmall)
                        Text(page?.toString() ?: "—", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlipLauncherScreen(
    onPrint: () -> Unit,
    onOpenFile: () -> Unit,
    onChoosePhotos: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit
) {
    val ink = androidx.compose.ui.graphics.Color(0xFF20242C)
    val muted = androidx.compose.ui.graphics.Color(0xFF68717F)
    val blue = androidx.compose.ui.graphics.Color(0xFF2456A6)
    val page = androidx.compose.ui.graphics.Color(0xFFF7F8FA)
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val closeDrawer: (() -> Unit) -> Unit = { action ->
        scope.launch { drawerState.close(); action() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = androidx.compose.ui.graphics.Color.White
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = MaterialTheme.shapes.large, color = blue, modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("↔", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("FlipDuplex", style = MaterialTheme.typography.titleLarge, color = ink)
                        Text("Print smarter.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(label = { Text("Print") }, selected = false, onClick = { closeDrawer(onPrint) }, icon = { Text("▣") }, modifier = Modifier.padding(horizontal = 12.dp))
                NavigationDrawerItem(label = { Text("History") }, selected = false, onClick = { closeDrawer(onHistory) }, icon = { Text("◷") }, modifier = Modifier.padding(horizontal = 12.dp))
                NavigationDrawerItem(label = { Text("Settings") }, selected = false, onClick = { closeDrawer(onSettings) }, icon = { Text("⚙") }, modifier = Modifier.padding(horizontal = 12.dp))
                NavigationDrawerItem(label = { Text("About") }, selected = false, onClick = { closeDrawer(onAbout) }, icon = { Text("ⓘ") }, modifier = Modifier.padding(horizontal = 12.dp))
                Spacer(Modifier.weight(1f))
                Text("Files stay on this phone. No account required.", Modifier.padding(22.dp), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    ) {
        Column(Modifier.fillMaxSize().background(page)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Text("☰", style = MaterialTheme.typography.titleLarge, color = ink)
                }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text("FlipDuplex", style = MaterialTheme.typography.titleLarge, color = ink)
                    Text("Simple, reliable printing", style = MaterialTheme.typography.labelSmall, color = muted)
                }
                Surface(shape = MaterialTheme.shapes.large, color = androidx.compose.ui.graphics.Color(0xFFE8EEF9)) {
                    Text("FD", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = blue, style = MaterialTheme.typography.titleMedium)
                }
            }
            HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFFE5E8ED))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("What would you like to print?", style = MaterialTheme.typography.headlineSmall, color = ink)
                    Text("Choose a document or photos to get started.", style = MaterialTheme.typography.bodyMedium, color = muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LauncherActionCard("▤", "Print PDF", "Select a document", Modifier.weight(1f), blue, onOpenFile)
                        LauncherActionCard("▧", "Print photos", "Choose images", Modifier.weight(1f), blue, onChoosePhotos)
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onPrint),
                        shape = MaterialTheme.shapes.large,
                        color = androidx.compose.ui.graphics.Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFE1E5EB))
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = MaterialTheme.shapes.medium, color = androidx.compose.ui.graphics.Color(0xFFEAF0FA)) {
                                Text("↔", Modifier.padding(12.dp), color = blue, style = MaterialTheme.typography.titleLarge)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Manual duplex printing", style = MaterialTheme.typography.titleMedium, color = ink)
                                Text("Guided front-side and back-side workflow", style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                            Text("›", style = MaterialTheme.typography.headlineMedium, color = muted)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("More", style = MaterialTheme.typography.titleMedium, color = ink)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LauncherUtilityCard("◷", "Print history", Modifier.weight(1f), onHistory)
                        LauncherUtilityCard("⚙", "Printer settings", Modifier.weight(1f), onSettings)
                    }
                }
                Surface(shape = MaterialTheme.shapes.large, color = androidx.compose.ui.graphics.Color(0xFFEEF2F8)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✓", color = blue, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(10.dp))
                        Text("Your files remain on this device. Printing uses Android's print service.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherActionCard(
    icon: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.heightIn(min = 142.dp).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = androidx.compose.ui.graphics.Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFE1E5EB))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = MaterialTheme.shapes.medium, color = androidx.compose.ui.graphics.Color(0xFFEAF0FA)) {
                Text(icon, Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = accent, style = MaterialTheme.typography.titleLarge)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color(0xFF20242C))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xFF68717F))
            }
        }
    }
}

@Composable
private fun LauncherUtilityCard(
    icon: String,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.heightIn(min = 76.dp).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = androidx.compose.ui.graphics.Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFE1E5EB))
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = androidx.compose.ui.graphics.Color(0xFF2456A6), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(10.dp))
            Text(title, color = androidx.compose.ui.graphics.Color(0xFF20242C), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LauncherRow(icon: String, label: String, selected: Boolean = false, onClick: () -> Unit) {
    val ink = androidx.compose.ui.graphics.Color(0xFF414650)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).height(76.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) androidx.compose.ui.graphics.Color(0xFFDCE6FA) else androidx.compose.ui.graphics.Color.Transparent
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 30.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(icon, style = MaterialTheme.typography.headlineSmall, color = if (selected) androidx.compose.ui.graphics.Color(0xFF142B4A) else ink)
            Spacer(Modifier.width(24.dp))
            Text(label, style = MaterialTheme.typography.titleLarge, color = if (selected) androidx.compose.ui.graphics.Color(0xFF142B4A) else ink)
        }
    }
}

@Composable
private fun SimpleFlipPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TextButton(onClick = onBack) { Text("←  Home") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        content()
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalibrationWizard(
    step: Int,
    guideStep: Int,
    exit: PaperExit,
    input: PaperInput,
    output: OutputSide,
    orientation: BackOrientation,
    backNumber: Int,
    onExit: (PaperExit) -> Unit,
    onInput: (PaperInput) -> Unit,
    onOutput: (OutputSide) -> Unit,
    onGuide: (Int) -> Unit,
    onStartTest: () -> Unit,
    onPrintBackTest: () -> Unit,
    onOrientation: (BackOrientation) -> Unit,
    onBackNumber: (Int) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit
) {
    val guide = listOf(
        "The printed sheets are in the ${if (exit == PaperExit.TOP) "top output" else "front output"} tray. The printed side is ${if (output == OutputSide.PRINTED_SIDE_UP) "facing up" else "facing down"}. Keep the TOP edge toward you.",
        "Take all the printed sheets together. Do not change their order.",
        "Hold the stack upright with the TOP edge at the bottom.",
        "Turn the stack over from side to side. Keep the TOP edge at the bottom.",
        "Put the stack into the ${if (input == PaperInput.BACK) "rear" else "front"} paper tray, TOP edge first."
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Printer setup", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClose) { Text("Close") }
        }
        Text("Step ${step + 1} of 5", color = MaterialTheme.colorScheme.primary)
        LinearProgressIndicator(progress = { (step + 1) / 5f }, modifier = Modifier.fillMaxWidth())
        when (step) {
            0 -> {
                Text("Printer setup", style = MaterialTheme.typography.headlineSmall)
                Text("Tell FlipDuplex how your printer feeds paper. These settings help create the correct manual-duplex instructions.")
                Text("Where does paper come out?")
                Row {
                    FilterChip(selected = exit == PaperExit.TOP, onClick = { onExit(PaperExit.TOP) }, label = { Text("At the top") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = exit == PaperExit.FRONT, onClick = { onExit(PaperExit.FRONT) }, label = { Text("Front bottom") })
                }
                Text("Where do you put paper in?")
                Row {
                    FilterChip(selected = input == PaperInput.BACK, onClick = { onInput(PaperInput.BACK) }, label = { Text("Back") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = input == PaperInput.FRONT, onClick = { onInput(PaperInput.FRONT) }, label = { Text("Front") })
                }
                Text("The test prints two sheets. Keep copies at 1 and pages set to All in the Android print screen.")
                Button(onClick = onStartTest, modifier = Modifier.fillMaxWidth()) { Text("Print calibration test") }
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("Already printed · Continue") }
            }
            1 -> {
                Text("Which side is on top?", style = MaterialTheme.typography.headlineSmall)
                Text("Look at the sheets in the output tray. Do not turn them over yet.")
                ChoiceCard("Blank side up", "Printed side faces down", output == OutputSide.BLANK_SIDE_UP) { onOutput(OutputSide.BLANK_SIDE_UP) }
                ChoiceCard("Printed side up", "You can read the test text", output == OutputSide.PRINTED_SIDE_UP) { onOutput(OutputSide.PRINTED_SIDE_UP) }
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("Next") }
            }
            2 -> {
                Text("Turn the paper, then print the back sides", style = MaterialTheme.typography.headlineSmall)
                Text("Instruction ${guideStep + 1} of 5", color = MaterialTheme.colorScheme.primary)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val motion = rememberInfiniteTransition(label = "paperFlip")
                        val angle = motion.animateFloat(initialValue = -12f, targetValue = 12f, animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "paperAngle")
                        Text("▤  ↻", modifier = Modifier.graphicsLayer { rotationZ = angle.value }, style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                        Text(guide[guideStep], style = MaterialTheme.typography.titleMedium)
                        Text("Follow the direction shown for your printer's selected output and input trays.")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onGuide((guideStep - 1).coerceAtLeast(0)) }, enabled = guideStep > 0) { Text("Previous") }
                    TextButton(onClick = { onGuide((guideStep + 1).coerceAtMost(4)) }, enabled = guideStep < 4) { Text("Next instruction") }
                }
                Button(onClick = onPrintBackTest, modifier = Modifier.fillMaxWidth()) { Text("Print back test (2 and 4)") }
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("Already printed · Check sheets") }
            }
            3 -> {
                Text("Look at the sheets", style = MaterialTheme.typography.headlineSmall)
                Text("Find the sheet with 1 on the front. Is its back the right way up?")
                ChoiceCard("Right way up", "Back text reads normally", orientation == BackOrientation.RIGHT_WAY_UP) { onOrientation(BackOrientation.RIGHT_WAY_UP) }
                ChoiceCard("Upside down", "Back text is rotated", orientation == BackOrientation.UPSIDE_DOWN) { onOrientation(BackOrientation.UPSIDE_DOWN) }
                Text("What number is on the back of that sheet?")
                Row {
                    FilterChip(selected = backNumber == 2, onClick = { onBackNumber(2) }, label = { Text("2") })
                    Spacer(Modifier.width(12.dp))
                    FilterChip(selected = backNumber == 4, onClick = { onBackNumber(4) }, label = { Text("4") })
                }
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("Finish calibration") }
            }
            4 -> {
                Text("All set", style = MaterialTheme.typography.headlineSmall)
                Text("Back sides will now print in the ${if (backNumber == 4) "reverse" else "normal"} order.")
                Text("Your printer setup has been saved on this phone. Run a small test print to confirm it before printing important documents.")
                Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                TextButton(onClick = { onGuide(0) }) { Text("Review paper instructions") }
            }
        }
        if (step > 0) TextButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun ChoiceCard(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (selected) "✓  $title" else title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}


@Composable
private fun NetworkPrinterScreen(onBack: () -> Unit) {
    var host by remember { mutableStateOf("192.168.1.100") }
    var port by remember { mutableStateOf("631") }
    var path by remember { mutableStateOf("/ipp/print") }
    var probing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Enter the printer's Wi-Fi IP address, then check its IPP capabilities.") }
    var result by remember { mutableStateOf<com.vikraman.flipduplex.printing.IppProbeResult?>(null) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFFAFAFC))
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Settings") }
            Text("Wi-Fi printer", style = MaterialTheme.typography.headlineSmall)
        }
        Text("IPP capability check", style = MaterialTheme.typography.titleMedium)
        Text("This sends a read-only Get-Printer-Attributes request. It does not print or change printer settings.")
        OutlinedTextField(value = host, onValueChange = { host = it.trim(); result = null },
            label = { Text("Printer IP address / host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit); result = null },
            label = { Text("IPP port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = path, onValueChange = { path = it; result = null },
            label = { Text("IPP resource path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                val parsedPort = port.toIntOrNull()
                if (parsedPort == null) {
                    message = "Enter a valid port number."
                } else {
                    probing = true
                    result = null
                    message = "Checking printer…"
                    scope.launch {
                        try {
                            val checked = com.vikraman.flipduplex.printing.IppCapabilityProbe.probe(host, parsedPort, path)
                            result = checked
                            message = if (checked.ippStatus == 0) "IPP responded successfully. Review the capabilities below."
                                else "Printer replied with IPP status 0x" + checked.ippStatus.toString(16) + ". The device may require a different resource path."
                        } catch (error: Exception) {
                            message = error.message ?: "Could not connect to the printer."
                        } finally {
                            probing = false
                        }
                    }
                }
            },
            enabled = !probing && host.isNotBlank() && path.startsWith("/"),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (probing) "Checking…" else "Check printer capabilities") }
        Text(message, style = MaterialTheme.typography.bodyMedium)
        result?.let { checked ->
            HorizontalDivider()
            Text("HTTP " + checked.httpStatus + " · IPP status 0x" + checked.ippStatus.toString(16), style = MaterialTheme.typography.titleSmall)
            val labels = linkedMapOf(
                "printer-name" to "Printer name",
                "printer-state" to "Printer state",
                "printer-state-reasons" to "State details",
                "document-format-supported" to "Accepted document formats",
                "media-supported" to "Paper sizes",
                "printer-resolution-supported" to "Resolutions",
                "sides-supported" to "Duplex modes",
                "print-color-mode-supported" to "Colour modes",
                "copies-supported" to "Copies",
                "urf-supported" to "Apple Raster support",
                "pwg-raster-document-type-supported" to "PWG Raster formats"
            )
            labels.forEach { (key, label) ->
                val values = checked.attributes[key]
                if (!values.isNullOrEmpty()) {
                    ListItem(headlineContent = { Text(label) }, supportingContent = { Text(values.joinToString(", ")) })
                    HorizontalDivider()
                }
            }
            if (checked.attributes.isEmpty()) Text("No capability attributes were returned.")
        }
        Text("For Epson L3250, use the printer's IP address from its network status sheet or router. If this path fails, try the printer's documented IPP path; the correct path varies by device.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DuplexWorkflowScreen(
    pageCount: Int,
    pageRange: String,
    onPageRangeChange: (String) -> Unit,
    onPagePreset: (String) -> Unit,
    frontPassStarted: Boolean,
    frontPassInvalidationReason: String?,
    frontPassDifferences: List<String>,
    onInvalidateFrontPass: (String) -> Unit,
    paperExit: PaperExit,
    paperInput: PaperInput,
    outputSide: OutputSide,
    backOrientation: BackOrientation,
    grayscale: Boolean,
    pagesPerSheet: Int,
    bookletMode: Boolean,
    onGrayscaleChange: (Boolean) -> Unit,
    onPagesPerSheetChange: (Int) -> Unit,
    onBookletChange: (Boolean) -> Unit,
    backOrder: PageOrder,
    copies: Int,
    onCopiesChange: (Int) -> Unit,
    onBackOrder: (PageOrder) -> Unit,
    onPrintFront: () -> Boolean,
    onPrintBack: () -> Boolean,
    onConfirmFrontPrint: () -> Boolean,
    onSingleSided: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var guideStep by remember { mutableIntStateOf(0) }
    var paperReloaded by remember { mutableStateOf(false) }
    var frontPrintConfirmed by remember { mutableStateOf(false) }
    var showCustomize by remember { mutableStateOf(false) }
    var showBackPassWarning by remember { mutableStateOf(false) }
    val pages = remember(pageRange, pageCount) { parsePageRangeForUi(pageRange, pageCount) }
    val frontPassWarning = buildString {
        frontPassInvalidationReason?.takeIf { it.isNotBlank() }?.let { append(it) }
        if (frontPassDifferences.isNotEmpty()) {
            if (isNotEmpty()) append("\n")
            append("Changed since the front pass:\n")
            append(frontPassDifferences.joinToString("\n") { "• $it" })
        }
        if (isEmpty()) append("The front-side pass is no longer valid. Print the front sides again before printing backs.")
    }
    val hasBothSides = bookletMode || DuplexPlan.hasPagesOnBothSides(pages)
    val blue = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val stageNames = listOf("Options", "Fronts", "Reload", "Backs")
    val frontPages = if (bookletMode) {
        DuplexPlan.bookletImposition(pages.sorted().map { it - 1 }, PageSide.FRONT)
            .joinToString { if (it < 0) "Blank" else (it + 1).toString() }
    } else {
        DuplexPlan.pagesForSelection(pageCount, PageSide.FRONT, PageOrder.NORMAL, pages.toSet(), pagesPerSheet)
            .joinToString { if (it < 0) "Blank" else (it + 1).toString() }
    }
    val backPages = if (bookletMode) {
        DuplexPlan.bookletImposition(pages.sorted().map { it - 1 }, PageSide.BACK, backOrder)
            .joinToString { if (it < 0) "Blank" else (it + 1).toString() }
    } else {
        DuplexPlan.pagesForSelection(pageCount, PageSide.BACK, backOrder, pages.toSet(), pagesPerSheet)
            .joinToString { if (it < 0) "Blank" else (it + 1).toString() }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Manual duplex", style = MaterialTheme.typography.headlineSmall)
                    Text("Print both sides with guided paper handling", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                TextButton(onClick = {
                    if (frontPassStarted) onInvalidateFrontPass("The duplex workflow was reset.")
                    step = 0
                    guideStep = 0
                    paperReloaded = false
                    frontPrintConfirmed = false
                }) { Text("Reset") }
            }

            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        stageNames.forEachIndexed { index, label ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Surface(
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = if (step > index) blue else if (step == index) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(if (step > index) "✓" else (index + 1).toString(), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall, color = if (step == index) blue else muted, maxLines = 1)
                            }
                        }
                    }
                    LinearProgressIndicator(progress = { step.coerceAtMost(4) / 4f }, modifier = Modifier.fillMaxWidth())
                    Text("STEP " + (step.coerceAtMost(3) + 1) + " OF 4", style = MaterialTheme.typography.labelSmall, color = blue)
                }
            }

            when (step) {
                0 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Prepare your job", style = MaterialTheme.typography.titleLarge)
                        Text("Choose the pages and copies before starting the front pass.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                                    Text("PDF", Modifier.padding(11.dp), style = MaterialTheme.typography.labelLarge)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Page selection", style = MaterialTheme.typography.titleMedium)
                                    Text(if (pageCount > 0) "$pageCount pages in document" else "No PDF selected", style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = pageRange == "All pages", onClick = { onPagePreset("all") }, label = { Text("All pages") })
                                FilterChip(selected = pageRange != "All pages", onClick = { onPageRangeChange("1-" + pageCount.coerceAtLeast(1)) }, label = { Text("Choose pages") })
                            }
                            OutlinedTextField(
                                value = pageRange,
                                onValueChange = onPageRangeChange,
                                label = { Text("Page range") },
                                placeholder = { Text("1-5, 8, 10-12") },
                                singleLine = true,
                                enabled = pageCount > 0,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(pages.size.toString() + " pages selected", color = muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Copies", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Number of copies", style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    OutlinedButton(onClick = { onCopiesChange((copies - 1).coerceAtLeast(1)) }, enabled = copies > 1) { Text("−") }
                                    Text(copies.toString(), style = MaterialTheme.typography.titleLarge)
                                    OutlinedButton(onClick = { onCopiesChange((copies + 1).coerceAtMost(20)) }, enabled = copies < 20) { Text("+") }
                                }
                            }
                            Text("Choose 1–20 copies. FlipDuplex repeats both passes equally. Set Copies = 1 in Android's print dialog.", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }

                    if (pages.isNotEmpty() && !hasBothSides) {
                        DuplexNotice("Odd/even selection", "Regular manual duplex needs at least one odd and one even page. Use single-sided printing for an odd-only or even-only selection.")
                    }

                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.fillMaxWidth().clickable { showCustomize = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Print settings", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    (if (bookletMode) "Booklet" else "$pagesPerSheet page(s) per sheet") + " · " + if (grayscale) "Grayscale" else "Colour",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted
                                )
                            }
                            Text("Customize  ›", color = blue, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    OutlinedButton(onClick = onSingleSided, enabled = pageCount > 0, modifier = Modifier.fillMaxWidth()) {
                        Text("Print single-sided instead")
                    }
                }

                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Print front sides", style = MaterialTheme.typography.titleLarge)
                        Text("Print the first side of every sheet. Wait for the complete stack.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                                    Text("FRONT", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge, color = blue)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Front pass", style = MaterialTheme.typography.titleMedium)
                                    Text("$copies " + if (copies == 1) "copy" else "copies", style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                            DuplexIllustration("front")
                            DuplexNotice("Before printing", "Choose your printer. Keep Copies at 1 and Pages set to All in Android's print screen.")
                            Text("Pages in this pass", style = MaterialTheme.typography.titleSmall)
                            Text(frontPages.ifBlank { "No pages" }, style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                }

                2 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Turn and reload the paper", style = MaterialTheme.typography.titleLarge)
                        Text("Follow all three steps before continuing to the back pass.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    if (!frontPassStarted) {
                        DuplexNotice("Front pass unavailable", frontPassWarning)
                    } else if (frontPassInvalidationReason != null || frontPassDifferences.isNotEmpty()) {
                        DuplexNotice("Front print needs attention", frontPassWarning + "\n\nCheck the printed sheets before continuing.")
                    }
                    if (frontPassDifferences.isNotEmpty()) {
                        DuplexNotice("Settings have changed", "The front pages were printed with different settings. You can still continue, but check that the physical paper stack matches the back-side layout.\n\n" + frontPassDifferences.joinToString("\n") { "• $it" })
                    }

                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DuplexIllustration(listOf("remove", "flip", "reload")[guideStep])
                            Text(listOf("Remove the complete stack", "Turn the stack over", "Reload the paper")[guideStep], style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOf(
                                    "Take all printed sheets from the output tray. Keep the sheets in the same order.",
                                    "Turn the complete stack as shown. Do not shuffle individual sheets.",
                                    "Reload the stack into the " + (if (paperInput == PaperInput.BACK) "rear" else "front") + " tray, with the correct edge first."
                                )[guideStep],
                                style = MaterialTheme.typography.bodyMedium,
                                color = muted
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { guideStep = (guideStep - 1).coerceAtLeast(0) }, enabled = guideStep > 0) { Text("Previous") }
                                Text((guideStep + 1).toString() + " of 3", color = muted, style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = { guideStep = (guideStep + 1).coerceAtMost(2) }, enabled = guideStep < 2) { Text("Next") }
                            }
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Printer paper path", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Output: " + (if (paperExit == PaperExit.TOP) "Top tray" else "Front tray") +
                                    " · Printed side: " + (if (outputSide == OutputSide.PRINTED_SIDE_UP) "up" else "down") +
                                    " · Reload into: " + (if (paperInput == PaperInput.BACK) "rear tray" else "front tray"),
                                style = MaterialTheme.typography.bodySmall,
                                color = muted
                            )
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Confirm before continuing", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = frontPrintConfirmed, onCheckedChange = { frontPrintConfirmed = it }, enabled = frontPassStarted)
                                Text("All front-side pages have finished printing")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = paperReloaded, onCheckedChange = { paperReloaded = it })
                                Text("I have reloaded the complete paper stack")
                            }
                            Text("Both confirmations are required before the back pass is unlocked.", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                }

                3 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Print back sides", style = MaterialTheme.typography.titleLarge)
                        Text("Check the paper stack and back-side order before printing.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    if (!frontPassStarted) {
                        DuplexNotice("Front pass unavailable", frontPassWarning)
                    } else if (frontPassInvalidationReason != null || frontPassDifferences.isNotEmpty()) {
                        DuplexNotice("Check before printing backs", frontPassWarning + "\n\nYou can continue if the physical stack is suitable.")
                    }
                    if (frontPassDifferences.isNotEmpty()) {
                        DuplexNotice("Settings have changed", "The back pass will use the current settings, which differ from the front pass. You may continue after reviewing these changes.\n\n" + frontPassDifferences.joinToString("\n") { "• $it" })
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                                    Text("BACK", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Back pass", style = MaterialTheme.typography.titleMedium)
                                    Text("$copies " + if (copies == 1) "copy" else "copies", style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                            DuplexIllustration("back")
                            Text("Pages in this pass", style = MaterialTheme.typography.titleSmall)
                            Text(backPages.ifBlank { "No pages" }, style = MaterialTheme.typography.bodySmall, color = muted)
                            HorizontalDivider()
                            Text("Back-page order", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = backOrder == PageOrder.REVERSE, onClick = { onBackOrder(PageOrder.REVERSE) }, label = { Text("Reverse") })
                                FilterChip(selected = backOrder == PageOrder.NORMAL, onClick = { onBackOrder(PageOrder.NORMAL) }, label = { Text("Normal") })
                            }
                            Text(
                                "Rotation: " + if (backOrientation == BackOrientation.UPSIDE_DOWN) "180°" else "Normal",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted
                            )
                            DuplexNotice("Print settings", "FlipDuplex handles $copies " + (if (copies == 1) "copy" else "copies") + ". Keep Copies = 1 in Android's print dialog.")
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Duplex job complete", style = MaterialTheme.typography.headlineSmall)
                        DuplexIllustration("done")
                        Text("Check that all sheets have come out of the printer.", style = MaterialTheme.typography.bodyMedium, color = muted)
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Print summary", style = MaterialTheme.typography.titleMedium)
                            Text("Document pages: " + pages.size)
                            Text("Mode: Manual duplex")
                            Text("Copies: $copies")
                            Text("Layout: " + if (bookletMode) "Booklet" else "$pagesPerSheet page(s) per sheet")
                        }
                    }
                    Button(onClick = { step = 0; guideStep = 0; paperReloaded = false; frontPrintConfirmed = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Start another job")
                    }
                }
            }
        }

        if (step < 4) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { when (step) {
                            0 -> step = 1
                            1 -> if (onPrintFront()) { frontPrintConfirmed = false; paperReloaded = false; step = 2 }
                            2 -> if (frontPassStarted && frontPrintConfirmed && paperReloaded && onConfirmFrontPrint()) step = 3
                            3 -> if (frontPassDifferences.isNotEmpty() || frontPassInvalidationReason != null) {
                                showBackPassWarning = true
                            } else if (onPrintBack()) {
                                step = 4
                            }
                        } },
                        enabled = when (step) {
                            0 -> pageCount > 0 && pages.isNotEmpty() && hasBothSides
                            1 -> pageCount > 0 && pages.isNotEmpty()
                            2 -> frontPassStarted && frontPrintConfirmed && paperReloaded
                            else -> frontPassStarted && frontPrintConfirmed && paperReloaded
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(when (step) { 0 -> "Review print options"; 1 -> "Print front sides"; 2 -> "Continue to back pass"; else -> "Print back sides" })
                    }
                    if (step == 2 && (!frontPassStarted || !frontPrintConfirmed || !paperReloaded)) {
                        Text("Confirm front printing and paper reload to continue.", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
            }
        }
    }
    if (showBackPassWarning) {
        AlertDialog(
            onDismissRequest = { showBackPassWarning = false },
            title = { Text(if (frontPassInvalidationReason != null) "Continue after front print issue?" else "Print back sides with changed settings?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        frontPassInvalidationReason
                            ?: "The front pages have already been printed. The back pass will use the current settings, so the two sides may not line up or correspond page-for-page."
                    )
                    if (frontPassInvalidationReason != null) {
                        Text("If the job was cancelled or failed, some sheets may be missing or partially printed. Continuing may produce incomplete or misaligned pages.", style = MaterialTheme.typography.bodySmall)
                    }
                    frontPassDifferences.forEach { difference ->
                        Text("• $difference", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Continue only after checking that the paper stack is still the one printed in the front pass.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackPassWarning = false
                    if (onPrintBack()) step = 4
                }) { Text(if (frontPassInvalidationReason != null) "Continue to back sides" else "Print backs anyway") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showBackPassWarning = false
                        onInvalidateFrontPass("You chose to restart the front pass after reviewing changed settings.")
                        frontPrintConfirmed = false
                        paperReloaded = false
                        guideStep = 0
                        step = 0
                    }) { Text("Restart fronts") }
                    TextButton(onClick = { showBackPassWarning = false }) { Text("Review") }
                }
            }
        )
    }

    if (showCustomize) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showCustomize = false }) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Customize", style = MaterialTheme.typography.headlineSmall)
                Text("Colour, page direction, paper size and fit options can be adjusted in the print settings.")
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Black & white", Modifier.weight(1f))
                    Switch(checked = grayscale, onCheckedChange = onGrayscaleChange)
                }
                Text("Pages per sheet", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 4).forEach { count -> FilterChip(selected = pagesPerSheet == count, onClick = { onPagesPerSheetChange(count) }, enabled = !bookletMode, label = { Text(count.toString()) }) }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Booklet layout", Modifier.weight(1f))
                    Switch(checked = bookletMode, onCheckedChange = onBookletChange)
                }
                Text("Paper size and print quality are selected in Android's printer preview.", style = MaterialTheme.typography.bodySmall, color = muted)
                Button(onClick = { showCustomize = false }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
    }
}


private fun formatPageSelection(pages: Set<Int>, totalPages: Int): String {
    if (pages.isEmpty()) return "No pages selected"
    if (pages.size == totalPages && pages.minOrNull() == 1 && pages.maxOrNull() == totalPages) return "All pages"
    val sorted = pages.sorted()
    val ranges = mutableListOf<String>()
    var start = sorted.first()
    var end = start
    for (page in sorted.drop(1)) {
        if (page == end + 1) {
            end = page
        } else {
            ranges.add(if (start == end) start.toString() else "$start-$end")
            start = page
            end = page
        }
    }
    ranges.add(if (start == end) start.toString() else "$start-$end")
    return ranges.joinToString(", ")
}

private fun parsePageRangeForUi(input: String, totalPages: Int): List<Int> {
    if (totalPages <= 0) return emptyList()
    if (input.isBlank() || input.trim().equals("All pages", ignoreCase = true)) return (1..totalPages).toList()
    val result = linkedSetOf<Int>()
    return try {
        input.split(",").forEach { part ->
            val token = part.trim()
            if (token.isEmpty()) return emptyList()
            if (token.contains("-")) {
                val bounds = token.split("-").map { it.trim().toInt() }
                if (bounds.size != 2 || bounds[0] < 1 || bounds[1] < bounds[0] || bounds[1] > totalPages) return emptyList()
                result.addAll(bounds[0]..bounds[1])
            } else {
                val page = token.toInt()
                if (page !in 1..totalPages) return emptyList()
                result.add(page)
            }
        }
        result.toList()
    } catch (_: Exception) { emptyList() }
}

@Composable
private fun DuplexNotice(title: String, message: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DuplexIllustration(stage: String) {
    val blue = MaterialTheme.colorScheme.primary
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (stage == "flip") 180f else 0f,
        animationSpec = androidx.compose.animation.core.tween(650),
        label = "paperTurn"
    )
    val isDone = stage == "done"
    val paperAbove = stage == "remove" || stage == "flip"
    val paperBelow = stage == "reload" || stage == "back"
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFFF0F4FC))
    ) {
        Box(
            Modifier.fillMaxWidth().height(220.dp).padding(16.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (paperAbove) {
                    Surface(
                        modifier = Modifier.width(90.dp).height(65.dp).graphicsLayer { rotationY = rotation },
                        shape = MaterialTheme.shapes.small,
                        color = androidx.compose.ui.graphics.Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF9BAEC8)),
                        shadowElevation = 3.dp
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(3) { Box(Modifier.fillMaxWidth(if (it == 2) .55f else .9f).height(3.dp).background(androidx.compose.ui.graphics.Color(0xFF9BAEC8), MaterialTheme.shapes.extraSmall)) }
                        }
                    }
                    Text(if (stage == "remove") "LIFT THE STACK" else "TURN THE STACK OVER", style = MaterialTheme.typography.labelLarge, color = blue)
                    Text("↓", style = MaterialTheme.typography.titleLarge, color = blue)
                }
                // Stylised printer body and output/input tray.
                Box(Modifier.width(220.dp).height(76.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Surface(
                        Modifier.fillMaxWidth().height(66.dp).align(androidx.compose.ui.Alignment.BottomCenter),
                        shape = MaterialTheme.shapes.large,
                        color = androidx.compose.ui.graphics.Color(0xFF344B68)
                    ) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Box(Modifier.width(64.dp).height(7.dp).background(androidx.compose.ui.graphics.Color(0xFF172B43), MaterialTheme.shapes.small))
                                Box(Modifier.size(9.dp).background(androidx.compose.ui.graphics.Color(0xFF8FC7A5), androidx.compose.foundation.shape.CircleShape))
                            }
                            Box(Modifier.fillMaxWidth().height(8.dp).background(androidx.compose.ui.graphics.Color(0xFF172B43), MaterialTheme.shapes.small))
                        }
                    }
                    if (paperBelow) {
                        Surface(
                            Modifier.width(76.dp).height(45.dp).align(androidx.compose.ui.Alignment.BottomCenter).offset(y = 31.dp),
                            shape = MaterialTheme.shapes.small,
                            color = androidx.compose.ui.graphics.Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF9BAEC8))
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(2) { Box(Modifier.fillMaxWidth(.8f).height(3.dp).background(androidx.compose.ui.graphics.Color(0xFF9BAEC8), MaterialTheme.shapes.extraSmall)) }
                            }
                        }
                    }
                }
                if (stage == "front" || stage == "back") {
                    Text("PAPER FEED", style = MaterialTheme.typography.labelLarge, color = blue)
                    Text("↓", style = MaterialTheme.typography.titleLarge, color = blue)
                } else if (stage == "reload") {
                    Text("INSERT THE STACK", style = MaterialTheme.typography.labelLarge, color = blue)
                } else if (isDone) {
                    Text("✓  PRINT COMPLETE", style = MaterialTheme.typography.titleMedium, color = blue)
                }
            }
        }
    }
}
