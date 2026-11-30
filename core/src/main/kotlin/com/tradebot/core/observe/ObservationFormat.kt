package com.tradebot.core.observe

import java.time.Instant
import java.util.Locale

/** Writes an [ObservationReport] in everyday words. */
object ObservationFormat {

    private fun day(ms: Long): String = Instant.ofEpochMilli(ms).toString().substring(0, 10)

    private fun f(pattern: String, vararg args: Any): String = String.format(Locale.US, pattern, *args)

    fun format(name: String, r: ObservationReport, lockedPercent: Double): String {
        val sb = StringBuilder()
        val bar = MarketObserver.duration(r.barMs)
        sb.appendLine("MARKET OBSERVATION: $name")
        sb.appendLine(f("%,d %s bars, %s to %s.", r.bars, bar, day(r.firstTime), day(r.lastTime)))
        if (lockedPercent > 0.0) {
            sb.appendLine(f("The newest %.0f%% of the file was NOT looked at. It stays locked for the final test.", lockedPercent))
        } else {
            sb.appendLine("WARNING: all of the data was used, including the part normally kept locked. Do not choose strategies from this.")
        }
        sb.appendLine(f("Cost assumed for every trade: %.2f pips (spread plus slippage).", r.costPips))
        sb.appendLine()

        sb.appendLine("1. HOW BIG ARE THE MOVES COMPARED WITH THE COST?")
        val share = if (r.avgRangePips > 0.0) r.costPips / r.avgRangePips * 100.0 else 0.0
        sb.appendLine(
            f(
                "A typical %s bar spans %.1f pips from its low to its high, and closes %.1f pips from where it opened " +
                    "(ignoring direction). One trade costs %.2f pips, which is %.0f%% of a typical bar's range.",
                bar, r.avgRangePips, r.avgMovePips, r.costPips, share
            )
        )
        sb.appendLine("A pattern has to earn more than the cost on average, every time, just to break even.")
        sb.appendLine()

        if (r.rangeByHour.isNotEmpty()) {
            sb.appendLine("2. THE DAY IN HOURS (UTC): average range of a bar, in pips")
            val line = StringBuilder()
            var count = 0
            for ((h, v) in r.rangeByHour) {
                line.append(f("%02dh %4.1f", h, v))
                line.append(if (h in r.rolloverHours) "*  " else "   ")
                count++
                if (count % 6 == 0) {
                    sb.appendLine("  " + line.toString().trimEnd())
                    line.setLength(0)
                }
            }
            if (line.isNotEmpty()) sb.appendLine("  " + line.toString().trimEnd())
            if (r.rolloverHours.isNotEmpty()) {
                sb.appendLine("  * daily rollover: spreads are several times wider then, so these hours were left out of the pattern tests.")
            }
            sb.appendLine()
        }

        sb.appendLine("3. PATTERNS TESTED")
        sb.appendLine(
            f(
                "%d patterns were measured. For each one the question is: if you had traded it every single time, how many pips " +
                    "would you have averaged per trade BEFORE costs?",
                r.findings.size
            )
        )
        sb.appendLine(
            f(
                "Luck alone produces some impressive-looking patterns. With %d patterns tested, about %.1f of them would reach " +
                    "a reliability score (t) of 3 by pure chance. So a pattern only counts as worth a closer look when ALL of these hold:",
                r.findings.size, r.expectedLuckyOnes
            )
        )
        sb.appendLine("  a) reliability t of 3 or more,")
        sb.appendLine("  b) it paid in BOTH halves of the data (older half and newer half),")
        sb.appendLine(f("  c) it earned more than the %.2f pip cost per trade.", r.costPips))
        sb.appendLine()

        if (r.worthALook.isEmpty()) {
            sb.appendLine("WORTH A CLOSER LOOK: nothing. No pattern passed all three checks.")
        } else {
            sb.appendLine("WORTH A CLOSER LOOK:")
            r.worthALook.forEachIndexed { i, x ->
                sb.appendLine(f("  %d. %s: %s", i + 1, x.group, x.name))
                sb.appendLine("     " + x.meaning + ".")
                sb.appendLine(
                    f(
                        "     %d trades, %.2f pips per trade before costs (older half %.2f, newer half %.2f), t %.1f.",
                        x.trades, x.edgePips, x.firstHalfPips, x.secondHalfPips, x.tStat
                    )
                )
            }
        }
        sb.appendLine()

        if (r.closestCalls.isNotEmpty()) {
            sb.appendLine("CLOSEST CALLS (largest average, and why each one fails):")
            r.closestCalls.forEachIndexed { i, x ->
                sb.appendLine(f("  %d. %s: %s", i + 1, x.group, x.name))
                sb.appendLine("     The trade: " + x.meaning + ".")
                sb.appendLine(
                    f(
                        "     %d trades, %.2f pips per trade before costs, t %.1f. Fails because: %s.",
                        x.trades, x.edgePips, x.tStat, r.whyNot(x).joinToString("; ").ifEmpty { "nothing, it only just missed" }
                    )
                )
            }
            sb.appendLine()
        }

        val vc = r.volatilityClustering
        if (vc != null) {
            sb.appendLine("4. QUIET AND BUSY SPELLS")
            if (vc >= 0.1) {
                sb.appendLine(
                    f(
                        "Busy bars tend to follow busy bars, and quiet ones follow quiet ones (correlation %.2f). This says nothing " +
                            "about direction, but it is useful for sizing safety exits to the current mood of the market.",
                        vc
                    )
                )
            } else {
                sb.appendLine(f("Bar sizes show little tendency to cluster (correlation %.2f).", vc))
            }
            sb.appendLine()
        }

        sb.appendLine("VERDICT")
        if (r.worthALook.isEmpty()) {
            sb.appendLine(
                "Nothing simple in this data both repeats reliably and beats the trading cost. That is a useful result: it means " +
                    "more tuning of these ideas would only find luck. Next steps are another pair, a longer bar size, or more years."
            )
        } else {
            sb.appendLine(
                "The patterns above are leads, not proof. They were found by searching the same data they were measured on, so " +
                    "they are likely to look better here than they will in real life. The next step is to turn one into a strategy " +
                    "and test it once on the locked data."
            )
        }
        return sb.toString()
    }
}
