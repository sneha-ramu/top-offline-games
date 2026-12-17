package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * Castle Siege. Two castles of blocks stand on hills, seen from the side; each side has a cannon in front of its walls
 * and a crown on its keep. Sides take turns: set the angle and power and fire. Wind pushes the ball. A ball bursts on
 * whatever it hits: blocks lose strength and break, the ground caves in, and anything left hanging falls (and cracks if
 * it falls far). Knock the other crown down or break it to win. Any shot may be fired, even a silly one.
 */

/** One block. [x] is the left edge (whole numbers), [y] the bottom; [hp] 2 for stone, 1 for wood; kind 2 is the crown. */
@Serializable
data class SiegeBlock(val side: Int, val x: Float, val y: Float, val hp: Int, val kind: Int)

enum class SiegeShot(val blast: Float, val power: Int, val crater: Float) { STONE(1.25f, 2, .8f), BOMB(2.2f, 3, 1.5f), SPLIT(1f, 2, .6f) }

@Serializable
data class SiegeState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false,
    val ground: List<Float> = emptyList(), val blocks: List<SiegeBlock> = emptyList(),
    /** Whose turn: 0 the left castle, 1 the right. */
    val turn: Int = 0, val wind: Float = 0f,
    /** Bombs and split shots left: left side then right side. */
    val bombs: List<Int> = listOf(2, 2), val splits: List<Int> = listOf(2, 2),
    /** Each side's last aim, so a cannon stays where it was left: angle in degrees and power 0..1. */
    val angle: List<Float> = listOf(45f, 45f), val power: List<Float> = listOf(.6f, .6f),
    val crownHome: List<Float> = listOf(0f, 0f), val shots: Int = 0,
    /** -1 still fighting, else the side that won. */
    val winner: Int = -1, val won: Int = 0, val lost: Int = 0, val seed: Int = 1
)

enum class SiegeEvent { FIRE, BURST, CRACK, THUD, SPLIT, CROWN, SPLASH }

object Siege {
    const val W = 30f
    const val STEP = .5f
    const val G = 9.8f
    const val TOP = 21f
    const val DT = 1f / 120f
    /** After this many shots in all the side with more castle left wins, so no battle can last for ever. */
    const val MOST = 60
    val columns = (W / STEP).toInt() + 1
    fun skill(level: Int) = .85f * (1f - exp(-(level - 1) / 14f))

    /** Where each side's cannon stands, and the middle of each castle. */
    fun cannonX(side: Int) = if (side == 0) 8f else W - 8f
    fun castleLeft(side: Int, width: Int) = if (side == 0) 1f else W - 1f - width

    /** The castle's shape, column by column, as heights; the keep with its crown is the tallest. Later levels build taller, thicker walls. */
    private fun plan(level: Int, rng: Random): List<Int> {
        val l = (level - 1) % 12
        // Back to front: the keep with the crown stands second from the back, the tall front wall shields it from low shots.
        val shapes = listOf(
            listOf(2, 4, 2, 2, 3, 1), listOf(3, 4, 2, 3, 4, 2), listOf(3, 5, 3, 3, 5, 2), listOf(3, 5, 3, 4, 6, 3),
            listOf(4, 5, 3, 4, 6, 4), listOf(4, 6, 4, 4, 7, 4), listOf(4, 6, 4, 5, 7, 5), listOf(5, 6, 4, 5, 8, 5),
            listOf(5, 7, 5, 5, 8, 6), listOf(5, 7, 5, 6, 9, 6), listOf(6, 7, 5, 6, 9, 7), listOf(6, 8, 6, 6, 10, 7))
        return shapes[l].mapIndexed { i, h -> (h + if (level > 12 && i != 1 && rng.nextFloat() < .3f) 1 else 0).coerceAtMost(10) }
    }

