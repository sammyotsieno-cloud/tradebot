package com.tradebot.core.data

import com.tradebot.core.model.Candle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class YahooRequestTest {

    private val now = 1_700_000_000_000L

    @Test
    fun buildsTheExpectedUrls() {
        val recent = YahooRequest.url("EURUSD", "1h", now, longHistory = false)
        assertTrue(recent.contains("/EURUSD=X?"))
        assertTrue(recent.contains("interval=1h"))
        assertTrue(recent.endsWith("period2=1700000000"))
        assertTrue(recent.contains("period1=${1_700_000_000L - 60L * 86_400L}"))

        val longHourly = YahooRequest.url("GBPUSD", "1h", now, longHistory = true)
        assertTrue(longHourly.contains("period1=${1_700_000_000L - 729L * 86_400L}"))

        val longDaily = YahooRequest.url("USDJPY", "1d", now, longHistory = true)
        assertTrue(longDaily.contains("period1=946684800"))
    }

    @Test
    fun rejectsUnknownIntervals() {
        assertFailsWith<IllegalArgumentException> { YahooRequest.url("EURUSD", "5m", now, false) }
        assertFailsWith<IllegalArgumentException> { YahooRequest.intervalMs("4h") }
    }

    @Test
    fun dropsTheBarThatIsStillForming() {
        val hour = 3_600_000L
        val candles = listOf(
            Candle(now - 3 * hour, 1.0, 1.1, 0.9, 1.0),
            Candle(now - 2 * hour, 1.0, 1.1, 0.9, 1.0),
            Candle(now - hour, 1.0, 1.1, 0.9, 1.0),     // closes exactly at "now": kept
            Candle(now - hour / 2, 1.0, 1.1, 0.9, 1.0)  // still forming: dropped
        )
        val closed = YahooRequest.closedOnly(candles, "1h", now)
        assertEquals(3, closed.size)
        assertEquals(now - hour, closed.last().time)
    }
}
