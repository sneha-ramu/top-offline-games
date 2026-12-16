package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One kite and the roof it is flown from. [falling] kites have been cut and drift down; [duel] counts how long its string has crossed yours. */
@Serializable data class KiteFlyer(val id: Int, val ax: Float, val ay: Float, var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f, val look: Int = 0, var sharp: Float = 1f, var taut: Float = 0f,
    var tx: Float = .5f, var ty: Float = .5f, var think: Float = 0f, var attack: Boolean = false, var falling: Boolean = false, var spin: Float = 0f, var duel: Float = 0f, var len: Float = 1.3f, var rise: Float = 1f)

/**
 * A kite fight over the old city's roofs. The sky is [Kite.W] wide and [Kite.H] tall, y downwards; your roof is at the bottom in the middle.
 * Cut the rivals' strings by crossing them while yours is pulled tight, and catch the kites that drift down.
 */
@Serializable data class KiteState(
    val level: Int, val endless: Boolean, val seed: Int, var goal: Int, var me: KiteFlyer, var rivals: MutableList<KiteFlyer> = mutableListOf(), var drift: MutableList<KiteFlyer> = mutableListOf(),
    var spares: Int = 3, var cuts: Int = 0, var caught: Int = 0, var lost: Int = 0, var time: Float = 0f, var wind: Float = .08f, var gust: Float = 0f, var gustWait: Float = 8f, var launch: Float = 2.5f,
    var holding: Boolean = false, var safe: Float = 3f, var px: Float = .5f, var py: Float = .6f, var relaunch: Float = 0f, var ids: Int = 1, var over: Boolean = false, var heat: Int = 0,
    /**
     * Two people on one screen ([two]): Player 1 flies [me] from the left roof, Player 2 flies [foe] from the right one with its own [holding2], [px2], [py2],
     * [relaunch2], [safe2], [spares2], [cuts2] and [lost2]. [p1] and [p2] count the fights each has won.
     */
    var two: Boolean = false, var foe: KiteFlyer? = null, var holding2: Boolean = false, var px2: Float = .5f, var py2: Float = .6f, var relaunch2: Float = 0f, var safe2: Float = 3f,
    var spares2: Int = 2, var cuts2: Int = 0, var lost2: Int = 0, var p1: Int = 0, var p2: Int = 0
) { @Transient val events = ArrayList<KiteEvent>(); @Transient var dice = Random(seed * 13 + level) }
class KiteEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

object Kite {
    const val W = 1f; const val H = 1.6f; const val ROOF = 1.32f; const val LOOKS = 8
    private val Roofs = listOf(.12f to 1.36f, .88f to 1.38f, .3f to 1.42f, .72f to 1.41f, .05f to 1.3f, .95f to 1.3f)

    /** Where the two players stand for a fight on one screen. */
    const val LEFT = .2f; const val RIGHT = .8f
    private fun duelKite(team: Int, id: Int) = (if (team == 0) LEFT else RIGHT).let { KiteFlyer(id, it, 1.47f, it, .9f, look = if (team == 0) 0 else 1, len = 1.3f, rise = 1f, tx = it, ty = .55f) }
    /** A fight for two on one screen: three kites each, the last kite flying wins. [from] carries over the fights each has won. */
    fun duel(seed: Int, from: KiteState? = null) = KiteState(1, false, seed, 0, duelKite(0, 0), spares = 2, wind = if (seed % 2 == 0) .06f else -.06f, two = true, foe = duelKite(1, 1), ids = 2, safe = 2f, safe2 = 2f, p1 = from?.p1 ?: 0, p2 = from?.p2 ?: 0)
    /** For two: the winner once it is over, 0 Player 1 or 1 Player 2. */
    fun duelWinner(s: KiteState) = if (!s.over) -1 else if (s.lost >= 3) 1 else 0
    fun foeFlying(s: KiteState) = s.foe?.let { !it.falling } == true && s.relaunch2 <= 0f
    fun hold2(s: KiteState, x: Float, y: Float) { s.holding2 = true; s.px2 = x.coerceIn(.03f, .97f); s.py2 = y.coerceIn(.06f, ROOF - .12f) }
    fun release2(s: KiteState) { s.holding2 = false }
    fun new(level: Int, seed: Int, endless: Boolean) = KiteState(level, endless, seed, if (endless) 0 else minOf(2 + (level + 1) / 2, 10), myKite(0), wind = if ((seed + level) % 2 == 0) .07f else -.07f)
    private fun myKite(id: Int) = KiteFlyer(id, .5f, 1.47f, .5f, .9f, look = 0, len = 1.25f, rise = 1f, tx = .5f, ty = .55f)
    /** How strong the rivals' string is: early ones are gentle, later ones match yours. */
    fun skill(s: KiteState) = if (s.endless) minOf(1.2f, .5f + s.heat * .05f) else minOf(1f, .5f + minOf(s.level - 1, 15) * .016f + maxOf(0, s.level - 16) * .008f)
    fun most(s: KiteState) = if (s.endless) minOf(4, 1 + s.heat / 3) else if (s.level > 30) 4 else minOf(3, 1 + (s.level + 2) / 7)
    fun flying(s: KiteState) = !s.me.falling && s.relaunch <= 0f

