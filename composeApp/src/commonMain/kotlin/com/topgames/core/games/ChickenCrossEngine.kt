package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Chicken Cross: hop a chicken up an endless strip of fields, roads, rivers and railway lines. Tap hops forward, a swipe
 * steps to the side or back. Cars and trains knock you over, water sinks you unless you ride a log or a lily pad, and a
 * hawk takes a chicken that dawdles at the bottom of the view. Coins lie about for the taking.
 * Solo levels end at a finish line; endless goes on for ever. In a race, two chickens cross the same world and the first
 * over the line wins; a knocked-over racer goes back to the last field after a short wait.
 * The world is made from the seed, row by row; everything that moves is worked out from the clock, so it never drifts.
 * Columns run 0 until [ChickenCrossRules.COLS], a cell's middle at c + 0.5; rows go up from 0.
 */
enum class ChickenCrossKind { GRASS, ROAD, RIVER, RAIL }

class ChickenCrossLane(val row: Int, val kind: ChickenCrossKind, val dir: Int = 1, val speed: Float = 0f, val period: Float = 20f,
                       /** Start and length of each car or log within one period, in pairs. */ val items: FloatArray = FloatArray(0),
                       /** Grass: columns with a tree or a rock. */ val blocks: Set<Int> = emptySet(),
                       /** Rail: seconds between trains and the offset of the first. */ val every: Float = 8f, val phase: Float = 0f,
                       val coin: Int = -1, val style: Int = 0) {
    /** Where item [i] starts at time [t], somewhere in -period/2 .. period/2 past the left edge. */
    fun itemX(i: Int, t: Float): Float {
        val base = items[i * 2] + dir * speed * t; var m = (base % period); if (m < 0) m += period
        return m - (period - ChickenCrossRules.COLS) / 2f
    }
    val count get() = items.size / 2
    fun len(i: Int) = items[i * 2 + 1]
    /** The train's front and back at time [t], or null when none is passing. */
    fun train(t: Float): Pair<Float, Float>? {
        var k = (t + phase) % every; if (k < 0) k += every
        if (k > ChickenCrossRules.TRAIN_TIME) return null
        val run = ChickenCrossRules.COLS + ChickenCrossRules.TRAIN_LEN * 2; val head = -ChickenCrossRules.TRAIN_LEN + run * (k / ChickenCrossRules.TRAIN_TIME)
        return if (dir > 0) (head to head - ChickenCrossRules.TRAIN_LEN) else (ChickenCrossRules.COLS - head to ChickenCrossRules.COLS - head + ChickenCrossRules.TRAIN_LEN)
    }
    /** Seconds until the next train arrives, 0 while one passes. */
    fun trainIn(t: Float): Float { var k = (t + phase) % every; if (k < 0) k += every; return if (k <= ChickenCrossRules.TRAIN_TIME) 0f else every - k }
}

/** The world, made row by row from a seed and kept. */
class ChickenCrossWorld(val seed: Int, val level: Int, val endless: Boolean, val finish: Int) {
    private val lanes = ArrayList<ChickenCrossLane>()
    private val rng = Random(seed * 31 + level * 7 + (if (endless) 5 else 0))
    fun lane(row: Int): ChickenCrossLane { if (row < 0) return ChickenCrossLane(row, ChickenCrossKind.GRASS, style = 1); while (lanes.size <= row) grow(); return lanes[row] }
    /** How hard the world is at a row, 0 to 1. */
    fun hard(row: Int): Float = if (endless) min(1f, row / 260f) else min(1f, (level - 1) / 16f + row / 400f)