    fun start(level: Int, endless: Boolean, two: Boolean, seed: Int, won: Int = 0, lost: Int = 0): SiegeState {
        val rng = Random(seed); val k = min(1f, (level - 1) / 14f)
        // Hills: each castle on a flat top, a valley between and sometimes a hump in the middle.
        val hump = if (level >= 3) 1.5f + rng.nextFloat() * (2f + 3f * k) else rng.nextFloat() * 1.2f
        val baseL = 5f + rng.nextFloat() * 1.5f; val baseR = 5f + rng.nextFloat() * 1.5f
        val ground = List(columns) { i ->
            val x = i * STEP
            val left = if (x < 9.2f) baseL else baseL - glideTo(x, 9.2f, 12f) * (baseL - 2.2f)
            val right = if (x > W - 9.2f) baseR else baseR - glideTo(W - x, 9.2f, 12f) * (baseR - 2.2f)
            val mid = hump * exp(-((x - W / 2) / 2.4f).let { it * it })
            val wave = .25f * sin(x * .9f + seed) + .15f * sin(x * 2.3f + seed * 3)
            if (x < 9.2f) left else if (x > W - 9.2f) right else max(2f, min(left, right) + mid + wave)
        }
        val heights = plan(level, rng); val blocks = ArrayList<SiegeBlock>(); val crowns = MutableList(2) { 0f }
        for (side in 0..1) {
            // The left castle's front faces right; the right castle is the mirror image.
            val cols = if (side == 0) heights else heights.reversed(); val left = castleLeft(side, cols.size)
            for ((c, h) in cols.withIndex()) {
                val x = left + c; val g = groundAt(ground, x + .5f)
                for (r in 0 until h) blocks += SiegeBlock(side, x, g + r, if (r < (h + 1) / 2 || h <= 2) 2 else 1, if (r < (h + 1) / 2 || h <= 2) 0 else 1)
            }
            val keep = if (side == 0) 1 else cols.size - 2
            val cx = left + keep; val top = groundAt(ground, cx + .5f) + cols[keep]
            blocks += SiegeBlock(side, cx, top, 2, 2); crowns[side] = top
        }
        return SiegeState(level, endless, two, ground, blocks, 0, wind(level, rng), crownHome = crowns, won = won, lost = lost, seed = seed)
    }

    private fun glideTo(x: Float, a: Float, b: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    fun wind(level: Int, rng: Random): Float { val most = .6f + 2.6f * min(1f, (level - 1) / 12f); return ((rng.nextFloat() * 2 - 1) * most * 10).toInt() / 10f }

    fun groundAt(ground: List<Float>, x: Float): Float { val f = (x / STEP).coerceIn(0f, (ground.size - 1).toFloat()); val i = f.toInt().coerceAtMost(ground.size - 2); val k = f - i; return ground[i] * (1 - k) + ground[i + 1] * k }
    fun groundAt(ground: FloatArray, x: Float): Float { val f = (x / STEP).coerceIn(0f, (ground.size - 1).toFloat()); val i = f.toInt().coerceAtMost(ground.size - 2); val k = f - i; return ground[i] * (1 - k) + ground[i + 1] * k }

    /** The mouth of a side's cannon for an aim. */
    fun muzzle(s: SiegeState, side: Int, angle: Float): Pair<Float, Float> { val x = cannonX(side); val a = angle * PI.toFloat() / 180f; val d = if (side == 0) 1f else -1f; return x + cos(a) * .9f * d to groundAt(s.ground, x) + .55f + sin(a) * .9f }
    fun speed(power: Float) = 4f + 12f * power.coerceIn(0f, 1f)

    fun castleLeftOf(s: SiegeState, side: Int) = s.blocks.count { it.side == side && it.kind != 2 }
    fun crown(s: SiegeState, side: Int) = s.blocks.firstOrNull { it.side == side && it.kind == 2 }
    fun stars(s: SiegeState, start: Int): Int { val shots = (s.shots + 1) / 2; return if (shots <= 3) 3 else if (shots <= 6) 2 else 1 }
    fun next(s: SiegeState, seed: Int) = start(s.level, s.endless, s.two, seed, s.won + if (s.winner == 0) 1 else 0, s.lost + if (s.winner == 1) 1 else 0)
}

class SiegeBall(var x: Float, var y: Float, var vx: Float, var vy: Float, val kind: SiegeShot, val side: Int, var child: Boolean = false) { var age = 0f; var done = false }
class SiegeBrick(val side: Int, val x: Float, var y: Float, var hp: Int, val kind: Int) { var vy = 0f; var from = y; var hit = 0f; var tilt = 0f }

/** A battle in motion: balls flying and blocks falling. Built from a [SiegeState] between turns and turned back into one. */
class SiegeWorld(val start: SiegeState) {
    val ground = start.ground.toFloatArray()
    val bricks = start.blocks.map { SiegeBrick(it.side, it.x, it.y, it.hp, it.kind) }.toMutableList()
    val balls = ArrayList<SiegeBall>(); var wind = start.wind; var time = 0f
    /** Where the most recent burst was, for the picture. */
    val bursts = ArrayList<Triple<Float, Float, Float>>()
    val busy get() = balls.isNotEmpty() || bricks.any { it.vy != 0f }
    init { loosen() }

