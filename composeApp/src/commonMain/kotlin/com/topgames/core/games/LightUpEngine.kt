package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Light Up (Akari): a room of [n] by [n] squares with walls. A lamp lights its own square and every square in its row and column
 * until a wall stops the light. Every open square must be lit, no lamp may shine on another, and a wall with a number has exactly
 * that many lamps on the squares beside it. [walls]: -1 open floor, 0..4 a numbered wall, 5 a plain wall. [answer] 1 for a lamp.
 * [cells] is the player's room: 0 open, 1 a dot (no lamp), 2 a lamp.
 */
@Serializable
data class LightUpState(
    val level: Int, val grade: Int, val n: Int, val endless: Boolean, val walls: List<Int>, val answer: List<Int>,
    val cells: List<Int> = List(n * n) { 0 }, val log: GridLog = GridLog(), val hints: Int = 0, val hardest: Int = 0, val done: Int = 0, val points: Int = 0
)

object LightUp {
    const val OPEN = 0; const val DOT = 1; const val LAMP = 2; const val FLOOR = -1; const val WALL = 5
    val Grades = listOf("Gentle", "Easy", "Medium", "Hard", "Expert")

    class Room(val n: Int, val walls: List<Int>) {
        val size = n * n
        val open = BooleanArray(size) { walls[it] == FLOOR }
        val sides: Array<IntArray> = Array(size) { i -> val x = i % n; val y = i / n; buildList { if (y > 0) add(i - n); if (x > 0) add(i - 1); if (x < n - 1) add(i + 1); if (y < n - 1) add(i + n) }.toIntArray() }
        /** The open squares a lamp on [i] would light, not counting [i] itself. */
        val sees: Array<IntArray> = Array(size) { i -> if (!open[i]) IntArray(0) else buildList { for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { var x = i % n + dx; var y = i / n + dy
            while (x in 0 until n && y in 0 until n && open[y * n + x]) { add(y * n + x); x += dx; y += dy } } }.toIntArray() }
        val numbered = (0 until size).filter { walls[it] in 0..4 }
    }

    // ==================== SOLVING ====================
    // k[i] for open squares: 0 not known, 1 no lamp, 2 lamp. Walls stay 1.

    private fun lit(r: Room, k: IntArray, i: Int) = k[i] == 2 || r.sees[i].any { k[it] == 2 }
    /** Where a lamp could still stand to light [i]: itself or a square it sees. */
    private fun spots(r: Room, k: IntArray, i: Int) = (listOf(i) + r.sees[i].toList()).filter { k[it] == 0 }

