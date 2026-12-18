package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Table Tennis Tour: real table tennis seen from behind your own bat, against rivals with a style of their own.
 * Metres: x across the table (-[HW]..[HW]), y up from the floor, z along it; you stand at -z, the rival at +z. The net is at z = 0.
 * A struck ball must bounce on the other half; a serve bounces once on your own half first. A game is to 11, two clear;
 * the serve changes every two points and every point from ten all.
 *
 * The tour is four venues with two matches each; after it the champions' circuit goes round them for ever, harder each lap.
 */

enum class TourStyle { SPIN, DEFENCE, POWER, ALL }

class TourVenue(val name: String, val rival: String, val style: TourStyle, val line: String)

@Serializable
data class TourState(
    val level: Int, val seed: Int, val endless: Boolean = false,
    val me: Int = 0, val them: Int = 0,
    /** Games finished in endless play (the venue turns with them), and the tally. */
    val games: Int = 0, val won: Int = 0, val lost: Int = 0,
    /** Strokes you have played in this match: for the result card. */
    val smashes: Int = 0, val longest: Int = 0
) {
    val points get() = me + them
    /** 0 you serve, 1 the rival: two each, then one each from ten all; endless games take turns to start. */
    val server get() = ((if (me >= 10 && them >= 10) points else points / 2) + games) % 2
    val winner get() = if (me >= TableTour.POINTS && me - them >= 2) 0 else if (them >= TableTour.POINTS && them - me >= 2) 1 else -1
    val venue get() = TableTour.venueOf(level, endless, games)
    val skill get() = TableTour.skill(level, endless, games, won)
}

/** The ball: place, speed, and spin (+1 heavy topspin .. -1 heavy backspin). */
class TourBall { var x = 0f; var y = 1f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var spin = 0f }

/** How a stroke was asked for. [power] 0..1, [aim] -1 left .. 1 right, [spin] -1..1, [smash] a flat kill on a high ball, [late] seconds off the best moment. */
data class TourStroke(val power: Float, val aim: Float, val spin: Float, val smash: Boolean = false, val late: Float = 0f, val lob: Boolean = false)

enum class TourWhy { NET, LONG, WIDE, MISSED, DOUBLE, OWN_SIDE }

object TableTour {
    const val POINTS = 11
    const val HL = 1.37f
    const val HW = .7625f
    const val TOP = .76f
    const val NET = .1525f
    const val R = .02f
    const val G = 9.81f
    /** Extra fall per unit of topspin (backspin floats). */
    const val MAGNUS = 3.6f
    const val TOUR = 8
    /** Where each side likes to meet the ball: a little behind its end of the table. */
    const val MEET = HL + .30f

    val Venues = listOf(
        TourVenue("The Garage", "Kip", TourStyle.SPIN, "Kip curls every ball with spin"),
        TourVenue("School Hall", "Rosa", TourStyle.DEFENCE, "Rosa chops everything back, deep and low"),
        TourVenue("The Park", "Bram", TourStyle.POWER, "Bram hits hard and smashes anything high"),
        TourVenue("Big Arena", "Nova", TourStyle.ALL, "Nova, the champion, can do it all")
    )

    fun venueOf(level: Int, endless: Boolean, games: Int) = if (endless) games % 4 else if (level <= TOUR) (level - 1) / 2 else (level - 1) % 4
    fun skill(level: Int, endless: Boolean, games: Int, won: Int): Float {
        val n = if (endless) 2 + games + won else level
        return (1f - exp(-(n - 1) / 7.5f)).coerceIn(0f, .97f)
    }
    fun new(level: Int, seed: Int, endless: Boolean) = TourState(level, seed, endless)
    fun point(s: TourState, by: Int, rally: Int, smash: Boolean) = s.copy(me = s.me + (if (by == 0) 1 else 0), them = s.them + (if (by == 1) 1 else 0), longest = max(s.longest, rally), smashes = s.smashes + if (smash) 1 else 0)
    fun nextGame(s: TourState) = s.copy(me = 0, them = 0, games = s.games + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0, longest = 0, smashes = 0)
    /** How far from your bat's middle a ball can still be met, in metres: generous early on, tighter against the best. */
    fun batReach(skill: Float) = .56f - .2f * skill.coerceIn(0f, 1f)
    fun stars(s: TourState) = if (s.them <= 5) 3 else if (s.them <= 8) 2 else 1

