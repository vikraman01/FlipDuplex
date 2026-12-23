package com.vikraman.flipduplex.printing

import kotlin.math.roundToInt

/**
 * Chooses a print-quality raster size while preserving the source page aspect ratio.
 * PdfRenderer reports PDF page dimensions in points (1/72 inch), so 300 dpi
 * requires approximately 300/72 pixels per point.
 */
object PdfRenderDimensions {
    const val PRINT_DPI = 300
    const val MAX_BITMAP_DIMENSION = 3600

    fun fit(
        width: Int,
        height: Int,
        dpi: Int = PRINT_DPI,
        maxDimension: Int = MAX_BITMAP_DIMENSION
    ): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Page dimensions must be positive." }
        require(dpi > 0) { "DPI must be positive." }
        require(maxDimension > 0) { "Maximum bitmap dimension must be positive." }
        val requestedScale = dpi.toDouble() / 72.0
        val scale = minOf(requestedScale, maxDimension.toDouble() / maxOf(width, height))
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }
}
