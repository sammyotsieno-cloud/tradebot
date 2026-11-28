package com.tradebot.core.risk

import com.tradebot.core.model.InstrumentSpec
import kotlin.math.floor
import kotlin.math.min

object PositionSizer {

    /**
     * Whole units such that hitting the stop loses about [riskFraction] of [equity],
     * capped so notional exposure never exceeds [maxLeverage] x equity.
     * Returns 0.0 when the trade cannot be sized safely.
     */
    fun units(
        equity: Double,
        riskFraction: Double,
        stopDistance: Double,
        price: Double,
        spec: InstrumentSpec,
        maxLeverage: Double
    ): Double {
        if (equity <= 0.0 || riskFraction <= 0.0 || stopDistance <= 0.0 || price <= 0.0 || maxLeverage <= 0.0) {
            return 0.0
        }
        val riskUnits = equity * riskFraction / (stopDistance * spec.quoteToAccountRate)
        val leverageUnits = equity * maxLeverage / (price * spec.quoteToAccountRate)
        return floor(min(riskUnits, leverageUnits) + 1e-9)
    }
}
