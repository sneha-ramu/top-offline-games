package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/*
 * Light Racers. Two to four racers ride a square grid of [Light.N] x [Light.N] cells, leaving a wall of light behind
 * them. They only go straight or turn a right angle. Riding into any wall or light trail puts a racer out and its trail
 * fades away. The last racer riding wins the round; first to [Light.WINS] rounds wins. Each racer has a few boosts
 * that make it go faster for a moment. Any turn is allowed at any time, even one into a wall.
 */

@Serializable
data class LightState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seats: Int = 2, val people: Int = 2,
    val points: List<Int> = listOf(0, 0, 0, 0), val round: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1
) {
    /** -1 while nobody has [Light.WINS] rounds, else the seat that does. */
    val winner: Int get() = points.indexOfFirst { it >= Light.WINS }
}

enum class LightEvent { TURN, BOOST, CRASH, WIN, DRAW }

object Light {
    const val N = 44
    const val WINS = 3
    /** Cells a second, and with a boost on. */
    const val SPEED = 11f
    const val FAST = 19f
    const val BOOST_TIME = 1.1f
    const val BOOSTS = 3
    const val DT = 1f / 120f
    /** A round never lasts longer than this: then it is a draw. */
    const val LONGEST = 150f
    /** Directions: 0 up, 1 right, 2 down, 3 left. */
    val DX = intArrayOf(0, 1, 0, -1); val DY = intArrayOf(-1, 0, 1, 0)
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)

    /** Starting places: seat 0 bottom left going up, 1 top right going down, 2 bottom right going up, 3 top left going down. */
    fun start(i: Int, n: Int): Triple<Int, Int, Int> = when {
        n == 2 -> if (i == 0) Triple(N / 2 - 1, N - 6, 0) else Triple(N / 2, 5, 2)
        else -> listOf(Triple(N / 4, N - 6, 0), Triple(N - 1 - N / 4, 5, 2), Triple(N - 1 - N / 4, N - 6, 0), Triple(N / 4, 5, 2))[i]
    }
    fun point(s: LightState, by: Int) = s.copy(points = s.points.mapIndexed { i, p -> if (i == by) p + 1 else p }, round = s.round + 1)
    fun draw(s: LightState) = s.copy(round = s.round + 1)
    fun next(s: LightState) = s.copy(points = List(4) { 0 }, round = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner > 0) 1 else 0, seed = s.seed + 1)
    fun stars(s: LightState): Int { val best = (1 until s.seats).maxOf { s.points[it] }; return if (best == 0) 3 else if (best == 1) 2 else 1 }
}

class LightRacer(var x: Int, var y: Int, var dir: Int, val seat: Int) {
    var alive = true; var go = 0f; var boost = 0f; var boosts = Light.BOOSTS; var outAt = 0f
    /** Turns waiting for the next cell: -1 left, +1 right. Two may wait, so a quick U-turn works. */
    val turns = ArrayDeque<Int>()
    /** Where the racer was a cell ago, for drawing it smoothly between cells. */
    var px = x; var py = y
    val speed get() = if (boost > 0f) Light.FAST else Light.SPEED
}

/** One round on the grid. */
class LightArena(val n: Int, seed: Int) {
    /** Who lit each cell: -1 dark. */
    val grid = IntArray(Light.N * Light.N) { -1 }
    /** When each cell was lit, for the picture. */
    val litAt = FloatArray(Light.N * Light.N)
    /** The order each rider lit its cells in, so the picture joins a trail only along the way it was ridden. */
    val order = IntArray(Light.N * Light.N); private val laid = IntArray(n)
    val racers = List(n) { i -> val (x, y, d) = Light.start(i, n); LightRacer(x, y, d, i) }
    var time = 0f; var winner = -2
    /** Fading trails of racers that are out: seat and when. */
    val fading = ArrayList<Pair<Int, Float>>()
    init { for (r in racers) { grid[r.y * Light.N + r.x] = r.seat } }
    val alive get() = racers.count { it.alive }

    fun free(x: Int, y: Int) = x in 0 until Light.N && y in 0 until Light.N && grid[y * Light.N + x] < 0

    /** Turn [seat] left (-1) or right (+1) at its next cell. */
    fun turn(seat: Int, way: Int) { val r = racers[seat]; if (r.alive && r.turns.size < 2) r.turns.addLast(way) }
    /** Point [seat] in a direction on the screen: a quarter turn if it is to the side, two if it is behind. */
    fun head(seat: Int, dir: Int) {
        val r = racers[seat]; if (!r.alive) return
        val now = r.turns.fold(r.dir) { d, w -> (d + w + 4) % 4 }; val diff = (dir - now + 4) % 4
        when (diff) { 1 -> turn(seat, 1); 3 -> turn(seat, -1); 2 -> { turn(seat, 1); turn(seat, 1) } }
    }
    fun boost(seat: Int, on: (LightEvent, Int) -> Unit = { _, _ -> }) { val r = racers[seat]; if (r.alive && r.boosts > 0 && r.boost <= 0f) { r.boosts--; r.boost = Light.BOOST_TIME; on(LightEvent.BOOST, seat) } }

