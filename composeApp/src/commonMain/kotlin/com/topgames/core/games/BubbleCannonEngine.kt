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
 * Bubble Cannon: the classic bubble shooter. A little submarine at the foot of a lagoon fires bubbles up at a cluster that
 * clings to the underside of a wooden dock. A bubble sticks where it touches; three or more of one colour touching pop,
 * and whatever no longer hangs from the dock falls. Bubbles bounce off the side walls.
 * Every shot that pops nothing lights a lamp on the dock; when they are all lit the dock comes down a row.
 * The field is [BubbleCannonRules.COLS] bubbles wide and [BubbleCannonRules.H] high, one bubble is 1 across, y grows down.
 * Rows are a honeycomb: every other row is pushed half a bubble to the right and holds one bubble less.
 * Levels: clear every coloured bubble (grey rocks only fall). If a bubble crosses the line above the cannon the level is lost.
 * Endless: new rows come down for ever, until the bubbles reach the line.
 */
@Serializable data class BubbleCannonState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Every place, row by row from the dock, [BubbleCannonRules.COLS] per row. 0 empty, 1..6 a colour, [BubbleCannonRules.ROCK] a rock. */
    val cells: List<Int> = emptyList(),
    /** Row r is pushed half a bubble to the right when (r + parity) is odd. */
    val parity: Int = 0,
    /** How many rows the dock has come down. */
    val drop: Int = 0,
    val shots: Int = 0, val misses: Int = 0, val load: Int = 1, val next: Int = 1,
    val points: Int = 0, val popped: Int = 0, val made: Int = 0,
    /** Coloured bubbles the level started with, for the progress bar. */
    val total: Int = 0
) {
    val isUsable get() = level >= 1 && cells.size == BubbleCannonRules.COLS * BubbleCannonRules.ROWS && load in 1..BubbleCannonRules.COLOURS && next in 1..BubbleCannonRules.COLOURS &&
        drop in 0..BubbleCannonRules.ROWS && parity in 0..1 && misses >= 0 && shots >= 0 && cells.any { it in 1..BubbleCannonRules.COLOURS }
}

enum class BubbleCannonEvent { FIRE, STICK, POP, FALL, CEILING, SWAP, WON, LOST, OVER }
class BubbleCannonHappening(val event: BubbleCannonEvent, val x: Float = 0f, val y: Float = 0f, val colour: Int = 0, val order: Int = 0, val count: Int = 0)

object BubbleCannonRules {
    const val COLS = 10; const val ROWS = 20; const val ROWH = .8660254f; const val TOP = .5f; const val H = 17.2f
    const val CX = 5f; const val CY = H - 1.3f; const val DANGER = H - 3.05f; const val HIT = .8f
    const val COLOURS = 6; const val ROCK = 9
    /** Lowest angle above flat a shot can go, in radians. */
    const val LOW = .16f

    fun colours(level: Int) = if (level <= 2) 3 else if (level <= 8) 4 else if (level <= 18) 5 else 6
    fun endlessColours(made: Int) = if (made < 20) 4 else if (made < 60) 5 else 6
    /** Shots that pop nothing before the dock comes down a row. */
    fun every(level: Int, endless: Boolean, made: Int = 0) = if (endless) (if (made < 30) 6 else if (made < 90) 5 else 4) else if (level <= 3) 8 else if (level <= 10) 7 else if (level <= 22) 6 else 5
    fun stars(drop: Int) = if (drop == 0) 3 else if (drop <= 2) 2 else 1

    fun indent(r: Int, parity: Int) = (r + parity) % 2 == 1
    fun width(r: Int, parity: Int) = if (indent(r, parity)) COLS - 1 else COLS
    fun x(r: Int, c: Int, parity: Int) = c + .5f + if (indent(r, parity)) .5f else 0f
    fun y(r: Int, drop: Int) = TOP + .5f + (r + drop) * ROWH

