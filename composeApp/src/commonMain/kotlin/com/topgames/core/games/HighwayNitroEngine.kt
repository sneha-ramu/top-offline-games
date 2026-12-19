package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Highway Nitro: a car seen from above on a busy highway. It drives itself forward; the player slides it across the
 * lanes, brakes, and burns nitro. Traffic keeps its distance, signals before it changes lane, and never rams the
 * player from behind. Passing a car close earns a bonus and nitro, coins line the lanes, and the day turns to night
 * and the weather changes as the kilometres go by. Lengths are in metres: x across the road from its left edge, y
 * along it.
 * A level is a drive to a finish line; a crash slows the car and costs a star, never the level. Endless goes on
 * until the third crash.
 */
@Serializable data class NitroCar(val id: Int, val x: Float, val y: Float, val speed: Float, val kind: Int, val tint: Int, val toX: Float = x, val blink: Float = 0f, val passed: Boolean = false, val spin: Float = 0f)
@Serializable data class NitroCoin(val x: Float, val y: Float)
@Serializable data class NitroState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val lanes: Int = 4, val goal: Float = 0f,
    val x: Float = 0f, val aim: Float = 0f, val y: Float = 0f, val speed: Float = 20f, val nitro: Float = .3f,
    val cars: List<NitroCar> = emptyList(), val coins: List<NitroCoin> = emptyList(), val got: Int = 0, val close: Int = 0, val combo: Int = 0, val comboTime: Float = 0f,
    val crashes: Int = 0, val hearts: Int = 3, val crash: Float = 0f, val safe: Float = 0f, val score: Int = 0, val nextId: Int = 1,
    val nextCar: Float = 30f, val nextCoin: Float = 60f, val time: Float = 0f
) { val isUsable get() = level >= 1 && lanes in 2..6 && hearts > 0 && x.isFinite() && y.isFinite() && speed.isFinite() && (endless || y < goal) }

