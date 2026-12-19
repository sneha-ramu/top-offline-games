package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Sumo. A ring of radius [Sumo.RING] metres seen from above; x to the right, y down the screen.
 * Wrestler 0 starts below the middle, wrestler 1 above. Each one has two moves: Push (hold to gather, let go to
 * charge; holding also braces against a charge) and Step (a quick step to the side). The first whose middle leaves the
 * ring loses the bout; best of three bouts wins the match. The bout itself is not saved: after a break it starts again.
 */

@Serializable
data class SumoState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val bout: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1) {
    val winner get() = if (mine >= Sumo.WINS) 0 else if (theirs >= Sumo.WINS) 1 else -1
}

object Sumo {
    const val WINS = 2
    const val RING = 2.3f
    const val BODY = .46f
    const val DT = 1f / 120f
    const val GATHER = .85f
    fun point(s: SumoState, by: Int) = s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, bout = s.bout + 1)
    fun next(s: SumoState) = s.copy(mine = 0, theirs = 0, bout = s.bout + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: SumoState) = if (s.theirs == 0) 3 else 2
    /** The rival's weight and strength next to yours, by level: a little heavier as you go. */
    fun rivalMass(level: Int) = 1f + min(.35f, (level - 1) * .025f)
    /** How wise the computer is, 0 to 1: it learns to read a brace slowly over many levels. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 11f)
}

enum class SumoMove { NONE, GATHER, CHARGE, STEP, REEL }
enum class SumoEvent { CHARGE, STEP, CLASH, SHOVE, TEETER, OUT }

class SumoBody(var x: Float, var y: Float, val mass: Float) {
    var vx = 0f; var vy = 0f; var px = x; var py = y
    var move = SumoMove.NONE; var timer = 0f; var gather = 0f; var cool = 0f; var stepSide = 1f
    /** For the picture: which way the body faces, how much it is squashed by a hit, how near the edge it teeters. */
    var face = 0f; var squash = 0f; var teeter = 0f
    /** What the player or the computer asks for this step. */
    var hold = false; var step = false

    // Pose values are visual only. They never drive collision, input or scoring.
    var reach = 0f
        private set
    var stance = 0f
        private set
    var recoil = 0f
        private set
    var stride = 0f
        private set
    var travel = 0f
        private set

    internal fun updatePose(dt: Float) {
        val speed = hypot(vx, vy)
        val blend = 1f - exp(-18f * dt)
        val extension = when (move) {
            SumoMove.CHARGE -> 1f
            SumoMove.GATHER -> gather * .45f
            else -> 0f
        }
        reach += (extension - reach) * blend
        val squat = when (move) {
            SumoMove.GATHER -> .12f + .15f * gather
            SumoMove.CHARGE -> .11f
            SumoMove.REEL -> -.04f
            else -> .035f
        }
        stance += (squat - stance) * blend
        recoil += ((if (move == SumoMove.REEL) 1f else 0f) - recoil) * blend
        stride += ((speed * 1.4f).coerceAtMost(1f) - stride) * blend
        travel += min(2.8f, speed) * dt
    }
}

class SumoBout(val masses: FloatArray = floatArrayOf(1f, 1f)) {
    val w = arrayOf(SumoBody(-.95f, 0f, masses[0]), SumoBody(.95f, 0f, masses[1]).apply { face = kotlin.math.PI.toFloat() })
    var time = 0f; var loser = -1; var outAt = 0f
    private var wasTeeter = BooleanArray(2)

