package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * A frame of snooker between two shots. Balls: 0 white, 1..15 reds, 16 yellow, 17 green, 18 brown, 19 blue, 20 pink, 21 black.
 * Places are metres on the cloth; y = 0 is the top cushion (black end), y = [Snooker.L] the baulk cushion nearest the player.
 * A frame with fewer reds simply has the others down from the start.
 */
@Serializable
data class SnookerState(
    val level: Int, val seed: Int, val endless: Boolean = false, val two: Boolean = false,
    val xs: List<Float>, val ys: List<Float>, val down: List<Int> = emptyList(),
    /** 0: you (or player 1), 1: the other. */
    val turn: Int = 0, val scores: List<Int> = listOf(0, 0),
    /** A red has just gone down: now any colour. */
    val onColour: Boolean = false,
    /** The white may be put anywhere in the D. */
    val inHand: Boolean = true,
    /** After a foul that left the player snookered, any ball may be played as the ball on. */
    val freeBall: Boolean = false,
    val brk: Int = 0, val best: Int = 0, val winner: Int = -1, val shots: Int = 0, val fouls: Int = 0,
    /** Break-building: you alone, make [target] in one visit. */
    val challenge: Boolean = false, val target: Int = 0, val reds: Int = 15,
    val won: Int = 0, val lost: Int = 0, val breakOff: Boolean = true
) {
    fun up(b: Int) = b !in down
    val redsLeft get() = (1..15).count { up(it) }
    /** In the end of the frame, the one colour that must go next. */
    val colourOn: Int? get() = if (redsLeft > 0 || onColour) null else (16..21).firstOrNull { up(it) }
    fun isOn(b: Int) = when { b == 0 || !up(b) -> false; onColour -> b >= 16; redsLeft > 0 -> b in 1..15; else -> b == colourOn }
    /** Points still on the table for the one at the table. */
    val remaining get() = redsLeft * 8 + (if (onColour) 7 else 0) + (16..21).filter { up(it) }.sumOf { Snooker.value(it) }
}

/** One stroke: where to, how hard 0..1, and where the tip meets the white: [side] left or right, [follow] high or low, each -1..1. */
data class SnookerShot(val angle: Float, val power: Float, val side: Float = 0f, val follow: Float = 0f)
enum class SnookerNote { NOTHING, POTTED, MISSED, FOUL, FREE_BALL, WON, LOST, RESPOT_BLACK, TARGET, BROKEN_DOWN }
class SnookerResult(val state: SnookerState, val note: SnookerNote, val potted: List<Int>, val first: Int, val points: Int, val foulPoints: Int)

object Snooker {
    const val W = 1.778f
    const val L = 3.569f
    const val R = .0275f
    const val DT = 1f / 240f
    private const val C = .078f
    private const val S = .058f
    const val DEEP = .046f
    const val BAULK = L - .737f
    const val DR = .292f

    val Cushions: List<List<Pair<Float, Float>>> = run {
        val m = L / 2; val j = DEEP * .95f; val k = DEEP * .30f
        listOf(
            listOf(C to 0f, W - C to 0f, W - C + j to -DEEP, C - j to -DEEP), listOf(W - C to L, C to L, C - j to L + DEEP, W - C + j to L + DEEP),
            listOf(0f to m - S, 0f to C, -DEEP to C - j, -DEEP to m - S + k), listOf(0f to L - C, 0f to m + S, -DEEP to m + S - k, -DEEP to L - C + j),
            listOf(W to C, W to m - S, W + DEEP to m - S + k, W + DEEP to C - j), listOf(W to m + S, W to L - C, W + DEEP to L - C + j, W + DEEP to m + S - k)
        )
    }
    private val walls = Cushions.flatMap { (a, b, c, d) -> listOf(Wall(a.first, a.second, b.first, b.second), Wall(b.first, b.second, c.first, c.second), Wall(a.first, a.second, d.first, d.second)) }
    val Pockets = listOf(Pocket(-.020f, -.020f, .056f), Pocket(W + .020f, -.020f, .056f), Pocket(-.044f, L / 2, .048f), Pocket(W + .044f, L / 2, .048f), Pocket(-.020f, L + .020f, .056f), Pocket(W + .020f, L + .020f, .056f))
    /** The spots of the six colours, yellow to black. Yellow is on the right of the D seen from the baulk end. */
    val Spots = listOf(W / 2 + DR to BAULK, W / 2 - DR to BAULK, W / 2 to BAULK, W / 2 to L / 2, W / 2 to L / 4, W / 2 to .324f)
    val Names = listOf("red", "yellow", "green", "brown", "blue", "pink", "black")
    fun value(b: Int) = if (b in 1..15) 1 else if (b >= 16) b - 14 else 0
    fun name(b: Int) = if (b in 1..15) "red" else Names[b - 15]

