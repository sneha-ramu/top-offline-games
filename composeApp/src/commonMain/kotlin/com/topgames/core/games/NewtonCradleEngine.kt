package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A small calm thing to do with the cradle. */
enum class CradleGoal { CLICKS, LIFT, MATERIAL, SLOW, LONG }

/** The cradle's balls: what they are made of decides the sound, how bouncy they are and how long they keep going. */
enum class CradleMaterial(val word: String, val bounce: Float, val air: Float) { STEEL("steel", .985f, .02f), GLASS("glass", .97f, .05f), WOOD("wood", .80f, .22f) }

@Serializable
data class CradleState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val balls: Int = 5,
    val material: CradleMaterial = CradleMaterial.STEEL,
    val slow: Boolean = false,
    val goal: CradleGoal = CradleGoal.CLICKS,
    /** For LIFT: how many balls to lift together. For MATERIAL: which material counts. */
    val need: Int = 1,
    val target: Int = 10,
    val progress: Int = 0,
    val done: Int = 0,
    val clicks: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = balls in 3..7 && target > 0 && progress in 0..target
}

object Cradle {
    private val Order = listOf(CradleGoal.CLICKS, CradleGoal.LIFT, CradleGoal.MATERIAL, CradleGoal.SLOW, CradleGoal.LIFT, CradleGoal.LONG, CradleGoal.MATERIAL)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1): CradleState {
        val base = CradleState(level, endless, pace, balls = if (endless) 5 else (5 + (level - 1) / 7).coerceAtMost(7), seed = seed)
        return pick(base, if (endless) Random(seed).nextInt(Order.size) else (level - 1) % Order.size)
    }

    /** Sets up the goal number [k] of the list, sized for the level (or for the chosen pace in Endless). */
    fun pick(s: CradleState, k: Int): CradleState {
        val g = Order[k.mod(Order.size)]; val grow = if (s.endless) s.pace * 4 + s.done.coerceAtMost(8) else (s.level - 1) / 3
        val rng = Random(s.seed + s.done * 17)
        return when (g) {
            CradleGoal.CLICKS -> s.copy(goal = g, need = 1, target = (12 + grow * 3).coerceAtMost(40))
            CradleGoal.LIFT -> s.copy(goal = g, need = (2 + rng.nextInt(if (s.balls >= 6 && grow > 2) 3 else 2)).coerceAtMost(s.balls - 1), target = (8 + grow * 2).coerceAtMost(30))
            CradleGoal.MATERIAL -> { val m = listOf(CradleMaterial.GLASS, CradleMaterial.WOOD, CradleMaterial.STEEL).filter { it != s.material }[rng.nextInt(2)]; s.copy(goal = g, need = m.ordinal, target = (10 + grow * 2).coerceAtMost(30)) }
            CradleGoal.SLOW -> s.copy(goal = g, need = 1, target = (6 + grow).coerceAtMost(16))
            CradleGoal.LONG -> s.copy(goal = g, need = 1, target = (16 + grow * 2).coerceAtMost(36))
        }.copy(progress = 0)
    }

    fun goalText(s: CradleState): String = when (s.goal) {
        CradleGoal.CLICKS -> "Make it click"
        CradleGoal.LIFT -> "Lift ${s.need} together"
        CradleGoal.MATERIAL -> "Swing ${CradleMaterial.entries[s.need].word}"
        CradleGoal.SLOW -> "Slow motion"
        CradleGoal.LONG -> "One long swing"
    }
    fun valueText(s: CradleState) = "${s.progress} of ${s.target} " + if (s.goal == CradleGoal.LONG) "in a row" else "clicks"

    /**
     * One click was heard. [lifted] is how many balls the last let-go lifted together, [sinceTouch] counts clicks since
     * the player last touched the balls.
     */
    fun click(s: CradleState, lifted: Int, sinceTouch: Int): CradleState {
        val counts = when (s.goal) {
            CradleGoal.CLICKS -> true
            CradleGoal.LIFT -> lifted == s.need
            CradleGoal.MATERIAL -> s.material.ordinal == s.need
            CradleGoal.SLOW -> s.slow
            CradleGoal.LONG -> true
        }
        val p = when { s.goal == CradleGoal.LONG -> maxOf(s.progress, sinceTouch.coerceAtMost(s.target)); counts -> (s.progress + 1).coerceAtMost(s.target); else -> s.progress }
        return s.copy(clicks = s.clicks + 1, progress = p)
    }

    fun goalDone(s: CradleState) = s.progress >= s.target
    fun advance(s: CradleState): CradleState { val n = s.copy(done = s.done + 1); return if (won(n)) n else pick(n, if (s.endless) Random(s.seed + n.done * 7).nextInt(Order.size) else Order.indexOf(s.goal) + 1) }
    fun won(s: CradleState) = !s.endless && s.done >= 1
    fun stars(s: CradleState) = (3 - s.hints).coerceIn(1, 3)

    fun hint(s: CradleState): String = when (s.goal) {
        CradleGoal.CLICKS -> "Pull the ball on the left out to the side and let it go."
        CradleGoal.LIFT -> "Drag the ${if (s.need == 2) "second" else if (s.need == 3) "third" else "${s.need}th"} ball from the left outwards: the balls beside it come along."
        CradleGoal.MATERIAL -> if (s.material.ordinal == s.need) "Now lift a ball and let go: these clicks count." else "Tap ${CradleMaterial.entries[s.need].word.replaceFirstChar { it.uppercase() }} below to change the balls."
        CradleGoal.SLOW -> if (s.slow) "Lift a ball and watch it swing slowly." else "Turn on Slow below, then lift a ball and let go."
        CradleGoal.LONG -> if (s.material == CradleMaterial.STEEL) "Lift a ball high, let go, and leave it to swing." else "Choose steel below: it swings longest. Then lift a ball and leave it."
    }
}

