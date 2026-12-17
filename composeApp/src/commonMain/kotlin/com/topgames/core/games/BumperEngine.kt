package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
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
 * Bumper cars on a round floating rink. Two to four cars; x right, y down the screen, metres, the middle at (0, 0).
 * Each driver pushes a stick: the car speeds the way the stick points. Cars bounce off each other on rubber bumpers.
 * A car whose middle goes past the rim drops into the water and is out of the round. The last car left wins the round;
 * after [Bumper.SHRINK_AT] seconds the ring of lights goes out bulb by bulb and the rink shrinks, so every round ends.
 * First to [Bumper.WINS] rounds wins the match. A round in progress is not saved: after a break it starts again.
 */

@Serializable
data class BumperState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val cars: Int = 4, val people: Int = 2,
    val points: List<Int> = listOf(0, 0, 0, 0), val round: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1
) {
    /** The car that has won the match, or -1. */
    val winner: Int get() = (0 until cars).firstOrNull { points[it] >= Bumper.WINS } ?: -1
}

enum class BumperPower { TURBO, HEAVY, SPRING }
enum class BumperEvent { BUMP, WALLOP, PICK, TEETER, FALL, SHRINK }

object Bumper {
    const val WINS = 3
    const val RINK = 5f
    const val CAR = .7f
    const val DT = 1f / 120f
    const val SHRINK_AT = 22f
    const val SMALLEST = 2.4f
    const val TOP = 4.6f
    /** How wise the computer drivers are, 0..about .6: it rises slowly, so many levels stay winnable. */
    fun skill(level: Int) = .12f + .42f * (1f - exp(-(level - 1) / 10f))
    fun point(s: BumperState, by: Int) = s.copy(points = s.points.mapIndexed { i, p -> if (i == by) p + 1 else p }, round = s.round + 1)
    fun draw(s: BumperState) = s.copy(round = s.round + 1)
    fun next(s: BumperState) = s.copy(points = List(4) { 0 }, round = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner > 0) 1 else 0, seed = s.seed + 1)
    fun stars(s: BumperState): Int { val best = (1 until s.cars).maxOf { s.points[it] }; return if (best == 0) 3 else if (best == 1) 2 else 1 }
    /** Where each car starts: round the rim, facing the middle. Car 0 lower left, 1 upper right, 2 lower right, 3 upper left. */
    fun start(i: Int, n: Int): Pair<Float, Float> {
        val a = when (n) { 2 -> listOf(.75f, -.25f); 3 -> listOf(.75f, -.25f, .25f + .5f / 3f); else -> listOf(.75f, -.25f, .25f, 1.25f) }[i] * PI.toFloat()
        val d = RINK * .62f; return cos(a) * d to sin(a) * d
    }
}

class BumperCar(var x: Float, var y: Float, val seat: Int) {
    var vx = 0f; var vy = 0f; var px = x; var py = y
    /** Which way the car points, radians, and how fast it turns towards where it goes. */
    var face = atan2(-y, -x)
    /** The stick: where the driver wants to go, length 0..1. */
    var sx = 0f; var sy = 0f
    var out = false; var outAt = 0f; var fallX = 0f; var fallY = 0f
    var turbo = 0f; var heavy = 0f; var spring = 0f
    /** For the picture: how hard it was just hit, and how near the rim it rocks. */
    var jolt = 0f; var teeter = 0f; var lastHitBy = -1; var lastHitAt = -9f
    val mass get() = if (heavy > 0f) 2.4f else 1f
    val speed get() = hypot(vx, vy)
}

class BumperToken(val x: Float, val y: Float, val kind: BumperPower) { var age = 0f; var taken = false }

/** Everything on the rink for one round. [n] cars; [seed] decides where power-ups appear. */
class BumperRink(val n: Int, seed: Int) {
    val cars = List(n) { i -> val (x, y) = Bumper.start(i, n); BumperCar(x, y, i) }
    val tokens = ArrayList<BumperToken>()
    var time = 0f; var rim = Bumper.RINK; var winner = -2
    private val rng = Random(seed); private var nextToken = 3.5f; private val wasTeeter = BooleanArray(n); private var shrinking = false
    val alive get() = cars.count { !it.out }
    /** 0..1: how many bulbs of the ring are dark. */
    val dark get() = ((Bumper.RINK - rim) / (Bumper.RINK - Bumper.SMALLEST)).coerceIn(0f, 1f)

