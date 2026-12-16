package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Neon Pinball: a real little table. The ball rolls under a slope's pull and bounces off rails, posts, pop bumpers and
 * kicking slingshots; two flippers swing on their pivots and hit it with their own speed. A plunger launches each ball
 * up the shooter lane. A bank of drop targets lights the lock, the scoop then starts multiball; three top lanes raise
 * the bonus, the left orbit loops the ball over the top, and the ramp carries it up over the table and down to the left inlane. Lengths are in units: the table is [Pin.W] by [Pin.H], y
 * grows down the table.
 * A game is three balls. In a level the goal is a score: reach it and the level is done. If the three balls go first
 * the game hands out an extra ball, which only costs a star. Endless is plain pinball: three balls, extra balls for
 * big scores, play for the best.
 */
@Serializable data class PinBall(val x: Float, val y: Float, val vx: Float = 0f, val vy: Float = 0f, val hold: Float = 0f, val inside: Int = 0, val still: Float = 0f, val ramp: Int = 0)
@Serializable data class PinState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val table: Int = 0, val goal: Int = 0,
    val balls: List<PinBall> = emptyList(), val ball: Int = 1, val left: Int = 3, val score: Int = 0,
    val drops: Int = 0, val lanes: Int = 0, val mult: Int = 1, val banks: Int = 0, val lockLit: Boolean = false,
    val saver: Float = 0f, val armed: Boolean = true, val multi: Int = 0, val kickIn: Float = 0f, val dropReset: Float = 0f,
    val extra: Int = 0, val wait: Float = 0f, val nextExtra: Int = Pin.EXTRA_EVERY, val leftUp: Float = Pin.REST, val rightUp: Float = Pin.REST, val pull: Float = 0f, val time: Float = 0f, val earned: Int = 0, val ramps: Int = 0
) { val isUsable get() = level >= 1 && table in 0 until Pin.TABLES && left >= 0 && (balls.isNotEmpty() || wait > 0f || multi > 0) && balls.all { it.x.isFinite() && it.y.isFinite() } }

enum class PinEvent { FLIP, BUMP, SLING, DROP, BANK, LANE, LANES, ORBIT, SCOOP, KICK, MULTI, LAUNCH, SAVED, DRAIN, BONUS, EXTRA, LIFE, CLEAR, OVER, NUDGE, WALL, LOCK, NEW_BALL, RAMP, RAMP_OUT }
class PinHappening(val event: PinEvent, val x: Float = 0f, val y: Float = 0f, val tag: Int = 0, val count: Int = 0)

/** A rail: a thin wall from a to b. kind 0 wall, 1 slingshot face, 2 one-way gate (solid on the left of a->b), 3 drop target [tag]. */
class PinSeg(val ax: Float, val ay: Float, val bx: Float, val by: Float, val kind: Int = 0, val tag: Int = -1)
/** A round thing: kind 0 post, 1 pop bumper [tag]. */
class PinRound(val x: Float, val y: Float, val r: Float, val kind: Int = 0, val tag: Int = 0)
/** A spot the ball rolls over: kind 0 top lane [tag], 1 orbit, 2 scoop, 3 the ramp's mouth. */
class PinZone(val x: Float, val y: Float, val r: Float, val kind: Int, val tag: Int = 0)
class PinTable(val id: Int, val name: String, val segs: List<PinSeg>, val rounds: List<PinRound>, val zones: List<PinZone>, val targets: Int, val scoopOut: Pair<Float, Float>, val ramp: List<Pair<Float, Float>>) {
    val scoop get() = zones.first { it.kind == 2 }
    /** How long the ramp is, end to end, and so how long a ball takes to ride it. */
    val rampLength = ramp.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }.sum()
    val rampTime get() = rampLength / Pin.RAMP_SPEED
    /** Where a ball is along the ramp, [k] from 0 at the mouth to 1 at the exit. */
    fun rampAt(k: Float): Pair<Float, Float> {
        var left = k.coerceIn(0f, 1f) * rampLength
        for (i in 0 until ramp.size - 1) { val a = ramp[i]; val b = ramp[i + 1]; val l = hypot(b.first - a.first, b.second - a.second)
            if (left <= l || i == ramp.size - 2) { val f = if (l > 0f) (left / l).coerceIn(0f, 1f) else 0f; return (a.first + (b.first - a.first) * f) to (a.second + (b.second - a.second) * f) }
            left -= l }
        return ramp.last()
    }
}

