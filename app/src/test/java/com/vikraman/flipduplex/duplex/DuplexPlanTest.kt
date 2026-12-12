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
}
