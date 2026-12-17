package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Fishing, seen from the side with the water cut away. x is the distance out from the bank (metres), y the depth below the
 * surface. Pull back and let go to cast: the longer the pull, the further the float lands. Fish wander; one that likes the bait
 * comes, nibbles (the float twitches) and then bites (the float goes under). Strike while it is under to hook it. Then hold to
 * reel: the fish pulls in surges, and holding against a surge sends the tension up until the line snaps; let go and it takes
 * line instead. Slack too long and it shakes the hook. A tired fish comes in; at the bank it is landed and goes into the log.
 */

enum class FishingWater { LAKE, SEA }
enum class FishingTime { DAY, DUSK, NIGHT }
enum class FishingPattern { PLAIN, STRIPES, SPOTS, BARS, DOTS, SCALES }
enum class FishingSpot(val title: String, val water: FishingWater, val boat: Boolean, val depth: Float, val reach: Float) {
    LAKE_SHORE("Reed bank", FishingWater.LAKE, false, 4.2f, 24f),
    LAKE_BOAT("Lake boat", FishingWater.LAKE, true, 6.5f, 26f),
    SEA_PIER("Harbour wall", FishingWater.SEA, false, 7f, 28f),
    SEA_BOAT("Open sea", FishingWater.SEA, true, 11f, 30f)
}

/** One kind of fish: where and when it lives, how big and strong it is, and how it looks. */
class FishingKind(
    val id: Int, val name: String, val water: FishingWater, val times: Set<FishingTime>, val deep: ClosedFloatingPointRange<Float>,
    val kg: ClosedFloatingPointRange<Float>, val power: Float, val shy: Float, val common: Float,
    val long: Float, val tall: Float, val back: Long, val side: Long, val belly: Long, val fin: Long, val pattern: FishingPattern,
    val fork: Float = .5f, val spiky: Boolean = false, val whiskers: Boolean = false, val flat: Boolean = false, val snake: Boolean = false, val beak: Boolean = false
)

@Serializable
data class FishingLog(val count: Int = 0, val best: Float = 0f)

@Serializable
data class FishingState(
    val level: Int, val endless: Boolean = false, val seed: Int = 1,
    val caught: Int = 0, val weight: Float = 0f, val goalDone: Boolean = false, val target: Int = -1,
    val log: Map<Int, FishingLog> = emptyMap(), val totalFish: Int = 0, val heaviest: Float = 0f
)

enum class FishingGoalKind { COUNT, WEIGHT, KIND }
data class FishingGoal(val kind: FishingGoalKind, val n: Int, val kg: Float, val fish: FishingKind?) {
    fun text() = when (kind) { FishingGoalKind.COUNT -> "Catch $n fish"; FishingGoalKind.WEIGHT -> "Catch ${fmtKg(kg)} in all"; FishingGoalKind.KIND -> "Catch a ${fish!!.name.lowercase()}" }
}
fun fmtKg(k: Float): String = if (k < 1f) "${(k * 1000).toInt()} g" else "${(k * 10).toInt() / 10}.${(k * 10).toInt() % 10} kg"

enum class FishingPhase { READY, AIM, FLY, WAIT, HOOKED, LANDED, LOST, REEL_IN }
enum class FishingEvent { CAST, PLOP, NIBBLE, BITE, STRIKE, MISS, SPOOK, SURGE, SNAP, SHAKE, LANDED, REEL }

