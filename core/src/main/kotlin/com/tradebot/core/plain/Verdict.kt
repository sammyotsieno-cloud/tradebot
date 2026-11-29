package com.tradebot.core.plain

import com.tradebot.core.validation.Bootstrap

enum class VerdictLevel { NO_TRADES, TOO_FEW, LOSING, UNPROVEN, PROMISING }

data class Verdict(
    val level: VerdictLevel,
    val headline: String,
    val explanation: String,
    val trades: Int,
    val winRatePct: Double,
    /** Average result per trade in risk units: 1.0 means it made as much as it was prepared to lose. */
    val averageR: Double
)

/** Turns a list of trade results (in risk units) into an honest one-paragraph verdict. */
object VerdictBuilder {

    const val MIN_TRADES = 100

    fun fromR(rs: DoubleArray): Verdict {
        val n = rs.size
        if (n == 0) {
            return Verdict(
                VerdictLevel.NO_TRADES, "No trades yet",
                "There is nothing to judge yet. The strategy only trades when its rules see a setup, so quiet stretches are normal.",
                0, 0.0, 0.0
            )
        }
        val avg = rs.average()
        val winRate = rs.count { it > 0.0 } * 100.0 / n

        if (n < MIN_TRADES) {
            val direction = if (avg > 0.0) "have made money" else "have lost money"
            return Verdict(
                VerdictLevel.TOO_FEW, "Too early to judge",
                "So far $n trades $direction. A strategy needs at least $MIN_TRADES trades before the numbers mean much, " +
                    "because a handful of trades can be pure luck.",
                n, winRate, avg
            )
        }

        val bs = Bootstrap.expectancy(rs, iterations = 2000)
        return when {
            bs != null && bs.upperR < 0.0 -> Verdict(
                VerdictLevel.LOSING, "This strategy is losing money",
                "Across $n trades it lost money on average, and the statistics say that is unlikely to be bad luck. " +
                    "It should not be used with real money.",
                n, winRate, avg
            )
            bs != null && bs.lowerR > 0.0 -> Verdict(
                VerdictLevel.PROMISING, "Promising, but not proven",
                "Across $n trades the average trade made money and the statistics lean positive. That is encouraging, " +
                    "but the more ideas you try, the more likely one looks good by luck. Confirm it on fresh data before trusting it.",
                n, winRate, avg
            )
            else -> Verdict(
                VerdictLevel.UNPROVEN, "No proven edge",
                "Across $n trades the results are too close to break-even to tell a real advantage from luck. " +
                    "Real money is not justified.",
                n, winRate, avg
            )
        }
    }
}
