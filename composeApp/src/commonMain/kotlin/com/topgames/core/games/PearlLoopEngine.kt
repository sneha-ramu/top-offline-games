package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Pearl Loop (Masyu): draw one closed loop through the middles of the squares of an [n] by [n] board, going through every pearl.
 * On a black pearl the loop turns, and goes straight through the next square on both sides. On a white pearl it goes straight
 * through, and turns on at least one of the squares just before or after. [pearls]: 0 none, 1 white, 2 black.
 * Edges join side by side squares: first the [n] - 1 across in each row, then the [n] - 1 down in each column ([PearlLoop.Board.edges]).
 * [answer] has 1 on the loop's edges. [lines] is the player's drawing: 0 open, 1 line, 2 a cross (no line).
 */
@Serializable
data class PearlLoopState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean, val pearls: List<Int>, val answer: List<Int>,
    val lines: List<Int> = List(2 * n * (n - 1)) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

object PearlLoop {
    const val OPEN = 0; const val LINE = 1; const val CROSS = 2; const val WHITE = 1; const val BLACK = 2
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")
    /** Right, down, left, up. */
    private val DX = intArrayOf(1, 0, -1, 0); private val DY = intArrayOf(0, 1, 0, -1)

    class Board(val n: Int, val pearls: List<Int>) {
        val size = n * n
        val count = 2 * n * (n - 1)
        /** The edge leaving square [i] in direction [d] (0 right, 1 down, 2 left, 3 up), or -1 at the border. */
        val out: Array<IntArray> = Array(size) { i -> val x = i % n; val y = i / n; IntArray(4) { d -> when (d) {
            0 -> if (x < n - 1) y * (n - 1) + x else -1; 2 -> if (x > 0) y * (n - 1) + x - 1 else -1
            1 -> if (y < n - 1) n * (n - 1) + x * (n - 1) + y else -1; else -> if (y > 0) n * (n - 1) + x * (n - 1) + y - 1 else -1 } } }
        /** The two squares of each edge. */
        val ends: Array<IntArray> = Array(count) { e -> if (e < n * (n - 1)) { val y = e / (n - 1); val x = e % (n - 1); intArrayOf(y * n + x, y * n + x + 1) } else { val f = e - n * (n - 1); val x = f / (n - 1); val y = f % (n - 1); intArrayOf(y * n + x, (y + 1) * n + x) } }
        fun step(i: Int, d: Int): Int { val x = i % n + DX[d]; val y = i / n + DY[d]; return if (x in 0 until n && y in 0 until n) y * n + x else -1 }
        val pearlCells = (0 until size).filter { pearls[it] != 0 }
    }

    // ==================== SOLVING ====================
    // k[e]: 0 not known, 1 line, 2 no line.

    /** Lines through square [i] and edges still open there. */
    private fun degree(b: Board, k: IntArray, i: Int): Pair<Int, Int> { var l = 0; var u = 0; for (e in b.out[i]) if (e >= 0) { if (k[e] == 1) l++ else if (k[e] == 0) u++ }; return l to u }

    /** The line pieces: for each end square of a piece, the square at its other end (else -2), and in [len] the edges of that piece. */
    private fun pieces(b: Board, k: IntArray, len: IntArray? = null): IntArray {
        val far = IntArray(b.size) { -2 }
        for (s in 0 until b.size) { if (far[s] != -2) continue; val (l, _) = degree(b, k, s); if (l != 1) continue
            var prev = -1; var cur = s; var edges = 0
            while (true) { var nx = -1; for (e in b.out[cur]) if (e >= 0 && k[e] == 1) { val o = if (b.ends[e][0] == cur) b.ends[e][1] else b.ends[e][0]; if (o != prev) { nx = o; break } }
                if (nx < 0) break; prev = cur; cur = nx; edges++ }
            far[s] = cur; far[cur] = s; if (len != null) { len[s] = edges; len[cur] = edges } }
        return far
    }

