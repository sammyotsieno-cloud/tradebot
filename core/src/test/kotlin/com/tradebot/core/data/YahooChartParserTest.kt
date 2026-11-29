package com.tradebot.core.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class YahooChartParserTest {

    private val json = """{"chart":{"result":[{"meta":{"currency":"USD","symbol":"EURUSD=X","regularMarketTime":1700007200},"timestamp":[1700000000,1700003600,1700007200],"indicators":{"quote":[{"open":[1.08,1.09,null],"high":[1.09,1.10,null],"low":[1.07,1.08,null],"close":[1.085,1.095,null],"volume":[0,0,0]}]}}],"error":null}}"""

    @Test
    fun parsesCandlesAndSkipsRowsWithMissingValues() {
        val candles = YahooChartParser.parse(json)
        assertEquals(2, candles.size)
        assertEquals(1_700_000_000_000L, candles[0].time)
        assertEquals(1.08, candles[0].open, 1e-12)
        assertEquals(1.09, candles[0].high, 1e-12)
        assertEquals(1.07, candles[0].low, 1e-12)
        assertEquals(1.085, candles[0].close, 1e-12)
        assertEquals(1_700_003_600_000L, candles[1].time)
    }

    @Test
    fun rejectsResponsesWithoutData() {
        assertFailsWith<IllegalArgumentException> { YahooChartParser.parse("""{"chart":{"result":null,"error":{"code":"Not Found"}}}""") }
    }
}
