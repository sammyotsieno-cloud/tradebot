package com.tradebot.core.data

import com.tradebot.core.model.Candle
import java.time.Instant

/**
 * Parses CSV text with columns: time,open,high,low,close[,volume]
 * `time` may be epoch seconds, epoch milliseconds, or ISO-8601 (a space instead of 'T' and a missing
 * 'Z' are accepted; missing zone is read as UTC). A header row is skipped automatically.
 * Output is sorted by time with duplicate timestamps removed.
 */
object CsvCandleLoader {

    fun parse(text: String): List<Candle> {
        val out = ArrayList<Candle>()
        var firstDataLine = true
        text.lineSequence().forEachIndexed { lineIdx, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            val parts = line.split(',').map { it.trim() }
            val candle = try {
                toCandle(parts)
            } catch (e: Exception) {
                if (firstDataLine) {
                    firstDataLine = false
                    return@forEachIndexed // treat as header
                }
                throw IllegalArgumentException("Bad CSV row at line ${lineIdx + 1}: $line", e)
            }
            firstDataLine = false
            out.add(candle)
        }
        return out.sortedBy { it.time }.distinctBy { it.time }
    }

    private fun toCandle(p: List<String>): Candle {
        require(p.size >= 5) { "Need at least 5 columns" }
        return Candle(
            time = parseTime(p[0]),
            open = p[1].toDouble(),
            high = p[2].toDouble(),
            low = p[3].toDouble(),
            close = p[4].toDouble(),
            volume = if (p.size > 5 && p[5].isNotEmpty()) p[5].toDouble() else 0.0
        )
    }

    private fun parseTime(s: String): Long {
        val asLong = s.toLongOrNull()
        if (asLong != null) return if (asLong < 100_000_000_000L) asLong * 1000L else asLong
        val iso = s.replace(' ', 'T')
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (e: Exception) {
            Instant.parse(iso + "Z").toEpochMilli()
        }
    }
}