    /** The plain rules until nothing changes. False when they clash. */
    private fun rules(b: Board, k: IntArray, rounds: Int = 9999): Boolean {
        var changed = true; var left = rounds; val n = b.n
        fun set(e: Int, v: Int): Boolean { if (e < 0) return v == 2; if (k[e] == v) return true; if (k[e] != 0) return false; k[e] = v; changed = true; return true }
        fun edge(i: Int, d: Int) = if (i < 0) -1 else b.out[i][d]
        fun st(e: Int) = if (e < 0) 2 else k[e]
        while (changed && left-- > 0) {
            changed = false
            for (i in 0 until b.size) { val (l, u) = degree(b, k, i); val pearl = b.pearls[i] != 0
                if (l > 2) return false
                if (l == 2) { for (e in b.out[i]) if (e >= 0 && k[e] == 0 && !set(e, 2)) return false; continue }
                if (l == 1 && u == 0) return false
                if (l == 1 && u == 1) { for (e in b.out[i]) if (e >= 0 && k[e] == 0 && !set(e, 1)) return false }
                if (l == 0 && u < 2) { if (pearl) return false; for (e in b.out[i]) if (e >= 0 && k[e] == 0 && !set(e, 2)) return false }
                if (pearl && l == 0 && u == 2) for (e in b.out[i]) if (e >= 0 && k[e] == 0 && !set(e, 1)) return false }
            for (i in b.pearlCells) {
                if (b.pearls[i] == BLACK) for (d in 0 until 4) { val e = edge(i, d); val nb = b.step(i, d); val e2 = edge(nb, d); val opp = edge(i, (d + 2) % 4)
                    // Room for two straight steps, one turn: exactly one of each opposite pair, and the step goes on straight.
                    if (st(e2) == 2 && !set(e, 2)) return false
                    if (st(e) == 1) { if (!set(e2, 1) || !set(opp, 2)) return false; for (p in listOf((d + 1) % 4, (d + 3) % 4)) if (!set(edge(nb, p), 2)) return false }
                    if (st(e) == 2 && !set(opp, 1)) return false }
                else { // White: straight through, and a turn just before or after.
                    for (d in 0 until 2) { val a = edge(i, d); val c = edge(i, d + 2); val pa = edge(i, (d + 1) % 4); val pc = edge(i, (d + 3) % 4)
                        if (st(a) == 1 || st(c) == 1) { if (!set(a, 1) || !set(c, 1) || !set(pa, 2) || !set(pc, 2)) return false }
                        if (st(a) == 2 || st(c) == 2) { if (!set(a, 2) || !set(c, 2) || !set(pa, 1) || !set(pc, 1)) return false } }
                    for (d in 0 until 4) { val e = edge(i, d); if (st(e) != 1) continue; val nb = b.step(i, d); val o = b.step(i, (d + 2) % 4)
                        // Going straight on through one side forces a turn on the other.
                        if (st(edge(nb, d)) == 1 && !set(edge(o, (d + 2) % 4), 2)) return false
                        if (st(edge(o, (d + 2) % 4)) == 1 && !set(edge(nb, d), 2)) return false } } }
            if (changed) continue
            if (!oneLoopAtMost(b, k)) return false
            // No small loops: an open edge joining the two ends of one piece closes it, which is only right when nothing else is left.
            val len = IntArray(b.size); val far = pieces(b, k, len); val lines = k.count { it == 1 }; val allPearls = b.pearlCells.all { degree(b, k, it).first > 0 }
            for (e in 0 until b.count) if (k[e] == 0) { val (p, q) = b.ends[e]; if (far[p] != q) continue
                if (len[p] < lines || !allPearls) { if (!set(e, 2)) return false } }
        }
        return true
    }

