package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.pow

/**
 * Three peaks of 28 cards, from the top row down: 3, 6, 9 and 10. [gone] has one bit for every card already taken. [stock] is dealt from its end, the last card
 * of [waste] counts. A wild card fits everything, and everything fits on it.
 */
@Serializable
data class TripeaksState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0, val peaks: List<Card>, val gone: Int = 0, val stock: List<Card>, val waste: List<Card>,
    val wilds: Int = 1, val streak: Int = 0, val longest: Int = 0, val score: Int = 0, val extras: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val total: Int = 0, val past: List<String> = emptyList()
) {
    val left: Int get() = 28 - gone.countOneBits()
}

object Tripeaks {
    /** Moves are the number of a card in the peaks, or one of these. */
    const val TURN = -1; const val WILD = -2; const val EXTRA = -3
    /** So many cards in a row earn a wild card. */
    const val EARN = 6; const val MOST_WILDS = 3
    private const val ALL = (1 shl 28) - 1
    const val WILD_ID = 1040

    /** Row and place of each card; places count in half cards from the left. */
    val Row = IntArray(28) { if (it < 3) 0 else if (it < 9) 1 else if (it < 18) 2 else 3 }
    val Half = IntArray(28) { when { it < 3 -> 3 + it * 6; it < 9 -> (it - 3).let { j -> 2 + j * 2 + j / 2 * 2 }; it < 18 -> 1 + (it - 9) * 2; else -> (it - 18) * 2 } }
    /** The two cards lying on each card, as bits. */
    val Over = IntArray(28) { i -> if (Row[i] == 3) 0 else (0..27).filter { Row[it] == Row[i] + 1 && kotlin.math.abs(Half[it] - Half[i]) == 1 }.fold(0) { a, b -> a or (1 shl b) } }

    /** Easy deals first, harder ones soon after; from level 40 on a mix for ever. */
    private fun place(k: Int, size: Int) = if (k < 40) (size * .9 * (k / 40.0).pow(.6)).toInt().coerceIn(0, size - 1) else size / 3 + CardRandom(k * 7919L).next(size - size / 3)

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0, total: Int = 0): TripeaksState {
        val list = TripeaksDeals.all; val at = if (endless) CardRandom(deal * 43L + 11).next(list.size) else place(deal, list.size)
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(), list[at].toLong()), deal), level, endless, deal, wins, total)
    }
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, wins: Int = 0, total: Int = 0) = TripeaksState(level, endless, deal, pack.take(28), stock = pack.subList(29, 52), waste = listOf(pack[28]), wins = wins, total = total)

    fun isWild(c: Card) = c.id >= WILD_ID
    fun won(s: TripeaksState) = s.gone == ALL
    fun open(s: TripeaksState, i: Int) = s.gone shr i and 1 == 0 && Over[i] and s.gone.inv() == 0
    fun fits(a: Card, b: Card): Boolean { if (isWild(a) || isWild(b)) return true; val d = kotlin.math.abs(a.rank - b.rank); return d == 1 || d == 12 }
    fun allowed(s: TripeaksState, m: Int) = !won(s) && when (m) { TURN -> s.stock.isNotEmpty(); WILD -> s.wilds > 0 && !isWild(s.waste.last()); EXTRA -> stuck(s); else -> m in 0..27 && open(s, m) && fits(s.peaks[m], s.waste.last()) }
    /** No card fits, the pack is empty and there is no wild card. */
    fun stuck(s: TripeaksState) = !won(s) && s.stock.isEmpty() && s.wilds == 0 && (0..27).none { open(s, it) && fits(s.peaks[it], s.waste.last()) }

    /** What taking a card is worth now: more with every card in a row. */
    fun worth(streak: Int) = 10 * minOf(streak, 20)
    fun play(s: TripeaksState, m: Int): TripeaksState {
        val t = s.copy(past = s.past + pack(s))
        return when (m) {
            TURN -> t.copy(stock = s.stock.dropLast(1), waste = s.waste + s.stock.last(), streak = 0)
            WILD -> t.copy(wilds = s.wilds - 1, waste = s.waste + Card(WILD_ID + s.waste.count { isWild(it) }))
            EXTRA -> { val spare = s.waste.dropLast(1).filterNot { isWild(it) }; val five = Cards.shuffled(spare, s.deal * 31L + s.extras).take(5); t.copy(stock = five, waste = s.waste.filter { it !in five }, streak = 0, extras = s.extras + 1) }
            else -> {
                val gone = s.gone or (1 shl m); val streak = s.streak + 1; val peak = if (m < 3) 100 else 0; val end = if (gone == ALL) 50 * s.stock.size else 0
                t.copy(gone = gone, waste = s.waste + s.peaks[m], streak = streak, longest = maxOf(s.longest, streak), wilds = if (streak % EARN == 0) minOf(MOST_WILDS, s.wilds + 1) else s.wilds, score = s.score + worth(streak) + peak + end)
            }
        }
    }
    fun undo(s: TripeaksState): TripeaksState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, past = s.past.dropLast(1))
    fun earlier(s: TripeaksState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: TripeaksState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(past = s.past + pack(s))
    private fun pack(s: TripeaksState) = "${s.gone},${s.wilds},${s.streak},${s.longest},${s.score},${s.extras}/${Cards.pack(s.stock)}/${Cards.pack(s.waste)}"
    private fun unpack(s: TripeaksState, t: String): TripeaksState { val (n, stock, waste) = t.split("/"); val v = n.split(",").map { it.toInt() }; return s.copy(gone = v[0], wilds = v[1], streak = v[2], longest = v[3], score = v[4], extras = v[5], stock = Cards.unpack(stock), waste = Cards.unpack(waste)) }

    fun stars(s: TripeaksState) = if (s.hints == 0 && s.extras == 0 && s.undos <= 5) 3 else if (s.hints <= 4 && s.extras <= 1) 2 else 1
}

