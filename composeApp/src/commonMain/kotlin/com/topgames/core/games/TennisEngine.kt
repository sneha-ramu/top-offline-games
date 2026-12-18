package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Court Tennis. The court lies along z with the net at z = 0; player 0 is at the near end (z < 0) and faces +z, player 1 at the
 * far end. x runs across, y is height, all in metres. Singles court 8.23 by 23.77.
 * Players run to the ball by themselves. A player only swings: the moment of the swing against the moment the ball reaches the
 * racket decides how clean the shot is; the swing's direction says where it goes and its length how hard.
 * Real scoring: 15, 30, 40, deuce and advantage; games; a set to [TennisState.setTo] games, two clear, with a tie-break at
 * setTo all. Two serves; a fault on the first gives a second.
 */

@Serializable
data class TennisState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    val points: List<Int> = listOf(0, 0), val games: List<Int> = listOf(0, 0), val sets: List<Int> = listOf(0, 0),
    val server: Int = 0, val second: Boolean = false, val tiebreak: Boolean = false, val tbFirst: Int = 0,
    val setTo: Int = 3, val surface: Int = 0, val seed: Int = 1, val streak: Int = 0
) {
    /** The winner of the set being played, or -1. */
    val setWinner get() = when {
        games[0] >= setTo + 1 && games[0] > games[1] && (games[0] - games[1] >= 2 || games[1] == setTo) -> 0
        games[1] >= setTo + 1 && games[1] > games[0] && (games[1] - games[0] >= 2 || games[0] == setTo) -> 1
        games[0] >= setTo && games[0] - games[1] >= 2 -> 0
        games[1] >= setTo && games[1] - games[0] >= 2 -> 1
        else -> -1
    }
    /** Who serves the next point. In a tie-break the first server serves one point, then each serves two. */
    val serving get() = if (!tiebreak) server else { val n = points[0] + points[1]; if (n == 0 || ((n - 1) / 2) % 2 == 1) tbFirst else 1 - tbFirst }
    /** Serving from the right (deuce court) when the points played in this game are even. */
    val deuce get() = (points[0] + points[1]) % 2 == 0
}

enum class TennisSurface(val title: String, val keep: Float, val grip: Float) {
    GRASS("Grass", .64f, .90f), CLAY("Clay", .80f, .74f), HARD("Hard court", .73f, .83f)
}

enum class TennisShot { DRIVE, DROP, LOB, SERVE }
enum class TennisWhy { WINNER, OUT, NET, FAULT, DOUBLE, ACE, MISSED }
enum class TennisEvent { TOSS, HIT, BOUNCE, NET, POINT }

object Tennis {
    const val HALF_W = 4.115f
    const val DOUBLES_W = 5.485f
    const val HALF_L = 11.885f
    const val SERVICE = 6.40f
    const val R = .034f
    const val DT = 1f / 120f
    const val G = 9.81f
    const val DRAG = .0155f
    /** Where the hand meets the ball beside the body, metres to the side. */
    const val SIDE = .62f

