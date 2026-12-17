package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Koi Pond: what the player is doing (the gentle task of this level and how far along) and the things that stay in the pond:
 * lanterns and lotus buds. The water, the fish, the petals and the rain live in [KoiPondWorld]; they are not saved.
 * Places are kept as parts of the pond, 0..1 across and down, so the pond can change shape when the phone turns.
 */
@Serializable
data class KoiPondState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** -1 free play (Endless), 0 feed the koi, 1 light the lanterns, 2 gather the koi, 3 wake the lotus. */
    val task: Int = 0,
    val goal: Int = 5,
    val done: Int = 0,
    val koi: Int = 4,
    /** -1 follows the level and the look of the app; 0 day, 1 dusk, 2 night when the player picked one. */
    val skyPick: Int = -1,
    val rain: Boolean = false,
    /** Taps drop food instead of only making ripples. */
    val food: Boolean = false,
    val targets: List<KoiPondTarget> = emptyList(),
    /** Ripples made by hand, for the score. */
    val ripples: Int = 0,
    /** Endless: every fish fed, lantern lit and flower woken. */
    val moments: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = task in -1..3 && koi in 1..9 && goal >= 0 && done >= 0 && targets.all { it.x in 0f..1f && it.y in 0f..1f }
}

/** A lantern (needs one ripple) or a lotus bud (needs two) floating at a place in the pond. */
@Serializable
data class KoiPondTarget(val x: Float, val y: Float, val stage: Int = 0, val lotus: Boolean = false) {
    val need get() = if (lotus) 2 else 1
    val woken get() = stage >= need
}

object KoiPond {
    val Tasks = listOf("Feed the koi", "Light the lanterns", "Gather the koi", "Wake the lotus")
    val Steps = listOf("Tap the water to drop food, the koi will come and eat.", "Tap near a lantern: the ripple lights it.",
        "Hold a finger in the water until every koi swims to it.", "Ripples rock the buds. Two ripples open a flower.")
    val SkyNames = listOf("Day", "Dusk", "Night")

    fun taskOf(level: Int) = (level - 1).mod(4)
    private fun round(level: Int) = (level - 1) / 4
    fun koiFor(level: Int) = 4 + minOf(round(level), 4)
    fun goalFor(level: Int) = when (taskOf(level)) {
        0 -> minOf(5 + 2 * round(level), 15)
        1 -> minOf(3 + round(level), 8)
        2 -> minOf(1 + round(level) / 2, 3)
        else -> minOf(3 + round(level), 8)
    }
    /** The sky a level wants: two levels of day, two of dusk, two of night, and round again. A dark app never shows bright noon. */
    fun skyFor(level: Int, dark: Boolean) = (((level - 1) / 2) % 3).let { if (dark && it == 0) 1 else it }
    fun skyOf(s: KoiPondState, dark: Boolean) = if (s.skyPick in 0..2) s.skyPick else if (s.endless) (if (dark) 2 else 0) else skyFor(s.level, dark)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1): KoiPondState {
        if (endless) return KoiPondState(level = 1, endless = true, task = -1, goal = 0, koi = 7, food = false, seed = seed,
            targets = place(seed, 3, false) + place(seed + 7, 2, true))
        val task = taskOf(level); val goal = goalFor(level)
        val targets = when (task) { 1 -> place(seed, goal, false); 3 -> place(seed, goal, true); else -> emptyList() }
        return KoiPondState(level, false, task, goal, 0, koiFor(level), food = task == 0, targets = targets, seed = seed)
    }

    /** Spots spread over the pond, away from the edge and from each other. */
    fun place(seed: Int, n: Int, lotus: Boolean): List<KoiPondTarget> {
        val r = Random(seed * 31 + if (lotus) 5 else 1); val out = ArrayList<KoiPondTarget>()
        var tries = 0
        while (out.size < n && tries < 2000) {
            tries++
            val x = .16f + r.nextFloat() * .68f; val y = .14f + r.nextFloat() * .72f
            val gap = if (tries < 900) .24f else .12f
            // Keep clear of the blossom branch at the top and the reeds and stone lantern in the bottom corners.
            if (tries < 1500 && ((y < .32f && x < .7f) || (y > .76f && (x < .24f || x > .76f)))) continue
            if (out.all { hypot(it.x - x, it.y - y) > gap }) out += KoiPondTarget(x, y, 0, lotus)
        }
        while (out.size < n) out += KoiPondTarget(.2f + .6f * r.nextFloat(), .2f + .6f * r.nextFloat(), 0, lotus)
        return out
    }

    fun won(s: KoiPondState) = !s.endless && s.goal > 0 && s.done >= s.goal

    /** Ripple [power] reached target [i]: lanterns light, buds open a little. Returns the new state and whether it changed. */
    fun rock(s: KoiPondState, i: Int): KoiPondState {
        val t = s.targets.getOrNull(i) ?: return s
        if (t.woken) return s
        val n = t.copy(stage = t.stage + 1); val list = s.targets.toMutableList().also { it[i] = n }
        val counts = n.woken && (s.task == (if (n.lotus) 3 else 1) || s.endless)
        return s.copy(targets = list, done = if (counts && !s.endless) minOf(s.done + 1, s.goal) else s.done, moments = if (n.woken) s.moments + 1 else s.moments)
    }

    fun fed(s: KoiPondState) = s.copy(done = if (s.task == 0 && !s.endless) minOf(s.done + 1, s.goal) else s.done, moments = s.moments + 1)
    fun gathered(s: KoiPondState) = s.copy(done = if (s.task == 2 && !s.endless) minOf(s.done + 1, s.goal) else s.done, moments = s.moments + 1)

    /** Endless: when every lantern and flower is awake, a fresh set floats in. */
    fun refill(s: KoiPondState): KoiPondState {
        if (!s.endless || s.targets.any { !it.woken }) return s
        val seed = s.seed + 1
        return s.copy(seed = seed, targets = place(seed, 3, false) + place(seed + 7, 2, true))
    }

    fun stars(s: KoiPondState) = 3
    fun score(s: KoiPondState) = s.done * 10 + s.ripples.coerceAtMost(200) / 4 + s.moments
}

