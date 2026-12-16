package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Yukon: seven columns, no stock. In each column the first [hidden] cards lie face down; any face-up card can be moved together with
 * everything lying on it. [homes] counts the cards laid off per suit. [past] holds every earlier position as a short text, so undo has no end.
 */
@Serializable
data class YukonState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0,
    val homes: List<Int> = listOf(0, 0, 0, 0), val columns: List<List<Card>>, val hidden: List<Int>,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val past: List<String> = emptyList()
) {
    val home: Int get() = homes.sum()
}

/** [count] cards from pile [from] to pile [to]: 0..3 are the homes, 4..10 the columns. */
data class YukonMove(val from: Int, val count: Int, val to: Int)

object Yukon {
    const val HOME = 0; const val COLUMN = 4
    fun isHome(p: Int) = p in HOME until COLUMN
    /** Cards in each column, and how many of them lie face down. */
    val Sizes = listOf(1, 6, 7, 8, 9, 10, 11)

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0): YukonState {
        val list = YukonDeals.all; val at = if (endless) CardRandom(deal * 59L + 3).next(list.size) else Klondike.dealIndex(deal, list.size)
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(), list[at].toLong()), deal), level, endless, deal, wins)
    }

    /** Dealt as by hand: the face-down cards row by row, then five open cards on each column but the first. */
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, wins: Int = 0): YukonState {
        val cols = List(7) { ArrayList<Card>() }; var i = 0
        for (r in 0..6) for (c in 0..6) if (r <= c) cols[c] += pack[i++]
        for (r in 0..3) for (c in 1..6) cols[c] += pack[i++]
        return YukonState(level, endless, deal, columns = cols.map { it.toList() }, hidden = List(7) { it }, wins = wins)
    }

    fun won(s: YukonState) = s.home == 52
    fun top(s: YukonState, pile: Int): Card? = if (isHome(pile)) s.homes[pile].let { if (it == 0) null else Cards.of(it, pile) } else s.columns[pile - COLUMN].lastOrNull()
    fun fits(card: Card, on: Card?) = if (on == null) card.rank == 13 else on.red != card.red && on.rank == card.rank + 1

    /** How many cards come along when card [index] of a pile is picked up; 0 when it can't be. */
    fun pick(s: YukonState, pile: Int, index: Int): Int = when {
        index < 0 -> 0
        isHome(pile) -> if (index == s.homes[pile] - 1) 1 else 0
        else -> { val c = s.columns[pile - COLUMN]; if (index < s.hidden[pile - COLUMN] || index > c.lastIndex) 0 else c.size - index }
    }

    fun allowed(s: YukonState, m: YukonMove): Boolean {
        if (m.from == m.to || m.count < 1 || m.from !in 0..10 || m.to !in 0..10) return false
        val first = cardsOf(s, m)?.first() ?: return false
        return if (isHome(m.to)) m.count == 1 && !isHome(m.from) && first.suit == m.to && first.rank == s.homes[m.to] + 1 else fits(first, s.columns[m.to - COLUMN].lastOrNull())
    }
    private fun cardsOf(s: YukonState, m: YukonMove): List<Card>? = if (isHome(m.from)) { if (m.count == 1) top(s, m.from)?.let { listOf(it) } else null } else { val c = s.columns[m.from - COLUMN]; if (m.count <= c.size - s.hidden[m.from - COLUMN]) c.takeLast(m.count) else null }

    /** The position after [m], remembered for undo. The move must be [allowed]. */
    fun play(s: YukonState, m: YukonMove): YukonState = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))
    internal fun step(s: YukonState, m: YukonMove): YukonState {
        val cards = cardsOf(s, m)!!; val homes = s.homes.toMutableList(); val columns = s.columns.toMutableList(); val hidden = s.hidden.toMutableList()
        if (isHome(m.from)) homes[m.from]-- else { val c = m.from - COLUMN; columns[c] = columns[c].dropLast(m.count); if (hidden[c] > 0 && hidden[c] == columns[c].size) hidden[c]-- }
        if (isHome(m.to)) homes[m.to]++ else columns[m.to - COLUMN] = columns[m.to - COLUMN] + cards
        return s.copy(homes = homes, columns = columns, hidden = hidden)
    }

    fun undo(s: YukonState): YukonState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    fun earlier(s: YukonState, i: Int): YukonState = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: YukonState): YukonState = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: YukonState) = (listOf(s.homes.joinToString(",")) + s.columns.mapIndexed { i, c -> "${s.hidden[i]}${Cards.pack(c)}" }).joinToString("/")
    private fun unpack(s: YukonState, text: String): YukonState { val p = text.split("/"); return s.copy(homes = p[0].split(",").map { it.toInt() }, columns = p.drop(1).map { Cards.unpack(it.drop(1)) }, hidden = p.drop(1).map { it[0].digitToInt() }) }

    /** Where a tapped card goes by itself: home first, then the column where it helps most. */
    fun best(s: YukonState, pile: Int, index: Int): YukonMove? {
        val n = pick(s, pile, index); if (n == 0) return null
        if (n == 1 && !isHome(pile)) { val c = top(s, pile)!!; YukonMove(pile, 1, HOME + c.suit).takeIf { allowed(s, it) }?.let { return it } }
        return (0..6).map { YukonMove(pile, n, COLUMN + it) }.filter { allowed(s, it) && !(pile >= COLUMN && index == 0 && s.columns[it.to - COLUMN].isEmpty()) }
            .maxByOrNull { m -> val to = s.columns[m.to - COLUMN]; (if (to.isEmpty()) 0 else 10 + s.hidden[m.to - COLUMN]) + (if (pile >= COLUMN && index == s.hidden[pile - COLUMN] && index > 0) 30 else 0) }
    }

    /** The moves that bring everything home without any other move, or null. */
    fun finishing(s: YukonState): List<YukonMove>? {
        var now = s.copy(past = emptyList()); val out = ArrayList<YukonMove>()
        while (!won(now)) { val m = (COLUMN..COLUMN + 6).firstNotNullOfOrNull { p -> top(now, p)?.let { c -> YukonMove(p, 1, HOME + c.suit).takeIf { allowed(now, it) } } } ?: return null; now = step(now, m); out += m }
        return out
    }
    /** True when nothing is face down any more and the rest runs home by itself. */
    fun canFinish(s: YukonState): Boolean = !won(s) && s.hidden.all { it == 0 } && finishing(s) != null

    fun stars(s: YukonState) = if (s.hints == 0 && s.undos <= 6) 3 else if (s.hints <= 4) 2 else 1
    fun points(s: YukonState) = 600 + (260 - s.moves).coerceAtLeast(0) * 2
}

