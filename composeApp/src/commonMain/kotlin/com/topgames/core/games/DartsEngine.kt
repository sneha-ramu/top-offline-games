package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** One dart in the board: millimetres from the middle, right and up. */
@Serializable
data class DartAt(val x: Float, val y: Float)

@Serializable
data class DartsState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false, val start: Int = 301,
    val mine: Int = start, val theirs: Int = start, /** 0: you, 1: the other. */ val turn: Int = 0,
    /** Darts of this visit and what they count. */ val darts: List<DartAt> = emptyList(), val scored: List<Int> = emptyList(), /** What the player had before this visit. */ val before: Int = start,
    val thrown: Int = 0, val bestVisit: Int = 0, val winner: Int = -1, val won: Int = 0, val lost: Int = 0
) { fun left(who: Int) = if (who == 0) mine else theirs }

/** Where a dart counts: [number] 1..20 or 25, times [times]; 0 for outside. */
data class Bed(val number: Int, val times: Int) {
    val points get() = number * times
    /** What is said on the screen. */
    val words get() = if (number == 0) "Miss" else if (number == 25) (if (times == 2) "Bull 50" else "25") else if (times == 3) "Treble $number" else if (times == 2) "Double $number" else "$number"
}
enum class DartNote { NEXT, VISIT, BUST, WON }
class DartResult(val state: DartsState, val bed: Bed, val note: DartNote, /** Points of a finished visit. */ val visit: Int)