    fun surface(s: TennisState) = TennisSurface.entries[s.surface.mod(3)]
    fun setToFor(level: Int) = if (level <= 4) 3 else if (level <= 10) 4 else 6
    fun surfaceFor(level: Int) = (level - 1).mod(3)
    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false) =
        TennisState(level, endless, two, setTo = if (two) 4 else if (endless) 4 else setToFor(level), surface = if (two) 2 else if (endless) (seed % 3) else surfaceFor(level), seed = seed, server = if (two) 0 else 0)
    /** How strong the computer is, 0..1, rising gently and never reaching the top. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    fun netHeight(x: Float) = .914f + .156f * (abs(x) / 5.03f).coerceAtMost(1.2f).let { it * it }

    /** The call of the score in the game being played, with [names] for advantage. */
    fun call(s: TennisState, names: List<String>): String {
        val a = s.points[0]; val b = s.points[1]
        if (s.tiebreak) return "Tie-break  $a–$b"
        val w = listOf("Love", "15", "30", "40")
        return when {
            a >= 3 && b >= 3 && a == b -> "Deuce"
            a >= 3 && b >= 3 -> "Advantage ${names[if (a > b) 0 else 1]}"
            a == b -> "${w[a]} all"
            else -> "${w[min(a, 3)]}–${w[min(b, 3)]}"
        }
    }
    /** One player's points as shown on the scoreboard. */
    fun shown(s: TennisState, who: Int): String {
        val a = s.points[who]; val b = s.points[1 - who]
        if (s.tiebreak) return "$a"
        if (a >= 3 && b >= 3) return if (a > b) "Ad" else "40"
        return listOf("0", "15", "30", "40")[min(a, 3)]
    }

    /** A point to [by]. Games, tie-breaks and sets follow; a finished set is left in place for the screen to see ([TennisState.setWinner]). */
    fun point(s: TennisState, by: Int): TennisState {
        val p = s.points.toMutableList(); p[by]++
        val o = 1 - by
        val gameWon = if (s.tiebreak) p[by] >= 7 && p[by] - p[o] >= 2 else p[by] >= 4 && p[by] - p[o] >= 2
        if (!gameWon) return s.copy(points = p, second = false)
        val g = s.games.toMutableList(); g[by]++
        val nextServer = if (s.tiebreak) 1 - s.tbFirst else 1 - s.server
        val tie = !s.tiebreak && g[0] == s.setTo && g[1] == s.setTo
        return s.copy(points = listOf(0, 0), games = g, server = nextServer, second = false, tiebreak = tie, tbFirst = if (tie) nextServer else s.tbFirst)
    }
    /** After a set: count it and start the next one. */
    fun nextSet(s: TennisState, seed: Int): TennisState {
        val w = s.setWinner; val t = s.sets.toMutableList(); if (w >= 0) t[w]++
        return s.copy(points = listOf(0, 0), games = listOf(0, 0), sets = t, second = false, tiebreak = false, server = s.server, seed = seed,
            surface = if (s.two) s.surface else (s.surface + 1).mod(3), streak = if (w == 0) s.streak + 1 else 0)
    }
    fun stars(s: TennisState): Int { val lost = s.games[1]; return if (lost == 0) 3 else if (lost * 2 < s.setTo) 2 else 1 }
}

class TennisPlayer(val side: Int) {
    var x = 0f; var z = 0f; var px = 0f; var pz = 0f; var goalX = 0f; var goalZ = 0f; var vx = 0f; var vz = 0f
    var swingAt = -9f; var shot = TennisShot.DRIVE; var backhand = false; var tossAt = -9f
    /** The swing asked for and when: the aim across (-1..1), how far (0..1) and the shot. */
    var askAt = -9f; var askX = 0f; var askDepth = .5f; var askShot = TennisShot.DRIVE
    val dir get() = if (side == 0) 1f else -1f
    fun ask(at: Float, aim: Float, depth: Float, shot: TennisShot) { askAt = at; askX = aim; askDepth = depth; askShot = shot }
    fun clearAsk() { askAt = -9f }
    val asked get() = askAt > -8f
}

/** One point, from the toss to the call. */
class TennisRally(val server: Int, val deuce: Boolean, val second: Boolean, private val surface: TennisSurface, seed: Int, private val speeds: FloatArray = floatArrayOf(6.2f, 6.2f)) {
    private val rng = Random(seed)
    val players = arrayOf(TennisPlayer(0), TennisPlayer(1))
    var x = 0f; var y = 1f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var bend = 0f
    var px = 0f; var py = 1f; var pz = 0f
    var time = 0f; var tossed = false; var served = false; var last = server; var bounces = 0; var hits = 0
    var winner = -1; var why = TennisWhy.WINNER; var fault = false; var endAt = 0f
    var landX = 0f; var landZ = 0f; var landAt = -9f; var landOut = false
    /** The receiver's foreseen meeting with the ball: when (absolute rally time), where, and whether it can be reached. */
    var meetAt = 99f; var meetX = 0f; var meetY = 1f; var meetZ = 0f; var meetSide = 0
    /** Seconds until the meeting, as seen now. */
    val meetIn get() = meetAt - time
    var lastQuality = 1f; var lastPace = 0f
    /** Where the ball will first come down if nobody touches it, and whether that is out. */
    var fallX = 0f; var fallZ = 0f; var fallsOut = false
    private var missedAt = -9f

    init {
        val p = players[server]; val o = players[1 - server]
        p.x = serveX(server); p.z = -p.dir * (Tennis.HALF_L + .25f); p.goalX = p.x; p.goalZ = p.z
        o.x = -serveX(server) * 1.7f; o.z = -o.dir * (Tennis.HALF_L + .7f); o.goalX = o.x; o.goalZ = o.z
        for (q in players) { q.px = q.x; q.pz = q.z }
        holdBall()
    }

