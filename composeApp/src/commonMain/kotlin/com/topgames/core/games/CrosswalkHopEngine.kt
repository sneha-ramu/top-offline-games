package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One strip of the world. Cars, logs and trains run from the clock alone, so a lane needs no memory of its own. */
class HopLane(val kind: Int, val dir: Int = 1, val speed: Float = 0f, val period: Float = 1f, val at: FloatArray = FloatArray(0), val long: FloatArray = FloatArray(0), val look: IntArray = IntArray(0), val solid: BooleanArray = BooleanArray(0), val coin: Int = -1, val mark: Boolean = false)

/** Changes in place, sixty times a second. Columns go from 0 to 8, rows upwards from 0. */
@Serializable data class HopState(
    val level: Int, val endless: Boolean, val seed: Int, val goal: Int, var time: Float = 0f, var x: Float = 4f, var row: Int = 1, var toX: Float = 4f, var toRow: Int = 1, var hop: Float = 1f, var face: Int = 0, var next: Int = -1,
    var best: Int = 1, var home: Int = 1, var bumps: Int = 0, var coins: Int = 0, var taken: MutableList<Int> = mutableListOf(), var down: Float = 0f, var how: Int = 0, var over: Boolean = false
) { @Transient val lanes = ArrayList<HopLane>(); @Transient var dice: Random = Random(seed); @Transient var rest = 0; @Transient var way = 4; @Transient val events = ArrayList<String>() }

/** Hop over roads, rivers and railways. There is no clock to race: waiting is always safe on grass, and every lane has gaps that are long enough. */
object CrosswalkHop {
    const val COLS = 9; const val HOP = .15f; const val GRASS = 0; const val ROAD = 1; const val RIVER = 2; const val RAIL = 3; const val PADS = 4
    const val UP = 0; const val RIGHT = 1; const val DOWN = 2; const val LEFT = 3
    fun new(level: Int, seed: Int, endless: Boolean) = HopState(level, endless, seed, if (endless) 1_000_000 else 12 + minOf(level, 24) * 2)

