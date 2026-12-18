package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/*
 * Fairway Golf. A hole is made from a seed: the tee at (0, 0), the hole running along +z, x across, y up, in metres.
 * A shot is a club, a direction and a power. The ball flies a curve set by the club's loft, the wind pushes it, a pull to the
 * side bends it, and the lie it is played from takes some of its length. Then it rolls: far on fairway, little in rough, not
 * at all in sand, and on the green along the slope towards the cup. Water costs a stroke and a drop; out of bounds costs a
 * stroke and the shot again. A hole never goes on for ever: at [Golf.MAX] strokes the ball is picked up.
 */

enum class GolfLie(val title: String, val keep: Float, val wobble: Float, val friction: Float) {
    TEE("Tee", 1f, .015f, 1.8f), FAIRWAY("Fairway", 1f, .025f, 1.8f), ROUGH("Rough", .80f, .07f, 4.2f), BUNKER("Bunker", .55f, .10f, 30f),
    GREEN("Green", 1f, .01f, .62f), FRINGE("Fringe", .95f, .03f, 1.3f), WATER("Water", 0f, 0f, 99f), OUT("Out of bounds", 0f, 0f, 99f)
}

class GolfClub(val name: String, val short: String, val carry: Float, val loft: Float, val roll: Float)

@Serializable
data class FairwayState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1, val hole: Int = 1,
    val strokes: List<Int> = listOf(0, 0), val balls: List<Float> = listOf(0f, 0f, 0f, 0f), val lies: List<Int> = listOf(0, 0),
    val holed: List<Boolean> = listOf(false, false), val turn: Int = 0, val aim: Float = 0f, val club: Int = 0,
    val toPar: Int = 0, val holesPlayed: Int = 0, val parsOrBetter: Int = 0, val wins: List<Int> = listOf(0, 0), val ties: Int = 0
) {
    fun ball(who: Int) = balls[who * 2] to balls[who * 2 + 1]
    fun lie(who: Int) = GolfLie.entries[lies[who]]
    val done get() = holed[0] && (!two || holed[1])
}

/** One shot, worked out in full: where the ball goes, sampled [Golf.FRAME] seconds apart, and how it ends. */
class GolfShot(val path: List<V3>, val end: V3, val lie: GolfLie, val penalty: Int, val holed: Boolean, val drop: V3?, val hitTree: Boolean, val carry: Float) {
    val seconds get() = path.size * Golf.FRAME
}

class FairwayHole(val seed: Int, val number: Int, val par: Int, val spine: List<Pair<Float, Float>>, val fairwayFrom: Float, val half: Float,
               val green: Pair<Float, Float>, val greenR: Pair<Float, Float>, val cup: Pair<Float, Float>, val slope: Pair<Float, Float>,
               val bunkers: List<FloatArray>, val water: List<FloatArray>, val trees: List<FloatArray>, val wind: Pair<Float, Float>) {
    /** Length along the middle of the hole. */
    val length: Float = spine.zipWithNext().sumOf { (a, b) -> hypot(b.first - a.first, b.second - a.second).toDouble() }.toFloat()

    /** Distance from the middle line, and how far along it. */
    fun along(x: Float, z: Float): Pair<Float, Float> {
        var best = 1e9f; var at = 0f; var run = 0f
        for ((a, b) in spine.zipWithNext()) {
            val dx = b.first - a.first; val dz = b.second - a.second; val l2 = (dx * dx + dz * dz).coerceAtLeast(1e-4f); val l = sqrt(l2)
            val t = (((x - a.first) * dx + (z - a.second) * dz) / l2).coerceIn(0f, 1f); val px = a.first + dx * t; val pz = a.second + dz * t
            val d = hypot(x - px, z - pz); if (d < best) { best = d; at = run + l * t }; run += l
        }
        return best to at
    }
    /** A point on the middle line [s] metres from the tee, carried on straight past either end. */
    fun spineAt(s: Float): Pair<Float, Float> {
        var run = 0f; val segs = spine.zipWithNext()
        for ((i, ab) in segs.withIndex()) { val (a, b) = ab; val l = hypot(b.first - a.first, b.second - a.second); if (s <= run + l || i == segs.lastIndex) { val t = (s - run) / l; return a.first + (b.first - a.first) * t to a.second + (b.second - a.second) * t }; run += l }
        return spine.last()
    }
    /** Half the width of the fairway [s] metres along: narrow where it starts, rounded off into the green. */
    fun fairwayHalf(s: Float): Float {
        if (s < fairwayFrom || s > length + 2f) return 0f
        val k = min(((s - fairwayFrom) / 22f).coerceIn(0f, 1f), ((length + 2f - s) / 18f).coerceIn(0f, 1f))
        return half * (.5f + .5f * sqrt(k))
    }
    private fun inEllipse(e: FloatArray, x: Float, z: Float, grow: Float = 0f): Boolean { val dx = (x - e[0]) / (e[2] + grow); val dz = (z - e[1]) / (e[3] + grow); return dx * dx + dz * dz <= 1f }
    fun onGreen(x: Float, z: Float, grow: Float = 0f) = inEllipse(floatArrayOf(green.first, green.second, greenR.first, greenR.second), x, z, grow)
    fun lie(x: Float, z: Float): GolfLie {
        if (water.any { inEllipse(it, x, z) }) return GolfLie.WATER
        if (bunkers.any { inEllipse(it, x, z) }) return GolfLie.BUNKER
        if (onGreen(x, z)) return GolfLie.GREEN
        if (onGreen(x, z, 2.2f)) return GolfLie.FRINGE
        if (abs(x) < 3.2f && z in -4f..4f) return GolfLie.TEE
        val (d, s) = along(x, z)
        if (d > half + Golf.ROUGH || z < -18f || s > length + 50f) return GolfLie.OUT
        if (d <= fairwayHalf(s)) return GolfLie.FAIRWAY
        return GolfLie.ROUGH
    }
    val cupDistance get() = hypot(cup.first, cup.second)
}

