package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One drive, enough to carry on from where the car stood. */
@Serializable
data class HillState(
    val level: Int, val endless: Boolean, val land: Int, val car: Int, val seed: Int,
    val x: Float = Hill.START_X, val fuel: Float = 1f, val coins: Int = 0, val taken: List<Int> = emptyList(),
    val flag: Int = 0, val falls: Int = 0, val far: Float = Hill.START_X
)

/** What the player owns. Kept apart from the drive, so it lasts. [ups]: for each car its engine, springs, tyres and tank. */
@Serializable
data class HillGarage(val coins: Int = 0, val car: Int = 0, val land: Int = 0, val ups: Map<Int, List<Int>> = emptyMap(), val best: Map<Int, Int> = emptyMap()) {
    fun up(car: Int, what: Int) = ups[car]?.getOrNull(what) ?: 0
}

class HillCar(
    val name: String, val openAt: Int, val note: String,
    /** Half the way between the wheels, how low they hang, their size. */
    val back: Float, val front: Float, val hang: Float, val wheelBack: Float, val wheelFront: Float,
    val weight: Float, val speed: Float, val pull: Float, val soft: Float, val grip: Float, val headX: Float, val headY: Float
)

class HillLand(val name: String, val openAt: Int, val gravity: Float, val grip: Float, val long: Float, val tall: Float, val bumps: Float)

enum class HillEvent { COIN, GEM, FUEL, FLAG, THUD, BUMP, BACK, GOAL, EMPTY, OVER }

object Hill {
    // The physics world starts behind the grid. All displayed distances start at zero.
    const val START_X = 4f
    const val STEP = 1f / 120f
    const val UPS = 8
    const val FLAG_GAP = 60
    val UpNames = listOf("Engine", "Springs", "Tyres", "Tank")
    val Cars = listOf(
        HillCar("Buggy", 1, "Light and lively", .86f, .92f, .40f, .42f, .40f, 100f, 12.5f, 1.0f, 1f, .95f, -.12f, -1.02f),
        HillCar("Jeep", 4, "Steady on steep hills", .88f, .94f, .46f, .47f, .47f, 135f, 12f, 1.22f, 1.05f, 1.0f, -.22f, -1.16f),
        HillCar("Racer", 8, "Fast, but mind the bumps", 1.02f, 1.10f, .26f, .44f, .38f, 92f, 17f, 1.12f, .72f, .98f, -.18f, -.84f),
        HillCar("Big Wheels", 13, "Rolls over nearly anything", .95f, .98f, .70f, .66f, .66f, 150f, 13f, 1.5f, 1.4f, 1.1f, -.10f, -1.16f),
        HillCar("Moon Rover", 18, "Soft springs, strong pull", 1.05f, 1.05f, .55f, .50f, .50f, 110f, 14f, 1.4f, 1.3f, 1.15f, 0f, -1.22f)
    )
    val Lands = listOf(
        HillLand("Green hills", 1, 10f, .95f, 1f, 1f, 1f),
        HillLand("Sandy dunes", 4, 10f, .85f, 1.25f, 1.15f, .5f),
        HillLand("Autumn woods", 7, 10f, .92f, .85f, .95f, 1.7f),
        HillLand("Snowy peaks", 11, 10f, .70f, 1.1f, 1.1f, .8f),
        HillLand("The moon", 15, 4.6f, .9f, 1.05f, 1.2f, 1.2f)
    )
    fun landOf(level: Int) = ((level - 1) / 3) % Lands.size
    fun goal(level: Int) = min(160 + 40 * ((level - 1) / 2) + 20 * ((level - 1) % 2), 1200)
    fun price(step: Int) = listOf(40, 70, 110, 160, 230, 320, 440, 600).getOrElse(step) { 600 }
    fun openCars(level: Int) = Cars.indices.filter { level >= Cars[it].openAt }
    fun openLands(level: Int) = Lands.indices.filter { level >= Lands[it].openAt }

    fun new(level: Int, endless: Boolean, car: Int, land: Int, seed: Int) = HillState(level, endless, if (endless) land else landOf(level), car, if (endless) seed else level * 7919 + 13)
    fun buy(g: HillGarage, car: Int, what: Int): HillGarage? {
        val had = g.up(car, what); val cost = price(had); if (had >= UPS || g.coins < cost) return null
        return g.copy(coins = g.coins - cost, ups = g.ups + (car to List(4) { g.up(car, it) + if (it == what) 1 else 0 }))
    }
    fun stars(s: HillState) = (3 - s.falls).coerceIn(1, 3)
}

