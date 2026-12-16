package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fish Reef: schools of fish drift across a calm reef. Tap to cast the net: it sinks and opens, and every fish inside it
 * when it closes is caught for coins. Fish shy away from a net as it opens, so a cast aimed a little ahead of a school
 * catches the most. Now and then a golden fish darts by.
 * The field is [w] wide (10) and [h] high, y grows downward.
 * Levels: catch a number of coins, or of one kind of fish. There is no limit on casts, only a short pull-up between
 * them, so a level always ends well; fewer casts earn more stars. Endless: a reef that never empties; coins are the score.
 */
@Serializable data class ReefState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    val coins: Int = 0, val casts: Int = 0, val caught: List<Int> = List(ReefKind.entries.size) { 0 }, val golden: Int = 0
) { val isUsable get() = level >= 1 && coins >= 0 && casts >= 0 && caught.size == ReefKind.entries.size && caught.all { it >= 0 } }

enum class ReefKind(val r: Float, val coins: Int, val speed: Float, val school: IntRange) {
    SARDINE(.34f, 1, 1.9f, 7..12), CLOWN(.5f, 3, 1.3f, 3..5), TANG(.55f, 4, 1.5f, 3..6), PUFFER(.62f, 6, .7f, 1..2), RAY(1.15f, 10, .6f, 1..1), GOLD(.55f, 30, 2.6f, 1..1)
}
enum class ReefEvent { CAST, SPLASH, CATCH, GOLD, EMPTY, WON }
class ReefFish(val kind: ReefKind, var x: Float, var y: Float, val dir: Int, val school: Int, val ox: Float, val oy: Float, val phase: Float) {
    var px = x; var py = y; var vx = 0f; var vy = 0f; var caught = -1f; var cx = 0f; var cy = 0f; var flee = 0f; var age = 0f
}
class ReefNet(val x: Float, val y: Float) { var t = 0f; val fish = ArrayList<ReefFish>(); var shut = false }
class ReefHappening(val event: ReefEvent, val x: Float = 0f, val y: Float = 0f, val count: Int = 0, val coins: Int = 0, val kind: ReefKind? = null)

object Reef {
    const val W = 10f; const val NET = 2.0f; const val OPEN = .45f; const val PULL = .55f; const val HZ = 120
    /** Level goal: (coins needed, kind needed or null, how many of that kind). */
    fun goal(level: Int): Triple<Int, ReefKind?, Int> = when {
        level % 4 == 0 -> Triple(0, listOf(ReefKind.CLOWN, ReefKind.TANG, ReefKind.PUFFER, ReefKind.RAY)[(level / 4) % 4], when ((level / 4) % 4) { 0 -> 6 + level / 8; 1 -> 6 + level / 8; 2 -> 3 + level / 12; else -> 2 + level / 16 }.coerceAtMost(20))
        else -> Triple(min(400, 30 + level * 10), null, 0)
    }
    fun progress(s: ReefState): Int { val g = goal(s.level); return if (g.second != null) s.caught[g.second!!.ordinal] else s.coins }
    fun need(level: Int): Int { val g = goal(level); return if (g.second != null) g.third else g.first }
    /** Casts a calm, careful player needs. */
    fun par(level: Int): Int { val g = goal(level); return if (g.second != null) 4 + g.third * (if (g.second == ReefKind.RAY) 3 else if (g.second == ReefKind.PUFFER) 2 else 1) / 2 else 3 + g.first / 10 }
    fun stars(s: ReefState): Int { val p = par(s.level); return if (s.casts <= p) 3 else if (s.casts <= p * 3 / 2 + 1) 2 else 1 }
    fun new(level: Int, endless: Boolean, seed: Int) = ReefState(level, endless, if (endless) seed else level * 613 + 7)
}

class ReefRun(val start: ReefState) {
    var w = Reef.W; var h = 16f
    val fish = ArrayList<ReefFish>(); val events = ArrayList<ReefHappening>()
    var net: ReefNet? = null; private set
    var coins = start.coins; private set
    var casts = start.casts; private set
    val caught = start.caught.toIntArray()
    var golden = start.golden; private set
    var done = false; private set
    var time = 0f; private set
    private val rng = Random(start.seed * 31L + start.casts * 7 + start.coins)
    private var schools = 0; private var nextSchool = 0f; private var nextGold = 18f + rng.nextFloat() * 10f
    private val goal = Reef.goal(start.level)
    val progress get() = if (goal.second != null) caught[goal.second!!.ordinal] else coins
    val need = Reef.need(start.level)
    val ready get() = net == null && !done

    init { repeat(7) { spawn(true) } }

    /** Kinds that come by; the goal's kind comes often so a kind goal is never a long wait. */
    private fun pick(): ReefKind { val want = goal.second
        if (want != null && rng.nextFloat() < .35f) return want
        val r = rng.nextFloat(); return when { r < .38f -> ReefKind.SARDINE; r < .58f -> ReefKind.CLOWN; r < .78f -> ReefKind.TANG; r < .92f -> ReefKind.PUFFER; else -> ReefKind.RAY } }

