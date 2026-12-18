package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Snowball Fight: two snow forts face each other, each with three snowmen behind it. Drag back and let go to throw a
 * snowball; knock all three of the other side's snowmen down first. Snowballs only ever hit snowmen, walls and snow:
 * the children throwing are never targets. Each snowman takes three hits (hat, head, body). Walls lose a block when hit
 * and slowly build back up. Side 0 is on the left, side 1 on the right. Metres, up is +y, ground at 0.
 */
@Serializable data class SnowState(
    val level: Int = 1, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1,
    /** Hits left on each snowman: 0..2 belong to the left side, 3..5 to the right. */
    val hp: List<Int> = List(6) { SnowRules.HP },
    val wall: List<Int> = listOf(4, 4), val regrow: List<Float> = listOf(0f, 0f),
    val wind: Float = 0f, val won: Int = 0, val wins: List<Int> = listOf(0, 0),
    val throws: List<Int> = listOf(0, 0), val hits: List<Int> = listOf(0, 0), val winner: Int = -1, val time: Float = 0f, val round: Int = 0
) {
    val isUsable get() = level >= 1 && hp.size == 6 && wall.size == 2 && regrow.size == 2 && wins.size == 2 && throws.size == 2 && hits.size == 2 && winner < 0
    fun standing(side: Int) = (0 until 3).count { hp[side * 3 + it] > 0 }
    fun lost(side: Int) = (0 until 3).sumOf { SnowRules.HP - hp[side * 3 + it] }
}

class SnowBall(val side: Int, var x: Float, var y: Float, var vx: Float, var vy: Float) { var age = 0f; var gone = false }

enum class SnowEvent { THROW, SPLAT, WALL, HIT, HAT, HEAD, TOPPLE, REGROW, WIN, READY }
class SnowHappening(val event: SnowEvent, val side: Int = 0, val x: Float = 0f, val y: Float = 0f, val index: Int = -1, val vx: Float = 0f)

object SnowRules {
    const val WIDE = 15f; const val G = 12f; const val VMAX = 14.5f; const val HP = 3; const val BALL = .17f; const val BLOCK = .45f
    const val RELOAD = .75f; const val REGROW = 5f
    /** Snowmen stand at these x on the left; the right side mirrors them. */
    val spots = listOf(.75f, 2f, 3.25f)
    fun spotX(i: Int) = if (i < 3) spots[i] else WIDE - spots[i - 3]
    fun hand(side: Int) = if (side == 0) Pair(4.15f, 2.05f) else Pair(WIDE - 4.15f, 2.05f)
    fun wallX(side: Int) = if (side == 0) 4.8f..5.85f else (WIDE - 5.85f)..(WIDE - 4.8f)
    fun maxWall(level: Int, endless: Boolean, round: Int) = if (endless) min(5, 3 + round / 2) else min(5, 3 + (level - 1) / 3)
    fun windFor(level: Int, endless: Boolean, seed: Int, round: Int): Float { val on = if (endless) round >= 2 else level >= 4
        if (!on) return 0f; val r = Random(seed * 31 + round); val k = if (endless) min(1.6f, .5f + round * .1f) else min(1.6f, .3f + level * .08f); return (r.nextFloat() * 2f - 1f) * k }
    fun start(level: Int, endless: Boolean, two: Boolean, seed: Int, won: Int = 0, wins: List<Int> = listOf(0, 0), round: Int = 0): SnowState {
        val w = maxWall(level, endless || two, if (two) 2 else round)
        return SnowState(level, endless, two, seed, wall = listOf(w, w), wind = if (two) windFor(5, false, seed, round) * .7f else windFor(level, endless, seed, round), won = won, wins = wins, round = round)
    }
    fun next(s: SnowState, seed: Int) = start(s.level, s.endless, s.two, seed, s.won + if (s.winner == 0) 1 else 0, s.wins.mapIndexed { i, w -> if (i == s.winner) w + 1 else w }, s.round + 1)
    fun stars(s: SnowState) = when (s.lost(0)) { in 0..1 -> 3; in 2..4 -> 2; else -> 1 }
    /** The computer's strength: how far off its throws go and how long it takes to make the next snowball. */
    fun botError(level: Int, endless: Boolean, won: Int) = if (endless) max(.035f, .14f - won * .012f) else max(.03f, .17f - level * .011f)
    fun botPause(level: Int, endless: Boolean, won: Int) = if (endless) max(1f, 2.6f - won * .12f) else max(1f, 3f - level * .13f)
    /** Throw from an angle in degrees (up from level, toward the other side) and a power 0..1. */
    fun velocity(side: Int, angle: Float, power: Float): Pair<Float, Float> { val a = angle * kotlin.math.PI.toFloat() / 180f; val v = VMAX * power.coerceIn(.12f, 1f); val d = if (side == 0) 1f else -1f; return Pair(cos(a) * v * d, sin(a) * v) }
}

class SnowRun(start: SnowState) {
    var state = start; private set
    val balls = ArrayList<SnowBall>()
    val events = ArrayList<SnowHappening>()
    /** Seconds until each side has a new snowball ready. */
    val cool = floatArrayOf(0f, 0f)
    fun ready(side: Int) = cool[side] <= 0f && state.winner < 0

    fun throwBall(side: Int, angle: Float, power: Float): Boolean {
        if (!ready(side)) return false
        val (hx, hy) = SnowRules.hand(side); val (vx, vy) = SnowRules.velocity(side, angle.coerceIn(4f, 86f), power)
        balls += SnowBall(side, hx, hy, vx, vy); cool[side] = SnowRules.RELOAD
        state = state.copy(throws = state.throws.mapIndexed { i, n -> if (i == side) n + 1 else n })
        events += SnowHappening(SnowEvent.THROW, side, hx, hy); return true
    }

