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
 * Finger football on a table. The pitch is 1 wide and [Footy.L] long, seen from above; x to the right, y down.
 * Team 0 (blue) defends the bottom goal and shoots up at y = 0; team 1 (red) defends the top and shoots down.
 * Pieces 0..2 are blue, 3..5 red, 6 is the ball. In Turns each side flicks one of its own pieces, then the other;
 * in Rush both flick whenever their hand is ready. A goal counts when the middle of the ball is over the goal line.
 * First to [Footy.GOALS] wins. The places of all pieces are kept, so a game carries on exactly where it was left.
 */

@Serializable
data class FootyState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val rush: Boolean = false,
    val mine: Int = 0, val theirs: Int = 0, val turn: Int = 0, val flicks: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1,
    val xs: List<Float> = Footy.startX(0), val ys: List<Float> = Footy.startY(0)
) {
    val winner get() = if (mine >= Footy.GOALS) 0 else if (theirs >= Footy.GOALS) 1 else -1
}

/** One flick: which piece, which way (radians, screen-like: 0 is to the right, PI/2 is down) and how hard, 0..1. */
data class FootyShot(val piece: Int, val angle: Float, val power: Float)

/** What a flick led to: the state after it and who scored, or -1. */
class FootyResult(val state: FootyState, val goal: Int, val touched: Boolean)

object Footy {
    const val L = 1.5f
    const val GOALS = 3
    const val GOAL = .165f
    const val DEPTH = .09f
    const val MAN = .07f
    const val BALL = .04f
    const val DT = 1f / 120f
    const val BALL_PIECE = 6
    /** In Rush, seconds between two flicks of one side. */
    const val READY = 1.0f
    private const val CUT = .07f

    fun team(piece: Int) = if (piece < 3) 0 else if (piece < 6) 1 else -1
    fun pieces(team: Int) = if (team == 0) 0..2 else 3..5

    /** Kick-off places. The side that kicks off stands a little nearer the ball. */
    fun startX(kick: Int) = listOf(.5f, .27f, .73f, .5f, .27f, .73f, .5f)
    fun startY(kick: Int): List<Float> { val a = L - .44f - if (kick == 0) .09f else 0f; val b = .44f + if (kick == 1) .09f else 0f; return listOf(L - .11f, a, a, .11f, b, b, L / 2) }

