package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Swing Hero: hold to shoot a rope to the hook ahead and swing from it; let go to fly. Hooks hang over the rooftops of
 * a city or the trees of a jungle; stars float along the way and rings give a burst of speed. Some hooks slide to and fro.
 * A level is a distance to cover. Touching the ground in a level costs a star: a bouncy awning throws you back up.
 * Endless ends at the first touch. Lengths in metres, up is +y, the ground is at 0.
 */
@Serializable data class SwingState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val x: Float = 0f, val y: Float = 9f, val vx: Float = 7f, val vy: Float = 3f,
    /** The hook the rope is tied to, or -1. */
    val hook: Int = -1, val rope: Float = 0f,
    val stars: Int = 0, val fails: Int = 0, val swings: Int = 0, val time: Float = 0f, val safe: Float = 0f, val boost: Float = 0f,
    val taken: List<Int> = emptyList(), val far: Float = 0f
) { val isUsable get() = level >= 1 && x.isFinite() && y.isFinite() && (endless || x < SwingRules.goal(level)) }

/** A hook, a star or a speed ring. A sliding hook moves [range] to each side. */
class SwingThing(val kind: Int, val id: Int, val x: Float, val y: Float, val range: Float = 0f, val speed: Float = 0f) {
    fun xAt(t: Float) = if (range > 0f) x + sin(t * speed) * range else x
}