    /** The server stands right of the middle for the deuce court, left for advantage, from their own view. */
    fun serveX(who: Int) = (if (deuce) .85f else -.85f) * (if (who == 0) 1f else -1f)
    private fun side(zz: Float) = if (zz < 0f) 0 else 1
    private fun holdBall() { val p = players[server]; x = p.x - .25f * p.dir; y = 1.0f; z = p.z + .35f * p.dir; px = x; py = y; pz = z; vx = 0f; vy = 0f; vz = 0f }

    /** The service box for this point: x range and far edge, in the receiver's half. */
    fun boxX(): ClosedFloatingPointRange<Float> { val right = (if (server == 0) -1f else 1f) * (if (deuce) 1f else -1f); return if (right < 0) -Tennis.HALF_W..0f else 0f..Tennis.HALF_W }

    private fun end(by: Int, why: TennisWhy, on: (TennisEvent, Int, Float) -> Unit) { if (winner >= 0 || fault) return; this.why = why; endAt = time
        if (why == TennisWhy.FAULT && !second) { fault = true; on(TennisEvent.POINT, -1, 0f); return }
        winner = by; if (why == TennisWhy.FAULT) this.why = TennisWhy.DOUBLE; on(TennisEvent.POINT, by, 0f) }
    val over get() = winner >= 0 || fault

