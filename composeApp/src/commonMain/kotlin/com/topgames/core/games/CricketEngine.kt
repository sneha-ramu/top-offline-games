package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * One innings at a time. You always bat and the computer always bowls to you; in the levels you chase [target].
 * In a match against the computer's team ([match] is [Cricket.MATCH] or [Cricket.SUPER]) there are two innings ([innings] 0 and 1).
 * [bowling] is true while the computer's team bats: that innings is played for you, ball by ball, by [Cricket.autoBall].
 * Old saves may hold a level where the player bowled; [Cricket.repair] turns it into a batting level.
 */
@Serializable
data class CricketState(
    val level: Int, val seed: Int, val endless: Boolean = false, val bowling: Boolean = false,
    val overs: Int = 1, val wicketsAllowed: Int = 2, val target: Int = 7,
    val runs: Int = 0, val wickets: Int = 0, val balls: Int = 0,
    /** What each ball brought, oldest first: runs, or [Cricket.OUT]. */
    val log: List<Int> = emptyList(),
    /** The last ball the player bowled, for the batter who remembers it: style, place, pace. */
    val lastSpot: Float = -1f, val lastLine: Float = 0f, val lastPace: Float = 0f,
    /** 0 for levels and endless, [Cricket.MATCH] for a team match, [Cricket.SUPER] for a super over on its own. */
    val match: Int = 0,
    /** In a match: 0 the first innings sets the score, 1 the second innings chases it. */
    val innings: Int = 0,
    /** The first innings of this part of the match, kept during the chase. */
    val firstRuns: Int = 0, val firstWickets: Int = 0, val firstBalls: Int = 0,
    /** In a match: you bat first (true) or chase (false). In a super over after a tie the side that chased bats first. */
    val youFirst: Boolean = true,
    /** In a match: the toss has been made. Saves from before the toss existed count as tossed. */
    val tossed: Boolean = true,
    /** Parts of the match that ended level, oldest first: your runs, wickets and balls, then the computer's. A super over follows each. */
    val tied: List<List<Int>> = emptyList(),
    /** Matches won and lost against the computer, carried on to the next match. */
    val tally: List<Int> = listOf(0, 0)
) {
    val ballsLeft get() = if (endless) 6 - balls % 6 else overs * 6 - balls
    val needed get() = (target - runs).coerceAtLeast(0)
    val thisOver get() = log.takeLast(if (balls == 0) 0 else (balls - 1) % 6 + 1)
}

/** One ball from the hand to the bat. It bounces [bz] metres in front of the stumps at [bx]. [swing] bends it in the air, [turn] after the bounce. */
data class Delivery(val style: Int, val pace: Float, val x0: Float, val bx: Float, val bz: Float, val swing: Float = 0f, val turn: Float = 0f) {
    private val t1 = (Cricket.RELEASE_Z - bz) / pace
    private val vx = (bx - x0 - swing * t1 * t1 / 2) / t1
    private val vy = (Cricket.BALL - Cricket.RELEASE_Y + GRAVITY * t1 * t1 / 2) / t1
    val bounceAt get() = t1
    fun at(t: Float): V3 {
        if (t <= t1) return V3(x0 + vx * t + swing * t * t / 2, Cricket.RELEASE_Y + vy * t - GRAVITY * t * t / 2, Cricket.RELEASE_Z - pace * t)
        var up = (GRAVITY * t1 - vy) * .54f; var left = t - t1; val side = (vx + swing * t1) * .9f + turn; val x = bx + side * left; val z = bz - pace * .87f * left
        while (left > 2 * up / GRAVITY && up > .2f) { left -= 2 * up / GRAVITY; up *= .5f }
        return V3(x, Cricket.BALL + (up * left - GRAVITY * left * left / 2).coerceAtLeast(0f), z)
    }
    /** When it is [z] metres in front of the stumps. */
    fun timeAt(z: Float) = if (z >= bz) (Cricket.RELEASE_Z - z) / pace else t1 + (bz - z) / (pace * .87f)
    val hitsStumps: Boolean get() { val p = at(timeAt(0f)); return abs(p.x) < Cricket.STUMPS_WIDE + Cricket.BALL && p.y < Cricket.STUMPS_TALL + Cricket.BALL }
}