    // ==================== WHAT YOU DO ====================

    /** Finger down or moving at [x], [y] in sky units: your kite climbs towards it and you pull the string tight. */
    fun hold(s: KiteState, x: Float, y: Float) { s.holding = true; s.px = x.coerceIn(.03f, .97f); s.py = y.coerceIn(.06f, ROOF - .12f) }
    fun release(s: KiteState) { s.holding = false }
    /** A tap on a drifting cut kite catches it. */
    fun catch(s: KiteState, x: Float, y: Float): Boolean { val k = s.drift.firstOrNull { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) < .085f * .085f && it.y < ROOF } ?: return false
        s.drift.remove(k); s.caught++; s.events += KiteEvent("caught", k.x, k.y, k.look); return true }

    // ==================== THE SKY ====================

    fun step(s: KiteState, dt: Float) { if (s.over) return; val r = s.dice; s.time += dt
        // Wind: a steady breeze that turns now and then, and gusts.
        s.gustWait -= dt; if (s.gustWait <= 0f) { s.gustWait = 7f + r.nextFloat() * 6f; s.gust = (if (r.nextBoolean()) 1f else -1f) * (.18f + r.nextFloat() * .14f); s.events += KiteEvent("gust", .5f, .5f, if (s.gust > 0) 1 else -1); if (r.nextFloat() < .3f) s.wind = -s.wind }
        s.gust *= (1f - dt * .8f); val wind = s.wind + s.gust
        if (s.two) { duelSky(s, wind, dt); driftOn(s, wind, dt); return }
        // You.
        val me = s.me; if (s.relaunch > 0f) { s.relaunch -= dt; if (s.relaunch <= 0f) { s.me = myKite(s.ids++); s.safe = 3f; s.events += KiteEvent("launch", .5f, 1.4f, 0) } }
        else fly(me, if (s.holding) s.px else me.x + wind * .6f, if (s.holding) s.py else me.y + .25f, s.holding, wind, dt)
        // Rivals come up from the other roofs, one at a time.
        s.launch -= dt; val live = s.rivals.count { !it.falling }; if (s.launch <= 0f && live < most(s) && (s.endless || s.cuts + live < s.goal + 2)) { s.launch = maxOf(2.2f, 5.5f - s.level * .12f); val roof = Roofs.filter { (ax, _) -> s.rivals.none { abs(it.ax - ax) < .05f } }.randomOrNull(r) ?: Roofs.random(r)
            s.rivals += KiteFlyer(s.ids++, roof.first, roof.second, roof.first, roof.second - .05f, look = 1 + r.nextInt(LOOKS - 1), sharp = skill(s) * (.9f + r.nextFloat() * .2f), len = 1.05f + r.nextFloat() * .25f, rise = 0f, think = 1.5f); s.events += KiteEvent("rival", roof.first, roof.second) }
        for (k in s.rivals) { brain(s, k, dt); fly(k, k.tx, k.ty, true, wind, dt) }
        // Crossed strings: the tighter, sharper string saws through the other. A new kite has a few calm seconds first.
        if (s.safe > 0f) s.safe -= dt
        if (flying(s) && me.rise >= 1f && s.safe <= 0f) for (k in s.rivals) { if (k.rise < 1f) continue; val p = cross(me, k)
            if (p == null) { k.duel = maxOf(0f, k.duel - dt * 1.5f); continue }
            if (k.duel == 0f) s.events += KiteEvent("cross", p.first, p.second); k.duel += dt; if (r.nextFloat() < dt * 12f) s.events += KiteEvent("saw", p.first, p.second)
            if (k.duel >= .6f) { val mine = power(me, 1f) * (.9f + r.nextFloat() * .2f); val theirs = power(k, k.sharp) * (.9f + r.nextFloat() * .2f)
                if (mine >= theirs) { cut(s, k); s.cuts++; if (s.endless && s.cuts % 4 == 0) s.heat++; s.events += KiteEvent("cut", p.first, p.second, k.look); if (s.endless && s.cuts % 8 == 0) { s.spares++; s.events += KiteEvent("spare", .5f, 1.4f) } }
                else { cut(s, me); s.lost++; s.events += KiteEvent("lost", p.first, p.second); if (s.spares > 0) { s.spares--; s.relaunch = 2.2f } else s.over = true }
                k.duel = 0f; break } }
        s.rivals.removeAll { it.falling }
        driftOn(s, wind, dt)
        if (!s.endless && s.cuts >= s.goal && !s.over) { s.over = true; s.events += KiteEvent("won", me.x, me.y) }
    }

    /** Cut kites drift away on the wind, fluttering down over the roofs. */
    private fun driftOn(s: KiteState, wind: Float, dt: Float) {
        for (k in s.drift) { k.x += (wind * .9f + sin(s.time * 2f + k.id) * .06f) * dt; k.y += (.07f + .03f * sin(s.time * 3f + k.id)) * dt; k.spin += dt * (1.5f + sin(s.time + k.id)) }
        s.drift.removeAll { it.y > H + .1f || it.x < -.15f || it.x > W + .15f } }

    /** Two kites, two players: the same strings and the same rule, the tighter string cuts. */
    private fun duelSky(s: KiteState, wind: Float, dt: Float) { val r = s.dice
        if (s.relaunch > 0f) { s.relaunch -= dt; if (s.relaunch <= 0f) { s.me = duelKite(0, s.ids++); s.safe = 3f; s.events += KiteEvent("launch", LEFT, 1.4f, 0) } }
        else fly(s.me, if (s.holding) s.px else s.me.x + wind * .6f, if (s.holding) s.py else s.me.y + .25f, s.holding, wind, dt)
        val foe = s.foe ?: duelKite(1, s.ids++).also { s.foe = it }
        if (s.relaunch2 > 0f) { s.relaunch2 -= dt; if (s.relaunch2 <= 0f) { s.foe = duelKite(1, s.ids++); s.safe2 = 3f; s.events += KiteEvent("launch", RIGHT, 1.4f, 1) } }
        else fly(foe, if (s.holding2) s.px2 else foe.x + wind * .6f, if (s.holding2) s.py2 else foe.y + .25f, s.holding2, wind, dt)
        if (s.safe > 0f) s.safe -= dt; if (s.safe2 > 0f) s.safe2 -= dt
        val a = s.me; val b = s.foe ?: return
        if (!flying(s) || !foeFlying(s) || s.safe > 0f || s.safe2 > 0f) { b.duel = 0f; return }
        val p = cross(a, b); if (p == null) { b.duel = maxOf(0f, b.duel - dt * 1.5f); return }
        if (b.duel == 0f) s.events += KiteEvent("cross", p.first, p.second); b.duel += dt; if (r.nextFloat() < dt * 12f) s.events += KiteEvent("saw", p.first, p.second)
        if (b.duel < .6f) return
        val one = power(a, 1f) * (.9f + r.nextFloat() * .2f); val other = power(b, 1f) * (.9f + r.nextFloat() * .2f); b.duel = 0f
        if (one >= other) { cut(s, b); s.cuts++; s.lost2++; s.events += KiteEvent("duelcut", p.first, p.second, 1); if (s.spares2 > 0) { s.spares2--; s.relaunch2 = 2.2f } else { s.over = true; s.p1++ } }
        else { cut(s, a); s.cuts2++; s.lost++; s.events += KiteEvent("duelcut", p.first, p.second, 0); if (s.spares > 0) { s.spares--; s.relaunch = 2.2f } else { s.over = true; s.p2++ } } }

    private fun fly(k: KiteFlyer, tx: Float, ty: Float, pull: Boolean, wind: Float, dt: Float) {
        if (k.rise < 1f) { k.rise = minOf(1f, k.rise + dt * .7f) }
        val ax = (tx - k.x) * (if (pull) 7f else 1.2f) - k.vx * 3.2f + wind * 2.2f; val ay = (ty - k.y) * (if (pull) 7f else 1.2f) - k.vy * 3.2f + (if (pull) 0f else .18f)
        k.vx += ax * dt; k.vy += ay * dt; val sp = sqrt(k.vx * k.vx + k.vy * k.vy); if (sp > 1.1f) { k.vx *= 1.1f / sp; k.vy *= 1.1f / sp }
        k.x += k.vx * dt; k.y += k.vy * dt
        // The string: never longer than what is let out.
        val dx = k.x - k.ax; val dy = k.y - k.ay; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f); val most = k.len * (.25f + .75f * k.rise)
        if (d > most) { k.x = k.ax + dx / d * most; k.y = k.ay + dy / d * most; val out = (k.vx * dx + k.vy * dy) / d; if (out > 0f) { k.vx -= dx / d * out; k.vy -= dy / d * out } }
        k.x = k.x.coerceIn(.02f, .98f); k.y = k.y.coerceIn(.04f, ROOF - .06f)
        val stretch = ((d / most - .55f) / .45f).coerceIn(0f, 1f); k.taut += ((if (pull) .7f + .3f * stretch else .3f * stretch) + minOf(.3f, abs(wind) * .6f) * stretch - k.taut) * minOf(1f, dt * 5f); k.taut = k.taut.coerceIn(0f, 1f) }
    private fun power(k: KiteFlyer, sharp: Float) = sharp * (.35f + k.taut) * (1f + minOf(.5f, sqrt(k.vx * k.vx + k.vy * k.vy) * .5f))
    private fun cut(s: KiteState, k: KiteFlyer) { k.falling = true; k.spin = 0f; s.drift += k.copy(falling = true) }

    /** Where two strings cross, or null. A string is a straight line from roof to kite. */
    fun cross(a: KiteFlyer, b: KiteFlyer): Pair<Float, Float>? { val x1 = a.ax; val y1 = a.ay; val x2 = a.x; val y2 = a.y; val x3 = b.ax; val y3 = b.ay; val x4 = b.x; val y4 = b.y
        val den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4); if (abs(den) < 1e-6f) return null
        val t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / den; val u = -((x1 - x2) * (y1 - y3) - (y1 - y2) * (x1 - x3)) / den
        return if (t in .08f..1f && u in .08f..1f) (x1 + t * (x2 - x1)) to (y1 + t * (y2 - y1)) else null }

    /** A rival drifts about, and now and then swings across your string to fight. Better flyers attack sooner and pull harder. */
    private fun brain(s: KiteState, k: KiteFlyer, dt: Float) { val r = s.dice; val sk = skill(s); k.think -= dt; val me = s.me
        if (k.think <= 0f) { k.think = 2.2f + r.nextFloat() * 2.5f - sk; k.attack = flying(s) && s.safe <= 0f && r.nextFloat() < .2f + .4f * sk
            if (!k.attack) { k.tx = .1f + r.nextFloat() * .8f; k.ty = .15f + r.nextFloat() * .55f } }
        if (k.attack && flying(s)) { // Aim beyond your string, so ours cross on the way.
            val mx = (me.ax + me.x) / 2; val my = (me.ay + me.y) / 2; val side = if (k.ax < me.ax) 1f else -1f; k.tx = (mx + side * .35f).coerceIn(.05f, .95f); k.ty = (my - .25f).coerceIn(.08f, ROOF - .2f) } }

    fun won(s: KiteState) = !s.endless && s.over && s.cuts >= s.goal
    fun stars(s: KiteState) = when (s.lost) { 0 -> 3; 1 -> 2; else -> 1 }
    fun score(s: KiteState) = s.cuts * 100 + s.caught * 40
    fun angle(k: KiteFlyer) = atan2(k.x - k.ax, k.ay - k.y)
    fun copy(s: KiteState) = s.copy(me = s.me.copy(), foe = s.foe?.copy(), rivals = s.rivals.map { it.copy() }.toMutableList(), drift = s.drift.map { it.copy() }.toMutableList())
    @Suppress("unused") private fun unit(a: Float) = cos(a) to sin(a)
}
