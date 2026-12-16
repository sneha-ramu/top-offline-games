package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.random.Random

/**
 * Star Defenders: a cannon slides along the ground under a marching formation. The formation steps sideways, drops a
 * row at each edge and steps faster the fewer are left. Only one cannon shot flies at a time. Four shields crumble a
 * little where anything hits them; the formation wipes them away if it gets that low. A mystery ship crosses the top
 * now and then. Lengths are in units, the field is [W] by [H], y grows down.
 * A level is one wave; a bomb costs a star and a landing pushes the formation back up and costs a star, never the
 * level. Endless goes wave after wave with three cannons and ends when they are gone or the formation lands.
 */
@Serializable data class DefShot(val x: Float, val y: Float, val vy: Float, val kind: Int = 0)
@Serializable data class DefUfo(val x: Float, val vx: Float, val points: Int)
@Serializable data class DefState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val wave: Int = 1,
    val x: Float = Def.W / 2, val alive: String = "", val rows: Int = 4, val cols: Int = 7, val fx: Float = 1f, val fy: Float = 1.6f, val dir: Int = 1, val tick: Float = 0f, val frame: Int = 0,
    val shot: DefShot? = null, val bombs: List<DefShot> = emptyList(), val shields: List<String> = emptyList(), val ufo: DefUfo? = null, val ufoIn: Float = 18f,
    val score: Int = 0, val lives: Int = 3, val fails: Int = 0, val safe: Float = 0f, val dead: Float = 0f, val calm: Float = 0f, val nextLife: Int = 10_000, val time: Float = 0f
) { val isUsable get() = level >= 1 && alive.length == rows * cols && shields.size == 4 && lives > 0 && x.isFinite() && (alive.contains('1') || calm > 0f) }

enum class DefEvent { SHOT, ALIEN, SHIELD, BOMB, HIT, LANDED, UFO, UFO_DOWN, UFO_GONE, STEP, WAVE, CLEAR, OVER, LIFE, BACK }
class DefHappening(val event: DefEvent, val x: Float = 0f, val y: Float = 0f, val kind: Int = 0, val count: Int = 0)

object Def {
    const val W = 11f; const val H = 16f; const val GUN_Y = 15f; const val SX = .95f; const val SY = .82f; const val AW = .72f; const val AH = .56f
    const val SHIELD_Y = 13f; const val PX = .1f; const val SW = 14; const val SH = 9; const val SHOT = 15f
    /** Each row's kind from the top: 2 blinkers, 1 crabbits, 0 bloblings. */
    fun kind(row: Int, rows: Int) = if (row == 0) 2 else if (row <= (rows - 1) / 2) 1 else 0
    fun points(kind: Int) = when (kind) { 2 -> 30; 1 -> 20; else -> 10 }
    fun hard(level: Int, endless: Boolean, wave: Int) = if (endless) (wave - 1) * 1.3f + .5f else (level - 1).toFloat()
    fun rows(d: Float) = min(5, 3 + (d / 3f).toInt())
    fun cols(d: Float) = min(8, 6 + (d / 4f).toInt())
    fun startY(d: Float, endless: Boolean, wave: Int) = 1.6f + if (endless) min(2.4f, (wave - 1) * .4f) else min(1.6f, d * .1f)
    fun shieldX(i: Int) = W * (i + 1) / 5f
    /** Seconds between steps of the formation: slower when full, quicker as it thins out. */
    fun tickFor(d: Float, left: Int, all: Int) = .045f + (.62f - min(.25f, d * .018f)) * (left / all.toFloat()).pow(.85f)
    fun bombChance(d: Float) = min(1.6f, .45f + d * .08f)   // bombs a second
    fun stars(fails: Int) = if (fails == 0) 3 else if (fails <= 2) 2 else 1

    /** A shield: a dome of little blocks with an arch cut out underneath. */
    fun shield(): String { val b = StringBuilder()
        for (j in 0 until SH) for (i in 0 until SW) { val corner = (j == 0 && (i < 3 || i > SW - 4)) || (j == 1 && (i < 1 || i > SW - 2)); val arch = j >= SH - 3 && i in 4..SW - 5 && !(j == SH - 3 && (i == 4 || i == SW - 5))
            b.append(if (corner || arch) '0' else '1') }
        return b.toString() }