    /** Names of the designed pictures, one per level in turn. */
    val shapeNames = listOf("Coral rows", "Heart", "Jellyfish", "Hanging gem", "Sea arches", "Rolling waves", "Crown", "Turtle", "Hourglass", "Starfish", "Kelp forest", "Treasure")

    /**
     * The designed pictures. Rows alternate ten and nine places (the nine are pushed half a bubble right).
     * '.' empty, 'x' a colour that likes its neighbours, 'a'..'f' a fixed colour of the level's set, '#' a rock (from level 7; before that a colour).
     */
    private val shapes: List<List<String>> = listOf(
        listOf("xxxxxxxxxx", "xxxxxxxxx", "xxxxxxxxxx", "xxxxxxxxx", "xxxxxxxxxx"),
        listOf(".xxx..xxx.", "xxxxxxxxx", "xxxxxxxxxx", "xxxxxxxxx", ".xxxxxxxx.", ".xxxxxxx.", "..xxxxxx..", "..xxxxx..", "...xxxx...", "...xxx...", "....xx...."),
        listOf("...xxxx...", "..xxxxx..", ".xxxxxxxx.", "xxxxxxxxx", "xxxxxxxxxx", "a.b.c.d.a", ".a.b.c.d.a", "a.b.c.d.a", ".a.b.c.d.a"),
        listOf("aaaaaaaaaa", "...bbb...", "...xxxx...", "..xxxxx..", ".xxxxxxxx.", "xxxxxxxxx", ".xxxxxxxx.", "..xxxxx..", "...xxxx...", "....c...."),
        listOf("xxxxxxxxxx", "xxxxxxxxx", "xx.xxxx.xx", "xx..x..xx", "xx......xx", "x#.....#x", "xx......xx", "xx.....xx"),
        listOf("aaabbbccca", "aabbbccca", "abbbcccaab", "bbbcccaab", "bbcccaabbb", "bcccaabbb", "cccaabbbcc", "ccaabbbcc"),
        listOf("xxxxxxxxxx", "xxxxxxxxx", "xxxxxxxxxx", "x.xxxxx.x", "a..xxxx..a", "a..b.b..a", "a...b....a", "........."),
        listOf("..xxxxxx..", ".xaaaaax.", ".xabbbbax.", "xabbbbbax", ".xabbbbax.", ".xaaaaax.", "..xxxxxx..", ".c.....c.", ".c......c."),
        listOf("xxxxxxxxxx", "xxxxxxxxx", ".xxxxxxxx.", "..xxxxx..", "...x##x...", "...xxx...", "..xxxxxx..", ".xxxxxxx.", "xxxxxxxxxx"),
        listOf("....aa....", "...aaa...", "...aaaa...", "bbbaaaaccc", "bbbbaaccc", ".bbbaaccc.", "..bbaacc..", "..bb.cc..", "..bb..cc..", ".b.....c."),
        listOf("xxxxxxxxxx", "a.b.c.d.e", "a.b..c.d.e", "a.b.c.d.e", ".a.b.c.d.e", "#.b.c.d.#", ".a.b.c.d.e", "a.b.c.d.e"),
        listOf("xxxxxxxxxx", "xxxxxxxxx", "xxxaaaaxxx", "xxabbbaxx", ".xabbbbax.", "..aaaaa..", "...#..#...")
    )

    fun shapeOf(level: Int) = if (level <= 1) 0 else (level - 1) % shapes.size

