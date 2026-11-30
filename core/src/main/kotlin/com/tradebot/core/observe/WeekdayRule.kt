package com.tradebot.core.observe

import com.tradebot.core.model.Candle
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.sqrt

class YearResult(val year: Int, val trades: Int, val meanPips: Double)

/** The outcome of one fixed, written-down rule: "trade every <weekday> from its first bar to its last". */
class WeekdayResult(
    val dayName: String,
    val buy: Boolean,
    val costPips: Double,
    val trades: Int,
    val meanPips: Double,
    val tStat: Double,
    val byYear: List<YearResult>,
    val otherDaysTrades: Int,
    val otherDaysMeanPips: Double
) {
    val beatsCost: Boolean get() = meanPips > costPips
    val reliable: Boolean get() = tStat >= WeekdayRule.REQUIRED_T
    val everyYearPositive: Boolean get() = byYear.isNotEmpty() && byYear.all { it.meanPips > 0.0 }
    val beatsOtherDays: Boolean get() = meanPips > otherDaysMeanPips
    val passed: Boolean get() = beatsCost && reliable && everyYearPositive && beatsOtherDays
}

/**
 * Tests ONE rule that was decided in advance: trade a chosen weekday, from the open of its first bar (UTC) to the close
 * of its last bar. Use it on data that was never used to find the rule. The pass conditions are fixed here, in code,
 * so they cannot be bent after the result is known.
 */
object WeekdayRule {

    const val REQUIRED_T = 2.0
    const val MIN_TRADES = 30
    private const val MIN_YEAR_TRADES = 10
    private const val DAY_MS = 24 * 3_600_000L
    private val NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday")

    private class DayMove(val dow: Int, val year: Int, val pips: Double)

    fun run(candles: List<Candle>, pip: Double, dayOfWeek: Int, buy: Boolean, costPips: Double): WeekdayResult {
        require(pip > 0.0) { "pip size must be positive" }
        require(dayOfWeek in 1..5) { "day must be Monday (1) to Friday (5)" }
        require(candles.size >= 2) { "no candles" }

        val diffs = ArrayList<Long>()
        for (i in 1 until candles.size) diffs.add(candles[i].time - candles[i - 1].time)
        diffs.sort()
        val barMs = diffs[diffs.size / 2]
        require(barMs < DAY_MS) { "needs bars shorter than one day" }
        val expected = (DAY_MS / barMs).toInt()
        val orient = if (buy) 1.0 else -1.0

        val moves = ArrayList<DayMove>()
        var start = 0
        val n = candles.size
        while (start < n) {
            val date = Instant.ofEpochMilli(candles[start].time).atZone(ZoneOffset.UTC).toLocalDate()
            var end = start
            while (end + 1 < n &&
                Instant.ofEpochMilli(candles[end + 1].time).atZone(ZoneOffset.UTC).toLocalDate() == date
            ) end++
            val count = end - start + 1
            val dow = date.dayOfWeek.value
            if (dow in 1..5 && count >= expected / 2) {
                moves.add(DayMove(dow, date.year, orient * (candles[end].close - candles[start].open) / pip))
            }
            start = end + 1
        }

        val target = moves.filter { it.dow == dayOfWeek }
        require(target.size >= MIN_TRADES) {
            "Only ${target.size} ${NAMES[dayOfWeek - 1]}s in the data; at least $MIN_TRADES are needed."
        }
        val mean = target.sumOf { it.pips } / target.size
        var sq = 0.0
        for (m in target) sq += (m.pips - mean) * (m.pips - mean)
        val sd = sqrt(sq / (target.size - 1))
        val t = if (sd > 0.0) mean / (sd / sqrt(target.size.toDouble())) else 0.0

        val years = target.groupBy { it.year }.toSortedMap()
            .filter { it.value.size >= MIN_YEAR_TRADES }
            .map { (y, list) -> YearResult(y, list.size, list.sumOf { it.pips } / list.size) }

        val others = moves.filter { it.dow != dayOfWeek }
        val othersMean = if (others.isEmpty()) 0.0 else others.sumOf { it.pips } / others.size

        return WeekdayResult(
            dayName = NAMES[dayOfWeek - 1],
            buy = buy,
            costPips = costPips,
            trades = target.size,
            meanPips = mean,
            tStat = t,
            byYear = years,
            otherDaysTrades = others.size,
            otherDaysMeanPips = othersMean
        )
    }

    private fun f(pattern: String, vararg args: Any): String = String.format(Locale.US, pattern, *args)

    private fun tick(ok: Boolean): String = if (ok) "[PASS]" else "[FAIL]"

    fun format(name: String, bars: Int, firstDay: String, lastDay: String, r: WeekdayResult, stricterCostPips: Double): String {
        val sb = StringBuilder()
        val side = if (r.buy) "BUY" else "SELL"
        val other = if (r.buy) "SELL" else "BUY"
        sb.appendLine("PRE-REGISTERED RULE TEST: $name")
        sb.appendLine("Rule: $side at the start of every ${r.dayName} (first bar of the UTC day) and $other at the end of it (last bar).")
        sb.appendLine(f("Data: %s to %s (%,d bars). Cost per trade assumed: %.2f pips.", firstDay, lastDay, bars, r.costPips))
        sb.appendLine("The rule and the pass conditions were fixed before this data was looked at. They are not changed after seeing the result.")
        sb.appendLine()
        sb.appendLine("RESULT")
        sb.appendLine(f("  %ss traded: %d", r.dayName, r.trades))
        sb.appendLine(f("  Average per trade before costs: %+.2f pips. After the %.2f pip cost: %+.2f pips.", r.meanPips, r.costPips, r.meanPips - r.costPips))
        sb.appendLine(f("  If the cost were %.2f pips (spreads are wider near the daily close): %+.2f pips.", stricterCostPips, r.meanPips - stricterCostPips))
        sb.appendLine(f("  Reliability (t): %.1f", r.tStat))
        for (y in r.byYear) sb.appendLine(f("  %d: %d trades, %+.2f pips on average before costs", y.year, y.trades, y.meanPips))
        sb.appendLine(
            f(
                "  The other weekdays, traded the same way for comparison: %+.2f pips on average (%d days).",
                r.otherDaysMeanPips, r.otherDaysTrades
            )
        )
        sb.appendLine()
        sb.appendLine("CHECKS (all four must pass)")
        sb.appendLine("  " + tick(r.beatsCost) + " the average beats the trading cost")
        sb.appendLine("  " + tick(r.reliable) + " reliable enough (t of " + f("%.0f", REQUIRED_T) + " or more, the bar for one pre-chosen rule)")
        sb.appendLine("  " + tick(r.everyYearPositive) + " positive in every calendar year")
        sb.appendLine("  " + tick(r.beatsOtherDays) + " better than the other weekdays (so it is not just the general drift)")
        sb.appendLine()
        sb.appendLine("VERDICT")
        if (r.passed) {
            sb.appendLine(
                "PASSED. On data it had never seen, the rule held up. That is a lead worth the next step, which is a test on the " +
                    "locked recent data. It is still not proof: one rule, two years, and costs near the daily close can be higher."
            )
        } else {
            sb.appendLine(
                "FAILED. The idea did not hold on fresh data, which is the usual fate of a pattern found by searching. " +
                    "Drop it. Do not adjust the rule to rescue it."
            )
        }
        return sb.toString()
    }
}
