package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rock Blaster: a little ship in a field of drifting rocks. Turn, thrust and fire; everything that leaves one side comes
 * back on the other. A big rock breaks in two middle ones, a middle one in two small ones, a small one into dust.
 * Saucers fly across now and then and shoot: the big one anywhere, the small one at you. Hyperspace jumps the ship to
 * a random place, which may be safe or may not.
 * The field is [W] by [H]; the ship points up at angle 0 and angles turn clockwise. A level is one wave to clear; a hit
 * costs a star and the ship comes back after a moment, shielded for a little while. Endless goes wave after wave with
 * three ships (one more at 10,000 points and every 10,000 after).
 */
@Serializable data class RockBody(val x: Float, val y: Float, val vx: Float, val vy: Float, val size: Int, val id: Int, val turn: Float = 0f, val spin: Float = 0f)
@Serializable data class RockShot(val x: Float, val y: Float, val vx: Float, val vy: Float, val life: Float, val foe: Boolean = false)
@Serializable data class RockSaucer(val x: Float, val y: Float, val vx: Float, val vy: Float, val small: Boolean, val fire: Float = 1f, val bend: Float = 1f)

@Serializable data class RockState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val wave: Int = 1,
    val x: Float = RockRules.W / 2, val y: Float = RockRules.H / 2, val vx: Float = 0f, val vy: Float = 0f, val angle: Float = 0f,
    val rocks: List<RockBody> = emptyList(), val shots: List<RockShot> = emptyList(), val saucer: RockSaucer? = null,
    val score: Int = 0, val lives: Int = 3, val fails: Int = 0, val dead: Float = 0f, val safe: Float = 2f, val hyper: Float = 0f, val cool: Float = 0f,
    val nextLife: Int = 10_000, val saucerIn: Float = 20f, val nextId: Int = 1, val calm: Float = 0f, val time: Float = 0f
) { val isUsable get() = level >= 1 && wave >= 1 && lives > 0 && x.isFinite() && y.isFinite() && (rocks.isNotEmpty() || calm > 0f) }

enum class RockEvent { SHOT, BREAK, SAUCER, SAUCER_SHOT, SAUCER_DOWN, SAUCER_GONE, HIT, BACK, HYPER, HYPER_BACK, WAVE, CLEAR, OVER, LIFE }
class RockHappening(val event: RockEvent, val x: Float = 0f, val y: Float = 0f, val size: Int = 0, val count: Int = 0)

object RockRules {
    const val W = 10f; const val H = 14f; const val SHIP = .3f
    const val TURN = 4.4f; const val PUSH = 10f; const val TOP = 7.5f; const val SHOT = 13f; const val SHOT_LIFE = .72f; const val MOST_SHOTS = 5
    fun radius(size: Int) = when (size) { 3 -> 1.0f; 2 -> .58f; else -> .32f }
    fun points(size: Int) = when (size) { 3 -> 20; 2 -> 50; else -> 100 }
    fun hard(level: Int, endless: Boolean, wave: Int) = if (endless) (wave - 1) * 1.2f else (level - 1).toFloat()
    fun bigRocks(d: Float) = min(9, 2 + ((d + 2f) / 2.2f).toInt())
    fun pace(d: Float) = .75f + min(.85f, d * .05f)
    /** Seconds before a saucer comes; none at all in the first levels. */
    fun saucerWait(d: Float) = if (d < 2f) 1e9f else max(8f, 22f - d * .8f)
    fun stars(fails: Int) = if (fails == 0) 3 else if (fails <= 2) 2 else 1

    /** The outline of a rock, the same every time for the same rock: [n] corners at these distances from its middle. */
    fun outline(id: Int, n: Int = 11): FloatArray { val r = Random(id * 7919 + 3); return FloatArray(n) { .72f + r.nextFloat() * .34f } }

