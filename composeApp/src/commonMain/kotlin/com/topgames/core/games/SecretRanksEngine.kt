package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Secret Ranks: two armies of 40 hidden pieces on a 10 x 10 field with two lakes. Squares 0..99 from the top left.
 * Sun (side 0) sets up on rows 6..9 at the bottom, Moon (side 1) on rows 0..3. Sun moves first.
 * A piece is side * 16 + rank. Ranks 1..10 fight (higher wins, equal both fall), 11 is a trap, 12 the banner.
 * A move is from + 100 * to.
 */
@Serializable
data class SecretState(
    val level: Int,
    /** The field as both armies were set up; the game is these moves played from here. */
    val start: List<Int>,
    val moves: List<Int> = emptyList(),
    /** You play Sun (otherwise Moon). With friends, Sun and Moon pass the phone. */
    val sun: Boolean = true,
    /** False while an army is still being arranged. */
    val ready: Boolean = false,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false,
    /** With friends: Sun has arranged and Moon is arranging. */
    val sunReady: Boolean = false
)

enum class SecretEnd { SUN, MOON, DRAW }

object SecretRank {
    const val SHADOW = 1; const val RUNNER = 2; const val DIGGER = 3; const val DRAGON = 10; const val TRAP = 11; const val BANNER = 12
    val Names = listOf("", "Shadow", "Runner", "Digger", "Archer", "Squire", "Guard", "Lancer", "Knight", "Wizard", "Dragon", "Trap", "Banner")
    val Count = intArrayOf(0, 1, 8, 5, 4, 4, 4, 3, 2, 1, 1, 6, 1)
    /** What each piece is worth to keep. */
    val Worth = intArrayOf(0, 90, 12, 34, 16, 24, 38, 60, 100, 180, 360, 18, 10000)
    fun moves(rank: Int) = rank in 1..10
    /** Who wins when [a] attacks [d]: 1 the attacker, -1 the defender, 0 both fall. */
    fun fight(a: Int, d: Int): Int = when {
        d == BANNER -> 1
        d == TRAP -> if (a == DIGGER) 1 else -1
        a == SHADOW && d == DRAGON -> 1
        a > d -> 1; a < d -> -1; else -> 0
    }
}

/** What happened in one move: [result] 1 the mover won the fight, -1 lost it, 0 both fell, 2 no fight. */
class SecretStep(val from: Int, val to: Int, val mover: Int, val foe: Int, val result: Int)

/** The field after some moves, and what has been seen by both players. */
class SecretField(start: List<Int>) {
    val sq = start.toIntArray()
    /** Pieces both players have seen: they fought, or a runner went more than one square. */
    val shown = BooleanArray(100)
    val moved = BooleanArray(100)
    /** How many of each rank each side has lost; every fight is seen by both. */
    val fallen = Array(2) { IntArray(13) }
    var side = 0; var plies = 0
    val history = ArrayList<Int>()
    var last: SecretStep? = null

    fun rank(s: Int) = sq[s] and 15
    fun owner(s: Int) = if (sq[s] == 0) -1 else sq[s] shr 4

    fun legal(side: Int = this.side): MutableList<Int> {
        val out = ArrayList<Int>(64)
        for (s in 0 until 100) {
            if (owner(s) != side) continue; val k = rank(s); if (!SecretRank.moves(k)) continue
            val r = s / 10; val c = s % 10
            for ((dr, dc) in Dirs) {
                var a = r + dr; var b = c + dc
                while (a in 0..9 && b in 0..9) {
                    val t = a * 10 + b; if (lake(t)) break
                    if (sq[t] == 0) { if (!backAndForth(side, s, t)) out += s + 100 * t } else { if (owner(t) != side && !backAndForth(side, s, t)) out += s + 100 * t; break }
                    if (k != SecretRank.RUNNER) break; a += dr; b += dc
                }
            }
        }
        return out
    }
    /** The two-square rule: one piece may not go back and forth between the same two squares more than three times running. */
    fun backAndForth(side: Int, from: Int, to: Int): Boolean {
        val n = history.size; var i = if ((n - 1) % 2 == side) n - 1 else n - 2
        if (i - 4 < 0) return false
        val late = history[i]; val mid = history[i - 2]; val old = history[i - 4]
        return late == to + 100 * from && mid == from + 100 * to && old == late
    }

