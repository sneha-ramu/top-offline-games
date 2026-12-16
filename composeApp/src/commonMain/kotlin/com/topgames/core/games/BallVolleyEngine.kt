package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Ball Volley: aim, let go, and a stream of balls flies out and bounces off the walls and the numbered blocks. Each touch
 * takes one from a block's number; at nought it breaks. Rings add a ball. When every ball is back the blocks step down a row
 * and a new row comes in at the top.
 * The field is [COLS] wide and [H] high, one block per cell, y grows downward; balls are launched from the floor.
 * Levels: a set number of rows; clear them all to win. A block that reaches the floor is knocked away and costs a star,
 * so a level never ends badly. Endless: rows for ever, until a block reaches the floor.
 */
@Serializable data class VolleyState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Turn number: rows that have come in so far. */
    val turn: Int = 0,
    /** Number in every cell, row by row from the top, [COLS] per row; 0 empty, -1 an extra-ball ring. */
    val cells: List<Int> = emptyList(),
    val balls: Int = 1, val launchX: Float = 3.5f, val knocks: Int = 0, val points: Int = 0, val broken: Int = 0
) { val isUsable get() = level >= 1 && turn >= 0 && cells.size == VolleyRules.COLS * VolleyRules.ROWS && balls in 1..999 && launchX in .1f..(VolleyRules.COLS - .1f) && knocks >= 0 }

enum class VolleyEvent { LAUNCH, HIT, BREAK, RING, WALL, LAND, STEP, KNOCK, WON, OVER }
class VolleyHappening(val event: VolleyEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)
class VolleyBall(var x: Float, var y: Float, var vx: Float, var vy: Float) { var px = x; var py = y; var home = false; var since = 0f }

object VolleyRules {
    const val COLS = 7; const val ROWS = 9; const val H = 10.4f; const val R = .15f; const val SPEED = 15f; const val EVERY = .075f; const val HZ = 120; const val GAP = .07f
    /** Lowest angle above the floor a volley can be aimed at, in radians. */
    const val LOW = .16f
    fun rows(level: Int) = if (level <= 0) 0 else min(36, 9 + level / 2)
    fun stars(knocks: Int) = if (knocks == 0) 3 else if (knocks == 1) 2 else 1
    fun new(level: Int, endless: Boolean, seed: Int): VolleyState { val s = VolleyState(level, endless, if (endless) seed else level * 977 + 5, cells = List(COLS * ROWS) { 0 }); return VolleyRun.bring(VolleyRun.bring(VolleyRun.bring(s))) }
}

class VolleyRun(val start: VolleyState) {
    val cells = start.cells.toIntArray()
    val balls = ArrayList<VolleyBall>(); val events = ArrayList<VolleyHappening>()
    var turn = start.turn; private set
    var count = start.balls; private set
    var launchX = start.launchX; private set
    var nextX = -1f; private set
    var knocks = start.knocks; private set
    var points = start.points; private set
    var broken = start.broken; private set
    var gained = 0; private set
    var flying = false; private set
    var done = false; private set
    var over = false; private set
    var time = 0f; private set
    private var left = 0; private var clock = 0f; private var dx = 0f; private var dy = 0f
    /** How long this volley has flown; past a while the balls are drawn gently down so no volley can go on for ever. */
    var flight = 0f; private set
    val total = if (start.endless) Int.MAX_VALUE else VolleyRules.rows(start.level)

    fun at(c: Int, r: Int) = cells[r * VolleyRules.COLS + c]
    val blocks get() = cells.count { it > 0 }

    /** Lets a volley go towards ([tx], [ty]); false if the aim is too low or a volley is already flying. */
    fun launch(tx: Float, ty: Float): Boolean {
        if (flying || done || over) return false
        val a = aim(tx, ty) ?: return false
        dx = cos(a); dy = -sin(a); left = count; clock = 0f; flying = true; flight = 0f; nextX = -1f; gained = 0
        events += VolleyHappening(VolleyEvent.LAUNCH, launchX, VolleyRules.H - VolleyRules.R, count); return true
    }
    /** The launch angle (above the floor, radians) for an aim at a point, kept away from flat. */
    fun aim(tx: Float, ty: Float): Float? { val ay = VolleyRules.H - VolleyRules.R; if (ty > ay - .2f) return null; val a = atan2(ay - ty, tx - launchX); return a.coerceIn(VolleyRules.LOW, 3.14159f - VolleyRules.LOW) }