    fun fall(spin: Float) = G + MAGNUS * spin

    /** Steps the ball by [dt]; returns 1 for a bounce on the table, 2 for the net, 3 for the floor, 0 otherwise. */
    fun step(b: TourBall, dt: Float): Int {
        val oz = b.z
        b.vy -= fall(b.spin) * dt
        val drag = 1f - .10f * dt * sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz); b.vx *= drag; b.vz *= drag
        b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt
        if ((oz < 0f) != (b.z < 0f) && b.y < TOP + NET + R && b.y > TOP - .02f && abs(b.x) < HW + .15f) {
            b.z = if (oz < 0f) -R else R; b.vz = -b.vz * .15f; b.vx *= .3f; b.vy = min(b.vy, 0f) * .3f; return 2
        }
        if (b.vy < 0f && b.y <= TOP + R && b.y > TOP - .06f && abs(b.x) <= HW && abs(b.z) <= HL) {
            b.y = TOP + R; b.vy = -b.vy * .86f
            // Topspin kicks the ball on and low; backspin checks it.
            val k = 1f + .16f * b.spin; b.vz *= k; b.vx *= .96f; b.vy *= 1f - .10f * b.spin; b.spin *= .55f; return 1
        }
        if (b.y <= R) { b.y = R; b.vy = -b.vy * .5f; b.vx *= .7f; b.vz *= .7f; return 3 }
        return 0
    }

    /**
     * Sends the ball from where it is to land on (tx, tz) after [time] seconds, with [spin]. A ball sent too flat from too low
     * meets the net: that is the stroke's fault, not something to be corrected.
     */
    fun send(b: TourBall, tx: Float, tz: Float, time: Float, spin: Float) {
        val g = fall(spin); b.spin = spin
        b.vx = (tx - b.x) / time; b.vz = (tz - b.z) / time
        // Drag slows it a little on the way: start a touch faster so it still lands near the spot.
        val k = 1f + .05f * sqrt(b.vx * b.vx + b.vz * b.vz) * time; b.vx *= k; b.vz *= k
        b.vy = (TOP + R - b.y + .5f * g * time * time) / time
    }

    /**
     * A serve from side [who], struck where the ball is: the server asks for a first bounce on its own half (near [ownZ]) and a
     * landing about (tx, tz). The flight is worked out honestly, like any stroke: a target beyond the far end flies long, a
     * target beside the table goes wide, and [miss] (0 clean .. 1 badly timed) moves the landing about and can drop the ball
     * into the net. Nothing is corrected for the server.
     */
    fun serve(b: TourBall, who: Int, tx: Float, tz: Float, ownZ: Float, spin: Float, miss: Float = 0f, rng: Random? = null) {
        val dir = if (who == 0) 1f else -1f; var best = Float.MAX_VALUE; var bvy = 0f; var bvz = 4f; var bt = .6f
        fun shake(k: Float) = if (rng == null) 0f else (rng.nextFloat() + rng.nextFloat() - 1f) * k
        val m = miss.coerceIn(0f, 1f); val aimZ = tz + shake(.05f + .35f * m); val aimX = tx + shake(.04f + .30f * m)
        val c = TourBall(); val dt = 1f / 240f; val level = TOP + R
        for (i in 0 until 26) for (j in 0 until 16) {
            val vz = 2.2f + i * .35f; val vy = -3f + j * .3f
            c.x = b.x; c.y = b.y; c.z = b.z; c.vx = 0f; c.vy = vy; c.vz = dir * vz; c.spin = spin
            var t = 0f; var z1 = Float.NaN; var n = 0
            while (n++ < 900) {
                val wasY = c.y; val e = step(c, dt); t += dt
                if (e == 2 || e == 3) break
                if (z1.isNaN()) { if (e == 1) { if (c.z * dir > 0f) break; z1 = c.z }; continue }
                // After its own bounce: where it comes down to table height again, on the table or beyond its end.
                val down = e == 1 || (wasY > level && c.y <= level && c.vy < 0f)
                if (down) { if (c.z * dir > 0f) { val err = abs(c.z - aimZ) + .35f * abs(z1 - ownZ); if (err < best) { best = err; bvy = vy; bvz = vz; bt = t } }; break }
            }
        }
        b.spin = spin; b.vy = bvy; b.vz = dir * bvz; b.vx = (aimX - b.x) / bt * 1.03f
        // A serve struck badly late or early loses its height: it can find the net by itself.
        if (m > .45f) b.vy -= (m - .45f) * 1.6f
    }

    /** The player's stroke turned into where the ball goes. [rng] adds the small error every stroke has. */
    fun play(b: TourBall, st: TourStroke, who: Int, rng: Random) {
        val dir = if (who == 0) 1f else -1f
        val miss = min(1f, abs(st.late) / .22f); fun shake(k: Float) = (rng.nextFloat() + rng.nextFloat() - 1f) * k
        if (st.smash) {
            val tz = dir * (.75f + .5f * st.power) + shake(.10f + .25f * miss); val tx = st.aim * HW * 1.05f + shake(.08f + .3f * miss)
            send(b, tx, tz, .26f + .06f * (1f - st.power), .15f); return
        }
        val p = st.power.coerceIn(0f, 1.15f); val depth = .30f + 1.0f * p; val time = if (st.lob) 1.5f else (1.05f - .55f * min(p, 1f)) * (if (st.spin < 0f) 1.12f else 1f)
        val tz = dir * (depth + shake(.06f + .30f * miss + .05f * p)); val tx = st.aim * HW * 1.1f + shake(.07f + .30f * miss + .06f * p)
        send(b, tx, tz, time * (1f - .25f * miss * (if (st.late > 0f) 1f else -1f)).coerceAtLeast(.3f), st.spin)
        // Badly timed strokes lose their height or float: they can find the net or fly long by themselves.
        if (miss > .3f) b.vy += (if (st.late > 0f) -1f else .7f) * miss * 1.1f
    }

    /** Where the ball will be when it reaches the plane z = [z] coming towards it, from now, if nothing touches it: (x, y, seconds). */
    fun reach(b: TourBall, z: Float, limit: Float = 3f): Triple<Float, Float, Float>? {
        val c = TourBall().also { it.x = b.x; it.y = b.y; it.z = b.z; it.vx = b.vx; it.vy = b.vy; it.vz = b.vz; it.spin = b.spin }; var t = 0f; val dt = 1f / 240f
        while (t < limit) { val was = c.z; step(c, dt); t += dt; if ((was - z) * (c.z - z) <= 0f && was != c.z) return Triple(c.x, c.y, t); if (c.y <= R + .001f) return null }
        return null
    }

    /** The rival's stroke: what kind, where to, and whether it goes wrong. [incoming] is how hard the ball came (m/s). */
    fun rival(b: TourBall, s: TourState, incoming: Float, incomingSpin: Float, rng: Random): Pair<String, TourStroke> {
        val k = s.skill; val style = Venues[s.venue].style.let { if (it == TourStyle.ALL) listOf(TourStyle.SPIN, TourStyle.DEFENCE, TourStyle.POWER)[rng.nextInt(3)] else it }
        val high = b.y > TOP + .38f; val hard = ((incoming - 6f) / 8f).coerceIn(0f, 1f); val spun = abs(incomingSpin)
        // How likely a mistake is: more against hard or spun balls, less as the rival gets better.
        val err = (.20f + .45f * hard + .25f * spun) * (1f - k) + .015f
        val wrong = rng.nextFloat() < err
        val aim = ((rng.nextFloat() * 2f - 1f) * (.45f + .5f * k)).let { if (wrong) it * 1.6f + (if (it >= 0) .5f else -.5f) else it }
        val late = if (wrong) (if (rng.nextBoolean()) .24f else -.20f) + rng.nextFloat() * .1f else (rng.nextFloat() - .5f) * .08f * (1f - k)
        return when {
            high && style != TourStyle.DEFENCE && rng.nextFloat() < .45f + .5f * k -> "Smash" to TourStroke(.7f + .3f * k, aim, 0f, smash = true, late = late)
            style == TourStyle.SPIN -> if (rng.nextFloat() < .7f) "Loop" to TourStroke(.55f + .3f * k, aim, .85f, late = late) else "Push" to TourStroke(.25f + .1f * k, aim * .7f, -.8f, late = late)
            style == TourStyle.DEFENCE -> if (rng.nextFloat() < .8f) "Chop" to TourStroke(.62f + .2f * k, aim * .8f, -.95f, late = late) else "Lob" to TourStroke(.92f, aim * .5f, .25f, late = late, lob = true)
            else -> "Drive" to TourStroke(.68f + .28f * k, aim, .35f, late = late)
        }
    }
}

