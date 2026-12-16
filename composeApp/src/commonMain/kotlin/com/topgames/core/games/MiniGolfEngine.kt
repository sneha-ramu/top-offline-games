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
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Mini golf. A hole is laid out on a grid of square cells (4 across, 7 down); the walls run wherever a cell of the
 * course meets one that is not, so every hole is closed and joined up. Cells may carry a slope, sand, water (with a
 * bridge across), a post to bounce off or a windmill whose sails close the way through its house now and then.
 * Places are in metres of a small course: y = 0 is the top, the tee is low and the cup high.
 */

enum class Lie { GRASS, SLOPE, SAND, WATER, POST, MILL }

@Serializable
data class GolfCell(val c: Int, val r: Int, val lie: Lie = Lie.GRASS, /** Downhill way for a slope, or the way through a bridge or a mill: 0 up, 1 right, 2 down, 3 left. */ val way: Int = 0)

/** One hole. [cells] is the course; [blocks] are extra walls inside it, in cell units. */
@Serializable
data class GolfHole(val cells: List<GolfCell>, val tee: Pair<Float, Float>, val cup: Pair<Float, Float>, val par: Int, val name: String = "", val blocks: List<List<Float>> = emptyList())

@Serializable
data class GolfState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    /** Which hole of the round (0..8), or how many have been played in endless. */
    val hole: Int = 0, val cards: List<Int> = emptyList(), val pars: List<Int> = emptyList(),
    val strokes: Int = 0, val x: Float = -1f, val y: Float = -1f, val lastX: Float = -1f, val lastY: Float = -1f,
    val points: Int = 0, val best: Int = 0, val over: Boolean = false
) {
    val total get() = cards.sum()
    val parSoFar get() = pars.sum()
}

enum class PuttEnd { REST, CUP, WATER, PICKED_UP }
class PuttRun(val path: List<Pair<Float, Float>>, val end: PuttEnd, val hits: List<Int>, val splashAt: Int)

object MiniGolf {
    const val CELL = .28f
    const val COLS = 4
    const val ROWS = 7
    const val W = CELL * COLS
    const val L = CELL * ROWS
    const val R = .024f
    const val CUP = .052f
    const val DT = 1f / 240f
    const val HOLES = 9
    /** The strokes after which the ball is picked up and the hole scored. */
    fun most(par: Int) = par + 4

    // ==================== HOLES ====================

    private fun g(c: Int, r: Int) = GolfCell(c, r)
    private fun col(c: Int, r0: Int, r1: Int, lie: Lie = Lie.GRASS, way: Int = 0) = (min(r0, r1)..max(r0, r1)).map { GolfCell(c, it, lie, way) }
    private fun row(r: Int, c0: Int, c1: Int, lie: Lie = Lie.GRASS, way: Int = 0) = (min(c0, c1)..max(c0, c1)).map { GolfCell(it, r, lie, way) }
    private fun mid(c: Int, r: Int, dx: Float = 0f, dy: Float = 0f) = (c + .5f + dx) * CELL to (r + .5f + dy) * CELL
    private fun cells(vararg parts: List<GolfCell>): List<GolfCell> { val m = LinkedHashMap<Pair<Int, Int>, GolfCell>(); for (p in parts) for (c in p) { val k = c.c to c.r; val old = m[k]; if (old == null || old.lie == Lie.GRASS) m[k] = c }; return m.values.toList() }

