package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Jetpack Dash: run and fly down an endless lab. Hold to fire the jetpack and rise; let go to fall. Zappers hang between
 * two posts, missiles come after a warning at the edge, and coins lie in patterns. A bubble shield takes one hit, a magnet
 * pulls coins in, and two machines can be ridden: the gravity suit (each tap flips you to the other side) and the hop
 * mech (each tap a great leap). A hit while riding only breaks the machine.
 * A level is a distance to reach; a hit costs a star and a moment of flashing, never the run. Endless ends at the first
 * hit with nothing to take it. Lengths are in metres; the corridor is [H] high, floor at [FLOOR], ceiling at [CEIL].
 */
@Serializable data class JetMissile(val y: Float, val t: Float, val id: Int)
@Serializable data class JetState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val x: Float = 0f, val y: Float = JetRules.FLOOR, val vy: Float = 0f,
    val shield: Boolean = false, val magnet: Float = 0f, val ride: Int = 0, val flip: Boolean = false, val safe: Float = 0f,
    val coins: Int = 0, val fails: Int = 0, val taken: List<Int> = emptyList(), val fired: List<Int> = emptyList(), val missiles: List<JetMissile> = emptyList(),
    val air: Float = 0f, val dodged: Int = 0, val time: Float = 0f
) { val isUsable get() = level >= 1 && x.isFinite() && y in 0f..JetRules.H && (endless || x < JetRules.goal(level)) }

