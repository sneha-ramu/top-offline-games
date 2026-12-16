package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Tank ricochet. A maze of [TankMaze.COLS] by [TankMaze.ROWS] cells of one unit; x to the right, y down.
 * Tank 0 starts at the bottom, tank 1 at the top. Shells bounce off walls until they burn out, and hit anyone, also
 * the one who fired them. A round ends when a tank is hit; the first to [Tank.POINTS] wins the match.
 * The round itself is not saved: after a break a new maze is built.
 */

@Serializable
data class TankState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val round: Int = 0, val seed: Int = 1, val won: Int = 0, val lost: Int = 0) {
    val winner get() = if (mine >= Tank.POINTS) 0 else if (theirs >= Tank.POINTS) 1 else -1
}

object Tank {
    const val POINTS = 5
    const val DT = 1f / 120f
    const val R = .27f
    const val SHELL = .055f
    const val SHELL_SPEED = 3.1f
    const val LIFE = 6.5f
    const val SPEED = 1.55f
    const val TURN = 4.6f
    const val MAX_SHELLS = 5
    const val WALL = .05f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 7f)
    fun point(s: TankState, by: Int) = if (by < 0) s.copy(round = s.round + 1) else s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, round = s.round + 1)
    fun next(s: TankState) = s.copy(mine = 0, theirs = 0, round = s.round + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: TankState) = if (s.theirs == 0) 3 else if (s.theirs <= 2) 2 else 1
}

/** A straight wall between two points, as thick as 2 × [Tank.WALL]. */
class TankWall(val ax: Float, val ay: Float, val bx: Float, val by: Float)

/** The maze of one round. [right] and [down] say where a cell has a wall on that side. */
class TankMaze(val seed: Int, open: Float) {
    companion object { const val COLS = 7; const val ROWS = 9 }
    val right = Array(ROWS) { BooleanArray(COLS) { true } }
    val down = Array(ROWS) { BooleanArray(COLS) { true } }
    val walls = ArrayList<TankWall>()
    /** The walls near each cell, so a shell only looks at a few. */
    private val near = Array(ROWS * COLS) { ArrayList<TankWall>() }