object Fishing {
    const val DT = 1f / 60f
    val kinds = listOf(
        FishingKind(0, "Perch", FishingWater.LAKE, setOf(FishingTime.DAY, FishingTime.DUSK), 1f..4f, .1f..1.6f, .9f, .4f, 1.2f, 1f, .34f, 0xFF3F6B2E, 0xFF9DBA4A, 0xFFF2E6B0, 0xFFE8532A, FishingPattern.BARS, .45f, spiky = true),
        FishingKind(1, "Roach", FishingWater.LAKE, setOf(FishingTime.DAY, FishingTime.DUSK), .5f..3f, 0.05f..0.9f, .6f, .5f, 1.4f, 1f, .32f, 0xFF4A5E6E, 0xFFC9D2D8, 0xFFF4F1EA, 0xFFD8463A, FishingPattern.SCALES, .5f),
        FishingKind(2, "Bream", FishingWater.LAKE, setOf(FishingTime.DUSK, FishingTime.NIGHT, FishingTime.DAY), 2.5f..6f, .5f..4.5f, 1.1f, .6f, 1f, 1f, .48f, 0xFF5A4A2E, 0xFFB89A5A, 0xFFE8D8A8, 0xFF5A4A3A, FishingPattern.SCALES, .55f),
        FishingKind(3, "Pike", FishingWater.LAKE, setOf(FishingTime.DAY, FishingTime.DUSK), .5f..4f, 1f..12f, 2.2f, .3f, .45f, 1.5f, .2f, 0xFF2F4A28, 0xFF7E9A4A, 0xFFEFE8C8, 0xFF8A6A2A, FishingPattern.SPOTS, .4f, beak = true),
        FishingKind(4, "Carp", FishingWater.LAKE, setOf(FishingTime.DUSK, FishingTime.NIGHT, FishingTime.DAY), 2f..6f, 2f..18f, 2.6f, .75f, .55f, 1.1f, .36f, 0xFF5A4220, 0xFFC08A3A, 0xFFF0D490, 0xFF8A5A2A, FishingPattern.SCALES, .5f, whiskers = true),
        FishingKind(5, "Tench", FishingWater.LAKE, setOf(FishingTime.DUSK, FishingTime.NIGHT), 2.5f..6f, .5f..4f, 1.5f, .7f, .6f, 1f, .32f, 0xFF2E3A1E, 0xFF5E7030, 0xFFB8B060, 0xFF2E3A1E, FishingPattern.PLAIN, .2f),
        FishingKind(6, "Rudd", FishingWater.LAKE, setOf(FishingTime.DAY), .2f..1.5f, .05f..1f, .6f, .45f, 1f, 1f, .36f, 0xFF4E5A3A, 0xFFE6C870, 0xFFF6EED0, 0xFFE2402A, FishingPattern.SCALES, .5f),
        FishingKind(7, "Rainbow trout", FishingWater.LAKE, setOf(FishingTime.DAY, FishingTime.DUSK), .5f..3f, .4f..5f, 1.8f, .55f, .6f, 1.1f, .26f, 0xFF3E5A50, 0xFFB8C8B0, 0xFFF4EEE4, 0xFFB86A6A, FishingPattern.DOTS, .35f),
        FishingKind(8, "Catfish", FishingWater.LAKE, setOf(FishingTime.NIGHT), 4f..6.5f, 3f..30f, 3.2f, .6f, .35f, 1.5f, .22f, 0xFF2A2A26, 0xFF5A5A4A, 0xFFCFC8B0, 0xFF2A2A26, FishingPattern.SPOTS, .1f, whiskers = true, snake = true),
        FishingKind(9, "Eel", FishingWater.LAKE, setOf(FishingTime.NIGHT, FishingTime.DUSK), 3f..6.5f, .3f..2.5f, 1.4f, .5f, .5f, 1.8f, .1f, 0xFF3A3A1E, 0xFF6E6A30, 0xFFD8D09A, 0xFF3A3A1E, FishingPattern.PLAIN, 0f, snake = true),
        FishingKind(10, "Zander", FishingWater.LAKE, setOf(FishingTime.DUSK, FishingTime.NIGHT), 2f..6f, 1f..9f, 2f, .5f, .45f, 1.3f, .24f, 0xFF4A5A5A, 0xFFA8B0A0, 0xFFF0EEE0, 0xFF6A6A5A, FishingPattern.BARS, .45f, spiky = true),
        FishingKind(11, "Sunfish", FishingWater.LAKE, setOf(FishingTime.DAY), .2f..2f, 0.05f..0.6f, .55f, .35f, 1f, .8f, .55f, 0xFF2E5A4A, 0xFF5AA0B0, 0xFFF2B040, 0xFF2E5A6A, FishingPattern.BARS, .4f, spiky = true),
        FishingKind(12, "Black bass", FishingWater.LAKE, setOf(FishingTime.DAY, FishingTime.DUSK), .5f..3.5f, .5f..5f, 1.9f, .45f, .6f, 1.1f, .32f, 0xFF2E4A26, 0xFF7A9A50, 0xFFEFEBC8, 0xFF4A5A2E, FishingPattern.STRIPES, .45f, spiky = true),
        FishingKind(13, "Golden carp", FishingWater.LAKE, setOf(FishingTime.DUSK), 2f..5f, 1f..8f, 2.2f, .85f, .08f, 1.1f, .38f, 0xFFE07A10, 0xFFFFB830, 0xFFFFE6A0, 0xFFFF8A20, FishingPattern.SCALES, .5f, whiskers = true),
        FishingKind(14, "Mackerel", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.DUSK), .5f..4f, .2f..1.5f, 1.3f, .25f, 1.6f, 1.1f, .22f, 0xFF1E5A6E, 0xFF9AC8D0, 0xFFF4F6F6, 0xFF3A5A6A, FishingPattern.STRIPES, .7f),
        FishingKind(15, "Sea bass", FishingWater.SEA, setOf(FishingTime.DUSK, FishingTime.NIGHT, FishingTime.DAY), 1f..6f, .5f..6f, 2f, .5f, .7f, 1.15f, .28f, 0xFF4E5E6A, 0xFFC0CAD0, 0xFFF6F6F2, 0xFF6A7A8A, FishingPattern.SCALES, .45f, spiky = true),
        FishingKind(16, "Cod", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.NIGHT, FishingTime.DUSK), 5f..11f, 1f..15f, 2.1f, .55f, .7f, 1.2f, .27f, 0xFF6A6040, 0xFFB8A878, 0xFFF0E8D0, 0xFF6A6040, FishingPattern.DOTS, .2f, whiskers = true),
        FishingKind(17, "Pollock", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.DUSK), 3f..10f, .5f..8f, 1.8f, .45f, .8f, 1.2f, .26f, 0xFF3A4A3A, 0xFF8A9A7A, 0xFFE8E8D8, 0xFF3A4A3A, FishingPattern.PLAIN, .35f),
        FishingKind(18, "Flounder", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.NIGHT), 5f..11f, .3f..2.5f, 1.2f, .6f, .8f, .9f, .5f, 0xFF6A5A3A, 0xFFA89060, 0xFFF0E8D8, 0xFF6A5A3A, FishingPattern.DOTS, .1f, flat = true),
        FishingKind(19, "Grey mullet", FishingWater.SEA, setOf(FishingTime.DAY), .3f..2f, .5f..4f, 1.6f, .8f, .6f, 1.1f, .26f, 0xFF4A5560, 0xFFB0B8C0, 0xFFF0F0F0, 0xFF5A6570, FishingPattern.STRIPES, .5f),
        FishingKind(20, "Garfish", FishingWater.SEA, setOf(FishingTime.DAY), .2f..1.5f, .2f..1.2f, 1.1f, .4f, .6f, 1.6f, .1f, 0xFF1E5A50, 0xFF7AC0B0, 0xFFF0F6F0, 0xFF2E6A5A, FishingPattern.PLAIN, .4f, beak = true),
        FishingKind(21, "Gurnard", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.DUSK), 6f..11f, .3f..2f, 1f, .45f, .6f, 1f, .3f, 0xFFB0302A, 0xFFE06A50, 0xFFF6D8C8, 0xFF3A8AC0, FishingPattern.PLAIN, .3f, spiky = true),
        FishingKind(22, "Red bream", FishingWater.SEA, setOf(FishingTime.DUSK, FishingTime.NIGHT), 4f..10f, .3f..3f, 1.3f, .5f, .6f, 1f, .44f, 0xFFB8403A, 0xFFF08070, 0xFFF8E0D8, 0xFFD05040, FishingPattern.SCALES, .55f, spiky = true),
        FishingKind(23, "Conger", FishingWater.SEA, setOf(FishingTime.NIGHT), 6f..11f, 3f..25f, 3f, .6f, .35f, 1.9f, .12f, 0xFF3A3A40, 0xFF6A6A70, 0xFFD0D0D0, 0xFF3A3A40, FishingPattern.PLAIN, 0f, snake = true),
        FishingKind(24, "Sea trout", FishingWater.SEA, setOf(FishingTime.DUSK, FishingTime.NIGHT), .5f..4f, .5f..6f, 2f, .7f, .35f, 1.15f, .26f, 0xFF3A4E5A, 0xFFC8D0D0, 0xFFF4F4F0, 0xFF4A5A6A, FishingPattern.DOTS, .35f),
        FishingKind(25, "John Dory", FishingWater.SEA, setOf(FishingTime.DAY, FishingTime.DUSK), 4f..10f, .5f..3f, 1f, .65f, .2f, .9f, .6f, 0xFF7A7050, 0xFFC0B890, 0xFFE8E0C8, 0xFF8A7A50, FishingPattern.SPOTS, .3f, spiky = true)
    )
    fun spot(level: Int) = FishingSpot.entries[(level - 1) % 4]
    fun time(level: Int, dark: Boolean): FishingTime { val t = FishingTime.entries[((level - 1) / 4 + (level - 1)) % 3]; return if (!dark) t else if (t == FishingTime.DAY) FishingTime.DUSK else FishingTime.NIGHT }
    fun here(spot: FishingSpot, time: FishingTime) = kinds.filter { it.water == spot.water && time in it.times && it.deep.start < spot.depth }
    fun goal(level: Int, dark: Boolean): FishingGoal {
        val rng = Random(level * 7919); val list = here(spot(level), time(level, dark)).filter { it.common >= .35f }
        return when ((level - 1) % 3) {
            0 -> FishingGoal(FishingGoalKind.COUNT, 2 + min(6, level / 3), 0f, null)
            1 -> FishingGoal(FishingGoalKind.WEIGHT, 0, (1.5f + level * .35f).coerceAtMost(12f), null)
            else -> FishingGoal(FishingGoalKind.KIND, 1, 0f, list[rng.nextInt(list.size)])
        }
    }
    fun met(g: FishingGoal, s: FishingState) = when (g.kind) { FishingGoalKind.COUNT -> s.caught >= g.n; FishingGoalKind.WEIGHT -> s.weight >= g.kg; FishingGoalKind.KIND -> s.goalDone }
    fun progress(g: FishingGoal, s: FishingState) = when (g.kind) { FishingGoalKind.COUNT -> s.caught / g.n.toFloat(); FishingGoalKind.WEIGHT -> s.weight / g.kg; FishingGoalKind.KIND -> if (s.goalDone) 1f else 0f }
    fun land(s: FishingState, kind: FishingKind, kg: Float, goal: FishingGoal?): FishingState {
        val old = s.log[kind.id] ?: FishingLog()
        return s.copy(caught = s.caught + 1, weight = s.weight + kg, goalDone = s.goalDone || goal?.fish?.id == kind.id, log = s.log + (kind.id to FishingLog(old.count + 1, max(old.best, kg))), totalFish = s.totalFish + 1, heaviest = max(s.heaviest, kg))
    }
}

