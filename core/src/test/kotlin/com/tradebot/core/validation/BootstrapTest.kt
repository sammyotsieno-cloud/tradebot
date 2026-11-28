package com.tradebot.core.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BootstrapTest {

    @Test
    fun tooFewTradesGivesNoResult() {
        assertNull(Bootstrap.expectancy(doubleArrayOf()))
        assertNull(Bootstrap.expectancy(doubleArrayOf(1.0)))
    }

    @Test
    fun constantWinsGiveACollapsedPositiveInterval() {
        val r = assertNotNull(Bootstrap.expectancy(DoubleArray(50) { 1.0 }))
        assertEquals(1.0, r.lowerR, 1e-12)
        assertEquals(1.0, r.upperR, 1e-12)
        assertEquals(0.0, r.probNotPositive, 1e-12)
    }

    @Test
    fun constantLossesGiveANegativeInterval() {
        val r = assertNotNull(Bootstrap.expectancy(DoubleArray(50) { -1.0 }))
        assertTrue(r.upperR < 0.0)
        assertEquals(1.0, r.probNotPositive, 1e-12)
    }

    @Test
    fun balancedWinsAndLossesIncludeZero() {
        val rs = DoubleArray(100) { if (it % 2 == 0) 1.0 else -1.0 }
        val r = assertNotNull(Bootstrap.expectancy(rs))
        assertEquals(0.0, r.meanR, 1e-12)
        assertTrue(r.lowerR < 0.0 && r.upperR > 0.0, "interval ${r.lowerR}..${r.upperR} should straddle zero")
        assertTrue(r.probNotPositive in 0.3..0.8, "probNotPositive was ${r.probNotPositive}")
    }

    @Test
    fun sameSeedGivesSameResult() {
        val rs = DoubleArray(60) { if (it % 3 == 0) 2.0 else -1.0 }
        assertEquals(Bootstrap.expectancy(rs, seed = 5), Bootstrap.expectancy(rs, seed = 5))
    }
}