// ==================== THE LIVING POND ====================

/** One ring of waves spreading from where the water was touched. */
class KoiRipple(val x: Float, val y: Float, val power: Float, var age: Float = 0f) {
    /** Which targets this ripple has already rocked, so one ring counts once. */
    var touched = 0L
}

class KoiFish(var x: Float, var y: Float, var heading: Float, val kind: Int, val length: Float) {
    var speed = .9f; var depth = .5f; var wantDepth = .5f; var phase = 0f; var scare = 0f; var turnBias = 0f; var wander = 0f
    var gulp = 0f; var happy = 0f
    /** The spine from the nose back to the tail, x and y in pairs. */
    val spine = FloatArray(KoiPondWorld.SPINE * 2)
}

class KoiPellet(var x: Float, var y: Float, var age: Float = 0f, var eaten: Boolean = false)
class KoiPetal(var x: Float, var y: Float, var z: Float, val spin: Float, var turn: Float, var age: Float = 0f, var vx: Float = 0f, var vy: Float = 0f, val tint: Int = 0)
class KoiPad(val ax: Float, val ay: Float, val r: Float, val turn: Float, val flower: Int) { var x = ax; var y = ay; var bob = 0f }
class KoiFly(val seed: Float) { var x = 0f; var y = 0f; var glow = 0f }
/** A drop thrown up by a touch: it flies, falls back and leaves its own little ring. */
class KoiSpray(var x: Float, var y: Float, var z: Float, val vx: Float, val vy: Float, var vz: Float)

/** Something the screen should hear or show once. */
sealed class KoiPondEvent(val x: Float, val y: Float) {
    class Bite(x: Float, y: Float) : KoiPondEvent(x, y)
    class Woke(x: Float, y: Float, val index: Int, val lotus: Boolean, val full: Boolean) : KoiPondEvent(x, y)
    class Gathered(x: Float, y: Float) : KoiPondEvent(x, y)
    class Splash(x: Float, y: Float) : KoiPondEvent(x, y)
    class Rise(x: Float, y: Float) : KoiPondEvent(x, y)
    class Petal(x: Float, y: Float) : KoiPondEvent(x, y)
}

/**
 * The pond itself. Units: the shorter side of the pond is [SHORT] long; x across, y down. The water height at a place is the
 * sum of all rings: a short train of waves that travels outward, widens and fades, so rings that meet add up and cancel.
 */
class KoiPondWorld(var w: Float, var h: Float, koiCount: Int, seed: Int = 1) {
    companion object {
        const val SHORT = 10f
        const val SPINE = 9
        const val SPEED = 2.3f
        const val LIFE = 4.2f
        const val WAVE = .95f
        /** How far from the edge the water starts. */
        const val RIM = .55f
        fun sized(ratio: Float, koi: Int, seed: Int = 1) = if (ratio >= 1f) KoiPondWorld(SHORT * ratio, SHORT, koi, seed) else KoiPondWorld(SHORT, SHORT / ratio, koi, seed)
    }

