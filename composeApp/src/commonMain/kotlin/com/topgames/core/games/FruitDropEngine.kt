package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** One fruit in the box. Places are in box widths, 0,0 is the upper left corner of the glass, y grows downwards. */
@Serializable
data class FruitBody(val id: Int, val kind: Int, val x: Float, val y: Float, val vx: Float = 0f, val vy: Float = 0f, val turn: Float = 0f, val spin: Float = 0f, val age: Float = 9f, val over: Float = 0f)

@Serializable
data class FruitDropState(
    val level: Int,
    val fruits: List<FruitBody> = emptyList(),
    val held: Int = 0, val next: Int = 0,
    val goal: Int = 0, val count: Int = 1, val made: Int = 0,
    val score: Int = 0, val drops: Int = 0, val par: Int = 0,
    val top: Int = 0, val nextId: Int = 1, val seed: Int = 1,
    val undos: Int = 3, val picks: Int = 2, val shakes: Int = 2, val helps: Int = 0,
    val endless: Boolean = false,
    /** The box just before the last drop. */
    val before: List<FruitBody>? = null, val beforeHeld: Int = 0, val beforeScore: Int = 0, val beforeMade: Int = 0
)

object FruitDrop {
    const val KINDS = 11
    const val DEEP = 1.18f
    /** Fruit that rests with its top above this line for a while fills the box. */
    const val LINE = .10f
    const val PATIENCE = 2.6f
    val R = floatArrayOf(.041f, .054f, .068f, .081f, .098f, .118f, .137f, .162f, .188f, .222f, .255f)
    val POINTS = intArrayOf(2, 6, 12, 20, 30, 42, 56, 72, 90, 110, 132)

    class Plan(val goal: Int, val count: Int, val start: Int)
    fun plan(level: Int): Plan = when (level) {
        1 -> Plan(5, 1, 0); 2 -> Plan(6, 1, 0); 3 -> Plan(5, 3, 0); 4 -> Plan(7, 1, 0); 5 -> Plan(6, 3, 4); 6 -> Plan(7, 2, 0); 7 -> Plan(8, 1, 0); 8 -> Plan(7, 2, 9); 9 -> Plan(8, 1, 6); 10 -> Plan(9, 1, 0)
        else -> when (level % 7) { 4 -> Plan(8, 2, 0); 5 -> Plan(7, 3, 8); 6 -> Plan(9, 1, 0); 0 -> Plan(6, 6, 6); 1 -> Plan(8, 2, 8); 2 -> Plan(9, 1, 10); else -> Plan(9, 1, if (level > 24) 12 else 0) }
    }

    fun new(level: Int, seed: Int, endless: Boolean = false): FruitDropState {
        val p = if (endless) Plan(99, 1, 0) else plan(level); val rng = Random(seed * 41L + level); var id = 1
        val world = FruitWorld(List(p.start) { FruitBody(id++, rng.nextInt(1, 5), .12f + .76f * rng.nextFloat(), .30f + .09f * it % .7f, age = 0f) }); if (p.start > 0) { repeat(60 * 6) { world.step(false) } }
        val cherries = (1 shl p.goal.coerceAtMost(20)) * p.count
        return FruitDropState(level, world.list().map { it.copy(vx = 0f, vy = 0f, spin = 0f) }, draw(rng), draw(rng), if (endless) 0 else p.goal, p.count, par = (cherries / 5.4f).toInt() + 3, nextId = id, seed = seed, endless = endless)
    }
    private fun draw(rng: Random) = rng.nextInt(5)
    fun clampX(x: Float, kind: Int) = x.coerceIn(R[kind] + .004f, 1f - R[kind] - .004f)
    fun dropY(kind: Int) = -R[kind] - .03f

    /** Lets the held fruit go. The fruits are the ones lying in the box right now. */
    fun drop(s: FruitDropState, fruits: List<FruitBody>, x: Float): FruitDropState {
        val rng = Random(s.seed * 1_000_003L + s.drops * 7919L + 5); val f = FruitBody(s.nextId, s.held, clampX(x, s.held), dropY(s.held), vy = .55f, spin = (rng.nextFloat() - .5f) * .6f, age = 0f)
        return s.copy(fruits = fruits + f, held = s.next, next = draw(rng), drops = s.drops + 1, nextId = s.nextId + 1, before = fruits.map { it.copy(vx = 0f, vy = 0f, spin = 0f, over = 0f) }, beforeHeld = s.held, beforeScore = s.score, beforeMade = s.made)
    }
    /** Books a melting of two fruits of [kind]. */
    fun melted(s: FruitDropState, kind: Int): FruitDropState { val made = kind + 1; return s.copy(score = s.score + POINTS[min(made, KINDS - 1)] + if (made == KINDS) 500 else 0, made = s.made + if (made == s.goal) 1 else 0, top = max(s.top, min(made, KINDS - 1))) }
    fun won(s: FruitDropState) = !s.endless && s.made >= s.count
    fun stars(s: FruitDropState) = when { s.helps <= 1 && s.drops <= s.par * 1.35f + 2 -> 3; s.helps <= 3 && s.drops <= s.par * 2.2f + 4 -> 2; else -> 1 }
    fun undo(s: FruitDropState): FruitDropState? = if (s.undos <= 0 || s.before == null) null else s.copy(fruits = s.before, next = s.held, held = s.beforeHeld, score = s.beforeScore, made = s.beforeMade, undos = s.undos - 1, helps = s.helps + 1, before = null, drops = (s.drops - 1).coerceAtLeast(0))
}

