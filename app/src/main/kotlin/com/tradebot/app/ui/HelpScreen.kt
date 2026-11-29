package com.tradebot.app.ui

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** How the app works, answers to the questions people ask, and a glossary. */
class HelpScreen(private val activity: Activity) : Screen {

    override val title = "Help"
    override val subtitle = "How it all works, in plain words"

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)

    override val view: View get() = scroll

    private val steps = listOf(
        "It looks at the prices." to "Every hour (or day) the bot downloads the newest prices for the pairs you chose.",
        "It applies its rules." to "It checks the bar that just finished against the strategy you picked. Most of the time the rules say \"do nothing\".",
        "It opens a practice trade." to "When a rule fires, it opens a trade with fake money. Each trade has a safety exit (where it gives up) and a profit goal (where it takes its win). The size is chosen so a loss costs about 1% of the balance.",
        "The trade ends." to "When the price reaches the safety exit or the profit goal, the trade closes and your practice balance changes.",
        "Safety limits can pause everything." to "If losses pile up past your limits, the bot stops opening trades until you reset the account."
    )

    private val questions = listOf(
        "Why are there no trades?" to
            "The bot is picky on purpose. It only trades when its rules see a setup, and on hourly bars that can mean days between trades. " +
            "No trades is normal. Use the Test tab to see how often a strategy trades on past prices.",
        "Why does nothing happen at the weekend?" to
            "The forex market closes on Friday evening and reopens on Sunday night (around 01:00 Monday in Nairobi). " +
            "No new prices arrive in between, so there is nothing to act on.",
        "Is my real money at risk?" to
            "No. The practice account uses fake money and this app cannot place real orders.",
        "Where do the prices come from?" to
            "From a free public price source. They are indicative prices, close to but not exactly what a broker shows, " +
            "so real trading would differ a little, mostly in costs.",
        "How long until I know if a strategy works?" to
            "At least 100 closed trades, and then some more checking. At a few trades a week that is months. " +
            "That is why the Test tab exists: it replays years of past prices in a minute or two. It is only a guide, because the past is not the future.",
        "Why does it say \"no proven edge\"?" to
            "An edge means a strategy makes money after costs for reasons that are not luck. Earlier tests of the three built-in strategies on years of data " +
            "did not find one. Saying so honestly is better than showing flattering numbers.",
        "What does the coloured ribbon at the top mean?" to
            "Green: the bot is watching the market. Amber: the market is closed. Red: a safety limit stopped the account. Grey: not started yet. Tap it to see.",
        "When can it trade for real?" to
            "Three things must happen first. 1) A strategy must show a real edge on practice trades and on prices it was never tuned on. " +
            "2) A safe connection to your broker must exist. Exness accounts are normally traded through MetaTrader, and a direct order connection for an app like this is not something we have confirmed is available, so that needs to be researched. " +
            "3) Every live session needs your approval, with the safety limits switched on."
    )

    private val words = listOf(
        "Practice trading (paper trading)" to "Trading with fake money on real prices to see what would have happened. No risk.",
        "Back-test / test on past prices" to "Running a strategy over old prices to see how it would have done.",
        "Strict test (walk-forward)" to "The bot picks its settings using older prices, then is graded only on newer prices it has not seen. This stops it from just memorising the past.",
        "Replay" to "Feeding the practice account a stretch of past bars one by one, just like live use, to see weeks of trading in seconds.",
        "Pair" to "Two currencies traded against each other. EUR/USD is the price of one euro in US dollars.",
        "Bar (candle)" to "One slice of time, such as one hour, summarised as the open, highest, lowest and closing price.",
        "Pip" to "The smallest usual price step: 0.0001 for most pairs, 0.01 for pairs with the Japanese yen.",
        "Spread" to "The small gap between the buy price and the sell price. It is the broker's fee, paid on every trade.",
        "Slippage" to "Getting filled at a slightly worse price than expected, usually in fast markets.",
        "Safety exit (stop loss)" to "The price where a losing trade is closed automatically, so one trade cannot do too much damage.",
        "Profit goal (take profit)" to "The price where a winning trade is closed automatically to take the gain.",
        "Risk unit (R)" to "The amount a trade was prepared to lose. A result of +2.0 means it won twice that amount, and -1.0 means it lost it. \"Average trade\" is measured this way.",
        "Winners" to "The share of closed trades that made money. A strategy can win less than half its trades and still be profitable if its wins are bigger than its losses.",
        "Safety stop (drawdown limit)" to "If the balance falls this far from its best level, the bot stops opening trades until you reset it.",
        "Edge" to "A real, repeatable advantage that makes money after costs. Most simple strategies do not have one."
    )

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(24))
        scroll.addView(column)

        val how = activity.pageCard()
        how.addView(activity.heading("What the bot does"))
        steps.forEachIndexed { i, (head, body) ->
            how.addView(activity.label("${i + 1}. $head", 15f, true))
            how.addView(activity.caption(body))
            how.addView(activity.spacer(8))
        }
        column.addView(how)

        val tabs = activity.card()
        tabs.addView(activity.heading("The screens"))
        tabs.addView(activity.label("Home", 15f, true))
        tabs.addView(activity.caption("What is happening right now, what to do next, and whether the strategy is any good so far."))
        tabs.addView(activity.spacer(6))
        tabs.addView(activity.label("Practice", 15f, true))
        tabs.addView(activity.caption("Your fake-money account: balance chart, open trades and every closed trade."))
        tabs.addView(activity.spacer(6))
        tabs.addView(activity.label("Test", 15f, true))
        tabs.addView(activity.caption("Try a strategy on years of past prices, or replay recent history as practice trading."))
        tabs.addView(activity.spacer(6))
        tabs.addView(activity.label("Settings", 15f, true))
        tabs.addView(activity.caption("Pairs, strategy, costs, safety limits, automatic checking and reset."))
        column.addView(tabs)

        val faq = activity.card()
        faq.addView(activity.heading("Questions people ask"))
        for ((q, a) in questions) faq.addView(activity.collapsible(q, activity.caption(a, Palette.text)))
        column.addView(faq)

        val glossary = activity.card()
        glossary.addView(activity.heading("Words explained"))
        for ((w, m) in words) glossary.addView(activity.collapsible(w, activity.caption(m, Palette.text)))
        column.addView(glossary)

        column.addView(activity.caption("TradeBot is a learning and research tool. It is not financial advice, and past results do not predict future ones."))
    }

    override fun onShow() {}
}