object Pin {
    const val W = 10f; const val H = 18f; const val R = .28f; const val G = 15f; const val TABLES = 3
    const val LEN = 1.62f; const val FR = .17f; const val REST = .52f; const val UP = -.44f
    const val LX = 2.6f; const val RX = 6.65f; const val FY = 15.4f
    const val LANE_X = 9.325f; const val TIP_Y = 17.3f; const val SAVE = 8f; const val EXTRA_EVERY = 40_000; const val RAMP_SPEED = 12f
    val NAMES = listOf("Starlight", "Lagoon", "Ember")

    fun goal(level: Int) = if (level <= 20) 6_000 + (level - 1) * 3_000 else 63_000 + (level - 20) * 1_500
    fun stars(ball: Int, extra: Int) = if (extra > 0) 1 else if (ball <= 2) 3 else 2
    fun tableFor(level: Int, endless: Boolean, seed: Int) = if (endless) ((seed % TABLES) + TABLES) % TABLES else (level - 1) % TABLES
    fun new(level: Int, endless: Boolean, seed: Int, table: Int = tableFor(level, endless, seed)) =
        PinState(level, endless, seed, table, if (endless) 0 else goal(level), listOf(onPlunger()))
    fun onPlunger() = PinBall(LANE_X, TIP_Y - R - .01f)

    private val built = HashMap<Int, PinTable>()
    fun table(id: Int): PinTable = built.getOrPut(id) { build(id) }