    private fun grow() {
        val row = lanes.size
        if (row < 3 || (finish in 1..row)) { lanes += grass(row, if (row < 3) 0 else 2, row == 0); return }
        val d = hard(row); val roll = rng.nextFloat()
        val kind = when {
            row < 6 -> if (roll < .7f) ChickenCrossKind.ROAD else ChickenCrossKind.GRASS
            roll < .22f -> ChickenCrossKind.GRASS
            roll < .58f -> ChickenCrossKind.ROAD
            roll < .86f -> if (level >= 2 || endless || row > 12) ChickenCrossKind.RIVER else ChickenCrossKind.ROAD
            else -> if (level >= 3 || endless || row > 20) ChickenCrossKind.RAIL else ChickenCrossKind.GRASS
        }
        val n = when (kind) { ChickenCrossKind.GRASS -> 1 + rng.nextInt(2); ChickenCrossKind.ROAD -> 1 + rng.nextInt(2 + (d * 2.5f).toInt()); ChickenCrossKind.RIVER -> 1 + rng.nextInt(2 + (d * 1.5f).toInt()); ChickenCrossKind.RAIL -> 1 }
        var dir = if (rng.nextBoolean()) 1 else -1
        for (k in 0 until n) { val r = lanes.size; if (finish in 1..r) { lanes += grass(r, 2, false); break }
            lanes += when (kind) { ChickenCrossKind.GRASS -> grass(r, 1, false); ChickenCrossKind.ROAD -> road(r, dir, d); ChickenCrossKind.RIVER -> river(r, dir, d, k); ChickenCrossKind.RAIL -> rail(r, dir, d) }
            dir = -dir }
        // A field after anything dangerous, now and then, to catch a breath.
        if (kind != ChickenCrossKind.GRASS && rng.nextFloat() < .55f) { val r = lanes.size; if (finish !in 1..r) lanes += grass(r, 1, false) }
    }
    private fun grass(row: Int, trees: Int, start: Boolean): ChickenCrossLane {
        val blocks = HashSet<Int>()
        if (trees > 0) { val n = if (start) 0 else rng.nextInt(trees + 2); repeat(n) { val c = rng.nextInt(ChickenCrossRules.COLS); if (c != ChickenCrossRules.COLS / 2 || row > 3) blocks += c } }
        if (blocks.size >= ChickenCrossRules.COLS - 3) blocks.clear()
        val coin = if (!start && row > 2 && rng.nextFloat() < .4f) (0 until ChickenCrossRules.COLS).filter { it !in blocks }.random(rng) else -1
        return ChickenCrossLane(row, ChickenCrossKind.GRASS, blocks = blocks, coin = coin, style = row % 2)
    }
    private fun road(row: Int, dir: Int, d: Float): ChickenCrossLane {
        val speed = 1.3f + 2.4f * d + rng.nextFloat() * (1f + d); val items = ArrayList<Float>(); var at = 0f
        val truck = rng.nextFloat() < .35f; val gapMin = 3.2f - 1.3f * d
        while (at < 13f || items.isEmpty()) { val len = if (truck) 2f else 1f; items += at; items += len; at += len + gapMin + rng.nextFloat() * (2.5f - d) }
        val coin = if (rng.nextFloat() < .2f) rng.nextInt(ChickenCrossRules.COLS) else -1
        return ChickenCrossLane(row, ChickenCrossKind.ROAD, dir, speed, max(at, 14f), items.toFloatArray(), coin = coin, style = rng.nextInt(6))
    }
    private fun river(row: Int, dir: Int, d: Float, k: Int): ChickenCrossLane {
        if (rng.nextFloat() < .22f && k == 0) {
            // A still row of lily pads.
            val pads = ArrayList<Float>(); val cols = (0 until ChickenCrossRules.COLS).shuffled(rng).take(4 + rng.nextInt(2)).sorted()
            for (c in cols) { pads += c.toFloat(); pads += 1f }
            return ChickenCrossLane(row, ChickenCrossKind.RIVER, 1, 0f, ChickenCrossRules.COLS.toFloat(), pads.toFloatArray(), style = 1)
        }
        val speed = .9f + 1.3f * d + rng.nextFloat() * .8f; val items = ArrayList<Float>(); var at = 0f
        while (at < 13f) { val len = 2f + rng.nextInt(3) - (if (d > .6f && rng.nextBoolean()) 0f else 0f); items += at; items += len; at += len + 1.1f + rng.nextFloat() * (1.2f + d) }
        return ChickenCrossLane(row, ChickenCrossKind.RIVER, dir, speed, max(at, 13f), items.toFloatArray(), style = 0)
    }
    private fun rail(row: Int, dir: Int, d: Float) = ChickenCrossLane(row, ChickenCrossKind.RAIL, dir, 0f, every = 6.5f - 2.5f * d + rng.nextFloat() * 3f, phase = rng.nextFloat() * 6f)
}

