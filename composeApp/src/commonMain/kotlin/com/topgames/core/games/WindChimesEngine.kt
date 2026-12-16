package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Wind Chimes: what the player is doing (the tune to ring, how far along) and which chimes hang there.
 * The swinging itself lives in [ChimeRig]; it is not saved, chimes simply hang still when the game opens again.
 */
@Serializable
data class ChimeState(
    val level: Int,
    val endless: Boolean = false,
    /** Endless only: 0 short tunes, 1 middle, 2 long. */
    val pace: Int = 1,
    /** 0 bamboo, 1 metal. */
    val set: Int = 0,
    val count: Int = 5,
    val tune: List<Int> = emptyList(),
    val tuneName: String = "",
    val progress: Int = 0,
    /** Tunes finished: the level needs [goal] of them; Endless counts them for ever. */
    val done: Int = 0,
    val goal: Int = 1,
    val breeze: Boolean = true,
    val hints: Int = 0,
    val rings: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = count in 4..8 && set in 0..1 && tune.isNotEmpty() && tune.all { it in 0 until count } && progress in 0..tune.size
}

object Chimes {
    /** D major pentatonic over two octaves: the file number of each note, low to high. Any order sounds kind. */
    const val NOTES = 8
    val TuneNames = listOf("Morning dew", "Pond at dusk", "Falling leaf", "Moss path", "Paper lantern", "Still water", "Bamboo grove", "Evening bell",
        "Little cloud", "Stone bridge", "Plum blossom", "Slow river", "Garden rain", "Moonrise", "Sleepy fox", "Warm tea")

    fun countFor(level: Int) = (5 + (level - 1) / 5).coerceAtMost(8)
    fun lengthFor(level: Int) = (3 + (level - 1) / 2).coerceAtMost(10)
    fun lengthForPace(pace: Int, rng: Random) = when (pace) { 0 -> 3 + rng.nextInt(2); 1 -> 5 + rng.nextInt(2); else -> 7 + rng.nextInt(3) }
    fun goalFor(level: Int) = if (level <= 2) 1 else if (level < 12) 2 else 3

    /** Which of the eight notes chime [i] of [count] plays: spread from low to high, the longest chime on the left. */
    fun noteOf(i: Int, count: Int) = if (count >= NOTES) i else ((i * (NOTES - 1) + (count - 1) / 2) / (count - 1)).coerceIn(0, NOTES - 1)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, set: Int = -1): ChimeState {
        val count = if (endless) 5 + pace else countFor(level)
        val s = ChimeState(level, endless, pace, if (set >= 0) set else ((level - 1) / 2) % 2, count, goal = if (endless) 0 else goalFor(level), seed = seed)
        return nextTune(s)
    }

    /** A new tune: a gentle walk up and down the chimes, mostly in small steps, often ending where it began. */
    fun nextTune(s: ChimeState): ChimeState {
        val rng = Random(s.seed * 7 + s.done * 131 + s.level)
        val len = if (s.endless) lengthForPace(s.pace, rng) else lengthFor(s.level)
        val tune = ArrayList<Int>(); var at = rng.nextInt(s.count)
        repeat(len) { k ->
            if (k > 0) { var step: Int; do { step = listOf(-2, -1, -1, 1, 1, 2, 0)[rng.nextInt(7)] } while (step == 0 && tune.size > 1 && tune.last() == tune[tune.size - 2]); at = (at + step).coerceIn(0, s.count - 1) }
            tune += at
        }
        if (len >= 5 && rng.nextBoolean() && kotlin.math.abs(tune[len - 2] - tune[0]) <= 2) tune[len - 1] = tune[0]
        return s.copy(tune = tune, tuneName = TuneNames[(s.seed + s.done * 5 + s.level * 3).mod(TuneNames.size)], progress = 0, seed = s.seed)
    }

    /** The player rang chime [i] by hand. Rings by the breeze or by chimes knocking each other do not count. */
    fun ring(s: ChimeState, i: Int): ChimeState {
        if (i !in 0 until s.count) return s
        var n = s.copy(rings = s.rings + 1)
        if (s.progress < s.tune.size && s.tune[s.progress] == i) n = n.copy(progress = s.progress + 1)
        return n
    }

    fun tuneDone(s: ChimeState) = s.tune.isNotEmpty() && s.progress >= s.tune.size
    /** After a finished tune: count it, and either the level is done or the next tune comes. */
    fun advance(s: ChimeState): ChimeState { val n = s.copy(done = s.done + 1); return if (won(n)) n else nextTune(n) }
    fun won(s: ChimeState) = !s.endless && s.goal > 0 && s.done >= s.goal
    fun stars(s: ChimeState) = (3 - s.hints).coerceIn(1, 3)

    fun where(i: Int, count: Int): String = when {
        i == 0 -> "the longest chime, on the left"
        i == count - 1 -> "the shortest chime, on the right"
        i < count / 2 -> "chime ${i + 1} from the left"
        else -> "chime ${count - i} from the right"
    }
    fun hint(s: ChimeState): Pair<Int, String>? { val i = s.tune.getOrNull(s.progress) ?: return null; return i to "Next, ring ${where(i, s.count)}." }
}

