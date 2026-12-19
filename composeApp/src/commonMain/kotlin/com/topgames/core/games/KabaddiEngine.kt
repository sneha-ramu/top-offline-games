package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One of the seven on a side. [out] sits on the bench until a point brings them back. */
@Serializable data class KabaddiMan(val team: Int, val n: Int, var x: Float = .5f, var y: Float = .5f, var vx: Float = 0f, var vy: Float = 0f, var out: Boolean = false, var lunge: Float = 0f, var touched: Boolean = false, var hold: Boolean = false)

/**
 * A kabaddi match on a court [Kabaddi.W] wide and [Kabaddi.L] long, your half at the bottom. Sides take turns to raid: the raider crosses the middle,
 * touches defenders and must get back over the middle line before being held or running out of time.
 */
@Serializable data class KabaddiState(
    val level: Int, val endless: Boolean, val seed: Int, var skill: Float, var raids: Int, var turn: Int = 0, var done: Int = 0, var us: Int = 0, var them: Int = 0,
    var phase: Int = 0, var wait: Float = 1.2f, var time: Float = 0f, var raider: Int = 0, var grip: Float = 0f, var tags: Int = 0, var bonus: Boolean = false, var bonusOn: Boolean = false, var deep: Boolean = false, var entered: Boolean = false,
    var men: MutableList<KabaddiMan> = mutableListOf(), var tx: Float = 0f, var ty: Float = 0f, var steer: Float = 0f, var active: Int = -1, var over: Boolean = false, var wins: Int = 0, var extra: Int = 0, var said: String = "", var ai: Float = 0f, var idle: Float = 0f, var held: Boolean = false, var dodge: Float = 0f, var scored: Int = -1,
    /** Two people on one screen: Player 2 has the top side and steers with [tx2], [ty2], [steer2]; [p1] and [p2] count the matches each has won. */
    var two: Boolean = false, var tx2: Float = 0f, var ty2: Float = 0f, var steer2: Float = 0f, var p1: Int = 0, var p2: Int = 0, val openingTeam: Int = turn
) { @Transient val events = ArrayList<KabaddiEvent>(); @Transient var dice = Random(seed * 7 + level) }
class KabaddiEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

object Kabaddi {
    const val W = 1f; const val L = 1.3f; const val MID = .65f; const val BAULK = .2f; const val BONUS = .3f; const val ME = .032f; const val RAID = 10f
    const val MATES = .6f; const val IDLE = 1.6f
    val Teams = listOf("Village Lions", "River Bulls", "Hill Eagles", "Market Tigers", "Temple Panthers", "Lake Cobras", "Field Falcons", "Fort Leopards", "Coast Sharks", "Plain Rhinos")
    private val Home = listOf(.07f to .30f, .93f to .30f, .22f to .21f, .78f to .21f, .38f to .15f, .62f to .15f, .5f to .25f)

    /** A match for two on one screen; [from] carries over the matches each has won, and the other side raids first. */
    fun duel(seed: Int, from: KabaddiState? = null) = KabaddiState(1, false, seed, MATES, 5, turn = from?.let { 1 - it.openingTeam } ?: 0, two = true, p1 = from?.p1 ?: 0, p2 = from?.p2 ?: 0).also { setup(it) }
    /** The winner of a finished match for two: 0 Player 1, 1 Player 2, -1 a draw. */
    fun duelWinner(s: KabaddiState) = if (s.us > s.them) 0 else if (s.them > s.us) 1 else -1
    /** True while [team]'s stick is held. */
    private fun steering(s: KabaddiState, team: Int) = if (team == 0) s.steer > 0f else s.steer2 > 0f
    private fun stickX(s: KabaddiState, team: Int) = if (team == 0) s.tx else s.tx2
    private fun stickY(s: KabaddiState, team: Int) = if (team == 0) s.ty else s.ty2
    fun new(level: Int, seed: Int, endless: Boolean) = KabaddiState(level, endless, seed, if (endless) .15f else minOf(1f, .08f + (level - 1) * .034f), if (endless) 5 else minOf(4 + level / 5, 7)).also { setup(it) }
    fun team(s: KabaddiState) = Teams[(if (s.endless) s.wins else s.level - 1) % Teams.size]
    fun ours(s: KabaddiState) = s.turn == 0
    fun raider(s: KabaddiState) = s.men[s.raider]
    fun side(s: KabaddiState, team: Int) = s.men.filter { it.team == team }
    fun onCourt(s: KabaddiState, team: Int) = s.men.count { it.team == team && !it.out }
    private fun d(a: KabaddiMan, b: KabaddiMan) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
    /** Which way is "into the other half" for a raider of [team]: your raiders go up. */
    private fun up(team: Int) = if (team == 0) -1f else 1f
    private fun home(m: KabaddiMan, i: Int) = Home[i % 7].let { (x, y) -> if (m.team == 1) x to y else (1f - x) to (L - y) }

