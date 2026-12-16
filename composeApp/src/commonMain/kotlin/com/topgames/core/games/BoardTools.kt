package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// Rules-side helpers every board game shares. The drawing side is ui/games/BoardKit.kt.
//
// How to use
//   Dice      val (face, next) = FairDice.roll(state.seed)      keep `next` in the state, so a saved game goes on with the same luck
//             val (a, b, next) = FairDice.two(state.seed)
//   Tally     keep one in the state for "Endless" and "Two players": tally.youWon(), tally.theyWon(), tally.drawn()
//   SearchClock(ms)   stop a search in time: if (clock.late()) return ...
//   rise(level, 1 to .5f, 10 to .05f, 20 to 0f)    a value that changes gently with the level

/** Dice whose numbers are decided by a seed kept in the game's state. The picture only shows what was decided here. */
object FairDice {
    data class One(val face: Int, val next: Int)
    data class Two(val a: Int, val b: Int, val next: Int)

    /** Stirs the seed well, so neighbouring seeds give unrelated throws. */
    private fun stir(seed: Int): Int { var x = seed * -0x61c88647; x = (x xor (x ushr 16)) * -0x7a143589; x = (x xor (x ushr 13)) * -0x3d4d51cb; return x xor (x ushr 16) }

    fun roll(seed: Int): One { val rng = Random(stir(seed)); return One(rng.nextInt(1, 7), rng.nextInt()) }
    fun two(seed: Int): Two { val rng = Random(stir(seed)); return Two(rng.nextInt(1, 7), rng.nextInt(1, 7), rng.nextInt()) }
    /** Any other fair choice from the same seed: 0 until [n], and the seed to keep. */
    fun pick(seed: Int, n: Int): One { val rng = Random(stir(seed)); return One(rng.nextInt(n), rng.nextInt()) }
}

/** Rounds won in a row of games. `you` is the player (or the first player), `they` the computer (or the second). */
@Serializable
data class Tally(val you: Int = 0, val they: Int = 0, val draws: Int = 0, val row: Int = 0) {
    val rounds get() = you + they + draws
    fun youWon() = copy(you = you + 1, row = row + 1)
    fun theyWon() = copy(they = they + 1, row = 0)
    fun drawn() = copy(draws = draws + 1)
}

/** Lets a search stop in time on any phone. [stop] is asked as well, so leaving the game ends the work at once. */
class SearchClock(private val ms: Int, private val stop: () -> Boolean = { false }) {
    private val start: TimeMark = TimeSource.Monotonic.markNow()
    val spent: Long get() = start.elapsedNow().inWholeMilliseconds
    fun late(): Boolean = spent >= ms * patience || stop()
    companion object {
        /** Stretches every search clock; 1 in the app. Strength tests on a busy computer raise it so time limits do not blur the levels. */
        var patience = 1f
    }
}

/** A value that rises (or falls) evenly between the given levels and stays level after the last. */
fun rise(level: Int, vararg points: Pair<Int, Float>): Float {
    if (level <= points.first().first) return points.first().second
    for (i in 1 until points.size) { val (b, vb) = points[i]; val (a, va) = points[i - 1]; if (level <= b) return va + (vb - va) * (level - a) / (b - a) }
    return points.last().second
}
