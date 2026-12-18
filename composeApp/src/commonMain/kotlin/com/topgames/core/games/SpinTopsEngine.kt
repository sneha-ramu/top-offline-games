package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Spin Tops. Two spinning tops in a round bowl, seen from above. At "Let it rip!" each player's top is launched from
 * their side, pulled back like a catapult: the harder the pull, the faster it goes and the faster it spins. The bowl
 * slopes down to the middle, so tops keep meeting. Each clash costs spin; a top that runs out of spin falls over, and one
 * hit hard over the rim is out. While they spin each player may nudge their top with a flick. Three designs:
 * Striker (light, hits hard), Guard (heavy, hard to move) and Stayer (spins longest). First to [SpinTops.WINS] rounds.
 */

@Serializable
data class SpinState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    /** Each side's top: 0 Striker, 1 Guard, 2 Stayer. */
    val design: List<Int> = listOf(0, 1), val points: List<Int> = listOf(0, 0), val round: Int = 0,
    val won: Int = 0, val lost: Int = 0, val seed: Int = 1
) { val winner: Int get() = points.indexOfFirst { it >= SpinTops.WINS } }

enum class SpinEvent { LAUNCH, CLASH, RIM, NUDGE, WOBBLE, TOPPLE, FLY_OUT }

class SpinDesign(val name: String, val mass: Float, val radius: Float, val drain: Float, val hit: Float, val guard: Float)

object SpinTops {
    const val WINS = 2
    const val BOWL = 5f
    const val DT = 1f / 120f
    /** After this long the top with more spin left takes the round. */
    const val LONGEST = 45f
    const val NUDGE_WAIT = .8f
    val designs = listOf(
        SpinDesign("Striker", 1.0f, .76f, .040f, 1.45f, .85f),
        SpinDesign("Guard", 1.75f, .86f, .036f, .85f, 1.45f),
        SpinDesign("Stayer", 1.15f, .7f, .024f, .8f, 1.0f))
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    /** Where each side launches from: side 0 at the bottom, side 1 at the top. */
    fun home(side: Int) = if (side == 0) 0f to BOWL * .78f else 0f to -BOWL * .78f
    fun point(s: SpinState, by: Int) = s.copy(points = s.points.mapIndexed { i, p -> if (i == by) p + 1 else p }, round = s.round + 1)
    fun draw(s: SpinState) = s.copy(round = s.round + 1)
    fun next(s: SpinState) = s.copy(points = listOf(0, 0), round = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0, seed = s.seed + 1)
    fun stars(s: SpinState) = if (s.points[1] == 0) 3 else 2
}

class SpinTop(var x: Float, var y: Float, val seat: Int, val design: SpinDesign) {
    var vx = 0f; var vy = 0f; var spin = 0f; var turn = 0f; var out = false; var outAt = 0f; var flying = false; var fx = 0f; var fy = 0f
    var launched = false; var nudgeWait = 0f; var jolt = 0f; var wobbled = false
    val r get() = design.radius
}

/** One round in the bowl. */
class SpinBowl(val d0: Int, val d1: Int, seed: Int) {
    val tops = listOf(SpinTops.home(0).let { SpinTop(it.first, it.second, 0, SpinTops.designs[d0]) }, SpinTops.home(1).let { SpinTop(it.first, it.second, 1, SpinTops.designs[d1]) })
    var time = 0f; var winner = -2; private val rng = Random(seed); var running = false

