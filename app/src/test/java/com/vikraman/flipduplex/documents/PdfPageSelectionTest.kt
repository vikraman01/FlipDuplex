package com.vikraman.flipduplex.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfPageSelectionTest {
    @Test fun preservesEnteredPageOrder() {
        assertEquals(listOf(3, 1, 2, 5, 6, 7, 8), PdfPageSelection.parseSequence("3, 1, 2, 5-8", 10))
    }

    @Test fun preservesIntentionalDuplicatePages() {
        assertEquals(listOf(2, 2, 3, 1), PdfPageSelection.parseSequence("2, 2-3, 1", 3))
    }

    @Test fun blankSelectionMeansAllPages() {
        assertEquals(listOf(1, 2, 3), PdfPageSelection.parseSequence("All pages", 3))
    }

    @Test fun rejectsMalformedOrOutOfRangeInput() {
        assertNull(PdfPageSelection.parseSequence("1,,3", 5))
        assertNull(PdfPageSelection.parseSequence("4-2", 5))
        assertNull(PdfPageSelection.parseSequence("1-6", 5))
        assertNull(PdfPageSelection.parseSequence("0", 5))
    }
}