@Serializable data class ChickenCrossBirdSave(val x: Float, val row: Int, val best: Int, val coins: Int, val check: Int, val cam: Float, val falls: Int = 0)

@Serializable data class ChickenCrossState(
    val level: Int = 1, val endless: Boolean = false, val mode: Int = 0, val seed: Int = 1, val time: Float = 0f,
    val birds: List<ChickenCrossBirdSave> = emptyList(), val taken: List<Int> = emptyList(), val started: Boolean = false, val points: Int = 0
) { val isUsable get() = level >= 1 && mode in 0..2 && birds.size == (if (mode == 0) 1 else 2) && birds.all { it.row >= 0 && it.x in 0f..ChickenCrossRules.COLS.toFloat() } }

enum class ChickenCrossEvent { HOP, BUMP, COIN, SQUASH, SPLASH, TRAIN, HAWK, SWEPT, BACK, FINISH, WON, LOST, OVER, BELL }
class ChickenCrossHappening(val event: ChickenCrossEvent, val who: Int, val x: Float = 0f, val row: Int = 0)

/** One chicken. [hop] runs 0 to 1 through a hop; [dead] is when it fell, or -1. */
class ChickenCrossBird(var x: Float, var row: Int) {
    var fromX = x; var fromRow = row; var hop = 1f; var face = 0; var queued = -1; var dead = -1f; var why = ChickenCrossEvent.HOP
    var best = row; var coins = 0; var check = row; var cam = row - 2f; var done = -1f; var bump = -9f; var falls = 0; var riding = 0f
    val flying get() = hop < 1f
}

object ChickenCrossRules {
    const val COLS = 9; const val HOP = .13f; const val TRAIN_LEN = 12f; const val TRAIN_TIME = 1.0f; const val VIEW = 11f; const val WAIT = 1.4f
    fun finish(level: Int) = min(110, 22 + level * 6)
    /** Stars for a finished level: by how many of the coins on the way were taken. */
    fun stars(coins: Int, offered: Int) = if (offered <= 0 || coins * 10 >= offered * 6) 3 else if (coins * 10 >= offered * 3) 2 else 1
    fun new(level: Int, endless: Boolean, mode: Int, seed: Int) = ChickenCrossState(level, endless && mode == 0, mode, seed, 0f,
        List(if (mode == 0) 1 else 2) { ChickenCrossBirdSave(if (mode == 0) 4.5f else if (it == 0) 3.5f else 5.5f, 1, 1, 0, 1, -1f) })
}

/** A run of the game: the world, the chickens and the clock. Turn it back into a [ChickenCrossState] to keep it. */
class ChickenCrossRun(s: ChickenCrossState) {
    val level = s.level; val endless = s.endless; val mode = s.mode; val seed = s.seed
    val finish = if (endless) -1 else if (mode == 0) ChickenCrossRules.finish(level) else 40 + min(30, (level - 1) * 2)
    val world = ChickenCrossWorld(seed, if (mode == 0) level else 3 + min(8, level / 2), endless, finish)
    var time = s.time; var started = s.started; var points = s.points; var over = false; var winner = -1
    val taken = HashSet(s.taken)
    val birds = s.birds.map { b -> ChickenCrossBird(b.x, b.row).also { it.best = b.best; it.coins = b.coins; it.check = b.check; it.cam = b.cam; it.falls = b.falls } }
    fun state() = ChickenCrossState(level, endless, mode, seed, time, birds.map { ChickenCrossBirdSave(if (it.dead >= 0) clearCol(it.check, 4.5f) else it.x.coerceIn(0f, ChickenCrossRules.COLS.toFloat()), if (it.dead >= 0) it.check else it.row, it.best, it.coins, it.check, if (it.dead >= 0) it.check - 2f else it.cam, it.falls) }, taken.toList(), started, points)

    /** How fast the view creeps up the world for a bird, rows a second. */
    private fun creep(b: ChickenCrossBird) = if (!started) 0f else .26f + .36f * world.hard(b.row) + (if (endless) min(.35f, b.row / 900f) else 0f)