    fun new(level: Int, endless: Boolean, seed: Int): BubbleCannonState {
        val s = if (endless) seed else level * 7919 + 11
        val rng = Random(s * 31L + 7)
        if (endless) {
            var st = BubbleCannonState(level, true, s, List(COLS * ROWS) { 0 })
            repeat(7) { st = BubbleCannonRun.pushRow(st) }
            return BubbleCannonRun.reload(st, rng)
        }
        val n = colours(level); val cells = IntArray(COLS * ROWS)
        val set = (1..COLOURS).shuffled(rng).take(n)
        val rows = shapes[shapeOf(level)]
        // Later rounds of a short picture get two more rows of plain bubbles on top, so they stay fresh.
        val extra = if (level > shapes.size && rows.size <= 8) 2 else 0
        val stick = if (level <= 3) .55f else if (level <= 12) .4f else .3f
        for (r in 0 until extra) for (c in 0 until width(r, 0)) cells[r * COLS + c] = clumped(cells, r, c, 0, set, rng, stick)
        for ((k, line) in rows.withIndex()) { val r = k + extra; if (r >= ROWS) break
            for (c in 0 until width(r, 0)) { val ch = line.getOrElse(c) { '.' }
                cells[r * COLS + c] = when {
                    ch == '.' -> 0
                    ch == '#' -> if (level >= 7) ROCK else clumped(cells, r, c, 0, set, rng, stick)
                    ch in 'a'..'f' -> set[(ch - 'a') % n]
                    else -> clumped(cells, r, c, 0, set, rng, stick)
                } } }
        settle(cells, 0)
        val st = BubbleCannonState(level, false, s, cells.toList(), total = cells.count { it in 1..COLOURS })
        return BubbleCannonRun.reload(st, rng)
    }

    /** A colour that often matches a neighbour above or to the left, so the cluster has patches to aim at. */
    internal fun clumped(cells: IntArray, r: Int, c: Int, parity: Int, set: List<Int>, rng: Random, stick: Float): Int {
        if (rng.nextFloat() < stick) {
            val near = ArrayList<Int>(3)
            if (c > 0 && cells[r * COLS + c - 1] in 1..COLOURS) near += cells[r * COLS + c - 1]
            if (r > 0) { val a = if (indent(r, parity)) c else c - 1
                for (cc in intArrayOf(a, a + 1)) if (cc in 0 until width(r - 1, parity) && cells[(r - 1) * COLS + cc] in 1..COLOURS) near += cells[(r - 1) * COLS + cc] }
            if (near.isNotEmpty()) return near[rng.nextInt(near.size)]
        }
        return set[rng.nextInt(set.size)]
    }

    /** Neighbours of a place, as indexes into the cells. */
    fun around(r: Int, c: Int, parity: Int, out: IntArray): Int {
        var n = 0
        fun put(rr: Int, cc: Int) { if (rr in 0 until ROWS && cc >= 0 && cc < width(rr, parity)) out[n++] = rr * COLS + cc }
        put(r, c - 1); put(r, c + 1)
        val a = if (indent(r, parity)) c else c - 1
        put(r - 1, a); put(r - 1, a + 1); put(r + 1, a); put(r + 1, a + 1)
        return n
    }

    /** Takes away whatever does not hang from the dock. Returns the places taken, nearest the dock first. */
    fun settle(cells: IntArray, parity: Int): List<Int> {
        val held = BooleanArray(cells.size); val queue = ArrayDeque<Int>(); val near = IntArray(6)
        for (c in 0 until COLS) if (cells[c] != 0) { held[c] = true; queue += c }
        while (queue.isNotEmpty()) { val i = queue.removeFirst(); val k = around(i / COLS, i % COLS, parity, near); for (j in 0 until k) { val q = near[j]; if (!held[q] && cells[q] != 0) { held[q] = true; queue += q } } }
        val gone = ArrayList<Int>(); for (i in cells.indices) if (cells[i] != 0 && !held[i]) { gone += i; cells[i] = 0 }
        return gone
    }
}

class BubbleCannonRun(val start: BubbleCannonState) {
    val cells = start.cells.toIntArray()
    var parity = start.parity; private set
    var drop = start.drop; private set
    var shots = start.shots; private set
    var misses = start.misses; private set
    var load = start.load; private set
    var next = start.next; private set
    var points = start.points; private set
    var popped = start.popped; private set
    var made = start.made; private set
    val total = start.total
    var won = false; private set
    var lost = false; private set
    val finished get() = won || lost
    val events = ArrayList<BubbleCannonHappening>()
    private val rng = Random(start.seed * 131L + start.shots * 7L + start.made)
    private val near = IntArray(6)
    val every get() = BubbleCannonRules.every(start.level, start.endless, made)