enum class Timing { PERFECT, GOOD, EARLY, LATE, MISS_EARLY, MISS_LATE }
/** How the bat met the ball. [clean] is 0..1. No [speed] when it missed. */
data class Strike(val timing: Timing, val clean: Float, val from: V3, val speed: V3?, val at: Float)

enum class Ending { FIELDED, CAUGHT, DROPPED, FOUR, SIX }
/**
 * Everything that will happen after the bat met the ball, worked out at once. [path] holds the ball every [Cricket.STEP] seconds.
 * Fielder [who] reaches it at [metAt]. [runs] are safe; one more is possible with [chance], and [extraWorks] says how it would end.
 */
class Play(val path: List<V3>, val ending: Ending, val who: Int, val metAt: Float, val backAt: Float, val runs: Int, val chance: Float, val extraWorks: Boolean, val toBowler: Boolean) {
    fun ball(t: Float): V3 { val k = (t / Cricket.STEP).coerceIn(0f, path.lastIndex.toFloat()); val i = k.toInt(); return if (i >= path.lastIndex) path.last() else path[i].to(path[i + 1], k - i) }
}

/** The rules, the bowlers, the ball in the field and the fielders. All lengths in metres: the batter's stumps at 0, the bowler's at [PITCH]. */
object Cricket {
    const val OUT = -1
    const val PITCH = 20.12f
    const val RELEASE_Z = 18.6f
    const val RELEASE_Y = 2.12f
    const val BALL = .036f
    const val STUMPS_WIDE = .115f
    const val STUMPS_TALL = .72f
    /** Where bat and ball meet best. */
    const val MEET = 1.35f
    /** From the swipe to the bat being there. */
    const val SWING = .16f
    const val ROPE = 64f
    const val MIDDLE = 10f
    const val STEP = 1f / 30f
    const val RUN = 2.5f
    val Styles = listOf("Fast", "Slower", "Swing", "Spin")

    /** 0 on the first level, close to 1 far on. */
    fun skill(level: Int) = 1f - exp(-(level - 1) / 13f)
    private fun oversFor(level: Int) = when { level <= 3 -> 1; level <= 7 -> if (level % 2 == 0) 2 else 1; else -> listOf(1, 2, 3, 2, 4, 1, 3, 5)[(level - 8) % 8] }

    fun new(level: Int, seed: Int, endless: Boolean): CricketState {
        if (endless) return CricketState(level, seed, true, overs = 0, wicketsAllowed = 3, target = 0)
        val overs = oversFor(level); val each = 2.6f + 3.6f * skill(level)
        return CricketState(level, seed, false, false, overs, if (overs == 1) 2 else overs + 2, (each * overs * (1f - .03f * (overs - 1))).roundToInt() + 1)
    }
    /** A level saved when the player still bowled some levels becomes that level's batting goal. Matches need nothing: the computer's innings is simply played for you. */
    fun repair(s: CricketState) = if (s.match == 0 && s.bowling) new(s.level, s.seed, s.endless) else s

    fun over(s: CricketState) = if (s.match > 0) inningsOver(s) else won(s) || lost(s)
    fun won(s: CricketState) = s.match == 0 && !s.endless && s.runs >= s.target
    fun lost(s: CricketState) = s.match == 0 && if (s.endless) s.wickets >= s.wicketsAllowed else s.runs < s.target && (s.wickets >= s.wicketsAllowed || s.balls >= s.overs * 6)

    // ==================== A MATCH AGAINST THE COMPUTER ====================

