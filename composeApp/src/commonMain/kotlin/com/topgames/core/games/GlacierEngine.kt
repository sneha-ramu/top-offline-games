package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Ice Slide on a frozen lake of [w] by [h] squares. [map] holds what each square is (see [Glacier.ICE] and friends); [cells] holds
 * one number, where the penguin rests. A slide goes on until a rock or the shore stops the penguin, or it rests on snow.
 * Sliding into a hole is a splash: the penguin climbs back where it started and nothing is counted. Touching the fish wins.
 * [par] is the fewest slides to the fish from the start, found by searching every way.
 */
@Serializable
data class GlacierState(
    val level: Int, val grade: Int, val endless: Boolean, val w: Int, val h: Int,
    val map: List<Int>, val start: Int, val par: Int, val cells: List<Int> = listOf(start),
    val moves: Int = 0, val log: GridLog = GridLog(), val hints: Int = 0, val splashes: Int = 0, val done: Int = 0, val points: Int = 0
)

/** Where a slide ends: [path] every square passed, last one included. [how] is [Glacier.REST], [Glacier.SPLASH] or [Glacier.FISH]. */
class GlacierSlide(val path: List<Int>, val end: Int, val how: Int, val why: Int)

object Glacier {
    const val ICE = 0; const val ROCK = 1; const val SNOW = 2; const val HOLE = 3; const val FISH = 4
    const val REST = 0; const val SPLASH = 1; const val FISH_GOT = 2
    /** Why a slide stopped: against a rock, on snow, at the shore, in a hole, at the fish, or it didn't move. */
    const val BY_ROCK = 0; const val BY_SNOW = 1; const val BY_SHORE = 2; const val BY_HOLE = 3; const val BY_FISH = 4; const val NOT_AT_ALL = 5
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")
    val Ways = listOf("up", "right", "down", "left")
    private val DX = intArrayOf(0, 1, 0, -1); private val DY = intArrayOf(-1, 0, 1, 0)

    fun at(s: GlacierState) = s.cells[0]
    fun won(s: GlacierState) = s.map[at(s)] == FISH
    fun fish(s: GlacierState) = s.map.indexOf(FISH)
    fun stars(s: GlacierState) = when { s.moves <= s.par -> 3; s.moves <= s.par + maxOf(2, s.par / 3) -> 2; else -> 1 }
    fun score(s: GlacierState) = (s.par * 25 + 60 + s.grade * 40 - (s.moves - s.par).coerceAtLeast(0) * 6 - s.hints * 15).coerceAtLeast(30)

    /** Slides from [from] towards [d] on a lake [w] by [h]. */
    fun slide(w: Int, h: Int, map: List<Int>, from: Int, d: Int): GlacierSlide {
        var i = from; val path = ArrayList<Int>()
        while (true) {
            val x = i % w + DX[d]; val y = i / w + DY[d]
            if (x !in 0 until w || y !in 0 until h) return GlacierSlide(path, i, REST, if (path.isEmpty()) NOT_AT_ALL else BY_SHORE)
            val j = y * w + x
            when (map[j]) {
                ROCK -> return GlacierSlide(path, i, REST, if (path.isEmpty()) NOT_AT_ALL else BY_ROCK)
                HOLE -> { path += j; return GlacierSlide(path, from, SPLASH, BY_HOLE) }
                FISH -> { path += j; return GlacierSlide(path, j, FISH_GOT, BY_FISH) }
                SNOW -> { path += j; return GlacierSlide(path, j, REST, BY_SNOW) }
                else -> { path += j; i = j }
            }
        }
    }
    fun slide(s: GlacierState, d: Int) = slide(s.w, s.h, s.map, at(s), d)

