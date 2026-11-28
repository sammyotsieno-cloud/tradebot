package com.tradebot.core.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CsvCandleLoaderTest {

    @Test
    fun parsesHeaderEpochAndIsoRowsSortedAndDeduplicated() {
        val csv = """
            time,open,high,low,close,volume
            1700003600,1.10,1.12,1.09,1.11,500
            2023-11-14T22:13:20Z,1.08,1.11,1.07,1.10,400
            1700003600,9,9,9,9,9
            2023-11-15 00:13:20,1.11,1.13,1.10,1.12
        """.trimIndent()

        val candles = CsvCandleLoader.parse(csv)

        // 2023-11-14T22:13:20Z = 1700000000 s
        assertEquals(3, candles.size)
        assertEquals(1_700_000_000_000L, candles[0].time)
        assertEquals(1.08, candles[0].open, 1e-12)
        assertEquals(1_700_003_600_000L, candles[1].time)
        assertEquals(1_700_007_200_000L, candles[2].time)
        assertEquals(0.0, candles[2].volume, 1e-12)
    }

    @Test
    fun badRowAfterDataThrows() {
        val csv = "1700000000,1.0,1.1,0.9,1.0\nnot,a,valid,row,here"
        assertFailsWith<IllegalArgumentException> { CsvCandleLoader.parse(csv) }
    }
}