    fun step(dt: Float, on: (BumperEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt
        if (time > Bumper.SHRINK_AT && rim > Bumper.SMALLEST) { if (!shrinking) { shrinking = true; on(BumperEvent.SHRINK, -1, 0f) }; rim = max(Bumper.SMALLEST, rim - .085f * dt) }
        for (c in cars) {
            c.px = c.x; c.py = c.y; c.jolt = max(0f, c.jolt - dt * 3f); c.turbo = max(0f, c.turbo - dt); c.heavy = max(0f, c.heavy - dt); c.spring = max(0f, c.spring - dt)
            if (c.out) { c.x += c.vx * dt * .5f; c.y += c.vy * dt * .5f; continue }
            val sl = hypot(c.sx, c.sy).coerceAtMost(1f)
            val push = (if (c.turbo > 0f) 13f else 8.5f) / sqrt(c.mass)
            if (sl > .05f) { val k = sl / max(1e-4f, hypot(c.sx, c.sy)); c.vx += c.sx * k * push * dt; c.vy += c.sy * k * push * dt }
            val top = if (c.turbo > 0f) Bumper.TOP * 1.45f else Bumper.TOP; val sp = c.speed
            if (sp > top) { val k = top / sp; c.vx *= k + (1 - k) * exp(-6f * dt); c.vy *= k + (1 - k) * exp(-6f * dt) }
            // Rolling on: a little drag, more with no foot on the pedal.
            val d = exp(-(if (sl > .05f) .7f else 1.6f) * dt); c.vx *= d; c.vy *= d
            // The car turns to face where it is going, or where the stick points from standing.
            val want = if (sl > .2f) atan2(c.sy, c.sx) else if (sp > .4f) atan2(c.vy, c.vx) else c.face
            c.face += bumperAngle(want - c.face) * min(1f, dt * 7f)
        }
        for (c in cars) if (!c.out) { c.x += c.vx * dt; c.y += c.vy * dt }
        // Bumper on bumper.
        for (i in 0 until n) for (j in i + 1 until n) {
            val a = cars[i]; val b = cars[j]; if (a.out || b.out) continue
            val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val touch = Bumper.CAR * 2
            if (d >= touch || d < 1e-4f) continue
            val nx = dx / d; val ny = dy / d; val into = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny
            if (into > 0f) {
                val e = .9f; val ma = a.mass; val mb = b.mass
                val j0 = into * (1f + e) / (1f / ma + 1f / mb)
                // A spring bumper throws the other car much harder.
                val ka = if (b.spring > 0f) 1.7f else 1f; val kb = if (a.spring > 0f) 1.7f else 1f
                a.vx -= nx * j0 / ma * ka; a.vy -= ny * j0 / ma * ka; b.vx += nx * j0 / mb * kb; b.vy += ny * j0 / mb * kb
                // The one who drove in more is the one who hit.
                val sa = a.vx * nx + a.vy * ny; val sb = -(b.vx * nx + b.vy * ny)
                a.jolt = min(1f, into * .25f); b.jolt = min(1f, into * .25f)
                if (sa >= sb) { b.lastHitBy = i; b.lastHitAt = time } else { a.lastHitBy = j; a.lastHitAt = time }
                if (into > .6f) on(if (into > 4.5f || a.spring > 0f || b.spring > 0f) BumperEvent.WALLOP else BumperEvent.BUMP, if (sa >= sb) i else j, into)
            }
            val over = (touch - d) / 2; a.x -= nx * over; a.y -= ny * over; b.x += nx * over; b.y += ny * over
        }
        // Power-ups: at most two on the rink at once, never right under a car.
        nextToken -= dt
        if (nextToken <= 0f) {
            nextToken = 4.5f + rng.nextFloat() * 3f
            if (tokens.count { !it.taken } < 2) {
                for (tries in 0 until 8) {
                    val a = rng.nextFloat() * 2 * PI.toFloat(); val r = sqrt(rng.nextFloat()) * rim * .62f; val x = cos(a) * r; val y = sin(a) * r
                    if (cars.none { !it.out && hypot(it.x - x, it.y - y) < Bumper.CAR * 2.5f }) { tokens += BumperToken(x, y, BumperPower.entries[rng.nextInt(3)]); break }
                }
            }
        }
        for (t in tokens) { t.age += dt; if (t.taken) continue
            if (hypot(t.x, t.y) > rim - .3f) { t.taken = true; continue }
            val c = cars.firstOrNull { !it.out && hypot(it.x - t.x, it.y - t.y) < Bumper.CAR + .35f } ?: continue
            t.taken = true; when (t.kind) { BumperPower.TURBO -> { c.turbo = 3f; val f = c.face; c.vx += cos(f) * 2.5f; c.vy += sin(f) * 2.5f }; BumperPower.HEAVY -> c.heavy = 5f; BumperPower.SPRING -> c.spring = 5f }
            on(BumperEvent.PICK, c.seat, t.kind.ordinal.toFloat())
        }
        tokens.removeAll { it.taken || it.age > 14f }
        // Over the rim.
        for (c in cars) { if (c.out) continue
            val r = hypot(c.x, c.y); c.teeter = ((r - (rim - Bumper.CAR * 1.1f)) / (Bumper.CAR * 1.1f)).coerceIn(0f, 1f)
            if (c.teeter > .55f && !wasTeeter[c.seat]) on(BumperEvent.TEETER, c.seat, c.teeter); wasTeeter[c.seat] = c.teeter > .55f
            if (r > rim) { c.out = true; c.outAt = time; c.fallX = c.x; c.fallY = c.y; on(BumperEvent.FALL, c.seat, r) }
        }
        if (winner == -2 && alive <= 1) winner = cars.firstOrNull { !it.out }?.seat ?: -1
    }
}

/** The shortest turn from one direction to another, -PI..PI. */
fun bumperAngle(a: Float): Float { var x = a; val p = PI.toFloat(); while (x > p) x -= 2 * p; while (x < -p) x += 2 * p; return x }

/**
 * A computer driver. [k] 0..1 is how wise it is: a plain one wanders, aims loosely and forgets the rim; a wise one
 * comes at a rival from the middle so the bump sends it outwards, keeps off the rim and takes power-ups.
 */
class BumperBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var think = 0f; private var target = -1; private var wobble = 0f; private var goToken: BumperToken? = null
    fun drive(rink: BumperRink, dt: Float) {
        val a = rink.cars[me]; if (a.out || rink.winner != -2) { a.sx = 0f; a.sy = 0f; return }
        think -= dt
        val rivals = rink.cars.filter { it.seat != me && !it.out }
        if (rivals.isEmpty()) { a.sx = -a.x * .2f; a.sy = -a.y * .2f; return }
        if (think <= 0f) {
            think = .45f - .3f * k + rng.nextFloat() * .25f
            // A rival near the rim is a tempting one; a plain driver picks almost at random.
            target = rivals.maxBy { r -> val edge = hypot(r.x, r.y) / rink.rim; val near = 1f / (1f + hypot(r.x - a.x, r.y - a.y)); edge * k * 2f + near + rng.nextFloat() * (1.6f - k) }.seat
            wobble = (rng.nextFloat() - .5f) * (1.3f - 1.1f * k)
            goToken = rink.tokens.filter { !it.taken }.minByOrNull { hypot(it.x - a.x, it.y - a.y) }?.takeIf { hypot(it.x - a.x, it.y - a.y) < 3.2f && rng.nextFloat() < .2f + .6f * k }
        }
        val myR = hypot(a.x, a.y); val out = if (myR > 1e-3f) (a.x * a.vx + a.y * a.vy) / myR else 0f
        // Keep off the rim: a wise driver turns back early.
        if (myR > rink.rim * (.86f - .2f * k) && out > -.3f) { steer(a, -a.x, -a.y, 1f); return }
        val tok = goToken
        if (tok != null && !tok.taken) { steer(a, tok.x - a.x, tok.y - a.y, .8f + .2f * k); return }
        val t = rink.cars[target.coerceIn(0, rink.n - 1)].takeIf { !it.out } ?: rivals.first()
        // Come at the rival from the middle's side, so the bump sends it outwards.
        val tr = max(.01f, hypot(t.x, t.y)); val ox = t.x / tr; val oy = t.y / tr
        val behind = (a.x - t.x) * ox + (a.y - t.y) * oy
        var gx = t.x - a.x; var gy = t.y - a.y
        if (k > .25f && behind > -.4f && rng.nextFloat() < k * 1.5f) { gx = t.x - ox * 2.2f - a.x; gy = t.y - oy * 2.2f - a.y }
        // Lead a moving rival a little.
        gx += t.vx * .25f * k; gy += t.vy * .25f * k
        val ang = atan2(gy, gx) + wobble
        steer(a, cos(ang), sin(ang), .55f + .45f * k)
    }
    private fun steer(a: BumperCar, x: Float, y: Float, power: Float) { val l = max(1e-4f, hypot(x, y)); a.sx = x / l * power; a.sy = y / l * power }
    companion object { fun mix(level: Int, header: Int) = (Bumper.skill(level) + (header - 1) * .12f).coerceIn(0f, 1f) }
}