    fun skill(level: Int) = 1f - exp(-(level - 1) / 8f)
    fun isChallenge(level: Int) = level % 3 == 0
    fun redsFor(level: Int) = if (level <= 5) 6 else if (level <= 8) 10 else 15

    fun new(level: Int, seed: Int, endless: Boolean, two: Boolean, first: Int = 0, from: SnookerState? = null): SnookerState {
        val r = Random(seed); val xs = MutableList(22) { 0f }; val ys = MutableList(22) { 0f }
        val challenge = !endless && !two && isChallenge(level)
        xs[0] = W / 2 - DR * .45f; ys[0] = BAULK + DR * .55f
        for (i in 0..5) { xs[16 + i] = Spots[i].first; ys[16 + i] = Spots[i].second }
        val count: Int; val down = ArrayList<Int>()
        if (challenge) {
            // A line-up: reds along the middle between the blue and the black, a little apart, then you clear what you can.
            count = (2 + level / 3).coerceAtMost(15)
            // Rows from just above the blue towards the black, the side columns first, so that the paths to the top pockets stay open.
            val line = (0 until 7).flatMap { j -> val y = L / 2 - .18f - .16f * j; listOf(-.25f, .25f, 0f).filter { it != 0f || abs(y - L / 4) > .09f }.map { W / 2 + it to y } }
            for (i in 1..15) if (i <= count) { val (x, y) = line[i - 1]; xs[i] = x + (r.nextFloat() - .5f) * .02f; ys[i] = y + (r.nextFloat() - .5f) * .02f } else down += i
            xs[0] = W / 2 + .10f; ys[0] = L / 2 + .25f
            return SnookerState(level, seed, false, false, xs, ys, down, inHand = false, challenge = true, target = targetFor(level), reds = count, breakOff = false)
        }
        count = if (endless || two) 15 else redsFor(level)
        // The pack: a triangle just above the pink, its point towards the pink.
        val gap = R * 2 + .0004f; var n = 0; val top = L / 4 - R * 2 - .004f
        val order = (1..15).toMutableList()
        loop@ for (row in 0..4) for (i in 0..row) { if (n >= count) break@loop; val b = order[n++]; xs[b] = W / 2 + (i - row / 2f) * gap + (r.nextFloat() - .5f) * .0002f; ys[b] = top - row * gap * .8665f }
        for (b in count + 1..15) down += b
        return SnookerState(level, seed, endless, two, xs, ys, down, turn = first, reds = count, best = from?.best ?: 0, won = from?.won ?: 0, lost = from?.lost ?: 0)
    }
    fun targetFor(level: Int) = 4 + 3 * (level / 3)

    fun table(s: SnookerState) = DiscTable(List(22) { i -> Disc(s.xs[i], s.ys[i], R).also { it.live = s.up(i) } }, walls, Pockets, rolls = true, slide = 2.2f, roll = .095f, bounce = .955f, cushion = .76f, rub = .10f)

    fun speed(power: Float) = .24f + 7.4f * (.55f * power * power + .45f * power)
    fun strike(t: DiscTable, shot: SnookerShot) {
        val v = speed(shot.power); val w = t.discs[0]
        w.vx = cos(shot.angle) * v; w.vy = sin(shot.angle) * v; w.ux = w.vx * (.15f + shot.follow * 1.25f); w.uy = w.vy * (.15f + shot.follow * 1.25f); w.side = shot.side * v * .95f
    }

    fun inD(x: Float, y: Float) = y >= BAULK && hypot(x - W / 2, y - BAULK) <= DR
    fun free(s: SnookerState, x: Float, y: Float, skip: Int = 0, gap: Float = 0f) = x in R..(W - R) && y in R..(L - R) && (0..21).none { it != skip && s.up(it) && hypot(s.xs[it] - x, s.ys[it] - y) < R * 2 + .001f + gap }