/** Looks at every way to play on; [wilds] cards may be used as well. Small enough to be exact. */
class TripeaksSolver(private val budget: Int = 400_000) {
    var moves: List<Int> = emptyList(); private set
    /** True when it gave up early, so "no" is not certain. */
    var tired = false; private set

    fun solve(s: TripeaksState, wilds: Int = 0): Boolean {
        val ranks = IntArray(28) { s.peaks[it].rank }; val stock = IntArray(s.stock.size) { s.stock[it].rank }; val seen = HashSet<Long>(); val way = ArrayList<Int>(); val all = (1 shl 28) - 1; tired = false
        fun go(gone: Int, left: Int, top: Int, wild: Int): Boolean {
            if (gone == all) return true
            if (!seen.add(gone.toLong() or (left.toLong() shl 28) or (top.toLong() shl 34) or (wild.toLong() shl 39))) return false
            if (seen.size > budget) { tired = true; return false }
            for (i in 0..27) if (gone shr i and 1 == 0 && Tripeaks.Over[i] and gone.inv() == 0) { val d = kotlin.math.abs(ranks[i] - top); if (top == 0 || d == 1 || d == 12) { way += i; if (go(gone or (1 shl i), left, ranks[i], wild)) return true; way.removeAt(way.lastIndex); if (tired) return false } }
            if (left > 0) { way += Tripeaks.TURN; if (go(gone, left - 1, stock[left - 1], wild)) return true; way.removeAt(way.lastIndex); if (tired) return false }
            if (wild > 0 && top != 0) { way += Tripeaks.WILD; if (go(gone, left, 0, wild - 1)) return true; way.removeAt(way.lastIndex) }
            return false
        }
        val top = s.waste.last(); return go(s.gone, stock.size, if (Tripeaks.isWild(top)) 0 else top.rank, wilds).also { moves = way.toList() }
    }
}

/** The next moves on a way that ends in a win, or how many steps to go [back] first, or neither. */
class TripeaksHelp(val line: List<Int>, val back: Int = 0)

object TripeaksHints {
    fun help(s: TripeaksState, budget: Int = 120_000): TripeaksHelp {
        fun look(p: TripeaksState): List<Int>? { val k = TripeaksSolver(budget); return if (k.solve(p)) k.moves else if (p.wilds > 0 && k.solve(p, p.wilds)) k.moves else null }
        look(s)?.let { return TripeaksHelp(it) }
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (look(Tripeaks.earlier(s, mid)) != null) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return TripeaksHelp(emptyList(), if (good < 0) s.past.size else s.past.size - good)
    }
}
