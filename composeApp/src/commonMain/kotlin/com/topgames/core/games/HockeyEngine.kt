package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** A match of air hockey between two goals. The rally itself is not saved: after a break the puck lies still again. */
@Serializable
data class HockeyState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, /** Who gets the puck: 0 lower, 1 upper, -1 the middle. */ val serve: Int = -1, val goals: Int = 0, val won: Int = 0, val lost: Int = 0) {
    val winner get() = if (mine >= Hockey.GOALS) 0 else if (theirs >= Hockey.GOALS) 1 else -1
}

object Hockey {
    const val GOALS = 5
    const val W = 1f
    const val L = 1.70f
    const val PUCK = .047f
    const val MALLET = .078f
    const val GOAL = .40f
    const val ROUND = .16f
    const val DT = 1f / 240f
    const val FASTEST = 3.5f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 10f)
    fun goal(s: HockeyState, by: Int) = s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, serve = 1 - by, goals = s.goals + 1)
    fun next(s: HockeyState) = s.copy(mine = 0, theirs = 0, serve = -1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: HockeyState) = if (s.theirs == 0) 3 else if (s.theirs <= 2) 2 else 1
}

/** What a finger or the computer moves. It goes to ([tx], [ty]) as fast as [cap] lets it. */
class Mallet(var x: Float, var y: Float) { var tx = x; var ty = y; var vx = 0f; var vy = 0f; var cap = 16f; var px = x; var py = y }

enum class HockeyHit { MALLET, WALL, POST, GOAL }

/** The puck, the two mallets and everything they can touch. */
class HockeyTable {
    var x = .5f; var y = Hockey.L / 2; var vx = 0f; var vy = 0f; var px = x; var py = y; var turn = 0f; var live = true
    /** Which goal it went into: 0 the lower, 1 the upper. */
    var inGoal = -1
    val mallets = arrayOf(Mallet(.5f, Hockey.L - .22f), Mallet(.5f, .22f))
    val speed get() = hypot(vx, vy)
    private val r = Hockey.PUCK; private val m = Hockey.MALLET; private val left = (Hockey.W - Hockey.GOAL) / 2; private val right = left + Hockey.GOAL

    fun serve(to: Int) { x = .5f; y = when (to) { 0 -> Hockey.L * .64f; 1 -> Hockey.L * .36f; else -> Hockey.L / 2 }; px = x; py = y; vx = 0f; vy = 0f; live = true; inGoal = -1; giveWay() }

    /** Keeps a mallet on its own half and off the rails. */
    fun room(who: Int, qx: Float, qy: Float): Pair<Float, Float> {
        val cx = qx.coerceIn(m, Hockey.W - m); val cy = if (who == 0) qy.coerceIn(Hockey.L / 2 + m * .2f, Hockey.L - m) else qy.coerceIn(m, Hockey.L / 2 - m * .2f); val (a, b) = round(cx, cy, m); return a to b
    }
    /** Rounded corners: pulls a place of something [size] big back inside. */
    private fun round(qx: Float, qy: Float, size: Float): Pair<Float, Float> {
        val c = Hockey.ROUND; val ox = if (qx < c) c else if (qx > Hockey.W - c) Hockey.W - c else return qx to qy; val oy = if (qy < c) c else if (qy > Hockey.L - c) Hockey.L - c else return qx to qy
        val dx = qx - ox; val dy = qy - oy; val d = hypot(dx, dy); val most = c - size; return if (d <= most || d < 1e-6f) qx to qy else ox + dx / d * most to oy + dy / d * most
    }

    fun step(dt: Float, on: (HockeyHit, Float, Float, Float) -> Unit = { _, _, _, _ -> }) {
        px = x; py = y; var most = speed
        for ((i, a) in mallets.withIndex()) {
            a.px = a.x; a.py = a.y; val (gx, gy) = room(i, a.tx, a.ty); var dx = gx - a.x; var dy = gy - a.y; val d = hypot(dx, dy); val reach = a.cap * dt; if (d > reach) { dx *= reach / d; dy *= reach / d }; a.vx = dx / dt; a.vy = dy / dt; most = max(most, hypot(a.vx, a.vy))
        }
        // So small that nothing moves more than a fifth of the puck at once: nothing can jump through anything.
        val n = ceil(most * dt * 2 / (r * .4f)).toInt().coerceIn(1, 24); val h = dt / n
        repeat(n) {
            for (a in mallets) { a.x += a.vx * h; a.y += a.vy * h }
            if (live) { x += vx * h; y += vy * h; rails(on); for (a in mallets) push(a, on); giveWay() }
        }
        if (live) { val v = speed; val less = (.035f + .16f * v) * dt; if (v > less) { val k = (v - less) / v * if (v > Hockey.FASTEST) Hockey.FASTEST / v else 1f; vx *= k; vy *= k } else { vx = 0f; vy = 0f }; turn += (vx - vy) * dt * 6f
            if (y < -r * 1.2f || y > Hockey.L + r * 1.2f) { live = false; inGoal = if (y < 0) 1 else 0; on(HockeyHit.GOAL, x, y, v) } }
    }

