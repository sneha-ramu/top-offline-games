package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/*
 * Hockey Shootout. The rink in metres: x across (0 in the middle), z towards the goal, whose line is at [Rink.GOAL_Z].
 * The goal mouth is [Rink.POST] each side of the middle and [Rink.BAR] high. A shooter skates in from the blue line and
 * shoots; the goalie stands a little out of the net. Sides take turns: you shoot, then you keep goal, until each side
 * has had its shots; level scores go on to sudden death, one more shot each.
 */

@Serializable
data class RinkState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1,
    val shots: Int = 3, val taken: List<Int> = listOf(0, 0), val goals: List<Int> = listOf(0, 0), val marks: List<String> = listOf("", ""),
    val wins: List<Int> = listOf(0, 0), val round: Int = 0, val saves: Int = 0, val scored: Int = 0, val games: Int = 0
) {
    /** Side 0 (you, or Blue) shoots first, then side 1. */
    val shooter get() = if (taken[0] > taken[1]) 1 else 0
    val winner: Int get() {
        val a = goals[0]; val b = goals[1]; val ta = taken[0]; val tb = taken[1]
        if (ta <= shots && tb <= shots) { if (a > b + (shots - tb)) return 0; if (b > a + (shots - ta)) return 1 }
        if (ta == tb && ta >= shots && a != b) return if (a > b) 0 else 1
        return -1
    }
    val sudden get() = taken[0] >= shots && taken[1] >= shots
}

object Rink {
    const val GOAL_Z = 26.6f
    const val POST = .915f
    const val BAR = 1.22f
    const val PUCK = .038f
    const val GOALIE_Z = GOAL_Z - .55f
    const val START_Z = 7.5f
    const val CREASE_Z = GOAL_Z - 2.2f
    const val TOP = 34f
    val Names = listOf("Wolves", "Otters", "Falcons", "Moose", "Lynx", "Comets", "Huskies", "Puffins", "Bisons", "Orcas", "Badgers", "Ravens")

    fun shotsFor(level: Int) = if (level <= 5) 3 else 5
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false) = RinkState(level, endless, two, seed, shots = if (two) 5 else shotsFor(level))
    fun strength(s: RinkState) = s.level + if (s.endless) s.games else 0
    fun rival(s: RinkState) = Names[(strength(s) + s.seed % 5).mod(Names.size)]

    fun record(s: RinkState, goal: Boolean): RinkState {
        val who = s.shooter
        return s.copy(taken = s.taken.mapIndexed { i, v -> v + if (i == who) 1 else 0 }, goals = s.goals.mapIndexed { i, v -> v + if (i == who && goal) 1 else 0 },
            marks = s.marks.mapIndexed { i, m -> if (i == who) m + (if (goal) "G" else "x") else m }, round = s.round + 1,
            scored = s.scored + if (who == 0 && goal) 1 else 0, saves = s.saves + if (who == 1 && !goal) 1 else 0)
    }
    /** After a game: a fresh shootout with the count carried on. */
    fun next(s: RinkState, seed: Int): RinkState {
        val w = s.winner
        return new(s.level, seed, s.endless, s.two).copy(wins = s.wins.mapIndexed { i, v -> v + if (i == w) 1 else 0 }, games = s.games + 1, scored = s.scored, saves = s.saves)
    }
    fun stars(s: RinkState) = if (s.goals[1] == 0) 3 else if (s.goals[0] - s.goals[1] >= 2) 2 else 1
}

enum class RinkEnd { GOAL, SAVE, POST, WIDE, OVER, POKE }

/** One shot, from the skate in to the goal or the save. */
class RinkShot(seed: Int) {
    private val rng = Random(seed)
    var t = 0f
    // The shooter.
    var sx = 0f; var sz = Rink.START_Z; var steer = 0f; var speed = 6.2f; var windAt = -1f
    // The puck: on the stick until shot.
    var px = .45f; var py = .02f; var pz = Rink.START_Z + .65f; var vx = 0f; var vy = 0f; var vz = 0f; var shot = false; var shotAt = -1f
    var aimX = 0f; var aimY = 0f; var power = 0f
    // The goalie: body across the mouth, and the reach of glove or blocker.
    var gx = 0f; var rx = .3f; var ry = .55f; var reachX = .3f; var reachY = .55f; var down = false; var reachSpeed = 7f
    /** Half the width of the goalie's body across the net: a young computer goalie is smaller. */
    var body = .32f
    var end: RinkEnd? = null; var endAt = 0f
    var crossX = 0f; var crossY = 0f
    var rebound = false

