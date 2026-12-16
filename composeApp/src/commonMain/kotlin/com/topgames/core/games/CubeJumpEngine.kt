package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Cube Jump: a cube that runs by itself and jumps when you tap. Places are in cells: x to the right, y up from the floor, the cube
 * is one cell big. One beat of the music is four cells, and the hurdles stand on the beat.
 * A run is a row of parts. Each part begins with a flag, where you carry on after a bump, and each one has been
 * played through by [CubeBot] with wider spikes than the real ones before it is used, so there is always a fair way.
 */
@Serializable data class CubeState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val part: Int = 0, val bumps: Int = 0, val gems: List<Int> = emptyList(), val jumps: Int = 0, val far: Int = 0
) { val isUsable get() = level >= 1 && part >= 0 && bumps >= 0 }

enum class CubeMode { CUBE, SHIP, BALL }
enum class CubeKind { BLOCK, SPIKE, LOW, HANG, SAW, PAD, ORB, GEM, GATE }
enum class CubeEvent { JUMP, ORB, PAD, LAND, FLIP, GEM, FLAG, GATE, BUMP, BACK, GOAL, OVER }

/** One thing on the way. Blocks and spikes: lower left corner and size. Saws, orbs and gems: the middle and the radius in w. */
class CubeThing(val kind: CubeKind, val x: Float, val y: Float, val w: Float = 1f, val h: Float = 1f, val id: Int = 0) {
    val round get() = kind == CubeKind.SAW || kind == CubeKind.ORB || kind == CubeKind.GEM
    val from get() = if (round) x - w else x; val to get() = if (round) x + w else x + w
}

/** [way] is how the bot got through: for each step, whether it pressed. */
class CubePart(val mode: CubeMode, val length: Int, val things: List<CubeThing>, val hue: Float) { var way: BooleanArray = BooleanArray(0) }

/** Where the player is and how it moves. Small, so the bot can try thousands. */
class CubeBody(var y: Float = 0f, var vy: Float = 0f, var ground: Boolean = true, var up: Boolean = false, var used: Int = 0, var held: Boolean = false) {
    var dead = false; var did: CubeEvent? = null; var parent: CubeBody? = null; var pressed = false
    fun copy() = CubeBody(y, vy, ground, up, used, held)
}

object Cube {
    const val HZ = 120; const val DX = .0625f; const val DT = 1f / HZ; const val BEAT = 4; const val HURDLE = .2f
    const val G = 72.9f; const val JUMP = 17.5f; const val PAD = 24f; const val ORB = 16.5f
    const val SHIP_TOP = 8f; const val BALL_TOP = 5f
    const val FIRST = 6

    fun parts(level: Int) = min(9, 4 + level / 4)
    /** How fast the music runs. Nothing else changes, so every way stays possible. */
    fun pace(level: Int, endless: Boolean, part: Int) = if (endless) min(1.12f, .80f + part * .012f) else min(1.10f, .78f + level * .012f)
    fun stars(bumps: Int) = if (bumps <= 2) 3 else if (bumps <= 8) 2 else 1
    fun new(level: Int, endless: Boolean, seed: Int) = CubeState(level, endless, if (endless) seed else level * 7919 + 13)
    private fun hard(s: CubeState, part: Int) = if (s.endless) min(1f, .05f + part * .035f) else min(1f, (s.level - 1) * .03f + part * .02f)