    /** Plays a slide. A splash is counted apart and changes nothing else; a slide that can't move does nothing. */
    fun move(s: GlacierState, d: Int): GlacierState {
        if (won(s)) return s
        val r = slide(s, d)
        if (r.how == SPLASH) return s.copy(splashes = s.splashes + 1)
        if (r.end == at(s)) return s
        val (c, l) = s.log.move(s.cells, mapOf(0 to r.end)); return s.copy(cells = c, log = l, moves = s.moves + 1)
    }
    fun undo(s: GlacierState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves - 1) } ?: s
    fun redo(s: GlacierState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves + 1) } ?: s
    fun restart(s: GlacierState) = if (at(s) == s.start) s else s.log.move(s.cells, mapOf(0 to s.start)).let { (c, l) -> s.copy(cells = c, log = l, moves = 0) }

    // ==================== SEARCHING ====================

    /** Fewest slides from every square to the fish (-1 where it can't be reached), by searching backwards from the slides that touch it. */
    fun distances(w: Int, h: Int, map: List<Int>): IntArray {
        val n = w * h; val dist = IntArray(n) { -1 }
        // Slides out of every resting square, then breadth first from the fish backwards.
        val into = Array(n) { ArrayList<Int>() }; val q = ArrayDeque<Int>()
        for (i in 0 until n) { if (map[i] == ROCK || map[i] == HOLE || map[i] == FISH) continue
            for (d in 0..3) { val r = slide(w, h, map, i, d); when (r.how) { FISH_GOT -> if (dist[i] != 1) { dist[i] = 1; q += i }; REST -> if (r.end != i) into[r.end] += i } } }
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (p in into[c]) if (dist[p] < 0) { dist[p] = dist[c] + 1; q += p } }
        return dist
    }

    /** Every resting square reachable from [from] (the fish ends a run). */
    fun reachable(w: Int, h: Int, map: List<Int>, from: Int): Set<Int> {
        val seen = HashSet<Int>(); val q = ArrayDeque<Int>(); seen += from; q += from
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) { val r = slide(w, h, map, c, d); if (r.how == REST && seen.add(r.end)) q += r.end } }
        return seen
    }

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val rocks: Float, val snow: Float, val holes: Float, val least: Int, val most: Int, val grade: Int)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(5, 6, .14f, 0f, 0f, 2 + level, 3 + level, 0)
        level <= 5 -> Plan(6, 7, .14f, .04f, 0f, 4, 5, 0)
        level <= 10 -> Plan(6, 8, .13f, .05f, .03f, 5, 6, 1)
        level % 7 == 0 -> Plan(6, 8, .14f, .05f, .03f, 4, 6, 1)
        level <= 18 -> Plan(7, 9, .13f, .05f, .04f, 6, 8, 1)
        level <= 30 -> Plan(7, 10, .12f, .05f, .05f, 7, 9, 2)
        level <= 45 -> Plan(8, 10, .11f, .05f, .05f, 8, 11, 2)
        else -> Plan(9, 11, .10f, .05f, .06f, 9, 13, 3)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> plan(4); 1 -> plan(12); 2 -> plan(30); else -> plan(50) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): GlacierState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed)
        var best: GlacierState? = null
        for (attempt in 0 until 400) {
            val s = attempt(p, rng, level, endless) ?: continue
            if (s.par >= p.least) return s.copy(done = done, points = points)
            if (best == null || s.par > best.par) best = s
        }
        return best!!.copy(done = done, points = points)
    }

    private fun attempt(p: Plan, rng: Random, level: Int, endless: Boolean): GlacierState? {
        val w = p.w; val h = p.h; val n = w * h; val map = MutableList(n) { ICE }
        for (i in 0 until n) { val r = rng.nextFloat(); map[i] = when { r < p.rocks -> ROCK; r < p.rocks + p.snow -> SNOW; r < p.rocks + p.snow + p.holes -> HOLE; else -> ICE } }
        val starts = (0 until n).filter { map[it] == ICE }; if (starts.isEmpty()) return null
        val start = starts[rng.nextInt(starts.size)]
        val rests = reachable(w, h, map, start); if (rests.size < 4) return null
        // How soon a slide from a reachable square first touches each square: the fish goes on one that takes long.
        val dist = HashMap<Int, Int>(); val q = ArrayDeque<Int>(); dist[start] = 0; q += start
        val touch = IntArray(n) { -1 }
        while (q.isNotEmpty()) { val c = q.removeFirst(); val d = dist.getValue(c); for (k in 0..3) { val r = slide(w, h, map, c, k); for (t in r.path) if (touch[t] < 0 && map[t] == ICE) touch[t] = d + 1; if (r.how == REST && r.end !in dist) { dist[r.end] = d + 1; q += r.end } } }
        val choices = (0 until n).filter { touch[it] in p.least..p.most && it != start }
        val goal = if (choices.isNotEmpty()) choices[rng.nextInt(choices.size)] else (0 until n).filter { touch[it] > 1 }.maxByOrNull { touch[it] } ?: return null
        map[goal] = FISH
        // Never stuck: from every square the penguin can reach, the fish must still be reachable.
        val far = distances(w, h, map); val now = reachable(w, h, map, start)
        if (now.any { far[it] < 0 }) return null
        val par = far[start]; if (par < 1) return null
        return GlacierState(level, p.grade, endless, w, h, map, start, par)
    }

    // ==================== HINTS ====================

    /** The first slide of a shortest way to the fish, and where it stops and why. [LogicHint.put] is the way, [LogicHint.because] the squares passed. */
    fun hint(s: GlacierState): LogicHint? {
        if (won(s)) return null
        val far = distances(s.w, s.h, s.map); val left = far[at(s)]
        if (left < 0) return LogicHint("There is no way to the fish from here. Undo a slide.", setOf(at(s)), wrong = true)
        val d = (0..3).first { val r = slide(s, it); r.how == FISH_GOT && left == 1 || r.how == REST && r.end != at(s) && far[r.end] == left - 1 }
        val r = slide(s, d); val way = Ways[d]
        val words = when (r.why) {
            BY_FISH -> "Slide $way: the fish is straight ahead!"
            BY_ROCK -> "Slide $way until the rock stops you. ${left - 1} more ${if (left == 2) "slide" else "slides"} after that."
            BY_SNOW -> "Slide $way onto the snow: it stops you there. ${left - 1} more ${if (left == 2) "slide" else "slides"} after that."
            else -> "Slide $way to the shore. ${left - 1} more ${if (left == 2) "slide" else "slides"} after that."
        }
        return LogicHint(words, setOf(r.end), r.path.toSet(), put = d)
    }
    fun follow(s: GlacierState, h: LogicHint) = if (h.wrong) undo(s) else move(s, h.put)
}