    val goal get() = end == RinkEnd.GOAL
    val moving get() = end == null

    /** Steers the shooter towards [x] across the ice. */
    fun steerTo(x: Float) { steer = x.coerceIn(-5f, 5f) }

    /** Shoots at ([x], [y]) on the goal mouth at [v] m/s. */
    fun shoot(x: Float, y: Float, v: Float) {
        if (shot || end != null) return
        shot = true; shotAt = t; aimX = x; aimY = y; power = v
        val dx = x - px; val dy = y - py; val dz = Rink.GOAL_Z - pz; val l = hypot(hypot(dx, dy), dz).coerceAtLeast(.1f)
        vx = dx / l * v; vy = dy / l * v; vz = dz / l * v
    }

    /** The goalie reaches for ([x], [y]); the body slides across behind the reach. */
    fun reach(x: Float, y: Float) { reachX = x.coerceIn(-1.5f, 1.5f); reachY = y.coerceIn(.05f, 1.45f) }

    fun step(dt: Float) {
        t += dt
        if (end != null) {
            if (rebound) { px += vx * dt; py = max(.02f, py + vy * dt); pz += vz * dt; vx *= .985f; vz *= .985f; vy -= 9.8f * dt; if (py <= .02f) vy = 0f }
            else if (end == RinkEnd.GOAL) { val z0 = pz; pz = min(pz + vz * dt, Rink.GOAL_Z + .85f); if (pz == z0) { vx = 0f; vy = 0f }; px += vx * dt; py = max(.02f, py + vy * dt) }
            else if (end == RinkEnd.WIDE || end == RinkEnd.OVER) { px += vx * dt; py = max(.02f, py + vy * dt); pz = min(pz + vz * dt, Rink.TOP - .2f); vy -= 9.8f * dt * .3f }
            sz += speed * dt; speed *= exp(-dt * 1.6f); sx += (sx * .2f) * dt
            return
        }
        // Shooter skates in, steering; slows a touch when turning hard.
        val lat = (steer - sx).coerceIn(-1f, 1f) * 3.6f
        sx += lat * dt; sz += speed * dt
        if (!shot) { px = sx + .45f; pz = sz + .65f; py = .02f }
        // Too close without a shot: the goalie smothers it.
        if (!shot && sz > Rink.CREASE_Z - .4f) { end = RinkEnd.POKE; endAt = t; speed = 2f; return }
        // Goalie: the reach moves fast, the body follows.
        val dx = reachX - rx; val dy = reachY - ry; val d = hypot(dx, dy)
        if (d > 1e-3f) { val k = min(1f, reachSpeed * dt / d); rx += dx * k; ry += dy * k }
        gx += ((rx * .7f).coerceIn(-.8f, .8f) - gx).coerceIn(-3f * dt, 3f * dt)
        down = ry < .42f
        if (shot) {
            val z0 = pz
            px += vx * dt; py += vy * dt; pz += vz * dt
            if (z0 < Rink.GOALIE_Z && pz >= Rink.GOALIE_Z) {
                val k = (Rink.GOALIE_Z - z0) / (pz - z0).coerceAtLeast(1e-5f); val cx = px - vx * dt * (1 - k); val cy = py - vy * dt * (1 - k)
                if (covers(cx, cy)) { end = RinkEnd.SAVE; endAt = t; crossX = cx; crossY = cy; rebound = true; px = cx; py = cy; pz = Rink.GOALIE_Z - .05f; vx = (cx - gx).sign * (2f + rng.nextFloat() * 3f); vz = -vz * .22f; vy = 2.2f; return }
            }
            if (pz >= Rink.GOAL_Z) {
                crossX = px; crossY = py
                end = when {
                    abs(px) < Rink.POST - Rink.PUCK && py < Rink.BAR - Rink.PUCK -> RinkEnd.GOAL
                    (abs(abs(px) - Rink.POST) < .08f && py < Rink.BAR + .04f) || (abs(py - Rink.BAR) < .06f && abs(px) < Rink.POST + .04f) -> RinkEnd.POST
                    py >= Rink.BAR -> RinkEnd.OVER
                    else -> RinkEnd.WIDE
                }
                endAt = t
                if (end == RinkEnd.POST) { rebound = true; vx = -sign(px) * 3f; vz = -vz * .35f; vy = 1.5f }
                if (end == RinkEnd.GOAL) { vx *= .15f; vz *= .25f; vy = -1f }
            }
            if (t - shotAt > 3f && end == null) { end = RinkEnd.WIDE; endAt = t }
        }
    }

