package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
data class ZooState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    /** The animal on each card, laid out row by row. */
    val cards: List<Int> = emptyList(),
    val matched: List<Boolean> = emptyList(),
    /** Cards turned face up that are not a pair yet: none, one, or two that do not match. */
    val open: List<Int> = emptyList(),
    val turns: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    /** One child alone, or two taking turns on the same device. */
    val players: Int = 1,
    /** Whose turn it is with two players: 0 or 1. Finding a pair earns another go. */
    val turn: Int = 0,
    /** Pairs each player has found. */
    val found: List<Int> = listOf(0, 0),
    val seed: Int = 1
) {
    val isUsable get() = cards.size in 4..Zoo.MAX && cards.size % 2 == 0 && matched.size == cards.size && open.size <= 2 && open.all { it in cards.indices && !matched[it] } &&
        cards.groupingBy { it }.eachCount().values.all { it % 2 == 0 } && pace in 0..2 && players in 1..2 && turn in 0 until players && found.size == 2
}

/** What a tap did. */
enum class ZooTurn { Nothing, First, Pair, Miss }

object Zoo {
    const val MAX = 20
    const val ANIMALS = 16

    fun cardsFor(level: Int) = when (level) { 1 -> 4; 2, 3 -> 6; 4, 5 -> 8; 6 -> 10; 7, 8 -> 12; 9, 10 -> 16; else -> if (level % 3 == 0) 16 else 20 }
    fun cardsForPace(pace: Int, r: Random) = when (pace) { 0 -> listOf(4, 6, 8)[r.nextInt(3)]; 1 -> listOf(10, 12)[r.nextInt(2)]; else -> listOf(16, 20)[r.nextInt(2)] }

    /** Columns and rows for [n] cards in a space [aspect] wide for each unit tall, keeping the cards near square. */
    fun grid(n: Int, aspect: Float): Pair<Int, Int> {
        var best = n to 1; var score = Float.MAX_VALUE
        for (c in 1..n) { if (n % c != 0) continue; val r = n / c; val cell = minOf(aspect / c, 1f / (r * 1.2f)); val s = -cell; if (s < score) { score = s; best = c to r } }
        return best
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0, players: Int = 1): ZooState {
        val r = Random(seed); val n = if (endless) cardsForPace(pace, r) else cardsFor(level)
        val kinds = (0 until ANIMALS).shuffled(r).take(n / 2)
        val cards = (kinds + kinds).shuffled(r)
        return ZooState(level, endless, pace, cards, List(n) { false }, emptyList(), 0, done, 0, players.coerceIn(1, 2), 0, listOf(0, 0), seed)
    }

    /** Turns card [i]. A second card that does not match stays up until the next tap or until [settle] is called. */
    fun flip(s: ZooState, i: Int): Pair<ZooState, ZooTurn> {
        if (i !in s.cards.indices || s.matched[i]) return s to ZooTurn.Nothing
        // Two cards still showing after a miss: the next tap turns them back and starts afresh.
        val base = if (s.open.size >= 2) settle(s) else s
        if (i in base.open) return s to ZooTurn.Nothing
        if (base.open.isEmpty()) return base.copy(open = listOf(i)) to ZooTurn.First
        val j = base.open[0]
        return if (base.cards[j] == base.cards[i]) base.copy(open = emptyList(), matched = base.matched.toMutableList().also { it[i] = true; it[j] = true }, turns = base.turns + 1,
            found = base.found.toMutableList().also { it[base.turn] = it[base.turn] + 1 }) to ZooTurn.Pair
        else base.copy(open = listOf(j, i), turns = base.turns + 1) to ZooTurn.Miss
    }

    /** Turns two cards that did not match face down again; with two players the other one has a go. */
    fun settle(s: ZooState) = if (s.open.size >= 2) s.copy(open = emptyList(), turn = (s.turn + 1) % s.players) else s

    /** With two players: who found more pairs, or -1 for a draw. */
    fun winner(s: ZooState) = if (s.players < 2 || !won(s)) -1 else if (s.found[0] == s.found[1]) -1 else if (s.found[0] > s.found[1]) 0 else 1

    fun pairs(s: ZooState) = s.matched.count { it } / 2
    fun won(s: ZooState) = s.matched.all { it }

    /** Two cards that make a pair, the open one's partner first when one is up. */
    fun hint(s: ZooState): Pair<Int, Int>? {
        val one = s.open.singleOrNull(); if (one != null) return one to s.cards.indices.first { it != one && s.cards[it] == s.cards[one] }
        val i = s.cards.indices.firstOrNull { !s.matched[it] } ?: return null
        return i to s.cards.indices.first { it != i && s.cards[it] == s.cards[i] }
    }

    fun stars(s: ZooState) = 3

    fun next(s: ZooState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1, s.players).let { if (s.players == 2) it.copy(turn = (s.done + 1) % 2) else it }
}
