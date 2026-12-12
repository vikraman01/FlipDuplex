package com.vikraman.flipduplex.printing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfRenderDimensionsTest {
    @Test fun keepsNormalPagesAtTheirOriginalResolution() {
        assertEquals(595 to 842, PdfRenderDimensions.fit(595, 842))
    }

    @Test fun limitsLargePagesToTheConfiguredMaximum() {
        assertEquals(2400 to 1600, PdfRenderDimensions.fit(12000, 8000))
    }

    @Test fun keepsPortraitAndLandscapeOrientation() {
        val portrait = PdfRenderDimensions.fit(9000, 12000)
        val landscape = PdfRenderDimensions.fit(12000, 9000)
        assertTrue(portrait.first < portrait.second)
        assertTrue(landscape.first > landscape.second)
    }

    @Test fun doesNotUpscaleSmallPages() {
        assertEquals(300 to 400, PdfRenderDimensions.fit(300, 400, maxDimension = 2400))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroPageDimensions() {
        PdfRenderDimensions.fit(0, 400)
    }
}