    /** Is the puck at ([x], [y]) on the goalie's line blocked by body, pads or the reach? */
    fun covers(x: Float, y: Float): Boolean {
        if (abs(x - gx) < body && y < (if (down) .72f else 1.0f)) return true
        if (down && abs(x - gx) < body + .42f && y < .28f) return true
        if (!down && abs(x - gx) < body && y < .2f) return true
        return hypot(x - rx, y - ry) < .25f
    }

    /** Where the puck will meet the goalie's line, for the computer goalie to read. */
    fun crossing(): Pair<Float, Float>? {
        if (!shot || vz <= 0f) return null
        val k = (Rink.GOALIE_Z - pz) / vz; if (k < 0f) return null
        return px + vx * k to py + vy * k
    }
}

/** The computer in goal: squares up to the shooter, reads the shot after a moment, reaches with some error. */
class RinkGoalieBot(val skill: Float, seed: Int) {
    private val rng = Random(seed)
    private var readAt = -1f; private var errX = 0f; private var errY = 0f
    fun drive(s: RinkShot) {
        s.reachSpeed = 2.5f + 4f * skill; s.body = .22f + .08f * skill
        if (!s.shot) { s.reach((s.px * .3f).coerceIn(-.5f, .5f), .5f); return }
        if (readAt < 0f) { readAt = s.shotAt + .36f - .16f * skill + rng.nextFloat() * .06f; val e = .5f * (1f - skill) + .14f; errX = (rng.nextFloat() - .5f) * 2f * e; errY = (rng.nextFloat() - .5f) * 2f * e * .6f }
        if (s.t < readAt) return
        val c = s.crossing() ?: return
        s.reach(c.first + errX, c.second + errY)
    }
}

/** The computer with the puck: weaves in, winds up and shoots for a corner, harder and closer to the post when stronger. */
class RinkShooterBot(val skill: Float, seed: Int) {
    private val rng = Random(seed)
    private val weave = .8f + rng.nextFloat() * 1.4f; private val phase = rng.nextFloat() * 6.28f
    private val shootZ = 14f + rng.nextFloat() * 6f
    val tx = (if (rng.nextBoolean()) 1f else -1f) * (.3f + rng.nextFloat() * (.25f + .3f * skill))
    val ty = if (rng.nextFloat() < .5f) .1f + rng.nextFloat() * .2f else .55f + rng.nextFloat() * (.2f + .35f * skill)
    private val power = 16f + 12f * skill + rng.nextFloat() * 3f
    private val windUp = .5f - .25f * skill
    // A young shooter misses the net now and then.
    private val missX = (rng.nextFloat() - .5f) * .7f * (1f - skill); private val missY = (rng.nextFloat() - .5f) * .5f * (1f - skill)
    fun drive(s: RinkShot) {
        if (s.shot || s.end != null) return
        s.steerTo(sin(s.sz * .35f + phase) * weave)
        if (s.sz > shootZ && s.windAt < 0f) s.windAt = s.t
        if (s.windAt > 0f && s.t - s.windAt >= windUp) s.shoot(tx + missX, (ty + missY).coerceAtLeast(.04f), power)
    }
}
