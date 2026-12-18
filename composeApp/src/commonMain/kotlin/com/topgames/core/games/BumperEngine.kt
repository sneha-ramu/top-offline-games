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
 * Each driver pushes a stick: the car drives the way the stick points, gathering speed smoothly up to a gentle top speed,
 * gripping the floor so it does not slide about, and braking when the stick is let go. Cars bounce off each other on
 * rubber bumpers. A rubber rail runs round the rim and bounces back any car that drives into it; only a car knocked hard
 * by another car just before it reaches the rail goes over it into the water and is out of the round. The last car left
 * wins the round. After [Bumper.SHRINK_AT] seconds the ring of lights goes out bulb by bulb, the rink shrinks and the rail
 * gives way little by little (with every light out there is no rail at all), so every round ends.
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
enum class BumperEvent { BUMP, WALLOP, PICK, TEETER, RAIL, FALL, SHRINK }

object Bumper {
    const val WINS = 3
    const val RINK = 5f
    const val CAR = .7f
    const val DT = 1f / 120f
    const val SHRINK_AT = 22f
    const val SMALLEST = 2.4f
    /** Top speed, metres a second, and how quickly a car gathers speed and brakes. */
    const val TOP = 3.7f
    const val ACCEL = 8.5f
    const val BRAKE = 10f
    /** How hard a car must have been knocked (change of speed) to go over the rail while every light is on. */
    const val RAIL_HOLD = 2.3f
    /** How long a knock still counts when the car reaches the rail. */
    const val KNOCK_TIME = .6f
    /** The part of the stick's travel in the middle that does nothing, so a resting thumb never drives the car. */
    const val DEAD = .2f
    /** A stick from a finger: [x], [y] the pull as parts of the stick's reach. Inside the dead zone it is nothing; beyond, it rises smoothly to 1. */
    fun stick(x: Float, y: Float): Pair<Float, Float> {
        val l = hypot(x, y); if (l <= DEAD) return 0f to 0f
        val k = ((l - DEAD) / (1f - DEAD)).coerceIn(0f, 1f); val eased = k * (.55f + .45f * k)
        return x / l * eased to y / l * eased
    }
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
    /** The last knock this car took from another car: how much it changed its speed, and when. */
    var knock = 0f; var knockAt = -9f
    val mass get() = if (heavy > 0f) 2.4f else 1f
    val speed get() = hypot(vx, vy)
}

class BumperToken(val x: Float, val y: Float, val kind: BumperPower) { var age = 0f; var taken = false }

/** Everything on the rink for one round. [n] cars; [seed] decides where power-ups appear. */
class BumperRink(val n: Int, seed: Int) {
    val cars = List(n) { i -> val (x, y) = Bumper.start(i, n); BumperCar(x, y, i) }
    val tokens = ArrayList<BumperToken>()
    var time = 0f; var rim = Bumper.RINK; var winner = -2
    private val rng = Random(seed); private var nextToken = 3.5f; private var shrinking = false
    val alive get() = cars.count { !it.out }
    /** 0..1: how many bulbs of the ring are dark. */
    val dark get() = ((Bumper.RINK - rim) / (Bumper.RINK - Bumper.SMALLEST)).coerceIn(0f, 1f)

