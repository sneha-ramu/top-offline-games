package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.random.Random

/** One thing in a picture: what it is ([part], with [sub] for its kind of animal or flower), where (0..1), how big, its colour and which way it faces. */
@Serializable
data class SpotterThing(val part: Int, val x: Float, val y: Float, val s: Float, val tint: Int = 0, val flip: Boolean = false, val sub: Int = 0)

/** A difference: a round place on both pictures. */
@Serializable
data class SpotterDiff(val x: Float, val y: Float, val r: Float, val kind: Int)

@Serializable
data class SpotterState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val theme: Int = 0,
    val left: List<SpotterThing> = emptyList(),
    val right: List<SpotterThing> = emptyList(),
    val diffs: List<SpotterDiff> = emptyList(),
    val found: List<Int> = emptyList(),
    val taps: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = theme in 0 until Spotter.THEMES && diffs.size in 3..7 && found.all { it in diffs.indices } && found.distinct().size == found.size &&
        left.isNotEmpty() && right.isNotEmpty() && pace in 0..2
}

object Spotter {
    const val THEMES = 5
    val ThemeNames = listOf("park", "sea", "space", "farm", "night")
    const val TINTS = 8

    // The parts a picture is built from. The screen draws each one.
    const val TREE = 0; const val BUSH = 1; const val FLOWER = 2; const val HOUSE = 3; const val CLOUD = 4; const val SUN = 5; const val BIRD = 6
    const val BUTTERFLY = 7; const val ANIMAL = 8; const val BALLOON = 9; const val KITE = 10; const val FISH = 11; const val BOAT = 12; const val STAR = 13
    const val ROCKET = 14; const val PLANET = 15; const val CAR = 16; const val BALL = 17; const val MUSHROOM = 18; const val SHELL = 19; const val WEED = 20
    const val BARN = 21; const val MOON = 22; const val BUBBLE = 23; const val UFO = 24; const val LAMP = 25
    const val CRAB = 26; const val JELLY = 27; const val TURTLE = 28; const val HAY = 29; const val CAT_HOUSE = 30

    /** Parts that look the same both ways round, so flipping them would not show. */
    private val Symmetric = setOf(SUN, BALLOON, STAR, PLANET, BALL, MUSHROOM, BUBBLE, UFO, LAMP, CLOUD, FLOWER, BUSH, TREE, MOON, SHELL, CRAB, JELLY, HAY)
    /** Parts whose colour is fixed (the sun is always yellow). */
    private val FixedColour = setOf(SUN, CLOUD, MOON, BUBBLE, TREE, WEED, ANIMAL, HAY)

    /** For each theme: the parts that live in the sky (top) and the parts that stand on the ground (bottom), with their sizes. */
    private class Band(val parts: List<Int>, val top: Float, val bottom: Float, val size: ClosedFloatingPointRange<Float>)
    private val Themes = listOf(
        listOf(Band(listOf(CLOUD, BIRD, BALLOON, KITE, BUTTERFLY, BIRD), .1f, .42f, .09f..0.14f), Band(listOf(TREE, BUSH, FLOWER, HOUSE, ANIMAL, CAR, BALL, MUSHROOM, ANIMAL, FLOWER, CAT_HOUSE), .56f, .92f, .1f..0.17f)),
        listOf(Band(listOf(BOAT, CLOUD, BIRD), .08f, .19f, .1f..0.13f), Band(listOf(FISH, FISH, JELLY, FISH, TURTLE, BUBBLE, FISH), .32f, .7f, .09f..0.15f), Band(listOf(SHELL, WEED, STAR, CRAB, WEED, SHELL, CRAB), .78f, .94f, .08f..0.12f)),
        listOf(Band(listOf(STAR, PLANET, ROCKET, UFO, STAR, MOON, STAR, PLANET), .1f, .86f, .08f..0.16f)),
        listOf(Band(listOf(CLOUD, SUN, BIRD, BUTTERFLY, BIRD), .1f, .38f, .09f..0.14f), Band(listOf(BARN, TREE, ANIMAL, ANIMAL, FLOWER, BUSH, ANIMAL, HAY, ANIMAL), .56f, .92f, .1f..0.17f)),
        listOf(Band(listOf(STAR, MOON, STAR, CLOUD, STAR, BALLOON), .1f, .4f, .08f..0.13f), Band(listOf(HOUSE, TREE, LAMP, ANIMAL, BUSH, CAR, FLOWER, CAT_HOUSE, MUSHROOM), .56f, .92f, .1f..0.17f))
    )
    /** Animals that suit each theme (TotKit animals). */
    private val Animals = listOf(listOf(0, 1, 2, 3, 6, 9, 12), listOf(10, 14, 15), listOf(0), listOf(4, 5, 7, 8, 11, 13), listOf(0, 1, 6, 9))

    private fun mix(a: Int, b: Int): Int { var h = a * -0x61c88647 + b * 0x27d4eb2d; h = h xor (h ushr 15); h *= 0x2c1b3c6d; h = h xor (h ushr 12); return h }