    const val MATCH = 1
    const val SUPER = 2
    /** A short match: two overs and three wickets each. The toss comes first. */
    fun match(level: Int, seed: Int, tally: List<Int> = listOf(0, 0)) = CricketState(level, seed, overs = 2, wicketsAllowed = 3, target = 0, match = MATCH, tally = tally, tossed = false)
    /** A super over on its own: six balls and two wickets each. The toss comes first. */
    fun superOver(level: Int, seed: Int, tally: List<Int> = listOf(0, 0)) = CricketState(level, seed, overs = 1, wicketsAllowed = 2, target = 0, match = SUPER, tally = tally, tossed = false)
    /** The coin: heads (true) or tails, the same for the same match. */
    fun coin(s: CricketState) = Random(s.seed * 13 + 5).nextBoolean()
    /** When the computer wins the toss, whether it chooses to bat first. */
    fun computerBatsFirst(s: CricketState) = Random(s.seed * 17 + 3).nextInt(5) < 3
    /** The toss is made: you bat first, or the computer does and you chase. */
    fun start(s: CricketState, youFirst: Boolean) = s.copy(tossed = true, youFirst = youFirst, bowling = !youFirst)
    /** This part of the match is one over each. */
    fun isSuperOver(s: CricketState) = s.match == SUPER || s.tied.isNotEmpty()
    /** The balls are bowled, the wickets are down, or the chase is done. */
    fun inningsOver(s: CricketState) = s.wickets >= s.wicketsAllowed || s.balls >= s.overs * 6 || s.innings == 1 && s.runs >= s.target
    /** Once the chase is over: 1 you won, -1 the computer won, 0 the scores are level. Null before that. */
    fun result(s: CricketState): Int? {
        if (s.match == 0 || s.innings == 0 || !inningsOver(s)) return null
        if (s.runs == s.target - 1) return 0
        val chaserWon = s.runs >= s.target
        return if (chaserWon != s.youFirst) 1 else -1
    }
    /** The first innings is done: the other side bats and needs one more run. */
    fun chase(s: CricketState) = s.copy(seed = s.seed + 101, innings = 1, bowling = s.youFirst, firstRuns = s.runs, firstWickets = s.wickets, firstBalls = s.balls, target = s.runs + 1,
        runs = 0, wickets = 0, balls = 0, log = emptyList(), lastSpot = -1f, lastLine = 0f, lastPace = 0f)
    /** Your runs, wickets and balls in this part of the match, or null before you bat. */
    fun yours(s: CricketState): List<Int>? = side(s, true)
    /** The computer's runs, wickets and balls in this part of the match, or null before it bats. */
    fun theirs(s: CricketState): List<Int>? = side(s, false)
    private fun side(s: CricketState, you: Boolean): List<Int>? {
        val first = s.youFirst == you
        return if (first) (if (s.innings == 0) listOf(s.runs, s.wickets, s.balls) else listOf(s.firstRuns, s.firstWickets, s.firstBalls)) else if (s.innings == 1) listOf(s.runs, s.wickets, s.balls) else null
    }
    /** The scores are level: a super over follows. As in real cricket, the side that batted second bats first. */
    fun breakTie(s: CricketState) = s.copy(seed = s.seed + 211, innings = 0, youFirst = !s.youFirst, bowling = s.youFirst, overs = 1, wicketsAllowed = 2, target = 0,
        tied = s.tied + listOf(yours(s)!! + theirs(s)!!),
        runs = 0, wickets = 0, balls = 0, log = emptyList(), lastSpot = -1f, lastLine = 0f, lastPace = 0f, firstRuns = 0, firstWickets = 0, firstBalls = 0)
    /** The tally after this match: won, lost. */
    fun tallyAfter(s: CricketState): List<Int> { val r = result(s); return listOf(s.tally.getOrElse(0) { 0 } + if (r == 1) 1 else 0, s.tally.getOrElse(1) { 0 } + if (r == -1) 1 else 0) }
    /** The next match of the same kind, with the result put on the tally. */
    fun rematch(s: CricketState, seed: Int, level: Int = s.level) = if (s.match == SUPER) superOver(level, seed, tallyAfter(s)) else match(level, seed, tallyAfter(s))
    /** How the match was won, for example "by 6 runs" or "with 2 wickets left". */
    fun margin(s: CricketState): String = when {
        result(s) == null || result(s) == 0 -> ""
        s.runs >= s.target -> (s.wicketsAllowed - s.wickets).let { "with $it wicket${if (it == 1) "" else "s"} left" }
        else -> (s.target - 1 - s.runs).let { "by $it run${if (it == 1) "" else "s"}" }
    }
    /** Runs an over the chase still needs, in tenths. */
    fun rateTenths(s: CricketState) = if (s.ballsLeft <= 0) 0 else (s.needed * 60 + s.ballsLeft / 2) / s.ballsLeft
    /** How strong the computer's team is in a match: it grows slowly with your level. */
    fun teamSkill(level: Int) = .12f + .55f * skill(level)
    /** How much better than an ordinary batter the computer's team times the ball: 0 no better, 1 perfect. It grows with your level. */
    fun teamSharp(s: CricketState) = .22f + .58f * skill(s.level)