    fun step(dt: Float) {
        time += dt
        for (b in balls) { b.px = b.x; b.py = b.y }
        if (!flying) return
        flight += dt
        if (left > 0) { clock -= dt; while (clock <= 0f && left > 0) { balls += VolleyBall(launchX, VolleyRules.H - VolleyRules.R, dx * VolleyRules.SPEED, dy * VolleyRules.SPEED); left--; clock += VolleyRules.EVERY } }
        val pull = if (flight > 14f) min(30f, (flight - 14f) * 6f) else 0f
        for (b in balls) if (!b.home) move(b, dt, pull) else { b.since += dt; val tx = nextX; b.x += (tx - b.x) * min(1f, dt * 14f) }
        // However the balls are caught up, a volley never lasts longer than half a minute.
        if (flight > 30f && left == 0) recall()
        if (left == 0 && balls.all { it.home }) finishVolley()
    }

    private fun move(b: VolleyBall, dt: Float, pull: Float) {
        if (pull > 0f) { b.vy += pull * dt; val s = hypot(b.vx, b.vy); b.vx *= VolleyRules.SPEED / s; b.vy *= VolleyRules.SPEED / s }
        var rest = dt; var guard = 0
        while (rest > 0f && guard++ < 40) {
            val sp = hypot(b.vx, b.vy); val h = min(rest, .045f / max(1f, sp)); rest -= h
            b.x += b.vx * h; b.y += b.vy * h
            val r = VolleyRules.R
            if (b.x < r) { b.x = r; b.vx = abs(b.vx); events += VolleyHappening(VolleyEvent.WALL, b.x, b.y) }
            if (b.x > VolleyRules.COLS - r) { b.x = VolleyRules.COLS - r; b.vx = -abs(b.vx); events += VolleyHappening(VolleyEvent.WALL, b.x, b.y) }
            if (b.y < r) { b.y = r; b.vy = abs(b.vy); events += VolleyHappening(VolleyEvent.WALL, b.x, b.y) }
            if (b.y >= VolleyRules.H - r && b.vy > 0f) { b.y = VolleyRules.H - r; b.home = true; b.vx = 0f; b.vy = 0f
                if (nextX < 0f) nextX = b.x.coerceIn(.3f, VolleyRules.COLS - .3f); events += VolleyHappening(VolleyEvent.LAND, b.x, b.y); return }
            hitCells(b)
            keepAngle(b)
        }
    }

    /** Circle against the square of every nearby cell: reflect off a face or round a corner, then take one from the number. */
    private fun hitCells(b: VolleyBall) {
        val r = VolleyRules.R; val g = VolleyRules.GAP / 2
        val c0 = max(0, (b.x - r - 1).toInt()); val c1 = min(VolleyRules.COLS - 1, (b.x + r).toInt()); val r0 = max(0, (b.y - r - 1).toInt()); val r1 = min(VolleyRules.ROWS - 1, (b.y + r).toInt())
        for (row in r0..r1) for (c in c0..c1) {
            val i = row * VolleyRules.COLS + c; val v = cells[i]; if (v == 0) continue
            if (v < 0) { // A ring: picked up as the ball passes, with no bounce.
                if (hypot(b.x - (c + .5f), b.y - (row + .5f)) < .3f + r) { cells[i] = 0; gained++; events += VolleyHappening(VolleyEvent.RING, c + .5f, row + .5f) }; continue }
            val l = c + g; val rr = c + 1 - g; val t = row + g; val bt = row + 1 - g
            val nx = b.x.coerceIn(l, rr); val ny = b.y.coerceIn(t, bt); var ex = b.x - nx; var ey = b.y - ny; val d = hypot(ex, ey)
            if (d >= r) continue
            if (d < 1e-5f) { // Centre inside the square: push out the shortest way.
                val m = listOf(b.x - l, rr - b.x, b.y - t, bt - b.y); val k = m.indices.minBy { m[it] }; ex = listOf(-1f, 1f, 0f, 0f)[k]; ey = listOf(0f, 0f, -1f, 1f)[k]
            } else { ex /= d; ey /= d }
            val dot = b.vx * ex + b.vy * ey
            if (dot < 0f) { b.vx -= 2 * dot * ex; b.vy -= 2 * dot * ey
                cells[i] = v - 1; points++
                if (v - 1 == 0) { broken++; points += 5; events += VolleyHappening(VolleyEvent.BREAK, c + .5f, row + .5f, v) } else events += VolleyHappening(VolleyEvent.HIT, c + .5f, row + .5f, v - 1) }
            b.x = nx + ex * (r + .001f); b.y = ny + ey * (r + .001f)
        }
    }