    /** The rails every table shares: the dome, the sides, the shooter lane and its gate, the lower guides and slingshots. */
    private fun build(id: Int): PinTable {
        val s = ArrayList<PinSeg>(); val r = ArrayList<PinRound>(); val z = ArrayList<PinZone>()
        fun wall(vararg p: Float, kind: Int = 0) { for (i in 0 until p.size / 2 - 1) s += PinSeg(p[i * 2], p[i * 2 + 1], p[i * 2 + 2], p[i * 2 + 3], kind) }
        fun mirror(x: Float) = 9.25f - x
        // The dome over the top.
        val n = 24; for (i in 0 until n) { val a0 = PI.toFloat() * (1f + i / n.toFloat()); val a1 = PI.toFloat() * (1f + (i + 1) / n.toFloat()); s += PinSeg(5f + 4.7f * cos(a0), 5f + 4.7f * sin(a0), 5f + 4.7f * cos(a1), 5f + 4.7f * sin(a1)) }
        wall(.3f, 5f, .3f, 18.8f); wall(9.7f, 5f, 9.7f, 18.8f); wall(8.95f, 6.6f, 8.95f, 18.8f)
        s += PinSeg(9.7f, 5.85f, 8.95f, 6.6f, 2)                                  // one-way gate over the shooter lane
        wall(1.0f, 11.9f, 1.0f, 14.2f, 2.4f, 15.2f); wall(mirror(1.0f), 11.9f, mirror(1.0f), 14.2f, mirror(2.4f), 15.2f)
        // Slingshots: the long face kicks.
        s += PinSeg(1.65f, 12.4f, 2.35f, 14.35f, 1); wall(1.65f, 12.4f, 1.65f, 13.7f, 2.35f, 14.35f)
        s += PinSeg(mirror(2.35f), 14.35f, mirror(1.65f), 12.4f, 1); wall(mirror(1.65f), 12.4f, mirror(1.65f), 13.7f, mirror(2.35f), 14.35f)
        // Top lanes and the left orbit.
        for (x in listOf(3.0f, 4.2f, 5.4f, 6.6f)) { wall(x, 1.65f, x, 2.6f); r += PinRound(x, 1.65f, .08f) }
        for (i in 0..2) z += PinZone(3.6f + i * 1.2f, 2.15f, .3f, 0, i)
        wall(1.25f, 4.1f, 1.25f, 6.5f); z += PinZone(.78f, 5.3f, .3f, 1)
        // The ramp: in at a mouth on the right, up and over the top of the table, down the left side to the left inlane.
        val over = listOf(6.4f to 3.35f, 4.6f to 3.15f, 2.8f to 3.35f, 2.0f to 4.0f, 1.66f to 6.5f, 1.62f to 9.5f, 1.45f to 11.0f, 1.33f to 11.7f)
        val rp = if (id == 1) listOf(6.75f to 9.0f, 7.1f to 6.6f, 7.15f to 4.4f) + over else listOf(7.3f to 8.8f, 7.0f to 6.6f, 6.9f to 4.2f) + over
        z += PinZone(rp[0].first, rp[0].second, .4f, 3)
        when (id) {
            0 -> { for ((i, p) in listOf(3.3f to 5.4f, 5.9f to 5.4f, 4.6f to 7.2f).withIndex()) r += PinRound(p.first, p.second, .52f, 1, i)
                for (i in 0..3) s += PinSeg(.3f + i * .25f, 7.2f + i * .675f, .3f + (i + 1) * .25f, 7.2f + (i + 1) * .675f, 3, i)
                z += PinZone(7.75f, 4.7f, .36f, 2); return PinTable(id, NAMES[id], s, r, z, 4, -.45f to .9f, rp) }
            1 -> { for ((i, p) in listOf(2.9f to 5.0f, 4.6f to 4.2f, 6.3f to 5.0f, 4.6f to 6.4f).withIndex()) r += PinRound(p.first, p.second, .5f, 1, i)
                for (i in 0..3) s += PinSeg(8.95f - i * .25f, 7.2f + i * .675f, 8.95f - (i + 1) * .25f, 7.2f + (i + 1) * .675f, 3, i)
                z += PinZone(2.15f, 7.6f, .36f, 2); return PinTable(id, NAMES[id], s, r, z, 4, .45f to .9f, rp) }
            else -> { for ((i, p) in listOf(3.0f to 5.0f, 6.2f to 5.0f, 4.6f to 4.0f).withIndex()) r += PinRound(p.first, p.second, .52f, 1, i)
                val pts = listOf(3.4f to 9.5f, 4.0f to 9.25f, 4.625f to 9.0f, 5.25f to 9.25f, 5.85f to 9.5f)
                for (i in 0..3) s += PinSeg(pts[i].first, pts[i].second, pts[i + 1].first, pts[i + 1].second, 3, i)
                z += PinZone(7.75f, 4.7f, .36f, 2); return PinTable(id, NAMES[id], s, r, z, 4, -.45f to .9f, rp) }
        }
    }

    /** Where the end of a flipper is: [side] 0 left, 1 right; [up] is its swing, from [UP] (raised) to [REST]. */
    fun flipperTip(side: Int, up: Float): Pair<Float, Float> = if (side == 0) (LX + LEN * cos(up)) to (FY + LEN * sin(up)) else (RX - LEN * cos(up)) to (FY + LEN * sin(up))
}

private class PinMover(var x: Float, var y: Float, var vx: Float, var vy: Float, var hold: Float, var inside: Int, var still: Float) {
    /** Where the ball has been lately, on average: a ball that jiggles in one spot stays close to it. */
    var ax = x; var ay = y
    /** 1 while the ball rides the ramp (its [hold] counts down the ride), 0 otherwise. */
    var ramp = 0
    fun freeze() = PinBall(x, y, vx, vy, hold, inside, still, ramp)
}

