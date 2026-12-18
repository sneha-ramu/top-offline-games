package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/*
 * 9-ball on the same cloth, cushions and pockets as the 8-ball game (core/games/PoolEngine.kt), so the balls roll exactly alike.
 * Balls 0 (the white) to 9. The white must touch the lowest ball on the table first; any ball may then go down, and whoever
 * pots the 9 in a fair shot wins the rack. After a foul the other player may put the white anywhere. The shot straight after
 * the break may be a push-out: no ball has to be touched, and the other player then chooses to play on or to hand it back.
 * Three fouls in a row lose the rack.
 *
 * [mode] 0 is the run-out ladder: some balls lie ready, the white in your hand, and you must pot them all, lowest first, without a miss.
 * [mode] 1 is a rack against the computer ([strength] 0..3), [mode] 2 two people on one phone. Places are metres on the cloth.
 */
@Serializable
data class NineState(
    val level: Int, val seed: Int, val mode: Int = 0, val endless: Boolean = false, val strength: Int = 1,
    val xs: List<Float>, val ys: List<Float>, val down: List<Int> = emptyList(),
    /** 0 is you (or Player 1), 1 the computer (or Player 2). */
    val turn: Int = 0, val breaking: Boolean = false, val inHand: Boolean = true,
    /** The shot straight after the break: it may be a push-out. */
    val pushChance: Boolean = false,
    /** The last shot was a push-out: the player now at the table chooses to play or to hand it back. */
    val pushed: Boolean = false,
    /** Fouls in a row for each player. */
    val fouls: List<Int> = listOf(0, 0),
    val winner: Int = -1, val why: Int = 0, val shots: Int = 0, val hints: Int = 0,
    /** Racks won and lost (or by Player 1 and Player 2). */
    val won: Int = 0, val lost: Int = 0,
    /** Endless run-outs: tables cleared so far. */
    val cleared: Int = 0,
    /** Who broke this rack. */
    val breaker: Int = 0
) {
    fun up(ball: Int) = ball !in down
    /** The ball the white must touch first. */
    val lowest get() = (1..9).firstOrNull { up(it) } ?: 9
    val left get() = (1..9).count { up(it) }
    val versus get() = mode == 1
    val two get() = mode == 2
}

/** One stroke: direction, strength 0..1, and where the tip meets the white: [side] and [follow], each -1..1. */
data class NineShot(val angle: Float, val power: Float, val side: Float = 0f, val follow: Float = 0f)

enum class NineNote { BREAK, POTTED, MISSED, PUSH, FOUL_WHITE, FOUL_NOTHING, FOUL_WRONG, FOUL_RAIL, FOUL_BREAK, WON, THREE_FOULS, CLEARED, FAILED }

class NineResult(val state: NineState, val note: NineNote, val potted: List<Int>, val first: Int, val nineSpotted: Boolean)

object NineBall {
    val W = Pool.W; val L = Pool.L; val R = Pool.R
    val HeadY = Pool.HeadY
    val FootY = Pool.L * .25f
    val Strengths = listOf("Rookie", "Club", "Hustler", "Pro")
    private val skills = listOf(.04f, .34f, .66f, .93f)
    fun skill(strength: Int) = skills[strength.coerceIn(0, 3)]

    /** How many balls a rung of the ladder has: two at first, all nine from level 21. */
    fun ladderBalls(level: Int) = (2 + (level + 1) / 3).coerceIn(2, 9)
    fun endlessBalls(cleared: Int) = (3 + cleared / 2).coerceAtMost(9)

    // ==================== RACKS ====================

    /** A diamond of nine: the 1 at the front on the foot spot, the 9 in the middle, the rest at random. */
    fun rack(level: Int, seed: Int, mode: Int, strength: Int, breaker: Int, from: NineState? = null): NineState {
        val r = Random(seed); val gap = R * 2 + .0004f; val xs = MutableList(10) { 0f }; val ys = MutableList(10) { 0f }
        xs[0] = W / 2; ys[0] = HeadY
        val spots = ArrayList<Pair<Float, Float>>()
        for ((row, n) in listOf(1, 2, 3, 2, 1).withIndex()) for (i in 0 until n) spots += W / 2 + (i - (n - 1) / 2f) * gap to FootY - row * gap * .8665f
        val rest = (2..8).shuffled(r).toMutableList(); val order = IntArray(9); order[0] = 1; order[4] = 9
        for (i in 0..8) if (order[i] == 0) order[i] = rest.removeAt(0)
        for (i in 0..8) { xs[order[i]] = spots[i].first + (r.nextFloat() - .5f) * .0003f; ys[order[i]] = spots[i].second }
        return NineState(level, seed, mode, false, strength, xs, ys, turn = breaker, breaking = true, inHand = true, breaker = breaker, won = from?.won ?: 0, lost = from?.lost ?: 0)
    }

