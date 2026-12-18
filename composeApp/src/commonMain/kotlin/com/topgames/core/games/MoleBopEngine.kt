package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Mole Bop: cheeky moles pop out of holes in a garden; tap one while it is up to bop it back down with a squeaky mallet.
 * The bunny is a friend: leave it be. Hard-hat moles need two bops (the first knocks the hat off), golden moles are worth
 * more, and a run of bops without a slip builds a combo that multiplies the points.
 * A level is a number of moles to bop; moles that get away and bunny bops only cost stars, never the level. Endless keeps
 * five carrots in the bed: every mole that gets away, and every bunny bopped, takes one; the run ends with the last.
 * Everything that happens is decided here, before it is drawn.
 */
@Serializable data class MoleHole(
    /** [MoleRules.NONE], [MoleRules.MOLE], [MoleRules.HAT], [MoleRules.GOLD] or [MoleRules.BUNNY]. */
    val kind: Int = 0,
    /** Seconds since it began to rise. */
    val t: Float = 0f,
    /** Seconds it stays fully up. */
    val stay: Float = 1f,
    /** Bops still needed. */
    val hp: Int = 1,
    /** Seconds since it was bopped, or below 0 when it was not. */
    val hit: Float = -1f,
    val id: Int = 0
)

@Serializable data class MoleState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val holes: List<MoleHole> = emptyList(),
    val time: Float = 0f, val nextAt: Float = .6f, val spawned: Int = 0,
    val bopped: Int = 0, val escaped: Int = 0, val bunnyBops: Int = 0, val whiffs: Int = 0,
    val combo: Int = 0, val bestCombo: Int = 0, val score: Int = 0, val carrots: Int = MoleRules.CARROTS
) {
    val isUsable get() = level >= 1 && holes.size == MoleRules.holes(level, endless) && time.isFinite() && carrots in 1..MoleRules.CARROTS &&
        (endless || bopped < MoleRules.goal(level))
    val slips get() = escaped + bunnyBops
}

enum class MoleEvent { UP, BOP, HAT_OFF, GOLD, BUNNY, WHIFF, AWAY, COMBO, CARROT, GOAL, OVER }
class MoleHappening(val event: MoleEvent, val hole: Int = -1, val points: Int = 0, val count: Int = 0)

object MoleRules {
    const val NONE = 0; const val MOLE = 1; const val HAT = 2; const val GOLD = 3; const val BUNNY = 4
    const val CARROTS = 5
    /** Seconds to rise out of the hole, and to sink back. */
    const val RISE = .16f
    /** Seconds a bopped mole stays dizzy before it drops. */
    const val DIZZY = .5f

    fun holes(level: Int, endless: Boolean) = if (endless) 9 else when { level <= 2 -> 6; level <= 7 -> 9; else -> 12 }
    fun goal(level: Int) = min(40, 10 + level * 2)
    fun new(level: Int, endless: Boolean, seed: Int) = MoleState(level, endless, if (endless) seed else level * 7919 + 13, List(holes(level, endless)) { MoleHole() })

    /** How hard it is now: rises with the level and through it, and with every mole bopped in Endless. */
    fun pace(s: MoleState) = if (s.endless) s.bopped / 6f else (s.level - 1) * .9f + s.bopped / goal(s.level).toFloat() * 1.6f
    fun stay(d: Float) = max(.58f, 1.5f - d * .055f)
    fun gap(d: Float) = max(.32f, 1.0f - d * .045f)
    fun crowd(d: Float, holes: Int) = min(holes / 2, 1 + (d / 2.6f).toInt())
    fun multiplier(combo: Int) = when { combo >= 20 -> 4; combo >= 10 -> 3; combo >= 5 -> 2; else -> 1 }
    fun points(kind: Int) = when (kind) { GOLD -> 50; HAT -> 15; else -> 10 }
    fun stars(s: MoleState) = when { s.slips <= 1 -> 3; s.slips <= 4 -> 2; else -> 1 }

    /** 0..1: how far out of its hole it is. */
    fun up(h: MoleHole): Float {
        if (h.kind == NONE) return 0f
        if (h.hit >= 0f) return if (h.hit < DIZZY) 1f else (1f - (h.hit - DIZZY) / RISE).coerceIn(0f, 1f)
        return when { h.t < RISE -> h.t / RISE; h.t < RISE + h.stay -> 1f; else -> (1f - (h.t - RISE - h.stay) / RISE).coerceIn(0f, 1f) }
    }
    /** Can it be bopped now? Only while a good part of it shows and it is not bopped already. */
    fun bopable(h: MoleHole) = h.kind != NONE && h.hit < 0f && up(h) > .3f
}

class MoleRun(start: MoleState) {
    var state = start; private set
    val events = ArrayList<MoleHappening>()
    var done = false; private set
    var over = false; private set
    val goal get() = MoleRules.goal(state.level)

    private fun rng(n: Int) = Random(state.seed * 31L + n * 7919L)