    fun stars(s: CricketState) = if (s.wickets == 0) 3 else if (s.wickets == 1) 2 else 1
    /** [what] is the runs of this ball, or [OUT]. Out while running after some safe runs is [OUT] minus those runs. */
    fun add(s: CricketState, what: Int) = s.copy(runs = s.runs + if (what >= 0) what else OUT - what, wickets = s.wickets + if (what < 0) 1 else 0, balls = s.balls + 1, log = s.log + what)
    fun oversText(s: CricketState) = "${s.balls / 6}.${s.balls % 6}"
    private fun rng(s: CricketState, salt: Int) = Random(s.seed * 7919 + s.balls * 104729 + salt)
    /** How good the bowler is now. In endless he gets a little better every over. */
    fun bowlerSkill(s: CricketState) = if (s.endless) 1f - exp(-(s.balls / 6) / 7f) else if (s.match > 0) teamSkill(s.level) else skill(s.level)

    // ==================== BOWLING ====================

    /** Aims so that the ball passes the bat at [want] metres right of the middle stump. */
    private fun aimed(style: Int, pace: Float, x0: Float, want: Float, bz: Float, swing: Float, turn: Float): Delivery {
        var bx = want; var d = Delivery(style, pace, x0, bx, bz, swing, turn)
        repeat(5) { bx += want - d.at(d.timeAt(MEET)).x; d = Delivery(style, pace, x0, bx, bz, swing, turn) }
        return d
    }

    /** The computer's next ball: the same one each time for the same moment of the match. */
    fun nextBall(s: CricketState): Delivery {
        val r = rng(s, 11); val k = bowlerSkill(s); val u = r.nextFloat()
        val style = if (k < .05f) 0 else if (u < .46f) 0 else if (u < .46f + .14f * k) 1 else if (u < .80f) 2 else 3
        val pace = when (style) { 0 -> 14.5f + 8f * k + r.nextFloat() * 2f; 1 -> 13f + 2f * k + r.nextFloat(); 2 -> 14.5f + 6.5f * k + r.nextFloat() * 1.5f; else -> 12.5f + 2.5f * k + r.nextFloat() }
        val full = r.nextFloat(); val bz = when { k > .25f && full < .10f + .12f * k -> 1.1f + r.nextFloat(); full < .40f -> 3f + 2f * r.nextFloat(); full < .85f -> 5f + 2.2f * r.nextFloat(); else -> 8f + 1.8f * r.nextFloat() }
        val want = -.12f + .55f * r.nextFloat() * (1f - .35f * k) + if (r.nextFloat() < .3f) .1f else 0f
        val side = if (r.nextBoolean()) 1f else -1f
        return aimed(style, pace, .34f, want, bz, if (style == 2) side * (1.2f + 2.4f * k) else 0f, if (style == 3) side * (.9f + 1.3f * k) else 0f)
    }

    /** A ball from your team's bowler while the computer bats. [bx], [bz] is the spot, [curl] -1 or 1 the way it bends, [care] 0..1 how well it comes out. */
    fun ownBall(s: CricketState, style: Int, bx: Float, bz: Float, curl: Float, care: Float): Delivery {
        val r = rng(s, 23); val off = (1f - care)
        val pace = when (style) { 0 -> 21f; 1 -> 14.5f; 2 -> 18.5f; else -> 14f } * (.86f + .14f * care)
        val z = (bz + (r.nextFloat() - .35f) * 3.2f * off).coerceIn(.9f, 11f); val x = bx + (r.nextFloat() - .5f) * .9f * off
        return Delivery(style, pace, .34f, x, z, if (style == 2) curl * 2.6f * (.35f + .65f * care) else 0f, if (style == 3) curl * 1.9f * (.35f + .65f * care) else 0f)
    }

    /** One ball of the computer's innings, played for you: your team's bowler picks a ball, the computer's batter answers it. The same each time for the same moment. */
    fun autoBall(s: CricketState, sharp: Float = teamSharp(s)): CricketState {
        val r = rng(s, 37); val style = r.nextInt(4); val bz = if (r.nextInt(3) > 0) 1.3f + r.nextFloat() * 1.4f else 4.5f + r.nextFloat() * 3f
        val d = ownBall(s, style, -.05f + r.nextFloat() * .25f, bz, if (r.nextBoolean()) 1f else -1f, .7f + .3f * r.nextFloat())
        val c = answer(s, d, sharp); val hit = strike(s, d, c.swipe, c.dir, c.lofted, .3f, c.force); val t = remember(s, d)
        if (hit.speed == null) return add(t, if (bowled(d)) OUT else 0)
        val p = play(s, hit); return add(t, if (p.ending == Ending.CAUGHT) OUT else if (p.chance > .62f) (if (p.extraWorks) p.runs + 1 else OUT - p.runs) else p.runs)
    }
    /** The rest of the computer's innings at once, for the Skip button. */
    fun finishInnings(s: CricketState): CricketState { var x = s; while (x.bowling && !inningsOver(x)) x = autoBall(x); return x }

