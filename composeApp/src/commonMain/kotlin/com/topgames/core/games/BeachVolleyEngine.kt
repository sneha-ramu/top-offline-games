package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Beach volleyball, two a side, seen from the side. x runs along the court (team 0 on the left, x < 0), y is up; the
 * net stands at x = 0. Each team may touch the ball three times: a pass, a set and an attack. Players run to the ball by
 * themselves; whoever plays a team taps at the right moment: tap as the ball drops to the passer to pass it, tap again
 * as it drops to the setter, then tap to jump and tap at the top to spike it (or swipe to send a soft shot deep).
 * Tapping while the other side attacks sends your player at the net up to block. A ball that lands in a court scores
 * for the other team; a ball out of the court scores against the team that touched it last. First to 15, by two.
 */

@Serializable
data class BeachVolleyState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    val mine: Int = 0, val theirs: Int = 0, val server: Int = 0, val turn0: Int = 0, val turn1: Int = 0,
    val won: Int = 0, val lost: Int = 0, val games: Int = 0, val seed: Int = 1, val target: Int = BeachVolley.TARGET
) {
    val winner get() = if (mine >= target && mine - theirs >= 2) 0 else if (theirs >= target && theirs - mine >= 2) 1 else -1
}

enum class BeachVolleyAct { READY, RUN, PASS, SET, JUMP, SPIKE, SHOT, BLOCK, SERVE, TOSS, DIVE, JOY, SAD }
enum class BeachVolleyEvent { TOSS, SERVE, PASS, SET, JUMP, SPIKE, SHOT, BLOCK, NET, SAND, OUT, POINT }
enum class BeachVolleyWhy { NONE, IN, OUT, NET, BLOCK }

object BeachVolley {
    const val DT = 1f / 120f
    const val TARGET = 15
    const val NET = 2.43f
    const val HALF = 8f
    const val G = 9.0f
    const val R = .11f
    /** Where hands meet the ball: a pass low in front, a set above the head, a spike at full reach. */
    const val PASS_Y = .95f
    const val SET_Y = 2.15f
    const val JUMP_V = 4.4f
    const val MAN_G = 11.5f
    fun point(s: BeachVolleyState, by: Int): BeachVolleyState {
        val keep = by == s.server
        return s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, server = by,
            turn0 = if (by == 0 && !keep) 1 - s.turn0 else s.turn0, turn1 = if (by == 1 && !keep) 1 - s.turn1 else s.turn1)
    }
    fun next(s: BeachVolleyState) = s.copy(mine = 0, theirs = 0, games = s.games + 1, server = if (s.winner == 0) 1 else 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0, seed = s.seed * 31 + 11)
    fun stars(s: BeachVolleyState) = when { s.mine - s.theirs >= 8 -> 3; s.mine - s.theirs >= 4 -> 2; else -> 1 }
    /** How good the computer is, 0..1. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 10f)
    fun mix(level: Int, header: Int) = min(1f, max(0f, skill(level) + (header - 1) * .12f))
    /** The point to play a team's first, second and third touch from. */
    fun side(team: Int) = if (team == 0) -1f else 1f
}

class BeachVolleyMan(val team: Int, val idx: Int, var x: Float) {
    var y = 0f; var vy = 0f; var vx = 0f; var goal = x; var act = BeachVolleyAct.READY; var t = 0f; var face = -BeachVolley.side(team)
    var swing = false; var shot = false
    val air get() = y > .01f || vy > 0f
    fun go(a: BeachVolleyAct) { act = a; t = 0f }
    /** Where the hand meets the ball at the top of a spike or a block. */
    fun reach(block: Boolean = false) = 2.30f + y + if (block) .12f else 0f
}