    /** A rung of the run-out ladder (or of endless run-outs): the highest balls lie ready and can all be potted in order from where they lie. */
    fun ladder(level: Int, seed: Int, endless: Boolean = false, cleared: Int = 0, from: NineState? = null): NineState {
        val k = if (endless) endlessBalls(cleared) else ladderBalls(level)
        val balls = (10 - k..9).toList()
        // Early rungs keep balls near the pockets; later ones spread them over the whole cloth.
        val grade = if (endless) (cleared / 12f).coerceAtMost(1f) else ((level - 1) / 24f).coerceAtMost(1f)
        var last: NineState? = null
        for (attempt in 0 until 60) {
            val r = Random(seed * 7919 + attempt * 104729 + level)
            val xs = MutableList(10) { 0f }; val ys = MutableList(10) { 0f }; xs[0] = W / 2; ys[0] = HeadY
            var fine = true
            for (b in balls) {
                var put = false
                for (tries in 0 until 40) {
                    val (x, y) = if (r.nextFloat() < .35f + .5f * grade) {
                        (R * 3 + r.nextFloat() * (W - R * 6)) to (R * 3 + r.nextFloat() * (L - R * 6))
                    } else {
                        val m = Mouths[r.nextInt(6)]; val far = .10f + r.nextFloat() * (.18f + .55f * grade); val toward = atan2(L / 2 - m.second, W / 2 - m.first) + (r.nextFloat() - .5f) * 1.1f
                        (m.first + cos(toward) * far) to (m.second + sin(toward) * far)
                    }
                    if (x !in R * 2.2f..W - R * 2.2f || y !in R * 2.2f..L - R * 2.2f) continue
                    if (balls.takeWhile { it != b }.any { hypot(xs[it] - x, ys[it] - y) < R * 2 + .03f }) continue
                    xs[b] = x; ys[b] = y; put = true; break
                }
                if (!put) { fine = false; break }
            }
            if (!fine) continue
            val s = NineState(level, seed, 0, endless, 1, xs, ys, down = (1..9).filter { it !in balls }, breaking = false, inHand = true, cleared = cleared, won = from?.won ?: 0, lost = from?.lost ?: 0)
            last = s
            if (runOut(s) != null) return s
        }
        return last ?: rack(level, seed, 0, 1, 0)
    }

    /** One way to clear [s] without a miss, as the shots and places of the white, or null if none was found. */
    fun runOut(s: NineState): List<Pair<Idea, NineState>>? {
        var at = s; val way = ArrayList<Pair<Idea, NineState>>()
        repeat(12) {
            if (at.winner == 0) return way
            if (at.winner >= 0) return null
            val i = think(at, 1f, Random(at.seed + at.shots), exact = true)
            val placed = if (at.inHand) place(at, i.x, i.y) else at
            val r = play(placed, i.shot)
            if (r.note != NineNote.POTTED && r.note != NineNote.CLEARED && r.note != NineNote.WON) return null
            way += i to placed; at = r.state
        }
        return if (at.winner == 0) way else null
    }

    // ==================== THE TABLE ====================

    /** The 8-ball table with only these balls on it. */
    fun table(s: NineState): DiscTable {
        val ps = PoolState(s.level, s.seed, xs = List(16) { if (it < 10) s.xs[it] else 0f }, ys = List(16) { if (it < 10) s.ys[it] else 0f }, down = s.down.filter { it in 1..9 } + (10..15))
        return Pool.table(ps)
    }
    fun strike(t: DiscTable, shot: NineShot) = Pool.strike(t, PoolShot(shot.angle, shot.power, shot.side, shot.follow))

