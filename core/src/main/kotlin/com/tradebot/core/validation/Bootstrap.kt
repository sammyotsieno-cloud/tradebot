package com.tradebot.core.validation

import kotlin.random.Random

data class BootstrapResult(
    val trades: Int,
    val meanR: Double,
    /** Lower end of the central confidence interval for mean R per trade. */
    val lowerR: Double,
    /** Upper end of the central confidence interval for mean R per trade. */
    val upperR: Double,
    val confidence: Double,
    /** Share of resamples whose mean R was zero or negative. Small (below about 0.05) suggests a real edge. */
    val probNotPositive: Double
)

/**
 * Bootstrap confidence interval for expectancy (mean R per trade): resample the trades with
 * replacement many times and look at how much the average moves.
 *
 * Limits to keep in mind: it treats trades as independent (streaks make real uncertainty somewhat
 * larger), and it cannot correct for having tried many pairs, strategies or settings first.
 */
object Bootstrap {

    fun expectancy(
        rMultiples: DoubleArray,
        iterations: Int = 5000,
        confidence: Double = 0.90,
        seed: Int = 42
    ): BootstrapResult? {
        val n = rMultiples.size
        if (n < 2) return null
        require(iterations >= 100) { "iterations too small" }
        require(confidence > 0.0 && confidence < 1.0) { "confidence must be between 0 and 1" }

        val rnd = Random(seed)
        val means = DoubleArray(iterations)
        for (it in 0 until iterations) {
            var sum = 0.0
            for (k in 0 until n) sum += rMultiples[rnd.nextInt(n)]
            means[it] = sum / n
        }
        means.sort()

        val tail = (1.0 - confidence) / 2.0
        val lowIdx = (tail * (iterations - 1)).toInt()
        val highIdx = ((1.0 - tail) * (iterations - 1)).toInt()
        val notPositive = means.count { it <= 0.0 }.toDouble() / iterations

        return BootstrapResult(
            trades = n,
            meanR = rMultiples.average(),
            lowerR = means[lowIdx],
            upperR = means[highIdx],
            confidence = confidence,
            probNotPositive = notPositive
        )
    }
}
