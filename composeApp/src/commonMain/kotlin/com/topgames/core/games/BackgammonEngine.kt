package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/** One moment to step back to. */
@Serializable
data class BackSnap(val men: List<List<Int>>, val turn: Int, val dice: List<Int>, val thrown: List<Int>, val seed: Int, val cube: Int, val owner: Int)

/**
 * A round of Backgammon. Each side counts the points its own way: 24 is furthest from home, 1 the last one, 25 the bar and 0 borne off;
 * one side's point p is the other's 25 - p. [men] holds, for side 0 (the player at the bottom) and side 1, how many men stand on 0..25.
 */
@Serializable
data class BackState(
    val level: Int,
    val men: List<List<Int>> = listOf(Backgammon.Start, Backgammon.Start),
    val turn: Int = 0,
    /** Numbers still to be played. Empty before the throw and after the last move of a turn. */
    val dice: List<Int> = emptyList(),
    /** The two dice as they lie on the board; empty while they wait to be thrown. */
    val thrown: List<Int> = emptyList(),
    val seed: Int = 1,
    /** 0 without a doubling cube, otherwise its value. */
    val cube: Int = 0,
    /** Who may double next: -1 both, or one side. */
    val owner: Int = -1,
    /** True while the other side has to answer a double. */
    val offered: Boolean = false,
    val winner: Int = -1,
    /** 1 a plain win, 2 a gammon, 3 a backgammon; 0 when a double was refused. */
    val kind: Int = 1,
    val trail: List<BackSnap> = emptyList(),
    val last: BackSnap? = null,
    val helps: Int = 0,
    val turns: Int = 0,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

data class BackStep(val from: Int, val to: Int, val die: Int)

object Backgammon {
    val Start: List<Int> = List(26) { when (it) { 24 -> 2; 13 -> 5; 8 -> 3; 6 -> 5; else -> 0 } }

    // ---- moves on plain arrays, quick enough for the search ----
    private fun allHome(me: IntArray): Boolean { for (p in 7..25) if (me[p] > 0) return false; return true }
    private fun fits(me: IntArray, you: IntArray, from: Int, die: Int): Int {
        if (me[from] == 0 || (me[25] > 0 && from != 25)) return -1
        val to = from - die
        if (to > 0) return if (you[25 - to] >= 2) -1 else to
        if (!allHome(me)) return -1
        if (to == 0) return 0
        for (p in from + 1..6) if (me[p] > 0) return -1
        return 0
    }
    private fun go(me: IntArray, you: IntArray, from: Int, to: Int): Boolean { me[from]--; me[to]++; if (to > 0 && you[25 - to] == 1) { you[25 - to] = 0; you[25]++; return true }; return false }
    private fun back(me: IntArray, you: IntArray, from: Int, to: Int, hit: Boolean) { me[to]--; me[from]++; if (hit) { you[25]--; you[25 - to] = 1 } }

    /** The most numbers that can still be played. */
    private fun most(me: IntArray, you: IntArray, dice: List<Int>): Int {
        var best = 0
        for (d in dice.distinct()) { val rest = dice - d; for (from in 25 downTo 1) { val to = fits(me, you, from, d); if (to < 0) continue; val hit = go(me, you, from, to); val n = 1 + if (rest.isEmpty()) 0 else most(me, you, rest); back(me, you, from, to, hit); if (n > best) best = n; if (best == dice.size) return best } }
        return best
    }
    private fun steps(me: IntArray, you: IntArray, dice: List<Int>): List<BackStep> {
        val n = most(me, you, dice); if (n == 0) return emptyList(); val out = ArrayList<BackStep>()
        for (d in dice.distinct()) { val rest = dice - d; for (from in 25 downTo 1) { val to = fits(me, you, from, d); if (to < 0) continue; val hit = go(me, you, from, to); if (1 + (if (rest.isEmpty()) 0 else most(me, you, rest)) == n) out += BackStep(from, to, d); back(me, you, from, to, hit) } }
        // If only one of two different numbers can be played, it must be the larger one when there is a choice.
        if (n == 1 && dice.distinct().size == 2) { val big = dice.max(); if (out.any { it.die == big }) return out.filter { it.die == big } }
        return out
    }

    /** Every legal step now. As many of the thrown numbers as possible must be played. */
    fun legal(s: BackState): List<BackStep> = if (s.winner >= 0 || s.dice.isEmpty() || s.offered) emptyList() else steps(s.men[s.turn].toIntArray(), s.men[1 - s.turn].toIntArray(), s.dice)
    /** Where the man on [from] can go, also with several numbers in a row: place to steps. */
    fun ways(s: BackState, from: Int): Map<Int, List<BackStep>> {
        val out = LinkedHashMap<Int, List<BackStep>>()
        fun go(n: BackState, at: Int, path: List<BackStep>) { for (st in legal(n)) if (st.from == at) { val p = path + st; val old = out[st.to]; if (old == null || old.size > p.size) out[st.to] = p; if (st.to > 0 && path.size < 3) go(step(n, st), st.to, p) } }
        go(s.copy(trail = emptyList()), from, emptyList()); return out
    }

    /** Plays one number. The turn ends only with [finish], so every step can be taken back. */
    fun step(s: BackState, st: BackStep): BackState {
        val me = s.men[s.turn].toIntArray(); val you = s.men[1 - s.turn].toIntArray(); go(me, you, st.from, st.to)
        val men = if (s.turn == 0) listOf(me.toList(), you.toList()) else listOf(you.toList(), me.toList())
        val n = s.copy(men = men, dice = s.dice - st.die, trail = s.trail + snap(s))
        if (me[0] < 15) return n
        val kind = if (you[0] > 0) 1 else if ((19..25).any { you[it] > 0 }) 3 else 2
        return won(n, s.turn, kind)
    }
    private fun won(s: BackState, side: Int, kind: Int): BackState { val pts = points(s.copy(kind = kind)); return s.copy(winner = side, kind = kind, offered = false, tally = if (side == 0) s.tally.copy(you = s.tally.you + pts, row = s.tally.row + 1) else s.tally.copy(they = s.tally.they + pts, row = 0)) }
    fun points(s: BackState) = maxOf(1, s.kind) * maxOf(1, s.cube)
    private fun snap(s: BackState) = BackSnap(s.men, s.turn, s.dice, s.thrown, s.seed, s.cube, s.owner)

    fun done(s: BackState) = s.winner < 0 && s.thrown.isNotEmpty() && legal(s).isEmpty()
    fun finish(s: BackState): BackState = s.copy(turn = 1 - s.turn, dice = emptyList(), thrown = emptyList(), trail = emptyList(), turns = s.turns + 1, last = if (s.turn == 0 || s.friend) s.trail.firstOrNull() ?: snap(s) else s.last)
    fun roll(s: BackState): BackState { val r = FairDice.two(s.seed); return s.copy(dice = if (r.a == r.b) List(4) { r.a } else listOf(r.a, r.b), thrown = listOf(r.a, r.b), seed = r.next) }

    fun canUndo(s: BackState) = s.winner < 0 && (s.trail.isNotEmpty() || (s.last != null && (s.friend || s.turn == 0)))
    /** Takes back one step of this turn, or goes back to the last turn with the same dice. */
    fun undo(s: BackState): BackState {
        val b = s.trail.lastOrNull() ?: s.last ?: return s; val inTurn = s.trail.isNotEmpty()
        return s.copy(men = b.men, turn = b.turn, dice = b.dice, thrown = b.thrown, seed = b.seed, cube = b.cube, owner = b.owner, offered = false, trail = if (inTurn) s.trail.dropLast(1) else emptyList(), last = if (inTurn) s.last else null, helps = s.helps + if (inTurn) 0 else 1)
    }

    /** Each side throws one die; the higher begins and plays both numbers. */
    fun new(level: Int, seed: Int, cube: Boolean = false, endless: Boolean = false, friend: Boolean = false, tally: Tally = Tally(), strength: Int = level): BackState {
        var r = FairDice.two(seed); while (r.a == r.b) r = FairDice.two(r.next)
        return BackState(level, turn = if (r.a > r.b) 0 else 1, dice = listOf(r.a, r.b), thrown = listOf(r.a, r.b), seed = r.next, cube = if (cube) 1 else 0, endless = endless, friend = friend, tally = tally, strength = strength)
    }
    fun pips(s: BackState, side: Int) = (1..25).sumOf { s.men[side][it] * it }

    // ---- doubling ----
    fun canDouble(s: BackState) = s.cube > 0 && s.cube < 64 && s.winner < 0 && !s.offered && s.thrown.isEmpty() && s.turns > 0 && (s.owner == -1 || s.owner == s.turn)
    fun double(s: BackState) = s.copy(offered = true)
    fun answer(s: BackState, take: Boolean): BackState = if (take) s.copy(offered = false, cube = s.cube * 2, owner = 1 - s.turn) else won(s, s.turn, 0)
    /** About how likely the side to move is to win, 0..1. */
    fun chance(s: BackState): Float {
        val me = s.men[s.turn].toIntArray(); val you = s.men[1 - s.turn].toIntArray(); val left = pips(s, s.turn) + pips(s, 1 - s.turn)
        return 1f / (1f + exp(-(value(me, you) + 8f) / (9f + left * .13f)))
    }

    // ---- the computer ----
    private val shots = floatArrayOf(0f, 11f, 12f, 14f, 15f, 15f, 17f, 6f, 6f, 5f, 3f, 2f, 3f)
    private val made = floatArrayOf(0f, 1f, 4f, 9f, 13f, 15f, 12f, 10f, 5f, 3f, 2f)

    /** How good a place is for [me] when the other side throws next. One pip is worth about 1. */
    fun value(me: IntArray, you: IntArray): Float {
        if (me[0] == 15) return 400f; if (you[0] == 15) return -400f
        var pm = 0; var py = 0; var backMe = 0; var backYou = 0
        for (p in 1..25) { pm += me[p] * p; py += you[p] * p; if (me[p] > 0) backMe = p; if (you[p] > 0) backYou = p }
        var v = (py - pm).toFloat()
        if (backMe + backYou <= 25) { // a race: only pips, and not wasting them
            fun waste(a: IntArray): Float { var w = 0f; for (p in 1..6) { if (a[p] == 0) w += 1f; if (p <= 3 && a[p] > 3) w += (a[p] - 3) * 1.3f }; return w + (15 - a[0]) * 1.2f }
            return v - waste(me) + waste(you)
        }
        return v + side(me, you, backYou) - side(you, me, backMe) * .92f
    }
    /** Points held, walls, anchors, and the danger of men standing alone. */
    private fun side(me: IntArray, you: IntArray, farYou: Int): Float {
        var v = 0f; var home = 0; var run = 0; var wall = 0
        for (p in 1..6) if (you[p] >= 2) home++
        for (p in 1..24) {
            val n = me[p]
            if (n >= 2) { if (p <= 10) v += made[p]; if (25 - p < farYou || you[25] > 0) { run++; wall = maxOf(wall, run) } else run = 0; if (p in 18..22) v += if (p >= 20) 9f else 6f } else run = 0
            if (n > 4) v -= (n - 4) * 2.2f
            if (p >= 22 && n > 0) v -= 2.5f * n
            if (n == 1) {
                var miss = 1f
                for (q in 1..25) if (you[q] > 0) { val d = p - (25 - q); if (d in 1..12) { var c = shots[d]; if (d > 6) { if (me[p - 6 + (d - 7) / 2 + 0].let { it >= 2 } && d < 12) c *= .7f }; miss *= 1 - c / 36f } }
                val cost = (25 - p) * .95f + 6f + home * 5f; v -= (1 - miss) * cost; if (p in 4..7 || p in 18..21) v += 1.5f
            }
        }
        v += when (wall) { 0, 1, 2 -> 0f; 3 -> 6f; 4 -> 15f; 5 -> 30f; else -> 52f }
        if (you[25] > 0) { var closed = 0; for (p in 1..6) if (me[p] >= 2) closed++; v += you[25] * (6f + closed * closed * 1.3f) }
        return v
    }

    /** Every different way to play a throw: the steps and where the men end up. */
    private class Play(val steps: List<BackStep>, val me: IntArray, val you: IntArray)
    private fun plays(me0: IntArray, you0: IntArray, thrown: List<Int>): List<Play> {
        val seen = HashSet<Long>(); val out = ArrayList<Play>(); val me = me0.copyOf(); val you = you0.copyOf(); val path = ArrayList<BackStep>()
        fun key(left: List<Int>): Long { var k = left.fold(7L) { a, d -> a * 8 + d }; for (p in 0..25) k = k * 1099511628211L + me[p] * 17 + you[p]; return k }
        var top = 0
        fun go(dice: List<Int>, high: Int) {
            var any = false
            if (dice.isNotEmpty()) for (d in dice.distinct()) for (from in (if (dice.size > 1 && dice.distinct().size == 1) high else 25) downTo 1) { val to = fits(me, you, from, d); if (to < 0) continue; any = true; val hit = go(me, you, from, to); path += BackStep(from, to, d); if (seen.add(key(dice - d))) go(dice - d, from); path.removeAt(path.lastIndex); back(me, you, from, to, hit) }
            if (!any && path.isNotEmpty() && path.size >= top) { if (path.size > top) { top = path.size; out.clear() }; out += Play(path.toList(), me.copyOf(), you.copyOf()) }
        }
        go(thrown, 25)
        if (top == 1 && thrown.distinct().size == 2) { val big = thrown.max(); if (out.any { it.steps[0].die == big }) return out.filter { it.steps[0].die == big } }
        return out
    }

    class Plan(val careless: Float, val unsure: Float, val ahead: Boolean, val ms: Int)
    fun plan(level: Int) = Plan(rise(level, 1 to .55f, 3 to .35f, 7 to .16f, 12 to .05f, 18 to 0f), rise(level, 1 to 26f, 6 to 14f, 12 to 6f, 20 to 1.5f, 28 to 0f), level >= 15, rise(level, 15 to 300f, 40 to 750f).toInt())

    /** All the steps of the computer's turn. */
    fun think(s: BackState, strength: Int = s.strength, stop: () -> Boolean = { false }): List<BackStep> = choose(s, plan(strength), Random(s.seed * 7919 + s.turns), stop)
    fun hint(s: BackState, stop: () -> Boolean = { false }): List<BackStep> = choose(s, Plan(0f, 0f, true, 500), Random(1), stop)
    private fun choose(s: BackState, p: Plan, rng: Random, stop: () -> Boolean): List<BackStep> {
        val all = plays(s.men[s.turn].toIntArray(), s.men[1 - s.turn].toIntArray(), s.dice); if (all.isEmpty()) return emptyList()
        if (all.size == 1) return all[0].steps
        if (rng.nextFloat() < p.careless) return all[rng.nextInt(all.size)].steps
        val rated = all.map { it to value(it.me, it.you) + (rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure }.sortedByDescending { it.second }
        if (!p.ahead || rated[0].first.me[0] == 15) return rated[0].first.steps
        // Looks at every throw the other side could make and its best answer.
        val clock = SearchClock(p.ms, stop); var best = rated[0].first; var top = -1e9f
        for ((play, first) in rated.take(8)) {
            if (first < rated[0].second - 30f) break
            var sum = 0f
            for (a in 1..6) for (b in a..6) { if (clock.late()) return best.steps; val dice = if (a == b) List(4) { a } else listOf(a, b); val reply = plays(play.you, play.me, dice); val v = if (reply.isEmpty()) value(play.you, play.me) else reply.maxOf { value(it.me, it.you) }; sum += v * if (a == b) 1f else 2f }
            val v = -sum / 36f + first * .25f; if (v > top) { top = v; best = play }
        }
        return best.steps
    }
    fun wantsDouble(s: BackState, strength: Int = s.strength): Boolean = canDouble(s) && strength >= 4 && chance(s) in (if (strength >= 12) .70f else .78f)..(.93f)
    /** Takes when it would still win about one round in four. */
    fun wantsTake(s: BackState, strength: Int = s.strength): Boolean = 1 - chance(s) > if (strength < 6) .15f else .24f

    fun next(s: BackState, seed: Int) = new(s.level, seed, s.cube > 0, s.endless, s.friend, s.tally, when { s.friend -> s.strength; s.winner == 0 -> s.strength + if (s.helps == 0) 2 else 1; else -> (s.strength - 1).coerceAtLeast(1) })
    fun stars(s: BackState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: BackState) = (150 + s.strength * 25 + (15 - s.men[1][0]) * 10 - s.helps.coerceAtMost(8) * 12).coerceAtLeast(50) * maxOf(1, s.kind)
}
