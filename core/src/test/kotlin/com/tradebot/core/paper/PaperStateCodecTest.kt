package com.tradebot.core.paper

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PaperStateCodecTest {

    private fun sampleState(): PaperState {
        val s = PaperState(equity = 10_123.45)
        s.peakEquity = 10_500.0
        s.dayKey = 20_000L
        s.dayStartEquity = 10_100.0
        s.halted = true
        s.haltReason = "maximum drawdown reached"
        s.lastBarTime["EURUSD"] = 1_700_000_000_000L
        s.lastPrice["EURUSD"] = 1.0853
        s.positions["EURUSD"] = PaperPosition(Side.LONG, 1_700_000_000_000L, 1.0851, 12_345.0, 1.0801, 1.0951, 0.005, 3)
        s.pending["GBPUSD"] = PendingOrder(Side.SHORT, 0.004, 0.008)
        s.trades.add(PaperTrade("EURUSD", Side.SHORT, 1L, 2L, 1.1, 1.09, 1000.0, 10.0, 1.0, ExitReason.TAKE_PROFIT))
        s.events.add("2026-01-01T00:00:00Z something | with a bar character")
        return s
    }

    @Test
    fun roundTripKeepsEverything() {
        val original = sampleState()
        val text = PaperStateCodec.encode(original)
        val back = PaperStateCodec.decode(text)

        assertEquals(text, PaperStateCodec.encode(back))
        assertEquals(10_123.45, back.equity, 0.0)
        assertEquals(10_500.0, back.peakEquity, 0.0)
        assertEquals(20_000L, back.dayKey)
        assertEquals(true, back.halted)
        assertEquals("maximum drawdown reached", back.haltReason)
        assertEquals(original.lastBarTime, back.lastBarTime)
        assertEquals(original.lastPrice, back.lastPrice)
        assertEquals(original.positions, back.positions)
        assertEquals(original.pending, back.pending)
        assertEquals(original.trades, back.trades)
        assertEquals(1, back.events.size)
    }

    @Test
    fun rejectsFilesThatAreNotPaperStates() {
        assertFailsWith<IllegalArgumentException> { PaperStateCodec.decode("garbage") }
        assertFailsWith<IllegalArgumentException> { PaperStateCodec.decode("") }
    }

    @Test
    fun rejectsCorruptLines() {
        val text = PaperStateCodec.encode(sampleState()) + "trade|EURUSD|BROKEN\n"
        assertFailsWith<IllegalArgumentException> { PaperStateCodec.decode(text) }
    }
}