    fun new(level: Int, endless: Boolean, seed: Int): DefState {
        val d = hard(level, endless, 1); val rows = rows(d); val cols = cols(d)
        return DefState(level, endless, if (endless) seed else level * 53 + 7, 1, W / 2, "1".repeat(rows * cols), rows, cols, (W - (cols - 1) * SX) / 2f, startY(d, endless, 1), 1,
            tick = tickFor(d, 1, 1), shields = List(4) { shield() }, ufoIn = if (d < 1f) 1e9f else 16f)
    }
}

class DefRun(start: DefState) {
    val level = start.level; val endless = start.endless; val seed = start.seed
    var wave = start.wave; private set
    var x = start.x; private set
    var px = x; private set
    var rows = start.rows; private set
    var cols = start.cols; private set
    var cells = BooleanArray(start.alive.length) { start.alive[it] == '1' }; private set
    var fx = start.fx; private set
    var fy = start.fy; private set
    var dir = start.dir; private set
    var tick = start.tick; private set
    var frame = start.frame; private set
    var shot = start.shot; private set
    var bombs = ArrayList(start.bombs); private set
    val shields = start.shields.map { s -> s.map { it == '1' }.toBooleanArray() }
    var ufo = start.ufo; private set
    var ufoIn = start.ufoIn; private set
    var score = start.score; private set
    var lives = start.lives; private set
    var fails = start.fails; private set
    var safe = start.safe; private set
    var dead = start.dead; private set
    var calm = start.calm; private set
    var nextLife = start.nextLife; private set
    var time = start.time; private set
    /** Changes whenever a shield loses a block, so the picture of the shields is only made again then. */
    var shieldsChanged = 0; private set
    var moving = 0; var firing = false
    val events = ArrayList<DefHappening>()
    var done = false; private set
    var over = false; private set
    private val rng = Random(seed * 41 + wave * 7 + (time * 50).toInt())
    val d get() = Def.hard(level, endless, wave)
    val left get() = cells.count { it }
    val all get() = rows * cols

    fun alienX(col: Int) = fx + col * Def.SX
    fun alienY(row: Int) = fy + row * Def.SY
    fun aliveAt(row: Int, col: Int) = cells[row * cols + col]

    /** Moves the cannon by [dx], as a finger drags. */
    fun slide(dx: Float) { if (!done && !over && dead <= 0f) x = (x + dx).coerceIn(.5f, Def.W - .5f) }
    fun fire() {
        if (done || over || dead > 0f || shot != null || calm > 0f) return
        shot = DefShot(x, Def.GUN_Y - .45f, -Def.SHOT); events += DefHappening(DefEvent.SHOT, x)
    }

    fun step(dt: Float) {
        if (done || over) return
        px = x; time += dt; safe = max(0f, safe - dt)
        if (dead > 0f) { dead -= dt; if (dead <= 0f) { dead = 0f; if (endless && lives <= 0) { over = true; events += DefHappening(DefEvent.OVER, count = score); return }; safe = 1.5f; events += DefHappening(DefEvent.BACK) } }
        else { if (moving != 0) x = (x + moving * 6f * dt).coerceIn(.5f, Def.W - .5f); if (firing) fire() }
        if (calm > 0f) { calm -= dt; if (calm <= 0f) nextWave(); return }
        march(dt); flyShot(dt); flyBombs(dt); flyUfo(dt)
        if (!done && left == 0) {
            if (endless) { calm = 2.2f; bombs.clear(); shot = null; ufo = null; events += DefHappening(DefEvent.CLEAR, count = wave) }
            else { done = true; events += DefHappening(DefEvent.CLEAR, count = score) }
        }
    }

