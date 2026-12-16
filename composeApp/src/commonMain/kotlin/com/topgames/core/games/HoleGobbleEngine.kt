package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Hole Gobble: steer a hole round a tiny town. Anything small enough to fit drops in, and the hole grows with all it eats,
 * from people and cones up to cars, houses and towers. A level asks for a share of the town before the clock runs out;
 * from level 4 other holes roam the town eating too, and a hole much bigger than one of them can swallow it (it comes
 * back small somewhere else). Endless has no clock: eat most of a town and the next, bigger one is built around you.
 * The town is [W] by [H] units, y downwards. Things are kept as the town's seed plus what has been eaten.
 */
@Serializable data class HoleBody(val x: Float, val y: Float, val r: Float, val eaten: Float = 0f, val aimX: Float = -1f, val aimY: Float = -1f, val think: Float = 0f)

@Serializable data class HoleState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val town: Int = 1,
    val me: HoleBody = HoleBody(HoleRules.W / 2, HoleRules.H * .62f, HoleRules.START),
    val rivals: List<HoleBody> = emptyList(),
    /** Index of each thing that is gone, and by whom (0 me, 1.. a rival). */
    val gone: List<Int> = emptyList(), val by: List<Int> = emptyList(),
    val time: Float = 0f, val points: Int = 0, val swallowed: Int = 0
) { val isUsable get() = level >= 1 && town >= 1 && me.r >= HoleRules.START * .99f && me.x.isFinite() && me.y.isFinite() && time.isFinite() && gone.size == by.size && (endless || time < HoleRules.clock(level)) }

enum class HoleEvent { EAT, RIVAL_EAT, SWALLOW, GROW, GOAL, TIME, TOWN }
class HoleHappening(val event: HoleEvent, val thing: Int = -1, val who: Int = 0, val count: Int = 0)

/** Things in the town, smallest to largest. */
enum class HoleKind(val size: Float, val worth: Int) {
    PERSON(.12f, 1), CONE(.1f, 1), HYDRANT(.11f, 1), BIN(.14f, 1), FLOWERS(.18f, 1), BENCH(.26f, 2), BIKE(.24f, 2), LAMP(.12f, 1),
    BUSH(.3f, 2), TREE(.46f, 3), CAR(.5f, 4), STALL(.55f, 4), VAN(.62f, 5), BUS(.95f, 8), HOUSE(1.05f, 10), SHOP(1.25f, 12), BLOCK(1.7f, 18), TOWER(2.3f, 30), FOUNTAIN(1.1f, 10)
}
class HoleThing(val kind: HoleKind, val x: Float, val y: Float, val size: Float, val turn: Float, val tint: Int)

object HoleRules {
    const val W = 22f; const val H = 36f; const val START = .38f; const val GROW = .16f; const val FIT = .9f
    val streetsX = listOf(5.5f, 11f, 16.5f); val streetsY = listOf(6f, 12.5f, 19f, 25.5f, 32f); const val ROAD = .9f; const val WALK = 1.35f
    fun clock(level: Int) = if (level <= 2) 120f else 100f
    fun rivalCount(level: Int) = if (level < 4) 0 else min(3, 1 + (level - 4) / 4)
    /** Share of the whole town (by size) needed to win. */
    fun goal(level: Int) = (min(.62f, .38f + level * .02f) - rivalCount(level) * .06f)
    fun speed(r: Float) = 3.4f + r * 1.1f

