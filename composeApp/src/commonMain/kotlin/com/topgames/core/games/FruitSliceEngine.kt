package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Fruit Slice: fruit is tossed up from below the board and falls again; a swipe cuts every fruit it crosses into two
 * halves. The board is [SliceRun.w] by [SliceRun.h] (set by the screen, the shorter side is 10), y grows down.
 * Levels have a goal: a number of fruit, a number of one kind, or swipes that cut three or more at once. Now and then
 * a bomb flies up too; cutting it clears the air and costs a star, nothing more, so every level can be finished.
 * Endless is the calm way: no bombs at all, fruit for ever, and the best score is kept.
 */
@Serializable data class SliceState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val wave: Int = 0,
    val sliced: Int = 0, val kind: Int = 0, val combos: Int = 0, val bombs: Int = 0, val missed: Int = 0, val points: Int = 0
) { val isUsable get() = level >= 1 && wave >= 0 && sliced >= 0 && kind >= 0 && combos >= 0 && bombs >= 0 && missed >= 0 && points >= 0 }

enum class SliceFruit(val r: Float) { MELON(1.4f), ORANGE(1.0f), APPLE(.95f), LEMON(.9f), KIWI(.82f), PLUM(.8f), PEACH(.98f), BERRY(.75f), BOMB(.88f) }
enum class SliceGoal { FRUIT, KIND, COMBO }
enum class SliceEvent { TOSS, CUT, COMBO, BOMB, MISS, SWISH, WON }

class SlicePiece(val fruit: SliceFruit, var x: Float, var y: Float, var vx: Float, var vy: Float, var spin: Float) { var angle = 0f; var px = x; var py = y; var pa = 0f; var gone = false; var cut = false }
class SliceHalf(val fruit: SliceFruit, var x: Float, var y: Float, var vx: Float, var vy: Float, val cutAngle: Float, var spin: Float, val side: Int) { var angle = 0f; var age = 0f; var px = x; var py = y; var pa = 0f }
class SliceHappening(val event: SliceEvent, val x: Float = 0f, val y: Float = 0f, val fruit: SliceFruit? = null, val angle: Float = 0f, val count: Int = 0)

object Slice {
    const val G = 8.2f; const val HZ = 120
    /** The goal of a level: what to cut and how many. */
    fun goal(level: Int): Triple<SliceGoal, Int, SliceFruit> = when {
        level % 5 == 0 -> Triple(SliceGoal.COMBO, min(6, 2 + level / 10), SliceFruit.MELON)
        level % 3 == 0 -> Triple(SliceGoal.KIND, min(12, 4 + level / 6), SliceFruit.entries[(level / 3) % 8])
        else -> Triple(SliceGoal.FRUIT, min(70, 14 + 2 * level), SliceFruit.APPLE)
    }
    fun progress(s: SliceState): Int { val (g, _, _) = goal(s.level); return when (g) { SliceGoal.FRUIT -> s.sliced; SliceGoal.KIND -> s.kind; SliceGoal.COMBO -> s.combos } }
    fun need(s: SliceState) = goal(s.level).second
    fun tough(s: SliceState, wave: Int) = if (s.endless) min(1f, wave / 40f) else min(1f, (s.level - 1) / 30f + wave * .01f)
    fun stars(s: SliceState) = (3 - (if (s.bombs > 0) 1 else 0) - (if (s.bombs > 1 || s.missed > max(4, need(s) / 2)) 1 else 0)).coerceAtLeast(1)
    fun new(level: Int, endless: Boolean, seed: Int) = SliceState(level, endless, if (endless) seed else level * 421 + 11)
}

class SliceRun(val start: SliceState) {
    var w = 10f; var h = 16f
    val pieces = ArrayList<SlicePiece>(); val halves = ArrayList<SliceHalf>(); val events = ArrayList<SliceHappening>()
    var wave = start.wave; private set
    var sliced = start.sliced; private set
    var kind = start.kind; private set
    var combos = start.combos; private set
    var bombs = start.bombs; private set
    var missed = start.missed; private set
    var points = start.points; private set
    var done = false; private set
    /** Seconds the board rests after a bomb. */
    var calm = 0f; private set
    var time = 0f; private set
    private val goal = Slice.goal(start.level)
    private val queue = ArrayList<Pair<Float, SlicePiece>>()
    private var rest = .8f
    private var strokeCuts = 0; private var lastCut = -9f; private var stroke = false
    val progress get() = when (goal.first) { SliceGoal.FRUIT -> sliced; SliceGoal.KIND -> kind; SliceGoal.COMBO -> combos }
    val need get() = goal.second