    /** The nine holes everybody starts with, from a straight one to an island. */
    val Made: List<GolfHole> = listOf(
        GolfHole(cells(col(1, 1, 6), col(2, 1, 6)), mid(1, 6, .5f), mid(1, 1, .5f, -.1f), 2, "Straight in"),
        GolfHole(cells(col(1, 2, 6), row(2, 1, 3), col(3, 0, 2)), mid(1, 6), mid(3, 0), 3, "Round the corner"),
        GolfHole(cells(col(1, 0, 6), col(2, 0, 6), listOf(GolfCell(1, 3, Lie.POST), GolfCell(2, 2, Lie.POST), GolfCell(1, 1, Lie.POST))), mid(2, 6), mid(1, 0, .5f), 2, "Bumper alley"),
        GolfHole(cells(col(1, 0, 6), col(2, 0, 6), listOf(GolfCell(1, 2, Lie.SLOPE, 2), GolfCell(2, 2, Lie.SLOPE, 2), GolfCell(1, 3, Lie.SLOPE, 2), GolfCell(2, 3, Lie.SLOPE, 2))), mid(1, 6, .5f), mid(1, 0, .5f), 2, "Up the hill"),
        GolfHole(cells(col(1, 0, 6), listOf(GolfCell(1, 3, Lie.MILL, 0)), col(2, 5, 6), col(0, 0, 1)), mid(1, 6), mid(0, 0, .3f, .1f), 3, "The windmill"),
        GolfHole(cells(col(1, 4, 6), col(2, 4, 6), listOf(GolfCell(1, 3, Lie.WATER, 0), GolfCell(2, 3, Lie.WATER, 0)), col(1, 0, 2), col(2, 0, 2)), mid(2, 6), mid(1, 0, .5f), 3, "Over the bridge"),
        GolfHole(cells(row(6, 0, 1), col(1, 3, 6), row(3, 1, 3, Lie.SAND), col(3, 0, 3), listOf(GolfCell(2, 0))), mid(0, 6), mid(2, 0, .1f), 3, "Sandy zig-zag"),
        GolfHole(GolfCellsBank, mid(0, 6, .4f), mid(3, 0, -.2f, .2f), 3, "Bank it", listOf(listOf(2f, 2.15f, 3.35f, 2.15f))),
        GolfHole(cells(col(0, 4, 6), col(1, 4, 6), col(2, 4, 6), col(3, 4, 6), listOf(GolfCell(1, 3, Lie.WATER, 0), GolfCell(2, 3, Lie.WATER, 9), GolfCell(0, 3, Lie.WATER, 9), GolfCell(3, 3, Lie.WATER, 9)), col(0, 0, 2, Lie.WATER, 9), col(3, 0, 2, Lie.WATER, 9), row(0, 1, 2, Lie.WATER, 9), listOf(GolfCell(1, 1), GolfCell(2, 1), GolfCell(1, 2), GolfCell(2, 2))), mid(1, 6, .5f), mid(1, 1, .5f, .5f), 3, "Island green")
    )
    private val GolfCellsBank get() = cells(col(0, 3, 6), col(1, 3, 6), row(3, 0, 3), col(2, 0, 3), col(3, 0, 3))

    private fun hasCell(cs: List<GolfCell>, c: Int, r: Int) = cs.any { it.c == c && it.r == r }

    /** A new hole from a seed: a winding lane of cells with things along it. [hard] 0 easy .. 1 hard. */
    fun make(seed: Int, hard: Float): GolfHole {
        val r = Random(seed)
        for (attempt in 0 until 60) {
            val path = ArrayList<Pair<Int, Int>>(); var c = r.nextInt(COLS); var rw = ROWS - 1; path += c to rw
            val want = 6 + (hard * 6).toInt() + r.nextInt(3)
            while (rw > 0 && path.size < 20) {
                val moves = ArrayList<Pair<Int, Int>>(); moves += c to rw - 1; moves += c to rw - 1
                if (path.size < want) { if (c > 0) moves += c - 1 to rw; if (c < COLS - 1) moves += c + 1 to rw }
                val m = moves.filter { it !in path }.let { if (it.isEmpty()) return@let null else it[r.nextInt(it.size)] } ?: break
                path += m; c = m.first; rw = m.second
            }
            if (rw != 0 || path.size < 5) continue
            val cs = ArrayList<GolfCell>(path.map { GolfCell(it.first, it.second) })
            // Sometimes the lane is two wide for a stretch.
            if (r.nextFloat() < .55f) { val i = 1 + r.nextInt(path.size - 2); val (pc, pr) = path[i]; val side = if (pc + 1 < COLS) pc + 1 else pc - 1; if (!hasCell(cs, side, pr)) cs += GolfCell(side, pr) }
            fun way(i: Int): Int { val a = path[i]; val b = path[(i + 1).coerceAtMost(path.lastIndex)]; return if (b.second < a.second) 0 else if (b.first > a.first) 1 else 3 }
            fun straight(i: Int) = i in 1 until path.lastIndex && path[i - 1].first == path[i].first && path[i + 1].first == path[i].first
            val free = (1 until path.lastIndex).shuffled(r).toMutableList(); var things = (hard * 3.2f).toInt() + (if (r.nextFloat() < .5f) 1 else 0); var water = 0; var mills = 0
            while (things-- > 0 && free.isNotEmpty()) {
                val i = free.removeAt(0); val (pc, pr) = path[i]; val k = cs.indexOfFirst { it.c == pc && it.r == pr }; val roll = r.nextFloat()
                cs[k] = when {
                    roll < .26f -> GolfCell(pc, pr, Lie.SLOPE, listOf(0, 1, 2, 3)[r.nextInt(4)])
                    roll < .44f -> GolfCell(pc, pr, Lie.SAND)
                    roll < .62f && straight(i) && water == 0 && hard > .25f -> { water++; GolfCell(pc, pr, Lie.WATER, 0) }
                    roll < .76f && straight(i) && mills == 0 && hard > .35f -> { mills++; GolfCell(pc, pr, Lie.MILL, 0) }
                    else -> GolfCell(pc, pr, Lie.POST)
                }
            }
            val turns = (1 until path.lastIndex).count { path[it - 1].first != path[it + 1].first }
            val par = (2 + (turns + 1) / 3 + (if (water + mills > 0) 1 else 0) + (if (path.size > 11) 1 else 0)).coerceIn(2, 4)
            val end = path.last(); val start = path.first()
            return GolfHole(cs, mid(start.first, start.second, 0f, .15f), mid(end.first, end.second, (r.nextFloat() - .5f) * .3f, (r.nextFloat() - .5f) * .2f - .05f), par, listOf("Zig-zag", "Dog leg", "The snake", "Switchback", "Long way round", "The bend", "Tight squeeze", "Back and forth", "Wiggle room", "Meander")[r.nextInt(10)])
        }
        return Made[0]
    }

