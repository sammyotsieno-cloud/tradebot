package com.tradebot.core.plain

import com.tradebot.core.model.Side
import com.tradebot.core.paper.PaperPosition
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlainLanguageTest {

    private fun utc(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun pairNamesGetASlash() {
        assertEquals("EUR/USD", PlainText.pair("EURUSD"))
        assertEquals("XAU", PlainText.pair("XAU"))
    }

    @Test
    fun marketIsClosedOverTheWeekend() {
        // 2026-11-27 is a Friday, 2026-11-28 a Saturday, 2026-11-29 a Sunday.
        assertTrue(MarketHours.status(utc(2026, 11, 27, 21, 59)).open)
        assertFalse(MarketHours.status(utc(2026, 11, 27, 22, 0)).open)
        assertFalse(MarketHours.status(utc(2026, 11, 28, 12, 0)).open)
        assertFalse(MarketHours.status(utc(2026, 11, 29, 21, 59)).open)
        assertTrue(MarketHours.status(utc(2026, 11, 29, 22, 0)).open)
        assertTrue(MarketHours.status(utc(2026, 11, 30, 9, 0)).open)
    }

    @Test
    fun nextChangeIsTheReopeningOrTheNextClose() {
        val closed = MarketHours.status(utc(2026, 11, 28, 12, 30))
        assertEquals(utc(2026, 11, 29, 22, 0), closed.nextChangeMs)

        val monday = MarketHours.status(utc(2026, 11, 30, 9, 15))
        assertEquals(utc(2026, 12, 4, 22, 0), monday.nextChangeMs)

        val sundayNight = MarketHours.status(utc(2026, 11, 29, 23, 0))
        assertEquals(utc(2026, 12, 4, 22, 0), sundayNight.nextChangeMs)
    }

    @Test
    fun floatingProfitFollowsDirectionAndQuoteCurrency() {
        val long = PaperPosition(Side.LONG, 0L, 1.1000, 10_000.0, 1.0900, 1.1200, 0.01, 0)
        assertEquals(10.0, Valuation.floatingPnl("EURUSD", long, 1.1010), 1e-9)

        val short = PaperPosition(Side.SHORT, 0L, 150.0, 1_000.0, 151.0, 148.0, 1.0, 0)
        assertEquals(1_000.0 / 149.0, Valuation.floatingPnl("USDJPY", short, 149.0), 1e-9)
    }

    @Test
    fun verdictLevels() {
        assertEquals(VerdictLevel.NO_TRADES, VerdictBuilder.fromR(DoubleArray(0)).level)
        assertEquals(VerdictLevel.TOO_FEW, VerdictBuilder.fromR(DoubleArray(30) { 1.0 }).level)
        assertEquals(VerdictLevel.PROMISING, VerdictBuilder.fromR(DoubleArray(200) { 1.0 }).level)
        assertEquals(VerdictLevel.LOSING, VerdictBuilder.fromR(DoubleArray(200) { -1.0 }).level)
        assertEquals(VerdictLevel.UNPROVEN, VerdictBuilder.fromR(DoubleArray(200) { if (it % 2 == 0) 1.0 else -1.0 }).level)
    }

    @Test
    fun verdictNumbers() {
        val v = VerdictBuilder.fromR(doubleArrayOf(2.0, -1.0, -1.0, 2.0))
        assertEquals(4, v.trades)
        assertEquals(50.0, v.winRatePct, 1e-9)
        assertEquals(0.5, v.averageR, 1e-9)
    }
}
