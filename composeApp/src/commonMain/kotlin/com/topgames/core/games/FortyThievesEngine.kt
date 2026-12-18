package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Forty Thieves: two packs, ten piles of four open cards, eight foundations (two for each suit, foundation f takes suit f % 4) built up from the ace.
 * The piles build down in suit, one card at a time; a space takes any card. The pack is turned one card at a time and may be gone through
 * [rounds] times in all ([passes] counts the times it has been turned over again).
 */
@Serializable
data class FortyState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0,
    val homes: List<List<Card>>, val columns: List<List<Card>>, val stock: List<Card>, val waste: List<Card> = emptyList(), val rounds: Int = 1, val passes: Int = 0,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val total: Int = 0, val past: List<String> = emptyList()
) {
    val home: Int get() = homes.sumOf { it.size }
}

/** One card from pile [from] to pile [to]. Turning the pack is [Forty.Turn]. */
data class FortyMove(val from: Int, val to: Int)

object Forty {
    const val HOME = 0; const val COLUMN = 8; const val WASTE = 18; const val STOCK = 19
    val Turn = FortyMove(STOCK, WASTE)
    fun isHome(p: Int) = p in HOME until COLUMN
    fun isColumn(p: Int) = p in COLUMN until WASTE

    /** Two passes through the pack while learning; the true game, one pass, from level 21. */
    fun roundsFor(level: Int, endless: Boolean) = if (endless || level <= 20) 2 else 1

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0, total: Int = 0): FortyState {
        val rounds = roundsFor(level, endless); val list = if (rounds == 2) FortyDeals.two else FortyDeals.one
        val seed = when {
            endless -> list[CardRandom(deal * 67L + 9).next(list.size)]
            deal == level && level in 1..fortyLevelSeeds.size -> fortyLevelSeeds[level - 1]
            else -> list[fortyIndex(if (rounds == 1) deal - 20 else deal, list.size)]
        }
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(2), seed.toLong()), deal), level, endless, deal, rounds, wins, total)
    }
    /** Four rows of ten open cards; the other 64 are the pack. */
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, rounds: Int = 1, wins: Int = 0, total: Int = 0) =
        FortyState(level, endless, deal, List(8) { emptyList() }, List(10) { c -> List(4) { r -> pack[r * 10 + c] } }, pack.subList(40, 104).reversed(), rounds = rounds, wins = wins, total = total)

    fun won(s: FortyState) = s.home == 104
    fun top(s: FortyState, p: Int): Card? = when { isHome(p) -> s.homes[p].lastOrNull(); isColumn(p) -> s.columns[p - COLUMN].lastOrNull(); p == WASTE -> s.waste.lastOrNull(); else -> s.stock.lastOrNull() }
    fun fits(c: Card, on: Card?) = on == null || on.suit == c.suit && on.rank == c.rank + 1
    fun canTurn(s: FortyState) = s.stock.isNotEmpty() || s.waste.isNotEmpty() && s.passes < s.rounds - 1

    fun allowed(s: FortyState, m: FortyMove): Boolean {
        if (m == Turn) return canTurn(s)
        if (m.from == m.to || m.from !in 0..18 || m.to !in 0..17 || isHome(m.from)) return false
        val c = top(s, m.from) ?: return false
        return if (isHome(m.to)) c.suit == m.to % 4 && c.rank == s.homes[m.to].size + 1 else { fits(c, s.columns[m.to - COLUMN].lastOrNull()) }
    }
    fun play(s: FortyState, m: FortyMove) = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))
    internal fun step(s: FortyState, m: FortyMove): FortyState {
        if (m == Turn) return if (s.stock.isEmpty()) s.copy(stock = s.waste.reversed(), waste = emptyList(), passes = s.passes + 1) else s.copy(stock = s.stock.dropLast(1), waste = s.waste + s.stock.last())
        val c = top(s, m.from)!!; val columns = s.columns.toMutableList(); val homes = s.homes.toMutableList(); var waste = s.waste
        if (m.from == WASTE) waste = waste.dropLast(1) else columns[m.from - COLUMN] = columns[m.from - COLUMN].dropLast(1)
        if (isHome(m.to)) homes[m.to] = homes[m.to] + c else columns[m.to - COLUMN] = columns[m.to - COLUMN] + c
        return s.copy(homes = homes, columns = columns, waste = waste)
    }
    fun undo(s: FortyState) = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    fun earlier(s: FortyState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: FortyState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: FortyState) = (listOf("${s.passes}", Cards.pack(s.stock), Cards.pack(s.waste)) + s.homes.map { Cards.pack(it) } + s.columns.map { Cards.pack(it) }).joinToString("/")
    private fun unpack(s: FortyState, t: String): FortyState { val p = t.split("/"); return s.copy(passes = p[0].toInt(), stock = Cards.unpack(p[1]), waste = Cards.unpack(p[2]), homes = p.subList(3, 11).map { Cards.unpack(it) }, columns = p.subList(11, 21).map { Cards.unpack(it) }) }

    /** The foundation a card would go to, if any. */
    fun homeFor(s: FortyState, c: Card): Int? = listOf(c.suit, c.suit + 4).firstOrNull { s.homes[it].size == c.rank - 1 }
    /** Where a tapped card goes by itself: home first, then onto the next card down in its suit, then into a space. */
    fun best(s: FortyState, p: Int): FortyMove? {
        if (isHome(p) || p == STOCK) return null; val c = top(s, p) ?: return null
        homeFor(s, c)?.let { return FortyMove(p, HOME + it) }
        return (0..9).map { FortyMove(p, COLUMN + it) }.filter { allowed(s, it) && !(isColumn(p) && s.columns[p - COLUMN].size == 1 && s.columns[it.to - COLUMN].isEmpty()) }.maxByOrNull { m -> if (s.columns[m.to - COLUMN].isEmpty()) 0 else 10 + s.columns[m.to - COLUMN].size }
    }
    /** The moves that bring everything home with the pack used up (the open cards and the columns), or null. */
    fun finishing(s: FortyState): List<FortyMove>? {
        if (s.stock.isNotEmpty()) return null
        var now = s.copy(past = emptyList()); val out = ArrayList<FortyMove>()
        while (!won(now)) { val m = (COLUMN..WASTE).firstNotNullOfOrNull { p -> top(now, p)?.let { c -> homeFor(now, c)?.let { FortyMove(p, HOME + it) } } } ?: return null; now = step(now, m); out += m }
        return out
    }
    fun canFinish(s: FortyState) = !won(s) && finishing(s) != null
    /** Nothing can be done any more: the pack is spent and no card can move anywhere useful. */
    fun stuck(s: FortyState): Boolean {
        if (won(s) || canTurn(s)) return false
        val tops = (COLUMN until WASTE).toList() + WASTE
        return tops.none { p -> (0 until WASTE).any { q -> allowed(s, FortyMove(p, q)) && !(isColumn(q) && s.columns[q - COLUMN].isEmpty() && isColumn(p)) } }
    }
    fun points(s: FortyState) = s.home * 5 + if (won(s)) 500 else 0
    fun stars(s: FortyState) = if (s.hints == 0 && s.undos <= 8) 3 else if (s.hints <= 5) 2 else 1
}

