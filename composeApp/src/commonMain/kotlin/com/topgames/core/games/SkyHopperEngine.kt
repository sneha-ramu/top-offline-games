package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sky Hopper: a little hopper bounces up and up on clouds and branches. Every landing is a bounce; the player only
 * steers left and right, and going off one side comes back in at the other. Moving clouds drift, dry twigs hold once
 * and fall, springs throw you high, stars are for collecting and a balloon carries you up for a while.
 * A level is a height to reach. Falling below the screen in a level costs a star: a gust of wind lifts you back up.
 * Endless goes on until the first fall. Heights are in metres, the sky is [WIDE] wide; up is +y.
 */
@Serializable data class SkyHopState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val x: Float = HopRules.WIDE / 2, val y: Float = 0f, val vx: Float = 0f, val vy: Float = HopRules.JUMP,
    val top: Float = 0f, val cam: Float = 0f, val time: Float = 0f,
    val broken: List<Int> = emptyList(), val taken: List<Int> = emptyList(),
    val stars: Int = 0, val fails: Int = 0, val balloon: Float = 0f, val safe: Float = 0f, val hops: Int = 0
) { val isUsable get() = level >= 1 && x.isFinite() && y.isFinite() && (endless || top < HopRules.goal(level)) }

/** One platform: [kind] is [HopRules.CLOUD], [HopRules.BRANCH], [HopRules.MOVER] or [HopRules.TWIG]; it may carry a spring, a star or a balloon. */
class HopPlat(val id: Int, val x: Float, val y: Float, val w: Float, val kind: Int, val spring: Boolean, val star: Boolean, val balloon: Boolean, val speed: Float = 0f, val range: Float = 0f, val phase: Float = 0f) {
    fun xAt(time: Float) = if (kind == HopRules.MOVER) HopRules.wrap(x + sin(time * speed + phase) * range) else x
}

enum class HopEvent { HOP, SPRING, CRUMBLE, STAR, BALLOON, POP, FALL, RESCUE, GOAL, OVER, MILESTONE, BREEZE }
class HopHappening(val event: HopEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0)

object HopRules {
    const val WIDE = 10f; const val G = 24f; const val JUMP = 13.2f; const val SPRING = 21f; const val VIEW = 16f; const val BELOW = 4.5f
    const val CLOUD = 0; const val BRANCH = 1; const val MOVER = 2; const val TWIG = 3
    /** How high one bounce carries you. */
    val reach = JUMP * JUMP / (2 * G)
    fun goal(level: Int) = min(800f, 60f + level * 25f)
    fun wrap(x: Float): Float { var v = x % WIDE; if (v < 0f) v += WIDE; return v }
    /** The shortest way from [a] to [b] across the wrapping sky. */
    fun toward(a: Float, b: Float): Float { var d = (b - a) % WIDE; if (d > WIDE / 2) d -= WIDE; if (d < -WIDE / 2) d += WIDE; return d }
    fun hard(level: Int, endless: Boolean, y: Float) = if (endless) y / 70f else (level - 1) * .45f + y / 160f

    fun new(level: Int, endless: Boolean, seed: Int) = SkyHopState(level, endless, if (endless) seed else level * 4243 + 7)

