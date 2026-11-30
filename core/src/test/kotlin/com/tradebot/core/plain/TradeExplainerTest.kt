package com.tradebot.core.plain

import com.tradebot.core.model.Side
import com.tradebot.core.paper.PaperPosition
import com.tradebot.core.paper.PaperState
import com.tradebot.core.paper.PendingOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TradeExplainerTest {

    private val long = PaperPosition(Side.LONG, 0L, 1.1000, 10_000.0, 1.0900, 1.1200, 0.01, 0)
    private val jpyShort = PaperPosition(Side.SHORT, 0L, 150.0, 1_000.0, 151.0, 148.0, 1.0, 0)

    @Test
    fun lossAndGainAreInDollars() {
        assertEquals(100.0, TradeExplainer.lossAtStop("EURUSD", long), 1e-9)
        assertEquals(200.0, TradeExplainer.gainAtGoal("EURUSD", long), 1e-9)
        assertEquals(1_000.0 / 151.0, TradeExplainer.lossAtStop("USDJPY", jpyShort), 1e-9)
        assertEquals(2_000.0 / 148.0, TradeExplainer.gainAtGoal("USDJPY", jpyShort), 1e-9)
    }

    @Test
    fun tradeSentenceNamesTheBetAndTheMoney() {
        val text = TradeExplainer.tradeSentence("EURUSD", long, 1.1010)
        assertTrue(text.startsWith("EUR/USD: the bot is betting the price will rise."))
        assertTrue(text.contains("rises to 1.12000 (the profit goal), you gain about \$200"))
        assertTrue(text.contains("falls to 1.09000 (the safety exit), you lose about \$100"))
        assertTrue(text.endsWith("Right now you are about \$10 ahead."))

        val short = TradeExplainer.tradeSentence("USDJPY", jpyShort, 151.5)
        assertTrue(short.contains("will fall"))
        assertTrue(short.contains("behind"))
        assertTrue(TradeExplainer.tradeSentence("EURUSD", long, null).endsWith("(the safety exit), you lose about \$100."))
        assertTrue(TradeExplainer.tradeSentence("EURUSD", long, 1.1000).endsWith("Right now you are about even."))
    }

    @Test
    fun emptyAccountIsExplained() {
        val state = PaperState(10_000.0)
        val lines = TradeExplainer.nowSummary(state, listOf("EURUSD", "USDJPY"), true, "hour")
        assertTrue(lines.first().startsWith("The bot has no trades open."))
        assertTrue(lines.any { it == "Watching, with no trade: EUR/USD, USD/JPY." })
        assertTrue(lines.any { it.startsWith("Your balance is \$10,000.") })
        assertFalse(lines.any { it.contains("market is closed") })
    }

    @Test
    fun openTradesAreSummarisedAndTotalled() {
        val state = PaperState(10_000.0)
        state.positions["EURUSD"] = long
        state.positions["USDJPY"] = jpyShort
        state.lastPrice["EURUSD"] = 1.1010
        state.lastPrice["USDJPY"] = 150.0
        state.pending["GBPUSD"] = PendingOrder(Side.LONG, 0.004, 0.008)
        val lines = TradeExplainer.nowSummary(state, listOf("EURUSD", "USDJPY", "GBPUSD", "AUDUSD"), false, "hour")
        assertTrue(lines[0].contains("2 practice trades open"))
        assertTrue(lines.any { it.startsWith("Together:") && it.contains("lose about \$107") })
        assertTrue(lines.any { it == "Decided and waiting to start at the next hour: GBP/USD (buy)." })
        assertTrue(lines.any { it == "Watching, with no trade: AUD/USD." })
        assertTrue(lines.last().contains("market is closed"))
    }

    @Test
    fun pluralAndMoneyFormatting() {
        assertEquals("1 hour", TradeExplainer.plural(1, "hour"))
        assertEquals("3 hours", TradeExplainer.plural(3, "hour"))
        assertEquals("\$1,235", TradeExplainer.dollars(-1234.6))
        assertEquals("150.000", TradeExplainer.price("USDJPY", 150.0))
    }
}
