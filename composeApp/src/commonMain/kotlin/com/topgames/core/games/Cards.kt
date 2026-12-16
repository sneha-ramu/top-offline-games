package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

/**
 * One playing card. [id] is unique on the table, also when several packs are mixed: `pack * 52 + suit * 13 + rank - 1`.
 * Saves as a plain number. Use [Cards] to make, shuffle and store whole packs.
 */
@Serializable
@JvmInline
value class Card(val id: Int) {
    /** 0 spades, 1 hearts, 2 clubs, 3 diamonds: odd suits are red. */
    val suit: Int get() = id % 52 / 13
    /** 1 ace, 11 jack, 12 queen, 13 king. */
    val rank: Int get() = id % 13 + 1
    val red: Boolean get() = suit % 2 == 1
    /** Which of the 52 pictures it shows. */
    val face: Int get() = id % 52
    val words: String get() = "${Cards.rankWord(rank)} of ${Cards.SuitWords[suit]}"
    /** Short name such as `QH` or `TS`, for tests and logs. */
    override fun toString(): String = "${"A23456789TJQK"[rank - 1]}${"SHCD"[suit]}"
}

object Cards {
    const val SPADES = 0; const val HEARTS = 1; const val CLUBS = 2; const val DIAMONDS = 3
    val SuitWords = listOf("spades", "hearts", "clubs", "diamonds")

    fun rankWord(rank: Int) = when (rank) { 1 -> "ace"; 11 -> "jack"; 12 -> "queen"; 13 -> "king"; else -> "$rank" }
    fun rankSign(rank: Int) = when (rank) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank" }
    fun of(rank: Int, suit: Int, pack: Int = 0) = Card(pack * 52 + suit * 13 + rank - 1)

    /** `of("QH")`, or several: `list("QH TS 4D")`. For tests, guides and covers. */
    fun of(short: String) = of("A23456789TJQK".indexOf(short[0]) + 1, "SHCD".indexOf(short[1]))
    fun list(short: String) = short.split(" ").filter { it.isNotEmpty() }.map { of(it) }

    /** All cards of [packs] packs, in order. Give [suits] for fewer suits: `deck(8, listOf(SPADES))` is one-suit Spider. */
    fun deck(packs: Int = 1, suits: List<Int> = listOf(0, 1, 2, 3)): List<Card> = List(packs) { p -> suits.flatMap { s -> (1..13).map { of(it, s, p) } } }.flatten()

    /** The same [seed] gives the same order on every phone and in every version. */
    fun shuffled(cards: List<Card>, seed: Long): List<Card> {
        val r = CardRandom(seed); val a = cards.toMutableList()
        for (i in a.lastIndex downTo 1) { val k = r.next(i + 1); val t = a[i]; a[i] = a[k]; a[k] = t }
        return a
    }

    /** Cards as a short text and back, for long undo histories. */
    fun pack(cards: List<Card>): String = buildString(cards.size) { for (c in cards) append((0x100 + c.id).toChar()) }
    fun unpack(text: String): List<Card> = text.map { Card(it.code - 0x100) }
}

/** A small random number maker whose whole memory is [state], so a game can save it and go on with the same luck. */
class CardRandom(var state: Long) {
    fun bits(): Long { state += -0x61c8864680b583ebL; var z = state; z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L; z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L; return z xor (z ushr 31) }
    /** 0 until [n], every number equally likely. */
    fun next(n: Int): Int { val m = Long.MAX_VALUE - Long.MAX_VALUE % n; while (true) { val v = bits() ushr 1; if (v < m) return (v % n).toInt() } }
}