    fun make(m: Int): SecretStep {
        val a = m % 100; val b = m / 100; val mover = sq[a]; val foe = sq[b]
        val far = abs(a / 10 - b / 10) + abs(a % 10 - b % 10) > 1
        var result = 2
        if (foe == 0) { sq[b] = mover; shown[b] = shown[a] || far; moved[b] = true }
        else {
            result = SecretRank.fight(mover and 15, foe and 15)
            when (result) {
                1 -> { sq[b] = mover; shown[b] = true; moved[b] = true; fallen[foe shr 4][foe and 15]++ }
                0 -> { sq[b] = 0; shown[b] = false; moved[b] = false; fallen[foe shr 4][foe and 15]++; fallen[mover shr 4][mover and 15]++ }
                else -> { shown[b] = true; fallen[mover shr 4][mover and 15]++ }
            }
        }
        sq[a] = 0; shown[a] = false; moved[a] = false
        history += m; side = side xor 1; plies++
        return SecretStep(a, b, mover, foe, result).also { last = it }
    }

    fun banner(side: Int) = fallen[side][SecretRank.BANNER] == 0
    fun ended(): SecretEnd? {
        if (!banner(0)) return SecretEnd.MOON
        if (!banner(1)) return SecretEnd.SUN
        if (legal(side).isEmpty()) return if (legal(side xor 1).isEmpty()) SecretEnd.DRAW else if (side == 0) SecretEnd.MOON else SecretEnd.SUN
        if (plies >= LONG) return SecretEnd.DRAW
        return null
    }

    companion object {
        const val LONG = 1200
        val Dirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        fun lake(s: Int) = (s / 10 == 4 || s / 10 == 5) && (s % 10 == 2 || s % 10 == 3 || s % 10 == 6 || s % 10 == 7)
    }
}

/**
 * What [me] knows of the other army: only what both players have seen. The computer plays from this and never looks at a hidden piece.
 * [memory] below 1 forgets some of what it saw, as a beginner does.
 */
class SecretView(val f: SecretField, val me: Int, memory: Float = 1f, seed: Int = 0) {
    private val foe = me xor 1
    private val known = IntArray(100)
    private val left = IntArray(13)
    init {
        val rng = Random(seed)
        for (s in 0 until 100) if (f.owner(s) == foe && f.shown[s] && (memory >= 1f || rng.nextFloat() < memory || f.rank(s) == SecretRank.BANNER)) known[s] = f.rank(s)
        for (k in 1..12) left[k] = SecretRank.Count[k] - f.fallen[foe][k]
        for (s in 0 until 100) if (known[s] != 0) left[known[s]]--
    }
    fun known(s: Int) = known[s]
    /** The chance of each rank for the other side's piece on [s]. */
    fun odds(s: Int): FloatArray {
        val out = FloatArray(13)
        if (known[s] != 0) { out[known[s]] = 1f; return out }
        var total = 0f
        for (k in 1..12) { if (f.moved[s] && !SecretRank.moves(k)) continue; out[k] = left[k].coerceAtLeast(0).toFloat(); total += out[k] }
        if (total <= 0f) { out[SecretRank.RUNNER] = 1f; return out }
        for (k in 1..12) out[k] /= total
        return out
    }
    /** What an attack by my [rank] on [s] is worth on average, and the chance it wins. */
    fun attack(rank: Int, s: Int): Pair<Float, Float> {
        val p = odds(s); var v = 0f; var win = 0f
        for (k in 1..12) { if (p[k] == 0f) continue; val w = when (SecretRank.fight(rank, k)) { 1 -> { win += p[k]; SecretRank.Worth[k].toFloat() + (if (k == SecretRank.TRAP) 8f else 0f) }; 0 -> SecretRank.Worth[k] - SecretRank.Worth[rank].toFloat(); else -> -SecretRank.Worth[rank].toFloat() + 6f }; v += p[k] * w }
        return v to win
    }
}

