package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Badminton seen from the side. x runs along the court, the net at 0; player 0 on the left (x < 0), player 1 on the right.
 * y is height. The shuttle feels gravity and a drag that grows with the square of its speed, so it slows fast and falls
 * steeply. Players run to the shuttle by themselves; a player only chooses the shot: a clear (high and deep), a drop
 * (soft, just over the net) or a smash (hard and down, best from high up). With no choice made the player lifts it.
 * Rally scoring to [BadmintonState.target] (21, or 11 for a short game), two clear, at most 30. The winner of a rally serves.
 */

@Serializable
data class BadmintonState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val short: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val server: Int = 0, val won: Int = 0, val lost: Int = 0, val games: Int = 0, val seed: Int = 1) {
    val target get() = if (short) 11 else 21
    val winner get() = when {
        mine >= target && mine - theirs >= 2 || mine >= target + 9 -> 0
        theirs >= target && theirs - mine >= 2 || theirs >= target + 9 -> 1
        else -> -1
    }
}

enum class BadmintonShot { LIFT, CLEAR, DROP, SMASH, SERVE_LONG, SERVE_SHORT }
enum class BadmintonEvent { HIT, FLOOR, NET, POINT, JUMP }
enum class BadmintonWhy { DOWN, OUT, NET }

object Badminton {
    const val HALF = 6.7f
    const val NET = 1.55f
    const val DRAG = .21f
    const val DT = 1f / 120f
    const val G = 9.81f
    const val REACH = .6f
    fun point(s: BadmintonState, by: Int) = s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, server = by)
    fun next(s: BadmintonState) = s.copy(mine = 0, theirs = 0, games = s.games + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0, server = if (s.winner == 0) 1 else 0)
    fun stars(s: BadmintonState) = if (s.theirs * 3 <= s.target) 3 else if (s.theirs * 3 <= s.target * 2) 2 else 1
    fun skill(level: Int) = 1f - exp(-(level - 1) / 11f)

    /** Flies a shuttle from ([x], [y]) at [speed] and [angle] (radians, 0 along +x) until it lands; returns where, and whether it cleared the net. */
    fun land(x: Float, y: Float, speed: Float, angle: Float): Pair<Float, Boolean> {
        var px = x; var py = y; var vx = cos(angle) * speed; var vy = sin(angle) * speed; var clear = true; var n = 0
        while (py > 0f && n++ < 1200) {
            val v = hypot(vx, vy); vx -= DRAG * v * vx * DT; vy -= (G + DRAG * v * vy) * DT
            val nx = px + vx * DT; val ny = py + vy * DT; if ((px < 0f) != (nx < 0f) && ny < NET + .06f) clear = false
            px = nx; py = ny
        }
        return px to clear
    }

    /** The angle that sends a shuttle at [speed] from ([x], [y]) to land at [goal]; [high] prefers the high arc. Null if no angle clears the net. */
    fun aim(x: Float, y: Float, speed: Float, goal: Float, high: Boolean, low: Float = -1.2f, top: Float = 1.45f): Float? {
        val dir = if (goal > x) 1f else -1f; var best: Float? = null; var err = 1e9f
        val steps = 70
        for (i in 0..steps) {
            val a0 = low + (top - low) * i / steps; val a = if (dir > 0) a0 else (PI.toFloat() - a0)
            val (lx, ok) = land(x, y, speed, a); if (!ok) continue
            val e = abs(lx - goal) + (if (high) -a0 * .02f else a0 * .02f)
            if (e < err) { err = e; best = a }
        }
        return best
    }
}

class BadmintonPlayer(var x: Float) {
    var px = x; var vx = 0f; var jump = 0f; var jumpV = 0f; var swing = 0f; var shot = BadmintonShot.LIFT; var lunge = 0f; var goal = x
    /** The shot the player has asked for, waiting for the shuttle; null for none yet. */
    var queued: BadmintonShot? = null
    /** When that shot was asked for, in rally seconds: a late swipe, just before the shuttle arrives, hits cleanest. */
    var queuedAt = -9f
    fun ask(shot: BadmintonShot, at: Float) { queued = shot; queuedAt = at }
    val y get() = jump
}