    fun step(dt: Float) {
        if (done || over) return
        var s = state
        val holes = s.holes.toMutableList()
        var escaped = s.escaped; var combo = s.combo; var carrots = s.carrots
        for (i in holes.indices) {
            val h = holes[i]; if (h.kind == MoleRules.NONE) continue
            val n = if (h.hit >= 0f) h.copy(hit = h.hit + dt) else h.copy(t = h.t + dt)
            val gone = if (n.hit >= 0f) n.hit >= MoleRules.DIZZY + MoleRules.RISE else n.t >= MoleRules.RISE * 2 + n.stay
            if (gone) {
                holes[i] = MoleHole()
                if (n.hit < 0f && n.kind != MoleRules.BUNNY) {
                    escaped++; combo = 0; events += MoleHappening(MoleEvent.AWAY, i)
                    if (s.endless) { carrots--; events += MoleHappening(MoleEvent.CARROT, i, count = carrots) }
                }
            } else holes[i] = n
        }
        var nextAt = s.nextAt; var spawned = s.spawned
        val time = s.time + dt
        if (time >= nextAt) {
            val d = MoleRules.pace(s)
            val free = holes.indices.filter { holes[it].kind == MoleRules.NONE }
            val busy = holes.count { it.kind != MoleRules.NONE && it.kind != MoleRules.BUNNY }
            val r = rng(spawned)
            if (free.isNotEmpty() && busy < MoleRules.crowd(d, holes.size)) {
                val at = free[r.nextInt(free.size)]
                val roll = r.nextFloat()
                val bunny = if (s.level >= 2 || s.endless) min(.2f, .07f + d * .012f) else 0f
                val hat = if (s.level >= 4 || s.endless && s.bopped >= 12) min(.24f, .06f + d * .012f) else 0f
                val gold = if (s.level >= 3 || s.endless) .06f else 0f
                val kind = when { roll < bunny -> MoleRules.BUNNY; roll < bunny + hat -> MoleRules.HAT; roll < bunny + hat + gold -> MoleRules.GOLD; else -> MoleRules.MOLE }
                val stay = MoleRules.stay(d) * (when (kind) { MoleRules.GOLD -> .7f; MoleRules.BUNNY -> 1.15f; MoleRules.HAT -> 1.25f; else -> 1f }) * (.85f + r.nextFloat() * .3f)
                holes[at] = MoleHole(kind, 0f, stay, if (kind == MoleRules.HAT) 2 else 1, -1f, spawned)
                spawned++; events += MoleHappening(MoleEvent.UP, at, count = kind)
                nextAt = time + MoleRules.gap(d) * (.75f + r.nextFloat() * .5f)
            } else nextAt = time + .12f
        }
        s = s.copy(holes = holes, time = time, nextAt = nextAt, spawned = spawned, escaped = escaped, combo = combo, carrots = carrots)
        state = s
        if (s.endless && s.carrots <= 0) { over = true; events += MoleHappening(MoleEvent.OVER, count = s.score) }
    }

    /** A tap on hole [i]: bops what is there, if it is up. A tap on an empty hole, or the grass ([i] < 0), is a whiff. */
    fun bop(i: Int) {
        if (done || over) return
        val s = state
        val h = s.holes.getOrNull(i)
        if (h == null || !MoleRules.bopable(h)) { state = s.copy(combo = 0, whiffs = s.whiffs + 1); events += MoleHappening(MoleEvent.WHIFF, i); return }
        val holes = s.holes.toMutableList()
        when {
            h.kind == MoleRules.BUNNY -> {
                holes[i] = h.copy(hit = 0f)
                val carrots = if (s.endless) s.carrots - 1 else s.carrots
                state = s.copy(holes = holes, combo = 0, bunnyBops = s.bunnyBops + 1, carrots = carrots)
                events += MoleHappening(MoleEvent.BUNNY, i)
                if (s.endless) { events += MoleHappening(MoleEvent.CARROT, i, count = carrots); if (carrots <= 0) { over = true; events += MoleHappening(MoleEvent.OVER, count = s.score) } }
            }
            h.kind == MoleRules.HAT && h.hp > 1 -> {
                // The hat flies off; the mole ducks a little and stays up a moment longer.
                holes[i] = h.copy(hp = 1, t = min(h.t, MoleRules.RISE + h.stay * .5f), stay = h.stay + .25f)
                state = s.copy(holes = holes); events += MoleHappening(MoleEvent.HAT_OFF, i)
            }
            else -> {
                holes[i] = h.copy(hit = 0f, hp = 0)
                val combo = s.combo + 1; val mult = MoleRules.multiplier(combo); val pts = MoleRules.points(h.kind) * mult
                val bopped = s.bopped + 1
                state = s.copy(holes = holes, bopped = bopped, combo = combo, bestCombo = max(s.bestCombo, combo), score = s.score + pts)
                events += MoleHappening(if (h.kind == MoleRules.GOLD) MoleEvent.GOLD else MoleEvent.BOP, i, pts, combo)
                if (combo == 5 || combo == 10 || combo == 20 || combo > 20 && combo % 10 == 0) events += MoleHappening(MoleEvent.COMBO, i, count = combo)
                if (!s.endless && bopped >= goal) { done = true; events += MoleHappening(MoleEvent.GOAL, count = state.score) }
            }
        }
    }

    fun toState() = state
}