    private fun march(dt: Float) {
        tick -= dt; if (tick > 0f) return
        tick = Def.tickFor(d, left, all); frame = 1 - frame
        var lo = 99f; var hi = -99f; var low = -99f
        for (r in 0 until rows) for (c in 0 until cols) if (aliveAt(r, c)) { lo = min(lo, alienX(c)); hi = max(hi, alienX(c)); low = max(low, alienY(r)) }
        if (lo > 90f) return
        val step = .22f
        if ((dir > 0 && hi + step > Def.W - .45f) || (dir < 0 && lo - step < .45f)) { fy += .42f; dir = -dir; low += .42f } else fx += dir * step
        events += DefHappening(DefEvent.STEP, count = frame)
        // The formation wipes away any shield it reaches.
        for ((i, s) in shields.withIndex()) { var hit = false
            for (r in 0 until rows) for (c in 0 until cols) if (aliveAt(r, c)) { val ax = alienX(c); val ay = alienY(r); if (abs(ay - Def.SHIELD_Y) > 1f) continue
                for (j in 0 until Def.SH) for (k in 0 until Def.SW) { val q = j * Def.SW + k; if (!s[q]) continue; val bx = Def.shieldX(i) + (k - Def.SW / 2f + .5f) * Def.PX; val by = Def.SHIELD_Y + (j - Def.SH / 2f + .5f) * Def.PX
                    if (abs(bx - ax) < Def.AW / 2 && abs(by - ay) < Def.AH / 2) { s[q] = false; hit = true } } }
            if (hit) shieldsChanged++ }
        // Landing.
        if (low >= Def.GUN_Y - .5f) {
            events += DefHappening(DefEvent.LANDED)
            if (endless) { lives = 0; dead = 1.6f; events += DefHappening(DefEvent.HIT, x, Def.GUN_Y) }
            else { fails++; fy -= 4f * .42f + .3f; dead = 1.4f; bombs.clear(); events += DefHappening(DefEvent.HIT, x, Def.GUN_Y) }
            return
        }
        // Bombs from the lowest alien of a column.
        val chance = Def.bombChance(d) * tick
        if (bombs.size < 2 + (d / 3).toInt() && rng.nextFloat() < chance * 1.5f) {
            val open = (0 until cols).filter { c -> (0 until rows).any { aliveAt(it, c) } }
            // Most bombs come from near the cannon, the rest from anywhere.
            val near = open.minByOrNull { abs(alienX(it) - x) }
            val c = if (near != null && rng.nextFloat() < .45f) near else open.random(rng)
            val r = (rows - 1 downTo 0).first { aliveAt(it, c) }
            bombs += DefShot(alienX(c), alienY(r) + .3f, 3.6f + min(2.2f, d * .15f), rng.nextInt(3)); events += DefHappening(DefEvent.BOMB, alienX(c), alienY(r))
        }
    }

    private fun flyShot(dt: Float) {
        val s = shot ?: return
        val y0 = s.y; val y1 = s.y + s.vy * dt
        // Aliens.
        for (r in 0 until rows) for (c in 0 until cols) if (aliveAt(r, c)) { val ax = alienX(c); val ay = alienY(r)
            if (abs(s.x - ax) < Def.AW / 2 && y1 < ay + Def.AH / 2 && y0 > ay - Def.AH / 2) { cells[r * cols + c] = false; shot = null; val k = Def.kind(r, rows); add(Def.points(k)); events += DefHappening(DefEvent.ALIEN, ax, ay, k, left); return } }
        // The mystery ship.
        ufo?.let { u -> if (abs(s.x - u.x) < .55f && y1 < .9f + .25f && y0 > .9f - .25f) { add(u.points); events += DefHappening(DefEvent.UFO_DOWN, u.x, .9f, count = u.points); ufo = null; ufoIn = 14f + rng.nextFloat() * 10f; shot = null; return } }
        // Bombs: a shot meeting a bomb takes both away.
        val b = bombs.firstOrNull { abs(it.x - s.x) < .14f && it.y > y1 - .1f && it.y < y0 + .2f }
        if (b != null) { bombs.remove(b); shot = null; events += DefHappening(DefEvent.SHIELD, s.x, y1, 1); return }
        if (chip(s.x, y0, y1, true)) { shot = null; return }
        shot = if (y1 < -.3f) null else s.copy(y = y1)
    }