class FishingFish(val kind: FishingKind, var x: Float, var y: Float, val kg: Float, seed: Int) {
    var vx = 0f; var vy = 0f; var dir = 1f; var goalX = x; var goalY = y; var keen = 0f; var nibbles = 0; var t = 0f; var gone = false; var wait = 0f
    val rng = Random(seed)
    /** Body length in metres, for drawing; bigger fish are longer. */
    val length get() = (.16f + .32f * kg.pow(.33f)) * kind.long
}

class FishingPond(val spot: FishingSpot, val time: FishingTime, seed: Int, val skillTight: Float = 0f) {
    val rng = Random(seed)
    val fish = ArrayList<FishingFish>()
    var phase = FishingPhase.READY; var phaseT = 0f; var time0 = 0f
    /** The float: where it is, and the bait hanging under it. */
    var floatX = 0f; var floatY = 0f; var fvx = 0f; var fvy = 0f; var dip = 0f; var bob = 0f
    val baitDepth get() = min(spot.depth - .4f, 1.4f + spot.depth * .32f)
    var pull = 0f
    // The fight.
    var hooked: FishingFish? = null; var tension = 0f; var stamina = 1f; var surge = 0f; var surgeT = 0f; var slack = 0f; var over = 0f; var reeling = false
    var landed: FishingFish? = null; var lostWhy = ""
    private var biter: FishingFish? = null; private var biteT = 0f; private var nibbleT = 0f
    val reach get() = spot.reach
    val biting get() = biter != null && biteT > 0f
    val bank get() = if (spot.boat) 0f else 0f