    fun part(s: CubeState, n: Int): CubePart {
        val hard = hard(s, n); val modes = when { !s.endless && s.level == 1 -> 0; !s.endless && s.level < 4 -> 1; else -> 2 }
        val mode = when { n % 3 != 2 || modes == 0 -> CubeMode.CUBE; modes == 1 || (n / 3 + s.level) % 2 == 0 -> CubeMode.SHIP; else -> CubeMode.BALL }
        val hue = 172f + ((s.seed % 97) / 97f * 360f + n * 34f) % 360f / 360f * 205f
        for (t in 0 until 40) {
            val rng = Random(s.seed * 31L + n * 1009L + t * 77_003L); val ease = hard * (1f - t / 60f)
            val p = when (mode) { CubeMode.CUBE -> run(rng, ease, hue); CubeMode.SHIP -> ship(rng, ease, hue); CubeMode.BALL -> ball(rng, ease, hue) }
            CubeBot.solve(p, when (mode) { CubeMode.CUBE -> .30f - .10f * hard; CubeMode.BALL -> .26f - .10f * hard; else -> .18f - .07f * hard })?.let { p.way = it; return p }
        }
        return CubePart(CubeMode.CUBE, 24, listOf(CubeThing(CubeKind.SPIKE, 9.5f, 0f), CubeThing(CubeKind.SPIKE, 17.5f, 0f)), hue).also { p -> p.way = CubeBot.solve(p, .1f)!! }
    }

    // ---------- Building ----------

    private class Site { val all = ArrayList<CubeThing>(); private var ids = 1
        fun add(k: CubeKind, x: Float, y: Float, w: Float = 1f, h: Float = 1f) { all += CubeThing(k, x, y, w, h, ids++) }
        fun spikes(x: Float, n: Int, y: Float = 0f) { for (i in 0 until n) add(CubeKind.SPIKE, x + i, y) }
    }

    /** Hurdles for the cube. A jump that starts on the beat (at 4k + .2) clears the middle of each one. */
    private fun run(rng: Random, hard: Float, hue: Float): CubePart {
        val s = Site(); var b = 2; val end = 9 + (hard * 3).toInt(); var last = -1
        while (b < end) {
            val x = b * BEAT.toFloat(); val left = end - b; var kind: Int
            do { kind = rng.nextInt(0, 12) } while (kind == last || kind > 3 && hard < .05f || kind in 6..7 && hard < .10f || kind >= 8 && hard < .18f || (if (kind in listOf(4, 8, 9)) 4 else if (kind in listOf(5, 6, 7, 10)) 3 else 2) > left + 1)
            last = kind
            when (kind) {
                0 -> { s.add(CubeKind.SPIKE, x + 1.5f, 0f); if (rng.nextFloat() < .5f) s.add(CubeKind.GEM, x + 2f, 2.75f, .38f); b += if (hard < .12f) 2 else 1 }
                1 -> { if (hard < .04f) s.add(CubeKind.SPIKE, x + 1.5f, 0f) else s.spikes(x + 1f, 2); b += if (hard < .2f) 2 else 1 }
                2 -> { for (i in 0 until 2) s.add(CubeKind.LOW, x + 1f + i, 0f, 1f, .5f); b += if (hard < .2f) 2 else 1 }
                3 -> { s.add(CubeKind.BLOCK, x + 1.5f, 0f, 1f, 1f); s.add(CubeKind.GEM, x + 2f, 2.9f, .38f); b += 2 }
                // A long step to run along, with a hurdle on it when it gets harder.
                4 -> { s.add(CubeKind.BLOCK, x + 2f, 0f, if (hard < .15f) 7f else 9f, 1f); if (hard >= .10f) s.add(CubeKind.SPIKE, x + 5.5f, 1f) else s.add(CubeKind.GEM, x + 6f, 1.7f, .38f); b += if (hard < .15f) 3 else 4 }
                // Stairs up, one jump on each beat, spikes below.
                5, 6 -> { val n = if (kind == 5) 2 else 3; for (i in 0 until n) s.add(CubeKind.BLOCK, x + 3f + i * 4f, 0f, 2f, 1f + i); for (i in 0 until n - 1) for (k in 0..1) s.add(CubeKind.LOW, x + 5f + i * 4f + k, 0f, 1f, .5f)
                    s.add(CubeKind.GEM, x + 4f + (n - 1) * 4f, n + .7f, .38f); b += n + 1 }
                // Stepping stones of one height.
                7 -> { for (i in 0..2) { s.add(CubeKind.BLOCK, x + 3f + i * 4f, 0f, 2f, 1f); if (i < 2) for (k in 0..1) s.add(CubeKind.SPIKE, x + 5f + i * 4f + k, 0f) }; b += 4 }
                // A ring to tap in the air, over a wide bed of spikes.
                8, 9 -> { for (i in 0..3) s.add(CubeKind.SPIKE, x + 1.6f + i, 0f); s.add(CubeKind.ORB, x + 3.1f, 1.9f, .62f); s.add(CubeKind.GEM, x + 5f, 3.6f, .38f); b += 3 }
                // A spring that throws the cube up onto a wall.
                10 -> { s.add(CubeKind.PAD, x + .5f, 0f, 1f, .25f); s.add(CubeKind.BLOCK, x + 4f, 0f, 3f, 3f); s.add(CubeKind.GEM, x + 5.5f, 3.8f, .38f); b += 3 }
                else -> { s.add(CubeKind.SPIKE, x + 1.5f, 0f); s.add(CubeKind.SAW, x + 4f, 3.4f, .8f); b += if (hard < .4f) 2 else 1 }
            }
        }
        return CubePart(CubeMode.CUBE, (b + 1) * BEAT, s.all, hue)
    }