    fun at(r: Int, c: Int) = cells[r * BubbleCannonRules.COLS + c]
    fun x(i: Int) = BubbleCannonRules.x(i / BubbleCannonRules.COLS, i % BubbleCannonRules.COLS, parity)
    fun y(i: Int) = BubbleCannonRules.y(i / BubbleCannonRules.COLS, drop)
    val rail get() = BubbleCannonRules.TOP + drop * BubbleCannonRules.ROWH
    /** Coloured bubbles still in play. */
    val left get() = cells.count { it in 1..BubbleCannonRules.COLOURS }
    /** How close the lowest bubble is to the line, 0 far .. 1 on it. */
    val danger: Float get() { var low = 0f; for (i in cells.indices) if (cells[i] != 0) low = max(low, y(i)); return ((low + .45f - (BubbleCannonRules.DANGER - 4f)) / 4f).coerceIn(0f, 1f) }

    /** The shot's angle above flat for an aim at a point; points beside or below the cannon aim flat to that side. */
    fun aim(tx: Float, ty: Float): Float = atan2(BubbleCannonRules.CY - ty, tx - BubbleCannonRules.CX).let { a -> if (a < 0f) (if (tx < BubbleCannonRules.CX) PI.toFloat() - BubbleCannonRules.LOW else BubbleCannonRules.LOW) else a }
        .coerceIn(BubbleCannonRules.LOW, PI.toFloat() - BubbleCannonRules.LOW)

    /** Where the last shot flew: x, y pairs from the cannon, past each wall, to where it stopped. */
    var path = FloatArray(0); private set
    /** The place the last shot settled in. */
    var landed = -1; private set

    /** Fires the loaded bubble. Everything it does is settled at once; the screen then shows the flight. */
    fun fire(angle: Float): Boolean {
        if (finished) return false
        val colour = load; val pts = ArrayList<Float>(12)
        val i = trace(angle) { x, y -> pts += x; pts += y }
        path = pts.toFloatArray(); landed = i; shots++
        events += BubbleCannonHappening(BubbleCannonEvent.FIRE, BubbleCannonRules.CX, BubbleCannonRules.CY, colour)
        if (i < 0) finishShot(false) else stick(i, colour)
        return true
    }

    fun swap(): Boolean { if (finished || load == next) return false; val t = load; load = next; next = t; events += BubbleCannonHappening(BubbleCannonEvent.SWAP); return true }

    private fun touches(x: Float, y: Float): Boolean {
        if (y - .5f <= rail) return true
        val r0 = max(0, ((y - BubbleCannonRules.TOP - .5f) / BubbleCannonRules.ROWH - drop - 1.5f).toInt()); val r1 = min(BubbleCannonRules.ROWS - 1, r0 + 3)
        for (r in r0..r1) for (c in 0 until BubbleCannonRules.width(r, parity)) if (cells[r * BubbleCannonRules.COLS + c] != 0 && hypot(BubbleCannonRules.x(r, c, parity) - x, BubbleCannonRules.y(r, drop) - y) < BubbleCannonRules.HIT) return true
        return false
    }

    /** The empty place a bubble stopping at (x, y) settles into: the nearest one that hangs from the dock or from a bubble. */
    fun place(x: Float, y: Float): Int {
        var best = -1; var bd = 1e9f
        for (r in 0 until BubbleCannonRules.ROWS) { val ry = BubbleCannonRules.y(r, drop); if (abs(ry - y) > 1.8f) continue
            for (c in 0 until BubbleCannonRules.width(r, parity)) { val i = r * BubbleCannonRules.COLS + c; if (cells[i] != 0) continue
                val held = r == 0 || run { val k = BubbleCannonRules.around(r, c, parity, near); (0 until k).any { cells[near[it]] != 0 } }
                if (!held) continue
                val d = hypot(BubbleCannonRules.x(r, c, parity) - x, ry - y); if (d < bd) { bd = d; best = i } } }
        if (best < 0) for (c in 0 until BubbleCannonRules.width(0, parity)) { val d = abs(BubbleCannonRules.x(0, c, parity) - x); if (d < bd && cells[c] == 0) { bd = d; best = c } }
        return best
    }

