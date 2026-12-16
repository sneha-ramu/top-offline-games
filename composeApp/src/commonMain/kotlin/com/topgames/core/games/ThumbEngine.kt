package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Thumb war. A round ring of radius 1 seen from above; x to the right, y down. Thumb 0 comes in from the bottom,
 * thumb 1 from the top. A player holds a finger down and slides to move their thumb (it follows the slide, not the
 * spot, so the finger never hides it); letting go brings the thumb down where it is. It takes [Thumb.STRIKE] seconds
 * to come down, so a quick rival can slip away. Landing on the other thumb pins it; a pin held for a count of three
 * ([Thumb.COUNT] seconds) wins the bout. The pinned player wriggles free by sliding hard; the one on top holds a finger
 * down to press harder. A miss leaves the thumb on the mat for [Thumb.DOWN] seconds. Best of three bouts.
 * The bout itself is not kept: after a break it starts again.
 */

@Serializable
data class ThumbState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val bout: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1) {
    val winner get() = if (mine >= Thumb.WINS) 0 else if (theirs >= Thumb.WINS) 1 else -1
}

object Thumb {
    const val WINS = 2
    const val RING = .86f
    const val BASE = 1.32f
    const val REACH = 2.05f
    const val SPEED = 4.2f
    const val STRIKE = .36f
    const val DOWN = .42f
    const val PIN = .30f
    const val COUNT = 2.4f
    const val ESCAPE = 4.2f
    const val DT = 1f / 120f
    fun point(s: ThumbState, by: Int) = s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, bout = s.bout + 1)
    fun next(s: ThumbState) = s.copy(mine = 0, theirs = 0, bout = s.bout + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: ThumbState) = if (s.theirs == 0) 3 else 2
    fun skill(level: Int) = 1f - exp(-(level - 1) / 14f)
    fun baseY(who: Int) = if (who == 0) BASE else -BASE
}

enum class ThumbMode { UP, STRIKE, DOWN, PINNED, ON_TOP }
enum class ThumbEvent { STRIKE, LAND, MISS, PIN, COUNT, ESCAPE, WIN }

class ThumbHand(val who: Int) {
    var x = 0f; var y = if (who == 0) .5f else -.5f; var px = x; var py = y
    /** Where the player wants the tip. */
    var tx = x; var ty = y
    var mode = ThumbMode.UP; var timer = 0f
    /** Is a finger down on this side just now. */
    var held = false
    /** How far towards getting free, 0..[Thumb.ESCAPE]. */
    var escape = 0f
    /** For the picture: how high the thumb stands, 0 on the mat, 1 reared up to strike. */
    val rear get() = when (mode) { ThumbMode.STRIKE -> { val k = 1f - timer / Thumb.STRIKE; if (k < .6f) k / .6f else 1f - (k - .6f) / .4f }; ThumbMode.UP -> .35f; else -> 0f }
}

class ThumbBout {
    val h = arrayOf(ThumbHand(0), ThumbHand(1))
    var time = 0f; var pinAt = -1f; var winner = -1; var count = 0

    /** A finger slid by (dx, dy) in ring units: moves the thumb's aim, or wriggles if it is pinned. */
    fun slide(who: Int, dx: Float, dy: Float) {
        val a = h[who]
        if (a.mode == ThumbMode.PINNED) { a.escape += hypot(dx, dy) * if (h[1 - who].held) .55f else 1f; return }
        if (a.mode != ThumbMode.UP) return
        a.tx += dx * 1.15f; a.ty += dy * 1.15f; keep(a, true)
    }

    fun press(who: Int) { h[who].held = true }
    fun release(who: Int, on: (ThumbEvent, Int) -> Unit = { _, _ -> }) {
        val a = h[who]; a.held = false
        if (a.mode == ThumbMode.UP && winner < 0) { a.mode = ThumbMode.STRIKE; a.timer = Thumb.STRIKE; a.tx = a.x; a.ty = a.y; on(ThumbEvent.STRIKE, who) }
    }

    /** Keeps an aim (or a tip) on the ring and within reach of its hand. */
    private fun keep(a: ThumbHand, aim: Boolean) {
        var x = if (aim) a.tx else a.x; var y = if (aim) a.ty else a.y
        val r = hypot(x, y); if (r > Thumb.RING) { x *= Thumb.RING / r; y *= Thumb.RING / r }
        val by = Thumb.baseY(a.who); val d = hypot(x, y - by); if (d > Thumb.REACH) { x *= Thumb.REACH / d; y = by + (y - by) * Thumb.REACH / d }
        // A thumb cannot fold back past its own knuckle.
        if (a.who == 0 && y > .62f) y = .62f; if (a.who == 1 && y < -.62f) y = -.62f
        if (aim) { a.tx = x; a.ty = y } else { a.x = x; a.y = y }
    }