    /** Pairs of pillars with an opening between them, that wanders up and down. */
    private fun ship(rng: Random, hard: Float, hue: Float): CubePart {
        val s = Site(); val n = 5 + (hard * 2).toInt(); var c = SHIP_TOP / 2; val gap = 4.3f - 1.3f * hard
        for (i in 0 until n) {
            val x = 11f + i * 8f; c = (c + rng.nextFloat() * (3.2f + 1.6f * hard) * (if (rng.nextBoolean()) 1 else -1)).coerceIn(gap / 2 + .5f, SHIP_TOP - gap / 2 - .5f)
            val low = ((c - gap / 2) * 2).toInt() / 2f; val high = ((c + gap / 2) * 2).toInt() / 2f
            s.add(CubeKind.BLOCK, x, 0f, 2f, low); s.add(CubeKind.BLOCK, x, high, 2f, SHIP_TOP - high); s.add(CubeKind.GEM, x + 1f, (low + high) / 2, .38f)
            if (hard > .25f && rng.nextFloat() < hard) s.add(CubeKind.SAW, x + 5f, if (rng.nextBoolean()) .9f else SHIP_TOP - .9f, .9f)
        }
        return CubePart(CubeMode.SHIP, 11 + n * 8, s.all, hue)
    }

    /** Spikes on the floor or on the ceiling: tap to roll on the other side. */
    private fun ball(rng: Random, hard: Float, hue: Float): CubePart {
        val s = Site(); val n = 6 + (hard * 4).toInt(); var top = false; var x = 8f
        for (i in 0 until n) {
            val long = 1 + rng.nextInt(0, if (hard > .4f) 4 else 3); for (k in 0 until long) s.add(if (top) CubeKind.HANG else CubeKind.SPIKE, x + 2.5f + k, if (top) BALL_TOP - 1f else 0f)
            s.add(CubeKind.GEM, x + 2f + long / 2f + .5f, if (top) .6f else BALL_TOP - .6f, .38f)
            if (hard > .3f && rng.nextFloat() < hard * .5f) s.add(CubeKind.SAW, x + 3f + long + 2f, BALL_TOP / 2, .55f)
            if (rng.nextFloat() < .85f) top = !top else { }
            x += if (long > 2) 8f else if (hard > .5f && rng.nextBoolean()) 4f else 6f
        }
        // Back on the floor before the cube goes on.
        for (k in 0..1) s.add(CubeKind.HANG, x + 2.5f + k, BALL_TOP - 1f)
        return CubePart(CubeMode.BALL, (x + 8f).toInt(), s.all, hue)
    }

    // ---------- Moving ----------

    fun start(mode: CubeMode) = if (mode == CubeMode.SHIP) CubeBody(SHIP_TOP / 2 - .5f, 0f, false) else CubeBody()

