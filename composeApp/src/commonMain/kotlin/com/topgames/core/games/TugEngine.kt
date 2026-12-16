package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/*
 * Tug of war. The rope runs left to right; [TugPull.at] is where its ribbon is, in metres, 0 over the middle of the mud.
 * Team 0 pulls to the left (negative), team 1 to the right. A team wins the round when the ribbon reaches its own line
 * at [Tug.LINE], or is ahead when the [Tug.ROUND] seconds run out. Best of three rounds.
 * Every tap is a heave. Taps come in faster than about four a second grow weaker, and the first tap near each beat of
 * the drum counts [Tug.BEAT_BONUS] times, so a steady rhythm pulls harder than a frantic one.
 * The round itself is not saved: after a break it starts again.
 */

@Serializable
data class TugState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val round: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1) {
    val winner get() = if (mine >= Tug.WINS) 0 else if (theirs >= Tug.WINS) 1 else -1
}

object Tug {
    const val WINS = 2
    const val LINE = 1.6f
    const val ROUND = 20f
    const val BEAT = .42f
    const val WINDOW = .075f
    const val BEAT_BONUS = 2.2f
    const val DT = 1f / 120f
    fun point(s: TugState, by: Int) = if (by < 0) s.copy(round = s.round + 1) else s.copy(mine = s.mine + if (by == 0) 1 else 0, theirs = s.theirs + if (by == 1) 1 else 0, round = s.round + 1)
    fun next(s: TugState) = s.copy(mine = 0, theirs = 0, round = s.round + 1, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: TugState) = if (s.theirs == 0) 3 else 2
    /** The computer team's taps a second and how well it keeps to the beat, by level. */
    fun botRate(level: Int) = 2.6f + 3.2f * (1f - exp(-(level - 1) / 14f))
    fun botRhythm(level: Int) = .1f + .65f * (1f - exp(-(level - 1) / 14f))
}

enum class TugEvent { HEAVE, BEAT_HEAVE, BEAT, WIN }

class TugPull(seed: Int = 1) {
    var at = 0f; var v = 0f; var time = 0f; var winner = -1; var endAt = 0f
    /** Each team's last tap, its pulling just now (for the picture) and whether this beat's bonus is used. */
    val last = floatArrayOf(-9f, -9f); val effort = floatArrayOf(0f, 0f); private val beatUsed = intArrayOf(-1, -1); val heaves = intArrayOf(0, 0); val onBeat = intArrayOf(0, 0)
    private var lastBeat = -1; private val rng = Random(seed)

    /** How far into the beat we are, -[Tug.BEAT]/2 .. [Tug.BEAT]/2, 0 on the beat. */
    fun beatOff(t: Float = time): Float { val k = t / Tug.BEAT; return (k - kotlin.math.round(k)) * Tug.BEAT }
    fun beatIndex(t: Float = time) = kotlin.math.round(t / Tug.BEAT).toInt()

    /** A tap by [team]: returns whether it landed on the beat. */
    fun tap(team: Int, on: (TugEvent, Int) -> Unit = { _, _ -> }): Boolean {
        if (winner >= 0) return false
        val gap = time - last[team]; last[team] = time
        var p = (gap / .24f).coerceIn(.3f, 1f)
        val near = abs(beatOff()) < Tug.WINDOW; val idx = beatIndex()
        val bonus = near && beatUsed[team] != idx; if (bonus) { beatUsed[team] = idx; p *= Tug.BEAT_BONUS; onBeat[team]++ }
        heaves[team]++
        val dir = if (team == 0) -1f else 1f
        v += dir * p * .135f; effort[team] = min(1.4f, effort[team] + .45f * p)
        on(if (bonus) TugEvent.BEAT_HEAVE else TugEvent.HEAVE, team); return bonus
    }

    fun step(dt: Float, on: (TugEvent, Int) -> Unit = { _, _ -> }) {
        time += dt
        val b = beatIndex(time); if (time >= 0f && b != lastBeat && abs(beatOff()) < dt) { lastBeat = b; on(TugEvent.BEAT, b) }
        if (winner >= 0) { v *= exp(-3f * dt); at += v * dt; return }
        // Both teams lean back all the time; the rope only moves when one heaves harder. Friction of feet in the grass.
        v *= exp(-2.4f * dt); at += v * dt
        for (i in 0..1) effort[i] = max(0f, effort[i] - dt * 1.6f)
        if (at <= -Tug.LINE) { winner = 0; endAt = time; on(TugEvent.WIN, 0) }
        else if (at >= Tug.LINE) { winner = 1; endAt = time; on(TugEvent.WIN, 1) }
        else if (time >= Tug.ROUND) { winner = if (at < -.02f) 0 else if (at > .02f) 1 else 2; endAt = time; on(TugEvent.WIN, winner) }
    }
}

/** The computer team: taps at a rate, with some of them aimed at the beat. */
class TugBot(private val team: Int, private val rate: Float, private val rhythm: Float, seed: Int) {
    private val rng = Random(seed); private var next = .3f
    fun drive(p: TugPull, on: (TugEvent, Int) -> Unit = { _, _ -> }) {
        if (p.winner >= 0 || p.time < next) return
        p.tap(team, on)
        // Plan the next tap: on the next beat sometimes, otherwise at its own pace with a little wobble.
        val gap = 1f / rate * (.75f + rng.nextFloat() * .5f)
        next = if (rng.nextFloat() < rhythm) { val b = (p.beatIndex(p.time + gap) * Tug.BEAT); max(p.time + .1f, b + (rng.nextFloat() - .5f) * .1f) } else p.time + gap
    }
}
