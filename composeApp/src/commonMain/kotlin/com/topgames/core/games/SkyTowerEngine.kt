package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sky Tower: a floor hangs from a crane and swings from side to side; a tap lets it drop onto the tower. What hangs over
 * the edge is cut off and falls away, so the next floor is as wide as the part that landed. A drop within a hair's
 * breadth snaps on perfectly and glows; three perfect drops in a row make the floor grow back a little.
 * The field is 10 wide, floors are [FLOOR] high, height y grows UP from the ground.
 * Levels: reach a number of floors. A drop that misses the tower only costs a star and the next floor comes, so a level
 * can always be finished. Endless: build until a floor misses; the number of floors is the score.
 */
@Serializable data class TowerState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1,
    /** Left and right edge of every floor, from the ground up. */
    val floors: List<Float> = emptyList(),
    val misses: Int = 0, val perfects: Int = 0, val streak: Int = 0, val points: Int = 0
) { val isUsable get() = level >= 1 && floors.size % 2 == 0 && floors.size >= 2 && misses >= 0 && points >= 0 && floors.chunked(2).all { it[1] - it[0] > .05f } }

enum class TowerEvent { DROP, LAND, PERFECT, GROW, CUT, MISS, WON, OVER }
class TowerChip(var x: Float, var y: Float, val w: Float, val hue: Float, var vx: Float, var vy: Float, var spin: Float) { var angle = 0f; var age = 0f; var px = x; var py = y; var pa = 0f }
class TowerHappening(val event: TowerEvent, val x: Float = 0f, val y: Float = 0f, val w: Float = 0f, val count: Int = 0)

object Tower {
    const val W = 10f; const val FLOOR = .9f; const val START = 4.2f; const val PERFECT = .16f; const val HZ = 120; const val HANG = 2.6f; const val MIN = 1.1f
    fun goal(level: Int) = if (level <= 0) 0 else min(60, 8 + level * 2)
    fun tough(s: TowerState, floor: Int) = if (s.endless) min(1f, floor / 60f) else min(1f, (s.level - 1) / 30f + floor * .006f)
    /** How fast the hanging floor swings, in swings per second. */
    fun pace(s: TowerState, floor: Int) = .26f + .22f * tough(s, floor)
    fun stars(misses: Int) = if (misses == 0) 3 else if (misses == 1) 2 else 1
    fun new(level: Int, endless: Boolean, seed: Int) = TowerState(level, endless, if (endless) seed else level * 211 + 3, floors = listOf(5f - START / 2, 5f + START / 2))
    /** Floors above the ground plate. */
    fun built(s: TowerState) = s.floors.size / 2 - 1
}

class TowerRun(val start: TowerState) {
    val floors = ArrayList<Float>(start.floors)
    val chips = ArrayList<TowerChip>(); val events = ArrayList<TowerHappening>()
    var misses = start.misses; private set
    var perfects = start.perfects; private set
    var streak = start.streak; private set
    var points = start.points; private set
    var done = false; private set
    var over = false; private set
    /** The hanging floor: its width, where it swings, and while dropping how far it has fallen. */
    var width = floors[floors.size - 1] - floors[floors.size - 2]; private set
    var x = 0f; private set
    var px = 0f; private set
    var phase = 0f; private set
    var falling = false; private set
    var fall = 0f; private set
    var pfall = 0f; private set
    var vfall = 0f; private set
    var time = 0f; private set
    private val rng = Random(start.seed * 41L + floors.size)
    private var side = if (rng.nextBoolean()) 1f else -1f
    val built get() = floors.size / 2 - 1
    val goal = if (start.endless) Int.MAX_VALUE else Tower.goal(start.level)
    val top get() = (floors.size / 2) * Tower.FLOOR
    fun left(i: Int) = floors[i * 2]
    fun right(i: Int) = floors[i * 2 + 1]
    /** Where the hanging floor swings round: over the tower top, a little to one side each time. */
    private var centre = 5f

    init { swingFrom() }

