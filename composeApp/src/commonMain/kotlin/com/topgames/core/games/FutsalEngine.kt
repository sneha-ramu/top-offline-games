package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One player. Team 0 is yours and attacks the top goal (y = 0); team 1 attacks the bottom one. Role 0 is the keeper. */
@Serializable data class FutsalMan(val team: Int, val role: Int, var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f, var fx: Float = 0f, var fy: Float = -1f, var think: Float = 0f, var tx: Float = 0f, var ty: Float = 0f, var run: Float = 0f, var down: Float = 0f, var kick: Float = 9f)

/** A match on a small walled pitch, [Futsal.W] wide and [Futsal.L] long. */
@Serializable data class FutsalState(
    val level: Int, val endless: Boolean, val seed: Int, var skill: Float, var length: Float = 150f, var time: Float = 0f, var us: Int = 0, var them: Int = 0,
    var bx: Float = .5f, var by: Float = .8f, var bz: Float = 0f, var bvx: Float = 0f, var bvy: Float = 0f, var bvz: Float = 0f, var owner: Int = -1, var last: Int = -1, var aim: Int = -1,
    var men: MutableList<FutsalMan> = mutableListOf(), var active: Int = 3, var pause: Float = 0f, var restart: Int = 0, var golden: Boolean = false, var over: Boolean = false,
    var wins: Int = 0, var points: Int = 0, var spin: Float = 0f, var fouls: Int = 0, var shots: Int = 0, var shotFrom: Float = -1f, var dive: Int = -1,
    /** Two people on one screen: Player 2 runs team 1 with [active2]; first to [target] goals wins. [wins] and [points] then count matches won by Player 1 and Player 2. */
    var two: Boolean = false, var active2: Int = 8, var target: Int = 5
) { @Transient val events = ArrayList<FutsalEvent>(); @Transient var dice = Random(seed * 3 + level) }
class FutsalEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

object Futsal {
    const val W = 1f; const val L = 1.6f; const val GOAL = .30f; const val BAR = .11f; const val ME = .028f
    /** Your team's own sense when the computer moves your players for you. */
    const val MATES = .62f
    private val Home = listOf(.5f to .97f, .28f to .76f, .72f to .76f, .34f to .44f, .66f to .44f)

    /** A match for two on one screen. [from] carries over how many matches each has won. */
    fun duel(seed: Int, from: FutsalState? = null) = FutsalState(1, false, seed, MATES, 150f, two = true, wins = from?.wins ?: 0, points = from?.points ?: 0).also { kickoff(it, if (from == null) 0 else (from.wins + from.points) % 2) }
    /** The winner of a finished match for two: 0 Player 1, 1 Player 2, -1 a draw. */
    fun duelWinner(s: FutsalState) = if (s.us > s.them) 0 else if (s.them > s.us) 1 else -1
    fun new(level: Int, seed: Int, endless: Boolean) = FutsalState(level, endless, seed, if (endless) .2f else minOf(1f, .12f + (level - 1) * .035f), if (endless) 120f else 150f).also { kickoff(it, 0) }
    fun teamName(s: FutsalState) = FutsalTeams[(if (s.endless) s.wins else s.level - 1) % FutsalTeams.size]
    val FutsalTeams = listOf("Park Rangers", "Harbour Gulls", "Valley Foxes", "Mill Lane", "Old Bridge", "Hill Town", "River Otters", "Red Kites", "North End", "Castle Rovers", "Lakeside", "Eastgate")

