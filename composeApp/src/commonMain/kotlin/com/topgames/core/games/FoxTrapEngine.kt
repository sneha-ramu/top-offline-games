package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Trap the Fox on a meadow of [w] by [h] hexagons; odd rows sit half a hex to the right.
 * [cells] holds one number per hex (0 grass, 1 rock that was there from the start, 2 a fence you put up) and three more at the end:
 * where the fox is, how many turns have passed and how the game stands (0 playing, 1 trapped, 2 got away). One move is one fence;
 * the fox answers at once, so undo takes back both. [par] is the fewest fences that trap this fox, found by the solver.
 * [brain] is how the fox thinks: 0 dozy (stops to sniff every third turn), 1 quick, 2 sly (picks the way that is hardest to block).
 */
@Serializable
data class FoxTrapState(
    val level: Int, val brain: Int, val endless: Boolean, val w: Int, val h: Int, val seed: Int,
    val start: List<Int>, val par: Int, val cells: List<Int> = start,
    val log: GridLog = GridLog(), val hints: Int = 0, val grade: Int = 0, val done: Int = 0, val points: Int = 0
)

/** A hex meadow: who is next to whom, and which hexes lie on the edge. Made once per size. */
class FoxTrapMeadow private constructor(val w: Int, val h: Int) {
    val count = w * h
    val near: Array<IntArray> = Array(count) { i ->
        val x = i % w; val y = i / w; val odd = y % 2 == 1
        val d = if (odd) listOf(-1 to 0, 1 to 0, 0 to -1, 1 to -1, 0 to 1, 1 to 1) else listOf(-1 to 0, 1 to 0, -1 to -1, 0 to -1, -1 to 1, 0 to 1)
        d.mapNotNull { (dx, dy) -> val a = x + dx; val b = y + dy; if (a in 0 until w && b in 0 until h) b * w + a else null }.toIntArray()
    }
    val edge = BooleanArray(count) { i -> val x = i % w; val y = i / w; x == 0 || y == 0 || x == w - 1 || y == h - 1 }
    val middle = (h / 2) * w + w / 2
    companion object { private val eleven = FoxTrapMeadow(11, 11); fun of(w: Int, h: Int) = if (w == 11 && h == 11) eleven else FoxTrapMeadow(w, h) }
}

object FoxTrap {
    const val GRASS = 0; const val ROCK = 1; const val FENCE = 2
    const val PLAYING = 0; const val TRAPPED = 1; const val AWAY = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard")
    val Brains = listOf("Dozy fox", "Quick fox", "Sly fox")
    private const val FAR = 999

    fun meadow(s: FoxTrapState) = FoxTrapMeadow.of(s.w, s.h)
    fun fox(s: FoxTrapState) = s.cells[s.w * s.h]
    fun turn(s: FoxTrapState) = s.cells[s.w * s.h + 1]
    fun status(s: FoxTrapState) = s.cells[s.w * s.h + 2]
    fun fences(s: FoxTrapState) = (0 until s.w * s.h).count { s.cells[it] == FENCE }
    fun free(s: FoxTrapState, i: Int) = i in 0 until s.w * s.h && s.cells[i] == GRASS && i != fox(s)
    fun stars(s: FoxTrapState) = fences(s).let { f -> when { f <= s.par -> 3; f <= s.par + 2 -> 2; else -> 1 } }
    fun score(s: FoxTrapState) = (s.par * 30 + 80 + s.brain * 60 - (fences(s) - s.par).coerceAtLeast(0) * 10 - s.hints * 20).coerceAtLeast(30)
    /** True when the fox is about to doze off for a turn instead of running. */
    fun sniffsNext(s: FoxTrapState) = s.brain == 0 && turn(s) % 3 == 2

    // ==================== THE FOX'S MIND ====================

    /** Steps from every hex to the nearest open edge hex, through grass, and how many shortest ways there are (at most 9999). */
    class Field(val dist: IntArray, val ways: IntArray)

    internal fun field(m: FoxTrapMeadow, blocked: BooleanArray, q: IntArray = IntArray(m.count)): Field {
        val d = IntArray(m.count) { FAR }; val ways = IntArray(m.count); var head = 0; var tail = 0
        for (i in 0 until m.count) if (m.edge[i] && !blocked[i]) { d[i] = 0; ways[i] = 1; q[tail++] = i }
        while (head < tail) {
            val c = q[head++]; val dc = d[c]
            for (n in m.near[c]) { if (blocked[n]) continue; if (d[n] == FAR) { d[n] = dc + 1; q[tail++] = n }; if (d[n] == dc + 1) ways[n] = minOf(9999, ways[n] + ways[c]) }
        }
        return Field(d, ways)
    }

