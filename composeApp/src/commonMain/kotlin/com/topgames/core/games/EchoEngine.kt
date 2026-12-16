package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Echo Lights: stones in a pond glow and sing in a row that grows by one each round. Repeat the row.
 * [phase] 0 the stones are showing the row, 1 the player's turn, 2 a wrong stone ended the run, 3 the row was matched.
 */
@Serializable
data class EchoState(
    val level: Int = 1,
    val endless: Boolean = false,
    val seed: Int = 1,
    val pads: Int = 4,
    val length: Int = Echo.Start,
    val input: Int = 0,
    val phase: Int = 0,
    val wrong: Int = -1,
    val score: Int = 0,
    val best: Int = 0,
    val replays: Int = 1,
    val settled: Boolean = false,
)

object Echo {
    const val Start = 2
    val Symbols = listOf("moon", "leaf", "star", "wave", "sun", "heart")

    /** The row length a level asks for. It grows by one every two levels. */
    fun goal(level: Int) = minOf(4 + (level - 1) / 2, 16)
    fun pads(level: Int, endless: Boolean = false) = if (endless || level >= 10) 6 else 4
    /** Milliseconds from one light to the next while the row is shown; a little quicker as levels and rows grow. */
    fun step(s: EchoState) = maxOf(300, 640 - (if (s.endless) 8 else minOf(s.level, 30)) * 9 - s.length * 12)

    fun new(level: Int) = EchoState(level = level, seed = levelSeed(level, 919), pads = pads(level))
    fun endless(seed: Int) = EchoState(endless = true, seed = seed, pads = 6)

    /** The stone at place [i] of the row. The row only ever grows: earlier places never change. Never three of one stone in a row. */
    fun stone(s: EchoState, i: Int): Int {
        val r = Random(s.seed * 7919 + 17); var prev = -1; var before = -1; var cur = 0
        for (j in 0..i) { var x = r.nextInt(s.pads); if (x == prev && x == before) x = (x + 1) % s.pads; before = prev; prev = x; cur = x }
        return cur
    }
    fun row(s: EchoState) = List(s.length) { stone(s, it) }

    fun shown(s: EchoState) = if (s.phase == 0) s.copy(phase = 1, input = 0) else s

    /** Any stone may be tapped on the player's turn. The right one carries on; a wrong one ends the run. */
    fun tap(s: EchoState, pad: Int): EchoState {
        if (s.phase != 1 || s.settled || pad !in 0 until s.pads) return s
        if (pad != stone(s, s.input)) return s.copy(phase = 2, wrong = pad)
        val got = s.input + 1
        return if (got < s.length) s.copy(input = got)
        else s.copy(input = got, phase = 3, score = s.score + s.length * 10, best = maxOf(s.best, s.length))
    }

    /** Shows the whole row again; the player starts it from the beginning. */
    fun replay(s: EchoState) = if (s.phase == 1 && s.replays > 0) s.copy(phase = 0, input = 0, replays = s.replays - 1) else s

    fun won(s: EchoState) = !s.endless && s.phase == 3 && s.length >= goal(s.level)
    fun lost(s: EchoState) = s.phase == 2

    /** The next round: the row grows by one. In Endless a replay comes back every five rounds. */
    fun next(s: EchoState): EchoState {
        if (s.phase != 3 || won(s)) return s
        val more = if (s.endless && (s.length + 1) % 5 == 0) 1 else 0
        return s.copy(length = s.length + 1, input = 0, phase = 0, replays = minOf(2, s.replays + more))
    }

    /** A new run in Endless after a wrong stone, keeping the best. */
    fun again(s: EchoState, seed: Int) = endless(seed).copy(best = s.best)

    fun stars(s: EchoState) = if (s.replays > 0) 3 else 2
    fun praise(s: EchoState) = if (s.replays > 0) "Perfect echo!" else "Well echoed!"
}