    fun step(dt: Float, on: (LightEvent, Int) -> Unit = { _, _ -> }) {
        if (winner != -2) return
        time += dt
        // Everyone that reaches a new cell this moment moves together, so a head-on meeting is fair.
        val moving = ArrayList<LightRacer>()
        for (r in racers) if (r.alive) { r.boost = maxOf(0f, r.boost - dt); r.go += r.speed * dt; if (r.go >= 1f) { r.go -= 1f; moving += r } }
        val targets = HashMap<Int, MutableList<LightRacer>>()
        for (r in moving) {
            if (r.turns.isNotEmpty()) { r.dir = (r.dir + r.turns.removeFirst() + 4) % 4; on(LightEvent.TURN, r.seat) }
            r.px = r.x; r.py = r.y; r.x += Light.DX[r.dir]; r.y += Light.DY[r.dir]
            targets.getOrPut(r.y * Light.N + r.x) { ArrayList() } += r
        }
        val crashed = ArrayList<LightRacer>()
        for ((cell, rs) in targets) { val r0 = rs[0]
            if (rs.size > 1 || !free(r0.x, r0.y)) crashed += rs else { grid[cell] = r0.seat; litAt[cell] = time; order[cell] = ++laid[r0.seat] } }
        for (r in crashed) { r.alive = false; r.outAt = time; fading += r.seat to time; on(LightEvent.CRASH, r.seat) }
        // A fallen racer's trail goes dark after a moment, opening the ground again.
        for ((seat, at) in fading.toList()) if (time - at > .7f) { for (i in grid.indices) if (grid[i] == seat) grid[i] = -1; fading.remove(seat to at) }
        when {
            alive == 1 && n > 1 -> { winner = racers.first { it.alive }.seat; on(LightEvent.WIN, winner) }
            alive == 0 -> { winner = -1; on(LightEvent.DRAW, -1) }
            time > Light.LONGEST -> { winner = -1; on(LightEvent.DRAW, -1) }
        }
    }

    /** How many free cells can be reached from (x, y), counting up to [most]. */
    fun room(x: Int, y: Int, most: Int, blocked: Set<Int> = emptySet()): Int {
        if (!free(x, y)) return 0
        val seen = BooleanArray(grid.size); val q = IntArray(grid.size); var h = 0; var t = 0; q[t++] = y * Light.N + x; seen[y * Light.N + x] = true
        while (h < t && t < most) { val c = q[h++]; val cx = c % Light.N; val cy = c / Light.N
            for (d in 0..3) { val nx = cx + Light.DX[d]; val ny = cy + Light.DY[d]; if (!free(nx, ny)) continue; val j = ny * Light.N + nx; if (seen[j] || j in blocked) continue; seen[j] = true; q[t++] = j } }
        return t
    }
}

/** A computer racer. It looks at which way leaves it the most room; a wiser one looks further, turns in time more often and tries to cut others off. */
class LightBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var wait = 0f; private var lastCell = -1
    fun drive(a: LightArena, dt: Float) {
        val r = a.racers[me]; if (!r.alive || a.winner != -2) return
        val cell = r.y * Light.N + r.x; if (cell == lastCell || r.turns.isNotEmpty()) return
        wait -= dt; if (wait > 0f) return
        lastCell = cell
        // A slow driver sometimes does not notice in time.
        if (rng.nextFloat() > .62f + .36f * k) { wait = .04f + rng.nextFloat() * .14f * (1f - k); lastCell = -1; return }
        val most = (40 + 180 * k).toInt()
        val heads = a.racers.filter { it.seat != me && it.alive }.flatMap { o -> (0..3).map { d -> (o.y + Light.DY[d]) * Light.N + (o.x + Light.DX[d]) } }.toSet()
        var best = 0; var bestScore = -1e9f
        for (way in listOf(0, -1, 1)) {
            val d = (r.dir + way + 4) % 4; val nx = r.x + Light.DX[d]; val ny = r.y + Light.DY[d]
            var score = a.room(nx, ny, most).toFloat()
            if (score > 0f && (ny * Light.N + nx) in heads && k > .3f) score -= 30f
            // A sly racer heads towards rivals to cut across them.
            if (k > .4f) a.racers.filter { it.seat != me && it.alive }.minByOrNull { abs(it.x - nx) + abs(it.y - ny) }?.let { o -> score -= (abs(o.x + Light.DX[o.dir] * 4 - nx) + abs(o.y + Light.DY[o.dir] * 4 - ny)) * .4f * k }
            score += if (way == 0) 2f else 0f
            score += rng.nextFloat() * (1f - k) * 14f
            if (score > bestScore) { bestScore = score; best = way }
        }
        if (best != 0) a.turn(me, best)
        if (r.boosts > 0 && k > .2f && rng.nextFloat() < .004f * k * 60f * dt && a.room(r.x + Light.DX[r.dir], r.y + Light.DY[r.dir], 60) >= 60) a.boost(me)
    }
    companion object {
        /** With three computer riders at once each is a little gentler, so a full grid stays winnable. */
        fun mix(level: Int, header: Int, riders: Int = 2) = ((Light.skill(level) + (header - 1) * .12f) * (if (riders > 2) .72f else 1f)).coerceIn(0f, 1f) }
}