/** A click: how hard (0..1) and where, between ball [at] and the next one. */
data class CradleClick(val at: Int, val strength: Float)

/**
 * The balls swinging. Each hangs from its own point on the bar on a string of length [length]; at rest they just touch.
 * Knocks are solved one pair at a time, back and forth along the row, so a push travels through the middle balls to the
 * far end in the same instant, as in a real cradle.
 */
class CradleRig(val count: Int, var material: CradleMaterial) {
    val radius = .55f
    val length = 2.4f
    val g = 22.5f
    val angle = FloatArray(count); val spin = FloatArray(count)
    /** Where each string is tied, across the bar. The middle ball hangs at x = 0. */
    fun pivot(i: Int) = (i - (count - 1) / 2f) * radius * 2f
    fun x(i: Int) = pivot(i) + sin(angle[i]) * length
    fun y(i: Int) = cos(angle[i]) * length
    val clicks = ArrayList<CradleClick>()
    /** The balls the finger holds: from [heldFrom] to [heldTo], all at one angle. */
    var heldFrom = -1; var heldTo = -1; private var heldAngle = 0f; private var heldSpin = 0f
    var lifted = 1; var sinceTouch = 0
    private var quiet = 0f

    fun step(dt: Float) {
        for (i in 0 until count) {
            if (i in heldFrom..heldTo) { angle[i] = heldAngle; spin[i] = heldSpin; continue }
            spin[i] += (-g / length * sin(angle[i]) - material.air * spin[i]) * dt
            angle[i] += spin[i] * dt
        }
        quiet += dt
        solve()
    }