    /** A bounce round a corner can come out nearly flat; nudge it so a ball never skims back and forth for ever. */
    private fun keepAngle(b: VolleyBall) { val s = hypot(b.vx, b.vy); if (s < 1e-3f) return; val min = .14f * s; if (abs(b.vy) < min) { b.vy = if (b.vy < 0f) -min else min; b.vx = (if (b.vx < 0f) -1f else 1f) * sqrt(max(0f, s * s - min * min)) } }

    private fun finishVolley() {
        flying = false; balls.clear(); count += gained; if (nextX >= 0f) launchX = nextX
        if (cells.none { it > 0 } && turn >= total) { done = true; events += VolleyHappening(VolleyEvent.WON); return }
        // Everything steps down a row and a new row comes in.
        val s = VolleyRun.bring(toState()); val nc = s.cells
        val lowest = (VolleyRules.ROWS - 1) * VolleyRules.COLS
        var reached = false; for (c in 0 until VolleyRules.COLS) if (nc[lowest + c] > 0) reached = true
        for (i in nc.indices) cells[i] = nc[i]; turn = s.turn
        // Rings on the floor row are gathered for free.
        for (c in 0 until VolleyRules.COLS) if (cells[lowest + c] < 0) { cells[lowest + c] = 0; count++ }
        events += VolleyHappening(VolleyEvent.STEP, count = turn)
        if (reached) {
            if (start.endless) { over = true; events += VolleyHappening(VolleyEvent.OVER, count = turn); return }
            knocks++; for (c in 0 until VolleyRules.COLS) cells[lowest + c] = 0; events += VolleyHappening(VolleyEvent.KNOCK, count = knocks)
        }
        if (cells.none { it > 0 } && turn >= total) { done = true; events += VolleyHappening(VolleyEvent.WON) }
    }

    /** Hurries the balls home: used by "Call back". */
    fun recall() { if (!flying) return; left = 0; if (nextX < 0f) nextX = launchX; for (b in balls) if (!b.home) { b.home = true; b.vx = 0f; b.vy = 0f; b.y = VolleyRules.H - VolleyRules.R } }

    fun toState() = start.copy(turn = turn, cells = cells.toList(), balls = count, launchX = launchX, knocks = knocks, points = points, broken = broken)

    companion object {
        /** Moves every row down by one and brings in the next row (none once a level's rows have all come). */
        fun bring(s: VolleyState): VolleyState {
            val n = VolleyRules.COLS; val cells = IntArray(n * VolleyRules.ROWS)
            for (r in 1 until VolleyRules.ROWS) for (c in 0 until n) cells[r * n + c] = s.cells.getOrElse((r - 1) * n + c) { 0 }
            val total = if (s.endless) Int.MAX_VALUE else VolleyRules.rows(s.level)
            if (s.turn >= total) return s.copy(cells = cells.toList())
            val t = s.turn + 1; val rng = Random(s.seed * 7919L + t * 104729L)
            val k = if (s.endless) 1f + min(1f, t / 120f) else 1f + min(1.2f, (s.level - 1) / 30f)
            val many = (2 + rng.nextInt(if (t < 4) 2 else 4)).coerceAtMost(n - 1)
            val cols = (0 until n).shuffled(rng)
            for (j in 0 until many) { val big = rng.nextFloat() < .18f; cells[cols[j]] = max(1, (t * k * (if (big) 2f else .6f + rng.nextFloat() * .8f)).roundToInt()) }
            cells[cols[many]] = -1
            return s.copy(turn = t, cells = cells.toList())
        }
    }
}
