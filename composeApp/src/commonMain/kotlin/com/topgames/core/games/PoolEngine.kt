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

/** A frame of 8-ball between two shots. Balls: 0 white, 1..7 plain, 8 black, 9..15 striped. Places are metres on the cloth. */
@Serializable
data class PoolState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false,
    val xs: List<Float>, val ys: List<Float>, val down: List<Int> = emptyList(),
    /** 0: the lower player (you), 1: the other. */
    val turn: Int = 0, /** Who has the plain balls: -1 not settled yet, 0 or 1. */ val plain: Int = -1,
    val breaking: Boolean = true, /** The white may be put anywhere. */ val inHand: Boolean = true,
    val winner: Int = -1, val why: Int = 0, val shots: Int = 0, val best: Int = 0, val won: Int = 0, val lost: Int = 0, val fouls: Int = 0
) {
    fun mine(ball: Int, who: Int) = plain >= 0 && ball != 8 && ball != 0 && (ball < 8) == (plain == who)
    fun left(who: Int) = if (plain < 0) 7 else (1..15).count { it !in down && mine(it, who) }
    fun up(ball: Int) = ball !in down
}

/** One stroke: where to, how hard 0..1, and where the tip meets the white: [side] left or right, [follow] high or low, each -1..1. */
data class PoolShot(val angle: Float, val power: Float, val side: Float = 0f, val follow: Float = 0f)
enum class PoolNote { NOTHING, POTTED, MISSED, FOUL_NOTHING, FOUL_WRONG, FOUL_WHITE, FOUL_RAIL, WON, LOST_BLACK, REBREAK }
class PoolResult(val state: PoolState, val note: PoolNote, val potted: List<Int>)

object Pool {
    const val W = 1.12f
    const val L = 2.24f
    const val R = .030f
    const val DT = 1f / 240f
    private const val C = .082f
    private const val S = .066f
    /** How deep the cushions are, for drawing too. */
    const val DEEP = .048f

