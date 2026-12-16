package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.random.Random

/** A bubble of the tray: where it sits (-1..1 across the tray) and its row, for its colour. */
@Serializable
data class SquishBubble(val x: Float, val y: Float, val row: Int)

@Serializable
data class SquishState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val shape: Int = 0,
    val colours: Int = 0,
    val bubbles: List<SquishBubble> = emptyList(),
    /** Which bubbles are pressed down, as seen from the side facing up. */
    val down: List<Boolean> = emptyList(),
    /** For a picture level: the bubbles printed with the picture. */
    val marks: List<Int> = emptyList(),
    /** How many times the tray has been turned over. */
    val flips: Int = 0,
    /** Sides popped all the way. */
    val sides: Int = 0,
    val need: Int = 1,
    /** In endless: sides popped since the last new tray. */
    val onTray: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = shape in 0 until Squish.SHAPES && bubbles.size in 6..80 && down.size == bubbles.size && marks.all { it in bubbles.indices } && pace in 0..2 && need in 1..4
}

object Squish {
    const val SHAPES = 8
    val ShapeNames = listOf("square", "circle", "heart", "star", "hexagon", "flower", "diamond", "cloud")
    const val PALETTES = 4

    /** Whether a point (-1..1) is inside the tray's shape. */
    fun inside(shape: Int, x: Float, y: Float): Boolean = when (shape) {
        0 -> abs(x) <= .92f && abs(y) <= .92f
        1 -> hypot(x, y) <= .96f
        2 -> { val yy = -y * 1.15f + .3f; val xx = x * 1.05f; val a = xx * xx + yy * yy - 1f; a * a * a - xx * xx * yy * yy * yy <= 0f }
        3 -> { val a = atan2(y, x) + PI / 2; val k = cos((a * 5).toFloat()) ; hypot(x, y) <= .62f + .36f * ((k + 1f) / 2f).let { it * it } }
        4 -> { val ax = abs(x); val ay = abs(y); ay <= .86f && ax * .866f + ay * .5f <= .86f }
        5 -> { val a = atan2(y, x); hypot(x, y) <= .74f + .22f * abs(cos(3f * a.toFloat())) }
        6 -> abs(x) + abs(y) <= 1.02f
        else -> hypot(x + .38f, y - .2f) < .58f || hypot(x - .4f, y - .2f) < .55f || hypot(x, y + .18f) < .62f || (abs(y - .32f) < .38f && abs(x) < .9f)
    }

    /** Bubbles on a honeycomb grid, kept where they fit inside the shape. */
    fun layout(shape: Int, across: Int): List<SquishBubble> {
        val step = 2f / across; val out = ArrayList<SquishBubble>(); val rows = (2f / (step * .88f)).toInt() + 1
        for (r in 0 until rows) {
            val y = -1f + step * .5f + r * step * .88f; if (y > 1f) break
            val off = if (r % 2 == 1) step * .5f else 0f
            var x = -1f + step * .5f + off - step
            while (x <= 1f) { if (x >= -1f && inside(shape, x, y) && inside(shape, x * 1.06f, y * 1.06f)) out += SquishBubble(x, y, r); x += step }
        }
        return out
    }

    /** Sizes: how many bubbles fit across. */
    fun across(level: Int, endless: Boolean, pace: Int) = if (endless) listOf(5, 7, 9)[pace] else when { level <= 2 -> 5; level <= 6 -> 6; level <= 12 -> 7; else -> 8 }

    /** What each level asks: pop every bubble on [need] sides, or pop the picture. */
    fun goal(level: Int): Pair<Boolean, Int> = when {
        level == 1 -> false to 1
        level == 2 -> false to 2
        level % 3 == 0 -> true to 1
        else -> false to (2 + level / 8).coerceAtMost(3)
    }

