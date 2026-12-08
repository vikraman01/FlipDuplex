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
}