/** One swinging chime: an angle, how fast it turns, and how long it has been since it last rang. */
class ChimeBody(val x: Float, val string: Float, val tube: Float, val half: Float) {
    var angle = 0f; var spin = 0f; var quiet = 1f; var glow = 0f
    val reach get() = string + tube
}

/** A ring to be heard: which chime, how hard (0..1) and whether a hand did it. */
data class ChimeRing(val chime: Int, val strength: Float, val byHand: Boolean)

/**
 * The chimes swinging under the beam. World units: the beam is at y = 0, y grows downwards, x across. Each chime is a rigid
 * pendulum hanging from its own point on the beam; neighbours knock each other when they swing together, the breeze
 * pushes them gently, and a finger brushing across gives them a push and rings them.
 */
class ChimeRig(val count: Int, val set: Int, seed: Int = 1) {
    val gap = .98f
    val width = (count - 1) * gap + 2.6f
    val chimes = List(count) { i -> val k = if (count > 1) i / (count - 1f) else 0f; ChimeBody(1.3f + i * gap, .55f + .25f * sin(i * 1.7f).let { abs(it) }, 4.4f - 2.2f * k, if (set == 0) .30f else .21f) }
    val height = chimes.maxOf { it.reach } + 1.3f
    val rings = ArrayList<ChimeRing>()
    var time = 0f; var breeze = true
    private val rng = Random(seed)
    private var gust = 0f; private var gustAt = 3f; private var gustLong = 2.5f
    /** How hard the air is pushing right now, -1..1; the screen bends the grass with it. */
    var wind = 0f; private set
    val g = 40f
    private val damp get() = if (set == 0) .42f else .26f

    fun step(dt: Float) {
        time += dt
        if (breeze) {
            if (time > gustAt) { gust = .35f + rng.nextFloat() * .65f; gustLong = 1.8f + rng.nextFloat() * 2.5f; gustAt = time + gustLong + 3f + rng.nextFloat() * 6f }
            val left = (gustAt - time - 3f).coerceAtLeast(0f); val swell = if (gust > 0f) sin(PI.toFloat() * (1f - (left / gustLong).coerceIn(0f, 1f))) else 0f
            wind = .05f + .07f * sin(time * .7f) + .05f * sin(time * 1.9f + 1f) + gust * swell
        } else wind *= (1f - dt * 1.5f).coerceAtLeast(0f)
        for ((i, c) in chimes.withIndex()) {
            val l = c.reach; val k = 3f * g / (2f * l)
            val push = wind * (2.2f + .6f * sin(time * 2.3f + i * 1.3f)) * (c.tube / 4.4f) * cos(c.angle)
            c.spin += (-k * sin(c.angle) - damp * c.spin + push) * dt
            c.angle += c.spin * dt
            c.angle = c.angle.coerceIn(-.9f, .9f)
            c.quiet += dt; c.glow = (c.glow - dt * 1.6f).coerceAtLeast(0f)
        }
        for (i in 0 until count - 1) knock(i, i + 1)
    }

    /** Where chime [i] is at height [y] below the beam (only meaningful inside its tube). */
    fun xAt(i: Int, y: Float) = chimes[i].x + sin(chimes[i].angle) * y / cos(chimes[i].angle).coerceAtLeast(.3f)