    private fun home(m: FutsalMan) = Home[m.role].let { (x, y) -> if (m.team == 0) x to y * L else (1f - x) to (1f - y) * L }
    /** Everybody back to their places; [to] gets the ball in the middle. */
    fun kickoff(s: FutsalState, to: Int) { s.men = MutableList(10) { i -> val t = i / 5; val r = i % 5; FutsalMan(t, r, 0f, 0f).also { val (x, y) = home(it); it.x = x; it.y = if (r >= 3) (if (t == 0) maxOf(y, L * .56f) else minOf(y, L * .44f)) else y; it.fy = if (t == 0) -1f else 1f } }
        s.bx = .5f; s.by = L / 2; s.bz = 0f; s.bvx = 0f; s.bvy = 0f; s.bvz = 0f; val taker = to * 5 + 3; s.men[taker].x = .5f; s.men[taker].y = L / 2 + (if (to == 0) .03f else -.03f); s.owner = taker; s.last = taker; s.aim = -1; s.pause = 1.2f; s.active = 3; s.active2 = 8 }

    fun owner(s: FutsalState) = s.men.getOrNull(s.owner)
    fun ours(s: FutsalState) = s.owner in 0..4
    private fun d(ax: Float, ay: Float, bx: Float, by: Float) = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
    private fun speed(s: FutsalState, m: FutsalMan) = (if (m.team == 0 || s.two) .31f else .25f + .09f * s.skill) * (if (s.owner == s.men.indexOf(m)) .9f else 1f) * (if (m.role == 0) .9f else 1f)
    private fun skillOf(s: FutsalState, team: Int) = if (team == 0 || s.two) MATES else s.skill
    /** The player [team] controls now. */
    fun activeOf(s: FutsalState, team: Int) = if (team == 0) s.active else s.active2
    private fun setActive(s: FutsalState, team: Int, i: Int) { if (team == 0) s.active = i else s.active2 = i }
    private fun led(s: FutsalState, i: Int) = (i == s.active || s.two && i == s.active2) && s.men[i].run > 0f

    // ==================== WHAT YOU DO ====================