    init {
        val r = Random(seed); val seen = Array(ROWS) { BooleanArray(COLS) }
        // A maze with one way between any two cells, dug by wandering...
        val stack = ArrayList<Pair<Int, Int>>(); stack += 3 to 4; seen[4][3] = true
        while (stack.isNotEmpty()) {
            val (c, w) = stack.last(); val ways = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0).filter { (dx, dy) -> val x = c + dx; val y = w + dy; x in 0 until COLS && y in 0 until ROWS && !seen[y][x] }
            if (ways.isEmpty()) { stack.removeAt(stack.lastIndex); continue }
            val (dx, dy) = ways[r.nextInt(ways.size)]; val x = c + dx; val y = w + dy
            when { dx == 1 -> right[w][c] = false; dx == -1 -> right[w][x] = false; dy == 1 -> down[w][c] = false; else -> down[y][c] = false }
            seen[y][x] = true; stack += x to y
        }
        // ...then opened up, so there is room to drive round and shoot round corners.
        for (y in 0 until ROWS) for (x in 0 until COLS) { if (x < COLS - 1 && right[y][x] && r.nextFloat() < open) right[y][x] = false; if (y < ROWS - 1 && down[y][x] && r.nextFloat() < open) down[y][x] = false }
        // The rows where the tanks start stay open.
        for (x in 0 until COLS - 1) { right[0][x] = false; right[ROWS - 1][x] = false }
        for (y in 0 until ROWS) for (x in 0 until COLS) {
            if (x < COLS - 1 && right[y][x]) walls += TankWall(x + 1f, y.toFloat(), x + 1f, y + 1f)
            if (y < ROWS - 1 && down[y][x]) walls += TankWall(x.toFloat(), y + 1f, x + 1f, y + 1f)
        }
        walls += TankWall(0f, 0f, COLS.toFloat(), 0f); walls += TankWall(COLS.toFloat(), 0f, COLS.toFloat(), ROWS.toFloat()); walls += TankWall(COLS.toFloat(), ROWS.toFloat(), 0f, ROWS.toFloat()); walls += TankWall(0f, ROWS.toFloat(), 0f, 0f)
        for (y in 0 until ROWS) for (x in 0 until COLS) { val l = near[y * COLS + x]; for (w in walls) if (min(w.ax, w.bx) <= x + 2f && max(w.ax, w.bx) >= x - 1f && min(w.ay, w.by) <= y + 2f && max(w.ay, w.by) >= y - 1f) l += w }
    }
    fun wallsNear(x: Float, y: Float): List<TankWall> = near[y.toInt().coerceIn(0, ROWS - 1) * COLS + x.toInt().coerceIn(0, COLS - 1)]
    /** Can one step from cell (x, y) by (dx, dy)? */
    fun open(x: Int, y: Int, dx: Int, dy: Int): Boolean {
        val nx = x + dx; val ny = y + dy; if (nx !in 0 until COLS || ny !in 0 until ROWS) return false
        return when { dx == 1 -> !right[y][x]; dx == -1 -> !right[y][nx]; dy == 1 -> !down[y][x]; else -> !down[ny][x] }
    }
    /** Steps from a cell to every other one, for finding the way. */
    fun distances(x: Int, y: Int): Array<IntArray> {
        val d = Array(ROWS) { IntArray(COLS) { 999 } }; val q = ArrayDeque<Int>(); d[y][x] = 0; q += y * COLS + x
        while (q.isNotEmpty()) { val i = q.removeFirst(); val cx = i % COLS; val cy = i / COLS; for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) if (open(cx, cy, dx, dy) && d[cy + dy][cx + dx] > d[cy][cx] + 1) { d[cy + dy][cx + dx] = d[cy][cx] + 1; q += (cy + dy) * COLS + cx + dx } }
        return d
    }
}

enum class TankPower { SPREAD, SHIELD, SPEED }

class TankBody(var x: Float, var y: Float, var heading: Float) {
    var px = x; var py = y; var ph = heading; var alive = true; var cool = 0f; var tread = 0f
    /** What the stick or the computer asks: a way to drive (length 0..1) and a wish to fire. */
    var wantX = 0f; var wantY = 0f; var fire = false
    var spread = 0; var shield = 0f; var fast = 0f; var recoil = 0f
}
class TankShell(var x: Float, var y: Float, var vx: Float, var vy: Float, val owner: Int) { var age = 0f; var px = x; var py = y; var bounces = 0 }
class TankTrace(val x: Float, val y: Float, val bounces: Int)
class TankCrate(val x: Float, val y: Float, val kind: TankPower) { var age = 0f }

enum class TankEvent { FIRE, BOUNCE, HIT, SHIELD, PICK, FIZZLE }

/** One round: the maze, the two tanks, every shell and crate. */
class TankWorld(val maze: TankMaze, seed: Int) {
    val tanks = arrayOf(TankBody(3.5f, TankMaze.ROWS - .5f, -PI.toFloat() / 2), TankBody(3.5f, .5f, PI.toFloat() / 2))
    val shells = ArrayList<TankShell>(); val crates = ArrayList<TankCrate>()
    private val rng = Random(seed); var time = 0f; private var nextCrate = 5f
    /** Which tank was hit first: -1 none yet. */
    var hit = -1; var hitAt = 0f; var hit2 = -1

    init { val a = rng.nextInt(TankMaze.COLS); val b = rng.nextInt(TankMaze.COLS); tanks[0].x = a + .5f; tanks[1].x = b + .5f; for (t in tanks) { t.px = t.x; t.py = t.y } }