    /** Asks bird [who] to hop: 0 forward, 1 right, 2 back, 3 left. A hop asked for near the end of one is kept for after it. */
    fun hop(who: Int, dir: Int, out: MutableList<ChickenCrossHappening>) {
        val b = birds[who]; if (over || b.dead >= 0 || b.done >= 0) return
        // Buffer one direction even when the next tap arrives just after takeoff.
        if (b.flying) { b.queued = dir; return }
        started = true
        val dx = when (dir) { 1 -> 1; 3 -> -1; else -> 0 }; val dr = when (dir) { 0 -> 1; 2 -> -1; else -> 0 }
        val toRow = b.row + dr; if (toRow < 0 || toRow < b.cam - .3f) { b.bump = time; b.face = dir; out += ChickenCrossHappening(ChickenCrossEvent.BUMP, who, b.x, b.row); return }
        val lane = world.lane(toRow)
        val here = world.lane(b.row)
        var tx = b.x + dx
        // Off a log or a pad onto anything but water, land in the middle of a cell.
        if (lane.kind != ChickenCrossKind.RIVER || here.kind != ChickenCrossKind.RIVER) tx = floor(tx).coerceIn(0f, ChickenCrossRules.COLS - 1f) + .5f
        if (lane.kind != ChickenCrossKind.RIVER && (b.x + dx < 0f || b.x + dx > ChickenCrossRules.COLS)) { b.bump = time; b.face = dir; out += ChickenCrossHappening(ChickenCrossEvent.BUMP, who, b.x, b.row); return }
        if (lane.kind == ChickenCrossKind.GRASS && floor(tx).toInt() in lane.blocks) { b.bump = time; b.face = dir; out += ChickenCrossHappening(ChickenCrossEvent.BUMP, who, b.x, b.row); return }
        b.fromX = b.x; b.fromRow = b.row; b.x = tx; b.row = toRow; b.hop = 0f; b.face = dir; b.queued = -1
        out += ChickenCrossHappening(ChickenCrossEvent.HOP, who, tx, toRow)
    }

    /** Moves time on by [dt] seconds. */
    fun step(dt: Float, out: MutableList<ChickenCrossHappening>) {
        time += dt
        if (over) return
        for ((who, b) in birds.withIndex()) {
            if (b.done >= 0) continue
            if (b.dead >= 0) {
                if (mode != 0 && time - b.dead > ChickenCrossRules.WAIT) { b.dead = -1f; b.row = b.check; b.x = clearCol(b.check, if (who == 0) 3.5f else 5.5f); b.hop = 1f; b.cam = b.row - 2f; b.fromX = b.x; b.fromRow = b.row; out += ChickenCrossHappening(ChickenCrossEvent.BACK, who, b.x, b.row) }
                continue
            }
            // The view follows the chicken and creeps on by itself.
            val want = b.row - 4.2f; b.cam += max(creep(b) * dt, (want - b.cam) * min(1f, dt * 3f)).coerceAtLeast(0f)
            if (b.flying) { b.hop = min(1f, b.hop + dt / ChickenCrossRules.HOP); if (!b.flying) land(who, b, out); continue }
            val lane = world.lane(b.row)
            if (lane.kind == ChickenCrossKind.RIVER && lane.speed > 0f) { b.x += lane.dir * lane.speed * dt; if (b.x < -.1f || b.x > ChickenCrossRules.COLS + .1f) { fall(who, b, ChickenCrossEvent.SWEPT, out); continue } }
            if (danger(lane, b.x, time)?.let { fall(who, b, it, out); true } == true) continue
            if (b.row < b.cam - .7f) { fall(who, b, ChickenCrossEvent.HAWK, out); continue }
            if (b.queued >= 0) { val q = b.queued; b.queued = -1; hop(who, q, out) }
        }
        if (mode == 0 && birds[0].dead >= 0 && !over) { over = true; out += ChickenCrossHappening(if (endless) ChickenCrossEvent.OVER else ChickenCrossEvent.LOST, 0) }
    }

