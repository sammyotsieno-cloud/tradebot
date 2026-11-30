package com.tradebot.core.data.ticks

/** Where the time, bid and ask live in a tick file. */
class TickLayout(
    val delimiter: Char,
    val hasHeader: Boolean,
    val timeIdx: Int,
    val bidIdx: Int,
    val askIdx: Int,
    val description: String
) {
    val maxIdx: Int = maxOf(timeIdx, bidIdx, askIdx)
}

/**
 * Works out the layout of a tick file from its first lines, so different brokers' files (and different
 * versions of the same file) all load. It understands headers such as "Exness","Symbol","Timestamp","Bid","Ask"
 * or "Gmt time,Ask,Bid,AskVolume,BidVolume", and also files with no header.
 */
object TickLayoutDetector {

    private val DELIMITERS = charArrayOf(',', ';', '\t', '|')

    fun clean(cell: String): String = cell.trim().trim('"').trim()

    fun split(line: String, delimiter: Char): List<String> = line.split(delimiter).map { clean(it) }

    fun detect(lines: List<String>): TickLayout? {
        val sample = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(30)
        if (sample.isEmpty()) return null

        val checkLines = sample.take(5)
        val delimiter = DELIMITERS.maxByOrNull { d -> checkLines.minOf { line -> line.count { it == d } } } ?: return null
        if (sample[0].count { it == delimiter } < 2) return null

        val firstCells = split(sample[0], delimiter)
        val hasHeader = firstCells.none { TickTime.parse(it) != null }
        val dataLines = if (hasHeader) sample.drop(1) else sample
        if (dataLines.isEmpty()) return null

        var timeIdx = -1
        var bidIdx = -1
        var askIdx = -1
        var how = "by position"

        if (hasHeader) {
            val names = firstCells.map { it.lowercase() }
            timeIdx = names.indexOfFirst { it.contains("time") || it == "date" || it.contains("datetime") }
            bidIdx = names.indexOfFirst { it.contains("bid") && !it.contains("vol") }
            askIdx = names.indexOfFirst { it.contains("ask") && !it.contains("vol") }
            if (timeIdx >= 0 && bidIdx >= 0 && askIdx >= 0) how = "by header names"
        }

        if (timeIdx < 0 || bidIdx < 0 || askIdx < 0) {
            val cells = split(dataLines[0], delimiter)
            timeIdx = cells.indexOfFirst { TickTime.parse(it) != null }
            if (timeIdx < 0) return null
            val numeric = cells.indices.filter { it != timeIdx && cells[it].toDoubleOrNull() != null && TickTime.parse(cells[it]) == null }
            if (numeric.size < 2) return null
            bidIdx = numeric[0]
            askIdx = numeric[1]
            how = "by position (assuming bid comes before ask)"
        }

        val layout = TickLayout(
            delimiter = delimiter,
            hasHeader = hasHeader,
            timeIdx = timeIdx,
            bidIdx = bidIdx,
            askIdx = askIdx,
            description = "${describe(delimiter)}-separated, ${if (hasHeader) "with a header row" else "no header row"}, " +
                "time = column ${timeIdx + 1}, bid = column ${bidIdx + 1}, ask = column ${askIdx + 1} ($how)"
        )

        // Check the layout against the sample before trusting it.
        var good = 0
        for (line in dataLines) {
            val cells = split(line, delimiter)
            if (cells.size > layout.maxIdx &&
                TickTime.parse(cells[timeIdx]) != null &&
                cells[bidIdx].toDoubleOrNull() != null &&
                cells[askIdx].toDoubleOrNull() != null
            ) good++
        }
        return if (good * 10 >= dataLines.size * 6) layout else null
    }

    private fun describe(d: Char): String = when (d) {
        ',' -> "comma"
        ';' -> "semicolon"
        '\t' -> "tab"
        else -> "pipe"
    }
}
