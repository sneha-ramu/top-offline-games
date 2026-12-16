package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Colour Cannon: a cannon at the foot of the field fires coloured balls up into a cluster that hangs from a brass rail.
 * A ball sticks where it touches; three or more of one colour touching each other pop, and whatever no longer hangs from
 * the rail falls. Balls bounce off the side walls. Shots that pop nothing are counted, and after a few the rail comes
 * down a row (in Endless a new row is pushed in from the top instead).
 * The field is [COLS] balls wide and [H] high, one ball is 1 across, y grows downward. Rows are laid as a honeycomb:
 * every other row is pushed half a ball to the right and holds one ball less.
 * Levels: free every star held in the cluster. If the cluster reaches the line above the cannon, its lowest rows are
 * knocked away and the level costs a star, so it can always be finished. Endless: rows come for ever, until the cluster
 * reaches the line.
 */
@Serializable data class CannonState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Every place, row by row from the rail, [CannonRules.COLS] per row. 0 empty, 1..6 a colour, plus [CannonRules.STAR] for a ball that holds a star. */
    val cells: List<Int> = emptyList(),
    /** Which rows are pushed half a ball to the right: row r is when (r + parity) is odd. */
    val parity: Int = 0,
    /** How many rows the rail has come down. */
    val drop: Int = 0,
    val shots: Int = 0, val misses: Int = 0, val load: Int = 1, val next: Int = 1, val charge: Int = 0,
    val knocks: Int = 0, val points: Int = 0, val freed: Int = 0, val goal: Int = 0, val made: Int = 0, val popped: Int = 0
) {
    val isUsable get() = level >= 1 && cells.size == CannonRules.COLS * CannonRules.ROWS && load in 1..CannonRules.RAINBOW && next in 1..CannonRules.RAINBOW &&
        drop in 0..CannonRules.ROWS && parity in 0..1 && misses >= 0 && charge >= 0 && freed >= 0 && (endless || freed < goal) && cells.any { it != 0 }
}

enum class CannonEvent { FIRE, WALL, STICK, POP, FALL, STAR, RAINBOW, DESCEND, KNOCK, SWAP, WON, OVER }
class CannonHappening(val event: CannonEvent, val x: Float = 0f, val y: Float = 0f, val colour: Int = 0, val order: Int = 0, val count: Int = 0)

object CannonRules {
    const val COLS = 9; const val ROWS = 18; const val ROWH = .8660254f; const val TOP = .45f; const val H = 15.6f
    const val CX = 4.5f; const val CY = H - 1.25f; const val DANGER = H - 2.85f; const val SPEED = 24f; const val HIT = .84f; const val HZ = 120
    const val STAR = 16; const val RAINBOW = 7; const val COLOURS = 6
    /** Lowest angle above flat a shot can go, in radians. */
    const val LOW = .14f
    /** Shots in a row that pop something before a rainbow ball comes. */
    const val CHARGE = 4

    fun colours(level: Int) = if (level <= 3) 3 else if (level <= 9) 4 else if (level <= 19) 5 else 6
    fun endlessColours(made: Int) = if (made < 24) 4 else if (made < 70) 5 else 6
    /** Shots that pop nothing before the rail comes down a row. */
    fun every(level: Int, endless: Boolean, made: Int = 0) = if (endless) (if (made < 40) 6 else if (made < 100) 5 else 4) else if (level <= 4) 7 else if (level <= 12) 6 else 5
    fun rows(level: Int) = min(12, 5 + level / 3)
    fun goal(level: Int) = min(7, 2 + level / 4)
    fun stars(knocks: Int) = if (knocks == 0) 3 else if (knocks == 1) 2 else 1

    fun indent(r: Int, parity: Int) = (r + parity) % 2 == 1
    fun width(r: Int, parity: Int) = if (indent(r, parity)) COLS - 1 else COLS
    fun x(r: Int, c: Int, parity: Int) = c + .5f + if (indent(r, parity)) .5f else 0f
    fun y(r: Int, drop: Int) = TOP + .5f + (r + drop) * ROWH

