package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * One board of pipes. [answer] holds the whole path of each colour; its ends are the two dots. [lines] is what the player has drawn,
 * each starting at one of the dots. [past] and [next] are earlier and later [lines] for undo and redo.
 */
@Serializable
data class FlowState(
    val level: Int, val seed: Int, val endless: Boolean, val n: Int, val answer: List<List<Int>>,
    val lines: List<List<Int>> = answer.map { emptyList() }, val past: List<List<List<Int>>> = emptyList(), val next: List<List<List<Int>>> = emptyList(),
    val strokes: Int = 0, val hints: Int = 0, val done: Int = 0, val points: Int = 0
) {
    val colours get() = answer.size
    /** The colour of the dot on a cell, or -1. */
    fun dot(i: Int) = answer.indexOfFirst { it.first() == i || it.last() == i }
    fun joined(c: Int) = lines[c].size > 1 && lines[c].last().let { it == answer[c].first() || it == answer[c].last() }
}

/** The next step: colour [colour] goes on from [from] through [path]. With [wrong], [path] is the part to take back. */
data class FlowHint(val words: String, val colour: Int, val from: Int, val path: List<Int>, val wrong: Boolean = false)

object Flow {
    val Names = listOf("red", "blue", "yellow", "green", "orange", "pink", "turquoise", "purple", "brown", "white", "lime", "navy")
    const val SMALLEST = 5; const val LARGEST = 10

