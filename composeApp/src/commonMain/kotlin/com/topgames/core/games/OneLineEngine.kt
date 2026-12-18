package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Line: dots joined by lines. Draw every line in one go, from dot to dot, without going over a line twice.
 * Dots sit on a grid: [xs] and [ys] in tenths of a step. Each line joins dots [a] and [b] and must be drawn [times] times
 * (a double line twice); a one-way line ([way] 1) may only be drawn from a to b. [path] is the dots drawn through so far.
 */
@Serializable
data class OneLineState(
    val level: Int, val endless: Boolean, val xs: List<Int>, val ys: List<Int>, val a: List<Int>, val b: List<Int>, val times: List<Int>, val way: List<Int>,
    val name: String = "", val path: List<Int> = emptyList(), val ahead: List<Int> = emptyList(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object OneLine {
    fun lines(s: OneLineState) = s.a.size
    /** The line between dots [p] and [q], or -1. */
    fun lineOf(s: OneLineState, p: Int, q: Int): Int { for (i in s.a.indices) if (s.a[i] == p && s.b[i] == q || s.a[i] == q && s.b[i] == p) return i; return -1 }
    /** How many more times each line must still be drawn. */
    fun left(s: OneLineState): IntArray { val l = s.times.toIntArray(); for (k in 1 until s.path.size) { val i = lineOf(s, s.path[k - 1], s.path[k]); if (i >= 0) l[i]-- }; return l }
    fun end(s: OneLineState) = s.path.lastOrNull() ?: -1
    /** Can the pen go on from its end to dot [to]? Before the first dot is down any dot may start. */
    fun canGo(s: OneLineState, to: Int, left: IntArray = left(s)): Boolean {
        val from = end(s); if (from < 0) return to in s.xs.indices
        val i = lineOf(s, from, to); if (i < 0 || left[i] <= 0) return false
        return s.way[i] == 0 || s.a[i] == from
    }
    fun go(s: OneLineState, to: Int): OneLineState = if (canGo(s, to)) s.copy(path = s.path + to, ahead = if (s.ahead.lastOrNull() == to) s.ahead.dropLast(1) else emptyList()) else s
    fun undo(s: OneLineState): OneLineState = if (s.path.isEmpty()) s else s.copy(path = s.path.dropLast(1), ahead = s.ahead + s.path.last())
    fun redo(s: OneLineState): OneLineState = s.ahead.lastOrNull()?.let { to -> if (canGo(s, to)) s.copy(path = s.path + to, ahead = s.ahead.dropLast(1)) else s } ?: s
    fun restart(s: OneLineState) = s.copy(path = emptyList(), ahead = emptyList())
    fun solved(s: OneLineState) = s.path.size > 1 && left(s).all { it == 0 }
    /** Where the pen can go from its end. */
    fun ways(s: OneLineState, left: IntArray = left(s)): List<Int> { val from = end(s); if (from < 0) return s.xs.indices.toList()
        return s.a.indices.filter { left[it] > 0 && (s.a[it] == from || s.b[it] == from) && (s.way[it] == 0 || s.a[it] == from) }.map { if (s.a[it] == from) s.b[it] else s.a[it] } }
    fun stuck(s: OneLineState) = s.path.isNotEmpty() && !solved(s) && ways(s).isEmpty()

    fun stars(s: OneLineState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: OneLineState) = (s.times.sum() * 6 - s.hints * 10).coerceAtLeast(10)

    /** The rest of the drawing from the pen's end, dot by dot, or null when it cannot be finished from here (or the search ran long). */
    fun finish(s: OneLineState, budget: Int = 600_000): List<Int>? {
        val left = left(s); val total = left.sum(); if (total == 0) return emptyList()
        val starts = if (s.path.isEmpty()) {
            // Begin at a dot with an odd number of lines if there is one; otherwise anywhere.
            val deg = IntArray(s.xs.size); for (i in s.a.indices) { deg[s.a[i]] += s.times[i]; deg[s.b[i]] += s.times[i] }
            val outs = IntArray(s.xs.size); for (i in s.a.indices) if (s.way[i] == 1) outs[s.a[i]] += s.times[i]
            s.xs.indices.sortedByDescending { (deg[it] % 2) * 10 + outs[it] }
        } else listOf(end(s))
        var steps = 0
        val out = ArrayList<Int>()
        // Places already found to lead nowhere: where the pen is and what is left to draw.
        val dead = HashSet<String>()
        fun dfs(at: Int, rest: Int): Boolean {
            if (rest == 0) return true; if (++steps > budget) return false
            val key = at.toString() + ":" + left.joinToString("")
            if (key in dead) return false
            // Lines that would cut the drawing in two are taken last (the old rule of bridges), so most searches go straight through.
            val opts = s.a.indices.filter { left[it] > 0 && (s.a[it] == at || s.b[it] == at) && (s.way[it] == 0 || s.a[it] == at) }
                .sortedBy { i -> left[i] -= 1; val cut = !joined(s, left, if (s.a[i] == at) s.b[i] else s.a[i]); left[i] += 1; if (cut) 1 else 0 }
            for (i in opts) { val to = if (s.a[i] == at) s.b[i] else s.a[i]; left[i]--; out += to; if (dfs(to, rest - 1)) return true; out.removeAt(out.size - 1); left[i]++; if (steps > budget) return false }
            dead += key; return false
        }
        for (st in starts) { out.clear(); if (s.path.isEmpty()) out += st; if (dfs(st, total)) return out.toList(); if (steps > budget) return null }
        return null
    }
    /** True when every line still to draw can be reached from dot [from]. */
    private fun joined(s: OneLineState, left: IntArray, from: Int): Boolean {
        if (left.all { it == 0 }) return true
        val seen = BooleanArray(s.xs.size); seen[from] = true; val q = ArrayDeque(listOf(from))
        while (q.isNotEmpty()) { val p = q.removeFirst(); for (i in s.a.indices) if (left[i] > 0) { val o = if (s.a[i] == p) s.b[i] else if (s.b[i] == p) s.a[i] else -1; if (o >= 0 && !seen[o]) { seen[o] = true; q.addLast(o) } } }
        return s.a.indices.all { left[it] == 0 || seen[s.a[it]] }
    }

    fun hint(s: OneLineState): LogicHint? {
        if (solved(s)) return null
        val rest = finish(s)
        if (rest == null || rest.isEmpty()) return LogicHint("From here the drawing can't be finished. Take a few lines back and try another way.", emptySet(), wrong = true)
        return if (s.path.isEmpty()) LogicHint("Start at the glowing dot and draw along the glowing line.", setOf(rest[0]), put = rest.getOrElse(1) { rest[0] })
        else LogicHint("Draw the glowing line next.", setOf(end(s)), put = rest[0])
    }

    // ==================== MAKING ====================

    private fun pic(name: String, dots: String, lines: String, double: String = "", oneWay: String = ""): OneLineState {
        val d = dots.split(" ").map { it.split(",").let { (x, y) -> (x.toFloat() * 10).toInt() to (y.toFloat() * 10).toInt() } }
        val l = lines.split(" ").map { it.split("-").let { (p, q) -> p.toInt() to q.toInt() } }
        val dbl = double.split(" ").filter { it.isNotEmpty() }.map { it.toInt() }.toSet(); val one = oneWay.split(" ").filter { it.isNotEmpty() }.map { it.toInt() }.toSet()
        return OneLineState(0, false, d.map { it.first }, d.map { it.second }, l.map { it.first }, l.map { it.second }, l.indices.map { if (it in dbl) 2 else 1 }, l.indices.map { if (it in one) 1 else 0 }, name)
    }
    /** The first few levels: drawings everyone knows. */
    val Pictures: List<OneLineState> = listOf(
        pic("a triangle", "1,0 0,2 2,2", "0-1 1-2 2-0"),
        pic("a kite", "1,0 0,1 2,1 1,3", "0-1 0-2 1-2 1-3 2-3"),
        pic("an arrow", "0,1 2,1 1.3,0.3 1.3,1.7", "0-1 1-2 1-3 2-3"),
        pic("a little house", "1,0 0,1 2,1 0,3 2,3", "0-1 0-2 1-2 1-3 2-4 3-4 1-4 2-3"),
        pic("a star", "1,0 1.6,1.9 0,0.7 2,0.7 0.4,1.9", "0-1 1-2 2-3 3-4 4-0"),
        pic("a fish", "0,0.5 0,1.5 1,1 2,0 3,1 2,2 1.5,1", "0-1 1-2 2-0 2-3 3-4 4-5 5-2 3-6 6-5"),
        pic("a bow tie", "0,0 0,2 1,1 2,0 2,2", "0-1 1-2 2-0 2-3 3-4 4-2"),
        pic("a boat", "1,0 1,2 0,2 2,2 0.5,3 1.5,3 2,1", "0-1 0-6 6-1 1-2 1-3 2-4 4-5 5-3"),
    )

    /** Level plan: the pictures first, then drawings that grow; double lines come in, then one-way lines. */
    fun plan(level: Int): IntArray {
        val l = (level - Pictures.size - 1).coerceAtLeast(0)
        val cols = (3 + l / 6).coerceAtMost(5); val rows = (4 + l / 5).coerceAtMost(6)
        val lines = (8 + l * 2 / 3).coerceAtMost(cols * rows + 4)
        val doubles = if (level >= 14) 1 + (level - 14) / 12 else 0; val ways = if (level >= 22) 1 + (level - 22) / 10 else 0
        return intArrayOf(cols, rows, lines, doubles.coerceAtMost(3), ways.coerceAtMost(4))
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: IntArray? = null, done: Int = 0, points: Int = 0): OneLineState {
        if (size == null && level in 1..Pictures.size) return Pictures[level - 1].copy(level = level, endless = endless, done = done, points = points)
        val (cols, rows, lines, doubles, ways) = (size ?: plan(level)).let { listOf(it[0], it[1], it[2], it[3], it[4]) }
        val rng = Random(seed)
        while (true) { val s = walk(cols, rows, lines, doubles, ways, rng) ?: continue; return s.copy(level = level, endless = endless, done = done, points = points) }
    }
    /** Endless: [size] 0 small, 1 middle, 2 big, 3 growing. */
    fun endless(seed: Int, size: Int, done: Int, points: Int): OneLineState {
        val dims = when (size) { 0 -> intArrayOf(3, 4, 9, 0, 0); 1 -> intArrayOf(4, 5, 15, 1, 1); 2 -> intArrayOf(5, 6, 22, 2, 2); else -> plan(Pictures.size + 4 + done * 2) }
        return new(1, seed, true, dims, done, points)
    }

    /**
     * Makes a drawing by drawing it: a pen wanders over a grid of dots, straight or slanting, and every stroke becomes a line.
     * So there is always a way to draw it in one go. Slanting lines never cross each other; a few strokes go back over a line (a double line);
     * a few become one-way, in the direction the pen went.
     */
    private fun walk(cols: Int, rows: Int, lines: Int, doubles: Int, ways: Int, rng: Random): OneLineState? {
        fun id(x: Int, y: Int) = y * cols + x
        val used = HashMap<Long, Int>(); fun key(p: Int, q: Int) = minOf(p, q).toLong() * 10_000 + maxOf(p, q)
        val firstDir = HashMap<Long, Int>()
        var at = id(rng.nextInt(cols), rng.nextInt(rows)); val path = arrayListOf(at); var twice = 0; var stall = 0
        while (used.size < lines && stall < 200) {
            val x = at % cols; val y = at / cols
            val moves = ArrayList<Int>()
            for (dx in -1..1) for (dy in -1..1) { if (dx == 0 && dy == 0) continue; val nx = x + dx; val ny = y + dy; if (nx !in 0 until cols || ny !in 0 until rows) continue
                val to = id(nx, ny); val k = key(at, to); val n = used[k] ?: 0
                if (n >= 1 && (twice >= doubles || n >= 2 || rng.nextFloat() > .25f)) continue
                if (dx != 0 && dy != 0 && used.containsKey(key(id(x + dx, y), id(x, y + dy)))) continue
                // Slanting lines are fewer than straight ones, so the drawing stays tidy.
                if (dx != 0 && dy != 0 && rng.nextFloat() < .45f) continue
                moves += to }
            if (moves.isEmpty()) { stall++; if (path.size > 1 && stall % 20 == 0) return null; continue }
            val to = moves[rng.nextInt(moves.size)]; val k = key(at, to); val n = used[k] ?: 0
            if (n == 1) twice++ else firstDir[k] = at
            used[k] = n + 1; path += to; at = to; stall = 0
        }
        if (used.size < lines * 3 / 4 || twice < doubles) return null
        // Keep only the dots used, numbered in order.
        val dotIds = path.distinct(); val index = dotIds.withIndex().associate { it.value to it.index }
        val keys = used.keys.toList(); val deg = IntArray(dotIds.size)
        for (k in keys) { val p = (k / 10_000).toInt(); val q = (k % 10_000).toInt(); deg[index.getValue(p)] += used.getValue(k); deg[index.getValue(q)] += used.getValue(k) }
        // A drawing that is only a single loop or a single line is too easy.
        if (deg.count { it >= 3 } < 2) return null
        val singles = keys.filter { used[it] == 1 }.shuffled(rng).take(ways).toSet()
        val a = ArrayList<Int>(); val b = ArrayList<Int>(); val times = ArrayList<Int>(); val way = ArrayList<Int>()
        for (k in keys) {
            val p = (k / 10_000).toInt(); val q = (k % 10_000).toInt()
            if (k in singles) { val from = firstDir.getValue(k); val to = if (from == p) q else p; a += index.getValue(from); b += index.getValue(to); way += 1 }
            else { a += index.getValue(p); b += index.getValue(q); way += 0 }
            times += used.getValue(k)
        }
        return OneLineState(0, false, dotIds.map { (it % cols) * 10 }, dotIds.map { (it / cols) * 10 }, a, b, times, way)
    }
}