    /** The plain rules until nothing changes. [skill] 0 lamps, numbers and squares with one way to be lit; 1 also pairs by numbers. False on a clash. */
    private fun rules(r: Room, k: IntArray, skill: Int, rounds: Int = 9999): Boolean {
        var changed = true; var left = rounds
        fun set(i: Int, v: Int): Boolean { if (k[i] == v) return true; if (k[i] != 0) return false; k[i] = v; changed = true; return true }
        for (i in 0 until r.size) if (!r.open[i]) k[i] = 1
        while (changed && left-- > 0) {
            changed = false
            for (i in 0 until r.size) if (k[i] == 2) for (j in r.sees[i]) if (!set(j, 1)) return false
            for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val lamps = near.count { k[it] == 2 }; val free = near.filter { k[it] == 0 }; val need = r.walls[w] - lamps
                if (need < 0 || need > free.size) return false
                if (need == 0) { for (i in free) if (!set(i, 1)) return false } else if (need == free.size) for (i in free) if (!set(i, 2)) return false }
            if (changed) continue
            for (i in 0 until r.size) if (r.open[i] && !lit(r, k, i)) { val sp = spots(r, k, i); if (sp.isEmpty()) return false; if (sp.size == 1 && !set(sp[0], 2)) return false }
            if (changed || skill < 1) continue
            // A number one short of its free squares: of any two of them at least one holds a lamp, so a square both would light stays dark.
            for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val free = near.filter { k[it] == 0 }; val need = r.walls[w] - near.count { k[it] == 2 }
                if (need <= 0 || free.size != need + 1) continue
                for (a in free.indices) for (b in a + 1 until free.size) { val both = r.sees[free[a]].toSet() intersect r.sees[free[b]].toSet(); for (q in both) if (k[q] == 0 && !set(q, 1)) return false } }
            if (changed) continue
            // A dark square with just two ways to be lit: a lamp that would shine on both of them leaves it dark for good.
            for (q in 0 until r.size) if (r.open[q] && !lit(r, k, q)) { val sp = spots(r, k, q); if (sp.size != 2) continue
                val other = r.sees[sp[1]].toHashSet(); for (i in r.sees[sp[0]]) if (k[i] == 0 && i != q && i in other && q !in r.sees[i] && !set(i, 1)) return false }
        }
        return true
    }
    /** A dark square that a lamp on [i] would leave with no way to be lit, or null. */
    private fun blinds(r: Room, k: IntArray, i: Int): Int? {
        val gone = r.sees[i].toHashSet(); val lights = gone + i
        for (q in 0 until r.size) if (r.open[q] && q !in lights && !lit(r, k, q)) { if ((listOf(q) + r.sees[q].toList()).none { k[it] == 0 && it !in gone && it != i }) return q }
        // Numbers next to the lamp's line that lose too many squares.
        for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val need = r.walls[w] - near.count { k[it] == 2 } - (if (i in near) 1 else 0); val free = near.count { k[it] == 0 && it != i && it !in gone }
            if (need < 0 || need > free) return w }
        return null
    }

    /** Solves as far as [skill] allows: 0 plain rules, 1 also pairs and looking one lamp ahead, 2 also a guess with a short look ahead. False on a clash. */
    fun settle(r: Room, k: IntArray, skill: Int): Boolean {
        while (true) {
            if (!rules(r, k, minOf(skill, 1))) return false
            if (skill >= 2 && trial(r, k)) continue
            return true
        }
    }
    private fun trial(r: Room, k: IntArray): Boolean {
        var any = false
        for (i in 0 until r.size) if (k[i] == 0) for (v in listOf(2, 1)) { val t = k.copyOf(); t[i] = v; if (!rules(r, t, 1, 8)) { k[i] = 3 - v; any = true; if (!rules(r, k, 1)) return true; break } }
        return any
    }
    fun full(r: Room, k: IntArray) = (0 until r.size).all { !r.open[it] || k[it] != 0 } && (0 until r.size).all { !r.open[it] || lit(r, k, it) }
    fun hardest(r: Room): Int { for (s in 0..2) { val k = IntArray(r.size); if (settle(r, k, s) && full(r, k)) return s }; return -1 }

    /** Up to [limit] lamp layouts, by plain search. */
    fun answers(r: Room, limit: Int = 2): List<Set<Int>> {
        val out = ArrayList<Set<Int>>()
        fun go(k: IntArray) {
            if (out.size >= limit || !rules(r, k, 0)) return
            // Branch on the dark square with the fewest ways to be lit.
            val dark = (0 until r.size).filter { r.open[it] && !lit(r, k, it) }.minByOrNull { spots(r, k, it).size }
            if (dark == null) { val rest = (0 until r.size).filter { k[it] == 0 }; val e = k.copyOf(); for (i in rest) e[i] = 1; if (rules(r, e, 0)) out += (0 until r.size).filter { e[it] == 2 }.toSet(); return }
            val sp = spots(r, k, dark); for ((x, i) in sp.withIndex()) { val e = k.copyOf(); for (j in sp.take(x)) e[j] = 1; e[i] = 2; go(e) }
        }
        go(IntArray(r.size)); return out
    }

    // ==================== MAKING ====================

    class Plan(val n: Int, val grade: Int, val skill: Int, val walls: Float, val keep: Float)
    fun plan(level: Int): Plan = when {
        level <= 3 -> Plan(5, 0, 0, .24f, .9f)
        level <= 8 -> Plan(6, 0, 0, .22f, .8f)
        level <= 15 -> Plan(7, 1, 1, .2f, .7f)
        level % 6 == 0 && level < 60 -> Plan(6, 2, 2, .2f, .5f)
        level <= 28 -> Plan(8, 2, 1, .2f, .6f)
        level <= 45 -> Plan(9, 2, 2, .2f, .5f)
        level <= 70 -> Plan(10, 3, 2, .19f, .45f)
        else -> Plan(12, 4, 2, .18f, .4f)
    }
    fun sizePlan(n: Int) = when { n <= 5 -> Plan(5, 0, 0, .24f, .9f); n <= 7 -> Plan(7, 1, 1, .2f, .7f); n <= 8 -> Plan(8, 2, 1, .2f, .6f); n <= 10 -> Plan(10, 3, 2, .19f, .45f); else -> Plan(12, 4, 2, .18f, .4f) }

    fun new(level: Int, seed: Int, endless: Boolean = false, size: Int = 0, done: Int = 0, points: Int = 0): LightUpState {
        val p = if (size > 0) sizePlan(size) else plan(level); val rng = Random(seed); val n = p.n; val all = n * n; var best: LightUpState? = null
        for (turn in 0 until 400) {
            // Walls in a pattern that looks the same turned half way round.
            val wall = BooleanArray(all)
            for (i in 0 until all) if (!wall[i] && rng.nextFloat() < p.walls) { wall[i] = true; wall[all - 1 - i] = true }
            val r0 = Room(n, List(all) { if (wall[it]) WALL else FLOOR })
            if ((0 until all).none { r0.open[it] }) continue
            // Lamps until every square is lit.
            val lamp = BooleanArray(all); var ok = true
            for (q in (0 until all).filter { r0.open[it] }.shuffled(rng)) {
                if (lamp[q] || r0.sees[q].any { lamp[it] }) continue
                val can = (listOf(q) + r0.sees[q].toList()).filter { c -> !lamp[c] && r0.sees[c].none { lamp[it] } }
                if (can.isEmpty()) { ok = false; break }; lamp[can[rng.nextInt(can.size)]] = true
            }
            if (!ok) continue
            val numbers = IntArray(all) { if (wall[it]) r0.sides[it].count { j -> lamp[j] } else FLOOR }
            val walls = IntArray(all) { numbers[it] }
            fun solves(w: IntArray, skill: Int): Boolean { val r = Room(n, w.toList()); val k = IntArray(all); return settle(r, k, skill) && full(r, k) && (0 until all).all { !r.open[it] || (k[it] == 2) == lamp[it] } }
            if (!solves(walls, minOf(p.skill, 1)) && !solves(walls, p.skill)) continue
            // Take numbers away while the room still solves, down to about [Plan.keep] of them: plain rules first as they are quick,
            // then a few more that need a guess, for the levels that want them.
            val order = (0 until all).filter { wall[it] }.shuffled(rng); val goal = (order.size * p.keep).toInt()
            for (w in order) { if (order.count { walls[it] != WALL } <= goal) break; val was = walls[w]; walls[w] = WALL; if (!solves(walls, minOf(p.skill, 1))) walls[w] = was }
            if (p.skill >= 2) for (w in order.filter { walls[it] != WALL }.take(6)) { if (order.count { walls[it] != WALL } <= goal) break; val was = walls[w]; walls[w] = WALL; if (!solves(walls, 2)) walls[w] = was }
            val r = Room(n, walls.toList()); val hard = hardest(r)
            val s = LightUpState(level, p.grade, n, endless, walls.toList(), List(all) { if (lamp[it]) 1 else 0 }, hardest = hard, done = done, points = points)
            if (hard >= p.skill) return s
            if (best == null || hard > best.hardest) best = s
            if (turn > 40) return best!!
        }
        return best ?: new(level, seed + 1, endless, size, done, points)
    }

    // ==================== PLAYING ====================

    fun room(s: LightUpState) = Room(s.n, s.walls)
    fun won(s: LightUpState) = s.cells.indices.all { (s.cells[it] == LAMP) == (s.answer[it] == 1) }
    fun stars(s: LightUpState) = when { s.hints <= 1 -> 3; s.hints <= 4 -> 2; else -> 1 }
    fun score(s: LightUpState) = (s.n * s.n * 4 + s.grade * 60 - s.hints * 12).coerceAtLeast(40)
    /** Open squares lit by the player's lamps. */
    fun litSquares(s: LightUpState): Set<Int> { val r = room(s); val out = HashSet<Int>(); for (i in s.cells.indices) if (s.cells[i] == LAMP) { out += i; out += r.sees[i].toList() }; return out }
    fun dark(s: LightUpState): Int { val r = room(s); val l = litSquares(s); return (0 until r.size).count { r.open[it] && it !in l } }
    /** Plain mistakes: lamps that shine on each other, and numbers with too many lamps or too few free squares left. */
    fun clashes(s: LightUpState): Set<Int> {
        val r = room(s); val out = HashSet<Int>()
        for (i in s.cells.indices) if (s.cells[i] == LAMP && r.sees[i].any { s.cells[it] == LAMP }) out += i
        for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val lamps = near.count { s.cells[it] == LAMP }; val room = near.count { s.cells[it] != DOT }
            if (lamps > s.walls[w] || room < s.walls[w]) out += w }
        return out
    }
    fun set(s: LightUpState, changes: Map<Int, Int>): LightUpState { val ok = changes.filterKeys { s.walls[it] == FLOOR }; val (c, l) = s.log.move(s.cells, ok); return if (c === s.cells) s else s.copy(cells = c, log = l) }
    fun clear(s: LightUpState) = set(s, s.cells.indices.filter { s.cells[it] != OPEN }.associateWith { OPEN })
    fun undo(s: LightUpState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s
    fun redo(s: LightUpState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l) } ?: s

    // ==================== HINTS ====================

    class Step(val skill: Int, val words: String, val at: Set<Int>, val because: Set<Int>, val put: Int)

    fun hint(s: LightUpState): LogicHint? {
        if (won(s)) return null
        s.cells.indices.firstOrNull { s.cells[it] == LAMP && s.answer[it] == 0 }?.let { return LogicHint("This lamp doesn't belong here. Take it away first.", setOf(it), put = OPEN, wrong = true) }
        s.cells.indices.firstOrNull { s.cells[it] == DOT && s.answer[it] == 1 }?.let { return LogicHint("This square has a dot, but a lamp goes here. Clear the dot.", setOf(it), put = OPEN, wrong = true) }
        val r = room(s); val k = IntArray(r.size) { if (!r.open[it]) 1 else when (s.cells[it]) { LAMP -> 2; DOT -> 1; else -> 0 } }
        // Squares the player's lamps already light count as no lamp too.
        for (i in 0 until r.size) if (k[i] == 2) for (j in r.sees[i]) if (k[j] == 0) k[j] = 1
        return step(r, k)?.let { LogicHint(it.words, it.at, it.because, if (it.put == 2) LAMP else DOT) }
            ?: s.answer.indices.firstOrNull { s.answer[it] == 1 && s.cells[it] != LAMP }?.let { LogicHint("This one is hard to see: a lamp goes here.", setOf(it), put = LAMP) }
    }

    /** The first step a person would see, easiest kind first. Lit squares are already known to hold no lamp. */
    fun step(r: Room, k: IntArray): Step? {
        for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val lamps = near.count { k[it] == 2 }; val free = near.filter { k[it] == 0 }; if (free.isEmpty()) continue; val num = r.walls[w]
            if (lamps == num) return Step(0, if (num == 0) "This 0 wants no lamps beside it, so these squares get none." else "This $num has all its lamps, so the other squares beside it get none.", free.toSet(), setOf(w), 1)
            if (num - lamps == free.size) return Step(0, "This $num needs a lamp on every free square beside it.", free.toSet(), setOf(w), 2) }
        for (i in 0 until r.size) if (r.open[i] && !lit(r, k, i)) { val sp = spots(r, k, i); if (sp.size == 1) return Step(0, if (sp[0] == i) "Nothing else can light this square, so it needs a lamp of its own." else "This dark square can only be lit from one place, so a lamp goes there.", sp.toSet(), setOf(i), 2) }
        for (w in r.numbered) { val near = r.sides[w].filter { r.open[it] }; val free = near.filter { k[it] == 0 }; val need = r.walls[w] - near.count { k[it] == 2 }
            if (need <= 0 || free.size != need + 1) continue
            for (a in free.indices) for (b in a + 1 until free.size) { val both = (r.sees[free[a]].toSet() intersect r.sees[free[b]].toSet()).filter { k[it] == 0 }
                if (both.isNotEmpty()) return Step(1, "This ${r.walls[w]} needs a lamp on at least one of these two squares, and either would shine here. So no lamp here.", both.toSet(), setOf(free[a], free[b], w), 1) } }
        for (i in 0 until r.size) if (k[i] == 0) { val q = blinds(r, k, i) ?: continue
            return Step(1, if (r.walls[q] in 0..4) "A lamp here would leave this ${r.walls[q]} without room for its lamps. So no lamp here." else "A lamp here would leave this square with no way to be lit. So no lamp here.", setOf(i), setOf(q), 1) }
        for (i in 0 until r.size) if (k[i] == 0) for (v in listOf(2, 1)) {
            val t = k.copyOf(); t[i] = v
            if (!settle(r, t, 1)) {
                val chain = (0 until r.size).filter { it != i && k[it] == 0 && t[it] == 2 }.sortedBy { abs(it % r.n - i % r.n) + abs(it / r.n - i / r.n) }.take(5).toSet()
                return Step(2, if (v == 2) "Suppose a lamp stood here: the lamps it forces soon break a rule. So no lamp here." else "Suppose this square had no lamp: some square or number would soon be left short. So a lamp goes here.", setOf(i), chain, 3 - v)
            }
        }
        return null
    }

    fun follow(s: LightUpState, h: LogicHint): LightUpState = set(s, h.at.associateWith { if (h.wrong) OPEN else h.put })
}