    private fun setup(s: KabaddiState) { s.men = MutableList(14) { KabaddiMan(it / 7, it % 7) }; next(s) }
    /** Lines up for the next raid. */
    private fun next(s: KabaddiState) { val att = s.turn; val def = 1 - att
        if (onCourt(s, att) == 0) { for (m in s.men) if (m.team == att) m.out = false }
        val pick = s.men.indices.filter { s.men[it].team == att && !s.men[it].out }; s.raider = pick[(s.done / 2) % pick.size]
        var k = 0; var j = 0; for ((i, m) in s.men.withIndex()) { m.lunge = 0f; m.touched = false; m.hold = false; m.vx = 0f; m.vy = 0f
            if (m.out) { val bench = s.men.filter { it.team == m.team && it.out }.indexOf(m); m.x = .14f + bench * .12f; m.y = if (m.team == 0) L + .075f else -.075f; continue }
            if (i == s.raider) { m.x = .5f; m.y = MID - up(att) * .07f; continue }
            if (m.team == def) { val (x, y) = home(m, k++); m.x = x; m.y = y } else { m.x = .13f + (j % 6) * .148f; m.y = MID - up(att) * (.3f + (j % 2) * .05f); j++ } }
        s.phase = 0; s.wait = 1.1f; s.time = 0f; s.grip = 0f; s.dodge = 0f; s.tags = 0; s.bonus = false; s.deep = false; s.entered = false; s.bonusOn = onCourt(s, def) >= 6; s.steer = 0f; s.ai = 0f; s.idle = 0f; s.held = false; s.scored = -1
        s.steer2 = 0f
        s.active = if (att == 1 || s.two) s.men.indices.filter { s.men[it].team == def && !s.men[it].out }.minByOrNull { abs(s.men[it].x - .5f) + abs(s.men[it].y - (if (def == 0) L - .25f else .25f)) } ?: -1 else -1 }

    // ==================== WHAT YOU DO ====================

    /** Drag: on your raid it moves the raider; on defence it moves your ringed defender. */
    fun steer(s: KabaddiState, dx: Float, dy: Float, team: Int = 0) { if (team == 0) { s.tx = dx; s.ty = dy; s.steer = .15f } else { s.tx2 = dx; s.ty2 = dy; s.steer2 = .15f } }
    /** Tap on defence: your defenders near the raider dive to hold him. [team] 1 is Player 2 in a match for two. */
    private fun inRange(m: KabaddiMan, r: KabaddiMan, team: Int) =
        m.team == team && !m.out && m.lunge <= 0f && d(m, r) < .26f
    fun canTackle(s: KabaddiState, team: Int) = s.phase == 1 && s.turn != team && (s.two || team == 0) &&
        s.men.any { inRange(it, raider(s), team) }

    fun tackle(s: KabaddiState, team: Int = 0): Boolean { if (!canTackle(s, team)) return false; val r = raider(s); var any = false
        for (m in s.men) if (inRange(m, r, team)) { m.lunge = .45f; any = true }; if (any) { s.events += KabaddiEvent("dive", r.x, r.y); slip(s) }; return any }
    /** A strong computer raider sometimes twists out of a dive and sprints for home. */
    private fun slip(s: KabaddiState) { if (!s.two && s.grip < .6f && s.dice.nextFloat() < .55f * s.skill) { s.dodge = .5f; s.grip = 0f } }

