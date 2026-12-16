package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Pyramid. [pyramid] holds 28 cards row by row from the top (1, 2, 3 ... 7 cards); [gone] has one bit for every card already paired off.
 * [talon] is the stock and the waste as one row in the order the cards come out: cards before [at] lie on the waste (the last of them on top),
 * the others wait in the stock with `talon[at]` on top. [passes] is how often the waste may still be turned back into the stock.
 */
@Serializable
data class PyramidState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0, val pyramid: List<Card>, val gone: Int = 0,
    val talon: List<Card>, val at: Int = 0, val passes: Int = 2, val rounds: Int = 3, val out: List<Card> = emptyList(),
    val streak: Int = 0, val longest: Int = 0, val score: Int = 0, val moves: Int = 0, val undos: Int = 0, val hints: Int = 0,
    val wins: Int = 0, val total: Int = 0, val past: List<String> = emptyList()
) {
    val left: Int get() = 28 - gone.countOneBits()
    val waste: List<Card> get() = talon.subList(0, at)
    val stock: List<Card> get() = talon.subList(at, talon.size)
}

/** Two cards that make 13 ([b] is [Pyramid.NONE] for a king), or turning the stock over. Places: 0..27 the pyramid, [Pyramid.WASTE] the open card. */
data class PyramidMove(val a: Int, val b: Int = Pyramid.NONE)

object Pyramid {
    const val WASTE = 28; const val NONE = -1
    /** Turns the next card of the stock onto the waste, or the waste back into the stock. */
    val Turn = PyramidMove(-2)
    private const val ALL = (1 shl 28) - 1

    val Row = IntArray(28) { var r = 0; while ((r + 1) * (r + 2) / 2 <= it) r++; r }
    val Col = IntArray(28) { it - Row[it] * (Row[it] + 1) / 2 }
    /** The two cards lying on each card, as bits. */
    val Over = IntArray(28) { i -> if (Row[i] == 6) 0 else { val below = (Row[i] + 1) * (Row[i] + 2) / 2 + Col[i]; (1 shl below) or (1 shl (below + 1)) } }