    fun step(dt: Float, on: (TankEvent, Float, Float, Int) -> Unit = { _, _, _, _ -> }) {
        time += dt
        for ((i, t) in tanks.withIndex()) {
            t.px = t.x; t.py = t.y; t.ph = t.heading; if (!t.alive) continue
            t.cool -= dt; t.shield = max(0f, t.shield - dt); t.fast = max(0f, t.fast - dt); t.recoil = max(0f, t.recoil - dt * 5f)
            val want = hypot(t.wantX, t.wantY).coerceAtMost(1f)
            if (want > .15f) {
                val goal = atan2(t.wantY, t.wantX); var d = goal - t.heading; while (d > PI) d -= 2 * PI.toFloat(); while (d < -PI) d += 2 * PI.toFloat()
                val turn = Tank.TURN * dt; t.heading += d.coerceIn(-turn, turn)
                val go = Tank.SPEED * (if (t.fast > 0f) 1.45f else 1f) * want * max(0f, cos(d)).let { it * it }
                t.x += cos(t.heading) * go * dt; t.y += sin(t.heading) * go * dt; t.tread += go * dt
            }
            push(t, Tank.R)
            if (t.fire && t.cool <= 0f && shells.count { it.owner == i } < Tank.MAX_SHELLS) {
                t.cool = .28f; t.recoil = 1f; val n = if (t.spread > 0) 3 else 1; if (t.spread > 0) t.spread--
                for (k in 0 until n) { val a = t.heading + (k - (n - 1) / 2f) * .20f; var sx = t.x + cos(a) * (Tank.R + .10f); var sy = t.y + sin(a) * (Tank.R + .10f); if (clearOf(sx, sy) < Tank.SHELL + Tank.WALL) { sx = t.x; sy = t.y }
                    shells += TankShell(sx, sy, cos(a) * Tank.SHELL_SPEED, sin(a) * Tank.SHELL_SPEED, i) }
                on(TankEvent.FIRE, t.x, t.y, i)
            }
            t.fire = false
        }
        // Tanks do not drive through each other.
        val a = tanks[0]; val b = tanks[1]; if (a.alive && b.alive) { val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d < 2 * Tank.R && d > 1e-4f) { val k = (2 * Tank.R - d) / 2 / d; a.x -= dx * k; a.y -= dy * k; b.x += dx * k; b.y += dy * k; push(a, Tank.R); push(b, Tank.R) } }
        val gone = ArrayList<TankShell>()
        for (s in shells) {
            s.px = s.x; s.py = s.y; s.age += dt; if (s.age > Tank.LIFE) { gone += s; on(TankEvent.FIZZLE, s.x, s.y, s.owner); continue }
            val n = 3; repeat(n) { if (moveShell(s, dt / n)) on(TankEvent.BOUNCE, s.x, s.y, s.owner) }
            for ((i, t) in tanks.withIndex()) {
                // Once a tank is hit the round is decided: the other one is safe from shells still flying, unless hit at the very same moment.
                if (!t.alive || (i == s.owner && s.age < .22f && s.bounces == 0) || hit >= 0 && time - hitAt > .02f) continue
                if (hypot(t.x - s.x, t.y - s.y) < Tank.R * .92f + Tank.SHELL) {
                    gone += s
                    if (t.shield > 0f) { t.shield = 0f; on(TankEvent.SHIELD, s.x, s.y, i) }
                    else { t.alive = false; if (hit < 0) { hit = i; hitAt = time } else if (hit != i) hit2 = i; on(TankEvent.HIT, t.x, t.y, i) }
                    break
                }
            }
        }
        shells.removeAll(gone.toSet())
        // Now and then a crate with something good in it.
        if (time > nextCrate && crates.size < 2) {
            nextCrate = time + 7f + rng.nextFloat() * 5f
            val x = rng.nextInt(TankMaze.COLS) + .5f; val y = 2 + rng.nextInt(TankMaze.ROWS - 4) + .5f
            if (tanks.none { hypot(it.x - x, it.y - y) < 1.2f } && crates.none { it.x == x && it.y == y }) crates += TankCrate(x, y, TankPower.entries[rng.nextInt(3)])
        }
        for (c in crates) c.age += dt
        for ((i, t) in tanks.withIndex()) if (t.alive) crates.firstOrNull { hypot(it.x - t.x, it.y - t.y) < Tank.R + .22f }?.let { c ->
            crates.remove(c); when (c.kind) { TankPower.SPREAD -> t.spread = 3; TankPower.SHIELD -> t.shield = 12f; TankPower.SPEED -> t.fast = 8f }; on(TankEvent.PICK, c.x, c.y, i)
        }
    }

    /** How far a point is from the nearest wall. */
    fun clearOf(x: Float, y: Float): Float { var best = 9f; for (w in maze.wallsNear(x, y)) best = min(best, dist(w, x, y).first); return best }

    private fun dist(w: TankWall, x: Float, y: Float): Triple<Float, Float, Float> {
        val lx = w.bx - w.ax; val ly = w.by - w.ay; val k = (((x - w.ax) * lx + (y - w.ay) * ly) / (lx * lx + ly * ly)).coerceIn(0f, 1f)
        val dx = x - (w.ax + lx * k); val dy = y - (w.ay + ly * k); val d = hypot(dx, dy); return Triple(d, if (d > 1e-6f) dx / d else 0f, if (d > 1e-6f) dy / d else 1f)
    }

    private fun push(t: TankBody, r: Float) {
        repeat(2) { for (w in maze.wallsNear(t.x, t.y)) { val (d, nx, ny) = dist(w, t.x, t.y); val need = r + Tank.WALL; if (d < need) { t.x += nx * (need - d); t.y += ny * (need - d) } } }
        t.x = t.x.coerceIn(r + Tank.WALL, TankMaze.COLS - r - Tank.WALL); t.y = t.y.coerceIn(r + Tank.WALL, TankMaze.ROWS - r - Tank.WALL)
    }

    /** Moves a shell a little and bounces it off any wall it reaches. True if it bounced. */
    private fun moveShell(s: TankShell, dt: Float): Boolean {
        s.x += s.vx * dt; s.y += s.vy * dt; var bounced = false
        for (w in maze.wallsNear(s.x, s.y)) {
            val (d, nx, ny) = dist(w, s.x, s.y); val need = Tank.SHELL + Tank.WALL
            if (d < need) { val into = s.vx * nx + s.vy * ny; if (into < 0f) { s.vx -= 2 * into * nx; s.vy -= 2 * into * ny; bounced = true }; s.x += nx * (need - d); s.y += ny * (need - d) }
        }
        if (bounced) s.bounces++
        return bounced
    }

    /** Where a shell fired now from ([x], [y]) at angle [a] would go: points every [step] seconds, up to [seconds]. */
    fun trace(x: Float, y: Float, a: Float, seconds: Float, step: Float = .03f): List<TankTrace> {
        val s = TankShell(x, y, cos(a) * Tank.SHELL_SPEED, sin(a) * Tank.SHELL_SPEED, -1); val out = ArrayList<TankTrace>(); var t = 0f
        while (t < seconds) { moveShell(s, step / 2); moveShell(s, step / 2); out += TankTrace(s.x, s.y, s.bounces); t += step }
        return out
    }
}