    /** Puts the white in the D as near to ([x], [y]) as there is room. */
    fun place(s: SnookerState, x: Float, y: Float): SnookerState {
        var cx = x; var cy = y.coerceAtLeast(BAULK + .001f); val dx = cx - W / 2; val dy = cy - BAULK; val d = hypot(dx, dy)
        if (d > DR - .002f) { cx = W / 2 + dx / d * (DR - .002f); cy = BAULK + dy / d * (DR - .002f) }
        if (free(s, cx, cy)) return s.copy(xs = s.xs.toMutableList().also { it[0] = cx }, ys = s.ys.toMutableList().also { it[0] = cy })
        for (far in 1..20) for (a in 0 until 12) { val qx = cx + cos(a * PI.toFloat() / 6) * far * .01f; val qy = cy + sin(a * PI.toFloat() / 6) * far * .01f; if (inD(qx, qy) && free(s, qx, qy)) return s.copy(xs = s.xs.toMutableList().also { it[0] = qx }, ys = s.ys.toMutableList().also { it[0] = qy }) }
        return s
    }

    /** A colour back on its spot, or the highest free one, or as near its own as there is room, towards the top. */
    private fun respot(xs: MutableList<Float>, ys: MutableList<Float>, live: MutableSet<Int>, b: Int) {
        fun room(x: Float, y: Float) = live.none { it != b && hypot(xs[it] - x, ys[it] - y) < R * 2 + .002f }
        val own = Spots[b - 16]
        val at = if (room(own.first, own.second)) own else (5 downTo 0).map { Spots[it] }.firstOrNull { room(it.first, it.second) }
            ?: generateSequence(own.second) { it - .004f }.takeWhile { it > R }.map { own.first to it }.firstOrNull { room(it.first, it.second) }
            ?: generateSequence(own.second) { it + .004f }.takeWhile { it < L - R }.map { own.first to it }.first { room(it.first, it.second) }
        xs[b] = at.first; ys[b] = at.second; live += b
    }

    /** Plays the whole shot at once and applies the rules. The screen plays the same steps slowly, so it always ends the same. */
    fun play(s: SnookerState, shot: SnookerShot): SnookerResult {
        val t = table(s); strike(t, shot); var first = -1; val potted = ArrayList<Int>()
        var n = 0
        while (!t.still && n++ < 240 * 30) t.step(DT) { what, p, q, _ ->
            when (what) {
                Touch.DISC -> if (first < 0 && q != null) { if (p === t.discs[0]) first = t.discs.indexOf(q) else if (q === t.discs[0]) first = t.discs.indexOf(p) }
                Touch.POCKET -> potted += t.discs.indexOf(p)
                else -> {}
            }
        }
        return judge(s, List(22) { t.discs[it].x }, List(22) { t.discs[it].y }, first, potted)
    }