    fun free(s: NineState, x: Float, y: Float, gap: Float = 0f) = x in R..(W - R) && y in R..(L - R) && (1..9).none { s.up(it) && hypot(s.xs[it] - x, s.ys[it] - y) < R * 2 + .001f + gap }
    /** Puts the white as near to (x, y) as there is room. On the break it stays behind the head string. */
    fun place(s: NineState, x: Float, y: Float): NineState {
        val cx = x.coerceIn(R + .002f, W - R - .002f); val cy = y.coerceIn(if (s.breaking) HeadY else R + .002f, L - R - .002f)
        if (free(s, cx, cy)) return s.copy(xs = s.xs.toMutableList().also { it[0] = cx }, ys = s.ys.toMutableList().also { it[0] = cy })
        for (far in 1..30) for (a in 0 until 12) { val qx = cx + cos(a * PI.toFloat() / 6) * far * .012f; val qy = cy + sin(a * PI.toFloat() / 6) * far * .012f; if (qx in R..W - R && qy in (if (s.breaking) HeadY else R)..L - R && free(s, qx, qy)) return place(s, qx, qy) }
        return s
    }

    /** The 9 goes back on the foot spot, or as near behind it as there is room. */
    private fun spotNine(xs: MutableList<Float>, ys: MutableList<Float>, up: (Int) -> Boolean) {
        var y = FootY
        while (y > R * 2) { val yy = y; if ((0..8).none { up(it) && hypot(xs[it] - W / 2, ys[it] - yy) < R * 2 + .002f }) { xs[9] = W / 2; ys[9] = yy; return }; y -= .01f }
        xs[9] = W / 2; ys[9] = FootY + R * 3
    }

    /** Plays the whole shot at once and applies the rules. The screen plays the same steps slowly, so it always ends the same. [push] declares a push-out. */
    fun play(s: NineState, shot: NineShot, push: Boolean = false): NineResult {
        val t = table(s); strike(t, shot); var first = -1; var rail = false; val potted = ArrayList<Int>(); val railed = HashSet<Int>()
        var n = 0
        while (!t.still && n++ < 240 * 25) t.step(Pool.DT) { what, p, q, _ ->
            when (what) {
                Touch.DISC -> if (first < 0 && q != null) { if (p === t.discs[0]) first = t.discs.indexOf(q) else if (q === t.discs[0]) first = t.discs.indexOf(p) }
                Touch.WALL -> { if (first >= 0) rail = true; railed += t.discs.indexOf(p) }
                Touch.POCKET -> potted += t.discs.indexOf(p)
            }
        }
        return judge(s, List(10) { t.discs[it].x }, List(10) { t.discs[it].y }, first, rail, potted.filter { it in 0..9 }, railed.count { it in 1..9 }, push && s.pushChance)
    }

    private fun judge(s: NineState, xs0: List<Float>, ys0: List<Float>, first: Int, rail: Boolean, potted: List<Int>, railBalls: Int, push: Boolean): NineResult {
        val me = s.turn; val other = 1 - me; val on = s.lowest; val balls = potted.filter { it != 0 }; val white = 0 in potted
        val foul: NineNote? = when {
            white -> NineNote.FOUL_WHITE
            push -> null
            s.breaking && first != on -> if (first < 0) NineNote.FOUL_NOTHING else NineNote.FOUL_WRONG
            s.breaking && balls.isEmpty() && railBalls < 4 -> NineNote.FOUL_BREAK
            s.breaking -> null
            first < 0 -> NineNote.FOUL_NOTHING
            first != on -> NineNote.FOUL_WRONG
            balls.isEmpty() && !rail -> NineNote.FOUL_RAIL
            else -> null
        }
        val xs = xs0.toMutableList(); val ys = ys0.toMutableList()
        val gone = s.down + balls
        var spotted = false
        val nineFair = 9 in balls && foul == null && !push
        if (9 in balls && !nineFair) { spotted = true }
        val down = if (spotted) gone - 9 else gone
        if (spotted) spotNine(xs, ys) { it !in down && it != 0 || it == 0 && !white }
        if (white) { xs[0] = W / 2; ys[0] = HeadY }
        var next = s.copy(xs = xs, ys = ys, down = down.distinct(), shots = s.shots + 1, breaking = false, pushChance = s.breaking, pushed = false, inHand = foul != null)
        if (white) next = place(next, W / 2, HeadY)

        // The run-out ladder: every shot must pot a ball fairly.
        if (s.mode == 0) {
            val done = nineFair || next.left == 0
            return when {
                done -> NineResult(next.copy(winner = 0, inHand = false), NineNote.CLEARED, potted, first, spotted)
                foul != null -> NineResult(next.copy(winner = 1, why = 2), NineNote.FAILED, potted, first, spotted)
                balls.isEmpty() -> NineResult(next.copy(winner = 1, why = 1), NineNote.FAILED, potted, first, spotted)
                else -> NineResult(next.copy(inHand = false), NineNote.POTTED, potted, first, spotted)
            }
        }
        if (nineFair) return NineResult(next.copy(winner = me, inHand = false, fouls = listOf(0, 0)), NineNote.WON, potted, first, false)
        if (foul != null) {
            val f = s.fouls.toMutableList(); f[me] = f[me] + 1
            if (f[me] >= 3) return NineResult(next.copy(winner = other, why = 3, fouls = f, inHand = false), NineNote.THREE_FOULS, potted, first, spotted)
            return NineResult(next.copy(turn = other, fouls = f), foul, potted, first, spotted)
        }
        val f = s.fouls.toMutableList(); f[me] = 0
        if (push) return NineResult(next.copy(turn = other, fouls = f, pushed = true, pushChance = false), NineNote.PUSH, potted, first, spotted)
        val again = balls.isNotEmpty()
        return NineResult(next.copy(turn = if (again) me else other, fouls = f, pushChance = s.breaking && true), if (s.breaking) NineNote.BREAK else if (again) NineNote.POTTED else NineNote.MISSED, potted, first, spotted)
    }

