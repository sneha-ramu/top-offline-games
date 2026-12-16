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
import kotlin.random.Random

/*
 * Home run derby. Metres: home plate at (0, 0, 0), z points to centre field, x to the right seen from behind the plate
 * (first base side). The pitcher lets go about 17.4 m away. The batter is right-handed and stands on the left of the plate.
 * Every swing that is not a home run is an out; a pitch that is let go by costs nothing.
 */

@Serializable
data class DerbyState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    /** Pitches thrown so far: the next pitch comes from the seed and this number. */
    val pitch: Int = 0,
    val outs: Int = 0, val homers: Int = 0, val longest: Int = 0, val total: Int = 0,
    /** Last results, newest last: 1 a home run, 0 an out. */
    val log: List<Int> = emptyList(),
    /** Endless: derbies played, and the most home runs in one. */
    val derbies: Int = 0, val best: Int = 0,
    val over: Boolean = false
)

enum class DerbyPitch { FASTBALL, CURVE, CHANGE }
enum class DerbyResult { HOME_RUN, FLY_OUT, GROUND_OUT, FOUL, OFF_WALL, MISS }

/** One pitch. Leaves the hand at [from] and crosses the front of the plate at [to] after [time] seconds; [bend] pulls it aside and down. */
class DerbyBall(val kind: DerbyPitch, val speed: Float, val from: V3, val to: V3, val bend: V3, val inZone: Boolean) {
    val time = (from.z - Derby.PLATE) / speed
    private val vx = (to.x - from.x - .5f * bend.x * time * time) / time
    private val vy = (to.y - from.y - .5f * (bend.y - GRAVITY) * time * time) / time
    fun at(t: Float) = V3(from.x + vx * t + .5f * bend.x * t * t, from.y + vy * t + .5f * (bend.y - GRAVITY) * t * t, from.z - speed * t)
    fun velocity(t: Float) = V3(vx + bend.x * t, vy + (bend.y - GRAVITY) * t, -speed)
    /** When it reaches a place [z] metres in front of the plate. */
    fun timeAt(z: Float) = (from.z - z) / speed
    val mph get() = (speed * 2.237f).toInt()
    /** Turns a second, for the drawing. */
    val spin get() = when (kind) { DerbyPitch.FASTBALL -> 38f; DerbyPitch.CURVE -> 42f; DerbyPitch.CHANGE -> 25f }
}

/** A swing that met the ball, and where it went. [path] is sampled every [Derby.DT] seconds until it lands or is caught. */
class DerbyHit(val result: DerbyResult, val exit: Float, val launch: Float, val spray: Float, val path: List<V3>, val feet: Int, val quality: Float, val off: Float) {
    val homer get() = result == DerbyResult.HOME_RUN
    val seconds get() = path.size * Derby.DT
}

object Derby {
    const val OUTS = 10
    const val PLATE = .30f
    /** The ball is met this far in front of the plate when the timing is perfect. */
    const val MEET = .55f
    /** From the tap until the bat is through the zone. */
    const val SWING = .15f
    const val WALL = 3.0f
    const val BALL = .037f
    const val DT = 1f / 120f
    /** The fence is a circle: centre [FENCE_MID] metres out, [FENCE_R] round. 100 m down the lines, 122 m to centre. */
    const val FENCE_MID = 47.6f
    const val FENCE_R = 74.4f
    val RELEASE = V3(-.30f, 1.78f, 17.4f)

    fun need(level: Int) = (3 + (level - 1) / 4).coerceAtMost(8)
    /** How hard the pitcher throws: from a gentle 67 mph to 96 mph. [k] is the level, or the run in endless. */
    private fun heat(k: Int) = (30f + 1.15f * (k - 1)).coerceAtMost(43f)
    private fun strength(s: DerbyState) = if (s.endless) 1 + s.homers + s.derbies * 2 else s.level

