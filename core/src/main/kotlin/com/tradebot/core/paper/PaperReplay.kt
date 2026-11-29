package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.Candle
import com.tradebot.core.validation.StrategyCatalog

data class ReplayResult(val state: PaperState, val barsReplayed: Int)

/**
 * Rehearses the paper engine on past data: the account "starts" [replayBars] bars before the end of the
 * history and is then fed every later bar in time order, exactly like live use would have done.
 *
 * It uses the same code path as a live update, so it tests the machinery (fills, costs, risk limits, state)
 * on real history in seconds instead of weeks. It is NOT evidence that a strategy works.
 * Each symbol replays its own last [replayBars] bars.
 */
object PaperReplay {

    fun run(
        candlesBySymbol: Map<String, List<Candle>>,
        settings: PaperSettings,
        startEquity: Double,
        replayBars: Int
    ): ReplayResult {
        require(replayBars > 0) { "replayBars must be positive" }
        require(settings.symbols.isNotEmpty()) { "No symbols selected" }
        val strategy = StrategyCatalog.defaultStrategy(settings.strategy)

        val state = PaperState(startEquity)
        val data = LinkedHashMap<String, List<Candle>>()
        for (symbol in settings.symbols) {
            val candles = candlesBySymbol[symbol]
            if (candles == null || candles.isEmpty()) throw IllegalArgumentException("No candles for $symbol")
            val start = candles.size - replayBars
            val needed = maxOf(1, strategy.warmupBars) + replayBars
            require(start >= maxOf(1, strategy.warmupBars)) {
                "$symbol has ${candles.size} bars; replaying $replayBars bars needs at least $needed. Use fewer replay bars."
            }
            data[symbol] = candles
            state.lastBarTime[symbol] = candles[start - 1].time
            state.lastPrice[symbol] = candles[start - 1].close
        }

        val summary = PaperRunner.process(
            state = state,
            candlesBySymbol = data,
            specs = PaperSession.specsFor(data),
            strategy = strategy,
            config = BacktestConfig(spreadPips = settings.spreadPips, slippagePips = settings.slippagePips),
            limits = settings.limits
        )
        return ReplayResult(state, summary.barsProcessed)
    }
}
