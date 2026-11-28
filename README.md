# TradeBot

Android forex bot: analysis, backtesting, paper trading, and (with explicit permission) live trading.

## Status

Batch 1 of the plan: a pure-Kotlin core module with no Android dependencies, so it is fast to test.

- `core/model` : candles, signals, trades
- `core/indicators` : EMA, ATR, RSI, ADX (all causal, no look-ahead)
- `core/strategy` : Strategy interface + TrendPullback swing strategy (H1 to H4)
- `core/risk` : risk-based position sizing with a leverage cap
- `core/backtest` : pessimistic bar backtester + statistics
- `core/data` : CSV candle loader

## Roadmap

1. Core engine (this batch)
2. Walk-forward validation + parameter search with out-of-sample checks
3. Broker adapter interface + OANDA practice adapter, candle download and local storage
4. Paper-trading engine (same code path as live)
5. Android app: charts, settings, foreground service
6. Live trading gate: kill switch, daily loss limit, explicit per-session approval

## How to test

Push to GitHub. The CI workflow builds and runs all tests on every push (see the Actions tab).
Locally, with JDK 17 and Gradle 8.10+ installed: run `gradle :core:test`.

## Backtest assumptions (deliberately pessimistic)

- Signal at the close of bar i, fill at the open of bar i+1
- Spread charged on entry and exit, plus slippage on market orders and stops
- If stop and target are both touched in one bar, the stop is assumed to hit first
- Gaps through the stop fill at the gap open
- One position per instrument

## Warning

A good backtest is not a promise of future profit. Always validate out-of-sample, paper trade first,
and never risk money you cannot afford to lose.