    fun judge(s: SnookerState, xs0: List<Float>, ys0: List<Float>, first: Int, potted: List<Int>): SnookerResult {
        val me = s.turn; val other = 1 - me; val reds = s.redsLeft; val on = s.colourOn
        val nominated = if (s.freeBall) first else -1
        // What counts as the ball on, and what may go down.
        val firstOk = first > 0 && (s.isOn(first) || s.freeBall && s.up(first))
        val ballOnValue = when { s.onColour -> if (first >= 16) value(first) else 4; reds > 0 -> 1; on != null -> value(on); else -> 4 }
        val wrongPots = potted.filter { b ->
            b == 0 || when {
                s.onColour -> b != first || b < 16
                reds > 0 -> !(b in 1..15 || b == nominated)
                else -> !(b == on || b == nominated)
            }
        }
        val foul = 0 in potted || !firstOk || wrongPots.isNotEmpty()
        val xs = xs0.toMutableList(); val ys = ys0.toMutableList(); val live = (0..21).filter { s.up(it) && it !in potted }.toMutableSet()
        val down = s.down.toMutableList()
        fun finish(st: SnookerState, note: SnookerNote, pts: Int, fp: Int) = SnookerResult(st, note, potted, first, pts, fp)
        if (foul) {
            val fp = maxOf(4, ballOnValue, if (first > 0 && !firstOk) value(first) else 0, wrongPots.maxOfOrNull { value(it) } ?: 0)
            val lastBlack = on == 21 && 21 in potted
            for (b in potted) if (b in 1..15) down += b
            if (!lastBlack) for (b in potted.filter { it >= 16 }) respot(xs, ys, live, b) else down += 21
            if (0 in potted) { xs[0] = W / 2; ys[0] = BAULK + DR * .5f }
            val scores = s.scores.toMutableList(); scores[other] += fp
            var next = s.copy(xs = xs, ys = ys, down = down.distinct(), scores = scores, turn = other, onColour = false, inHand = 0 in potted, freeBall = false, brk = 0, shots = s.shots + 1, fouls = s.fouls + if (me == 0) 1 else 0, breakOff = false)
            if (s.challenge) return finish(next.copy(winner = 1, turn = 0), SnookerNote.FOUL, 0, fp)
            if (0 in potted) next = place(next, W / 2 - DR * .4f, BAULK + DR * .5f)
            if (lastBlack) return endFrame(next, potted, first, fp)
            next = conceded(next) ?: next
            if (next.winner >= 0) return finish(next, SnookerNote.FOUL, 0, fp)
            val snookered = snookered(next)
            return finish(next.copy(freeBall = snookered), if (snookered) SnookerNote.FREE_BALL else SnookerNote.FOUL, 0, fp)
        }
        // A fair shot.
        var pts = 0; var onColour = false; var again = false
        when {
            s.onColour -> if (first in potted) { pts = value(first); respot(xs, ys, live, first); again = true }
            reds > 0 -> { val r = potted.count { it in 1..15 } + (if (nominated in potted && nominated >= 16) 1 else 0); pts = r; down += potted.filter { it in 1..15 }; if (nominated >= 16 && nominated in potted) respot(xs, ys, live, nominated); if (r > 0) { again = true; onColour = true } }
            else -> if (nominated >= 16 && nominated != on && nominated in potted) { pts = value(on ?: 16); respot(xs, ys, live, nominated); if (on != null && on in potted) down += on; again = true } else if (on != null && on in potted) { pts = value(on); down += on; again = true }
        }
        val scores = s.scores.toMutableList(); scores[me] += pts; val brk = if (again) s.brk + pts else 0
        var next = s.copy(xs = xs, ys = ys, down = down.distinct(), scores = scores, onColour = onColour, inHand = false, freeBall = false, brk = brk, best = if (me == 0 && !s.two) maxOf(s.best, brk) else s.best, shots = s.shots + 1, turn = if (again) me else other, breakOff = false)
        if (s.challenge) {
            if (brk >= s.target) return finish(next.copy(winner = 0, turn = 0), SnookerNote.TARGET, pts, 0)
            if (!again || (1..21).none { next.up(it) }) return finish(next.copy(winner = 1, turn = 0), SnookerNote.BROKEN_DOWN, pts, 0)
            return finish(next, SnookerNote.POTTED, pts, 0)
        }
        if ((1..21).none { next.up(it) }) return endFrame(next, potted, first, 0, pts)
        next = conceded(next) ?: next
        return finish(next, if (next.winner >= 0) (if (next.winner == 0) SnookerNote.WON else SnookerNote.LOST) else if (again) SnookerNote.POTTED else SnookerNote.MISSED, pts, 0)
    }

    private fun endFrame(s: SnookerState, potted: List<Int>, first: Int, fp: Int, pts: Int = 0): SnookerResult {
        val a = s.scores[0]; val b = s.scores[1]
        if (a == b) { // Level after the black: it goes back on its spot and the other plays from the D.
            val xs = s.xs.toMutableList(); val ys = s.ys.toMutableList(); xs[21] = Spots[5].first; ys[21] = Spots[5].second
            val next = place(s.copy(xs = xs, ys = ys, down = s.down - 21, turn = 1 - s.turn, inHand = true, onColour = false, freeBall = false, brk = 0), W / 2, BAULK + DR * .5f)
            return SnookerResult(next, SnookerNote.RESPOT_BLACK, potted, first, pts, fp)
        }
        val w = if (a > b) 0 else 1
        return SnookerResult(s.copy(winner = w), if (w == 0) SnookerNote.WON else SnookerNote.LOST, potted, first, pts, fp)
    }

