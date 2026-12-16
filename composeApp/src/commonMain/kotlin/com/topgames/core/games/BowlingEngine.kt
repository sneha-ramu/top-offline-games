package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Ten-pin bowling. Metres: x across the lane (0 in the middle), y along it from the foul line; the head pin stands
 * at y = [Bowling.LEN]. The ball skids straight on the oil, then hooks with its spin; on the pin deck the ball and the
 * pins are discs that knock each other about, and a pin pushed hard enough falls.
 */

@Serializable
data class BowlState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false, val challenge: Boolean = false,
    val rolls: List<List<Int>> = listOf(emptyList(), emptyList()), val turn: Int = 0,
    val standing: List<Boolean> = List(10) { true },
    val winner: Int = -1, val best: Int = 0, val won: Int = 0, val lost: Int = 0, val games: Int = 0,
    /** Spare challenge: which rack of [Bowling.RACKS] this is, and how many were cleared. */
    val rack: Int = 0, val cleared: Int = 0
) {
    val players get() = if (endless || challenge) 1 else 2
    val over get() = winner >= 0
    fun score(p: Int) = Bowling.total(rolls[p])
}

data class BowlThrow(val x: Float, val angle: Float, val speed: Float, val spin: Float)
/** A throw worked out in full: the ball and each pin, 120 times a second, which pins fell and when. */
class BowlRun(val ball: List<Pair<Float, Float>>, val pins: List<FloatArray>, val fell: List<Int>, val fallAt: IntArray, val fallWay: FloatArray, val gutter: Boolean, val hitAt: Int)
class BowlResult(val state: BowlState, val knocked: Int, val strike: Boolean, val spare: Boolean, val run: BowlRun)

object Bowling {
    const val HALF = .527f
    const val LEN = 18.29f
    const val BALL = .109f
    const val PIN = .060f
    const val OIL = 12.2f
    const val DT = 1f / 240f
    /** Every second sample is kept for the picture. */
    const val KEEP = 2
    val Spots: List<Pair<Float, Float>> = (0 until 4).flatMap { row -> (0..row).map { i -> (i - row / 2f) * .3048f to LEN + row * .2639f } }
    /** The pin numbers as bowlers call them, in [Spots] order. */
    val Names = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
    /** Leaves for the spare challenge, hardest last: the pins still standing (0-based). */
    val RACKS: List<List<Int>> = listOf(listOf(9), listOf(6), listOf(1, 4), listOf(2, 5), listOf(0, 2, 5), listOf(3, 6), listOf(5, 9), listOf(1, 3, 7), listOf(4), listOf(0, 4), listOf(2, 4, 8), listOf(1, 2, 4), listOf(6, 9))

