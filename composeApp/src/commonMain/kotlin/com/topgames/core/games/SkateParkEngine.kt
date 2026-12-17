package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Skateboarding seen from the side, in a halfpipe or along a street. On the ground a tap pumps (halfpipe, best while rolling
 * down a wall) or pops an ollie (street); a swipe forward on the street kicks for speed. In the air swipes do tricks: up a
 * grab, left a kickflip, right a heelflip, down a shove-it. A trick takes a moment; land while it is still turning and you
 * bail. Landing on a rail or a ledge's top grinds it. Tricks chain into a combo whose points are banked once you roll on (in the pipe, at the flat bottom) for a
 * moment without one; a bail loses the combo. Each level has a goal and a minute; the free session has no clock.
 */

enum class SkateMode { PIPE, STREET }
/**
 * The tricks. A swipe in the air picks one by its direction, eight ways round: up grabs (indy), up-left melon, up-right
 * method; left kickflips, right heelflips; down shove-its, down-left varial kickflip, down-right 360 flip.
 * [flips] is how many turns the board rolls along its length (minus for a heelflip), [spins] how many it turns flat.
 */
enum class SkateTrick(val title: String, val points: Int, val time: Float, val flips: Float = 0f, val spins: Float = 0f, val grab: Boolean = false) {
    GRAB("Indy grab", 300, .38f, grab = true), MELON("Melon grab", 350, .40f, grab = true), METHOD("Method air", 450, .46f, grab = true),
    KICKFLIP("Kickflip", 500, .42f, flips = 1f), HEELFLIP("Heelflip", 500, .42f, flips = -1f), SHOVE("Shove-it", 400, .34f, spins = .5f),
    VARIAL("Varial kickflip", 650, .48f, flips = 1f, spins = .5f), TRE("360 flip", 800, .55f, flips = 1f, spins = 1f),
    OLLIE("Ollie", 100, 0f), GRIND("50-50 grind", 0, 0f), AIR("Air", 0, 0f);
    companion object {
        /** The trick a swipe of (dx, dy) asks for, dy down the screen. */
        fun of(dx: Float, dy: Float): SkateTrick {
            val a = atan2(-dy, dx) * 180f / PI.toFloat(); val k = (((a + 360f + 22.5f) % 360f) / 45f).toInt()
            return listOf(HEELFLIP, METHOD, GRAB, MELON, KICKFLIP, VARIAL, SHOVE, TRE)[k.coerceIn(0, 7)]
        }
        val airTricks = listOf(KICKFLIP, HEELFLIP, SHOVE, GRAB, MELON, VARIAL, METHOD, TRE)
    }
}
enum class SkateGoalKind { SCORE, TRICK, COMBO, AIR, GRIND }
enum class SkateEvent { PUMP, POP, LAND, BAIL, TRICK, GRIND_ON, GRIND_OFF, BANK, PUSH, LIP, CLACK }
enum class SkateThingKind { CONE, BOX, RAIL, KICKER, STAIRS }