    /** Moves [b] on by one step, so that its middle stands at [x]. [slack] makes everything dangerous larger, for the bot. */
    fun step(b: CubeBody, mode: CubeMode, x: Float, tap: Boolean, hold: Boolean, near: List<CubeThing>, slack: Float = 0f) {
        b.did = null; val wasGround = b.ground
        when (mode) {
            CubeMode.SHIP -> {
                b.vy = (b.vy + (if (hold) 30f else -28f) * DT).coerceIn(-7.5f, 7.5f); b.y += b.vy * DT; b.ground = false
                if (b.y < 0f) { b.y = 0f; b.vy = 0f; b.ground = true }; if (b.y > SHIP_TOP - 1f) { b.y = SHIP_TOP - 1f; b.vy = 0f }
                for (t in near) { val r = .40f + slack; val hit = when (t.kind) { CubeKind.BLOCK -> x + r > t.x && x - r < t.x + t.w && b.y + .5f + .30f + slack > t.y && b.y + .5f - .30f - slack < t.y + t.h; else -> danger(t, x, b.y, slack, .72f, .55f) }; if (hit) b.dead = true }
                return
            }
            CubeMode.BALL -> {
                if (tap && b.ground) { b.up = !b.up; b.ground = false; b.did = CubeEvent.FLIP; b.vy = if (b.up) 4f else -4f }
                if (!b.ground) { b.vy += (if (b.up) 88f else -88f) * DT; b.y += b.vy * DT; if (b.up && b.y >= BALL_TOP - 1f) { b.y = BALL_TOP - 1f; b.vy = 0f; b.ground = true }; if (!b.up && b.y <= 0f) { b.y = 0f; b.vy = 0f; b.ground = true } }
            }
            CubeMode.CUBE -> {
                if ((tap || hold) && b.ground) { b.vy = JUMP; b.ground = false; b.did = CubeEvent.JUMP }
                else if (tap) for (t in near) if (t.kind == CubeKind.ORB && t.id != b.used && abs(t.x - x) < t.w + .45f - slack && abs(t.y - b.y - .5f) < t.w + .55f - slack) { b.vy = ORB; b.used = t.id; b.did = CubeEvent.ORB; break }
                if (b.ground) { var held = b.y <= .001f; for (t in near) if (t.kind == CubeKind.BLOCK && x - .5f < t.x + t.w && x + .5f > t.x && abs(t.y + t.h - b.y) < .01f) held = true; if (!held) b.ground = false }
                if (!b.ground) {
                    val before = b.y; b.vy = max(-26f, b.vy - G * DT); b.y += b.vy * DT
                    if (b.y <= 0f) { b.y = 0f; b.vy = 0f; b.ground = true }
                    for (t in near) if (t.kind == CubeKind.BLOCK && x + .5f > t.x && x - .5f < t.x + t.w) { val top = t.y + t.h; if (b.vy <= 0f && before >= top - .30f + slack && b.y <= top) { b.y = top; b.vy = 0f; b.ground = true } }
                }
                for (t in near) if (t.kind == CubeKind.BLOCK && x + .5f > t.x && x - .42f < t.x + t.w && b.y < t.y + t.h - .30f + slack && b.y + 1f > t.y + .05f && !(b.ground && b.y >= t.y + t.h - .01f)) b.dead = true
                for (t in near) if (t.kind == CubeKind.PAD && b.ground && abs(x - t.x - .5f) < .45f) { b.vy = PAD; b.ground = false; b.did = CubeEvent.PAD }
            }
        }
        for (t in near) if (danger(t, x, b.y, slack, .80f, .86f)) b.dead = true
        if (b.did == null && b.ground && !wasGround) b.did = CubeEvent.LAND
    }

