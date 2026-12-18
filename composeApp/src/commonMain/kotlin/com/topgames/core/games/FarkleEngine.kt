package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Just enough to step back to before a person banked. */
@Serializable
data class FarkleBack(val totals: List<Int>, val turn: Int, val dice: List<Int>, val aside: List<Boolean>, val chosen: List<Boolean>, val pot: Int, val seed: Int, val throws: Int, val lastFrom: Int)

/**
 * Farkle with six dice, first to [Farkle.GOAL]. Throw, set aside at least one scoring die, then throw the rest or bank.
 * Setting aside all six gives hot dice: all six again. A throw with nothing that scores is a farkle and the turn's points are lost.
 * When someone reaches the goal, everyone else has one last turn.
 */
@Serializable
data class FarkleState(
    val level: Int,
    /** Per seat: 1 a person, 2 the computer. */
    val seats: List<Int> = listOf(1, 2),
    val totals: List<Int> = List(seats.size) { 0 },
    val turn: Int = 0,
    /** The six dice; 0 before the first throw of a turn. */
    val dice: List<Int> = List(6) { 0 },
    /** Dice set aside earlier this turn. */
    val aside: List<Boolean> = List(6) { false },
    /** Dice picked from the latest throw. */
    val chosen: List<Boolean> = List(6) { false },
    /** Points gathered this turn, not counting [chosen]. */
    val pot: Int = 0,
    /** True right after a throw that scored nothing; the turn then passes. */
    val farkled: Boolean = false,
    /** The seat that first reached the goal, or -1. */
    val lastFrom: Int = -1,
    val over: Boolean = false,
    val seed: Int = 1,
    val throws: Int = 0,
    val helps: Int = 0,
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false,
    val tally: Tally = Tally(),
    val back: FarkleBack? = null
) {
    val players get() = seats.size
    val person get() = seats[turn] == 1
    val thrown get() = dice[0] != 0
}

object Farkle {
    const val GOAL = 10_000

    /** What a set of faces is worth if every die in it scores; -1 if any die would be wasted, 0 for none. */
    fun worth(faces: List<Int>): Int {
        if (faces.isEmpty()) return 0
        val c = IntArray(7); for (f in faces) c[f]++
        if (faces.size == 6) {
            if ((1..6).all { c[it] == 1 }) return 1500
            if ((1..6).count { c[it] == 2 } == 3 || ((1..6).any { c[it] == 4 } && (1..6).any { c[it] == 2 })) return maxOf(1500, plain(c))
        }
        return plain(c)
    }
    private fun plain(c0: IntArray): Int {
        val c = c0.copyOf(); var s = 0
        for (f in 1..6) if (c[f] >= 3) { val base = if (f == 1) 1000 else f * 100; s += base * (1 shl (c[f] - 3)); c[f] = 0 }
        s += c[1] * 100 + c[5] * 50; c[1] = 0; c[5] = 0
        return if ((1..6).any { c[it] > 0 }) -1 else s
    }
    /** The best a throw could give if everything that scores were taken; 0 means a farkle. */
    fun best(faces: List<Int>): Int { var top = 0; val n = faces.size; for (mask in 1 until (1 shl n)) { val v = worth((0 until n).filter { mask shr it and 1 == 1 }.map { faces[it] }); if (v > top) top = v }; return top }
    fun scores(faces: List<Int>) = faces.any { it == 1 || it == 5 } || faces.groupingBy { it }.eachCount().values.any { it >= 3 } || (faces.size == 6 && worth(faces) > 0)

    fun free(s: FarkleState) = (0..5).filter { !s.aside[it] }
    fun chosenFaces(s: FarkleState) = (0..5).filter { s.chosen[it] }.map { s.dice[it] }
    /** Points of the dice picked now, -1 if the pick holds a die that does not score. */
    fun picked(s: FarkleState) = worth(chosenFaces(s))

    fun canRoll(s: FarkleState) = !s.over && !s.farkled && (!s.thrown || picked(s) > 0)
    fun canBank(s: FarkleState) = !s.over && !s.farkled && s.thrown && picked(s) > 0
    fun canChoose(s: FarkleState, i: Int) = !s.over && !s.farkled && s.thrown && !s.aside[i]
    fun choose(s: FarkleState, i: Int, on: Boolean = !s.chosen[i]) = if (!canChoose(s, i)) s else s.copy(chosen = s.chosen.mapIndexed { k, v -> if (k == i) on else v })
    fun chooseAll(s: FarkleState, pick: List<Boolean>) = if (s.over || s.farkled || !s.thrown) s else s.copy(chosen = List(6) { pick[it] && !s.aside[it] })