    // ---------- the world ----------
    /** How lively it is: 0 at the very start, 1 after a long way. */
    private fun wild(s: HopState, row: Int) = if (s.endless) (row / 160f).coerceIn(.05f, 1f) else ((s.level - 1) / 24f).coerceIn(0f, .9f)
    fun lane(s: HopState, row: Int): HopLane { if (row < 0) return Edge; while (s.lanes.size <= row) { val from = s.lanes.size; grow(s); for (r in maxOf(1, from) until s.lanes.size) open(s, r) }; return s.lanes[row] }
    /** No pocket of grass is a trap: from every free stretch of a row you can always step straight up somewhere (or stand there and wait for a gap). */
    private fun open(s: HopState, row: Int) {
        val l = s.lanes[row]; val below = s.lanes[row - 1]; if (l.kind != GRASS && l.kind != PADS || below.kind != GRASS && below.kind != PADS || !s.endless && row > s.goal) return
        var c = 0; while (c < COLS) { if (below.solid[c]) { c++; continue }; val a = c; while (c < COLS && !below.solid[c]) c++
            if ((a until c).all { l.solid[it] }) l.solid[(a + c - 1) / 2] = false }
    }
    private val Edge = HopLane(GRASS, solid = BooleanArray(COLS) { true })
    private fun grow(s: HopState) {
        val r = s.dice; val from = s.lanes.size; if (from < 3) { s.lanes += HopLane(GRASS, solid = BooleanArray(COLS) { from == 0 && (it < 2 || it > 6) }); return }
        if (!s.endless && from >= s.goal) { s.lanes += HopLane(GRASS, solid = BooleanArray(COLS) { from > s.goal + 2 }, mark = from == s.goal); return }
        val w = wild(s, from); val left = if (s.endless) 99 else s.goal - from
        // A block of one kind, then at least one strip of grass to rest on.
        val what = if (s.level == 1 && !s.endless) (if (from < 12) ROAD else RIVER) else if (s.level == 2 && !s.endless && from > 13) RAIL else { val q = r.nextFloat(); if (q < .48f) ROAD else if (q < .84f) (if (r.nextFloat() < .22f) PADS else RIVER) else RAIL }
        val many = minOf(left - 1, when (what) { ROAD -> 1 + r.nextInt(2 + (w * 3).toInt()); RIVER -> 1 + r.nextInt(2 + (w * 2.4f).toInt()); RAIL -> if (w > .5f && r.nextBoolean()) 2 else 1; else -> 1 })
        var dir = if (r.nextBoolean()) 1 else -1
        for (k in 0 until many) { s.lanes += when (what) { ROAD -> road(r, w, dir); RIVER -> river(r, w, dir); RAIL -> HopLane(RAIL, dir, 26f, 6.5f + r.nextFloat() * 4f, floatArrayOf(r.nextFloat() * 6f), floatArrayOf(14f)); else -> { val open = BooleanArray(COLS) { r.nextFloat() < .38f }; open[s.way] = true; open[(s.way + 3 + r.nextInt(3)) % COLS] = true; HopLane(PADS, solid = BooleanArray(COLS) { !open[it] }) } }; dir = if (what == RIVER || r.nextFloat() < .6f) -dir else dir }
        val rest = if (s.lanes.size % 11 < 2) 2 else 1
        for (k in 0 until rest) { if (!s.endless && s.lanes.size >= s.goal) return
            // Trees never close the way: from the old opening to the new one every square is free.
            val old = s.way; s.way = (old + r.nextInt(7) - 3).coerceIn(0, COLS - 1); val after = s.lanes.last().kind; val thick = if (after == RIVER || after == PADS) .16f else .34f
            val solid = BooleanArray(COLS) { it !in minOf(old, s.way)..maxOf(old, s.way) && r.nextFloat() < thick }; var run = 0; for (c in 0 until COLS) { run = if (solid[c]) run + 1 else 0; if (run > 2) { solid[c] = false; run = 0 } }
            val c = r.nextInt(COLS); s.lanes += HopLane(GRASS, solid = solid, coin = if (r.nextFloat() < .55f && !solid[c]) c else -1, mark = k == 0 && s.lanes.size - s.rest >= 9).also { if (it.mark) s.rest = s.lanes.size } }
    }
    private fun road(r: Random, w: Float, dir: Int): HopLane {
        val speed = 1.5f + r.nextFloat() * 1.1f + w * 1.9f; val at = ArrayList<Float>(); val long = ArrayList<Float>(); val look = ArrayList<Int>(); var x = 0f; val big = r.nextFloat() < .28f
        // Every gap can be crossed calmly: at least the time of six hops, and more on quiet roads.
        while (x < 17f) { val l = if (big && r.nextBoolean()) 2.5f else 1.55f; at += x; long += l; look += if (l > 2f) 4 + r.nextInt(2) else r.nextInt(4); x += l + maxOf(2.4f, speed * (.95f + .35f * (1f - w))) + r.nextFloat() * (3.4f - 1.4f * w) }
        return HopLane(ROAD, dir, speed, x, at.toFloatArray(), long.toFloatArray(), look.toIntArray(), coin = if (r.nextFloat() < .28f) r.nextInt(COLS) else -1)
    }
    private fun river(r: Random, w: Float, dir: Int): HopLane {
        val speed = .75f + r.nextFloat() * .5f + w * .75f; val at = ArrayList<Float>(); val long = ArrayList<Float>(); var x = 0f
        while (x < 15f) { val l = if (w < .35f) 3f + r.nextInt(2) else 2f + r.nextInt(3); at += x; long += l; x += l + 1.1f + r.nextFloat() * (1f + w * .9f) }
        return HopLane(RIVER, dir, speed, x, at.toFloatArray(), long.toFloatArray(), IntArray(at.size))
    }
    /** Where the left end of the [k]th car or log is now. */
    fun place(l: HopLane, k: Int, time: Float): Float { val p = (l.at[k] + l.dir * l.speed * time) % l.period; return (if (p < 0) p + l.period else p) - 5f }
    /** The train's left end, or null while the line is free. [soon]: seconds until it comes. */
    fun train(l: HopLane, time: Float): Float? { val t = (time + l.at[0]) % l.period; val run = t * l.speed; return if (run > 30f + l.long[0]) null else if (l.dir > 0) run - l.long[0] - 8f else 22f - run }
    fun soon(l: HopLane, time: Float): Float { val t = (time + l.at[0]) % l.period; return if (t * l.speed < 30f) 0f else l.period - t }

