package com.tradebot.core.data.ticks

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs

class GapInfo(val afterTime: Long, val missingBars: Long, val hours: Double)

class QualityReport(
    val bars: Int,
    val first: Long,
    val last: Long,
    val weekendGaps: Int,
    /** Gaps that are not a normal weekend closure. */
    val gaps: List<GapInfo>,
    val missingBars: Long,
    val flatBars: Int,
    val thinBars: Int,
    val jumps: List<String>,
    val hasSpread: Boolean,
    val spreadMeanPips: Double,
    val spreadMedianPips: Double,
    val spreadP90Pips: Double,
    val spreadP99Pips: Double,
    val spreadMaxPips: Double,
    /** Average spread for each UTC hour (NaN where unknown), or null for candles longer than one hour. */
    val hourlyMeanPips: DoubleArray?
)

/** Checks a candle file for holes, oddities and what the real spread was. */
object DataQuality {

    private const val HOUR = 3_600_000L

    private fun isWeekend(a: Long, b: Long, timeframe: Timeframe, gap: Long): Boolean {
        val da = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).dayOfWeek
        val db = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).dayOfWeek
        val aOk = if (timeframe == Timeframe.D1) da == DayOfWeek.THURSDAY || da == DayOfWeek.FRIDAY else da == DayOfWeek.FRIDAY
        return aOk && (db == DayOfWeek.SUNDAY || db == DayOfWeek.MONDAY) && gap <= 80 * HOUR
    }

    private fun percentile(sorted: List<Double>, q: Double): Double = sorted[((sorted.size - 1) * q).toInt()]

    fun analyze(bars: List<ImportedBar>, timeframe: Timeframe, pipSize: Double): QualityReport {
        var weekend = 0
        val gaps = ArrayList<GapInfo>()
        var missing = 0L
        var flat = 0
        var thin = 0
        val jumpList = ArrayList<Pair<Double, String>>()

        for (i in bars.indices) {
            val b = bars[i]
            if (b.high == b.low) flat++
            if (b.ticks in 1..4) thin++
            if (i == 0) continue
            val a = bars[i - 1]
            val gap = b.time - a.time
            val limit = if (timeframe == Timeframe.D1) 26 * HOUR else timeframe.ms
            if (gap > limit) {
                if (isWeekend(a.time, b.time, timeframe, gap)) {
                    weekend++
                } else {
                    val m = if (timeframe == Timeframe.D1) Math.round(gap / 86_400_000.0) - 1 else gap / timeframe.ms - 1
                    if (m > 0) {
                        gaps.add(GapInfo(a.time, m, gap / HOUR.toDouble()))
                        missing += m
                    }
                }
            }
            val j = abs(b.open - a.close) / a.close
            if (j > 0.01) {
                jumpList.add(j to String.format(Locale.US, "%s: opened %.2f%% away from the previous close", Instant.ofEpochMilli(b.time), j * 100.0))
            }
        }

        val withSpread = bars.filter { it.ticks > 0 && it.spreadSum > 0.0 }
        val pips = withSpread.map { it.avgSpread / pipSize }.sorted()
        var hourly: DoubleArray? = null
        if (pips.isNotEmpty() && timeframe.ms <= Timeframe.H1.ms) {
            val sum = DoubleArray(24)
            val count = IntArray(24)
            for (b in withSpread) {
                val h = Instant.ofEpochMilli(b.time).atZone(ZoneOffset.UTC).hour
                sum[h] += b.avgSpread / pipSize
                count[h]++
            }
            hourly = DoubleArray(24) { if (count[it] > 0) sum[it] / count[it] else Double.NaN }
        }

        return QualityReport(
            bars = bars.size,
            first = bars.firstOrNull()?.time ?: 0L,
            last = bars.lastOrNull()?.time ?: 0L,
            weekendGaps = weekend,
            gaps = gaps.sortedByDescending { it.missingBars },
            missingBars = missing,
            flatBars = flat,
            thinBars = thin,
            jumps = jumpList.sortedByDescending { it.first }.take(5).map { it.second },
            hasSpread = pips.isNotEmpty(),
            spreadMeanPips = if (pips.isEmpty()) 0.0 else pips.average(),
            spreadMedianPips = if (pips.isEmpty()) 0.0 else percentile(pips, 0.5),
            spreadP90Pips = if (pips.isEmpty()) 0.0 else percentile(pips, 0.9),
            spreadP99Pips = if (pips.isEmpty()) 0.0 else percentile(pips, 0.99),
            spreadMaxPips = if (withSpread.isEmpty()) 0.0 else withSpread.maxOf { it.maxSpread } / pipSize,
            hourlyMeanPips = hourly
        )
    }

    private fun day(ms: Long): String = Instant.ofEpochMilli(ms).toString().substring(0, 16).replace('T', ' ') + " UTC"

    fun format(name: String, timeframe: Timeframe, r: QualityReport): String {
        val sb = StringBuilder()
        sb.appendLine("DATA QUALITY: $name (${timeframe.label} candles)")
        if (r.bars == 0) {
            sb.appendLine("No candles.")
            return sb.toString()
        }
        sb.appendLine(String.format(Locale.US, "Candles: %,d, from %s to %s", r.bars, day(r.first), day(r.last)))
        sb.appendLine("Normal weekend closures: ${r.weekendGaps}")
        if (r.gaps.isEmpty()) {
            sb.appendLine("Unexpected gaps: none")
        } else {
            sb.appendLine(String.format(Locale.US, "Unexpected gaps: %d, about %,d candles missing in total. Biggest:", r.gaps.size, r.missingBars))
            for (g in r.gaps.take(8)) {
                sb.appendLine(String.format(Locale.US, "  after %s: about %d candle(s) missing (%.0f hours)", day(g.afterTime), g.missingBars, g.hours))
            }
            sb.appendLine("  (Gaps around 24-26 December and 31 December to 2 January are usually market holidays, not errors.)")
        }
        sb.appendLine("Flat candles (price never moved): ${r.flatBars}")
        if (r.hasSpread) sb.appendLine("Thin candles (under 5 ticks): ${r.thinBars}")
        if (r.jumps.isEmpty()) {
            sb.appendLine("Big jumps between candles (over 1%): none")
        } else {
            sb.appendLine("Big jumps between candles (over 1%), largest first:")
            for (j in r.jumps) sb.appendLine("  $j")
        }

        sb.appendLine()
        if (!r.hasSpread) {
            sb.appendLine("This file has no spread information (it did not come from tick data).")
            sb.appendLine("Real spreads are only known when candles are built from bid and ask ticks.")
        } else {
            sb.appendLine(
                String.format(
                    Locale.US, "Spread in pips: average %.2f, median %.2f, 90%% of candles below %.2f, 99%% below %.2f, widest tick %.1f",
                    r.spreadMeanPips, r.spreadMedianPips, r.spreadP90Pips, r.spreadP99Pips, r.spreadMaxPips
                )
            )
            val h = r.hourlyMeanPips
            if (h != null) {
                sb.appendLine("Average spread by hour of day (UTC), in pips:")
                for (row in 0 until 4) {
                    val parts = (0 until 6).map { col ->
                        val hour = row * 6 + col
                        val v = h[hour]
                        String.format(Locale.US, "%02dh %s", hour, if (v.isNaN()) " n/a" else String.format(Locale.US, "%4.2f", v))
                    }
                    sb.appendLine("  " + parts.joinToString("   "))
                }
            }
            sb.appendLine()
            sb.appendLine("Suggested trading cost for the tests (the --spread setting):")
            sb.appendLine(String.format(Locale.US, "  --spread %.1f   fair: the average spread", r.spreadMeanPips))
            sb.appendLine(String.format(Locale.US, "  --spread %.1f   cautious: the 90th percentile", r.spreadP90Pips))
            sb.appendLine("  Commission is NOT included. If your account charges a commission, add it in pips:")
            sb.appendLine("  round-trip commission per lot in dollars divided by 10 (for pairs quoted in dollars, such as EURUSD or GBPUSD).")
        }

        sb.appendLine()
        val bad = r.bars > 0 && r.missingBars * 100 > r.bars
        sb.appendLine(
            when {
                bad -> "Verdict: CHECK THE GAPS. More than 1% of the candles are missing."
                r.gaps.isNotEmpty() || r.jumps.isNotEmpty() -> "Verdict: mostly fine. Look at the items listed above."
                else -> "Verdict: looks clean."
            }
        )
        return sb.toString()
    }
}
