package com.tradebot.core.data

import com.tradebot.core.model.Candle
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Parses CSV text with columns: time,open,high,low,close[,volume]
 *
 * `time` may be:
 *  - epoch seconds or epoch milliseconds
 *  - ISO-8601 (a space instead of 'T' and a missing 'Z' are accepted; missing zone is read as UTC)
 *  - dotted day-first dates as exported by Dukascopy, e.g. 01.01.2018 00:00:00.000
 *  - dotted year-first dates, e.g. 2018.01.01 00:00
 * All zone-less formats are read as UTC.
 *
 * A header row is skipped automatically. Output is sorted by time with duplicate timestamps removed.
 */
object CsvCandleLoader {

    private val DAY_FIRST =
        Regex("""^(\d{2})\.(\d{2})\.(\d{4})[ T](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,3}))?)?$""")
    private val YEAR_FIRST =
        Regex("""^(\d{4})\.(\d{2})\.(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,3}))?)?$""")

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

        DAY_FIRST.matchEntire(s)?.let { return fromParts(it.groupValues, dayIdx = 1, monthIdx = 2, yearIdx = 3) }
        YEAR_FIRST.matchEntire(s)?.let { return fromParts(it.groupValues, dayIdx = 3, monthIdx = 2, yearIdx = 1) }

        val iso = s.replace(' ', 'T')
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (e: Exception) {
            Instant.parse(iso + "Z").toEpochMilli()
        }
    }

    private fun fromParts(g: List<String>, dayIdx: Int, monthIdx: Int, yearIdx: Int): Long {
        val seconds = if (g[6].isEmpty()) 0 else g[6].toInt()
        val millis = if (g[7].isEmpty()) 0 else g[7].padEnd(3, '0').toInt()
        val dt = LocalDateTime.of(
            g[yearIdx].toInt(), g[monthIdx].toInt(), g[dayIdx].toInt(),
            g[4].toInt(), g[5].toInt(), seconds
        )
        return dt.toInstant(ZoneOffset.UTC).toEpochMilli() + millis
    }
}
