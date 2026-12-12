package com.vikraman.flipduplex.printing

import kotlin.math.roundToInt

/** Chooses a bounded raster size while preserving the source page aspect ratio. */
object PdfRenderDimensions {
    fun fit(width: Int, height: Int, maxDimension: Int = 2400): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Page dimensions must be positive." }
        require(maxDimension > 0) { "Maximum bitmap dimension must be positive." }
        val scale = minOf(1.0, maxDimension.toDouble() / maxOf(width, height))
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }
}