    private fun bounce(nx: Float, ny: Float, keep: Float, what: HockeyHit, on: (HockeyHit, Float, Float, Float) -> Unit) { val into = -(vx * nx + vy * ny); if (into > 0f) { vx += (1 + keep) * into * nx; vy += (1 + keep) * into * ny; on(what, x - nx * r, y - ny * r, into) } }

    private fun rails(on: (HockeyHit, Float, Float, Float) -> Unit) {
        val mouth = x > left && x < right
        if (mouth && (y < r || y > Hockey.L - r)) {
            for (gx in listOf(left, right)) { val gy = if (y < Hockey.L / 2) 0f else Hockey.L; val dx = x - gx; val dy = y - gy; val d = hypot(dx, dy); if (d < r && d > 1e-6f) { x = gx + dx / d * r; y = gy + dy / d * r; bounce(dx / d, dy / d, .8f, HockeyHit.POST, on) } }
            if (y < 0f || y > Hockey.L) { if (x < left + r) { x = left + r; bounce(1f, 0f, .5f, HockeyHit.POST, on) }; if (x > right - r) { x = right - r; bounce(-1f, 0f, .5f, HockeyHit.POST, on) } }
            return
        }
        val c = Hockey.ROUND; val ox = if (x < c) c else if (x > Hockey.W - c) Hockey.W - c else -1f; val oy = if (y < c) c else if (y > Hockey.L - c) Hockey.L - c else -1f
        if (ox >= 0f && oy >= 0f) { val dx = x - ox; val dy = y - oy; val d = hypot(dx, dy); if (d > c - r) { x = ox + dx / d * (c - r); y = oy + dy / d * (c - r); bounce(-dx / d, -dy / d, .88f, HockeyHit.WALL, on) }; return }
        if (x < r) { x = r; bounce(1f, 0f, .90f, HockeyHit.WALL, on) }; if (x > Hockey.W - r) { x = Hockey.W - r; bounce(-1f, 0f, .90f, HockeyHit.WALL, on) }
        if (y < r) { y = r; bounce(0f, 1f, .90f, HockeyHit.WALL, on) }; if (y > Hockey.L - r) { y = Hockey.L - r; bounce(0f, -1f, .90f, HockeyHit.WALL, on) }
    }

    private fun push(a: Mallet, on: (HockeyHit, Float, Float, Float) -> Unit) {
        var dx = x - a.x; var dy = y - a.y; var d = hypot(dx, dy); val need = r + m; if (d >= need) return
        if (d < 1e-5f) { dx = 0f; dy = if (a === mallets[0]) -1f else 1f; d = 1f }
        val nx = dx / d; val ny = dy / d; x = a.x + nx * need; y = a.y + ny * need
        val into = -((vx - a.vx) * nx + (vy - a.vy) * ny); if (into > 0f) { vx += 1.82f * into * nx; vy += 1.82f * into * ny; val v = speed; if (v > Hockey.FASTEST) { vx *= Hockey.FASTEST / v; vy *= Hockey.FASTEST / v }; on(HockeyHit.MALLET, a.x + nx * m, a.y + ny * m, into) }
        // Squeezed against a rail the puck slips out to the side.
        rails { _, _, _, _ -> }; val ex = x - a.x; val ey = y - a.y; val e = hypot(ex, ey)
        if (e < need * .995f) { val sx = if (x < r * 1.3f || x > Hockey.W - r * 1.3f) 0f else if (ex >= 0f) 1f else -1f; val sy = if (sx != 0f) 0f else if (a === mallets[0]) -1f else 1f; val slip = need - e; x += sx * slip; y += sy * slip; vx += sx * .25f; vy += sy * .25f; rails { _, _, _, _ -> } }
        for (o in mallets) if (o !== a) { val ox = x - o.x; val oy = y - o.y; val l = hypot(ox, oy); if (l < need && l > 1e-5f) { x = o.x + ox / l * need; y = o.y + oy / l * need; rails { _, _, _, _ -> } } }
    }