    init { repeat(9) { spawn(true) } }

    private fun spawn(anywhere: Boolean) {
        val list = Fishing.here(spot, time); if (list.isEmpty()) return
        val total = list.sumOf { it.common.toDouble() }.toFloat(); var roll = rng.nextFloat() * total; var k = list.first()
        for (f in list) { roll -= f.common; if (roll <= 0f) { k = f; break } }
        val kg = k.kg.start + (k.kg.endInclusive - k.kg.start) * rng.nextFloat().pow(2.2f)
        val x = if (anywhere) 3f + rng.nextFloat() * (reach + 4f) else if (rng.nextBoolean()) reach + 8f else reach * .5f
        val y = (k.deep.start + rng.nextFloat() * (min(k.deep.endInclusive, spot.depth - .3f) - k.deep.start)).coerceIn(.3f, spot.depth - .25f)
        fish += FishingFish(k, x, y, kg, rng.nextInt()).also { it.dir = if (rng.nextBoolean()) 1f else -1f; it.goalX = x; it.goalY = y; it.wait = rng.nextFloat() * 3f }
    }

    fun inWater() = phase == FishingPhase.WAIT
    fun aim(p: Float) { if (phase == FishingPhase.READY || phase == FishingPhase.AIM) { phase = FishingPhase.AIM; pull = p.coerceIn(0f, 1f) } }
    /** Lets go of a cast: the float flies out as far as the pull asked. */
    fun cast(on: (FishingEvent, Float) -> Unit) {
        if (phase != FishingPhase.AIM) return
        if (pull < .08f) { phase = FishingPhase.READY; return }
        val dist = 3f + pull * (reach - 3f); val tFly = .55f + pull * .7f
        floatX = .2f; floatY = -2.6f; fvx = dist / tFly; fvy = -(9.8f * tFly / 2f - 2.6f / tFly) // reaches the water at the given distance
        phase = FishingPhase.FLY; phaseT = 0f; on(FishingEvent.CAST, pull)
    }
    /** A tap while the float is out: a strike. On a bite it hooks the fish; otherwise it only scares fish near by. */
    fun strike(on: (FishingEvent, Float) -> Unit) {
        if (phase != FishingPhase.WAIT) return
        val b = biter
        if (b != null && biteT > 0f) { hook(b); on(FishingEvent.STRIKE, b.kg); return }
        on(if (b != null) FishingEvent.SPOOK else FishingEvent.MISS, 0f)
        for (f in fish) if (abs(f.x - floatX) < 3f) { f.keen = -2f; f.goalX = f.x + sign(f.x - floatX + .01f) * 6f; f.wait = 0f }
        biter = null; nibbleT = 0f; dip = .4f
    }
    /** Reels in: in a fight against the fish, otherwise the float comes back to cast again. */
    fun reel(on: Boolean) { reeling = on; if (on && phase == FishingPhase.WAIT) { phase = FishingPhase.REEL_IN; biter?.let { it.keen = 0f }; biter = null; biteT = 0f; nibbleT = 0f } else if (!on && phase == FishingPhase.REEL_IN) phase = FishingPhase.WAIT }
    fun again() { if (phase == FishingPhase.LANDED || phase == FishingPhase.LOST) { phase = FishingPhase.READY; landed = null; hooked = null } }