    fun near(n: Int, i: Int): List<Int> = buildList { val x = i % n; val y = i / n; if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y > 0) add(i - n); if (y < n - 1) add(i + n) }

    // ---------- making boards ----------
    /** Fills the board with [k] winding paths: starts with a snake cut into pieces, then paths keep taking end cells from each other. */
    private fun cover(n: Int, k: Int, rng: Random): List<List<Int>> {
        val snake = List(n * n) { i -> val y = i / n; val x = i % n; y * n + if (y % 2 == 0) x else n - 1 - x }; val paths = ArrayList<ArrayDeque<Int>>(); var at = 0
        for (c in 0 until k) { val size = n * n / k + if (c < n * n % k) 1 else 0; paths.add(ArrayDeque(snake.subList(at, at + size))); at += size }
        val own = IntArray(n * n); paths.forEachIndexed { c, p -> p.forEach { own[it] = c } }; val near = List(n * n) { near(n, it) }; val longest = n * n / k * 2
        repeat(n * n * 40) {
            val c = rng.nextInt(k); val a = paths[c]; if (a.size <= 3) return@repeat
            val head = rng.nextBoolean(); val u = if (head) a.first() else a.last(); val v = near[u][rng.nextInt(near[u].size)]; val d = own[v]; if (d == c) return@repeat
            val b = paths[d]; if (b.size >= longest || v != b.first() && v != b.last() || near[u].count { own[it] == d } != 1) return@repeat
            if (head) a.removeFirst() else a.removeLast(); if (v == b.first()) b.addFirst(u) else b.addLast(u); own[u] = d
        }
        return paths.map { it.toList() }
    }

    /** A small table from a packed row of plugs to the number of ways (never more than 2). */
    private class Ways(size: Int = 1 shl 12) {
        var keys = LongArray(size) { -1 }; var ways = ByteArray(size); var used = 0
        fun add(k: Long, w: Int) { if (used * 2 >= keys.size) grow(); var i = slot(k, keys); while (keys[i] != -1L && keys[i] != k) i = (i + 1) and (keys.size - 1); if (keys[i] == -1L) { keys[i] = k; used++; ways[i] = w.toByte() } else ways[i] = minOf(2, ways[i] + w).toByte() }
        private fun slot(k: Long, t: LongArray): Int { var h = k * -7046029254386353131L; h = h xor (h ushr 32); return h.toInt() and (t.size - 1) }
        private fun grow() { val k = keys; val w = ways; keys = LongArray(k.size * 2) { -1 }; ways = ByteArray(k.size * 2); used = 0; for (i in k.indices) if (k[i] != -1L) add(k[i], w[i].toInt()) }
        fun clear() { keys.fill(-1); used = 0 }
    }

    /**
     * How many ways there are to fill the whole board (stops counting at 2). Goes through the cells one by one and keeps, for the border
     * between done and not done, what comes through each edge: nothing, a colour, or one of a pair of loose ends.
     */
    fun count(n: Int, ends: Map<Int, Int>): Int {
        val loose = 13; var now = Ways(); var then = Ways(); now.add(0L, 1); val p = IntArray(n + 1); val name = IntArray(32)
        fun pack(): Long { name.fill(0); var m = loose; var k = 0L; for (j in 0..n) { var v = p[j]; if (v >= loose) { if (name[v] == 0) name[v] = m++; v = name[v] }; k = k or (v.toLong() shl (j * 5)) }; return k }
        for (y in 0 until n) {
            for (x in 0 until n) {
                val dot = ends[y * n + x] ?: 0; val down = y < n - 1; val right = x < n - 1; then.clear()
                for (slot in now.keys.indices) {
                    val key = now.keys[slot]; if (key == -1L) continue; val w = now.ways[slot].toInt()
                    for (j in 0..n) p[j] = ((key ushr (j * 5)) and 31L).toInt()
                    val a = p[x]; val b = p[x + 1]
                    fun put(l: Int, r: Int) { if (l != 0 && !down || r != 0 && !right) return; p[x] = l; p[x + 1] = r; then.add(pack(), w) }
                    fun rename(from: Int, to: Int) { for (j in 0..n) if (p[j] == from) p[j] = to }
                    val one = if (a != 0) a else b
                    if (dot != 0) {
                        if (a != 0 && b != 0) continue
                        if (one == 0) { put(dot, 0); put(0, dot) } else if (one < loose) { if (one == dot) put(0, 0) } else { p[x] = 0; p[x + 1] = 0; rename(one, dot); put(0, 0) }
                    } else if (a != 0 && b != 0) {
                        if (a == b) { if (a < loose) put(0, 0) } else if (a >= loose || b >= loose) { val go = if (a >= loose) a else b; val stay = if (a >= loose) b else a; p[x] = 0; p[x + 1] = 0; rename(go, stay); put(0, 0) }
                    } else if (one != 0) { put(one, 0); put(0, one) }
                    else put(30, 30)
                }
                val t = now; now = then; then = t; if (now.used == 0) return 0
            }
            then.clear(); for (slot in now.keys.indices) if (now.keys[slot] != -1L) then.add((now.keys[slot] shl 5) and ((1L shl ((n + 1) * 5)) - 1), now.ways[slot].toInt()); val t = now; now = then; then = t
        }
        for (i in now.keys.indices) if (now.keys[i] == 0L) return now.ways[i].toInt()
        return 0
    }
    fun ends(answer: List<List<Int>>) = buildMap { answer.forEachIndexed { c, p -> put(p.first(), c + 1); put(p.last(), c + 1) } }

    fun sizeFor(level: Int) = when { level <= 5 -> 5; level <= 15 -> 6; level <= 30 -> 7; level <= 50 -> 8; level <= 80 -> 9; else -> 8 + level % 3 }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = sizeFor(level), done: Int = 0, points: Int = 0): FlowState {
        val rng = Random(seed)
        while (true) {
            val k = if (size > 5 && rng.nextInt(3) == 0) size - 1 else size; val paths = cover(size, k, rng)
            // A path beside itself could be shortened, and too many straight ones are dull.
            if (paths.count { p -> p.size > 3 && near(size, p.first()).contains(p.last()) } > 0 || paths.count { p -> val d = p[1] - p[0]; (2 until p.size).all { p[it] - p[it - 1] == d } } > k / 3) continue
            if (count(size, ends(paths)) == 1) return FlowState(level, seed, endless, size, paths.shuffled(rng), done = done, points = points)
        }
    }

    // ---------- drawing ----------
    /** Which colour fills each cell right now, or -1. */
    fun owners(s: FlowState): IntArray = IntArray(s.n * s.n) { -1 }.also { o -> s.lines.forEachIndexed { c, l -> l.forEach { o[it] = c } } }

    /** The finger goes down on [cell]: gives the colour it picks up, or null when there is nothing. */
    fun begin(s: FlowState, cell: Int): Pair<Int, List<List<Int>>>? {
        val d = s.dot(cell); if (d >= 0) return d to s.lines.toMutableList().also { it[d] = listOf(cell) }
        val c = s.lines.indexOfFirst { cell in it }; if (c < 0) return null
        return c to s.lines.toMutableList().also { it[c] = it[c].subList(0, it[c].indexOf(cell) + 1) }
    }

    /** The finger moves to [target]. [base] are the lines from before the stroke, so a crossed pipe comes back when the finger goes back. */
    fun extend(s: FlowState, base: List<List<Int>>, now: List<List<Int>>, c: Int, target: Int): List<List<Int>> {
        val n = s.n; var line = now[c]; if (line.isEmpty()) return now
        fun ended() = line.size > 1 && s.dot(line.last()) == c
        if (target in line) line = line.subList(0, line.indexOf(target) + 1)
        else repeat(n * 2) {
            val at = line.last(); if (at == target || ended()) return@repeat
            val dx = target % n - at % n; val dy = target / n - at / n; val sx = at + if (dx > 0) 1 else -1; val sy = at + if (dy > 0) n else -n
            fun ok(q: Int) = q in line || s.dot(q).let { it == -1 || it == c }
            val first = if (abs(dx) >= abs(dy)) sx else sy; val second = if (dx != 0 && dy != 0) (if (first == sx) sy else sx) else -1
            val go = if (ok(first)) first else if (second >= 0 && ok(second)) second else return@repeat
            line = if (go in line) line.subList(0, line.indexOf(go) + 1) else line + go
        }
        val mine = line.toSet()
        return base.mapIndexed { k, l -> if (k == c) line else { val cut = l.indexOfFirst { it in mine }; if (cut < 0) l else if (cut < 2) emptyList() else l.subList(0, cut) } }
    }

    /** The finger lifts: keeps [lines] as one move. A lone dot is nothing. */
    fun commit(s: FlowState, lines: List<List<Int>>, helped: Boolean = false): FlowState { val clean = lines.map { if (it.size < 2) emptyList() else it }; return if (clean == s.lines) s else s.copy(lines = clean, past = (s.past + listOf(s.lines)).takeLast(60), next = emptyList(), strokes = s.strokes + if (helped) 0 else 1) }
    fun undo(s: FlowState) = if (s.past.isEmpty()) s else s.copy(lines = s.past.last(), past = s.past.dropLast(1), next = s.next + listOf(s.lines))
    fun redo(s: FlowState) = if (s.next.isEmpty()) s else s.copy(lines = s.next.last(), next = s.next.dropLast(1), past = s.past + listOf(s.lines))
    fun joined(s: FlowState) = s.lines.indices.count { s.joined(it) }
    fun won(s: FlowState) = joined(s) == s.colours && s.lines.sumOf { it.size } == s.n * s.n
    fun stars(s: FlowState) = when { s.hints == 0 && s.strokes <= s.colours * 2 -> 3; s.hints <= 2 -> 2; else -> 1 }
    fun score(s: FlowState) = (s.n * s.n * 6 + 100 - s.hints * 25 - maxOf(0, s.strokes - s.colours) * 3).coerceAtLeast(60)

    // ---------- hints ----------
    fun hint(s: FlowState): FlowHint? {
        val n = s.n
        fun way(c: Int, from: Int) = if (s.answer[c].first() == from) s.answer[c] else s.answer[c].reversed()
        fun said(c: Int) = Names[c].replaceFirstChar { it.uppercase() }
        for (c in s.lines.indices) { val l = s.lines[c]; if (l.isEmpty()) continue; val good = way(c, l.first()); val same = l.indices.firstOrNull { it >= good.size || good[it] != l[it] } ?: continue; return FlowHint("${said(c)} goes wrong here. Take it back to the last good square.", c, l[same - 1], l.subList(same, l.size), true) }
        val own = owners(s); val open = s.lines.indices.filter { !s.joined(it) }; if (open.isEmpty()) return null
        // Where each unfinished colour can go on: the tip of its line, or either dot.
        class Tip(val c: Int, val at: Int, val goal: Int)
        val tips = open.flatMap { c -> val a = s.answer[c].first(); val b = s.answer[c].last(); val l = s.lines[c]; if (l.isEmpty()) listOf(Tip(c, a, b), Tip(c, b, a)) else listOf(Tip(c, l.last(), if (l.first() == a) b else a)) }
        val ends = tips.flatMap { listOf(it.at, it.goal) }.toSet()
        fun free(i: Int) = own[i] < 0 && s.dot(i) < 0
        for (t in tips) {
            val path = mutableListOf<Int>(); var at = t.at
            while (at != t.goal) { val ways = near(n, at).filter { (free(it) || it == t.goal) && it !in path }; if (ways.size != 1) break; at = ways[0]; path += at }
            if (path.isNotEmpty()) return FlowHint("${said(t.c)} has only one way to go from here.", t.c, t.at, path)
        }
        for (i in own.indices) if (free(i)) { val ways = near(n, i).filter { free(it) || it in ends }; if (ways.size == 2) { val t = tips.firstOrNull { it.at in ways } ?: continue; return FlowHint("This square has only two ways in, and ${Names[t.c]} holds one. So ${Names[t.c]} must go through it.", t.c, t.at, listOf(i)) } }
        val t = tips.minBy { t -> way(t.c, s.lines[t.c].firstOrNull() ?: t.at).let { it.size - maxOf(1, s.lines[t.c].size) } }; val whole = way(t.c, s.lines[t.c].firstOrNull() ?: t.at)
        return FlowHint("Take ${Names[t.c]} this way. Any other way blocks a pipe or leaves a square empty.", t.c, t.at, whole.subList(maxOf(1, s.lines[t.c].size), whole.size))
    }
    fun follow(s: FlowState, h: FlowHint): FlowState {
        val l = s.lines[h.colour]; val to = if (h.wrong) l.subList(0, l.size - h.path.size) else (l.ifEmpty { listOf(h.from) }) + h.path; val mine = to.toSet()
        return commit(s, s.lines.mapIndexed { c, q -> if (c == h.colour) to else { val cut = q.indexOfFirst { it in mine }; if (cut < 0) q else q.subList(0, cut) } }, true)
    }
}