    fun step(dt: Float) {
        if (state.winner >= 0) { balls.clear(); return }
        var s = state.copy(time = state.time + dt)
        for (k in 0..1) if (cool[k] > 0f) { cool[k] -= dt; if (cool[k] <= 0f) events += SnowHappening(SnowEvent.READY, k) }
        // Walls build back up a block at a time.
        val top = SnowRules.maxWall(s.level, s.endless || s.two, if (s.two) 2 else s.round)
        if (s.wall.any { it < top }) {
            val rg = s.regrow.mapIndexed { i, r -> if (s.wall[i] < top) r + dt else 0f }
            val wl = s.wall.toMutableList(); val rr = rg.toMutableList()
            for (i in 0..1) if (rr[i] >= SnowRules.REGROW) { rr[i] = 0f; wl[i]++; events += SnowHappening(SnowEvent.REGROW, i) }
            s = s.copy(wall = wl, regrow = rr)
        }
        val hp = s.hp.toMutableList(); val wall = s.wall.toMutableList(); val hits = s.hits.toMutableList()
        for (b in balls) {
            b.age += dt; b.vx += s.wind * dt; b.vy -= SnowRules.G * dt; b.x += b.vx * dt; b.y += b.vy * dt
            val other = 1 - b.side
            // The other side's wall.
            val wx = SnowRules.wallX(other)
            if (b.x + SnowRules.BALL > wx.start && b.x - SnowRules.BALL < wx.endInclusive && b.y < wall[other] * SnowRules.BLOCK + SnowRules.BALL * .5f) {
                b.gone = true; if (wall[other] > 1) wall[other]--; events += SnowHappening(SnowEvent.WALL, other, b.x, min(b.y, wall[other] * SnowRules.BLOCK + SnowRules.BLOCK), vx = b.vx); continue }
            // Snowmen: any of the six, so a wild throw can even land on your own.
            for (i in 0 until 6) { if (hp[i] <= 0) continue; val sx = SnowRules.spotX(i); val h = hp[i]
                val parts = buildList { add(Triple(.62f, .62f, 0)); if (h >= 2) add(Triple(1.45f, .42f, 1)); if (h >= 3) add(Triple(1.98f, .3f, 2)) }
                if (parts.any { (py, r, _) -> hypot(b.x - sx, b.y - py) < r + SnowRules.BALL }) {
                    b.gone = true; hp[i] = h - 1; val side = i / 3; if (side != b.side) hits[b.side]++
                    events += SnowHappening(when (h) { 3 -> SnowEvent.HAT; 2 -> SnowEvent.HEAD; else -> SnowEvent.TOPPLE }, side, sx, b.y, i, b.vx)
                    break }
            }
            if (b.gone) continue
            if (b.y < SnowRules.BALL * .6f || b.x < -3f || b.x > SnowRules.WIDE + 3f) { b.gone = true; if (b.y < 1f) events += SnowHappening(SnowEvent.SPLAT, if (b.x < SnowRules.WIDE / 2) 0 else 1, b.x, 0f, vx = b.vx) }
        }
        balls.removeAll { it.gone }
        s = s.copy(hp = hp, wall = wall, hits = hits)
        val downL = (0 until 3).all { hp[it] <= 0 }; val downR = (3 until 6).all { hp[it] <= 0 }
        if (downL || downR) { val w = if (downR) 0 else 1; s = s.copy(winner = w); events += SnowHappening(SnowEvent.WIN, w) }
        state = s
    }

    fun toState() = state
}

/** The computer throws from the right. It picks a snowman still standing, works out a lob and is off by a little. */
class SnowBot(private val error: Float, private val pause: Float, seed: Int) {
    private val rng = Random(seed); var wait = 1.4f
    fun think(r: SnowRun, dt: Float): Pair<Float, Float>? {
        val s = r.state; if (!r.ready(1)) return null
        wait -= dt; if (wait > 0f) return null
        wait = pause * (.75f + rng.nextFloat() * .5f)
        val targets = (0 until 3).filter { s.hp[it] > 0 }; if (targets.isEmpty()) return null
        // Mostly the nearest snowman still standing; sometimes another.
        val i = if (rng.nextFloat() < .65f) targets.max() else targets.random(rng)
        val ty = when (s.hp[i]) { 3 -> 1.2f; 2 -> 1.0f; else -> .6f }
        val angle = 48f + rng.nextFloat() * 18f
        val p = aim(s, 1, SnowRules.spotX(i), ty, angle) ?: return null
        return Pair(angle + (rng.nextFloat() - .5f) * error * 40f, (p + (rng.nextFloat() - .5f) * 2f * error).coerceIn(.15f, 1f))
    }

    companion object {
        /** The power that carries a throw at [angle] down onto (tx, ty), wind included, or null if out of reach. */
        fun aim(s: SnowState, side: Int, tx: Float, ty: Float, angle: Float): Float? {
            fun land(p: Float): Float { val (hx, hy) = SnowRules.hand(side); var (vx, vy) = SnowRules.velocity(side, angle, p); var x = hx; var y = hy; var t = 0f
                while (t < 6f) { vx += s.wind * .01f; vy -= SnowRules.G * .01f; x += vx * .01f; y += vy * .01f; t += .01f; if (vy < 0f && y <= ty) return x }; return x }
            var lo = .15f; var hi = 1f; val far = { x: Float -> if (side == 1) -x else x }
            if (far(land(hi)) < far(tx)) return null
            repeat(26) { val m = (lo + hi) / 2; if (far(land(m)) < far(tx)) lo = m else hi = m }
            return (lo + hi) / 2
        }
    }
}

