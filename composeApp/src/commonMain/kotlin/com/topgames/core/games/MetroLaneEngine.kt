package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Something on the rails. [z] is where it begins (in metres from the start), [long] its length. [moves]: a train that comes towards us. */
class MetroThing(val kind: Int, val lane: Int, val z: Float, val long: Float, val look: Int, val moves: Boolean = false)
class MetroCoin(val id: Int, val lane: Int, val z: Float, val y: Float)
/** One stretch of track. It always has a way through, and is made from the seed alone, so it never has to be saved. */
class MetroPart(val z: Float, val long: Float, val speed: Float, val things: List<MetroThing>, val coins: List<MetroCoin>, val open: Int)

@Serializable data class MetroState(
    val level: Int, val endless: Boolean, val seed: Int, val goal: Int, val forCoins: Boolean,
    var dist: Float = 0f, var lane: Int = 0, var x: Float = 0f, var y: Float = 0f, var up: Float = 0f, var slide: Float = 0f, var coins: Int = 0, var bumps: Int = 0, var down: Float = 0f, var safe: Float = 0f, var speed: Float = 8f,
    var magnet: Float = 0f, var board: Float = 0f, var twice: Float = 0f, var time: Float = 0f, var over: Boolean = false, var taken: MutableList<Int> = mutableListOf()
) { @Transient val parts = ArrayList<MetroPart>(); @Transient val events = ArrayList<String>(); @Transient var from = 0; @Transient var ground = 0f }

object MetroLane {
    const val LOW = 0; const val HIGH = 1; const val CRATE = 2; const val TRAIN = 3; const val RAMP = 4; const val MAGNET = 5; const val BOARD = 6; const val TWICE = 7
    const val WIDE = 2.2f; const val ROOF = 2.9f; const val WAGON = 7f; private const val FALL = 27f; private const val JUMP = 9.9f; const val SLIDE = .72f
    val Runners = listOf("Mila", "Tom", "Aki", "Zuri", "Ben", "Nora"); fun cost(k: Int) = if (k == 0) 0 else 60 + k * 60

    fun new(level: Int, seed: Int, endless: Boolean): MetroState { val coins = !endless && level % 3 == 0; return MetroState(level, endless, seed, if (endless) 0 else if (coins) minOf(40 + level * 4, 160) else minOf(350 + level * 45, 1400), coins) }
    private fun pace(s: MetroState, k: Int) = if (s.endless) 9f + minOf(8f, k * .085f) else 8.6f + minOf(3.6f, s.level * .14f) + minOf(1.6f, k * .05f)
    private fun hard(s: MetroState, k: Int) = if (s.endless) minOf(1f, k / 55f) else minOf(1f, (s.level - 1) / 22f)

