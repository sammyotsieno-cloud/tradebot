package com.tradebot.core.indicators

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rolling-window helpers. All CAUSAL: the value at index i only uses data at indices <= i
 * (or, for the "prior" functions, strictly < i). Values before warm-up are Double.NaN.
 */
object Bands {

    /** Simple moving average. First valid index = period - 1. */
    fun sma(values: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val out = DoubleArray(values.size) { Double.NaN }
        for (i in period - 1 until values.size) {
            var sum = 0.0
            for (j in i - period + 1..i) sum += values[j]
            out[i] = sum / period
        }
        return out
    }

    class Bollinger(val mid: DoubleArray, val upper: DoubleArray, val lower: DoubleArray)

    /** Bollinger bands using the population standard deviation. First valid index = period - 1. */
    fun bollinger(values: DoubleArray, period: Int, k: Double): Bollinger {
        require(period >= 2) { "period must be >= 2" }
        val n = values.size
        val mid = DoubleArray(n) { Double.NaN }
        val upper = DoubleArray(n) { Double.NaN }
        val lower = DoubleArray(n) { Double.NaN }
        for (i in period - 1 until n) {
            var sum = 0.0
            for (j in i - period + 1..i) sum += values[j]
            val mean = sum / period
            var sq = 0.0
            for (j in i - period + 1..i) sq += (values[j] - mean) * (values[j] - mean)
            val sd = sqrt(sq / period)
            mid[i] = mean
            upper[i] = mean + k * sd
            lower[i] = mean - k * sd
        }
        return Bollinger(mid, upper, lower)
    }

    /** Highest value of the PREVIOUS [period] bars (indices i-period .. i-1), excluding bar i. First valid index = period. */
    fun highestPrior(values: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val out = DoubleArray(values.size) { Double.NaN }
        for (i in period until values.size) {
            var m = Double.NEGATIVE_INFINITY
            for (j in i - period until i) m = max(m, values[j])
            out[i] = m
        }
        return out
    }

    /** Lowest value of the PREVIOUS [period] bars (indices i-period .. i-1), excluding bar i. First valid index = period. */
    fun lowestPrior(values: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val out = DoubleArray(values.size) { Double.NaN }
        for (i in period until values.size) {
            var m = Double.POSITIVE_INFINITY
            for (j in i - period until i) m = min(m, values[j])
            out[i] = m
        }
        return out
    }
}