class FruitMelt(val x: Float, val y: Float, val kind: Int, val ax: Float, val ay: Float, val bx: Float, val by: Float, val madeId: Int)
class FruitBump(val x: Float, val y: Float, val kind: Int, val speed: Float)

/**
 * The box itself. Circles with friction and rolling, moved in many small steps: each step first moves everything,
 * then pushes overlapping fruits apart, and reads the speeds back from where things really ended up.
 * That keeps a tall pile quiet and lets nothing slip through the glass.
 */
class FruitWorld(start: List<FruitBody>) {
    class Body(var id: Int, var kind: Int, var x: Float, var y: Float, var vx: Float, var vy: Float, var turn: Float, var spin: Float, var age: Float, var over: Float) {
        var r = FruitDrop.R[kind]; val full get() = FruitDrop.R[kind]; var px = x; var py = y; var pt = turn; var m = 1f / r; var hit = 0f; var joy = 0f
    }
    val bodies = ArrayList<Body>(start.map { Body(it.id, it.kind, it.x, it.y, it.vx, it.vy, it.turn, it.spin, it.age, it.over) })
    val melts = ArrayList<FruitMelt>(); val bumps = ArrayList<FruitBump>(); private var quiet = 0f; private var calm = 0f; private var newId = (start.maxOfOrNull { it.id } ?: 0) + 100_000
    private var pa = IntArray(512); private var pb = IntArray(512); private var pairs = 0

    fun list() = bodies.map { FruitBody(it.id, it.kind, it.x, it.y, it.vx, it.vy, it.turn, it.spin, it.age, it.over) }
    fun add(f: FruitBody) { bodies += Body(f.id, f.kind, f.x, f.y, f.vx, f.vy, f.turn, f.spin, f.age, f.over); wake() }
    fun remove(id: Int) { bodies.removeAll { it.id == id }; wake() }
    fun wake() { quiet = 0f; calm = 0f }
    /** A good shake: everything hops a little, small fruit more than big. */
    fun shake(rng: Random) { for (b in bodies) { b.vy -= .55f + .75f * rng.nextFloat() * (.09f / b.r).coerceAtMost(1.3f); b.vx += (rng.nextFloat() - .5f) * 1.3f; b.spin += (rng.nextFloat() - .5f) * 8f }; wake() }
    val asleep get() = quiet > .55f
    val full get() = bodies.any { it.over >= FruitDrop.PATIENCE }
    val warning get() = bodies.maxOfOrNull { it.over } ?: 0f

    /** One sixtieth of a second. */
    fun step(melting: Boolean = true) {
        melts.clear(); bumps.clear(); if (asleep) return
        val dt = 1f / 60; val h = dt / SUB
        // Once nothing new has happened for a moment, slow fruit meets more and more resistance, so every pile comes to rest.
        calm += dt; val heavy = ((calm - 1f) * 3f).coerceIn(0f, 9f)
        for (b in bodies) { b.age += dt; b.hit = 0f; if (b.joy > 0f) b.joy -= dt; if (b.r < b.full) { b.r = min(b.full, b.r + (b.full - b.r) * .16f + .0006f); b.m = 1f / b.r } }
        // Pairs that could meet during this frame.
        pairs = 0; val n = bodies.size
        for (i in 0 until n) { val a = bodies[i]; for (j in i + 1 until n) { val b = bodies[j]; val reach = a.r + b.r + .012f + (abs(a.vx - b.vx) + abs(a.vy - b.vy)) * dt; val dx = b.x - a.x; val dy = b.y - a.y; if (dx * dx + dy * dy < reach * reach) { if (pairs == pa.size) { pa = pa.copyOf(pairs * 2); pb = pb.copyOf(pairs * 2) }; pa[pairs] = i; pb[pairs++] = j } } }
        repeat(SUB) {
            for (b in bodies) { b.px = b.x; b.py = b.y; b.pt = b.turn; b.vy += G * h; b.x += b.vx * h; b.y += b.vy * h; b.turn += b.spin * h }
            repeat(2) { for (k in 0 until pairs) touch(bodies[pa[k]], bodies[pb[k]]); for (b in bodies) walls(b) }
            for (b in bodies) {
                var vx = (b.x - b.px) / h; var vy = (b.y - b.py) / h; b.spin = ((b.turn - b.pt) / h) * (1f - .9f * h)
                // Being pushed out of a neighbour may move a fruit, but never throw it.
                val was = sqrt(b.vx * b.vx + b.vy * b.vy); val v = sqrt(vx * vx + vy * vy); val most = max(was, .9f); if (v > most) { vx *= most / v; vy *= most / v }
                b.hit = max(b.hit, abs(vy - b.vy) * (if (b.vy > .5f) 1f else 0f)); val slow = if (v < .25f) heavy * h else 0f; b.vx = vx * (1f - .25f * h - slow); b.vy = vy * (1f - .10f * h - slow); b.spin *= 1f - slow
                // Standing friction. A fruit without support is always faster than this after one small step, so nothing can hang in the air.
                if (v < STILL) { b.x = b.px; b.y = b.py; b.vx = 0f; b.vy = 0f; if (abs(b.spin) * b.r < .2f) { b.turn = b.pt; b.spin = 0f } }
            }
        }
        var speed = 0f; for (b in bodies) { speed = max(speed, max(abs(b.vx) + abs(b.vy), abs(b.spin) * b.r)); if (b.hit > .55f) bumps += FruitBump(b.x, b.y, b.kind, b.hit); b.over = if (b.age > 1.1f && b.y - b.r < FruitDrop.LINE && abs(b.vy) < .22f) b.over + dt else max(0f, b.over - dt * 2) }
        quiet = if (speed < .022f) quiet + dt else 0f
        if (asleep) if (bodies.any { it.over > 0f } && !full) quiet = .3f else for (b in bodies) { b.vx = 0f; b.vy = 0f; b.spin = 0f }
        if (melting) melt()
    }