    /** Held between two mallets, in a corner with no way out, or just put down: the mallets give way, never the puck. */
    private fun giveWay() {
        val need = r + m
        for ((i, a) in mallets.withIndex()) { val fx = x - a.x; val fy = y - a.y; val f = hypot(fx, fy); if (f < need) { if (f > 1e-5f) { a.x = x - fx / f * need; a.y = y - fy / f * need } else a.y = y + (if (i == 0) need else -need) } }
    }
}

/** The computer's hand. It sees the puck a moment late, guards its goal, and shoots when the puck is slow enough. */
class HockeyBot(private val who: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var wait = 0f; private var off = 0f; private var goalX = .5f; private var plan = 0; private var sx = .5f; private var sy = .5f; private var svx = 0f; private var svy = 0f; private var held = 0f
    private fun fold(v: Float): Float { val a = Hockey.PUCK; val b = 1f - Hockey.PUCK; val w = b - a; var q = (v - a) % (2 * w); if (q < 0) q += 2 * w; return a + if (q <= w) q else 2 * w - q }

    fun drive(t: HockeyTable, dt: Float) {
        val me = t.mallets[who]; fun own(y: Float) = if (who == 1) y else Hockey.L - y
        wait -= dt
        if (wait <= 0f) { // A fresh look at the table.
            wait = .20f - .155f * k; val turned = (if (who == 1) t.vy else -t.vy) * svy < 0f; sx = t.x; sy = own(t.y); svx = t.vx; svy = if (who == 1) t.vy else -t.vy
            if (turned || rng.nextFloat() < .04f) { off = (rng.nextFloat() - .5f) * (.34f * (1f - k) + .03f); goalX = .5f + (rng.nextFloat() - .5f) * Hockey.GOAL * (.35f + .45f * k); if (rng.nextFloat() < .15f + .25f * k) goalX = if (rng.nextBoolean()) -goalX else 2f - goalX }
        } else { sx = fold(sx + svx * dt); sy += svy * dt }
        val mx = me.x; val my = own(me.y); val guard = .20f + .05f * k; val v = hypot(svx, svy); val half = Hockey.L / 2; var gx: Float; var gy: Float; var cap = .75f + 1.75f * k
        val near = sy < half + .03f; held = if (near && v < .5f) held + dt else 0f
        if (!t.live) { gx = .5f; gy = guard }
        else if (near && sy < my - .03f && abs(svy) < 1.2f) { // It is behind the mallet: go round it, not into it.
            val s = if (mx >= sx) 1f else -1f; gx = sx + s * (Hockey.MALLET + Hockey.PUCK + .03f); gy = sy - .12f; if (abs(mx - sx) > Hockey.MALLET + Hockey.PUCK) gx = mx; if (sy < .16f) { gx = sx + s * .13f; gy = sy }
            if (held > 1.5f) { gx = sx; gy = sy }
        } else if (near && (svy > -.9f - .7f * k || sy < .34f) && (v < .75f + 1.5f * k || held > .6f)) { // Shoot.
            var ax = goalX - sx; var ay = Hockey.L - sy; val l = sqrt(ax * ax + ay * ay); ax /= l; ay /= l; val room = Hockey.MALLET + Hockey.PUCK; val bx = sx - ax * (room + .05f) + off * .35f; val by = sy - ay * (room + .05f); val ready = hypot(mx - bx, my - by) < .06f || plan == 2 && my < sy - .02f && abs(mx - sx) < .12f
            if (ready) { plan = 2; gx = sx + ax * .10f + off * .25f; gy = sy + ay * .10f; cap = 1.0f + 2.6f * k } else { plan = 1; gx = bx; gy = max(by, Hockey.MALLET) }
        } else if (svy < -.15f) { // It comes: stand where it will arrive.
            plan = 0; val time = ((sy - guard) / -svy).coerceIn(0f, 3f); gx = fold(sx + svx * time) + off; gy = guard; gx = gx.coerceIn(.5f - Hockey.GOAL * .62f, .5f + Hockey.GOAL * .62f) } else { plan = 0; gx = .5f + (sx - .5f) * .40f + off * .4f; gy = guard + .07f * k; cap *= .7f }
        me.cap = cap; me.tx = gx; me.ty = own(gy); if (held > 4f) { me.tx = sx; me.ty = own(sy); if (held > 6f) held = 0f }
    }
    companion object { fun mix(level: Int, header: Int) = min(1f, max(0f, Hockey.skill(level) + (header - 1) * .16f)) }
}