    val walls: List<Wall> = buildList {
        val a = .5f - GOAL; val b = .5f + GOAL
        // Sides, with the corners cut so a ball never sleeps in one.
        add(Wall(0f, CUT, 0f, L - CUT)); add(Wall(1f, CUT, 1f, L - CUT))
        add(Wall(0f, CUT, CUT, 0f)); add(Wall(1f - CUT, 0f, 1f, CUT)); add(Wall(0f, L - CUT, CUT, L)); add(Wall(1f - CUT, L, 1f, L - CUT))
        // Goal lines either side of each mouth, then the three sides of each net.
        add(Wall(CUT, 0f, a, 0f)); add(Wall(b, 0f, 1f - CUT, 0f)); add(Wall(CUT, L, a, L)); add(Wall(b, L, 1f - CUT, L))
        add(Wall(a, 0f, a, -DEPTH)); add(Wall(a, -DEPTH, b, -DEPTH)); add(Wall(b, -DEPTH, b, 0f))
        add(Wall(a, L, a, L + DEPTH)); add(Wall(a, L + DEPTH, b, L + DEPTH)); add(Wall(b, L + DEPTH, b, L))
    }

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, rush: Boolean, kick: Int = 0, from: FootyState? = null) =
        FootyState(level, endless, two, rush, 0, 0, kick, 0, from?.won ?: 0, from?.lost ?: 0, seed, startX(kick), startY(kick))

    fun table(s: FootyState) = DiscTable(List(7) { i -> Disc(s.xs[i], s.ys[i], if (i == BALL_PIECE) BALL else MAN, if (i == BALL_PIECE) .42f else 1f) }, walls, rolls = false, slide = .95f, air = .42f, bounce = .82f, cushion = .72f, rub = .08f)

    fun speed(power: Float) = .35f + 3.1f * power * (.5f + .5f * power)

    fun flick(t: DiscTable, shot: FootyShot) { val d = t.discs[shot.piece]; val v = speed(shot.power); d.vx = cos(shot.angle) * v; d.vy = sin(shot.angle) * v }

    /** Who scored with the ball where it is now, or -1: the whole ball must be over the line. */
    fun scorer(t: DiscTable): Int { val b = t.discs[BALL_PIECE]; return if (b.y < -BALL * 1.02f) 0 else if (b.y > L + BALL * 1.02f) 1 else -1 }

    /** Runs the table on until everything lies still or a goal is scored. [on] hears every touch. */
    fun settle(t: DiscTable, most: Float = 9f, on: (Touch, Disc, Disc?, Float) -> Unit = { _, _, _, _ -> }): Int {
        var time = 0f
        while (time < most) { t.step(DT, on); time += DT; val g = scorer(t); if (g >= 0) return g; if (t.still) return -1 }
        t.discs.forEach { it.stop() }; return -1
    }

    /** Plays one flick in Turns from start to end. The screen plays the very same steps. */
    fun play(s: FootyState, shot: FootyShot): FootyResult {
        val t = table(s); flick(t, shot); var touched = false
        val g = settle(t) { what, a, b, _ -> if (what == Touch.DISC && (a === t.discs[BALL_PIECE] || b === t.discs[BALL_PIECE])) touched = true }
        return FootyResult(after(s, t, g, 1 - s.turn), g, touched)
    }

    /** The state once the pieces lie where the table has them. After a goal, kick-off for the side that let it in. */
    fun after(s: FootyState, t: DiscTable, goal: Int, next: Int): FootyState {
        if (goal >= 0) { val kick = 1 - goal; return s.copy(mine = s.mine + if (goal == 0) 1 else 0, theirs = s.theirs + if (goal == 1) 1 else 0, turn = kick, flicks = s.flicks + 1, xs = startX(kick), ys = startY(kick)) }
        return s.copy(turn = next, flicks = s.flicks + 1, xs = t.discs.map { it.x }, ys = t.discs.map { it.y })
    }

    /** The match is over: a fresh one with the running tally. */
    fun next(s: FootyState) = new(s.level, s.seed + 17, s.endless, s.two, s.rush, 1 - s.winner.coerceAtLeast(0), s.copy(won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0))

    fun stars(s: FootyState) = if (s.theirs == 0) 3 else if (s.theirs == 1) 2 else 1
    /** How well the computer aims, 0..1, from the level. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 15f)

    // ==================== THE COMPUTER ====================

    /** Shots worth trying for [team]: through the ball at the goal, at the posts, or just to clear it. */
    fun ideas(s: FootyState, team: Int): List<FootyShot> {
        val bx = s.xs[BALL_PIECE]; val by = s.ys[BALL_PIECE]; val goalY = if (team == 0) -DEPTH * .5f else L + DEPTH * .5f
        val out = ArrayList<FootyShot>()
        for (p in pieces(team)) {
            val px = s.xs[p]; val py = s.ys[p]
            for (aimX in floatArrayOf(.5f, .5f - GOAL * .6f, .5f + GOAL * .6f)) {
                // Strike the ball on the side away from where it should go.
                val gx = aimX - bx; val gy = goalY - by; val gl = hypot(gx, gy).coerceAtLeast(1e-4f)
                val hx = bx - gx / gl * (MAN + BALL) * .98f; val hy = by - gy / gl * (MAN + BALL) * .98f
                val a = atan2(hy - py, hx - px)
                for (pw in floatArrayOf(.42f, .68f, .95f)) out += FootyShot(p, a, pw)
            }
            val straight = atan2(by - py, bx - px); for (pw in floatArrayOf(.5f, .85f)) { out += FootyShot(p, straight, pw); out += FootyShot(p, straight + .12f, pw); out += FootyShot(p, straight - .12f, pw) }
        }
        return out
    }

    /** How good a finished flick is for [team]. */
    fun worth(r: FootyResult, team: Int, before: FootyState): Float {
        if (r.goal == team) return 100f; if (r.goal == 1 - team) return -120f
        val s = r.state; val by = s.ys[BALL_PIECE]; val bx = s.xs[BALL_PIECE]
        val ahead = if (team == 0) (before.ys[BALL_PIECE] - by) else (by - before.ys[BALL_PIECE])
        val toOwn = if (team == 0) L - by else by
        val danger = if (toOwn < .42f) (.42f - toOwn) * 40f * (1f - abs(bx - .5f) * 1.2f).coerceAtLeast(.2f) else 0f
        // Pieces near their own goal guard it.
        val guard = pieces(team).minOf { p -> val gy = if (team == 0) L else 0f; hypot(s.xs[p] - .5f, s.ys[p] - gy) }
        return ahead * 12f - danger - guard * 3f + if (r.touched) 1.5f else -2f
    }

    /** The computer's flick. It sees what everyone sees, tries its ideas on a copy of the table and then aims like a hand: well, not perfectly. */
    fun think(s: FootyState, team: Int, k: Float, rng: Random = Random(s.seed * 31 + s.flicks * 7 + team)): FootyShot {
        val tries = ideas(s, team).map { it to worth(play(s.copy(turn = team), it), team, s) }.sortedByDescending { it.second }
        // A weak player often settles for a lesser idea.
        val pick = if (rng.nextFloat() < k * .85f + .1f) 0 else min(tries.size - 1, rng.nextInt(1, 4 + (8 * (1f - k)).toInt()))
        val best = tries[pick].first
        fun shaky() = (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val wobble = .012f + .17f * (1f - k)
        return best.copy(angle = best.angle + shaky() * wobble, power = (best.power * (1f + shaky() * (.04f + .18f * (1f - k)))).coerceIn(.15f, 1f))
    }

    /** A quick idea in Rush, with no look ahead: hit the ball towards the goal with the nearest piece behind it. */
    fun snap(xs: List<Float>, ys: List<Float>, team: Int, k: Float, rng: Random): FootyShot {
        val bx = xs[BALL_PIECE]; val by = ys[BALL_PIECE]; val goalY = if (team == 0) -DEPTH * .5f else L + DEPTH * .5f
        val behind = { p: Int -> if (team == 0) ys[p] > by else ys[p] < by }
        val p = pieces(team).minBy { hypot(xs[it] - bx, ys[it] - by) + if (behind(it)) 0f else .5f }
        val gx = .5f + (rng.nextFloat() - .5f) * GOAL - bx; val gy = goalY - by; val gl = hypot(gx, gy).coerceAtLeast(1e-4f)
        val hx = bx - gx / gl * (MAN + BALL) * .95f; val hy = by - gy / gl * (MAN + BALL) * .95f
        val a = atan2(hy - ys[p], hx - xs[p]); val wob = (.03f + .16f * (1f - k)) * (rng.nextFloat() - .5f) * 2f
        val far = hypot(hx - xs[p], hy - ys[p])
        return FootyShot(p, a + wob, (.38f + far * .9f + .2f * rng.nextFloat()).coerceIn(.3f, 1f))
    }
}