/** The road: its shape, its coins, its fuel. Made from a seed as far as anyone drives. */
class HillRoad(val land: HillLand, val seed: Int, val level: Int, val goal: Float?) {
    private var h = FloatArray(1024); private var made = 0
    private val from = -40f

    private fun dot(i: Int, salt: Int): Float { var k = i * 374761393 + (seed * 31 + salt) * 668265263; k = (k xor (k ushr 13)) * 1274126177; return ((k xor (k ushr 16)) and 0xFFFFFF) / 8388607.5f - 1f }
    private fun wave(x: Float, salt: Int): Float { val i = floor(x).toInt(); val f = x - i; val u = f * f * f * (f * (f * 6 - 15) + 10); return dot(i, salt) * (1 - u) + dot(i + 1, salt) * u }

    /** 0 = a gentle ride, 1 = as wild as it gets. */
    fun wild(x: Float) = if (goal == null) min(1f, .10f + x / 2600f) else min(1f, .06f + level * .032f)

    private fun wish(x: Float): Float {
        val d = wild(x); val l = land.long
        val ramp = ((x - 10f) / 26f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        return -ramp * land.tall * (wave(x / (44f * l), 1) * (2.2f + 7f * d) + wave(x / (19f * l), 2) * (.8f + 2.9f * d) + wave(x / 7.5f, 3) * (.05f + .30f * d) * land.bumps)
    }

    private fun make(upTo: Int) {
        while (made <= upTo) {
            if (made == h.size) h = h.copyOf(h.size * 2)
            val x = from + made * DX
            h[made] = if (made == 0) 0f else {
                val last = h[made - 1]; val flat = goal != null && x > goal - 5f
                val steep = .50f + .34f * wild(x); val want = if (flat) last else wish(x)
                val s = (want - last) / DX; val top = if (s < 0f) steep else steep * 1.15f      // y grows down: s < 0 climbs
                val before = if (made > 1) (last - h[made - 2]) / DX else 0f
                val next = if (flat) 0f else top * kotlin.math.tanh(s / top)
                last + (before + (next - before).coerceIn(-.11f, .11f)) * DX                     // no kinks: the slope bends slowly
            }
            made++
        }
    }

    fun height(x: Float): Float {
        val k = ((x - from) / DX).coerceAtLeast(0f); val i = k.toInt(); make(i + 1); return h[i] + (h[i + 1] - h[i]) * (k - i)
    }
    fun slope(x: Float) = (height(x + .4f) - height(x - .4f)) / .8f

    // ---------- Things on the road ----------

    class Coin(val id: Int, val x: Float, val y: Float, val gem: Boolean)
    private val groups = HashMap<Int, List<Coin>>()
    private fun chance(i: Int, salt: Int) = dot(i, salt) * .5f + .5f

    /** Coins come in rows: along the ground, or in a bow after a crest for those who jump. */
    fun coins(group: Int): List<Coin> = groups.getOrPut(group) {
        val at = 16f + group * 15f + chance(group, 11) * 5f; if (group < 0 || goal != null && at > goal - 12f) return@getOrPut emptyList()
        val n = 3 + (chance(group, 12) * 4).toInt(); val crest = slope(at) < .05f && slope(at + 5f) > .22f; val y0 = height(at) - 1.0f; val s0 = min(slope(at), 0f)
        List(n) { i ->
            val dx = i * 1.05f; val x = at + dx
            val y = if (crest) min(height(x) - .9f, y0 + (s0 - .12f) * dx + .045f * dx * dx) else height(x) - .95f
            Coin(group * 8 + i, x, y, i == n - 1 && chance(group, 13) < .16f)
        }
    }
    fun groupsIn(a: Float, b: Float) = floor((a - 28f) / 15f).toInt().coerceAtLeast(0)..floor((b - 16f) / 15f).toInt()

    /** Fuel stands close enough that a steady driver always reaches the next can. */
    fun can(i: Int): Float { var x = 78f; for (k in 1..i) x += min(150f, 88f + k * 5f); return x + chance(i, 21) * 8f }
    fun cansIn(a: Float, b: Float): List<Int> { val out = ArrayList<Int>(3); var i = 0; while (true) { val x = can(i); if (x > b || goal != null && x > goal - 10f) return out; if (x >= a) out += i; i++ } }

    companion object { const val DX = .4f }
}

/** The running drive. [toState] is all that is kept; the car itself is put back standing on its wheels. */
class HillDrive(val start: HillState, garage: HillGarage) {
    val spec = Hill.Cars[start.car]; val land = Hill.Lands[start.land]; val goal = if (start.endless) null else Hill.START_X + Hill.goal(start.level)
    val road = HillRoad(land, start.seed, start.level, goal)
    private val engine = garage.up(start.car, 0); private val springs = garage.up(start.car, 1); private val tyres = garage.up(start.car, 2); private val tank = garage.up(start.car, 3)