    private fun flyBombs(dt: Float) {
        val it = bombs.iterator(); val keep = ArrayList<DefShot>()
        while (it.hasNext()) { val b = it.next(); val y1 = b.y + b.vy * dt
            if (chip(b.x, b.y, y1, false)) continue
            if (dead <= 0f && safe <= 0f && abs(b.x - x) < .42f && y1 > Def.GUN_Y - .3f && b.y < Def.GUN_Y + .25f) {
                events += DefHappening(DefEvent.HIT, x, Def.GUN_Y); dead = 1.4f; if (endless) lives-- else fails++; continue }
            if (y1 > Def.H) { events += DefHappening(DefEvent.SHIELD, b.x, Def.H - .5f, 2); continue }
            keep += b.copy(y = y1) }
        bombs = keep
    }

    private fun flyUfo(dt: Float) {
        val u = ufo
        if (u == null) { ufoIn -= dt; if (ufoIn <= 0f && left > 3) { val l = rng.nextBoolean(); ufo = DefUfo(if (l) -.6f else Def.W + .6f, if (l) 2.2f else -2.2f, listOf(50, 100, 150, 200, 300)[rng.nextInt(5)]); events += DefHappening(DefEvent.UFO) }; return }
        val nx = u.x + u.vx * dt
        ufo = if (nx < -.8f || nx > Def.W + .8f) { ufoIn = 16f + rng.nextFloat() * 10f; events += DefHappening(DefEvent.UFO_GONE); null } else u.copy(x = nx)
    }

    /** Takes a bite out of a shield where something passing from [y0] to [y1] at [x] meets it. */
    private fun chip(x: Float, y0: Float, y1: Float, up: Boolean): Boolean {
        for ((i, s) in shields.withIndex()) { val k = round((x - Def.shieldX(i)) / Def.PX + Def.SW / 2f - .5f).toInt(); if (k !in 0 until Def.SW) continue
            val rowsIn = (0 until Def.SH).map { j -> j to Def.SHIELD_Y + (j - Def.SH / 2f + .5f) * Def.PX }.filter { (_, by) -> by in min(y0, y1) - Def.PX / 2..max(y0, y1) + Def.PX / 2 }
            val order = if (up) rowsIn.reversed() else rowsIn
            for ((j, by) in order) if (s[j * Def.SW + k]) {
                for (dj in -2..2) for (dk in -2..2) { val jj = j + dj; val kk = k + dk; if (jj !in 0 until Def.SH || kk !in 0 until Def.SW) continue
                    val far = dj * dj + dk * dk; if (far <= 1 || far <= 5 && rng.nextFloat() < .55f) s[jj * Def.SW + kk] = false }
                shieldsChanged++; events += DefHappening(DefEvent.SHIELD, x, by, if (up) 0 else 2); return true }
        }
        return false
    }

    private fun add(p: Int) { score += p; if (endless && score >= nextLife) { lives++; nextLife += 10_000; events += DefHappening(DefEvent.LIFE, count = lives) } }

    private fun nextWave() {
        wave++; val dd = d; val r = Def.rows(dd); val c = Def.cols(dd)
        rows = r; cols = c; cells = BooleanArray(r * c) { true }; fx = (Def.W - (c - 1) * Def.SX) / 2f; fy = Def.startY(dd, endless, wave); dir = 1; tick = .6f; bombs.clear(); shot = null
        for (s in shields) Def.shield().forEachIndexed { q, ch -> s[q] = ch == '1' }; shieldsChanged++; ufoIn = 14f; safe = 1f
        events += DefHappening(DefEvent.WAVE, count = wave)
    }

    fun toState() = DefState(level, endless, seed, wave, x, cells.joinToString("") { if (it) "1" else "0" }, rows, cols, fx, fy, dir, tick, frame, shot, bombs.toList(),
        shields.map { s -> s.joinToString("") { if (it) "1" else "0" } }, ufo, ufoIn, score, lives, fails, safe, dead, calm, nextLife, time)
}
