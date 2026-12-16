package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Island Bridges board of [w] by [h] squares. [islands] are the squares that hold an island and [need] each island's number.
 * [pairs] lists the islands that see each other along a row or column (as island indices a, b, a < b, flattened in twos).
 * [answer] and [bridges] hold the bridges on each pair: 0, 1 or 2.
 */
@Serializable
data class IslandBridgesState(
    val level: Int, val grade: Int, val w: Int, val h: Int, val endless: Boolean,
    val islands: List<Int>, val need: List<Int>, val pairs: List<Int>, val answer: List<Int>,
    val bridges: List<Int> = List(answer.size) { 0 },
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
) {
    fun a(p: Int) = pairs[2 * p]
    fun b(p: Int) = pairs[2 * p + 1]
}

object IslandBridges {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    /** A board to solve: islands, the pairs that can be bridged, which pairs cross, and each island's pairs. */
    class Map(val w: Int, val h: Int, val islands: List<Int>, val need: List<Int>) {
        val pairs: List<IntArray>
        val crossing: Array<IntArray>
        val mine: Array<IntArray>
        init {
            val at = HashMap<Int, Int>().also { m -> islands.forEachIndexed { k, c -> m[c] = k } }; val ps = ArrayList<IntArray>()
            for ((k, c) in islands.withIndex()) {
                var x = c % w + 1; while (x < w && (c / w * w + x) !in at) x++; if (x < w) ps += intArrayOf(k, at[c / w * w + x]!!)
                var y = c / w + 1; while (y < h && (y * w + c % w) !in at) y++; if (y < h) ps += intArrayOf(k, at[y * w + c % w]!!)
            }
            pairs = ps
            fun cells(p: IntArray): Set<Int> { val a = islands[p[0]]; val b = islands[p[1]]; val step = if (a / w == b / w) 1 else w; return (a + step until b step step).toSet() }
            val span = pairs.map { cells(it) }
            crossing = Array(pairs.size) { i -> pairs.indices.filter { j -> j != i && (islands[pairs[i][0]] / w == islands[pairs[i][1]] / w) != (islands[pairs[j][0]] / w == islands[pairs[j][1]] / w) && span[i].intersect(span[j]).isNotEmpty() }.toIntArray() }
            mine = Array(islands.size) { k -> pairs.indices.filter { pairs[it][0] == k || pairs[it][1] == k }.toIntArray() }
        }
        fun other(p: Int, k: Int) = if (pairs[p][0] == k) pairs[p][1] else pairs[p][0]
        /** The squares a bridge on pair [p] passes over. */
        fun span(p: Int): List<Int> { val a = islands[pairs[p][0]]; val b = islands[pairs[p][1]]; val step = if (a / w == b / w) 1 else w; return (a + step until b step step).toList() }
    }

    // ==================== SOLVING ====================
    // Each pair keeps the least and most bridges it can still have: lo[p]..hi[p].

