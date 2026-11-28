package com.tradebot.core.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrendPullbackGridTest {

    @Test
    fun defaultGridHasSixtyFourValidCandidates() {
        val candidates = TrendPullbackGrid().candidates()
        assertEquals(64, candidates.size)
        for (c in candidates) {
            assertTrue(c.params.emaFast < c.params.emaSlow)
            assertEquals(100.0, c.params.rsiLongTrigger + c.params.rsiShortTrigger, 1e-9)
        }
    }

    @Test
    fun invalidEmaPairsAreSkipped() {
        val grid = TrendPullbackGrid(emaFast = listOf(50, 300), emaSlow = listOf(200))
        val candidates = grid.candidates()
        assertTrue(candidates.all { it.params.emaFast == 50 })
        assertEquals(16, candidates.size) // 2 adx x 2 rsi x 2 stop x 2 rr, for the single valid EMA pair
    }
}