    private fun solve() {
        var hardest = 0f; var where = -1
        for (pass in 0 until count * 4) {
            var any = false
            val order = if (pass % 2 == 0) (0 until count - 1) else (count - 2 downTo 0)
            for (i in order) {
                val j = i + 1; val gap = x(j) - x(i) - radius * 2f
                val vi = spin[i] * length * cos(angle[i]); val vj = spin[j] * length * cos(angle[j]); val closing = vi - vj
                if (gap < 1e-4f && closing > 1e-4f) {
                    val e = material.bounce; val ni = ((1 - e) * vi + (1 + e) * vj) / 2f; val nj = ((1 + e) * vi + (1 - e) * vj) / 2f
                    val hi = i in heldFrom..heldTo; val hj = j in heldFrom..heldTo
                    if (!hi) spin[i] = ni / (length * cos(angle[i])) else if (!hj) spin[j] = (2 * vi - vj) / (length * cos(angle[j]))
                    if (!hj) spin[j] = nj / (length * cos(angle[j])) else if (!hi) spin[i] = (2 * vj - vi) / (length * cos(angle[i]))
                    if (closing > hardest) { hardest = closing; where = i }
                    any = true
                }
                // Never let two balls sink into each other.
                if (gap < -1e-4f) {
                    any = true; val hi = i in heldFrom..heldTo; val hj = j in heldFrom..heldTo
                    val fi = if (hi) 0f else if (hj) -gap else -gap / 2f; val fj = if (hj) 0f else if (hi) -gap else -gap / 2f
                    if (fi > 0f) angle[i] = asin(((x(i) - fi - pivot(i)) / length).coerceIn(-.99f, .99f))
                    if (fj > 0f) angle[j] = asin(((x(j) + fj - pivot(j)) / length).coerceIn(-.99f, .99f))
                }
            }
            if (!any) break
        }
        if (hardest > .25f && quiet > .05f) { quiet = 0f; sinceTouch++; clicks += CradleClick(where, (hardest / 7f).coerceIn(.08f, 1f)) }
    }

    /** The ball under a point, in world units (x across from the middle, y down from the bar). Its string can be caught too. */
    fun hit(px: Float, py: Float): Int? = (0 until count).filter { i -> val dx = px - x(i); val dy = py - y(i); dx * dx + dy * dy < radius * radius * 2.6f || (py in .3f..y(i) && kotlin.math.abs(px - (pivot(i) + (x(i) - pivot(i)) * py / y(i))) < radius * .9f) }
        .minByOrNull { i -> abs(px - x(i)) + abs(py - y(i)) * .3f }

    /** Picks up ball [i] and the balls beside it on the side it is pulled towards ([left] true: towards the left). */
    fun grab(i: Int, left: Boolean) { if (left) { heldFrom = 0; heldTo = i } else { heldFrom = i; heldTo = count - 1 }; heldAngle = angle[i]; heldSpin = 0f; sinceTouch = 0 }

    /** Moves the held balls so the grabbed one follows the finger along its swing. Only outwards: the rest hang free. */
    fun drag(px: Float, py: Float, dt: Float) {
        if (heldFrom < 0) return
        val k = if (heldFrom == 0) heldTo else heldFrom
        var a = kotlin.math.atan2(px - pivot(k), py.coerceAtLeast(.3f)).coerceIn(-1.05f, 1.05f)
        a = if (heldFrom == 0) a.coerceAtMost(0f) else a.coerceAtLeast(0f)
        heldSpin = ((a - heldAngle) / dt.coerceAtLeast(1f / 240f)).coerceIn(-6f, 6f); heldAngle = a
        for (j in heldFrom..heldTo) { angle[j] = a; spin[j] = heldSpin }
    }

    fun letGo() { if (heldFrom < 0) return; lifted = heldTo - heldFrom + 1; heldFrom = -1; heldTo = -1; sinceTouch = 0 }
    val holding get() = heldFrom >= 0

    /** How much is moving: the screen stops drawing when everything hangs still. */
    val stir get() = (0 until count).maxOf { abs(angle[it]) * 3f + abs(spin[it]) } + if (holding) 1f else 0f

    /** Settles the balls a little when they barely move, so the cradle does come to rest. */
    fun settle() { if (holding) return; for (i in 0 until count) if (abs(spin[i]) < .02f && abs(angle[i]) < .004f) { spin[i] = 0f; angle[i] = 0f } }

    companion object { val Swing = (2 * PI).toFloat() }
}