class BadmintonRally(val server: Int, seed: Int, private val speeds: FloatArray = floatArrayOf(4.6f, 4.6f)) {
    var x = 0f; var y = 1.1f; var vx = 0f; var vy = 0f; var px = 0f; var py = 1.1f; var angle = 0f
    val players = arrayOf(BadmintonPlayer(-4.2f), BadmintonPlayer(4.2f))
    var last = server; var served = false; var time = 0f; var hits = 0; var winner = -1; var why = BadmintonWhy.DOWN; var endAt = 0f
    var landX = 0f; var landAt = -9f
    /** Seconds until the shuttle reaches the receiver's racket, as last foreseen, and where it would land if left alone. */
    var meetIn = 9f
    var landGuess = 0f
    /** Each player's moment of surprise before running for a new shot, in seconds. */
    val reacts = floatArrayOf(.22f, .22f)
    private val waitRun = floatArrayOf(0f, 0f)
    /** Will the shuttle, left alone, land outside the court? */
    val goingOut get() = abs(landGuess) > Badminton.HALF + .05f
    private val rng = Random(seed)
    init { val p = players[server]; p.x = if (server == 0) -2.6f else 2.6f; p.px = p.x; x = p.x + (if (server == 0) .45f else -.45f); y = 1.0f; px = x; py = y; angle = if (server == 0) 0f else PI.toFloat() }

    private fun side(x: Float) = if (x < 0f) 0 else 1
    private fun end(by: Int, why: BadmintonWhy, on: (BadmintonEvent, Int, Float) -> Unit) { if (winner >= 0) return; winner = by; this.why = why; endAt = time; on(BadmintonEvent.POINT, by, 0f) }

