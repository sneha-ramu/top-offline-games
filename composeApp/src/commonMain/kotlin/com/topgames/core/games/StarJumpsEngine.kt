package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Chinese checkers on the six-pointed star of 121 holes. Each player starts with ten marbles in one point of the star
 * and races them into the opposite point. A turn is one step to a free neighbour, or a chain of jumps over single marbles.
 * The game is kept as the turns played, each the holes visited (first is where the marble started).
 */
@Serializable
data class StarState(
    val level: Int,
    /** Per seat: 1 a person, 2 the computer. Seat 0 is the bottom point; the others follow [StarJumps.layout]. */
    val seats: List<Int> = listOf(1, 2),
    val moves: List<List<Int>> = emptyList(),
    /** Skill of each computer seat (0 = use the level). */
    val skills: List<Int> = emptyList(),
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
) {
    val players get() = seats.size
}

object StarJumps {
    /** Cube coordinates (x, y, z with x + y + z = 0) of every hole. */
    val Holes: List<Triple<Int, Int, Int>> = buildList {
        for (x in -8..8) for (y in -8..8) { val z = -x - y; if (z !in -8..8) continue
            val inHex = abs(x) <= 4 && abs(y) <= 4 && abs(z) <= 4
            fun tri(a: Int, b: Int, c: Int) = (a in 5..8 && b in -4..-1 && c in -4..-1) || (a in -8..-5 && b in 1..4 && c in 1..4)
            if (inHex || tri(x, y, z) || tri(y, x, z) || tri(z, x, y)) add(Triple(x, y, z)) }
    }
    val N = Holes.size
    private val index = HashMap<Triple<Int, Int, Int>, Int>().apply { Holes.forEachIndexed { i, h -> put(h, i) } }
    fun at(x: Int, y: Int, z: Int) = index[Triple(x, y, z)] ?: -1
    private val Steps = listOf(Triple(1, -1, 0), Triple(1, 0, -1), Triple(0, 1, -1), Triple(-1, 1, 0), Triple(-1, 0, 1), Triple(0, -1, 1))
    /** Neighbour in each of the six directions, or -1. */
    val Near: Array<IntArray> = Array(N) { i -> val (x, y, z) = Holes[i]; IntArray(6) { d -> val (a, b, c) = Steps[d]; at(x + a, y + b, z + c) } }

    /** The six points of the star, going round from the bottom: their direction as a cube vector. */
    val Points = listOf(Triple(-1, -1, 2), Triple(1, -2, 1), Triple(2, -1, -1), Triple(1, 1, -2), Triple(-1, 2, -1), Triple(-2, 1, 1))
    /** The ten holes of point [k]. */
    val Camp: List<List<Int>> = Points.map { (a, b, c) -> Holes.indices.filter { i -> val (x, y, z) = Holes[i]; val v = x * a + y * b + z * c; v >= 15 && (abs(x) > 4 || abs(y) > 4 || abs(z) > 4) } }
    val CampOf = IntArray(N) { -1 }.also { a -> Camp.forEachIndexed { k, l -> for (i in l) a[i] = k } }
    /** The far tip of each point. */
    val Tip = Points.map { (a, b, c) -> at(a * 4, b * 4, c * 4) }
    fun dist(i: Int, j: Int): Int { val (a, b, c) = Holes[i]; val (x, y, z) = Holes[j]; return (abs(a - x) + abs(b - y) + abs(c - z)) / 2 }

    /** Which points the seats start in, for 2, 3, 4 or 6 players. Each aims at the opposite point. */
    fun layout(players: Int): List<Int> = when (players) { 2 -> listOf(0, 3); 3 -> listOf(0, 2, 4); 4 -> listOf(0, 1, 3, 4); else -> listOf(0, 1, 2, 3, 4, 5) }
    fun home(s: StarState, seat: Int) = layout(s.players)[seat]
    fun goal(s: StarState, seat: Int) = (home(s, seat) + 3) % 6