    private fun hook(f: FishingFish) { hooked = f; phase = FishingPhase.HOOKED; phaseT = 0f; stamina = 1f; tension = .3f; surge = 0f; surgeT = .6f; slack = 0f; over = 0f; biter = null; f.vx = 0f }

    fun step(dt: Float, on: (FishingEvent, Float) -> Unit = { _, _ -> }) {
        time0 += dt; phaseT += dt; bob += dt
        when (phase) {
            FishingPhase.FLY -> { fvy += 9.8f * dt; floatX += fvx * dt; floatY += fvy * dt; if (floatY >= 0f) { floatY = 0f; phase = FishingPhase.WAIT; phaseT = 0f; dip = .6f; on(FishingEvent.PLOP, floatX) } }
            FishingPhase.REEL_IN -> { floatX -= 3.2f * dt; if (phaseT.toInt() != (phaseT - dt).toInt()) on(FishingEvent.REEL, 0f); for (f in fish) if (abs(f.x - floatX) < 2f && f.keen > 0f) f.keen *= .5f; if (floatX <= .6f) { phase = FishingPhase.READY; floatX = 0f } }
            FishingPhase.HOOKED -> fight(dt, on)
            else -> {}
        }
        dip = max(0f, dip - dt * 2.5f)
        swim(dt, on)
        if (fish.size < 9 && rng.nextFloat() < dt * .3f) spawn(false)
        fish.removeAll { it.gone }
    }