    /** The town: a grid of streets with pavements, blocks of houses and shops, a park, and things on every pavement. */
    fun town(seed: Int, town: Int): List<HoleThing> {
        val r = Random(seed * 3571L + town * 811L); val out = ArrayList<HoleThing>()
        fun put(k: HoleKind, x: Float, y: Float, s: Float = 1f, turn: Float = r.nextFloat() * 360f) { if (x in .3f..W - .3f && y in .3f..H - .3f) out += HoleThing(k, x, y, k.size * s, turn, r.nextInt(6)) }
        // Cars, vans, bikes and buses on the streets.
        for (sx in streetsX) { var y = .8f + r.nextFloat(); while (y < H - .8f) { if (streetsY.none { kotlin.math.abs(it - y) < 1.2f }) { val k = listOf(HoleKind.CAR, HoleKind.CAR, HoleKind.VAN, HoleKind.BIKE, HoleKind.CAR, HoleKind.BUS)[r.nextInt(6)]; put(k, sx + (if (r.nextBoolean()) -.45f else .45f), y, turn = 90f) }; y += 1.6f + r.nextFloat() * 2.4f } }
        for (sy in streetsY) { var x = .8f + r.nextFloat(); while (x < W - .8f) { if (streetsX.none { kotlin.math.abs(it - x) < 1.2f }) { val k = listOf(HoleKind.CAR, HoleKind.CAR, HoleKind.VAN, HoleKind.BIKE, HoleKind.BUS)[r.nextInt(5)]; put(k, x, sy + (if (r.nextBoolean()) -.45f else .45f), turn = 0f) }; x += 1.6f + r.nextFloat() * 2.4f } }
        // Blocks between the streets: a park in one, houses and shops round the rest, a tower or two in the middle.
        val xs = listOf(0f) + streetsX + listOf(W); val ys = listOf(0f) + streetsY + listOf(H)
        val park = r.nextInt((xs.size - 1) * (ys.size - 1))
        var b = 0
        for (bx in 0 until xs.size - 1) for (by in 0 until ys.size - 1) {
            val x0 = xs[bx] + 1.35f; val x1 = xs[bx + 1] - 1.35f; val y0 = ys[by] + 1.35f; val y1 = ys[by + 1] - 1.35f
            if (x1 <= x0 || y1 <= y0) { b++; continue }
            val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
            if (b == park) {
                put(HoleKind.FOUNTAIN, cx, cy)
                repeat(10) { put(if (r.nextFloat() < .6f) HoleKind.TREE else HoleKind.BUSH, x0 + r.nextFloat() * (x1 - x0), y0 + r.nextFloat() * (y1 - y0), .8f + r.nextFloat() * .4f) }
                repeat(8) { put(listOf(HoleKind.PERSON, HoleKind.BENCH, HoleKind.FLOWERS, HoleKind.PERSON)[it % 4], x0 + r.nextFloat() * (x1 - x0), y0 + r.nextFloat() * (y1 - y0)) }
            } else {
                val big = (x1 - x0) > 2.6f && (y1 - y0) > 3.2f && r.nextFloat() < .55f + town * .05f
                if (big) put(if (r.nextFloat() < .35f) HoleKind.TOWER else HoleKind.BLOCK, cx, cy, .9f + r.nextFloat() * .15f)
                else put(if (r.nextBoolean()) HoleKind.SHOP else HoleKind.HOUSE, cx, cy)
                // Houses round the edge of the block.
                var t = 0f; val per = 2 * ((x1 - x0) + (y1 - y0))
                while (t < per) { val (hx, hy) = when { t < x1 - x0 -> x0 + t to y0; t < (x1 - x0) + (y1 - y0) -> x1 to y0 + (t - (x1 - x0)); t < 2 * (x1 - x0) + (y1 - y0) -> x1 - (t - (x1 - x0) - (y1 - y0)) to y1; else -> x0 to y1 - (t - 2 * (x1 - x0) - (y1 - y0)) }
                    if (hypot(hx - cx, hy - cy) > (if (big) 2.4f else 1.9f)) put(if (r.nextFloat() < .25f) HoleKind.TREE else if (r.nextFloat() < .2f) HoleKind.STALL else HoleKind.HOUSE, hx, hy, .7f + r.nextFloat() * .2f)
                    t += 1.5f + r.nextFloat() * .8f }
            }
            b++
        }
        // Pavements: people, cones, bins, lamps and hydrants along every street.
        for (sx in streetsX) for (side in listOf(-1.15f, 1.15f)) { var y = .4f; while (y < H - .4f) { put(listOf(HoleKind.PERSON, HoleKind.PERSON, HoleKind.LAMP, HoleKind.BIN, HoleKind.HYDRANT, HoleKind.CONE, HoleKind.PERSON, HoleKind.BENCH, HoleKind.FLOWERS)[r.nextInt(9)], sx + side + (r.nextFloat() - .5f) * .15f, y); y += .45f + r.nextFloat() * .7f } }
        for (sy in streetsY) for (side in listOf(-1.15f, 1.15f)) { var x = .4f; while (x < W - .4f) { put(listOf(HoleKind.PERSON, HoleKind.PERSON, HoleKind.LAMP, HoleKind.BIN, HoleKind.HYDRANT, HoleKind.CONE, HoleKind.PERSON, HoleKind.FLOWERS)[r.nextInt(8)], x, sy + side + (r.nextFloat() - .5f) * .15f); x += .45f + r.nextFloat() * .7f } }
        return out
    }

