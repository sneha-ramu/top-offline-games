package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A round of Five Stones as the points played, row * 15 + column from the top left. Black moves first; five or more in a line wins. */
@Serializable
data class FiveStonesState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** True when the player at the bottom has black, which moves first. */
    val black: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** The board: 0 empty, 1 black, 2 white. */
class FiveStonesBoard {
    val cells = IntArray(225); var count = 0; private set
    var winner = 0; private set
    val turn get() = if (count % 2 == 0) 1 else 2
    private val hist = IntArray(225)
    fun full() = count >= 225
    fun over() = winner != 0 || full()
    fun play(p: Int) { cells[p] = turn; hist[count] = p; count++; if (FiveStones.five(cells, p)) winner = cells[p] }
    fun undo() { count--; cells[hist[count]] = 0; winner = 0 }
    fun last() = if (count > 0) hist[count - 1] else -1
}

object FiveStones {
    const val N = 15
    private val dirs = arrayOf(intArrayOf(1, 0), intArrayOf(0, 1), intArrayOf(1, 1), intArrayOf(1, -1))

    fun board(moves: List<Int>) = FiveStonesBoard().also { b -> for (m in moves) b.play(m) }
    fun five(c: IntArray, p: Int): Boolean { val who = c[p]; if (who == 0) return false; return dirs.any { d -> run(c, p, d[0], d[1], who) >= 5 } }
    private fun run(c: IntArray, p: Int, dx: Int, dy: Int, who: Int): Int {
        var n = 1; val x0 = p % N; val y0 = p / N
        for (s in intArrayOf(1, -1)) { var x = x0 + dx * s; var y = y0 + dy * s; while (x in 0 until N && y in 0 until N && c[y * N + x] == who) { n++; x += dx * s; y += dy * s } }
        return n
    }
    /** The stones of the winning line through the last stone, if any. */
    fun line(b: FiveStonesBoard): List<Int> {
        val p = b.last(); if (b.winner == 0 || p < 0) return emptyList(); val who = b.cells[p]
        for (d in dirs) { if (run(b.cells, p, d[0], d[1], who) < 5) continue
            var x = p % N; var y = p / N; while (x - d[0] in 0 until N && y - d[1] in 0 until N && b.cells[(y - d[1]) * N + x - d[0]] == who) { x -= d[0]; y -= d[1] }
            val out = ArrayList<Int>(); while (x in 0 until N && y in 0 until N && b.cells[y * N + x] == who) { out += y * N + x; x += d[0]; y += d[1] }; return out }
        return emptyList()
    }

    // ==================== SHAPES ====================
    // A line of nine points through a free point: four on each side, each empty (0), own (1) or blocked (2).
    // What a stone there makes is worked out once for all 3^8 lines and kept in a table.