    /** Three times through the pack for the first levels, then twice, from level 31 on every third level only once. */
    fun roundsFor(level: Int, endless: Boolean) = if (endless || level <= 6) 3 else if (level <= 30 || level % 3 != 0) 2 else 1

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0, total: Int = 0, rounds: Int = roundsFor(level, endless)): PyramidState {
        val list = when (rounds) { 1 -> PyramidDeals.one; 2 -> PyramidDeals.two; else -> PyramidDeals.three }
        val k = if (rounds == 1) deal / 3 else deal
        val seed = when {
            endless -> list[CardRandom(deal * 53L + 17).next(list.size)]
            deal == level && level in 1..pyramidLevelSeeds.size && rounds == roundsFor(level, false) -> pyramidLevelSeeds[level - 1]
            else -> list[pyramidIndex(k, list.size)]
        }
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(), seed.toLong()), deal), level, endless, deal, wins, total, rounds)
    }
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, wins: Int = 0, total: Int = 0, rounds: Int = 3) =
        PyramidState(level, endless, deal, pack.take(28), talon = pack.drop(28), passes = rounds - 1, rounds = rounds, wins = wins, total = total)

    fun won(s: PyramidState) = s.gone == ALL
    fun free(s: PyramidState, i: Int) = s.gone shr i and 1 == 0 && Over[i] and s.gone.inv() == 0
    fun card(s: PyramidState, p: Int): Card? = when { p == WASTE -> s.waste.lastOrNull(); p in 0..27 && free(s, p) -> s.pyramid[p]; else -> null }
    /** Every place whose card can be taken now. */
    fun open(s: PyramidState): List<Int> = (0..27).filter { free(s, it) } + if (s.at > 0) listOf(WASTE) else emptyList()

    fun canTurn(s: PyramidState) = s.at < s.talon.size || s.passes > 0 && s.at > 0
    fun allowed(s: PyramidState, m: PyramidMove): Boolean {
        if (won(s)) return false
        if (m == Turn) return canTurn(s)
        val a = card(s, m.a) ?: return false
        if (m.b == NONE) return a.rank == 13
        val b = card(s, m.b) ?: return false
        return m.a != m.b && a.rank + b.rank == 13
    }
    /** No pair, no king and nothing left to turn. */
    fun stuck(s: PyramidState) = !won(s) && !canTurn(s) && moves(s).isEmpty()

    /** Every pair and king that can be taken now. */
    fun moves(s: PyramidState): List<PyramidMove> {
        val o = open(s); val out = ArrayList<PyramidMove>()
        for ((i, p) in o.withIndex()) { val c = card(s, p)!!; if (c.rank == 13) out += PyramidMove(p); else for (q in o.subList(i + 1, o.size)) if (card(s, q)!!.rank + c.rank == 13) out += PyramidMove(p, q) }
        return out
    }

    /** What taking one pair is worth: more for every pair taken without turning a card. */
    fun worth(streak: Int) = 10 * minOf(streak, 10)
    fun play(s: PyramidState, m: PyramidMove): PyramidState {
        val t = s.copy(past = s.past + pack(s), moves = s.moves + 1)
        if (m == Turn) return if (s.at < s.talon.size) t.copy(at = s.at + 1, streak = 0) else t.copy(at = 0, passes = s.passes - 1, streak = 0)
        var gone = s.gone; var talon = s.talon; var at = s.at; val taken = ArrayList<Card>(2)
        for (p in listOf(m.a, m.b)) when (p) { NONE -> {}; WASTE -> { taken += talon[at - 1]; talon = talon.filterIndexed { i, _ -> i != at - 1 }; at-- }; else -> { taken += s.pyramid[p]; gone = gone or (1 shl p) } }
        val streak = s.streak + 1; val end = if (gone == ALL) 500 + 100 * s.passes else 0
        return t.copy(gone = gone, talon = talon, at = at, out = s.out + taken, streak = streak, longest = maxOf(s.longest, streak), score = s.score + worth(streak) + end)
    }
    fun undo(s: PyramidState): PyramidState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, past = s.past.dropLast(1))
    fun earlier(s: PyramidState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: PyramidState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: PyramidState) = "${s.gone},${s.at},${s.passes},${s.streak},${s.longest},${s.score},${s.moves}/${Cards.pack(s.talon)}/${Cards.pack(s.out)}"
    private fun unpack(s: PyramidState, t: String): PyramidState {
        val (n, talon, out) = t.split("/"); val v = n.split(",").map { it.toInt() }
        return s.copy(gone = v[0], at = v[1], passes = v[2], streak = v[3], longest = v[4], score = v[5], moves = v[6], talon = Cards.unpack(talon), out = Cards.unpack(out))
    }

    fun stars(s: PyramidState) = if (s.hints == 0 && s.undos <= 3) 3 else if (s.hints <= 3) 2 else 1
}

/**
 * Finds a way to clear the pyramid, knowing every card. The stock is followed card by card, with every pass that is left.
 * Positions already seen are not looked at again, so it is exact within its [budget].
 */
class PyramidSolver(private val budget: Int = 300_000) {
    var moves: List<PyramidMove> = emptyList(); private set
    /** True when it gave up early, so "no" is not certain. */
    var tired = false; private set
    var tried = 0; private set