    fun mass(t: HoleThing) = t.size * t.size

    fun new(level: Int, endless: Boolean, seed: Int): HoleState {
        val s = if (endless) seed else level * 71 + 3; val r = Random(s + 99)
        val rivals = List(if (endless) 0 else rivalCount(level)) { i -> HoleBody(W * (.2f + .6f * ((i + 1) % 3) / 2f), H * (.15f + .25f * i), START * 1.1f, think = r.nextFloat()) }
        return HoleState(level, endless, s, rivals = rivals)
    }
}

class HoleRun(start: HoleState) {
    var state = start; private set
    val events = ArrayList<HoleHappening>()
    var things = HoleRules.town(start.seed, start.town); private set
    private var goneSet = HashSet(start.gone)
    val total = things.sumOf { HoleRules.mass(it).toDouble() }.toFloat()
    private var mine = start.gone.indices.filter { start.by[it] == 0 }.sumOf { HoleRules.mass(things[start.gone[it]]).toDouble() }.toFloat()
    var done = false; private set
    var timeUp = false; private set
    /** Where the hole is told to go: a direction and how hard, 0..1. */
    var dirX = 0f; var dirY = 0f
    fun isGone(i: Int) = i in goneSet
    val share get() = mine / total
    val left get() = HoleRules.clock(state.level) - state.time

    fun step(dt: Float) {
        if (done || timeUp) return
        var s = state.copy(time = state.time + dt)
        // Move my hole.
        val len = hypot(dirX, dirY); val sp = HoleRules.speed(s.me.r) * min(1f, len)
        var me = s.me
        if (len > .01f) me = me.copy(x = (me.x + dirX / len * sp * dt).coerceIn(me.r * .5f, HoleRules.W - me.r * .5f), y = (me.y + dirY / len * sp * dt).coerceIn(me.r * .5f, HoleRules.H - me.r * .5f))
        s = s.copy(me = me); state = s
        eat(0)
        // The other holes wander to whatever they can eat nearest them.
        for (k in state.rivals.indices) { moveRival(k, dt); eat(k + 1) }
        // A hole much bigger than another swallows it; it comes back small far away.
        val my = state.me
        for ((k, rv) in state.rivals.withIndex()) if (my.r > rv.r * 1.3f && hypot(my.x - rv.x, my.y - rv.y) < my.r - rv.r * .5f) {
            val rng = Random(state.seed + state.swallowed * 31 + k); val nx = if (my.x > HoleRules.W / 2) HoleRules.W * .15f else HoleRules.W * .85f; val ny = HoleRules.H * (.15f + .7f * rng.nextFloat())
            val grow = kotlin.math.sqrt(my.r * my.r + HoleRules.GROW * rv.r * rv.r * .5f)
            state = state.copy(me = my.copy(r = grow, eaten = my.eaten + rv.r), rivals = state.rivals.toMutableList().also { it[k] = HoleBody(nx, ny, HoleRules.START * 1.1f) }, points = state.points + 25, swallowed = state.swallowed + 1)
            events += HoleHappening(HoleEvent.SWALLOW, who = k + 1)
        }
        if (!state.endless && share >= HoleRules.goal(state.level)) { done = true; events += HoleHappening(HoleEvent.GOAL, count = state.points); return }
        if (state.endless && share >= .8f) nextTown()
        if (!state.endless && state.time >= HoleRules.clock(state.level)) { timeUp = true; state = state.copy(time = HoleRules.clock(state.level) - .001f); events += HoleHappening(HoleEvent.TIME, count = state.points) }
    }