/** One point being played: the ball, who struck it last and what it has touched since, and who won it. */
class TourRally(val server: Int) {
    val ball = TourBall()
    var last = server; var serving = true; val bounces = IntArray(2); var hits = 0; var time = 0f; var netted = false
    var winner = -1; var why = TourWhy.MISSED; var let = false
    /** The serve has not been struck yet: the ball is in the server's hand or in the air from the toss. */
    var waiting = true
    init { val d = if (server == 0) -1f else 1f; ball.x = if (server == 0) .22f else -.22f; ball.z = d * (TableTour.HL + .18f); ball.y = TableTour.TOP + .12f }

    /** Side [who] may strike now. */
    fun canHit(who: Int) = winner < 0 && !let && if (waiting) who == server else (last != who && !serving && bounces[who] == 1)

    fun struck(who: Int) { last = who; waiting = false; hits++; bounces[0] = 0; bounces[1] = 0; netted = false; if (hits > 1) serving = false }

    /** Moves the ball on and applies the rules. Returns what it touched: 1 table, 2 net, 3 floor, 0 nothing. */
    fun step(dt: Float): Int {
        if (winner >= 0 || let || waiting) return 0
        time += dt; val e = TableTour.step(ball, dt); val b = ball
        when (e) {
            1 -> { val side = if (b.z < 0f) 0 else 1
                if (serving) {
                    if (bounces[last] == 0 && bounces[1 - last] == 0) { if (side != last) lose(last, TourWhy.OWN_SIDE) else bounces[side] = 1 }
                    else if (side == last) lose(last, TourWhy.OWN_SIDE)
                    else if (netted) { let = true } else { serving = false; bounces[last] = 0; bounces[side] = 1 }
                } else if (side == last) lose(last, TourWhy.OWN_SIDE)
                else { bounces[side]++; if (bounces[side] >= 2) lose(side, TourWhy.DOUBLE) } }
            2 -> netted = true
            3 -> { val other = 1 - last; if (!serving && bounces[other] >= 1) lose(other, TourWhy.MISSED) else lose(last, if (netted) TourWhy.NET else if (abs(b.x) > TableTour.HW) TourWhy.WIDE else TourWhy.LONG) }
        }
        // A ball that has passed a side's end by far, after bouncing there, was missed.
        if (winner < 0 && !serving) { val other = 1 - last; val far = if (other == 0) b.z < -TableTour.HL - 1.6f else b.z > TableTour.HL + 1.6f; if (far && bounces[other] >= 1) lose(other, TourWhy.MISSED) }
        return e
    }
    private fun lose(who: Int, w: TourWhy) { if (winner >= 0) return; winner = 1 - who; why = w }
}
