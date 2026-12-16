package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One warehouse of [w] by [h] squares. [map] holds 0 for outside, 1 for a wall and 2 for floor. [goals] are the spots.
 * [cells] is the keeper's square first, then one square per crate. [par] is the fewest pushes from [start].
 * [facing] is where the keeper looks: 0 up, 1 right, 2 down, 3 left.
 */
@Serializable
data class CrateState(
    val level: Int, val grade: Int, val endless: Boolean, val w: Int, val h: Int,
    val map: List<Int>, val goals: List<Int>, val start: List<Int>, val par: Int,
    val cells: List<Int> = start, val pushes: Int = 0, val steps: Int = 0, val facing: Int = 2,
    val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

object Crate {
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")
    const val WALL = 1; const val FLOOR = 2

    fun step(s: CrateState, d: Int) = when (d) { 0 -> -s.w; 1 -> 1; 2 -> s.w; else -> -1 }
    private fun next(w: Int, h: Int, i: Int, d: Int): Int { val x = i % w; val y = i / w; return when (d) { 0 -> if (y > 0) i - w else -1; 1 -> if (x < w - 1) i + 1 else -1; 2 -> if (y < h - 1) i + w else -1; else -> if (x > 0) i - 1 else -1 } }
    fun next(s: CrateState, i: Int, d: Int) = next(s.w, s.h, i, d)
    fun floor(s: CrateState, i: Int) = i >= 0 && s.map[i] == FLOOR
    fun crateAt(s: CrateState, i: Int) = s.cells.indexOf(i).let { if (it <= 0) -1 else it }
    fun solved(s: CrateState) = s.cells.drop(1).all { it in s.goals }
    fun onSpots(s: CrateState) = s.cells.drop(1).count { it in s.goals }
    fun stars(s: CrateState) = when { s.pushes <= s.par -> 3; s.pushes <= s.par + maxOf(3, s.par / 3) -> 2; else -> 1 }
    fun score(s: CrateState) = (s.par * 20 + s.goals.size * 40 + 40 - (s.pushes - s.par).coerceAtLeast(0) * 4 - s.hints * 15).coerceAtLeast(30)

    // ==================== PLAYING ====================

    /** One step of the keeper towards [d], pushing a crate when there is room behind it. The same state when blocked. */
    fun walk(s: CrateState, d: Int): CrateState {
        val p = s.cells[0]; val a = next(s, p, d); if (!floor(s, a)) return if (s.facing == d) s else s.copy(facing = d)
        val k = crateAt(s, a)
        if (k < 0) return s.copy(cells = s.cells.toMutableList().also { it[0] = a }, steps = s.steps + 1, facing = d)
        val b = next(s, a, d); if (!floor(s, b) || crateAt(s, b) >= 0) return if (s.facing == d) s else s.copy(facing = d)
        val (c, l) = s.log.move(s.cells, mapOf(0 to a, k to b))
        return s.copy(cells = c, log = l, pushes = s.pushes + 1, steps = s.steps + 1, facing = d)
    }
    /** The squares the keeper walks to reach [to] without pushing anything, or null. */
    fun path(s: CrateState, to: Int): List<Int>? {
        if (!floor(s, to) || crateAt(s, to) >= 0) return null
        val from = s.cells[0]; if (from == to) return emptyList()
        val back = IntArray(s.map.size) { -1 }; back[from] = from; val q = ArrayDeque<Int>(); q += from
        while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) { val e = next(s, c, d); if (floor(s, e) && back[e] < 0 && crateAt(s, e) < 0) { back[e] = c; if (e == to) { val out = ArrayList<Int>(); var x = e; while (x != from) { out += x; x = back[x] }; return out.reversed() }; q += e } } }
        return null
    }
    fun dirTo(s: CrateState, a: Int, b: Int) = (0..3).first { next(s, a, it) == b }
    fun undo(s: CrateState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, pushes = s.pushes - 1) } ?: s
    fun redo(s: CrateState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, pushes = s.pushes + 1) } ?: s
    fun restart(s: CrateState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, pushes = 0, steps = 0, facing = 2) }

    // ==================== SEARCHING ====================

    /** The floor as numbered squares with their neighbours, crates as bits of one number, the keeper as the first square of the area he can reach. */
    private class Floor(val w: Int, val h: Int, val map: List<Int>, goalCells: List<Int>) {
        val cells = map.indices.filter { map[it] == FLOOR }.toIntArray(); val f = cells.size; val index = IntArray(map.size) { -1 }.also { a -> cells.forEachIndexed { k, c -> a[c] = k } }
        val near = Array(f) { k -> IntArray(4) { d -> next(w, h, cells[k], d).let { if (it >= 0 && map[it] == FLOOR) index[it] else -1 } } }
        val goals = goalCells.fold(0L) { m, c -> m or (1L shl index[c]) }
        /** Squares from which one crate alone could still reach a spot. */
        val live = BooleanArray(f).also { live ->
            val q = ArrayDeque<Int>(); for (c in goalCells) { live[index[c]] = true; q += index[c] }
            while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in 0..3) { val a = near[c][d]; val b = if (a >= 0) near[a][d] else -1; if (a >= 0 && b >= 0 && !live[a]) { live[a] = true; q += a } } }
        }
        private val seen = IntArray(f); private var mark = 0; private val stack = IntArray(f)
        /** Fills [into] with the squares the keeper reaches from [from]; returns how many and leaves the smallest in [least]. */
        var least = 0
        fun reach(from: Int, crates: Long, into: IntArray): Int {
            mark++; var n = 0; var top = 0; stack[top++] = from; seen[from] = mark; least = from
            while (top > 0) { val c = stack[--top]; into[n++] = c; if (c < least) least = c; for (d in 0..3) { val e = near[c][d]; if (e >= 0 && seen[e] != mark && crates and (1L shl e) == 0L) { seen[e] = mark; stack[top++] = e } } }
            return n
        }
        fun key(crates: Long, keeper: Int) = crates or (keeper.toLong() shl 57)
    }

    /** Packed boards to numbers. */
    private class Table(cap: Int = 1 shl 12) {
        private var keys = LongArray(cap); private var vals = IntArray(cap); private var used = BooleanArray(cap); var size = 0; private set
        private fun slot(k: Long): Int { var h = (k * -0x61c8864680b583ebL ushr 33).toInt() and (keys.size - 1); while (used[h] && keys[h] != k) h = (h + 1) and (keys.size - 1); return h }
        operator fun get(k: Long): Int { val h = slot(k); return if (used[h]) vals[h] else -1 }
        fun has(k: Long) = used[slot(k)]
        operator fun set(k: Long, v: Int) { if (size * 2 >= keys.size) grow(); val h = slot(k); if (!used[h]) { used[h] = true; keys[h] = k; size++ }; vals[h] = v }
        private fun grow() { val ok = keys; val ov = vals; val ou = used; keys = LongArray(ok.size * 2); vals = IntArray(ok.size * 2); used = BooleanArray(ok.size * 2); size = 0; for (i in ok.indices) if (ou[i]) set(ok[i], ov[i]) }
    }

    /** One push of the shortest way: the crate's square, the way it goes, and the keeper's square before the push. */
    data class Push(val crate: Int, val d: Int, val from: Int)

    /**
     * The fewest pushes that put every crate on a spot, as the pushes themselves. Empty when already done.
     * Null when it can't be done any more, or when the search grew past [most] boards (then [gaveUp] is true).
     */
    class Answer(val pushes: List<Push>?, val gaveUp: Boolean)
    fun solve(s: CrateState, most: Int = 400_000): Answer {
        val fl = Floor(s.w, s.h, s.map, s.goals); val crates = s.cells.drop(1).fold(0L) { m, c -> m or (1L shl fl.index[c]) }
        if (crates == fl.goals) return Answer(emptyList(), false)
        val buf = IntArray(fl.f); fl.reach(fl.index[s.cells[0]], crates, buf); val start = fl.key(crates, fl.least)
        val back = Table(); val how = ArrayList<Long>(); val keys = ArrayList<Long>(); back[start] = -1; keys += start; how += 0L
        var head = 0; val reach = IntArray(fl.f)
        while (head < keys.size) {
            val at = head++; val key = keys[at]; val cr = key and ((1L shl 57) - 1); val kp = (key ushr 57).toInt(); val n = fl.reach(kp, cr, reach)
            for (r in 0 until n) { val a = reach[r]; for (d in 0..3) {
                val c = fl.near[a][d]; if (c < 0 || cr and (1L shl c) == 0L) continue
                val t = fl.near[c][d]; if (t < 0 || cr and (1L shl t) != 0L || !fl.live[t]) continue
                val nc = cr and (1L shl c).inv() or (1L shl t)
                if (frozen(fl, nc, t)) continue
                fl.reach(c, nc, buf); val nk = fl.key(nc, fl.least); if (back.has(nk)) continue
                back[nk] = at; keys += nk; how += (c.toLong() or (d.toLong() shl 8) or (a.toLong() shl 16))
                if (nc == fl.goals) {
                    val out = ArrayList<Push>(); var i = keys.size - 1
                    while (i > 0) { val m = how[i]; out += Push(fl.cells[(m and 255).toInt()], ((m shr 8) and 255).toInt(), fl.cells[((m shr 16) and 255).toInt()]); i = back[keys[i]] }
                    return Answer(out.reversed(), false)
                }
                if (keys.size > most) return Answer(null, true)
            } }
        }
        return Answer(null, false)
    }
    /** A crate just pushed to [t] that sits in a square of four blocked squares, off a spot, can never move again. */
    private fun frozen(fl: Floor, crates: Long, t: Int): Boolean {
        fun blocked(i: Int) = i < 0 || crates and (1L shl i) != 0L
        for ((d1, d2) in listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0)) {
            val a = fl.near[t][d1]; val b = fl.near[t][d2]; val c = if (a >= 0) fl.near[a][d2] else if (b >= 0) fl.near[b][d1] else -1
            if (blocked(a) && blocked(b) && (blocked(c) || a < 0 && b < 0)) {
                val group = listOf(t, a, b, c).filter { it >= 0 && crates and (1L shl it) != 0L }
                if (group.any { fl.goals and (1L shl it) == 0L }) return true
            }
        }
        return false
    }
    /** True when some crate stands where it can never reach a spot, quickly, without a search. */
    fun plainlyStuck(s: CrateState): Boolean { val fl = Floor(s.w, s.h, s.map, s.goals); return s.cells.drop(1).any { !fl.live[fl.index[it]] } }

    // ==================== MAKING ====================

    class Plan(val crates: Int, val w: Int, val h: Int, val least: Int, val most: Int, val walls: Float)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(1, 5, 4, 2, 3, .05f)
        level <= 6 -> Plan(1, 5, 5, 3, 6, .12f)
        level <= 12 -> Plan(2, 5, 5, 4, 7, .12f)
        level <= 25 -> Plan(2, 6, 5, 6, 10, .16f)
        level % 6 == 0 -> Plan(2, 6, 6, 6, 10, .16f)
        level <= 45 -> Plan(3, 6, 6, 9, 14, .18f)
        level <= 70 -> Plan(3, 7, 6, 12, 18, .20f)
        level <= 100 -> Plan(3, 7, 7, 15, 24, .22f)
        level % 2 == 0 -> Plan(4, 7, 6, 18, 28, .22f)
        else -> Plan(3, 8, 6, 18, 28, .24f)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> Plan(2, 5, 5, 5, 9, .12f); 1 -> Plan(3, 6, 6, 10, 16, .18f); 2 -> Plan(3, 7, 7, 16, 24, .22f); else -> Plan(4, 7, 7, 22, 34, .22f) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): CrateState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed)
        var best: CrateState? = null
        for (attempt in 0 until 400) {
            val s = make(p, rng, level, endless) ?: continue
            if (best == null || s.par > best.par) best = s
            if (s.par >= p.least) break
        }
        val b = best!!
        return b.copy(grade = if (grade >= 0) grade else when { b.par <= 9 -> 0; b.par <= 16 -> 1; b.par <= 24 -> 2; else -> 3 }, done = done, points = points)
    }

    /** A room with a few walls inside, spots, and the crates pulled away from the spots as far as they go. */
    private fun make(p: Plan, rng: Random, level: Int, endless: Boolean): CrateState? {
        val w = p.w + 2; val h = p.h + 2; val map = IntArray(w * h) { i -> if (i % w in 1..p.w && i / w in 1..p.h) FLOOR else WALL }
        // Cut a corner or two away, so rooms are not all boxes.
        repeat(rng.nextInt(0, 3)) { val cw = rng.nextInt(1, 3); val ch = rng.nextInt(1, 3); val right = rng.nextBoolean(); val low = rng.nextBoolean()
            for (y in 0 until ch) for (x in 0 until cw) map[(if (low) p.h - y else 1 + y) * w + (if (right) p.w - x else 1 + x)] = WALL }
        val inside = (p.w * p.h * p.walls).toInt(); var placed = 0; var tries = 0
        while (placed < inside && tries++ < 200) {
            val c = rng.nextInt(w * h); if (map[c] != FLOOR) continue
            val bar = if (rng.nextFloat() < .4f) listOf(c, c + if (rng.nextBoolean()) 1 else w).filter { it < w * h && map[it] == FLOOR } else listOf(c)
            bar.forEach { map[it] = WALL }; if (joined(map, w, h)) placed += bar.size else bar.forEach { map[it] = FLOOR }
        }
        val floor = map.indices.filter { map[it] == FLOOR }; if (floor.size > 56 || floor.size < p.crates * 3 + 5) return null
        // Walls nobody can see from the floor become outside.
        val out = IntArray(w * h) { i -> if (map[i] == FLOOR) FLOOR else if ((-1..1).any { dy -> (-1..1).any { dx -> val x = i % w + dx; val y = i / w + dy; x in 0 until w && y in 0 until h && map[y * w + x] == FLOOR } }) WALL else 0 }
        // Spots away from corners, so crates can be pulled off them.
        val open = floor.filter { c -> (0..3).count { d -> next(w, h, c, d).let { it >= 0 && map[it] == FLOOR } } >= 3 }
        if (open.size < p.crates) return null
        val goals = open.shuffled(rng).take(p.crates).sorted()
        val fl = Floor(w, h, out.toList(), goals)
        val far = pullAway(fl, p.most, rng) ?: return null
        val (crates, keeperArea, par) = far
        if (par < 1) return null
        val cratesCells = (0 until fl.f).filter { crates and (1L shl it) != 0L }.map { fl.cells[it] }
        val buf = IntArray(fl.f); val n = fl.reach(keeperArea, crates, buf); val keeper = fl.cells[buf[rng.nextInt(n)]]
        return CrateState(level, 0, endless, w, h, out.toList(), goals, listOf(keeper) + cratesCells, par)
    }
    private fun joined(map: IntArray, w: Int, h: Int): Boolean {
        val all = map.indices.filter { map[it] == FLOOR }; if (all.isEmpty()) return false
        val seen = BooleanArray(map.size); val q = ArrayDeque<Int>(); q += all[0]; seen[all[0]] = true; var n = 0
        while (q.isNotEmpty()) { val c = q.removeFirst(); n++; for (d in 0..3) { val e = next(w, h, c, d); if (e >= 0 && map[e] == FLOOR && !seen[e]) { seen[e] = true; q += e } } }
        return n == all.size
    }

    /**
     * Pulls the crates off their spots in every way, breadth first: a board [k] pulls away is exactly [k] pushes from done.
     * Returns a board as far away as asked, or the farthest there is.
     */
    private fun pullAway(fl: Floor, most: Int, rng: Random): Triple<Long, Int, Int>? {
        val dist = Table(); val keys = ArrayList<Long>(); val buf = IntArray(fl.f); val reach = IntArray(fl.f)
        val taken = BooleanArray(fl.f)
        for (c in 0 until fl.f) { if (fl.goals and (1L shl c) != 0L || taken[c]) continue; val n = fl.reach(c, fl.goals, buf); for (r in 0 until n) taken[buf[r]] = true; val k = fl.key(fl.goals, fl.least); dist[k] = 0; keys += k }
        if (keys.isEmpty()) return null
        var head = 0
        while (head < keys.size) {
            val key = keys[head++]; val cr = key and ((1L shl 57) - 1); val kp = (key ushr 57).toInt(); val d0 = dist[key]; if (d0 >= most + 2) break
            val n = fl.reach(kp, cr, reach)
            for (r in 0 until n) { val a = reach[r]; for (d in 0..3) {
                val c = fl.near[a][d]; if (c < 0 || cr and (1L shl c) == 0L) continue
                val b = fl.near[a][(d + 2) % 4]; if (b < 0 || cr and (1L shl b) != 0L) continue
                val nc = cr and (1L shl c).inv() or (1L shl a); fl.reach(b, nc, buf); val nk = fl.key(nc, fl.least)
                if (!dist.has(nk)) { dist[nk] = d0 + 1; keys += nk }
            } }
            if (keys.size > 160_000) break
        }
        // The farthest boards within reach of the wish, preferring those with no crate left on a spot.
        var far = 0; for (k in keys) far = maxOf(far, dist[k])
        val top = minOf(far, most); val low = maxOf(1, top - 2)
        val pick = keys.filter { val d = dist[it]; d in low..top && (it and fl.goals) == 0L }.ifEmpty { keys.filter { dist[it] == top } }
        val k = pick[rng.nextInt(pick.size)]; return Triple(k and ((1L shl 57) - 1), (k ushr 57).toInt(), dist[k])
    }

    // ==================== HINTS ====================

    private val Ways = listOf("up", "right", "down", "left")

    /**
     * The next push of a shortest way, with how many times in a row that crate goes the same way. [LogicHint.at] holds the crate's square,
     * [LogicHint.put] the way (0 up, 1 right, 2 down, 3 left), [LogicHint.strike] maps 0 to how many pushes, [LogicHint.because] where the keeper stands.
     * When nothing can be done any more, [LogicHint.wrong] says so and points at the crates.
     */
    fun hint(s: CrateState): LogicHint? {
        if (solved(s)) return null
        val a = solve(s)
        val way = a.pushes ?: return if (a.gaveUp) null else LogicHint("These crates can't all reach a spot any more. Undo the last pushes to free them.", s.cells.drop(1).filter { it !in s.goals }.toSet(), wrong = true)
        val first = way.first(); var run = 1; var at = next(s, first.crate, first.d)
        while (run < way.size && way[run].crate == at && way[run].d == first.d) { run++; at = next(s, at, first.d) }
        val many = if (run == 1) "once" else "$run squares"; val where = Ways[first.d]
        val words = when {
            at in s.goals && run == way.size -> "Push this crate $where $many onto the last spot."
            at in s.goals -> "Push this crate $where $many onto a spot. ${way.size - run} more pushes after."
            first.crate in s.goals -> "This crate must leave its spot for now. Push it $where $many."
            else -> "Push this crate $where $many. The shortest way takes ${way.size} pushes."
        }
        return LogicHint(words, setOf(first.crate), setOf(first.from), first.d, mapOf(0 to run))
    }
}