    /** When the one behind could not catch up even with every ball left, the frame is over. */
    private fun conceded(s: SnookerState): SnookerState? {
        val d = s.scores[0] - s.scores[1]
        return if (abs(d) > s.remaining) s.copy(winner = if (d > 0) 0 else 1) else null
    }

    private fun clear(s: SnookerState, ax: Float, ay: Float, bx: Float, by: Float, skip: Int, wide: Float = R * 2): Boolean {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy; if (l2 < 1e-8f) return true
        for (i in 1..21) { if (i == skip || !s.up(i)) continue; val k = ((s.xs[i] - ax) * dx + (s.ys[i] - ay) * dy) / l2; if (k <= 0f || k >= 1f) continue; if (hypot(ax + dx * k - s.xs[i], ay + dy * k - s.ys[i]) < wide * .985f) return false }
        return true
    }
    /** No ball on can be hit full in a straight line. */
    fun snookered(s: SnookerState): Boolean { val x = s.xs[0]; val y = s.ys[0]; return (1..21).filter { s.isOn(it) }.none { clear(s, x, y, s.xs[it], s.ys[it], it) } }

    // ==================== THE COMPUTER ====================

    class Idea(val shot: SnookerShot, val x: Float, val y: Float, val ball: Int, val ease: Float)
    private val Mouths = listOf(.016f to .016f, W - .016f to .016f, .004f to L / 2, W - .004f to L / 2, .016f to L - .016f, W - .016f to L - .016f)

    private fun goals(s: SnookerState) = (1..21).filter { s.isOn(it) || s.freeBall && s.up(it) && it >= 16 && s.redsLeft == 0 }

    /** Straight pots from where the white lies, easiest first. */
    fun ideas(s: SnookerState, x: Float = s.xs[0], y: Float = s.ys[0]): List<Idea> {
        val out = ArrayList<Idea>()
        for (b in goals(s)) for ((i, m) in Mouths.withIndex()) {
            val bx = s.xs[b]; val by = s.ys[b]; val px = m.first - bx; val py = m.second - by; val far = hypot(px, py); if (far < .01f) continue
            val ux = px / far; val uy = py / far; val gx = bx - ux * R * 2; val gy = by - uy * R * 2; if (gx !in R * .9f..W - R * .9f || gy !in R * .9f..L - R * .9f) continue
            val cx = gx - x; val cy = gy - y; val way = hypot(cx, cy); if (way < .005f) continue; val cut = (cx * ux + cy * uy) / way; if (cut < .25f) continue
            val open = if (i == 2 || i == 3) abs(ux) else 1f - abs(abs(ux) - .707f) * .55f; if (open < .55f) continue
            if (!clear(s, bx, by, m.first, m.second, b) || !clear(s, x, y, gx, gy, b)) continue
            val worth = 1f + value(b) * .05f
            val ease = worth * cut * cut * open / (.35f + far * .6f + way * .35f); val power = (.10f + (far / cut + way) * .085f).coerceIn(.12f, .75f)
            out += Idea(SnookerShot(atan2(cy, cx), power), x, y, b, ease)
        }
        return out.sortedByDescending { it.ease }
    }

    /** Where the cue points when a turn begins. */
    fun towards(s: SnookerState): Float {
        val x = s.xs[0]; val y = s.ys[0]
        val b = ideas(s).firstOrNull()?.ball ?: goals(s).minByOrNull { hypot(s.xs[it] - x, s.ys[it] - y) + if (clear(s, x, y, s.xs[it], s.ys[it], it)) 0f else 9f } ?: return -PI.toFloat() / 2
        return atan2(s.ys[b] - y, s.xs[b] - x)
    }

    private fun spotsInD(s: SnookerState, n: Int, rng: Random) = List(n) { val a = PI.toFloat() * rng.nextFloat(); val d = DR * kotlin.math.sqrt(rng.nextFloat()) * .97f; W / 2 + cos(a) * d to BAULK + sin(a) * d }.filter { free(s, it.first, it.second, 0, .004f) }