    /** False when the lines already close a loop that leaves other lines or a pearl outside it. */
    private fun oneLoopAtMost(b: Board, k: IntArray): Boolean {
        val seen = BooleanArray(b.size); val lines = k.count { it == 1 }
        for (s in 0 until b.size) { if (seen[s] || degree(b, k, s).first != 2) continue
            var prev = -1; var cur = s; var len = 0; var closed = false
            while (true) { seen[cur] = true; val nx = b.out[cur].filter { it >= 0 && k[it] == 1 }.map { e -> b.ends[e].first { it != cur } }.firstOrNull { it != prev } ?: break
                prev = cur; cur = nx; len++; if (cur == s) { closed = true; break }; if (degree(b, k, cur).first != 2) break }
            if (closed && (len < lines || b.pearlCells.any { degree(b, k, it).first == 0 })) return false }
        return true
    }

    /** True when the lines make one closed loop through every pearl. */
    fun closed(b: Board, k: IntArray): Boolean {
        val on = (0 until b.size).filter { degree(b, k, it).first > 0 }; if (on.isEmpty()) return false
        if (on.any { degree(b, k, it).first != 2 }) return false
        if (b.pearlCells.any { it !in on }) return false
        var prev = -1; var cur = on[0]; var len = 0
        while (true) { val nx = b.out[cur].filter { it >= 0 && k[it] == 1 }.map { x -> b.ends[x].first { it != cur } }.first { it != prev }; prev = cur; cur = nx; len++; if (cur == on[0]) break; if (len > b.size) return false }
        return len == on.size
    }

    /** Solves as far as [skill] allows: 0 the plain rules, 1 also a guess with a short look ahead, 2 a guess followed all the way. False on a clash. */
    fun settle(b: Board, k: IntArray, skill: Int): Boolean {
        while (true) {
            if (!rules(b, k)) return false
            if (skill >= 1 && trial(b, k, if (skill >= 2) 9999 else 3)) continue
            return true
        }
    }
    private fun trial(b: Board, k: IntArray, depth: Int): Boolean {
        var any = false
        for (e in 0 until b.count) if (k[e] == 0) for (v in 1..2) { val t = k.copyOf(); t[e] = v; if (!rules(b, t, depth)) { k[e] = 3 - v; any = true; if (!rules(b, k)) return true; break } }
        return any
    }
    fun full(b: Board, k: IntArray) = k.all { it != 0 } && closed(b, k)
    fun hardest(b: Board): Int { for (s in 0..2) { val k = IntArray(b.count); if (settle(b, k, s) && full(b, k)) return s }; return -1 }

    /** Up to [limit] loops, by plain search. */
    fun answers(b: Board, limit: Int = 2): List<Set<Int>> {
        val out = ArrayList<Set<Int>>()
        fun go(k: IntArray) {
            if (out.size >= limit || !rules(b, k)) return
            // Branch next to the line where there is a choice.
            val e = (0 until b.count).filter { k[it] == 0 }.minByOrNull { e -> -b.ends[e].sumOf { degree(b, k, it).first } }
            if (e == null) { if (closed(b, k)) out += (0 until b.count).filter { k[it] == 1 }.toSet(); return }
            for (v in 1..2) { val t = k.copyOf(); t[e] = v; go(t) }
        }
        go(IntArray(b.count)); return out
    }

    // ==================== MAKING ====================

