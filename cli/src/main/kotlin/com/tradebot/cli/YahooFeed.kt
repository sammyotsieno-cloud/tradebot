package com.tradebot.cli

import com.tradebot.core.data.YahooChartParser
import com.tradebot.core.data.YahooRequest
import com.tradebot.core.model.Candle
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Free, account-less price source for PAPER trading. Prices are indicative mid prices from Yahoo,
 * not an executable order book. A real broker feed will replace this before any live trading.
 */
object YahooFeed {

    /** Returns only candles that have fully CLOSED at [nowMs], oldest first. */
    fun fetchClosed(symbol: String, interval: String, nowMs: Long): List<Candle> {
        val url = YahooRequest.url(symbol, interval, nowMs, longHistory = false)

        val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", "Mozilla/5.0")
            .timeout(Duration.ofSeconds(30))
            .GET()
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) {
            throw IllegalStateException("Price source returned HTTP ${response.statusCode()} for $symbol")
        }
        return YahooRequest.closedOnly(YahooChartParser.parse(response.body()), interval, nowMs)
    }
}
