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
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    private var status by mutableStateOf("Choose a PDF to begin.")
    private var backOrder by mutableStateOf(PageOrder.REVERSE)
    private var frontPassStarted by mutableStateOf(false)
    private var wizardOpen by mutableStateOf(false)
    private var wizardStep by mutableIntStateOf(0)
    private var guideStep by mutableIntStateOf(0)
    private var exitChoice by mutableStateOf(PaperExit.FRONT)
    private var inputChoice by mutableStateOf(PaperInput.BACK)
    private var outputChoice by mutableStateOf(OutputSide.PRINTED_SIDE_UP)
    private var backOrientation by mutableStateOf(BackOrientation.RIGHT_WAY_UP)
    private var backTestNumber by mutableIntStateOf(4)
    private var calibrated by mutableStateOf(false)
    private var profileName by mutableStateOf("My printer")
    private val savedProfiles = mutableStateListOf<String>()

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

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            selectedPdf = uri
            pdfName = uri.lastPathSegment ?: "Selected PDF"
            pageCount = PdfPassPrintAdapter.countPages(this, uri)
            frontPassStarted = false
            status = if (pageCount > 0) "$pageCount pages ready." else "Could not read this PDF."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        calibrated = prefs.getBoolean("calibrated", false)
        prefs.getString("history", "")?.lineSequence()?.filter { it.isNotBlank() }?.take(12)?.forEach { printHistory.add(it) }
        prefs.getStringSet("profiles", emptySet())?.sorted()?.forEach { savedProfiles.add(it) }
        profileName = prefs.getString("activeProfile", "My printer") ?: "My printer"
        backOrder = if (prefs.getString("backOrder", "REVERSE") == "NORMAL") PageOrder.NORMAL else PageOrder.REVERSE
        exitChoice = if (prefs.getString("exit", "FRONT") == "TOP") PaperExit.TOP else PaperExit.FRONT
        inputChoice = if (prefs.getString("input", "BACK") == "FRONT") PaperInput.FRONT else PaperInput.BACK
        outputChoice = if (prefs.getString("output", "PRINTED_SIDE_UP") == "BLANK_SIDE_UP") OutputSide.BLANK_SIDE_UP else OutputSide.PRINTED_SIDE_UP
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
                        FlipDuplexScreen(
                            pdfName = pdfName,
                            pageCount = pageCount,
                            status = status,
                            backOrder = backOrder,
                            frontPassStarted = frontPassStarted,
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
                            onPrintFront = { printPass(PageSide.FRONT) },
                            onPrintBack = { printPass(PageSide.BACK) },
                            onBackOrder = { backOrder = it },
                            onCalibrate = { wizardStep = 0; guideStep = 0; wizardOpen = true }
                        )
                    }
                }
            }
        }
    }

    private fun printSelectedImage() {
        if (selectedImages.isEmpty()) return
        val sizes = mapOf("A4" to (8270 to 11690), "A5" to (5830 to 8270), "4×6" to (4000 to 6000))
        val base = sizes[photoPaper] ?: sizes.getValue("A4")
        val width = if (photoLandscape) base.second else base.first
        val height = if (photoLandscape) base.first else base.second
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize("FLIPDUPLEX_$photoPaper", photoPaper, width, height))
            .setResolution(PrintAttributes.Resolution("photo", "Photo", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        manager.print("FlipDuplex photos", ImagePrintAdapter(this, selectedImages.toList(), width, height, photosPerSheet, (photoMargin * 39.37f).toInt()), attributes)
        addHistory("Photos · ${selectedImages.size} image(s)")
        status = "Photo print dialog opened. Check paper size and orientation in the print screen."
    }

    private fun addHistory(entry: String) {
        printHistory.add(0, "${java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())} · $entry")
        while (printHistory.size > 12) printHistory.removeAt(printHistory.lastIndex)
        prefs.edit().putString("history", printHistory.joinToString("\n")).apply()
    }

    private fun printCalibrationPass(front: Boolean) {
        val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val pages = if (front) listOf(3, 1) else listOf(2, 4)
        manager.print(
            if (front) "FlipDuplex calibration - front test" else "FlipDuplex calibration - back test",
            PrinterTestPrintAdapter(pages),
            null
        )
        status = if (front) "Calibration front test sent to Android print service." else "Calibration back test sent to Android print service."
    }

    private fun savePrinterProfile() {
        val cleanName = profileName.trim().take(40)
        if (cleanName.isBlank()) { status = "Enter a printer profile name."; return }
        val encoded = listOf(exitChoice.name, inputChoice.name, outputChoice.name, backOrientation.name, backOrder.name).joinToString("|")
        val names = (prefs.getStringSet("profiles", emptySet()) ?: emptySet()).toMutableSet().apply { add(cleanName) }
        prefs.edit().putString("profile:$cleanName", encoded).putStringSet("profiles", names).putString("activeProfile", cleanName).apply()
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
        prefs.edit().putString("activeProfile", name).putString("backOrder", backOrder.name).putString("backOrientation", backOrientation.name).apply()
        calibrated = true
        status = "Loaded printer profile: $name"
    }

    private fun saveCalibration() {
        backOrder = if (backTestNumber == 4) PageOrder.REVERSE else PageOrder.NORMAL
        prefs.edit()
            .putBoolean("calibrated", true)
            .putString("backOrder", backOrder.name)
            .putString("exit", exitChoice.name)
            .putString("input", inputChoice.name)
            .putString("output", outputChoice.name)
            .putString("backOrientation", backOrientation.name)
            .apply()
        savePrinterProfile()
        calibrated = true
        wizardOpen = false
        status = "Printer setup saved. Run a small test print before an important document."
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
            PdfPassPrintAdapter(
                this,
                uri,
                pages,
                rotatePages180 = side == PageSide.BACK && prefs.getString("backOrientation", "RIGHT_WAY_UP") == "UPSIDE_DOWN"
            ),
            null
        )
        addHistory("${pdfName ?: "PDF"} · ${side.name.lowercase()} sides")
        if (side == PageSide.FRONT) {
            frontPassStarted = true
            status = "Front-side print dialog opened. Finish printing, reinsert the stack using the saved instructions, then print backs."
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
    onPrintFront: () -> Unit,
    onPrintBack: () -> Unit,
    onBackOrder: (PageOrder) -> Unit,
    onCalibrate: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("FlipDuplex", style = MaterialTheme.typography.headlineLarge)
        Text("Print on both sides", style = MaterialTheme.typography.titleLarge)
        Text("Choose a PDF. Print the front sides, turn the paper stack, then print the backs.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Printer profiles", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = profileName, onValueChange = onProfileNameChange, label = { Text("Profile name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = onSaveProfile, modifier = Modifier.fillMaxWidth()) { Text("Save current printer profile") }
                if (savedProfiles.isNotEmpty()) {
                    Text("Saved profiles", style = MaterialTheme.typography.labelLarge)
                    savedProfiles.forEach { name ->
                        FilterChip(selected = name == profileName, onClick = { onSelectProfile(name) }, label = { Text(name) })
                    }
                }
                Text("Printer setup", style = MaterialTheme.typography.titleMedium)
                Text(if (calibrated) "Calibration saved · back pages: ${backOrder.name.lowercase()}" else "Not calibrated yet. Complete the printer setup before your first duplex job.")
                OutlinedButton(onClick = onCalibrate, modifier = Modifier.fillMaxWidth()) {
                    Text(if (calibrated) "Change printer setup" else "Set up printer")
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1  Choose document", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onChoose, modifier = Modifier.fillMaxWidth()) { Text("Choose a PDF") }
                if (pdfName != null) {
                    Text(pdfName)
                    Text("$pageCount pages")
                }
                OutlinedButton(onClick = onChooseImage, modifier = Modifier.fillMaxWidth()) { Text("Choose photos") }
                if (imageName != null) Text("Selected: $imageName")
                Text("Paper size")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A4", "A5", "4×6").forEach { size ->
                        FilterChip(selected = photoPaper == size, onClick = { onPhotoPaper(size) }, label = { Text(size) })
                    }
                }
                Text("Orientation")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !photoLandscape, onClick = { onPhotoLandscape(false) }, label = { Text("Portrait") })
                    FilterChip(selected = photoLandscape, onClick = { onPhotoLandscape(true) }, label = { Text("Landscape") })
                }
                Text("Photos per sheet")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 4).forEach { count ->
                        FilterChip(selected = photosPerSheet == count, onClick = { onPhotosPerSheet(count) }, label = { Text("$count") })
                    }
                }
                Text("Margins: $photoMargin mm")
                Slider(value = photoMargin.toFloat(), onValueChange = { onPhotoMargin(it.toInt()) }, valueRange = 0f..15f, steps = 14)
                Button(onClick = onPrintImage, enabled = imageName != null, modifier = Modifier.fillMaxWidth()) { Text("Print selected photos") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2  Print front sides", style = MaterialTheme.typography.titleMedium)
                Text("Pages: ${DuplexPlan.displayPages(pageCount, PageSide.FRONT, PageOrder.NORMAL).joinToString()}")
                Button(onClick = onPrintFront, enabled = pageCount > 0, modifier = Modifier.fillMaxWidth()) { Text("Print front sides") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3  Turn the paper", style = MaterialTheme.typography.titleMedium)
                Text("Output: ${if (paperExit == PaperExit.TOP) "top" else "front-bottom"}; printed side: ${if (outputSide == OutputSide.PRINTED_SIDE_UP) "up" else "down"}; input: ${if (paperInput == PaperInput.BACK) "rear" else "front"}.")
                Text("Remove the complete stack, hold it together, turn it side-to-side while keeping the TOP edge as shown during calibration, then reload TOP edge first.")
                Text("Back-page orientation: ${if (backOrientation == BackOrientation.UPSIDE_DOWN) "rotated 180° automatically" else "normal"}.")
                Text("Back-side page order")
                Row {
                    FilterChip(selected = backOrder == PageOrder.REVERSE, onClick = { onBackOrder(PageOrder.REVERSE) }, label = { Text("Reverse") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = backOrder == PageOrder.NORMAL, onClick = { onBackOrder(PageOrder.NORMAL) }, label = { Text("Normal") })
                }
                Button(onClick = onPrintBack, enabled = pageCount > 1 && frontPassStarted, modifier = Modifier.fillMaxWidth()) { Text("Print back sides") }
            }
        }
        if (history.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Recent print jobs", style = MaterialTheme.typography.titleMedium)
                    history.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Text("Documents stay on this device. Printing is handled by Android's installed print service.", style = MaterialTheme.typography.bodySmall)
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
