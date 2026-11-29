package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.data.YahooRequest
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.validation.StrategyCatalog

data class PaperSettings(
    val strategy: String,
    val symbols: List<String>,
    val interval: String,
    val spreadPips: Double,
    val slippagePips: Double,
    val limits: RiskLimits
)

/** One paper-trading update: fetch prices, drop unfinished bars, bring the account up to date. */
object PaperSession {

    /**
     * Pip size is 0.01 for JPY pairs, 0.0001 otherwise. For pairs quoted in another currency than the dollar
     * (USDJPY, USDCAD ...) one quote unit is worth about 1 / price dollars. The rate is an approximation.
     */
    fun specsFor(data: Map<String, List<Candle>>): Map<String, InstrumentSpec> {
        val specs = LinkedHashMap<String, InstrumentSpec>()
        for ((symbol, candles) in data) {
            val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
            val rate = if (symbol.startsWith("USD") && candles.isNotEmpty()) 1.0 / candles.last().close else 1.0
            specs[symbol] = InstrumentSpec(symbol, pip, rate)
        }
        return specs
    }

    /**
     * [fetch] returns the raw candles for one symbol (it may include the bar that is still forming).
     * If any symbol cannot be fetched the whole update fails and [state] is left untouched.
     */
    fun update(state: PaperState, settings: PaperSettings, nowMs: Long, fetch: (String) -> List<Candle>): RunSummary {
        require(settings.symbols.isNotEmpty()) { "No symbols selected" }
        val strategy = StrategyCatalog.defaultStrategy(settings.strategy)

        val data = LinkedHashMap<String, List<Candle>>()
        for (symbol in settings.symbols) {
            val closed = YahooRequest.closedOnly(fetch(symbol), settings.interval, nowMs)
            if (closed.isEmpty()) throw IllegalStateException("No closed candles returned for $symbol")
            data[symbol] = closed
        }

        return PaperRunner.process(
            state = state,
            candlesBySymbol = data,
            specs = specsFor(data),
            strategy = strategy,
            config = BacktestConfig(spreadPips = settings.spreadPips, slippagePips = settings.slippagePips),
            limits = settings.limits
        )
    }
}