/** Finds a way to win a Yukon position, knowing every card, always trying the most promising position first. */
class YukonSolver(private val budget: Int = 120_000) {
    private class Node(val cols: Array<ByteArray>, val hid: ByteArray, val home: ByteArray, val parent: Node?, val move: YukonMove?, val depth: Int) { var value = 0; var key = 0L }
    var moves: List<YukonMove> = emptyList(); private set
    var tried = 0; private set
    /** True when every position was looked at, so "no" really means no. */
    var full = false; private set

    private fun rank(c: Byte) = c.toInt() and 15
    private fun suit(c: Byte) = c.toInt() shr 4
    private fun red(c: Byte) = suit(c) and 1 == 1
    private fun fits(c: Byte, on: Byte) = red(c) != red(on) && rank(on) == rank(c) + 1
    private fun code(c: Card) = (c.suit * 16 + c.rank).toByte()

    fun solve(s: YukonState): Boolean {
        val heap = YukonHeap(); val seen = HashSet<Long>(); tried = 0; full = false
        rate(Node(Array(7) { c -> ByteArray(s.columns[c].size) { code(s.columns[c][it]) } }, ByteArray(7) { s.hidden[it].toByte() }, ByteArray(4) { s.homes[it].toByte() }, null, null, 0)).let { seen.add(it.key); heap.add(it) }
        while (heap.size > 0) {
            if (tried++ > budget) return false
            val n = heap.take(); if (n.home.sum() == 52) { val out = ArrayList<YukonMove>(); var p: Node? = n; while (p?.move != null) { out += p.move!!; p = p.parent }; moves = out.reversed(); return true }
            spread(n) { if (seen.add(it.key)) heap.add(it) }
        }
        full = true; return false
    }