    val world = PhysicsWorld(land.gravity).also { it.ground = road::height; it.groundStep = HillRoad.DX; it.groundFriction = land.grip }
    private val grip = (spec.grip * (1f + tyres * .05f)).let { it * it }
    val car = Body.shape(floatArrayOf(-1.15f, -.5f, .55f, 1.2f, 1.05f, -1.05f), floatArrayOf(-.20f, -.42f, -.42f, -.12f, .22f, .22f), density = spec.weight / 1.2f, friction = .35f, bounce = .1f)
    val rear = Body.ball(spec.wheelBack, density = spec.weight * .11f / (3.14f * spec.wheelBack * spec.wheelBack), friction = grip, bounce = .05f)
    val nose = Body.ball(spec.wheelFront, density = spec.weight * .11f / (3.14f * spec.wheelFront * spec.wheelFront), friction = grip, bounce = .05f)
    private val springBack: Spring; private val springFront: Spring
    private val heavy = spec.weight * 1.22f

    var fuel = start.fuel; var coins = start.coins; val taken = start.taken.toMutableSet(); var flag = start.flag; var falls = start.falls; var far = start.far
    val events = ArrayList<HillEvent>(); var lastCoin: HillRoad.Coin? = null; var thud = 0f
    /** Seconds since the driver bumped his head or the tank ran dry; below 0 while all is well. */
    var downFor = -1f; private set
    var over = false; private set
    var done = false; private set
    var inAir = 0f; private set
    var driving = 0f; private set

    init {
        for (b in listOf(car, rear, nose)) { b.group = 1; world.add(b) }
        val k = heavy * (42f * spec.soft.pow(-1f)) * (1f + springs * .05f); val c = heavy * 4.6f * (1f + springs * .10f)
        springBack = world.join(Spring(car, rear, -spec.back, spec.hang, k, c, .26f)); springFront = world.join(Spring(car, nose, spec.front, spec.hang, k, c, .26f))
        putAt(start.x)
    }

    val x get() = car.x
    val speed get() = car.vx
    val metres get() = max(0, (far - Hill.START_X).toInt())
    val topSpeed get() = spec.speed * (1f + engine * .045f)
    fun toState() = start.copy(x = if (downFor >= 0f && goal != null) flagX(flag) else car.x, fuel = fuel, coins = coins, taken = taken.filter { (it / 8) * 15f > car.x - 200f }.sorted(), flag = flag, falls = falls, far = far)
    fun flagX(n: Int) = Hill.START_X + n * Hill.FLAG_GAP

    /** Sets the car down on its wheels, at rest. */
    fun putAt(x: Float) {
        val a = road.height(x - spec.back) - spec.wheelBack; val b = road.height(x + spec.front) - spec.wheelFront
        val tilt = kotlin.math.atan2(b - a, spec.back + spec.front); val c = cos(tilt); val s = sin(tilt)
        // Both wheels on the ground, the car above their middle.
        val mx = x; val my = a + (b - a) * spec.back / (spec.back + spec.front)
        car.put(mx + s * (spec.hang - .05f), my - c * (spec.hang - .05f), tilt); rear.put(x - spec.back * c, my - spec.back * s, 0f); nose.put(x + spec.front * c, my + spec.front * s, 0f)
        for (w in listOf(rear, nose)) { val h = road.height(w.x) - w.r; if (w.y > h) w.put(w.x, h, 0f) }
        for (w in listOf(car, rear, nose)) { w.vx = 0f; w.vy = 0f; w.spin = 0f }
        inAir = 0f; downFor = -1f
    }