    private fun swim(dt: Float, on: (FishingEvent, Float) -> Unit) {
        val bait = phase == FishingPhase.WAIT
        for (f in fish) {
            if (f === hooked) continue
            f.t += dt; f.wait -= dt
            // Interest: a fish near the bait at its own depth grows keen, shy ones slowly.
            val dx = floatX - f.x; val dy = baitDepth - f.y; val d = sqrt(dx * dx + dy * dy)
            if (bait && d < 7f && f.keen >= 0f) f.keen += dt * (1f - d / 7f) * (1.2f - f.kind.shy) * .9f else f.keen = if (f.keen < 0f) min(0f, f.keen + dt * .3f) else max(0f, f.keen - dt * .2f)
            if (bait && f.keen > .5f && (biter == null || biter === f)) { f.goalX = floatX - sign(dx + .001f) * .05f; f.goalY = baitDepth + .05f; biter = f }
            else if (f.wait <= 0f) { f.wait = 2f + f.rng.nextFloat() * 4f; f.goalX = (f.x + (f.rng.nextFloat() - .5f) * 10f).coerceIn(1.5f, reach + 10f); f.goalY = (f.kind.deep.start + f.rng.nextFloat() * (min(f.kind.deep.endInclusive, spot.depth - .3f) - f.kind.deep.start)).coerceIn(.3f, spot.depth - .25f) }
            val speed = if (f === biter) .7f else if (f.keen < 0f) 2.2f else .55f + .3f * sin(f.t)
            val gx = f.goalX - f.x; val gy = f.goalY - f.y; val gl = sqrt(gx * gx + gy * gy)
            if (gl > .05f) { f.vx += ((gx / gl) * speed - f.vx) * min(1f, dt * 2f); f.vy += ((gy / gl) * speed * .5f - f.vy) * min(1f, dt * 2f) } else { f.vx *= .9f; f.vy *= .9f }
            f.x += f.vx * dt; f.y = (f.y + f.vy * dt).coerceIn(.25f, spot.depth - .2f)
            if (abs(f.vx) > .05f) f.dir = sign(f.vx)
            if (f.x > reach + 14f) f.gone = true
        }
        // The one at the bait: nibbles first (small twitches), then takes it under for a moment.
        val b = biter
        if (b != null && bait) {
            val at = abs(b.x - floatX) < .45f && abs(b.y - baitDepth) < .4f
            if (at) {
                if (biteT > 0f) { biteT -= dt; dip = 1f; if (biteT <= 0f) { // too late: it has the bait and goes
                    b.keen = -1.5f; b.goalX = b.x + 7f * b.dir; biter = null; on(FishingEvent.MISS, 0f) } }
                else { nibbleT -= dt
                    if (nibbleT <= 0f) {
                        val wanted = 1 + (b.kind.shy * 3).toInt()
                        if (b.nibbles < wanted) { b.nibbles++; dip = .35f; nibbleT = .5f + b.rng.nextFloat() * .9f; on(FishingEvent.NIBBLE, 0f) }
                        else { biteT = (.85f - skillTight * .25f) + b.rng.nextFloat() * .3f; dip = 1f; on(FishingEvent.BITE, 0f) }
                    } }
            }
        } else if (!bait) { biter = null; biteT = 0f }
    }

