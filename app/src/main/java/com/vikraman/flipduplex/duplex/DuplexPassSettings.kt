package com.vikraman.flipduplex.duplex

/** Immutable settings captured when a manual-duplex front pass is submitted. */
data class DuplexPassSettings(
    val documentId: String,
    val documentLabel: String,
    val pageSelection: String,
    val pageCount: Int,
    val pagesPerSheet: Int,
    val grayscale: Boolean,
    val booklet: Boolean,
    val backOrientation: BackOrientation,
    val paperExit: PaperExit,
    val paperInput: PaperInput,
    val outputSide: OutputSide,
    val printerProfile: String
) {
    /** Human-readable differences, ordered so the most important changes appear first. */
    fun differencesFrom(current: DuplexPassSettings): List<String> = buildList {
        if (documentId != current.documentId) add("Document: $documentLabel → ${current.documentLabel}")
        if (pageSelection != current.pageSelection) add("Page selection: $pageSelection → ${current.pageSelection}")
        if (pageCount != current.pageCount) add("Page count: $pageCount → ${current.pageCount}")
        if (pagesPerSheet != current.pagesPerSheet) add("Pages per sheet: $pagesPerSheet → ${current.pagesPerSheet}")
        if (booklet != current.booklet) add("Booklet mode: ${enabled(booklet)} → ${enabled(current.booklet)}")
        if (grayscale != current.grayscale) add("Grayscale: ${enabled(grayscale)} → ${enabled(current.grayscale)}")
        if (backOrientation != current.backOrientation) add("Back-side rotation: ${orientation(backOrientation)} → ${orientation(current.backOrientation)}")
        if (paperInput != current.paperInput) add("Paper input: ${input(paperInput)} → ${input(current.paperInput)}")
        if (paperExit != current.paperExit) add("Paper output: ${exit(paperExit)} → ${exit(current.paperExit)}")
        if (outputSide != current.outputSide) add("Printed side: ${output(outputSide)} → ${output(current.outputSide)}")
        if (printerProfile != current.printerProfile) add("Printer profile: $printerProfile → ${current.printerProfile}")
    }

    private fun enabled(value: Boolean) = if (value) "On" else "Off"
    private fun orientation(value: BackOrientation) =
        if (value == BackOrientation.UPSIDE_DOWN) "180°" else "Normal"
    private fun input(value: PaperInput) = if (value == PaperInput.BACK) "Rear tray" else "Front tray"
    private fun exit(value: PaperExit) = if (value == PaperExit.TOP) "Top tray" else "Front tray"
    private fun output(value: OutputSide) =
        if (value == OutputSide.PRINTED_SIDE_UP) "Printed side up" else "Blank side up"
}
