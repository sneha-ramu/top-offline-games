package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Canfield: a reserve of thirteen cards, four tableau piles, and foundations that start from the rank of the first card dealt to them ([base]).
 * Foundations build up in suit and turn the corner from king to ace; the tableau builds down in alternate colours, also round the corner.
 * A space in the tableau is filled from the reserve at once; when the reserve is empty any card may go there. The pack is turned three at a time
 * and may be gone through as often as needed. [homes] counts the cards on each suit's foundation.
 */
@Serializable
data class CanfieldState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0, val base: Int,
    val homes: List<Int>, val columns: List<List<Card>>, val reserve: List<Card>, val stock: List<Card>, val waste: List<Card> = emptyList(),
    val passes: Int = 0, val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val total: Int = 0, val past: List<String> = emptyList()
) {
    val home: Int get() = homes.sum()
}

/** [count] cards from pile [from] to pile [to]. Turning the pack is [Canfield.Turn]. */
data class CanfieldMove(val from: Int, val count: Int, val to: Int)

object Canfield {
    const val HOME = 0; const val COLUMN = 4; const val RESERVE = 8; const val WASTE = 9; const val STOCK = 10; const val DRAW = 3
    val Turn = CanfieldMove(STOCK, 0, WASTE)
    fun isHome(p: Int) = p in HOME until COLUMN
    fun isColumn(p: Int) = p in COLUMN until RESERVE

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0, total: Int = 0): CanfieldState {
        val list = CanfieldDeals.all; val at = if (endless) CardRandom(deal * 61L + 7).next(list.size) else Klondike.dealIndex(deal, list.size)
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(), list[at].toLong()), deal), level, endless, deal, wins, total)
    }
    /** Dealt as by hand: thirteen to the reserve, one to start the foundations, one to each tableau pile, the rest are the pack. */
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, wins: Int = 0, total: Int = 0): CanfieldState {
        val first = pack[13]; val homes = MutableList(4) { 0 }; homes[first.suit] = 1
        return CanfieldState(level, endless, deal, first.rank, homes, List(4) { listOf(pack[14 + it]) }, pack.subList(0, 13), pack.subList(18, 52).reversed(), wins = wins, total = total)
    }

    fun won(s: CanfieldState) = s.home == 52
    /** A card's place counted from the base: the base card is 1, the card under it in rank is 13. */
    fun rel(s: CanfieldState, c: Card) = (c.rank - s.base + 13) % 13 + 1
    fun homeTop(s: CanfieldState, u: Int): Card? = if (s.homes[u] == 0) null else Cards.of((s.base - 1 + s.homes[u] - 1) % 13 + 1, u)
    fun fits(c: Card, on: Card) = on.red != c.red && (on.rank - c.rank + 13) % 13 == 1
    fun top(s: CanfieldState, p: Int): Card? = when {
        isHome(p) -> homeTop(s, p); isColumn(p) -> s.columns[p - COLUMN].lastOrNull(); p == RESERVE -> s.reserve.lastOrNull(); p == WASTE -> s.waste.lastOrNull(); else -> s.stock.lastOrNull()
    }

    /** How many cards come along when card [index] of a pile is picked up; 0 when it can't be. */
    fun pick(s: CanfieldState, p: Int, index: Int): Int = when {
        isColumn(p) -> { val c = s.columns[p - COLUMN]; if (index in c.indices) c.size - index else 0 }
        p == RESERVE -> if (index >= 0 && index == s.reserve.lastIndex) 1 else 0
        p == WASTE -> if (index >= 0 && index == s.waste.lastIndex) 1 else 0
        isHome(p) -> if (index >= 0 && index == s.homes[p] - 1) 1 else 0
        else -> 0
    }

    fun allowed(s: CanfieldState, m: CanfieldMove): Boolean {
        if (m == Turn) return s.stock.isNotEmpty() || s.waste.isNotEmpty()
        if (m.from == m.to || m.count < 1 || m.from !in 0..9 || m.to !in 0..7) return false
        if (m.count != 1 && !isColumn(m.from)) return false
        val first = if (isColumn(m.from)) s.columns[m.from - COLUMN].let { if (m.count > it.size) return false; it[it.size - m.count] } else top(s, m.from) ?: return false
        return if (isHome(m.to)) m.count == 1 && !isHome(m.from) && first.suit == m.to && rel(s, first) == s.homes[m.to] + 1
        else { val on = s.columns[m.to - COLUMN].lastOrNull(); if (on == null) s.reserve.isEmpty() else fits(first, on) }
    }

    fun play(s: CanfieldState, m: CanfieldMove) = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))
    internal fun step(s: CanfieldState, m: CanfieldMove): CanfieldState {
        if (m == Turn) {
            if (s.stock.isEmpty()) return s.copy(stock = s.waste.reversed(), waste = emptyList(), passes = s.passes + 1)
            val n = minOf(DRAW, s.stock.size); return s.copy(stock = s.stock.dropLast(n), waste = s.waste + s.stock.takeLast(n).reversed())
        }
        val homes = s.homes.toMutableList(); val columns = s.columns.toMutableList(); var reserve = s.reserve; var waste = s.waste
        val cards: List<Card> = when {
            isColumn(m.from) -> { val c = m.from - COLUMN; val t = columns[c].takeLast(m.count); columns[c] = columns[c].dropLast(m.count); t }
            m.from == RESERVE -> { val t = listOf(reserve.last()); reserve = reserve.dropLast(1); t }
            m.from == WASTE -> { val t = listOf(waste.last()); waste = waste.dropLast(1); t }
            else -> { val t = listOf(homeTop(s, m.from)!!); homes[m.from]--; t }
        }
        if (isHome(m.to)) homes[m.to]++ else columns[m.to - COLUMN] = columns[m.to - COLUMN] + cards
        // A space is filled from the reserve at once.
        for (c in 0..3) if (columns[c].isEmpty() && reserve.isNotEmpty()) { columns[c] = listOf(reserve.last()); reserve = reserve.dropLast(1) }
        return s.copy(homes = homes, columns = columns, reserve = reserve, waste = waste)
    }

    fun undo(s: CanfieldState) = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    fun earlier(s: CanfieldState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: CanfieldState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: CanfieldState) = (listOf(s.homes.joinToString(",") + "," + s.passes, Cards.pack(s.reserve), Cards.pack(s.stock), Cards.pack(s.waste)) + s.columns.map { Cards.pack(it) }).joinToString("/")
    private fun unpack(s: CanfieldState, t: String): CanfieldState {
        val p = t.split("/"); val v = p[0].split(",").map { it.toInt() }
        return s.copy(homes = v.take(4), passes = v[4], reserve = Cards.unpack(p[1]), stock = Cards.unpack(p[2]), waste = Cards.unpack(p[3]), columns = p.drop(4).map { Cards.unpack(it) })
    }

    /** Where a tapped card goes by itself: home first, then the pile where it helps most. */
    fun best(s: CanfieldState, p: Int, index: Int): CanfieldMove? {
        val n = pick(s, p, index); if (n == 0 || isHome(p)) return null
        if (n == 1) { val c = top(s, p)!!; CanfieldMove(p, 1, HOME + c.suit).takeIf { allowed(s, it) }?.let { return it } }
        return (0..3).map { CanfieldMove(p, n, COLUMN + it) }.filter { allowed(s, it) && !(isColumn(p) && index == 0 && s.columns[it.to - COLUMN].isEmpty()) }.maxByOrNull { if (s.columns[it.to - COLUMN].isEmpty()) 0 else 10 + s.columns[it.to - COLUMN].size }
    }
    /** The moves that bring everything home without turning the pack or building, or null. */
    fun finishing(s: CanfieldState): List<CanfieldMove>? {
        var now = s.copy(past = emptyList()); val out = ArrayList<CanfieldMove>(); var guard = 0
        while (!won(now)) {
            val m = (listOf(RESERVE, WASTE) + (COLUMN..COLUMN + 3)).firstNotNullOfOrNull { p -> top(now, p)?.let { c -> CanfieldMove(p, 1, HOME + c.suit).takeIf { allowed(now, it) } } }
                ?: if (now.stock.isNotEmpty() || now.waste.isNotEmpty()) Turn.takeIf { guard++ < 60 } else null
            if (m == null) return null; now = step(now, m); out += m
        }
        return out
    }
    /** Nothing left in the reserve, and the rest goes home by itself. */
    fun canFinish(s: CanfieldState) = !won(s) && s.reserve.isEmpty() && s.stock.size + s.waste.size <= 9 && finishing(s) != null

    fun points(s: CanfieldState) = s.home * 10 + if (won(s)) 400 else 0
    fun stars(s: CanfieldState) = if (s.hints == 0 && s.undos <= 6) 3 else if (s.hints <= 4) 2 else 1
}