    /** Each cushion as four corners: along the cloth, then back into the wood. */
    val Cushions: List<List<Pair<Float, Float>>> = run {
        val m = L / 2; val j = DEEP * .95f; val k = DEEP * .30f
        listOf(
            listOf(C to 0f, W - C to 0f, W - C + j to -DEEP, C - j to -DEEP), listOf(W - C to L, C to L, C - j to L + DEEP, W - C + j to L + DEEP),
            listOf(0f to m - S, 0f to C, -DEEP to C - j, -DEEP to m - S + k), listOf(0f to L - C, 0f to m + S, -DEEP to m + S - k, -DEEP to L - C + j),
            listOf(W to C, W to m - S, W + DEEP to m - S + k, W + DEEP to C - j), listOf(W to m + S, W to L - C, W + DEEP to L - C + j, W + DEEP to m + S - k)
        )
    }
    private val walls = Cushions.flatMap { (a, b, c, d) -> listOf(Wall(a.first, a.second, b.first, b.second), Wall(b.first, b.second, c.first, c.second), Wall(a.first, a.second, d.first, d.second)) }
    val Pockets = listOf(Pocket(-.022f, -.022f, .062f), Pocket(W + .022f, -.022f, .062f), Pocket(-.048f, L / 2, .052f), Pocket(W + .048f, L / 2, .052f), Pocket(-.022f, L + .022f, .062f), Pocket(W + .022f, L + .022f, .062f))
    val HeadY = L * .75f
    private val foot = L * .25f

    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, first: Int = 0, from: PoolState? = null): PoolState {
        val r = Random(seed); val gap = R * 2 + .0004f; val xs = MutableList(16) { 0f }; val ys = MutableList(16) { 0f }
        xs[0] = W / 2; ys[0] = HeadY
        val spots = ArrayList<Pair<Float, Float>>(); for (row in 0..4) for (i in 0..row) spots += W / 2 + (i - row / 2f) * gap to foot - row * gap * .8665f
        val rest = (listOf(1, 2, 3, 4, 5, 6, 7) + (9..15)).shuffled(r).toMutableList()
        // The black in the middle, one of each kind in the back corners.
        val order = IntArray(15); order[4] = 8; val a = rest.first { it < 8 }; val b = rest.first { it > 8 }; rest.remove(a); rest.remove(b); if (r.nextBoolean()) { order[10] = a; order[14] = b } else { order[10] = b; order[14] = a }
        for (i in 0..14) if (order[i] == 0) order[i] = rest.removeAt(0)
        for (i in 0..14) { xs[order[i]] = spots[i].first + (r.nextFloat() - .5f) * .0003f; ys[order[i]] = spots[i].second }
        return PoolState(level, seed, endless, two, xs, ys, turn = first, best = from?.best ?: 0, won = from?.won ?: 0, lost = from?.lost ?: 0)
    }

    /** The balls as things that can move. Balls that are down are there, but not alive. */
    fun table(s: PoolState) = DiscTable(List(16) { i -> Disc(s.xs[i], s.ys[i], R).also { it.live = s.up(i) } }, walls, Pockets, rolls = true, slide = 2.1f, roll = .105f, bounce = .955f, cushion = .74f, rub = .10f)

    fun strike(t: DiscTable, shot: PoolShot) {
        val v = .22f + 5.6f * shot.power * shot.power * .55f + 5.6f * .45f * shot.power; val w = t.discs[0]
        w.vx = cos(shot.angle) * v; w.vy = sin(shot.angle) * v; w.ux = w.vx * (.15f + shot.follow * 1.25f); w.uy = w.vy * (.15f + shot.follow * 1.25f); w.side = shot.side * v * .95f
    }

    /** Is there room for the white here? */
    fun free(s: PoolState, x: Float, y: Float, gap: Float = 0f) = x in R..(W - R) && y in R..(L - R) && (1..15).none { s.up(it) && hypot(s.xs[it] - x, s.ys[it] - y) < R * 2 + .001f + gap }
    fun place(s: PoolState, x: Float, y: Float): PoolState {
        val cx = x.coerceIn(R + .002f, W - R - .002f); val cy = y.coerceIn(if (s.breaking) HeadY else R + .002f, L - R - .002f)
        if (free(s, cx, cy)) return s.copy(xs = s.xs.toMutableList().also { it[0] = cx }, ys = s.ys.toMutableList().also { it[0] = cy })
        for (far in 1..30) for (a in 0 until 12) { val qx = cx + cos(a * PI.toFloat() / 6) * far * .012f; val qy = cy + sin(a * PI.toFloat() / 6) * far * .012f; if (free(s, qx, qy)) return place(s, qx, qy) }
        return s
    }

    /** Plays the whole shot at once and applies the rules. The screen plays the same steps slowly, so it always ends the same. */
    fun play(s: PoolState, shot: PoolShot): PoolResult {
        val t = table(s); strike(t, shot); var first = -1; var rail = false; val potted = ArrayList<Int>(); val hitRail = HashSet<Int>()
        var n = 0
        while (!t.still && n++ < 240 * 25) t.step(DT) { what, p, q, _ ->
            when (what) {
                Touch.DISC -> if (first < 0 && q != null) { if (p === t.discs[0]) first = t.discs.indexOf(q) else if (q === t.discs[0]) first = t.discs.indexOf(p) }
                Touch.WALL -> { if (first >= 0) rail = true; hitRail += t.discs.indexOf(p) }
                Touch.POCKET -> potted += t.discs.indexOf(p)
            }
        }
        return judge(s, List(16) { t.discs[it].x }, List(16) { t.discs[it].y }, first, rail, potted, hitRail.count { it > 0 })
    }

    private fun judge(s: PoolState, xs: List<Float>, ys: List<Float>, first: Int, rail: Boolean, potted: List<Int>, spread: Int): PoolResult {
        val me = s.turn; val other = 1 - me; var plain = s.plain; val onBlack = plain >= 0 && s.left(me) == 0; val colours = potted.filter { it != 0 && it != 8 }
        val foul = when {
            0 in potted -> PoolNote.FOUL_WHITE; first < 0 -> PoolNote.FOUL_NOTHING
            !s.breaking && plain >= 0 && (if (onBlack) first != 8 else !s.mine(first, me)) -> PoolNote.FOUL_WRONG
            !s.breaking && plain < 0 && first == 8 && s.down.size < 14 -> PoolNote.FOUL_WRONG
            !rail && potted.isEmpty() -> PoolNote.FOUL_RAIL; else -> null
        }
        val nx = xs.toMutableList(); val ny = ys.toMutableList(); if (0 in potted) { nx[0] = W / 2; ny[0] = HeadY }
        var next = s.copy(xs = nx, ys = ny, down = s.down + potted.filter { it != 0 }, shots = s.shots + 1, breaking = false, inHand = foul != null, fouls = s.fouls + if (foul != null && me == 0) 1 else 0)
        if (0 in potted) next = place(next, W / 2, HeadY)
        if (8 in potted) {
            if (s.breaking) { // Nobody loses on the break: the balls are set up again.
                return PoolResult(new(s.level, s.seed + 1, s.endless, s.two, me, s), PoolNote.REBREAK, potted)
            }
            val good = onBlack && foul == null
            return PoolResult(next.copy(winner = if (good) me else other, inHand = false, why = if (good) 0 else if (onBlack) 2 else 1), if (good) PoolNote.WON else PoolNote.LOST_BLACK, potted)
        }
        if (plain < 0 && !s.breaking && foul == null && colours.isNotEmpty()) plain = if (colours.first() < 8) me else other
        next = next.copy(plain = plain)
        val again = foul == null && colours.isNotEmpty() && (plain < 0 || colours.any { next.mine(it, me) })
        return PoolResult(next.copy(turn = if (again) me else other), foul ?: if (again) PoolNote.POTTED else PoolNote.MISSED, potted)
    }

    fun stars(s: PoolState) = if (s.fouls == 0) 3 else if (s.fouls <= 2) 2 else 1

    // ==================== THE COMPUTER ====================

    class Idea(val shot: PoolShot, val x: Float, val y: Float, val ball: Int, val ease: Float)

    private fun clear(s: PoolState, ax: Float, ay: Float, bx: Float, by: Float, skip: Int, wide: Float = R * 2): Boolean {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy; if (l2 < 1e-8f) return true
        for (i in 1..15) { if (i == skip || !s.up(i)) continue; val k = ((s.xs[i] - ax) * dx + (s.ys[i] - ay) * dy) / l2; if (k <= 0f || k >= 1f) continue; if (hypot(ax + dx * k - s.xs[i], ay + dy * k - s.ys[i]) < wide * .985f) return false }
        return true
    }
    private val Mouths = listOf(.018f to .018f, W - .018f to .018f, .006f to L / 2, W - .006f to L / 2, .018f to L - .018f, W - .018f to L - .018f)

    /** Straight pots from where the white lies, easiest first. */
    fun ideas(s: PoolState, x: Float = s.xs[0], y: Float = s.ys[0]): List<Idea> {
        val me = s.turn; val goals = (1..15).filter { s.up(it) && if (s.plain < 0) it != 8 else if (s.left(me) == 0) it == 8 else s.mine(it, me) }; val out = ArrayList<Idea>()
        for (b in goals) for ((i, m) in Mouths.withIndex()) {
            val bx = s.xs[b]; val by = s.ys[b]; val px = m.first - bx; val py = m.second - by; val far = hypot(px, py); if (far < .01f) continue
            val ux = px / far; val uy = py / far; val gx = bx - ux * R * 2; val gy = by - uy * R * 2; if (gx !in R * .9f..W - R * .9f || gy !in R * .9f..L - R * .9f) continue
            val cx = gx - x; val cy = gy - y; val way = hypot(cx, cy); if (way < .005f) continue; val cut = (cx * ux + cy * uy) / way; if (cut < .22f) continue
            // A side pocket takes a ball only from the front.
            val open = if (i == 2 || i == 3) abs(ux) else 1f - abs(abs(ux) - .707f) * .5f; if (open < .52f) continue
            if (!clear(s, bx, by, m.first, m.second, b) || !clear(s, x, y, gx, gy, b)) continue
            val ease = cut * cut * open / (.35f + far * .8f + way * .45f); val power = (.16f + (far / cut + way) * .155f).coerceIn(.18f, .85f)
            out += Idea(PoolShot(atan2(cy, cx), power), x, y, b, ease)
        }
        return out.sortedByDescending { it.ease }
    }

    /** Where the cue points when a turn begins: at a ball that may be played, one with a free way if there is one. */
    fun towards(s: PoolState): Float {
        val me = s.turn; val x = s.xs[0]; val y = s.ys[0]
        val b = ideas(s).firstOrNull()?.ball ?: (1..15).filter { s.up(it) && if (s.plain < 0) it != 8 else if (s.left(me) == 0) it == 8 else s.mine(it, me) }.minByOrNull { hypot(s.xs[it] - x, s.ys[it] - y) + if (clear(s, x, y, s.xs[it], s.ys[it], it)) 0f else 9f } ?: return -PI.toFloat() / 2
        return atan2(s.ys[b] - y, s.xs[b] - x)
    }

    /** What the computer plays. Better players aim more exactly and think of the next ball. */
    fun think(s: PoolState, k: Float = skill(s.level), rng: Random = Random(s.seed * 31 + s.shots * 7 + 5)): Idea {
        fun shaky(): Float = (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val wobble = (2.5f * (1f - k) + .16f) * PI.toFloat() / 180f
        fun human(i: Idea) = Idea(i.shot.copy(angle = i.shot.angle + shaky() * wobble, power = (i.shot.power * (1f + shaky() * (.02f + .08f * (1f - k)))).coerceIn(.1f, 1f)), i.x, i.y, i.ball, i.ease)
        if (s.breaking) { val x = W * (.36f + .28f * rng.nextFloat()); return human(Idea(PoolShot(atan2(foot - HeadY - .02f, W / 2 - x), .93f + .06f * k), x, HeadY + .02f, 0, 1f)) }
        var found = if (!s.inHand) ideas(s) else {
            val spots = ArrayList<Pair<Float, Float>>(); repeat((20 + 50 * k).toInt()) { spots += R * 2 + rng.nextFloat() * (W - 4 * R) to R * 2 + rng.nextFloat() * (L - 4 * R) }
            spots.filter { free(s, it.first, it.second, .004f) }.mapNotNull { ideas(s, it.first, it.second).firstOrNull() }.sortedByDescending { it.ease }
        }
        found = found.take(if (k < .2f) 3 else 6)
        if (found.isNotEmpty()) {
            if (k < .2f) return human(found[rng.nextInt(found.size.coerceAtMost(2))])
            var best = found[0]; var top = -9f
            for (i in found.take(3 + (3 * k).toInt())) for ((dp, follow) in listOf(1f to 0f, 1.25f to .5f, 1.15f to -.6f).take(if (k < .45f) 1 else 3)) {
                val shot = i.shot.copy(power = (i.shot.power * dp).coerceAtMost(.95f), follow = follow); val at = s.copy(xs = s.xs.toMutableList().also { it[0] = i.x }, ys = s.ys.toMutableList().also { it[0] = i.y }); val r = play(at, shot)
                val v = i.ease + when (r.note) { PoolNote.WON -> 9f; PoolNote.POTTED -> 1f + .8f * k * (ideas(r.state).firstOrNull()?.ease ?: 0f).coerceAtMost(2f); PoolNote.MISSED -> -.5f; PoolNote.LOST_BLACK -> -9f; else -> -2.5f }
                if (v > top) { top = v; best = Idea(shot, i.x, i.y, i.ball, i.ease) }
            }
            return human(best)
        }
        // Nothing to pot: look for a fair touch, best one that leaves the other without a pot.
        val x = s.xs[0]; val y = s.ys[0]; var best = Idea(PoolShot(rng.nextFloat() * 6.28f, .35f), x, y, 0, 0f); var top = -99f
        repeat((26 + 50 * k).toInt()) { n ->
            val shot = PoolShot(n * 2.399963f + rng.nextFloat() * .1f, .25f + .4f * rng.nextFloat()); val r = play(s, shot)
            val v = when (r.note) { PoolNote.POTTED, PoolNote.WON -> 3f; PoolNote.MISSED -> 1f - .4f * k * (ideas(r.state).firstOrNull()?.ease ?: 0f); PoolNote.LOST_BLACK -> -20f; else -> -3f } + rng.nextFloat() * .1f
            if (v > top) { top = v; best = Idea(shot, x, y, 0, 0f) }
        }
        return Idea(best.shot.copy(angle = best.shot.angle + shaky() * wobble * .5f), x, y, 0, 0f)
    }
    internal fun far(ax: Float, ay: Float, bx: Float, by: Float) = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
}