    /** After a push-out, the player at the table hands the shot back to the one who pushed. */
    fun pass(s: NineState) = s.copy(turn = 1 - s.turn, pushed = false, pushChance = false)
    /** After a push-out, the player at the table plays from where the balls lie. */
    fun accept(s: NineState) = s.copy(pushed = false, pushChance = false)

    fun stars(s: NineState) = when { s.hints == 0 -> 3; s.hints <= 2 -> 2; else -> 1 }

    // ==================== THE COMPUTER, THE HINT AND THE SOLVER ====================

    class Idea(val shot: NineShot, val x: Float, val y: Float, val ball: Int, val ease: Float)

    private fun clear(s: NineState, ax: Float, ay: Float, bx: Float, by: Float, skip: Int, wide: Float = R * 2): Boolean {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy; if (l2 < 1e-8f) return true
        for (i in 1..9) { if (i == skip || !s.up(i)) continue; val k = ((s.xs[i] - ax) * dx + (s.ys[i] - ay) * dy) / l2; if (k <= 0f || k >= 1f) continue; if (hypot(ax + dx * k - s.xs[i], ay + dy * k - s.ys[i]) < wide * .985f) return false }
        return true
    }
    val Mouths = listOf(.018f to .018f, W - .018f to .018f, .006f to L / 2, W - .006f to L / 2, .018f to L - .018f, W - .018f to L - .018f)

    /** Straight pots of the lowest ball from where the white lies, easiest first. */
    fun ideas(s: NineState, x: Float = s.xs[0], y: Float = s.ys[0]): List<Idea> {
        val b = s.lowest; if (!s.up(b)) return emptyList(); val out = ArrayList<Idea>()
        for ((i, m) in Mouths.withIndex()) {
            val bx = s.xs[b]; val by = s.ys[b]; val px = m.first - bx; val py = m.second - by; val far = hypot(px, py); if (far < .01f) continue
            val ux = px / far; val uy = py / far; val gx = bx - ux * R * 2; val gy = by - uy * R * 2; if (gx !in R * .9f..W - R * .9f || gy !in R * .9f..L - R * .9f) continue
            val cx = gx - x; val cy = gy - y; val way = hypot(cx, cy); if (way < .005f) continue; val cut = (cx * ux + cy * uy) / way; if (cut < .22f) continue
            val open = if (i == 2 || i == 3) abs(ux) else 1f - abs(abs(ux) - .707f) * .5f; if (open < .52f) continue
            if (!clear(s, bx, by, m.first, m.second, b) || !clear(s, x, y, gx, gy, b)) continue
            val ease = cut * cut * open / (.35f + far * .8f + way * .45f); val power = (.16f + (far / cut + way) * .155f).coerceIn(.18f, .85f)
            out += Idea(NineShot(atan2(cy, cx), power), x, y, b, ease)
        }
        return out.sortedByDescending { it.ease }
    }

    /** Where the cue points when a turn begins: at the lowest ball. It is only where the cue rests; the player turns it freely. */
    fun towards(s: NineState): Float { val b = s.lowest; return atan2(s.ys[b] - s.ys[0], s.xs[b] - s.xs[0]) }