    /** The hole number [i] of a level's round, or of endless. The first round is the nine made by hand. */
    fun hole(level: Int, seed: Int, i: Int, endless: Boolean): GolfHole {
        if (!endless && level == 1) return Made[i % Made.size]
        if (!endless && level == 2) return if (i % 3 == 1) make(seed * 31 + i, .15f) else Made[(i * 4 + 2) % Made.size]
        val hard = if (endless) min(1f, .15f + i * .04f) else min(1f, (level - 2) * .09f + (i % 9) * .02f)
        return if (!endless && i % 4 == 3) Made[(level * 5 + i) % Made.size] else make(seed * 31 + i * 7 + level, hard)
    }

    /** What the round asks: at most this many strokes for the nine. */
    fun goal(level: Int, pars: Int) = pars + max(2, 10 - level)

    fun new(level: Int, seed: Int, endless: Boolean, from: GolfState? = null): GolfState {
        val h = hole(level, seed, 0, endless); return GolfState(level, seed, endless, x = h.tee.first, y = h.tee.second, lastX = h.tee.first, lastY = h.tee.second, best = from?.best ?: 0)
    }

    // ==================== WALLS AND GROUND ====================

    fun cellAt(h: GolfHole, x: Float, y: Float): GolfCell? { val c = (x / CELL).toInt(); val r = (y / CELL).toInt(); if (x < 0 || y < 0) return null; return h.cells.firstOrNull { it.c == c && it.r == r } }

    /** The bridge over a water cell: a strip down the middle, a third of the cell wide. */
    fun onBridge(cell: GolfCell, x: Float, y: Float): Boolean { if (cell.way == 9) return false; val u = x / CELL - cell.c; val v = y / CELL - cell.r; return if (cell.way % 2 == 0) abs(u - .5f) < .18f else abs(v - .5f) < .18f }

    /** The house of a windmill: a block in the middle of the cell with a way through it. */
    fun millWalls(cell: GolfCell): List<Wall> {
        val x0 = cell.c * CELL; val y0 = cell.r * CELL; val a = CELL * .12f; val b = CELL * .88f; val t0 = CELL * .34f; val t1 = CELL * .66f; val top = CELL * .28f; val bot = CELL * .72f
        return listOf(
            Wall(x0 + a, y0 + top, x0 + t0, y0 + top), Wall(x0 + t0, y0 + top, x0 + t0, y0 + bot), Wall(x0 + t0, y0 + bot, x0 + a, y0 + bot), Wall(x0 + a, y0 + bot, x0 + a, y0 + top),
            Wall(x0 + t1, y0 + top, x0 + b, y0 + top), Wall(x0 + b, y0 + top, x0 + b, y0 + bot), Wall(x0 + b, y0 + bot, x0 + t1, y0 + bot), Wall(x0 + t1, y0 + bot, x0 + t1, y0 + top)
        )
    }
    /** The sails turn once every [MILL_TURN] seconds; the way through is shut while a sail hangs in front of it. */
    const val MILL_TURN = 3.2f
    fun millShut(t: Float): Boolean { val a = (t / MILL_TURN * 4f) % 1f; return a < .26f }
    fun millGate(cell: GolfCell) = Wall(cell.c * CELL + CELL * .34f, cell.r * CELL + CELL * .72f, cell.c * CELL + CELL * .66f, cell.r * CELL + CELL * .72f)