    fun wave(d: Float, seed: Int, wave: Int, firstId: Int): List<RockBody> {
        val r = Random(seed * 131L + wave * 977L); val out = ArrayList<RockBody>(); val pace = pace(d)
        repeat(bigRocks(d)) { i ->
            // Along the edges, never near the ship in the middle.
            val edge = r.nextInt(4); val k = r.nextFloat()
            val x = when (edge) { 0 -> k * W; 1 -> W - .2f; 2 -> k * W; else -> .2f }; val y = when (edge) { 0 -> .2f; 1 -> k * H; 2 -> H - .2f; else -> k * H }
            val a = r.nextFloat() * 2 * PI.toFloat(); val v = (.6f + r.nextFloat() * .7f) * pace
            out += RockBody(x, y, cos(a) * v, sin(a) * v, 3, firstId + i, r.nextFloat() * 6.28f, (r.nextFloat() - .5f) * 1.2f)
        }
        return out
    }

    fun new(level: Int, endless: Boolean, seed: Int): RockState {
        val s = RockState(level, endless, if (endless) seed else level * 37 + 5)
        val d = hard(level, endless, 1); val rocks = wave(d, s.seed, 1, 1)
        return s.copy(rocks = rocks, nextId = rocks.size + 1, saucerIn = saucerWait(d))
    }

    /** Shortest way from a to b on a field that wraps. */
    fun gap(a: Float, b: Float, size: Float): Float { var d = b - a; if (d > size / 2) d -= size; if (d < -size / 2) d += size; return d }
    fun wrap(v: Float, size: Float) = ((v % size) + size) % size
}

class RockRun(start: RockState) {
    var state = start; private set
    val events = ArrayList<RockHappening>()
    var turning = 0; var thrusting = false; var firing = false
    var done = false; private set
    var over = false; private set
    private val rng = Random(start.seed * 17 + start.wave * 101 + (start.time * 100).toInt())
    private var reload = 0f
    val d get() = RockRules.hard(state.level, state.endless, state.wave)
    val alive get() = state.dead <= 0f && state.hyper <= 0f
    /** Where everything was a step ago, for smooth drawing. */
    var before = start; private set

    fun hyperspace() {
        val s = state; if (done || over || !alive || s.cool > 0f) return
        state = s.copy(hyper = .55f, cool = 1.2f, vx = 0f, vy = 0f); events += RockHappening(RockEvent.HYPER, s.x, s.y)
    }

    fun fire() {
        val s = state; if (!alive || done || over) return
        if (s.shots.count { !it.foe } >= RockRules.MOST_SHOTS) return
        val dx = sin(s.angle); val dy = -cos(s.angle)
        state = s.copy(shots = s.shots + RockShot(s.x + dx * .4f, s.y + dy * .4f, s.vx * .5f + dx * RockRules.SHOT, s.vy * .5f + dy * RockRules.SHOT, RockRules.SHOT_LIFE))
        events += RockHappening(RockEvent.SHOT, s.x, s.y)
    }