    fun skill(level: Int) = (1f - exp(-(level - 1) / 7f)).coerceIn(0f, 1f)
    fun isChallenge(level: Int) = level % 3 == 0
    fun racksFor(level: Int) = 5
    fun needFor(level: Int) = if (level < 9) 3 else if (level < 21) 4 else 5
    fun rackFor(s: BowlState, i: Int): List<Int> { val r = Random(s.seed * 13 + i); val hard = min(RACKS.size, 4 + s.level / 2); return RACKS[r.nextInt(hard)] }

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, from: BowlState? = null, first: Int = 0): BowlState {
        val ch = !endless && !two && isChallenge(level)
        val s = BowlState(level, seed, endless, two, ch, turn = first, best = from?.best ?: 0, won = from?.won ?: 0, lost = from?.lost ?: 0, games = from?.games ?: 0)
        return if (ch) s.copy(standing = List(10) { it in rackFor(s, 0) }) else s
    }

    // ==================== SCORING ====================

    class Frame(val rolls: List<Int>, val total: Int?)

    /** The ten frames as far as they go, with running totals where they are known. */
    fun frames(r: List<Int>): List<Frame> {
        val out = ArrayList<Frame>(); var i = 0; var sum = 0
        for (f in 0 until 10) {
            if (i >= r.size) break
            if (f < 9) {
                if (r[i] == 10) { val bonus = if (i + 2 < r.size) r[i + 1] + r[i + 2] else null; sum += 10 + (bonus ?: 0); out += Frame(listOf(10), if (bonus != null) sum else null); i += 1 }
                else if (i + 1 < r.size) { val two = r[i] + r[i + 1]; val bonus = if (two == 10) r.getOrNull(i + 2) else 0; sum += two + (bonus ?: 0); out += Frame(listOf(r[i], r[i + 1]), if (bonus != null) sum else null); i += 2 }
                else { out += Frame(listOf(r[i]), null); i += 1 }
            } else {
                val rest = r.subList(i, min(r.size, i + 3)); val done = rest.size == 3 || rest.size == 2 && rest[0] + rest[1] < 10
                sum += rest.sum(); out += Frame(rest, if (done) sum else null); i += rest.size
            }
        }
        return out
    }
    fun total(r: List<Int>): Int = frames(r).lastOrNull { it.total != null }?.total ?: 0
    /** The score so far counting only pins: what the board shows while bonuses wait. */
    fun soFar(r: List<Int>): Int { val f = frames(r); return f.lastOrNull { it.total != null }?.total ?: 0 }
    fun done(r: List<Int>): Boolean = frames(r).let { it.size == 10 && it[9].total != null }
    fun frameIndex(r: List<Int>): Int { val f = frames(r); if (f.isEmpty()) return 0; val last = f.last(); val i = f.size - 1; val closed = if (i < 9) last.rolls.size == 2 || last.rolls[0] == 10 else last.total != null; return if (closed) min(9, f.size) else i }
    /** True when the next ball of [r] starts with a full rack. */
    fun freshRack(r: List<Int>): Boolean {
        val f = frames(r); if (f.isEmpty()) return true; val i = f.size - 1; val last = f.last()
        if (i < 9) return last.rolls.size == 2 || last.rolls[0] == 10
        val q = last.rolls; return when (q.size) { 1 -> q[0] == 10; 2 -> q[0] == 10 && q[1] == 10 || q[0] != 10 && q[0] + q[1] == 10; else -> true }
    }
    /** How a roll is written on the card: X, /, - or the number. */
    fun marks(f: Frame, tenth: Boolean): List<String> {
        val out = ArrayList<String>(); val q = f.rolls
        for ((k, v) in q.withIndex()) {
            val spare = k > 0 && q[k - 1] != 10 && q[k - 1] + v == 10 && (!tenth || k == 1 || q[0] == 10 && k == 2 && q[1] != 10)
            out += when { spare && (k == 1 || tenth) -> "/"; v == 10 -> "X"; v == 0 -> "-"; else -> "$v" }
        }
        return out
    }

    // ==================== THE THROW ====================

    /** The whole throw from the foul line with these pins up. */
    fun roll(standing: List<Boolean>, t: BowlThrow): BowlRun {
        val ballPath = ArrayList<Pair<Float, Float>>(); val pinPaths = ArrayList<FloatArray>()
        var x = t.x; var y = 0f; var vx = sin(t.angle) * t.speed; var vy = cos(t.angle) * t.speed; var gutter = false; var n = 0
        val pinsAt = FloatArray(20) { k -> val sp = Spots[k / 2]; if (k % 2 == 0) sp.first else sp.second }
        fun keep(bx: Float, by: Float, pins: FloatArray) { if (n % KEEP == 0) { ballPath += bx to by; pinPaths += pins.copyOf() } }
        // Down the lane.
        while (y < LEN - .55f) {
            if (!gutter) { if (y > OIL) vx += t.spin * 1.25f * DT * (1f - (y - OIL) / 14f) }
            vy -= .045f * DT * vy; x += vx * DT; y += vy * DT
            if (!gutter && abs(x) > HALF - BALL * .35f) { gutter = true; x = (HALF + .05f) * (if (x > 0) 1 else -1); vx = 0f }
            keep(x, y, pinsAt); n++
        }
        val fallAt = IntArray(10) { -1 }; val way = FloatArray(10); var hitAt = -1
        val discs = ArrayList<Disc>(); val ball = Disc(x, y, BALL, 7f).also { it.vx = vx; it.vy = vy }; discs += ball
        val pins = Spots.mapIndexed { i, (px, py) -> Disc(px, py, PIN, 1.5f).also { it.live = standing[i] } }; discs += pins
        if (gutter) ball.live = false
        val walls = listOf(Wall(-HALF - .06f, LEN - .8f, -HALF - .06f, LEN + 1.3f), Wall(HALF + .06f, LEN + 1.3f, HALF + .06f, LEN - .8f), Wall(-HALF - .06f, LEN + 1.3f, HALF + .06f, LEN + 1.3f))
        val deck = DiscTable(discs, walls, slide = 3.2f, bounce = .72f, cushion = .45f, rub = .1f)
        var steps = 0; var gx = x; var gy = y
        while (steps < 240 * 4) {
            if (ball.live && ball.y < LEN + .6f) ball.vx += t.spin * .5f * DT
            if (ball.live) { val sp = ball.speed; if (sp > .5f) { val keepUp = 3.2f * DT * .85f; ball.vx *= (sp + keepUp) / sp; ball.vy *= (sp + keepUp) / sp } }
            deck.step(DT) { what, a, b, s -> if (what == Touch.DISC && hitAt < 0 && (a === ball || b === ball)) hitAt = ballPath.size }
            if (gutter) { gy += vy * DT; if (gy > LEN + 1.3f) gy = LEN + 1.3f }
            for ((i, p) in pins.withIndex()) {
                if (!p.live || fallAt[i] >= 0) continue
                val moved = hypot(p.x - Spots[i].first, p.y - Spots[i].second)
                if (p.speed > .30f || moved > .05f) { fallAt[i] = ballPath.size; way[i] = if (p.speed > .01f) atan2(p.vy, p.vx) else atan2(p.y - Spots[i].second, p.x - Spots[i].first) }
            }
            if (ball.live && ball.y > LEN + 1.15f) ball.live = false
            for (p in pins) if (p.live && (p.y > LEN + 1.25f || abs(p.x) > HALF + .055f)) { p.stop() }
            val now = FloatArray(20) { k -> val p = pins[k / 2]; if (k % 2 == 0) p.x else p.y }
            keep(if (gutter) gx else ball.x, if (gutter) gy else ball.y, now); n++; steps++
            if (steps > 60 && deck.still && (!gutter || gy >= LEN + 1.3f)) break
        }
        val fell = (0 until 10).filter { standing[it] && fallAt[it] >= 0 }
        return BowlRun(ballPath, pinPaths, fell, fallAt, way, gutter, hitAt)
    }

    /** Plays one ball for the player whose turn it is. */
    fun play(s: BowlState, t: BowlThrow): BowlResult {
        val run = roll(s.standing, t); val knocked = run.fell.size; val wasFull = s.standing.all { it }
        val left = s.standing.mapIndexed { i, up -> up && i !in run.fell }
        if (s.challenge) {
            val ok = left.none { it }; val cleared = s.cleared + if (ok) 1 else 0; val rack = s.rack + 1
            val total = racksFor(s.level); val need = needFor(s.level)
            val winner = if (cleared >= need) 0 else if (cleared + (total - rack) < need) 1 else -1
            val next = s.copy(rack = rack, cleared = cleared, winner = winner, standing = if (winner < 0) List(10) { it in rackFor(s, rack) } else left)
            return BowlResult(next, knocked, false, ok, run)
        }
        val p = s.turn; val mine = s.rolls[p] + knocked; val rolls = s.rolls.toMutableList().also { it[p] = mine }
        val strike = wasFull && knocked == 10; val spare = !wasFull && left.none { it }
        val closed = done(mine) || frames(mine).size < 10 && freshRack(mine)
        var turn = p; var standing = if (freshRack(mine)) List(10) { true } else left
        if (s.players == 2 && closed) { val o = 1 - p; if (!done(s.rolls[o])) { turn = o; standing = List(10) { true } } }
        var next = s.copy(rolls = rolls, turn = turn, standing = standing)
        val allDone = (0 until s.players).all { done(rolls[it]) }
        if (allDone) {
            val a = total(rolls[0]); val b = if (s.players == 2) total(rolls[1]) else 0
            val w = if (s.players == 1) 0 else if (a > b) 0 else if (b > a) 1 else 2
            next = next.copy(winner = w, best = max(s.best, a), games = s.games + 1, won = s.won + if (w == 0) 1 else 0, lost = s.lost + if (w == 1) 1 else 0)
        }
        return BowlResult(next, knocked, strike, spare, run)
    }

    // ==================== THE COMPUTER ====================

    /** Where the computer aims: the throw that knocks the most over, tried in its head, then thrown with a human hand. */
    fun think(s: BowlState, k: Float = skill(s.level), rng: Random = Random(s.seed * 7 + s.rolls.sumOf { it.size } * 31 + s.rack)): BowlThrow {
        val best = plan(s.standing)
        fun shaky() = (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val e = 1f - k
        return BowlThrow((best.x + shaky() * (.012f + .05f * e)).coerceIn(-.45f, .45f), best.angle + shaky() * (.0012f + .006f * e), (best.speed * (1f + shaky() * (.01f + .04f * e))).coerceIn(5.5f, 10f), (best.spin + shaky() * (.03f + .2f * e)).coerceIn(-1f, 1f))
    }

    /** A good throw for these pins: searched over where to stand and where to aim, preferring throws that still work a little off. */
    fun plan(standing: List<Boolean>): BowlThrow {
        val up = (0 until 10).filter { standing[it] }; if (up.isEmpty()) return BowlThrow(0f, 0f, 7.5f, .4f)
        val full = up.size == 10; val spin = if (full) .55f else .25f; val speed = if (full) 7.6f else 8.2f
        val cx = if (full) .06f else up.map { Spots[it].first }.average().toFloat()
        var best = BowlThrow(0f, 0f, speed, spin); var top = -1f
        // Where the ball would be at the pins without aim, then aim to land at cx.
        val drift = run { val r = roll(List(10) { false }, BowlThrow(0f, 0f, speed, spin)); r.ball.minByOrNull { abs(it.second - LEN) }?.first ?: 0f }
        for (sx in listOf(-.25f, -.12f, 0f, .12f, .25f)) for (dx in listOf(-.10f, -.05f, -.02f, 0f, .02f, .05f, .10f)) {
            val goal = cx + dx - drift; val angle = atan2(goal - sx, LEN)
            val t = BowlThrow(sx, angle, speed, spin); val n = roll(standing, t).fell.size
            if (n.toFloat() > top) { val wob = roll(standing, t.copy(angle = angle + .002f)).fell.size + roll(standing, t.copy(angle = angle - .002f)).fell.size; val v = n + wob * .2f; if (v > top) { top = v; best = t } }
        }
        return best
    }
}