data class SkateGoal(val kind: SkateGoalKind, val value: Int, val trick: SkateTrick? = null) {
    fun text() = when (kind) {
        SkateGoalKind.SCORE -> "Score ${skateNum(value)} points"
        SkateGoalKind.TRICK -> "Land a ${trick!!.title.lowercase()}"
        SkateGoalKind.COMBO -> "Land a combo of $value tricks"
        SkateGoalKind.AIR -> "Get ${value / 10}.${value % 10} m of air"
        SkateGoalKind.GRIND -> "Grind $value m in one go"
    }
}
fun skateNum(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()

@Serializable
data class SkateState(val level: Int, val endless: Boolean = false, val seed: Int = 1, val best: Int = 0, val sessions: Int = 0, val street: Boolean = false)

class SkateThing(val kind: SkateThingKind, val x: Float, val len: Float, val h: Float)

object Skate {
    const val DT = 1f / 120f
    const val G = 9.8f
    const val SESSION = 60f
    // The halfpipe: flat bottom, two round walls, a little straight wall at the top, and the decks.
    const val FLAT = 2.2f
    const val R = 3.4f
    const val VERT = .35f
    val ARC = (PI / 2).toFloat() * R
    val HALF = FLAT + ARC + VERT
    val LIP_H = R + VERT
    fun mode(level: Int) = if (level % 2 == 1) SkateMode.PIPE else SkateMode.STREET
    fun goal(level: Int): SkateGoal {
        val mode = mode(level); val k = (level - 1) / 2
        return when (k % 4) {
            0 -> SkateGoal(SkateGoalKind.SCORE, 2500 + level * 700)
            1 -> if (mode == SkateMode.PIPE) SkateGoal(SkateGoalKind.AIR, min(28, 8 + level)) else SkateGoal(SkateGoalKind.GRIND, min(14, 3 + level / 2))
            2 -> SkateGoal(SkateGoalKind.TRICK, 0, SkateTrick.airTricks[(level / 2) % 8])
            else -> SkateGoal(SkateGoalKind.COMBO, if (mode == SkateMode.PIPE) min(3, 2 + level / 12) else min(9, 2 + level / 3))
        }
    }
    fun stars(score: Int, level: Int) = when { score >= 9000 + level * 1500 -> 3; score >= 4000 + level * 700 -> 2; else -> 1 }
    /** The halfpipe's shape at a distance [s] along it from the middle: where it is and which way its surface points. */
    fun pipe(s: Float): Triple<Float, Float, Float> {
        val a = abs(s); val sg = if (s < 0f) -1f else 1f
        return when {
            a <= FLAT -> Triple(s, 0f, 0f)
            a <= FLAT + ARC -> { val th = (a - FLAT) / R; Triple(sg * (FLAT + R * sin(th)), R * (1f - cos(th)), sg * th) }
            else -> Triple(sg * (FLAT + R), R + (a - FLAT - ARC), sg * (PI / 2).toFloat())
        }
    }
    fun street(level: Int, seed: Int, from: Float, count: Int): List<SkateThing> {
        val rng = Random(seed); val out = ArrayList<SkateThing>(); var x = from
        for (i in 0 until count) {
            x += 6f + rng.nextFloat() * 5f
            val kind = when (rng.nextInt(10)) { 0, 1 -> SkateThingKind.CONE; 2, 3 -> SkateThingKind.BOX; 4, 5, 6 -> SkateThingKind.RAIL; 7, 8 -> SkateThingKind.KICKER; else -> SkateThingKind.STAIRS }
            val t = when (kind) {
                SkateThingKind.CONE -> SkateThing(kind, x, .35f, .45f)
                SkateThingKind.BOX -> SkateThing(kind, x, 3f + rng.nextFloat() * 2f, .42f)
                SkateThingKind.RAIL -> SkateThing(kind, x, 4f + rng.nextFloat() * 4f, .55f)
                SkateThingKind.KICKER -> SkateThing(kind, x, 1.6f, .55f)
                SkateThingKind.STAIRS -> SkateThing(kind, x, 2.4f, .9f)
            }
            out += t; x += t.len
        }
        return out
    }
}

class SkateSession(val mode: SkateMode, val level: Int, val free: Boolean, seed: Int) {
    // Where the skater is: [s] along the pipe, or [x] along the street; [y] over the ground there.
    var s = -Skate.HALF + .01f; var v = 0f; var x = 0f; var y = 0f; var vy = 0f; var vx = 0f
    var air = false; var airFromLip = 0f; var airTop = 0f; var spin = 0f; var flip = 0f
    var trick: SkateTrick? = null; var trickT = 0f; var grabbing = false
    var grind: SkateThing? = null; var grindFrom = 0f; var grindBest = 0f
    var bailT = 0f; var time = 0f; var over = false
    var score = 0; var combo = 0; var comboPts = 0; var comboTricks = ArrayList<SkateTrick>(); var bankT = 0f
    var bestCombo = 0; var bestAir = 0f; val landed = HashSet<SkateTrick>()
    var lastPump = -9f; var pumpQ = 0f
    val things = ArrayList<SkateThing>(); private var laid = 0f; private var seedNext = seed
    var facing = 1f
    private var lastY = 0f

    init {
        if (mode == SkateMode.PIPE) { s = -Skate.HALF + .05f; v = 3.2f } else { vx = 5.5f; things += Skate.street(level, seed, 6f, 20); laid = things.last().x + things.last().len }
    }

    val clock get() = if (free) time else max(0f, Skate.SESSION - time)
    val bailed get() = bailT > 0f
    val speed get() = if (mode == SkateMode.PIPE) abs(v) else vx

    /** A tap: a pump in the pipe, an ollie on the street; off a rail it pops out of the grind. */
    fun tap(on: (SkateEvent, Float) -> Unit) {
        if (over || bailed) return
        if (mode == SkateMode.PIPE) {
            if (air) return
            // Pumping works by pressing down while rolling down a wall: the steeper the better.
            val (_, _, ang) = Skate.pipe(s); val down = v * sign(s) < 0f && abs(ang) > .15f
            val q = if (down) (abs(ang) / (PI / 2).toFloat()).coerceIn(0f, 1f) else 0f
            if (time - lastPump > .25f) { lastPump = time; pumpQ = q; if (q > 0f) { v += sign(v) * (.55f + 1.05f * q); val (_, hy, _) = Skate.pipe(this.s); val most = sqrt(max(0f, 2f * Skate.G * (Skate.LIP_H + 2.8f) - 2f * Skate.G * hy)); v = sign(v) * min(abs(v), most) }; on(SkateEvent.PUMP, q) }
        } else {
            if (air && grind == null) return
            if (grind != null) endGrind(on)
            vy = 4.6f; air = true; airTop = y; on(SkateEvent.POP, 0f)
            score(SkateTrick.OLLIE)
        }
    }
    /** A swipe: dx, dy the direction (screen: y down). Forward on the street ground kicks for speed. */
    fun swipe(dx: Float, dy: Float, on: (SkateEvent, Float) -> Unit) {
        if (over || bailed) return
        if (!air || grind != null) { if (mode == SkateMode.STREET && grind == null && abs(dx) > abs(dy) && dx > 0f) { vx = min(9.5f, vx + 1.3f); on(SkateEvent.PUSH, vx) } else if (mode == SkateMode.STREET && grind != null) { tap(on); doTrick(dx, dy, on) }; return }
        doTrick(dx, dy, on)
    }
    private fun doTrick(dx: Float, dy: Float, on: (SkateEvent, Float) -> Unit) {
        if (trick != null && trickT < trick!!.time) return
        val t = SkateTrick.of(dx, dy)
        trick = t; trickT = 0f; on(SkateEvent.TRICK, t.ordinal.toFloat())
    }

    private fun score(t: SkateTrick, extra: Int = 0) {
        val repeats = comboTricks.count { it == t }
        val pts = ((t.points + extra) / (1 + repeats)).coerceAtLeast(25)
        comboTricks += t; comboPts += pts; combo = comboTricks.count { it != SkateTrick.OLLIE && it != SkateTrick.AIR } ; bankT = 0f
    }
    private fun bank(on: (SkateEvent, Float) -> Unit) {
        if (comboTricks.isEmpty()) return
        val mult = max(1, combo); val got = comboPts * mult; score += got
        bestCombo = max(bestCombo, combo); on(SkateEvent.BANK, got.toFloat())
        comboTricks.clear(); comboPts = 0; combo = 0
    }
    private fun bail(on: (SkateEvent, Float) -> Unit) {
        bailT = 1.1f; comboTricks.clear(); comboPts = 0; combo = 0; trick = null; grind = null; air = false; vy = 0f; y = max(0f, y); on(SkateEvent.BAIL, 0f)
        if (mode == SkateMode.PIPE) { v = 0f; s = if (abs(s) > Skate.FLAT + Skate.ARC) sign(s) * (Skate.FLAT + Skate.ARC * .6f) else s } else vx = 2f
    }
    private fun land(on: (SkateEvent, Float) -> Unit): Boolean {
        val t = trick
        if (t != null && trickT < t.time * .92f) { bail(on); return false }
        // A grab held longer is worth more.
        if (t != null) { landed += t; score(t, if (t.grab) (trickT * 400).toInt().coerceAtMost(600) else 0) }
        trick = null; trickT = 0f; on(SkateEvent.LAND, if (t != null) t.ordinal + 1f else 0f); return true
    }

    fun step(dt: Float, on: (SkateEvent, Float) -> Unit = { _, _ -> }) {
        if (over) return
        time += dt
        if (!free && time >= Skate.SESSION && !air && grind == null) { bank(on); over = true; return }
        if (bailT > 0f) { bailT -= dt; if (bailT <= 0f && mode == SkateMode.STREET) vx = max(vx, 3.5f); if (mode == SkateMode.PIPE) pipeGround(dt * .5f, on); if (mode == SkateMode.STREET) x += vx * dt * .3f; return }
        if (trick != null) trickT += dt
        if (mode == SkateMode.PIPE) pipe(dt, on) else street(dt, on)
        // A combo banks once the board rolls on: on the street after a moment, in the pipe on reaching the flat bottom.
        if (!air && grind == null && comboTricks.isNotEmpty()) { bankT += dt; if (if (mode == SkateMode.PIPE) abs(this.s) < Skate.FLAT * .5f else bankT > 1.2f) bank(on) }
    }

    // ---------- The halfpipe ----------
    private fun pipeGround(dt: Float, on: (SkateEvent, Float) -> Unit) {
        val (_, _, ang) = Skate.pipe(s)
        v += -Skate.G * sin(ang) * dt; v -= sign(v) * min(abs(v), .15f * dt + .0045f * v * v * dt)
        s += v * dt
        if (abs(s) >= Skate.HALF) {
            if (v * sign(s) > .3f && bailT <= 0f) { air = true; airFromLip = sign(s); y = Skate.LIP_H; vy = abs(v); airTop = y; spin = 0f; on(SkateEvent.LIP, abs(v)) }
            else { s = sign(s) * (Skate.HALF - .01f); v = -v * .2f }
        }
    }
    private fun pipe(dt: Float, on: (SkateEvent, Float) -> Unit) {
        if (!air) { pipeGround(dt, on); facing = if (abs(v) > .1f) sign(v) else facing; return }
        vy -= Skate.G * dt; y += vy * dt; airTop = max(airTop, y); spin = (spin + dt * PI.toFloat() / max(.4f, 2f * (sqrt(2 * max(.1f, airTop - Skate.LIP_H) / Skate.G)))).coerceAtMost(PI.toFloat())
        if (y <= Skate.LIP_H && vy < 0f) {
            air = false; s = airFromLip * (Skate.HALF - .02f); v = -airFromLip * abs(vy); facing = -airFromLip; spin = 0f
            val height = airTop - Skate.LIP_H; bestAir = max(bestAir, height)
            if (land(on)) { if (height > .3f) score(SkateTrick.AIR, (height * 250).toInt()) }
        }
    }

    // ---------- The street ----------
    private fun groundAt(px: Float): Float {
        var g = 0f
        for (t in things) {
            if (t.x > px + 1f) break
            when (t.kind) {
                SkateThingKind.STAIRS -> if (px > t.x) g -= if (px < t.x + t.len) t.h * ((px - t.x) / t.len) else t.h
                SkateThingKind.KICKER -> if (px >= t.x && px <= t.x + t.len) g += t.h * ((px - t.x) / t.len)
                else -> {}
            }
        }
        return g
    }
    /** The street's ground height under the board, everything counted. */
    fun ground(px: Float = x) = groundAt(px)

    private fun street(dt: Float, on: (SkateEvent, Float) -> Unit) {
        vx = max(3.2f, vx - .18f * dt)
        val nx = x + vx * dt
        val g = groundAt(nx)
        val grinding = grind
        if (grinding != null) {
            x = nx; y = g + grinding.h
            if (x > grinding.x + grinding.len) { endGrind(on); air = true; vy = .5f }
            return
        }
        // The things in the way: run into a cone or a box's side and you fall; land on a box or rail and you grind.
        for (t in things) {
            if (t.x > nx + 1f) break; if (t.x + t.len < x - 1f) continue
            val inX = nx >= t.x && nx <= t.x + t.len
            val top = groundAt(t.x) + t.h
            when (t.kind) {
                SkateThingKind.CONE -> if (inX && y < top - .05f) { x = t.x - .05f; bail(on); return }
                SkateThingKind.BOX, SkateThingKind.RAIL -> if (inX) {
                    if (air && vy < 0f && lastY >= top - .02f && y + vy * dt <= top + .05f) { if (land(on)) { grind = t; grindFrom = nx; y = top; vy = 0f; air = false; on(SkateEvent.GRIND_ON, 0f) } else return }
                    else if (t.kind == SkateThingKind.BOX && !air && y < top - .1f && x < t.x) { x = t.x - .05f; bail(on); return }
                }
                else -> {}
            }
        }
        x = nx; lastY = y
        if (air) {
            vy -= Skate.G * dt; y += vy * dt; airTop = max(airTop, y)
            if (y <= g) { y = g; air = false; vy = 0f; bestAir = max(bestAir, airTop - g); land(on) }
        } else {
            // Off the end of a kicker: launched up.
            val slope = (groundAt(nx + .05f) - g) / .05f
            if (y > g + .02f || g < y - .05f) { air = true; vy = 0f; airTop = y } else if (slope > .2f && groundAt(nx + .3f) < g + .05f) { air = true; vy = 3.4f + slope * vx * .5f; airTop = y; y = g; on(SkateEvent.POP, 1f) } else y = g
        }
        if (x > laid - 80f) { seedNext = seedNext * 31 + 3; val more = Skate.street(level, seedNext, laid, 10); things += more; laid = more.last().x + more.last().len; things.removeAll { it.x + it.len < x - 40f } }
    }
    private fun endGrind(on: (SkateEvent, Float) -> Unit) {
        val g = grind ?: return; val len = (x - grindFrom).coerceAtLeast(0f); grindBest = max(grindBest, len)
        grind = null; score(SkateTrick.GRIND, (len * 120).toInt()); on(SkateEvent.GRIND_OFF, len)
        if (g.kind == SkateThingKind.RAIL) Unit
    }

    fun met(goal: SkateGoal) = when (goal.kind) {
        SkateGoalKind.SCORE -> score >= goal.value
        SkateGoalKind.TRICK -> goal.trick!! in landed
        SkateGoalKind.COMBO -> bestCombo >= goal.value
        SkateGoalKind.AIR -> bestAir * 10 >= goal.value
        SkateGoalKind.GRIND -> grindBest >= goal.value
    }
    fun progress(goal: SkateGoal) = when (goal.kind) {
        SkateGoalKind.SCORE -> score / goal.value.toFloat()
        SkateGoalKind.TRICK -> if (goal.trick!! in landed) 1f else 0f
        SkateGoalKind.COMBO -> bestCombo / goal.value.toFloat()
        SkateGoalKind.AIR -> bestAir * 10 / goal.value
        SkateGoalKind.GRIND -> grindBest / goal.value
    }.coerceIn(0f, 1f)

    /** Where the board is on the pipe and its angle, for drawing. */
    fun pipePlace(): Triple<Float, Float, Float> = if (!air) Skate.pipe(s) else Triple(airFromLip * (Skate.FLAT + Skate.R - .25f), y, airFromLip * (PI / 2).toFloat() - airFromLip * spin)
}