    /** Drag: run the active player in this direction; length up to 1 is how fast. [team] 1 is Player 2 in a match for two. */
    fun steer(s: FutsalState, dx: Float, dy: Float, team: Int = 0) { val m = s.men[activeOf(s, team)]; m.tx = dx; m.ty = dy; m.run = 1.2f }
    /** Tap: pass to the teammate nearest the point. Without the ball, switch to the teammate nearest the point instead. */
    fun tap(s: FutsalState, x: Float, y: Float, team: Int = 0): Boolean { if (s.pause > 0f || s.over) return false
        val a = activeOf(s, team); val mate = (1..4).map { it + team * 5 }.minByOrNull { d(s.men[it].x, s.men[it].y, x, y) } ?: return false
        if (s.owner == a) { if (mate == a) return false; pass(s, a, mate); return true }
        if (d(s.men[mate].x, s.men[mate].y, x, y) < .14f) { setActive(s, team, mate); s.events += FutsalEvent("switch", s.men[mate].x, s.men[mate].y, team); return true }
        return tackle(s, a) }
    /** Swipe: with the ball, shoot this way ([power] 0..1); without it, slide in to win the ball. */
    fun swipe(s: FutsalState, dx: Float, dy: Float, power: Float, team: Int = 0): Boolean { if (s.pause > 0f || s.over) return false; val l = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f); val a = activeOf(s, team)
        if (s.owner == a) { shoot(s, a, dx / l, dy / l, .9f + .75f * power.coerceIn(0f, 1f), .18f + .25f * power); return true }
        return tackle(s, a, dx / l, dy / l) }

    private fun pass(s: FutsalState, from: Int, to: Int) { val a = s.men[from]; val b = s.men[to]; val r = s.dice; val miss = (1f - skillOf(s, a.team)) * .15f
        val dist = d(a.x, a.y, b.x, b.y); val v = minOf(1.15f, .55f + dist * 1.2f); val t = dist / v; val gx = b.x + b.vx * t * .8f + (r.nextFloat() - .5f) * miss; val gy = b.y + b.vy * t * .8f + (r.nextFloat() - .5f) * miss
        val l = d(a.x, a.y, gx, gy).coerceAtLeast(.01f); kickBall(s, from, (gx - a.x) / l * v, (gy - a.y) / l * v, if (dist > .6f) .35f else 0f); s.aim = to; s.events += FutsalEvent("pass", a.x, a.y, a.team) }
    private fun shoot(s: FutsalState, from: Int, ux: Float, uy: Float, v: Float, lift: Float) { val a = s.men[from]; kickBall(s, from, ux * v, uy * v, lift); s.shotFrom = d(a.x, a.y, .5f, if (a.team == 0) 0f else L); s.aim = -1; s.shots++; s.events += FutsalEvent("shot", a.x, a.y, a.team) }
    private fun kickBall(s: FutsalState, from: Int, vx: Float, vy: Float, vz: Float) { val a = s.men[from]; s.owner = -1; s.last = from; s.bvx = vx; s.bvy = vy; s.bvz = vz; s.bx = a.x + a.fx * ME * 1.2f; s.by = a.y + a.fy * ME * 1.2f; a.kick = 0f; a.think = .35f }
    private fun tackle(s: FutsalState, who: Int, dx: Float = 0f, dy: Float = 0f): Boolean { val m = s.men[who]; if (m.down > 0f) return false; val tx = if (dx == 0f && dy == 0f) s.bx - m.x else dx; val ty = if (dx == 0f && dy == 0f) s.by - m.y else dy; val l = sqrt(tx * tx + ty * ty).coerceAtLeast(.001f)
        m.vx = tx / l * .55f; m.vy = ty / l * .55f; m.down = .55f; s.events += FutsalEvent("slide", m.x, m.y, m.team); return true }

    // ==================== THE MATCH ====================

    fun step(s: FutsalState, dt: Float) {
        if (s.over) return; if (s.pause > 0f) { s.pause -= dt; if (s.pause > 0f) return }
        s.time += dt; if (s.time >= s.length && !s.golden) { if (s.us != s.them) { finish(s); return }; s.golden = true; s.events += FutsalEvent("golden", .5f, L / 2) }
        if (s.golden && s.time > s.length + 60f) { finish(s); return }
        val r = s.dice
        // The computer picks who you control: the one nearest the ball, unless you are steering.
        for (team in 0..(if (s.two) 1 else 0)) { val a = activeOf(s, team); val me = s.men[a]; val base = team * 5; val have = s.owner in base..base + 4; val aimed = s.aim in base + 1..base + 4
            if (me.run <= 0f || have) { val near = (base + 1..base + 4).minBy { d(s.men[it].x, s.men[it].y, s.bx, s.by) }; if (have) { if (s.owner != a) setActive(s, team, s.owner) } else if (me.run <= 0f && near != a && (!aimed || near == s.aim)) setActive(s, team, if (aimed) s.aim else near) } }
        for ((i, m) in s.men.withIndex()) { m.kick += dt; if (m.run > 0f) m.run -= dt
            if (m.down > 0f) { m.down -= dt; m.x += m.vx * dt; m.y += m.vy * dt; m.vx *= .9f; m.vy *= .9f; slideHit(s, i); clamp(m); continue }
            val user = led(s, i)
            if (user) { val l = sqrt(m.tx * m.tx + m.ty * m.ty); val k = if (l > 1f) 1f / l else 1f; want(m, m.tx * k * speed(s, m), m.ty * k * speed(s, m), dt) }
            else { m.think -= dt; if (m.think <= 0f) { m.think = .15f + r.nextFloat() * .1f; brain(s, i) }; val dx = m.tx - m.x; val dy = m.ty - m.y; val l = sqrt(dx * dx + dy * dy); val v = speed(s, m) * minOf(1f, l / .05f); if (l > .004f) want(m, dx / l * v, dy / l * v, dt) else want(m, 0f, 0f, dt) }
            m.x += m.vx * dt; m.y += m.vy * dt; clamp(m); val sp = sqrt(m.vx * m.vx + m.vy * m.vy); if (sp > .03f) { m.fx = m.vx / sp; m.fy = m.vy / sp } }
        // Players keep a little apart.
        for (i in 0 until 10) for (j in i + 1 until 10) { val a = s.men[i]; val b = s.men[j]; val dd = d(a.x, a.y, b.x, b.y); if (dd < ME * 1.6f && dd > 1e-4f) { val p = (ME * 1.6f - dd) / 2f; val ux = (a.x - b.x) / dd; val uy = (a.y - b.y) / dd; a.x += ux * p; a.y += uy * p; b.x -= ux * p; b.y -= uy * p } }
        ball(s, dt); if (s.over) return
        // Winning the ball from the one dribbling.
        owner(s)?.let { o -> val oi = s.owner; for ((i, m) in s.men.withIndex()) { if (m.team == o.team || m.down > 0f || m.role == 0 && d(m.x, m.y, o.x, o.y) > .05f) continue; if (d(m.x, m.y, o.x, o.y) < ME * 1.5f) {
            val rate = .6f + 2.2f * skillOf(s, m.team) - 1.2f * skillOf(s, o.team) + (if (led(s, i)) .8f else 0f); if (r.nextFloat() < rate * dt) { steal(s, i, oi); break } } } }
    }
    private fun want(m: FutsalMan, vx: Float, vy: Float, dt: Float) { val k = 1f - exp(-dt * 9f); m.vx += (vx - m.vx) * k; m.vy += (vy - m.vy) * k }
    private fun clamp(m: FutsalMan) { m.x = m.x.coerceIn(.03f, W - .03f); m.y = m.y.coerceIn(.03f, L - .03f) }
    private fun steal(s: FutsalState, by: Int, from: Int) { val a = s.men[by]; val o = s.men[from]; val behind = (a.x - o.x) * o.fx + (a.y - o.y) * o.fy < -ME * .3f
        if (behind && s.dice.nextFloat() < .45f) { foul(s, by, from); return }
        s.owner = by; s.last = by; s.aim = -1; o.think = .6f; s.events += FutsalEvent("steal", a.x, a.y, a.team) }
    private fun slideHit(s: FutsalState, i: Int) { val m = s.men[i]; val o = owner(s)
        if (o != null && o.team != m.team && d(m.x, m.y, o.x, o.y) < ME * 1.8f) { val behind = (m.x - o.x) * o.fx + (m.y - o.y) * o.fy < -ME * .4f; if (behind && s.dice.nextFloat() < .6f) foul(s, i, s.owner) else { s.owner = -1; s.bvx = m.vx * 1.3f + (s.dice.nextFloat() - .5f) * .3f; s.bvy = m.vy * 1.3f; s.last = i; s.events += FutsalEvent("steal", m.x, m.y, m.team) }; m.down = minOf(m.down, .2f) }
        else if (o == null && s.bz < .05f && d(m.x, m.y, s.bx, s.by) < ME * 1.6f) { s.owner = i; s.last = i; s.aim = -1; m.down = minOf(m.down, .15f) } }
    /** A foul: a free kick to the other side where it happened. */
    private fun foul(s: FutsalState, by: Int, on: Int) { val v = s.men[on]; s.fouls++; s.events += FutsalEvent("foul", v.x, v.y, s.men[by].team); s.owner = on; s.last = on; s.bvx = 0f; s.bvy = 0f; s.bz = 0f; s.pause = .9f; s.aim = -1
        for (m in s.men) if (m.team != v.team) { val dd = d(m.x, m.y, v.x, v.y); if (dd < .14f) { val ux = if (dd > 1e-3f) (m.x - v.x) / dd else 0f; val uy = if (dd > 1e-3f) (m.y - v.y) / dd else 1f; m.x = v.x + ux * .14f; m.y = v.y + uy * .14f; clamp(m) }; m.down = 0f } }

    /** Ball flight: rolls with friction, bounces off the boards, goes in between the posts under the bar. */
    private fun ball(s: FutsalState, dt: Float) { val o = owner(s)
        if (o != null) { s.bx = o.x + o.fx * ME * 1.1f; s.by = o.y + o.fy * ME * 1.1f; s.bz = 0f; s.bvx = o.vx; s.bvy = o.vy; s.spin += sqrt(o.vx * o.vx + o.vy * o.vy) * dt * 40f; return }
        s.bx += s.bvx * dt; s.by += s.bvy * dt; s.bz += s.bvz * dt; if (s.bz > 0f || s.bvz > 0f) { s.bvz -= 2.6f * dt; if (s.bz < 0f) { s.bz = 0f; s.bvz = if (s.bvz < -.3f) -s.bvz * .45f else 0f } }
        val f = exp(-dt * (if (s.bz > .01f) .25f else .9f)); s.bvx *= f; s.bvy *= f; val sp = sqrt(s.bvx * s.bvx + s.bvy * s.bvy); s.spin += sp * dt * 40f
        if (s.bx < .015f) { s.bx = .015f; s.bvx = abs(s.bvx) * .7f; s.events += FutsalEvent("board", s.bx, s.by) }; if (s.bx > W - .015f) { s.bx = W - .015f; s.bvx = -abs(s.bvx) * .7f; s.events += FutsalEvent("board", s.bx, s.by) }
        // A shot reaching the keeper's area: the keeper may dive to it. Long shots and better keepers are saved more often.
        if (s.shotFrom >= 0f) for (end in 0..1) { val line = if (end == 0) 0f else L; val toward = if (end == 0) s.bvy < 0f else s.bvy > 0f; if (!toward || abs(s.by - line) > .09f) continue
            val k = s.men[if (end == 0) 5 else 0]; val chance = (.25f + .5f * skillOf(s, k.team)) * (.55f + s.shotFrom * 1.3f).coerceIn(.6f, 1.5f) - (sp - 1.1f).coerceAtLeast(0f) * .3f + (if (abs(s.bx - .5f) > GOAL / 2) .3f else 0f)
            s.shotFrom = -1f; if (s.dice.nextFloat() < chance && abs(s.bx - k.x) < .2f) { k.x = s.bx; k.y = line + (if (end == 0) .035f else -.035f); s.dive = if (end == 0) 5 else 0
                if (sp > 1.15f && s.dice.nextFloat() < .5f) { s.bvx = (if (s.bx < .5f) -.6f else .6f); s.bvy = -s.bvy * .3f; s.last = s.men.indexOf(k); k.kick = 0f; s.events += FutsalEvent("parry", k.x, k.y, k.team) }
                else { s.owner = s.men.indexOf(k); s.last = s.owner; s.aim = -1; k.think = .9f; s.events += FutsalEvent("save", k.x, k.y, k.team) }; return } }
        for (end in 0..1) { val line = if (end == 0) 0f else L; val past = if (end == 0) s.by < line + .012f else s.by > line - .012f; if (!past) continue
            val inMouth = abs(s.bx - .5f) < GOAL / 2; if (inMouth && s.bz < BAR) { goal(s, end); return }
            if (abs(abs(s.bx - .5f) - GOAL / 2) < .015f) s.events += FutsalEvent("post", s.bx, s.by)
            s.by = if (end == 0) line + .012f else line - .012f; s.bvy = -s.bvy * .65f; s.events += FutsalEvent("board", s.bx, s.by) }
        // Keepers and players gather a ball that is slow and low enough.
        var best = -1; var bd = 9f; for ((i, m) in s.men.withIndex()) { if (m.down > 0f || m.kick < .3f) continue; val dd = d(m.x, m.y, s.bx, s.by); val reach = if (m.role == 0) ME * 2.4f else ME * 1.4f; val fast = if (m.role == 0) 2.2f else if (i == s.aim) 1.6f else .9f; if (dd < reach && s.bz < (if (m.role == 0) BAR + .02f else .05f) && sp < fast && dd < bd) { bd = dd; best = i } }
        if (best >= 0) { val m = s.men[best]
            if (m.role == 0 && sp > 1.0f && s.dice.nextFloat() > .35f + .5f * skillOf(s, m.team)) { s.bvx = -s.bvx * .3f + (if (s.bx < .5f) -.5f else .5f); s.bvy = -s.bvy * .35f; s.last = best; m.kick = 0f; s.events += FutsalEvent("parry", m.x, m.y, m.team) }
            else { s.owner = best; s.last = best; s.aim = -1; if (m.role == 0) { m.think = .9f; s.events += FutsalEvent("save", m.x, m.y, m.team) } else s.events += FutsalEvent("trap", m.x, m.y, m.team) } } }
    private fun goal(s: FutsalState, end: Int) { val ours = end == 0; if (ours) s.us++ else s.them++; s.events += FutsalEvent("goal", s.bx, if (end == 0) 0f else L, if (ours) 0 else 1)
        if (s.golden || s.two && maxOf(s.us, s.them) >= s.target) { finish(s); return }; kickoff(s, if (ours) 1 else 0); s.pause = 2.2f }
    private fun finish(s: FutsalState) { s.over = true; s.owner = -1; s.events += FutsalEvent("end", .5f, L / 2, if (s.us > s.them) 0 else if (s.us < s.them) 1 else 2) }
    fun won(s: FutsalState) = s.over && s.us > s.them
    fun lost(s: FutsalState) = s.over && s.us <= s.them
    fun stars(s: FutsalState) = if (s.us - s.them >= 3 || s.them == 0) 3 else if (s.us - s.them >= 2) 2 else 1
    /** Endless league: after a win the next, stronger team comes on. */
    fun nextMatch(s: FutsalState): FutsalState { val n = s.wins + 1; return FutsalState(s.level, true, s.seed + n * 11, minOf(1f, .2f + n * .05f), 120f, wins = n, points = s.points + 3).also { kickoff(it, 0) } }

    // ==================== THE COMPUTER'S PLAYERS ====================

    private fun brain(s: FutsalState, i: Int) { val m = s.men[i]; val r = s.dice; val sk = skillOf(s, m.team); val up = if (m.team == 0) -1f else 1f; val goalY = if (m.team == 0) 0f else L; val ownY = L - goalY
        val o = owner(s); val have = o != null && o.team == m.team
        if (m.role == 0) { // Keeper: on the line, following the ball, coming out for a loose ball nearby.
            val shotIn = o == null && (s.bvy * up < -.5f); var gx = (.5f + (s.bx - .5f) * .55f).coerceIn(.5f - GOAL * .62f, .5f + GOAL * .62f); var gy = ownY - up * .045f
            if (shotIn && s.bvy != 0f) { val t = (gy - s.by) / s.bvy; if (t in 0f..1.2f) gx = (s.bx + s.bvx * t).coerceIn(.5f - GOAL * .7f, .5f + GOAL * .7f) }
            if (o == null && d(s.bx, s.by, .5f, ownY) < .22f && !shotIn) { gx = s.bx; gy = s.by }
            if (s.owner == i) { m.think = .7f; val t = (1..4).map { it + m.team * 5 }.maxBy { j -> open(s, j) + (s.men[j].y - ownY) * -up * .3f }; pass(s, i, t) }
            m.tx = gx; m.ty = gy; return }
        if (s.owner == i) { // With the ball.
            val gd = d(m.x, m.y, .5f, goalY); val keeper = s.men[(1 - m.team) * 5]; val press = s.men.filter { it.team != m.team }.minOf { d(it.x, it.y, m.x, m.y) }
            if (gd < .44f && (press > .07f || gd < .25f) && r.nextFloat() < .3f + sk * .4f) { val side = if (keeper.x < .5f) 1f else -1f; val aimX = .5f + side * GOAL * (.25f + .17f * sk) + (r.nextFloat() - .5f) * (1f - sk * .6f) * (.1f + gd * .5f); val ux = aimX - m.x; val uy = goalY - m.y; val l = sqrt(ux * ux + uy * uy); shoot(s, i, ux / l, uy / l, 1.05f + .45f * sk, .06f + r.nextFloat() * .12f); return }
            val mates = (1..4).map { it + m.team * 5 }.filter { it != i }; val bestMate = mates.maxBy { j -> open(s, j) + (s.men[j].y - m.y) * up * .6f }
            if ((press < .09f && r.nextFloat() < .35f + sk * .5f) || (open(s, bestMate) > .2f && (s.men[bestMate].y - m.y) * up > .15f && r.nextFloat() < .12f + sk * .2f)) { pass(s, i, bestMate); return }
            // Dribble towards goal, leaning away from whoever is closest.
            val near = s.men.filter { it.team != m.team }.minBy { d(it.x, it.y, m.x, m.y) }; var dx = (.5f - m.x) * .6f; var dy = up; val nd = d(near.x, near.y, m.x, m.y)
            if (nd < .18f) { dx += (m.x - near.x) / nd * .7f * (1f - nd / .18f); dy += (m.y - near.y) / nd * .3f * (1f - nd / .18f) }
            val l = sqrt(dx * dx + dy * dy); m.tx = m.x + dx / l * .2f; m.ty = m.y + dy / l * .2f; return }
        val (hx, hy0) = home(m); val shift = (s.by - L / 2) * .5f + (if (have) up * L * .12f else -up * L * .04f); var hy = (hy0 + shift).coerceIn(.08f, L - .08f)
        if (have) { // Find space ahead for a pass; the one nearest a pass runs onto it.
            if (s.aim == i) { m.tx = s.bx + s.bvx * .25f; m.ty = s.by + s.bvy * .25f; return }
            val lane = if (m.role >= 3) up * .14f * sk else 0f; m.tx = (hx + (r.nextFloat() - .5f) * .08f).coerceIn(.08f, .92f); m.ty = (hy + lane).coerceIn(.08f, L - .08f); return }
        // Defending, or a loose ball: the nearest goes for it, the next covers, the rest mark.
        val team = (1..4).map { it + m.team * 5 }; val order = team.sortedBy { j -> d(s.men[j].x, s.men[j].y, s.bx + s.bvx * .3f, s.by + s.bvy * .3f) }
        if (o == null && s.aim >= 0 && s.men[s.aim].team == m.team) { if (s.aim == i) { m.tx = s.bx + s.bvx * .2f; m.ty = s.by + s.bvy * .2f } else { m.tx = hx; m.ty = hy }; return }
        when (i) { order[0] -> { val lead = if (o == null) .3f else .1f; m.tx = s.bx + s.bvx * lead; m.ty = s.by + s.bvy * lead }
            order[1] -> { m.tx = s.bx + (.5f - s.bx) * .35f; m.ty = s.by + (ownY - s.by) * (.3f + .1f * sk) }
            else -> { val foe = s.men.filter { it.team != m.team && it.role != 0 }.minBy { d(it.x, it.y, hx, hy) }; val k = .35f + .4f * sk; m.tx = hx + (foe.x - hx) * k; m.ty = hy + (foe.y + (ownY - foe.y) * .15f - hy) * k } } }
    /** How free a player is: distance to the nearest opponent. */
    private fun open(s: FutsalState, j: Int): Float { val m = s.men[j]; return s.men.filter { it.team != m.team && it.role != 0 }.minOf { d(it.x, it.y, m.x, m.y) } }

    fun copy(s: FutsalState) = s.copy(men = s.men.map { it.copy() }.toMutableList())
}