    fun walls(h: GolfHole): List<Wall> {
        val out = ArrayList<Wall>()
        for (k in h.cells) {
            val x0 = k.c * CELL; val y0 = k.r * CELL; val x1 = x0 + CELL; val y1 = y0 + CELL
            if (!hasCell(h.cells, k.c, k.r - 1)) out += Wall(x0, y0, x1, y0)
            if (!hasCell(h.cells, k.c, k.r + 1)) out += Wall(x0, y1, x1, y1)
            if (!hasCell(h.cells, k.c - 1, k.r)) out += Wall(x0, y0, x0, y1)
            if (!hasCell(h.cells, k.c + 1, k.r)) out += Wall(x1, y0, x1, y1)
            if (k.lie == Lie.POST) { val cx = x0 + CELL / 2; val cy = y0 + CELL / 2; val pr = CELL * .15f; for (i in 0 until 8) { val a = i * PI.toFloat() / 4; val b = (i + 1) * PI.toFloat() / 4; out += Wall(cx + cos(a) * pr, cy + sin(a) * pr, cx + cos(b) * pr, cy + sin(b) * pr) } }
            if (k.lie == Lie.MILL) out += millWalls(k)
        }
        for (b in h.blocks) out += Wall(b[0] * CELL, b[1] * CELL, b[2] * CELL, b[3] * CELL)
        return out
    }

    // ==================== A PUTT ====================

    fun speed(power: Float) = .18f + 2.75f * power

    /** The whole putt from ([x], [y]), worked out before it is shown. [t] is the windmill clock when it is struck. */
    fun putt(h: GolfHole, x: Float, y: Float, angle: Float, power: Float, t: Float = 0f, fixed: List<Wall> = walls(h)): PuttRun {
        val ball = Disc(x, y, R); val v = speed(power); ball.vx = cos(angle) * v; ball.vy = sin(angle) * v
        val mill = h.cells.firstOrNull { it.lie == Lie.MILL }; val gate = mill?.let { millGate(it) }
        val open = DiscTable(listOf(ball), fixed, slide = .62f, bounce = .9f, cushion = .72f, rub = .05f)
        val shut = if (gate != null) DiscTable(listOf(ball), fixed + gate, slide = .62f, bounce = .9f, cushion = .72f, rub = .05f) else open
        val path = ArrayList<Pair<Float, Float>>(); val hits = ArrayList<Int>(); var n = 0; var still = 0; var lipped = false
        while (n < 240 * 14) {
            val cell = cellAt(h, ball.x, ball.y)
            // Slopes push, sand holds.
            if (cell?.lie == Lie.SLOPE) { val a = .55f * DT; when (cell.way) { 0 -> ball.vy -= a; 1 -> ball.vx += a; 2 -> ball.vy += a; else -> ball.vx -= a } }
            if (cell?.lie == Lie.SAND) { val sp = ball.speed; val less = 2.4f * DT; if (sp <= less) ball.stop() else { ball.vx *= (sp - less) / sp; ball.vy *= (sp - less) / sp } }
            val table = if (gate != null && millShut(t + n * DT)) shut else open
            table.step(DT) { what, _, _, s -> if (what == Touch.WALL && s > .05f && (hits.isEmpty() || n - hits.last() > 6)) hits += n }
            path += ball.x to ball.y; n++
            val dx = ball.x - h.cup.first; val dy = ball.y - h.cup.second; val d = hypot(dx, dy)
            if (d >= CUP) lipped = false
            if (d < CUP) {
                val sp = ball.speed
                if (sp < 1.05f || d < CUP * .45f && sp < 1.6f) { // Drops: roll it into the middle.
                    for (i in 1..14) path += (ball.x + (h.cup.first - ball.x) * i / 14f) to (ball.y + (h.cup.second - ball.y) * i / 14f)
                    return PuttRun(path, PuttEnd.CUP, hits, -1)
                } else if (!lipped && d < CUP * .9f) { // Too fast: it jumps the far lip and loses a little speed, once a pass.
                    lipped = true
                    val k = .93f; ball.vx *= k; ball.vy *= k; val turn = (dx * ball.vy - dy * ball.vx).let { if (it > 0) .06f else -.06f }; val c = cos(turn); val s = sin(turn); val vx = ball.vx * c - ball.vy * s; ball.vy = ball.vx * s + ball.vy * c; ball.vx = vx
                }
            }
            if (cell == null || cell.lie == Lie.WATER && !onBridge(cell, ball.x, ball.y)) {
                if (cell != null || ball.x !in 0f..W || ball.y !in 0f..L) return PuttRun(path, PuttEnd.WATER, hits, path.lastIndex)
            }
            if (ball.still) { if (cell?.lie == Lie.SLOPE && still++ < 2) { ball.vx += 0f } else break }
        }
        return PuttRun(path, PuttEnd.REST, hits, -1)
    }