    fun step(dt: Float, on: (BumperEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt
        if (time > Bumper.SHRINK_AT && rim > Bumper.SMALLEST) { if (!shrinking) { shrinking = true; on(BumperEvent.SHRINK, -1, 0f) }; rim = max(Bumper.SMALLEST, rim - .085f * dt) }
        for (c in cars) {
            c.px = c.x; c.py = c.y; c.jolt = max(0f, c.jolt - dt * 3f); c.turbo = max(0f, c.turbo - dt); c.heavy = max(0f, c.heavy - dt); c.spring = max(0f, c.spring - dt)
            if (c.out) { c.x += c.vx * dt * .5f; c.y += c.vy * dt * .5f; continue }
            val sl = hypot(c.sx, c.sy).coerceAtMost(1f); val heavy = sqrt(c.mass)
            // The car drives towards the speed the stick asks for: quickly at first, then easing in, never faster than it can
            // gather speed. The same grip stops sideways sliding. Let go and it brakes. Just after a knock it grips less, so bumps carry.
            val top = if (c.turbo > 0f) Bumper.TOP * 1.4f else Bumper.TOP
            val wx = if (sl > .01f) c.sx / max(1e-4f, hypot(c.sx, c.sy)) * sl * top else 0f; val wy = if (sl > .01f) c.sy / max(1e-4f, hypot(c.sx, c.sy)) * sl * top else 0f
            val dvx = wx - c.vx; val dvy = wy - c.vy; val dl = hypot(dvx, dvy)
            if (dl > 1e-4f) {
                val loose = 1f - .8f * c.jolt
                val most = (if (sl > .01f) Bumper.ACCEL else Bumper.BRAKE) * (if (c.turbo > 0f) 1.35f else 1f) / heavy * loose * dt
                val ease = dl * (1f - exp(-3.6f * loose * dt)); val k = min(ease, most) / dl
                c.vx += dvx * k; c.vy += dvy * k
            }
            val sp = c.speed
            // The car turns to face where it is going, or where the stick points from standing.
            val want = if (sl > .1f) atan2(c.sy, c.sx) else if (sp > .4f) atan2(c.vy, c.vx) else c.face
            c.face += bumperAngle(want - c.face) * min(1f, dt * 7f)
        }
        for (c in cars) if (!c.out) { c.x += c.vx * dt; c.y += c.vy * dt }
        // Bumper on bumper.
        for (i in 0 until n) for (j in i + 1 until n) {
            val a = cars[i]; val b = cars[j]; if (a.out || b.out) continue
            val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val touch = Bumper.CAR * 2
            if (d >= touch || d < 1e-4f) continue
            val nx = dx / d; val ny = dy / d; val into = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny
            // How hard each car drove into the other, before the bump: only that can knock the other through the rail,
            // so a car is never pushed off by its own charge, and a slow car can't push anyone off.
            val drivA = max(0f, a.vx * nx + a.vy * ny); val drivB = max(0f, -(b.vx * nx + b.vy * ny))
            if (into > 0f) {
                val e = .9f; val ma = a.mass; val mb = b.mass
                val j0 = into * (1f + e) / (1f / ma + 1f / mb)
                // A spring bumper throws the other car much harder.
                val ka = if (b.spring > 0f) 1.7f else 1f; val kb = if (a.spring > 0f) 1.7f else 1f
                a.vx -= nx * j0 / ma * ka; a.vy -= ny * j0 / ma * ka; b.vx += nx * j0 / mb * kb; b.vy += ny * j0 / mb * kb
                // The one who drove in more is the one who hit.
                val sa = a.vx * nx + a.vy * ny; val sb = -(b.vx * nx + b.vy * ny)
                a.knock = drivB * 2f * mb / (ma + mb) * ka; a.knockAt = time; b.knock = drivA * 2f * ma / (ma + mb) * kb; b.knockAt = time
                a.jolt = min(1f, .25f + into * .22f); b.jolt = min(1f, .25f + into * .22f)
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
        // The rail: it bounces a car back, unless another car has just knocked it hard enough. As the lights go out it gives way.
        val need = Bumper.RAIL_HOLD * (1f - dark)
        for (c in cars) { if (c.out) continue
            val r = hypot(c.x, c.y); val edge = rim - Bumper.CAR * .85f
            c.teeter = max(0f, c.teeter - dt * 2.5f)
            if (r <= edge || r < 1e-4f) continue
            val nx = c.x / r; val ny = c.y / r; val vo = c.vx * nx + c.vy * ny
            val knocked = time - c.knockAt < Bumper.KNOCK_TIME && c.knock >= need
            if (vo > 0f && (dark >= .999f || knocked && vo > need * .55f)) { c.out = true; c.outAt = time; c.fallX = c.x; c.fallY = c.y; on(BumperEvent.FALL, c.seat, r); continue }
            c.x = nx * edge; c.y = ny * edge
            if (vo > 0f) { c.vx -= 1.55f * vo * nx; c.vy -= 1.55f * vo * ny
                if (vo > .9f) { val close = time - c.knockAt < Bumper.KNOCK_TIME; if (close) c.teeter = 1f; on(if (close) BumperEvent.TEETER else BumperEvent.RAIL, c.seat, vo) } }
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
    private val rng = Random(seed); private var think = 0f; private var target = -1; private var wobble = 0f; private var goToken: BumperToken? = null; private var careless = false; private var charge = false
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
            // A beginner sometimes forgets to watch the edge: harmless while the rail holds, costly once the lights go out.
            careless = rng.nextFloat() < .5f * (1f - 2f * k)
            // Now and then it charges flat out; a skilled driver does so more often.
            charge = rng.nextFloat() < (k - .15f) * 1.8f
            goToken = rink.tokens.filter { !it.taken }.minByOrNull { hypot(it.x - a.x, it.y - a.y) }?.takeIf { hypot(it.x - a.x, it.y - a.y) < 3.2f && rng.nextFloat() < .2f + .6f * k }
        }
        val myR = hypot(a.x, a.y); val out = if (myR > 1e-3f) (a.x * a.vx + a.y * a.vy) / myR else 0f
        // Keep off the rim: a wise driver turns back early.
        if (!careless && myR > rink.rim * (.98f - .4f * k) && out > -.3f) { steer(a, -a.x, -a.y, 1f); return }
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
        // It cruises gently, too slow to push anyone through the rail while the lights are on, until it charges.
        steer(a, cos(ang), sin(ang), if (charge) 1f else .45f + .15f * k)
    }
    private fun steer(a: BumperCar, x: Float, y: Float, power: Float) { val l = max(1e-4f, hypot(x, y)); a.sx = x / l * power; a.sy = y / l * power }
    companion object { fun mix(level: Int, header: Int) = (Bumper.skill(level) + (header - 1) * .12f).coerceIn(0f, 1f) }
}