    private fun body(who: Int) = if (who == 0) state.me else state.rivals[who - 1]
    private fun setBody(who: Int, b: HoleBody) { state = if (who == 0) state.copy(me = b) else state.copy(rivals = state.rivals.toMutableList().also { it[who - 1] = b }) }

    private fun eat(who: Int) {
        var b = body(who); var ate = false
        for ((i, t) in things.withIndex()) {
            if (t.size > b.r * HoleRules.FIT || i in goneSet) continue
            if (kotlin.math.abs(t.x - b.x) > b.r || kotlin.math.abs(t.y - b.y) > b.r) continue
            if (hypot(t.x - b.x, t.y - b.y) > b.r - t.size * .35f) continue
            goneSet.add(i); ate = true
            val before = b.r
            b = b.copy(r = sqrt(b.r * b.r + HoleRules.GROW * t.size * t.size), eaten = b.eaten + t.kind.worth)
            state = state.copy(gone = state.gone + i, by = state.by + who, points = if (who == 0) state.points + t.kind.worth else state.points)
            if (who == 0) { mine += HoleRules.mass(t); events += HoleHappening(HoleEvent.EAT, i, 0, t.kind.worth)
                // Each time the hole can fit a new kind of thing, say so.
                if (HoleKind.entries.any { it.size > before * HoleRules.FIT && it.size <= b.r * HoleRules.FIT }) events += HoleHappening(HoleEvent.GROW, count = HoleKind.entries.filter { it.size <= b.r * HoleRules.FIT }.maxOf { it.ordinal }) }
            else events += HoleHappening(HoleEvent.RIVAL_EAT, i, who)
        }
        if (ate) setBody(who, b.copy(x = body(who).x, y = body(who).y))
    }

    private fun moveRival(k: Int, dt: Float) {
        var b = state.rivals[k]
        var think = b.think - dt
        if (think <= 0f || b.aimX < 0f) {
            think = .6f
            // Best bite near it, a little slower and less sharp than a person.
            var best = -1; var score = 0f
            for ((i, t) in things.withIndex()) { if (i in goneSet || t.size > b.r * HoleRules.FIT) continue; val d = hypot(t.x - b.x, t.y - b.y); val v = t.size * t.size / (d + 1.5f); if (v > score) { score = v; best = i } }
            b = if (best >= 0) b.copy(aimX = things[best].x, aimY = things[best].y) else b.copy(aimX = HoleRules.W / 2, aimY = HoleRules.H / 2)
        }
        val dx = b.aimX - b.x; val dy = b.aimY - b.y; val d = hypot(dx, dy); val sp = HoleRules.speed(b.r) * .62f
        if (d > .05f) b = b.copy(x = b.x + dx / d * min(d, sp * dt), y = b.y + dy / d * min(d, sp * dt))
        state = state.copy(rivals = state.rivals.toMutableList().also { it[k] = b.copy(think = think) })
    }

    private fun nextTown() {
        val s = state; val t = s.town + 1
        things = HoleRules.town(s.seed, t); goneSet = HashSet(); mine = 0f
        state = s.copy(town = t, gone = emptyList(), by = emptyList(), me = HoleBody(HoleRules.W / 2, HoleRules.H * .62f, HoleRules.START), points = s.points + 50)
        events += HoleHappening(HoleEvent.TOWN, count = t)
    }

    /** Stars on reaching the goal: by how much of the clock was left. */
    fun stars(): Int { val k = left / HoleRules.clock(state.level); return if (k > .35f) 3 else if (k > .12f) 2 else 1 }

    fun toState() = state
}