    private fun touch(a: Body, b: Body) {
        var dx = b.x - a.x; var dy = b.y - a.y; var d = sqrt(dx * dx + dy * dy); val pen = a.r + b.r - d; if (pen <= 0f) return
        if (d < 1e-5f) { dx = .01f * (if (a.id < b.id) 1f else -1f); dy = .001f; d = .01f }; val nx = dx / d; val ny = dy / d
        val sum = a.m + b.m; val push = min(pen, .0035f) / sum
        a.x -= nx * push * a.m; a.y -= ny * push * a.m; b.x += nx * push * b.m; b.y += ny * push * b.m
        // Friction: what slid sideways in this step is taken back, as far as the pressure allows, half of it by rolling.
        val tx = -ny; val ty = nx; val slid = ((b.x - b.px) - (a.x - a.px)) * tx + ((b.y - b.py) - (a.y - a.py)) * ty - (b.turn - b.pt) * b.r - (a.turn - a.pt) * a.r
        val grip = (-slid / (3f * sum)).coerceIn(-MU * push, MU * push)
        a.x -= tx * grip * a.m; a.y -= ty * grip * a.m; b.x += tx * grip * b.m; b.y += ty * grip * b.m; a.turn -= 2f * grip * a.m / a.r; b.turn -= 2f * grip * b.m / b.r
    }
    private fun walls(b: Body) {
        val deep = b.y + b.r - FruitDrop.DEEP; if (deep > 0f) { b.y -= deep; val slid = (b.x - b.px) - (b.turn - b.pt) * b.r; val g = (-slid / 3f).coerceIn(-MU * deep, MU * deep); b.x += g; b.turn -= 2f * g / b.r }
        val l = b.r - b.x; if (l > 0f) { b.x += l; side(b, l, 1f) }; val r = b.x + b.r - 1f; if (r > 0f) { b.x -= r; side(b, r, -1f) }
    }
    private fun side(b: Body, deep: Float, dir: Float) { val slid = (b.y - b.py) - dir * (b.turn - b.pt) * b.r; val g = (-slid / 3f).coerceIn(-MU * .5f * deep, MU * .5f * deep); b.y += g; b.turn -= dir * 2f * g / b.r }

    private fun melt() {
        for (k in 0 until pairs) {
            val i = pa[k]; val j = pb[k]; if (i >= bodies.size || j >= bodies.size) continue; val a = bodies[i]; val b = bodies[j]; if (a.id < 0 || b.id < 0 || a.kind != b.kind || a.age < .06f || b.age < .06f) continue
            val dx = b.x - a.x; val dy = b.y - a.y; if (sqrt(dx * dx + dy * dy) > a.r + b.r + .0022f) continue
            val low = if (a.y > b.y) a else b; val x = (a.x + b.x) / 2; val y = (a.y + b.y) / 2 * .6f + low.y * .4f; val kind = a.kind + 1; val id = newId++
            melts += FruitMelt(x, y, a.kind, a.x, a.y, b.x, b.y, id); a.id = -1; b.id = -1
            if (kind < FruitDrop.KINDS) bodies += Body(id, kind, x.coerceIn(FruitDrop.R[kind] * .75f, 1f - FruitDrop.R[kind] * .75f), y, (a.vx + b.vx) * .25f, (a.vy + b.vy) * .25f - .12f, low.turn * .5f, (a.spin + b.spin) * .3f, .0f, 0f).also { it.r = it.full * .72f; it.m = 1f / it.r; it.joy = .9f; it.age = .55f }
        }
        if (melts.isNotEmpty()) { bodies.removeAll { it.id < 0 }; wake() }
    }

    companion object { const val SUB = 10; const val G = 3.1f; const val MU = .42f; const val STILL = .004f }
}