    /** Launch a top: [dx], [dy] the way it goes, [power] 0..1 how hard it was pulled. A weak pull still launches it. */
    fun launch(seat: Int, dx: Float, dy: Float, power: Float, on: (SpinEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        val t = tops[seat]; if (t.launched) return
        val p = power.coerceIn(0f, 1f); val l = max(1e-3f, hypot(dx, dy)); val v = 2.2f + 4.6f * p
        t.vx = dx / l * v; t.vy = dy / l * v; t.spin = .55f + .45f * p; t.launched = true; on(SpinEvent.LAUNCH, seat, p)
        if (tops.all { it.launched }) running = true
    }

    /** A flick on a spinning top: a small push that costs a little spin. Allowed whenever it has rested since the last. [power] 0..1: a longer flick pushes harder. */
    fun nudge(seat: Int, dx: Float, dy: Float, power: Float = .625f, on: (SpinEvent, Int, Float) -> Unit = { _, _, _ -> }): Boolean {
        val t = tops[seat]; if (!running || t.out || t.nudgeWait > 0f) return false
        val l = max(1e-3f, hypot(dx, dy)); val k = (1.6f + 1.6f * power.coerceIn(0f, 1f)) / t.design.mass
        t.vx += dx / l * k; t.vy += dy / l * k; t.spin = max(0f, t.spin - .025f); t.nudgeWait = SpinTops.NUDGE_WAIT; on(SpinEvent.NUDGE, seat, 1f); return true
    }

    fun step(dt: Float, on: (SpinEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (!running || winner != -2) { for (t in tops) if (t.out && t.flying) { t.fx += t.vx * dt; t.fy += t.vy * dt }; return }
        time += dt
        for (t in tops) {
            if (t.out) { if (t.flying) { t.fx += t.vx * dt; t.fy += t.vy * dt }; continue }
            t.nudgeWait = max(0f, t.nudgeWait - dt); t.jolt = max(0f, t.jolt - dt * 3f)
            // The bowl slopes to the middle; a spinning top curves a little as it slides; the floor slows it.
            t.vx += -t.x * 1.5f * dt; t.vy += -t.y * 1.5f * dt
            val curl = .35f * t.spin; val vx = t.vx; t.vx += -t.vy * curl * dt; t.vy += vx * curl * dt
            val drag = 1f - (.22f + (1f - t.spin) * .25f) * dt; t.vx *= drag; t.vy *= drag
            t.x += t.vx * dt; t.y += t.vy * dt
            // Spin runs down, faster when sliding fast; the top rocks when low and falls at nothing.
            t.spin -= (t.design.drain + hypot(t.vx, t.vy) * .002f) * dt; t.turn += (6f + 30f * t.spin) * dt
            if (t.spin < .15f && !t.wobbled) { t.wobbled = true; on(SpinEvent.WOBBLE, t.seat, t.spin) }
            if (t.spin <= 0f) { t.spin = 0f; t.out = true; t.outAt = time; on(SpinEvent.TOPPLE, t.seat, 0f) }
            // The rim: a hard enough hit outwards sends a top over it; anything slower bounces back.
            val d = hypot(t.x, t.y); val edge = SpinTops.BOWL - t.r
            if (!t.out && d > edge) { val nx = t.x / d; val ny = t.y / d; val outV = t.vx * nx + t.vy * ny
                if (outV > 4.6f) { t.out = true; t.flying = true; t.outAt = time; t.fx = t.x; t.fy = t.y; on(SpinEvent.FLY_OUT, t.seat, outV) }
                else { t.x = nx * edge; t.y = ny * edge; if (outV > 0f) { t.vx -= 1.6f * outV * nx; t.vy -= 1.6f * outV * ny; t.spin -= outV * .006f; if (outV > 1f) on(SpinEvent.RIM, t.seat, outV) } } }
        }
        // Clash.
        val a = tops[0]; val b = tops[1]
        if (!a.out && !b.out) {
            val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val touch = a.r + b.r
            if (d < touch && d > 1e-4f) {
                val nx = dx / d; val ny = dy / d; val over = touch - d; val ma = a.design.mass; val mb = b.design.mass
                a.x -= nx * over * mb / (ma + mb); a.y -= ny * over * mb / (ma + mb); b.x += nx * over * ma / (ma + mb); b.y += ny * over * ma / (ma + mb)
                val rel = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny
                if (rel > 0f) {
                    // Spinning tops spring apart harder than plain balls: their spin adds to the push.
                    val j = (1.8f * rel + 1.6f * (a.spin + b.spin)) / (1f / ma + 1f / mb)
                    a.vx -= j / ma * nx; a.vy -= j / ma * ny; b.vx += j / mb * nx; b.vy += j / mb * ny
                    val hurt = .012f + rel * .02f
                    a.spin -= hurt * b.design.hit / a.design.guard; b.spin -= hurt * a.design.hit / b.design.guard
                    a.jolt = min(1f, rel * .3f + .3f); b.jolt = a.jolt
                    on(SpinEvent.CLASH, -1, rel)
                }
            }
        }
        val out = tops.count { it.out }
        if (out == 2) winner = if (a.outAt == b.outAt) -1 else if (a.outAt > b.outAt) 0 else 1
        else if (out == 1) winner = tops.first { !it.out }.seat
        else if (time > SpinTops.LONGEST) winner = if (kotlin.math.abs(a.spin - b.spin) < .01f) -1 else if (a.spin > b.spin) 0 else 1
    }
}

/** The computer's spinner: launches at the middle, then nudges into the other top when it is strong and away when it is weak. Wiser ones aim better and time their nudges. */
class SpinBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var wait = 1f
    /** The design it picks against the person's: a wise one picks what beats it. */
    fun pick(theirs: Int): Int = if (rng.nextFloat() < .3f + .6f * k) (theirs + 2) % 3 else rng.nextInt(3)
    fun launch(b: SpinBowl) {
        val t = b.tops[me]; val aim = (rng.nextFloat() - .5f) * (1.6f - 1.2f * k)
        val dx = -t.x + aim * 3f; val dy = -t.y; b.launch(me, dx, dy, (.3f + .68f * k + (rng.nextFloat() - .5f) * .3f).coerceIn(.2f, 1f))
    }
    fun think(b: SpinBowl, dt: Float) {
        wait -= dt; if (wait > 0f) return
        wait = SpinTops.NUDGE_WAIT + (2.2f - 1.9f * k) * (.6f + rng.nextFloat() * .8f)
        val t = b.tops[me]; val o = b.tops[1 - me]; if (t.out || o.out) return
        if (rng.nextFloat() > .2f + .75f * k) return
        val strong = t.spin > o.spin - .05f || t.design.hit > o.design.hit
        // Aim to push the other top out towards the rim: come at it from the middle's side.
        var dx = o.x - t.x; var dy = o.y - t.y
        if (strong) { val od = max(.01f, hypot(o.x, o.y)); dx += o.x / od * 1.2f * k; dy += o.y / od * 1.2f * k } else { dx = -t.x - dx * .3f; dy = -t.y - dy * .3f }
        val err = (1f - k) * 1.6f * (rng.nextFloat() - .5f); val c = kotlin.math.cos(err); val s = kotlin.math.sin(err)
        b.nudge(me, dx * c - dy * s, dx * s + dy * c)
    }
    companion object { fun mix(level: Int, header: Int) = (SpinTops.skill(level) + (header - 1) * .12f).coerceIn(0f, 1f) }
}