    /** Platforms from the ground up, the same every time for the same seed. Each one is in bounce reach of the last solid one. */
    fun build(seed: Int, level: Int, endless: Boolean, upTo: Float, into: ArrayList<HopPlat>) {
        var y = into.lastOrNull()?.y ?: 0f; var id = into.size; var lastX = into.lastOrNull()?.x ?: WIDE / 2; var lastSolidY = into.lastOrNull { it.kind != TWIG }?.y ?: 0f
        if (into.isEmpty()) { into += HopPlat(id++, WIDE / 2, 0f, WIDE * 1.2f, BRANCH, false, false, false); y = 0f }
        while (y < upTo) {
            // Each platform has its own dice, so building in different steps always gives the same sky.
            val r = Random(seed * 131L + id * 7919L)
            val d = hard(level, endless, y)
            val gap = min(reach * .82f, 1.35f + r.nextFloat() * (.7f + d * .45f))
            y += gap
            val roll = r.nextFloat()
            val twig = d > .6f && roll < min(.28f, .05f + d * .05f) && y - lastSolidY < reach * .9f - .6f
            val mover = !twig && d > .4f && roll < min(.55f, .15f + d * .08f)
            val kind = when { twig -> TWIG; mover -> MOVER; r.nextFloat() < .35f -> BRANCH; else -> CLOUD }
            val w = when (kind) { TWIG -> 1.5f; BRANCH -> max(1.35f, 2.2f - d * .12f); else -> max(1.3f, 2.1f - d * .1f) }
            // Never too far sideways from the last one at the start, anywhere later (the sky wraps).
            val spread = min(WIDE / 2, 2.5f + d * 1.2f)
            val x = wrap(lastX + (r.nextFloat() * 2f - 1f) * spread)
            val spring = kind == CLOUD && r.nextFloat() < min(.12f, .04f + d * .015f)
            val star = !spring && r.nextFloat() < .22f
            val balloon = !spring && !star && kind != TWIG && y > 30f && r.nextFloat() < .025f
            into += HopPlat(id++, x, y, w, kind, spring, star, balloon, if (kind == MOVER) .7f + r.nextFloat() * (.5f + d * .12f) else 0f, if (kind == MOVER) 1.2f + r.nextFloat() * min(2.5f, 1f + d * .3f) else 0f, r.nextFloat() * 6.28f)
            lastX = x; if (kind != TWIG) lastSolidY = y
            // A twig is never the only way up: a solid one comes soon after it.
            if (kind == TWIG) { val y2 = y + .6f + r.nextFloat() * min(.8f, lastSolidY + reach * .9f - y - .6f); val x2 = wrap(x + (if (r.nextBoolean()) 1f else -1f) * (2f + r.nextFloat() * 2f)); into += HopPlat(id++, x2, y2, 1.8f, CLOUD, false, r.nextFloat() < .3f, false); y = y2; lastX = x2; lastSolidY = y2 }
        }
    }
}

class HopRun(start: SkyHopState) {
    var state = start; private set
    val events = ArrayList<HopHappening>()
    var done = false; private set
    var over = false; private set
    /** Where the player's finger or keys want the hopper: a place across the sky, or null to let it drift. */
    var aim: Float? = null
    /** -1, 0 or 1 from the arrow keys. */
    var push = 0
    val plats = ArrayList<HopPlat>()
    private val broken = HashSet(start.broken); private val taken = HashSet(start.taken)
    val goal get() = HopRules.goal(state.level)
    fun isBroken(id: Int) = id in broken
    fun isTaken(id: Int) = id in taken

    fun ensure(upTo: Float) { if ((plats.lastOrNull()?.y ?: -1f) < upTo) HopRules.build(state.seed, state.level, state.endless, upTo + 20f, plats) }

    /** In a level, a hopper left bouncing without getting higher gets a soft breeze towards a higher cloud. */
    private var bestLand = start.y; private var idleHops = 0; private var breeze: HopPlat? = null