    val rng = Random(seed)
    val ripples = ArrayList<KoiRipple>()
    val koi = ArrayList<KoiFish>()
    val pellets = ArrayList<KoiPellet>()
    val petals = ArrayList<KoiPetal>()
    val pads = ArrayList<KoiPad>()
    val flies = List(14) { KoiFly(it * 1.618f + rng.nextFloat()) }
    val events = ArrayList<KoiPondEvent>()
    val spray = ArrayList<KoiSpray>()
    var time = 0f
    var rain = false; var petalsFall = true; var nightFlies = 0
    /** Where a finger rests in the water, or null. */
    var finger: Pair<Float, Float>? = null
    var fingerHeld = 0f
    var gatherTime = 0f; var gatherArmed = true; var gatherTask = false
    private var rainLeft = 0f; private var petalLeft = 2f
    /** Targets in pond units; the screen keeps them in step with the saved state. */
    var targets: List<KoiPondTarget> = emptyList()

    init { setKoi(koiCount); makePads(seed) }

    fun setKoi(n: Int) {
        while (koi.size > n) koi.removeAt(koi.lastIndex)
        while (koi.size < n) {
            val i = koi.size; val x = w * (.25f + .5f * rng.nextFloat()); val y = h * (.25f + .5f * rng.nextFloat())
            val f = KoiFish(x, y, rng.nextFloat() * 6.28f, i % 6, 1.9f + rng.nextFloat() * .7f + (if (i % 4 == 0) .4f else 0f))
            f.phase = rng.nextFloat() * 6.28f; f.depth = .3f + .5f * rng.nextFloat(); f.wantDepth = f.depth; f.wander = rng.nextFloat() * 100f
            for (k in 0 until SPINE) { f.spine[k * 2] = x - cos(f.heading) * k * f.length / (SPINE - 1); f.spine[k * 2 + 1] = y - sin(f.heading) * k * f.length / (SPINE - 1) }
            koi += f
        }
    }

    private fun makePads(seed: Int) {
        val r = Random(seed * 3 + 11); pads.clear()
        val spots = listOf(.18f to .22f, .80f to .16f, .86f to .62f, .14f to .70f, .62f to .88f, .30f to .48f, .72f to .40f)
        for ((k, s) in spots.withIndex()) {
            if (k >= 5 && r.nextFloat() < .4f) continue
            pads += KoiPad(s.first + (r.nextFloat() - .5f) * .06f, s.second + (r.nextFloat() - .5f) * .06f, .55f + r.nextFloat() * .55f, r.nextFloat() * 360f, if (r.nextFloat() < .38f) 1 + r.nextInt(2) else 0)
        }
    }

    fun resize(nw: Float, nh: Float) {
        if (abs(nw - w) < .01f && abs(nh - h) < .01f) return
        val sx = nw / w; val sy = nh / h
        for (f in koi) { f.x *= sx; f.y *= sy; for (k in 0 until SPINE) { f.spine[k * 2] *= sx; f.spine[k * 2 + 1] *= sy } }
        for (p in pellets) { p.x *= sx; p.y *= sy }
        for (p in petals) { p.x *= sx; p.y *= sy }
        ripples.clear(); w = nw; h = nh
    }

    // -------------------- WATER --------------------

    /** How high the water stands at a place, about -1..1. */
    fun heightAt(x: Float, y: Float): Float {
        var sum = 0f
        for (r in ripples) {
            val d = hypot(x - r.x, y - r.y); val s = d - SPEED * r.age
            val spread = .30f + .22f * r.age; if (s * s > spread * 9f) continue
            val env = r.power * exp(-r.age * .55f) / sqrt(1f + d * .6f)
            sum += env * exp(-(s * s) / spread) * cos(s * 2f * PI.toFloat() / WAVE)
        }
        return sum
    }
    fun slopeAt(x: Float, y: Float): Pair<Float, Float> { val e = .12f; return (heightAt(x + e, y) - heightAt(x - e, y)) / (2 * e) to (heightAt(x, y + e) - heightAt(x, y - e)) / (2 * e) }

    fun inside(x: Float, y: Float, slack: Float = 0f) = x > RIM - slack && y > RIM - slack && x < w - RIM + slack && y < h - RIM + slack

