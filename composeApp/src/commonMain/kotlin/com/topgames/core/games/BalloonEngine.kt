package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * One balloon: its colour, and what is printed on it. [kind] says what matters this round:
 * 0 its colour, 1 the shape on it, 2 the number on it, 3 the letter on it. [value] is that colour, shape, number or letter.
 */
@Serializable
data class BalloonRide(val kind: Int, val value: Int, val colour: Int, val n: Int = 0)

@Serializable
data class BalloonState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    /** What matters: 0 colours, 1 shapes, 2 numbers, 3 letters. */
    val kind: Int = 0,
    /** The things to pop, one after another (each a colour, shape, number or letter). */
    val targets: List<Int> = emptyList(),
    /** Which target the card shows now. */
    val step: Int = 0,
    /** How many of each target to pop. */
    val need: Int = 3,
    /** Popped of the target on the card. */
    val got: Int = 0,
    /** The values balloons may carry this level (the targets and some others). */
    val pool: List<Int> = emptyList(),
    /** Balloons let go so far: the next one is worked out from the seed and this. */
    val made: Int = 0,
    /** Balloons let go since the last one with the target on it. */
    val since: Int = 0,
    val popped: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = kind in 0..3 && targets.isNotEmpty() && targets.all { it in pool } && step in 0..targets.size && need in 1..9 && got in 0 until need && pool.size in 2..Balloon.MAX_POOL && pace in 0..2
}

object Balloon {
    const val MAX_POOL = 8
    val ColourNames = listOf("red", "orange", "yellow", "green", "blue", "purple", "pink")
    val ShapeNames = listOf("circle", "square", "triangle", "star", "heart", "moon", "diamond", "flower")
    private val KindSize = listOf(ColourNames.size, ShapeNames.size, 10, 26)

    /** How each level is made: what matters, how many different balloons fly, how many targets and how many of each. */
    private data class Plan(val kind: Int, val pool: Int, val targets: Int, val need: Int, val top: Int = KindSize[kind])
    private fun plan(level: Int): Plan = when (level) {
        1 -> Plan(0, 2, 2, 3); 2 -> Plan(0, 3, 3, 3); 3 -> Plan(1, 3, 3, 3); 4 -> Plan(2, 3, 3, 3, top = 3)
        5 -> Plan(0, 4, 3, 4); 6 -> Plan(1, 4, 3, 4); 7 -> Plan(2, 4, 3, 4, top = 5); 8 -> Plan(3, 3, 3, 3, top = 6)
        9 -> Plan(0, 5, 3, 4); 10 -> Plan(1, 5, 3, 4); 11 -> Plan(2, 5, 3, 4, top = 10); 12 -> Plan(3, 4, 3, 4, top = 12)
        else -> { val k = level % 4; Plan(k, minOf(4 + level / 6, if (k == 0) 7 else MAX_POOL), 3, minOf(4 + level / 12, 6)) }
    }
    private fun planFor(pace: Int, r: Random): Plan = when (pace) {
        0 -> Plan(r.nextInt(2), 3, 1, 4)
        1 -> r.nextInt(4).let { Plan(it, 4, 1, 5, top = if (it == 2) 5 else KindSize[it]) }
        else -> r.nextInt(4).let { Plan(it, if (it == 0) 6 else 7, 1, 6) }
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): BalloonState {
        val r = Random(seed); val p = if (endless) planFor(pace, r) else plan(level)
        // Numbers 1..top, letters from a stretch of the alphabet that moves on as the levels rise.
        val all = when (p.kind) {
            2 -> (0 until p.top.coerceAtMost(10)).toList()
            3 -> { val span = p.top.coerceIn(p.pool, 26); val from = if (endless) r.nextInt(0, 27 - span) else ((level - 8) / 4 * 5).mod(27 - span); (from until from + span).toList() }
            else -> (0 until KindSize[p.kind]).toList()
        }
        val pool = all.shuffled(r).take(p.pool.coerceAtMost(all.size)).sorted()
        val targets = pool.shuffled(r).take(p.targets.coerceAtMost(pool.size))
        return BalloonState(level, endless, pace, p.kind, targets, 0, p.need, 0, pool, 0, 0, 0, done, 0, seed)
    }