    /** What the computer plays. Better players aim more exactly and think of the next ball. */
    fun think(s: SnookerState, k: Float = skill(s.level), rng: Random = Random(s.seed * 31 + s.shots * 7 + 5)): Idea {
        fun shaky(): Float = (rng.nextFloat() + rng.nextFloat() + rng.nextFloat() - 1.5f) * 2f
        val wobble = (2.2f * (1f - k) + .12f) * PI.toFloat() / 180f
        fun human(i: Idea) = Idea(i.shot.copy(angle = i.shot.angle + shaky() * wobble, power = (i.shot.power * (1f + shaky() * (.02f + .07f * (1f - k)))).coerceIn(.08f, 1f)), i.x, i.y, i.ball, i.ease)
        if (s.breakOff && s.inHand) {
            // Off the back of the pack, round the table and back to baulk.
            val x = W / 2 + DR * (.55f + .3f * rng.nextFloat()); val y = BAULK + .02f; val goal = s.xs[1] + (if (s.reds > 6) .16f else .08f); val gy = s.ys[1] - R * 4
            return human(Idea(SnookerShot(atan2(gy - y, goal - x), .52f + .06f * k, -.3f), x, y, 1, 1f))
        }
        var found = if (!s.inHand) ideas(s) else spotsInD(s, (14 + 30 * k).toInt(), rng).mapNotNull { ideas(s, it.first, it.second).firstOrNull() }.sortedByDescending { it.ease }
        found = found.take(if (k < .2f) 3 else 6)
        if (found.isNotEmpty()) {
            if (k < .2f) return human(found[rng.nextInt(found.size.coerceAtMost(2))])
            var best = found[0]; var top = -9f
            for (i in found.take(2 + (3 * k).toInt())) for ((dp, follow) in listOf(1f to 0f, 1.3f to .5f, 1.15f to -.6f).take(if (k < .45f) 1 else 3)) {
                val shot = i.shot.copy(power = (i.shot.power * dp).coerceAtMost(.9f), follow = follow); val at = s.copy(xs = s.xs.toMutableList().also { it[0] = i.x }, ys = s.ys.toMutableList().also { it[0] = i.y }); val r = play(at, shot)
                val v = i.ease + when (r.note) { SnookerNote.WON, SnookerNote.TARGET -> 9f; SnookerNote.POTTED -> 1f + .9f * k * (ideas(r.state).firstOrNull()?.ease ?: 0f).coerceAtMost(2f); SnookerNote.MISSED -> -.5f; else -> -2.5f }
                if (v > top) { top = v; best = Idea(shot, i.x, i.y, i.ball, i.ease) }
            }
            return human(best)
        }
        // Nothing to pot: a fair touch that leaves the other nothing, the white far away.
        val start = if (s.inHand) spotsInD(s, 6, rng).firstOrNull() ?: (s.xs[0] to s.ys[0]) else s.xs[0] to s.ys[0]
        val at = if (s.inHand) s.copy(xs = s.xs.toMutableList().also { it[0] = start.first }, ys = s.ys.toMutableList().also { it[0] = start.second }) else s
        var best = Idea(SnookerShot(towards(at), .3f), start.first, start.second, 0, 0f); var top = -99f
        val aims = goals(at).flatMap { b -> val a = atan2(at.ys[b] - start.second, at.xs[b] - start.first); listOf(a, a + .02f, a - .02f, a + .05f, a - .05f) }
        val tries = (aims.take(10) + List((10 + 14 * k).toInt()) { it * 2.399963f }).take((14 + 20 * k).toInt())
        for (a in tries) {
            val shot = SnookerShot(a + rng.nextFloat() * .004f, .14f + .35f * rng.nextFloat()); val r = play(at, shot)
            val v = when (r.note) { SnookerNote.POTTED, SnookerNote.WON, SnookerNote.TARGET -> 3f; SnookerNote.MISSED -> 1f - .5f * k * (ideas(r.state).firstOrNull()?.ease ?: 0f) + (if (snookered(r.state)) .8f * k else 0f); else -> -3f - r.foulPoints * .1f } + rng.nextFloat() * .1f
            if (v > top) { top = v; best = Idea(shot, start.first, start.second, 0, 0f) }
        }
        return Idea(best.shot.copy(angle = best.shot.angle + shaky() * wobble * .5f), best.x, best.y, 0, 0f)
    }
    internal fun far(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)
}