    /** Where the fox goes from [fox], or [fox] itself when it stays (dozing, or nowhere to go). */
    internal fun foxStep(m: FoxTrapMeadow, blocked: BooleanArray, fox: Int, turn: Int, brain: Int, seed: Int, f: Field): Int {
        if (brain == 0 && turn % 3 == 2) return fox
        var best = -1; var bestD = FAR; var bestW = -1; var bestTie = -1
        for ((k, n) in m.near[fox].withIndex()) {
            if (blocked[n]) continue
            val d = f.dist[n]; if (d >= FAR) continue
            val w = if (brain >= 2) f.ways[n] else 0
            val tie = if (brain == 0) 6 - k else mix(seed, if (brain == 1) turn else 0, n)
            if (d < bestD || d == bestD && (w > bestW || w == bestW && tie > bestTie)) { best = n; bestD = d; bestW = w; bestTie = tie }
        }
        if (best >= 0) return best
        // Shut in: it paces about the hexes it still has, or stays put.
        for (n in m.near[fox]) if (!blocked[n]) return n
        return fox
    }
    private fun mix(seed: Int, turn: Int, n: Int): Int { var x = seed * 73856093 xor turn * 19349663 xor n * 83492791; x = x xor (x ushr 13); x *= 0x5bd1e995; return (x xor (x ushr 15)) and 0x7fffffff }

    private fun blockedOf(s: FoxTrapState) = BooleanArray(s.w * s.h) { s.cells[it] != GRASS }

    /** True when no way of grass leads the fox to the edge any more. */
    fun trapped(s: FoxTrapState): Boolean { val m = meadow(s); return field(m, blockedOf(s)).dist[fox(s)] >= FAR }

    /** The fox's shortest way out from here, hex by hex (not counting where it stands); empty when it has none. */
    fun way(s: FoxTrapState): List<Int> {
        val m = meadow(s); val b = blockedOf(s); val f = field(m, b); var at = fox(s); if (f.dist[at] >= FAR) return emptyList()
        val out = ArrayList<Int>(); val tb = b.copyOf()
        var turn = turn(s)
        while (f.dist[at] > 0 && out.size < 40) { val n = foxStep(m, tb, at, if (s.brain == 0) 0 else turn, s.brain, s.seed, f); if (n == at) break; out += n; at = n; turn++ }
        return out
    }

    // ==================== PLAYING ====================

    /** Puts a fence on [i]; the fox answers at once. Nothing happens when [i] is not open grass or the game is over. */
    fun place(s: FoxTrapState, i: Int): FoxTrapState {
        if (status(s) != PLAYING || !free(s, i)) return s
        val m = meadow(s); val n = s.w * s.h; val b = blockedOf(s); b[i] = true
        val f = field(m, b); val fox = fox(s); val turn = turn(s)
        val changes = HashMap<Int, Int>(); changes[i] = FENCE; changes[n + 1] = turn + 1
        if (f.dist[fox] >= FAR) changes[n + 2] = TRAPPED
        else {
            val to = foxStep(m, b, fox, turn, s.brain, s.seed, f); changes[n] = to
            if (m.edge[to]) changes[n + 2] = AWAY
        }
        val (c, l) = s.log.move(s.cells, changes); return s.copy(cells = c, log = l)
    }
    fun undo(s: FoxTrapState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: FoxTrapState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun restart(s: FoxTrapState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l) }

    // ==================== SOLVING ====================