    const val NONE = 0; const val TWO_CLOSED = 1; const val TWO = 2; const val THREE_CLOSED = 3; const val THREE = 4; const val FOUR = 5; const val FOUR_OPEN = 6; const val FIVE = 7
    private val shapes by lazy { ByteArray(6561).also { t -> val a = IntArray(9); for (i in 0 until 6561) { var v = i; for (k in 0..8) { if (k == 4) { a[k] = 1; continue }; a[k] = v % 3; v /= 3 }; t[i] = shapeOf(a).toByte() } } }
    private fun fives(a: IntArray): Boolean { for (s in 0..4) { var ok = true; for (k in s until s + 5) if (a[k] != 1) { ok = false; break }; if (ok) return true }; return false }
    /** Free points that would make five together with the middle. */
    private fun wins(a: IntArray): Int { var n = 0; for (k in 0..8) if (a[k] == 0) { a[k] = 1; if (fives(a)) n++; a[k] = 0 }; return n }
    private fun shapeOf(a: IntArray): Int {
        if (fives(a)) return FIVE
        val w = wins(a); if (w >= 2) return FOUR_OPEN; if (w == 1) return FOUR
        var best = NONE
        for (k in 0..8) if (a[k] == 0) { a[k] = 1; val w2 = if (fives(a)) 0 else wins(a); val open4 = w2 >= 2; a[k] = 0; if (open4) return THREE; if (w2 == 1) best = THREE_CLOSED }
        if (best != NONE) return best
        for (k in 0..8) if (a[k] == 0) { a[k] = 1; var s = NONE; for (j in 0..8) if (a[j] == 0) { a[j] = 1; val w3 = if (fives(a)) 0 else wins(a); a[j] = 0; if (w3 >= 2) { s = TWO; break }; if (w3 == 1) s = maxOf(s, TWO_CLOSED) }; a[k] = 0; if (s == TWO) return TWO; best = maxOf(best, s) }
        return best
    }
    /** What a stone of [who] at [p] would make in each of the four directions. */
    fun shapesAt(c: IntArray, p: Int, who: Int, out: IntArray) {
        val x0 = p % N; val y0 = p / N
        for (d in 0..3) { val dx = dirs[d][0]; val dy = dirs[d][1]; var idx = 0; var mul = 1
            for (k in -4..4) { if (k == 0) continue; val x = x0 + dx * k; val y = y0 + dy * k; val v = if (x !in 0 until N || y !in 0 until N) 2 else c[y * N + x].let { if (it == 0) 0 else if (it == who) 1 else 2 }; idx += v * mul; mul *= 3 }
            out[d] = shapes[idx].toInt() }
    }
    private val worth = intArrayOf(0, 30, 160, 320, 3200, 4200, 60_000, 1_000_000)
    /** How much a stone of [who] at [p] is worth: its shapes, with a big bonus when two threats meet. */
    fun worthAt(c: IntArray, p: Int, who: Int, tmp: IntArray = IntArray(4)): Int {
        shapesAt(c, p, who, tmp); var v = 0; var threats = 0; var fours = 0
        for (s in tmp) { v += worth[s]; if (s == THREE) threats++; if (s == FOUR) { threats++; fours++ } }
        if (threats >= 2) v += if (fours >= 2) 80_000 else if (fours == 1) 50_000 else 22_000
        return v
    }