class PinRun(start: PinState) {
    val level = start.level; val endless = start.endless; val seed = start.seed
    val table = Pin.table(start.table)
    var goal = start.goal; private set
    private val movers = ArrayList(start.balls.map { b -> PinMover(b.x, b.y, b.vx, b.vy, b.hold, b.inside, b.still).also { it.ramp = b.ramp } })
    var ball = start.ball; private set
    var left = start.left; private set
    var score = start.score; private set
    var drops = start.drops; private set
    var lanes = start.lanes; private set
    var mult = start.mult; private set
    var banks = start.banks; private set
    var lockLit = start.lockLit; private set
    var saver = start.saver; private set
    private var armed = start.armed
    var multi = start.multi; private set
    private var kickIn = start.kickIn
    private var dropReset = start.dropReset
    var extra = start.extra; private set
    var wait = start.wait; private set
    private var nextExtra = start.nextExtra
    /** Each flipper's swing angle, and how it was a step ago for drawing in between. */
    var leftUp = start.leftUp; private set
    var rightUp = start.rightUp; private set
    var pull = start.pull; private set
    var time = start.time; private set
    /** Points scored with this ball, a tenth of which comes back as the end-of-ball bonus. */
    private var earned = start.earned
    /** Ramps made this game; every third is a super ramp. */
    var ramps = start.ramps; private set
    var holdLeft = false; var holdRight = false; var pulling = false
    val events = ArrayList<PinHappening>()
    var done = false; private set
    var over = false; private set
    private val rng = Random(seed * 31 + (time * 100).toInt() + score)
    /** Positions of every ball a step ago and now, for drawing in between. */
    var was: List<PinBall> = start.balls; private set
    val balls: List<PinBall> get() = movers.map { it.freeze() }
    val onPlunger get() = movers.any { it.x > 8.95f && it.y > Pin.TIP_Y - 1.2f }
    val multiball get() = movers.size + multi > 1

    fun step(dt: Float) {
        if (done || over) return
        was = balls; time += dt
        saver = max(0f, saver - dt)
        if (wait > 0f) { wait -= dt; if (wait <= 0f) { wait = 0f; movers += PinMover(Pin.LANE_X, Pin.TIP_Y - Pin.R - .01f, 0f, 0f, 0f, 0, 0f); armed = true; events += PinHappening(PinEvent.NEW_BALL, count = ball) } }
        if (dropReset > 0f) { dropReset -= dt; if (dropReset <= 0f) drops = 0 }
        if (multi > 0) { kickIn -= dt; if (kickIn <= 0f) { kickIn = .9f; multi--; val sc = table.scoop; movers += PinMover(sc.x, sc.y, table.scoopOut.first * 8f, table.scoopOut.second * 8f, -.5f, 0, 0f); events += PinHappening(PinEvent.KICK, sc.x, sc.y) } }
        // The plunger: pulled down while held, and it throws a ball resting on it when let go.
        if (pulling) pull = min(1f, pull + dt * 1.3f)
        else if (pull > 0f) { val p = pull; pull = 0f
            // The tip springs back up at once, so a ball resting on it comes up with it rather than being left below.
            for (m in movers) if (m.x > 8.95f && m.y > Pin.TIP_Y - 1.4f) { m.y = min(m.y, Pin.TIP_Y - Pin.R - .01f); if (p > .02f) { m.vy = -(12.5f + 15f * p); m.vx = 0f; events += PinHappening(PinEvent.LAUNCH, m.x, m.y, count = (p * 100).toInt()) } } }
        val subs = 4; val h = dt / subs
        for (k in 0 until subs) {
            val l0 = leftUp; val r0 = rightUp
            leftUp = swing(leftUp, holdLeft, h); rightUp = swing(rightUp, holdRight, h)
            val wl = (leftUp - l0) / h; val wr = -(rightUp - r0) / h
            for (m in movers) move(m, h, wl, wr)
            for (i in movers.indices) for (j in i + 1 until movers.size) bump(movers[i], movers[j])
        }
        // Drained balls.
        val gone = movers.filter { it.y > Pin.H + .6f || it.x < -1f || it.x > Pin.W + 1f || it.y < -2f }
        if (gone.isNotEmpty()) { movers.removeAll(gone); for (g in gone) { events += PinHappening(PinEvent.DRAIN, g.x.coerceIn(0f, Pin.W), Pin.H)
            // In multiball the saver sends a lost ball back out of the scoop.
            if (saver > 0f && movers.size + multi > 0) { multi++; kickIn = min(kickIn, .6f); events += PinHappening(PinEvent.SAVED) } } }
        if (movers.isEmpty() && multi == 0 && wait <= 0f) ballOver()
        if (!endless && !done && score >= goal) { done = true; events += PinHappening(PinEvent.CLEAR, count = score) }
    }