    /**
     * Looks for few fences that trap the fox from [s], at most [most] of them. It keeps the [beam] most promising boards after each fence,
     * judged by how far the fox is from the edge and how few fences would close it in. Every way it returns was played through by the
     * same rules as the game, so it really traps the fox; a cleverer way may exist.
     */
    fun solve(s: FoxTrapState, most: Int = 16, beam: Int = 24, wide: Int = 9): List<Int>? {
        if (status(s) != PLAYING) return null
        val m = meadow(s); val b0 = blockedOf(s); val f0 = field(m, b0); if (f0.dist[fox(s)] >= FAR) return emptyList()
        val cut = FoxTrapCut.of(m)
        class Node(val b: BooleanArray, val fox: Int, val turn: Int, val f: Field, val way: List<Int>, val score: Float)
        var level = listOf(Node(b0, fox(s), turn(s), f0, emptyList(), 0f))
        for (depth in 1..most) {
            val next = ArrayList<Node>(); val seen = HashSet<Long>()
            for (node in level) {
                for (c in candidates(m, node.b, node.fox, node.f, wide)) {
                    val b = node.b.copyOf(); b[c] = true; val f = field(m, b)
                    if (f.dist[node.fox] >= FAR) return node.way + c
                    val to = foxStep(m, b, node.fox, node.turn, s.brain, s.seed, f); if (m.edge[to]) continue
                    var key = to.toLong() * 1_000_003L + (if (s.brain == 1) node.turn + 1 else if (s.brain == 0) (node.turn + 1) % 3 else 0); for (i in b.indices) if (b[i]) key = key * 31 + i
                    if (!seen.add(key)) continue
                    val d = f.dist[to]; val k = cut.count(b, to, 5)
                    next += Node(b, to, node.turn + 1, f, node.way + c, d * 4f - k * 6f - minOf(f.ways[to], 60) * .05f)
                }
            }
            if (next.isEmpty()) return null
            level = next.sortedByDescending { it.score }.take(beam)
        }
        return null
    }

    /** Hexes worth a fence: the one gap beside the fox if there is only one, else those on its shortest ways out that most ways pass through, and its own neighbours. */
    private fun candidates(m: FoxTrapMeadow, b: BooleanArray, fox: Int, toEdge: Field, wide: Int): List<Int> {
        var edges = 0; var gap = -1; for (n in m.near[fox]) if (!b[n] && m.edge[n]) { edges++; gap = n }
        if (edges >= 2) return emptyList(); if (edges == 1) return listOf(gap)
        val dd = toEdge.dist[fox]; val q = IntArray(m.count); val from = IntArray(m.count) { FAR }; val wf = IntArray(m.count); var head = 0; var tail = 0
        from[fox] = 0; wf[fox] = 1; q[tail++] = fox
        while (head < tail) { val c = q[head++]; if (from[c] >= dd) continue; for (n in m.near[c]) { if (b[n]) continue; if (from[n] == FAR) { from[n] = from[c] + 1; q[tail++] = n }; if (from[n] == from[c] + 1) wf[n] = minOf(9999, wf[n] + wf[c]) } }
        val list = ArrayList<Int>()
        for (i in 0 until m.count) if (i != fox && !b[i] && from[i] < FAR && from[i] + toEdge.dist[i] == dd) list += i
        val best = list.sortedWith(compareByDescending<Int> { wf[it].toLong() * toEdge.ways[it] }.thenBy { from[it] }).take(wide).toMutableList()
        for (n in m.near[fox]) if (!b[n] && n !in best) best += n
        return best
    }

    // ==================== MAKING ====================

