package com.tradebot.core.data.ticks

import com.tradebot.core.model.Candle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

class CompareResult(
    val aligned: Int,
    /** How many candles file B must be moved to line up best with file A (0 = already aligned). */
    val bestShiftBars: Int,
    val meanAbsByShift: Map<Int, Double>,
    val meanAbsPips: Double,
    val medianAbsPips: Double,
    val p95AbsPips: Double,
    val maxAbsPips: Double,
    /** Average of (A close - B close) in pips. Not zero means one source is systematically higher. */
    val biasPips: Double,
    val returnCorrelation: Double
)

/** Compares two candle files for the same pair, for example free Yahoo prices against Exness prices. */
object CandleCompare {

    fun compare(a: List<Candle>, b: List<Candle>, pipSize: Double, barMs: Long, maxShift: Int = 3, minAligned: Int = 50): CompareResult? {
        val bMap = HashMap<Long, Candle>(b.size * 2)
        for (c in b) bMap[c.time] = c

        var bestShift: Int? = null
        var bestMean = Double.MAX_VALUE
        val means = LinkedHashMap<Int, Double>()
        for (s in -maxShift..maxShift) {
            var sum = 0.0
            var n = 0
            for (c in a) {
                val o = bMap[c.time + s * barMs] ?: continue
                sum += abs(c.close - o.close) / pipSize
                n++
            }
            if (n >= minAligned) {
                val m = sum / n
                means[s] = m
                if (m < bestMean) {
                    bestMean = m
                    bestShift = s
                }
            }
        }
        val shift = bestShift ?: return null

        val absDiffs = ArrayList<Double>()
        var signed = 0.0
        val retA = ArrayList<Double>()
        val retB = ArrayList<Double>()
        var prevA: Double? = null
        var prevB: Double? = null
        for (c in a.sortedBy { it.time }) {
            val o = bMap[c.time + shift * barMs] ?: continue
            val d = (c.close - o.close) / pipSize
            absDiffs.add(abs(d))
            signed += d
            val pa = prevA
            val pb = prevB
            if (pa != null && pb != null) {
                retA.add(c.close - pa)
                retB.add(o.close - pb)
            }
            prevA = c.close
            prevB = o.close
        }
        absDiffs.sort()
        val n = absDiffs.size
        return CompareResult(
            aligned = n,
            bestShiftBars = shift,
            meanAbsByShift = means,
            meanAbsPips = absDiffs.average(),
            medianAbsPips = absDiffs[(n - 1) / 2],
            p95AbsPips = absDiffs[((n - 1) * 0.95).toInt()],
            maxAbsPips = absDiffs.last(),
            biasPips = signed / n,
            returnCorrelation = correlation(retA, retB)
        )
    }

    private fun correlation(x: List<Double>, y: List<Double>): Double {
        if (x.size < 3) return Double.NaN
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
        return if (sxx <= 0.0 || syy <= 0.0) Double.NaN else sxy / sqrt(sxx * syy)
    }

    fun format(nameA: String, nameB: String, r: CompareResult?): String {
        if (r == null) {
            return "Not enough overlapping candles between $nameA and $nameB to compare. " +
                "Check that both files are for the same pair, the same bar size and overlapping dates."
        }
        val sb = StringBuilder()
        sb.appendLine("COMPARISON: $nameA (A) against $nameB (B)")
        sb.appendLine("Overlapping candles compared: ${r.aligned}")
        sb.appendLine("Closing-price difference by shift of B (average, in pips):")
        sb.appendLine("  " + r.meanAbsByShift.entries.joinToString("   ") { String.format(Locale.US, "%+d: %.2f", it.key, it.value) })
        if (r.bestShiftBars != 0) {
            sb.appendLine(
                "The files line up best when B is moved by ${r.bestShiftBars} candle(s). That means one source uses a different " +
                    "clock (time zone) than the other. Use the shift when comparing, and never mix the two in one test."
            )
        } else {
            sb.appendLine("The clocks match (no shift needed).")
        }
        sb.appendLine(
            String.format(
                Locale.US, "Closing prices differ by an average of %.2f pips (median %.2f, 95%% within %.2f, worst %.1f).",
                r.meanAbsPips, r.medianAbsPips, r.p95AbsPips, r.maxAbsPips
            )
        )
        sb.appendLine(String.format(Locale.US, "Bias: A is on average %+.2f pips above B.", r.biasPips))
        sb.appendLine(String.format(Locale.US, "Correlation of candle-to-candle moves: %.3f (1.000 = identical movement).", r.returnCorrelation))
        sb.appendLine()
        sb.appendLine(
            when {
                r.meanAbsPips <= 0.5 -> "Verdict: the two sources agree closely."
                r.meanAbsPips <= 2.0 -> "Verdict: small differences. Fine for research, but costs matter at this size."
                else -> "Verdict: the sources differ noticeably. Prefer the broker's own data (Exness) for anything that decides real money."
            }
        )
        return sb.toString()
    }
}
