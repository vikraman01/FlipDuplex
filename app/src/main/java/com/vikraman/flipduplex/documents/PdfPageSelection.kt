package com.vikraman.flipduplex.documents

/**
 * Parses a one-based PDF page sequence. Unlike a set-based print range, this
 * preserves the user's order and intentional duplicate page numbers.
 */
object PdfPageSelection {
    fun parseSequence(input: String, totalPages: Int): List<Int>? {
        if (totalPages <= 0) return null
        if (input.isBlank() || input.trim().equals("All pages", ignoreCase = true)) {
            return (1..totalPages).toList()
        }
        val result = mutableListOf<Int>()
        return try {
            input.split(",").forEach { part ->
                val token = part.trim()
                if (token.isEmpty()) return null
                if (token.contains("-")) {
                    val bounds = token.split("-").map { it.trim().toInt() }
                    if (bounds.size != 2 || bounds[0] < 1 || bounds[1] < bounds[0] || bounds[1] > totalPages) return null
                    result.addAll(bounds[0]..bounds[1])
                } else {
                    val page = token.toInt()
                    if (page !in 1..totalPages) return null
                    result.add(page)
                }
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