    private fun spawn(anywhere: Boolean, kind: ReefKind = pick()) {
        val dir = if (rng.nextBoolean()) 1 else -1; val n = kind.school.first + rng.nextInt(kind.school.last - kind.school.first + 1); val id = schools++
        val top = 1.6f; val bottom = h - 2.2f; val y = if (kind == ReefKind.RAY) bottom - rng.nextFloat() * (bottom - top) * .3f else top + rng.nextFloat() * (bottom - top)
        val x = if (anywhere) rng.nextFloat() * w else if (dir > 0) -1.5f else w + 1.5f
        for (i in 0 until n) { val ox = if (i == 0) 0f else -dir * (.5f + (i % 4) * .55f + rng.nextFloat() * .3f) * (kind.r * 2.4f); val oy = if (i == 0) 0f else ((i % 3) - 1) * kind.r * 2.3f + (rng.nextFloat() - .5f) * kind.r
            fish += ReefFish(kind, x + ox, y + oy, dir, id, ox, oy, rng.nextFloat() * 6.283f) }
    }

    /** Casts the net at a point; false if the last net is still coming up. */
    fun cast(x: Float, y: Float): Boolean {
        if (!ready) return false
        net = ReefNet(x.coerceIn(.3f, w - .3f), y.coerceIn(.8f, h - .5f)); casts++; events += ReefHappening(ReefEvent.CAST, x, y); events += ReefHappening(ReefEvent.SPLASH, x, y); return true
    }

    fun step(dt: Float) {
        time += dt
        for (f in fish) { f.px = f.x; f.py = f.y }
        val n = net
        if (n != null) {
            n.t += dt
            if (!n.shut && n.t >= Reef.OPEN) { n.shut = true; var got = 0; var value = 0
                for (f in fish) if (f.caught < 0f && hypot(f.x - n.x, f.y - n.y) < Reef.NET + f.kind.r * .3f) { f.caught = 0f; f.cx = f.x - n.x; f.cy = f.y - n.y; n.fish += f; got++; value += f.kind.coins; caught[f.kind.ordinal]++
                    if (f.kind == ReefKind.GOLD) { golden++; events += ReefHappening(ReefEvent.GOLD, f.x, f.y, coins = f.kind.coins) } }
                coins += value
                events += if (got > 0) ReefHappening(ReefEvent.CATCH, n.x, n.y, got, value) else ReefHappening(ReefEvent.EMPTY, n.x, n.y)
                if (!start.endless && progress >= need) { done = true; events += ReefHappening(ReefEvent.WON, n.x, n.y) }
            }
            if (n.t >= Reef.OPEN + Reef.PULL) { fish.removeAll { it.caught >= 0f }; net = null }
        }
        // Schools swim on, wobbling; each fish shies away from an opening net.
        for (f in fish) { f.age += dt
            if (f.caught >= 0f) { val nn = net; if (nn != null) { val k = ((nn.t - Reef.OPEN) / Reef.PULL).coerceIn(0f, 1f); f.x = nn.x + f.cx * (1f - .6f * k); f.y = nn.y + f.cy * (1f - .6f * k) - k * k * 3f }; continue }
            var vx = f.dir * f.kind.speed; var vy = sin(time * 1.3f + f.phase) * .25f + sin(time * .37f + f.school) * .2f
            if (n != null && !n.shut) { val dx = f.x - n.x; val dy = f.y - n.y; val d = hypot(dx, dy); if (d < Reef.NET * 2.2f && d > .01f) { val push = (1f - d / (Reef.NET * 2.2f)) * 3.2f * (if (f.kind == ReefKind.GOLD) 1.2f else 1f); vx += dx / d * push; vy += dy / d * push; f.flee = 1f } }
            f.flee = max(0f, f.flee - dt * 2f)
            f.vx += (vx - f.vx) * min(1f, dt * 4f); f.vy += (vy - f.vy) * min(1f, dt * 4f)
            f.x += f.vx * dt; f.y = (f.y + f.vy * dt).coerceIn(1.2f, h - 1.2f) }
        fish.removeAll { it.caught < 0f && ((it.dir > 0 && it.x > w + 3f) || (it.dir < 0 && it.x < -3f)) }
        // New schools keep the reef busy; a golden fish now and then.
        nextSchool -= dt
        val living = fish.count { it.caught < 0f }
        if (living < 14 || (nextSchool <= 0f && living < 40)) { spawn(false); nextSchool = 1.0f + rng.nextFloat() * 1.2f }
        nextGold -= dt; if (nextGold <= 0f) { spawn(false, ReefKind.GOLD); nextGold = 22f + rng.nextFloat() * 16f }
    }

    fun toState() = start.copy(coins = coins, casts = casts, caught = caught.toList(), golden = golden)
}