    /** Throws the free dice (all six at the start of a turn or after hot dice), banking the picked ones into the pot first. */
    fun roll(s: FarkleState): FarkleState {
        if (!canRoll(s)) return s
        var aside = s.aside; var pot = s.pot
        if (s.thrown) { pot += picked(s); aside = List(6) { s.aside[it] || s.chosen[it] }; if (aside.all { it }) aside = List(6) { false } }
        var seed = s.seed; val dice = s.dice.toMutableList()
        for (i in 0..5) if (!aside[i]) { val r = FairDice.roll(seed); dice[i] = r.face; seed = r.next }
        val freeFaces = (0..5).filter { !aside[it] }.map { dice[it] }
        val farkled = !scores(freeFaces)
        return s.copy(dice = dice, aside = aside, chosen = List(6) { false }, pot = pot, farkled = farkled, seed = seed, throws = s.throws + 1, back = if (s.person) null else s.back)
    }
    /** Adds the pot and the picked dice to the seat's total and passes the dice on. */
    fun bank(s: FarkleState): FarkleState {
        if (!canBank(s)) return s
        val back = if (s.person) FarkleBack(s.totals, s.turn, s.dice, s.aside, s.chosen, s.pot, s.seed, s.throws, s.lastFrom) else s.back
        val totals = s.totals.mapIndexed { k, v -> if (k == s.turn) v + s.pot + picked(s) else v }
        return pass(s.copy(totals = totals, back = back))
    }
    /** After a farkle (or a bank): the next seat's turn, or the end once the last round is done. */
    fun pass(s: FarkleState): FarkleState {
        if (s.over) return s
        var lastFrom = s.lastFrom; if (lastFrom < 0 && s.totals[s.turn] >= GOAL) lastFrom = s.turn
        val next = (s.turn + 1) % s.players
        val done = lastFrom >= 0 && next == lastFrom
        return s.copy(turn = if (done) s.turn else next, dice = List(6) { 0 }, aside = List(6) { false }, chosen = List(6) { false }, pot = 0, farkled = false, lastFrom = lastFrom, over = done)
    }
    fun canUndo(s: FarkleState) = s.back != null && !s.over
    fun undo(s: FarkleState): FarkleState { val b = s.back ?: return s; return s.copy(totals = b.totals, turn = b.turn, dice = b.dice, aside = b.aside, chosen = b.chosen, pot = b.pot, seed = b.seed, throws = b.throws, lastFrom = b.lastFrom, farkled = false, over = false, back = null, helps = s.helps + 1) }
    /** The winning seat, or -1 for a tie at the top. */
    fun winner(s: FarkleState): Int { val top = s.totals.max(); return if (s.totals.count { it == top } > 1) -1 else s.totals.indexOf(top) }