    /** Throws the ball up. Safe to call again: it only tosses when the ball is in the hand. */
    fun toss(on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }) { if (tossed || served || over) return; tossed = true; val p = players[server]; p.tossAt = time; vy = 5.3f; vx = 0f; vz = 0f; on(TennisEvent.TOSS, server, 0f) }
    /** How far the toss is from its best moment: 0 at the top, negative while still rising. */
    fun tossTiming() = time - players[server].tossAt - .54f

    /** The serve. [aim] -1..1 across the box, [power] 0..1, [err] seconds off the best moment. */
    fun serve(aim: Float, power: Float, err: Float, on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (!tossed || served || over) return
        val p = players[server]; val box = boxX(); val mid = (box.start + box.endInclusive) / 2
        val q = (1f - abs(err) / .5f).coerceIn(.05f, 1f)
        val speed = (26f + 22f * power.coerceIn(0f, 1f)) * (.82f + .18f * q)
        val tx = mid + aim.coerceIn(-1.4f, 1.4f) * 1.55f + gauss() * (.12f + 1.9f * (1f - q)) + (if (err < 0) -1f else 1f) * (1f - q) * .6f * p.dir
        val tz = p.dir * (4.9f + 1.1f * power) + gauss() * (.12f + 1.6f * (1f - q)) * p.dir + (1f - q) * .8f * p.dir
        val b = -2.5f - 3f * power
        launch(tx, tz, speed, b, false)
        served = true; last = server; hits++; p.swingAt = time; p.shot = TennisShot.SERVE; lastQuality = q; lastPace = speed; bounces = 0
        on(TennisEvent.HIT, server, speed); plan()
    }

    private fun gauss(): Float { var s = 0f; repeat(3) { s += rng.nextFloat() - .5f }; return s * 1.15f }

    /** Sends the ball from where it is to land at ([tx], [tz]) at [speed], with [bend] (topspin < 0). When no arc clears the net it goes into it. */
    private fun launch(tx: Float, tz: Float, speed: Float, b: Float, high: Boolean) {
        val dx = tx - x; val dz = tz - z; val dist = hypot(dx, dz).coerceAtLeast(.5f); val ux = dx / dist; val uz = dz / dist
        var best = Float.NaN; var err = 1e9f; var sp = speed
        // From deep behind the baseline a stroke needs more pace to clear the net and reach: try a little harder before giving up.
        for (boost in listOf(1f, 1.12f, 1.25f, 1.4f)) {
            sp = speed * boost
            for (i in 0..60) {
                val a = -.35f + i * (1.15f / 60f)
                val (d, clear) = travel(sp, a, ux, uz, b)
                if (!clear) continue
                val e = abs(d - dist) + (if (high) -a * .3f else a * .05f)
                if (e < err) { err = e; best = a }
            }
            if (!best.isNaN() && err < 1.5f) break
        }
        val a = if (best.isNaN()) -.05f else best
        vx = ux * cos(a) * sp; vz = uz * cos(a) * sp; vy = sin(a) * sp; bend = b
    }

    /** Flies a ball from here; returns how far along the ground it lands and whether it clears the net. */
    private fun travel(speed: Float, a: Float, ux: Float, uz: Float, b: Float): Pair<Float, Boolean> {
        var sx = x; var sy = y; var sz = z; var hx = ux * cos(a) * speed; var hz = uz * cos(a) * speed; var hy = sin(a) * speed; var clear = true; var n = 0
        while (sy > Tennis.R && n++ < 900) {
            val v = sqrt(hx * hx + hy * hy + hz * hz); hx -= Tennis.DRAG * v * hx * Tennis.DT; hz -= Tennis.DRAG * v * hz * Tennis.DT; hy -= (Tennis.G - b + Tennis.DRAG * v * hy) * Tennis.DT
            val nz = sz + hz * Tennis.DT; if ((sz < 0f) != (nz < 0f) && sy < Tennis.netHeight(sx) + .06f) clear = false
            sx += hx * Tennis.DT; sy += hy * Tennis.DT; sz = nz
        }
        return hypot(sx - x, sz - z) to clear
    }

    /** A stroke by [who]. [aim] -1..1 across the far court as seen on the screen, [depth] 0..1, [q] 0..1 how clean. */
    fun strike(who: Int, shot0: TennisShot, aim: Float, depth: Float, q: Float, on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (over) return
        val p = players[who]; val d = p.dir; val shot = shot0
        val dd = depth.coerceIn(0f, 1f); val a = aim.coerceIn(-1.3f, 1.3f)
        val (tx, tz, speed) = when (shot) {
            TennisShot.DROP -> Triple(a * 3.1f, d * (1.7f + 1.4f * dd), 9.5f + 3f * dd)
            TennisShot.LOB -> Triple(a * 3.2f, d * (8.6f + 2.4f * dd), 15f + 4f * dd)
            else -> Triple(a * 3.75f, d * (6.6f + 4.5f * dd), (17f + 15f * dd) * (.8f + .2f * q))
        }
        val miss = 1f - q
        // Under pressure (a fast ball, a stretched or late swing) some strokes simply go astray.
        val pressure = .03f + .55f * miss * miss + (lastPace / 45f).coerceIn(0f, 1f) * .08f
        val astray = shot != TennisShot.DROP && rng.nextFloat() < pressure
        val wide = astray && rng.nextBoolean(); val long = astray && !wide
        val nx = tx + gauss() * (.18f + 2.4f * miss) + (if (wide) (if (tx < 0f) -1f else 1f) * (1.6f + rng.nextFloat() * 1.4f) else 0f); val nz = tz + gauss() * d * (.25f + 2.8f * miss) + d * miss * (if (shot == TennisShot.DRIVE) .9f else 0f) + (if (long) d * (2.2f + rng.nextFloat() * 1.5f) else 0f)
        val b = when (shot) { TennisShot.DRIVE -> -4.5f - 3f * dd; TennisShot.DROP -> 1.5f; TennisShot.LOB -> -1.5f; else -> 0f }
        launch(nx, nz, speed, b, shot == TennisShot.LOB || shot == TennisShot.DROP)
        // A very poor contact can find the net.
        if (q < .2f && rng.nextFloat() < .4f) { vy = -1.2f; bend = 0f }
        last = who; hits++; bounces = 0; p.swingAt = time; p.shot = shot; p.clearAsk(); lastQuality = q; lastPace = speed
        val o = players[1 - who]; o.clearAsk(); missedAt = -9f
        on(TennisEvent.HIT, who, speed); plan()
    }

    /** The racket hand of [who], in the world. */
    fun hand(who: Int): Pair<Float, Float> { val p = players[who]; val s = if (p.backhand) -1f else 1f; return p.x + s * Tennis.SIDE * p.dir to p.z + .25f * p.dir }

    /** Can [who] reach the ball now, and how well (0..1)? */
    fun reach(who: Int): Float? {
        if (over || !served || last == who || side(z) != who) return null
        if (bounces == 0 && hits == 1) return null // a serve must bounce
        val (hx, hz) = hand(who); val dist = hypot(x - hx, z - hz); if (dist > 1.25f || y < .12f || y > 2.6f) return null
        return (1f - dist / 1.25f * .5f)
    }

    fun step(dt: Float, on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt; px = x; py = y; pz = z
        for (p in players) {
            p.px = p.x; p.pz = p.z
            val dx = p.goalX - p.x; val dz = p.goalZ - p.z; val dist = hypot(dx, dz); val sp = speeds[p.side]
            val k = if (dist < 1e-4f) 0f else min(1f, sp * dt / dist)
            p.x += dx * k; p.z += dz * k; p.vx = dx * k / dt; p.vz = dz * k / dt
        }
        if (!served) {
            if (!tossed) { holdBall(); return }
            vy -= Tennis.G * dt; y += vy * dt
            if (y < 1.0f && vy < 0f) { tossed = false; holdBall() } // caught: toss again, no fault
            return
        }
        if (over) { fly(dt); if (y < Tennis.R) { y = Tennis.R; vy = abs(vy) * .5f; vx *= .7f; vz *= .7f } ; return }
        val oz = z; fly(dt)
        if ((oz < 0f) != (z < 0f) && y < Tennis.netHeight(x) + Tennis.R) {
            z = oz; vz = -vz * .12f; vx *= .3f; vy = min(vy, 0f); on(TennisEvent.NET, last, 0f)
            end(1 - last, if (hits == 1) TennisWhy.FAULT else TennisWhy.NET, on); return
        }
        if (y <= Tennis.R && vy < 0f) {
            y = Tennis.R; vy = -vy * surface.keep; vx *= surface.grip; vz *= surface.grip; bend *= .3f
            landX = x; landZ = z; landAt = time; val hereSide = side(z); bounces++
            on(TennisEvent.BOUNCE, hereSide, abs(vy))
            if (bounces == 1) {
                val inside = if (hits == 1) (x in boxX() || abs(x - boxX().start) < Tennis.R || abs(x - boxX().endInclusive) < Tennis.R) && abs(z) <= Tennis.SERVICE + Tennis.R && hereSide != last
                    else abs(x) <= Tennis.HALF_W + Tennis.R && abs(z) <= Tennis.HALF_L + Tennis.R && hereSide != last
                landOut = !inside
                if (hereSide == last) { end(1 - last, if (hits == 1) TennisWhy.FAULT else TennisWhy.NET, on); return }
                if (!inside) { end(1 - last, if (hits == 1) TennisWhy.FAULT else TennisWhy.OUT, on); return }
                plan()
            } else { end(last, if (hits == 1) TennisWhy.ACE else if (missedAt > 0f) TennisWhy.MISSED else TennisWhy.WINNER, on); return }
        }
        // The ball has gone well past a receiver who did not swing.
        if (time > meetAt + .2f && missedAt < 0f && bounces >= 1) missedAt = time
        if (abs(z) > 30f || abs(x) > 20f) end(last, if (hits == 1) TennisWhy.ACE else TennisWhy.WINNER, on)
    }

    private fun fly(dt: Float) {
        val v = sqrt(vx * vx + vy * vy + vz * vz); vx -= Tennis.DRAG * v * vx * dt; vz -= Tennis.DRAG * v * vz * dt; vy -= (Tennis.G - bend + Tennis.DRAG * v * vy) * dt
        x += vx * dt; y += vy * dt; z += vz * dt
    }

    /** Looks ahead: where the receiver should meet the ball, where it first falls, and sends both players on their way. */
    fun plan() {
        val to = 1 - last; val p = players[to]
        var sx = x; var sy = y; var sz = z; var hx = vx; var hy = vy; var hz = vz; var b = bend; var n = 0; var bn = bounces; var found = false; var apexAfter = -1f
        meetAt = 99f
        while (n++ < 900) {
            val v = sqrt(hx * hx + hy * hy + hz * hz); hx -= Tennis.DRAG * v * hx * Tennis.DT; hz -= Tennis.DRAG * v * hz * Tennis.DT; hy -= (Tennis.G - b + Tennis.DRAG * v * hy) * Tennis.DT
            sx += hx * Tennis.DT; sy += hy * Tennis.DT; sz += hz * Tennis.DT
            if (sy <= Tennis.R && hy < 0f) { sy = Tennis.R; hy = -hy * surface.keep; hx *= surface.grip; hz *= surface.grip; b *= .3f; bn++
                if (bn == 1) { fallX = sx; fallZ = sz; fallsOut = abs(sx) > Tennis.HALF_W + Tennis.R || abs(sz) > Tennis.HALF_L + Tennis.R }
                if (bn >= 2) break }
            if (!found && bn >= 1 && side(sz) == to) {
                // Meet it as it drops to waist height, or at the top of a low bounce.
                if (hy < 0f && sy < 1.3f || hy < 0f && apexAfter < 0f && sy < 1.5f) { found = true; meetX = sx; meetY = sy; meetZ = sz; meetAt = time + n * Tennis.DT }
                if (hy < 0f && apexAfter < 0f) apexAfter = sy
            }
        }
        if (!found) { meetX = sx; meetY = .5f; meetZ = sz; meetAt = time + n * Tennis.DT }
        // Stand so the racket hand meets the ball: forehand side if it comes that way.
        val rel = (meetX - p.x) * p.dir
        p.backhand = rel < -.25f
        val s = if (p.backhand) -1f else 1f
        p.goalX = (meetX - s * Tennis.SIDE * p.dir).coerceIn(-9f, 9f); p.goalZ = (meetZ - .25f * p.dir).let { if (p.side == 0) it.coerceIn(-23f, -.6f) else it.coerceIn(.6f, 23f) }
        meetSide = if (p.backhand) -1 else 1
        val h = players[last]; h.goalX = 0f; h.goalZ = -h.dir * (Tennis.HALF_L + .6f)
    }

    /** Can the receiver get there in time at its speed? */
    fun canReach(who: Int) = players[who].let { p -> hypot(p.goalX - p.x, p.goalZ - p.z) / speeds[who] <= meetIn + .08f }
}