/** Finds a way to win a Canfield position, knowing every card, always trying the most promising position first. */
class CanfieldSolver(private val budget: Int = 120_000) {
    private class Node(val cols: Array<ByteArray>, val home: ByteArray, val reserve: Int, val stock: ByteArray, val waste: ByteArray, val parent: Node?, val move: CanfieldMove?, val depth: Int) { var value = 0; var key = 0L }
    var moves: List<CanfieldMove> = emptyList(); private set
    var tried = 0; private set
    var full = false; private set
    private var base = 1; private lateinit var reserveCards: ByteArray

    private fun rank(c: Byte) = c.toInt() and 15
    private fun suit(c: Byte) = c.toInt() shr 4
    private fun red(c: Byte) = suit(c) and 1 == 1
    private fun rel(c: Byte) = (rank(c) - base + 13) % 13 + 1
    private fun fits(c: Byte, on: Byte) = red(c) != red(on) && (rank(on) - rank(c) + 13) % 13 == 1
    private fun code(c: Card) = (c.suit * 16 + c.rank).toByte()
    private fun homes(n: Node, c: Byte) = n.home[suit(c)].toInt() == rel(c) - 1

    fun solve(s: CanfieldState): Boolean {
        base = s.base; reserveCards = ByteArray(s.reserve.size) { code(s.reserve[it]) }; tried = 0; full = false
        val heap = CanfieldHeap(); val seen = HashSet<Long>()
        rate(Node(Array(4) { c -> ByteArray(s.columns[c].size) { code(s.columns[c][it]) } }, ByteArray(4) { s.homes[it].toByte() }, s.reserve.size, ByteArray(s.stock.size) { code(s.stock[it]) }, ByteArray(s.waste.size) { code(s.waste[it]) }, null, null, 0)).let { seen.add(it.key); heap.add(it) }
        while (heap.size > 0) {
            if (tried++ > budget) return false
            val n = heap.take(); if (n.home.sum() == 52) { val out = ArrayList<CanfieldMove>(); var p: Node? = n; while (p?.move != null) { out += p.move!!; p = p.parent }; moves = out.reversed(); return true }
            spread(n) { if (seen.add(it.key)) heap.add(it) }
        }
        full = true; return false
    }

