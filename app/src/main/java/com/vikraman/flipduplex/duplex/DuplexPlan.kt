package com.vikraman.flipduplex.duplex

enum class PageSide { FRONT, BACK }
enum class PageOrder { NORMAL, REVERSE }
enum class BackOrientation { RIGHT_WAY_UP, UPSIDE_DOWN }
enum class OutputSide { PRINTED_SIDE_UP, BLANK_SIDE_UP }
enum class PaperExit { TOP, FRONT }
enum class PaperInput { FRONT, BACK }
enum class FlipEdge { LONG_EDGE, SHORT_EDGE }

data class PrinterProfile(
    val name: String,
    val outputSide: OutputSide,
    val paperExit: PaperExit,
    val paperInput: PaperInput,
    val flipEdge: FlipEdge,
    val backOrientation: BackOrientation,
    val backPageOrder: PageOrder
)

object DuplexPlan {
    /** PDF page numbers are zero-based internally and one-based in the UI. */
    fun pages(pageCount: Int, side: PageSide, order: PageOrder): List<Int> {
        if (pageCount <= 0) return emptyList()
        val firstIndex = if (side == PageSide.FRONT) 0 else 1
        val selected = (firstIndex until pageCount step 2).toList()
        return if (order == PageOrder.REVERSE) selected.reversed() else selected
    }

    fun displayPages(pageCount: Int, side: PageSide, order: PageOrder): List<Int> =
        pages(pageCount, side, order).map { it + 1 }

    /** Returns zero-based source page indexes for the selected one-based UI page numbers. */
    fun pagesForSelection(
        pageCount: Int,
        side: PageSide,
        order: PageOrder,
        selectedPages: Set<Int>,
        pagesPerSheet: Int = 1
    ): List<Int> {
        val sheetSize = pagesPerSheet.coerceIn(1, 4)
        val frontPages = pages(pageCount, PageSide.FRONT, PageOrder.NORMAL).filter { it + 1 in selectedPages }
        val backPages = pages(pageCount, PageSide.BACK, PageOrder.NORMAL).filter { it + 1 in selectedPages }
        val targetSheets = maxOf(
            (frontPages.size + sheetSize - 1) / sheetSize,
            (backPages.size + sheetSize - 1) / sheetSize
        )
        val selected = if (side == PageSide.FRONT) frontPages else backPages
        val groups = selected.chunked(sheetSize).map { it.toMutableList().apply {
            while (size < sheetSize) add(-1)
        } }.toMutableList()
        if (side == PageSide.BACK && order == PageOrder.REVERSE) groups.reverse()
        while (groups.size < targetSheets) {
            val blankSheet = MutableList(sheetSize) { -1 }
            if (side == PageSide.BACK && order == PageOrder.REVERSE) groups.add(0, blankSheet)
            else groups.add(blankSheet)
        }
        return groups.flatten()
    }

    /** Returns a landscape physical sheet matching the source page's longer and shorter edges. */
    fun bookletSheetDimensions(pageWidth: Int, pageHeight: Int): Pair<Int, Int> =
        maxOf(pageWidth, pageHeight).coerceAtLeast(1) to minOf(pageWidth, pageHeight).coerceAtLeast(1)

    /** A regular manual-duplex job needs content for both physical sides. */
    fun hasPagesOnBothSides(selectedPages: Collection<Int>): Boolean =
        selectedPages.any { it % 2 == 1 } && selectedPages.any { it % 2 == 0 }

    /**
     * Imposes zero-based source pages onto booklet sheets. Missing pages are -1
     * and become blank slots. Each physical sheet contributes two pages per side.
     */
    fun bookletImposition(
        sourcePages: List<Int>,
        side: PageSide,
        order: PageOrder = PageOrder.NORMAL
    ): List<Int> {
        if (sourcePages.isEmpty()) return emptyList()
        val padded = sourcePages.toMutableList()
        while (padded.size % 4 != 0) padded.add(-1)
        val imposed = mutableListOf<Int>()
        val sheetCount = padded.size / 4
        repeat(sheetCount) { sheet ->
            val offset = sheet * 2
            if (side == PageSide.FRONT) {
                imposed.add(padded[padded.lastIndex - offset])
                imposed.add(padded[offset])
            } else {
                imposed.add(padded[offset + 1])
                imposed.add(padded[padded.lastIndex - offset - 1])
            }
        }
        // Reverse complete two-page sheet pairs, never the left/right order within a sheet.
        return if (side == PageSide.BACK && order == PageOrder.REVERSE) {
            imposed.chunked(2).asReversed().flatten()
        } else imposed
    }
}
