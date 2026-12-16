package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * Hoop Shot: swipe the ball into the hoop. Metres; x right, y up, z away. You throw from (0, [Hoop.HAND], 0).
 * A level is a timed round with a goal; endless has no clock, and a miss only ends the run of points.
 */
@Serializable
data class HoopState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    val score: Int = 0, val left: Float = Hoop.ROUND, val time: Float = 0f,
    val streak: Int = 0, val shots: Int = 0, val makes: Int = 0, val swishes: Int = 0, val spot: Int = 0,
    val best: Int = 0, val over: Boolean = false
) {
    val goal get() = Hoop.goal(level)
    /** Three in a row sets the ball on fire: every basket counts double until a miss. */
    val fire get() = streak >= 3
}

enum class HoopEnd { SWISH, IN, BANK, RIM_OUT, MISS }
/** One throw: how far left or right of the rim's middle it is aimed, in metres, and how hard compared with just right. */
data class HoopThrow(val aim: Float, val power: Float)
class HoopFlight(val samples: List<V3>, val end: HoopEnd, val made: Int, val rimHits: List<Int>, val boardHits: List<Int>, val netAt: Int, val start: Float)

object Hoop {
    const val RIM_Y = 3.05f
    const val RIM_R = .235f
    const val TUBE = .010f
    const val BALL = .121f
    const val HAND = 1.30f
    const val ROUND = 40f
    const val DT = 1f / 240f
    /** From the rim's middle to the face of the board. */
    const val BACK = .38f
    const val BOARD_W = 1.83f
    const val BOARD_LOW = 2.90f
    const val BOARD_HIGH = 3.97f

    fun goal(level: Int) = 8 + 2 * (level - 1).coerceAtMost(6)
    /** How far away the rim is for this level and spot. */
    fun distance(s: HoopState): Float { val lv = if (s.endless) 1 + s.streak / 2 else s.level; val base = (3.0f + .16f * (lv - 1)).coerceAtMost(6.0f); val r = Random(s.seed * 7 + s.spot * 13); return (base + (r.nextFloat() - .3f) * .5f * min(1f, lv / 4f)).coerceIn(2.8f, 7.0f) }
    /** The angle you stand at, 0 straight in front. */
    fun angle(s: HoopState): Float { val lv = if (s.endless) 1 + s.streak / 2 else s.level; val most = (.08f * (lv - 1)).coerceAtMost(.75f); val r = Random(s.seed * 11 + s.spot * 29); return (r.nextFloat() * 2 - 1) * most }
    /** How far the hoop swings to each side, in metres. */
    fun swing(s: HoopState): Float { val lv = if (s.endless) s.streak / 2 else s.level - 5; return (.08f * lv).coerceIn(0f, 1.0f) }
    fun rim(s: HoopState, t: Float): V3 { val d = distance(s); val a = angle(s); val w = swing(s); return V3(d * sin(a) + w * sin(t * (.9f + .05f * w)), RIM_Y, d * cos(a)) }
    /** The middle the hoop swings about. */
    fun base(s: HoopState): V3 { val d = distance(s); val a = angle(s); return V3(d * sin(a), RIM_Y, d * cos(a)) }
    /** About how long a good throw is in the air, to see where a moving hoop will be. */
    fun airTime(s: HoopState): Float { val v = launch(s, HoopThrow(0f, 1f), 0f); return base(s).flat / v.flat.coerceAtLeast(.1f) }

    /** How a swipe becomes a throw: launched so it would fall through the middle at 45 degrees, at that speed times [power]. [HoopThrow.aim] is measured from [base]. */
    fun launch(s: HoopState, th: HoopThrow, t: Float): V3 {
        val c = base(s); val tx = c.x + th.aim; val d = hypot(tx, c.z); val h = RIM_Y + .02f - HAND; val a = kotlin.math.atan(2 * h / d + 1f)
        val v = sqrt(GRAVITY * d * d / (2 * cos(a) * cos(a) * (d * tan(a) - h))) * th.power; val dir = atan2(tx, c.z)
        return V3(sin(dir) * cos(a) * v, sin(a) * v, cos(dir) * cos(a) * v)
    }