    fun new(level: Int, endless: Boolean, seed: Int): CannonState {
        val s = if (endless) seed else level * 7919 + 11
        val rng = Random(s * 31L + 7)
        val cells = IntArray(COLS * ROWS)
        if (endless) {
            val run = CannonState(level, true, s, cells.toList())
            var st = run; repeat(6) { st = CannonRun.pushRow(st) }
            return CannonRun.reload(st, rng)
        }
        val n = colours(level); val rows = rows(level); val shape = if (level <= 2) 0 else level % 5
        for (r in 0 until rows) for (c in 0 until width(r, 0)) {
            val keep = when (shape) {
                1 -> !(r >= 2 && r % 3 == 2 && c % 3 == 1)                         // little windows
                2 -> abs(x(r, c, 0) - COLS / 2f) <= COLS / 2f - r * .45f + .6f   // a hanging point
                3 -> r < 3 || c % 4 != 3                                          // pillars
                4 -> r < rows - 2 || (c + r) % 2 == 0                             // a ragged hem
                else -> true
            }
            if (!keep) continue
            cells[r * COLS + c] = clumped(cells, r, c, 0, n, rng, .3f)
        }
        settle(cells, 0)
        // Stars hang right under the rail, so they have to be reached and popped by colour; they cannot just be cut loose.
        val goal = goal(level); val spots = ((0 until COLS).filter { cells[it] != 0 }.shuffled(rng) + (COLS until 2 * COLS).filter { cells[it] != 0 }.shuffled(rng)).take(goal)
        for (i in spots) cells[i] = cells[i] or STAR
        val st = CannonState(level, false, s, cells.toList(), goal = spots.size)
        return CannonRun.reload(st, rng)
    }

    /** A colour that often matches a neighbour above or to the left, so the cluster has patches to aim at. */
    internal fun clumped(cells: IntArray, r: Int, c: Int, parity: Int, n: Int, rng: Random, stick: Float): Int {
        if (rng.nextFloat() < stick) {
            val near = ArrayList<Int>(3)
            if (c > 0 && cells[r * COLS + c - 1] != 0) near += cells[r * COLS + c - 1] and 15
            if (r > 0) for (cc in up(r, c, parity)) if (cc in 0 until width(r - 1, parity) && cells[(r - 1) * COLS + cc] != 0) near += cells[(r - 1) * COLS + cc] and 15
            if (near.isNotEmpty()) return near[rng.nextInt(near.size)]
        }
        return 1 + rng.nextInt(n)
    }
    private fun up(r: Int, c: Int, parity: Int) = if (indent(r, parity)) intArrayOf(c, c + 1) else intArrayOf(c - 1, c)

    /** Neighbours of a place, as indexes into the cells. */
    fun around(r: Int, c: Int, parity: Int, out: IntArray): Int {
        var n = 0
        fun put(rr: Int, cc: Int) { if (rr in 0 until ROWS && cc >= 0 && cc < width(rr, parity)) out[n++] = rr * COLS + cc }
        put(r, c - 1); put(r, c + 1)
        val a = if (indent(r, parity)) c else c - 1
        put(r - 1, a); put(r - 1, a + 1); put(r + 1, a); put(r + 1, a + 1)
        return n
    }

    /** Takes away whatever does not hang from the rail. Returns the places taken, nearest the rail first. */
    fun settle(cells: IntArray, parity: Int): List<Int> {
        val held = BooleanArray(cells.size); val queue = ArrayDeque<Int>(); val near = IntArray(6)
        for (c in 0 until COLS) if (cells[c] != 0) { held[c] = true; queue += c }
        while (queue.isNotEmpty()) { val i = queue.removeFirst(); val k = around(i / COLS, i % COLS, parity, near); for (j in 0 until k) { val q = near[j]; if (!held[q] && cells[q] != 0) { held[q] = true; queue += q } } }
        val gone = ArrayList<Int>(); for (i in cells.indices) if (cells[i] != 0 && !held[i]) { gone += i; cells[i] = 0 }
        return gone
    }
}

class CannonRun(val start: CannonState) {
    val cells = start.cells.toIntArray()
    var parity = start.parity; private set
    var drop = start.drop; private set
    var shots = start.shots; private set
    var misses = start.misses; private set
    var load = start.load; private set
    var next = start.next; private set
    var charge = start.charge; private set
    var knocks = start.knocks; private set
    var points = start.points; private set
    var freed = start.freed; private set
    var made = start.made; private set
    var popped = start.popped; private set
    val goal = start.goal
    var done = false; private set
    var over = false; private set
    val events = ArrayList<CannonHappening>()
    private val rng = Random(start.seed * 131L + start.shots * 7L + start.made)
    private val near = IntArray(6)
    val every get() = CannonRules.every(start.level, start.endless, made)

