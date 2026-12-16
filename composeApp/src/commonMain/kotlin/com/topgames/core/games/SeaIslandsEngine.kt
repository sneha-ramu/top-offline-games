package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Sea Islands (Nurikabe): a map of [w] by [h] squares. Every number is an island of exactly that many squares with no other number
 * in it, islands never touch side by side, the sea is one body of water, and no four sea squares make a 2 by 2 pool.
 * [clues] hold the numbers (0 none), [answer] 1 for sea. [cells] is the player's map: 0 open, 1 sea, 2 land (a dot).
 */
@Serializable
data class SeaIslandsState(
    val level: Int, val grade: Int, val w: Int, val h: Int, val endless: Boolean, val clues: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(w * h) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

object SeaIslands {
    const val OPEN = 0; const val SEA = 1; const val LAND = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    class Map(val w: Int, val h: Int, val clues: List<Int>) {
        val size = w * h
        val sides: Array<IntArray> = Array(size) { i -> val x = i % w; val y = i / w; buildList { if (y > 0) add(i - w); if (x > 0) add(i - 1); if (x < w - 1) add(i + 1); if (y < h - 1) add(i + w) }.toIntArray() }
        /** The top left squares of every 2 by 2 block. */
        val blocks: List<IntArray> = buildList { for (y in 0 until h - 1) for (x in 0 until w - 1) { val i = y * w + x; add(intArrayOf(i, i + 1, i + w, i + w + 1)) } }
        val seaTotal = size - clues.sum()
        val clueCells = (0 until size).filter { clues[it] > 0 }
    }

    /** Land squares in groups: [group] of each land square (-1 otherwise), and for each group its squares and its number's square (-1 if none, -2 if two). */
    private class Groups(val group: IntArray, val members: List<IntArray>, val clue: IntArray)
    private fun groups(m: Map, k: IntArray): Groups {
        val g = IntArray(m.size) { -1 }; val members = ArrayList<IntArray>(); val clue = ArrayList<Int>()
        for (s in 0 until m.size) if (k[s] == 2 && g[s] < 0) {
            val id = members.size; val list = ArrayList<Int>(); val todo = ArrayDeque(listOf(s)); g[s] = id; var c = -1
            while (todo.isNotEmpty()) { val i = todo.removeFirst(); list += i; if (m.clues[i] > 0) c = if (c == -1) i else -2; for (j in m.sides[i]) if (k[j] == 2 && g[j] < 0) { g[j] = id; todo += j } }
            members += list.toIntArray(); clue += c
        }
        return Groups(g, members, clue.toIntArray())
    }

    /** How far each square is from island [gi] growing through open or loose land squares, without touching another numbered island. */
    private fun reach(m: Map, k: IntArray, gs: Groups, gi: Int, most: Int): IntArray {
        val d = IntArray(m.size) { Int.MAX_VALUE }; val todo = ArrayDeque<Int>()
        for (i in gs.members[gi]) { d[i] = 0; todo += i }
        fun blocked(j: Int) = m.sides[j].any { o -> gs.group[o] >= 0 && gs.group[o] != gi && gs.clue[gs.group[o]] >= 0 && gs.clue[gs.group[o]] != gs.clue[gi] }
        while (todo.isNotEmpty()) {
            val i = todo.removeFirst(); if (d[i] >= most) continue
            for (j in m.sides[i]) if (d[j] == Int.MAX_VALUE && k[j] != 1 && !(gs.group[j] >= 0 && gs.clue[gs.group[j]] >= 0) && !blocked(j)) {
                // A loose land group joins whole: it costs all its squares at once.
                if (gs.group[j] >= 0) { val add = gs.members[gs.group[j]]; val cost = d[i] + add.size; if (cost > most) continue; for (q in add) if (d[q] == Int.MAX_VALUE) { d[q] = cost; todo += q } }
                else { d[j] = d[i] + 1; todo += j }
            }
        }
        return d
    }

    /** The plain rules until nothing changes. False when they clash. [skill] 0 the easy rules, 1 also reaching and the sea's way out. */
    private fun rules(m: Map, k: IntArray, skill: Int, rounds: Int = 9999): Boolean {
        var changed = true; var left = rounds
        fun set(i: Int, v: Int): Boolean { if (k[i] == v) return true; if (k[i] != 0) return false; k[i] = v; changed = true; return true }
        for (i in m.clueCells) if (!set(i, 2)) return false
        while (changed && left-- > 0) {
            changed = false
            val gs = groups(m, k)
            for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c == -2) return false
                if (c >= 0) { val size = gs.members[gi].size; if (size > m.clues[c]) return false
                    if (size == m.clues[c]) for (i in gs.members[gi]) for (j in m.sides[i]) if (k[j] == 0 && !set(j, 1)) return false }
            }
            if (changed) continue
            for (i in 0 until m.size) if (k[i] == 0) { val near = m.sides[i].map { gs.group[it] }.filter { it >= 0 && gs.clue[it] >= 0 }.map { gs.clue[it] }.toSet(); if (near.size > 1 && !set(i, 1)) return false }
            for (b in m.blocks) { val sea = b.count { k[it] == 1 }; if (sea == 4) return false; if (sea == 3) { val o = b.first { k[it] != 1 }; if (k[o] == 0 && !set(o, 2)) return false } }
            if (changed || skill < 1) continue
            // Growing: an island short of squares with only one way out takes it.
            for (gi in gs.members.indices) { val c = gs.clue[gi]; val short = if (c >= 0) m.clues[c] - gs.members[gi].size else 1; if (short <= 0) continue
                val exits = gs.members[gi].flatMap { i -> m.sides[i].filter { k[it] == 0 } }.toSet()
                if (exits.isEmpty()) return false; if (exits.size == 1) { if (!set(exits.first(), 2)) return false; break } }
            if (changed) continue
            // Reaching: open squares no island can reach are sea; loose land no island reaches is a clash.
            val reached = BooleanArray(m.size)
            for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c < 0) continue; val short = m.clues[c] - gs.members[gi].size; val d = reach(m, k, gs, gi, short)
                var room = 0; for (i in 0 until m.size) if (d[i] <= short) { reached[i] = true; if (d[i] > 0 && k[i] == 0) room++ }
                if (short > 0 && (0 until m.size).count { d[it] in 1..short } < short) return false }
            for (i in 0 until m.size) if (!reached[i]) { if (k[i] == 2) return false; if (k[i] == 0 && !set(i, 1)) return false }
            if (changed) continue
            // The sea: one body, so a part of it with a single way out flows that way.
            if (!sea(m, k) { set(it, 1) }) return false
            if (changed) continue
            // Squares an island can't do without, and squares the sea can't do without.
            for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c < 0) continue; val short = m.clues[c] - gs.members[gi].size; if (short <= 0) continue
                for (q in needed(m, k, gs, gi, short)) if (!set(q, 2)) return false
                if (changed) break }
            if (changed) continue
            for (q in straits(m, k)) if (!set(q, 1)) return false
        }
        return true
    }
    /** Open squares island [gi] can't do without: shut one off and the island can no longer reach its size. */
    private fun needed(m: Map, k: IntArray, gs: Groups, gi: Int, short: Int): List<Int> {
        val d = reach(m, k, gs, gi, short); val out = ArrayList<Int>()
        // With plenty of room around, no single square can be needed: skip the long check.
        if ((0 until m.size).count { d[it] in 1..short } > short * 2 + 3) return out
        for (c in 0 until m.size) if (k[c] == 0 && d[c] in 1..short) { k[c] = 1; val e = reach(m, k, gs, gi, short); k[c] = 0; if ((0 until m.size).count { e[it] in 1..short } < short) out += c }
        return out
    }
    /** Open squares the sea can't do without: make one land and the sea falls into parts. */
    private fun straits(m: Map, k: IntArray): List<Int> {
        val start = (0 until m.size).firstOrNull { k[it] == 1 } ?: return emptyList(); val total = (0 until m.size).count { k[it] == 1 }; if (total < 2) return emptyList()
        val order = IntArray(m.size) { -1 }; val low = IntArray(m.size); val sea = IntArray(m.size); var t = 0; val out = ArrayList<Int>()
        fun go(u: Int, parent: Int) {
            order[u] = t; low[u] = t; t++; sea[u] = if (k[u] == 1) 1 else 0; var cut = false
            for (v in m.sides[u]) { if (k[v] == 2) continue
                if (order[v] < 0) { go(v, u); low[u] = minOf(low[u], low[v]); sea[u] += sea[v]; if (low[v] >= order[u] && sea[v] > 0) cut = true }
                else if (v != parent) low[u] = minOf(low[u], order[v]) }
            if (cut && k[u] == 0) out += u
        }
        go(start, -1)
        return out
    }
    /** Sea parts with one way out take it ([out]); false when the sea can no longer be joined. */
    private fun sea(m: Map, k: IntArray, out: (Int) -> Boolean): Boolean {
        val seaCount = (0 until m.size).count { k[it] == 1 }; if (seaCount == 0) return true
        val seen = BooleanArray(m.size)
        for (s in 0 until m.size) if (k[s] == 1 && !seen[s]) {
            val part = ArrayList<Int>(); val todo = ArrayDeque(listOf(s)); seen[s] = true
            while (todo.isNotEmpty()) { val i = todo.removeFirst(); part += i; for (j in m.sides[i]) if (k[j] == 1 && !seen[j]) { seen[j] = true; todo += j } }
            if (part.size == m.seaTotal) return true
            val exits = part.flatMap { i -> m.sides[i].filter { k[it] == 0 } }.toSet()
            if (exits.isEmpty()) return false
            if (exits.size == 1) return out(exits.first())
        }
        // All sea squares must be able to meet through open squares.
        val first = (0 until m.size).first { k[it] == 1 }; val can = BooleanArray(m.size); val todo = ArrayDeque(listOf(first)); can[first] = true
        while (todo.isNotEmpty()) { val i = todo.removeFirst(); for (j in m.sides[i]) if (k[j] != 2 && !can[j]) { can[j] = true; todo += j } }
        return (0 until m.size).none { k[it] == 1 && !can[it] }
    }

    /** Solves as far as [skill] allows: 0 easy rules, 1 reaching and the sea, 2 also one guess ahead. False on a clash. */
    fun settle(m: Map, k: IntArray, skill: Int): Boolean {
        while (true) {
            if (!rules(m, k, minOf(skill, 1))) return false
            if (skill >= 2 && trial(m, k)) continue
            return true
        }
    }
    /** Guesses next to what is known already: a square that can't be sea, or can't be land, without a clash soon after. */
    private fun trial(m: Map, k: IntArray): Boolean {
        var any = false
        for (i in 0 until m.size) if (k[i] == 0 && m.sides[i].any { k[it] != 0 }) for (v in 1..2) { val t = k.copyOf(); t[i] = v; if (!rules(m, t, 1, 6)) { k[i] = 3 - v; any = true; if (!rules(m, k, 1)) return true; break } }
        return any
    }
    /** True when every square is decided and the sea is right. */
    fun full(m: Map, k: IntArray): Boolean = k.all { it != 0 } && (0 until m.size).count { k[it] == 1 } == m.seaTotal
    fun hardest(m: Map): Int { for (s in 0..2) { val k = IntArray(m.size); if (settle(m, k, s) && full(m, k)) return s }; return -1 }

    // ==================== MAKING ====================

    class Plan(val w: Int, val h: Int, val grade: Int, val skill: Int, val biggest: Int, val land: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(5, 5, 0, 1, 4, .46f)
        level <= 8 -> Plan(6, 6, 0, 1, 5, .46f)
        level <= 15 -> Plan(7, 7, 1, 1, 6, .47f)
        level % 6 == 0 && level < 60 -> Plan(6, 6, 2, 2, 5, .47f)
        level <= 28 -> Plan(7, 8, 2, 2, 7, .47f)
        level <= 45 -> Plan(8, 9, 2, 2, 8, .48f)
        level <= 70 -> Plan(9, 10, 3, 2, 9, .48f)
        else -> Plan(9, 10, 4, 2, 11, .5f)
    }
    fun sizePlan(n: Int) = when { n <= 5 -> Plan(5, 5, 0, 1, 4, .46f); n <= 7 -> Plan(7, 7, 1, 2, 6, .47f); n <= 8 -> Plan(8, 9, 2, 2, 8, .48f); else -> Plan(9, 10, 3, 2, 9, .48f) }

    /**
     * A random map: the sea is carved out square by square from one spot, always joined and never making a pool, until the land
     * left over falls into islands no bigger than [Plan.biggest] and covers about [Plan.land] of the map. 1 is sea.
     */
    private fun carve(p: Plan, rng: Random, from: IntArray? = null): IntArray? {
        val w = p.w; val h = p.h; val m = Map(w, h, List(w * h) { 0 }); val sea = from?.copyOf() ?: IntArray(w * h)
        if (from == null) sea[rng.nextInt(w * h)] = 1
        fun pools(i: Int): Boolean { val x = i % w; val y = i / w
            for (dy in -1..0) for (dx in -1..0) { val a = x + dx; val b = y + dy; if (a < 0 || b < 0 || a + 1 >= w || b + 1 >= h) continue
                if (listOf(b * w + a, b * w + a + 1, (b + 1) * w + a, (b + 1) * w + a + 1).all { it == i || sea[it] == 1 }) return true }
            return false }
        fun parts(): List<List<Int>> { val seen = BooleanArray(w * h); val out = ArrayList<List<Int>>()
            for (s0 in 0 until w * h) if (sea[s0] == 0 && !seen[s0]) { val part = ArrayList<Int>(); val todo = ArrayDeque(listOf(s0)); seen[s0] = true
                while (todo.isNotEmpty()) { val i = todo.removeFirst(); part += i; for (j in m.sides[i]) if (sea[j] == 0 && !seen[j]) { seen[j] = true; todo += j } }; out += part }
            return out }
        var guard = 0
        while (guard++ < w * h * 3) {
            val islands = parts(); val land = islands.sumOf { it.size }
            val big = islands.filter { it.size > p.biggest }.flatten().toSet()
            if (big.isEmpty() && land <= p.land * w * h) return sea
            // Carve where an island is still too big, else anywhere along the shore.
            val shore = (0 until w * h).filter { sea[it] == 0 && m.sides[it].any { j -> sea[j] == 1 } && !pools(it) }
            val pick = shore.filter { it in big }.ifEmpty { if (big.isEmpty()) shore else emptyList() }
            if (pick.isEmpty()) return null
            // Long thin channels look like a real sea: prefer squares with a single sea neighbour.
            val thin = pick.filter { i -> m.sides[i].count { sea[it] == 1 } == 1 }
            val c = (if (thin.isNotEmpty() && rng.nextFloat() < .7f) thin else pick).let { it[rng.nextInt(it.size)] }
            sea[c] = 1
        }
        return null
    }

    /** Islands of a map and a number on one square of each. Keeps a number where its island did not change. */
    private fun number(w: Int, h: Int, sea: IntArray, rng: Random, old: IntArray? = null): IntArray {
        val m = Map(w, h, List(w * h) { 0 }); val clues = IntArray(w * h); val seen = BooleanArray(w * h)
        for (s0 in 0 until w * h) if (sea[s0] == 0 && !seen[s0]) { val part = ArrayList<Int>(); val todo = ArrayDeque(listOf(s0)); seen[s0] = true
            while (todo.isNotEmpty()) { val i = todo.removeFirst(); part += i; for (j in m.sides[i]) if (sea[j] == 0 && !seen[j]) { seen[j] = true; todo += j } }
            val keep = old?.let { o -> part.filter { o[it] == part.size } }.orEmpty()
            clues[if (keep.size == 1) keep[0] else part[rng.nextInt(part.size)]] = part.size }
        return clues
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): SeaIslandsState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); var best: SeaIslandsState? = null; val n = p.w * p.h
        for (turn in 0 until 400) {
            var sea = carve(p, rng) ?: continue; var clues = number(p.w, p.h, sea, rng)
            // Not too many islands of 1: they make a dull map.
            fun manyOnes(extra: Int) = (clues.count { it == 1 } + extra) * 5 > (clues.count { it > 0 } + extra) * 2 + 2
            if (manyOnes(0)) continue
            for (fix in 0 until 16) {
                val m = Map(p.w, p.h, clues.toList()); val k = IntArray(n)
                if (!settle(m, k, 1)) break
                // Guesses only once the plain rules have stalled, and only for the levels that want them.
                var hard = 1
                if (!full(m, k) && p.skill >= 2 && k.count { it == 0 } <= n / 3) { val t = k.copyOf(); if (settle(m, t, 2) && full(m, t)) { t.copyInto(k); hard = 2 } }
                if (full(m, k)) {
                    if ((0 until n).any { (k[it] == 1) != (sea[it] == 1) }) break
                    if (hard == 1 && IntArray(n).let { z -> settle(m, z, 0) && full(m, z) }) hard = 0
                    val s = SeaIslandsState(level, p.grade, p.w, p.h, endless, clues.toList(), sea.toList(), hardest = hard, done = done, points = points)
                    if (hard >= p.skill) return s
                    if (best == null || hard > best.hardest) best = s; break
                }
                // Still open somewhere: drop a little island into open water, cut a piece off an island, or move the numbers.
                val open = (0 until n).filter { k[it] == 0 }.shuffled(rng)
                val islet = if (manyOnes(1)) null else open.firstOrNull { i -> sea[i] == 1 && m.sides[i].all { sea[it] == 1 } && joinedWithout(m, sea, i) }
                val cut = open.firstOrNull { i -> sea[i] == 0 && clues[i] == 0 && m.sides[i].any { sea[it] == 1 } && sea.copyOf().also { it[i] = 1 }.let { t -> noPool(p.w, p.h, t, i) } }
                val c = if (islet != null && (cut == null || rng.nextBoolean())) islet else cut
                if (c != null) {
                    sea[c] = 1 - sea[c]
                    // A big open patch somewhere else gets a change too, so fewer solves are needed.
                    if (open.size > 16) open.firstOrNull { i -> kotlin.math.abs(i % p.w - c % p.w) + kotlin.math.abs(i / p.w - c / p.w) > 4 && sea[i] == 0 && clues[i] == 0 && m.sides[i].any { sea[it] == 1 } && sea.copyOf().also { it[i] = 1 }.let { t -> noPool(p.w, p.h, t, i) } }?.let { sea[it] = 1 }
                    clues = number(p.w, p.h, sea, rng, clues)
                } else clues = number(p.w, p.h, sea, rng)
                if (manyOnes(0)) break
            }
            if (best != null && turn >= 3) return best!!
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }
    /** True when the sea stays one body with square [c] made land. */
    private fun joinedWithout(m: Map, sea: IntArray, c: Int): Boolean {
        val start = (0 until m.size).firstOrNull { it != c && sea[it] == 1 } ?: return false; val seen = BooleanArray(m.size); seen[start] = true; seen[c] = true
        val todo = ArrayDeque(listOf(start)); var got = 1
        while (todo.isNotEmpty()) { val i = todo.removeFirst(); for (j in m.sides[i]) if (!seen[j] && sea[j] == 1) { seen[j] = true; got++; todo += j } }
        return got == sea.count { it == 1 } - 1
    }
    private fun noPool(w: Int, h: Int, sea: IntArray, i: Int): Boolean { val x = i % w; val y = i / w
        for (dy in -1..0) for (dx in -1..0) { val a = x + dx; val b = y + dy; if (a < 0 || b < 0 || a + 1 >= w || b + 1 >= h) continue
            if (sea[b * w + a] == 1 && sea[b * w + a + 1] == 1 && sea[(b + 1) * w + a] == 1 && sea[(b + 1) * w + a + 1] == 1) return false }
        return true }

    // ==================== PLAYING ====================

    fun map(s: SeaIslandsState) = Map(s.w, s.h, s.clues)
    fun won(s: SeaIslandsState) = s.cells.indices.all { (s.cells[it] == SEA) == (s.answer[it] == 1) }
    fun stars(s: SeaIslandsState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: SeaIslandsState) = (s.w * s.h * 4 + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    fun seaLeft(s: SeaIslandsState) = (map(s).seaTotal - s.cells.count { it == SEA })
    /** Numbered islands that are closed in by sea with exactly their size. */
    fun complete(s: SeaIslandsState): Set<Int> {
        val m = map(s); val k = IntArray(m.size) { if (s.cells[it] == SEA) 1 else 2 }; val gs = groups(m, k)
        return m.clueCells.filter { c -> val g = gs.group[c]; gs.clue[g] == c && gs.members[g].size == m.clues[c] }.toSet()
    }
    /** Plain mistakes: 2 by 2 pools of sea, numbers joined to each other, and islands walled in too small or grown too big. */
    fun clashes(s: SeaIslandsState): Set<Int> {
        val m = map(s); val out = HashSet<Int>()
        for (b in m.blocks) if (b.all { s.cells[it] == SEA }) out += b.toList()
        // Land the player has marked (and the numbers) that joins two numbers into one island.
        val sure = IntArray(m.size) { when (s.cells[it]) { SEA -> 1; LAND -> 2; else -> if (m.clues[it] > 0) 2 else 0 } }; val sg = groups(m, sure)
        for (gi in sg.members.indices) if (sg.clue[gi] == -2) out += sg.members[gi].filter { m.clues[it] > 0 }
        // Land fenced in by sea on every side: too small, or with no number at all.
        for (gi in sg.members.indices) { val sq = sg.members[gi]; val closed = sq.all { i -> m.sides[i].all { sure[it] != 0 } }; val c = sg.clue[gi]
            if (c >= 0 && sq.size > m.clues[c]) out += c
            if (closed && c >= 0 && sq.size < m.clues[c]) out += c
            if (closed && c == -1) out += sq.toList() }
        return out
    }

    private fun SeaIslandsState.play(changes: kotlin.collections.Map<Int, Int>): SeaIslandsState = log.move(cells, changes).let { (c, l) -> if (c === cells) this else copy(cells = c, log = l) }
    fun set(s: SeaIslandsState, changes: kotlin.collections.Map<Int, Int>) = s.play(changes.filterKeys { s.clues[it] == 0 })
    fun clear(s: SeaIslandsState) = s.play(s.cells.indices.filter { s.cells[it] != OPEN }.associateWith { OPEN })
    fun undo(s: SeaIslandsState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: SeaIslandsState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    // ==================== HINTS ====================

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    fun hint(s: SeaIslandsState): LogicHint? {
        if (won(s)) return null
        val m = map(s)
        s.cells.indices.firstOrNull { s.cells[it] == SEA && s.answer[it] == 0 }?.let { return LogicHint("This square is land, not sea. Take the water away.", setOf(it), put = OPEN, wrong = true) }
        s.cells.indices.firstOrNull { s.cells[it] == LAND && s.answer[it] == 1 }?.let { return LogicHint("This square is sea, not land. Take the dot away.", setOf(it), put = OPEN, wrong = true) }
        val k = IntArray(m.size) { if (m.clues[it] > 0) 2 else when (s.cells[it]) { SEA -> 1; LAND -> 2; else -> 0 } }
        return step(m, k)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 1) SEA else LAND) }
            ?: s.cells.indices.firstOrNull { s.answer[it] == 1 && s.cells[it] != SEA }?.let { LogicHint("This one is hard to see: this square is sea.", setOf(it), put = SEA) }
    }

    private fun isle(n: Int) = if (n == 1) "island of 1" else "island of $n"

    /** The first step a person would see, easiest kind first. */
    fun step(m: Map, k: IntArray): Step? {
        val gs = groups(m, k)
        for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c < 0 || gs.members[gi].size != m.clues[c]) continue
            val open = gs.members[gi].flatMap { i -> m.sides[i].filter { k[it] == 0 } }.toSet(); if (open.isEmpty()) continue
            return Step(0, if (m.clues[c] == 1) "An island of 1 is just this square, so the squares beside it are sea." else "This ${isle(m.clues[c])} is complete, so the squares around it are sea.", open, gs.members[gi].toSet(), 1) }
        for (i in 0 until m.size) if (k[i] == 0) { val near = m.sides[i].map { gs.group[it] }.filter { it >= 0 && gs.clue[it] >= 0 }.distinctBy { gs.clue[it] }
            if (near.size > 1) return Step(0, "This square touches two islands. Joining them would put two numbers on one island, so it is sea.", setOf(i), near.map { gs.clue[it] }.toSet(), 1) }
        for (b in m.blocks) if (b.count { k[it] == 1 } == 3) { val o = b.first { k[it] != 1 }; if (k[o] == 0) return Step(0, "Three sea squares meet here. Water in this one too would make a pool, so it is land.", setOf(o), b.filter { it != o }.toSet(), 2) }
        for (gi in gs.members.indices) { val c = gs.clue[gi]; val short = if (c >= 0) m.clues[c] - gs.members[gi].size else 1; if (short <= 0) continue
            val exits = gs.members[gi].flatMap { i -> m.sides[i].filter { k[it] == 0 } }.toSet()
            if (exits.size == 1) return Step(1, if (c >= 0) "This ${isle(m.clues[c])} needs $short more and can only grow this way." else "This land must reach a number, and this is its only way out.", exits, gs.members[gi].toSet(), 2) }
        val reached = BooleanArray(m.size)
        for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c < 0) continue; val short = m.clues[c] - gs.members[gi].size; val d = reach(m, k, gs, gi, short); for (i in 0 until m.size) if (d[i] <= short) reached[i] = true }
        val far = (0 until m.size).filter { k[it] == 0 && !reached[it] }
        if (far.isNotEmpty()) return Step(1, if (far.size == 1) "No island can stretch as far as this square, so it is sea." else "No island can stretch as far as these squares, so they are sea.", far.toSet(), emptySet(), 1)
        var flow: Int? = null; var part: Set<Int> = emptySet()
        run { val seen = BooleanArray(m.size)
            for (s0 in 0 until m.size) if (k[s0] == 1 && !seen[s0]) { val p = ArrayList<Int>(); val todo = ArrayDeque(listOf(s0)); seen[s0] = true
                while (todo.isNotEmpty()) { val i = todo.removeFirst(); p += i; for (j in m.sides[i]) if (k[j] == 1 && !seen[j]) { seen[j] = true; todo += j } }
                if (p.size == m.seaTotal) break; val ex = p.flatMap { i -> m.sides[i].filter { k[it] == 0 } }.toSet(); if (ex.size == 1) { flow = ex.first(); part = p.toSet(); break } } }
        flow?.let { return Step(1, "This water would be cut off from the rest of the sea. It can only flow out this way.", setOf(it), part, 1) }
        for (gi in gs.members.indices) { val c = gs.clue[gi]; if (c < 0) continue; val short = m.clues[c] - gs.members[gi].size; if (short <= 0) continue
            needed(m, k, gs, gi, short).firstOrNull()?.let { q -> return Step(1, "If this square were sea, the ${isle(m.clues[c])} could no longer grow to its size. So it is land.", setOf(q), gs.members[gi].toSet(), 2) } }
        straits(m, k).firstOrNull()?.let { q -> return Step(1, "Land here would cut the sea in two, so this square is sea.", setOf(q), m.sides[q].filter { k[it] == 1 }.toSet(), 1) }
        for (i in 0 until m.size) if (k[i] == 0) for (v in 1..2) {
            val t = k.copyOf(); t[i] = v
            if (!settle(m, t, 1)) {
                val chain = (0 until m.size).filter { it != i && k[it] == 0 && t[it] != 0 }.sortedBy { kotlin.math.abs(it % m.w - i % m.w) + kotlin.math.abs(it / m.w - i / m.w) }.take(6).toSet()
                return Step(2, if (v == 1) "Suppose this were sea: the squares it forces nearby soon break a rule. So it is land." else "Suppose this were land: the squares it forces nearby soon break a rule. So it is sea.", setOf(i), chain, 3 - v)
            }
        }
        return null
    }

    fun follow(s: SeaIslandsState, h: LogicHint): SeaIslandsState = s.play(h.at.filter { s.clues[it] == 0 }.associateWith { if (h.wrong) OPEN else h.put })
}