enum class NitroEvent { COIN, CLOSE, CRASH, BACK, NITRO_ON, NITRO_OFF, BLINK, KM, FINISH, OVER, WEATHER }
class NitroHappening(val event: NitroEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object Nitro {
    const val LANE = 3.4f; const val SIDE = 3.2f; const val CAR_W = 1.8f; const val CAR_L = 4.2f; const val TOP = 30f; const val BOOST = 44f; const val SLOW = 11f
    const val AHEAD = 34f; const val BEHIND = 9f
    /** Width and length of each kind of traffic: 0 small car, 1 car, 2 van, 3 lorry, 4 bus. */
    val SIZE = listOf(1.7f to 3.8f, 1.85f to 4.4f, 2.0f to 5.2f, 2.45f to 9.5f, 2.45f to 11f)
    fun hard(level: Int, endless: Boolean, y: Float) = if (endless) y / 900f else (level - 1).toFloat()
    fun lanes(level: Int, endless: Boolean) = if (endless) 4 else if (level <= 3) 3 else if (level <= 14) 4 else 5
    fun goal(level: Int) = min(6000f, 1500f + (level - 1) * 260f)
    fun width(lanes: Int) = lanes * LANE
    fun laneX(i: Int) = (i + .5f) * LANE
    fun stars(crashes: Int) = if (crashes == 0) 3 else if (crashes <= 2) 2 else 1
    /** The hour of the day, 0 to 1 with .5 at midnight, as it changes along the road. */
    fun hour(level: Int, endless: Boolean, y: Float) = (((if (endless) .05f else (level * .23f) % 1f) + y / 7000f) % 1f + 1f) % 1f
    /** 0 clear, 1 rain, 2 fog, chosen per stretch of road. */
    fun weather(level: Int, endless: Boolean, seed: Int, y: Float): Int {
        if (!endless) return if (level % 4 == 3) 1 else if (level % 5 == 4) 2 else 0
        val stretch = (y / 2200f).toInt(); if (stretch == 0) return 0
        val r = Random(seed * 13 + stretch * 7).nextInt(5); return if (r < 2) 0 else if (r < 4) 1 else 2
    }
    fun new(level: Int, endless: Boolean, seed: Int): NitroState {
        val l = lanes(level, endless); val x = laneX(l / 2)
        return NitroState(level, endless, if (endless) seed else level * 101 + 3, l, if (endless) 0f else goal(level), x, x)
    }
}

class NitroRun(start: NitroState) {
    // Older saves can contain a spawn and its moved copy. The last copy is current.
    var state = if (start.cars.isEmpty()) start else start.copy(
        cars = start.cars.associateBy { it.id }.values.map { it.copy(spin = it.spin.coerceIn(-1f, 1f)) },
        nextId = max(start.nextId, start.cars.maxOf { it.id } + 1)
    )
        private set
    /** The state a step ago, to draw in between. */
    var before = state; private set
    var steer = 0; var braking = false; var boosting = false
    val events = ArrayList<NitroHappening>()
    var done = false; private set
    var over = false; private set
    private val rng = Random(start.seed * 17 + (start.time * 60).toInt())
    val d get() = Nitro.hard(state.level, state.endless, state.y)
    val roadW get() = Nitro.width(state.lanes)
    val boostOn get() = boostWas

    /** Slides the aim across the road by [dx] metres, as a finger drags. */
    fun slide(dx: Float) { state = state.copy(aim = (state.aim + dx).coerceIn(Nitro.CAR_W / 2 + .1f, roadW - Nitro.CAR_W / 2 - .1f)) }

    fun step(dt: Float) {
        if (done || over) return
        before = state; var s = state.copy(time = state.time + dt, safe = max(0f, state.safe - dt), comboTime = max(0f, state.comboTime - dt))
        if (s.comboTime <= 0f && s.combo > 0) s = s.copy(combo = 0)
        // Speed: cruise to the top, nitro beyond it, brakes down to a crawl, and a crash slows it hard.
        val wet = Nitro.weather(s.level, s.endless, s.seed, s.y) == 1
        var crash = s.crash
        if (crash > 0f) { crash -= dt; if (crash <= 0f) { crash = 0f; if (s.endless && s.hearts <= 0) { over = true; events += NitroHappening(NitroEvent.OVER, count = s.score); state = s.copy(crash = 0f); return }; events += NitroHappening(NitroEvent.BACK) } }
        // Once the tank runs dry it has to fill a little before nitro lights again, so it never flickers on and off.
        val boost = boosting && !braking && crash <= 0f && s.nitro > (if (boostWas) 0f else .06f)
        if (boost && !boostWas) events += NitroHappening(NitroEvent.NITRO_ON) else if (!boost && boostWas) events += NitroHappening(NitroEvent.NITRO_OFF)
        boostWas = boost
        val target = if (crash > 0f) 4f else if (braking) Nitro.SLOW else if (boost) Nitro.BOOST else Nitro.TOP + min(6f, d * .5f)
        val rate = if (target < s.speed) (if (braking) 22f else 10f) else if (boost) 16f else 7f
        val speed = if (s.speed < target) min(target, s.speed + rate * dt) else max(target, s.speed - rate * dt)
        val nitro = if (boost) max(0f, s.nitro - dt * .28f) else min(1f, s.nitro + dt * .012f)
        // Steering: keys push the aim, and the car eases toward the aim, a little slower in the rain.
        var aim = s.aim; if (steer != 0 && crash <= 0f) aim = (aim + steer * 9f * dt).coerceIn(Nitro.CAR_W / 2 + .1f, roadW - Nitro.CAR_W / 2 - .1f)
        val lat = (if (wet) 7f else 10f) * dt; val x = if (crash > 0f) s.x else s.x + (aim - s.x).coerceIn(-lat, lat)
        val y = s.y + speed * dt
        s = s.copy(speed = speed, nitro = nitro, aim = aim, x = x, y = y, crash = crash, score = s.score + ((y.toInt() / 10) - (s.y.toInt() / 10)))
        if ((y / 1000f).toInt() > (state.y / 1000f).toInt()) events += NitroHappening(NitroEvent.KM, count = (y / 1000f).toInt())
        if (Nitro.weather(s.level, s.endless, s.seed, y) != Nitro.weather(s.level, s.endless, s.seed, state.y)) events += NitroHappening(NitroEvent.WEATHER, count = Nitro.weather(s.level, s.endless, s.seed, y))
        s = traffic(s, dt)
        s = coins(s)
        state = s
        if (!s.endless && s.y >= s.goal && crash <= 0f) { done = true; events += NitroHappening(NitroEvent.FINISH, count = s.score) }
    }
    private var boostWas = false

    private fun traffic(start: NitroState, dt: Float): NitroState {
        val s = start
        var nextId = s.nextId
        var nextCar = s.nextCar
        // Freeze this frame’s traffic before moving it. Never publish the spawn list as well as the moved cars.
        val all = s.cars.toMutableList()
        // New traffic appears out of sight ahead.
        while (s.y + 90f > nextCar) {
            val lane = rng.nextInt(s.lanes); val kind = pickKind(); val x = Nitro.laneX(lane)
            val clear = all.none { abs(it.x - x) < 2.5f && abs(it.y - nextCar) < 16f }
            if (clear) all += NitroCar(nextId++, x, nextCar, (if (kind >= 3) 13f else 15f) + rng.nextFloat() * 8f + min(6f, d * .4f), kind, rng.nextInt(8))
            nextCar += max(9f, 34f - d * 1.8f) * (.55f + rng.nextFloat() * .9f) / (s.lanes / 3f)
        }
        var close = s.close; var combo = s.combo; var comboTime = s.comboTime; var score = s.score; var nitro = s.nitro; var crash = s.crash; var crashes = s.crashes; var hearts = s.hearts; var speed = s.speed; var safe = s.safe
        val cars = ArrayList<NitroCar>(all.size)
        for (c in all) {
            if (c.y < s.y - 40f || c.y > s.y + 160f) continue
            val (w, l) = Nitro.SIZE[c.kind]
            // Keep a distance from whatever is ahead in the same lane, the player included.
            var want = c.speed.coerceAtLeast(13f).let { if (c.kind >= 3) min(it, 20f) else it }
            var lead: NitroCar? = null
            for (other in all) {
                if (other.y > c.y && (lead == null || other.y < lead.y) && abs(other.x - c.x) < 2.2f) lead = other
            }
            if (lead != null && lead.y - c.y < 14f + l) want = min(want, lead.speed - 1f)
            if (abs(s.x - c.x) < 2.2f && s.y > c.y && s.y - c.y < 16f + l) want = min(want, s.speed - 2f)
            want = want.coerceAtLeast(3f)
            var sp = c.speed + (want - c.speed).coerceIn(-12f * dt, 4f * dt)
            // Now and then a car signals, waits, then moves over if that lane is clear.
            var toX = c.toX; var blink = c.blink; var x = c.x
            if (blink > 0f) { blink -= dt; if (blink <= 0f) { val nx = toX; val free = all.none { it !== c && abs(it.x - nx) < 2.2f && abs(it.y - c.y) < 10f } && !(abs(s.x - nx) < 2.4f && abs(s.y - c.y) < 9f); if (!free) toX = x } }
            else if (abs(toX - x) < .01f && c.y > s.y + 18f && rng.nextFloat() < dt * (.06f + min(.12f, d * .01f))) {
                val lane = ((c.x / Nitro.LANE).toInt() + if (rng.nextBoolean()) 1 else -1)
                if (lane in 0 until s.lanes) { toX = Nitro.laneX(lane); blink = 1.4f; events += NitroHappening(NitroEvent.BLINK, c.x, c.y) } }
            if (blink <= 0f && abs(toX - x) > .01f) x += (toX - x).coerceIn(-2.2f * dt, 2.2f * dt)
            var y = c.y + sp * dt; var passed = c.passed; var spin = c.spin
            // Hit?
            val hit = crash <= 0f && safe <= 0f && abs(x - s.x) < (w + Nitro.CAR_W) / 2 * .86f && abs(y - s.y) < (l + Nitro.CAR_L) / 2 * .88f
            if (hit) {
                crash = 1.1f; safe = 3.2f; speed *= .35f; sp += 6f; spin = if (x > s.x) 1f else -1f; y = max(y, s.y + (l + Nitro.CAR_L) / 2 + .3f)
                if (s.endless) hearts-- else crashes++
                combo = 0; events += NitroHappening(NitroEvent.CRASH, (x + s.x) / 2, (y + s.y) / 2, if (s.endless) hearts else crashes)
            }
            // Passed it: how close was it?
            if (!passed && y < s.y - (l + Nitro.CAR_L) / 2) { passed = true
                val gap = abs(x - s.x) - (w + Nitro.CAR_W) / 2
                if (gap < .75f && crash <= 0f && safe <= 0f && s.speed > 18f) { close++; combo++; comboTime = 3f; score += 50 * combo; nitro = min(1f, nitro + .14f); events += NitroHappening(NitroEvent.CLOSE, x, y, combo) } }
            // Deflect briefly on impact, then align with the lane again.
            if (!hit) spin -= spin.coerceIn(-dt * 1.6f, dt * 1.6f)
            if (y > s.y - 40f) cars += c.copy(x = x, y = y, speed = sp, toX = toX, blink = blink, passed = passed, spin = spin)
        }
        return s.copy(cars = cars.filter { it.y < s.y + 160f }, nextId = nextId, nextCar = nextCar, close = close, combo = combo, comboTime = comboTime, score = score, nitro = nitro, crash = crash, crashes = crashes, hearts = hearts, speed = speed, safe = safe)
    }

    private fun pickKind(): Int { val r = rng.nextFloat(); return if (r < .3f) 0 else if (r < .7f) 1 else if (r < .82f) 2 else if (r < .95f) 3 else 4 }

    private fun coins(start: NitroState): NitroState {
        var s = start; val coins = ArrayList(s.coins); var nextCoin = s.nextCoin
        while (s.y + 90f > nextCoin) { val lane = rng.nextInt(s.lanes); val x = Nitro.laneX(lane); val n = 4 + rng.nextInt(4); for (i in 0 until n) coins += NitroCoin(x, nextCoin + i * 3.2f); nextCoin += 50f + rng.nextFloat() * 70f }
        var got = s.got; var score = s.score; var nitro = s.nitro
        val it = coins.iterator()
        while (it.hasNext()) { val c = it.next()
            if (c.y < s.y - 20f) { it.remove(); continue }
            if (s.crash <= 0f && abs(c.x - s.x) < 1.3f && abs(c.y - s.y) < 2.4f) { it.remove(); got++; score += 10; nitro = min(1f, nitro + .025f); events += NitroHappening(NitroEvent.COIN, c.x, c.y, got) } }
        return s.copy(coins = coins, nextCoin = nextCoin, got = got, score = score, nitro = nitro)
    }

    fun toState() = state
}