    fun step(dt: Float) {
        time += dt; calm = max(0f, calm - dt)
        for (p in pieces) { p.px = p.x; p.py = p.y; p.pa = p.angle }; for (q in halves) { q.px = q.x; q.py = q.y; q.pa = q.angle }
        if (!stroke && strokeCuts > 0 && time - lastCut > .25f) closeStroke()
        // Throw the next wave once the air is clear.
        if (!done && queue.isEmpty() && pieces.isEmpty() && calm <= 0f) { rest -= dt; if (rest <= 0f) { plan(); wave++; rest = if (start.endless) .35f else .6f } }
        val it = queue.iterator(); while (it.hasNext()) { val e = it.next(); if (e.first <= time) { pieces += e.second; it.remove(); events += SliceHappening(SliceEvent.TOSS, e.second.x, h, e.second.fruit) } }
        for (p in pieces) { p.vy += Slice.G * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.angle += p.spin * dt
            if (p.vy > 0f && p.y > h + p.fruit.r + .4f) { p.gone = true; if (p.fruit != SliceFruit.BOMB && !done) { missed++; events += SliceHappening(SliceEvent.MISS, p.x, h, p.fruit) } } }
        pieces.removeAll { it.gone }
        for (q in halves) { q.age += dt; q.vy += Slice.G * dt; q.x += q.vx * dt; q.y += q.vy * dt; q.angle += q.spin * dt }
        halves.removeAll { it.y > h + 2f }
    }

    /** One wave: a spray one after another, a volley all at once, or a line from one side. */
    private fun plan() {
        val r = Random(start.seed * 131L + wave * 7907L); val t = Slice.tough(start, wave); val now = time
        val many = (1 + r.nextInt(2) + (t * 4f).toInt() + min(3, wave / 3)).coerceAtMost(if (start.endless) 7 else 6)
        val style = r.nextInt(3); val bombs = if (start.endless || start.level < 2 || wave < 1) 0 else if (r.nextFloat() < .12f + .3f * t) (if (t > .6f && r.nextFloat() < .3f) 2 else 1) else 0
        val kinds = SliceFruit.entries.filter { it != SliceFruit.BOMB }
        val want = if (goal.first == SliceGoal.KIND) goal.third else null
        for (i in 0 until many + bombs) {
            val fruit = if (i >= many) SliceFruit.BOMB else if (want != null && r.nextFloat() < .4f) want else kinds[r.nextInt(kinds.size)]
            val x0 = when (style) { 2 -> if (wave % 2 == 0) w * (.16f + i * .05f) else w * (.84f - i * .05f); else -> w * (.15f + .7f * r.nextFloat()) }.coerceIn(w * .12f, w * .88f)
            val apex = h * (.16f + .26f * r.nextFloat()); val y0 = h + 1f; val vy = -sqrt(2 * Slice.G * (y0 - apex)); val up = -vy / Slice.G
            val ax = w * (.2f + .6f * r.nextFloat()); val vx = ((ax - x0) / up).coerceIn(-.3f * w, .3f * w)
            val delay = when (style) { 0 -> i * (.32f - .12f * t); 1 -> if (i >= many) .15f else r.nextFloat() * .08f; else -> i * .18f }
            queue += (now + delay) to SlicePiece(fruit, x0, y0, vx, vy, (r.nextFloat() - .5f) * 200f)
        }
    }

    fun beginStroke() { if (strokeCuts > 0) closeStroke(); stroke = true }
    fun endStroke() { stroke = false }

    /** The blade moved from one place to the next: cuts all it crosses. */
    fun swipe(x0: Float, y0: Float, x1: Float, y1: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val len = hypot(dx, dy); if (len < 1e-4f) return
        val angle = atan2(dy, dx)
        for (p in pieces) { if (p.cut) continue
            val k = (((p.x - x0) * dx + (p.y - y0) * dy) / (len * len)).coerceIn(0f, 1f); val d = hypot(x0 + dx * k - p.x, y0 + dy * k - p.y)
            if (d < p.fruit.r + .12f) cut(p, angle, dx / len, dy / len) }
        pieces.removeAll { it.cut }
    }

    private fun cut(p: SlicePiece, angle: Float, nx: Float, ny: Float) {
        p.cut = true
        if (p.fruit == SliceFruit.BOMB) {
            bombs++; calm = 1.2f; events += SliceHappening(SliceEvent.BOMB, p.x, p.y, p.fruit)
            for (o in pieces) if (!o.cut) { o.cut = true; o.vy = max(o.vy, 2f) }; queue.clear(); strokeCuts = 0; return
        }
        // The halves fly apart across the cut, spinning away from each other.
        for (side in listOf(-1, 1)) halves += SliceHalf(p.fruit, p.x, p.y, p.vx + -ny * side * 1.6f + nx * .6f, p.vy + nx * side * 1.6f + ny * .6f, angle, p.spin * .5f + side * 140f, side)
        sliced++; if (goal.first == SliceGoal.KIND && p.fruit == goal.third) kind++; points += 10
        if (time - lastCut > .35f && !stroke) strokeCuts = 0; strokeCuts++; lastCut = time
        events += SliceHappening(SliceEvent.CUT, p.x, p.y, p.fruit, angle, strokeCuts)
        check()
    }

    private fun closeStroke() {
        if (strokeCuts >= 3) { combos++; points += strokeCuts * 10; events += SliceHappening(SliceEvent.COMBO, count = strokeCuts); check() }
        strokeCuts = 0
    }
    /** Ends a stroke at once, so a combo counts before the screen closes. */
    fun finishStroke() { stroke = false; if (strokeCuts > 0) closeStroke() }

    private fun check() { if (!start.endless && !done && progress >= need) { done = true; queue.clear(); events += SliceHappening(SliceEvent.WON) } }

    fun toState() = start.copy(wave = wave, sliced = sliced, kind = kind, combos = combos, bombs = bombs, missed = missed, points = points)
}