    fun fire(side: Int, angle: Float, power: Float, kind: SiegeShot, on: (SiegeEvent, Float, Float, Float) -> Unit = { _, _, _, _ -> }) {
        val (mx, my) = Siege.muzzle(start, side, angle); val a = angle * PI.toFloat() / 180f; val v = Siege.speed(power); val d = if (side == 0) 1f else -1f
        balls += SiegeBall(mx, my, cos(a) * v * d, sin(a) * v, kind, side); on(SiegeEvent.FIRE, mx, my, power)
    }

    fun step(dt: Float, on: (SiegeEvent, Float, Float, Float) -> Unit = { _, _, _, _ -> }) {
        time += dt
        for (b in balls.toList()) {
            b.age += dt; b.vx += wind * dt; b.vy -= Siege.G * dt; b.x += b.vx * dt; b.y += b.vy * dt
            // A split shot breaks in three as it starts to fall.
            if (b.kind == SiegeShot.SPLIT && !b.child && b.vy < 0f) { b.done = true; balls.remove(b); on(SiegeEvent.SPLIT, b.x, b.y, 0f)
                for (k in -1..1) balls += SiegeBall(b.x, b.y, b.vx * (1f + k * .22f), b.vy + k * .6f, b.kind, b.side, true); continue }
            val hitBrick = bricks.firstOrNull { b.x >= it.x - .12f && b.x <= it.x + 1.12f && b.y >= it.y - .12f && b.y <= it.y + 1.12f }
            val g = Siege.groundAt(ground, b.x)
            if (hitBrick != null || b.y <= g) { balls.remove(b); burst(b.x, max(b.y, if (hitBrick == null) g else b.y), b.kind, on); continue }
            if (b.x < -6f || b.x > Siege.W + 6f || b.y < -4f || b.age > 12f) { balls.remove(b); on(SiegeEvent.SPLASH, b.x, b.y, 0f) }
        }
        fall(dt, on)
    }

    private fun burst(x: Float, y: Float, kind: SiegeShot, on: (SiegeEvent, Float, Float, Float) -> Unit) {
        bursts += Triple(x, y, kind.blast); on(SiegeEvent.BURST, x, y, kind.blast)
        for (br in bricks.toList()) {
            val d = hypot(br.x + .5f - x, br.y + .5f - y); if (d > kind.blast + .35f) continue
            // The crown is small: only a burst right on it breaks it; otherwise it has to be brought down.
            if (br.kind == 2 && d > 1.05f) continue
            // A direct hit cracks the crown; it takes a second one (or the tower brought down) to topple it.
            val hurt = if (br.kind == 2) 1 else if (d < kind.blast * .55f) kind.power else 1
            br.hp -= hurt; br.hit = 1f
            if (br.hp <= 0) { bricks.remove(br); on(if (br.kind == 2) SiegeEvent.CROWN else SiegeEvent.CRACK, br.x + .5f, br.y + .5f, br.kind.toFloat()) }
        }
        // The ground caves in under the burst.
        val r = kind.crater; val i0 = ((x - r) / Siege.STEP).toInt() - 1; val i1 = ((x + r) / Siege.STEP).toInt() + 1
        for (i in max(0, i0)..min(ground.size - 1, i1)) { val gx = i * Siege.STEP; val dx = abs(gx - x); if (dx > r) continue
            val dip = y + 0f - kotlin.math.sqrt(r * r - dx * dx); if (ground[i] > dip) ground[i] = max(.8f, dip) }
        loosen()
    }