    fun at(r: Int, c: Int) = cells[r * CannonRules.COLS + c]
    fun x(i: Int) = CannonRules.x(i / CannonRules.COLS, i % CannonRules.COLS, parity)
    fun y(i: Int) = CannonRules.y(i / CannonRules.COLS, drop)
    val rail get() = CannonRules.TOP + drop * CannonRules.ROWH
    val count get() = cells.count { it != 0 }
    /** How close the lowest ball is to the line, 0 far .. 1 on it. */
    val danger: Float get() { var low = 0f; for (i in cells.indices) if (cells[i] != 0) low = max(low, y(i)); return ((low + .45f - (CannonRules.DANGER - 4.5f)) / 4.5f).coerceIn(0f, 1f) }

    /** The shot's angle above flat for an aim at a point, or null if the point is too low to aim at. */
    fun aim(tx: Float, ty: Float): Float? { if (ty > CannonRules.CY - .4f) return null; return atan2(CannonRules.CY - ty, tx - CannonRules.CX).coerceIn(CannonRules.LOW, PI.toFloat() - CannonRules.LOW) }

    /** Where the last shot flew: x, y pairs from the cannon, past each wall, to where it stopped. */
    var path = FloatArray(0); private set
    /** The place the last shot settled in. */
    var landed = -1; private set

    /** Fires the loaded ball. Everything it does is settled at once; the screen then shows the flight. */
    fun fire(angle: Float): Boolean {
        if (done || over) return false
        val colour = load; val pts = ArrayList<Float>(12)
        val i = trace(angle) { x, y -> pts += x; pts += y }
        path = pts.toFloatArray(); landed = i; shots++
        events += CannonHappening(CannonEvent.FIRE, CannonRules.CX, CannonRules.CY, colour)
        if (i < 0) finishShot(false) else stick(i, colour)
        return true
    }

    fun swap(): Boolean { if (done || over || load == next) return false; val t = load; load = next; next = t; events += CannonHappening(CannonEvent.SWAP); return true }

    private fun touches(x: Float, y: Float): Boolean {
        if (y - .5f <= rail) return true
        val r0 = max(0, ((y - CannonRules.TOP - .5f) / CannonRules.ROWH - drop - 1.5f).toInt()); val r1 = min(CannonRules.ROWS - 1, r0 + 3)
        for (r in r0..r1) for (c in 0 until CannonRules.width(r, parity)) if (cells[r * CannonRules.COLS + c] != 0 && hypot(CannonRules.x(r, c, parity) - x, CannonRules.y(r, drop) - y) < CannonRules.HIT) return true
        return false
    }

    /** The empty place a ball stopping at (x, y) settles into: the nearest one that hangs from the rail or from a ball. */
    fun place(x: Float, y: Float): Int {
        var best = -1; var bd = 1e9f
        for (r in 0 until CannonRules.ROWS) { val ry = CannonRules.y(r, drop); if (abs(ry - y) > 1.8f) continue
            for (c in 0 until CannonRules.width(r, parity)) { val i = r * CannonRules.COLS + c; if (cells[i] != 0) continue
                val held = r == 0 || run { val k = CannonRules.around(r, c, parity, near); (0 until k).any { cells[near[it]] != 0 } }
                if (!held) continue
                val d = hypot(CannonRules.x(r, c, parity) - x, ry - y); if (d < bd) { bd = d; best = i } } }
        if (best < 0) { // Nowhere next to anything: the nearest place under the rail.
            for (c in 0 until CannonRules.width(0, parity)) { val d = abs(CannonRules.x(0, c, parity) - x); if (d < bd && cells[c] == 0) { bd = d; best = c } } }
        return best
    }