    private fun swingFrom() { phase = 0f; centre = 5f; x = centre - side * swing(); px = x }
    private fun swing() = (Tower.W - width) / 2f + .4f

    fun drop() { if (falling || done || over) return; falling = true; fall = 0f; vfall = 0f; events += TowerHappening(TowerEvent.DROP, x) }

    fun step(dt: Float) {
        time += dt; px = x; pfall = fall
        for (c in chips) { c.px = c.x; c.py = c.y; c.pa = c.angle; c.age += dt; c.vy -= 22f * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.angle += c.spin * dt }
        chips.removeAll { it.age > 4f }
        if (done || over) return
        if (!falling) {
            phase += dt * Tower.pace(start, built) * 6.2832f
            x = centre - side * swing() * kotlin.math.cos(phase)
            return
        }
        vfall += 36f * dt; fall += vfall * dt
        if (fall >= Tower.HANG) land()
    }

    private fun land() {
        falling = false; fall = 0f; pfall = 0f
        val a = floors[floors.size - 2]; val b = floors[floors.size - 1]; var l = x - width / 2; var r = x + width / 2; val y = top
        val off = x - (a + b) / 2
        if (r <= a + .02f || l >= b - .02f) {
            // A miss: the floor tumbles down past the tower.
            chips += TowerChip(x, y + Tower.FLOOR / 2, width, hue(built + 1), side * 1.5f, 0f, (if (off > 0) 1 else -1) * 90f)
            misses++; streak = 0; events += TowerHappening(TowerEvent.MISS, x, y, width)
            if (start.endless) { over = true; events += TowerHappening(TowerEvent.OVER, x, y); return }
            // In a level a miss is forgiven a little: the next floor comes a touch wider.
            width = min(Tower.START, width + .4f); side = -side; swingFrom(); return
        }
        if (abs(off) < Tower.PERFECT) {
            l = a; r = b; streak++; perfects++; points += 20 + streak * 5; events += TowerHappening(TowerEvent.PERFECT, (a + b) / 2, y, r - l, streak)
            if (streak >= 3 && r - l < Tower.START) { val grow = min(.35f, Tower.START - (r - l)); l -= grow / 2; r += grow / 2; if (l < .1f) { r += .1f - l; l = .1f }; if (r > Tower.W - .1f) { l -= r - (Tower.W - .1f); r = Tower.W - .1f }; events += TowerHappening(TowerEvent.GROW, (l + r) / 2, y, r - l) }
        } else {
            streak = 0; points += 10
            val cl = max(l, a); val cr = min(r, b)
            // The part over the edge is cut off and falls.
            if (l < cl) chips += TowerChip((l + cl) / 2, y + Tower.FLOOR / 2, cl - l, hue(built + 1), -1.2f, 1f, -120f)
            if (r > cr) chips += TowerChip((cr + r) / 2, y + Tower.FLOOR / 2, r - cr, hue(built + 1), 1.2f, 1f, 120f)
            events += TowerHappening(TowerEvent.CUT, if (l < cl) l else r, y, abs(off))
            l = cl; r = cr
            // In a level a floor is never shaved to a sliver: it keeps a width a thumb can still land.
            if (!start.endless && r - l < Tower.MIN) { val c = (l + r) / 2; l = (c - Tower.MIN / 2).coerceIn(a, b - Tower.MIN); r = l + Tower.MIN }
        }
        floors += l; floors += r; width = r - l
        events += TowerHappening(TowerEvent.LAND, (l + r) / 2, y, width, built)
        if (built >= goal) { done = true; events += TowerHappening(TowerEvent.WON, (l + r) / 2, y); return }
        side = -side; swingFrom()
    }

    /** Each floor has its own colour, slowly going round the rainbow as the tower rises. */
    fun hue(floor: Int) = (start.seed * 37 % 360 + floor * 9f) % 360f

    fun toState() = start.copy(floors = floors.toList(), misses = misses, perfects = perfects, streak = streak, points = points)
}