private class SecretMind(val f: SecretField, val me: Int, val careless: Float, val memory: Float, val rng: Random) {
    val view = SecretView(f, me, memory, rng.nextInt())
    private val foe = me xor 1
    private val forward = if (me == 0) -1 else 1
    /** Danger to my piece of [rank] standing on [s]: what the other side's neighbours could win by attacking it. */
    fun danger(rank: Int, s: Int, skip: Int = -1): Float {
        var worst = 0f; val r = s / 10; val c = s % 10
        for ((dr, dc) in SecretField.Dirs) {
            val a = r + dr; val b = c + dc; if (a !in 0..9 || b !in 0..9) continue; val t = a * 10 + b; if (t == skip || f.owner(t) != foe) continue
            val p = view.odds(t); var lose = 0f; for (k in 1..10) if (SecretRank.fight(k, rank) == 1) lose += p[k] else if (SecretRank.fight(k, rank) == 0) lose += p[k] * .5f
            worst = maxOf(worst, lose)
        }
        // Long runners down an open line can hit too, but rarely matter much.
        return worst * SecretRank.Worth[rank]
    }
    fun score(m: Int): Float {
        val a = m % 100; val b = m / 100; val rank = f.rank(a); var v = 0f
        if (f.owner(b) == foe) {
            val (gain, win) = view.attack(rank, b); v += gain
            if (win > .5f) v -= danger(rank, b, -1) * win * .6f
            if (rank == SecretRank.DIGGER && !f.moved[b] && view.known(b) == 0) v += 10f
        } else {
            v += danger(rank, a) * .8f - danger(rank, b, a) * .9f
            // Go forward, the runners and diggers most, toward pieces that never moved (the banner is one of them).
            val ahead = (b / 10 - a / 10) * forward; v += ahead * (if (rank == SecretRank.RUNNER || rank == SecretRank.DIGGER) 3f else 1.6f)
            var near = 99; for (s in 0 until 100) if (f.owner(s) == foe && !f.moved[s]) { val d = abs(s / 10 - b / 10) + abs(s % 10 - b % 10); if (d < near) near = d }
            val nearNow = run { var n = 99; for (s in 0 until 100) if (f.owner(s) == foe && !f.moved[s]) { val d = abs(s / 10 - a / 10) + abs(s % 10 - a % 10); if (d < n) n = d }; n }
            if (rank == SecretRank.DIGGER || rank == SecretRank.RUNNER || rank >= 6) v += (nearNow - near) * (if (rank == SecretRank.DIGGER) 4f else 1.2f)
            // The best pieces stay a little behind; the banner's guards stay home.
            if (rank == SecretRank.DRAGON || rank == 9) v -= ahead * .8f
            if (rank == SecretRank.SHADOW) v -= ahead * 1.5f
        }
        // My own banner: hunt anything that comes near it.
        // A careless mind also judges loosely; a sharp one weighs its moves closely.
        // Do not dither: going straight back where this piece just came from wastes the turn.
        val mine = f.history.size - 2; if (mine >= 0 && f.owner(b) != foe) { val last = f.history[mine]; if (last / 100 == a && last % 100 == b) v -= 6f }
        return v + rng.nextFloat() * (1.5f + careless * 10f)
    }
    fun choose(): Int {
        val moves = f.legal(me); if (moves.isEmpty()) return 0
        // A careless moment: any legal move, wise or not, as a beginner plays.
        if (rng.nextFloat() < careless) return moves[rng.nextInt(moves.size)]
        return moves.maxBy { score(it) }
    }
}

object SecretRanks {
    fun field(s: SecretState): SecretField { val f = SecretField(s.start); for (m in s.moves) f.make(m); return f }
    fun from(m: Int) = m % 100
    fun to(m: Int) = m / 100