    /** The server's shot. */
    fun serve(long: Boolean, on: (BadmintonEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (served) return; served = true; val p = players[server]; p.swing = 1f; p.shot = if (long) BadmintonShot.SERVE_LONG else BadmintonShot.SERVE_SHORT
        val dir = if (server == 0) 1f else -1f; val goal = dir * (if (long) 5.5f + rng.nextFloat() * .7f else 2.2f + rng.nextFloat() * .4f)
        val speed = if (long) 28f else 10.5f; val a = Badminton.aim(x, y, speed, goal, long, if (long) .5f else .05f, if (long) 1.2f else 1.0f) ?: (if (dir > 0) .9f else 2.2f)
        vx = cos(a) * speed; vy = sin(a) * speed; last = server; hits++; on(BadmintonEvent.HIT, server, speed)
    }

    /** How clean the last stroke was, 0 to 1. */
    var lastQuality = 0f

    /** How well timed [who]'s chosen shot is: best when asked for in the last half second before contact; a lift when nothing was asked. */
    fun timing(who: Int): Float {
        val p = players[who]; if (p.queued == null) return .62f
        val early = time - p.queuedAt; return if (early <= .55f) 1f else (1f - (early - .55f) * .38f).coerceAtLeast(.6f)
    }

    /** How good the contact is, for this player, if the shuttle is within reach now; null when it is not. */
    fun reach(who: Int): Float? {
        if (winner >= 0 || !served || last == who || side(x) != who) return null
        val p = players[who]; val hy = 2.45f + p.jump; val dx = abs(x - p.x); if (dx > Badminton.REACH || y > hy + .45f || y < .25f) return null
        // Best when the shuttle comes to the racket above the head; low shuttles can only be lifted or dropped.
        // A fast shuttle, or a player still running, makes a weaker contact.
        val fast = 1f - ((hypot(vx, vy) - 9f) / 25f).coerceIn(0f, .35f); val running = if (abs(p.vx) > 2f) .82f else 1f
        return (1f - dx / Badminton.REACH * .6f) * (if (y > 1.9f) 1f else .8f) * fast * running
    }

    /** Player [who] strikes now with [shot]. A smash from low becomes a lift; noise grows when the contact is poor. */
    fun strike(who: Int, shot0: BadmintonShot, q: Float, on: (BadmintonEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        val p = players[who]; val dir = if (who == 0) 1f else -1f
        val shot = when { shot0 == BadmintonShot.SMASH && y < 2.0f -> BadmintonShot.LIFT; else -> shot0 }
        val noise = (rng.nextFloat() - .5f) * (1.15f - q) * 3f
        val (goal, speed, high) = when (shot) {
            BadmintonShot.CLEAR -> Triple(5.3f + rng.nextFloat() * .9f + noise, 34f + 8f * q, true)
            BadmintonShot.DROP -> Triple(.9f + rng.nextFloat() * .9f + noise * .6f, 8f + abs(x), false)
            // A smash goes where the rival is not: short past one who stands deep, deep past one who stands close.
            BadmintonShot.SMASH -> Triple((if (abs(players[1 - who].x) > 3.6f) 2.2f + rng.nextFloat() * .9f else 4.5f + rng.nextFloat() * 1f) + noise * .5f, 42f + 18f * q, false)
            // A lift from a poor contact is short and gives the rival an easy smash.
            else -> Triple(if (q < .35f) 2.6f + rng.nextFloat() * 1.2f + noise * .5f else 3.4f + rng.nextFloat() * 1.6f + noise, if (q < .35f) 18f else 24f, true)
        }.let { (g, v, h) -> if (q < .22f && rng.nextFloat() < .45f) Triple(rng.nextFloat() * .4f, v * .6f, false) else Triple(g, v, h) }
        val lo = when (shot) { BadmintonShot.SMASH -> -1.1f; BadmintonShot.DROP -> -.4f; else -> .2f }; val hi = when (shot) { BadmintonShot.SMASH -> .05f; BadmintonShot.DROP -> .9f; else -> 1.4f }
        val a = Badminton.aim(x, y, speed, dir * goal, high, lo, hi)
        // No way over: it goes into the net.
        val use = a ?: (if (dir > 0) -.05f else PI.toFloat() + .05f)
        vx = cos(use) * speed; vy = sin(use) * speed; last = who; hits++; waitRun[1 - who] = reacts[1 - who]; p.swing = 1f; p.shot = shot; p.queued = null; p.queuedAt = -9f; lastQuality = q
        on(BadmintonEvent.HIT, who, speed)
    }

    fun step(dt: Float, on: (BadmintonEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt; px = x; py = y
        for ((i, p) in players.withIndex()) {
            p.px = p.x; p.swing = max(0f, p.swing - dt * 2.6f)
            if (p.jumpV != 0f || p.jump > 0f) { p.jump += p.jumpV * dt; p.jumpV -= 14f * dt; if (p.jump <= 0f) { p.jump = 0f; p.jumpV = 0f } }
            // Run to the goal the rally gives: where the shuttle will come down, or back to the middle of the half.
            waitRun[i] -= dt; val dx = if (waitRun[i] > 0f) 0f else p.goal - p.x; val sp = speeds[i] * (if (p.jump > 0f) .3f else 1f); val step = dx.coerceIn(-sp * dt, sp * dt); p.x += step; p.vx = step / dt
            p.lunge = (p.lunge + ((if (abs(dx) > 1.2f) 1f else 0f) - p.lunge) * dt * 6f)
            p.x = if (i == 0) p.x.coerceIn(-Badminton.HALF - .8f, -.35f) else p.x.coerceIn(.35f, Badminton.HALF + .8f)
        }
        if (!served) { val p = players[server]; x = p.x + (if (server == 0) .45f else -.45f); y = 1.0f; return }
        if (winner >= 0) { if (y > 0f) { flyShuttle(dt) } ; return }
        flyShuttle(dt)
        // The net.
        if ((px < 0f) != (x < 0f) && y < Badminton.NET) { vx = -vx * .1f; vy = min(vy, 0f); on(BadmintonEvent.NET, last, 0f); end(1 - last, BadmintonWhy.NET, on) }
        if (y <= 0f) {
            y = 0f; landX = x; landAt = time; on(BadmintonEvent.FLOOR, side(x), abs(vy))
            val inside = abs(x) <= Badminton.HALF
            if (side(x) == last) end(1 - last, BadmintonWhy.NET, on)
            else if (inside) end(last, BadmintonWhy.DOWN, on) else end(1 - last, BadmintonWhy.OUT, on)
        }
        planRuns()
    }

    private fun flyShuttle(dt: Float) {
        val v = hypot(vx, vy); vx -= Badminton.DRAG * v * vx * dt; vy -= (Badminton.G + Badminton.DRAG * v * vy) * dt
        x += vx * dt; y += vy * dt; if (v > .5f) angle = atan2(vy, vx)
        if (y < 0f && winner >= 0) { y = 0f; vx = 0f; vy = 0f }
    }

    /** The receiver runs to where the shuttle will be at racket height; the one who just hit drifts back to the middle of the half. */
    private fun planRuns() {
        val to = 1 - last; val p = players[to]
        var sx = x; var sy = y; var svx = vx; var svy = vy; var n = 0; var meet = if (to == 0) -3.2f else 3.2f; meetIn = 9f
        var found = false
        while (n++ < 900 && sy > 0f) {
            val v = hypot(svx, svy); svx -= Badminton.DRAG * v * svx * Badminton.DT; svy -= (Badminton.G + Badminton.DRAG * v * svy) * Badminton.DT; sx += svx * Badminton.DT; sy += svy * Badminton.DT
            if (!found && (side(sx) == to && svy < 0f && sy < 2.5f || sy < .3f)) { meet = sx; meetIn = n * Badminton.DT; found = true }
        }
        landGuess = sx
        p.goal = meet - (if (to == 0) .15f else -.15f)
        val q = players[last]; q.goal = if (last == 0) -3.4f else 3.4f
    }

    /** Leap for a high shuttle: a smash queued with the shuttle well up starts a jump. */
    fun jump(who: Int, on: (BadmintonEvent, Int, Float) -> Unit = { _, _, _ -> }) { val p = players[who]; if (p.jump <= 0f) { p.jumpV = 4.2f; on(BadmintonEvent.JUMP, who, 0f) } }
}

/** The computer: chooses a shot when the shuttle is near, by how high it is and where its rival stands; quicker and wiser by level. */
class BadmintonBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed)
    val speed get() = 3.0f + 1.2f * k
    private var slip = false; private var seenHit = -1; private var leave = false
    fun drive(r: BadmintonRally) {
        if (r.winner >= 0) return
        if (!r.served && r.server == me) { if (r.time > 1.1f) r.serve(rng.nextFloat() < .6f); return }
        val p = r.players[me]; val them = r.players[1 - me]; r.reacts[me] = .34f - .18f * k
        if (r.last != me && r.served) { if (r.hits != seenHit && r.meetIn < 1.2f) { seenHit = r.hits; leave = r.goingOut && rng.nextFloat() < .4f + .55f * k }; if (leave) return }
        if (p.queued == null && r.last != me && r.served && r.meetIn < .9f) {
            val farFromNet = abs(them.x) > 3.6f
            slip = rng.nextFloat() < .03f + .12f * (1f - k)
            p.ask(when {
                r.vy < 0f && r.y > 3f && rng.nextFloat() < .3f + .55f * k -> BadmintonShot.SMASH
                farFromNet && rng.nextFloat() < .25f + .55f * k -> BadmintonShot.DROP
                rng.nextFloat() < .45f + .4f * k -> BadmintonShot.CLEAR
                else -> BadmintonShot.LIFT
            }, r.time)
        }
        if (p.queued == BadmintonShot.SMASH && r.y in 3.0f..4.2f && r.vy < 0f && abs(r.x - p.x) < 1.2f) r.jump(me)
        val q = r.reach(me)
        if (q != null && (r.y < 2.75f + p.jump || r.vy > 0f && r.y < 1.2f)) r.strike(me, p.queued ?: BadmintonShot.LIFT, (q * (if (slip) .35f else .72f + .28f * k)).coerceAtMost(1f))
    }
}