    fun drop(x: Float, y: Float, power: Float = 1f) {
        if (ripples.size > 40) ripples.removeAt(0)
        ripples += KoiRipple(x.coerceIn(RIM, w - RIM), y.coerceIn(RIM, h - RIM), power)
    }

    /** A tap: a ring, and fish right there dart away. With food on, a few pellets land instead and nobody is frightened. */
    fun tap(x: Float, y: Float, food: Boolean) {
        if (!inside(x, y, .3f)) return
        drop(x, y, if (food) .55f else 1f)
        if (!food) repeat(5 + rng.nextInt(3)) { val a = rng.nextFloat() * 6.28f; val v = .5f + rng.nextFloat() * .9f; if (spray.size < 60) spray += KoiSpray(x, y, .02f, cos(a) * v, sin(a) * v, 2.2f + rng.nextFloat() * 1.6f) }
        if (food) {
            repeat(3) { val a = rng.nextFloat() * 6.28f; val d = .15f + rng.nextFloat() * .4f; if (pellets.size < 30) pellets += KoiPellet((x + cos(a) * d).coerceIn(RIM + .2f, w - RIM - .2f), (y + sin(a) * d).coerceIn(RIM + .2f, h - RIM - .2f)) }
        } else startle(x, y, 1.9f)
    }

    /** A finger drawn quickly through the water leaves a wake, and the fish keep away from it. */
    fun wake(x: Float, y: Float) { if (!inside(x, y, .3f)) return; drop(x, y, .45f); startle(x, y, 1.4f) }

    private fun startle(x: Float, y: Float, reach: Float) {
        for (f in koi) { val d = hypot(f.x - x, f.y - y); if (d < reach) { f.scare = 1.1f + .5f * rng.nextFloat(); f.heading = atan2(f.y - y, f.x - x) + (rng.nextFloat() - .5f) * .6f; f.wantDepth = .85f; events += KoiPondEvent.Splash(f.x, f.y) } }
    }

    // -------------------- STEP --------------------

    fun step(dt: Float) {
        time += dt
        for (r in ripples) r.age += dt
        ripples.removeAll { it.age > LIFE }
        wakeTargets()
        if (rain) { rainLeft -= dt; while (rainLeft <= 0f) { rainLeft += .07f + rng.nextFloat() * .1f; drop(RIM + rng.nextFloat() * (w - 2 * RIM), RIM + rng.nextFloat() * (h - 2 * RIM), .22f + rng.nextFloat() * .14f) } }
        for (d in spray) { d.x += d.vx * dt; d.y += d.vy * dt; d.vz -= 9.8f * dt; d.z += d.vz * dt * .5f }
        spray.removeAll { if (it.z <= 0f) { if (inside(it.x, it.y)) drop(it.x, it.y, .1f); true } else false }
        stepPellets(dt); stepKoi(dt); stepPetals(dt); stepPads(dt); stepFlies()
        val fg = finger
        if (fg != null) {
            fingerHeld += dt
            if (fingerHeld > .3f && (time * 2.2f).toInt() != ((time - dt) * 2.2f).toInt()) drop(fg.first, fg.second, .28f)
            if (gatherTask && gatherArmed && fingerHeld > .3f) {
                val near = koi.count { hypot(it.x - fg.first, it.y - fg.second) < 1.9f }
                if (near == koi.size) gatherTime += dt else gatherTime = (gatherTime - dt * .5f).coerceAtLeast(0f)
                if (gatherTime > 1.2f) { gatherTime = 0f; gatherArmed = false; events += KoiPondEvent.Gathered(fg.first, fg.second); koi.forEach { it.happy = 1f } }
            }
        } else { fingerHeld = 0f; gatherTime = 0f; gatherArmed = true }
    }

    private fun wakeTargets() {
        for ((i, t) in targets.withIndex()) {
            if (t.woken || i >= 62) continue
            val tx = t.x * w; val ty = t.y * h
            for (r in ripples) {
                if (r.touched and (1L shl i) != 0L || r.power < .5f) continue
                val d = hypot(tx - r.x, ty - r.y); val front = SPEED * r.age
                val strength = r.power * exp(-r.age * .55f)
                if (abs(d - front) < .5f && strength > .34f) { r.touched = r.touched or (1L shl i); events += KoiPondEvent.Woke(tx, ty, i, t.lotus, t.stage + 1 >= t.need); break }
            }
        }
    }