object Golf {
    const val FRAME = 1f / 30f
    const val ROUGH = 30f
    const val MAX = 10
    const val CUP = .11f
    val Clubs = listOf(
        GolfClub("Driver", "Driver", 228f, 11f, .11f), GolfClub("Wood", "Wood", 204f, 15f, .09f), GolfClub("5 iron", "5 iron", 172f, 24f, .06f),
        GolfClub("7 iron", "7 iron", 147f, 32f, .045f), GolfClub("9 iron", "9 iron", 122f, 41f, .03f), GolfClub("Wedge", "Wedge", 98f, 47f, .02f),
        GolfClub("Sand wedge", "Sand", 72f, 56f, .012f), GolfClub("Putter", "Putter", 22f, 0f, 1f)
    )
    val PUTTER get() = Clubs.lastIndex

    fun pars(level: Int) = listOf(4, 3, 4, 5, 4, 3, 5, 4)[(level - 1).mod(8)]
    /** Strokes allowed to pass a level: easy at first, par itself later. */
    fun target(level: Int, par: Int) = par + if (level <= 6) 2 else if (level <= 16) 1 else 0
    fun scoreName(strokes: Int, par: Int) = when {
        strokes == 1 -> "Hole in one!"; strokes - par <= -3 -> "Albatross!"; strokes - par == -2 -> "Eagle!"; strokes - par == -1 -> "Birdie!"
        strokes == par -> "Par"; strokes - par == 1 -> "Bogey"; strokes - par == 2 -> "Double bogey"; else -> "${strokes - par} over par"
    }

    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false): FairwayState {
        val s = FairwayState(level, endless, two, seed)
        return aimDefault(s, hole(s))
    }
    fun hole(s: FairwayState) = make(if (s.endless || s.two) s.seed else 7919 * s.level + 13, if (s.endless || s.two) s.hole else s.level, if (s.endless || s.two) 3 + s.hole / 2 else s.level)

    /** Builds a hole. [strength] makes wind, water and bunkers a little bolder. */
    fun make(seed: Int, number: Int, strength: Int): FairwayHole {
        val r = Random(seed); val par = if (number > 0) listOf(4, 3, 4, 5, 4, 3, 5, 4)[(number - 1).mod(8)] else 4
        val len = when (par) { 3 -> 135f + r.nextFloat() * 55f; 4 -> 300f + r.nextFloat() * 90f; else -> 445f + r.nextFloat() * 70f }
        val bend = if (par == 3) 0f else (r.nextFloat() - .5f) * (if (par == 5) 120f else 90f)
        val cornerAt = if (par == 5) .55f else .6f
        val spine = if (par == 3) listOf(0f to 0f, (r.nextFloat() - .5f) * 20f to len) else listOf(0f to 0f, 0f to len * cornerAt, bend to len)
        val g = spine.last(); val gr = (12f + r.nextFloat() * 5f) to (14f + r.nextFloat() * 6f)
        val ca = r.nextFloat() * 6.28f; val ck = .2f + r.nextFloat() * .45f; val cup = g.first + cos(ca) * gr.first * ck to g.second + sin(ca) * gr.second * ck
        val sa = r.nextFloat() * 6.28f; val sk = .08f + .22f * r.nextFloat() * min(1f, .4f + strength / 12f); val slope = cos(sa) * sk to sin(sa) * sk
        val half = if (par == 3) 9f else 15f + r.nextFloat() * 6f
        val bunkers = ArrayList<FloatArray>(); val water = ArrayList<FloatArray>(); val trees = ArrayList<FloatArray>()
        // Sand round the green, front left or right, sometimes both.
        repeat(1 + r.nextInt(2)) { val side = if (it == 0) (if (r.nextBoolean()) -1f else 1f) else -1f * (bunkers.firstOrNull()?.let { b -> if (b[0] > g.first) 1f else -1f } ?: 1f)
            bunkers += floatArrayOf(g.first + side * (gr.first + 5f), g.second - gr.second * .3f, 4.5f + r.nextFloat() * 3f, 6f + r.nextFloat() * 4f) }
        if (par != 3) { val s = len * (.52f + r.nextFloat() * .14f); val (x, z) = spineAtList(spine, s); val side = if (r.nextBoolean()) -1f else 1f; bunkers += floatArrayOf(x + side * (half - 2f), z, 5f + r.nextFloat() * 4f, 9f + r.nextFloat() * 6f) }
        // Water: in front of the green on some short holes, beside the fairway on some longer ones; never on the tee, the green or the whole way.
        if (r.nextFloat() < .35f + strength * .03f) {
            if (par == 3) water += floatArrayOf(g.first, g.second - gr.second - 22f, gr.first + 12f, 13f)
            else { val s = len * (.3f + r.nextFloat() * .3f); val (x, z) = spineAtList(spine, s); val side = if (r.nextBoolean()) -1f else 1f; water += floatArrayOf(x + side * (half + 10f), z, 14f + r.nextFloat() * 8f, 26f + r.nextFloat() * 18f) }
        }
        // Trees line the rough, never on the fairway or the green.
        var s = 25f
        while (s < len + 30f) { for (side in listOf(-1f, 1f)) if (r.nextFloat() < .75f) { val (x, z) = spineAtList(spine, s); val out = half + 9f + r.nextFloat() * (Golf.ROUGH - 6f); val tx = x + side * out; val tz = z + (r.nextFloat() - .5f) * 8f
            if (hypot(tx - g.first, tz - g.second) > gr.first + 14f && water.none { hypot(tx - it[0], tz - it[1]) < it[2] + 6f }) trees += floatArrayOf(tx, tz, 3f + r.nextFloat() * 2.5f, 7f + r.nextFloat() * 6f, r.nextFloat()) }
            s += 14f + r.nextFloat() * 10f }
        val wmax = min(7.5f, 1.2f + strength * .45f); val wa = r.nextFloat() * 6.28f; val ws = wmax * r.nextFloat()
        return FairwayHole(seed, number, par, spine, if (par == 3) len - 30f else 60f + r.nextFloat() * 40f, half, g, gr, cup, slope, bunkers, water, trees, cos(wa) * ws to sin(wa) * ws)
    }
    private fun spineAtList(sp: List<Pair<Float, Float>>, s: Float): Pair<Float, Float> {
        var run = 0f
        for ((a, b) in sp.zipWithNext()) { val l = hypot(b.first - a.first, b.second - a.second); if (s <= run + l) { val t = (s - run) / l; return a.first + (b.first - a.first) * t to a.second + (b.second - a.second) * t }; run += l }
        return sp.last()
    }

    /** The club a caddie would hand over, and the way to face: the flag if it is in reach, else down the middle of the hole. */
    fun aimDefault(s: FairwayState, h: FairwayHole): FairwayState {
        val who = s.turn; val (x, z) = s.ball(who); val lie = s.lie(who)
        val dist = hypot(h.cup.first - x, h.cup.second - z)
        val club = if (lie == GolfLie.GREEN || lie == GolfLie.FRINGE && dist < 14f) PUTTER else {
            val keep = lie.keep.coerceAtLeast(.5f)
            val fits = Clubs.indices.filter { it != PUTTER && Clubs[it].carry * keep * 1.0f >= dist * .97f }
            (fits.lastOrNull() ?: 0).let { if (lie == GolfLie.BUNKER && dist < 60f) 6 else it }
        }
        val reach = Clubs[club].carry * lie.keep
        val aim = if (dist <= reach * 1.08f || club == PUTTER) atan2(h.cup.first - x, h.cup.second - z) else { val (_, at) = h.along(x, z); val (tx, tz) = h.spineAt(at + reach); atan2(tx - x, tz - z) }
        return s.copy(club = club, aim = aim)
    }

    /** Plays a shot for whoever's turn it is: [power] 0..1, [curve] -1..1 (a pull to the side bends it that way). */
    fun shoot(s: FairwayState, h: FairwayHole, power: Float, curve: Float, rng: Random): Pair<FairwayState, GolfShot> {
        val who = s.turn; val (x0, z0) = s.ball(who); val lie = s.lie(who); val club = Clubs[s.club.coerceIn(0, PUTTER)]
        val shot = if (s.club == PUTTER) putt(h, x0, z0, lie, s.aim, power) else fly(h, x0, z0, lie, s.club, s.aim, power, curve, rng)
        var strokes = s.strokes.toMutableList(); strokes[who] += 1 + shot.penalty
        val e = shot.drop ?: shot.end; var endLie = shot.lie
        if (shot.lie == GolfLie.OUT) endLie = lie
        val nx = if (shot.lie == GolfLie.OUT) x0 else e.x; val nz = if (shot.lie == GolfLie.OUT) z0 else e.z
        if (shot.lie == GolfLie.WATER) endLie = h.lie(e.x, e.z).let { if (it == GolfLie.WATER || it == GolfLie.OUT) GolfLie.ROUGH else it }
        val balls = s.balls.toMutableList(); balls[who * 2] = nx; balls[who * 2 + 1] = nz
        val lies = s.lies.toMutableList(); lies[who] = endLie.ordinal
        val holed = s.holed.toMutableList()
        if (shot.holed) holed[who] = true
        if (!holed[who] && strokes[who] >= MAX) { holed[who] = true; strokes[who] = MAX }
        var n = s.copy(strokes = strokes, balls = balls, lies = lies, holed = holed)
        n = n.copy(turn = nextTurn(n, h))
        return (if (n.done) n else aimDefault(n, h)) to shot
    }

    /** Who plays next: the ball farthest from the cup, among those still out. */
    fun nextTurn(s: FairwayState, h: FairwayHole): Int {
        if (!s.two) return 0
        val out = (0..1).filter { !s.holed[it] }; if (out.isEmpty()) return s.turn
        return out.maxByOrNull { val (x, z) = s.ball(it); hypot(h.cup.first - x, h.cup.second - z) }!!
    }

    /** How far a full shot with [club] from [lie] goes through the air, before wind. */
    fun carryOf(club: Int, lie: GolfLie, power: Float): Float {
        val c = Clubs[club]; val keep = if (lie == GolfLie.BUNKER && club == 6) .92f else lie.keep
        return c.carry * keep * power.coerceIn(0f, 1.05f)
    }

    private fun gauss(r: Random): Float { var t = 0f; repeat(3) { t += r.nextFloat() - .5f }; return t * 1.15f }

    private fun fly(h: FairwayHole, x0: Float, z0: Float, lie: GolfLie, ci: Int, aim: Float, power: Float, curve: Float, rng: Random): GolfShot {
        val c = Clubs[ci]; val wob = if (lie == GolfLie.BUNKER && ci == 6) .04f else lie.wobble
        val carry = carryOf(ci, lie, power) * (1f + gauss(rng) * wob)
        val dir = aim + gauss(rng) * (.008f + wob * .25f)
        val ux = sin(dir); val uz = cos(dir); val px = uz; val pz = -ux
        val loft = c.loft * PI.toFloat() / 180f; val apex = (carry * tan(loft) / 4f * 1.25f).coerceAtLeast(1.5f); val time = sqrt(8f * apex / 9.81f) * 1.15f
        val (wx, wz) = h.wind; val drift = .26f * time
        val bendBy = curve.coerceIn(-1f, 1f) * carry * .16f
        val path = ArrayList<V3>(); val n = max(2, (time / FRAME).toInt())
        var landX = x0; var landZ = z0; var tree = false
        for (i in 1..n) {
            val u = i / n.toFloat()
            val bx = x0 + ux * carry * u + px * bendBy * u * u + wx * drift * u * u; val bz = z0 + uz * carry * u + pz * bendBy * u * u + wz * drift * u * u
            val v = Math.pow(u.toDouble(), .82).toFloat(); val by = 4f * apex * v * (1f - v)
            // Through the leaves of a tree: it drops down beside the trunk.
            val t = h.trees.firstOrNull { hypot(bx - it[0], bz - it[1]) < it[2] && by < it[3] && by > 1.2f }
            if (t != null && u > .08f) { tree = true; var y = by; while (y > 0f) { y -= 9.81f * FRAME * 3f; path += V3(bx, max(0f, y), bz) }; landX = bx; landZ = bz; break }
            path += V3(bx, by, bz); landX = bx; landZ = bz
        }
        val landLie = h.lie(landX, landZ)
        if (landLie == GolfLie.WATER) return GolfShot(path + splash(landX, landZ), V3(landX, 0f, landZ), GolfLie.WATER, 1, false, dropFrom(h, x0, z0, landX, landZ), tree, carry)
        if (landLie == GolfLie.OUT) return GolfShot(path, V3(landX, 0f, landZ), GolfLie.OUT, 1, false, null, tree, carry)
        // A little hop, then the roll.
        val hdx = landX - (path.getOrNull(path.size - 3)?.x ?: x0); val hdz = landZ - (path.getOrNull(path.size - 3)?.z ?: z0); val hl = hypot(hdx, hdz).coerceAtLeast(1e-3f)
        val speed0 = if (tree) .5f else sqrt(2f * landLie.friction * carry * c.roll * (if (landLie == GolfLie.GREEN) .55f else 1f) * (if (landLie == GolfLie.ROUGH) .35f else 1f))
        val rolled = roll(h, landX, landZ, hdx / hl * speed0, hdz / hl * speed0, hop = if (tree) 0f else apex * .05f)
        return GolfShot(path + rolled.path, rolled.end, rolled.lie, rolled.penalty, rolled.holed, rolled.drop ?: (if (rolled.lie == GolfLie.WATER) dropFrom(h, x0, z0, rolled.end.x, rolled.end.z) else null), tree, carry)
    }

    private fun splash(x: Float, z: Float) = List(6) { V3(x, -.05f * it, z) }

    /** Where to drop after water: back along the line the ball came, on dry ground, a club length clear. */
    fun dropFrom(h: FairwayHole, x0: Float, z0: Float, x: Float, z: Float): V3 {
        val d = hypot(x - x0, z - z0).coerceAtLeast(1f); var k = 1f
        while (k > 0f) { val px = x0 + (x - x0) * k; val pz = z0 + (z - z0) * k; val l = h.lie(px, pz); if (l != GolfLie.WATER && l != GolfLie.OUT) { val back = (3f / d).coerceAtMost(k); return V3(x0 + (x - x0) * (k - back), 0f, z0 + (z - z0) * (k - back)) }; k -= 1f / d }
        return V3(x0, 0f, z0)
    }

    private class Rolled(val path: List<V3>, val end: V3, val lie: GolfLie, val penalty: Int, val holed: Boolean, val drop: V3?)

    /** Rolls a ball along the ground from ([x], [z]) at ([vx], [vz]) m/s until it stops, drops in the cup, or meets sand or water. */
    private fun roll(h: FairwayHole, x0: Float, z0: Float, vx0: Float, vz0: Float, hop: Float = 0f): Rolled {
        var x = x0; var z = z0; var vx = vx0; var vz = vz0; val path = ArrayList<V3>(); val dt = .01f; var t = 0f; var n = 0; var hopT = 0f
        while (n++ < 3000) {
            val lie = h.lie(x, z); val sp = hypot(vx, vz)
            if (lie == GolfLie.WATER) return Rolled(path + splash(x, z), V3(x, 0f, z), GolfLie.WATER, 1, false, null)
            if (lie == GolfLie.OUT) return Rolled(path, V3(x, 0f, z), GolfLie.OUT, 1, false, null)
            if (lie == GolfLie.BUNKER && n > 2) return Rolled(path + V3(x, 0f, z), V3(x, 0f, z), lie, 0, false, null)
            val cd = hypot(x - h.cup.first, z - h.cup.second)
            if (cd < CUP && sp < 1.55f) { path += V3(h.cup.first, -.02f, h.cup.second); path += V3(h.cup.first, -.08f, h.cup.second); return Rolled(path, V3(h.cup.first, -.08f, h.cup.second), GolfLie.GREEN, 0, true, null) }
            if (cd < CUP && sp >= 1.55f) { vx *= .8f; vz *= .8f } // over the cup too fast: it hops across
            if (sp < .03f && (lie != GolfLie.GREEN || hypot(h.slope.first, h.slope.second) < lie.friction * .9f)) break
            val (gx, gz) = if (lie == GolfLie.GREEN || lie == GolfLie.FRINGE) h.slope else 0f to 0f
            val fr = if (sp > 1e-3f) lie.friction else 0f
            vx += (gx - fr * vx / max(sp, 1e-3f)) * dt; vz += (gz - fr * vz / max(sp, 1e-3f)) * dt
            if (sp < .03f) break
            x += vx * dt; z += vz * dt; t += dt; hopT += dt
            if (t >= FRAME) { t -= FRAME; val y = if (hop > 0f && hopT < .5f) hop * 4f * (hopT / .5f) * (1f - hopT / .5f) else 0f; path += V3(x, y, z) }
        }
        val lie = h.lie(x, z)
        return Rolled(path.ifEmpty { listOf(V3(x, 0f, z)) }, V3(x, 0f, z), lie, if (lie == GolfLie.WATER || lie == GolfLie.OUT) 1 else 0, false, null)
    }

    /** A putt: [power] 0..1 sends the ball up to about 24 m on a flat green. */
    private fun putt(h: FairwayHole, x0: Float, z0: Float, lie: GolfLie, aim: Float, power: Float): GolfShot {
        val reach = 24f * power.coerceIn(0f, 1.05f); val f = if (lie == GolfLie.GREEN) GolfLie.GREEN.friction else lie.friction * .8f
        val v = sqrt(2f * f * reach)
        val r = roll(h, x0, z0, sin(aim) * v, cos(aim) * v)
        return GolfShot(r.path, r.end, r.lie, r.penalty, r.holed, r.drop ?: (if (r.lie == GolfLie.WATER) dropFrom(h, x0, z0, r.end.x, r.end.z) else null), false, reach)
    }

    /** The end of a hole: the state moved on to the next one, scores counted. */
    fun nextHole(s: FairwayState, seed: Int): FairwayState {
        val h = hole(s); val par = h.par
        val n = if (s.two) {
            val w = if (s.strokes[0] < s.strokes[1]) 0 else if (s.strokes[1] < s.strokes[0]) 1 else -1
            s.copy(wins = s.wins.mapIndexed { i, v -> v + if (i == w) 1 else 0 }, ties = s.ties + if (w < 0) 1 else 0)
        } else s.copy(toPar = s.toPar + s.strokes[0] - par, holesPlayed = s.holesPlayed + 1, parsOrBetter = s.parsOrBetter + if (s.strokes[0] <= par) 1 else 0)
        val fresh = n.copy(seed = seed, hole = s.hole + 1, strokes = listOf(0, 0), balls = listOf(0f, 0f, 0f, 0f), lies = listOf(0, 0), holed = listOf(false, false), turn = 0)
        return aimDefault(fresh, hole(fresh))
    }
    fun stars(strokes: Int, par: Int) = if (strokes <= par) 3 else if (strokes == par + 1) 2 else 1
}
