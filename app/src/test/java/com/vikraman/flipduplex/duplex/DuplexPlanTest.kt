package com.vikraman.flipduplex.duplex

import org.junit.Assert.assertEquals
import org.junit.Test

class DuplexPlanTest {
    @Test fun oddPagesAreFronts() {
        assertEquals(listOf(1, 3, 5), DuplexPlan.displayPages(5, PageSide.FRONT, PageOrder.NORMAL))
    }
    @Test fun evenPagesCanBeReversed() {
        assertEquals(listOf(6, 4, 2), DuplexPlan.displayPages(6, PageSide.BACK, PageOrder.REVERSE))
    }
    @Test fun onePageHasNoBackPass() {
        assertEquals(emptyList<Int>(), DuplexPlan.displayPages(1, PageSide.BACK, PageOrder.NORMAL))
    }

    @Test fun selectedPagesAreSplitByPhysicalSide() {
        val selected = setOf(2, 3, 5, 8)
        assertEquals(listOf(2, 4), DuplexPlan.pagesForSelection(8, PageSide.FRONT, PageOrder.NORMAL, selected))
        assertEquals(listOf(1, 7), DuplexPlan.pagesForSelection(8, PageSide.BACK, PageOrder.NORMAL, selected))
    }

    @Test fun manualDuplexRequiresAtLeastOnePageForEachSide() {
        assertEquals(true, DuplexPlan.hasPagesOnBothSides(listOf(1, 2, 5)))
        assertEquals(false, DuplexPlan.hasPagesOnBothSides(listOf(1, 3, 5)))
        assertEquals(false, DuplexPlan.hasPagesOnBothSides(listOf(2, 4)))
    }

    @Test fun fourPageBookletUsesOuterSheetOrder() {
        val source = listOf(0, 1, 2, 3)
        assertEquals(listOf(3, 0), DuplexPlan.bookletImposition(source, PageSide.FRONT))
        assertEquals(listOf(1, 2), DuplexPlan.bookletImposition(source, PageSide.BACK))
    }

    @Test fun eightPageBookletOrdersBothPhysicalSheetsCorrectly() {
        val source = (0..7).toList()
        assertEquals(listOf(7, 0, 5, 2), DuplexPlan.bookletImposition(source, PageSide.FRONT))
        assertEquals(listOf(1, 6, 3, 4), DuplexPlan.bookletImposition(source, PageSide.BACK))
    }

    @Test fun fivePageBookletPadsTheMissingSlotsWithBlanks() {
        val source = (0..4).toList()
        assertEquals(listOf(-1, 0, -1, 2), DuplexPlan.bookletImposition(source, PageSide.FRONT))
        assertEquals(listOf(1, -1, 3, 4), DuplexPlan.bookletImposition(source, PageSide.BACK))
    }

    @Test fun reverseBookletBackOrderReversesSheetsNotPagePairs() {
        val source = (0..7).toList()
        assertEquals(listOf(3, 4, 1, 6), DuplexPlan.bookletImposition(source, PageSide.BACK, PageOrder.REVERSE))
    }

    @Test fun reverseBackOrderReversesWholeTwoUpSheets() {
        val selected = (1..8).toSet()
        assertEquals(listOf(5, 7, 1, 3), DuplexPlan.pagesForSelection(8, PageSide.BACK, PageOrder.REVERSE, selected, 2))
    }

    @Test fun reverseBackOrderKeepsFourUpSheetSlotsTogether() {
        val selected = (1..8).toSet()
        assertEquals(listOf(1, 3, 5, 7), DuplexPlan.pagesForSelection(8, PageSide.BACK, PageOrder.REVERSE, selected, 4))
    }

    @Test fun oddLengthDocumentPadsMissingBackSideSheet() {
        val selected = (1..5).toSet()
        assertEquals(listOf(0, 2, 4), DuplexPlan.pagesForSelection(5, PageSide.FRONT, PageOrder.NORMAL, selected))
        assertEquals(listOf(-1, 3, 1), DuplexPlan.pagesForSelection(5, PageSide.BACK, PageOrder.REVERSE, selected))
    }

    @Test fun oddLengthTwoUpDocumentPadsWholeBackSheet() {
        val selected = (1..5).toSet()
        assertEquals(listOf(0, 2, 4, -1), DuplexPlan.pagesForSelection(5, PageSide.FRONT, PageOrder.NORMAL, selected, 2))
        assertEquals(listOf(-1, -1, 1, 3), DuplexPlan.pagesForSelection(5, PageSide.BACK, PageOrder.REVERSE, selected, 2))
    }

    @Test fun normalBackOrderPadsAtEndToKeepPhysicalSheetCount() {
        val selected = (1..5).toSet()
        assertEquals(listOf(1, 3, -1), DuplexPlan.pagesForSelection(5, PageSide.BACK, PageOrder.NORMAL, selected))
    }

    @Test fun reverseBackOrderReversesCompleteFourUpSheets() {
        val selected = (1..16).toSet()
        assertEquals(
            listOf(9, 11, 13, 15, 1, 3, 5, 7),
            DuplexPlan.pagesForSelection(16, PageSide.BACK, PageOrder.REVERSE, selected, 4)
        )
    }

    @Test fun onePageBookletCanHaveACompletelyBlankBackSide() {
        assertEquals(
            listOf(-1, -1),
            DuplexPlan.bookletImposition(listOf(0), PageSide.BACK)
        )
    }

    @Test fun bookletSheetUsesLandscapeDimensionsForPortraitSourcePages() {
        assertEquals(842 to 595, DuplexPlan.bookletSheetDimensions(595, 842))
    }

    @Test fun bookletSheetKeepsLandscapeSourceDimensions() {
        assertEquals(842 to 595, DuplexPlan.bookletSheetDimensions(842, 595))
    }
}