    private fun stepPellets(dt: Float) {
        for (p in pellets) { p.age += dt; val (sx, sy) = slopeAt(p.x, p.y); p.x = (p.x - sx * dt * .5f).coerceIn(RIM, w - RIM); p.y = (p.y - sy * dt * .5f).coerceIn(RIM, h - RIM) }
        pellets.removeAll { it.eaten || it.age > 40f }
    }

    private fun stepKoi(dt: Float) {
        val fg = finger
        for ((i, f) in koi.withIndex()) {
            f.phase += dt * (3f + f.speed * 3.2f); f.scare = (f.scare - dt).coerceAtLeast(0f); f.gulp = (f.gulp - dt * 2.5f).coerceAtLeast(0f); f.happy = (f.happy - dt * .4f).coerceAtLeast(0f)
            f.wander += dt * .35f
            // Where it wants to go.
            var want = f.heading + (sin(f.wander * 1.3f + i) * .9f + sin(f.wander * .47f + i * 2.1f) * .6f) * dt * 1.4f
            var cruise = .75f + .25f * sin(f.wander * .8f + i)
            var goal: Pair<Float, Float>? = null
            if (f.scare > 0f) cruise = 3.4f * (.4f + f.scare)
            else if (fg != null && fingerHeld > .25f) { goal = fg; cruise = 1.6f }
            else {
                var best: KoiPellet? = null; var bd = 7f
                for (p in pellets) if (!p.eaten) { val d = hypot(p.x - f.x, p.y - f.y); if (d < bd) { bd = d; best = p } }
                if (best != null) {
                    goal = best.x to best.y; cruise = 1.3f + .4f * (1f - bd / 7f)
                    if (bd < .28f + f.length * .06f) { best.eaten = true; f.gulp = 1f; f.wantDepth = .05f; events += KoiPondEvent.Bite(best.x, best.y); drop(best.x, best.y, .4f) }
                }
            }
            if (goal != null) {
                val gx = goal.first - f.x; val gy = goal.second - f.y; val d = hypot(gx, gy)
                // Circle gently round a resting finger instead of bumping into it.
                val round = if (fg != null && goal === fg && d < 1.3f) 1.2f else 0f
                want = atan2(gy, gx) + round
                if (d < .9f && fg != null && goal === fg) cruise = .55f
            }
            // Keep off the edges and away from each other.
            val m = 1.6f; var ax = 0f; var ay = 0f
            if (f.x < m) ax += (m - f.x); if (f.x > w - m) ax -= (f.x - (w - m)); if (f.y < m) ay += (m - f.y); if (f.y > h - m) ay -= (f.y - (h - m))
            for (o in koi) if (o !== f) { val dx = f.x - o.x; val dy = f.y - o.y; val d = hypot(dx, dy); if (d < 1.1f && d > .01f) { ax += dx / d * (1.1f - d) * .8f; ay += dy / d * (1.1f - d) * .8f } }
            if (ax != 0f || ay != 0f) { val edge = atan2(ay, ax); val k = (hypot(ax, ay) * 1.4f).coerceAtMost(1f); want = blendAngle(want, edge, k) }
            val turn = wrap(want - f.heading); val rate = (if (f.scare > 0f) 5f else 1.9f) * dt
            f.heading += turn.coerceIn(-rate, rate)
            f.speed += (cruise - f.speed) * (dt * 2.2f).coerceAtMost(1f)
            f.x = (f.x + cos(f.heading) * f.speed * dt).coerceIn(RIM + .3f, w - RIM - .3f); f.y = (f.y + sin(f.heading) * f.speed * dt).coerceIn(RIM + .3f, h - RIM - .3f)
            // Up to the surface now and then for a breath, which leaves a little ring.
            if (f.scare <= 0f && rng.nextFloat() < dt * .05f) f.wantDepth = if (f.wantDepth > .4f) .08f else .55f + .3f * rng.nextFloat()
            val before = f.depth; f.depth += (f.wantDepth - f.depth) * (dt * .8f).coerceAtMost(1f)
            if (before > .12f && f.depth <= .12f) { drop(f.x + cos(f.heading) * f.length * .45f, f.y + sin(f.heading) * f.length * .45f, .35f); events += KoiPondEvent.Rise(f.x, f.y) }
            if (f.depth < .1f && f.gulp <= 0f && rng.nextFloat() < dt * .3f) f.wantDepth = .5f
            // The body follows the nose, segment by segment, which bends it like a real fish.
            val seg = f.length / (SPINE - 1)
            f.spine[0] = f.x + cos(f.heading) * f.length * .32f; f.spine[1] = f.y + sin(f.heading) * f.length * .32f
            // A koi bends, but never folds in two: each joint turns only a little from the one before and slowly straightens.
            var prev = f.heading + PI.toFloat()
            for (k in 1 until SPINE) {
                val px = f.spine[(k - 1) * 2]; val py = f.spine[(k - 1) * 2 + 1]
                val wag = sin(f.phase - k * .75f) * .045f * k * (.5f + f.speed * .45f)
                val a = atan2(f.spine[k * 2 + 1] - py, f.spine[k * 2] - px)
                val bend = (wrap(a - prev) * (1f - (dt * 2.5f).coerceAtMost(.5f))).coerceIn(-.26f, .26f)
                val dir = prev + bend + wag
                f.spine[k * 2] = px + cos(dir) * seg; f.spine[k * 2 + 1] = py + sin(dir) * seg
                prev = prev + bend
            }
        }
    }