    // ==================== BATTING ====================

    /** How far off the swing may be for perfect, good and any contact, in seconds. */
    fun windows(k: Float) = Triple(.048f - .016f * k, .100f - .032f * k, .165f - .050f * k)

    /**
     * The bat comes down [swipe] seconds after the ball left the hand, aimed at [dir] (0 straight back over the bowler, right is positive, in radians).
     * Too early drags the ball to the left, too late lets it run off to the right.
     */
    fun strike(s: CricketState, d: Delivery, swipe: Float, dir: Float, lofted: Boolean, k: Float = bowlerSkill(s), force: Float = 1f): Strike {
        val r = rng(s, 37); val meet = d.timeAt(MEET); val hit = swipe + SWING; val off = hit - meet; val (best, good, any) = windows(k); val a = abs(off)
        val from = d.at(hit)
        if (a > any || from.z < -.1f) return Strike(if (off < 0) Timing.MISS_EARLY else Timing.MISS_LATE, 0f, from, null, hit)
        val timing = if (a <= best) Timing.PERFECT else if (a <= good) Timing.GOOD else if (off < 0) Timing.EARLY else Timing.LATE
        var clean = if (a <= best) 1f else if (a <= good) 1f - .35f * (a - best) / (good - best) else .55f - .50f * (a - good) / (any - good)
        val deg = dir * 180f / PI.toFloat()
        // A ball wide on one side is hard to send to the other.
        if (deg < -30f && from.x > .34f || deg > 40f && from.x < -.16f) clean *= .86f
        if (lofted && d.bz < 2.1f) clean *= .80f
        val spray = (1f - clean) * 42f * (if (off < 0) -1f else 1f) + (r.nextFloat() - .5f) * (6f + 16f * (1f - clean))
        val to = (deg + spray) * PI.toFloat() / 180f; val behind = abs(deg) > 125f
        // [force] is how hard the bat is swung (a quick, firm swipe is 1). Timed well and swung hard, the ball goes a long way.
        val push = .60f + .40f * force.coerceIn(0f, 1f)
        val power = (if (lofted) 17f + 17.5f * clean * clean else 11f + 19f * clean) * push * (if (behind) .80f else 1f) * (.96f + .08f * r.nextFloat())
        val up = if (lofted) (if (clean > .8f) 33f + 7f * r.nextFloat() else 36f + 34f * (1f - clean) + 8f * r.nextFloat())
        else if (clean > .62f) 1f + 6f * r.nextFloat() else if (r.nextFloat() < .34f) 14f + 24f * r.nextFloat() else 2f + 6f * r.nextFloat()
        val e = up * PI.toFloat() / 180f
        return Strike(timing, clean, from, V3(sin(to) * cos(e) * power, sin(e) * power, cos(to) * cos(e) * power), hit)
    }

    /** Whether leaving or missing the ball ends the innings of this batter. */
    fun bowled(d: Delivery) = d.hitsStumps

    // ==================== IN THE FIELD ====================