    /** Follows a shot at [angle] the way [step] would, calling [point] at the start, at each wall and where it stops. Gives the place it would settle in. */
    fun trace(angle: Float, point: (Float, Float) -> Unit): Int {
        val a = angle.coerceIn(CannonRules.LOW, PI.toFloat() - CannonRules.LOW); var x = CannonRules.CX; var y = CannonRules.CY; var vx = cos(a); val vy = -sin(a)
        point(x, y); var guard = 0
        while (guard++ < 4000) {
            x += vx * .05f; y += vy * .05f
            if (x < .5f) { x = 1f - x; vx = abs(vx); point(.5f, y) }
            if (x > CannonRules.COLS - .5f) { x = 2 * (CannonRules.COLS - .5f) - x; vx = -abs(vx); point(CannonRules.COLS - .5f, y) }
            if (touches(x, y)) { point(x, y); return place(x, y) }
        }
        return -1
    }

    private fun stick(i: Int, colour: Int) {
        val r = i / CannonRules.COLS; val c = i % CannonRules.COLS
        events += CannonHappening(CannonEvent.STICK, CannonRules.x(r, c, parity), CannonRules.y(r, drop), colour, count = i)
        val pop = ArrayList<Int>()
        if (colour == CannonRules.RAINBOW) {
            // The rainbow ball takes every colour it touches: all the groups round it go at once.
            pop += i; cells[i] = CannonRules.RAINBOW
            val k = CannonRules.around(r, c, parity, near); val seen = HashSet<Int>()
            for (j in 0 until k) { val q = near[j]; val v = cells[q] and 15; if (v == 0 || v == CannonRules.RAINBOW || !seen.add(v)) continue; for (g in group(q)) if (g !in pop) pop += g }
        } else {
            cells[i] = colour; val g = group(i); if (g.size >= 3) pop += g
        }
        val hit = pop.isNotEmpty()
        if (hit) {
            // Pop outward from where the ball landed.
            pop.sortBy { hypot(x(it) - x(i), y(it) - y(i)) }
            for ((n, q) in pop.withIndex()) { val v = cells[q]; events += CannonHappening(CannonEvent.POP, x(q), y(q), if (v == CannonRules.RAINBOW) CannonRules.RAINBOW else v and 15, n, pop.size)
                if (v and CannonRules.STAR != 0) { freed++; events += CannonHappening(CannonEvent.STAR, x(q), y(q), order = n) }; cells[q] = 0 }
            popped += pop.size; points += 10 * pop.size
            val fell = fall()
            points += fell * 20 + if (fell >= 6) fell * 10 else 0
        }
        finishShot(hit)
    }

    /** Balls that no longer hang from the rail drop. */
    private fun fall(): Int {
        val xs = FloatArray(cells.size) { x(it) }; val ys = FloatArray(cells.size) { y(it) }; val vs = cells.copyOf()
        val gone = CannonRules.settle(cells, parity)
        for ((n, q) in gone.withIndex()) { events += CannonHappening(CannonEvent.FALL, xs[q], ys[q], vs[q] and 15, n, gone.size); if (vs[q] and CannonRules.STAR != 0) { freed++; events += CannonHappening(CannonEvent.STAR, xs[q], ys[q], order = n) } }
        popped += gone.size; return gone.size
    }

    private fun group(from: Int): List<Int> {
        val want = cells[from] and 15; val out = ArrayList<Int>(); val seen = HashSet<Int>(); val queue = ArrayDeque<Int>(); queue += from; seen += from
        while (queue.isNotEmpty()) { val q = queue.removeFirst(); out += q; val k = CannonRules.around(q / CannonRules.COLS, q % CannonRules.COLS, parity, near); for (j in 0 until k) { val p = near[j]; if (p !in seen && cells[p] != 0 && (cells[p] and 15) == want) { seen += p; queue += p } } }
        return out
    }

    private fun finishShot(hit: Boolean) {
        if (hit) { misses = 0; charge++ } else { charge = 0; misses++ }
        if (!start.endless && freed >= goal) { win(); return }
        if (misses >= every) { misses = 0; descend() }
        if (start.endless && count < CannonRules.COLS * 4) { val want = 5 - (count / CannonRules.COLS); repeat(want.coerceAtLeast(1)) { pushIn() } }
        if (!guard()) return
        load = next; next = pick()
        if (load != CannonRules.RAINBOW && !has(load)) load = pick()
        if (charge >= CannonRules.CHARGE) { charge = 0; next = CannonRules.RAINBOW; events += CannonHappening(CannonEvent.RAINBOW) }
    }

