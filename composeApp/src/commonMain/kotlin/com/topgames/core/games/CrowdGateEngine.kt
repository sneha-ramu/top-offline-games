package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** [kind] 0 multiplies everybody who runs through, 1 adds [n] new runners and then needs a moment to fill up again. [move]: how far it slides to both sides. */
@Serializable data class CrowdDoor(val kind: Int, val n: Int, val x: Float, val y: Float, val w: Float, val move: Float = 0f, val pace: Float = 0f, var wait: Float = 0f)
@Serializable data class CrowdBlock(val x: Float, val y: Float, val w: Float)
/** Many runners in plain arrays, so that hundreds of them cost next to nothing. [p] is how many one runner counts for, [been] remembers the gates it has used. */
class CrowdBand(val most: Int) { val x = FloatArray(most); val y = FloatArray(most); val p = FloatArray(most); val pop = FloatArray(most); val been = IntArray(most); var n = 0
    fun add(x0: Float, y0: Float, power: Float = 1f, gates: Int = 0): Boolean { if (n >= most) return false; x[n] = x0; y[n] = y0; p[n] = power; been[n] = gates; pop[n] = .2f; n++; return true }
    fun drop(k: Int) { n--; x[k] = x[n]; y[k] = y[n]; p[k] = p[n]; been[k] = been[n]; pop[k] = pop[n] } }
class CrowdEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

/** Only what matters is saved: the castle, the base and the gates. The runners themselves come back in a second. */
@Serializable data class CrowdState(
    val level: Int, val endless: Boolean, val seed: Int, var fort: Int, var castle: Float, var castleMax: Float, var base: Float = 100f, var aim: Float = 0f, var time: Float = 0f, var charge: Float = 0f, var wave: Float = 5f, var waves: Int = 0,
    var doors: MutableList<CrowdDoor> = mutableListOf(), var blocks: MutableList<CrowdBlock> = mutableListOf(), var score: Int = 0, var fire: Float = 0f, var fallen: Float = 0f
) { @Transient val mine = CrowdBand(620); @Transient val theirs = CrowdBand(420); @Transient val events = ArrayList<CrowdEvent>(); @Transient var dice = Random(seed) }

/** A field 10 wide and 22 long. We stand at y = 0, the other castle at y = 22. */
object CrowdGate {
    const val HALF = 4.7f; const val LONG = 22f; const val PACE = 4.3f; const val FULL = 90f; const val CHAMP = 40f
    /** Rises level by level up to twelve and then only gently, so that a good stream always wins. */
    private fun might(s: CrowdState) = if (s.fort <= 12) s.fort.toFloat() else 12f + (s.fort - 12) * if (s.endless) .35f else .06f
    fun new(level: Int, seed: Int, endless: Boolean): CrowdState { val s = CrowdState(level, endless, seed, if (endless) 1 else level, 1f, 1f); build(s); return s }
    private fun build(s: CrowdState) {
        val n = s.fort; val r = Random(s.seed * 31 + n * 977); s.castleMax = (130f + 55f * minOf(n, 12) + 22f * (n - 12).coerceIn(0, 20) + maxOf(0, n - 32) * 8f) * 1.05f; s.castle = s.castleMax; s.wave = 5f; s.waves = 0; s.fallen = 0f
        fun times(n0: Int, x: Float, y: Float, w: Float, move: Float = 0f, pace: Float = 0f) = CrowdDoor(0, n0, x, y, w, move, pace)
        fun plus(n0: Int, x: Float, y: Float, w: Float, move: Float = 0f, pace: Float = 0f) = CrowdDoor(1, n0, x, y, w, move, pace)
        val m = if (r.nextBoolean()) 1f else -1f; val q = .34f + minOf(n, 20) * .009f
        val plans: List<() -> Pair<List<CrowdDoor>, List<CrowdBlock>>> = listOf(
            { listOf(times(2, -2.3f * m, 9f, 3.6f), plus(10, 2.5f * m, 11f, 2.6f)) to emptyList() },
            { listOf(times(2, 0f, 8f, 3f, 2.8f, q), times(2, 0f, 14f, 3.4f)) to emptyList() },
            { listOf(times(3, -3.1f * m, 9.5f, 2.2f), times(2, 1.6f * m, 9.5f, 4.2f), plus(12, 0f, 15f, 2.4f, 2.6f, q)) to listOf(CrowdBlock(0f, 12.2f, 2.2f)) },
            { listOf(plus(14, -2.6f * m, 7.5f, 2.4f), times(2, 2.4f * m, 10f, 3.4f), times(2, -2.0f * m, 14.5f, 3f, 1.6f, q)) to listOf(CrowdBlock(2.4f * m, 13.4f, 2.4f)) },
            { listOf(times(4, 0f, 12f, 2.5f, 3.0f, q), times(2, -3f * m, 8f, 2.6f), times(2, 3f * m, 8f, 2.6f)) to listOf(CrowdBlock(0f, 8f, 2f)) },
            { listOf(times(2, 0f, 6.8f, 3.2f, 2.6f, q), times(2, 0f, 11f, 3f, 2.8f, -q), times(2, 0f, 15.4f, 3.4f)) to emptyList() },
            { listOf(times(3, -3.2f * m, 13.5f, 2.2f), plus(16, 3.2f * m, 13.5f, 2.2f), times(2, 0f, 8f, 2.6f, 2.8f, q)) to listOf(CrowdBlock(0f, 13.5f, 3.2f)) },
            { listOf(times(2, -2.4f * m, 8f, 3.4f), times(3, 2.8f * m, 12f, 2f, 1.2f, q * 1.2f), times(2, -2.4f * m, 15.5f, 3.4f)) to listOf(CrowdBlock(-.2f * m, 10.5f, 1.8f)) }
        )
        val (d, b) = plans[if (n <= 3) n - 1 else (n - 1 + r.nextInt(3)) % plans.size](); s.doors = d.toMutableList(); s.blocks = b.toMutableList()
    }
    fun doorX(d: CrowdDoor, time: Float) = if (d.move == 0f) d.x else d.x + d.move * sin(time * d.pace * 1.9f)