    fun step(dt: Float, on: (SumoEvent, Int, Float) -> Unit = { _, _, _ -> }) {
        time += dt
        for (i in 0..1) {
            val a = w[i]; val b = w[1 - i]; a.px = a.x; a.py = a.y
            val dx = b.x - a.x; val dy = b.y - a.y; val d = max(.001f, hypot(dx, dy)); val nx = dx / d; val ny = dy / d
            a.face = atan2(ny, nx); a.cool = max(0f, a.cool - dt); a.squash = max(0f, a.squash - dt * 3f)
            if (loser >= 0) { a.hold = false; a.step = false }
            when (a.move) {
                SumoMove.CHARGE, SumoMove.STEP, SumoMove.REEL -> { a.timer -= dt; if (a.timer <= 0f) a.move = SumoMove.NONE }
                else -> {}
            }
            if (a.move == SumoMove.NONE || a.move == SumoMove.GATHER) {
                if (a.step && a.cool <= 0f) {
                    // Step towards the middle of the ring if near the edge, or else across the line of the rival.
                    val tx = -ny; val ty = nx; val r = hypot(a.x, a.y); var side = a.stepSide
                    if (r > Sumo.RING * .45f) side = if ((tx * -a.x + ty * -a.y) > 0f) 1f else -1f else a.stepSide = -a.stepSide
                    a.vx += tx * side * 3.6f - nx * .4f; a.vy += ty * side * 3.6f - ny * .4f; a.move = SumoMove.STEP; a.timer = .28f; a.cool = .55f; a.gather = 0f
                    on(SumoEvent.STEP, i, 0f)
                } else if (a.hold) {
                    a.move = SumoMove.GATHER; a.gather = min(1f, a.gather + dt / Sumo.GATHER)
                } else if (a.move == SumoMove.GATHER) {
                    // Let go: charge at the rival, harder for a longer gather.
                    val p = (2.3f + 3.4f * a.gather) / sqrt(a.mass); a.vx += nx * p; a.vy += ny * p; a.move = SumoMove.CHARGE; a.timer = .34f; a.cool = .25f
                    on(SumoEvent.CHARGE, i, a.gather); a.gather = 0f
                }
            }
            a.step = false
            // Walk in to meet the rival when apart.
            if (a.move == SumoMove.NONE && d > Sumo.BODY * 2.1f && loser < 0) { a.vx += nx * 1.4f * dt; a.vy += ny * 1.4f * dt }
            // Gathering, a wrestler still shuffles forward, so two who crouch apart close in.
            if (a.move == SumoMove.GATHER && d > Sumo.BODY * 2.05f && loser < 0) { a.vx += nx * 4.5f * dt; a.vy += ny * 4.5f * dt }
            // Feet grip the clay; much less in the middle of a charge or a step.
            val grip = when (a.move) { SumoMove.CHARGE -> 1.6f; SumoMove.STEP -> 3.5f; SumoMove.REEL -> 2.2f; SumoMove.GATHER -> 8f; else -> 5.5f }
            val k = exp(-grip * dt); a.vx *= k; a.vy *= k
        }
        for (a in w) { a.x += a.vx * dt; a.y += a.vy * dt }
        // Bodies meet.
        val a = w[0]; val b = w[1]; val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val touch = Sumo.BODY * 2
        if (d < touch && d > 1e-4f) {
            val nx = dx / d; val ny = dy / d; val ma = a.mass; val mb = b.mass
            val into = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny
            if (into > 0f) {
                // Who carries the weight: a charge hits hard; a body gathering braces and gives less ground.
                val pa = if (a.move == SumoMove.CHARGE) 1.25f else 1f; val pb = if (b.move == SumoMove.CHARGE) 1.25f else 1f
                val ra = if (a.move == SumoMove.GATHER) .5f else 1f; val rb = if (b.move == SumoMove.GATHER) .5f else 1f
                val j = into * (1f + .55f) / (1f / ma + 1f / mb)
                // Charging into a rival braced low and ready throws the charger back.
                val ca = if (a.move == SumoMove.CHARGE && b.move == SumoMove.GATHER && b.gather > .5f) 1.2f + .5f * b.gather else 1f
                val cb = if (b.move == SumoMove.CHARGE && a.move == SumoMove.GATHER && a.gather > .5f) 1.2f + .5f * a.gather else 1f
                val ja = j / ma * pb * ra * ca; val jb = j / mb * pa * rb * cb
                if (ca > 1f && into > 2.5f) { a.move = SumoMove.REEL; a.timer = .35f }
                if (cb > 1f && into > 2.5f) { b.move = SumoMove.REEL; b.timer = .35f }
                a.vx -= nx * ja; a.vy -= ny * ja; b.vx += nx * jb; b.vy += ny * jb
                if (into > 2.2f) { a.squash = min(1f, into * .2f); b.squash = min(1f, into * .2f); on(SumoEvent.CLASH, if (a.move == SumoMove.CHARGE) 0 else 1, into) }
                // A charge knocks a standing body off balance; one that braces only gives ground, unless the hit is huge.
                if (into > 1.2f) { if (a.move == SumoMove.CHARGE && b.move != SumoMove.CHARGE) { if (b.move != SumoMove.GATHER || into > 4.5f) { b.move = SumoMove.REEL; b.timer = .3f; b.gather = 0f } else b.gather *= .5f; on(SumoEvent.SHOVE, 1, into) }
                    if (b.move == SumoMove.CHARGE && a.move != SumoMove.CHARGE) { if (a.move != SumoMove.GATHER || into > 4.5f) { a.move = SumoMove.REEL; a.timer = .3f; a.gather = 0f } else a.gather *= .5f; on(SumoEvent.SHOVE, 0, into) } }
            }
            // Leaning on each other: the one who pushes harder drives the other back.
            val fa = (if (a.move == SumoMove.GATHER) .9f + 1.1f * a.gather else .55f) * a.mass; val fb = (if (b.move == SumoMove.GATHER) .9f + 1.1f * b.gather else .55f) * b.mass
            val drive = (fa - fb) * .9f * Sumo.DT; a.vx += nx * drive; a.vy += ny * drive; b.vx += nx * drive; b.vy += ny * drive
            val over = (touch - d) / 2; a.x -= nx * over; a.y -= ny * over; b.x += nx * over; b.y += ny * over
        }
        for ((i, s) in w.withIndex()) {
            s.updatePose(dt)
            val r = hypot(s.x, s.y); s.teeter = ((r - (Sumo.RING - .45f)) / .45f).coerceIn(0f, 1f)
            if (s.teeter > .5f && !wasTeeter[i]) on(SumoEvent.TEETER, i, s.teeter); wasTeeter[i] = s.teeter > .5f
            if (loser < 0 && r > Sumo.RING) { loser = i; outAt = time; on(SumoEvent.OUT, i, r) }
        }
    }
}