    private inline fun spread(n: Node, out: (Node) -> Unit) {
        // Cards nothing needs any more go home at once.
        for (c in 0..6) { val v = n.cols[c]; if (v.isEmpty()) continue; val x = v.last(); val r = rank(x); val u = suit(x); if (n.home[u].toInt() == r - 1 && (r <= 2 || n.home[(u + 1) and 3] >= r - 1 && n.home[(u + 3) and 3] >= r - 1)) { out(go(n, c, 1, u)); return } }
        val gap = (0..6).firstOrNull { n.cols[it].isEmpty() } ?: -1
        for (c in 0..6) {
            val v = n.cols[c]; if (v.isEmpty()) continue; val h = n.hid[c].toInt(); val x = v.last()
            if (n.home[suit(x)].toInt() == rank(x) - 1) out(go(n, c, 1, suit(x)))
            for (i in h until v.size) {
                val y = v[i]
                if (rank(y) == 13) { if (gap >= 0 && i > 0) out(go(n, c, v.size - i, Yukon.COLUMN + gap)); continue }
                for (d in 0..6) { if (d == c) continue; val w = n.cols[d]; if (w.isNotEmpty() && fits(y, w.last())) out(go(n, c, v.size - i, Yukon.COLUMN + d)) }
            }
        }
    }
    private fun go(n: Node, c: Int, k: Int, to: Int): Node {
        val cols = n.cols.copyOf(); val hid = n.hid.copyOf(); val home = n.home.copyOf(); val v = cols[c]; val cards = v.copyOfRange(v.size - k, v.size); cols[c] = v.copyOf(v.size - k)
        if (hid[c] > 0 && hid[c].toInt() == cols[c].size) hid[c] = (hid[c] - 1).toByte()
        if (to < Yukon.COLUMN) home[to]++ else cols[to - Yukon.COLUMN] = cols[to - Yukon.COLUMN] + cards
        return rate(Node(cols, hid, home, n, YukonMove(Yukon.COLUMN + c, k, to), n.depth + 1))
    }
    private fun rate(n: Node): Node {
        var v = 0; var all = 0L; var h = 3L
        for (u in 0..3) { v += n.home[u] * 40; h = h * 17 + n.home[u] }
        for (c in 0..6) {
            val w = n.cols[c]; val hd = n.hid[c].toInt(); var x = 5L + hd; for (b in w) x = mix(x * 37 + b); all += mix(x)
            v -= hd * 22; if (w.isEmpty()) { v += 30; continue }
            for (i in hd + 1 until w.size) if (fits(w[i], w[i - 1])) v += 6 else v -= 4
            // Cards lying on a lower card of their own suit hold it back.
            for (i in w.indices) { val u = suit(w[i]); val r = rank(w[i]); for (j in i + 1 until w.size) if (suit(w[j]) == u && rank(w[j]) > r) { v -= 7; break } }
            for (i in w.indices) if (n.home[suit(w[i])].toInt() == rank(w[i]) - 1) v -= (w.size - 1 - i) * 4
        }
        n.value = v - n.depth; n.key = mix(h) xor all; return n
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    private class YukonHeap {
        private var a = arrayOfNulls<Node>(1024); var size = 0; private set
        fun add(n: Node) { if (size == a.size) a = a.copyOf(size * 2); var i = size++; while (i > 0) { val p = (i - 1) / 2; if (a[p]!!.value >= n.value) break; a[i] = a[p]; i = p }; a[i] = n }
        fun take(): Node { val top = a[0]!!; val n = a[--size]!!; a[size] = null; if (size > 0) { var i = 0; while (true) { var k = i * 2 + 1; if (k >= size) break; if (k + 1 < size && a[k + 1]!!.value > a[k]!!.value) k++; if (a[k]!!.value <= n.value) break; a[i] = a[k]; i = k }; a[i] = n }; return top }
    }
}

/** The next [move] on a way that really ends in a win ([line] is all of it), or how many steps to go [back] first. */
class YukonHelp(val move: YukonMove?, val back: Int = 0, val line: List<YukonMove> = emptyList())

object YukonHints {
    fun help(s: YukonState, budget: Int = 40_000): YukonHelp {
        // At the very start of a deal a longer look is worth it: every listed deal can be won from there.
        val k = YukonSolver(if (s.moves == 0 || s.past.isEmpty()) budget * 8 else budget); if (k.solve(s)) return YukonHelp(k.moves.first(), line = k.moves)
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (YukonSolver(budget / 2).solve(Yukon.earlier(s, mid))) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return YukonHelp(null, if (good < 0) s.past.size else s.past.size - good)
    }

    /** A sensible move without looking ahead, the way a person plays: home, then whatever turns a card over, then a king into a space. */
    fun guess(s: YukonState, avoid: YukonMove? = null): YukonMove? {
        var best: YukonMove? = null; var top = -1
        fun offer(m: YukonMove, v: Int) { if (v > top && m != avoid && Yukon.allowed(s, m)) { top = v; best = m } }
        for (c in 0..6) {
            val v = s.columns[c]; if (v.isEmpty()) continue; val h = s.hidden[c]; val last = v.last()
            offer(YukonMove(Yukon.COLUMN + c, 1, last.suit), if (last.rank <= 2 || v.size - 1 == h) 100 else 70)
            for (i in h until v.size) for (d in 0..6) if (d != c) {
                val reveal = i == h && h > 0; val empty = s.columns[d].isEmpty()
                if (empty && i == 0) continue
                offer(YukonMove(Yukon.COLUMN + c, v.size - i, Yukon.COLUMN + d), if (reveal) 80 + h else if (i > h && Yukon.fits(v[i], v[i - 1])) 2 else if (empty) 20 else 30)
            }
        }
        return best
    }
}
