package com.tradebot.cli

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.paper.PaperReport
import com.tradebot.core.paper.PaperRunner
import com.tradebot.core.paper.PaperState
import com.tradebot.core.paper.PaperStateCodec
import com.tradebot.core.paper.RiskLimits
import com.tradebot.core.strategy.BreakoutStrategy
import com.tradebot.core.strategy.ReversionStrategy
import com.tradebot.core.strategy.Strategy
import com.tradebot.core.strategy.TrendPullbackStrategy
import java.io.File

object PaperCommand {

    private val HELP = """
        TradeBot paper trading (fake money, nothing is sent to any broker)

        Usage: paper [options]

          --strategy NAME       trend, breakout (default) or reversion, with their DEFAULT settings
          --symbols LIST        comma separated, default EURUSD (example: EURUSD,GBPUSD,USDJPY)
          --interval 1h|1d      bar size, default 1h
          --state FILE          where the account is saved (default ~/tradebot_paper_state.txt)
          --equity AMOUNT       starting equity for a NEW account (default 10000)
          --reset               discard the saved account and start again
          --status              only show the saved account, do not fetch prices
          --spread PIPS         all-in round-trip cost model in pips (default 1.0)
          --slippage PIPS       extra slippage per market order in pips (default 0.2)
          --max-daily-loss PCT  no new entries for the rest of the day past this loss (default 3)
          --max-drawdown PCT    kill switch: halt new entries past this drawdown (default 15)
          --max-open N          maximum open positions plus waiting orders (default 3)

        Run it once per bar (for example every hour). The first run only records the latest bar;
        trading starts with the next closed bar. Running it twice on the same data does nothing.

        IMPORTANT: no strategy here has shown a proven edge. Paper trading with default settings tests
        the machinery, not a money-making system.
    """.trimIndent()

    private fun valueOf(args: List<String>, i: Int, flag: String): String =
        args.getOrNull(i + 1) ?: throw IllegalArgumentException("$flag needs a value")

    private fun strategyFor(name: String): Strategy = when (name) {
        "trend" -> TrendPullbackStrategy()
        "breakout" -> BreakoutStrategy()
        "reversion" -> ReversionStrategy()
        else -> throw IllegalArgumentException("Unknown strategy '$name'. Use trend, breakout or reversion.")
    }

    fun run(args: List<String>) {
        if (args.contains("--help")) {
            println(HELP)
            return
        }

        var strategyName = "breakout"
        var symbols = listOf("EURUSD")
        var interval = "1h"
        var statePath = File(System.getProperty("user.home"), "tradebot_paper_state.txt").path
        var equity = 10_000.0
        var reset = false
        var statusOnly = false
        var spread = 1.0
        var slippage = 0.2
        var maxDailyLoss = 3.0
        var maxDrawdown = 15.0
        var maxOpen = 3

        var i = 0
        while (i < args.size) {
            val a = args[i]
            when (a) {
                "--strategy" -> { strategyName = valueOf(args, i, a); i++ }
                "--symbols" -> { symbols = valueOf(args, i, a).split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }; i++ }
                "--interval" -> { interval = valueOf(args, i, a); i++ }
                "--state" -> { statePath = valueOf(args, i, a); i++ }
                "--equity" -> { equity = valueOf(args, i, a).toDouble(); i++ }
                "--spread" -> { spread = valueOf(args, i, a).toDouble(); i++ }
                "--slippage" -> { slippage = valueOf(args, i, a).toDouble(); i++ }
                "--max-daily-loss" -> { maxDailyLoss = valueOf(args, i, a).toDouble(); i++ }
                "--max-drawdown" -> { maxDrawdown = valueOf(args, i, a).toDouble(); i++ }
                "--max-open" -> { maxOpen = valueOf(args, i, a).toInt(); i++ }
                "--reset" -> reset = true
                "--status" -> statusOnly = true
                else -> throw IllegalArgumentException("Unknown option '$a'. Use paper --help.")
            }
            i++
        }
        require(symbols.isNotEmpty()) { "--symbols needs at least one symbol" }
        require(equity > 0.0) { "--equity must be positive" }

        val stateFile = File(statePath)
        val state: PaperState = if (stateFile.exists() && !reset) {
            PaperStateCodec.decode(stateFile.readText())
        } else {
            if (reset && stateFile.exists()) println("Starting a fresh paper account. The old state file will be replaced.")
            PaperState(equity)
        }

        if (!statusOnly) {
            val strategy = strategyFor(strategyName)
            val now = System.currentTimeMillis()
            val data = LinkedHashMap<String, List<Candle>>()
            for (symbol in symbols) {
                val candles = YahooFeed.fetchClosed(symbol, interval, now)
                if (candles.isEmpty()) throw IllegalStateException("No closed candles returned for $symbol. Nothing was changed.")
                data[symbol] = candles
            }

            // Approximation: for pairs quoted in another currency (USDJPY, USDCAD ...) one quote unit is worth
            // about 1 / price dollars. The rate is fixed for the duration of one run.
            val specs = HashMap<String, InstrumentSpec>()
            for ((symbol, candles) in data) {
                val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
                val rate = if (symbol.startsWith("USD")) 1.0 / candles.last().close else 1.0
                specs[symbol] = InstrumentSpec(symbol, pip, rate)
            }

            val summary = PaperRunner.process(
                state = state,
                candlesBySymbol = data,
                specs = specs,
                strategy = strategy,
                config = BacktestConfig(spreadPips = spread, slippagePips = slippage),
                limits = RiskLimits(maxDailyLoss, maxDrawdown, maxOpen)
            )

            val tmp = File(stateFile.path + ".tmp")
            val text = PaperStateCodec.encode(state)
            tmp.writeText(text)
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(text)
                tmp.delete()
            }

            println("Strategy $strategyName on $interval bars. Processed ${summary.barsProcessed} new bar(s), ${summary.newTrades} trade(s) closed.")
            if (summary.initialisedSymbols.isNotEmpty()) {
                println("Initialised ${summary.initialisedSymbols.joinToString(", ")}: paper trading starts with the next closed bar.")
            }
            println("State saved to ${stateFile.path}")
            println()
        }
        println(PaperReport.format(state))
    }
}
