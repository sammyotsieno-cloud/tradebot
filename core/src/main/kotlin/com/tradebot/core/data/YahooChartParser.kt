package com.tradebot.core.data

import com.tradebot.core.model.Candle

/**
 * Reads the JSON that Yahoo's chart endpoint returns (compact form, as served today) into candles.
 * Rows with missing values are skipped. Timestamps are bar OPEN times in epoch seconds.
 *
 * The caller must still drop the newest bar if it has not closed yet.
 */
object YahooChartParser {

    fun parse(json: String): List<Candle> {
        val ts = arrayAfter(json, "\"timestamp\":[", 0)
            ?: throw IllegalArgumentException("No timestamps in the response")
        val quoteStart = json.indexOf("\"quote\":[")
        require(quoteStart >= 0) { "No quote data in the response" }
        val open = arrayAfter(json, "\"open\":[", quoteStart) ?: throw IllegalArgumentException("No open prices")
        val high = arrayAfter(json, "\"high\":[", quoteStart) ?: throw IllegalArgumentException("No high prices")
        val low = arrayAfter(json, "\"low\":[", quoteStart) ?: throw IllegalArgumentException("No low prices")
        val close = arrayAfter(json, "\"close\":[", quoteStart) ?: throw IllegalArgumentException("No close prices")

        val n = minOf(ts.size, open.size, high.size, low.size, close.size)
        val out = ArrayList<Candle>(n)
        for (i in 0 until n) {
            val o = open[i]
            val h = high[i]
            val l = low[i]
            val c = close[i]
            if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN() || h < l) continue
            out.add(Candle(ts[i].toLong() * 1000L, o, h, l, c))
        }
        return out.sortedBy { it.time }.distinctBy { it.time }
    }

    private fun arrayAfter(json: String, key: String, from: Int): DoubleArray? {
        val start = json.indexOf(key, from)
        if (start < 0) return null
        val bodyStart = start + key.length
        val end = json.indexOf(']', bodyStart)
        if (end < 0) return null
        val body = json.substring(bodyStart, end).trim()
        if (body.isEmpty()) return DoubleArray(0)
        return body.split(',').map {
            val t = it.trim()
            if (t == "null") Double.NaN else t.toDouble()
        }.toDoubleArray()
    }
}