    private fun land(who: Int, b: ChickenCrossBird, out: MutableList<ChickenCrossHappening>) {
        val lane = world.lane(b.row)
        if (lane.kind == ChickenCrossKind.RIVER) { val log = logUnder(lane, b.x, time); if (log == null) { fall(who, b, ChickenCrossEvent.SPLASH, out); return } }
        danger(lane, b.x, time)?.let { fall(who, b, it, out); return }
        if (b.row > b.best) { b.best = b.row; if (mode == 0) points += 10 }
        if (lane.kind == ChickenCrossKind.GRASS) b.check = max(b.check, b.row)
        val key = b.row * 16 + floor(b.x).toInt()
        if (lane.coin >= 0 && floor(b.x).toInt() == lane.coin && key !in taken) { taken += key; b.coins++; if (mode == 0) points += 25; out += ChickenCrossHappening(ChickenCrossEvent.COIN, who, b.x, b.row) }
        if (finish > 0 && b.row >= finish && b.done < 0) {
            b.done = time; out += ChickenCrossHappening(ChickenCrossEvent.FINISH, who, b.x, b.row)
            if (winner < 0) { winner = who; over = true; if (mode == 0) points += 300 + 100 * ChickenCrossRules.stars(b.coins, offered()); out += ChickenCrossHappening(ChickenCrossEvent.WON, who) }
        }
        if (b.queued >= 0) { val q = b.queued; b.queued = -1; hop(who, q, out) }
    }
    private fun fall(who: Int, b: ChickenCrossBird, why: ChickenCrossEvent, out: MutableList<ChickenCrossHappening>) { b.dead = time; b.why = why; b.falls++; b.hop = 1f; b.queued = -1; out += ChickenCrossHappening(why, who, b.x, b.row) }

    /** The coins lying on the way to the finish. */
    fun offered(): Int { var n = 0; for (r in 0 until max(finish, 0)) if (world.lane(r).coin >= 0) n++; return n }

    /** What would knock over a chicken standing at [x] on [lane] at time [t], or null. */
    fun danger(lane: ChickenCrossLane, x: Float, t: Float): ChickenCrossEvent? = when (lane.kind) {
        ChickenCrossKind.ROAD -> { var hit: ChickenCrossEvent? = null; for (i in 0 until lane.count) { val a = lane.itemX(i, t); if (x + .3f > a && x - .3f < a + lane.len(i)) hit = ChickenCrossEvent.SQUASH }; hit }
        ChickenCrossKind.RAIL -> lane.train(t)?.let { (h, tail) -> val lo = min(h, tail); val hi = max(h, tail); if (x + .3f > lo && x - .3f < hi) ChickenCrossEvent.TRAIN else null }
        ChickenCrossKind.RIVER -> if (logUnder(lane, x, t) == null) ChickenCrossEvent.SPLASH else null
        else -> null
    }
    fun logUnder(lane: ChickenCrossLane, x: Float, t: Float): Int? { for (i in 0 until lane.count) { val a = lane.itemX(i, t); if (x > a - .12f && x < a + lane.len(i) + .12f) return i }; return null }

    private fun clearCol(row: Int, near: Float): Float { val lane = world.lane(row); return (0 until ChickenCrossRules.COLS).filter { it !in lane.blocks }.minByOrNull { abs(it + .5f - near) }?.let { it + .5f } ?: near }

    /** For the computer: is standing at ([x], [row]) from time [t0] for [hold] seconds safe? */
    fun safe(row: Int, x0: Float, t0: Float, hold: Float): Boolean {
        val lane = world.lane(row); var x = x0; var t = t0
        if (lane.kind == ChickenCrossKind.GRASS) return floor(x).toInt() !in lane.blocks && x in 0f..ChickenCrossRules.COLS.toFloat()
        while (t <= t0 + hold) {
            if (danger(lane, x, t) != null) return false
            if (lane.kind == ChickenCrossKind.RIVER) { x += lane.dir * lane.speed * .05f; if (x < .2f || x > ChickenCrossRules.COLS - .2f) return false }
            t += .05f
        }
        return true
    }
}

/**
 * The computer's chicken. It looks a second or so ahead: tries every way of hopping and waiting in short steps, keeps
 * only plans where nothing hits it, and takes the first move of the plan that gets furthest. [skill] 0 to 1 sets how far
 * it looks, how quickly it reacts and how often it slips.
 */