    /** The parts that hurt are smaller than the drawing: only the heart of a spike and of a saw counts. */
    private fun danger(t: CubeThing, x: Float, y: Float, slack: Float, w: Float, h: Float): Boolean {
        val l = x - w / 2 - slack; val r = x + w / 2 + slack; val lo = y + (1 - h) / 2 - slack * .5f; val hi = y + 1 - (1 - h) / 2 + slack * .5f
        return when (t.kind) {
            CubeKind.SPIKE -> r > t.x + .38f && l < t.x + .62f && lo < t.y + .48f && hi > t.y
            CubeKind.LOW -> r > t.x + .34f && l < t.x + .66f && lo < t.y + .26f && hi > t.y
            CubeKind.HANG -> r > t.x + .38f && l < t.x + .62f && hi > t.y + .52f && lo < t.y + 1f
            CubeKind.SAW -> { val dx = max(0f, max(l - t.x, t.x - r)); val dy = max(0f, max(lo - t.y, t.y - hi)); val q = t.w * .78f; dx * dx + dy * dy < q * q }
            else -> false
        }
    }
    fun near(p: CubePart, x: Float, into: ArrayList<CubeThing> = ArrayList()): ArrayList<CubeThing> { into.clear(); for (t in p.things) if (t.from < x + 1.4f && t.to > x - 1.4f) into += t; return into }
}

/** Plays a part before anybody else does: tries every moment for a tap and returns one that works, or null. */
object CubeBot {
    fun solve(p: CubePart, slack: Float): BooleanArray? {
        val steps = (p.length / Cube.DX).toInt(); var row = listOf(Cube.start(p.mode)); val near = ArrayList<CubeThing>(); val seen = HashSet<Long>()
        for (i in 1..steps) {
            val x = i * Cube.DX; Cube.near(p, x, near); val next = ArrayList<CubeBody>(); seen.clear()
            fun go(from: CubeBody, press: Boolean) {
                val b = from.copy(); b.held = press; Cube.step(b, p.mode, x, press && (p.mode != CubeMode.SHIP), press && p.mode == CubeMode.SHIP, near, slack); if (b.dead) return
                // A tap that does nothing is no part of the way.
                if (press && p.mode != CubeMode.SHIP && b.did != CubeEvent.JUMP && b.did != CubeEvent.ORB && b.did != CubeEvent.FLIP) return
                val key = if (p.mode == CubeMode.SHIP) (b.y * 14).toLong() * 4096 + ((b.vy + 10) * 4).toLong() * 2 + (if (press) 1 else 0) else (b.y * 24).toLong() * 1_000_000 + ((b.vy + 40) * 4).toLong() * 4 + (if (b.ground) 1 else 0) + (if (b.up) 2 else 0) + b.used * 1_000_000_000L
                if (seen.add(key)) { b.parent = from; b.pressed = press; next += b }
            }
            for (b in row) when (p.mode) {
                CubeMode.SHIP -> if (i % 5 == 0) { go(b, b.held); go(b, !b.held) } else go(b, b.held)
                CubeMode.BALL -> { go(b, false); if (b.ground && i % 2 == 0) go(b, true) }
                CubeMode.CUBE -> { go(b, false); if (i % 2 == 0 && (b.ground || near.any { it.kind == CubeKind.ORB && it.id != b.used })) go(b, true) }
            }
            if (next.isEmpty()) return null; row = next
        }
        // It has to end calmly: on the floor, or anywhere in the air for the ship.
        var b: CubeBody? = row.filter { p.mode == CubeMode.SHIP || it.ground && it.y < .01f && !it.up }.minByOrNull { abs(it.vy) } ?: return null
        val way = BooleanArray(steps + 1); var i = steps; while (b != null && i >= 0) { way[i] = b.pressed; b = b.parent; i-- }
        return way
    }
}

/** A run being played. Call [step] once for each step of the clock, then read and clear [events]. */
class CubeRun(val start: CubeState) {
    private val parts = HashMap<Int, CubePart>()
    val total = if (start.endless) Int.MAX_VALUE else Cube.parts(start.level)
    var n = start.part; private set
    var x = .0f; private set
    var body = Cube.start(CubeMode.CUBE); private set
    var lastY = 0f; private set
    var turn = 0f; private set
    var bumps = start.bumps; private set
    var jumps = start.jumps; private set
    val gems = HashSet(start.gems)
    val events = ArrayList<CubeEvent>()
    var downFor = -1f; private set
    var done = false; private set
    var over = false; private set
    var lastGem: CubeThing? = null; private set
    private var tap = 0; private val close = ArrayList<CubeThing>()