    /** How a level is made: the fox's mind, how many rocks lie about, and the range of fences it should take. */
    class Plan(val brain: Int, val rocks: Int, val least: Int, val most: Int, val grade: Int)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(0, 22 - level, 3, 5, 0)
        level <= 5 -> Plan(0, 18, 4, 6, 0)
        level <= 10 -> Plan(1, ramp(19, 15, (level - 6) / 4f), 4, 7, 1)
        level % 6 == 0 -> Plan(1, 15, 4, 7, 1)
        level <= 22 -> Plan(1, ramp(15, 11, (level - 11) / 11f), 5, 8, 2)
        level <= 40 -> Plan(2, ramp(16, 12, (level - 23) / 17f), 5, 9, 2)
        else -> Plan(2, if (level % 3 == 0) 12 else 10, 6, 11, 3)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> Plan(0, 20, 3, 6, 0); 1 -> Plan(1, 16, 4, 7, 1); 2 -> Plan(2, 14, 5, 9, 2); else -> Plan(2, 10, 6, 11, 3) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): FoxTrapState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed); val w = 11; val h = 11; val m = FoxTrapMeadow.of(w, h)
        var best: FoxTrapState? = null; var bestGap = 99
        for (attempt in 0 until 40) {
            val rocks = HashSet<Int>(); val around = m.near[m.middle].toSet() + m.middle
            val want = p.rocks + rng.nextInt(-1, 2)
            while (rocks.size < want) { val i = rng.nextInt(m.count); if (i !in around) rocks += i }
            val cells = MutableList(m.count + 3) { if (it < m.count && it in rocks) ROCK else GRASS }; cells[m.count] = m.middle
            val s = FoxTrapState(level, p.brain, endless, w, h, rng.nextInt(1, 1 shl 30), cells, 0, grade = p.grade, done = done, points = points)
            val way = solve(s, p.most + 2) ?: continue
            if (way.size < 2) continue
            val gap = if (way.size < p.least) p.least - way.size else 0
            val made = s.copy(par = way.size)
            if (gap == 0) return made
            if (gap < bestGap) { best = made; bestGap = gap }
        }
        return best ?: FoxTrapState(level, 0, endless, w, h, 1, MutableList(m.count + 3) { if (it < m.count && (it / w + it % w) % 4 == 0 && it !in m.near[m.middle] && it != m.middle) ROCK else GRASS }.also { it[m.count] = m.middle }, 3, grade = 0, done = done, points = points)
            .let { it.copy(par = solve(it, 20, 80)?.size ?: 6) }
    }

    // ==================== HINTS ====================

    /** The next fence of the best way the solver finds, said in one sentence; [LogicHint.because] is the fox's way out. A fox that can't be stopped any more asks for undo. */
    fun hint(s: FoxTrapState): LogicHint? {
        if (status(s) == AWAY) return LogicHint("The fox got away. Undo your last fence and try another spot.", setOf(fox(s)), wrong = true)
        if (status(s) != PLAYING) return null
        val way = way(s)
        val plan = solve(s, 20, 60, 11)
        if (plan == null || plan.isEmpty()) return LogicHint("From here the fox can always slip out. Undo a fence or two and close its way sooner.", setOf(fox(s)), way.toSet(), wrong = true)
        val c = plan.first(); val m = meadow(s); val fox = fox(s)
        val words = when {
            plan.size == 1 -> "One more fence here closes the ring. The fox will have no way out."
            m.near[fox].count { free(s, it) && m.edge[it] } == 1 && m.edge[c] -> "The fox is one hop from the edge. Fence this gap now!"
            c == way.firstOrNull() -> "The fox wants to run here next. Fence it off."
            c in way -> "Fence here to cut the fox's shortest way out before it gets there."
            else -> "Fence here: it closes a second way out the fox could take."
        }
        return LogicHint(words, setOf(c), way.toSet(), put = c)
    }
    fun follow(s: FoxTrapState, h: LogicHint) = if (h.wrong) undo(s) else place(s, h.at.first())
}

/** Fewest fences that would shut the fox in if it stood still: the most hex-disjoint ways from it to the edge, by augmenting paths. */
internal class FoxTrapCut private constructor(private val m: FoxTrapMeadow) {
    private val n = m.count; private val sink = 2 * n
    private val head = IntArray(2 * n + 1) { -1 }; private val nxt = ArrayList<Int>(); private val to = ArrayList<Int>(); private val base = ArrayList<Int>()
    private val inner = IntArray(n)
    private fun add(a: Int, b: Int, c: Int): Int { val e = to.size; to += b; base += c; nxt += head[a]; head[a] = e; to += a; base += 0; nxt += head[b]; head[b] = e + 1; return e }
    init { for (v in 0 until n) inner[v] = add(2 * v, 2 * v + 1, 1); for (v in 0 until n) { for (w in m.near[v]) add(2 * v + 1, 2 * w, BIG); if (m.edge[v]) add(2 * v + 1, sink, BIG) } }
    private val T = to.toIntArray(); private val N = nxt.toIntArray(); private val B = base.toIntArray()
    private val cap = IntArray(B.size); private val prev = IntArray(2 * n + 1); private val q = IntArray(2 * n + 1)
    fun count(blocked: BooleanArray, fox: Int, limit: Int): Int {
        B.copyInto(cap); for (v in 0 until n) if (blocked[v]) cap[inner[v]] = 0
        var flow = 0
        while (flow < limit) {
            prev.fill(-2); var h = 0; var t = 0; val src = 2 * fox + 1; q[t++] = src; prev[src] = -1
            while (h < t && prev[sink] == -2) { val u = q[h++]; var e = head[u]; while (e >= 0) { val v = T[e]; if (cap[e] > 0 && prev[v] == -2) { prev[v] = e; q[t++] = v }; e = N[e] } }
            if (prev[sink] == -2) break
            var v = sink; while (v != src) { val e = prev[v]; cap[e] -= 1; cap[e xor 1] += 1; v = T[e xor 1] }
            flow++
        }
        return flow
    }
    companion object { private const val BIG = 1 shl 20; fun of(m: FoxTrapMeadow) = FoxTrapCut(m) }
}
