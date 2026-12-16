package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** The kinds of things on a fidget board, and how many places each can be in (0: it just turns or clicks, no places). */
enum class FidgetKind(val word: String, val places: Int) {
    TOGGLE("switch", 2), ROCKER("rocker", 2), BUTTON("button", 2), CLICKER("pen clicker", 2), DIAL("dial", 8), SLIDER("slider", 5), SPINNER("spinner", 0), KEY("key", 0)
}

@Serializable
data class FidgetState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val board: Int = 0,
    val values: List<Int> = emptyList(),
    /** What each control should be set to for the pattern; -1 means it does not matter. */
    val target: List<Int> = emptyList(),
    val done: Int = 0,
    val goal: Int = 2,
    val hints: Int = 0,
    val touches: Int = 0,
    val spins: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = board in 0 until FidgetBoard.Boards.size && values.size == FidgetBoard.kinds(board).size && target.size == values.size &&
        values.indices.all { i -> val p = FidgetBoard.kinds(board)[i].places; if (p == 0) true else values[i] in 0 until p && target[i] in -1 until p }
}

object FidgetBoard {
    val BoardNames = listOf("Walnut", "Pastel", "Studio")
    val Boards = listOf(
        listOf(FidgetKind.TOGGLE, FidgetKind.TOGGLE, FidgetKind.DIAL, FidgetKind.SLIDER, FidgetKind.BUTTON, FidgetKind.BUTTON, FidgetKind.ROCKER, FidgetKind.SPINNER),
        listOf(FidgetKind.BUTTON, FidgetKind.BUTTON, FidgetKind.BUTTON, FidgetKind.CLICKER, FidgetKind.SLIDER, FidgetKind.DIAL, FidgetKind.TOGGLE, FidgetKind.KEY),
        listOf(FidgetKind.DIAL, FidgetKind.DIAL, FidgetKind.SLIDER, FidgetKind.SLIDER, FidgetKind.TOGGLE, FidgetKind.ROCKER, FidgetKind.BUTTON, FidgetKind.SPINNER)
    )
    fun kinds(board: Int) = Boards[board.mod(Boards.size)]
    /** Where each control sits, column then row, on a board two wide and four tall. */
    fun slot(i: Int) = (i % 2) to (i / 2)

    fun boardFor(level: Int) = ((level - 1) / 3) % Boards.size
    fun goalFor(level: Int) = if (level <= 2) 2 else if (level < 10) 3 else 4
    fun sizeFor(level: Int) = (2 + (level - 1) / 3).coerceAtMost(6)
    fun sizeForPace(pace: Int) = when (pace) { 0 -> 2; 1 -> 4; else -> 6 }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, board: Int = -1): FidgetState {
        val b = if (board >= 0) board else if (endless) 0 else boardFor(level)
        val s = FidgetState(level, endless, pace, b, values = List(kinds(b).size) { 0 }, target = List(kinds(b).size) { -1 }, goal = if (endless) 0 else goalFor(level), seed = seed)
        return nextPattern(s)
    }

    /** A new pattern: a few controls (more as levels rise) must be moved to new places. */
    fun nextPattern(s: FidgetState): FidgetState {
        val rng = Random(s.seed * 31 + s.done * 977 + s.level * 7); val ks = kinds(s.board)
        val settable = ks.indices.filter { ks[it].places > 0 }.shuffled(rng)
        val n = (if (s.endless) sizeForPace(s.pace) else sizeFor(s.level)).coerceAtMost(settable.size)
        val t = MutableList(ks.size) { -1 }
        for (i in settable.take(n)) { val p = ks[i].places; var v: Int; do { v = rng.nextInt(p) } while (v == s.values[i]); t[i] = v }
        return s.copy(target = t)
    }

    fun matched(s: FidgetState) = s.values.indices.count { s.target[it] >= 0 && s.values[it] == s.target[it] }
    fun needed(s: FidgetState) = s.target.count { it >= 0 }
    fun patternDone(s: FidgetState) = needed(s) > 0 && matched(s) == needed(s)

    /** Control [i] was set to [v] (switches flip, dials and sliders land on a place). */
    fun set(s: FidgetState, i: Int, v: Int): FidgetState {
        val k = kinds(s.board).getOrNull(i) ?: return s
        if (k.places == 0) return s.copy(touches = s.touches + 1)
        val nv = v.mod(k.places); if (nv == s.values[i]) return s
        return s.copy(values = s.values.toMutableList().also { it[i] = nv }, touches = s.touches + 1)
    }
    fun flip(s: FidgetState, i: Int) = set(s, i, (s.values.getOrNull(i) ?: 0) + 1)
    fun spun(s: FidgetState, turns: Int) = s.copy(spins = s.spins + turns)

    /** After a finished pattern: count it, then the level is done or the next pattern comes. */
    fun advance(s: FidgetState): FidgetState { val n = s.copy(done = s.done + 1); return if (won(n)) n else nextPattern(n) }
    fun won(s: FidgetState) = !s.endless && s.goal > 0 && s.done >= s.goal
    fun stars(s: FidgetState) = (3 - s.hints).coerceIn(1, 3)

    fun place(k: FidgetKind, v: Int): String = when (k) {
        FidgetKind.TOGGLE, FidgetKind.ROCKER -> if (v == 1) "on" else "off"
        FidgetKind.BUTTON -> if (v == 1) "lit" else "dark"
        FidgetKind.CLICKER -> if (v == 1) "clicked in" else "out"
        FidgetKind.DIAL -> "${v + 1}"
        FidgetKind.SLIDER -> listOf("the bottom", "low", "the middle", "high", "the top")[v]
        else -> ""
    }
    fun where(i: Int): String { val (c, r) = slot(i); return (if (c == 0) "left" else "right") + " " + listOf("in the top row", "in row two", "in row three", "in the bottom row")[r] }
    private fun named(i: Int, thing: String): String { val (c, r) = slot(i); return (if (c == 0) "left " else "right ") + thing + " " + listOf("in the top row", "in row two", "in row three", "in the bottom row")[r] }

    /** The next control to change, and how, in one plain sentence. */
    fun hint(s: FidgetState): Pair<Int, String>? {
        val ks = kinds(s.board); val i = s.values.indices.firstOrNull { s.target[it] >= 0 && s.values[it] != s.target[it] } ?: return null
        val k = ks[i]; val v = s.target[i]
        val how = when (k) {
            FidgetKind.DIAL -> "Turn the ${named(i, "dial")} to ${v + 1}."
            FidgetKind.SLIDER -> "Slide the ${named(i, "slider")} to ${place(k, v)}."
            FidgetKind.BUTTON -> "Press the ${named(i, "button")} so it is ${place(k, v)}."
            FidgetKind.CLICKER -> "Click the ${named(i, "pen")} so it is ${place(k, v)}."
            else -> "Flip the ${named(i, k.word)} ${place(k, v)}."
        }
        return i to how
    }
}
