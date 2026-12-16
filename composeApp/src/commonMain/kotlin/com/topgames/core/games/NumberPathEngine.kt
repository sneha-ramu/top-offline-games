package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One Number Path board of [n] by [n]. [answer] is the path, square by square. [marks] holds the number printed on a square (0 for none):
 * the path starts on 1 and ends on the biggest. [right] and [below] are walls the path can't cross.
 * [cells] keeps the player's path: the step number of each square on it (1 for the start), 0 when off it.
 */
@Serializable
data class NumberPathState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean,
    val answer: List<Int>, val marks: List<Int>, val right: List<Boolean>, val below: List<Boolean>,
    val cells: List<Int> = List(n * n) { if (marks[it] == 1) 1 else 0 },
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object NumberPath {
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    /** Squares next to [i] that a path may step to (inside the board, no wall between). */
    fun ways(n: Int, right: List<Boolean>, below: List<Boolean>, i: Int): List<Int> = buildList {
        val x = i % n; val y = i / n
        if (x + 1 < n && !right[i]) add(i + 1); if (x > 0 && !right[i - 1]) add(i - 1)
        if (y + 1 < n && !below[i]) add(i + n); if (y > 0 && !below[i - n]) add(i - n)
    }
    fun ways(s: NumberPathState, i: Int) = ways(s.n, s.right, s.below, i)

    // ==================== COUNTING PATHS ====================

    /** A board to search: neighbours as bit masks. */
    class Net(val n: Int, right: List<Boolean>, below: List<Boolean>, val marks: List<Int>) {
        val size = n * n; val near = LongArray(size) { i -> ways(n, right, below, i).fold(0L) { m, j -> m or (1L shl j) } }
        val top = marks.max(); val markAt = IntArray(top + 1).also { a -> for (i in marks.indices) if (marks[i] > 0) a[marks[i]] = i }
        val all = if (size == 64) -1L else (1L shl size) - 1
    }

    /**
     * Counts paths that start on 1, take the numbers in order, end on the last and cover every square, up to [limit].
     * Gives up after [budget] steps and then says [limit] (as if not unique). [found] gets each path.
     */
    fun count(net: Net, limit: Int = 2, budget: Int = 400_000, found: ((IntArray) -> Unit)? = null): Int {
        var got = 0; var steps = 0; val path = IntArray(net.size); val start = net.markAt[1]; val end = net.markAt[net.top]
        fun ok(at: Int, left: Long) = fine(net, at, left, end)
        fun go(at: Int, k: Int, left: Long, want: Int) {
            if (got >= limit) return
            if (++steps > budget) { got = limit; return }
            path[k] = at
            if (left == 0L) { if (at == end) { got++; found?.invoke(path.copyOf()) }; return }
            var m = net.near[at] and left
            while (m != 0L) {
                val b = m and -m; m -= b; val j = b.countTrailingZeroBits(); val mk = net.marks[j]
                if (mk != 0 && mk != want) continue
                if (j == end && left != b) continue
                val rest = left and b.inv(); if (!ok(j, rest)) continue
                go(j, k + 1, rest, if (mk != 0) want + 1 else want); if (got >= limit) return
            }
        }
        go(start, 0, net.all and (1L shl start).inv(), 2)
        return got
    }
    /** Can the squares in [left] still all be walked from [at], ending on [end]? Each needs a way in and out, and they must hang together. */
    fun fine(net: Net, at: Int, left: Long, end: Int): Boolean {
        if (left == 0L) return true
        // Every square left needs a way in and a way out (one way for the end), and they must hang together.
        var m = left
        while (m != 0L) { val b = m and -m; m -= b; val i = b.countTrailingZeroBits(); val d = (net.near[i] and (left or (1L shl at))).countOneBits(); if (d == 0 || d == 1 && i != end) return false }
        var seen = left.takeLowestOneBit(); var grow = seen
        while (grow != 0L) { var next = 0L; var g = grow; while (g != 0L) { val b = g and -g; g -= b; next = next or net.near[b.countTrailingZeroBits()] }; next = next and left and seen.inv(); seen = seen or next; grow = next }
        return seen == left
    }
    fun answers(s: NumberPathState) = count(Net(s.n, s.right, s.below, s.marks), 2, 50_000_000)

    // ==================== MAKING ====================

    class Plan(val n: Int, val grade: Int, val extra: Float, val walls: Float)
    fun plan(level: Int): Plan = when {
        level <= 4 -> Plan(5, 0, .5f, 0f)
        level <= 12 -> Plan(5, 0, .25f, .2f)
        level <= 25 -> Plan(6, 1, .25f, .2f)
        level % 5 == 0 && level < 90 -> Plan(5, 1, .1f, .3f)
        level <= 45 -> Plan(6, 2, .1f, .3f)
        level <= 70 -> Plan(7, 2, .15f, .3f)
        level <= 100 -> Plan(7, 3, 0f, .35f)
        level % 2 == 0 -> Plan(8, 4, 0f, .35f)
        else -> Plan(7, 4, 0f, .4f)
    }
    fun sizePlan(n: Int) = when (n) { 5 -> Plan(5, 0, .25f, .2f); 6 -> Plan(6, 1, .15f, .25f); 7 -> Plan(7, 3, .05f, .3f); else -> Plan(8, 4, 0f, .35f) }

    /** A random path through every square: a snake, then many backbite moves. */
    private fun snake(n: Int, rng: Random): IntArray {
        val p = ArrayList<Int>(n * n); for (y in 0 until n) for (x in 0 until n) p += y * n + (if (y % 2 == 0) x else n - 1 - x)
        fun adj(a: Int, b: Int) = (a / n == b / n && kotlin.math.abs(a - b) == 1) || kotlin.math.abs(a - b) == n
        repeat(n * n * n * 6) {
            if (rng.nextBoolean()) p.reverse()
            val end = p.last(); val near = listOf(end - 1, end + 1, end - n, end + n).filter { it in 0 until n * n && adj(end, it) && it != p[p.size - 2] }
            if (near.isEmpty()) return@repeat
            val j = p.indexOf(near.random(rng)); p.subList(j + 1, p.size).reverse()
        }
        return p.toIntArray()
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): NumberPathState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed)
        while (true) return make(p, rng, level, endless)?.copy(done = done, points = points) ?: continue
    }

    private fun make(p: Plan, rng: Random, level: Int, endless: Boolean): NumberPathState? {
        val n = p.n; val path = snake(n, rng); val at = IntArray(n * n).also { a -> for (k in path.indices) a[path[k]] = k }
        val stops = sortedSetOf(0, n * n - 1); val right = BooleanArray(n * n); val below = BooleanArray(n * n)
        // A few numbers spread along the path to start with.
        val start = (n * n / 9).coerceAtLeast(2); for (k in 1..start) stops += (k * (n * n - 1) / (start + 1)) + rng.nextInt(-1, 2)
        fun marks() = IntArray(n * n).also { m -> stops.forEachIndexed { r, k -> m[path[k]] = r + 1 } }.toList()
        fun net() = Net(n, right.toList(), below.toList(), marks())
        fun onPath(a: Int, b: Int) = kotlin.math.abs(at[a] - at[b]) == 1
        var other: IntArray? = null
        for (turn in 0 until n * n * 2) {
            other = null
            val c = count(net(), 2, 300_000) { if (!it.contentEquals(path)) other = it }
            if (c == 1) break
            val q = other
            val useWall = q != null && rng.nextFloat() < p.walls
            if (q != null && useWall) {
                // A wall across a step the other path takes but ours doesn't.
                val steps = (0 until q.size - 1).filter { !onPath(q[it], q[it + 1]) }
                if (steps.isNotEmpty()) { val k = steps.random(rng); val a = minOf(q[k], q[k + 1]); val b = maxOf(q[k], q[k + 1]); if (b == a + 1) right[a] = true else below[a] = true; continue }
            }
            if (q != null) {
                val qAt = IntArray(n * n).also { a -> for (k in q.indices) a[q[k]] = k }
                val cut = (1 until n * n - 1).filter { k -> k !in stops && run { val c2 = path[k]; val mine = stops.count { it < k }; val theirs = stops.count { qAt[path[it]] < qAt[c2] }; mine != theirs } }
                if (cut.isNotEmpty()) { stops += cut.random(rng); continue }
            }
            stops += (1 until n * n - 1).filter { it !in stops }.randomOrNull(rng) ?: return null
        }
        if (count(net(), 2, 300_000) != 1) return null
        // Take away what isn't needed, then give some back on easy boards.
        for (k in stops.toList().shuffled(rng)) { if (k == 0 || k == n * n - 1) continue; stops -= k; if (count(net(), 2, 300_000) != 1) stops += k }
        for (i in (0 until n * n).shuffled(rng)) { if (right[i]) { right[i] = false; if (count(net(), 2, 300_000) != 1) right[i] = true }; if (below[i]) { below[i] = false; if (count(net(), 2, 300_000) != 1) below[i] = true } }
        val more = ((n * n - stops.size) * p.extra).toInt(); repeat(more) { (1 until n * n - 1).filter { it !in stops }.randomOrNull(rng)?.let { stops += it } }
        return NumberPathState(level, p.grade, n, endless, path.toList(), marks(), right.toList(), below.toList())
    }

    // ==================== PLAYING ====================

    /** The player's path in order. */
    fun trail(s: NumberPathState): List<Int> = s.cells.indices.filter { s.cells[it] > 0 }.sortedBy { s.cells[it] }
    fun won(s: NumberPathState): Boolean { val t = trail(s); return t.size == s.n * s.n && s.marks[t.last()] == s.marks.max() && rightOrder(s, t) }
    private fun rightOrder(s: NumberPathState, t: List<Int>): Boolean { var want = 1; for (i in t) { val m = s.marks[i]; if (m != 0) { if (m != want) return false; want++ } }; return true }
    fun stars(s: NumberPathState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: NumberPathState) = (s.n * s.n * 3 + s.grade * 60 + 40 - s.hints * 12).coerceAtLeast(40)
    /** The next number the path still has to reach. */
    fun nextNumber(s: NumberPathState): Int { var want = 2; for (i in trail(s)) if (s.marks[i] == want) want++; return want }

    private fun NumberPathState.play(changes: Map<Int, Int>): NumberPathState = log.move(cells, changes).let { (c, l) -> copy(cells = c, log = l) }
    /** Can the path step from its end onto [i]? */
    fun canStep(s: NumberPathState, i: Int): Boolean {
        val t = trail(s); val end = t.last(); if (s.cells[i] != 0 || i !in ways(s, end)) return false
        val m = s.marks[i]; return m == 0 || m == nextNumber(s)
    }
    /** Grows the path to [i], or cuts it back to [i] when [i] is already on it. */
    fun reach(s: NumberPathState, i: Int): NumberPathState {
        val k = s.cells[i]
        if (k > 0) { val cut = s.cells.indices.filter { s.cells[it] > k }; return if (cut.isEmpty()) s else s.play(cut.associateWith { 0 }) }
        return if (canStep(s, i)) s.play(mapOf(i to trail(s).size + 1)) else s
    }
    fun back(s: NumberPathState): NumberPathState { val t = trail(s); return if (t.size <= 1) s else s.play(mapOf(t.last() to 0)) }
    fun clear(s: NumberPathState): NumberPathState = s.play(s.cells.indices.filter { s.cells[it] > 1 }.associateWith { 0 })
    fun undo(s: NumberPathState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: NumberPathState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    /**
     * The next step and why. When the path has left the answer, [LogicHint.wrong] and [LogicHint.at] is the last good square to go back to.
     * Otherwise [LogicHint.put] is 1 and [LogicHint.at] the next square; [LogicHint.because] shows the way so far.
     */
    fun hint(s: NumberPathState): LogicHint? {
        if (won(s)) return null
        val t = trail(s); var good = 0; while (good < t.size && t[good] == s.answer[good]) good++
        if (good < t.size) { val back = s.answer[good - 1]; return LogicHint("The path left the only way through after this square. Go back to it and try again.", setOf(back), t.drop(good).toSet(), wrong = true) }
        val end = t.last(); val next = s.answer[t.size]; val left = s.cells.indices.filter { s.cells[it] == 0 }.toSet()
        val open = ways(s, end).filter { it in left && (s.marks[it] == 0 || s.marks[it] == nextNumber(s)) }
        val words = when {
            open.size == 1 -> "This is the only open way on from the end of the path."
            s.marks[next] != 0 -> "Number ${s.marks[next]} is right here and comes next, so the path steps onto it."
            ways(s, next).count { it in left || it == end } <= 2 && next != s.answer.last() -> "That square has only two ways in left, and one is the end of the path. Go there now or it gets cut off."
            open.all { o -> o == next || !cutOk(s, o, left) } -> "Any other way would cut off squares the path could never come back for."
            else -> "Only this way lets the path cover every square and still take the numbers in order."
        }
        return LogicHint(words, setOf(next), setOf(end), 1)
    }
    private fun cutOk(s: NumberPathState, o: Int, left: Set<Int>): Boolean { val net = Net(s.n, s.right, s.below, s.marks); val rest = (left - o).fold(0L) { m, i -> m or (1L shl i) }; return fine(net, o, rest, net.markAt[net.top]) }
    fun follow(s: NumberPathState, h: LogicHint): NumberPathState = reach(s, h.at.first())
}
