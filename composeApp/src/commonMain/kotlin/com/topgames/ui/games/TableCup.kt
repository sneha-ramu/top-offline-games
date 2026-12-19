package com.topgames.ui.games

/** Three consecutive level wins lift a cup. A loss retries the same round, including after restart.
 * Deriving the bracket from cleared levels avoids awarding a second cup on resume. */
internal class TableCup(level: Int) {
    val series = (level.coerceAtLeast(1) - 1) / 3 + 1
    val round = (level.coerceAtLeast(1) - 1) % 3
    val stage = listOf("Quarter-final", "Semi-final", "Final")[round]
    val title = "Cup $series  ·  $stage"
    val bonus = if (round == 2) 150 else 0
    fun win() = when (round) {
        0 -> "Through to the semi-final!"
        1 -> "Through to the final!"
        else -> "Cup $series won!"
    }
}