    /** Follows a shot at [angle], calling [point] at the start, at each wall and where it stops. Gives the place it would settle in. */
    fun trace(angle: Float, point: (Float, Float) -> Unit): Int {
        val a = angle.coerceIn(BubbleCannonRules.LOW, PI.toFloat() - BubbleCannonRules.LOW); var x = BubbleCannonRules.CX; var y = BubbleCannonRules.CY; var vx = cos(a); val vy = -sin(a)
        point(x, y); var guard = 0
        while (guard++ < 5000) {
            x += vx * .05f; y += vy * .05f
            if (x < .5f) { x = 1f - x; vx = abs(vx); point(.5f, y) }
            if (x > BubbleCannonRules.COLS - .5f) { x = 2 * (BubbleCannonRules.COLS - .5f) - x; vx = -abs(vx); point(BubbleCannonRules.COLS - .5f, y) }
            if (touches(x, y)) { point(x, y); return place(x, y) }
        }
        return -1
    }

    private fun stick(i: Int, colour: Int) {
        val r = i / BubbleCannonRules.COLS; val c = i % BubbleCannonRules.COLS
        events += BubbleCannonHappening(BubbleCannonEvent.STICK, BubbleCannonRules.x(r, c, parity), BubbleCannonRules.y(r, drop), colour, count = i)
        cells[i] = colour; val g = group(i); val hit = g.size >= 3
        if (hit) {
            val pop = g.sortedBy { hypot(x(it) - x(i), y(it) - y(i)) }
            for ((n, q) in pop.withIndex()) { events += BubbleCannonHappening(BubbleCannonEvent.POP, x(q), y(q), cells[q], n, pop.size); cells[q] = 0 }
            popped += pop.size; points += 10 * pop.size
            val fell = fall()
            points += fell * 20 + if (fell >= 6) fell * 10 else 0
        }
        finishShot(hit)
    }

    /** Bubbles (and rocks) that no longer hang from the dock drop. */
    private fun fall(): Int {
        val xs = FloatArray(cells.size) { x(it) }; val ys = FloatArray(cells.size) { y(it) }; val vs = cells.copyOf()
        val gone = BubbleCannonRules.settle(cells, parity)
        for ((n, q) in gone.withIndex()) events += BubbleCannonHappening(BubbleCannonEvent.FALL, xs[q], ys[q], vs[q], n, gone.size)
        popped += gone.count { vs[it] != BubbleCannonRules.ROCK }; return gone.size
    }

    private fun group(from: Int): List<Int> {
        val want = cells[from]; val out = ArrayList<Int>(); val seen = HashSet<Int>(); val queue = ArrayDeque<Int>(); queue += from; seen += from
        while (queue.isNotEmpty()) { val q = queue.removeFirst(); out += q; val k = BubbleCannonRules.around(q / BubbleCannonRules.COLS, q % BubbleCannonRules.COLS, parity, near); for (j in 0 until k) { val p = near[j]; if (p !in seen && cells[p] == want) { seen += p; queue += p } } }
        return out
    }

    private fun finishShot(hit: Boolean) {
        if (hit) misses = 0 else misses++
        if (!start.endless && left == 0) { win(); return }
        if (misses >= every) { misses = 0; descend() }
        if (start.endless && cells.count { it != 0 } < BubbleCannonRules.COLS * 3) { val want = 4 - cells.count { it != 0 } / BubbleCannonRules.COLS; repeat(want.coerceAtLeast(1)) { pushIn() } }
        var low = 0f; for (i in cells.indices) if (cells[i] != 0) low = max(low, y(i))
        if (low + .45f > BubbleCannonRules.DANGER) {
            if (start.endless) { lost = true; events += BubbleCannonHappening(BubbleCannonEvent.OVER, count = points) }
            else { lost = true; events += BubbleCannonHappening(BubbleCannonEvent.LOST, count = left) }
            return
        }
        load = next; next = pick()
        if (!has(load)) load = pick()
    }