    /** Anything with nothing under it starts to fall. */
    private fun loosen() { for (b in bricks) if (b.vy == 0f && b.y > rest(b) + .01f) { b.vy = -.01f; b.from = b.y } }

    /** The height a block would come to rest at: the ground or the top of the highest block below it in its column. */
    private fun rest(b: SiegeBrick): Float {
        val g = max(Siege.groundAt(ground, b.x + .15f), Siege.groundAt(ground, b.x + .85f))
        var top = g; for (o in bricks) if (o !== b && abs(o.x - b.x) < .5f && o.y < b.y - .01f) top = max(top, o.y + 1f)
        return top
    }

    private fun fall(dt: Float, on: (SiegeEvent, Float, Float, Float) -> Unit) {
        // Lowest first, so a column comes down in order.
        for (b in bricks.sortedBy { it.y }.toList()) {
            if (b.vy == 0f) continue
            b.vy -= Siege.G * 1.4f * dt; b.y += b.vy * dt; b.tilt += dt * 2f
            val r = rest(b)
            if (b.y <= r) { b.y = r; val drop = b.from - r; b.vy = 0f; b.tilt = 0f
                // The crown rides its tower down however far it drops; it only breaks when it lands on the bare ground.
                if (b.kind == 2 && b.y <= Siege.groundAt(ground, b.x + .5f) + .05f) { bricks.remove(b); on(SiegeEvent.CROWN, b.x + .5f, b.y + .5f, 2f) }
                else if (b.kind != 2 && drop > 2.2f) { b.hp -= 1; if (b.hp <= 0) { bricks.remove(b); on(SiegeEvent.CRACK, b.x + .5f, b.y + .5f, b.kind.toFloat()) } else on(SiegeEvent.THUD, b.x + .5f, b.y, drop) }
                else if (drop > .3f) on(SiegeEvent.THUD, b.x + .5f, b.y, drop)
                loosen() }
        }
        for (b in bricks) b.hit = max(0f, b.hit - dt * 3f)
    }

    /** Run until nothing moves; for tests and the computer's thinking. */
    fun settle(on: (SiegeEvent, Float, Float, Float) -> Unit = { _, _, _, _ -> }) { var n = 0; while (busy && n < 4000) { step(Siege.DT, on); n++ } }