    /** What the computer plays, or the hint shows. Better players aim more exactly and think of the next ball. */
    fun think(s: NineState, k: Float = skill(s.strength), rng: Random = Random(s.seed * 31 + s.shots * 7 + 5), exact: Boolean = false): Idea {
        fun shaky(): Float = if (exact) 0f else (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val wobble = (2.6f * (1f - k) + .15f) * PI.toFloat() / 180f
        fun human(i: Idea) = Idea(i.shot.copy(angle = i.shot.angle + shaky() * wobble, power = (i.shot.power * (1f + shaky() * (.02f + .08f * (1f - k)))).coerceIn(.1f, 1f)), i.x, i.y, i.ball, i.ease)
        if (s.breaking) { val x = W * (.30f + .4f * rng.nextFloat()); val y = HeadY + .03f; return human(Idea(NineShot(atan2(s.ys[1] - y, s.xs[1] - x), .92f + .07f * k), x, y, 1, 1f)) }
        var found = if (!s.inHand) ideas(s) else {
            val spots = ArrayList<Pair<Float, Float>>(); val b = s.lowest
            repeat(if (exact) 30 else (24 + 50 * k).toInt()) { spots += R * 2 + rng.nextFloat() * (W - 4 * R) to R * 2 + rng.nextFloat() * (L - 4 * R) }
            // Good places near the ball to play are tried too.
            for (m in Mouths) { val dx = s.xs[b] - m.first; val dy = s.ys[b] - m.second; val l = hypot(dx, dy).coerceAtLeast(.01f); for (d in listOf(.18f, .30f, .45f)) spots += s.xs[b] + dx / l * d to s.ys[b] + dy / l * d }
            spots.filter { (x, y) -> x in R * 1.5f..W - R * 1.5f && y in R * 1.5f..L - R * 1.5f && free(s, x, y, .004f) }.mapNotNull { ideas(s, it.first, it.second).firstOrNull() }.sortedByDescending { it.ease }
        }
        found = found.take(if (k < .2f) 3 else 6)
        if (found.isNotEmpty()) {
            if (k < .2f) return human(found[rng.nextInt(found.size.coerceAtMost(2))])
            var best = found[0]; var top = -99f
            for (i in found.take(if (exact) 3 else 3 + (3 * k).toInt())) for ((dp, follow) in listOf(1f to 0f, 1.15f to -.6f, 1.25f to .5f, .9f to .2f).take(if (exact) 2 else if (k < .45f) 1 else 4)) {
                val shot = i.shot.copy(power = (i.shot.power * dp).coerceAtMost(.95f), follow = follow); val at = s.copy(xs = s.xs.toMutableList().also { it[0] = i.x }, ys = s.ys.toMutableList().also { it[0] = i.y }); val r = play(at, shot)
                val v = i.ease + when (r.note) { NineNote.WON, NineNote.CLEARED -> 9f; NineNote.POTTED -> 1f + .9f * k * (if (r.state.inHand) 1f else ideas(r.state).firstOrNull()?.ease ?: -.4f).coerceAtMost(2f); NineNote.MISSED -> -.5f; else -> -2.5f }
                if (v > top) { top = v; best = Idea(shot, i.x, i.y, i.ball, i.ease) }
            }
            return human(best)
        }
        // Nothing to pot: touch the lowest ball fairly and leave the other player as little as possible.
        val x = if (s.inHand) W / 2 else s.xs[0]; val y = if (s.inHand) HeadY else s.ys[0]
        val at = if (s.inHand) place(s, x, y) else s
        var best = Idea(NineShot(towards(at), .35f), at.xs[0], at.ys[0], 0, 0f); var top = -99f
        repeat((26 + 50 * k).toInt()) { n ->
            val aim = if (n % 3 == 0) towards(at) + (rng.nextFloat() - .5f) * .3f else n * 2.399963f + rng.nextFloat() * .1f
            val shot = NineShot(aim, .22f + .45f * rng.nextFloat()); val r = play(at, shot)
            val v = when (r.note) { NineNote.POTTED, NineNote.WON -> 3f; NineNote.MISSED -> 1f - .4f * k * (ideas(r.state).firstOrNull()?.ease ?: 0f); else -> -3f } + rng.nextFloat() * .1f
            if (v > top) { top = v; best = Idea(shot, at.xs[0], at.ys[0], 0, 0f) }
        }
        return Idea(best.shot.copy(angle = best.shot.angle + shaky() * wobble * .5f), best.x, best.y, 0, 0f)
    }

    /** After a push-out the computer plays on when it sees a pot, and otherwise hands the shot back. */
    fun takesPush(s: NineState) = (ideas(s).firstOrNull()?.ease ?: 0f) > .35f
}