    private fun spot(deg: Float, far: Float): V3 { val a = deg * PI.toFloat() / 180f; return V3(sin(a) * far, 0f, cos(a) * far) }
    private class Place(val name: String, val deg: Float, val far: Float)
    private val Slip = Place("Slip", 158f, 9f); private val Point = Place("Point", 88f, 25f); private val Cover = Place("Cover", 52f, 27f); private val MidOff = Place("Mid off", 20f, 29f); private val MidOn = Place("Mid on", -20f, 29f)
    private val MidWicket = Place("Midwicket", -56f, 26f); private val SquareLeg = Place("Square leg", -94f, 24f); private val FineLeg = Place("Fine leg", -146f, 46f); private val Third = Place("Third man", 146f, 46f)
    private val LongOff = Place("Long off", 16f, 68f); private val LongOn = Place("Long on", -16f, 68f); private val DeepMid = Place("Deep midwicket", -52f, 62f); private val DeepCover = Place("Deep cover", 55f, 61f); private val DeepSquare = Place("Deep square", -92f, 56f)
    private val Fields = listOf(
        listOf(Slip, Point, Cover, MidOff, MidOn, MidWicket, SquareLeg, FineLeg, Third),
        listOf(Point, Cover, MidOff, MidOn, MidWicket, SquareLeg, FineLeg, Third, DeepMid),
        listOf(Point, Cover, MidOff, MidWicket, SquareLeg, LongOn, DeepCover, FineLeg, Third),
        listOf(Point, Cover, MidOn, MidWicket, LongOff, DeepMid, DeepCover, FineLeg, DeepSquare),
        listOf(Point, Cover, MidWicket, LongOff, LongOn, DeepMid, DeepCover, DeepSquare, Third)
    )
    /** Where the fielders stand for this over: 0 is the bowler after his throw, 1 the keeper, then nine others. */
    private fun field(s: CricketState): Pair<List<Place>, Random> {
        val over = s.balls / 6; val r = Random(s.seed * 31 + over * 977); val k = if (s.bowling) .5f else bowlerSkill(s)
        return Fields[(k * 3.4f + r.nextFloat() * 1.5f).toInt().coerceIn(0, 4)] to r
    }
    fun fielders(s: CricketState): List<V3> {
        val (set, r) = field(s)
        return listOf(V3(.7f, 0f, 15.4f), V3(.35f, 0f, -8.5f)) + set.map { spot(it.deg + (r.nextFloat() - .5f) * 14f, it.far * (.95f + .08f * r.nextFloat())) }
    }
    /** The names of the places in [fielders], in the same order. */
    fun fieldNames(s: CricketState): List<String> = listOf("Bowler", "Keeper") + field(s).first.map { it.name }

    private fun fly(from: V3, speed: V3): List<V3> {
        val out = ArrayList<V3>(); var b = Flying(from, speed); out += from; var n = 0; var rolling = false
        while (n++ < 30 * 11) {
            repeat(2) {
                val dt = STEP / 2
                if (rolling) { val v = b.speed.flat; val keep = ((v - 3.4f * dt) / v.coerceAtLeast(.01f)).coerceAtLeast(0f); val sp = V3(b.speed.x * keep, 0f, b.speed.z * keep); b = Flying(b.at + sp * dt, sp) }
                else { b = b.fly(dt, drag = .0052f); if (b.at.y < BALL) { if (b.speed.y > -1.2f) { rolling = true; b = Flying(b.at.copy(y = BALL), b.speed.copy(y = 0f)) } else b = b.bounce(BALL, .46f, .78f) } }
            }
            out += b.at
            // Past the rope it lands among the people (or stops at the boards) instead of hanging in the air.
            val r = hypot(b.at.x, b.at.z - MIDDLE); if (r > ROPE + 8f && b.at.y < 2.2f || r > ROPE + 46f || b.speed.length < .1f) break
        }
        return out
    }