    fun step(dt: Float) {
        if (done || over) return
        before = state
        var s = state.copy(time = state.time + dt, safe = max(0f, state.safe - dt), cool = max(0f, state.cool - dt))
        // The ship.
        if (s.dead > 0f) { val t = s.dead - dt; s = if (t <= 0f) { if (s.endless && s.lives <= 0) { state = s.copy(dead = 0f); over = true; events += RockHappening(RockEvent.OVER, count = s.score); return }
                events += RockHappening(RockEvent.BACK); s.copy(dead = 0f, x = RockRules.W / 2, y = RockRules.H / 2, vx = 0f, vy = 0f, angle = 0f, safe = 2.6f) } else s.copy(dead = t) }
        else if (s.hyper > 0f) { val t = s.hyper - dt; s = if (t <= 0f) { val nx = .8f + rng.nextFloat() * (RockRules.W - 1.6f); val ny = .8f + rng.nextFloat() * (RockRules.H - 1.6f); events += RockHappening(RockEvent.HYPER_BACK, nx, ny); s.copy(hyper = 0f, x = nx, y = ny) } else s.copy(hyper = t) }
        else {
            val a = s.angle + turning * RockRules.TURN * dt
            var vx = s.vx; var vy = s.vy
            if (thrusting) { vx += sin(a) * RockRules.PUSH * dt; vy -= cos(a) * RockRules.PUSH * dt }
            val drag = 1f - .55f * dt; vx *= drag; vy *= drag
            val v = hypot(vx, vy); if (v > RockRules.TOP) { vx *= RockRules.TOP / v; vy *= RockRules.TOP / v }
            s = s.copy(angle = a, vx = vx, vy = vy, x = RockRules.wrap(s.x + vx * dt, RockRules.W), y = RockRules.wrap(s.y + vy * dt, RockRules.H))
        }
        state = s
        reload -= dt; if (firing && reload <= 0f && alive) { fire(); reload = .2f }
        s = state
        // Rocks drift and turn.
        var rocks = s.rocks.map { it.copy(x = RockRules.wrap(it.x + it.vx * dt, RockRules.W), y = RockRules.wrap(it.y + it.vy * dt, RockRules.H), turn = it.turn + it.spin * dt) }
        // Shots fly and fade.
        var shots = s.shots.mapNotNull { q -> val l = q.life - dt; if (l <= 0f) null else q.copy(x = RockRules.wrap(q.x + q.vx * dt, RockRules.W), y = RockRules.wrap(q.y + q.vy * dt, RockRules.H), life = l) }
        // The saucer.
        var saucer = s.saucer; var saucerIn = s.saucerIn - dt; var nextId = s.nextId; var score = s.score
        if (saucer == null && saucerIn <= 0f && rocks.isNotEmpty()) {
            val small = d >= 7f && rng.nextFloat() < min(.7f, .2f + d * .04f); val left = rng.nextBoolean(); val sp = if (small) 2.6f else 1.8f
            saucer = RockSaucer(if (left) -.4f else RockRules.W + .4f, 1.5f + rng.nextFloat() * (RockRules.H - 3f), if (left) sp else -sp, 0f, small, 1.2f, 1.5f)
            events += RockHappening(RockEvent.SAUCER, saucer.x, saucer.y, if (small) 1 else 0)
        }
        if (saucer != null) {
            var q = saucer.copy(x = saucer.x + saucer.vx * dt, y = RockRules.wrap(saucer.y + saucer.vy * dt, RockRules.H), fire = saucer.fire - dt, bend = saucer.bend - dt)
            if (q.bend <= 0f) q = q.copy(vy = listOf(-1.4f, 0f, 1.4f)[rng.nextInt(3)], bend = .8f + rng.nextFloat() * 1.2f)
            if (q.fire <= 0f) {
                val aim = if (q.small && alive) { val miss = max(.05f, .5f - d * .02f); atan2(RockRules.gap(q.y, s.y, RockRules.H), RockRules.gap(q.x, s.x, RockRules.W)) + (rng.nextFloat() - .5f) * 2 * miss } else rng.nextFloat() * 2 * PI.toFloat()
                shots = shots + RockShot(q.x, q.y, cos(aim) * 6f, sin(aim) * 6f, 1.5f, true); q = q.copy(fire = if (q.small) max(.7f, 1.4f - d * .03f) else 1.3f)
                events += RockHappening(RockEvent.SAUCER_SHOT, q.x, q.y)
            }
            saucer = if (q.x < -.6f || q.x > RockRules.W + .6f) { events += RockHappening(RockEvent.SAUCER_GONE); saucerIn = RockRules.saucerWait(d); null } else q
        }
        // Shots meet rocks and the saucer.
        val keptShots = ArrayList<RockShot>(); val broken = ArrayList<RockBody>(); val born = ArrayList<RockBody>()
        for (q in shots) {
            var used = false
            for (rk in rocks) { if (rk in broken) continue; val rr = RockRules.radius(rk.size)
                if (hypot(RockRules.gap(rk.x, q.x, RockRules.W), RockRules.gap(rk.y, q.y, RockRules.H)) < rr * .95f) { used = true; broken += rk; if (!q.foe) score = addPoints(score, RockRules.points(rk.size)); born += split(rk, q, nextId); nextId += 2; break } }
            if (!used && !q.foe && saucer != null && hypot(saucer.x - q.x, saucer.y - q.y) < (if (saucer.small) .36f else .52f)) {
                used = true; score = addPoints(score, if (saucer.small) 1000 else 200); events += RockHappening(RockEvent.SAUCER_DOWN, saucer.x, saucer.y, count = if (saucer.small) 1000 else 200); saucer = null; saucerIn = RockRules.saucerWait(d) }
            if (!used) keptShots += q
        }
        // The saucer meets rocks.
        if (saucer != null) for (rk in rocks) { if (rk in broken) continue
            if (hypot(RockRules.gap(rk.x, saucer!!.x, RockRules.W), RockRules.gap(rk.y, saucer!!.y, RockRules.H)) < RockRules.radius(rk.size) + .35f) {
                broken += rk; born += split(rk, null, nextId); nextId += 2; events += RockHappening(RockEvent.SAUCER_DOWN, saucer!!.x, saucer!!.y); saucer = null; saucerIn = RockRules.saucerWait(d); break } }
        for (rk in broken) events += RockHappening(RockEvent.BREAK, rk.x, rk.y, rk.size, rocks.size)
        rocks = rocks.filter { it !in broken } + born; shots = keptShots
        state = s.copy(rocks = rocks, shots = shots, saucer = saucer, saucerIn = saucerIn, nextId = nextId, score = score)
        if (score >= state.nextLife && state.endless) { state = state.copy(lives = state.lives + 1, nextLife = state.nextLife + 10_000); events += RockHappening(RockEvent.LIFE, count = state.lives) }
        // The ship meets rocks, saucer and saucer shots.
        if (alive && state.safe <= 0f) {
            val me = state; var hit = false
            for (rk in me.rocks) if (hypot(RockRules.gap(rk.x, me.x, RockRules.W), RockRules.gap(rk.y, me.y, RockRules.H)) < RockRules.radius(rk.size) * .88f + RockRules.SHIP * .8f) { hit = true; state = state.copy(rocks = state.rocks - rk + split(rk, null, state.nextId), nextId = state.nextId + 2); events += RockHappening(RockEvent.BREAK, rk.x, rk.y, rk.size); break }
            if (!hit) me.shots.firstOrNull { it.foe && hypot(RockRules.gap(it.x, me.x, RockRules.W), RockRules.gap(it.y, me.y, RockRules.H)) < RockRules.SHIP }?.let { hit = true; state = state.copy(shots = state.shots - it) }
            if (!hit) me.saucer?.let { if (hypot(it.x - me.x, it.y - me.y) < .6f) { hit = true; state = state.copy(saucer = null, saucerIn = RockRules.saucerWait(d)); events += RockHappening(RockEvent.SAUCER_DOWN, it.x, it.y) } }
            if (hit) { events += RockHappening(RockEvent.HIT, me.x, me.y); state = if (me.endless) state.copy(lives = state.lives - 1, dead = 1.6f) else state.copy(fails = state.fails + 1, dead = 1.6f) }
        }
        // A cleared wave.
        if (state.rocks.isEmpty() && state.calm <= 0f) {
            if (!state.endless) { done = true; events += RockHappening(RockEvent.CLEAR, count = state.score); return }
            state = state.copy(calm = 2.2f, saucer = null, shots = state.shots.filter { !it.foe }); events += RockHappening(RockEvent.CLEAR, count = state.wave)
        }
        if (state.calm > 0f) { val c = state.calm - dt
            if (c <= 0f) { val w = state.wave + 1; val dd = RockRules.hard(state.level, true, w); val rocks2 = RockRules.wave(dd, state.seed, w, state.nextId)
                state = state.copy(calm = 0f, wave = w, rocks = rocks2, nextId = state.nextId + rocks2.size, saucerIn = RockRules.saucerWait(dd), safe = max(state.safe, 1.2f)); events += RockHappening(RockEvent.WAVE, count = w) }
            else state = state.copy(calm = c) }
    }

    private fun addPoints(score: Int, p: Int) = score + p

    /** Two smaller rocks fly apart where a rock broke, a little faster than it was; a small rock just turns to dust. */
    private fun split(rk: RockBody, by: RockShot?, id: Int): List<RockBody> {
        if (rk.size <= 1) return emptyList()
        val base = atan2(by?.vy ?: rk.vy, by?.vx ?: rk.vx); val v = hypot(rk.vx, rk.vy) * 1.15f + .5f * RockRules.pace(d)
        return List(2) { i -> val a = base + (if (i == 0) 1f else -1f) * (.6f + rng.nextFloat() * .7f); val vv = v * (.85f + rng.nextFloat() * .4f)
            RockBody(rk.x, rk.y, cos(a) * vv, sin(a) * vv, rk.size - 1, id + i, rng.nextFloat() * 6.28f, (rng.nextFloat() - .5f) * 2.4f) }
    }

    fun toState() = state
}
