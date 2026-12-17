package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Table tennis seen from above. The table is [Pong.LEN] long along y and [Pong.WIDE] across x, its middle at 0;
 * player 0 is at the +y end (the bottom of an upright screen), player 1 at the -y end. z is height above the table.
 * A good shot bounces once on the other side. The ball may only be struck after it has bounced on your own side;
 * the paddle simply lets it pass before that. A game is to [Pong.POINTS], two clear; the serve changes every two points,
 * and every point from ten all.
 */

@Serializable
data class PongState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val won: Int = 0, val lost: Int = 0, val games: Int = 0, val seed: Int = 1) {
    val points get() = mine + theirs
    /** Who serves the next point: two each, then one each from ten all. Games alternate who starts. */
    val server get() = ((if (mine >= Pong.POINTS - 1 && theirs >= Pong.POINTS - 1) points else points / 2) + games) % 2
    val winner get() = if (mine >= Pong.POINTS && mine - theirs >= 2) 0 else if (theirs >= Pong.POINTS && theirs - mine >= 2) 1 else -1
}

object Pong {
    const val POINTS = 11
    const val LEN = 2.74f
    const val WIDE = 1.525f
    const val NET = .1525f
    const val BALL = .02f
    const val PADDLE = .15f
    const val DT = 1f / 240f
    const val G = 9.81f
    fun point(s: PongState, by: Int) = s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0)
    fun next(s: PongState) = s.copy(mine = 0, theirs = 0, games = s.games + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: PongState) = if (s.theirs <= 4) 3 else if (s.theirs <= 8) 2 else 1
    /** The computer's quickness and accuracy, 0..1, by level. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 10f)
    /** How much the game helps a person at this strength: 1 on level 1, fading to nothing by level 11. */
    fun help(level: Int) = (1f - (level - 1) / 10f).coerceIn(0f, 1f)
    /** Extra reach of a person's paddle in metres: generous early, still a little forgiving later. */
    fun grace(level: Int) = .07f + .17f * help(level)
    /** How far a person's paddle leans towards the ball's path by itself, in metres. */
    fun lean(level: Int) = .3f * help(level)
    /** The poorest contact a person makes at this strength: early levels forgive an edge hit. */
    fun touch(level: Int) = .45f + .4f * help(level)

    /**
     * Where the ball will travel from now on while paddle [who] may strike it (after its bounce on that side, below reach height),
     * as x, y pairs. Empty when the ball is not coming to [who].
     */
    fun path(r: PongRally, who: Int): FloatArray {
        if (r.winner >= 0 || r.last == who || r.serving && !r.tossed) return FloatArray(0)
        val c = r.ghost(); val out = ArrayList<Float>(); var n = 0
        while (n++ < 700 && c.winner < 0 && abs(c.y) < LEN / 2 + 1.2f) {
            c.step(.006f)
            if (c.last != who) { if (c.bounces[who] >= 1 && c.z < .7f && (n % 2 == 0)) { out += c.x; out += c.y } } else break
        }
        return out.toFloatArray()
    }
}

enum class PongEvent { SERVE, HIT, TABLE, NET, POINT }

/** Why a point was won, for the words on the screen. */
enum class PongWhy { MISSED, OUT, NET, DOUBLE }

class PongPaddle(var x: Float, var y: Float) { var vx = 0f; var vy = 0f; var px = x; var py = y; var swing = 0f; var tilt = 0f }

class PongRally(val server: Int, seed: Int) {
    var x = 0f; var y = 0f; var z = .2f; var vx = 0f; var vy = 0f; var vz = 0f; var top = 0f; var side = 0f
    var px = 0f; var py = 0f; var pz = 0f
    val paddles = arrayOf(PongPaddle(0f, Pong.LEN / 2 + .35f), PongPaddle(0f, -Pong.LEN / 2 - .35f))
    /** Who struck last, how many times the ball has touched each half since then, and whether the serve's first bounce is still to come. */
    var last = server; var bounces = IntArray(2); var serving = true; var tossed = false; var time = 0f; var hits = 0
    var winner = -1; var why = PongWhy.MISSED; var endAt = 0f; var trail = 0
    private val rng = Random(seed)
    init { val p = paddles[server]; x = p.x; y = p.y; z = .25f }

    /** A copy to look ahead with: the same flight, no paddles moving. */
    fun ghost(): PongRally {
        val c = PongRally(server, 0); c.x = x; c.y = y; c.z = z; c.vx = vx; c.vy = vy; c.vz = vz; c.top = top; c.side = side
        c.last = last; c.bounces = bounces.copyOf(); c.serving = serving; c.tossed = true; return c
    }

    private fun half(y: Float) = if (y > 0f) 0 else 1
    private fun end(by: Int, why: PongWhy, on: (PongEvent, Int, Float) -> Unit) { if (winner >= 0) return; winner = by; this.why = why; endAt = time; on(PongEvent.POINT, by, 0f) }