    /** A sensible army for [side]: the banner at the back with traps around it, runners in front, the rest mixed. */
    fun army(side: Int, seed: Int): IntArray {
        val rng = Random(seed); val out = IntArray(40) // 0..39 from the army's own front row, left to right as its player sees it
        val bag = ArrayList<Int>(); for (k in 1..12) repeat(SecretRank.Count[k]) { bag += k }
        val b = 30 + rng.nextInt(10); out[b] = SecretRank.BANNER; bag.remove(SecretRank.BANNER)
        val guard = listOfNotNull(b - 10, (b - 1).takeIf { b % 10 > 0 }, (b + 1).takeIf { b % 10 < 9 })
        for (g in guard) if (rng.nextFloat() < .85f && out[g] == 0) { out[g] = SecretRank.TRAP; bag.remove(SecretRank.TRAP) }
        val free = (0 until 40).filter { out[it] == 0 }.toMutableList(); free.shuffle(rng)
        val traps = bag.count { it == SecretRank.TRAP }; repeat(traps) { val spot = free.filter { it >= 10 }.random(rng); out[spot] = SecretRank.TRAP; free.remove(spot); bag.remove(SecretRank.TRAP) }
        val runners = bag.count { it == SecretRank.RUNNER }; repeat(runners) { val spot = (free.filter { it < 10 }.takeIf { it.isNotEmpty() && rng.nextFloat() < .7f } ?: free).random(rng); out[spot] = SecretRank.RUNNER; free.remove(spot); bag.remove(SecretRank.RUNNER) }
        bag.shuffle(rng); for ((i, spot) in free.withIndex()) out[spot] = bag[i]
        return out
    }
    /** Puts an army on the field: Sun's front row is row 6, Moon's is row 3, each seen from its own side. */
    fun place(field: IntArray, side: Int, army: IntArray) { for (i in 0 until 40) { val row = i / 10; val col = i % 10; val s = if (side == 0) (6 + row) * 10 + col else (3 - row) * 10 + (9 - col); field[s] = side * 16 + army[i] } }
    fun armyOf(start: List<Int>, side: Int) = IntArray(40) { i -> val row = i / 10; val col = i % 10; val s = if (side == 0) (6 + row) * 10 + col else (3 - row) * 10 + (9 - col); start[s] and 15 }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false): SecretState {
        val sun = friend || level % 2 == 1 || level == 2; val f = IntArray(100)
        place(f, 0, army(0, seed * 31 + 1)); place(f, 1, army(1, seed * 37 + 2))
        return SecretState(level, f.toList(), sun = sun, seed = seed, endless = endless, friend = friend)
    }
    /** Swaps two of your pieces while arranging. */
    fun swap(s: SecretState, a: Int, b: Int): SecretState { val f = s.start.toMutableList(); val t = f[a]; f[a] = f[b]; f[b] = t; return s.copy(start = f) }
    fun shuffle(s: SecretState, side: Int, seed: Int): SecretState { val f = s.start.toIntArray(); place(f, side, army(side, seed)); return s.copy(start = f.toList()) }

    class Plan(val careless: Float, val memory: Float)
    fun plan(level: Int) = Plan(rise(level, 1 to .55f, 5 to .36f, 12 to .22f, 22 to .09f, 30 to .05f), rise(level, 1 to .30f, 6 to .50f, 13 to .62f, 22 to 1f))
    fun think(s: SecretState, strength: Int = s.strength): Int { val f = field(s); val p = plan(strength); return SecretMind(f, f.side, p.careless, p.memory, Random(s.seed * 7919 + s.moves.size * 104729)).choose() }
    /** A hint plays as the strongest computer would, from what you have seen. */
    fun hint(s: SecretState): Int { val f = field(s); return SecretMind(f, f.side, 0f, 1f, Random(s.moves.size)).choose() }

    fun play(s: SecretState, m: Int) = s.copy(moves = s.moves + m)
    fun sunToMove(s: SecretState) = s.moves.size % 2 == 0
    fun canUndo(s: SecretState) = if (s.friend) false else s.moves.size > (if (s.sun) 0 else 1)
    fun undo(s: SecretState): SecretState {
        val mine = if (s.sun) 0 else 1; var n = s.moves.size - 1; while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun next(s: SecretState, youWon: Boolean?, seed: Int): SecretState {
        val n = new(s.level, seed, s.endless, s.friend)
        return n.copy(sun = if (s.friend) true else !s.sun, tally = s.tally, strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    }
    fun stars(s: SecretState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: SecretState, level: Int = s.level): Int { val f = field(s); val me = if (s.sun) 0 else 1; val kept = (0 until 100).count { f.owner(it) == me }; return 200 + level * 40 + kept * 8 - s.helps.coerceAtMost(8) * 20 }
}
