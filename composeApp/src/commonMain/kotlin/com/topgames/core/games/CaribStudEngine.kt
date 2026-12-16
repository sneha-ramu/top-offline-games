package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class CaribStudPhase { BET, DECIDE, PAID }

/**
 * Caribbean Stud: five cards each against the dealer, one of the dealer's face up. After the ante you fold or raise (twice the ante).
 * The dealer needs ace and king or better to qualify; a raise then pays by the rank of your hand. One fresh pack a hand.
 * The whole hand is settled in the state the moment you decide.
 */
@Serializable
data class CaribStudState(
    val level: Int, val endless: Boolean = false, val seed: Long, val round: Int = 0,
    val chips: Int = ChanceBank.START, val chip: Int = 25, val ante: Int = 0, val lastAnte: Int = 0,
    val phase: CaribStudPhase = CaribStudPhase.BET, val you: List<Card> = emptyList(), val dealer: List<Card> = emptyList(),
    val raised: Boolean = false, val folded: Boolean = false, val qualifies: Boolean = false, val result: Int = 0,
    val anteBack: Int = 0, val raiseBack: Int = 0, val won: Int = 0, val staked: Int = 0,
    val loans: Int = 0, val best: Int = ChanceBank.START, val biggest: Int = 0, val hints: Int = 0
)

object CaribStud {
    val Chips = listOf(5, 25, 100, 500)
    /** A won raise pays this many to one, by the kind of your hand (PokerHands' order: high card .. royal flush). */
    val Pays = listOf(1, 1, 2, 3, 4, 5, 7, 20, 50, 100)
    /** Ace and king, the least the dealer needs. */
    val Line = (PokerHands.HIGH shl 20) or (14 shl 16) or (13 shl 12)

    fun goal(level: Int) = ChanceBank.goal(level)
    fun new(level: Int, endless: Boolean, seed: Long) = CaribStudState(level, endless, seed)
    fun qualifies(dealer: List<Card>) = PokerHands.value(dealer) >= Line

    fun chip(s: CaribStudState, v: Int) = if (v !in Chips) s else s.copy(chip = v)
    fun open(s: CaribStudState) = if (s.phase == CaribStudPhase.PAID) s.copy(phase = CaribStudPhase.BET, you = emptyList(), dealer = emptyList(), raised = false, folded = false, qualifies = false, result = 0, anteBack = 0, raiseBack = 0, won = 0, staked = 0) else s
    /** Adds the chosen chip to the ante, keeping three times the ante in hand so a raise is always possible. */
    fun place(s0: CaribStudState): CaribStudState {
        var s = open(s0); if (s.phase != CaribStudPhase.BET) return s
        if (s.chips < Chips[0] * 3 && s.ante == 0) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        val room = s.chips - 3 * s.ante; val add = Chips.lastOrNull { it <= s.chip && 3 * it <= room } ?: return s
        return s.copy(ante = s.ante + add)
    }
    fun clear(s: CaribStudState) = open(s).copy(ante = 0)
    fun canRebet(s: CaribStudState) = s.lastAnte > 0 && open(s).ante == 0
    fun rebet(s0: CaribStudState): CaribStudState {
        var s = open(s0); if (!canRebet(s0)) return s
        if (s.chips < 3 * s.lastAnte && s.chips < Chips[0] * 3) s = s.copy(chips = s.chips + ChanceBank.LOAN, loans = s.loans + 1)
        return if (s.chips >= 3 * s.lastAnte) s.copy(ante = s.lastAnte) else s
    }
    fun canDeal(s: CaribStudState) = s.phase == CaribStudPhase.BET && s.ante > 0 && 3 * s.ante <= s.chips

    fun deal(s: CaribStudState): CaribStudState {
        if (!canDeal(s)) return s
        val pack = Cards.shuffled(Cards.deck(), s.seed * 59 + s.round * 7919L + 17)
        return s.copy(round = s.round + 1, chips = s.chips - s.ante, you = (0..4).map { pack[it * 2] }, dealer = (0..4).map { pack[it * 2 + 1] }, lastAnte = s.ante, phase = CaribStudPhase.DECIDE)
    }
    fun raise(s: CaribStudState) = if (s.phase != CaribStudPhase.DECIDE) s else settle(s.copy(chips = s.chips - 2 * s.ante, raised = true))
    fun fold(s: CaribStudState) = if (s.phase != CaribStudPhase.DECIDE) s else settle(s.copy(folded = true))

    private fun settle(s: CaribStudState): CaribStudState {
        val mine = PokerHands.value(s.you); val theirs = PokerHands.value(s.dealer); val q = theirs >= Line; val a = s.ante; val r = 2 * a
        var anteBack = 0; var raiseBack = 0; var result = -1
        if (s.raised) when {
            !q -> { anteBack = 2 * a; raiseBack = r; result = 1 }
            mine > theirs -> { anteBack = 2 * a; raiseBack = r * (1 + Pays[PokerHands.kind(mine)]); result = 1 }
            mine == theirs -> { anteBack = a; raiseBack = r; result = 0 }
        }
        val staked = a + if (s.raised) r else 0; val won = anteBack + raiseBack; val chips = s.chips + won
        return s.copy(phase = CaribStudPhase.PAID, qualifies = q, result = result, anteBack = anteBack, raiseBack = raiseBack, won = won, staked = staked, chips = chips, ante = 0, best = maxOf(s.best, chips), biggest = maxOf(s.biggest, won - staked))
    }

    fun reached(s: CaribStudState) = !s.endless && s.phase == CaribStudPhase.PAID && s.chips >= goal(s.level)
    fun stars(s: CaribStudState) = ChanceBank.stars(s.loans)

    /** A quick rule: raise with a pair or better, and with ace and king when one of your cards pairs the dealer's open card. */
    fun simple(you: List<Card>, up: Card): Boolean {
        val v = PokerHands.value(you); if (PokerHands.kind(v) >= PokerHands.PAIR) return true
        return v >= Line && you.any { it.rank == up.rank }
    }

    /** What you know: your five and the dealer's open card. Goes through every way the dealer's four hidden cards can fall. */
    class Advice(val raise: Boolean, val beat: Int, val noGame: Int, val perAnte: Double)
    fun advice(you: List<Card>, up: Card): Advice {
        val known = (you + up).map { it.id % 52 }.toSet(); val rest = (0 until 52).filter { it !in known }.map { Card(it) }
        val mine = PokerHands.value(you); val pay = 1 + 2.0 * Pays[PokerHands.kind(mine)]; var sum = 0.0; var n = 0; var beat = 0; var none = 0
        val five = MutableList(5) { up }
        for (a in rest.indices) for (b in a + 1 until rest.size) for (c in b + 1 until rest.size) for (d in c + 1 until rest.size) {
            five[1] = rest[a]; five[2] = rest[b]; five[3] = rest[c]; five[4] = rest[d]
            val v = PokerHands.value(five); n++
            sum += when { v < Line -> { none++; beat++; 1.0 }; mine > v -> { beat++; pay }; mine == v -> { beat++; 0.0 }; else -> -3.0 }
        }
        val ev = sum / n; return Advice(ev > -1.0, (beat * 100.0 / n).toInt(), (none * 100.0 / n).toInt(), ev)
    }
}