    /** Spreads nearby seeds far apart, so balloon after balloon is truly mixed. */
    private fun mix(a: Int, b: Int): Int { var h = a * 374_761_393 + b * 668_265_263 + 144_665; h = (h xor (h ushr 13)) * 1_274_126_177; return h xor (h ushr 16) }

    fun target(s: BalloonState): Int? = s.targets.getOrNull(s.step)
    fun won(s: BalloonState) = s.step >= s.targets.size
    /** How far through the level, 0..1. */
    fun progress(s: BalloonState) = ((s.step * s.need + s.got).toFloat() / (s.targets.size * s.need)).coerceIn(0f, 1f)
    fun total(s: BalloonState) = s.targets.size * s.need
    fun poppedRight(s: BalloonState) = (s.step * s.need + s.got).coerceAtMost(total(s))

    /**
     * Lets the next balloon go. What it carries comes from the seed; one in every three at the most comes without the
     * target, so the one on the card is never long in coming.
     */
    fun release(s: BalloonState): Pair<BalloonState, BalloonRide> {
        val r = Random(mix(s.seed, s.made)); val t = target(s)
        val v = if (t != null && (s.since >= 2 || r.nextInt(100) < 38)) t else s.pool[r.nextInt(s.pool.size)]
        val colour = if (s.kind == 0) v else r.nextInt(ColourNames.size)
        val ride = BalloonRide(s.kind, v, colour, s.made)
        return s.copy(made = s.made + 1, since = if (v == t) 0 else s.since + 1) to ride
    }

    fun isTarget(s: BalloonState, b: BalloonRide) = b.kind == s.kind && b.value == target(s)

    /** A balloon was popped. Any balloon may be popped; only the one on the card counts. */
    fun pop(s: BalloonState, b: BalloonRide): BalloonState {
        if (won(s) || !isTarget(s, b)) return s.copy(popped = s.popped + 1)
        val got = s.got + 1
        return if (got >= s.need) s.copy(step = s.step + 1, got = 0, popped = s.popped + 1, since = 0) else s.copy(got = got, popped = s.popped + 1)
    }

    fun next(s: BalloonState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1)

    /** How fast the balloons rise, in board heights a second: slow at first, never hurried. */
    fun speed(s: BalloonState) = if (s.endless) listOf(.085f, .1f, .12f)[s.pace] else (.075f + .004f * s.level).coerceAtMost(.13f)
    /** How many balloons fly at once. */
    fun crowd(s: BalloonState) = if (s.endless) listOf(5, 6, 7)[s.pace] else (4 + s.pool.size / 2).coerceAtMost(7)

    fun name(kind: Int, v: Int): String = when (kind) { 0 -> ColourNames[v]; 1 -> ShapeNames[v]; 2 -> "${v + 1}"; else -> ('A' + v).toString() }
    fun describe(b: BalloonRide) = when (b.kind) { 0 -> "a ${ColourNames[b.colour]} balloon"; 1 -> "a ${ColourNames[b.colour]} balloon with a ${ShapeNames[b.value]}"; 2 -> "a ${ColourNames[b.colour]} balloon with the number ${b.value + 1}"; else -> "a ${ColourNames[b.colour]} balloon with the letter ${'A' + b.value}" }

    fun hint(s: BalloonState): String? {
        val t = target(s) ?: return null
        return when (s.kind) {
            0 -> "Pop the ${ColourNames[t]} balloons, the same colour as the one on the sign."
            1 -> "Pop the balloons with a ${ShapeNames[t]} on them, like the sign."
            2 -> "Pop the balloons with the number ${t + 1} on them, like the sign."
            else -> "Pop the balloons with the letter ${'A' + t} on them, like the sign."
        }
    }
}