    fun count(level: Int, endless: Boolean, pace: Int) = if (endless) listOf(3, 5, 7)[pace] else when { level <= 2 -> 3; level <= 5 -> 4; level <= 9 -> 5; level <= 14 -> 6; else -> 7 }
    fun crowd(level: Int, endless: Boolean, pace: Int) = if (endless) listOf(14, 16, 18)[pace] else (14 + level / 4).coerceAtMost(18)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): SpotterState {
        val theme = if (endless) (mix(seed, 7) ushr 1) % THEMES else practiceIndex(level, THEMES, 107)
        repeat(60) { attempt -> make(level, endless, pace, theme, mix(mix(seed, if (endless) 0 else level), attempt))?.let { return it.copy(seed = seed, done = done) } }
        error("could not make a picture")
    }

    private fun make(level: Int, endless: Boolean, pace: Int, theme: Int, seed: Int): SpotterState? {
        val r = Random(seed); val bands = Themes[theme]; val want = crowd(level, endless, pace); val things = ArrayList<SpotterThing>()
        // Fixed scenery first, so every picture has its sun or moon.
        if (theme == 0) things += SpotterThing(SUN, .84f + r.nextFloat() * .06f, .14f, .12f)
        if (theme == 4) things += SpotterThing(MOON, .14f + r.nextFloat() * .08f, .14f, .11f)
        var tries = 0
        while (things.size < want && tries < 1400) {
            tries++
            val band = bands[r.nextInt(bands.size)]; val part = band.parts[r.nextInt(band.parts.size)]
            val s = (band.size.start + r.nextFloat() * (band.size.endInclusive - band.size.start)) * (if (part == HOUSE || part == BARN || part == TREE) 1.25f else 1f)
            val x = .08f + r.nextFloat() * .84f; val y = band.top + r.nextFloat() * (band.bottom - band.top)
            if (things.any { hypot(it.x - x, it.y - y) < (it.s + s) * .5f }) continue
            if (part == SUN && things.any { it.part == SUN }) continue
            if (part == MOON && things.any { it.part == MOON }) continue
            val sub = if (part == ANIMAL) Animals[theme][r.nextInt(Animals[theme].size)] else r.nextInt(4)
            things += SpotterThing(part, x, y, s, r.nextInt(TINTS), r.nextBoolean() && part !in Symmetric, sub)
        }
        if (things.size < want * 3 / 4) return null
        // Draw far things first: higher on the picture means further away.
        val left = things.sortedBy { it.y + it.s * .5f }
        // Pick the differences: well apart from each other so each tap means one thing.
        val n = count(level, endless, pace); val picked = ArrayList<Int>()
        for (i in left.indices.shuffled(r)) {
            if (picked.size == n) break
            val t = left[i]; if (picked.any { j -> hypot(left[j].x - t.x, left[j].y - t.y) < (left[j].s + t.s) * .62f + .05f }) continue
            // Fair to find: nothing in front of it covers much of it.
            if (left.withIndex().any { (j, o) -> j > i && hypot(o.x - t.x, o.y - t.y) < (o.s + t.s) * .42f }) continue
            picked += i
        }
        if (picked.size < n) return null
        val right = left.toMutableList(); val diffs = ArrayList<SpotterDiff>(); val gone = HashSet<Int>()
        for (i in picked) {
            val t = left[i]
            val kinds = buildList { add(1); if (t.part !in FixedColour) { add(0); add(0) }; if (t.part !in Symmetric) add(2); add(3); if (t.part == ANIMAL || t.part == FLOWER || t.part == FISH || t.part == CAT_HOUSE) add(4) }
            val k = kinds[r.nextInt(kinds.size)]
            when (k) {
                0 -> right[i] = t.copy(tint = (t.tint + 1 + r.nextInt(TINTS - 1)) % TINTS)
                1 -> gone += i
                2 -> right[i] = t.copy(flip = !t.flip)
                3 -> right[i] = t.copy(s = t.s * if (t.s > .13f) .66f else 1.45f)
                else -> right[i] = t.copy(sub = if (t.part == ANIMAL) Animals[theme].filter { it != t.sub }.let { if (it.isEmpty()) (t.sub + 1) % 16 else it[r.nextInt(it.size)] } else (t.sub + 1 + r.nextInt(3)) % 4)
            }
            diffs += SpotterDiff(t.x, t.y, (t.s * .62f).coerceIn(.06f, .12f), k)
        }
        // Which picture is missing the thing: sometimes the left, sometimes the right.
        val l = left.filterIndexed { i, _ -> i !in gone || mix(seed, i) and 1 == 0 }
        val rr = right.filterIndexed { i, _ -> i !in gone || mix(seed, i) and 1 == 1 }
        return SpotterState(level, endless, pace, theme, l, rr, diffs)
    }

    /** A tap at [x],[y] (0..1) on either picture. Finds a difference if there is one there; any other tap is fine too. */
    fun tap(s: SpotterState, x: Float, y: Float): Pair<SpotterState, Int?> {
        val i = s.diffs.indices.filter { it !in s.found }.minByOrNull { hypot(s.diffs[it].x - x, s.diffs[it].y - y) - s.diffs[it].r }
        val hit = i != null && hypot(s.diffs[i].x - x, s.diffs[i].y - y) < s.diffs[i].r + .035f
        return if (hit) s.copy(found = s.found + i!!, taps = s.taps + 1) to i else s.copy(taps = s.taps + 1) to null
    }

    fun won(s: SpotterState) = s.found.size == s.diffs.size
    fun progress(s: SpotterState) = s.found.size / s.diffs.size.toFloat()
    fun next(s: SpotterState, seed: Int) = new(s.level, s.endless, seed, s.pace, s.done + 1)
    fun stars(s: SpotterState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }

    /** The difference a hint points to: the one still hidden nearest the top left. */
    fun hintDiff(s: SpotterState): Int? = s.diffs.indices.filter { it !in s.found }.minByOrNull { s.diffs[it].y * 2f + s.diffs[it].x }
    fun hint(s: SpotterState): String? {
        val d = hintDiff(s)?.let { s.diffs[it] } ?: return null
        val where = (if (d.y < .4f) "top" else if (d.y > .62f) "bottom" else "middle") + (if (d.x < .38f) " left" else if (d.x > .62f) " right" else "")
        val what = listOf("a different colour", "missing in one picture", "facing the other way", "a different size", "changed into something else")[d.kind]
        return "Look in the circle near the $where. Something there is $what."
    }
}