    /** Free points near stones, the most promising first, with what they are worth to the side to move. */
    fun candidates(b: FiveStonesBoard, defence: Float = .92f): List<Pair<Int, Int>> {
        if (b.count == 0) return listOf(112 to 0)
        val near = BooleanArray(225); val c = b.cells
        for (p in 0 until 225) if (c[p] != 0) { val x = p % N; val y = p / N; for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy; if (xx in 0 until N && yy in 0 until N && c[yy * N + xx] == 0) near[yy * N + xx] = true } }
        val me = b.turn; val you = 3 - me; val tmp = IntArray(4); val out = ArrayList<Pair<Int, Int>>()
        for (p in 0 until 225) if (near[p]) out += p to (worthAt(c, p, me, tmp) + (worthAt(c, p, you, tmp) * defence).toInt())
        out.sortByDescending { it.second }; return out
    }

    // ==================== THE COMPUTER ====================

    private const val WIN = 10_000_000

    /** The side to move: its best chances against the other side's, from the shapes on free points. */
    private fun value(b: FiveStonesBoard): Int {
        val me = b.turn; val you = 3 - me; val c = b.cells; val tmp = IntArray(4); var a1 = 0; var a2 = 0; var d1 = 0; var d2 = 0
        val near = BooleanArray(225)
        for (p in 0 until 225) if (c[p] != 0) { val x = p % N; val y = p / N; for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy; if (xx in 0 until N && yy in 0 until N && c[yy * N + xx] == 0) near[yy * N + xx] = true } }
        for (p in 0 until 225) if (near[p]) { val a = worthAt(c, p, me, tmp); val d = worthAt(c, p, you, tmp); if (a > a1) { a2 = a1; a1 = a } else if (a > a2) a2 = a; if (d > d1) { d2 = d1; d1 = d } else if (d > d2) d2 = d }
        if (a1 >= 1_000_000) return WIN / 2
        if (d1 >= 1_000_000 && d2 >= 1_000_000) return -WIN / 2
        return a1 + a2 / 3 - (d1 * 7 / 10) - d2 / 4
    }

    private class Mind(private val clock: SearchClock, private val width: Int) {
        private var nodes = 0; var out = false
        fun look(b: FiveStonesBoard, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            if (nodes++ and 63 == 0 && clock.late()) out = true
            if (out) return 0
            if (b.winner != 0) return -(WIN - ply)
            if (b.full()) return 0
            if (depth <= 0) return value(b)
            val all = candidates(b); if (all.isEmpty()) return 0
            if (all[0].second >= 1_000_000 && worthAt(b.cells, all[0].first, b.turn) >= 1_000_000) return WIN - ply - 1
            var alpha = alpha0; var best = -WIN * 2
            for ((p, _) in all.take(width)) {
                b.play(p); val v = -look(b, depth - 1, -beta, -alpha, ply + 1); b.undo(); if (out) return 0
                if (v > best) { best = v; if (v > alpha) { alpha = v; if (alpha >= beta) break } }
            }
            return best
        }
    }

    /** Wins by fours alone: every move makes four, so the other side must answer at one point. Returns the first move, or -1. */
    fun vcf(b: FiveStonesBoard, depth: Int, clock: SearchClock): Int {
        val me = b.turn; val tmp = IntArray(4)
        fun go(d: Int): Boolean {
            if (clock.late()) return false
            val all = candidates(b, 0f)
            for ((p, _) in all) { shapesAt(b.cells, p, me, tmp); if (tmp.any { it == FIVE }) return true }
            // The other side's five would come first.
            val you = 3 - me; for ((p, _) in candidates(b, 0f)) { shapesAt(b.cells, p, you, tmp); if (tmp.any { it == FIVE }) return false }
            if (d <= 0) return false
            for ((p, _) in all) {
                shapesAt(b.cells, p, me, tmp); if (tmp.none { it == FOUR || it == FOUR_OPEN }) continue
                b.play(p)
                // The only answer: where we would make five.
                val block = (0 until 225).firstOrNull { q -> b.cells[q] == 0 && run { b.cells[q] = me; val f = five(b.cells, q); b.cells[q] = 0; f } }
                val ok = if (block == null) true else { b.play(block); val r = b.winner == 0 && go(d - 1); b.undo(); r }
                b.undo(); if (ok) return true
            }
            return false
        }
        for ((p, _) in candidates(b, 0f)) {
            shapesAt(b.cells, p, me, tmp); if (tmp.any { it == FIVE }) return p
        }
        for ((p, _) in candidates(b, 0f)) {
            shapesAt(b.cells, p, me, tmp); if (tmp.none { it == FOUR || it == FOUR_OPEN }) continue
            b.play(p); val block = (0 until 225).firstOrNull { q -> b.cells[q] == 0 && run { b.cells[q] = me; val f = five(b.cells, q); b.cells[q] = 0; f } }
            val ok = if (block == null) true else { b.play(block); val r = b.winner == 0 && go(depth - 1); b.undo(); r }
            b.undo(); if (ok) return p
            if (clock.late()) break
        }
        return -1
    }

    class Plan(val careless: Float, val missFive: Float, val blind: Float, val defence: Float, val noise: Float, val depth: Int, val width: Int, val vcf: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .55f, 3 to .30f, 5 to .12f, 8 to 0f),
        missFive = rise(level, 1 to .35f, 3 to .12f, 5 to 0f),
        blind = rise(level, 1 to .65f, 3 to .40f, 6 to .15f, 9 to 0f),
        defence = rise(level, 1 to .25f, 4 to .55f, 8 to .85f, 12 to .92f),
        noise = rise(level, 1 to .90f, 4 to .55f, 8 to .25f, 12 to .12f, 19 to .05f, 23 to 0f),
        depth = when { level <= 7 -> 0; level <= 11 -> 1; level <= 21 -> 2; level <= 28 -> 4; else -> 6 },
        width = when { level <= 16 -> 10; level <= 21 -> 12; else -> 8 },
        vcf = when { level < 13 -> 0; level < 17 -> 6; level < 23 -> 12; level < 29 -> 16; else -> 20 },
        ms = rise(level, 1 to 150f, 12 to 400f, 22 to 700f, 32 to 1300f).toInt()
    )

    /** The computer's point. A beginner likes its own lines and forgets to block; higher up it reads threats, looks ahead, and finds wins by fours. */
    fun think(s: FiveStonesState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729); val clock = SearchClock(p.ms, stop)
        if (b.count == 0) return 112
        val me = b.turn; val you = 3 - me; val tmp = IntArray(4); val all = candidates(b, p.defence)
        all.firstOrNull { worthAt(b.cells, it.first, me, tmp) >= 1_000_000 }?.let { if (rng.nextFloat() >= p.missFive) return it.first }
        all.firstOrNull { worthAt(b.cells, it.first, you, tmp) >= 1_000_000 }?.let { if (rng.nextFloat() >= p.blind) return it.first }
        if (rng.nextFloat() < p.careless) { val near = all.take(24); return near[rng.nextInt(near.size)].first }
        if (p.vcf > 0) vcf(b, p.vcf, SearchClock(p.ms / 2, stop)).let { if (it >= 0) return it }
        if (p.depth == 0) {
            // Greedy, with a wobble that shrinks as the level rises; a blind beginner sometimes forgets the other side's lines.
            val forget = rng.nextFloat() < p.blind
            val scored = all.take(14).map { (q, v) -> q to (if (forget) worthAt(b.cells, q, me, tmp).toFloat() else v.toFloat()) * (1f + (rng.nextFloat() - .5f) * 2f * p.noise) }
            return scored.maxBy { it.second }.first
        }
        val mind = Mind(clock, p.width); var list = all.take(p.width).map { it.first }; var best = list[0]
        // Depths 1, 2, then 4: an even depth ends on the other side's reply, which keeps the reading honest.
        for (d in (1..p.depth).filter { it <= 2 || it % 2 == 0 }) {
            val scores = ArrayList<Pair<Int, Int>>(); var alpha = -WIN * 2
            for (q in list) { b.play(q); val v = -mind.look(b, d - 1, -WIN * 2, -alpha + 1, 1); b.undo(); if (mind.out) break; scores += q to (v + if (p.noise > 0f) (rng.nextFloat() * p.noise * 2000).toInt() else 0); if (v > alpha) alpha = v }
            // A depth cut short only counts if the last best point was read again at this depth (it is read first).
            if (scores.isNotEmpty() && (!mind.out || scores.any { it.first == best })) best = scores.maxBy { it.second }.first
            if (mind.out) break
            list = scores.sortedByDescending { it.second }.map { it.first }
        }
        return best
    }
    fun hint(s: FiveStonesState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 30, stop)

    fun play(s: FiveStonesState, p: Int) = s.copy(moves = s.moves + p)
    fun undo(s: FiveStonesState): FiveStonesState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: FiveStonesState) = if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0
    private fun lastOwn(s: FiveStonesState): Int { var last = -1; s.moves.indices.forEach { i -> if ((i % 2 == 0) == s.black) last = i }; return last }

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = FiveStonesState(level, black = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: FiveStonesState, youWon: Boolean?, seed: Int) = FiveStonesState(s.level, black = if (s.friend) true else !s.black, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: FiveStonesState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: FiveStonesState, level: Int = s.level) = 120 + level * 40 + (225 - s.moves.size) - s.helps.coerceAtMost(8) * 15
}
