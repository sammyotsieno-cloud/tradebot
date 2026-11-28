package com.tradebot.core.indicators

import com.tradebot.core.model.Candle
import kotlin.math.abs
import kotlin.math.max

/**
 * All indicators are CAUSAL: the value at index i only uses data at indices <= i.
 * Values before the warm-up period are Double.NaN.
 */
object Indicators {

    /** EMA seeded with the SMA of the first [period] values. First valid index = period - 1. */
    fun ema(values: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val out = DoubleArray(values.size) { Double.NaN }
        if (values.size < period) return out
        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var prev = sum / period
        out[period - 1] = prev
        val alpha = 2.0 / (period + 1)
        for (i in period until values.size) {
            prev = alpha * values[i] + (1.0 - alpha) * prev
            out[i] = prev
        }
        return out
    }

    /** Wilder's ATR. First valid index = period - 1. */
    fun atr(candles: List<Candle>, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (n < period) return out
        val tr = DoubleArray(n)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until n) {
            val prevClose = candles[i - 1].close
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - prevClose), abs(candles[i].low - prevClose))
            )
        }
        var sum = 0.0
        for (i in 0 until period) sum += tr[i]
        var a = sum / period
        out[period - 1] = a
        for (i in period until n) {
            a = (a * (period - 1) + tr[i]) / period
            out[i] = a
        }
        return out
    }

    /** Wilder's RSI. First valid index = period. */
    fun rsi(closes: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val out = DoubleArray(closes.size) { Double.NaN }
        if (closes.size <= period) return out
        var gain = 0.0
        var loss = 0.0
        for (i in 1..period) {
            val d = closes[i] - closes[i - 1]
            if (d > 0) gain += d else loss -= d
        }
        var avgGain = gain / period
        var avgLoss = loss / period
        out[period] = rsiValue(avgGain, avgLoss)
        for (i in period + 1 until closes.size) {
            val d = closes[i] - closes[i - 1]
            val g = if (d > 0) d else 0.0
            val l = if (d < 0) -d else 0.0
            avgGain = (avgGain * (period - 1) + g) / period
            avgLoss = (avgLoss * (period - 1) + l) / period
            out[i] = rsiValue(avgGain, avgLoss)
        }
        return out
    }

    private fun rsiValue(avgGain: Double, avgLoss: Double): Double = when {
        avgGain == 0.0 && avgLoss == 0.0 -> 50.0
        avgLoss == 0.0 -> 100.0
        else -> 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
    }

    /** Wilder's ADX. First valid index = 2 * period - 1. */
    fun adx(candles: List<Candle>, period: Int): DoubleArray {
        require(period >= 1) { "period must be >= 1" }
        val n = candles.size
        val out = DoubleArray(n) { Double.NaN }
        if (n < 2 * period) return out

        val tr = DoubleArray(n)
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)
        for (i in 1 until n) {
            val up = candles[i].high - candles[i - 1].high
            val down = candles[i - 1].low - candles[i].low
            plusDm[i] = if (up > down && up > 0.0) up else 0.0
            minusDm[i] = if (down > up && down > 0.0) down else 0.0
            val prevClose = candles[i - 1].close
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - prevClose), abs(candles[i].low - prevClose))
            )
        }

        var sTr = 0.0
        var sPlus = 0.0
        var sMinus = 0.0
        for (i in 1..period) {
            sTr += tr[i]
            sPlus += plusDm[i]
            sMinus += minusDm[i]
        }

        val dx = DoubleArray(n) { Double.NaN }
        dx[period] = dxValue(sTr, sPlus, sMinus)
        for (i in period + 1 until n) {
            sTr = sTr - sTr / period + tr[i]
            sPlus = sPlus - sPlus / period + plusDm[i]
            sMinus = sMinus - sMinus / period + minusDm[i]
            dx[i] = dxValue(sTr, sPlus, sMinus)
        }

        // ADX seed = mean of first `period` DX values (indices period .. 2*period-1)
        var sum = 0.0
        for (i in period until 2 * period) sum += dx[i]
        var a = sum / period
        out[2 * period - 1] = a
        for (i in 2 * period until n) {
            a = (a * (period - 1) + dx[i]) / period
            out[i] = a
        }
        return out
    }

    private fun dxValue(sTr: Double, sPlus: Double, sMinus: Double): Double {
        if (sTr == 0.0) return 0.0
        val pdi = 100.0 * sPlus / sTr
        val mdi = 100.0 * sMinus / sTr
        val denom = pdi + mdi
        return if (denom == 0.0) 0.0 else 100.0 * abs(pdi - mdi) / denom
    }
}