    /** The capacity, crossing and lonely-group rules until nothing changes. False on a contradiction. */
    private fun simple(m: Map, lo: IntArray, hi: IntArray): Boolean {
        var changed = true
        fun cap(p: Int, l: Int, hh: Int): Boolean { val nl = maxOf(lo[p], l); val nh = minOf(hi[p], hh); if (nl > nh) return false; if (nl != lo[p] || nh != hi[p]) { lo[p] = nl; hi[p] = nh; changed = true }; return true }
        while (changed) {
            changed = false
            for (p in m.pairs.indices) if (lo[p] > 0) for (q in m.crossing[p]) if (!cap(q, 0, 0)) return false
            for (k in m.islands.indices) {
                val ps = m.mine[k]; val most = ps.sumOf { hi[it] }; val least = ps.sumOf { lo[it] }; val n = m.need[k]
                if (most < n || least > n) return false
                for (p in ps) { if (!cap(p, n - (most - hi[p]), n - (least - lo[p]))) return false }
            }
            if (m.islands.size > 2) for (p in m.pairs.indices) {
                // Two islands that would be full with each other, and nothing else, would make a group of their own.
                val a = m.pairs[p][0]; val b = m.pairs[p][1]
                if (m.need[a] == m.need[b] && m.need[a] <= 2 && hi[p] >= m.need[a] && m.need[a] - 1 >= lo[p]) if (!cap(p, 0, m.need[a] - 1)) return false
            }
        }
        return true
    }
    /** Groups that are closed off: islands all full with bridges that are certain, but not everyone. False if so. */
    private fun joined(m: Map, lo: IntArray, hi: IntArray): Boolean {
        // Islands that can still reach each other (hi > 0) must all be one group.
        val seen = BooleanArray(m.islands.size); val todo = ArrayDeque(listOf(0)); seen[0] = true
        while (todo.isNotEmpty()) { val k = todo.removeFirst(); for (p in m.mine[k]) if (hi[p] > 0) { val o = m.other(p, k); if (!seen[o]) { seen[o] = true; todo += o } } }
        return seen.all { it }
    }
    private fun full(m: Map, lo: IntArray, hi: IntArray): Boolean = simple(m, lo, hi) && joined(m, lo, hi)
    private fun trial(m: Map, lo: IntArray, hi: IntArray): Boolean {
        for (p in m.pairs.indices) if (lo[p] < hi[p]) for (v in lo[p]..hi[p]) {
            val l = lo.copyOf(); val hh = hi.copyOf(); l[p] = v; hh[p] = v
            if (!full(m, l, hh)) { if (v == lo[p]) lo[p]++ else if (v == hi[p]) hi[p]-- else continue; return true }
        }
        return false
    }
    /** Solves as far as [skill] allows (0 simple, 1 also trying a pair). Null on a contradiction. */
    fun settle(m: Map, skill: Int): Pair<IntArray, IntArray>? {
        val lo = IntArray(m.pairs.size); val hi = IntArray(m.pairs.size) { p -> minOf(2, m.need[m.pairs[p][0]], m.need[m.pairs[p][1]]) }
        while (true) { if (!full(m, lo, hi)) return null; if (skill < 1 || lo.indices.all { lo[it] == hi[it] } || !trial(m, lo, hi)) return lo to hi }
    }
    private fun solved(m: Map, r: Pair<IntArray, IntArray>?) = r != null && r.first.indices.all { r.first[it] == r.second[it] } && connected(m, r.first)
    fun connected(m: Map, b: IntArray): Boolean {
        val seen = BooleanArray(m.islands.size); val todo = ArrayDeque(listOf(0)); seen[0] = true
        while (todo.isNotEmpty()) { val k = todo.removeFirst(); for (p in m.mine[k]) if (b[p] > 0) { val o = m.other(p, k); if (!seen[o]) { seen[o] = true; todo += o } } }
        return seen.all { it }
    }
    fun hardest(s: IslandBridgesState): Int { val m = Map(s.w, s.h, s.islands, s.need); for (k in 0..1) if (solved(m, settle(m, k))) return k; return -1 }