enum class JetEvent { COIN, ZAP, BOOM, SHIELD, SHIELD_POP, MAGNET, RIDE, RIDE_OFF, WARN, LAUNCH, DODGE, GOAL, OVER, FLIP, HOP }
class JetHappening(val event: JetEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

/** Something in the lab: a zapper from (x, y) to (x2, y2), turning if [spin]; a coin; a pickup; a missile's trigger. */
class JetThing(val kind: Int, val x: Float, val y: Float, val x2: Float = 0f, val y2: Float = 0f, val spin: Float = 0f, val id: Int = 0)

object JetRules {
    const val H = 10f; const val FLOOR = 9.25f; const val CEIL = .75f; const val ME = .38f; const val CHUNK = 16f; const val WARN = 1.25f; const val START = 7f
    const val ZAPPER = 0; const val COIN = 1; const val SHIELD = 2; const val MAGNET = 3; const val SUIT = 4; const val MECH = 5; const val MISSILE = 6
    fun goal(level: Int) = min(900f, 250f + level * 35f)
    fun speed(x: Float, level: Int, endless: Boolean) = min(7.2f, 3.7f + (if (endless) x / 260f else level * .12f + x / 600f))

    /** One stretch of the lab, the same every time for the same seed. The first stretch is always empty. */
    fun chunk(seed: Int, level: Int, endless: Boolean, n: Int): List<JetThing> {
        if (n <= 0) return emptyList()
        val r = Random(seed * 4099L + n * 131L); val out = ArrayList<JetThing>(); val x0 = n * CHUNK
        val d = if (endless) 1f + n / 6f else level + n * .1f
        var id = n * 1000
        fun coins(cx: Float, cy: Float, shape: Int) { when (shape) {
            0 -> for (i in 0 until 9) out += JetThing(COIN, cx + i * .55f, cy, id = id++)
            1 -> for (i in 0 until 11) out += JetThing(COIN, cx + i * .5f, cy + sin(i * .6f) * 1.2f, id = id++)
            2 -> for (row in 0 until 3) for (i in 0 until 6) out += JetThing(COIN, cx + i * .55f, cy - .55f + row * .55f, id = id++)
            else -> for (i in 0 until 10) out += JetThing(COIN, cx + i * .5f, cy - abs(i - 4.5f) * .45f + 1f, id = id++)
        } }
        val zaps = when { d < 2 -> 1; d < 5 -> 1 + r.nextInt(2); d < 10 -> 2; else -> 2 + r.nextInt(2) }
        val slots = listOf(.15f, .45f, .75f).shuffled(r).take(zaps)
        for (q in slots) {
            val zx = x0 + CHUNK * q + r.nextFloat() * 1.5f
            val len = 1.6f + r.nextFloat() * min(2.2f, .6f + d * .2f)
            val kind = r.nextInt(if (d < 3) 3 else 4)
            val (ax, ay, bx, by) = when (kind) {
                0 -> { val y = CEIL + .3f + r.nextFloat() * (FLOOR - CEIL - len - .6f); listOf(zx, y, zx, y + len) }      // upright
                1 -> { val y = CEIL + .6f + r.nextFloat() * (FLOOR - CEIL - 1.2f); listOf(zx, y, zx + len, y) }           // flat
                2 -> { val y = CEIL + .5f + r.nextFloat() * (FLOOR - CEIL - len - 1f); val s = if (r.nextBoolean()) 1f else -1f; listOf(zx, if (s > 0) y else y + len * .7f, zx + len * .7f, if (s > 0) y + len * .7f else y) }
                else -> { val y = CEIL + 1.6f + r.nextFloat() * (FLOOR - CEIL - 3.2f); listOf(zx - len / 2, y, zx + len / 2, y) }  // turning
            }
            out += JetThing(ZAPPER, ax, ay, bx, by, if (kind == 3) (if (r.nextBoolean()) 1f else -1f) * (40f + min(60f, d * 4f)) else 0f, id++)
        }
        // Coins where the zappers are not.
        repeat(1 + r.nextInt(2)) { val cx = x0 + r.nextFloat() * (CHUNK - 6f); val cy = CEIL + 1.5f + r.nextFloat() * (FLOOR - CEIL - 3f)
            if (out.none { it.kind == ZAPPER && it.x < cx + 6f && max(it.x, it.x2) > cx - .5f && cy in min(it.y, it.y2) - 1.4f..max(it.y, it.y2) + 1.4f }) coins(cx, cy, r.nextInt(4)) }
        // Missiles from the second stretch, more as the run goes on.
        if (n >= 2 && r.nextFloat() < min(.85f, .25f + d * .07f)) { out += JetThing(MISSILE, x0 + r.nextFloat() * CHUNK, 0f, id = id++); if (d > 8 && r.nextFloat() < .4f) out += JetThing(MISSILE, x0 + r.nextFloat() * CHUNK, 0f, id = id++) }
        // Now and then a pickup, in clear air.
        if (r.nextFloat() < .16f) { val k = listOf(SHIELD, MAGNET, SUIT, MECH, SHIELD, MAGNET)[r.nextInt(6)]; val px = x0 + CHUNK * .6f; val py = CEIL + 1.5f + r.nextFloat() * (FLOOR - CEIL - 3f)
            if (out.none { it.kind == ZAPPER && abs((it.x + it.x2) / 2 - px) < 2f }) out += JetThing(k, px, py, id = id++) }
        return out
    }

    fun new(level: Int, endless: Boolean, seed: Int) = JetState(level, endless, if (endless) seed else level * 97 + 1)

    /** Shortest distance from a point to a segment. */
    fun reach(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay; val l = dx * dx + dy * dy
        val t = if (l == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / l).coerceIn(0f, 1f)
        return hypot(px - (ax + dx * t), py - (ay + dy * t))
    }
    /** A turning zapper's ends at time [time]. */
    fun ends(z: JetThing, time: Float): FloatArray {
        if (z.spin == 0f) return floatArrayOf(z.x, z.y, z.x2, z.y2)
        val cx = (z.x + z.x2) / 2; val cy = (z.y + z.y2) / 2; val h = hypot(z.x2 - z.x, z.y2 - z.y) / 2; val a = (z.spin * time) * kotlin.math.PI.toFloat() / 180f
        return floatArrayOf(cx - cos(a) * h, cy - sin(a) * h, cx + cos(a) * h, cy + sin(a) * h)
    }
}

class JetRun(start: JetState) {
    var state = start; private set
    val events = ArrayList<JetHappening>()
    var holding = false
    var done = false; private set
    var over = false; private set
    private val cache = HashMap<Int, List<JetThing>>()
    private val taken = HashSet(start.taken); private val fired = HashSet(start.fired)
    fun chunk(n: Int) = cache.getOrPut(n) { JetRules.chunk(state.seed, state.level, state.endless, n) }.also { if (cache.size > 12) cache.keys.filter { it < n - 3 }.forEach(cache::remove) }
    fun isTaken(id: Int) = id in taken
    val speed get() = JetRules.speed(state.x, state.level, state.endless)
    val metres get() = state.x.toInt()
    /** How far ahead of the runner a missile is: it waits at [JetRules.START] while it warns, then comes. */
    fun missileAhead(m: JetMissile) = if (m.t < 0f) JetRules.START else JetRules.START - m.t * (speed + 9f)

    /** A tap, for the machines that use taps. */
    fun tap() {
        if (done || over) return
        when (state.ride) {
            JetRules.SUIT -> { state = state.copy(flip = !state.flip); events += JetHappening(JetEvent.FLIP) }
            JetRules.MECH -> if (state.y >= JetRules.FLOOR - .05f) { state = state.copy(vy = -11.5f); events += JetHappening(JetEvent.HOP) }
        }
    }

    fun step(dt: Float, view: Float = 7f) {
        if (done || over) return
        var s = state; val v = speed
        val x = s.x + v * dt
        // Flying, falling, or riding.
        var vy = s.vy; var y = s.y
        when (s.ride) {
            JetRules.SUIT -> { vy += (if (s.flip) -34f else 34f) * dt; vy = vy.coerceIn(-10f, 10f) }
            JetRules.MECH -> { vy += 26f * dt }
            else -> { vy += (if (holding) -27f else 21f) * dt; vy = vy.coerceIn(-7.4f, 8.6f) }
        }
        y += vy * dt
        if (y > JetRules.FLOOR) { y = JetRules.FLOOR; vy = 0f }
        if (y < JetRules.CEIL) { y = JetRules.CEIL; vy = 0f }
        val air = if (y < JetRules.FLOOR - .05f) s.air + dt else 0f
        s = s.copy(x = x, y = y, vy = vy, time = s.time + dt, safe = max(0f, s.safe - dt), magnet = max(0f, s.magnet - dt), air = air)
        state = s
        val n0 = floor((x - 3f) / JetRules.CHUNK).toInt(); val n1 = floor((x + view + 2f) / JetRules.CHUNK).toInt()
        for (n in n0..n1) for (t in chunk(n)) {
            when (t.kind) {
                JetRules.COIN -> if (t.id !in taken) { val pull = state.magnet > 0f && abs(t.x - x) < 4.5f && abs(t.y - y) < 5f
                    if (hypot(t.x - x, t.y - y) < (if (pull) 1.8f else .55f)) { taken += t.id; state = state.copy(coins = state.coins + 1, taken = state.taken + t.id); events += JetHappening(JetEvent.COIN, t.x, t.y, state.coins) } }
                JetRules.ZAPPER -> if (abs((t.x + t.x2) / 2 - x) < 3f) { val e = JetRules.ends(t, state.time); if (JetRules.reach(x, y, e[0], e[1], e[2], e[3]) < JetRules.ME + .12f) hit(JetEvent.ZAP, x, y) }
                JetRules.MISSILE -> if (t.id !in fired && x >= t.x) { fired += t.id; state = state.copy(fired = state.fired + t.id, missiles = state.missiles + JetMissile(y, -JetRules.WARN, t.id)); events += JetHappening(JetEvent.WARN, y = y) }
                else -> if (t.id !in taken && hypot(t.x - x, t.y - y) < .75f) { taken += t.id; state = state.copy(taken = state.taken + t.id); pickup(t.kind) }
            }
            if (done || over) return
        }
        // Missiles: the warning follows you, then stops still just before it comes.
        val ms = ArrayList<JetMissile>()
        for (m in state.missiles) {
            var mm = m.copy(t = m.t + dt)
            if (mm.t < -.45f) mm = mm.copy(y = mm.y + (y - mm.y) * min(1f, dt * 3.5f))
            if (m.t < 0f && mm.t >= 0f) events += JetHappening(JetEvent.LAUNCH, y = mm.y)
            val ahead = missileAhead(mm)
            if (mm.t >= 0f && abs(ahead) < .5f && abs(mm.y - y) < JetRules.ME + .18f) { hit(JetEvent.BOOM, x, y); if (done || over) return; continue }
            if (ahead < -3f) { state = state.copy(dodged = state.dodged + 1); events += JetHappening(JetEvent.DODGE, count = state.dodged); continue }
            ms += mm
        }
        state = state.copy(missiles = ms)
        // Forget what is far behind.
        if (state.taken.size > 220) state = state.copy(taken = state.taken.filter { it / 1000 >= n0 - 1 }).also { taken.retainAll(it.taken.toSet()) }
        if (state.fired.size > 40) state = state.copy(fired = state.fired.filter { it / 1000 >= n0 - 1 }).also { fired.retainAll(it.fired.toSet()) }
        if (!state.endless && state.x >= JetRules.goal(state.level)) { done = true; events += JetHappening(JetEvent.GOAL, count = state.coins) }
    }

    private fun pickup(k: Int) {
        when (k) {
            JetRules.SHIELD -> { state = state.copy(shield = true); events += JetHappening(JetEvent.SHIELD) }
            JetRules.MAGNET -> { state = state.copy(magnet = 9f); events += JetHappening(JetEvent.MAGNET) }
            else -> { state = state.copy(ride = k, flip = false, vy = 0f); events += JetHappening(JetEvent.RIDE, count = k) }
        }
    }

    private fun hit(e: JetEvent, x: Float, y: Float) {
        val s = state; if (s.safe > 0f) return
        events += JetHappening(e, x, y)
        when {
            s.ride != 0 -> { state = s.copy(ride = 0, flip = false, safe = 1.4f, vy = -4f); events += JetHappening(JetEvent.RIDE_OFF) }
            s.shield -> { state = s.copy(shield = false, safe = 1.4f); events += JetHappening(JetEvent.SHIELD_POP) }
            s.endless -> { over = true; events += JetHappening(JetEvent.OVER, count = s.x.toInt()) }
            else -> state = s.copy(fails = s.fails + 1, safe = 1.8f)
        }
    }

    fun toState() = state
}