    /** The whole rest of the ball. [k] is how well the fielding side moves and catches. */
    fun play(s: CricketState, hit: Strike, men: List<V3> = fielders(s), k: Float = if (s.bowling) .55f else bowlerSkill(s)): Play {
        val r = rng(s, 53); val path = fly(hit.from, hit.speed!!); val quick = 5.6f + 1.2f * k; val hands = .66f + .26f * k
        var rope = path.indexOfFirst { hypot(it.x, it.z - MIDDLE) >= ROPE }; if (rope < 0) rope = Int.MAX_VALUE
        val ground = path.indexOfFirst { it.y <= BALL + .002f }.let { if (it < 0) Int.MAX_VALUE else it }
        var who = -1; var met = Int.MAX_VALUE
        for ((i, m) in men.withIndex()) {
            val think = if (i == 1) .10f else .32f - .08f * k
            for (n in 2 until minOf(path.size, met, rope)) {
                val b = path[n]; val t = n * STEP; if (b.y > 2.35f) continue
                val far = hypot(b.x - m.x, b.z - m.z); if (far <= .75f + quick * (t - think).coerceAtLeast(0f)) { met = n; who = i; break }
            }
        }
        if (who < 0 && rope == Int.MAX_VALUE) { met = path.lastIndex; who = men.indices.minBy { hypot(path.last().x - men[it].x, path.last().z - men[it].z) } }
        if (rope < met) { val six = rope <= ground; return Play(path, if (six) Ending.SIX else Ending.FOUR, men.indices.drop(2).minBy { hypot(path[rope].x - men[it].x, path[rope].z - men[it].z) }, rope * STEP, rope * STEP + .5f, if (six) 6 else 4, 0f, false, true) }
        var metAt = met * STEP; val at = path[met]; var ending = Ending.FIELDED
        if (met < ground) {
            val ran = hypot(at.x - men[who].x, at.z - men[who].z); val hard = (if (metAt < .55f) .30f else 0f) + (ran / 14f).coerceAtMost(.30f)
            if (r.nextFloat() < hands - hard + .20f) return Play(path.take(met + 1), Ending.CAUGHT, who, metAt, metAt, 0, 0f, false, true)
            ending = Ending.DROPPED; metAt += 1.1f
        }
        if (metAt > 8f) metAt = 8f
        val toBowler = at.z > PITCH / 2; val home = if (toBowler) PITCH else 0f; val back = metAt + .62f + hypot(at.x, at.z - home) / 26f
        val safe = ((back - .75f) / RUN).toInt().coerceIn(0, 3); val need = .35f + RUN * (safe + 1); val short = need - back
        val chance = if (safe >= 3) 0f else (1f - (short + .15f) / 1.05f).coerceIn(0f, .96f)
        return Play(path.take(met + 1), ending, who, metAt, back, safe, if (chance < .10f) 0f else chance, r.nextFloat() < chance, toBowler)
    }

    // ==================== THE COMPUTER BATS ====================

    class Choice(val swipe: Float, val dir: Float, val lofted: Boolean, val force: Float = .72f)

    /** What the other side's batter does with your ball. Full, well placed and unexpected balls are hard; the same ball again is easy. */
    fun answer(s: CricketState, d: Delivery, sharp: Float = teamSharp(s)): Choice {
        val r = rng(s, 71); val k = teamSkill(s.level)
        var miss = .056f - .026f * k
        if (d.bz < 2.2f) miss += .045f else if (d.bz in 4.6f..7.2f) miss += .022f else if (d.bz in 2.2f..4f) miss -= .016f else if (d.bz > 8.6f) miss -= .008f
        miss += abs(d.swing) * .007f + abs(d.turn) * .011f
        if (s.lastPace > 0f) { miss += (abs(d.pace - s.lastPace) * .0042f).coerceAtMost(.030f); if (abs(d.bz - s.lastSpot) < .7f && abs(d.bx - s.lastLine) < .25f && abs(d.pace - s.lastPace) < 1.2f) miss -= .030f }
        val x = d.at(d.timeAt(MEET)).x; if (x > .62f || x < -.45f) miss += .02f
        miss = miss.coerceAtLeast(.022f) * (1f - sharp)
        val bell = (r.nextFloat() + r.nextFloat() + r.nextFloat() + r.nextFloat() - 2f) * 1.75f
        val rate = s.needed / s.ballsLeft.coerceAtLeast(1).toFloat(); val lofted = d.bz > 2.1f && r.nextFloat() < (.12f + .17f * rate).coerceIn(.1f, .72f)
        // He looks for a gap: a few ideas, the best one is played.
        val men = fielders(s); var best = 0f; var top = -9f
        repeat(2 + (4 * k).toInt()) { val a = ((if (x > .15f) 35f else -25f) + (r.nextFloat() - .5f) * 170f) * PI.toFloat() / 180f; val gap = men.drop(2).minOf { m -> abs(turn(atan2(m.x, m.z) - a)) }; val v = gap + r.nextFloat() * .15f; if (v > top) { top = v; best = a } }
        // In a match he also hits harder as your level grows, so a big total is not safe for ever.
        val push = .10f * skill(s.level)
        return Choice(d.timeAt(MEET) - SWING + bell * miss, best, lofted, (if (lofted) .78f else .70f) + push)
    }
    private fun turn(a: Float): Float { var x = a; while (x > PI) x -= 2 * PI.toFloat(); while (x < -PI) x += 2 * PI.toFloat(); return x }
    fun remember(s: CricketState, d: Delivery) = s.copy(lastSpot = d.bz, lastLine = d.bx, lastPace = d.pace)
    fun distance(p: V3) = sqrt(p.x * p.x + p.z * p.z)
}
