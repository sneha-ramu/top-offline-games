package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Paper Plane: glide a paper plane through a house and out into the garden. Hold to lift the nose (you climb but slow
 * down), let go to dip it (you sink but speed up). Warm air over radiators and sunny paving lifts you; ceiling fans blow
 * you down; shelves, lamps, plants and a playful cat are in the way. Touching anything, or the floor, refolds the plane
 * at the last paper flag. A level is a distance; Endless gives three sheets of paper. Lengths in metres, up is +y.
 */
@Serializable data class PlaneState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val x: Float = 1f, val y: Float = 8f, val speed: Float = 7.5f, val pitch: Float = 0f,
    val stars: Int = 0, val fails: Int = 0, val sheets: Int = PlaneRules.SHEETS, val time: Float = 0f, val safe: Float = 0f,
    val check: Float = 0f, val misses: Int = 0, val taken: List<Int> = emptyList(), val far: Float = 0f
) { val isUsable get() = level >= 1 && x.isFinite() && y.isFinite() && sheets > 0 && (endless || x < PlaneRules.goal(level)) }

/** Something in the house or garden. Boxes are [x0]..[x1] by [y0]..[y1]; a cat's paw reaches [reach] above its box. */
class PlaneThing(val kind: Int, val id: Int, val x0: Float, val x1: Float, val y0: Float, val y1: Float, val reach: Float = 0f) {
    val cx get() = (x0 + x1) / 2
}