    /** For tests: how many ways of bridging fit (at most 2). */
    fun answers(s: IslandBridgesState): Int {
        val m = Map(s.w, s.h, s.islands, s.need); var got = 0
        fun go(lo: IntArray, hi: IntArray) {
            if (got >= 2 || !full(m, lo, hi)) return
            val p = lo.indices.firstOrNull { lo[it] < hi[it] }
            if (p == null) { if (connected(m, lo)) got++; return }
            for (v in lo[p]..hi[p]) { val l = lo.copyOf(); val h = hi.copyOf(); l[p] = v; h[p] = v; go(l, h) }
        }
        go(IntArray(m.pairs.size), IntArray(m.pairs.size) { 2 }); return got
    }

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val grade: Int, val skill: Int, val islands: Int, val doubles: Float)
    fun plan(level: Int): Plan = when {
        level <= 4 -> Plan(5, 6, 0, 0, 7, .3f)
        level <= 12 -> Plan(6, 7, 0, 0, 10, .35f)
        level <= 25 -> Plan(7, 8, 1, 0, 14, .4f)
        level % 5 == 0 && level < 90 -> Plan(6, 7, 1, 1, 11, .4f)
        level <= 45 -> Plan(8, 10, 2, 1, 19, .4f)
        level <= 70 -> Plan(9, 11, 3, 1, 24, .45f)
        level <= 100 -> Plan(10, 12, 3, 1, 30, .45f)
        else -> Plan(11, 14, 4, 1, 38, .45f)
    }
    fun sizePlan(n: Int) = when { n <= 6 -> Plan(6, 7, 0, 0, 10, .35f); n <= 8 -> Plan(8, 10, 2, 1, 19, .4f); n <= 10 -> Plan(10, 12, 3, 1, 30, .45f); else -> Plan(11, 14, 4, 1, 38, .45f) }

    /** Grows islands one by one from a first island, each joined to one before it by a straight bridge that crosses nothing. */
    private fun grow(p: Plan, rng: Random): Pair<List<Int>, List<Triple<Int, Int, Int>>> {
        val w = p.w; val h = p.h; val isl = ArrayList<Int>(); val taken = HashSet<Int>(); val used = HashSet<Int>(); val links = ArrayList<Triple<Int, Int, Int>>()
        val first = (1 + rng.nextInt(h - 2)) * w + 1 + rng.nextInt(w - 2); isl += first; taken += first
        fun free(c: Int) = c !in taken && listOf(c - 1, c + 1, c - w, c + w).none { d -> d in taken && (d / w == c / w || d % w == c % w) }
        var tries = 0
        while (isl.size < p.islands && tries++ < p.islands * 60) {
            val from = isl.random(rng); val (dx, dy) = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).random(rng); val len = 2 + rng.nextInt(maxOf(1, minOf(w, h) / 2))
            val x = from % w + dx * len; val y = from / w + dy * len; if (x !in 0 until w || y !in 0 until h) continue
            val to = y * w + x; if (!free(to) || to in used) continue
            val path = (1 until len).map { (from / w + dy * it) * w + from % w + dx * it }; if (path.any { it in taken || it in used }) continue
            isl += to; taken += to; used += path; links += Triple(from, to, if (rng.nextFloat() < p.doubles) 2 else 1)
        }
        return isl to links
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): IslandBridgesState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed)
        var best: IslandBridgesState? = null
        for (turn in 0 until 200) {
            val (isl, links) = grow(p, rng); if (isl.size < p.islands * 3 / 4) continue
            val order = isl.sorted(); val idx = order.withIndex().associate { it.value to it.index }
            val need = IntArray(order.size); for ((a, b, n) in links) { need[idx[a]!!] += n; need[idx[b]!!] += n }
            val m = Map(p.w, p.h, order, need.toList())
            val r = settle(m, p.skill); if (!solved(m, r)) continue
            val ans = r!!.first; val hard = solved(m, settle(m, 0)).let { if (it) 0 else 1 }
            val s = IslandBridgesState(level, p.grade, p.w, p.h, endless, order, need.toList(), m.pairs.flatMap { listOf(it[0], it[1]) }, ans.toList(), done = done, points = points)
            if (hard >= p.skill || turn > 60) return s
            if (best == null) best = s
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }

    // ==================== PLAYING ====================

    fun map(s: IslandBridgesState) = Map(s.w, s.h, s.islands, s.need)
    fun has(s: IslandBridgesState, k: Int) = (0 until s.answer.size).filter { s.a(it) == k || s.b(it) == k }.sumOf { s.bridges[it] }
    fun won(s: IslandBridgesState): Boolean { val m = map(s); return s.islands.indices.all { has(s, it) == s.need[it] } && connected(m, s.bridges.toIntArray()) && s.answer.indices.none { p -> s.bridges[p] > 0 && m.crossing[p].any { s.bridges[it] > 0 } } }
    fun stars(s: IslandBridgesState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: IslandBridgesState) = (s.islands.size * 12 + s.grade * 60 + 40 - s.hints * 12).coerceAtLeast(40)
    /** How many separate groups the bridges built so far make (an island with no bridge is its own group). */
    fun groups(s: IslandBridgesState): Int {
        val root = IntArray(s.islands.size) { it }; fun find(x: Int): Int { var y = x; while (root[y] != y) y = root[y]; return y }
        for (p in s.answer.indices) if (s.bridges[p] > 0) { val a = find(s.a(p)); val b = find(s.b(p)); if (a != b) root[a] = b }
        return s.islands.indices.count { find(it) == it }
    }
    fun fullIslands(s: IslandBridgesState) = s.islands.indices.count { has(s, it) == s.need[it] }

    private fun IslandBridgesState.play(changes: kotlin.collections.Map<Int, Int>): IslandBridgesState = log.move(bridges, changes).let { (c, l) -> copy(bridges = c, log = l) }
    /** The pair between two islands, or -1. */
    fun pairOf(s: IslandBridgesState, a: Int, b: Int) = s.answer.indices.firstOrNull { (s.a(it) == a && s.b(it) == b) || (s.a(it) == b && s.b(it) == a) } ?: -1
    /** Bridges already crossing pair [p]. */
    fun blocked(s: IslandBridgesState, p: Int) = map(s).crossing[p].any { s.bridges[it] > 0 }
    /** One more bridge: none, one, two, then none again. A crossed pair can't be built. */
    fun cycle(s: IslandBridgesState, p: Int): IslandBridgesState { val v = (s.bridges[p] + 1) % 3; if (v > 0 && blocked(s, p)) return s; return s.play(mapOf(p to v)) }
    fun set(s: IslandBridgesState, p: Int, v: Int): IslandBridgesState = if (s.bridges[p] == v || v > 0 && blocked(s, p)) s else s.play(mapOf(p to v))
    fun clear(s: IslandBridgesState) = s.play(s.bridges.indices.filter { s.bridges[it] != 0 }.associateWith { 0 })
    fun undo(s: IslandBridgesState) = s.log.undo(s.bridges)?.let { (c, l) -> s.copy(bridges = c, log = l) } ?: s
    fun redo(s: IslandBridgesState) = s.log.redo(s.bridges)?.let { (c, l) -> s.copy(bridges = c, log = l) } ?: s

    /**
     * The easiest next step. [LogicHint.at] holds a pair, [LogicHint.because] islands, [LogicHint.put] the bridges it should have.
     */
    fun hint(s: IslandBridgesState): LogicHint? {
        if (won(s)) return null
        val m = map(s); val b = s.bridges
        b.indices.firstOrNull { b[it] > s.answer[it] }?.let { return LogicHint(if (s.answer[it] == 0) "No bridge belongs here. Take it away." else "Only one bridge belongs here, not two.", setOf(it), setOf(s.a(it), s.b(it)), s.answer[it], wrong = true) }
        // What the islands can still take, given the bridges already built.
        val lo = IntArray(m.pairs.size) { b[it] }; val hi = IntArray(m.pairs.size) { p -> if (m.crossing[p].any { b[it] > 0 }) b[p] else minOf(2, m.need[m.pairs[p][0]], m.need[m.pairs[p][1]]) }
        for ((k, ps) in m.mine.withIndex()) {
            val n = s.need[k]; val got = ps.sumOf { b[it] }; val open = ps.filter { hi[it] > b[it] }
            if (got == n || open.isEmpty()) continue
            val room = open.sumOf { hi[it] - b[it] }; val wantMore = n - got
            for (p in open) {
                val atLeast = wantMore - (room - (hi[p] - b[p]))
                if (atLeast > 0) { val put = b[p] + atLeast; val words = if (room == wantMore) "This ${n} needs $wantMore more and its open ways can give exactly that, so every one is full." else "This ${n} needs $wantMore more. Even with the others full, this way must have $put."
                    return LogicHint(words, setOf(p), setOf(k), put) }
            }
        }
        val r = settle(m, 0)
        if (r != null) for (p in m.pairs.indices) if (r.first[p] > b[p] && r.first[p] == s.answer[p]) { val k = m.pairs[p][0]
            return LogicHint("Count what the islands around here can still take: this way must have ${r.first[p]} bridge${if (r.first[p] == 1) "" else "s"}.", setOf(p), setOf(k, m.pairs[p][1]), r.first[p]) }
        for (p in m.pairs.indices) if (b[p] < s.answer[p]) {
            val l = lo.copyOf(); val hh = hi.copyOf(); l[p] = b[p]; hh[p] = b[p]
            return LogicHint(if (!full(m, l, hh)) "Without a bridge here some islands would be cut off or left short. So build one." else "Build ${s.answer[p]} here: it is the only way all the islands join up.", setOf(p), setOf(m.pairs[p][0], m.pairs[p][1]), s.answer[p])
        }
        return null
    }
    fun follow(s: IslandBridgesState, h: LogicHint): IslandBridgesState = s.play(mapOf(h.at.first() to h.put))
}
