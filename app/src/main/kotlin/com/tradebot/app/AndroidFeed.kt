package com.tradebot.app

import com.tradebot.core.data.YahooChartParser
import com.tradebot.core.data.YahooRequest
import com.tradebot.core.model.Candle
import java.net.HttpURLConnection
import java.net.URL

/**
 * Price download for the app. Prices are indicative mid prices from a free source, not an executable
 * order book. Call this from a background thread only.
 */
object AndroidFeed {

    /** Returns the raw candles, possibly including the bar that is still forming. */
    fun fetch(symbol: String, interval: String, longHistory: Boolean): List<Candle> {
        val url = URL(YahooRequest.url(symbol, interval, System.currentTimeMillis(), longHistory))
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            val code = connection.responseCode
            if (code != 200) throw IllegalStateException("Price source returned HTTP $code for $symbol")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return YahooChartParser.parse(body)
        } finally {
            connection.disconnect()
        }
    }
}