enum class PlaneEvent { WARM, STAR, BUMP, FLOOR, CHECK, BREEZE, GOAL, OVER, FAR, STALL }
class PlaneHappening(val event: PlaneEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object PlaneRules {
    const val CEIL = 12f; const val CHUNK = 30f; const val R = .3f; const val SHEETS = 3; const val SINK = .85f
    const val VENT = 0; const val FLOOR_THING = 1; const val HANG = 2; const val SHELF = 3; const val FAN = 4; const val CAT = 5; const val STAR = 6
    fun goal(level: Int) = min(800f, 120f + 30f * level)
    fun hard(level: Int, endless: Boolean, x: Float) = if (endless) x / 200f else (level - 1) * .45f + x / 400f
    fun new(level: Int, endless: Boolean, seed: Int) = PlaneState(level, endless, if (endless) seed else level * 6007 + 11)
    /** Living room, kitchen, then out into the garden, and round again. */
    fun room(x: Float) = (floor(x / CHUNK).toInt() / 3).mod(3)
    fun inside(x: Float) = room(x) != 2

    /** One stretch: a warm patch, a few things in the way (never closing the gap), stars along a good line. */
    fun chunk(seed: Int, level: Int, endless: Boolean, n: Int): List<PlaneThing> {
        if (n < 0) return emptyList()
        val r = Random(seed * 7919L + n * 104729L); val out = ArrayList<PlaneThing>(); var id = n * 1000
        val x0 = n * CHUNK; val d = hard(level, endless, x0); val indoor = inside(x0)
        // Warm air, somewhere in the first two thirds, narrower and weaker as it gets harder.
        val vw = max(3f, 4.6f - d * .25f); val vx = x0 + 6f + r.nextFloat() * 10f
        out += PlaneThing(VENT, id++, vx, vx + vw, 0f, CEIL, reach = max(4.4f, 6.2f - d * .3f))
        // Things in the way, spaced out. The first stretch of a level starts clear.
        val count = if (n == 0) 0 else min(4, 1 + (d * .9f).toInt() + r.nextInt(2))
        val slots = (0 until 5).shuffled(r).take(count).sorted()
        for (s in slots) {
            val x = x0 + 4f + s * 5.4f + r.nextFloat() * 1.2f
            if (x + 2f > vx - .5f && x < vx + vw + .5f) continue
            val roll = r.nextFloat()
            // Just past warm air the plane is still high and coming down, so only low things stand there.
            val afterWarm = x >= vx + vw - .5f && x < vx + vw + 11f
            val kind = when { indoor && roll < .22f + min(.1f, d * .03f) && d > .5f -> FAN; roll < .38f && d > 1f -> CAT; roll < .6f || afterWarm -> FLOOR_THING; roll < .8f -> HANG; else -> SHELF }
            when (kind) {
                FLOOR_THING -> { val w = 1.2f + r.nextFloat() * 1.4f; out += PlaneThing(FLOOR_THING, id++, x, x + w, 0f, 2.4f + r.nextFloat() * min(2.8f, 1.4f + d * .5f)) }
                CAT -> { val w = 1.8f; val top = 2.2f + r.nextFloat() * 1.6f; out += PlaneThing(CAT, id++, x, x + w, 0f, top, reach = 2.2f) }
                HANG -> { val w = 1f + r.nextFloat() * .8f; out += PlaneThing(HANG, id++, x, x + w, CEIL - 2.4f - r.nextFloat() * min(3f, 1f + d * .5f), CEIL) }
                SHELF -> { val w = 2f + r.nextFloat() * 1.5f; val y = 4f + r.nextFloat() * 3.5f; out += PlaneThing(SHELF, id++, x, x + w, y, y + .45f) }
                FAN -> { val w = 2.6f; out += PlaneThing(FAN, id++, x, x + w, CEIL - 1.6f, CEIL, reach = 4.5f + min(1.5f, d * .4f)) }
            }
        }
        // Stars: a small arc over warm air and single stars in the open gaps.
        for (k in 0 until 3) { val sx = vx + vw * (k + .5f) / 3f; out += PlaneThing(STAR, id++, sx, sx, 6.5f + k * 1.1f, 6.5f + k * 1.1f) }
        for (k in 0 until 2) { val sx = x0 + 5f + r.nextFloat() * 22f; val sy = 3f + r.nextFloat() * 6.5f
            if (out.none { it.kind != STAR && it.kind != VENT && it.kind != FAN && sx in it.x0 - .8f..it.x1 + .8f && sy in it.y0 - .8f..it.y1 + it.reach + .8f }) out += PlaneThing(STAR, id++, sx, sx, sy, sy) }
        return out
    }
}

class PlaneRun(start: PlaneState) {
    var state = start; private set
    val events = ArrayList<PlaneHappening>()
    var done = false; private set
    var over = false; private set
    /** True while the screen or key is held: nose up. */
    var lift = false
    private val cache = HashMap<Int, List<PlaneThing>>()
    private val taken = HashSet(start.taken)
    var wasWarm = false; private set
    var inFan = false; private set
    val goal get() = PlaneRules.goal(state.level)
    fun chunk(n: Int) = cache.getOrPut(n) { PlaneRules.chunk(state.seed, state.level, state.endless, n) }.also { if (cache.size > 10) cache.keys.filter { it < n - 3 }.forEach(cache::remove) }
    fun near(x: Float, ahead: Float = 30f): List<PlaneThing> { val a = floor((x - 8f) / PlaneRules.CHUNK).toInt(); val b = floor((x + ahead) / PlaneRules.CHUNK).toInt(); return (a..b).flatMap { chunk(it) } }
    fun isTaken(id: Int) = id in taken
    /** Is the cat's paw up just now? Each cat bats in its own rhythm. */
    fun pawUp(t: PlaneThing, time: Float) = ((time + t.id * .37f) % 2.6f) < .8f

    fun step(dt: Float) {
        if (done || over) return
        var s = state
        // Nose up while held, gently down when not; a plane that gets too slow drops its nose.
        val stall = s.speed < 4f
        val target = if (lift && !stall) .46f else -.17f
        var pitch = s.pitch + (target - s.pitch) * min(1f, dt * 3.4f)
        var speed = (s.speed + (-9f * sin(pitch) - .25f * (s.speed - 7.5f)) * dt).coerceIn(3f, 15f)
        var vy = speed * sin(pitch) - PlaneRules.SINK; val vx = speed * cos(pitch)
        var warm = false; var fan = false
        for (t in near(s.x, 4f)) when (t.kind) {
            PlaneRules.VENT -> if (s.x in t.x0..t.x1) { vy += t.reach * ((PlaneRules.CEIL - .5f - s.y) / 3.5f).coerceIn(.15f, 1f); warm = true }
            PlaneRules.FAN -> if (s.x in t.x0 - .3f..t.x1 + .3f) { vy -= t.reach; fan = true }
        }
        if (warm && !wasWarm) events += PlaneHappening(PlaneEvent.WARM, s.x, s.y)
        wasWarm = warm; inFan = fan
        var x = s.x + vx * dt; var y = s.y + vy * dt
        if (y > PlaneRules.CEIL - PlaneRules.R) { y = PlaneRules.CEIL - PlaneRules.R; pitch = min(pitch, 0f) }
        s = s.copy(x = x, y = y, speed = speed, pitch = pitch, time = s.time + dt, safe = max(0f, s.safe - dt))
        // Stars.
        for (t in near(x, 2f)) if (t.kind == PlaneRules.STAR && t.id !in taken && hypot(t.x0 - x, t.y0 - y) < .75f) {
            taken += t.id; s = s.copy(stars = s.stars + 1, taken = s.taken + t.id); events += PlaneHappening(PlaneEvent.STAR, t.x0, t.y0, s.stars) }
        // Paper flags at the start of every stretch.
        val flag = floor(x / PlaneRules.CHUNK) * PlaneRules.CHUNK
        if (flag > s.check) { s = s.copy(check = flag, misses = 0); events += PlaneHappening(PlaneEvent.CHECK, flag, 0f, (flag / PlaneRules.CHUNK).toInt()) }
        if ((x / 100f).toInt() > (s.far / 100f).toInt()) events += PlaneHappening(PlaneEvent.FAR, count = (x / 100f).toInt() * 100)
        s = s.copy(far = max(s.far, x))
        // Bumps.
        if (s.safe <= 0f) {
            val hit = near(x, 3f).firstOrNull { t -> when (t.kind) {
                PlaneRules.FLOOR_THING, PlaneRules.HANG, PlaneRules.SHELF -> boxHit(t.x0, t.x1, t.y0, t.y1, x, y)
                PlaneRules.FAN -> boxHit(t.x0, t.x1, t.y0 + .9f, t.y1, x, y)
                PlaneRules.CAT -> boxHit(t.x0, t.x1, t.y0, t.y1 + .9f, x, y) || (pawUp(t, s.time) && boxHit(t.x0 + .2f, t.x1 - .2f, t.y1, t.y1 + t.reach, x, y))
                else -> false } }
            val floor = y < PlaneRules.R + .05f
            if (hit != null || floor) { state = s; bump(if (hit != null) PlaneEvent.BUMP else PlaneEvent.FLOOR, hit?.kind ?: -1); return }
        } else if (y < PlaneRules.R) { y = PlaneRules.R; s = s.copy(y = y, pitch = max(s.pitch, .2f)) }
        if (s.taken.size > 120) { val keep = s.taken.filter { it / 1000 >= floor((x - 20f) / PlaneRules.CHUNK).toInt() }; taken.retainAll(keep.toSet()); s = s.copy(taken = keep) }
        state = s
        if (!s.endless && s.x >= goal) { done = true; events += PlaneHappening(PlaneEvent.GOAL, count = s.stars) }
    }

    private fun boxHit(x0: Float, x1: Float, y0: Float, y1: Float, x: Float, y: Float): Boolean {
        val cx = x.coerceIn(x0, x1); val cy = y.coerceIn(y0, y1); return hypot(cx - x, cy - y) < PlaneRules.R
    }

    /** Refold the plane at the last paper flag. Three bumps at the same flag and a breeze carries the flag on. */
    private fun bump(why: PlaneEvent, kind: Int) {
        var s = state
        events += PlaneHappening(why, s.x, s.y, kind)
        if (s.endless) {
            val left = s.sheets - 1
            if (left <= 0) { state = s.copy(sheets = 0); over = true; events += PlaneHappening(PlaneEvent.OVER, s.x, s.y, s.far.toInt()); return }
            s = s.copy(sheets = left)
        } else s = s.copy(fails = s.fails + 1)
        var check = s.check; var misses = s.misses + 1
        if (!s.endless && misses >= 3) { check += PlaneRules.CHUNK; misses = 0; events += PlaneHappening(PlaneEvent.BREEZE, check, 0f) }
        state = s.copy(x = check + 1f, y = 8.5f, speed = 8f, pitch = 0f, safe = 1.4f, check = check, misses = misses)
        lift = false
    }

    fun toState() = state
}