    private fun has(colour: Int) = cells.any { it == colour }

    /** A colour that is still in the cluster, so every bubble can find a match. */
    private fun pick(): Int {
        val there = (1..BubbleCannonRules.COLOURS).filter { has(it) }
        return if (there.isNotEmpty()) there[rng.nextInt(there.size)] else 1 + rng.nextInt(if (start.endless) BubbleCannonRules.endlessColours(made) else BubbleCannonRules.colours(start.level))
    }

    private fun descend() { if (start.endless) pushIn() else { drop++; events += BubbleCannonHappening(BubbleCannonEvent.CEILING, count = drop) } }

    private fun pushIn() { val s = pushRow(toState()); for (i in cells.indices) cells[i] = s.cells[i]; parity = s.parity; made = s.made; events += BubbleCannonHappening(BubbleCannonEvent.CEILING, count = made) }

    private fun win() {
        won = true
        // Rocks left on the dock crumble away, and every unused shot is worth a little.
        var n = 0; for (i in cells.indices) if (cells[i] != 0) { events += BubbleCannonHappening(BubbleCannonEvent.FALL, x(i), y(i), cells[i], n++, 0); cells[i] = 0 }
        points += 300 + 100 * BubbleCannonRules.stars(drop)
        events += BubbleCannonHappening(BubbleCannonEvent.WON, count = points)
    }

    fun toState() = start.copy(cells = cells.toList(), parity = parity, drop = drop, shots = shots, misses = misses, load = load, next = next, points = points, popped = popped, made = made)

    companion object {
        /** Pushes every row one down and lays a new one under the dock (Endless). */
        fun pushRow(s: BubbleCannonState): BubbleCannonState {
            val cols = BubbleCannonRules.COLS; val cells = IntArray(cols * BubbleCannonRules.ROWS); val parity = 1 - s.parity
            for (r in 1 until BubbleCannonRules.ROWS) for (c in 0 until cols) cells[r * cols + c] = s.cells.getOrElse((r - 1) * cols + c) { 0 }
            val rng = Random(s.seed * 7919L + s.made * 104729L); val n = BubbleCannonRules.endlessColours(s.made); val set = (1..n).toList()
            for (c in 0 until BubbleCannonRules.width(0, parity)) cells[c] = set[rng.nextInt(n)]
            for (c in 1 until BubbleCannonRules.width(0, parity)) if (rng.nextFloat() < .45f) cells[c] = cells[c - 1]
            val near = IntArray(6)
            for (c in 0 until BubbleCannonRules.width(0, parity)) if (rng.nextFloat() < .3f) { val k = BubbleCannonRules.around(0, c, parity, near); val below = (0 until k).map { near[it] }.filter { it >= cols && cells[it] in 1..BubbleCannonRules.COLOURS }; if (below.isNotEmpty()) cells[c] = cells[below[rng.nextInt(below.size)]] }
            for (r in 0 until BubbleCannonRules.ROWS) for (c in BubbleCannonRules.width(r, parity) until cols) cells[r * cols + c] = 0
            return s.copy(cells = cells.toList(), parity = parity, made = s.made + 1)
        }

        internal fun reload(s: BubbleCannonState, rng: Random): BubbleCannonState {
            val there = (1..BubbleCannonRules.COLOURS).filter { c -> s.cells.any { it == c } }.ifEmpty { listOf(1, 2, 3) }
            return s.copy(load = there[rng.nextInt(there.size)], next = there[rng.nextInt(there.size)])
        }
    }
}