    private fun mix(a: Int, b: Int): Int { var h = a * -0x61c88647 + b * 0x27d4eb2d; h = h xor (h ushr 15); h *= 0x2c1b3c6d; h = h xor (h ushr 12); return h and 0x7fffffff }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): SquishState {
        val shape = if (endless) mix(seed, 3) % SHAPES else (level - 1) % SHAPES
        val bubbles = layout(shape, across(level, endless, pace)); val (picture, need) = if (endless) false to 1 else goal(level)
        return SquishState(level, endless, pace, shape, mix(seed, 5) % PALETTES, bubbles, List(bubbles.size) { false }, if (picture) picture(bubbles, seed) else emptyList(), need = need, done = done, seed = seed)
    }

    /** A little picture printed on the tray: a smaller heart, a ring, a cross, a smile or a stripe. */
    private fun picture(b: List<SquishBubble>, seed: Int): List<Int> {
        val kind = mix(seed, 9) % 5
        val pick = b.indices.filter { i -> val x = b[i].x; val y = b[i].y
            when (kind) {
                0 -> inside(2, x * 1.9f, y * 1.9f)
                1 -> hypot(x, y) in .42f..0.72f
                2 -> abs(x) < .14f || abs(y) < .12f
                3 -> (hypot(x, y - .12f) in .38f..0.62f && y > .1f) || (hypot(x + .3f, y + .3f) < .14f) || (hypot(x - .3f, y + .3f) < .14f)
                else -> abs(x - y) < .2f
            } }
        return if (pick.size >= 3) pick else b.indices.filter { hypot(b[it].x, b[it].y) < .5f }
    }

    /** Pressing a bubble that sticks up pushes it down. One already down stays down until the tray is turned over. */
    fun press(s: SquishState, i: Int): SquishState {
        if (i !in s.bubbles.indices || s.down[i]) return s
        val d = s.down.toMutableList(); d[i] = true
        val all = d.all { it }
        val sides = s.sides + if (all && s.marks.isEmpty()) 1 else 0
        return s.copy(down = d, sides = sides, onTray = s.onTray + if (all && s.endless) 1 else 0, done = s.done + if (all && s.endless) 1 else 0)
    }

    /** Turning the tray over: every bubble that was pressed now sticks up, and every one that stuck up is now pressed. */
    fun flip(s: SquishState): SquishState {
        // In endless, a tray popped on both sides is swapped for a new one as it turns.
        if (s.endless && s.onTray >= 2 && s.down.all { it }) return new(1, true, mix(s.seed, s.done + 77), s.pace, s.done).copy(flips = s.flips + 1)
        return s.copy(down = s.down.map { !it }, flips = s.flips + 1, marks = s.marks)
    }

    fun upCount(s: SquishState) = s.down.count { !it }
    fun won(s: SquishState) = !s.endless && if (s.marks.isNotEmpty()) s.marks.all { s.down[it] } else s.sides >= s.need
    fun progress(s: SquishState): Float = if (s.marks.isNotEmpty()) s.marks.count { s.down[it] } / s.marks.size.toFloat()
        else ((s.sides.coerceAtMost(s.need) + (if (s.sides >= s.need) 0f else s.down.count { it } / s.down.size.toFloat())) / s.need).coerceIn(0f, 1f)
    fun stars(s: SquishState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }

    /** A bubble a hint shows: for a picture, an unpressed picture bubble; otherwise the first one still up. */
    fun hintBubble(s: SquishState): Int? = if (s.marks.isNotEmpty()) s.marks.firstOrNull { !s.down[it] } else s.down.indexOfFirst { !it }.takeIf { it >= 0 }
    fun hint(s: SquishState): String? = when {
        won(s) -> null
        s.marks.isNotEmpty() -> "Press the bubbles with a star on them. ${s.marks.count { !s.down[it] }} are left."
        s.down.all { it } -> "Every bubble is popped. Press the turn-over button to flip the tray and pop them again."
        else -> "Press the bubbles that still stick up. ${upCount(s)} are left."
    }

    /** The bubble under a point, if any (generous, for small fingers). */
    fun at(s: SquishState, x: Float, y: Float, across: Int = across(s.level, s.endless, s.pace)): Int? {
        val r = 1f / across; var best = -1; var bd = Float.MAX_VALUE
        for ((i, b) in s.bubbles.withIndex()) { val d = hypot(b.x - x, b.y - y); if (d < bd) { bd = d; best = i } }
        return if (best >= 0 && bd < r * 1.05f) best else null
    }

    fun shuffleColours(s: SquishState, r: Random) = s.copy(colours = (s.colours + 1 + r.nextInt(PALETTES - 1)) % PALETTES)
}