/** One rally. The score is kept in [BeachVolleyState]; a rally is not saved, after a break it starts again with the serve. */
class BeachVolleyRally(val server: Int, serverIdx: Int, seed: Int, val skill: FloatArray, val human: BooleanArray) {
    val men = arrayOf(BeachVolleyMan(0, 0, -5.5f), BeachVolleyMan(0, 1, -2.2f), BeachVolleyMan(1, 0, 5.5f), BeachVolleyMan(1, 1, 2.2f))
    fun man(team: Int, idx: Int) = men[team * 2 + idx]
    var bx = 0f; var by = 0f; var bvx = 0f; var bvy = 0f; var spin = 0f
    /** The team on whose side the ball is being played, and how many touches it has had. */
    var side = server; var touches = 0; var last = -1; var lastMan: BeachVolleyMan? = null
    var winner = -1; var why = BeachVolleyWhy.NONE; var endAt = 0f; var time = 0f; var landX = 0f
    var served = false; var tossed = false; var inPlay = false; var crossedAt = 0f
    /** Who is meant to play the ball next on [side], and whether it is the attack. */
    var receiver: BeachVolleyMan? = null
    private val rng = Random(seed)
    private val taps = FloatArray(2) { -9f }; private val swipes = FloatArray(2) { -9f }
    private val plans = FloatArray(4) { -9f }
    val serverMan = man(server, serverIdx)
    /** The quality of the last touch, 0..1, for the picture and the words over it. */
    var quality = 1f; var lastKind = BeachVolleyEvent.SERVE

    init {
        serverMan.x = BeachVolley.side(server) * 8.7f; serverMan.goal = serverMan.x; serverMan.go(BeachVolleyAct.SERVE)
        val mate = man(server, 1 - serverIdx); mate.x = BeachVolley.side(server) * 2.8f; mate.goal = mate.x
        for (i in 0..1) { val m = man(1 - server, i); m.x = BeachVolley.side(1 - server) * (if (i == 0) 5.4f else 3.0f); m.goal = m.x }
        bx = serverMan.x - BeachVolley.side(server) * .35f; by = 1.0f
    }

    /** A tap by the person playing [team]. */
    fun tap(team: Int) { if (winner < 0) taps[team] = time }
    /** A swipe: a soft shot instead of a spike. */
    fun swipe(team: Int) { if (winner < 0) { swipes[team] = time; taps[team] = time } }

    private fun fresh(team: Int, long: Float = .22f) = time - taps[team] <= long
    private fun used(team: Int) { taps[team] = -9f; swipes[team] = -9f }