    // ---------- hopping ----------
    fun press(s: HopState, way: Int) { if (s.over || s.down > 0f) return; if (s.hop < 1f) { s.next = way; return }; jump(s, way) }
    private fun jump(s: HopState, way: Int) {
        s.face = way; s.next = -1; val row = s.row + when (way) { UP -> 1; DOWN -> -1; else -> 0 }; var x = s.x + when (way) { RIGHT -> 1f; LEFT -> -1f; else -> 0f }; val l = lane(s, row)
        if (l.kind != RIVER) x = x.roundToInt().toFloat(); if (l.kind == RIVER && s.row != row && lane(s, s.row).kind != RIVER) x = x.roundToInt().toFloat()
        if (x < -.4f || x > COLS - .6f || row < maxOf(0, s.best - 14) || (l.kind == GRASS && l.solid[x.roundToInt().coerceIn(0, COLS - 1)])) { s.events += "no"; s.toX = s.x; s.toRow = s.row; s.hop = .55f; return }
        s.toX = x; s.toRow = row; s.hop = 0f; s.events += "hop"
    }
    /** The log under a place, or -1. */
    fun log(l: HopLane, x: Float, time: Float): Int = l.at.indices.firstOrNull { k -> val a = place(l, k, time); x > a - .62f && x < a + l.long[k] - .38f } ?: -1
    private fun hit(l: HopLane, x: Float, time: Float): Boolean = when (l.kind) { ROAD -> l.at.indices.any { k -> val a = place(l, k, time) - .5f; x + .30f > a + .06f && x - .30f < a + l.long[k] - .06f }; RAIL -> train(l, time)?.let { x + .3f > it && x - .3f < it + l.long[0] } ?: false; else -> false }

    fun step(s: HopState, dt: Float) {
        if (s.over) return; s.time += dt
        if (s.down > 0f) { s.down -= dt; if (s.down <= 0f) { s.down = 0f; if (s.endless) { s.over = true; return }; s.x = 4f; s.row = s.home; val l = lane(s, s.home); if (l.solid.getOrElse(4) { false }) s.x = (0 until COLS).filter { !l.solid[it] }.minByOrNull { abs(it - 4) }!!.toFloat(); s.toX = s.x; s.toRow = s.row; s.hop = 1f; s.face = UP; s.events += "back" }; return }
        val here = lane(s, s.row)
        if (s.hop < 1f) { s.hop += dt / HOP; val near = lane(s, if (s.hop < .5f) s.row else s.toRow); if (hit(near, s.x + (s.toX - s.x) * s.hop.coerceAtMost(1f), s.time)) { bump(s, 1); return }; if (s.hop >= 1f) land(s) }
        else { if (here.kind == RIVER) { s.x += here.dir * here.speed * dt; s.toX = s.x; if (s.x < -1.1f || s.x > COLS + .1f) { bump(s, 2); return } }; if (hit(here, s.x, s.time)) bump(s, 1) }
    }
    private fun land(s: HopState) {
        s.hop = 1f; s.x = s.toX; s.row = s.toRow; val l = lane(s, s.row)
        if (l.kind == RIVER) { val k = log(l, s.x, s.time); if (k < 0) { bump(s, 2); return }; val a = place(l, k, s.time); s.x = a + (s.x - a).roundToInt().coerceIn(0, l.long[k].toInt() - 1); s.toX = s.x; s.events += "log" }
        if (l.kind == PADS) { if (l.solid[s.x.roundToInt().coerceIn(0, COLS - 1)]) { bump(s, 2); return }; s.events += "log" }
        if (s.row > s.best) s.best = s.row; if (l.mark && s.row > s.home) { s.home = s.row; if (s.row < s.goal) s.events += "home" }
        if (l.coin >= 0 && abs(l.coin - s.x) < .5f && s.row !in s.taken) { s.taken += s.row; s.coins++; s.events += "coin" }
        if (s.row >= s.goal) { s.over = true; s.events += "goal"; return }
        if (s.next >= 0) jump(s, s.next)
    }
    private fun bump(s: HopState, how: Int) { s.bumps++; s.how = how; s.down = 1.0f; s.next = -1; s.x += (s.toX - s.x) * s.hop.coerceIn(0f, 1f); if (s.hop >= .5f) s.row = s.toRow; s.hop = 1f; s.events += if (how == 1) "bump" else "splash" }
    fun stars(s: HopState) = if (s.bumps == 0) 3 else if (s.bumps <= 3) 2 else 1

    /** Would standing at [x] in [row] be safe all the time from now + [from] to now + [to]? For tests and for the little helper arrow. */
    fun calm(s: HopState, row: Int, x: Float, from: Float, to: Float): Boolean { val l = lane(s, row); if (l.kind == GRASS) return !l.solid[x.roundToInt().coerceIn(0, COLS - 1)]; if (l.kind == PADS) return !l.solid[x.roundToInt().coerceIn(0, COLS - 1)]; var t = from; while (t <= to) { if (hit(l, x, s.time + t)) return false; t += .04f }; return true }

    // ---------- animals ----------
    val Animals = listOf("Duck", "Cat", "Frog", "Rabbit", "Pig", "Fox", "Penguin", "Panda", "Cow", "Koala", "Lion", "Unicorn")
    fun cost(animal: Int) = if (animal < 2) 0 else 5 + animal * 5
}
/** Coins and animals, kept from level to level. */
@Serializable data class HopPurse(val coins: Int = 0, val animal: Int = 0, val owned: List<Int> = listOf(0, 1), val bestRows: Int = 0)
