package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Field goal. Metres: the ball is held at (hash, 0, 0), z points to the posts, which stand [FieldGoal.posts] away.
 * The crossbar is 3.05 m high and the uprights 5.64 m apart (2.82 m each side of the middle).
 */

@Serializable
data class FieldGoalState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    val kick: Int = 0, val made: Int = 0, val results: List<Boolean> = emptyList(),
    val run: Int = 0, val best: Int = 0, val longest: Int = 0, val over: Boolean = false
)

enum class GoalKick { GOOD, DOINK_GOOD, WIDE_LEFT, WIDE_RIGHT, SHORT, POST_OUT, BAR_OUT }
data class KickInput(val angle: Float, val power: Float, val hook: Float)
class KickFlight(val samples: List<V3>, val result: GoalKick, val crossAt: Int, val touchAt: Int) { val good get() = result == GoalKick.GOOD || result == GoalKick.DOINK_GOOD }

object FieldGoal {
    const val YARD = .9144f
    const val BAR = 3.05f
    const val HALF = 2.82f
    const val UP = 9.14f
    const val BALL = .11f
    const val DT = 1f / 240f
    const val KICKS = 5
    private const val LAUNCH = .66f

    /** Yards of the kick, as the scoreboard says it (line of scrimmage plus 17). */
    fun yards(s: FieldGoalState, kick: Int = s.kick): Int = if (s.endless) (22 + 3 * s.run).coerceAtMost(66) else (20 + 3 * (s.level - 1) + 2 * kick).coerceAtMost(62)
    fun posts(s: FieldGoalState) = yards(s) * YARD
    /** Where across the field the ball is held, metres from the middle. */
    fun hash(s: FieldGoalState, kick: Int = s.kick): Float {
        val k = if (s.endless) s.run else s.level - 1 + kick / 2; if (k <= 0) return 0f
        val wide = (1.6f + .55f * k).coerceAtMost(if (s.endless || s.level < 10) 6f else 10f)
        return listOf(-1f, 0f, 1f, -.5f, .5f)[Random(s.seed * 7 + kick * 13 + s.run * 31).nextInt(5)] * wide
    }
    /** Wind across (x) and along (z), m/s. */
    fun wind(s: FieldGoalState, kick: Int = s.kick): Pair<Float, Float> {
        val k = if (s.endless) s.run else s.level - 1 + kick / 3; val most = (.6f * k).coerceAtMost(7f); if (most <= 0f) return 0f to 0f
        val r = Random(s.seed * 11 + kick * 17 + s.run * 29); return (r.nextFloat() * 2 - 1) * most to (r.nextFloat() * 2 - 1) * most * .6f
    }
    fun need(level: Int) = if (level < 4) 3 else 4

    /** The speed that would carry a kick some way past the bar from this distance. */
    fun speedFor(d: Float) = sqrt(GRAVITY * (d + 10f) / sin(2 * LAUNCH)) * 1.04f

    /** The whole flight. [KickInput.angle] is measured from the line straight to the middle of the posts. */
    fun fly(s: FieldGoalState, k: KickInput): KickFlight {
        val d = posts(s); val hx = hash(s); val (wx, wz) = wind(s); val toMid = kotlin.math.atan2(-hx, d) + k.angle
        val v0 = speedFor(d) * k.power
        var p = V3(hx, BALL, 0f); var v = V3(sin(toMid) * cos(LAUNCH) * v0, sin(LAUNCH) * v0, cos(toMid) * cos(LAUNCH) * v0)
        val out = ArrayList<V3>(); var crossAt = -1; var touch = -1; var result = GoalKick.SHORT; var n = 0; var decided = false
        while (n < 240 * 6) {
            val air = V3(v.x - wx, v.y, v.z - wz); val sp = air.length
            val acc = V3(-air.x * sp * .0045f + k.hook * 2.2f * (1f - n / 600f).coerceAtLeast(0f), -GRAVITY - air.y * sp * .0045f, -air.z * sp * .0045f)
            val nv = v + acc * DT; val np = p + (v + nv) * (DT / 2)
            if (!decided && p.z < d && np.z >= d) {
                val f = (d - p.z) / (np.z - p.z); val x = p.x + (np.x - p.x) * f; val y = p.y + (np.y - p.y) * f; crossAt = n
                val ax = abs(x)
                result = when {
                    y < BAR - BALL - .06f -> GoalKick.SHORT
                    abs(y - BAR) < BALL + .06f && ax < HALF -> if (y >= BAR) GoalKick.DOINK_GOOD else GoalKick.BAR_OUT
                    abs(ax - HALF) < BALL + .05f && y < BAR + UP -> if (ax < HALF) GoalKick.DOINK_GOOD else GoalKick.POST_OUT
                    ax < HALF -> GoalKick.GOOD
                    x < 0 -> GoalKick.WIDE_LEFT
                    else -> GoalKick.WIDE_RIGHT
                }
                decided = true
                if (result == GoalKick.DOINK_GOOD || result == GoalKick.POST_OUT || result == GoalKick.BAR_OUT) {
                    touch = n; val goesIn = result == GoalKick.DOINK_GOOD
                    v = if (abs(y - BAR) < BALL + .06f) V3(nv.x * .6f, abs(nv.y) * .4f * (if (goesIn) 1f else -1f) + 1f, nv.z * (if (goesIn) .35f else -.3f))
                        else V3(-nv.x * .5f + (if (x > 0) -1f else 1f) * (if (goesIn) 2.2f else -2.2f), nv.y * .6f, nv.z * (if (goesIn) .5f else -.25f))
                    p = V3(x, y, d + (if (goesIn) .05f else -.05f)); out += p; n++; continue
                }
            }
            p = np; v = nv
            if (p.y < BALL) { p = p.copy(y = BALL); v = V3(v.x * .5f, abs(v.y) * .35f, v.z * .5f); if (touch < 0 && decided) touch = n; if (!decided && v.length < 3f) { decided = true; result = GoalKick.SHORT; crossAt = n } }
            out += p; n++
            if (decided && n - max(crossAt, 0) > 240 * 1.2f) break
            if (!decided && p.z < -2f) { decided = true; crossAt = n }
        }
        return KickFlight(out, result, crossAt, touch)
    }

    fun after(s: FieldGoalState, f: KickFlight): FieldGoalState {
        val ok = f.good; val yd = yards(s)
        if (s.endless) { val run = if (ok) s.run + 1 else 0; return s.copy(kick = s.kick + 1, run = run, best = max(s.best, run), longest = if (ok) max(s.longest, yd) else s.longest, results = (s.results + ok).takeLast(8)) }
        val results = s.results + ok; val made = s.made + if (ok) 1 else 0; val left = KICKS - results.size
        val over = results.size >= KICKS || made + left < need(s.level)
        return s.copy(kick = s.kick + 1, made = made, results = results, over = over, longest = if (ok) max(s.longest, yd) else s.longest)
    }
    fun won(s: FieldGoalState) = s.made >= need(s.level)
    fun stars(s: FieldGoalState) = if (s.made == KICKS) 3 else if (s.made > need(s.level)) 2 else 1
}