    fun pitch(s: DerbyState, index: Int = s.pitch): DerbyBall {
        val r = Random(s.seed * 7919 + index * 104729 + s.derbies * 31 + 17); val k = strength(s)
        val curveShare = if (k < 3) 0f else min(.35f, .12f + .02f * k); val changeShare = if (k < 2) 0f else min(.30f, .14f + .015f * k)
        val roll = r.nextFloat()
        val kind = if (roll < curveShare) DerbyPitch.CURVE else if (roll < curveShare + changeShare) DerbyPitch.CHANGE else DerbyPitch.FASTBALL
        val fast = heat(k) * (.97f + .06f * r.nextFloat())
        val (speed, bend) = when (kind) {
            DerbyPitch.FASTBALL -> fast to V3(0f, 4.5f, 0f)
            DerbyPitch.CHANGE -> fast * .80f to V3(-1.2f, 2.0f, 0f)
            DerbyPitch.CURVE -> fast * .78f to V3(4.5f, -7.5f, 0f)
        }
        val wild = r.nextFloat() < (if (k < 3) .06f else .14f)
        val tx = if (wild) (if (r.nextBoolean()) .40f else -.40f) else (r.nextFloat() - .5f) * .42f
        val ty = if (wild && r.nextBoolean()) (if (r.nextBoolean()) .34f else 1.22f) else .62f + r.nextFloat() * .40f
        return DerbyBall(kind, speed, RELEASE.copy(x = RELEASE.x + (r.nextFloat() - .5f) * .1f), V3(tx, ty, PLATE), bend, !wild)
    }

    /** Distance to the wall along the ground in direction [spray] (radians, 0 = centre field, + to the right). */
    fun fence(spray: Float): Float {
        val b = cos(spray) * FENCE_MID; return b + sqrt(b * b - (FENCE_MID * FENCE_MID - FENCE_R * FENCE_R))
    }

    /** The width of good timing in seconds. A power swing (a swipe) hits further but asks for better timing. */
    fun window(s: DerbyState, power: Boolean): Float {
        val k = strength(s); val easy = if (s.endless) 0f else ((5 - s.level) / 4f).coerceIn(0f, 1f)
        return (if (power) .062f else .080f) * (1f + .35f * easy) * (if (k > 15) .92f else 1f)
    }

    /**
     * The swing. [off] is how late the bat came, in seconds (below 0 is early). Null when it missed.
     * [rng] adds the little scatter every real swing has.
     */
    fun swing(s: DerbyState, ball: DerbyBall, off: Float, power: Boolean, rng: Random = Random(s.seed * 31 + s.pitch)): DerbyHit? {
        val w = window(s, power) * (if (ball.inZone) 1f else .75f); if (abs(off) > w) return null
        val k = off / w; var q = 1f - k * k; if (!ball.inZone) q *= .55f
        val exit = (if (power) 47.5f else 43.3f) * (.58f + .42f * q) + ball.speed * .10f
        val clean = q > .55f
        val launch = if (clean) (if (power) 28f else 23f) + (rng.nextFloat() - .5f) * 14f * (1.1f - q) - (if (ball.kind == DerbyPitch.CURVE) 4f * (1f - q) else 0f)
            else if (rng.nextFloat() < .5f) -8f + rng.nextFloat() * 14f else 45f + rng.nextFloat() * 22f
        val spray = (k * 40f + (rng.nextFloat() - .5f) * 10f) * PI.toFloat() / 180f
        val la = launch * PI.toFloat() / 180f
        val start = ball.at(ball.timeAt(MEET) + off).let { it.copy(z = it.z.coerceIn(-.2f, 1.6f)) }
        val v = V3(sin(spray) * cos(la) * exit, sin(la) * exit, cos(spray) * cos(la) * exit)
        return fly(start, v, spray, q, off, exit, launch)
    }