    private fun fight(dt: Float, on: (FishingEvent, Float) -> Unit) {
        val f = hooked ?: return
        val k = f.kind; val power = k.power * (.6f + .4f * min(1f, f.kg / max(.5f, k.kg.endInclusive * .5f)))
        // The fish runs in surges, weaker as it tires.
        surgeT -= dt
        if (surgeT <= 0f) { surge = if (surge > 0f) 0f else (.6f + f.rng.nextFloat() * .6f) * stamina; surgeT = if (surge > 0f) .6f + f.rng.nextFloat() * 1.1f else .7f + f.rng.nextFloat() * 1.4f; if (surge > 0f) on(FishingEvent.SURGE, surge) }
        val pullOut = power * (.25f + surge) * (.35f + .65f * stamina)
        val heavy = (1.2f + .15f * f.kg).coerceAtMost(3.6f)
        val target = if (reeling) (pullOut * .55f + .55f) else pullOut * .3f
        tension += (target.coerceAtMost(1.6f) - tension) * min(1f, dt * 5f)
        // Line goes in while reeling (slower against a surge), and out when the fish runs and the reel is let go.
        val inSpeed = if (reeling) max(.1f, 2.4f - pullOut * 1.1f) / (heavy * .55f) else 0f
        val outSpeed = if (!reeling) pullOut * 1.6f else 0f
        f.x += (outSpeed - inSpeed) * dt; f.x = f.x.coerceAtLeast(.3f)
        f.y += (((spot.depth * .5f) - f.y) * .3f + sin(phaseT * 3f) * .4f) * dt
        f.dir = if (outSpeed > inSpeed) 1f else -1f
        floatX = f.x; dip = 1f
        stamina = max(0f, stamina - dt * (.05f + .14f * tension) / (.5f + power * .5f))
        if (tension > 1f) over += dt else over = max(0f, over - dt * 2f)
        if (tension < .12f && surge <= 0f) slack += dt else slack = max(0f, slack - dt)
        if (over > .45f) { phase = FishingPhase.LOST; phaseT = 0f; lostWhy = "The line snapped"; hooked = null; f.keen = -3f; f.goalX = f.x + 8f; on(FishingEvent.SNAP, 0f); return }
        if (slack > 3.5f) { phase = FishingPhase.LOST; phaseT = 0f; lostWhy = "It shook the hook"; hooked = null; f.keen = -3f; f.goalX = f.x + 8f; on(FishingEvent.SHAKE, 0f); return }
        if (f.x > reach + 12f) { phase = FishingPhase.LOST; phaseT = 0f; lostWhy = "It ran out all the line"; hooked = null; f.gone = true; on(FishingEvent.SNAP, 0f); return }
        if (f.x <= .6f) { phase = FishingPhase.LANDED; phaseT = 0f; landed = f; hooked = null; fish.remove(f); on(FishingEvent.LANDED, f.kg) }
    }
}
