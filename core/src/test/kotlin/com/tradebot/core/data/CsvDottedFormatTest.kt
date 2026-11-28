package com.tradebot.core.data

import kotlin.test.Test
import kotlin.test.assertEquals

class CsvDottedFormatTest {

    @Test
    fun parsesDukascopyStyleDayFirstDatesWithHeader() {
        val csv = """
            Gmt time,Open,High,Low,Close,Volume
            01.01.2018 00:00:00.000,1.20,1.21,1.19,1.205,100.5
            01.01.2018 01:00:00.000,1.205,1.22,1.20,1.21,90.0
        """.trimIndent()

        val candles = CsvCandleLoader.parse(csv)

        assertEquals(2, candles.size)
        // 2018-01-01T00:00:00Z = 1514764800 seconds
        assertEquals(1_514_764_800_000L, candles[0].time)
        assertEquals(1_514_764_800_000L + 3_600_000L, candles[1].time)
        assertEquals(1.205, candles[0].close, 1e-12)
        assertEquals(100.5, candles[0].volume, 1e-12)
    }

    @Test
    fun parsesYearFirstDatesWithoutSeconds() {
        val csv = "2018.01.01 02:00,1.0,1.1,0.9,1.05"
        val candles = CsvCandleLoader.parse(csv)
        assertEquals(1, candles.size)
        assertEquals(1_514_764_800_000L + 7_200_000L, candles[0].time)
    }

    @Test
    fun milliSecondFractionsAreKept() {
        val csv = "01.01.2018 00:00:00.5,1.0,1.1,0.9,1.05"
        assertEquals(1_514_764_800_500L, CsvCandleLoader.parse(csv)[0].time)
    }
}
