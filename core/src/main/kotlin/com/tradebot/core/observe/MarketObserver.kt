package com.tradebot.core.observe

import com.tradebot.core.model.Candle
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * One measured pattern. [edgePips] is what you would have averaged per trade, BEFORE costs, if you had traded
 * the pattern every time it appeared, in the direction that did better on average.
 */
class Finding(
    val group: String,
    val name: String,
    val meaning: String,
    val trades: Int,
    val edgePips: Double,
    /** The plain average move in pips (positive = price rose), before choosing a direction. */
    val signedMeanPips: Double,
    /** Reliability: how many standard errors the average is away from zero. About 3 or more is unusual for luck. */
    val tStat: Double,
    val firstHalfPips: Double,
    val secondHalfPips: Double
) {
    val bothHalvesAgree: Boolean get() = firstHalfPips > 0.0 && secondHalfPips > 0.0
}

class ObservationReport(
    val bars: Int,
    val firstTime: Long,
    val lastTime: Long,
    val barMs: Long,
    val avgRangePips: Double,
    val avgMovePips: Double,
    val costPips: Double,
    val rangeByHour: Map<Int, Double>,
    val rolloverHours: Set<Int>,
    val findings: List<Finding>,
    /** Correlation between one bar's size and the next bar's size (volatility clustering), or null. */
    val volatilityClustering: Double?
) {
    /** Reliable (t of 3 or more), repeated in both halves of the data, and bigger than the cost. */
    val worthALook: List<Finding> = findings
        .filter { it.tStat >= MarketObserver.T_THRESHOLD && it.bothHalvesAgree && it.edgePips > costPips }
        .sortedByDescending { it.edgePips }

    val closestCalls: List<Finding> = findings
        .filter { it !in worthALook }
        .sortedByDescending { it.edgePips }
        .take(5)

    /** How many patterns pure luck would be expected to push past t = 3 among the ones tested. */
    val expectedLuckyOnes: Double get() = findings.size * 0.0027

    fun whyNot(f: Finding): List<String> {
        val out = ArrayList<String>()
        if (f.tStat < MarketObserver.T_THRESHOLD) {
            out += String.format(Locale.US, "not reliable enough (t %.1f, needs %.0f)", f.tStat, MarketObserver.T_THRESHOLD)
        }
        if (!f.bothHalvesAgree) out += "it did not pay in both halves of the data"
        if (f.edgePips <= costPips) {
            out += String.format(Locale.US, "its %.2f pips per trade is below the %.2f pip cost", f.edgePips, costPips)
        }
        return out
    }
}

/**
 * Measures what a market does, in plain statistics, and asks of every pattern whether it would pay for its own
 * trading cost. It describes the past; it does not predict. Use only data that is NOT locked as hold-out.
 */
object MarketObserver {

    const val MIN_TRADES = 100
    const val T_THRESHOLD = 3.0
    const val MIN_CANDLES = 500

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 24 * HOUR_MS
    private val DAY_NAMES = listOf("Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays")
    private val FOLLOW_HORIZONS = listOf(1, 2, 4, 8, 24)
    private val BIG_MOVE_HORIZONS = listOf(1, 4)

    private class Samples {
        val pips = ArrayList<Double>()
        val index = ArrayList<Int>()
        fun add(i: Int, v: Double) {
            index.add(i)
            pips.add(v)
        }
    }

