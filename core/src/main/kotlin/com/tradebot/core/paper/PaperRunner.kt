package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.strategy.Strategy
import java.time.Instant

data class RunSummary(val barsProcessed: Int, val newTrades: Int, val initialisedSymbols: List<String>)

/**
 * Brings a [PaperState] up to date from freshly downloaded candles.
 *
 * - The first time a symbol is seen it is only INITIALISED (its latest bar is recorded) and no historical
 *   bar is traded. Paper trading starts with the next closed bar.
 * - Afterwards only bars newer than the last processed one are used, merged across symbols in time order.
 * - Running it twice with the same data does nothing the second time.
 *
 * [candlesBySymbol] must contain CLOSED candles only, oldest first.
 */
object PaperRunner {

    private class NewBar(val time: Long, val symbol: String, val index: Int)

    fun process(
        state: PaperState,
        candlesBySymbol: Map<String, List<Candle>>,
        specs: Map<String, InstrumentSpec>,
        strategy: Strategy,
        config: BacktestConfig,
        limits: RiskLimits,
        windowBars: Int = 1500
    ): RunSummary {
        require(windowBars > strategy.warmupBars) { "windowBars must exceed the strategy warm-up of ${strategy.warmupBars}" }
        val account = PaperAccount(state, specs, config, limits)
        val tradesBefore = state.trades.size
        val initialised = ArrayList<String>()
        val work = ArrayList<NewBar>()

        for ((symbol, candles) in candlesBySymbol) {
            if (candles.isEmpty()) continue
            val last = state.lastBarTime[symbol]
            if (last == null) {
                val latest = candles.last()
                state.lastBarTime[symbol] = latest.time
                state.lastPrice[symbol] = latest.close
                state.events.add("${Instant.ofEpochMilli(latest.time)} $symbol initialised, paper trading starts with the next closed bar")
                initialised.add(symbol)
                continue
            }
            for (i in candles.indices) {
                if (candles[i].time > last) work.add(NewBar(candles[i].time, symbol, i))
            }
        }

        work.sortWith(compareBy<NewBar> { it.time }.thenBy { it.symbol })
        for (w in work) {
            val candles = candlesBySymbol.getValue(w.symbol)
            val history = candles.subList(maxOf(0, w.index + 1 - windowBars), w.index + 1)
            account.onBar(w.symbol, strategy, history)
        }
        while (state.events.size > 300) state.events.removeAt(0)

        return RunSummary(work.size, state.trades.size - tradesBefore, initialised)
    }
}