    private fun swing(a: Float, up: Boolean, h: Float) = if (up) max(Pin.UP, a - 24f * h) else min(Pin.REST, a + 13f * h)

    fun press(side: Int, down: Boolean) {
        if (side == 0) { if (down && !holdLeft) { lanes = ((lanes shl 1) or (lanes shr 2)) and 7; events += PinHappening(PinEvent.FLIP, tag = 0) }; holdLeft = down }
        else { if (down && !holdRight) { lanes = ((lanes shr 1) or ((lanes and 1) shl 2)) and 7; events += PinHappening(PinEvent.FLIP, tag = 1) }; holdRight = down }
    }

    private fun move(m: PinMover, h: Float, wl: Float, wr: Float) {
        if (m.hold > 0f) { m.hold -= h; if (m.hold <= 0f) release(m); return }
        if (m.hold < 0f) m.hold = min(0f, m.hold + h)
        m.vy += Pin.G * h
        val sp = hypot(m.vx, m.vy); if (sp > 32f) { m.vx *= 32f / sp; m.vy *= 32f / sp }
        m.x += m.vx * h; m.y += m.vy * h
        // Rails.
        for (s in table.segs) {
            if (s.kind == 3 && (drops shr s.tag) and 1 == 1) { hitSeg(m, s, .3f); continue }
            val hit = hitSeg(m, s, if (s.kind == 1) .6f else .45f); if (hit <= 0f) continue
            when (s.kind) {
                1 -> if (hit > 2f) { val nx = s.ay - s.by; val ny = s.bx - s.ax; val l = hypot(nx, ny); val sg = if ((m.x - s.ax) * nx + (m.y - s.ay) * ny > 0) 1f else -1f
                    m.vx += nx / l * sg * 7f; m.vy += ny / l * sg * 7f; add(10); events += PinHappening(PinEvent.SLING, m.x, m.y, if (s.ax < 5f) 0 else 1) }
                3 -> if (hit > 3f) { drops = drops or (1 shl s.tag); add(250); events += PinHappening(PinEvent.DROP, (s.ax + s.bx) / 2, (s.ay + s.by) / 2, s.tag)
                    if (drops == (1 shl table.targets) - 1) { banks++; add(2000 * banks.coerceAtMost(5)); dropReset = 1.4f; val wasLit = lockLit; lockLit = true; events += PinHappening(PinEvent.BANK, count = banks); if (!wasLit) events += PinHappening(PinEvent.LOCK) } }
                else -> if (hit > 6f) events += PinHappening(PinEvent.WALL, m.x, m.y, count = hit.toInt())
            }
        }
        // The plunger's tip moves down as it is pulled.
        hitSeg(m, PinSeg(8.95f, Pin.TIP_Y + pull * .8f, 9.7f, Pin.TIP_Y + pull * .8f), .25f)
        for (b in table.rounds) {
            val dx = m.x - b.x; val dy = m.y - b.y; val d = hypot(dx, dy); val rr = b.r + Pin.R; if (d >= rr || d < 1e-5f) continue
            val nx = dx / d; val ny = dy / d; m.x = b.x + nx * rr; m.y = b.y + ny * rr; val vn = m.vx * nx + m.vy * ny
            if (b.kind == 1) { if (vn < 0f) { m.vx -= 2f * vn * nx; m.vy -= 2f * vn * ny }; val out = m.vx * nx + m.vy * ny; val kick = max(0f, 11f - out); m.vx += nx * kick; m.vy += ny * kick
                add(if (multiball) 200 else 100); events += PinHappening(PinEvent.BUMP, b.x, b.y, b.tag) }
            else if (vn < 0f) { m.vx -= 1.5f * vn * nx; m.vy -= 1.5f * vn * ny }
        }
        flipper(m, 0, leftUp, wl); flipper(m, 1, rightUp, wr)
        // Spots it rolls over.
        for ((i, zn) in table.zones.withIndex()) {
            val inNow = hypot(m.x - zn.x, m.y - zn.y) < zn.r + (if (zn.kind == 2) 0f else Pin.R * .5f); val bit = 1 shl i; val was = m.inside and bit != 0
            if (inNow && !was) when (zn.kind) {
                0 -> { val lit = (lanes shr zn.tag) and 1 == 1; lanes = lanes or (1 shl zn.tag); add(if (lit) 50 else 500); events += PinHappening(PinEvent.LANE, zn.x, zn.y, zn.tag)
                    if (lanes == 7) { lanes = 0; mult = min(5, mult + 1); add(1000); events += PinHappening(PinEvent.LANES, count = mult) } }
                1 -> if (m.vy < 0f) { add(500); events += PinHappening(PinEvent.ORBIT, zn.x, zn.y) }
                3 -> if (m.hold == 0f && m.vy < -2.5f) { m.hold = table.rampTime; m.ramp = 1; m.x = zn.x; m.y = zn.y; m.vx = 0f; m.vy = 0f; ramps++
                    add(if (ramps % 3 == 0) 2500 else 750); events += PinHappening(PinEvent.RAMP, zn.x, zn.y, count = ramps) }
                else -> if (m.hold == 0f && hypot(m.vx, m.vy) < 24f) { m.hold = .9f; m.x = zn.x; m.y = zn.y; m.vx = 0f; m.vy = 0f; add(1000); events += PinHappening(PinEvent.SCOOP, zn.x, zn.y)
                    if (lockLit && !multiball) { lockLit = false; multi += 2; kickIn = 1.6f; saver = max(saver, 10f); events += PinHappening(PinEvent.MULTI, zn.x, zn.y) } }
            }
            m.inside = if (inNow) m.inside or bit else m.inside and bit.inv()
        }
        // The ball saver starts once the ball leaves the shooter lane.
        if (armed && m.x < 8.9f) { armed = false; saver = Pin.SAVE }
        // A ball that has come to rest away from a raised flipper or the plunger gets a gentle nudge so play never stalls.
        m.ax += (m.x - m.ax) * min(1f, h * 2f); m.ay += (m.y - m.ay) * min(1f, h * 2f)
        // Resting or wedged and jiggling in one spot; a ball cradled on a held flipper is the player's own choice and is left alone.
        val cradled = (holdLeft && m.x < 5f || holdRight && m.x >= 5f) && m.y > Pin.FY - 1.6f
        val resting = (hypot(m.vx, m.vy) < .6f || hypot(m.x - m.ax, m.y - m.ay) < .12f) && !(m.x > 8.95f && m.y > Pin.TIP_Y - 1.2f) && !cradled
        m.still = if (resting) m.still + h else 0f
        if (m.still > 2.5f) { m.still = 0f; m.vy = -6f; m.vx = (rng.nextFloat() - .5f) * 6f; events += PinHappening(PinEvent.NUDGE, m.x, m.y) }
    }