    fun part(i: Int): CubePart? = if (i < 0 || i >= total) null else parts.getOrPut(i) { if (parts.size > 8) parts.keys.filter { it < i - 4 }.forEach { parts.remove(it) }; Cube.part(start, i) }
    val now get() = part(n)!!
    val mode get() = now.mode
    /** Cells since the first part of this run, so the picture can place everything on one line. Parts before it lie far away. */
    private val froms = HashMap<Int, Float>()
    fun from(i: Int): Float { if (i < start.part) return -1e6f; froms[i]?.let { return it }; val f = if (i == start.part) 0f else from(i - 1) + part(i - 1)!!.length; froms[i] = f; return f }
    val place get() = from(n) + x
    val metres get() = start.far + place.toInt()
    val progress get() = if (start.endless) 0f else (n + x / now.length) / total

    /** A tap is remembered for a tenth of a second, so one that comes a little early still counts. */
    fun press() { if (downFor < 0f) tap = 12 }

    init { enter() }
    private fun enter() { x = 0f; body = Cube.start(mode); lastY = body.y; turn = 0f; tap = 0 }

    fun step(hold: Boolean) {
        if (done || over) return
        if (downFor >= 0f) { downFor += Cube.DT; if (downFor > .75f) { downFor = -1f; if (start.endless) { over = true; events += CubeEvent.OVER } else { enter(); events += CubeEvent.BACK } }; return }
        lastY = body.y; x += Cube.DX; val p = now; Cube.near(p, x, close); val ready = tap > 0
        val orb = p.mode == CubeMode.CUBE && !body.ground
        Cube.step(body, p.mode, x, ready, hold && p.mode == CubeMode.SHIP || hold && p.mode == CubeMode.CUBE && heldLong(hold), close)
        if (tap > 0) tap--
        body.did?.let { e -> if (e == CubeEvent.JUMP || e == CubeEvent.ORB || e == CubeEvent.FLIP || e == CubeEvent.PAD) { tap = 0; if (e != CubeEvent.PAD) jumps++ }; events += e }
        if (orb && body.did == CubeEvent.ORB) tap = 0
        for (t in close) if (t.kind == CubeKind.GEM && n * 1000 + t.id !in gems && abs(t.x - x) < t.w + .55f && abs(t.y - body.y - .5f) < t.w + .55f) { gems += n * 1000 + t.id; lastGem = t; events += CubeEvent.GEM }
        // The cube turns in the air and lies flat again when it lands.
        turn = when (p.mode) {
            CubeMode.CUBE -> if (!body.ground) turn + 375f * Cube.DT else { val flat = kotlin.math.round(turn / 90f) * 90f; turn + (flat - turn) * .25f }
            CubeMode.BALL -> turn + (if (body.up) -1 else 1) * 7.5f * 115f * Cube.DT
            CubeMode.SHIP -> turn + (-body.vy * 5.2f - turn) * .16f
        }
        if (body.dead) { bumps++; downFor = 0f; events += CubeEvent.BUMP; return }
        if (x >= p.length) {
            if (n + 1 >= total) { done = true; events += CubeEvent.GOAL; return }
            val before = p.mode; val late = x - p.length; val b = body; n++; enter(); x = late
            if (mode == before && mode == CubeMode.CUBE) { body = b; b.used = 0; lastY = b.y } else { events += CubeEvent.GATE }
            events += CubeEvent.FLAG
        }
    }
    private var heldFor = 0
    /** Holding keeps the cube jumping each time it lands. */
    private fun heldLong(h: Boolean): Boolean { heldFor = if (h) heldFor + 1 else 0; return heldFor > 24 && body.ground }
    fun letGo() { heldFor = 0 }
    fun toState() = start.copy(part = n, bumps = bumps, gems = gems.toList(), jumps = jumps, far = start.far + from(n).toInt())
}