/** The computer: gathers when the rival is close, charges when it feels the moment, steps aside from a charge near the edge. */
class SumoBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var wait = .4f; private var want = .6f; private var seen = -1f; private var holdFor = 0f; private var held = 0f; private var smart = false
    fun drive(bout: SumoBout, dt: Float) {
        val a = bout.w[me]; val b = bout.w[1 - me]; a.hold = false; a.step = false
        if (bout.loser >= 0) return
        wait -= dt
        val d = hypot(b.x - a.x, b.y - a.y); val myEdge = hypot(a.x, a.y) / Sumo.RING; val theirEdge = hypot(b.x, b.y) / Sumo.RING
        // A charge is coming.
        if (b.move == SumoMove.CHARGE && seen < 0f) seen = bout.time
        if (b.move != SumoMove.CHARGE) seen = -1f
        val react = .32f - .22f * k
        if (seen >= 0f && bout.time - seen > react && a.cool <= 0f && a.move != SumoMove.REEL) {
            val dodge = (myEdge > .5f) && rng.nextFloat() < .35f + .6f * k
            if (dodge) { a.step = true; seen = 1e9f; return }
            if (rng.nextFloat() < .4f + .5f * k) { a.hold = true; holdFor = .3f; return }
            seen = 1e9f
        }
        if (holdFor > 0f) { holdFor -= dt; a.hold = true; return }
        if (wait > 0f) return
        if (a.move == SumoMove.GATHER) {
            // A wise wrestler lets go when the rival is caught standing tall or near the straw; a plain one when it feels ready.
            val open = b.move == SumoMove.NONE || b.move == SumoMove.REEL || b.move == SumoMove.STEP || b.move == SumoMove.CHARGE && b.timer < .22f
            held += dt
            val enough = if (smart) (open && a.gather > .4f) || (d < Sumo.BODY * 2.15f && theirEdge > .6f && a.gather > .35f) || held > 1.3f + want
                else a.gather >= want || (d < Sumo.BODY * 2.15f && theirEdge > .55f && a.gather > .35f)
            if (enough && d < 2.5f) { a.hold = false; wait = (.35f + rng.nextFloat() * .6f) * (1f - .75f * k); want = .35f + rng.nextFloat() * .6f; held = 0f; smart = rng.nextFloat() < k } else a.hold = true
            return
        }
        if (d < 2.0f && a.cool <= 0f) a.hold = true
    }
    companion object { fun mix(level: Int, header: Int) = min(1f, max(0f, Sumo.skill(level) + (header - 1) * .14f)) }
}