    fun new(level: Int, seed: Int, seats: List<Int> = listOf(1, 2), endless: Boolean = false, friend: Boolean = false, strength: Int = level, tally: Tally = Tally()) =
        FarkleState(level, seats, seed = seed, endless = endless, friend = friend, strength = strength, tally = tally)
    fun next(s: FarkleState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.seats, s.endless, s.friend, when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }, s.tally)
    fun stars(s: FarkleState): Int { val gap = s.totals[0] - (s.totals.drop(1).maxOrNull() ?: 0); return when { s.helps == 0 && gap >= 2000 -> 3; s.helps <= 2 && gap >= 500 -> 2; else -> 1 } }

    // ==================== THE COMPUTER ====================

    sealed class Move { data class Pick(val chosen: List<Boolean>) : Move(); object Roll : Move(); object Bank : Move() }
    /** How the computer plays at each strength: a beginner who banks crumbs or chases a thousand, up to one who weighs every throw. */
    enum class Style(val words: String) { WILD("Wild"), CAREFUL("Careful"), STEADY("Steady"), SHARP("Sharp"), WISE("Wise") }
    fun style(strength: Int): Style = when { strength <= 2 -> Style.WILD; strength <= 4 -> Style.CAREFUL; strength <= 7 -> Style.STEADY; strength <= 11 -> Style.SHARP; else -> Style.WISE }
    /** The share of the best bank point a style banks at, and how often it picks dice the wise way. */
    private fun nerve(st: Style) = when (st) { Style.WILD -> 0f; Style.CAREFUL -> .45f; Style.STEADY -> .6f; Style.SHARP -> .72f; Style.WISE -> 1f }
    private fun craft(st: Style) = when (st) { Style.WILD, Style.CAREFUL -> 0f; Style.STEADY -> .3f; Style.SHARP -> .55f; Style.WISE -> 1f }

    /** Every way to pick scoring dice from a throw: the dice taken and their points. */
    fun picks(faces: List<Int>, free: List<Int>): List<Pair<List<Int>, Int>> {
        val out = ArrayList<Pair<List<Int>, Int>>(); val n = free.size
        for (mask in 1 until (1 shl n)) { val idx = (0 until n).filter { mask shr it and 1 == 1 }.map { free[it] }; val v = worth(idx.map { faces[it] }); if (v > 0) out += idx to v }
        return out
    }

    /**
     * The best points a turn can still bank, starting with [pot] and [n] dice to throw, played as well as possible: V(pot, n).
     * Kept in steps of 50 up to a cap; above it the turn just banks.
     */
    private object Table {
        const val CAP = 4000
        val v = Array(CAP / 50 + 1) { FloatArray(7) }
        /** Throws of n dice as sorted faces with how likely each is. */
        val throws: List<List<Pair<List<Int>, Float>>> = (0..6).map { n -> if (n == 0) emptyList() else { val m = HashMap<List<Int>, Int>(); fun go(k: Int, cur: MutableList<Int>) { if (k == n) { val key = cur.sorted(); m[key] = (m[key] ?: 0) + 1; return }; for (f in 1..6) { cur += f; go(k + 1, cur); cur.removeAt(cur.size - 1) } }; go(0, ArrayList()); var all = 1; repeat(n) { all *= 6 }; m.map { (k, c) -> k to c.toFloat() / all } } }
        val options: List<List<List<Pair<Int, Int>>>> = throws.map { list -> list.map { (faces, _) -> picks(faces, faces.indices.toList()).map { (idx, pts) -> idx.size to pts }.distinct() } }
        fun at(pot: Int, n: Int): Float = if (pot >= CAP) pot.toFloat() else v[pot / 50][n]
        init {
            for (p in CAP / 50 downTo 0) for (n in 1..6) {
                val pot = p * 50; var e = 0f
                for ((k, pair) in throws[n].withIndex()) { val (_, prob) = pair; var best = 0f
                    for ((used, pts) in options[n][k]) { val left = if (used == n) 6 else n - used; val np = pot + pts; val keep = if (np >= CAP) np.toFloat() else maxOf(np.toFloat(), at(np, left)); if (keep > best) best = keep }
                    e += prob * best }
                v[p][n] = maxOf(pot.toFloat(), e)
            }
        }
    }
    /** Whether rolling on beats banking, by the table. */
    private fun wiseRoll(pot: Int, n: Int) = pot < Table.CAP && Table.at(pot, n) > pot + .5f
    /** The smallest pot worth banking with n dice left, by the table. */
    private val bestBank: IntArray by lazy { IntArray(7) { n -> if (n == 0) 0 else (0..Table.CAP step 50).firstOrNull { !wiseRoll(it, n) } ?: Table.CAP } }

    fun think(s: FarkleState, strength: Int = s.strength): Move {
        if (!s.thrown) return Move.Roll
        val seat = s.turn; val st = style(strength); val rng = Random(s.seed * 131 + s.throws * 7 + seat)
        val free = free(s); val faces = s.dice
        val options = picks(faces, free)
        val mine = s.totals[seat]; val leader = s.totals.filterIndexed { k, _ -> k != seat }.maxOrNull() ?: 0
        val lastTurn = s.lastFrom >= 0
        // A wild beginner either banks crumbs or chases a thousand, changing its mind as the game goes.
        val chase = (seat + mine / 1000) % 2 == 1
        fun goOn(pot: Int, left: Int): Boolean {
            if (lastTurn && mine + pot <= leader) return true
            if (mine + pot >= GOAL && !lastTurn) return false
            if (left == 6) return true
            val behind = leader >= GOAL - 1500 && mine + pot < leader
            return when (st) {
                Style.WILD -> if (chase) pot < 1000 else pot < 200
                Style.WISE -> wiseRoll(pot, left) || (behind && pot < 1500)
                else -> pot < bestBank[left] * nerve(st) || (strength >= 8 && behind && mine + pot < leader - 1000 && pot < 1500)
            }
        }
        val wise = rng.nextFloat() < craft(st)
        val choice = when {
            wise -> options.maxByOrNull { (idx, pts) -> val left = if (idx.size == free.size) 6 else free.size - idx.size; val pot = s.pot + pts; if (goOn(pot, left)) Table.at(pot, left) else pot.toFloat() }
            st == Style.WILD || st == Style.CAREFUL -> options.maxByOrNull { (_, pts) -> pts }
            else -> options.maxByOrNull { (idx, pts) -> pts - idx.size * 45 + (if (idx.size == free.size) 400 else 0) }
        } ?: return Move.Bank
        val want = List(6) { it in choice.first }
        if (want != s.chosen) return Move.Pick(want)
        val left = if (choice.first.size == free.size) 6 else free.size - choice.first.size
        return if (goOn(s.pot + choice.second, left)) Move.Roll else Move.Bank
    }
    fun hint(s: FarkleState) = think(s, 20)
}