/** Finds a way to win a Forty Thieves position, knowing every card, always trying the most promising position first. */
class FortySolver(private val budget: Int = 150_000) {
    private class Node(val cols: Array<ByteArray>, val home: ByteArray, val stock: ByteArray, val waste: ByteArray, val passes: Int, val parent: Node?, val move: FortyMove?, val depth: Int) { var value = 0; var key = 0L }
    var moves: List<FortyMove> = emptyList(); private set
    var tried = 0; private set
    var full = false; private set
    private var rounds = 1

    private fun rank(c: Byte) = c.toInt() and 15
    private fun suit(c: Byte) = c.toInt() shr 4
    private fun code(c: Card) = (c.suit * 16 + c.rank).toByte()
    private fun fits(c: Byte, on: Byte) = suit(c) == suit(on) && rank(on) == rank(c) + 1
    private fun homeOf(n: Node, c: Byte): Int { val u = suit(c); val r = rank(c); return if (n.home[u].toInt() == r - 1) u else if (n.home[u + 4].toInt() == r - 1) u + 4 else -1 }

    fun solve(s: FortyState): Boolean {
        rounds = s.rounds; tried = 0; full = false; val heap = FortyHeap(); val seen = HashSet<Long>()
        rate(Node(Array(10) { c -> ByteArray(s.columns[c].size) { code(s.columns[c][it]) } }, ByteArray(8) { s.homes[it].size.toByte() }, ByteArray(s.stock.size) { code(s.stock[it]) }, ByteArray(s.waste.size) { code(s.waste[it]) }, s.passes, null, null, 0)).let { seen.add(it.key); heap.add(it) }
        while (heap.size > 0) {
            if (tried++ > budget) return false
            val n = heap.take(); if (n.home.sum() == 104) { val out = ArrayList<FortyMove>(); var p: Node? = n; while (p?.move != null) { out += p.move!!; p = p.parent }; moves = out.reversed(); return true }
            spread(n) { if (seen.add(it.key)) heap.add(it) }
        }
        full = true; return false
    }