    private fun has(colour: Int) = cells.any { it != 0 && (it and 15) == colour }

    /** A colour that is still in the cluster, so every ball can find a match. */
    private fun pick(): Int {
        val there = (1..CannonRules.COLOURS).filter { has(it) }
        return if (there.isNotEmpty()) there[rng.nextInt(there.size)] else 1 + rng.nextInt(if (start.endless) CannonRules.endlessColours(made) else CannonRules.colours(start.level))
    }

    private fun descend() { if (start.endless) pushIn() else { drop++; events += CannonHappening(CannonEvent.DESCEND, count = drop) } }

    private fun pushIn() { val s = pushRow(toState()); for (i in cells.indices) cells[i] = s.cells[i]; parity = s.parity; made = s.made; events += CannonHappening(CannonEvent.DESCEND, count = made) }

    /** Keeps the cluster off the line. Levels knock the lowest rows away; Endless ends. Returns false if the run ended. */
    private fun guard(): Boolean {
        var low = 0f; for (i in cells.indices) if (cells[i] != 0) low = max(low, y(i))
        if (low + .45f <= CannonRules.DANGER) return true
        if (start.endless) { over = true; events += CannonHappening(CannonEvent.OVER, count = points); return false }
        // Everything below the fourth row is knocked away and the rail goes back up, so the stars are in reach again.
        knocks++; drop = min(max(0, drop - 3), 9); var n = 0
        for (i in cells.indices) if (cells[i] != 0 && i / CannonRules.COLS >= 4) { events += CannonHappening(CannonEvent.FALL, x(i), y(i), cells[i] and 15, n++, 0); if (cells[i] and CannonRules.STAR != 0) freed++; cells[i] = 0 }
        fall(); events += CannonHappening(CannonEvent.KNOCK, count = knocks)
        if (freed >= goal) { win(); return false }
        return true
    }

    private fun win() {
        done = true
        // Everything left drops for a bonus.
        var n = 0; for (i in cells.indices) if (cells[i] != 0) { events += CannonHappening(CannonEvent.FALL, x(i), y(i), cells[i] and 15, n++, 0); cells[i] = 0; points += 20 }
        events += CannonHappening(CannonEvent.WON, count = points)
    }

    fun toState() = start.copy(cells = cells.toList(), parity = parity, drop = drop, shots = shots, misses = misses, load = load, next = next, charge = charge,
        knocks = knocks, points = points, freed = freed, made = made, popped = popped)

    companion object {
        /** Pushes every row one down and lays a new one under the rail (Endless). */
        fun pushRow(s: CannonState): CannonState {
            val cols = CannonRules.COLS; val cells = IntArray(cols * CannonRules.ROWS); val parity = 1 - s.parity
            for (r in 1 until CannonRules.ROWS) for (c in 0 until cols) cells[r * cols + c] = s.cells.getOrElse((r - 1) * cols + c) { 0 }
            val rng = Random(s.seed * 7919L + s.made * 104729L); val n = CannonRules.endlessColours(s.made)
            for (c in 0 until CannonRules.width(0, parity)) cells[c] = 1 + rng.nextInt(n)
            // Match the new row to the one under it now and then, and to itself, so it lands with patches.
            for (c in 1 until CannonRules.width(0, parity)) if (rng.nextFloat() < .45f) cells[c] = cells[c - 1]
            val near = IntArray(6)
            for (c in 0 until CannonRules.width(0, parity)) if (rng.nextFloat() < .3f) { val k = CannonRules.around(0, c, parity, near); val below = (0 until k).map { near[it] }.filter { it >= cols && cells[it] != 0 }; if (below.isNotEmpty()) cells[c] = cells[below[rng.nextInt(below.size)]] and 15 }
            for (r in 0 until CannonRules.ROWS) for (c in CannonRules.width(r, parity) until cols) cells[r * cols + c] = 0
            return s.copy(cells = cells.toList(), parity = parity, made = s.made + 1)
        }

        internal fun reload(s: CannonState, rng: Random): CannonState {
            val there = (1..CannonRules.COLOURS).filter { c -> s.cells.any { it != 0 && (it and 15) == c } }.ifEmpty { listOf(1, 2, 3) }
            return s.copy(load = there[rng.nextInt(there.size)], next = there[rng.nextInt(there.size)])
        }
    }
}
