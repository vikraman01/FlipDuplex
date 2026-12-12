package com.vikraman.flipduplex.duplex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplexPassSettingsTest {
    private fun baseline() = DuplexPassSettings(
        documentId = "content://notes.pdf",
        documentLabel = "notes.pdf",
        pageSelection = "All pages",
        pageCount = 20,
        pagesPerSheet = 1,
        grayscale = false,
        booklet = false,
        backOrientation = BackOrientation.RIGHT_WAY_UP,
        paperExit = PaperExit.FRONT,
        paperInput = PaperInput.BACK,
        outputSide = OutputSide.PRINTED_SIDE_UP,
        printerProfile = "Epson"
    )

    @Test fun unchangedSettingsHaveNoDifferences() {
        assertTrue(baseline().differencesFrom(baseline()).isEmpty())
    }

    @Test fun reportsDocumentAndPageRangeChanges() {
        val original = baseline()
        val current = original.copy(
            documentId = "content://handout.pdf",
            documentLabel = "handout.pdf",
            pageSelection = "1-5",
            pageCount = 8
        )
        assertEquals(
            listOf(
                "Document: notes.pdf → handout.pdf",
                "Page selection: All pages → 1-5",
                "Page count: 20 → 8"
            ),
            original.differencesFrom(current)
        )
    }

    @Test fun reportsPaperHandlingAndLayoutChanges() {
        val original = baseline()
        val current = original.copy(
            pagesPerSheet = 2,
            booklet = true,
            grayscale = true,
            paperExit = PaperExit.TOP,
            paperInput = PaperInput.FRONT,
            outputSide = OutputSide.BLANK_SIDE_UP
        )
        assertEquals(
            listOf(
                "Pages per sheet: 1 → 2",
                "Booklet mode: Off → On",
                "Grayscale: Off → On",
                "Paper input: Rear tray → Front tray",
                "Paper output: Front tray → Top tray",
                "Printed side: Printed side up → Blank side up"
            ),
            original.differencesFrom(current)
        )
    }

    @Test fun reportsBackRotationAndPrinterProfileChanges() {
        val original = baseline()
        val current = original.copy(
            backOrientation = BackOrientation.UPSIDE_DOWN,
            printerProfile = "Office printer"
        )
        assertEquals(
            listOf(
                "Back-side rotation: Normal → 180°",
                "Printer profile: Epson → Office printer"
            ),
            original.differencesFrom(current)
        )
    }
}
