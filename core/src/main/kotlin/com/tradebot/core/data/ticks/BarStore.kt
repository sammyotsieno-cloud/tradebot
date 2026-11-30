package com.tradebot.core.data.ticks

import com.tradebot.core.data.CsvCandleLoader
import com.tradebot.core.model.Candle
import java.time.Instant
import java.util.Locale
import java.util.TreeMap

/**
 * The candle file the importer writes. Its first six columns are the standard time,open,high,low,close,volume
 * (volume = number of ticks), so every other part of the app can read it unchanged. The extra columns keep the
 * real spread and the tick range, which lets files be merged and re-imported safely.
 */
object BarStore {

    const val HEADER = "time,open,high,low,close,volume,avg_spread,max_spread,first_tick,last_tick"

    fun format(bars: List<ImportedBar>): String {
        val sb = StringBuilder(bars.size * 90 + 100)
        sb.append(HEADER).append('\n')
        for (b in bars) {
            sb.append(Instant.ofEpochMilli(b.time)).append(',')
            sb.append(p(b.open)).append(',').append(p(b.high)).append(',').append(p(b.low)).append(',').append(p(b.close)).append(',')
            sb.append(b.ticks).append(',')
            sb.append(p(b.avgSpread)).append(',').append(p(b.maxSpread)).append(',')
            sb.append(b.firstTick).append(',').append(b.lastTick).append('\n')
        }
        return sb.toString()
    }

    private fun p(v: Double): String = String.format(Locale.US, "%.6f", v)

    /** Reads an importer file, or a plain candle file (then spread is unknown and each candle counts as complete). */
    fun parse(text: String): List<ImportedBar> {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return emptyList()
        if (!firstLine.contains("first_tick")) {
            return CsvCandleLoader.parse(text).map {
                ImportedBar(it.time, it.open, it.high, it.low, it.close, it.volume.toInt(), 0.0, 0.0, it.time, it.time)
            }
        }
        val out = ArrayList<ImportedBar>()
        var first = true
        text.lineSequence().forEachIndexed { i, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            if (first) {
                first = false
                return@forEachIndexed
            }
            val c = line.split(',')
            require(c.size >= 10) { "Bad candle row at line ${i + 1}: $line" }
            val ticks = c[5].toInt()
            out.add(
                ImportedBar(
                    time = Instant.parse(c[0]).toEpochMilli(),
                    open = c[1].toDouble(), high = c[2].toDouble(), low = c[3].toDouble(), close = c[4].toDouble(),
                    ticks = ticks,
                    spreadSum = c[6].toDouble() * ticks,
                    maxSpread = c[7].toDouble(),
                    firstTick = c[8].toLong(), lastTick = c[9].toLong()
                )
            )
        }
        return out.sortedBy { it.time }
    }

    /**
     * Combines candles by start time. Two pieces of the same candle (for example a daily candle split between two
     * monthly files) are joined exactly. If both pieces cover the same ticks (the same file imported twice),
     * the one with more ticks is kept, so importing again never double counts.
     */
    fun merge(existing: List<ImportedBar>, incoming: List<ImportedBar>): List<ImportedBar> {
        val map = TreeMap<Long, ImportedBar>()
        for (b in existing) map[b.time] = b
        for (b in incoming) {
            val old = map[b.time]
            map[b.time] = if (old == null) b else combine(old, b)
        }
        return map.values.toList()
    }

    fun combine(a: ImportedBar, b: ImportedBar): ImportedBar {
        val first = if (a.firstTick <= b.firstTick) a else b
        val second = if (first === a) b else a
        if (first.lastTick >= second.firstTick) {
            return if (b.ticks >= a.ticks) b else a
        }
        return ImportedBar(
            time = a.time,
            open = first.open,
            high = maxOf(a.high, b.high),
            low = minOf(a.low, b.low),
            close = second.close,
            ticks = a.ticks + b.ticks,
            spreadSum = a.spreadSum + b.spreadSum,
            maxSpread = maxOf(a.maxSpread, b.maxSpread),
            firstTick = first.firstTick,
            lastTick = second.lastTick
        )
    }

    fun toCandles(bars: List<ImportedBar>): List<Candle> =
        bars.map { Candle(it.time, it.open, it.high, it.low, it.close, it.ticks.toDouble()) }
}