    fun observe(candles: List<Candle>, pip: Double, costPips: Double): ObservationReport {
        require(pip > 0.0) { "pip size must be positive" }
        require(costPips >= 0.0) { "cost cannot be negative" }
        require(candles.size >= MIN_CANDLES) { "Need at least $MIN_CANDLES candles to observe a market, got ${candles.size}" }

        val n = candles.size
        val split = n / 2
        val barMs = medianBarMs(candles)
        val findings = ArrayList<Finding>()

        var rangeSum = 0.0
        var moveSum = 0.0
        for (c in candles) {
            rangeSum += (c.high - c.low) / pip
            moveSum += abs(c.close - c.open) / pip
        }

        // --- hour of day ---
        val rangeByHour = LinkedHashMap<Int, Double>()
        val rollover = HashSet<Int>()
        if (barMs < DAY_MS) {
            val hourSamples = HashMap<Int, Samples>()
            val hourRange = HashMap<Int, Double>()
            val hourCount = HashMap<Int, Int>()
            for (i in 0 until n) {
                val c = candles[i]
                val h = Instant.ofEpochMilli(c.time).atZone(ZoneOffset.UTC).hour
                hourSamples.getOrPut(h) { Samples() }.add(i, (c.close - c.open) / pip)
                hourRange[h] = (hourRange[h] ?: 0.0) + (c.high - c.low) / pip
                hourCount[h] = (hourCount[h] ?: 0) + 1
            }
            for (h in 0..23) {
                val cnt = hourCount[h] ?: continue
                rangeByHour[h] = (hourRange[h] ?: 0.0) / cnt
                // The daily rollover (21:00 or 22:00 UTC depending on summer time) costs several times more.
                if (barMs <= HOUR_MS && (h == 21 || h == 22)) {
                    rollover.add(h)
                    continue
                }
                val s = hourSamples[h] ?: continue
                val label = String.format(Locale.US, "%02d:00 UTC bars", h)
                val f = summarise(
                    "Hour of day", label,
                    "Buy at the start of each $label and sell at the end of it",
                    "Sell at the start of each $label and buy back at the end of it",
                    s, split
                )
                if (f != null) findings += f
            }
        }

        // --- day of week (whole days, Monday to Friday) ---
        if (barMs < DAY_MS) {
            val expected = (DAY_MS / barMs).toInt()
            val daySamples = HashMap<Int, Samples>()
            var start = 0
            while (start < n) {
                val date = Instant.ofEpochMilli(candles[start].time).atZone(ZoneOffset.UTC).toLocalDate()
                var end = start
                while (end + 1 < n &&
                    Instant.ofEpochMilli(candles[end + 1].time).atZone(ZoneOffset.UTC).toLocalDate() == date
                ) end++
                val count = end - start + 1
                val dow = date.dayOfWeek.value
                if (dow in 1..5 && count >= expected / 2) {
                    daySamples.getOrPut(dow) { Samples() }.add(start, (candles[end].close - candles[start].open) / pip)
                }
                start = end + 1
            }
            for (dow in 1..5) {
                val s = daySamples[dow] ?: continue
                val label = DAY_NAMES[dow - 1]
                val f = summarise(
                    "Day of week", label,
                    "Buy at the start of each of these days and sell at the end of it",
                    "Sell at the start of each of these days and buy back at the end of it",
                    s, split
                )
                if (f != null) findings += f
            }
        }

        // --- does a move continue or reverse? ---
        for (h in FOLLOW_HORIZONS) {
            val r = blockMoves(candles, h, pip)
            if (r.size < 300) continue
            val d = duration(h * barMs)
            val s = Samples()
            for (j in 1 until r.size) {
                if (r[j - 1] == 0.0) continue
                s.add((j + 1) * h, (if (r[j - 1] > 0.0) 1.0 else -1.0) * r[j])
            }
            val f = summarise(
                "Follow-through", "$d moves",
                "After a $d move, trade in the same direction for the next $d (moves tend to continue)",
                "After a $d move, trade the opposite way for the next $d (moves tend to reverse)",
                s, split
            )
            if (f != null) findings += f
        }

        // --- after unusually big moves ---
        for (h in BIG_MOVE_HORIZONS) {
            val r = blockMoves(candles, h, pip)
            if (r.size < 300) continue
            val sortedAbs = r.map { abs(it) }.sorted()
            val threshold = sortedAbs[((sortedAbs.size - 1) * 0.9).toInt()]
            val d = duration(h * barMs)
            val s = Samples()
            for (j in 1 until r.size) {
                if (r[j - 1] == 0.0 || abs(r[j - 1]) < threshold) continue
                s.add((j + 1) * h, (if (r[j - 1] > 0.0) 1.0 else -1.0) * r[j])
            }
            val f = summarise(
                "After big moves", "after a big $d move",
                "After one of the biggest $d moves (top 10%), trade in the same direction for the next $d",
                "After one of the biggest $d moves (top 10%), trade the opposite way for the next $d",
                s, split
            )
            if (f != null) findings += f
        }

        // --- volatility clustering ---
        val r1 = blockMoves(candles, 1, pip)
        val clustering: Double? = if (r1.size > 100) {
            correlation(DoubleArray(r1.size - 1) { abs(r1[it]) }, DoubleArray(r1.size - 1) { abs(r1[it + 1]) })
        } else null

        return ObservationReport(
            bars = n,
            firstTime = candles.first().time,
            lastTime = candles.last().time,
            barMs = barMs,
            avgRangePips = rangeSum / n,
            avgMovePips = moveSum / n,
            costPips = costPips,
            rangeByHour = rangeByHour,
            rolloverHours = rollover,
            findings = findings,
            volatilityClustering = clustering
        )
    }