    private fun stepPetals(dt: Float) {
        if (petalsFall) { petalLeft -= dt; if (petalLeft <= 0f && petals.size < 16) { petalLeft = 1.8f + rng.nextFloat() * 2.6f
            petals += KoiPetal(w * (.04f + rng.nextFloat() * .4f), h * (.02f + rng.nextFloat() * .22f), 1f, (rng.nextFloat() - .5f) * 140f, rng.nextFloat() * 360f, tint = rng.nextInt(3)) } }
        for (p in petals) {
            p.age += dt; p.turn += p.spin * dt * (if (p.z > 0f) 1f else .15f)
            if (p.z > 0f) {
                p.z -= dt * .28f; p.x += (sin(p.age * 2.1f + p.spin) * .55f + .35f) * dt; p.y += (.25f + cos(p.age * 1.7f) * .2f) * dt
                if (p.z <= 0f) { p.z = 0f; if (inside(p.x, p.y)) { drop(p.x, p.y, .2f); events += KoiPondEvent.Petal(p.x, p.y) } }
            } else {
                val (sx, sy) = slopeAt(p.x, p.y)
                p.vx += (-sx * 1.2f + .05f * sin(time * .3f + p.spin)) * dt; p.vy += (-sy * 1.2f + .03f) * dt
                p.vx *= (1f - dt * .9f); p.vy *= (1f - dt * .9f)
                p.x = (p.x + p.vx * dt).coerceIn(RIM, w - RIM); p.y = (p.y + p.vy * dt).coerceIn(RIM, h - RIM)
            }
        }
        petals.removeAll { it.age > 34f || (it.z <= 0f && !inside(it.x, it.y, .5f)) }
    }

    private fun stepPads(dt: Float) {
        for (p in pads) {
            var ax = p.ax * w; var ay = p.ay * h; val (sx, sy) = slopeAt(p.x, p.y)
            // A leaf drifts aside from a lantern or a lotus so the two never sit on top of each other.
            for (t in targets) { val dx = ax - t.x * w; val dy = ay - t.y * h; val d = hypot(dx, dy); val need = p.r + (if (t.lotus) 1.35f else 1.05f)
                if (d < need) { if (d < 1e-3f) ax += need else { ax += dx / d * (need - d); ay += dy / d * (need - d) } } }
            ax = ax.coerceIn(RIM + p.r * .95f, w - RIM - p.r * .95f); ay = ay.coerceIn(RIM + p.r * .95f, h - RIM - p.r * .95f)
            p.x += ((ax - p.x) * .8f - sx * .9f) * dt; p.y += ((ay - p.y) * .8f - sy * .9f) * dt
            p.bob = heightAt(p.x, p.y)
        }
    }

    private fun stepFlies() {
        for ((i, f) in flies.withIndex()) {
            val t = time * .22f + f.seed * 3f
            f.x = w * (.5f + .42f * sin(t * 1.1f + f.seed) * cos(t * .37f + i)); f.y = h * (.5f + .42f * cos(t * .83f + f.seed * 2f) * sin(t * .29f + i * .7f))
            f.glow = (.5f + .5f * sin(time * (1.7f + (i % 3) * .4f) + f.seed * 5f)).let { it * it }
        }
    }

    /** How much is moving that a still picture would miss: the screen draws only while this is above nothing. */
    val busy get() = true

    private fun wrap(a: Float): Float { var x = a; while (x > PI) x -= 2 * PI.toFloat(); while (x < -PI) x += 2 * PI.toFloat(); return x }
    private fun blendAngle(a: Float, b: Float, k: Float) = a + wrap(b - a) * k
}
