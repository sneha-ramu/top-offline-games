package com.topgames.core.games

/** What trick games such as Spades and Hearts share: aces high, follow suit, who takes a trick, and what everybody has seen. */
object ParlourTricks {
    /** Ace counts above the king. */
    fun high(c: Card) = if (c.rank == 1) 14 else c.rank

    /** Index (0 to 3, in play order) of the card that takes the trick: the highest trump, else the highest of the suit led. */
    fun taker(cards: List<Card>, trump: Int = -1): Int {
        val led = cards[0].suit; var best = 0
        for (i in 1 until cards.size) { val c = cards[i]; val b = cards[best]
            val beats = if (c.suit == b.suit) high(c) > high(b) else c.suit == trump && b.suit != trump || c.suit == led && b.suit != led && b.suit != trump
            if (beats) best = i }
        return best
    }

    /** Cards that may follow [led] (null when leading). */
    fun follow(hand: List<Card>, led: Int?): List<Card> = if (led == null) hand else hand.filter { it.suit == led }.ifEmpty { hand }

    /** Suits each seat has shown it has none of, read from the order of play ([seats] and [cards] side by side, four to a trick). */
    fun voids(seats: List<Int>, cards: List<Card>, players: Int = 4): List<Set<Int>> {
        val out = List(players) { HashSet<Int>() }
        for (i in cards.indices) { val start = i - i % 4; if (i == start) continue; val led = cards[start].suit; if (cards[i].suit != led) out[seats[i]] += led }
        return out
    }

    /** The highest card of [suit] nobody has played yet, outside [mine]; null when [mine] holds the top. */
    fun topLeft(suit: Int, played: Collection<Card>, mine: List<Card>): Int {
        val gone = played.filter { it.suit == suit }.map { high(it) }.toSet() + mine.filter { it.suit == suit }.map { high(it) }
        return (14 downTo 2).firstOrNull { it !in gone } ?: 0
    }
}