    /** The server starts the point: a toss, then the ball goes as if struck with [power] 0..1 towards [aim] across. */
    fun serve(power: Float, aim: Float, on: (PongEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (!serving || tossed) return
        tossed = true; val p = paddles[server]; val dir = if (server == 0) -1f else 1f
        x = p.x; y = dir * -(Pong.LEN / 2 - .05f); z = .22f
        // The first bounce lands on the server's own half, near the end.
        val firstY = y + dir * .45f; val speed = 3.4f + 1.6f * power; val t = abs(firstY - y) / speed
        vx = (aim * .35f - x) * .25f; vy = dir * speed; vz = (-z + .5f * Pong.G * t * t) / t; top = power * 2f; side = 0f
        last = server; on(PongEvent.SERVE, server, power)
    }

    /**
     * Strike the ball with paddle [who], whose swing is ([sx], [sy]) metres a second; [q] 0..1 how central the contact was.
     * Swinging forward adds pace and topspin; pulling back makes a soft chop with backspin that floats.
     */
    fun strike(who: Int, sx: Float, sy: Float, q: Float, on: (PongEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        val dir = if (who == 0) -1f else 1f; val forward = (sy * dir).coerceAtLeast(0f); val back = (-sy * dir).coerceAtLeast(0f)
        val speed = (3.3f + forward * .55f).coerceIn(3.3f, 10.5f)
        val noise = (1f - q) * (rng.nextFloat() - .45f) * .5f
        val land = (.30f + .102f * speed + noise).let { if (forward > 9f) it + (forward - 9f) * .08f else it }
        val p = paddles[who]; val toX = (x * .5f + sx * .2f + (x - p.x) / Pong.PADDLE * .35f).coerceIn(-.95f, .95f)
        val goalY = dir * land
        top = (forward / 6f).coerceIn(0f, 1.5f) - (back / 5f).coerceIn(0f, .8f); side = (sx * .5f).coerceIn(-2.5f, 2.5f)
        val g = Pong.G + top * 3f
        // A ball struck low and close to the net must loop over it: slow the stroke until its arc clears the net. A poor contact may still clip the tape.
        val clearance = Pong.NET + Pong.BALL + .035f + (1f - q) * (rng.nextFloat() - .62f) * .16f
        var v = speed; var t = abs(goalY - y) / v; var vzz = (Pong.BALL - z + .5f * g * t * t) / t
        for (i in 0 until 24) {
            val tn = abs(y) / v; if (y * dir > 0f || z + vzz * tn - .5f * g * tn * tn >= clearance || v < 2.6f) break
            v *= .93f; t = abs(goalY - y) / v; vzz = (Pong.BALL - z + .5f * g * t * t) / t
        }
        vx = (toX - x - .5f * side * t * t * .6f) / t; vy = dir * v; vz = vzz
        last = who; bounces = IntArray(2); serving = false; hits++; p.swing = 1f; p.tilt = (sx * .1f).coerceIn(-.6f, .6f)
        on(PongEvent.HIT, who, speed)
    }

    fun step(dt: Float, on: (PongEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt; for (p in paddles) { p.swing = max(0f, p.swing - dt * 4f) }
        px = x; py = y; pz = z
        if (serving && !tossed) { val p = paddles[server]; x = p.x; y = p.y + (if (server == 0) -.12f else .12f); z = .25f + .08f * abs(kotlin.math.sin(time * 5f)); return }
        if (winner >= 0 && time - endAt > 2f) return
        val g = Pong.G + top * 3f
        vz -= g * dt; vx += side * .6f * dt
        val drag = exp(-.12f * hypot(vx, vy) * dt); vx *= drag; vy *= drag
        val ny = y + vy * dt
        // The net.
        if ((y > 0f) != (ny > 0f) && winner < 0) {
            if (z < Pong.NET + Pong.BALL && abs(x) < Pong.WIDE / 2 + .15f) { vy = -vy * .2f; vx *= .3f; on(PongEvent.NET, last, 0f); end(1 - last, PongWhy.NET, on) }
        }
        x += vx * dt; y += vy * dt; z += vz * dt
        if (z <= Pong.BALL && vz < 0f) {
            val onTable = abs(x) <= Pong.WIDE / 2 + .005f && abs(y) <= Pong.LEN / 2 + .005f
            if (onTable) {
                // Topspin kicks the ball on after the bounce; backspin checks it.
                z = Pong.BALL; vz = -vz * .86f; vx += side * .04f; vy *= 1f + top * .06f; top *= .6f; side *= .6f
                val h = half(y); on(PongEvent.TABLE, h, abs(vz))
                if (winner < 0) {
                    val mine = h == last
                    if (serving && mine && bounces[h] == 0) {
                        // A serve's first bounce, on the server's side: now on to the other half.
                        bounces[h] = 1; val speed = abs(vy); val dir = if (last == 0) -1f else 1f; val goalY = dir * (.55f + .1f * speed)
                        val t = abs(goalY - y) / speed; vz = (Pong.BALL - z + .5f * (Pong.G + top * 3f) * t * t) / t
                    } else if (mine) end(1 - last, if (serving) PongWhy.OUT else PongWhy.NET, on)
                    else { bounces[h]++; if (bounces[h] >= 2) end(last, PongWhy.DOUBLE, on) }
                }
            } else if (z < -.75f) { if (winner < 0) end(if (bounces[1 - last] >= 1) last else 1 - last, if (bounces[1 - last] >= 1) PongWhy.MISSED else PongWhy.OUT, on); vz = -vz * .5f; z = -.75f }
        }
        // Past a player's end after a good bounce: missed.
        if (winner < 0 && abs(y) > Pong.LEN / 2 + 1.4f) end(if (bounces[1 - last] >= 1) last else 1 - last, if (bounces[1 - last] >= 1) PongWhy.MISSED else PongWhy.OUT, on)
    }

    /**
     * Is the ball where paddle [who] can strike it now? Only after a bounce on that side, coming towards it. Returns the contact quality or null.
     * [grace] metres of extra reach round the paddle forgive a near miss, with a poorer contact (.3 to .5) out there.
     */
    fun reach(who: Int, grace: Float = 0f): Float? {
        if (winner >= 0 || last == who || bounces[who] < 1 || serving && bounces[1 - who] < 1) return null
        val core = Pong.PADDLE + Pong.BALL; val p = paddles[who]; val d = hypot(x - p.x, y - p.y); if (d > core + grace || z > .7f) return null
        if (d > core) return .5f - .2f * (d - core) / grace
        return (1f - d / core).coerceIn(0f, 1f).let { .5f + .5f * sqrt(it) }
    }
}

/** The computer's paddle: reads where the ball will be, moves there with a speed and a delay that grow with level, then swings to a corner. */
class PongBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var aimX = 0f; private var plan = 0; private var power = .5f; private var wobble = 0f
    fun drive(r: PongRally, dt: Float) {
        val p = r.paddles[me]; val dir = if (me == 0) 1f else -1f
        var gx = 0f; var gy = dir * (Pong.LEN / 2 + .35f)
        if (r.serving && !r.tossed && r.server == me) { if (r.time > .9f - .3f * k) r.serve(.3f + .5f * rng.nextFloat() * (.4f + .6f * k), (rng.nextFloat() - .5f) * 2f) }
        else if (r.winner < 0 && r.last != me && !(r.serving && !r.tossed)) {
            // Where will the ball be when it reaches my end? Follow a copy of it forward.
            val c = PongRally(r.server, 0); c.x = r.x; c.y = r.y; c.z = r.z; c.vx = r.vx; c.vy = r.vy; c.vz = r.vz; c.top = r.top; c.side = r.side; c.last = r.last; c.bounces = r.bounces.copyOf(); c.serving = r.serving; c.tossed = true
            var n = 0; while (n++ < 600 && c.winner < 0 && (c.bounces[me] < 1 || c.z > .25f || c.vz > 0f) && abs(c.y) < Pong.LEN / 2 + 1.2f) c.step(.006f)
            if (plan != r.hits) { plan = r.hits; wobble = (rng.nextFloat() + rng.nextFloat() - 1f) * (.42f - .34f * k) + (if (rng.nextFloat() < .03f + .1f * (1f - k)) (if (rng.nextBoolean()) .3f else -.3f) else 0f); aimX = (if (rng.nextBoolean()) 1f else -1f) * (.25f + (.45f + .2f * k) * rng.nextFloat()); power = .25f + .5f * rng.nextFloat() * (.5f + .5f * k)
                // A stronger computer punishes a soft, slow ball with pace.
                if (hypot(r.vx, r.vy) < 4.8f) power = min(1f, power + .45f * k * (.6f + .4f * rng.nextFloat())) }
            gx = c.x + wobble; gy = c.y + dir * .03f; if (gy * dir < .2f) gy = dir * .2f
        }
        val speed = 1.6f + 3.2f * k; val dx = gx - p.x; val dy = gy - p.y; val d = hypot(dx, dy); val step = min(d, speed * dt)
        p.px = p.x; p.py = p.y; if (d > 1e-4f) { p.x += dx / d * step; p.y += dy / d * step }; p.vx = (p.x - p.px) / dt; p.vy = (p.y - p.py) / dt
        val q = r.reach(me)
        if (q != null) { val forward = 3f + 9f * power; val sx = (aimX - r.x) * 3f; r.strike(me, sx, -dir * forward, max(q, .45f + .5f * k)) }
    }
}