/** The computer's tank. It finds its way through the maze, keeps out of the way of shells and looks for shots off the walls. */
class TankBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var think = 0f; private var aim: Float? = null; private var dodge = 0f; private var dodgeX = 0f; private var dodgeY = 0f; private var wander = 0f
    private val bounces = if (k < .15f) 0 else if (k < .45f) 1 else if (k < .75f) 2 else 3

    fun drive(w: TankWorld, dt: Float) {
        val t = w.tanks[me]; val foe = w.tanks[1 - me]; if (!t.alive) return
        think -= dt; dodge -= dt
        if (think <= 0f) {
            think = .36f - .24f * k + rng.nextFloat() * .08f
            danger(w, t)
            aim = if (foe.alive) shot(w, t, foe) else null
        }
        if (dodge > 0f) { t.wantX = dodgeX; t.wantY = dodgeY; return }
        val a = aim
        if (a != null) {
            var d = a - t.heading; while (d > PI) d -= 2 * PI.toFloat(); while (d < -PI) d += 2 * PI.toFloat()
            t.wantX = cos(a) * .2f; t.wantY = sin(a) * .2f
            if (abs(d) < .06f + .05f * (1f - k)) { t.fire = true; aim = null; think = min(think, .15f) }
            return
        }
        // Find the way to the other tank, a cell at a time.
        val cx = t.x.toInt().coerceIn(0, TankMaze.COLS - 1); val cy = t.y.toInt().coerceIn(0, TankMaze.ROWS - 1)
        val d = w.maze.distances(foe.x.toInt().coerceIn(0, TankMaze.COLS - 1), foe.y.toInt().coerceIn(0, TankMaze.ROWS - 1))
        var bx = cx; var by = cy; var best = d[cy][cx]
        for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) if (w.maze.open(cx, cy, dx, dy) && d[cy + dy][cx + dx] < best) { best = d[cy + dy][cx + dx]; bx = cx + dx; by = cy + dy }
        wander -= dt
        if (best <= 1 || wander > 0f) { if (wander <= 0f) { wander = 1.2f + rng.nextFloat(); val o = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).filter { (dx, dy) -> w.maze.open(cx, cy, dx, dy) }; if (o.isNotEmpty()) { val (dx, dy) = o[rng.nextInt(o.size)]; bx = cx + dx; by = cy + dy } } }
        val gx = bx + .5f - t.x; val gy = by + .5f - t.y; val l = hypot(gx, gy).coerceAtLeast(1e-3f)
        val slow = .55f + .45f * k; t.wantX = gx / l * slow; t.wantY = gy / l * slow
    }

    /** If a shell will come close soon, step aside. */
    private fun danger(w: TankWorld, t: TankBody) {
        if (rng.nextFloat() > .25f + .7f * k) return
        for (s in w.shells) {
            if (s.owner == me && s.age < .4f) continue
            val path = w.trace(s.x, s.y, atan2(s.vy, s.vx), .9f, .045f)
            val i = path.indexOfFirst { hypot(it.x - t.x, it.y - t.y) < Tank.R + .2f }
            if (i >= 0) {
                val px = path[i].x; val py = path[i].y; var ax = -s.vy; var ay = s.vx; if ((t.x - px) * ax + (t.y - py) * ay < 0) { ax = -ax; ay = -ay }
                val l = hypot(ax, ay); dodgeX = ax / l; dodgeY = ay / l
                if (w.clearOf(t.x + dodgeX * .5f, t.y + dodgeY * .5f) < Tank.R) { dodgeX = -dodgeX; dodgeY = -dodgeY }
                dodge = .32f + .2f * k; return
            }
        }
    }

    /** Looks for a way to hit [foe], straight or off the walls. Null when there is none it trusts. */
    private fun shot(w: TankWorld, t: TankBody, foe: TankBody): Float? {
        if (w.shells.count { it.owner == me } >= Tank.MAX_SHELLS - 1) return null
        val n = 48; var best: Float? = null; var soonest = 99
        val start = (rng.nextFloat() * 2 * PI).toFloat()
        for (i in 0 until n) {
            val a = start + i * 2 * PI.toFloat() / n; val path = w.trace(t.x + cos(a) * (Tank.R + .1f), t.y + sin(a) * (Tank.R + .1f), a, 1.2f + .9f * bounces, .04f)
            for ((j, p) in path.withIndex()) {
                if (p.bounces > bounces) break
                if (j > 6 && hypot(p.x - t.x, p.y - t.y) < Tank.R + .12f) break
                if (hypot(p.x - foe.x, p.y - foe.y) < Tank.R * .8f) { if (j < soonest) { soonest = j; best = a }; break }
            }
        }
        val b = best ?: return null
        return b + (rng.nextFloat() - .5f) * .16f * (1f - k)
    }

    companion object { fun mix(level: Int, header: Int) = min(1f, max(0f, Tank.skill(level) + (header - 1) * .14f)) }
}