    fun step(dt: Float, on: (ThumbEvent, Int) -> Unit = { _, _ -> }) {
        time += dt
        for (a in h) { a.px = a.x; a.py = a.y }
        if (winner >= 0) return
        for (a in h) {
            val b = h[1 - a.who]
            when (a.mode) {
                ThumbMode.UP -> { val dx = a.tx - a.x; val dy = a.ty - a.y; val d = hypot(dx, dy); val most = Thumb.SPEED * dt
                    if (d > 1e-5f) { val k = min(1f, most / d); a.x += dx * k; a.y += dy * k }
                    keep(a, false) }
                ThumbMode.STRIKE -> { a.timer -= dt; if (a.timer <= 0f) {
                    // Down it comes. On the other thumb: a pin. On the mat: a miss.
                    if (hypot(b.x - a.x, b.y - a.y) < Thumb.PIN && b.mode != ThumbMode.ON_TOP) {
                        a.mode = ThumbMode.ON_TOP; b.mode = ThumbMode.PINNED; b.escape = 0f; b.timer = 0f; pinAt = time; count = 0; on(ThumbEvent.LAND, a.who); on(ThumbEvent.PIN, a.who)
                    } else { a.mode = ThumbMode.DOWN; a.timer = Thumb.DOWN; on(ThumbEvent.MISS, a.who) } } }
                ThumbMode.DOWN -> { a.timer -= dt; if (a.timer <= 0f) { a.mode = ThumbMode.UP; a.tx = a.x; a.ty = a.y } }
                ThumbMode.PINNED -> {
                    if (a.escape >= Thumb.ESCAPE) {
                        // Free: the pinned thumb springs up, the one on top is thrown off balance.
                        a.mode = ThumbMode.UP; a.escape = 0f; val back = if (a.who == 0) .25f else -.25f; a.ty = a.y + back; a.tx = a.x
                        b.mode = ThumbMode.DOWN; b.timer = Thumb.DOWN * .8f; pinAt = -1f; on(ThumbEvent.ESCAPE, a.who)
                    } else {
                        // The one on top follows the pinned tip, pressing it into the mat.
                        b.x += (a.x - b.x) * min(1f, dt * 20f); b.y += (a.y - b.y) * min(1f, dt * 20f)
                        a.escape = max(0f, a.escape - dt * .35f)
                        val n = ((time - pinAt) / (Thumb.COUNT / 3f)).toInt()
                        if (n > count) { count = n; if (n >= 3) { winner = b.who; on(ThumbEvent.WIN, b.who) } else on(ThumbEvent.COUNT, n) }
                    }
                }
                ThumbMode.ON_TOP -> {}
            }
        }
    }

    /** How far the pin has run, 0..1, or -1 with no pin. */
    val pinned get() = if (pinAt < 0f) -1f else ((time - pinAt) / Thumb.COUNT).coerceIn(0f, 1f)
}

/** The computer: circles out of reach, darts in to strike, slips away from a strike it sees in time, and wriggles when pinned. */
class ThumbBot(private val me: Int, private val k: Float, seed: Int) {
    private val rng = Random(seed); private var plan = .8f + (1f - k) * .9f; private var circle = if (rng.nextBoolean()) 1f else -1f; private var attacking = false; private var seen = -1f; private var dodged = false
    /** Seconds the computer takes to see a strike coming. Longer than [Thumb.STRIKE] at the start, so it hardly ever dodges. */
    val react = .46f - .30f * k
    fun drive(b: ThumbBout, dt: Float, on: (ThumbEvent, Int) -> Unit = { _, _ -> }) {
        val a = b.h[me]; val o = b.h[1 - me]; if (b.winner >= 0) return
        when (a.mode) {
            ThumbMode.PINNED -> { val rate = (.9f + 2.4f * k) * (.7f + .6f * rng.nextFloat()); b.slide(me, rate * dt, 0f); return }
            ThumbMode.ON_TOP -> { a.held = rng.nextFloat() < .2f + .75f * k; return }
            ThumbMode.UP -> {}
            else -> return
        }
        a.held = true
        val d = hypot(o.x - a.x, o.y - a.y)
        // A strike is coming close: slip away once it is seen, if there is time.
        if (o.mode == ThumbMode.STRIKE && d < Thumb.PIN * 1.6f) {
            if (seen < 0f) seen = b.time
            if (!dodged && b.time - seen >= react) { dodged = true; val ax = a.x - o.x; val ay = a.y - o.y; val l = hypot(ax, ay).coerceAtLeast(.01f); a.tx = a.x + ax / l * .6f + (rng.nextFloat() - .5f) * .2f; a.ty = a.y + ay / l * .6f; attacking = false }
            return
        } else { seen = -1f; dodged = false }
        plan -= dt
        // A thumb left on the mat is a gift.
        if (o.mode == ThumbMode.DOWN && rng.nextFloat() < dt * (1f + 5f * k)) attacking = true
        if (!attacking && plan <= 0f) { attacking = true; plan = .6f + rng.nextFloat() * (1.6f - k) }
        if (attacking) {
            // Aim where the rival will be a moment from now, a little off at first.
            val lead = .05f + .12f * k; val vx = (o.x - o.px) / dt; val vy = (o.y - o.py) / dt
            val miss = (1f - k) * .16f
            a.tx = o.x + vx * lead + (rng.nextFloat() - .5f) * miss; a.ty = o.y + vy * lead + (rng.nextFloat() - .5f) * miss
            if (d < Thumb.PIN * (.62f - .2f * k)) { b.release(me, on); attacking = false; plan = .5f + rng.nextFloat() * (1.4f - .8f * k) }
            else if (plan < -1.6f) { attacking = false; plan = .4f }
        } else {
            // Circle round the rival, just out of reach.
            val ang = atan2(a.y - o.y, a.x - o.x) + circle * dt * (1.2f + 1.4f * k); val keep = Thumb.PIN * (1.9f + .4f * rng.nextFloat())
            a.tx = o.x + cos(ang) * keep; a.ty = o.y + sin(ang) * keep
            if (rng.nextFloat() < dt * .4f) circle = -circle
        }
    }
    companion object { fun mix(level: Int, header: Int) = min(1f, max(0f, Thumb.skill(level) + (header - 1) * .14f)) }
}