/** The computer: runs as fast as its level allows, picks its shot and swings with a little timing noise. */
class TennisBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed)
    val speed get() = 4.8f + 2.2f * k
    private var plannedHit = -1; private var swingAt = 0f; private var aim = 0f; private var depth = .5f; private var shot = TennisShot.DRIVE; private var leave = false
    private var serveAt = 1f + rng.nextFloat() * .6f; private var serveErr = 0f

    fun drive(r: TennisRally, on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        if (r.over) return
        if (!r.served && r.server == me) {
            if (!r.tossed && r.time > serveAt) { r.toss(on); serveErr = noise(.04f + .14f * (1f - k)) }
            if (r.tossed && r.tossTiming() >= serveErr) r.serve((rng.nextFloat() - .5f) * (1.0f + .5f * k), .3f + .45f * k * rng.nextFloat() + (if (r.second) -.2f else .05f), r.tossTiming(), on)
            return
        }
        if (!r.served || r.last == me) { plannedHit = -1; return }
        if (plannedHit != r.hits) {
            plannedHit = r.hits; val o = r.players[1 - me]
            leave = r.fallsOut && rng.nextFloat() < .25f + .65f * k
            swingAt = r.meetAt - .07f + noise(.02f + .2f * (1f - k) * (1f - k))
            // Aim away from the rival, a little safer at low levels.
            val away = if (o.x > 0f) -1f else 1f
            aim = away * (.15f + .75f * k) + (rng.nextFloat() - .5f) * .5f
            // Now and then a computer player overhits, more often at the low levels, so long rallies end.
            if (rng.nextFloat() < .02f + .16f * (1f - k)) aim += (if (rng.nextBoolean()) 1f else -1f) * (.55f + .3f * rng.nextFloat())
            depth = .3f + .6f * k * rng.nextFloat() + .1f
            shot = when { k > .35f && abs(o.z) > Tennis.HALF_L && rng.nextFloat() < .10f -> TennisShot.DROP; abs(o.z) < 6f && rng.nextFloat() < .5f -> TennisShot.LOB; else -> TennisShot.DRIVE }
        }
        if (leave) return
        if (r.time >= swingAt && !r.players[me].asked) r.players[me].ask(swingAt, aim, depth, shot)
    }
    private fun noise(s: Float): Float { var t = 0f; repeat(3) { t += rng.nextFloat() - .5f }; return t * s * 2f }
}

/** Turns asked-for swings into strokes when the ball arrives. Used by the screen and the tests alike. */
object TennisReferee {
    /** Seconds before the meeting that a swing should be asked for to be perfect. */
    const val BEST = .07f
    /** Call every step for both players: a swing waiting for the ball is played when the ball reaches the racket. Returns the quality when [who] hits. */
    fun swing(r: TennisRally, who: Int, on: (TennisEvent, Int, Float) -> Unit = { _, _, _ -> }): Float? {
        val p = r.players[who]; if (!p.asked) return null
        // A swing asked for at your own shot, or long before, is dropped once the ball is past.
        if (r.last == who || !r.served) { if (r.time - p.askAt > .6f) p.clearAsk(); return null }
        val reach = r.reach(who) ?: run { if (r.time > r.meetAt + .3f) { p.swingAt = r.time; p.clearAsk() }; return null }
        if (r.time < r.meetAt - .02f) return null
        val err = p.askAt - (r.meetAt - BEST)
        val q = ((1f - (abs(err) / .42f)).coerceIn(.06f, 1f) * (.8f + .2f * reach))
        r.strike(who, p.askShot, p.askX, p.askDepth, q, on)
        return q
    }
}