enum class SwingEvent { SHOOT, GRAB, MISS, LET_GO, STAR, RING, BOUNCE, GOAL, OVER, FAR }
class SwingHappening(val event: SwingEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object SwingRules {
    const val G = 21f; const val REACH = 10.5f; const val CHUNK = 24f; const val MAX = 8.8f; const val GROUND = .55f; const val TOP = 17f
    const val HOOK = 0; const val STAR = 1; const val RING = 2
    fun goal(level: Int) = min(900f, 110f + level * 30f)
    fun hard(level: Int, endless: Boolean, x: Float) = if (endless) x / 180f else (level - 1) * .5f + x / 300f
    fun new(level: Int, endless: Boolean, seed: Int) = SwingState(level, endless, if (endless) seed else level * 3301 + 5)
    /** City on odd levels, jungle on even ones; Endless changes every 300 m. */
    fun jungle(level: Int, endless: Boolean, x: Float) = if (endless) (x / 300f).toInt() % 2 == 1 else level % 2 == 0

    /** One stretch of hooks, stars and rings. The first stretch starts close and easy. */
    fun chunk(seed: Int, level: Int, endless: Boolean, n: Int): List<SwingThing> {
        if (n < 0) return emptyList()
        val r = Random(seed * 7919L + n * 104729L); val out = ArrayList<SwingThing>(); var id = n * 1000
        // Hooks never further apart than MAX, counting how far sliding hooks can move away. A stretch starts at most
        // 1.5 m in, so the last hook of the stretch before is always placed close enough to it.
        val x0 = n * CHUNK; var x = x0 + (if (n == 0) 6f else 0f) + r.nextFloat() * 1.5f
        var lastGap = 99f; var prevRange = 0f; var first = true
        while (x < x0 + CHUNK) {
            val d = hard(level, endless, x)
            val y = 10.5f + r.nextFloat() * min(4.5f, 1.5f + d * .5f)
            val room = if (first) 0f else MAX - lastGap - prevRange
            val slide = d > 1.2f && r.nextFloat() < min(.35f, .08f + d * .04f) && room > 1f
            val range = if (slide) min(room, 1.2f + r.nextFloat() * 1.3f) else 0f
            out += SwingThing(HOOK, id++, x, y, range, if (slide) .9f + r.nextFloat() * .6f else 0f)
            // Stars where a swing passes low, or along the flight to the next hook.
            if (r.nextFloat() < .7f) { val sy = y - 5.5f - r.nextFloat() * 2f; out += SwingThing(STAR, id++, x + (r.nextFloat() - .3f) * 2f, sy.coerceAtLeast(2.2f)) }
            if (r.nextFloat() < .4f) for (k in 0 until 3) out += SwingThing(STAR, id++, x + 3f + k * .9f, y - 2.5f + k * .5f)
            var gap = min(4.6f + r.nextFloat() * min(4.2f, 1.2f + d * .55f), MAX - range)
            val toNext = x0 + CHUNK + 1.5f - x
            if (x + gap >= x0 + CHUNK && toNext > MAX - range) gap = max(4f, toNext / 2f)
            if (d > .6f && r.nextFloat() < .12f) out += SwingThing(RING, id++, x + gap * .55f, y - 3.5f)
            x += gap; lastGap = gap; prevRange = range; first = false
        }
        return out
    }
}

class SwingRun(start: SwingState) {
    var state = start; private set
    val events = ArrayList<SwingHappening>()
    var done = false; private set
    var over = false; private set
    private val cache = HashMap<Int, List<SwingThing>>()
    private val taken = HashSet(start.taken)
    val goal get() = SwingRules.goal(state.level)
    fun chunk(n: Int) = cache.getOrPut(n) { SwingRules.chunk(state.seed, state.level, state.endless, n) }.also { if (cache.size > 10) cache.keys.filter { it < n - 3 }.forEach(cache::remove) }
    fun isTaken(id: Int) = id in taken
    fun near(x: Float, ahead: Float = 30f): List<SwingThing> { val a = floor((x - 12f) / SwingRules.CHUNK).toInt(); val b = floor((x + ahead) / SwingRules.CHUNK).toInt(); return (a..b).flatMap { chunk(it) } }
    fun hookAt(id: Int): SwingThing? = chunk(id / 1000).firstOrNull { it.id == id }

    /** The hook a rope shot now would reach: one ahead and above, within reach, and not so close that the rope is a stub. */
    fun target(): SwingThing? {
        val s = state
        return near(s.x, SwingRules.REACH + 2f).filter { it.kind == SwingRules.HOOK }.filter { val hx = it.xAt(s.time); val dx = hx - s.x; val dy = it.y - s.y
            dy > .8f && dx > -1.5f && hypot(dx, dy) in 2.2f..SwingRules.REACH }.minByOrNull { val hx = it.xAt(s.time); abs(hx - s.x - 3.5f) + abs(it.y - s.y - 6f) * .3f }
    }

    /** Hold: shoot the rope. */
    fun grab() {
        if (done || over || state.hook >= 0) return
        val h = target()
        if (h == null) { events += SwingHappening(SwingEvent.MISS, state.x, state.y); return }
        val hx = h.xAt(state.time)
        state = state.copy(hook = h.id, rope = hypot(hx - state.x, h.y - state.y), swings = state.swings + 1)
        events += SwingHappening(SwingEvent.SHOOT, hx, h.y); events += SwingHappening(SwingEvent.GRAB, hx, h.y, state.swings)
    }

    /** Let go: fly on with the speed you have. */
    fun release() {
        if (state.hook < 0) return
        state = state.copy(hook = -1); events += SwingHappening(SwingEvent.LET_GO, state.x, state.y)
    }

    fun step(dt: Float) {
        if (done || over) return
        var s = state
        var vx = s.vx; var vy = s.vy - SwingRules.G * dt
        val h = if (s.hook >= 0) hookAt(s.hook) else null
        if (h != null) {
            val hx = h.xAt(s.time); val rx = s.x - hx; val ry = s.y - h.y; val d = hypot(rx, ry).coerceAtLeast(.01f)
            // Below the hook, a little push along the swing keeps it lively, as a real swinger pumps their legs.
            if (ry < 0f) { var tx = -ry / d; var ty = rx / d; if (tx * vx + ty * vy < 0f) { tx = -tx; ty = -ty }; val push = 4.2f * (-ry / d); vx += tx * push * dt; vy += ty * push * dt }
        }
        if (s.boost > 0f) vx += 9f * dt
        vx *= 1f - .015f * dt; val sp = hypot(vx, vy); if (sp > 24f) { vx *= 24f / sp; vy *= 24f / sp }
        var x = s.x + vx * dt; var y = s.y + vy * dt
        if (h != null) {
            val hx = h.xAt(s.time + dt); val rx = x - hx; val ry = y - h.y; val d = hypot(rx, ry)
            if (d > s.rope) { val nx = rx / d; val ny = ry / d; x = hx + nx * s.rope; y = h.y + ny * s.rope; val vr = vx * nx + vy * ny; if (vr > 0f) { vx -= nx * vr; vy -= ny * vr } }
        }
        if (y > SwingRules.TOP) { y = SwingRules.TOP; vy = min(vy, 0f) }
        s = s.copy(x = x, y = y, vx = vx, vy = vy, time = s.time + dt, safe = max(0f, s.safe - dt), boost = max(0f, s.boost - dt))
        // Stars and rings on the way.
        for (t in near(x, 3f)) { if (t.kind == SwingRules.HOOK || t.id in taken) continue
            val reach = if (t.kind == SwingRules.RING) 1.1f else .8f
            if (hypot(t.x - x, t.y - y) < reach) { taken += t.id; s = s.copy(taken = s.taken + t.id)
                if (t.kind == SwingRules.STAR) { s = s.copy(stars = s.stars + 1); events += SwingHappening(SwingEvent.STAR, t.x, t.y, s.stars) } else { s = s.copy(boost = .6f); events += SwingHappening(SwingEvent.RING, t.x, t.y) } } }
        if ((x / 100f).toInt() > (s.far / 100f).toInt()) { events += SwingHappening(SwingEvent.FAR, count = (x / 100f).toInt() * 100) }
        s = s.copy(far = max(s.far, x))
        // The ground.
        if (y < SwingRules.GROUND) {
            if (s.endless) { state = s.copy(y = SwingRules.GROUND); over = true; events += SwingHappening(SwingEvent.OVER, x, y, x.toInt()); return }
            s = s.copy(y = SwingRules.GROUND, vy = 15.5f, vx = max(vx, 6f), hook = -1, fails = if (s.safe > 0f) s.fails else s.fails + 1, safe = 1f)
            events += SwingHappening(SwingEvent.BOUNCE, x, 0f, s.fails)
        }
        if (s.taken.size > 120) { val keep = s.taken.filter { it / 1000 >= floor((x - 30f) / SwingRules.CHUNK).toInt() }; taken.retainAll(keep.toSet()); s = s.copy(taken = keep) }
        state = s
        if (!s.endless && s.x >= goal) { done = true; events += SwingHappening(SwingEvent.GOAL, count = s.stars) }
    }

    fun toState() = state
}