    private fun release(m: PinMover) {
        // Off the end of the ramp, dropped into the left inlane.
        if (m.ramp > 0) { val (ex, ey) = table.ramp.last(); m.ramp = 0; m.hold = -.3f; m.x = ex; m.y = ey; m.vx = 0f; m.vy = 3f; events += PinHappening(PinEvent.RAMP_OUT, ex, ey); return }
        m.hold = -.5f; m.vx = table.scoopOut.first * 8f; m.vy = table.scoopOut.second * 8f; events += PinHappening(PinEvent.KICK, m.x, m.y) }

    /** Pushes the ball out of a rail and bounces it; gives back how hard it struck (0 for no touch). */
    private fun hitSeg(m: PinMover, s: PinSeg, e: Float): Float {
        val dx = s.bx - s.ax; val dy = s.by - s.ay; val l2 = dx * dx + dy * dy
        val t = (((m.x - s.ax) * dx + (m.y - s.ay) * dy) / l2).coerceIn(0f, 1f); val qx = s.ax + dx * t; val qy = s.ay + dy * t
        var nx = m.x - qx; var ny = m.y - qy; val d2 = nx * nx + ny * ny
        if (d2 >= Pin.R * Pin.R || d2 < 1e-10f) return 0f
        val d = sqrt(d2); nx /= d; ny /= d
        if (s.kind == 2 && nx * (-dy) + ny * dx < 0f) return 0f
        m.x = qx + nx * Pin.R; m.y = qy + ny * Pin.R
        val vn = m.vx * nx + m.vy * ny
        if (vn < 0f) { m.vx -= (1f + e) * vn * nx; m.vy -= (1f + e) * vn * ny; return -vn }
        return .001f
    }