    private fun summarise(
        group: String,
        name: String,
        ifPositive: String,
        ifNegative: String,
        s: Samples,
        split: Int
    ): Finding? {
        val n = s.pips.size
        if (n < MIN_TRADES) return null
        var raw = 0.0
        for (v in s.pips) raw += v
        val sign = if (raw >= 0.0) 1.0 else -1.0
        var sum = 0.0
        var sumSq = 0.0
        var s1 = 0.0
        var n1 = 0
        var s2 = 0.0
        var n2 = 0
        for (k in 0 until n) {
            val v = sign * s.pips[k]
            sum += v
            sumSq += v * v
            if (s.index[k] < split) {
                s1 += v
                n1++
            } else {
                s2 += v
                n2++
            }
        }
        val mean = sum / n
        val variance = (sumSq - n * mean * mean) / (n - 1)
        val sd = sqrt(if (variance > 0.0) variance else 0.0)
        val t = if (sd > 0.0) mean / (sd / sqrt(n.toDouble())) else 0.0
        return Finding(
            group = group,
            name = name,
            meaning = if (sign > 0.0) ifPositive else ifNegative,
            trades = n,
            edgePips = mean,
            signedMeanPips = raw / n,
            tStat = t,
            firstHalfPips = if (n1 > 0) s1 / n1 else 0.0,
            secondHalfPips = if (n2 > 0) s2 / n2 else 0.0
        )
    }

    /** Moves over consecutive, non-overlapping blocks of [h] bars, in pips (close to close). */
    private fun blockMoves(candles: List<Candle>, h: Int, pip: Double): DoubleArray {
        val blocks = candles.size / h
        if (blocks < 2) return DoubleArray(0)
        val closes = DoubleArray(blocks) { candles[it * h + h - 1].close }
        return DoubleArray(blocks - 1) { (closes[it + 1] - closes[it]) / pip }
    }

    private fun medianBarMs(candles: List<Candle>): Long {
        val diffs = ArrayList<Long>()
        for (i in 1 until candles.size) diffs.add(candles[i].time - candles[i - 1].time)
        if (diffs.isEmpty()) return HOUR_MS
        diffs.sort()
        return diffs[diffs.size / 2]
    }

    fun duration(ms: Long): String = when {
        ms % DAY_MS == 0L -> if (ms / DAY_MS == 1L) "1-day" else "${ms / DAY_MS}-day"
        ms % HOUR_MS == 0L -> "${ms / HOUR_MS}-hour"
        else -> "${ms / 60_000L}-minute"
    }

    private fun correlation(x: DoubleArray, y: DoubleArray): Double? {
        if (x.size < 3) return null
        val mx = x.average()
        val my = y.average()
        var sxy = 0.0
        var sxx = 0.0
        var syy = 0.0
        for (i in x.indices) {
            val dx = x[i] - mx
            val dy = y[i] - my
            sxy += dx * dy
            sxx += dx * dx
            syy += dy * dy
        }
        return if (sxx <= 0.0 || syy <= 0.0) null else sxy / sqrt(sxx * syy)
    }
}