    /** The battle after this shot: the next side's turn with new wind, or the winner. */
    fun result(side: Int, angle: Float, power: Float, kind: SiegeShot): SiegeState {
        val s = start; val blocks = bricks.map { SiegeBlock(it.side, it.x, it.y, it.hp, it.kind) }
        val shots = s.shots + 1; val rng = Random(s.seed * 97 + shots)
        val lostCrown = (0..1).map { sd -> blocks.none { it.side == sd && it.kind == 2 } }
        val left = (0..1).map { sd -> blocks.count { it.side == sd && it.kind != 2 } }
        val winner = when {
            lostCrown[1 - side] -> side
            lostCrown[side] -> 1 - side
            shots >= Siege.MOST -> if (left[0] >= left[1]) 0 else 1
            else -> -1
        }
        return s.copy(ground = ground.toList(), blocks = blocks, turn = 1 - side, wind = Siege.wind(s.level, rng),
            bombs = s.bombs.mapIndexed { i, n -> if (i == side && kind == SiegeShot.BOMB) n - 1 else n },
            splits = s.splits.mapIndexed { i, n -> if (i == side && kind == SiegeShot.SPLIT) n - 1 else n },
            angle = s.angle.mapIndexed { i, a -> if (i == side) angle else a }, power = s.power.mapIndexed { i, p -> if (i == side) power else p },
            shots = shots, winner = winner)
    }
}

object SiegeRules {
    /** Fire a shot and let everything settle: the state after. Any angle, power and shot is allowed. */
    fun shoot(s: SiegeState, angle: Float, power: Float, kind: SiegeShot): SiegeState {
        val k = if (kind == SiegeShot.BOMB && s.bombs[s.turn] <= 0 || kind == SiegeShot.SPLIT && s.splits[s.turn] <= 0) SiegeShot.STONE else kind
        val w = SiegeWorld(s); w.fire(s.turn, angle, power, k); w.settle(); return w.result(s.turn, angle, power, k)
    }
    /** The shot that would land nearest the other crown with the wind taken as [wind]: angle, power and how far it misses. */
    fun bestAim(s: SiegeState, side: Int, wind: Float): Triple<Float, Float, Float> {
        val target = Siege.crown(s, 1 - side) ?: s.blocks.filter { it.side == 1 - side }.maxByOrNull { it.y } ?: return Triple(45f, .6f, 99f)
        val tx = target.x + .5f; val ty = target.y + .5f
        var best = Triple(45f, .6f, 1e9f)
        for (ang in listOf(30f, 38f, 45f, 52f, 60f, 68f)) {
            var lo = 0f; var hi = 1f
            repeat(11) { val p = (lo + hi) / 2; val (lx, _) = landing(s, side, ang, p, wind); val short = if (side == 0) lx < tx else lx > tx; if (short) lo = p else hi = p }
            val p = (lo + hi) / 2; val (lx, ly) = landing(s, side, ang, p, wind); val miss = hypot(lx - tx, ly - ty)
            if (miss < best.third) best = Triple(ang, p, miss)
        }
        return best
    }
    /** Where a ball fired now would first hit, with everything still standing. */
    fun landing(s: SiegeState, side: Int, angle: Float, power: Float, wind: Float): Pair<Float, Float> {
        val w = SiegeWorld(s.copy(wind = wind)); w.fire(side, angle, power, SiegeShot.STONE); var n = 0
        while (w.balls.isNotEmpty() && w.bursts.isEmpty() && n < 3000) { w.step(Siege.DT); n++ }
        return w.bursts.firstOrNull()?.let { it.first to it.second } ?: (if (side == 0) 99f else -99f) to 0f
    }
}

/** The computer's gunner: it works out a shot at the crown, reads the wind only as well as it can, and aims less well at low levels. It gets closer as it sees where its shots land. */
class SiegeBot(private val k: Float, seed: Int) {
    private val rng = Random(seed); private var tries = 0; private var fixA = 0f; private var fixP = 0f; private var lastWind = Float.NaN
    fun aim(s: SiegeState): Triple<Float, Float, SiegeShot> {
        val side = s.turn
        // How well it reads the wind: a wiser gunner allows for nearly all of it.
        val felt = s.wind * (.35f + .65f * k)
        val best = SiegeRules.bestAim(s, side, felt)
        // Its hand is not perfect; each try on the same target it does a little better.
        if (!lastWind.isNaN() && abs(lastWind - s.wind) > 1.5f) tries = max(0, tries - 1)
        lastWind = s.wind; val steady = .8f.pow(min(tries, 4)); tries++
        val sa = (1.5f + 11f * (1f - k)) * steady; val sp = (.015f + .1f * (1f - k)) * steady
        val ang = (best.first + gauss() * sa).coerceIn(10f, 85f); val pow = (best.second + gauss() * sp).coerceIn(.05f, 1f)
        val kind = when { s.bombs[side] > 0 && rng.nextFloat() < .2f + .3f * k -> SiegeShot.BOMB; s.splits[side] > 0 && rng.nextFloat() < .15f -> SiegeShot.SPLIT; else -> SiegeShot.STONE }
        return Triple(ang, pow, kind)
    }
    private fun gauss(): Float { var t = 0f; repeat(4) { t += rng.nextFloat() }; return (t - 2f) * 1.7f }
    companion object { fun mix(level: Int, header: Int) = (Siege.skill(level) + (header - 1) * .12f).coerceIn(0f, 1f) }
}