    fun part(s: MetroState, k: Int): MetroPart { while (s.parts.size <= k) s.parts += build(s, s.parts.size); return s.parts[k] }
    private fun build(s: MetroState, k: Int): MetroPart {
        val r = Random(s.seed * 7919L + k * 104_729L); val v = pace(s, k); val long = v * 3.3f; val z = if (k == 0) 22f else s.parts[k - 1].let { it.z + it.long }; val d = hard(s, k); val things = ArrayList<MetroThing>(); val coins = ArrayList<MetroCoin>(); val before = if (k == 0) 0 else s.parts[k - 1].open
        // The way through is never more than one lane away from the last one when it gets fast.
        var open = r.nextInt(-1, 2); if (d > .5f && abs(open - before) > 1) open = 0
        fun coin(lane: Int, z0: Float, n: Int, y: Float = .9f, arc: Float = 0f) { for (j in 0 until n) { val q = if (n == 1) 0f else j / (n - 1f) * 2 - 1; coins += MetroCoin(k * 64 + coins.size, lane, z0 + j * 1.55f, y + arc * (1 - q * q)) } }
        /** A row of barriers with at least one lane that a jump, a duck or nothing at all gets you through. */
        fun row(at: Float, way: Int, treat: Boolean) { for (l in -1..1) { val q = r.nextFloat(); val kind = if (l == way) (if (q < .55f - d * .35f) -1 else if (q < .80f) LOW else HIGH) else if (q < .42f - d * .30f) -1 else if (q < .62f) LOW else if (q < .80f) HIGH else CRATE; if (kind >= 0) things += MetroThing(kind, l, at, if (kind == CRATE) 1.6f else .35f, r.nextInt(4)); if (l == way && treat) when (kind) { LOW -> coin(l, at - 3.7f, 6, .9f, 1.5f); HIGH -> coin(l, at - 3f, 5, .45f); else -> coin(l, at - 4f, 6) } } }
        val kind = if (k == 0) 9 else if (k == 1) 8 else r.nextInt(8).let { if (d < .08f && it in 4..5 && s.level <= 1) 0 else it }
        when (kind) {
            9 -> coin(0, z + 3f, 7)
            8 -> { open = r.nextInt(-1, 2); things += MetroThing(LOW, 0, z + long * .5f, .35f, 0); coin(0, z + long * .5f - 3.7f, 6, .9f, 1.5f) }
            0, 1 -> if (r.nextFloat() < .25f + d * .75f) { row(z + long * .22f, open, r.nextBoolean()); val next = if (d > .7f || r.nextBoolean()) (open + r.nextInt(-1, 2)).coerceIn(-1, 1) else open; open = next; row(z + long * .74f, next, true) } else row(z + long * .5f, open, true)
            2, 3 -> { val two = r.nextFloat() < .25f + d * .55f; val skip = if (two) 9 else listOf(-1, 0, 1).filter { it != open }.random(r); val n = if (long > 34f && r.nextBoolean()) 3 else 2; for (l in -1..1) if (l != open && l != skip) things += MetroThing(TRAIN, l, z + 4f + r.nextFloat() * 2f, WAGON * n, r.nextInt(5)); if (skip != 9 && r.nextBoolean()) things += MetroThing(CRATE, skip, z + long * .55f, 1.6f, 0); if (d > .25f && r.nextFloat() < d) things += MetroThing(if (r.nextBoolean()) LOW else HIGH, open, z + 12f, .35f, 1); coin(open, z + 5f, 4); coin(open, z + 15f, 6) }
            4, 5 -> { val l = listOf(-1, 0, 1).filter { it != open }.random(r); val other = -open - l; things += MetroThing(TRAIN, l, z + long * .60f, WAGON * 2, r.nextInt(5), true); if (r.nextFloat() < d) things += MetroThing(CRATE, other, z + long * .5f, 1.6f, 1); coin(open, z + long * .35f, 8) }
            else -> { val l = listOf(-1, 0, 1).filter { it != open }.random(r); val other = -open - l; val n = if (long > 32f) 3 else 2; val a = z + 3f; things += MetroThing(RAMP, l, a, 4f, 0); things += MetroThing(TRAIN, l, a + 4f, WAGON * n, r.nextInt(5)); coin(l, a + 6f, n * 4, ROOF + .9f); if (r.nextFloat() < .3f + d * .4f) things += MetroThing(TRAIN, other, a + 4f + WAGON, WAGON * (n - 1), r.nextInt(5)) else if (r.nextBoolean()) things += MetroThing(CRATE, other, z + long * .6f, 1.6f, 2); if (r.nextFloat() < d) things += MetroThing(LOW, open, z + long * .5f, .35f, 2) else coin(open, z + long * .4f, 4) }
        }
        if (k % 6 == 3) { val taken = things.filter { it.lane == open }; val at = z + long * .96f; if (taken.none { at in it.z - 2f..it.z + it.long + 2f }) things += MetroThing(listOf(MAGNET, BOARD, TWICE)[(k / 6 + s.seed) % 3], open, at, .8f, 0) }
        return MetroPart(z, long, v, things, coins, open)
    }
    /** Where a thing is now. A train that moves is exactly at its place when we get there, so it is never in two ways at once. */
    fun place(s: MetroState, t: MetroThing) = if (t.moves) t.z + maxOf(-30f, (t.z - s.dist) * .75f) else t.z
    fun near(s: MetroState, behind: Float, ahead: Float): IntRange { var a = 0; while (part(s, a).let { it.z + it.long } < s.dist - behind) a++; var b = a; while (part(s, b).let { it.z + it.long } < s.dist + ahead) b++; return maxOf(0, a - 1)..b }

    fun press(s: MetroState, way: Int) { if (s.over || s.down > 0f) return
        when (way) { 0 -> if (s.y <= s.ground + .05f) { s.up = JUMP; s.slide = 0f; s.events += "jump" } else wish = s.time
            1 -> { if (s.y > s.ground + .05f) s.up = -16f; s.slide = SLIDE; s.events += "slide" }
            2, 3 -> { val l = (s.lane + if (way == 2) -1 else 1); if (l in -1..1) { s.from = s.lane; s.lane = l; s.events += "lane" } else s.events += "edge" } } }
    private var wish = -9f

