package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.pow
import kotlin.random.Random

/**
 * One Unblock board of [size] by [size]. Block 0 is the red one; it lies across row [exitRow] and leaves through the gate on the right.
 * [shapes] says for each block how long it is, whether it stands upright and which row or column it lies in (see [UnblockBlock]).
 * [cells] is where each block is now along its own line (the column of its left end, or the row of its top end).
 * [par] is the fewest moves that free the red block from [start]; one move slides one block any distance.
 */
@Serializable
data class UnblockState(
    val level: Int, val grade: Int, val endless: Boolean, val size: Int, val exitRow: Int,
    val shapes: List<Int>, val start: List<Int>, val par: Int,
    val cells: List<Int> = start, val moves: Int = 0,
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

/** How a block lies: [long] squares, upright or across, in row or column [lane]. */
data class UnblockBlock(val long: Int, val upright: Boolean, val lane: Int) {
    fun pack() = long or (if (upright) 8 else 0) or (lane shl 4)
    /** The squares it covers when its first square is at [at]. */
    fun squares(at: Int, n: Int): List<Int> = List(long) { k -> if (upright) (at + k) * n + lane else lane * n + at + k }
    companion object { fun of(p: Int) = UnblockBlock(p and 7, p and 8 != 0, p shr 4) }
}

object Unblock {
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")

    fun blocks(s: UnblockState) = s.shapes.map(UnblockBlock::of)
    fun solved(s: UnblockState) = s.cells[0] == s.size - UnblockBlock.of(s.shapes[0]).long
    fun stars(s: UnblockState) = when { s.moves <= s.par -> 3; s.moves <= s.par + maxOf(2, s.par / 3) -> 2; else -> 1 }
    fun score(s: UnblockState) = (s.par * 25 + 60 - (s.moves - s.par).coerceAtLeast(0) * 6 - s.hints * 15).coerceAtLeast(30)

    /** Which block covers square [i] now, or -1. */
    fun blockAt(s: UnblockState, i: Int): Int { val b = blocks(s); for (k in b.indices) if (i in b[k].squares(s.cells[k], s.size)) return k; return -1 }

    /** How far block [k] can slide now: the lowest and highest place for its first square. */
    fun range(s: UnblockState, k: Int): IntRange {
        val b = blocks(s); val n = s.size; val taken = BooleanArray(n * n)
        for (j in b.indices) if (j != k) for (q in b[j].squares(s.cells[j], n)) taken[q] = true
        val me = b[k]; var lo = s.cells[k]; var hi = s.cells[k]
        while (lo > 0 && !me.squares(lo - 1, n).any { taken[it] }) lo--
        while (hi < n - me.long && !me.squares(hi + 1, n).any { taken[it] }) hi++
        return lo..hi
    }

    /** Slides block [k] to [to] (inside its [range]). With [join] a slide of the same block as the last move counts as part of it. */
    fun slide(s: UnblockState, k: Int, to: Int, join: Boolean = false): UnblockState {
        if (to == s.cells[k] || to !in range(s, k)) return s
        val last = s.log.past.lastOrNull()
        if (join && last != null && last.at == listOf(k)) {
            val back = s.log.undo(s.cells) ?: return s
            if (back.first[k] == to) return s.copy(cells = back.first, log = back.second.copy(next = emptyList()), moves = s.moves - 1)
            val (c, l) = back.second.move(back.first, mapOf(k to to)); return s.copy(cells = c, log = l)
        }
        val (c, l) = s.log.move(s.cells, mapOf(k to to)); return s.copy(cells = c, log = l, moves = s.moves + 1)
    }
    fun undo(s: UnblockState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves - 1) } ?: s
    fun redo(s: UnblockState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, moves = s.moves + 1) } ?: s
    fun restart(s: UnblockState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, moves = 0) }

    // ==================== SEARCHING ====================

    /** All places of all blocks, packed three bits each into one number, and the moves between them. */
    private class Net(val n: Int, val parts: List<UnblockBlock>) {
        val k = parts.size
        val mask = Array(k) { b -> LongArray(n) { p -> if (p + parts[b].long > n) -1L else parts[b].squares(p, n).fold(0L) { m, q -> m or (1L shl q) } } }
        val goal = n - parts[0].long
        fun at(code: Long, b: Int) = ((code shr (3 * b)) and 7L).toInt()
        fun taken(code: Long): Long { var m = 0L; for (b in 0 until k) m = m or mask[b][at(code, b)]; return m }
        fun code(cells: List<Int>): Long { var c = 0L; for (b in cells.indices) c = c or (cells[b].toLong() shl (3 * b)); return c }
        fun solved(code: Long) = at(code, 0) == goal
        /** Calls [next] with every board one move away. */
        inline fun around(code: Long, next: (Long) -> Unit) {
            val all = taken(code)
            for (b in 0 until k) {
                val p = at(code, b); val rest = all and mask[b][p].inv(); val clear = code and (7L shl (3 * b)).inv()
                var q = p - 1; while (q >= 0 && mask[b][q] and rest == 0L) { next(clear or (q.toLong() shl (3 * b))); q-- }
                q = p + 1; while (q + parts[b].long <= n && mask[b][q] and rest == 0L) { next(clear or (q.toLong() shl (3 * b))); q++ }
            }
        }
    }

    /** A plain table from packed boards to numbers, faster than a HashMap of boxes. */
    private class Table(cap: Int = 1 shl 12) {
        private var keys = LongArray(cap); private var vals = IntArray(cap); private var used = BooleanArray(cap); var size = 0; private set
        private fun slot(k: Long): Int { var h = (k * -0x61c8864680b583ebL ushr 33).toInt() and (keys.size - 1); while (used[h] && keys[h] != k) h = (h + 1) and (keys.size - 1); return h }
        operator fun get(k: Long): Int { val h = slot(k); return if (used[h]) vals[h] else -1 }
        fun has(k: Long) = used[slot(k)]
        operator fun set(k: Long, v: Int) {
            if (size * 2 >= keys.size) grow()
            val h = slot(k); if (!used[h]) { used[h] = true; keys[h] = k; size++ }; vals[h] = v
        }
        private fun grow() { val ok = keys; val ov = vals; val ou = used; keys = LongArray(ok.size * 2); vals = IntArray(ok.size * 2); used = BooleanArray(ok.size * 2); size = 0; for (i in ok.indices) if (ou[i]) set(ok[i], ov[i]) }
    }

    /** Every board that can be reached from [from], with its distance to the nearest freed board. Null when none frees the red block or there are more than [most]. */
    private fun spread(net: Net, from: Long, most: Int): Pair<LongArray, Table>? {
        val seen = Table(); val list = ArrayList<Long>(); seen[from] = 0; list += from; var i = 0
        while (i < list.size) { net.around(list[i++]) { c -> if (!seen.has(c)) { seen[c] = 0; list += c } }; if (list.size > most) return null }
        val dist = Table(list.size.takeHighestOneBit() * 4); val queue = LongArray(list.size); var head = 0; var tail = 0
        for (c in list) if (net.solved(c)) { dist[c] = 0; queue[tail++] = c }
        if (tail == 0) return null
        while (head < tail) { val c = queue[head++]; val d = dist[c]; net.around(c) { e -> if (!dist.has(e)) { dist[e] = d + 1; queue[tail++] = e } } }
        return list.toLongArray() to dist
    }

    /** The fewest moves from [s] to a freed red block, and the first of them as (block, place). Null when it can't be freed. */
    fun solve(s: UnblockState): Pair<Int, List<Pair<Int, Int>>>? {
        val net = Net(s.size, blocks(s)); val from = net.code(s.cells); if (net.solved(from)) return 0 to emptyList()
        val back = HashMap<Long, Long>(); back[from] = from; var level = listOf(from); var end = -1L
        while (level.isNotEmpty() && end < 0) {
            val next = ArrayList<Long>()
            for (c in level) { net.around(c) { e -> if (e !in back) { back[e] = c; next += e; if (end < 0 && net.solved(e)) end = e } }; if (end >= 0) break }
            level = next
        }
        if (end < 0) return null
        val way = ArrayList<Long>(); var c = end; while (c != from) { way += c; c = back.getValue(c) }; way += from; way.reverse()
        val steps = (1 until way.size).map { i -> val a = way[i - 1]; val b = way[i]; val k = (0 until net.k).first { net.at(a, it) != net.at(b, it) }; k to net.at(b, k) }
        return steps.size to steps
    }

    // ==================== MAKING ====================

    class Plan(val least: Int, val most: Int, val few: Int, val many: Int)
    fun plan(level: Int): Plan {
        val t = ((level - 1).coerceAtMost(200) / 200f); var least = 2 + (24 * t.toDouble().pow(.8)).toInt()
        if (level > 6 && level % 7 == 0) least = (least * .6f).toInt().coerceAtLeast(3)
        val blocks = 4 + (9 * t.toDouble().pow(.6)).toInt()
        return Plan(least, least + 1 + least / 5, (blocks - 1).coerceAtLeast(3), (blocks + 1).coerceAtMost(13))
    }
    fun gradePlan(g: Int) = when (g) { 0 -> Plan(4, 8, 5, 8); 1 -> Plan(9, 15, 7, 10); 2 -> Plan(16, 23, 9, 12); else -> Plan(24, 40, 10, 13) }
    private fun gradeOf(par: Int) = when { par <= 8 -> 0; par <= 15 -> 1; par <= 23 -> 2; else -> 3 }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): UnblockState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed); val n = 6; val row = 2
        var best: Try? = null; var budget = 2600 // caps the work on a slow phone: past it, the hardest board found so far is used
        // Climb: change one block at a time in the hardest position found so far, and keep the change when the puzzle gets no easier.
        for (restart in 0 until 40) {
            var cur: Try? = null
            for (k in 0 until 60) { cur = judge(n, layout(n, row, rng.nextInt(p.few, p.many + 1), rng) ?: continue); if (cur != null) break }
            if (cur == null) continue
            for (step in 0 until 260) {
                if (cur!!.far >= p.least || --budget < 0) break
                val next = judge(n, change(cur.hardest, n, row, p.many + 1, rng) ?: continue) ?: continue
                if (next.far >= cur.far) cur = next
            }
            if (best == null || cur!!.far > best.far) best = cur
            if (best!!.far >= p.least || budget < 0) break
        }
        val t = best!!; val want = if (t.far >= p.least) rng.nextInt(p.least, minOf(p.most, t.far) + 1) else t.far
        val pick = t.all.filter { t.dist[it] == want }; val c = pick[rng.nextInt(pick.size)]
        val net = t.net; val par = want
        return UnblockState(level, if (grade >= 0) grade else gradeOf(par), endless, n, row, net.parts.map { it.pack() }, List(net.k) { net.at(c, it) }, par, done = done, points = points)
    }

    private class Try(val net: Net, val all: LongArray, val dist: Table, val far: Int, val hardest: List<Pair<UnblockBlock, Int>>)
    private fun judge(n: Int, parts: List<Pair<UnblockBlock, Int>>): Try? {
        val net = Net(n, parts.map { it.first }); val (all, dist) = spread(net, net.code(parts.map { it.second }), 40_000) ?: return null
        var far = -1; var at = all[0]; for (c in all) { val d = dist[c]; if (d > far) { far = d; at = c } }
        return Try(net, all, dist, far, parts.indices.map { parts[it].first to net.at(at, it) })
    }
    /** Adds, takes away or moves one block (never the red one). */
    private fun change(now: List<Pair<UnblockBlock, Int>>, n: Int, row: Int, most: Int, rng: Random): List<Pair<UnblockBlock, Int>>? {
        val out = now.toMutableList(); val roll = rng.nextFloat()
        if (roll < .3f && out.size > 4) { out.removeAt(rng.nextInt(1, out.size)); return out }
        if (roll < .62f && out.size > 2) out.removeAt(rng.nextInt(1, out.size)) else if (out.size >= most) return null
        val taken = BooleanArray(n * n); for ((b, at) in out) for (q in b.squares(at, n)) taken[q] = true
        repeat(30) {
            val long = if (rng.nextFloat() < .3f) 3 else 2; val up = rng.nextBoolean(); val lane = rng.nextInt(n)
            if (!up && lane == row) return@repeat
            val b = UnblockBlock(long, up, lane); val at = rng.nextInt(0, n - long + 1)
            if (b.squares(at, n).none { taken[it] }) { out += b to at; return out }
        }
        return null
    }

    /** Red block first, then [count] more where they fit. No other block lies across the red block's row: it could never get out of the way. */
    private fun layout(n: Int, row: Int, count: Int, rng: Random): List<Pair<UnblockBlock, Int>>? {
        val taken = BooleanArray(n * n); val out = ArrayList<Pair<UnblockBlock, Int>>()
        fun put(b: UnblockBlock, at: Int): Boolean { val q = b.squares(at, n); if (q.any { taken[it] }) return false; q.forEach { taken[it] = true }; out += b to at; return true }
        put(UnblockBlock(2, false, row), rng.nextInt(0, n - 3))
        var tries = 0
        while (out.size < count + 1 && tries++ < 200) {
            val long = if (rng.nextFloat() < .26f) 3 else 2; val up = rng.nextBoolean(); val lane = rng.nextInt(n)
            if (!up && lane == row) continue
            put(UnblockBlock(long, up, lane), rng.nextInt(0, n - long + 1))
        }
        return if (out.size >= count) out else null
    }

    // ==================== HINTS ====================

    /**
     * The first move of a shortest way out, said in one sentence. [LogicHint.at] holds the block's number, [LogicHint.put] where it goes,
     * [LogicHint.because] the squares of the red block's way it is about.
     */
    fun hint(s: UnblockState): LogicHint? {
        if (solved(s)) return null
        val (left, steps) = solve(s) ?: return null
        val (k, to) = steps.first(); val b = blocks(s); val n = s.size; val me = b[k]; val from = s.cells[k]
        val far = kotlin.math.abs(to - from); val way = if (me.upright) (if (to > from) "down" else "up") else (if (to > from) "right" else "left")
        val squares = if (far == 1) "one square" else "$far squares"
        val red = b[0]; val path = (s.cells[0] + red.long until n).map { s.exitRow * n + it }.toSet()
        val inWay = me.squares(from, n).any { it in path }
        val blockers = b.indices.filter { j -> j != 0 && b[j].squares(s.cells[j], n).any { it in path } }.toSet()
        // Does a block in the way later move into a square this one leaves?
        val freed = me.squares(from, n).toSet() - me.squares(to, n).toSet()
        var cells = s.cells; var helps = false
        for ((j, t) in steps.drop(1)) { if (j in blockers && b[j].squares(t, n).any { it in freed }) { helps = true; break }; cells = cells.toMutableList().also { it[j] = t } }
        val words = when {
            k == 0 && left == 1 -> "The way is clear. Slide the red block right, out through the gate."
            k == 0 -> "Slide the red block $way $squares to give the others room."
            inWay -> "This block stands in the red block's way. Slide it $way $squares."
            helps -> "Slide this block $way $squares to free a block that blocks the red one."
            else -> "Slide this block $way $squares. The shortest way out takes $left moves."
        }
        return LogicHint(words, setOf(k), path, to)
    }
    fun follow(s: UnblockState, h: LogicHint) = slide(s, h.at.first(), h.put)
}
