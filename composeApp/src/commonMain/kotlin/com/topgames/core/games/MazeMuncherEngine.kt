package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.random.Random

/**
 * Maze Muncher: eat every dot in a maze while four roaming puffs try to catch you. A berry turns them blue for a little
 * while, and then they can be eaten (their eyes run home and they come out again). Fruit shows up twice in each maze.
 * Each puff hunts its own way: Ember comes straight for you, Lilac heads you off, Mint keeps its distance once it is
 * close, and Amber guards the berries nearest to you.
 *
 * Mazes are made from a seed: a mirrored maze of corridors one square wide with loops and no dead ends, a den in the
 * middle and a tunnel at the sides. Every corridor joins every other (made from a spanning tree, then braided).
 * Positions are in squares; a square's middle is a whole number. Directions: 0 up, 1 right, 2 down, 3 left.
 * A level is one maze to clear; being caught costs a star and starts the puffs again, never the level.
 * Endless goes maze after maze with three lives (one more at 10,000 points and every 15,000 after).
 */
@Serializable data class MunchGhost(val x: Float, val y: Float, val dir: Int, val mode: Int, val wait: Float, val blue: Boolean = false)

@Serializable data class MunchState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val maze: Int = 1,
    val dots: String = "", val x: Float = Munch.START_X.toFloat(), val y: Float = Munch.START_Y.toFloat(), val dir: Int = 3, val want: Int = 3,
    val ghosts: List<MunchGhost> = emptyList(), val scared: Float = 0f, val phase: Float = 0f,
    val score: Int = 0, val lives: Int = 3, val caught: Int = 0, val fruit: Float = 0f, val fruits: Int = 0, val eaten: Int = 0,
    val chain: Int = 0, val pause: Float = 1f, val dying: Float = 0f, val nextLife: Int = 10_000, val time: Float = 0f
) { val isUsable get() = level >= 1 && maze >= 1 && dots.length == Munch.COLS * Munch.ROWS && x.isFinite() && y.isFinite() && ghosts.size == 4 && lives > 0 && dots.any { it == '.' || it == 'o' } }