    private fun flipper(m: PinMover, side: Int, up: Float, w: Float) {
        val px = if (side == 0) Pin.LX else Pin.RX; val (tx, ty) = Pin.flipperTip(side, up)
        val dx = tx - px; val dy = ty - Pin.FY; val l2 = dx * dx + dy * dy
        val t = (((m.x - px) * dx + (m.y - Pin.FY) * dy) / l2).coerceIn(0f, 1f); val qx = px + dx * t; val qy = Pin.FY + dy * t
        var nx = m.x - qx; var ny = m.y - qy; val d = hypot(nx, ny); val rr = Pin.R + Pin.FR * (1f - .3f * t)
        if (d >= rr || d < 1e-5f) return
        nx /= d; ny /= d; m.x = qx + nx * rr; m.y = qy + ny * rr
        val fx = -w * (qy - Pin.FY); val fy = w * (qx - px)
        val vn = (m.vx - fx) * nx + (m.vy - fy) * ny
        if (vn < 0f) { m.vx -= 1.3f * vn * nx; m.vy -= 1.3f * vn * ny }
    }

    private fun bump(a: PinMover, b: PinMover) {
        if (a.hold > 0f || b.hold > 0f) return
        val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d >= Pin.R * 2 || d < 1e-5f) return
        val nx = dx / d; val ny = dy / d; val push = (Pin.R * 2 - d) / 2; a.x -= nx * push; a.y -= ny * push; b.x += nx * push; b.y += ny * push
        val vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny; if (vn >= 0f) return
        a.vx += vn * nx * .95f; a.vy += vn * ny * .95f; b.vx -= vn * nx * .95f; b.vy -= vn * ny * .95f
    }

    private fun ballOver() {
        if (saver > 0f) { saver = 0f; wait = .7f; events += PinHappening(PinEvent.SAVED); return }
        val bonus = earned / 100 * 10 * mult; earned = 0; if (bonus > 0) { score += bonus; events += PinHappening(PinEvent.BONUS, count = bonus) }; if (!endless && score >= goal) return
        mult = 1; lanes = 0
        left--; ball++
        if (left <= 0) {
            if (endless) { over = true; events += PinHappening(PinEvent.OVER, count = score); return }
            left = 1; extra++; events += PinHappening(PinEvent.EXTRA, count = extra)
        }
        wait = 1.4f
    }

    private fun add(p: Int) { score += p; earned += p; if (endless && score >= nextExtra) { nextExtra += Pin.EXTRA_EVERY + (nextExtra / 2); left++; events += PinHappening(PinEvent.LIFE, count = left) } }

    fun toState() = PinState(level, endless, seed, table.id, goal, balls, ball, left, score, drops, lanes, mult, banks, lockLit, saver, armed, multi, kickIn, dropReset, extra, wait, nextExtra, leftUp, rightUp, pull, time, earned, ramps)
}