    private fun fly(start: V3, v0: V3, spray: Float, q: Float, off: Float, exit: Float, launch: Float): DerbyHit {
        var b = Flying(start, v0); val path = ArrayList<V3>(900); path += start
        val fair = abs(spray) < 45f * PI.toFloat() / 180f; val wall = fence(spray.coerceIn(-.78f, .78f))
        val lift = (.10f + .14f * q) * GRAVITY * (if (launch > 8f) 1f else .3f)
        val ground = launch < 10f || exit < 30f && launch < 20f
        var result: DerbyResult? = if (!fair) DerbyResult.FOUL else null; var bounced = 0; var crossed = false
        while (path.size < 1500) {
            val before = b.at; b = b.fly(DT, .0052f, V3(0f, if (bounced == 0) lift else 0f, 0f)); val now = b.at
            if (fair && !crossed && hypot(before.x, before.z) < wall && hypot(now.x, now.z) >= wall) {
                crossed = true
                if (now.y > WALL + BALL) result = DerbyResult.HOME_RUN
                else { if (result == null) result = DerbyResult.OFF_WALL; val n = V3(now.x, 0f, now.z).unit(); val into = b.speed.x * n.x + b.speed.z * n.z; b = Flying(V3(now.x - n.x * .2f, now.y, now.z - n.z * .2f), V3(b.speed.x - 1.5f * into * n.x, b.speed.y * .6f, b.speed.z - 1.5f * into * n.z)) }
            }
            path += b.at
            if (result == DerbyResult.HOME_RUN) {
                // Into the stands: they rise from the wall, so the ball comes down among the people.
                val beyond = hypot(b.at.x, b.at.z - FENCE_MID) - FENCE_R; if (beyond > .6f && b.at.y < 1f + beyond * 1.06f || b.at.y < 0f) break; continue
            }
            // A fielder takes a fly ball at chest height.
            if (fair && !ground && !crossed && result == null && bounced == 0 && b.speed.y < 0f && b.at.y < 1.35f) { result = DerbyResult.FLY_OUT; break }
            if (b.at.y < BALL) { bounced++; b = b.bounce(BALL, .38f, .72f); if (bounced > 7 || b.speed.length < 1.2f || result == DerbyResult.FOUL && bounced > 2) break }
        }
        val r = result ?: DerbyResult.GROUND_OUT
        val feet = if (r == DerbyResult.HOME_RUN) carry(start, v0, lift) else (hypot(path.last().x, path.last().z) * 3.281f).toInt()
        return DerbyHit(r, exit, launch, spray, path, feet, q, off)
    }

    /** How far a home run would have flown had there been no stands, as the scoreboard tells it. */
    private fun carry(start: V3, v0: V3, lift: Float): Int { var b = Flying(start, v0); var n = 0; while (b.at.y > 0f && n++ < 2000) b = b.fly(DT, .0052f, V3(0f, lift, 0f)); return (hypot(b.at.x, b.at.z) * 3.281f).toInt() }

    /** The result of a pitch: [hit] is null for a swing and a miss; a pitch let go by changes nothing but the count. */
    fun after(s: DerbyState, hit: DerbyHit?, swung: Boolean = true): DerbyState {
        if (!swung) return s.copy(pitch = s.pitch + 1)
        val homer = hit?.homer == true; val ft = if (homer) hit!!.feet else 0
        var n = s.copy(pitch = s.pitch + 1, outs = s.outs + if (homer) 0 else 1, homers = s.homers + if (homer) 1 else 0, longest = max(s.longest, ft), total = s.total + ft, log = (s.log + if (homer) 1 else 0).takeLast(14))
        if (s.endless) { if (n.outs >= OUTS) n = n.copy(best = max(n.best, n.homers), derbies = n.derbies + 1, outs = 0, homers = 0, log = emptyList()) else n = n.copy(best = max(n.best, n.homers)) }
        else if (n.homers >= need(s.level) || n.outs >= OUTS) n = n.copy(over = true)
        return n
    }
    fun won(s: DerbyState) = !s.endless && s.homers >= need(s.level)
    fun stars(s: DerbyState) = if (s.outs <= 3) 3 else if (s.outs <= 6) 2 else 1
}
