package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class ThreeCardPhase { BET, DECIDE, PAID }

/**
 * Three Card Poker against the dealer, one fresh pack a hand. You put up an ante (and if you like a pair plus bet), see three cards,
 * then play (a second bet as large as the ante) or fold. The dealer needs queen high or better to qualify.
 * Everything a hand pays is settled in the state the moment it is decided; the screen only shows it.
 */
@Serializable
data class ThreeCardState(
    val level: Int, val endless: Boolean = false, val seed: Long, val round: Int = 0,
    val chips: Int = ChanceBank.START, val chip: Int = 25, val ante: Int = 0, val pair: Int = 0, val lastAnte: Int = 0, val lastPair: Int = 0,
    val phase: ThreeCardPhase = ThreeCardPhase.BET, val you: List<Card> = emptyList(), val dealer: List<Card> = emptyList(),
    val played: Boolean = false, val folded: Boolean = false, val qualifies: Boolean = false, val result: Int = 0,
    val anteBack: Int = 0, val playBack: Int = 0, val bonusBack: Int = 0, val pairBack: Int = 0, val won: Int = 0, val staked: Int = 0,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0, val hints: Int = 0, val history: List<Int> = emptyList()
)

object ThreeCard {
    const val HIGH = 0; const val PAIR = 1; const val FLUSH = 2; const val STRAIGHT = 3; const val TRIPS = 4; const val STRAIGHT_FLUSH = 5
    val Kinds = listOf("High card", "Pair", "Flush", "Straight", "Three of a kind", "Straight flush")
    val Chips = listOf(5, 25, 100, 500)
    /** Pair plus pays this many to one, by the kind of your hand. */
    val PairPlus = listOf(0, 1, 4, 6, 30, 40)
    /** The ante bonus, paid whenever you play, whatever the dealer holds. */
    val AnteBonus = listOf(0, 0, 0, 1, 4, 5)

    fun goal(level: Int) = ChanceBank.goal(level)
    fun new(level: Int, endless: Boolean, seed: Long) = ThreeCardState(level, endless, seed)

    private fun high(c: Card) = if (c.rank == 1) 14 else c.rank
    /** One number per hand of three: better hands are larger. Aces are high, and low only in ace, two, three. */
    fun value(cards: List<Card>): Int {
        require(cards.size == 3)
        val r = cards.map { high(it) }.sortedDescending(); val flush = cards.all { it.suit == cards[0].suit }
        val wheel = r == listOf(14, 3, 2); val run = r[0] - r[1] == 1 && r[1] - r[2] == 1 || wheel
        val top = if (wheel) 3 else r[0]
        return when {
            run && flush -> STRAIGHT_FLUSH shl 20 or (top shl 16)
            r[0] == r[2] -> TRIPS shl 20 or (r[0] shl 16)
            run -> STRAIGHT shl 20 or (top shl 16)
            flush -> FLUSH shl 20 or (r[0] shl 16) or (r[1] shl 12) or (r[2] shl 8)
            r[0] == r[1] -> PAIR shl 20 or (r[0] shl 16) or (r[2] shl 12)
            r[1] == r[2] -> PAIR shl 20 or (r[1] shl 16) or (r[0] shl 12)
            else -> HIGH shl 20 or (r[0] shl 16) or (r[1] shl 12) or (r[2] shl 8)
        }
    }
    fun kind(v: Int) = v ushr 20
    private fun word(r: Int) = listOf("", "", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "jack", "queen", "king", "ace")[r]
    private fun many(r: Int) = listOf("", "", "twos", "threes", "fours", "fives", "sixes", "sevens", "eights", "nines", "tens", "jacks", "queens", "kings", "aces")[r]
    /** Words for a hand, such as "Pair of nines" or "Queen high". */
    fun name(v: Int): String { val r1 = v shr 16 and 15; return when (kind(v)) {
        HIGH -> "${word(r1).replaceFirstChar { it.uppercase() }} high"; PAIR -> "Pair of ${many(r1)}"; FLUSH -> "${word(r1).replaceFirstChar { it.uppercase() }} high flush"
        STRAIGHT -> "Straight to the ${word(r1)}"; TRIPS -> "Three ${many(r1)}"; else -> if (r1 == 14) "Royal straight flush" else "Straight flush" } }

    /** Queen high or better. */
    fun qualifies(dealer: List<Card>) = value(dealer) >= (HIGH shl 20 or (12 shl 16))
    /** The well-known rule for the best play: play queen, six, four or better, fold anything less. */
    val Line = HIGH shl 20 or (12 shl 16) or (6 shl 12) or (4 shl 8)
    fun shouldPlay(you: List<Card>) = value(you) >= Line