    /** Back to the last flag with a full tank. Costs a star in a level. */
    fun backToFlag() { if (over || done) return; falls++; fuel = 1f; putAt(flagX(flag)); events += HillEvent.BACK }

    fun step(gas: Boolean, brake: Boolean) {
        val dt = Hill.STEP; val able = downFor < 0f && !done
        val go = gas && able && fuel > 0f; val stop = brake && able || done
        driving += ((if (go) 1f else 0f) - driving) * .08f
        val reverse = stop && !done && car.vx < .6f && fuel > 0f && car.x > 2.5f
        // The engine pulls less the faster it already turns, like a real one.
        val pull = heavy * 6.6f * spec.pull * (1f + engine * .075f) * max(1f, land.gravity / 10f) * (if (land.gravity < 8f) .75f else 1f)
        for (s in listOf(springBack, springFront)) {
            val r = s.wheel.r
            when {
                go && !brake -> { s.drive = topSpeed / r; s.power = pull * r * .5f * (if (s === springBack) 1.15f else .85f) * (1.12f - .45f * (car.vx / topSpeed).coerceIn(0f, 1f)) }
                reverse -> { s.drive = -4.5f / r; s.power = pull * r * .35f }
                stop -> { s.drive = 0f; s.power = heavy * 5.5f * r * .5f }
                else -> { s.drive = 0f; s.power = heavy * .25f * r }
            }
        }
        val aloft = !rear.touching && !nose.touching && !car.touching
        inAir = if (aloft) inAir + dt else { if (inAir > .30f && rear.vy + nose.vy > -20f) { thud = min(1f, inAir); events += HillEvent.THUD }; 0f }
        if (aloft && able) { val t = (if (gas && !brake) -2.6f else 0f) + (if (brake) 3.0f else 0f); if (t < 0f && car.spin > -2.6f || t > 0f && car.spin < 2.6f) car.spin += t * dt }
        if (aloft && !gas && !brake) car.spin *= .998f
        world.step(dt)
        // Nothing lies behind the start, so it rolls to a soft stop there.
        if (car.x < 2f) for (b in listOf(car, rear, nose)) if (b.vx < 0f) b.vx *= .90f

        if (able && go) fuel -= dt / (34f * (1f + tank * .12f)) else if (able) fuel -= dt / 220f
        fuel = fuel.coerceIn(0f, 1f)
        if (able) { pick(); far = max(far, car.x) }
        val f = floor((car.x - Hill.START_X) / Hill.FLAG_GAP).toInt(); if (able && f > flag && (goal == null || flagX(f) < goal)) { flag = f; events += HillEvent.FLAG }
        if (goal != null && able && car.x >= goal) { done = true; events += HillEvent.GOAL }
        val hx = car.worldX(spec.headX, spec.headY); val hy = car.worldY(spec.headX, spec.headY)
        if (able && hy + .20f > road.height(hx)) { downFor = 0f; events += HillEvent.BUMP }
        if (able && fuel <= 0f && abs(car.vx) < .25f && !aloft) { downFor = 0f; events += HillEvent.EMPTY }
        if (downFor >= 0f && !over) {
            downFor += dt
            if (downFor > 1.5f) { if (goal == null) { over = true; events += HillEvent.OVER } else backToFlag() }
        }
    }

    private fun near(x: Float, y: Float, r: Float): Boolean {
        val dx = x - car.x; val dy = y - car.y; if (abs(dx) > 2.6f) return false
        val c = cos(car.angle); val s = sin(car.angle); val lx = dx * c + dy * s; val ly = -dx * s + dy * c
        val ox = max(0f, abs(lx) - 1.35f); val oy = max(0f, abs(ly + .25f) - .95f); return ox * ox + oy * oy < r * r
    }
    private fun pick() {
        for (g in road.groupsIn(car.x - 3f, car.x + 3f)) for (c in road.coins(g)) if (c.id !in taken && near(c.x, c.y, .36f)) { taken += c.id; coins += if (c.gem) 10 else 1; lastCoin = c; events += if (c.gem) HillEvent.GEM else HillEvent.COIN }
        for (i in road.cansIn(car.x - 4f, car.x + 4f)) { val cx = road.can(i); val id = -1 - i; if (id !in taken && near(cx, road.height(cx) - .45f, .45f)) { taken += id; fuel = 1f; events += HillEvent.FUEL } }
    }
}