    private fun knock(i: Int, j: Int) {
        val a = chimes[i]; val b = chimes[j]
        val top = maxOf(a.string, b.string); val low = minOf(a.reach, b.reach); if (low <= top) return
        for (y in floatArrayOf(top, low, (top + low) / 2f)) {
            val gapNow = (xAt(j, y) - b.half) - (xAt(i, y) + a.half)
            val va = a.spin * y; val vb = b.spin * y; val closing = va - vb
            if (gapNow < 0f && closing > 0f) {
                // Equal chimes, a soft knock: they swap most of their push and lose a little to the sound.
                val e = if (set == 0) .55f else .7f; val avg = (va + vb) / 2f; val d = closing / 2f
                a.spin = (avg - d * e) / y; b.spin = (avg + d * e) / y
                a.angle += gapNow / 2f / y; b.angle -= gapNow / 2f / y
                val s = (closing / 6f).coerceIn(0f, 1f)
                if (s > .06f) { ring(i, s * .8f, false); ring(j, s * .8f, false) }
                return
            }
        }
    }

    private fun ring(i: Int, s: Float, byHand: Boolean) {
        val c = chimes[i]; if (c.quiet < .08f && !byHand) return
        if (c.quiet < .05f) return
        c.quiet = 0f; c.glow = maxOf(c.glow, .4f + .6f * s); rings += ChimeRing(i, s, byHand)
    }

    /** Where the bottom of chime [i] is. */
    fun foot(i: Int): Pair<Float, Float> { val c = chimes[i]; return (c.x + sin(c.angle) * c.reach) to (cos(c.angle) * c.reach) }

    /** The chime whose tube is under the point, or null. */
    fun hit(x: Float, y: Float, slack: Float = .2f): Int? {
        var best: Int? = null; var bd = Float.MAX_VALUE
        for ((i, c) in chimes.withIndex()) {
            // Turn the point into the chime's own frame, where the tube hangs straight down.
            val dx = x - c.x; val ca = cos(c.angle); val sa = sin(c.angle)
            val along = dx * sa + y * ca; val across = dx * ca - y * sa
            if (along < c.string - slack || along > c.reach + slack) continue
            val d = abs(across) - c.half; if (d < slack && d < bd) { bd = d; best = i }
        }
        return best
    }

    /** A finger moved from (x0, y0) to (x1, y1) in [dt] seconds: push and ring every chime it crossed. Returns those it rang. */
    fun brush(x0: Float, y0: Float, x1: Float, y1: Float, dt: Float): List<Int> {
        val out = ArrayList<Int>(); val vx = (x1 - x0) / dt.coerceAtLeast(1f / 240f)
        for ((i, c) in chimes.withIndex()) {
            val ya = (y0 + y1) / 2f; if (ya < c.string - .1f || ya > c.reach + .1f) continue
            val ca = xAt(i, ya); val before = x0 - ca; val after = x1 - ca
            val crossed = (before < -c.half && after > -c.half) || (before > c.half && after < c.half) || (before * after < 0f)
            if (!crossed) continue
            c.spin += (vx / ya * .16f).coerceIn(-2.6f, 2.6f)
            val s = (abs(vx) / 26f).coerceIn(.25f, 1f); if (c.quiet >= .09f) { ring(i, s, true); out += i }
        }
        return out
    }

    /** A tap on chime [i] from the side [fromLeft]: a small push and a clear ring. */
    fun tap(i: Int, fromLeft: Boolean, strength: Float = .7f): Boolean {
        val c = chimes.getOrNull(i) ?: return false
        c.spin += (if (fromLeft) 1f else -1f) * (.9f + .6f * strength)
        if (c.quiet < .06f) return false
        ring(i, strength, true); return true
    }

    /** How much is still moving: the screen only draws while this is above nothing. */
    val stir get() = chimes.maxOf { abs(it.angle) * 4f + abs(it.spin) } + (if (breeze) 1f else 0f) + chimes.maxOf { it.glow }

    companion object {
        /** Seconds a chime takes to swing there and back. */
        fun period(reach: Float, g: Float = 40f) = (2 * PI * sqrt(2.0 * reach / (3.0 * g))).toFloat()
    }
}