    /** A random loop: the outline of a blob of the little squares between the board's square middles. Returns edges with 1 on the loop. */
    private fun loop(n: Int, rng: Random, area: Float): IntArray? {
        val m = n - 1; val inside = BooleanArray(m * m); val b = Board(n, List(n * n) { 0 })
        fun face(x: Int, y: Int) = x in 0 until m && y in 0 until m && inside[y * m + x]
        fun edges(): IntArray { val k = IntArray(b.count) { 2 }
            for (y in 0 until n) for (x in 0 until n - 1) if (face(x, y - 1) != face(x, y)) k[b.out[y * n + x][0]] = 1
            for (x in 0 until n) for (y in 0 until n - 1) if (face(x - 1, y) != face(x, y)) k[b.out[y * n + x][1]] = 1
            return k }
        fun simple(k: IntArray): Boolean { if ((0 until b.size).any { i -> b.out[i].count { it >= 0 && k[it] == 1 }.let { it != 0 && it != 2 } }) return false; return closed(b, k) }
        // Grow the blob a piece at a time, choosing pieces that put the outline through more squares and leave room for more pearls.
        inside[rng.nextInt(m * m)] = true; val goal = (m * m * area).toInt()
        while (inside.count { it } < goal) {
            var best = Int.MIN_VALUE; val good = ArrayList<Pair<Int, Int>>()
            for (f in 0 until m * m) { if (inside[f] || listOf(f % m > 0 && inside[f - 1], f % m < m - 1 && inside[f + 1], f >= m && inside[f - m], f < m * m - m && inside[f + m]).none { it }) continue
                inside[f] = true; val k = edges(); inside[f] = false; if (!simple(k)) continue
                val sc = worth(b, k) * 4 + rng.nextInt(6); good += f to sc; if (sc > best) best = sc }
            if (good.isEmpty()) break
            val pick = good.filter { it.second >= best - 2 }; inside[pick[rng.nextInt(pick.size)].first] = true
        }
        val k = edges(); return if (simple(k)) k else null
    }

    /** How good a loop looks for a puzzle: squares it passes plus squares that could hold a pearl. */
    private fun worth(b: Board, k: IntArray): Int {
        fun on(i: Int, d: Int) = i >= 0 && b.out[i][d].let { it >= 0 && k[it] == 1 }
        fun turns(i: Int) = (on(i, 0) || on(i, 2)) && (on(i, 1) || on(i, 3))
        fun straight(i: Int) = (on(i, 0) && on(i, 2)) || (on(i, 1) && on(i, 3))
        var w = 0
        for (i in 0 until b.size) { if (!turns(i) && !straight(i)) continue; w++
            if (turns(i) && (0 until 4).filter { on(i, it) }.all { d -> straight(b.step(i, d)) }) w += 2
            else if (straight(i) && (0 until 4).filter { on(i, it) }.any { d -> turns(b.step(i, d)) }) w += 2 }
        return w
    }