    fun step(s: MetroState, dt: Float) {
        if (s.over) return; s.time += dt; if (s.down > 0f) { s.down -= dt; if (s.down <= 0f) { s.down = 0f; if (s.endless) { s.over = true; s.events += "over"; return }; s.safe = 2.2f; s.lane = freest(s); s.from = s.lane; s.y = 0f; s.up = 0f; s.events += "back" } else return }
        val r = near(s, 12f, 12f); val want = part(s, r.first + 1).speed; s.speed += (want - s.speed) * dt * .6f
        val old = s.dist; s.dist += s.speed * dt; if (s.safe > 0f) s.safe -= dt; if (s.slide > 0f) s.slide -= dt; if (s.magnet > 0f) s.magnet -= dt; if (s.twice > 0f) s.twice -= dt; if (s.board > 0f) { s.board -= dt; if (s.board <= 0f) s.events += "unboard" }
        val goalX = s.lane * WIDE; s.x += (goalX - s.x).coerceIn(-dt * 13.5f, dt * 13.5f); val l = (s.x / WIDE).roundToInt()
        // What is under the feet, and what stands in the way.
        var ground = 0f; var hit: MetroThing? = null; var side = false
        for (k in r) for (t in part(s, k).things) { if (t.lane != l) continue; val z = place(s, t); val before = if (t.moves) t.z + maxOf(-30f, (t.z - old) * .75f) else t.z; val inside = s.dist + .30f > z && s.dist - .15f < z + t.long; if (!inside) continue
            when (t.kind) { RAMP -> ground = maxOf(ground, ((s.dist + .2f - z) / t.long).coerceIn(0f, 1f) * ROOF).also { if (s.y < it - 1f) { hit = t; side = true } }
                TRAIN -> if (s.y >= ROOF - .75f) ground = maxOf(ground, ROOF) else { hit = t; side = old + .30f > before + .01f }
                CRATE -> if (s.y < 1.75f) { hit = t; side = old + .30f > before + .01f }; LOW -> if (s.y < .62f) { hit = t; side = old + .30f > before + .01f }; HIGH -> if (s.y < 2.0f && s.slide <= 0f) { hit = t; side = old + .30f > before + .01f }
                else -> if (abs(s.y - ground) < 1.6f) { val id = -(k + 1); if (id !in s.taken) { s.taken += id; when (t.kind) { MAGNET -> s.magnet = 11f; BOARD -> s.board = 16f; else -> s.twice = 13f }; s.events += when (t.kind) { MAGNET -> "magnet"; BOARD -> "board"; else -> "twice" } } } } }
        s.ground = ground; s.up -= FALL * dt; s.y += s.up * dt; if (s.y <= ground) { if (s.up < -3f && s.y < ground) s.events += "land"; s.y = ground; s.up = 0f; if (s.time - wish < .13f) { wish = -9f; press(s, 0) } }
        hit?.let { t -> if (s.safe > 0f) return@let
            // Running into the side of a train only pushes us back; only running into the front counts.
            if (side && s.lane != s.from && t.kind == TRAIN) { s.lane = s.from; s.events += "knock" } else if (s.board > 0f) { s.board = 0f; s.safe = 2.4f; s.events += "crash" } else if (!side || t.kind != TRAIN) { s.bumps++; s.down = if (s.endless) .9f else 1.1f; s.slide = 0f; s.events += "bump" } else { s.safe = .4f } }
        for (k in r) for (c in part(s, k).coins) { if (c.id in s.taken) continue; val dz = c.z - s.dist; if (dz < -1f || dz > 7f) continue; val pull = s.magnet > 0f && dz < 6f; if (pull || abs(dz) < .75f && abs(c.lane * WIDE - s.x) < 1.15f && abs(c.y - .9f - s.y) < 1.05f) { s.taken += c.id; s.coins += if (s.twice > 0f) 2 else 1; s.events += if (pull) "pull ${c.id}" else "coin ${c.id}" } }
        if (s.taken.size > 160) { val least = (r.first - 1) * 64; s.taken.removeAll { it in 0 until least || it < 0 && -it - 1 < r.first - 1 } }
        if (!s.endless && (if (s.forCoins) s.coins >= s.goal else s.dist >= s.goal)) { s.over = true; s.events += "goal" }
    }
    private fun freest(s: MetroState): Int = intArrayOf(0, -1, 1).maxByOrNull { l -> var free = 60f; for (k in near(s, 4f, 60f)) for (t in part(s, k).things) if (t.lane == l && t.kind < MAGNET) { val z = place(s, t); if (z + t.long > s.dist - 1f) free = minOf(free, maxOf(0f, z - s.dist)) }; free } ?: 0
    fun reached(s: MetroState) = !s.endless && (if (s.forCoins) s.coins >= s.goal else s.dist >= s.goal)
    fun stars(s: MetroState) = if (s.bumps <= 1) 3 else if (s.bumps <= 4) 2 else 1
    fun score(s: MetroState) = s.dist.toInt() + s.coins * 5
}
@Serializable data class MetroPurse(val coins: Int = 0, val runner: Int = 0, val owned: List<Int> = listOf(0))