    /** The state after a putt. The picture plays [run] first. */
    fun after(s: GolfState, h: GolfHole, run: PuttRun): GolfState {
        val strokes = s.strokes + 1
        return when (run.end) {
            PuttEnd.CUP -> holeDone(s, h, strokes)
            PuttEnd.WATER -> { val st = strokes + 1; if (st >= most(h.par)) holeDone(s, h, most(h.par)) else s.copy(strokes = st, x = s.x, y = s.y) }
            else -> { val (ex, ey) = run.path.last(); if (strokes >= most(h.par)) holeDone(s, h, most(h.par)) else s.copy(strokes = strokes, x = ex, y = ey, lastX = s.x, lastY = s.y) }
        }
    }

    /** Stableford points for one hole, as played in endless. */
    fun stableford(strokes: Int, par: Int) = (2 + par - strokes).coerceIn(0, 5).let { if (strokes == 1) 5 else it }

    private fun holeDone(s: GolfState, h: GolfHole, strokes: Int): GolfState {
        val cards = s.cards + strokes; val pars = s.pars + h.par; val next = s.hole + 1
        val pts = s.points + stableford(strokes, h.par)
        if (!s.endless && next >= HOLES) return s.copy(cards = cards, pars = pars, hole = next, strokes = 0, over = true, points = pts)
        val nh = hole(s.level, s.seed, next, s.endless)
        return s.copy(cards = if (s.endless) cards.takeLast(9) else cards, pars = if (s.endless) pars.takeLast(9) else pars, hole = next, strokes = 0, x = nh.tee.first, y = nh.tee.second, lastX = nh.tee.first, lastY = nh.tee.second, points = pts, best = max(s.best, pts))
    }

    fun stars(s: GolfState) = (s.total - s.parSoFar).let { if (it <= 0) 3 else if (it <= 5) 2 else 1 }

    // ==================== A PLAYER THAT FINDS THE WAY ====================

    /** Tries many putts and keeps the one that ends nearest the cup along the course, or in it. Used by the tests and for the hint. */
    fun bestPutt(h: GolfHole, x: Float, y: Float, t: Float = 0f, angles: Int = 120, powers: Int = 11): Pair<Float, Float> {
        val fixed = walls(h); val far = distances(h); var top = Float.MAX_VALUE; var best = 0f to .3f
        for (i in 0 until angles) for (j in 1..powers) {
            val a = i * 2 * PI.toFloat() / angles; val p = j / powers.toFloat() * .95f; val run = putt(h, x, y, a, p, t, fixed)
            val score = when (run.end) { PuttEnd.CUP -> -10f + p * .1f; PuttEnd.WATER -> 50f; else -> { val (ex, ey) = run.path.last(); along(h, far, ex, ey) } }
            if (score < top) { top = score; best = a to p }
        }
        return best
    }
    /** How far each cell is from the cup's cell, walking through the course. */
    fun distances(h: GolfHole): Map<Pair<Int, Int>, Int> {
        val cup = ((h.cup.first / CELL).toInt() to (h.cup.second / CELL).toInt()); val out = HashMap<Pair<Int, Int>, Int>(); out[cup] = 0; val q = ArrayDeque<Pair<Int, Int>>(); q += cup
        while (q.isNotEmpty()) { val a = q.removeFirst(); for ((dc, dr) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) { val b = a.first + dc to a.second + dr; if (b !in out && hasCell(h.cells, b.first, b.second)) { out[b] = out.getValue(a) + 1; q += b } } }
        return out
    }
    private fun along(h: GolfHole, far: Map<Pair<Int, Int>, Int>, x: Float, y: Float): Float { val k = far[(x / CELL).toInt() to (y / CELL).toInt()] ?: 30; return k * CELL * 1.2f + if (k == 0) hypot(x - h.cup.first, y - h.cup.second) else hypot(x - h.cup.first, y - h.cup.second) * .3f }
}
