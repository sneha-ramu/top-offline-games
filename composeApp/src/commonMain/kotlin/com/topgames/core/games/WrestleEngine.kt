package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/*
 * Arm Wrestle. Two hands locked over the table: [WrestleBout.angle] 0 is upright, +1 is the far hand pinned (player 0 wins),
 * -1 the near hand pinned. Each tap pushes. A ring closes round each player's tap pad once a beat: a tap as it closes is a
 * power tap. Pushing tires the arm; a short rest brings strength back. A bout is first to two pinned rounds.
 */

@Serializable
data class WrestleState(
    val level: Int, val endless: Boolean = false, val two: Boolean = false, val seed: Int = 1,
    val rounds: List<Int> = listOf(0, 0), val bout: Int = 0, val streak: Int = 0, val best: Int = 0, val wins: List<Int> = listOf(0, 0)
) {
    val winner get() = if (rounds[0] >= Wrestle.TO_WIN) 0 else if (rounds[1] >= Wrestle.TO_WIN) 1 else -1
}

object Wrestle {
    const val TO_WIN = 2
    const val BEAT = .9f
    const val WINDOW = .13f
    val Rivals = listOf("Big Bo", "Iron Ida", "Mighty Mo", "Rocky Rae", "Titan Tess", "Bear Bruno", "Steel Sam", "Granite Gus", "Thunder Thea", "Boulder Bea", "Hammer Hal", "Atlas Ana")

    fun new(level: Int, seed: Int, endless: Boolean = false, two: Boolean = false) = WrestleState(level, endless, two, seed)
    fun strength(s: WrestleState) = s.level + if (s.endless) s.bout else 0
    fun skill(strength: Int) = 1f - exp(-(strength - 1) / 14f)
    fun rival(s: WrestleState) = Rivals[(strength(s) - 1 + s.seed % 3).mod(Rivals.size)]

    fun round(s: WrestleState, winner: Int) = s.copy(rounds = s.rounds.mapIndexed { i, v -> v + if (i == winner) 1 else 0 })
    /** After a bout: the next one, with the count carried on. */
    fun next(s: WrestleState, seed: Int): WrestleState {
        val w = s.winner
        return if (s.two) s.copy(rounds = listOf(0, 0), wins = s.wins.mapIndexed { i, v -> v + if (i == w) 1 else 0 }, seed = seed, bout = s.bout + 1)
        else { val streak = if (w == 0) s.streak + 1 else 0; s.copy(rounds = listOf(0, 0), bout = s.bout + 1, streak = streak, best = max(s.best, streak), seed = seed) }
    }
    fun stars(s: WrestleState) = if (s.rounds[1] == 0) 3 else 2
}

class WrestleBout(val goAt: Float = 3f, seed: Int = 1) {
    var t = 0f; var angle = 0f; var speed = 0f
    val push = FloatArray(2); val stamina = floatArrayOf(1f, 1f); val lastTap = FloatArray(2) { -9f }
    /** Where each player's beat is: the ring closes when this reaches 1. */
    val beat = floatArrayOf(0f, .45f)
    val powerAt = FloatArray(2) { -9f }; val taps = IntArray(2); val powers = IntArray(2)
    var winner = -1; var wonAt = 0f
    private val rng = Random(seed)
    val going get() = t >= goAt && winner < 0

    /** Shared by the ring highlight and scoring, including the grace period just after the beat. */
    fun onBeat(who: Int): Boolean = beat[who] > 1f - Wrestle.WINDOW / Wrestle.BEAT ||
        beat[who] < Wrestle.WINDOW * .5f / Wrestle.BEAT

    /** A tap by [who]: 2 for a power tap, 1 for a plain one, 0 when it does nothing. */
    fun tap(who: Int): Int {
        if (!going) return 0
        if (t - lastTap[who] < .05f) return 0
        val on = onBeat(who)
        val k = (if (on) 2.1f else 1f) * (.30f + .70f * stamina[who])
        push[who] += k
        stamina[who] = max(0f, stamina[who] - if (on) .012f else .02f)
        lastTap[who] = t; taps[who]++
        if (on) { powers[who]++; powerAt[who] = t }
        return if (on) 2 else 1
    }

    fun step(dt: Float) {
        t += dt
        for (i in 0..1) {
            beat[i] = (beat[i] + dt / Wrestle.BEAT) % 1f
            push[i] *= exp(-dt * 2.2f)
            val rest = t - lastTap[i] > .35f
            stamina[i] = min(1f, stamina[i] + dt * (if (rest) .24f else .03f))
        }
        if (!going) { speed *= exp(-dt * 4f); return }
        // The one being pressed down finds it harder to come back.
        val a = angle
        val f0 = push[0] * (if (a < 0f) 1f - .35f * -a else 1f); val f1 = push[1] * (if (a > 0f) 1f - .35f * a else 1f)
        val goal = (f0 - f1) * .3f
        speed += (goal - speed) * min(1f, dt * 6f)
        angle = (angle + speed * dt).coerceIn(-1f, 1f)
        if (abs(angle) >= 1f) { winner = if (angle > 0f) 0 else 1; wonAt = t }
    }
}

/** The computer's arm: taps at its own pace, aims at the closing ring more often when stronger, rests when tired. */
class WrestleBot(val who: Int, val skill: Float, seed: Int) {
    private val rng = Random(seed)
    private var next = 0f; private var resting = 0f
    val rate = 3.0f + 4.5f * skill
    val aim = .1f + .5f * skill
    fun drive(b: WrestleBout) {
        if (!b.going) { next = b.goAt + .15f + rng.nextFloat() * .3f; return }
        if (b.t < resting) return
        if (b.stamina[who] < .18f + .1f * (1f - skill)) { resting = b.t + .5f + .5f * rng.nextFloat(); return }
        if (b.t < next) return
        // A strong arm waits for the ring when it is near.
        val ring = b.beat[who]; val toClose = (1f - ring) * Wrestle.BEAT
        if (rng.nextFloat() < aim && toClose < .22f && toClose > .02f) { next = b.t + toClose; return }
        b.tap(who); next = b.t + (1f / rate) * (.75f + .5f * rng.nextFloat())
    }
}