class ChickenCrossBot(val who: Int, val skill: Float, seed: Int) {
    private val rng = Random(seed); private var think = 0f
    private val depth = 5 + (skill * 4).toInt()
    private val tick = .16f

    fun step(run: ChickenCrossRun, dt: Float, out: MutableList<ChickenCrossHappening>) {
        val b = run.birds[who]; if (b.dead >= 0 || b.done >= 0 || b.flying || !run.started || run.over) return
        think -= dt
        // A breath is only taken where nothing is coming; in danger it thinks again at once.
        if (think > 0f && !run.safe(b.row, b.x, run.time, think + .12f)) think = 0f
        if (think > 0f) return
        think = .04f + (1f - skill) * .12f + rng.nextFloat() * (1f - skill) * .1f
        val pick = plan(run, b)
        // A weaker computer now and then hops without looking.
        if (pick == null && rng.nextFloat() < (1f - skill) * .01f) { run.hop(who, 0, out); return }
        // After each hop a short breath, longer for a weaker computer, so a person can keep up with it.
        if (pick != null && pick >= 0) { run.hop(who, pick, out); think += .08f + (1f - skill) * .45f + rng.nextFloat() * (1f - skill) * .3f }
    }

    private class Node(val row: Int, val x: Float, val first: Int)

    /** The first move (0..3 a hop, -1 wait) of the best safe plan, or null if every plan ends badly. */
    private fun plan(run: ChickenCrossRun, b: ChickenCrossBird): Int? {
        var level = listOf(Node(b.row, b.x, -2)); val t0 = run.time
        var bestRow = Int.MIN_VALUE; var bestFirst: Int? = null
        for (d in 1..depth) {
            val t = t0 + (d - 1) * tick; val next = HashMap<Long, Node>()
            for (n in level) for (move in intArrayOf(0, 1, 3, -1, 2)) {
                val (row, x) = after(run, n, move, t) ?: continue
                if (row < run.birds[who].cam - .2f + (d * tick) * .5f) continue
                if (!run.safe(row, x, t + (if (move >= 0) ChickenCrossRules.HOP else 0f), if (move >= 0) tick - ChickenCrossRules.HOP + .04f else tick)) continue
                val nx = if (run.world.lane(row).kind == ChickenCrossKind.RIVER && run.world.lane(row).speed > 0f) x + run.world.lane(row).dir * run.world.lane(row).speed * tick else x
                val key = row * 1000L + (nx * 4).toInt()
                val first = if (n.first == -2) move else n.first
                val old = next[key]; if (old == null || (old.first == -1 && first == 0)) next[key] = Node(row, nx, first)
            }
            if (next.isEmpty()) break
            level = next.values.toList()
        }
        // Only plans that lasted the whole look ahead count; the furthest one, nearer the middle, waiting least.
        for (n in level) { if (n.first == -2) continue; val score = n.row * 100 - (if (n.first == -1) 5 else 0) - (kotlin.math.abs(n.x - ChickenCrossRules.COLS / 2f) * 4f).toInt(); if (score > bestRow) { bestRow = score; bestFirst = n.first } }
        return bestFirst
    }

    /** Where a hop [move] from [n] at time [t] lands, or null if it cannot be made. -1 waits. */
    private fun after(run: ChickenCrossRun, n: Node, move: Int, t: Float): Pair<Int, Float>? {
        if (move == -1) return n.row to n.x
        val dx = when (move) { 1 -> 1; 3 -> -1; else -> 0 }; val dr = when (move) { 0 -> 1; 2 -> -1; else -> 0 }
        val row = n.row + dr; if (row < 0) return null
        val lane = run.world.lane(row); val here = run.world.lane(n.row)
        var x = n.x + dx
        if (lane.kind != ChickenCrossKind.RIVER || here.kind != ChickenCrossKind.RIVER) x = floor(x).coerceIn(0f, ChickenCrossRules.COLS - 1f) + .5f
        if (lane.kind != ChickenCrossKind.RIVER && (n.x + dx < 0f || n.x + dx > ChickenCrossRules.COLS)) return null
        if (lane.kind == ChickenCrossKind.GRASS && floor(x).toInt() in lane.blocks) return null
        return row to x
    }
}
