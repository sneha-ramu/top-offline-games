package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** A board of carrom between two flicks. Pieces: 0 striker, 1..9 light, 10..18 dark, 19 the red queen. The board is 1 wide and 1 long. */
@Serializable
data class CarromState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false,
    val xs: List<Float>, val ys: List<Float>, val down: List<Int> = emptyList(),
    /** 0: the lower player with the light pieces, 1: the upper one with the dark pieces. */
    val turn: Int = 0, /** Where the striker stands on the base line. */ val place: Float = .5f,
    /** Who has taken the queen: -1 nobody. She counts only when [covered]. */
    val queenBy: Int = -1, val covered: Boolean = false,
    val winner: Int = -1, val shots: Int = 0, val fouls: Int = 0, val won: Int = 0, val lost: Int = 0
) {
    fun left(who: Int) = (if (who == 0) 1..9 else 10..18).count { it !in down }
    fun up(p: Int) = p !in down
}

data class CarromShot(val place: Float, val angle: Float, val power: Float)
enum class CarromNote { NOTHING, POTTED, MISSED, FOUL, QUEEN, COVERED, QUEEN_BACK, LAST_BACK, WON, LOST }
class CarromResult(val state: CarromState, val note: CarromNote, val potted: List<Int>)

object Carrom {
    const val COIN = .0260f
    const val STRIKER = .0355f
    const val HOLE = .0480f
    const val BASE = .159f
    const val FROM = .200f
    const val DT = 1f / 240f
    const val QUEEN = 19
    private val walls = listOf(Wall(0f, 0f, 1f, 0f), Wall(1f, 0f, 1f, 1f), Wall(1f, 1f, 0f, 1f), Wall(0f, 1f, 0f, 0f))
    val Pockets = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).map { (x, y) -> Pocket(if (x == 0f) HOLE else 1f - HOLE, if (y == 0f) HOLE else 1f - HOLE, HOLE) }

    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    fun side(p: Int) = if (p in 1..9) 0 else if (p in 10..18) 1 else -1
    fun baseY(who: Int) = if (who == 0) 1f - BASE else BASE

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, first: Int = 0, from: CarromState? = null): CarromState {
        val xs = MutableList(20) { .5f }; val ys = MutableList(20) { .5f }; ys[0] = baseY(first); val gap = COIN * 2 + .0003f; val turn = Random(seed).nextFloat() * .25f - .125f
        var light = 1; var dark = 10
        fun put(light1: Boolean, r: Float, a: Float) { val i = if (light1) light++ else dark++; xs[i] = .5f + sin(a + turn) * r; ys[i] = .5f - cos(a + turn) * r }
        val six = PI.toFloat() / 3
        for (i in 0 until 6) put(i % 2 == 0, gap, i * six)
        // The outer ring: the light pieces make the letter Y with those of the inner ring.
        for (i in 0 until 6) { put(i % 2 == 0, gap * 2f, i * six); put(light <= 9 && i % 2 == 1, gap * 1.7325f, i * six + six / 2) }
        return CarromState(level, seed, endless, two, xs, ys, turn = first, won = from?.won ?: 0, lost = from?.lost ?: 0)
    }

    fun table(s: CarromState) = DiscTable(List(20) { i -> Disc(s.xs[i], s.ys[i], if (i == 0) STRIKER else COIN, if (i == 0) 2.6f else 1f).also { it.live = s.up(i) } }, walls, Pockets, rolls = false, slide = 1.15f, air = .10f, bounce = .90f, cushion = .76f, rub = .05f)

    fun free(s: CarromState, x: Float, y: Float, r: Float, skip: Int = -1) = (1..19).none { it != skip && s.up(it) && hypot(s.xs[it] - x, s.ys[it] - y) < r + COIN + .0005f }
    /** The nearest place on the base line where the striker does not lie on a piece. */
    fun placeNear(s: CarromState, x: Float): Float {
        val y = baseY(s.turn); val c = x.coerceIn(FROM, 1f - FROM); if (free(s, c, y, STRIKER)) return c
        for (i in 1..160) for (d in listOf(1, -1)) { val q = c + d * i * .004f; if (q in FROM..1f - FROM && free(s, q, y, STRIKER)) return q }
        return c
    }
    fun speed(power: Float) = .45f + 4.6f * power * (.45f + .55f * power)

    fun strike(t: DiscTable, s: CarromState, shot: CarromShot) { val d = t.discs[0]; d.live = true; d.put(shot.place, baseY(s.turn)); val v = speed(shot.power); d.vx = cos(shot.angle) * v; d.vy = sin(shot.angle) * v }

    fun play(s: CarromState, shot: CarromShot): CarromResult {
        val t = table(s); strike(t, s, shot); val potted = ArrayList<Int>(); var n = 0
        while (!t.still && n++ < 240 * 15) t.step(DT) { what, p, _, _ -> if (what == Touch.POCKET) potted += t.discs.indexOf(p) }
        return judge(s.copy(place = shot.place), List(20) { t.discs[it].x }, List(20) { t.discs[it].y }, potted)
    }

    /** Puts a piece back as near to the middle as it fits. */
    private fun back(s: CarromState, piece: Int): CarromState {
        for (ring in 0..40) for (a in 0 until if (ring == 0) 1 else 12) { val x = .5f + cos(a * PI.toFloat() / 6) * ring * .0115f; val y = .5f + sin(a * PI.toFloat() / 6) * ring * .0115f; if (free(s, x, y, COIN, piece)) return s.copy(xs = s.xs.toMutableList().also { it[piece] = x }, ys = s.ys.toMutableList().also { it[piece] = y }, down = s.down - piece) }
        return s.copy(down = s.down - piece)
    }

    private fun judge(s: CarromState, xs: List<Float>, ys: List<Float>, potted: List<Int>): CarromResult {
        val me = s.turn; val other = 1 - me; val own = potted.filter { side(it) == me }; val pieces = potted.filter { it != 0 }
        var n = s.copy(xs = xs, ys = ys, down = s.down + pieces, shots = s.shots + 1)
        val pending = s.queenBy == me && !s.covered
        fun over(to: Int) = n.copy(turn = to, place = .5f).let { it.copy(place = placeNear(it, if (to == me) s.place else .5f)) }
        if (0 in potted) {
            for (p in own) n = back(n, p)
            n.down.firstOrNull { side(it) == me }?.let { n = back(n, it) }
            if (QUEEN in pieces || pending) n = back(n, QUEEN).copy(queenBy = -1)
            n = keepLast(n, other); n = n.copy(fouls = n.fouls + if (me == 0) 1 else 0)
            if (n.left(other) == 0) return CarromResult(n.copy(winner = other), CarromNote.LOST, potted)
            return CarromResult(over(other), CarromNote.FOUL, potted)
        }
        var note = if (own.isNotEmpty()) CarromNote.POTTED else CarromNote.MISSED
        if (QUEEN in pieces) { if (own.isNotEmpty()) { n = n.copy(queenBy = me, covered = true); note = CarromNote.COVERED } else { n = n.copy(queenBy = me, covered = false); note = CarromNote.QUEEN } }
        else if (pending) { if (own.isNotEmpty()) { n = n.copy(covered = true); note = CarromNote.COVERED } else { n = back(n, QUEEN).copy(queenBy = -1); note = CarromNote.QUEEN_BACK } }
        val before = n.down.size; n = keepLast(n, me); n = keepLast(n, other); if (n.down.size < before) note = CarromNote.LAST_BACK
        if (n.left(me) == 0) return CarromResult(n.copy(winner = me), CarromNote.WON, potted)
        if (n.left(other) == 0) return CarromResult(n.copy(winner = other), CarromNote.LOST, potted)
        return CarromResult(over(if (own.isNotEmpty() || QUEEN in pieces) me else other), note, potted)
    }
    /** The last piece may go only after the queen is covered. */
    private fun keepLast(s: CarromState, who: Int) = if (s.left(who) > 0 || s.covered) s else back(s, if (who == 0) s.down.last { it in 1..9 } else s.down.last { it in 10..18 })

    fun points(s: CarromState) = if (s.winner < 0) 0 else s.left(1 - s.winner) + if (s.queenBy == s.winner) 3 else 0
    fun stars(s: CarromState) = if (points(s) >= 7) 3 else if (points(s) >= 3) 2 else 1

    // ==================== THE COMPUTER ====================

    class Idea(val shot: CarromShot, val piece: Int, val ease: Float)

    private fun clear(s: CarromState, ax: Float, ay: Float, bx: Float, by: Float, skip: Int, wide: Float): Boolean {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy; if (l2 < 1e-8f) return true
        for (i in 1..19) { if (i == skip || !s.up(i)) continue; val k = ((s.xs[i] - ax) * dx + (s.ys[i] - ay) * dy) / l2; if (k <= 0f || k >= 1f) continue; if (hypot(ax + dx * k - s.xs[i], ay + dy * k - s.ys[i]) < wide * .98f) return false }
        return true
    }

    /** Straight shots that put a piece down, from anywhere on the base line, easiest first. */
    fun ideas(s: CarromState, only: Float? = null): List<Idea> {
        val me = s.turn; val y = baseY(me); val last = s.left(me) == 1 && !s.covered && s.queenBy != me
        val goals = (1..19).filter { s.up(it) && (side(it) == me && !last || it == QUEEN && s.left(me) < 9) }; val out = ArrayList<Idea>(); val need = STRIKER + COIN
        val places = if (only != null) listOf(only) else List(25) { FROM + (1f - 2 * FROM) * it / 24 }.filter { free(s, it, y, STRIKER) }
        for (b in goals) for (h in Pockets) {
            val bx = s.xs[b]; val by = s.ys[b]; val mx = h.x + (.5f - h.x) * .03f; val my = h.y + (.5f - h.y) * .03f; val px = mx - bx; val py = my - by; val far = hypot(px, py); if (far < .01f) continue
            val ux = px / far; val uy = py / far; val gx = bx - ux * need; val gy = by - uy * need; if (gx !in STRIKER..1f - STRIKER || gy !in STRIKER..1f - STRIKER) continue
            if (!clear(s, bx, by, mx, my, b, COIN * 2)) continue
            for (x in places) {
                val cx = gx - x; val cy = gy - y; val way = hypot(cx, cy); if (way < .004f) continue; if ((if (me == 0) cy else -cy) > -.02f) continue
                val cut = (cx * ux + cy * uy) / way; if (cut < .25f || !clear(s, x, y, gx, gy, b, need)) continue
                out += Idea(CarromShot(x, atan2(cy, cx), (.17f + (far / cut * .42f + way * .22f)).coerceIn(.18f, .95f)), b, cut * cut / (.35f + far + way * .4f) * if (b == QUEEN) 1.15f else 1f)
            }
        }
        return out.sortedByDescending { it.ease }
    }

    fun think(s: CarromState, k: Float = skill(s.level), rng: Random = Random(s.seed * 37 + s.shots * 11 + 3)): CarromShot {
        fun shaky() = (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val wobble = (3.4f * (1f - k) + .22f) * PI.toFloat() / 180f
        fun human(c: CarromShot) = c.copy(angle = c.angle + shaky() * wobble, power = (c.power * (1f + shaky() * (.03f + .08f * (1f - k)))).coerceIn(.12f, 1f))
        val y = baseY(s.turn)
        if (s.shots == 0) { val x = placeNear(s, .5f + (rng.nextFloat() - .5f) * .2f); return human(CarromShot(x, atan2(.5f - y, .5f - x), .9f)) }
        val all = ideas(s); val few = ArrayList<Idea>(); for (i in all) if (few.size < 4 + (6 * k).toInt() && few.none { it.piece == i.piece && kotlin.math.abs(it.shot.place - i.shot.place) < .12f }) few += i
        fun worth(r: CarromResult) = r.potted.count { side(it) == s.turn } * 1f - r.potted.count { side(it) == 1 - s.turn } * .7f + when (r.note) { CarromNote.WON -> 20f; CarromNote.LOST -> -20f; CarromNote.COVERED -> 3f; CarromNote.QUEEN -> .8f; CarromNote.FOUL -> -3f; else -> 0f }
        if (few.isNotEmpty() && k < .12f) return human(few[rng.nextInt(few.size.coerceAtMost(3))].shot)
        var best: CarromShot? = null; var top = -99f
        for (i in few) { val r = play(s, i.shot); val v = worth(r) + i.ease * .25f + .3f * k * (if (r.state.turn == s.turn && r.state.winner < 0) ideas(r.state).firstOrNull()?.ease ?: 0f else 0f).coerceAtMost(2f); if (v > top) { top = v; best = i.shot } }
        if (best != null && top > .5f) return human(best)
        // Nothing straight: try off the sides and into the heap.
        repeat((24 + 60 * k).toInt()) {
            val x = placeNear(s, FROM + rng.nextFloat() * (1 - 2 * FROM)); val goal = (1..19).filter { s.up(it) }.random(rng); val bank = rng.nextInt(3); val tx = if (bank == 0) s.xs[goal] else if (bank == 1) -s.xs[goal] + 2 * STRIKER else 2 - s.xs[goal] - 2 * STRIKER
            val shot = CarromShot(x, atan2(s.ys[goal] - y, tx - x) + (rng.nextFloat() - .5f) * .08f, .35f + .6f * rng.nextFloat()); if (sin(shot.angle) * (if (s.turn == 0) -1 else 1) > .05f) { val v = worth(play(s, shot)) + rng.nextFloat() * .05f; if (v > top) { top = v; best = shot } }
        }
        return human(best ?: CarromShot(placeNear(s, .5f), atan2(.5f - y, 0f), .6f))
    }
}
