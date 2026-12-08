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
}
