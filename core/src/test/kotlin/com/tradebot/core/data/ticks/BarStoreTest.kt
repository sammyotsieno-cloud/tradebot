package com.tradebot.core.data.ticks

import com.tradebot.core.data.CsvCandleLoader
import kotlin.test.Test
import kotlin.test.assertEquals

class BarStoreTest {

    private val t = 1_704_189_600_000L

    private fun bar(
        open: Double, high: Double, low: Double, close: Double, ticks: Int, spreadSum: Double, first: Long, last: Long, time: Long = t
    ) = ImportedBar(time, open, high, low, close, ticks, spreadSum, 0.0005, first, last)

    @Test
    fun fileRoundTripKeepsEverything() {
        val bars = listOf(
            bar(1.1, 1.2, 1.0, 1.15, 10, 0.001, t + 1, t + 100),
            bar(1.15, 1.18, 1.1, 1.12, 8, 0.0008, t + 3_600_001, t + 3_600_100, time = t + 3_600_000L)
        )
        val back = BarStore.parse(BarStore.format(bars))
        assertEquals(2, back.size)
        assertEquals(bars[0].time, back[0].time)
        assertEquals(1.2, back[0].high, 1e-9)
        assertEquals(10, back[0].ticks)
        assertEquals(0.001, back[0].spreadSum, 1e-9)
        assertEquals(t + 100, back[0].lastTick)
    }

    @Test
    fun theEngineLoaderReadsTheImporterFile() {
        val bars = listOf(bar(1.1, 1.2, 1.0, 1.15, 10, 0.001, t + 1, t + 100))
        val candles = CsvCandleLoader.parse(BarStore.format(bars))
        assertEquals(1, candles.size)
        assertEquals(t, candles[0].time)
        assertEquals(1.15, candles[0].close, 1e-9)
        assertEquals(10.0, candles[0].volume, 0.0)
    }

    @Test
    fun twoPiecesOfOneCandleJoinExactly() {
        val a = bar(1.0, 1.2, 0.9, 1.1, 10, 0.001, 100, 200)
        val b = bar(1.1, 1.3, 1.0, 1.25, 5, 0.002, 300, 400)
        for (merged in listOf(BarStore.merge(listOf(a), listOf(b)), BarStore.merge(listOf(b), listOf(a)))) {
            val m = merged.single()
            assertEquals(1.0, m.open, 1e-12)
            assertEquals(1.3, m.high, 1e-12)
            assertEquals(0.9, m.low, 1e-12)
            assertEquals(1.25, m.close, 1e-12)
            assertEquals(15, m.ticks)
            assertEquals(0.003, m.spreadSum, 1e-12)
            assertEquals(100L, m.firstTick)
            assertEquals(400L, m.lastTick)
        }
    }

    @Test
    fun importingTheSameTicksTwiceDoesNotDoubleCount() {
        val a = bar(1.0, 1.2, 0.9, 1.1, 10, 0.001, 100, 200)
        val merged = BarStore.merge(listOf(a), listOf(a.copy()))
        assertEquals(1, merged.size)
        assertEquals(10, merged[0].ticks)
    }

    @Test
    fun plainCandleFilesAreAcceptedAsComplete() {
        val bars = BarStore.parse("time,open,high,low,close,volume\n2024-01-02T10:00:00Z,1.1,1.2,1.0,1.15,0\n")
        assertEquals(1, bars.size)
        assertEquals(0, bars[0].ticks)
        assertEquals(0.0, bars[0].avgSpread, 0.0)
    }
}