enum class MunchEvent { DOT, BERRY, GHOST, FRUIT, FRUIT_SHOW, CAUGHT, READY, CALM, CLEAR, MAZE, OVER, LIFE, TURN }
class MunchHappening(val event: MunchEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object Munch {
    const val COLS = 15; const val ROWS = 21; const val TUNNEL = 9
    const val DOOR_Y = 7; const val GATE_Y = 8; const val DEN_Y = 9; const val MID = 7
    const val START_X = 7; const val START_Y = 15; const val FRUIT_X = 7; const val FRUIT_Y = 11
    const val HOME = 0; const val LEAVE = 1; const val ROAM = 2; const val EYES = 3; const val ENTER = 4
    val DX = intArrayOf(0, 1, 0, -1); val DY = intArrayOf(-1, 0, 1, 0)
    val NAMES = listOf("Ember", "Lilac", "Mint", "Amber")
    private val CORNERS = listOf(COLS to -3, -1 to -3, -1 to ROWS + 2, COLS to ROWS + 2)
    val FRUIT_POINTS = listOf(100, 300, 500, 700, 1000, 2000, 3000, 5000)

    private val made = HashMap<Int, BooleanArray>()
    /** The walls of the maze made from [seed], true for a wall. The gate of the den counts as a wall. */
    fun walls(seed: Int): BooleanArray = made[seed] ?: build(seed).also { if (made.size > 40) made.clear(); made[seed] = it }

    fun inDen(x: Int, y: Int) = x in 5..9 && y in 8..10
    fun mazeSeed(s: MunchState) = if (s.endless) s.seed + s.maze * 977 else s.level * 7919 + 13
    /** How hard: 0 for the first level, a step more for each level or each maze of endless. */
    fun hard(level: Int, endless: Boolean, maze: Int) = if (endless) .6f + (maze - 1) * 1.1f else (level - 1).toFloat()
    fun playerSpeed(d: Float) = 5.3f + min(1.7f, d * .13f)
    fun ghostShare(d: Float) = min(.94f, .70f + d * .026f)
    fun blueTime(d: Float) = max(2f, 7.5f - d * .34f)
    fun chasing(phase: Float, d: Float): Boolean {
        val calm = max(3f, 7f - d * .3f); var t = phase
        for (span in floatArrayOf(calm, 20f, calm, 20f, calm * .7f)) { if (t < span) return span == 20f; t -= span }
        return true
    }
    fun stars(caught: Int) = if (caught == 0) 3 else if (caught <= 2) 2 else 1

    /** The dots of a fresh maze: '.' a dot, 'o' a berry, ' ' nothing. */
    fun dots(seed: Int): String {
        val w = walls(seed); val b = StringBuilder()
        for (y in 0 until ROWS) for (x in 0 until COLS) b.append(when {
            w[y * COLS + x] || inDen(x, y) -> ' '
            (x == 1 || x == COLS - 2) && (y == 3 || y == 17) -> 'o'
            y in 7..11 && x in 3..11 -> ' '
            y == TUNNEL && (x < 3 || x > COLS - 4) -> ' '
            x == START_X && y == START_Y -> ' '
            else -> '.'
        })
        return b.toString()
    }

    fun ghostsAtHome(d: Float): List<MunchGhost> {
        val k = max(.35f, 1f - d * .08f)
        return listOf(MunchGhost(MID.toFloat(), DOOR_Y.toFloat(), 3, ROAM, 0f), MunchGhost(MID.toFloat(), DEN_Y.toFloat(), 0, HOME, 1.5f * k),
            MunchGhost(MID - 1f, DEN_Y.toFloat(), 0, HOME, 6f * k), MunchGhost(MID + 1f, DEN_Y.toFloat(), 0, HOME, 11f * k))
    }

    fun new(level: Int, endless: Boolean, seed: Int): MunchState {
        val s = MunchState(level, endless, if (endless) seed else level, 1)
        return s.copy(dots = dots(mazeSeed(s)), ghosts = ghostsAtHome(hard(level, endless, 1)), pause = 0f)
    }

    // ---------- Making a maze ----------

    private fun build(seed: Int): BooleanArray {
        val w = BooleanArray(COLS * ROWS) { true }; val r = Random(seed * 7349L + 11)
        fun open(x: Int, y: Int) { w[y * COLS + x] = false; w[y * COLS + (COLS - 1 - x)] = false }
        fun wall(x: Int, y: Int) = x !in 0 until COLS || y !in 0 until ROWS || w[y * COLS + x]
        // Crossings sit on odd squares. The left half (and the middle column) is made, the right half mirrors it.
        val gone = setOf(2 * 10 + 4, 3 * 10 + 4)                 // the den covers these two
        val nodes = (0..3).flatMap { nx -> (0..9).map { ny -> nx * 10 + ny } }.filter { it !in gone }
        val boss = IntArray(40) { it }
        fun top(i: Int): Int { var k = i; while (boss[k] != k) { boss[k] = boss[boss[k]]; k = boss[k] }; return k }
        fun cx(n: Int) = 2 * (n / 10) + 1
        fun cy(n: Int) = 2 * (n % 10) + 1
        for (n in nodes) open(cx(n), cy(n))
        fun join(a: Int, b: Int) { open((cx(a) + cx(b)) / 2, (cy(a) + cy(b)) / 2); boss[top(a)] = top(b) }
        // The ring round the den and the way to the tunnel are always there.
        for ((a, b) in listOf(13 to 23, 23 to 33, 15 to 25, 25 to 35, 13 to 14, 14 to 15, 4 to 14)) join(a, b)
        val pairs = ArrayList<Pair<Int, Int>>()
        for (n in nodes) { val nx = n / 10; val ny = n % 10
            if (nx < 3 && (n + 10) !in gone) pairs += n to n + 10
            if (ny < 9 && (n + 1) !in gone) pairs += n to n + 1 }
        pairs.shuffle(r)
        for ((a, b) in pairs) if (top(a) != top(b)) join(a, b)
        // A few more loops, so there is always a way round.
        val closed = pairs.filter { (a, b) -> wall((cx(a) + cx(b)) / 2, (cy(a) + cy(b)) / 2) }.shuffled(r)
        for ((a, b) in closed.take(3 + r.nextInt(3))) join(a, b)
        open(0, TUNNEL)
        // No dead ends: a corner with one way out gets a second one.
        repeat(4) {
            for (y in 1 until ROWS step 2) for (x in 1 until COLS step 2) {
                if (wall(x, y) || inDen(x, y)) continue
                val ways = (0..3).count { d -> !wall(x + DX[d], y + DY[d]) }
                if (ways >= 2) continue
                val can = (0..3).filter { d -> val mx = x + DX[d]; val my = y + DY[d]; val fx = x + 2 * DX[d]; val fy = y + 2 * DY[d]
                    wall(mx, my) && fx in 1 until COLS - 1 && fy in 1 until ROWS - 1 && !inDen(mx, my) && !inDen(fx, fy) }
                if (can.isEmpty()) continue
                val lonely = can.filter { d -> val fx = x + 2 * DX[d]; val fy = y + 2 * DY[d]; (0..3).count { e -> !wall(fx + DX[e], fy + DY[e]) } <= 1 }
                val d = (lonely.ifEmpty { can })[r.nextInt(lonely.ifEmpty { can }.size)]; open(x + DX[d], y + DY[d])
            }
        }
        // A wall post standing alone looks like a dot: join it to the next post where that leaves no dead end.
        fun ways(x: Int, y: Int) = (0..3).count { d -> val nx = x + DX[d]; val ny = y + DY[d]; val xx = if (ny == TUNNEL) nx.mod(COLS) else nx; xx in 0 until COLS && ny in 0 until ROWS && !w[ny * COLS + xx] }
        fun joined(): Boolean {
            val seen = BooleanArray(w.size); val q = ArrayDeque<Int>(); q += START_Y * COLS + START_X; seen[q.first()] = true; var n = 1
            while (q.isNotEmpty()) { val c = q.removeFirst(); val x = c % COLS; val y = c / COLS
                for (d in 0..3) { val nx = x + DX[d]; val ny = y + DY[d]; val xx = if (ny == TUNNEL) nx.mod(COLS) else nx
                    if (xx in 0 until COLS && ny in 0 until ROWS && !w[ny * COLS + xx] && !seen[ny * COLS + xx]) { seen[ny * COLS + xx] = true; n++; q += ny * COLS + xx } } }
            return n == w.indices.count { !w[it] && !inDen(it % COLS, it / COLS) }
        }
        for (y in 2 until ROWS - 1 step 2) for (x in 2..MID step 2) {
            if (!w[y * COLS + x] || (0..3).any { d -> w[(y + DY[d]) * COLS + x + DX[d]] }) continue
            for (d in (0..3).shuffled(r)) { val ex = x + DX[d]; val ey = y + DY[d]; if (inDen(ex, ey) || inDen(x + 2 * DX[d], y + 2 * DY[d])) continue
                w[ey * COLS + ex] = true; w[ey * COLS + COLS - 1 - ex] = true
                var fine = true; for (yy in 1 until ROWS step 2) for (xx in 1 until COLS step 2) if (!w[yy * COLS + xx] && !inDen(xx, yy) && ways(xx, yy) < 2) fine = false
                if (fine && joined()) break
                w[ey * COLS + ex] = false; w[ey * COLS + COLS - 1 - ex] = false }
        }
        for (x in 6..8) w[DEN_Y * COLS + x] = false
        return w
    }
}

/** One thing that walks the corridors. [px], [py] are where it was a step ago, for smooth drawing. */
class MunchMover(var x: Float, var y: Float, var dir: Int, var mode: Int = Munch.ROAM, var wait: Float = 0f, var blue: Boolean = false) {
    var px = x; var py = y; var moving = true
    fun drawX(k: Float) = if (abs(x - px) > 2f) x else px + (x - px) * k
    fun drawY(k: Float) = py + (y - py) * k
}

class MunchRun(start: MunchState) {
    val level = start.level; val endless = start.endless; val seed = start.seed
    var maze = start.maze; private set
    var mazeSeed = Munch.mazeSeed(start); private set
    val walls get() = Munch.walls(mazeSeed)
    val dots = start.dots.toCharArray()
    val me = MunchMover(start.x, start.y, start.dir); var want = start.want; private set
    val ghosts = start.ghosts.map { MunchMover(it.x, it.y, it.dir, it.mode, it.wait, it.blue) }
    var scared = start.scared; private set
    var phase = start.phase; private set
    var score = start.score; private set
    var lives = start.lives; private set
    var caught = start.caught; private set
    var fruit = start.fruit; private set
    var fruits = start.fruits; private set
    var eaten = start.eaten; private set
    var chain = start.chain; private set
    var pause = start.pause; private set
    var dying = start.dying; private set
    var nextLife = start.nextLife; private set
    var time = start.time; private set
    var total = Munch.dots(mazeSeed).count { it != ' ' }; private set
    var left = dots.count { it != ' ' }; private set
    val events = ArrayList<MunchHappening>()
    var done = false; private set
    var over = false; private set
    private val rng = Random(seed * 31 + (time * 1000).toInt() + 7)
    val d get() = Munch.hard(level, endless, maze)
    val berries get() = dots.count { it == 'o' }

    fun wall(x: Int, y: Int): Boolean { val xx = if (y == Munch.TUNNEL) x.mod(Munch.COLS) else x; return xx !in 0 until Munch.COLS || y !in 0 until Munch.ROWS || walls[y * Munch.COLS + xx] }
    fun open(x: Int, y: Int, d: Int) = !wall(x + Munch.DX[d], y + Munch.DY[d])
    fun dotAt(x: Int, y: Int) = dots[y * Munch.COLS + x]

    /** A swipe or a key. Turning back happens at once; a turn waits for the next corner, and a turn just missed is forgiven. */
    fun steer(d: Int) {
        if (done || over) return
        want = d
        if (dying > 0f) return
        if (d == (me.dir + 2) % 4) { me.dir = d; me.moving = true; return }
        if (d == me.dir) return
        val horiz = me.dir == 1 || me.dir == 3; val a = if (horiz) me.x else me.y; val s = if (me.dir == 1 || me.dir == 2) 1 else -1
        val behind = if (s > 0) floor(a) else ceil(a)
        if (abs(a - behind) < .32f) { val cx = if (horiz) behind.toInt() else round(me.x).toInt(); val cy = if (horiz) round(me.y).toInt() else behind.toInt()
            val wx = if (cy == Munch.TUNNEL) cx.mod(Munch.COLS) else cx
            if (wx in 0 until Munch.COLS && open(wx, cy, d)) { me.x = wx.toFloat(); me.y = cy.toFloat(); me.px = me.x; me.py = me.y; me.dir = d; me.moving = true; events += MunchHappening(MunchEvent.TURN) } }
    }

    fun step(dt: Float) {
        if (done || over) return
        me.px = me.x; me.py = me.y; for (g in ghosts) { g.px = g.x; g.py = g.y }
        time += dt
        if (dying > 0f) { dying -= dt; if (dying <= 0f) { dying = 0f; if (endless && lives <= 0) { over = true; events += MunchHappening(MunchEvent.OVER, count = score) } else { restart(); pause = 1.3f; events += MunchHappening(MunchEvent.READY) } }; return }
        if (pause > 0f) { pause = max(0f, pause - dt); return }
        if (fruit > 0f) fruit = max(0f, fruit - dt)
        val dd = d
        if (scared > 0f) { scared -= dt; if (scared <= 0f) { scared = 0f; chain = 0; for (g in ghosts) g.blue = false; events += MunchHappening(MunchEvent.CALM) } }
        else { val was = Munch.chasing(phase, dd); phase += dt; if (Munch.chasing(phase, dd) != was) for (g in ghosts) if (g.mode == Munch.ROAM) g.dir = (g.dir + 2) % 4 }
        // The muncher.
        advance(me, Munch.playerSpeed(dd) * dt) { x, y -> if (open(x, y, want)) want else if (open(x, y, me.dir)) me.dir else -1 }
        eat()
        if (done || pause > 0f) return
        // The puffs.
        val share = Munch.ghostShare(dd); val base = Munch.playerSpeed(dd) * share
        for ((i, g) in ghosts.withIndex()) when (g.mode) {
            Munch.HOME -> { g.wait -= dt; if (g.wait <= 0f) g.mode = Munch.LEAVE }
            Munch.LEAVE -> { val v = 3f * dt
                if (abs(g.x - Munch.MID) > 1e-3f) g.x += (Munch.MID - g.x).coerceIn(-v, v)
                else { g.x = Munch.MID.toFloat(); g.y = max(Munch.DOOR_Y.toFloat(), g.y - v); if (g.y <= Munch.DOOR_Y + 1e-3f) { g.y = Munch.DOOR_Y.toFloat(); g.mode = Munch.ROAM; g.dir = if (i % 2 == 0) 3 else 1 } } }
            Munch.ENTER -> { g.y = min(Munch.DEN_Y.toFloat(), g.y + 6f * dt); if (g.y >= Munch.DEN_Y - 1e-3f) { g.mode = Munch.LEAVE; g.blue = false } }
            Munch.EYES -> advance(g, 13f * dt) { x, y -> if (x == Munch.MID && y == Munch.DOOR_Y) { g.mode = Munch.ENTER; -1 } else pick(g, x, y, Munch.MID, Munch.DOOR_Y) }
            else -> { val inTunnel = round(g.y).toInt() == Munch.TUNNEL && (g.x < 2.5f || g.x > Munch.COLS - 3.5f)
                val v = base * (if (g.blue) .55f else 1f) * (if (inTunnel) .5f else 1f)
                advance(g, v * dt) { x, y -> if (g.blue) wander(g, x, y) else { val (tx, ty) = target(i, g); pick(g, x, y, tx, ty) } } }
        }
        meet()
    }

    /** Where puff [i] is heading when it is not blue. */
    fun target(i: Int, g: MunchMover): Pair<Int, Int> {
        if (!Munch.chasing(phase, d)) return listOf(Munch.COLS to -3, -1 to -3, -1 to Munch.ROWS + 2, Munch.COLS to Munch.ROWS + 2)[i]
        val px = round(me.x).toInt(); val py = round(me.y).toInt(); val dx = Munch.DX[me.dir]; val dy = Munch.DY[me.dir]
        return when (i) {
            0 -> px to py
            1 -> px + 4 * dx to py + 4 * dy
            2 -> if (abs(g.x - me.x) + abs(g.y - me.y) > 7f) px to py else -1 to Munch.ROWS + 2
            else -> { var best: Pair<Int, Int>? = null; var far = 1e9f
                for (y in 0 until Munch.ROWS) for (x in 0 until Munch.COLS) if (dots[y * Munch.COLS + x] == 'o') { val q = abs(x - me.x) + abs(y - me.y); if (q < far) { far = q; best = x to y } }
                best ?: (px - 3 * dx to py - 3 * dy) }
        }
    }

    /** The way out of a corner that gets closest to the target, never straight back. */
    private fun pick(g: MunchMover, x: Int, y: Int, tx: Int, ty: Int): Int {
        val back = (g.dir + 2) % 4; var best = -1; var bestD = Int.MAX_VALUE
        for (d in intArrayOf(0, 3, 2, 1)) { if (d == back || !open(x, y, d)) continue
            val nx = x + Munch.DX[d]; val ny = y + Munch.DY[d]; val q = (nx - tx) * (nx - tx) + (ny - ty) * (ny - ty); if (q < bestD) { bestD = q; best = d } }
        return if (best >= 0) best else if (open(x, y, back)) back else -1
    }

    private fun wander(g: MunchMover, x: Int, y: Int): Int {
        val back = (g.dir + 2) % 4; val ways = (0..3).filter { it != back && open(x, y, it) }
        return if (ways.isNotEmpty()) ways[rng.nextInt(ways.size)] else if (open(x, y, back)) back else -1
    }

    private fun advance(m: MunchMover, dist: Float, choose: (Int, Int) -> Int) {
        var left = dist; var guard = 0
        while (left > 1e-6f && guard++ < 8) {
            val cx = round(m.x).toInt(); val cy = round(m.y).toInt()
            if (abs(m.x - cx) < 1e-3f && abs(m.y - cy) < 1e-3f) {
                val wx = if (cy == Munch.TUNNEL) cx.mod(Munch.COLS) else cx
                if (wx != cx) m.px += wx - cx
                m.x = wx.toFloat(); m.y = cy.toFloat()
                val d = choose(wx, cy); if (d < 0) { m.moving = false; return }
                m.dir = d; m.moving = true
            }
            val horiz = m.dir == 1 || m.dir == 3; val a = if (horiz) m.x else m.y; val s = if (m.dir == 1 || m.dir == 2) 1 else -1
            val to = if (s > 0) floor(a + 1e-3f) + 1 else ceil(a - 1e-3f) - 1; val gap = abs(to - a)
            if (left >= gap) { if (horiz) m.x = to else m.y = to; left -= gap } else { if (horiz) m.x += s * left else m.y += s * left; left = 0f }
        }
    }

    private fun eat() {
        val cx = round(me.x).toInt().mod(Munch.COLS); val cy = round(me.y).toInt(); if (cy !in 0 until Munch.ROWS) return
        val i = cy * Munch.COLS + cx
        when (dots[i]) {
            '.' -> { dots[i] = ' '; left--; eaten++; add(10); events += MunchHappening(MunchEvent.DOT, cx.toFloat(), cy.toFloat(), eaten) }
            'o' -> { dots[i] = ' '; left--; eaten++; add(50); scared = Munch.blueTime(d); chain = 0
                for (g in ghosts) if (g.mode != Munch.EYES && g.mode != Munch.ENTER) { g.blue = true; if (g.mode == Munch.ROAM) g.dir = (g.dir + 2) % 4 }
                events += MunchHappening(MunchEvent.BERRY, cx.toFloat(), cy.toFloat()) }
        }
        val gone = total - left
        if (fruits < 2 && gone >= (if (fruits == 0) total * .35f else total * .7f)) { fruits++; fruit = 9.5f; events += MunchHappening(MunchEvent.FRUIT_SHOW, Munch.FRUIT_X.toFloat(), Munch.FRUIT_Y.toFloat()) }
        if (fruit > 0f && abs(me.x - Munch.FRUIT_X) < .55f && abs(me.y - Munch.FRUIT_Y) < .55f) { fruit = 0f; val p = fruitPoints; add(p); events += MunchHappening(MunchEvent.FRUIT, Munch.FRUIT_X.toFloat(), Munch.FRUIT_Y.toFloat(), p) }
        if (left <= 0) {
            if (endless) { maze++; mazeSeed = Munch.mazeSeed(toState()); Munch.dots(mazeSeed).toCharArray().copyInto(dots); total = dots.count { it != ' ' }; left = total; fruits = 0; fruit = 0f; eaten = 0; restart(); pause = 2.2f; events += MunchHappening(MunchEvent.MAZE, count = maze) }
            else { done = true; events += MunchHappening(MunchEvent.CLEAR, count = score) }
        }
    }

    val fruitPoints get() = Munch.FRUIT_POINTS[min(Munch.FRUIT_POINTS.lastIndex, (if (endless) maze else level) - 1)]
    /** Which fruit this maze has, 0..7. */
    val fruitKind get() = ((if (endless) maze else level) - 1) % 8

    private fun add(p: Int) { score += p; if (endless && score >= nextLife) { lives++; nextLife += 15_000; events += MunchHappening(MunchEvent.LIFE, count = lives) } }

    private fun meet() {
        for (g in ghosts) {
            if (g.mode != Munch.ROAM) continue
            var dx = abs(g.x - me.x); dx = min(dx, Munch.COLS - dx)
            if (dx + abs(g.y - me.y) > .7f) continue
            if (g.blue) { chain++; val p = 100 shl chain; add(p); g.blue = false; g.mode = Munch.EYES; pause = .45f; events += MunchHappening(MunchEvent.GHOST, g.x, g.y, p) }
            else { dying = 1.4f; if (endless) lives-- else caught++; scared = 0f; for (q in ghosts) q.blue = false; events += MunchHappening(MunchEvent.CAUGHT, me.x, me.y); return }
        }
    }

    private fun restart() {
        me.x = Munch.START_X.toFloat(); me.y = Munch.START_Y.toFloat(); me.px = me.x; me.py = me.y; me.dir = 3; me.moving = true; want = 3
        val fresh = Munch.ghostsAtHome(d); for ((g, f) in ghosts.zip(fresh)) { g.x = f.x; g.y = f.y; g.px = f.x; g.py = f.y; g.dir = f.dir; g.mode = f.mode; g.wait = f.wait; g.blue = false }
        scared = 0f; chain = 0; phase = 0f
    }

    fun toState() = MunchState(level, endless, seed, maze, dots.concatToString(), me.x, me.y, me.dir, want, ghosts.map { MunchGhost(it.x, it.y, it.dir, it.mode, it.wait, it.blue) },
        scared, phase, score, lives, caught, fruit, fruits, eaten, chain, pause, dying, nextLife, time)
}