object Darts {
    val Order = listOf(20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5)
    const val BULL = 6.35f
    const val RING = 15.9f
    const val T0 = 99f
    const val T1 = 107f
    const val D0 = 162f
    const val D1 = 170f
    const val EDGE = 225.5f

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, first: Int = 0, from: DartsState? = null) = DartsState(level, seed, endless, two, turn = first, won = from?.won ?: 0, lost = from?.lost ?: 0)
    fun skill(level: Int) = 1f - exp(-(level - 1) / 11f)

    fun bed(x: Float, y: Float): Bed {
        val r = hypot(x, y); if (r <= BULL) return Bed(25, 2); if (r <= RING) return Bed(25, 1); if (r > D1) return Bed(0, 0)
        val a = atan2(x, y) * 180f / PI.toFloat(); val i = ((a + 369f) / 18f).toInt() % 20
        return Bed(Order[i], if (r in T0..T1) 3 else if (r in D0..D1) 2 else 1)
    }
    /** The middle of a bed. */
    fun middle(b: Bed): DartAt { if (b.number == 25) return if (b.times == 2) DartAt(0f, 0f) else DartAt(0f, 11f); val a = Order.indexOf(b.number) * 18f * PI.toFloat() / 180f; val r = if (b.times == 3) (T0 + T1) / 2 else if (b.times == 2) (D0 + D1) / 2 else 132f; return DartAt(sin(a) * r, cos(a) * r) }

    private val singles = (1..20).toList() + 25
    /** Every bed worth throwing at, highest first. */
    val Beds = (singles.map { Bed(it, 1) } + singles.map { Bed(it, 2) } + (1..20).map { Bed(it, 3) }).sortedByDescending { it.points }
    private val ways = HashMap<Int, List<Bed>?>()
    private val Doubles = listOf(20, 16, 18, 12, 10, 8, 14, 6, 4, 2, 25, 19, 17, 15, 13, 11, 9, 7, 5, 3, 1)
    /** How to finish [left] with at most [darts] darts, the last one a double. Null when it cannot be done. */
    fun out(left: Int, darts: Int): List<Bed>? = ways.getOrPut(left * 4 + darts) {
        if (left < 2 || darts < 1 || left > 170) null
        else if (left <= 50 && left % 2 == 0 && (left <= 40 || left == 50)) listOf(Bed(left / 2, 2))
        else if (darts == 1) null
        else {
            var best: List<Bed>? = null; var top = -99f
            // Few darts first, then singles rather than trebles, then a friendly double at the end.
            for (b in Beds) { if (b.points >= left - 1) continue; val rest = out(left - b.points, darts - 1) ?: continue; val v = -10f * rest.size - (if (b.times == 1 && b.number != 25) 0f else if (b.times == 3) 2.2f + (20 - b.number) * .12f else 4f) - Doubles.indexOf(rest.last().number) * .25f; if (v > top) { top = v; best = listOf(b) + rest } }
            best
        }
    }

    /** The bed a good player would go for now. */
    fun wish(left: Int, darts: Int): Bed {
        out(left, darts)?.let { return it.first() }
        if (left > 60) return if (left <= 170 && left - 60 in listOf(169, 168, 166, 165, 163, 162, 159)) Bed(19, 3) else Bed(20, 3)
        // Leave a nice double for the next visit.
        for (d in listOf(40, 32, 36, 24, 20, 16, 8, 4, 2)) { val n = left - d; if (n in 1..20) return Bed(n, 1) }
        return Bed(1, 1)
    }

    fun land(s: DartsState, at: DartAt): DartResult {
        val b = bed(at.x, at.y); val me = s.turn; val left = s.left(me) - b.points; val darts = s.darts + at; val scored = s.scored + b.points
        fun put(n: DartsState, v: Int) = if (me == 0) n.copy(mine = v) else n.copy(theirs = v)
        val t = s.copy(darts = darts, scored = scored, thrown = s.thrown + if (me == 0) 1 else 0)
        if (left == 0 && b.times == 2) return DartResult(put(t, 0).copy(winner = me, bestVisit = if (me == 0) maxOf(s.bestVisit, scored.sum()) else s.bestVisit), b, DartNote.WON, scored.sum())
        if (left < 2) return DartResult(put(t, s.before), b, DartNote.BUST, 0)
        if (darts.size == 3) return DartResult(put(t, left).copy(bestVisit = if (me == 0) maxOf(s.bestVisit, scored.sum()) else s.bestVisit), b, DartNote.VISIT, scored.sum())
        return DartResult(put(t, left), b, DartNote.NEXT, scored.sum())
    }
    /** The darts come out of the board and the other player steps up. */
    fun step(s: DartsState): DartsState { val next = 1 - s.turn; return s.copy(turn = next, darts = emptyList(), scored = emptyList(), before = s.left(next)) }
    fun visitOver(s: DartsState) = s.winner < 0 && (s.darts.size >= 3 || s.darts.isNotEmpty() && s.left(s.turn) == s.before && s.scored.sum() > 0)

    /** Where the dart really lands. [off] is how rough the throw was, 0 perfect to 1 wild; a hurried or crooked swipe makes it big. */
    fun scatter(aim: DartAt, off: Float, rng: Random): DartAt { val w = 3.2f + 30f * off; val r = w * sqrt(-2f * ln(1f - rng.nextFloat() * .97f)) * .72f; val a = rng.nextFloat() * 2 * PI.toFloat(); return DartAt(aim.x + cos(a) * r * .85f, aim.y + sin(a) * r * 1.10f) }

    fun think(s: DartsState, k: Float = skill(s.level), rng: Random = Random(s.seed * 41 + s.thrown * 3 + s.mine * 7 + s.theirs * 13 + s.darts.size)): DartAt {
        val left = s.left(s.turn); val smart = k > .25f; val b = if (smart) wish(left, 3 - s.darts.size) else if (left in 2..40 && left % 2 == 0) Bed(left / 2, 2) else if (left > 60) Bed(20, 1) else wish(left, 3 - s.darts.size)
        return scatter(middle(b), 1.45f * (1f - k) * (1f - k) + .12f * (1f - k) + .15f, rng)
    }
    fun stars(s: DartsState) = if (s.thrown <= 15) 3 else if (s.thrown <= 27) 2 else 1
}