    fun step(dt: Float, on: (BeachVolleyEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt
        for (m in men) moveMan(m, dt)
        if (winner >= 0) { flyBall(dt, on, done = true); return }
        if (!served) { serve(dt, on); return }
        brain(on)
        flyBall(dt, on, done = false)
    }

    // ---------- Serve ----------
    private fun serve(dt: Float, on: (BeachVolleyEvent, Int, Float) -> Unit) {
        val s = serverMan; val team = server
        if (!tossed) {
            bx = s.x - BeachVolley.side(team) * .30f; by = 1.05f
            val go = if (human[team]) fresh(team, 1f) else time > 1.1f + rng.nextFloat() * .2f
            if (go) { used(team); tossed = true; bvy = 5.6f; bvx = 0f; s.go(BeachVolleyAct.TOSS); on(BeachVolleyEvent.TOSS, team, 0f); plans[team] = time + .45f + (rng.nextFloat() - .5f) * .5f * (1f - skill[team]) }
            return
        }
        // The ball up in the air above the server.
        bvy -= BeachVolley.G * dt; by += bvy * dt
        val peak = 1.05f + 5.6f * 5.6f / (2 * BeachVolley.G)
        val hit = if (human[team]) fresh(team, .05f) else time >= plans[team]
        if (hit && by > 1.6f) {
            used(team)
            // Best hit just after the top; early or late the serve goes short or long.
            val near = 1f - (abs(by - (peak - .25f)) / 1.1f).coerceIn(0f, 1f); quality = near
            val miss = if (human[team]) 0f else (rng.nextFloat() - .5f) * (1f - skill[team]) * 2.5f
            val deep = 4.6f + 2.6f * near + (if (bvy > 0f) -1.6f else .8f) * (1f - near) + miss
            val target = -BeachVolley.side(team) * deep
            launch(target, 0f, 4.2f + 1.1f * near, team); s.go(BeachVolleyAct.SERVE); s.t = .2f
            served = true; inPlay = true; side = 1 - team; touches = 0; last = team; lastMan = s; lastKind = BeachVolleyEvent.SERVE
            on(BeachVolleyEvent.SERVE, team, near)
        } else if (by < .5f) { // let it drop: hit it anyway on the way down, a poor serve
            used(team); launch(-BeachVolley.side(team) * 3.2f, 0f, 3.6f, team); served = true; inPlay = true; side = 1 - team; touches = 0; last = team; lastMan = s; quality = .1f; on(BeachVolleyEvent.SERVE, team, .1f)
        }
    }

    /** Sends the ball from where it is to land at [tx] (or pass through height [ty] there), rising to [apex]. */
    private fun launch(tx: Float, ty: Float, apex: Float, team: Int) {
        val top = maxOf(apex, by + .3f, ty + .3f); val up = sqrt(2 * BeachVolley.G * (top - by)); val tu = up / BeachVolley.G; val td = sqrt(2 * (top - ty) / BeachVolley.G)
        bvy = up; bvx = (tx - bx) / (tu + td); spin = -BeachVolley.side(team) * 6f
    }

    // ---------- Who goes where, and the touches ----------
    /** When will the falling ball be at height [h], and where? */
    fun when_(h: Float): Pair<Float, Float>? {
        val a = .5f * BeachVolley.G; val disc = bvy * bvy + 2 * BeachVolley.G * (by - h); if (disc < 0f) return null
        val t = (bvy + sqrt(disc)) / BeachVolley.G; return if (t < 0f) null else t to bx + bvx * t
    }

    private fun brain(on: (BeachVolleyEvent, Int, Float) -> Unit) {
        val t = side; val sg = BeachVolley.side(t)
        val comingIn = bx * sg > 0f || (when_(BeachVolley.PASS_Y)?.second ?: 0f) * sg > 0f
        // The team without the ball gets ready: one at the net to block, one deep.
        val other = 1 - t; val os = BeachVolley.side(other)
        if (comingIn && touches < 3) {
            val h = when (touches) { 0 -> BeachVolley.PASS_Y; 1 -> BeachVolley.SET_Y; else -> 3.0f }
            val at = when_(h)
            if (receiver == null || receiver!!.team != t) {
                // The one nearer to where it will come down takes the first touch; the other takes the next.
                val x = at?.second ?: bx
                val a = man(t, 0); val b = man(t, 1); receiver = if (touches == 0 || receiver == null) (if (abs(a.x - x) <= abs(b.x - x)) a else b) else receiver
            }
            val r = receiver!!; val mate = man(t, 1 - r.idx)
            if (at != null) r.goal = (at.second + sg * (if (touches == 2) .45f else .25f)).let { if (sg < 0) it.coerceIn(-9.5f, -.4f) else it.coerceIn(.4f, 9.5f) }
            if (touches == 0) mate.goal = sg * 1.4f else if (touches == 1) mate.goal = sg * 3.4f
            touch(r, at, on)
        }
        // The other side: a blocker at the net while the attack comes, a digger deep.
        val front = if (abs(man(other, 0).x) < abs(man(other, 1).x)) man(other, 0) else man(other, 1); val back = man(other, 1 - front.idx)
        if (comingIn) {
            if (touches >= 1) { front.goal = os * .55f; back.goal = os * 5.2f } else { front.goal = os * 2.4f; back.goal = os * 5.4f }
            // Blocking: tap while the attacker is up; the computer jumps by itself if it reads it in time.
            val attacker = receiver; if (touches == 2 && attacker != null && attacker.air && !front.air && abs(front.x) < 1.4f) {
                // The computer decides once per attack whether to block, and when; a person taps.
                if (!human[other] && plans[2 + other] < -5f) plans[2 + other] = if (rng.nextFloat() < .07f + .43f * skill[other]) time + .04f + rng.nextFloat() * .3f * (1.2f - skill[other]) else -1f
                val go = if (human[other]) fresh(other, .15f) else plans[2 + other] > 0f && time >= plans[2 + other]
                if (go) { if (human[other]) used(other); front.vy = BeachVolley.JUMP_V * .95f; front.go(BeachVolleyAct.BLOCK); plans[2 + other] = -1f; on(BeachVolleyEvent.JUMP, other, 1f) }
            }
        } else plans[2 + other] = -9f
    }

    private fun touch(r: BeachVolleyMan, at: Pair<Float, Float>?, on: (BeachVolleyEvent, Int, Float) -> Unit) {
        val t = r.team; val sg = BeachVolley.side(t); val dx = abs(bx - (r.x - sg * .2f))
        when (touches) {
            0, 1 -> {
                val h = if (touches == 0) BeachVolley.PASS_Y else BeachVolley.SET_Y
                val reach = dx < .85f && by < h + .85f && by > .25f && bvy < 0f
                val want = if (human[t]) fresh(t) else plans[t] > 0f && time >= plans[t]
                if (!human[t] && plans[t] < 0f && at != null) plans[t] = time + at.first + (rng.nextFloat() - .5f) * .14f * (1.2f - skill[t])
                if (reach && want) {
                    used(t); plans[t] = -9f
                    var q = (1f - abs(by - h) / .9f).coerceIn(0f, 1f) * (1f - (dx / 1.4f)).coerceIn(.3f, 1f) * (if (human[t]) 1f else .55f + .45f * skill[t] + rng.nextFloat() * .15f).coerceAtMost(1f)
                    // A weaker computer now and then fluffs a touch outright.
                    if (!human[t] && rng.nextFloat() < .2f * (1f - skill[t])) q = .05f
                    quality = q; bvy = 0f
                    val miss = (rng.nextFloat() - .5f) * 2f * (1f - q)
                    if (touches == 0) { r.go(BeachVolleyAct.PASS); launch(sg * (1.3f + 1.8f * miss.coerceAtLeast(-.4f)), BeachVolley.SET_Y, 4.0f + .6f * q, t); lastKind = BeachVolleyEvent.PASS; on(BeachVolleyEvent.PASS, t, q) }
                    else { r.go(BeachVolleyAct.SET); launch(sg * (1.5f + 1.2f * miss), 3.0f, 4.6f + .5f * q, t); lastKind = BeachVolleyEvent.SET; on(BeachVolleyEvent.SET, t, q) }
                    // A very poor touch flies off somewhere it should not.
                    if (q < .12f) bvx += (rng.nextFloat() - .5f) * 5f
                    touches++; last = t; lastMan = r; receiver = man(t, 1 - r.idx)
                }
            }
            else -> {
                // The attack: up into the air, then a swing at the top.
                if (!r.air && r.act != BeachVolleyAct.SPIKE) {
                    val jump = if (human[t]) fresh(t, .12f) else plans[t] > 0f && time >= plans[t]
                    if (!human[t] && plans[t] < 0f && at != null) { val up = BeachVolley.JUMP_V / BeachVolley.MAN_G; plans[t] = time + at.first - up + (rng.nextFloat() - .5f) * .3f * (1.15f - skill[t]) }
                    if (jump && by > 1.2f) { if (human[t]) used(t); plans[t] = -9f; r.vy = BeachVolley.JUMP_V; r.go(BeachVolleyAct.JUMP); on(BeachVolleyEvent.JUMP, t, 0f) }
                } else if (r.air) {
                    val hand = r.reach(); val d = sqrt((bx - (r.x - sg * .25f)).let { it * it } + (by - hand).let { it * it })
                    val swing = if (human[t]) fresh(t, .12f) else d < .45f && rng.nextFloat() < .35f + .5f * skill[t]
                    if (swing && d < .75f) {
                        val soft = if (human[t]) time - swipes[t] < .2f else wantsShot()
                        used(t); val q = (1f - d / .75f).coerceIn(0f, 1f) * (if (human[t]) 1f else .6f + .4f * skill[t]); quality = q
                        val open = openSpot(1 - t)
                        if (soft) { r.go(BeachVolleyAct.SHOT); launch(-sg * open, 0f, max(4.2f, by + 1.0f), t); bvx += (rng.nextFloat() - .5f) * (1f - q) * 2f; lastKind = BeachVolleyEvent.SHOT; on(BeachVolleyEvent.SHOT, t, q) }
                        else {
                            r.go(BeachVolleyAct.SPIKE)
                            val speed = 12f + 10f * q + if (!human[t]) 3f * skill[t] else 0f
                            val tx = -sg * (open.coerceIn(2.6f, 7.2f) + (rng.nextFloat() - .3f) * (1.4f - q) * 2.2f)
                            // A flight time from the speed, made longer until the ball clears the tape.
                            var tt = sqrt((tx - bx) * (tx - bx) + by * by) / speed
                            while (tt < 1.6f) {
                                val vx = (tx - bx) / tt; val vy = (-by + .5f * BeachVolley.G * tt * tt) / tt; val t0 = -bx / vx; val y0 = by + vy * t0 - .5f * BeachVolley.G * t0 * t0
                                if (y0 >= BeachVolley.NET + .18f) break; tt *= 1.1f
                            }
                            bvx = (tx - bx) / tt; bvy = (-by + .5f * BeachVolley.G * tt * tt) / tt
                            spin = -sg * 14f; lastKind = BeachVolleyEvent.SPIKE; on(BeachVolleyEvent.SPIKE, t, q)
                        }
                        touches = 3; last = t; lastMan = r; receiver = null
                    }
                }
            }
        }
    }

    private fun wantsShot(): Boolean { val o = 1 - side; val back = max(abs(man(o, 0).x), abs(man(o, 1).x)); return back < 4.5f && rng.nextFloat() < .7f || rng.nextFloat() < .15f }
    /** The emptiest depth on [team]'s side: where neither player stands. */
    private fun openSpot(team: Int): Float {
        var best = 4f; var gap = -1f
        for (d in listOf(1.8f, 3f, 4.5f, 6f, 7.2f)) { val g = min(abs(abs(man(team, 0).x) - d), abs(abs(man(team, 1).x) - d)); if (g > gap) { gap = g; best = d } }
        return best
    }

    // ---------- The ball ----------
    private fun flyBall(dt: Float, on: (BeachVolleyEvent, Int, Float) -> Unit, done: Boolean) {
        if (!served && !done) return
        if (by <= BeachVolley.R && bvy <= 0f && (done || !inPlay)) { by = BeachVolley.R; bvx *= exp(-6f * dt); bvy = 0f; bx += bvx * dt; return }
        val px = bx; val py = by
        bvy -= BeachVolley.G * dt; bx += bvx * dt; by += bvy * dt
        // The net: a ball crossing it below the tape drops back.
        if (px * bx < 0f || bx == 0f) {
            val k = abs(px) / (abs(px) + abs(bx)).coerceAtLeast(1e-4f); val yAt = py + (by - py) * k
            // A block at the net: the blocker's hands are up there.
            val crossTo = if (bx > 0f) 1 else 0
            val blk = men.firstOrNull { it.team == crossTo && it.act == BeachVolleyAct.BLOCK && it.y > .3f && abs(it.x) < 1.0f }
            if (blk != null && yAt > BeachVolley.NET && yAt < blk.reach(true) + .25f && lastKind == BeachVolleyEvent.SPIKE) {
                bx = -sign(bx) * .15f; bvx = -bvx * .35f; bvy = -abs(bvy) * .3f; last = crossTo; lastMan = blk; lastKind = BeachVolleyEvent.BLOCK; on(BeachVolleyEvent.BLOCK, crossTo, 1f); side = 1 - crossTo; touches = 3; receiver = null
            } else if (yAt < BeachVolley.NET + BeachVolley.R && !done) {
                bx = -sign(bx) * .14f; bvx = -bvx * .25f; bvy *= .4f; on(BeachVolleyEvent.NET, last, 0f)
            } else if (!done) {
                // Over: the other team's turn.
                side = crossTo; touches = 0; receiver = null; crossedAt = time; plans[side] = -9f
            }
        }
        if (by <= BeachVolley.R) {
            by = BeachVolley.R
            if (!done && inPlay) {
                inPlay = false; landX = bx; endAt = time
                val inside = abs(bx) <= BeachVolley.HALF + BeachVolley.R
                winner = if (inside) (if (bx < 0f) 1 else 0) else 1 - last
                why = if (lastKind == BeachVolleyEvent.BLOCK && inside) BeachVolleyWhy.BLOCK else if (inside) BeachVolleyWhy.IN else BeachVolleyWhy.OUT
                if (!inside) on(BeachVolleyEvent.OUT, last, 0f)
                on(BeachVolleyEvent.SAND, if (bx < 0f) 0 else 1, abs(bvy)); on(BeachVolleyEvent.POINT, winner, 0f)
                for (m in men) m.go(if (m.team == winner) BeachVolleyAct.JOY else BeachVolleyAct.SAD)
            }
            bvy = abs(bvy) * .18f; bvx *= .3f; if (bvy < .5f) bvy = 0f
        }
    }

    // ---------- Feet ----------
    private fun moveMan(m: BeachVolleyMan, dt: Float) {
        m.t += dt
        if (m.air) { m.vy -= BeachVolley.MAN_G * dt; m.y += m.vy * dt; if (m.y <= 0f) { m.y = 0f; m.vy = 0f; if (m.act == BeachVolleyAct.JUMP || m.act == BeachVolleyAct.BLOCK || m.act == BeachVolleyAct.SPIKE || m.act == BeachVolleyAct.SHOT) m.go(BeachVolleyAct.READY) } }
        val busy = m.act == BeachVolleyAct.SERVE && !served || m.act == BeachVolleyAct.TOSS || m.act == BeachVolleyAct.JOY || m.act == BeachVolleyAct.SAD
        if (!busy && winner < 0) {
            val d = m.goal - m.x; val top = if (m.air) 1.2f else 5.6f
            m.vx += ((d * 6f).coerceIn(-top, top) - m.vx) * min(1f, dt * 8f)
            if ((m.act == BeachVolleyAct.READY || m.act == BeachVolleyAct.RUN) && !m.air) { val want = if (abs(m.vx) > .7f) BeachVolleyAct.RUN else BeachVolleyAct.READY; if (want != m.act) m.go(want) }
            if ((m.act == BeachVolleyAct.PASS || m.act == BeachVolleyAct.SET || m.act == BeachVolleyAct.SERVE) && m.t > .45f) m.go(BeachVolleyAct.READY)
        } else m.vx *= exp(-6f * dt)
        m.x += m.vx * dt
        val sg = BeachVolley.side(m.team); m.x = if (sg < 0f) m.x.coerceIn(-10f, -.3f) else m.x.coerceIn(.3f, 10f)
        if (abs(m.vx) > .3f && !m.air) m.face = if (m.vx > 0f) 1f else -1f
        if (inPlay && !m.air && m.act != BeachVolleyAct.RUN) m.face = sign(bx - m.x).let { if (it == 0f) m.face else it }
    }
}