    /** The board: 0 empty, else seat + 1. */
    class Board(val cells: IntArray, var turn: Int, val players: Int, var count: Int)
    fun board(s: StarState): Board {
        val c = IntArray(N); val lay = layout(s.players); for ((seat, k) in lay.withIndex()) for (i in Camp[k]) c[i] = seat + 1
        val b = Board(c, 0, s.players, 0); for (m in s.moves) apply(b, m); return b
    }
    fun apply(b: Board, path: List<Int>) { val who = b.cells[path.first()]; b.cells[path.first()] = 0; b.cells[path.last()] = who; b.turn = (b.turn + 1) % b.players; b.count++ }

    /** Every place the marble at [from] can reach this turn, with the way there (holes visited). Steps first, then jump chains. */
    fun reach(cells: IntArray, from: Int): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, List<Int>>()
        for (d in 0..5) { val n = Near[from][d]; if (n >= 0 && cells[n] == 0) out[n] = listOf(from, n) }
        val seen = HashSet<Int>().apply { add(from) }; val queue = ArrayDeque<List<Int>>().apply { add(listOf(from)) }
        while (queue.isNotEmpty()) {
            val way = queue.removeFirst(); val here = way.last()
            for (d in 0..5) { val over = Near[here][d]; if (over < 0 || cells[over] == 0 || over == from) continue; val land = Near[over][d]; if (land < 0 || cells[land] != 0 || land in seen) continue
                seen += land; val w = way + land; if (land !in out) out[land] = w; queue.addLast(w) }
        }
        out.remove(from); return out
    }
    fun moves(s: StarState, b: Board = board(s)): List<List<Int>> { val me = b.turn + 1; val out = ArrayList<List<Int>>(); for (i in 0 until N) if (b.cells[i] == me) out += reach(b.cells, i).values; return out }

    /** A seat has won when its goal is full and holds at least one of its own marbles (a rival who never left cannot block it). */
    fun finished(s: StarState, b: Board, seat: Int): Boolean { val g = Camp[goal(s, seat)]; return g.all { b.cells[it] != 0 } && g.any { b.cells[it] == seat + 1 } }
    fun winner(s: StarState, b: Board = board(s)): Int { for (seat in 0 until s.players) if (finished(s, b, seat)) return seat; if (b.count >= LIMIT * s.players) return (0 until s.players).minBy { left(s, b, it) }; return -1 }
    const val LIMIT = 220
    fun over(s: StarState) = winner(s) >= 0
    /** How far a seat still has to go: steps from each marble to the goal's tip, less what a full goal needs. */
    fun left(s: StarState, b: Board, seat: Int): Int { val tip = Tip[goal(s, seat)]; var d = 0; for (i in 0 until N) if (b.cells[i] == seat + 1) d += dist(i, tip); return d - 20 }

    fun play(s: StarState, path: List<Int>): StarState {
        val b = board(s); if (winner(s, b) >= 0 || path.size < 2 || b.cells[path.first()] != b.turn + 1) return s
        val ok = reach(b.cells, path.first())[path.last()] ?: return s
        return s.copy(moves = s.moves + listOf(ok))
    }
    fun person(s: StarState, b: Board = board(s)) = s.seats[b.turn] == 1
    fun canUndo(s: StarState) = !over(s) && lastPerson(s) >= 0
    fun undo(s: StarState): StarState { val n = lastPerson(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1) }
    private fun lastPerson(s: StarState): Int { var last = -1; for (i in s.moves.indices) if (s.seats[i % s.players] == 1) last = i; return last }

    fun new(level: Int, seed: Int, seats: List<Int> = listOf(1, 2), endless: Boolean = false, friend: Boolean = false, strength: Int = level, skills: List<Int> = emptyList()) =
        StarState(level, seats, seed = seed, endless = endless, friend = friend, strength = strength, skills = skills)
    fun next(s: StarState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.seats, s.endless, s.friend,
        when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }, s.skills).copy(tally = s.tally)
    fun stars(s: StarState): Int { val b = board(s); val rival = (1 until s.players).minOfOrNull { left(s, b, it) } ?: 0; return when { s.helps == 0 && rival >= 20 -> 3; s.helps <= 2 -> 2; else -> 1 } }
    fun score(s: StarState, level: Int = s.level): Int { val b = board(s); val rival = (1 until s.players).minOfOrNull { left(s, b, it) } ?: 0; return 200 + level * 40 + rival.coerceAtMost(60) * 4 - s.helps.coerceAtMost(8) * 15 }

    // ==================== THE COMPUTER ====================

    class Plan(val depth: Int, val beam: Int, val noise: Float, val careless: Float)
    fun plan(level: Int) = Plan(
        depth = when { level <= 2 -> 1; level <= 7 -> 2; level <= 13 -> 3; else -> 4 },
        beam = rise(level, 1 to 4f, 8 to 7f, 13 to 9f, 14 to 8f, 24 to 12f).toInt(),
        noise = rise(level, 1 to 5f, 3 to 2.5f, 6 to 1.2f, 10 to .6f, 14 to 0f),
        careless = rise(level, 1 to .35f, 3 to .15f, 6 to .05f, 9 to 0f)
    )
    /** Lower is better for [seat]: distance left, plus a cost for marbles left far behind and for holes in the goal. */
    private fun cost(s: StarState, cells: IntArray, seat: Int): Float {
        val me = seat + 1; val g = goal(s, seat); val tip = Tip[g]; var sum = 0; var far = 0; var near = 99; var home = 0
        for (i in 0 until N) if (cells[i] == me) { val d = dist(i, tip); sum += d; if (d > far) far = d; if (d < near) near = d; if (CampOf[i] == home(s, seat)) home++ }
        var holes = 0; for (i in Camp[g]) if (cells[i] == 0 && dist(i, tip) < 3) holes++
        return sum + (far - near - 7).coerceAtLeast(0) * 1.5f + holes * .8f + home * .4f
    }
    private fun progress(s: StarState, cells: IntArray, seat: Int, path: List<Int>): Float { val tip = Tip[goal(s, seat)]; return (dist(path.first(), tip) - dist(path.last(), tip)).toFloat() }

    /** Best gain for [seat] over [depth] of its own turns from [cells] (rivals are taken as standing still). */
    private fun look(s: StarState, cells: IntArray, seat: Int, depth: Int, beam: Int): Float {
        val me = seat + 1; val base = cost(s, cells, seat); if (depth == 0) return -base
        val cand = ArrayList<Pair<List<Int>, Float>>()
        for (i in 0 until N) if (cells[i] == me) for (w in reach(cells, i).values) cand += w to progress(s, cells, seat, w)
        if (cand.isEmpty()) return -base
        cand.sortByDescending { it.second }
        var best = Float.NEGATIVE_INFINITY
        for ((w, _) in cand.take(beam)) { cells[w.first()] = 0; cells[w.last()] = me; val v = look(s, cells, seat, depth - 1, beam); cells[w.last()] = 0; cells[w.first()] = me; if (v > best) best = v }
        return best
    }

    /** The computer's turn for the seat to move: the way its marble goes. */
    fun think(s: StarState, strength: Int = s.strength): List<Int> {
        val b = board(s); val seat = b.turn; val me = seat + 1; val p = plan(strength); val rng = Random(s.seed * 4099 + s.moves.size * 13)
        val all = moves(s, b); if (all.isEmpty()) return emptyList()
        if (rng.nextFloat() < p.careless) { val fwd = all.filter { progress(s, b.cells, seat, it) > 0 }; if (fwd.isNotEmpty()) return fwd.random(rng) }
        val cells = b.cells.copyOf()
        val ranked = all.sortedByDescending { progress(s, cells, seat, it) }.take(p.beam * 3)
        var best = ranked.first(); var bv = Float.NEGATIVE_INFINITY
        for (w in ranked) {
            cells[w.first()] = 0; cells[w.last()] = me
            // Finishing now beats everything.
            val g = Camp[goal(s, seat)]; val done = g.all { cells[it] != 0 } && g.any { cells[it] == me }
            val v = if (done) 1e6f else look(s, cells, seat, p.depth - 1, p.beam) * 1f + progress(s, b.cells, seat, w) * .05f + (rng.nextFloat() - .5f) * 2 * p.noise
            cells[w.last()] = 0; cells[w.first()] = me
            if (v > bv) { bv = v; best = w }
        }
        return best
    }
    fun hint(s: StarState) = think(s.copy(seed = 1), 20)
}