    /** Tap on defence: a tap near one of your defenders makes them the one you move; anywhere else is a tackle. */
    fun tap(s: KabaddiState, x: Float, y: Float, team: Int = 0): Boolean { if (s.phase != 1 || s.turn == team || !s.two && team != 0) return false
        val near = s.men.indices.filter { s.men[it].team == team && !s.men[it].out }.minByOrNull { val m = s.men[it]; (m.x - x) * (m.x - x) + (m.y - y) * (m.y - y) } ?: return false
        val m = s.men[near]; if ((m.x - x) * (m.x - x) + (m.y - y) * (m.y - y) < .07f * .07f && near != s.active && d(m, raider(s)) > .2f) { s.active = near; s.events += KabaddiEvent("pick", m.x, m.y); return true }
        return tackle(s, team) }

    // ==================== A RAID ====================

    fun step(s: KabaddiState, dt: Float) { if (s.over) return
        if (s.phase != 1) { s.wait -= dt; if (s.wait > 0f) return; if (s.phase == 0) { s.phase = 1; s.events += KabaddiEvent("go", .5f, MID, s.turn) } else { endTurn(s); if (s.over) return }; return }
        val r = raider(s); val att = s.turn; val up = up(att); s.time += dt; if (s.steer > 0f) s.steer -= dt; if (s.steer2 > 0f) s.steer2 -= dt; val human = att == 0 || s.two
        // The raider: you steer yours; the computer runs theirs.
        val holders = s.men.filter { it.team != att && !it.out && d(it, r) < ME * 2.1f }
        if (s.dodge > 0f) s.dodge -= dt; val drag = if (s.dodge > 0f) 1.5f else 1f / (1f + holders.size * 1.4f); val pace = (if (human) .36f else .3f + .2f * s.skill) * drag
        if (human) { if (steering(s, att)) { s.idle = 0f; val ax = stickX(s, att); val ay = stickY(s, att); val l = sqrt(ax * ax + ay * ay); val k = if (l > 1f) 1f / l else 1f; want(r, ax * k * pace, ay * k * pace, dt) } else if (s.idle < IDLE) { s.idle += dt; want(r, 0f, 0f, dt) } else raiderBrain(s, r, pace, MATES, dt) }
        else raiderBrain(s, r, pace, s.skill, dt)
        r.x = (r.x + r.vx * dt).coerceIn(.03f, W - .03f); r.y = (r.y + r.vy * dt).coerceIn(.03f, L - .03f)
        val depth = (r.y - MID) * up; if (depth > .03f) s.entered = true; if (depth > BAULK) s.deep = true; if (s.bonusOn && !s.bonus && depth > BONUS) { s.bonus = true; s.events += KabaddiEvent("bonus", r.x, r.y, att) }
        // Defenders: keep the chain, and dive when the moment is right.
        for ((i, m) in s.men.withIndex()) { if (m.team == att || m.out) continue
            if (m.lunge > 0f) { m.lunge -= dt; val dx = r.x - m.x; val dy = r.y - m.y; val l = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f); val dash = if (m.team == 1 && !s.two) .55f + .3f * s.skill else .62f; m.vx = dx / l * dash; m.vy = dy / l * dash }
            else if ((att == 1 || s.two) && i == s.active && steering(s, 1 - att)) { val ax = stickX(s, 1 - att); val ay = stickY(s, 1 - att); val l = sqrt(ax * ax + ay * ay); val k = if (l > 1f) 1f / l else 1f; want(m, ax * k * .34f, ay * k * .34f, dt) }
            else defend(s, i, m, r, dt)
            m.x = (m.x + m.vx * dt).coerceIn(.03f, W - .03f); m.y = (m.y + m.vy * dt).coerceIn(.03f, L - .03f); if ((m.y - MID) * up < .02f) m.y = MID + up * .02f
            if (!m.touched && d(m, r) < ME * 2f && !m.hold) { m.touched = true; s.tags++; s.events += KabaddiEvent("tag", m.x, m.y, att); if (att == 0 && !s.two && s.dice.nextFloat() < .1f + .55f * s.skill) { m.lunge = .3f + .25f * s.skill; s.events += KabaddiEvent("dive", m.x, m.y) } } }
        if (att == 0) s.ai -= dt else if (s.ai > 0f) s.ai -= dt
        // The computer defends against you: dive when you are deep, turning home, or beside two of them.
        if (att == 0 && !s.two && s.ai <= 0f) { s.ai = .2f; val near = s.men.filter { it.team == 1 && !it.out && d(it, r) < .2f }; val homeward = r.vy * up < -.05f; val chance = (if (near.size >= 2) .45f else .12f) + (if (homeward && s.tags > 0) .25f else 0f) + (if (depth > BAULK + .08f) .2f else 0f)
            if (near.isNotEmpty() && s.dice.nextFloat() < chance * (.3f + 1.9f * s.skill)) { for (m in near) if (s.dice.nextFloat() < .55f + .4f * s.skill) m.lunge = .3f + .3f * s.skill; s.events += KabaddiEvent("dive", r.x, r.y) } }
        // Your team defends: your teammates dive on their own only a little, the timing is yours.
        if ((att == 1 || s.two) && s.ai <= 0f) { s.ai = .25f; val near = s.men.filter { it.team == 1 - att && !it.out && d(it, r) < .12f }; if (near.size >= 3 && s.dice.nextFloat() < .12f) { for (m in near) m.lunge = .35f; s.events += KabaddiEvent("dive", r.x, r.y); slip(s) } }
        // Held, home, or out of time.
        val k = s.men.count { it.team != att && !it.out && d(it, r) < ME * 2.1f }; val firm = if (s.two) 1f else if (att == 0) .8f + 1.1f * s.skill else 1.1f - .6f * s.skill; s.grip = (s.grip + dt * when { s.dodge > 0f -> -1.6f; k >= 2 -> 2.6f * firm; k == 1 -> .55f * firm; else -> -1.6f }).coerceIn(0f, 1f)
        // A hold lasts only while the defender is in contact. A dodge breaks every grip.
        for (m in s.men) m.hold = s.dodge <= 0f && m.team != att && !m.out && d(m, r) < ME * 2.1f
        if (s.grip >= 1f) { result(s, false); return }
        if ((r.y - MID) * up < -.01f && s.entered) { result(s, true); return }
        if (s.time >= RAID) { s.events += KabaddiEvent("time", r.x, r.y); result(s, false) } }
    private fun want(m: KabaddiMan, vx: Float, vy: Float, dt: Float) { val k = 1f - exp(-dt * 10f); m.vx += (vx - m.vx) * k; m.vy += (vy - m.vy) * k }

    private fun raiderBrain(s: KabaddiState, r: KabaddiMan, pace: Float, sk: Float, dt: Float) { val up = up(r.team); val depth = (r.y - MID) * up; val left = RAID - s.time
        val foes = s.men.filter { it.team != r.team && !it.out }; val near = foes.minByOrNull { d(it, r) }
        val goHome = s.dodge > 0f || s.tags >= 1 + (if (sk > .6f) 1 else 0) || left < 3.5f + (1f - sk) * 2f || s.grip > .2f || (near != null && foes.count { d(it, r) < .16f } >= 3)
        var gx: Float; var gy: Float
        if (goHome) { val lane = foes.filter { abs(it.y - r.y) < .25f }; val safeX = (if (lane.isEmpty()) r.x else { val avg = lane.map { it.x }.average().toFloat(); if (avg > .5f) .2f else .8f }); gx = r.x + (safeX - r.x) * .3f; gy = MID - up * .08f }
        else { val target = foes.filter { it.lunge <= 0f }.minByOrNull { abs(it.x - r.x) + abs((it.y - MID) * up - (BAULK + .05f)) * 1.5f }
            if (target == null) { gx = .5f; gy = MID + up * (BONUS + .02f) } else { val side = if (target.x < .5f) 1f else -1f; gx = target.x + side * ME * 1.2f; gy = target.y - up * ME * 1.5f
                if (s.bonusOn && !s.bonus && sk > .45f && depth < BONUS) { gx = r.x; gy = MID + up * (BONUS + .03f) } } }
        // Keep away from a diving defender.
        for (f in foes) if (f.lunge > 0f && f.lunge < .42f - (1f - sk) * .3f && d(f, r) < .2f) { gx = r.x + (r.x - f.x) * 2f; gy = r.y - up * .1f }
        val dx = gx - r.x; val dy = gy - r.y; val l = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f); want(r, dx / l * pace, dy / l * pace, dt) }

    private fun defend(s: KabaddiState, i: Int, m: KabaddiMan, r: KabaddiMan, dt: Float) { val up = up(r.team); var idx = 0
        for (j in 0 until i) if (s.men[j].team == m.team && !s.men[j].out && j != s.raider) idx++
        val (hx, hy) = home(m, idx)
        val sk = if (m.team == 0 || s.two) MATES else s.skill; val depth = (r.y - MID) * up
        // The chain slides with the raider, closes the gap behind him and keeps an arm's length in front.
        var gx = hx + (r.x - .5f) * (.35f + .25f * sk); var gy = hy + (if (depth > BAULK) (r.y - hy) * .25f else 0f)
        val dd = d(m, r).coerceAtLeast(.001f); if (dd < .14f && m.team != r.team) { gx = m.x + (m.x - r.x) / dd * .05f * (1f - sk); gy = m.y + (m.y - r.y) / dd * .05f * (1f - sk) }
        if (s.tags > 0 && depth > .05f) { val cut = MID + up * .06f; if (abs(m.y - cut) > .05f && idx % 2 == 0) { gy = m.y + (cut - m.y) * .4f * sk } }
        val dx = gx - m.x; val dy = gy - m.y; val l = sqrt(dx * dx + dy * dy); val v = (.24f + .08f * sk) * minOf(1f, l / .04f); if (l > .003f) want(m, dx / l * v, dy / l * v, dt) else want(m, 0f, 0f, dt) }

    /** The raid is over: [home] true when the raider got back. Points, outs and revivals. */
    private fun result(s: KabaddiState, home: Boolean) { val att = s.turn; val def = 1 - att; val r = raider(s); val defendersBefore = onCourt(s, def)
        var pts: Int; var to: Int
        if (home) { val tagged = s.men.filter { it.team == def && it.touched && !it.out }; for (m in tagged) m.out = true; pts = tagged.size + (if (s.bonus) 1 else 0); to = att
            s.said = when { tagged.isEmpty() && s.bonus -> "Bonus point"; tagged.isEmpty() -> "Empty raid"; tagged.size >= 3 -> "Super raid! +$pts"; else -> "+$pts" }; revive(s, att, tagged.size) }
        else { r.out = true; val sup = defendersBefore <= 3; pts = if (sup) 2 else 1; if (s.bonus) { if (att == 0) s.us++ else s.them++ }; to = def; s.said = if (s.time >= RAID) "Out of time" else if (sup) "Super tackle! +2" else "Tackled! +1"; revive(s, def, 1) }
        if (to == 0) s.us += pts else s.them += pts
        // All out: two more points and everybody back.
        for (t in 0..1) if (onCourt(s, t) == 0) { if (t == 1) s.us += 2 else s.them += 2; for (m in s.men) if (m.team == t) m.out = false; s.said += " · All out!"; s.events += KabaddiEvent("allout", .5f, MID, t) }
        s.held = !home; s.scored = if (pts == 0) -1 else to
        s.events += KabaddiEvent(if (home) "home" else "caught", r.x, r.y, s.scored); s.phase = 2; s.wait = 1.8f; s.done++ }
    private fun revive(s: KabaddiState, team: Int, n: Int) { repeat(n) { s.men.firstOrNull { it.team == team && it.out && s.men.indexOf(it) != s.raider }?.out = false } }
    private fun endTurn(s: KabaddiState) { if (s.done >= s.raids * 2 + s.extra * 2 && s.done % 2 == 0) { if (s.us == s.them && s.extra < 3) { s.extra++; s.events += KabaddiEvent("extra", .5f, MID) } else { s.over = true; s.events += KabaddiEvent("end", .5f, MID, if (s.us > s.them) 0 else if (s.us < s.them) 1 else 2); return } }
        s.turn = 1 - s.turn; next(s) }
    fun won(s: KabaddiState) = s.over && s.us > s.them
    fun stars(s: KabaddiState) = if (s.us - s.them >= 8) 3 else if (s.us - s.them >= 4) 2 else 1
    fun raidsLeft(s: KabaddiState) = (s.raids * 2 + s.extra * 2 - s.done).coerceAtLeast(0)
    fun nextMatch(s: KabaddiState): KabaddiState { val n = s.wins + 1; return KabaddiState(s.level, true, s.seed + n * 13, minOf(1f, .15f + n * .05f), 5, wins = n).also { setup(it) } }
    fun copy(s: KabaddiState) = s.copy(men = s.men.map { it.copy() }.toMutableList())
}