    private fun safe(n: Node, c: Byte): Boolean { val r = rel(c); val u = suit(c); return r <= 2 || n.home[(u + 1) and 3] >= r - 1 && n.home[(u + 3) and 3] >= r - 1 }
    private inline fun spread(n: Node, out: (Node) -> Unit) {
        val rTop: Byte? = if (n.reserve > 0) reserveCards[n.reserve - 1] else null; val wTop: Byte? = n.waste.lastOrNull()
        // Cards nothing needs any more go home at once.
        if (rTop != null && homes(n, rTop) && safe(n, rTop)) { out(go(n, Canfield.RESERVE, 1, suit(rTop))); return }
        if (wTop != null && homes(n, wTop) && safe(n, wTop)) { out(go(n, Canfield.WASTE, 1, suit(wTop))); return }
        for (c in 0..3) { val x = n.cols[c].lastOrNull() ?: continue; if (homes(n, x) && safe(n, x)) { out(go(n, Canfield.COLUMN + c, 1, suit(x))); return } }
        if (rTop != null) { if (homes(n, rTop)) out(go(n, Canfield.RESERVE, 1, suit(rTop))); for (d in 0..3) { val w = n.cols[d]; if (w.isNotEmpty() && fits(rTop, w.last())) out(go(n, Canfield.RESERVE, 1, Canfield.COLUMN + d)) } }
        if (wTop != null) { if (homes(n, wTop)) out(go(n, Canfield.WASTE, 1, suit(wTop))); var gap = false; for (d in 0..3) { val w = n.cols[d]; if (w.isEmpty()) { if (n.reserve == 0 && !gap) { gap = true; out(go(n, Canfield.WASTE, 1, Canfield.COLUMN + d)) } } else if (fits(wTop, w.last())) out(go(n, Canfield.WASTE, 1, Canfield.COLUMN + d)) } }
        for (c in 0..3) {
            val v = n.cols[c]; if (v.isEmpty()) continue; val x = v.last(); if (homes(n, x)) out(go(n, Canfield.COLUMN + c, 1, suit(x)))
            for (i in v.indices) { var gap = false; for (d in 0..3) { if (d == c) continue; val w = n.cols[d]
                if (w.isEmpty()) { if (n.reserve == 0 && i > 0 && !gap) { gap = true; out(go(n, Canfield.COLUMN + c, v.size - i, Canfield.COLUMN + d)) } } else if (fits(v[i], w.last())) out(go(n, Canfield.COLUMN + c, v.size - i, Canfield.COLUMN + d)) } }
        }
        if (n.stock.isNotEmpty() || n.waste.isNotEmpty()) out(turn(n))
    }
    private fun turn(n: Node): Node {
        if (n.stock.isEmpty()) return rate(Node(n.cols, n.home, n.reserve, n.waste.reversedArray(), ByteArray(0), n, Canfield.Turn, n.depth + 1))
        val k = minOf(Canfield.DRAW, n.stock.size); val taken = n.stock.copyOfRange(n.stock.size - k, n.stock.size); taken.reverse()
        return rate(Node(n.cols, n.home, n.reserve, n.stock.copyOf(n.stock.size - k), n.waste + taken, n, Canfield.Turn, n.depth + 1))
    }
    private fun go(n: Node, from: Int, k: Int, to: Int): Node {
        val cols = n.cols.copyOf(); val home = n.home; var reserve = n.reserve; var waste = n.waste; val moved: ByteArray
        when (from) {
            Canfield.RESERVE -> { moved = byteArrayOf(reserveCards[reserve - 1]); reserve-- }
            Canfield.WASTE -> { moved = byteArrayOf(waste.last()); waste = waste.copyOf(waste.size - 1) }
            else -> { val v = cols[from - Canfield.COLUMN]; moved = v.copyOfRange(v.size - k, v.size); cols[from - Canfield.COLUMN] = v.copyOf(v.size - k) }
        }
        val h = if (to < Canfield.COLUMN) home.copyOf().also { it[to]++ } else home
        if (to >= Canfield.COLUMN) cols[to - Canfield.COLUMN] = cols[to - Canfield.COLUMN] + moved
        for (c in 0..3) if (cols[c].isEmpty() && reserve > 0) { cols[c] = byteArrayOf(reserveCards[reserve - 1]); reserve-- }
        return rate(Node(cols, h, reserve, n.stock, waste, n, CanfieldMove(from, k, to), n.depth + 1))
    }
    private fun rate(n: Node): Node {
        var v = 0; var h = 7L + n.reserve
        for (u in 0..3) { v += n.home[u] * 40; h = h * 17 + n.home[u] }
        v -= n.reserve * 30; v -= (n.stock.size + n.waste.size) * 2
        var all = 0L; for (c in 0..3) { var x = 3L; for (b in n.cols[c]) x = mix(x * 37 + b); all += mix(x) }
        var t = 11L; for (b in n.stock) t = mix(t * 41 + b); t = mix(t * 43 + 99); for (b in n.waste) t = mix(t * 41 + b)
        n.value = v - n.depth; n.key = mix(h) xor all xor (t * 31); return n
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    private class CanfieldHeap {
        private var a = arrayOfNulls<Node>(1024); var size = 0; private set
        fun add(n: Node) { if (size == a.size) a = a.copyOf(size * 2); var i = size++; while (i > 0) { val p = (i - 1) / 2; if (a[p]!!.value >= n.value) break; a[i] = a[p]; i = p }; a[i] = n }
        fun take(): Node { val top = a[0]!!; val n = a[--size]!!; a[size] = null; if (size > 0) { var i = 0; while (true) { var k = i * 2 + 1; if (k >= size) break; if (k + 1 < size && a[k + 1]!!.value > a[k]!!.value) k++; if (a[k]!!.value <= n.value) break; a[i] = a[k]; i = k }; a[i] = n }; return top }
    }
}

/** The next [move] on a way that really ends in a win ([line] is all of it), or how many steps to go [back] first. */
class CanfieldHelp(val move: CanfieldMove?, val back: Int = 0, val line: List<CanfieldMove> = emptyList())

object CanfieldHints {
    fun help(s: CanfieldState, budget: Int = 50_000): CanfieldHelp {
        // At the very start of a deal a longer look is worth it: every listed deal can be won from there.
        val k = CanfieldSolver(if (s.moves == 0 || s.past.isEmpty()) budget * 8 else budget); if (k.solve(s)) return CanfieldHelp(k.moves.first(), line = k.moves)
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (CanfieldSolver(budget / 2).solve(Canfield.earlier(s, mid))) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return CanfieldHelp(null, if (good < 0) s.past.size else s.past.size - good)
    }
    /** A sensible move without looking ahead: home, then out of the reserve, then from the pack, then turn. */
    fun guess(s: CanfieldState, avoid: CanfieldMove? = null): CanfieldMove {
        val order = listOf(Canfield.RESERVE, Canfield.WASTE) + (Canfield.COLUMN..Canfield.COLUMN + 3)
        for (p in order) { val c = Canfield.top(s, p) ?: continue; val m = CanfieldMove(p, 1, c.suit); if (Canfield.allowed(s, m)) return m }
        for (p in listOf(Canfield.RESERVE, Canfield.WASTE)) for (d in 0..3) { val m = CanfieldMove(p, 1, Canfield.COLUMN + d); if (m != avoid && Canfield.allowed(s, m) && s.columns[d].isNotEmpty()) return m }
        for (c in 0..3) for (d in 0..3) { val m = CanfieldMove(Canfield.COLUMN + c, s.columns[c].size, Canfield.COLUMN + d); if (m != avoid && s.columns[c].isNotEmpty() && Canfield.allowed(s, m) && s.reserve.isNotEmpty()) return m }
        return Canfield.Turn
    }
}