    fun solve(s: PyramidState): Boolean {
        val pyr = IntArray(28) { s.pyramid[it].rank }; val tal = IntArray(s.talon.size) { s.talon[it].rank }; val n = tal.size
        val seen = HashSet<Long>(); val way = ArrayList<PyramidMove>(); tired = false; tried = 0
        // Talon cards are named by their place in the starting row; [p] is the first place still in the stock.
        fun top(used: Int, p: Int): Int { var i = p - 1; while (i >= 0 && used shr i and 1 == 1) i--; return i }
        fun next(used: Int, p: Int): Int { var i = p; while (i < n && used shr i and 1 == 1) i++; return i }
        fun go(gone: Int, used: Int, p: Int, passes: Int): Boolean {
            if (gone == (1 shl 28) - 1) return true
            if (!seen.add(gone.toLong() or (used.toLong() shl 28) or (p.toLong() shl 52) or (passes.toLong() shl 58))) return false
            if (++tried > budget) { tired = true; return false }
            val w = top(used, p); val wr = if (w >= 0) tal[w] else 0
            val free = IntArray(8); var k = 0
            for (i in 27 downTo 0) if (gone shr i and 1 == 0 && Pyramid.Over[i] and gone.inv() == 0) free[k++] = i
            // A king or a pair inside the pyramid never hurts: take it first.
            for (x in 0 until k) { val i = free[x]; if (pyr[i] == 13) { way += PyramidMove(i); if (go(gone or (1 shl i), used, p, passes)) return true; way.removeAt(way.lastIndex); return false } }
            if (wr == 13) { way += PyramidMove(Pyramid.WASTE); if (go(gone, used or (1 shl w), p, passes)) return true; way.removeAt(way.lastIndex); return false }
            for (x in 0 until k) for (y in x + 1 until k) { val i = free[x]; val j = free[y]; if (pyr[i] + pyr[j] == 13) { way += PyramidMove(i, j); if (go(gone or (1 shl i) or (1 shl j), used, p, passes)) return true; way.removeAt(way.lastIndex); if (tired) return false } }
            if (w >= 0) for (x in 0 until k) { val i = free[x]; if (pyr[i] + wr == 13) { way += PyramidMove(i, Pyramid.WASTE); if (go(gone or (1 shl i), used or (1 shl w), p, passes)) return true; way.removeAt(way.lastIndex); if (tired) return false } }
            val q = next(used, p)
            if (q < n) { way += Pyramid.Turn; if (go(gone, used, q + 1, passes)) return true; way.removeAt(way.lastIndex) }
            else if (passes > 0 && w >= 0) { way += Pyramid.Turn; if (go(gone, used, 0, passes - 1)) return true; way.removeAt(way.lastIndex) }
            return false
        }
        // The waste pointer of the state counts cards still there; the solver counts places in the starting row, which is the same while nothing is taken from it.
        val start = s.copy(talon = s.talon)
        return go(start.gone, 0, s.at, s.passes).also { moves = way.toList() }
    }
}

/** The next moves on a way that ends in a win, or how many steps to go [back] first. */
class PyramidHelp(val line: List<PyramidMove>, val back: Int = 0)

object PyramidHints {
    fun help(s: PyramidState, budget: Int = 150_000): PyramidHelp {
        fun look(p: PyramidState): List<PyramidMove>? { val k = PyramidSolver(budget); return if (k.solve(p)) k.moves else null }
        look(s)?.let { return PyramidHelp(it) }
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (look(Pyramid.earlier(s, mid)) != null) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return PyramidHelp(emptyList(), if (good < 0) s.past.size else s.past.size - good)
    }
}

/** Which deal of a list (easiest first) level [k] plays: a short list is walked one by one so no two early levels share a deal, a long one as Klondike does. */
internal fun pyramidIndex(k: Int, size: Int) = when {
    size >= 110 -> Klondike.dealIndex(k, size)
    k in 0 until size * 2 / 3 -> k
    else -> size / 3 + CardRandom(k * 7919L).next(size - size / 3)
}

/**
 * The deal each of the first 300 levels plays. The lists overlap (a deal won in one pass is also won in two), so each
 * level takes its usual place in its list and steps on past any deal an earlier level already played: no level repeats one.
 */
private val pyramidLevelSeeds: IntArray by lazy {
    val used = HashSet<Int>()
    IntArray(300) { i ->
        val level = i + 1; val rounds = Pyramid.roundsFor(level, false)
        val list = when (rounds) { 1 -> PyramidDeals.one; 2 -> PyramidDeals.two; else -> PyramidDeals.three }
        var at = pyramidIndex(if (rounds == 1) level / 3 else level, list.size); var n = 0
        while (list[at] in used && n++ < list.size) at = (at + 1) % list.size
        used += list[at]; list[at]
    }
}