    fun chip(s: ThreeCardState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    /** Back to betting after a hand: the cards go, the result is cleared. */
    fun open(s: ThreeCardState) = if (s.phase == ThreeCardPhase.PAID) s.copy(phase = ThreeCardPhase.BET, you = emptyList(), dealer = emptyList(), played = false, folded = false, qualifies = false, result = 0, anteBack = 0, playBack = 0, bonusBack = 0, pairBack = 0, won = 0, staked = 0) else s
    /** Lays the chosen chip on the ante ([pairPlus] false) or the pair plus bet, keeping enough back to play. */
    fun place(s0: ThreeCardState, pairPlus: Boolean): ThreeCardState {
        var s = open(s0); if (s.phase != ThreeCardPhase.BET) return s
        if (s.chips < Chips[0] && s.ante + s.pair == 0) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val room = s.chips - 2 * s.ante - s.pair; val add = Chips.lastOrNull { it <= s.chip && (if (pairPlus) it else 2 * it) <= room } ?: return s
        return if (pairPlus) s.copy(pair = s.pair + add) else s.copy(ante = s.ante + add)
    }
    fun clear(s: ThreeCardState) = open(s).copy(ante = 0, pair = 0)
    fun canRebet(s: ThreeCardState) = s.lastAnte + s.lastPair > 0 && open(s).let { it.ante + it.pair == 0 }
    fun rebet(s0: ThreeCardState): ThreeCardState {
        var s = open(s0); if (!canRebet(s0)) return s
        val need = 2 * s.lastAnte + s.lastPair
        if (s.chips < need && s.chips < Chips[0]) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        return if (s.chips >= need) s.copy(ante = s.lastAnte, pair = s.lastPair) else s
    }
    fun canDeal(s: ThreeCardState) = s.phase == ThreeCardPhase.BET && s.ante + s.pair > 0 && 2 * s.ante + s.pair <= s.chips

    fun deal(s: ThreeCardState): ThreeCardState {
        if (!canDeal(s)) return s
        val pack = Cards.shuffled(Cards.deck(), s.seed * 53 + s.round * 7919L + 11)
        val t = s.copy(round = s.round + 1, chips = s.chips - s.ante - s.pair, you = listOf(pack[0], pack[2], pack[4]), dealer = listOf(pack[1], pack[3], pack[5]), lastAnte = s.ante, lastPair = s.pair, phase = ThreeCardPhase.DECIDE)
        return if (s.ante == 0) settle(t) else t
    }
    fun play(s: ThreeCardState) = if (s.phase != ThreeCardPhase.DECIDE) s else settle(s.copy(chips = s.chips - s.ante, played = true))
    fun fold(s: ThreeCardState) = if (s.phase != ThreeCardPhase.DECIDE) s else settle(s.copy(folded = true))

    private fun settle(s: ThreeCardState): ThreeCardState {
        val mine = value(s.you); val k = kind(mine)
        val pairBack = if (s.pair > 0 && k >= PAIR) s.pair * (1 + PairPlus[k]) else 0
        var anteBack = 0; var playBack = 0; var bonus = 0; var result = -1; val q = qualifies(s.dealer)
        if (s.played) {
            bonus = s.ante * AnteBonus[k]
            val theirs = value(s.dealer)
            when {
                !q -> { anteBack = 2 * s.ante; playBack = s.ante; result = 1 }
                mine > theirs -> { anteBack = 2 * s.ante; playBack = 2 * s.ante; result = 1 }
                mine == theirs -> { anteBack = s.ante; playBack = s.ante; result = 0 }
                else -> result = -1
            }
        } else if (s.ante == 0) result = if (pairBack > 0) 1 else -1
        val staked = s.ante * (if (s.played) 2 else 1) + s.pair; val won = anteBack + playBack + bonus + pairBack
        val chips = s.chips + won; val net = won - staked
        return s.copy(phase = ThreeCardPhase.PAID, qualifies = q, result = result, anteBack = anteBack, playBack = playBack, bonusBack = bonus, pairBack = pairBack, won = won, staked = staked, chips = chips,
            ante = 0, pair = 0, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, net), history = (listOf(if (net > 0) 1 else if (net < 0) -1 else 0) + s.history).take(12))
    }

    fun reached(s: ThreeCardState) = !s.endless && s.phase == ThreeCardPhase.PAID && s.chips >= goal(s.level)
    fun stars(s: ThreeCardState) = ChanceBank.stars(s.loans)

    /** Exactly what pair plus returns for each chip, over every hand of three. */
    val pairPlusReturn: Double by lazy {
        val d = Cards.deck(); var sum = 0.0; var n = 0
        for (a in 0 until 52) for (b in a + 1 until 52) for (c in b + 1 until 52) { val k = kind(value(listOf(d[a], d[b], d[c]))); if (k >= PAIR) sum += 1 + PairPlus[k]; n++ }
        sum / n
    }
}
