package com.vikraman.flipduplex.printing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfRenderDimensionsTest {
    @Test fun rendersStandardPagesAtApproximately300Dpi() {
        assertEquals(2479 to 3508, PdfRenderDimensions.fit(595, 842))
    }

    @Test fun capsVeryLargePagesWithoutChangingAspectRatio() {
        assertEquals(3600 to 2400, PdfRenderDimensions.fit(12000, 8000))
    }

    @Test fun keepsPortraitAndLandscapeOrientation() {
        val portrait = PdfRenderDimensions.fit(595, 842)
        val landscape = PdfRenderDimensions.fit(842, 595)
        assertTrue(portrait.first < portrait.second)
        assertTrue(landscape.first > landscape.second)
    }

    @Test fun supportsExplicitLowerResolutionWhenRequested() {
        assertEquals(595 to 842, PdfRenderDimensions.fit(595, 842, dpi = 72))
    }

    @Test fun doesNotExceedBitmapDimensionCapAtPrintDpi() {
        val result = PdfRenderDimensions.fit(2000, 3000)
        assertTrue(result.first <= PdfRenderDimensions.MAX_BITMAP_DIMENSION)
        assertTrue(result.second <= PdfRenderDimensions.MAX_BITMAP_DIMENSION)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroPageDimensions() {
        PdfRenderDimensions.fit(0, 400)
    }
}
