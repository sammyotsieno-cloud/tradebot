package com.tradebot.core.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StrategyCatalogTest {

    @Test
    fun everyNameHasAStrategyAGridAndADescription() {
        assertEquals(listOf("trend", "breakout", "reversion"), StrategyCatalog.names)
        val sizes = mapOf("trend" to 64, "breakout" to 48, "reversion" to 32)
        for (name in StrategyCatalog.names) {
            assertTrue(StrategyCatalog.defaultStrategy(name).name.isNotEmpty())
            assertEquals(sizes.getValue(name), StrategyCatalog.grid(name).size, "grid size for $name")
            assertTrue(StrategyCatalog.description(name).isNotEmpty())
        }
    }

    @Test
    fun unknownNamesAreRejected() {
        assertFailsWith<IllegalArgumentException> { StrategyCatalog.defaultStrategy("magic") }
        assertFailsWith<IllegalArgumentException> { StrategyCatalog.grid("magic") }
    }
}