    fun step(dt: Float) {
        if (done || over) return
        var s = state; ensure(s.cam + HopRules.VIEW + 4f)
        if (aim != null || push != 0) { breeze = null; idleHops = 0 }
        // Steering: towards the finger, or pushed by keys, or a breeze, with a little drift kept.
        val want = aim ?: breeze?.xAt(s.time)
        var vx = s.vx
        if (want != null) vx = (HopRules.toward(s.x, want) * 11f).coerceIn(-13f, 13f)
        else if (push != 0) vx = (vx + push * 40f * dt).coerceIn(-9f, 9f)
        else vx *= max(0f, 1f - dt * 5f)
        val x = HopRules.wrap(s.x + vx * dt)
        var vy = s.vy; var balloon = max(0f, s.balloon - dt)
        if (balloon > 0f) vy = min(vy + 30f * dt, 9f) else vy -= HopRules.G * dt
        if (s.balloon > 0f && balloon == 0f) events += HopHappening(HopEvent.POP, x, s.y)
        val y0 = s.y; var y = y0 + vy * dt
        var hops = s.hops
        if (vy < 0f && balloon == 0f) {
            for (p in plats) {
                if (p.y > y0 + .01f || p.y < y - .01f || p.id in broken) continue
                val px = p.xAt(s.time)
                if (abs(HopRules.toward(px, x)) > p.w / 2 + .32f) continue
                y = p.y; hops++
                if (p.kind == HopRules.TWIG) { broken += p.id; s = s.copy(broken = s.broken + p.id); vy = HopRules.JUMP; events += HopHappening(HopEvent.CRUMBLE, px, p.y, p.id) }
                else if (p.spring && abs(HopRules.toward(px, x)) < .55f) { vy = HopRules.SPRING; events += HopHappening(HopEvent.SPRING, px, p.y, p.id) }
                else { vy = HopRules.JUMP; events += HopHappening(HopEvent.HOP, x, p.y, p.id) }
                landed(p, s.endless, x)
                break
            }
        }
        // Stars and balloons are taken by passing through them.
        for (p in plats) { if (p.y < y - 2f) continue; if (p.y > y + 2f) break
            if ((p.star || p.balloon) && p.id !in taken) { val px = p.xAt(s.time); val hy = p.y + (if (p.balloon) 1.3f else 1.1f)
                if (abs(HopRules.toward(px, x)) < .7f && abs(hy - y - .4f) < .8f) { taken += p.id; s = s.copy(taken = s.taken + p.id)
                    if (p.star) { s = s.copy(stars = s.stars + 1); events += HopHappening(HopEvent.STAR, px, hy, s.stars) } else { balloon = 2.6f; events += HopHappening(HopEvent.BALLOON, px, hy) } } } }
        val top = max(s.top, y)
        if ((top / 50f).toInt() > (s.top / 50f).toInt()) events += HopHappening(HopEvent.MILESTONE, count = (top / 50f).toInt() * 50)
        val cam = max(s.cam, y - HopRules.BELOW)
        s = s.copy(x = x, y = y, vx = vx, vy = vy, top = top, cam = cam, time = s.time + dt, balloon = balloon, safe = max(0f, s.safe - dt), hops = hops)
        // Below the bottom of the screen.
        if (y < cam - 1.2f) {
            if (s.endless) { over = true; events += HopHappening(HopEvent.FALL, x, y); events += HopHappening(HopEvent.OVER, count = s.top.toInt()) }
            else { s = s.copy(y = cam - 1.2f, vy = HopRules.SPRING * .92f, fails = s.fails + 1, safe = 1.4f); breeze = null; events += HopHappening(HopEvent.RESCUE, x, cam) }
        }
        state = s
        if (state.taken.size > 200) { val low = state.cam - 10f; val keep = state.taken.filter { id -> plats.getOrNull(id)?.let { it.y > low } ?: true }; taken.retainAll(keep.toSet()); state = state.copy(taken = keep) }
        if (state.broken.size > 100) { val low = state.cam - 10f; val keep = state.broken.filter { id -> plats.getOrNull(id)?.let { it.y > low } ?: true }; broken.retainAll(keep.toSet()); state = state.copy(broken = keep) }
        if (!s.endless && s.top >= goal) { done = true; events += HopHappening(HopEvent.GOAL, count = s.stars) }
    }

    /** Counts bounces that gain no height. After five, or on reaching a breeze's cloud without a new best, the breeze
     *  carries the hopper towards the highest cloud a bounce can reach. Touching the screen or keys stops it. */
    private fun landed(p: HopPlat, endless: Boolean, x: Float) {
        val reached = breeze?.let { p.y >= it.y - .05f } ?: false
        if (reached) breeze = null
        if (p.y > bestLand + .2f) { bestLand = p.y; idleHops = 0 } else idleHops++
        if (endless || aim != null || push != 0 || breeze != null) return
        if (idleHops >= 5 || (reached && idleHops > 0)) {
            val up = plats.filter { q -> q.y > p.y + .4f && q.y < p.y + HopRules.reach * .93f && q.id !in broken }.maxWithOrNull(compareBy<HopPlat>({ it.kind != HopRules.TWIG }, { it.y }))
            if (up != null) { breeze = up; events += HopHappening(HopEvent.BREEZE, x, p.y, up.id) }
        }
    }

    fun toState() = state
}