    /** The whole flight, worked out before the picture shows it. [t] is the clock when the ball leaves the hand. */
    fun fly(s: HoopState, th: HoopThrow, t: Float): HoopFlight {
        var p = V3(0f, HAND, 0f); var v = launch(s, th, t); val out = ArrayList<V3>(); val rims = ArrayList<Int>(); val boards = ArrayList<Int>()
        var made = -1; var below = false; var n = 0; var lastRim = -99; var lastBoard = -99
        while (n < 240 * 4) {
            val c = rim(s, t + n * DT); val boardZ = c.z + BACK
            val nv = V3(v.x, v.y - GRAVITY * DT, v.z); val np = p + (v + nv) * (DT / 2); val was = p; p = np; v = nv
            // The rim: the nearest point of its ring.
            val q = V3(p.x - c.x, 0f, p.z - c.z); val ql = q.flat
            val ring = if (ql < 1e-5f) V3(c.x + RIM_R, RIM_Y, c.z) else V3(c.x + q.x / ql * RIM_R, RIM_Y, c.z + q.z / ql * RIM_R)
            val d = p - ring; val dl = d.length
            if (dl < BALL + TUBE) { val nrm = d * (1f / dl.coerceAtLeast(1e-5f)); val into = v dot nrm; if (into < 0f) { v = (v - nrm * ((1f + .58f) * into)) * .92f; if (n - lastRim > 8) rims += n; lastRim = n }; p = ring + nrm * (BALL + TUBE + .0005f) }
            // The board.
            if (p.z + BALL > boardZ && was.z + BALL <= boardZ + .02f && v.z > 0f && abs(p.x - c.x) < BOARD_W / 2 + BALL * .5f && p.y in BOARD_LOW - BALL * .5f..BOARD_HIGH + BALL * .5f) { p = p.copy(z = boardZ - BALL); v = V3(v.x * .88f, v.y * .9f, -v.z * .60f); if (n - lastBoard > 8) boards += n; lastBoard = n }
            if (p.y < BALL) { p = p.copy(y = BALL); v = V3(v.x * .82f, abs(v.y) * .70f, v.z * .82f) }
            if (made < 0 && was.y >= RIM_Y && p.y < RIM_Y && hypot(p.x - c.x, p.z - c.z) < RIM_R - BALL * .30f) made = n
            if (made < 0 && v.y < 0f && p.y < RIM_Y - .6f) below = true
            out += p; n++
            if (made >= 0 && n - made > 240 * 1.1f) break
            if (below && n > 240 * 1.6f && made < 0) break
        }
        val end = when { made < 0 -> if (rims.isNotEmpty() || boards.isNotEmpty()) HoopEnd.RIM_OUT else HoopEnd.MISS; rims.isEmpty() && boards.isEmpty() -> HoopEnd.SWISH; boards.isNotEmpty() && rims.isEmpty() -> HoopEnd.BANK; else -> HoopEnd.IN }
        return HoopFlight(out, end, made, rims, boards, made, t)
    }

    fun points(s: HoopState, end: HoopEnd) = when (end) { HoopEnd.SWISH -> 3; HoopEnd.IN, HoopEnd.BANK -> 2; else -> 0 } * (if (s.fire) 2 else 1)

    /** The state once the throw is over. The clock keeps running in the picture; [took] is how long the throw kept the ball away. */
    fun after(s: HoopState, f: HoopFlight): HoopState {
        val made = f.made >= 0; val pts = points(s, f.end)
        val streak = if (made) s.streak + 1 else 0
        val score = if (s.endless) (if (made) s.score + pts else 0) else s.score + pts
        return s.copy(score = score, streak = streak, shots = s.shots + 1, makes = s.makes + if (made) 1 else 0, swishes = s.swishes + if (f.end == HoopEnd.SWISH) 1 else 0, spot = if (made) s.spot + 1 else s.spot, best = max(s.best, if (s.endless) score else s.score + pts))
    }
    fun stars(s: HoopState) = if (s.score >= s.goal * 1.6f) 3 else if (s.score >= s.goal * 1.25f) 2 else 1
}