    /** A card can go home for good when the other foundation of its suit is close behind, so its twin below can follow. */
    private fun safe(n: Node, c: Byte, f: Int): Boolean { val r = rank(c); val other = if (f < 4) f + 4 else f - 4; return r <= 2 || n.home[other] >= r - 2 }
    private inline fun spread(n: Node, out: (Node) -> Unit) {
        val w = n.waste.lastOrNull()
        for (c in 0..9) { val x = n.cols[c].lastOrNull() ?: continue; val f = homeOf(n, x); if (f >= 0 && safe(n, x, f)) { out(go(n, Forty.COLUMN + c, f)); return } }
        if (w != null) { val f = homeOf(n, w); if (f >= 0 && safe(n, w, f)) { out(go(n, Forty.WASTE, f)); return } }
        val gap = (0..9).firstOrNull { n.cols[it].isEmpty() } ?: -1
        if (w != null) { val f = homeOf(n, w); if (f >= 0) out(go(n, Forty.WASTE, f)); for (d in 0..9) { val v = n.cols[d]; if (v.isNotEmpty() && fits(w, v.last())) out(go(n, Forty.WASTE, Forty.COLUMN + d)) }; if (gap >= 0) out(go(n, Forty.WASTE, Forty.COLUMN + gap)) }
        for (c in 0..9) {
            val v = n.cols[c]; if (v.isEmpty()) continue; val x = v.last(); val f = homeOf(n, x); if (f >= 0) out(go(n, Forty.COLUMN + c, f))
            // Moving a card off one that it already sits on in order only shuffles them around.
            val settled = v.size > 1 && fits(x, v[v.size - 2])
            for (d in 0..9) { if (d == c) continue; val u = n.cols[d]; if (u.isNotEmpty() && fits(x, u.last()) && !settled) out(go(n, Forty.COLUMN + c, Forty.COLUMN + d)) }
            if (gap >= 0 && v.size > 1) out(go(n, Forty.COLUMN + c, Forty.COLUMN + gap))
        }
        if (n.stock.isNotEmpty()) out(rate(Node(n.cols, n.home, n.stock.copyOf(n.stock.size - 1), n.waste + n.stock.last(), n.passes, n, Forty.Turn, n.depth + 1)))
        else if (n.waste.isNotEmpty() && n.passes < rounds - 1) out(rate(Node(n.cols, n.home, n.waste.reversedArray(), ByteArray(0), n.passes + 1, n, Forty.Turn, n.depth + 1)))
    }
    private fun go(n: Node, from: Int, to: Int): Node {
        val cols = n.cols.copyOf(); var waste = n.waste; val card: Byte
        if (from == Forty.WASTE) { card = waste.last(); waste = waste.copyOf(waste.size - 1) } else { val v = cols[from - Forty.COLUMN]; card = v.last(); cols[from - Forty.COLUMN] = v.copyOf(v.size - 1) }
        val home = if (to < Forty.COLUMN) n.home.copyOf().also { it[to]++ } else n.home
        if (to >= Forty.COLUMN) cols[to - Forty.COLUMN] = cols[to - Forty.COLUMN] + card
        return rate(Node(cols, home, n.stock, waste, n.passes, n, FortyMove(from, to), n.depth + 1))
    }
    private fun rate(n: Node): Node {
        var v = 0; var h = 5L + n.passes
        for (u in 0..3) { val a = n.home[u].toInt(); val b = n.home[u + 4].toInt(); v += (a + b) * 30; h = h * 197 + maxOf(a, b) * 14 + minOf(a, b) }
        var all = 0L
        for (c in 0..9) {
            val w = n.cols[c]; var x = 3L; for (b in w) x = mix(x * 37 + b); all += mix(x)
            if (w.isEmpty()) { v += 25; continue }
            var run = 1; for (i in w.size - 1 downTo 1) if (fits(w[i], w[i - 1])) run++ else break
            v += run * 4 - (w.size - run) * 3
            // A card buried over a lower card of its own suit holds that card back.
            for (i in 0 until w.size - 1) { val u = suit(w[i]); val r = rank(w[i]); for (j in i + 1 until w.size) if (suit(w[j]) == u && rank(w[j]) > r) { v -= 5; break } }
        }
        v -= n.waste.size * 2
        var t = 11L; for (b in n.stock) t = mix(t * 41 + b); t = mix(t * 43 + 99); for (b in n.waste) t = mix(t * 41 + b)
        n.value = v - n.depth; n.key = mix(h) xor all xor (t * 31); return n
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    private class FortyHeap {
        private var a = arrayOfNulls<Node>(1024); var size = 0; private set
        fun add(n: Node) { if (size == a.size) a = a.copyOf(size * 2); var i = size++; while (i > 0) { val p = (i - 1) / 2; if (a[p]!!.value >= n.value) break; a[i] = a[p]; i = p }; a[i] = n }
        fun take(): Node { val top = a[0]!!; val n = a[--size]!!; a[size] = null; if (size > 0) { var i = 0; while (true) { var k = i * 2 + 1; if (k >= size) break; if (k + 1 < size && a[k + 1]!!.value > a[k]!!.value) k++; if (a[k]!!.value <= n.value) break; a[i] = a[k]; i = k }; a[i] = n }; return top }
    }
}

/** The next [move] on a way that really ends in a win ([line] is all of it), or how many steps to go [back] first. */
class FortyHelp(val move: FortyMove?, val back: Int = 0, val line: List<FortyMove> = emptyList())

object FortyHints {
    fun help(s: FortyState, budget: Int = 60_000): FortyHelp {
        // At the very start of a deal a longer look is worth it: every listed deal can be won from there.
        val k = FortySolver(if (s.moves == 0 || s.past.isEmpty()) budget * 8 else budget); if (k.solve(s)) return FortyHelp(k.moves.first(), line = k.moves)
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (FortySolver(budget / 2).solve(Forty.earlier(s, mid))) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return FortyHelp(null, if (good < 0) s.past.size else s.past.size - good)
    }
    /** A sensible move without looking ahead: home, then the open card onto its next one down, then a pile onto another, else turn. */
    fun guess(s: FortyState, avoid: FortyMove? = null): FortyMove? {
        for (p in (Forty.COLUMN until Forty.WASTE) + Forty.WASTE) { val c = Forty.top(s, p) ?: continue; Forty.homeFor(s, c)?.let { return FortyMove(p, Forty.HOME + it) } }
        Forty.top(s, Forty.WASTE)?.let { w -> for (d in 0..9) { val on = s.columns[d].lastOrNull(); if (on != null && Forty.fits(w, on)) return FortyMove(Forty.WASTE, Forty.COLUMN + d) } }
        for (c in 0..9) { val v = s.columns[c]; if (v.isEmpty() || v.size > 1 && Forty.fits(v.last(), v[v.size - 2])) continue; for (d in 0..9) { val on = s.columns[d].lastOrNull(); val m = FortyMove(Forty.COLUMN + c, Forty.COLUMN + d); if (d != c && on != null && Forty.fits(v.last(), on) && m != avoid) return m } }
        if (Forty.canTurn(s)) return Forty.Turn
        return null
    }
}

/**
 * The deal each of the first 300 levels plays. The one-pass list is part of the two-pass list, so each level takes its
 * usual place and steps on past any deal an earlier level already played: no level repeats one.
 */
private val fortyLevelSeeds: IntArray by lazy {
    val used = HashSet<Int>()
    IntArray(300) { i ->
        val level = i + 1; val rounds = Forty.roundsFor(level, false); val list = if (rounds == 2) FortyDeals.two else FortyDeals.one
        var at = fortyIndex(if (rounds == 1) level - 20 else level, list.size); var n = 0
        while (list[at] in used && n++ < list.size) at = (at + 1) % list.size
        used += list[at]; list[at]
    }
}

/** Which deal of a list (easiest first) level [k] plays: a short list is walked one by one so no two early levels share a deal, a long one as Klondike does. */
internal fun fortyIndex(k: Int, size: Int) = when {
    size >= 110 -> Klondike.dealIndex(k, size)
    k in 0 until size * 2 / 3 -> k
    else -> size / 3 + CardRandom(k * 7927L).next(size - size / 3)
}