    class Plan(val n: Int, val grade: Int, val skill: Int, val keep: Float, val area: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(6, 0, 0, .7f, .6f)
        level <= 8 -> Plan(6, 0, 0, .5f, .6f)
        level <= 15 -> Plan(7, 1, 0, .45f, .6f)
        level % 6 == 0 && level < 60 -> Plan(6, 2, 1, .3f, .6f)
        level <= 28 -> Plan(8, 2, 1, .4f, .6f)
        level <= 45 -> Plan(9, 2, 1, .35f, .6f)
        level <= 70 -> Plan(10, 3, 1, .35f, .6f)
        else -> Plan(10, 4, 1, .3f, .6f)
    }
    fun sizePlan(n: Int) = when { n <= 6 -> Plan(6, 0, 0, .5f, .6f); n <= 7 -> Plan(7, 1, 0, .45f, .6f); n <= 8 -> Plan(8, 2, 1, .4f, .6f); else -> Plan(10, 3, 1, .35f, .6f) }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): PearlLoopState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val n = p.n; var best: PearlLoopState? = null
        for (turn in 0 until 300) {
            val k = loop(n, rng, p.area) ?: continue; val b0 = Board(n, List(n * n) { 0 })
            fun lineOut(i: Int, d: Int) = i >= 0 && b0.out[i][d].let { it >= 0 && k[it] == 1 }
            fun turns(i: Int) = (lineOut(i, 0) || lineOut(i, 2)) && (lineOut(i, 1) || lineOut(i, 3))
            fun straight(i: Int) = (lineOut(i, 0) && lineOut(i, 2)) || (lineOut(i, 1) && lineOut(i, 3))
            // Every square where a pearl would be true.
            val can = IntArray(n * n)
            for (i in 0 until n * n) {
                if (turns(i) && (0 until 4).filter { lineOut(i, it) }.all { d -> straight(b0.step(i, d)) }) can[i] = BLACK
                if (straight(i)) { val ds = (0 until 4).filter { lineOut(i, it) }; if (ds.any { d -> turns(b0.step(i, d)) }) can[i] = WHITE }
            }
            val pearls = can.copyOf()
            fun solves(ps: IntArray, skill: Int): Boolean { val b = Board(n, ps.toList()); val t = IntArray(b.count); return settle(b, t, skill) && full(b, t) }
            // With every pearl it can hold the loop must already follow, or this loop is no good.
            // Gentle levels want a loop that plain rules can follow.
            val need = (0..maxOf(p.skill, if (turn < 12) 0 else 1)).firstOrNull { solves(pearls, it) } ?: continue; val skill = maxOf(p.skill, need)
            // Take pearls away while the loop still follows, down to about [Plan.keep] of them.
            val order = (0 until n * n).filter { pearls[it] != 0 }.shuffled(rng); val goal = (order.size * p.keep).toInt()
            for (i in order) { if (order.count { pearls[it] != 0 } <= goal) break; val was = pearls[i]; pearls[i] = 0; if (!solves(pearls, skill)) pearls[i] = was }
            val b = Board(n, pearls.toList()); val hard = hardest(b)
            val s = PearlLoopState(level, p.grade, n, endless, pearls.toList(), k.map { if (it == 1) 1 else 0 }, hardest = hard, done = done, points = points)
            if (hard >= p.skill) return s
            if (best == null || hard > best.hardest) best = s
            if (turn > 8) return best!!
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }

    // ==================== PLAYING ====================

    fun board(s: PearlLoopState) = Board(s.n, s.pearls)
    fun won(s: PearlLoopState) = s.lines.indices.all { (s.lines[it] == LINE) == (s.answer[it] == 1) }
    fun stars(s: PearlLoopState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: PearlLoopState) = (s.n * s.n * 5 + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    /** Pearls whose rule the drawing already keeps. */
    fun happy(s: PearlLoopState): Set<Int> {
        val b = board(s); val out = HashSet<Int>()
        fun on(i: Int, d: Int) = i >= 0 && b.out[i][d].let { it >= 0 && s.lines[it] == LINE }
        fun straight(i: Int) = (on(i, 0) && on(i, 2)) || (on(i, 1) && on(i, 3))
        fun turn(i: Int) = (0 until 4).count { on(i, it) } == 2 && !straight(i)
        for (i in b.pearlCells) { val ds = (0 until 4).filter { on(i, it) }; if (ds.size != 2) continue
            if (b.pearls[i] == BLACK && turn(i) && ds.all { d -> straight(b.step(i, d)) }) out += i
            if (b.pearls[i] == WHITE && straight(i) && ds.any { d -> turn(b.step(i, d)) }) out += i }
        return out
    }
    /** Plain mistakes: squares with three or four lines, and pearls whose rule is already broken. */
    fun clashes(s: PearlLoopState): Set<Int> {
        val b = board(s); val out = HashSet<Int>()
        fun on(i: Int, d: Int) = i >= 0 && b.out[i][d].let { it >= 0 && s.lines[it] == LINE }
        fun gone(i: Int, d: Int) = i < 0 || b.out[i][d].let { it < 0 || s.lines[it] == CROSS }
        for (i in 0 until b.size) if ((0 until 4).count { on(i, it) } > 2) out += i
        for (i in b.pearlCells) { val ds = (0 until 4).filter { on(i, it) }
            if (b.pearls[i] == BLACK) { if (on(i, 0) && on(i, 2) || on(i, 1) && on(i, 3)) out += i; for (d in ds) { val nb = b.step(i, d); if (on(nb, (d + 1) % 4) || on(nb, (d + 3) % 4) || gone(nb, d)) out += i } }
            else { if (ds.size == 2 && (ds[1] - ds[0]) % 2 != 0) out += i
                if (ds.size == 2 && (ds[1] - ds[0]) % 2 == 0 && ds.all { d -> val nb = b.step(i, d); on(nb, d) }) out += i } }
        return out
    }
    fun closedNow(s: PearlLoopState): Boolean { val b = board(s); return closed(b, IntArray(b.count) { if (s.lines[it] == LINE) 1 else 0 }) }
    fun set(s: PearlLoopState, changes: Map<Int, Int>): PearlLoopState { val (c, l) = s.log.move(s.lines, changes); return if (c === s.lines) s else s.copy(lines = c, log = l) }
    fun clear(s: PearlLoopState) = set(s, s.lines.indices.filter { s.lines[it] != OPEN }.associateWith { OPEN })
    fun undo(s: PearlLoopState) = s.log.undo(s.lines)?.let { (c, l) -> s.copy(lines = c, log = l) } ?: s
    fun redo(s: PearlLoopState) = s.log.redo(s.lines)?.let { (c, l) -> s.copy(lines = c, log = l) } ?: s

    // ==================== HINTS ====================
    // A hint's [LogicHint.at] holds edges; [LogicHint.because] holds squares.

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    fun hint(s: PearlLoopState): LogicHint? {
        if (won(s)) return null
        s.lines.indices.firstOrNull { s.lines[it] == LINE && s.answer[it] == 0 }?.let { return LogicHint("This piece of line doesn't belong in the loop. Rub it out first.", setOf(it), put = OPEN, wrong = true) }
        s.lines.indices.firstOrNull { s.lines[it] == CROSS && s.answer[it] == 1 }?.let { return LogicHint("The loop passes here, but it's crossed out. Take the cross away.", setOf(it), put = OPEN, wrong = true) }
        val b = board(s); val k = IntArray(b.count) { when (s.lines[it]) { LINE -> 1; CROSS -> 2; else -> 0 } }
        return step(b, k)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 1) LINE else CROSS) }
            ?: s.answer.indices.firstOrNull { s.answer[it] == 1 && s.lines[it] != LINE }?.let { LogicHint("This one is hard to see: the loop runs here.", setOf(it), put = LINE) }
    }

    /** The first step a person would see, easiest kind first. */
    fun step(b: Board, k: IntArray): Step? {
        fun edge(i: Int, d: Int) = if (i < 0) -1 else b.out[i][d]
        fun st(e: Int) = if (e < 0) 2 else k[e]
        for (i in b.pearlCells) {
            if (b.pearls[i] == BLACK) for (d in 0 until 4) { val e = edge(i, d); if (st(e) != 0) continue; val nb = b.step(i, d); val e2 = edge(nb, d)
                if (st(e2) == 2) return Step(0, "A black pearl's chain runs straight for two squares, and there's no room this way. So it can't leave here.", setOf(e), setOf(i), 2)
                if (st(edge(i, (d + 2) % 4)) == 2) return Step(0, "A black pearl turns a corner, and the opposite way is shut. So the chain leaves this way.", setOf(e), setOf(i), 1)
                if (st(edge(i, (d + 2) % 4)) == 1) return Step(0, "A black pearl turns a corner, so the chain can't run straight through it.", setOf(e), setOf(i), 2) }
            if (b.pearls[i] == BLACK) for (d in 0 until 4) if (st(edge(i, d)) == 1) { val nb = b.step(i, d); val more = listOf(edge(nb, d)).filter { st(it) == 0 }.toSet(); val side = listOf(edge(nb, (d + 1) % 4), edge(nb, (d + 3) % 4)).filter { it >= 0 && st(it) == 0 }.toSet()
                if (more.isNotEmpty()) return Step(0, "From a black pearl the chain runs straight for two squares, so it carries on here.", more, setOf(i, nb), 1)
                if (side.isNotEmpty()) return Step(0, "From a black pearl the chain runs straight through the next square, so it can't turn there.", side, setOf(i, nb), 2) }
            if (b.pearls[i] == WHITE) for (d in 0 until 2) { val a = edge(i, d); val c = edge(i, d + 2); val pa = edge(i, (d + 1) % 4); val pc = edge(i, (d + 3) % 4)
                val way = if (st(a) == 1 || st(c) == 1 || st(pa) == 2 || st(pc) == 2) listOf(a, c) else if (st(a) == 2 || st(c) == 2 || st(pa) == 1 || st(pc) == 1) listOf(pa, pc) else null
                val todo = way?.filter { it >= 0 && st(it) == 0 }.orEmpty(); val shut = (if (way == listOf(a, c)) listOf(pa, pc) else listOf(a, c)).filter { it >= 0 && st(it) == 0 }
                if (todo.isNotEmpty()) return Step(0, "A white pearl goes straight through, and only this way is open. So the chain runs straight across it.", todo.toSet(), setOf(i), 1)
                if (way != null && shut.isNotEmpty()) return Step(0, "A white pearl goes straight through, so the chain can't turn on it.", shut.toSet(), setOf(i), 2) }
            if (b.pearls[i] == WHITE) for (d in 0 until 4) { if (st(edge(i, d)) != 1) continue; val nb = b.step(i, d); val o = b.step(i, (d + 2) % 4)
                if (st(edge(nb, d)) == 1 && st(edge(o, (d + 2) % 4)) == 0) return Step(0, "A white pearl needs a turn beside it. The chain runs straight on this side, so it turns on the other.", setOf(edge(o, (d + 2) % 4)), setOf(i, nb), 2) }
        }
        for (i in 0 until b.size) { val (l, u) = degree(b, k, i); val open = b.out[i].filter { it >= 0 && k[it] == 0 }.toSet(); if (open.isEmpty()) continue
            if (l == 2) return Step(0, "This square already has its two lines, so it can't take another.", open, setOf(i), 2)
            if (l == 1 && u == 1) return Step(0, "The line here has only one way to go on, so it goes that way.", open, setOf(i), 1)
            if (l == 0 && u == 1) return Step(0, "The loop can't come in here and get out again, so it doesn't come here.", open, setOf(i), 2)
            if (b.pearls[i] != 0 && l == 0 && u == 2) return Step(0, "The loop must pass this pearl, and these are its only two ways.", open, setOf(i), 1) }
        val far = pieces(b, k); val lines = k.count { it == 1 }
        for (e in 0 until b.count) if (k[e] == 0) { val (p, q) = b.ends[e]; if (far[p] != q) continue
            val t = k.copyOf(); t[e] = 1; if (!closed(b, t) || t.count { it == 1 } != lines + 1) return Step(0, "Joining here would close a small loop and leave the rest out, so it stays open.", setOf(e), setOf(p, q), 2) }
        for (e in 0 until b.count) if (k[e] == 0) for (v in 1..2) {
            val t = k.copyOf(); t[e] = v
            if (!settle(b, t, 0)) {
                val near = b.ends[e].toSet()
                return Step(if (rules(b, k.copyOf().also { it[e] = v }, 3)) 2 else 1, if (v == 1) "Suppose the loop ran here: the lines it forces soon break a rule. So it doesn't." else "Suppose the loop didn't run here: it would soon be stuck. So it does.", setOf(e), near, 3 - v)
            }
        }
        return null
    }

    fun follow(s: PearlLoopState, h: LogicHint): PearlLoopState = set(s, h.at.associateWith { if (h.wrong) OPEN else h.put })
}