    private const val CELL = .5f; private const val GX = 22; private const val GY = 50
    private val head = IntArray(GX * GY); private val link = IntArray(1040)
    private fun cell(x: Float, y: Float) = ((y + 1f) / CELL).toInt().coerceIn(0, GY - 1) * GX + ((x + 5.5f) / CELL).toInt().coerceIn(0, GX - 1)

    /** One sixtieth of a second. [firing]: the finger is down. */
    fun step(s: CrowdState, dt: Float, firing: Boolean) {
        val r = s.dice; s.time += dt; val a = s.mine; val b = s.theirs
        if (s.castle <= 0f) { s.fallen += dt; for (k in b.n - 1 downTo 0) if (r.nextFloat() < dt * 6f) { s.events += CrowdEvent("puff", b.x[k], b.y[k], 1); b.drop(k) }; if (s.endless && s.fallen > 2.4f) { s.fort++; s.base = minOf(100f, s.base + 35f); a.n = 0; b.n = 0; build(s); s.events += CrowdEvent("next", 0f, 12f, s.fort); return } }
        if (s.base <= 0f) return
        // We send runners as long as the finger is down.
        if (firing && s.castle > 0f) { s.fire += dt * 10f; while (s.fire >= 1f) { s.fire -= 1f; if (a.add(s.aim + (r.nextFloat() - .5f) * 1.7f, .4f + r.nextFloat() * .5f)) { s.charge = minOf(FULL, s.charge + 1f); s.events += CrowdEvent("go", s.aim, .6f) } } }
        // The others come in groups with a pause in between, a little larger each time.
        if (s.castle > 0f) { s.wave -= dt; if (s.wave <= 0f) { s.waves++; val n = might(s); val many = ((6 + n * 1.5f + minOf(s.waves, 8) * (2 + n / 3) * .45f) * .72f).toInt(); for (k in 0 until minOf(many, 90)) b.add((r.nextFloat() - .5f) * minOf(8f, 2.4f + many * .09f), 20.2f + r.nextFloat() * minOf(2.5f, many * .06f)); if (s.fort >= 4 && s.waves % 3 == 0) b.add((r.nextFloat() - .5f) * 5f, 20f, 12f + n * 1.5f); s.wave = maxOf(5f, 8.5f - n * .10f); s.events += CrowdEvent("horn", 0f, 20f) } }
        // Gates.
        for (d in s.doors) if (d.wait > 0f) d.wait = maxOf(0f, d.wait - dt)
        move(s, a, dt, 1f); move(s, b, dt, -1f)
        s.doors.forEachIndexed { q, d -> val bit = 1 shl q; val x = doorX(d, s.time); val w = d.w / 2
            var k = a.n - 1; while (k >= 0) { if (a.been[k] and bit == 0 && abs(a.y[k] - d.y) < .12f && abs(a.x[k] - x) < w) { a.been[k] = a.been[k] or bit
                if (d.kind == 0) { for (m in 1 until d.n) if (!a.add((a.x[k] + (r.nextFloat() - .5f) * 1.9f).coerceIn(-HALF, HALF), a.y[k] - r.nextFloat() * .55f, a.p[k].coerceAtMost(3f), a.been[k])) { a.p[k] += 1f }; s.events += CrowdEvent("door", a.x[k], d.y, q) }
                else if (d.wait <= 0f) { d.wait = 4.5f; for (m in 0 until d.n) a.add((x + (r.nextFloat() - .5f) * d.w).coerceIn(-HALF, HALF), d.y - r.nextFloat() * .8f, 1f, a.been[k]); s.events += CrowdEvent("plus", x, d.y, d.n) } }; k-- } }
        // Two sides meeting: one for one. Everybody looks only into the squares around himself.
        head.fill(-1); for (k in 0 until b.n) { val c = cell(b.x[k], b.y[k]); link[k] = head[c]; head[c] = k }
        var gone = false; for (k in 0 until a.n) { if (a.p[k] <= 0f) continue; val c = cell(a.x[k], a.y[k]); val big = a.p[k] > 14f; loop@ for (oy in -1..1) for (ox in -1..1) { val cc = c + oy * GX + ox; if (cc !in head.indices) continue; var j = head[cc]; while (j >= 0) { if (b.p[j] > 0f) { val reach = .40f + (if (big) .35f else 0f) + (if (b.p[j] > 5f) .35f else 0f); val dx = a.x[k] - b.x[j]; val dy = a.y[k] - b.y[j]; if (dx * dx + dy * dy < reach * reach) { val m = minOf(a.p[k], b.p[j]); a.p[k] -= m; b.p[j] -= m; gone = true; s.score += 1; s.events += CrowdEvent("puff", (a.x[k] + b.x[j]) / 2, (a.y[k] + b.y[j]) / 2, if (b.p[j] <= 0f) 1 else 0); if (a.p[k] <= 0f) break@loop } }; j = link[j] } } }
        if (gone) { for (k in a.n - 1 downTo 0) if (a.p[k] <= 0f) a.drop(k); for (k in b.n - 1 downTo 0) if (b.p[k] <= 0f) b.drop(k) }
        // At the castle and at home.
        for (k in a.n - 1 downTo 0) if (a.y[k] > LONG - 1.1f) { if (s.castle > 0f) { s.castle -= a.p[k]; s.score += a.p[k].toInt().coerceAtLeast(1); s.events += CrowdEvent("hit", a.x[k], a.y[k], a.p[k].toInt()); if (s.castle <= 0f) { s.castle = 0f; s.score += 100; s.events += CrowdEvent("fall", 0f, LONG) } }; a.drop(k) }
        for (k in b.n - 1 downTo 0) if (b.y[k] < .5f) { s.base = maxOf(0f, s.base - 1.5f * b.p[k].coerceAtMost(12f)); s.events += CrowdEvent("ouch", b.x[k], b.y[k]); b.drop(k) }
        if (s.base > 0f) s.base = minOf(100f, s.base + dt * .8f)
    }
    private fun move(s: CrowdState, a: CrowdBand, dt: Float, way: Float) {
        head.fill(-1); for (k in 0 until a.n) { val big = a.p[k] > 5f; if (a.pop[k] > 0f) a.pop[k] -= dt; var x = a.x[k]; var y = a.y[k]; val v = PACE * (if (way > 0) 1f else .46f) * (if (big) .72f else .94f + (k % 7) * .02f); y += way * v * dt
            // Towards the gate of the castle, or of our base, in the last stretch.
            if (way > 0 && y > 17.5f) x += (x * .30f - x) * dt * 1.6f; if (way < 0 && y < 5f) x += (s.aim * .3f - x) * dt * .35f
            for (b in s.blocks) if (abs(y - b.y) < .62f && abs(x - b.x) < b.w / 2 + .22f) { if (abs(a.y[k] - b.y) >= .60f) y = a.y[k]; x += (if (x >= b.x) 1f else -1f) * dt * 4.2f }
            // Keeps a little distance from whoever stands in the same square.
            val c = cell(x, y); val j = head[c]; if (j >= 0) { val dx = x - a.x[j]; val dy = y - a.y[j]; val push = dt * 2.1f; x += if (dx > 0f || dx == 0f && k % 2 == 0) push else -push; y += if (dy > 0f) push * .4f else -push * .4f }; link[k] = j; head[c] = k
            a.x[k] = x.coerceIn(-HALF, HALF); a.y[k] = y }
    }
    /** The big one: worth many runners. Comes when enough of ours have gone. */
    fun champion(s: CrowdState): Boolean { if (s.charge < FULL || s.castle <= 0f) return false; s.charge = 0f; s.mine.add(s.aim, .8f, CHAMP + minOf(s.fort, 20)); s.events += CrowdEvent("champ", s.aim, .8f); return true }
    fun won(s: CrowdState) = !s.endless && s.castle <= 0f
    fun lost(s: CrowdState) = s.base <= 0f
    fun stars(s: CrowdState) = if (s.base > 70f) 3 else if (s.base > 35f) 2 else 1
}
