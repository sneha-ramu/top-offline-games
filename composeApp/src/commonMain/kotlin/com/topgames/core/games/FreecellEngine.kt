package com.topgames.core.games

import kotlinx.serialization.Serializable

/** FreeCell: every card lies open. [cells] are the four free places, [homes] counts the cards laid off per suit. */
@Serializable
data class FreecellState(
    val level: Int, val endless: Boolean = false, val deal: Int = 0,
    val cells: List<Card?> = listOf(null, null, null, null), val homes: List<Int> = listOf(0, 0, 0, 0), val columns: List<List<Card>>,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val past: List<String> = emptyList()
) {
    val home: Int get() = homes.sum()
}

/** [count] cards from pile [from] to pile [to], numbered as in [Freecell]. */
data class FreecellMove(val from: Int, val count: Int, val to: Int)

object Freecell {
    const val CELL = 0; const val HOME = 4; const val COLUMN = 8

    fun new(level: Int, endless: Boolean = false, deal: Int = level, wins: Int = 0): FreecellState {
        val list = FreecellDeals.all; val at = if (endless) CardRandom(deal * 41L + 7).next(list.size) else Klondike.dealIndex(deal, list.size)
        return from(Klondike.twisted(Cards.shuffled(Cards.deck(), list[at].toLong()), deal), level, endless, deal, wins)
    }
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, deal: Int = 0, wins: Int = 0) = FreecellState(level, endless, deal, columns = List(8) { c -> pack.filterIndexed { i, _ -> i % 8 == c } }, wins = wins)

    fun won(s: FreecellState) = s.home == 52
    fun top(s: FreecellState, pile: Int): Card? = when { pile < HOME -> s.cells[pile]; pile < COLUMN -> s.homes[pile - HOME].let { if (it == 0) null else Cards.of(it, pile - HOME) }; else -> s.columns[pile - COLUMN].lastOrNull() }
    fun fits(c: Card, on: Card) = c.red != on.red && on.rank == c.rank + 1

    /** How many cards can go at once: one, and one more for every free cell, doubled for every empty column besides the goal. */
    fun most(s: FreecellState, to: Int): Int { val free = s.cells.count { it == null }; val empty = s.columns.indices.count { s.columns[it].isEmpty() && COLUMN + it != to }; return (free + 1) shl empty }
    /** Cards at the end of a column that lie in order. */
    fun run(s: FreecellState, column: Int): Int { val c = s.columns[column]; if (c.isEmpty()) return 0; var n = 1; while (n < c.size && fits(c[c.size - n], c[c.size - n - 1])) n++; return n }

    fun pick(s: FreecellState, pile: Int, index: Int): Int = when {
        index < 0 -> 0; pile < HOME -> if (s.cells[pile] != null) 1 else 0; pile < COLUMN -> if (index == s.homes[pile - HOME] - 1) 1 else 0
        else -> { val n = s.columns[pile - COLUMN].size - index; if (n in 1..minOf(run(s, pile - COLUMN), most(s, -1))) n else 0 }
    }
    private fun cards(s: FreecellState, m: FreecellMove): List<Card>? = if (m.from >= COLUMN) { if (m.count in 1..run(s, m.from - COLUMN)) s.columns[m.from - COLUMN].takeLast(m.count) else null } else if (m.count == 1) top(s, m.from)?.let { listOf(it) } else null

    fun allowed(s: FreecellState, m: FreecellMove): Boolean {
        if (m.from == m.to) return false; val c = cards(s, m) ?: return false
        return when {
            m.to < HOME -> m.count == 1 && s.cells[m.to] == null
            m.to < COLUMN -> m.count == 1 && m.from !in HOME until COLUMN && c[0].suit == m.to - HOME && c[0].rank == s.homes[c[0].suit] + 1
            else -> { val on = s.columns[m.to - COLUMN].lastOrNull(); (on == null || fits(c[0], on)) && m.count <= most(s, m.to) }
        }
    }
    fun play(s: FreecellState, m: FreecellMove) = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))
    internal fun step(s: FreecellState, m: FreecellMove): FreecellState {
        val c = cards(s, m)!!; val cells = s.cells.toMutableList(); val homes = s.homes.toMutableList(); val columns = s.columns.toMutableList()
        when { m.from < HOME -> cells[m.from] = null; m.from < COLUMN -> homes[m.from - HOME]--; else -> columns[m.from - COLUMN] = columns[m.from - COLUMN].dropLast(m.count) }
        when { m.to < HOME -> cells[m.to] = c[0]; m.to < COLUMN -> homes[m.to - HOME]++; else -> columns[m.to - COLUMN] = columns[m.to - COLUMN] + c }
        return s.copy(cells = cells, homes = homes, columns = columns)
    }

    fun undo(s: FreecellState) = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    fun earlier(s: FreecellState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: FreecellState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: FreecellState) = s.cells.joinToString(",") { "${it?.id ?: -1}" } + "/" + s.homes.joinToString(",") + s.columns.joinToString("") { "/" + Cards.pack(it) }
    private fun unpack(s: FreecellState, t: String): FreecellState { val p = t.split("/"); return s.copy(cells = p[0].split(",").map { v -> v.toInt().takeIf { it >= 0 }?.let { Card(it) } }, homes = p[1].split(",").map { it.toInt() }, columns = p.drop(2).map { Cards.unpack(it) }) }

    /** Where a tapped card goes by itself: home, onto a column, then for a run an empty column, for a single card a free cell. */
    fun best(s: FreecellState, pile: Int, index: Int): FreecellMove? {
        val n = pick(s, pile, index); if (n == 0 || pile in HOME until COLUMN) return null
        if (n == 1) { val c = top(s, pile)!!; FreecellMove(pile, 1, HOME + c.suit).takeIf { allowed(s, it) }?.let { return it } }
        val to = (COLUMN..COLUMN + 7).map { FreecellMove(pile, n, it) }.filter { allowed(s, it) }
        to.filter { s.columns[it.to - COLUMN].isNotEmpty() }.maxByOrNull { run(s, it.to - COLUMN) }?.let { return it }
        val space = to.firstOrNull { !(pile >= COLUMN && index == 0) }; val cell = if (n == 1 && pile >= COLUMN) s.cells.indexOfFirst { it == null }.takeIf { it >= 0 }?.let { FreecellMove(pile, 1, it) } else null
        return if (n > 1 || cell == null) space else cell
    }

    /** The moves home when nothing is in the way any more, or null. */
    fun finishing(s: FreecellState): List<FreecellMove>? {
        var now = s.copy(past = emptyList()); val out = ArrayList<FreecellMove>()
        while (!won(now)) { val m = ((COLUMN..COLUMN + 7) + (0..3)).firstNotNullOfOrNull { p -> top(now, p)?.let { c -> FreecellMove(p, 1, HOME + c.suit).takeIf { allowed(now, it) } } } ?: return null; now = step(now, m); out += m }
        return out
    }
    fun stars(s: FreecellState) = if (s.hints == 0 && s.undos <= 10) 3 else if (s.hints <= 5) 2 else 1
    fun points(s: FreecellState) = 600 + (250 - s.moves).coerceAtLeast(0) * 2
}

/** Finds a way to win a FreeCell position by always trying the most promising one first. */
class FreecellSolver(private val budget: Int = 60_000) {
    private class Node(val cols: Array<ByteArray>, val cells: ByteArray, val home: ByteArray, val parent: Node?, val move: FreecellMove?, val depth: Int) { var value = 0; var key = 0L }
    var moves: List<FreecellMove> = emptyList(); private set
    var tried = 0; private set
    /** True when every position was looked at, so "no" really means no. */
    var full = false; private set

    private fun rank(c: Byte) = c.toInt() and 15
    private fun suit(c: Byte) = c.toInt() shr 4
    private fun fits(c: Byte, on: Byte) = (suit(c) xor suit(on)) and 1 == 1 && rank(on) == rank(c) + 1
    private fun code(c: Card) = (c.suit * 16 + c.rank).toByte()

    fun solve(s: FreecellState): Boolean {
        val heap = Heap(); val seen = HashSet<Long>(); tried = 0; full = false
        rate(Node(Array(8) { c -> ByteArray(s.columns[c].size) { code(s.columns[c][it]) } }, ByteArray(4) { i -> s.cells[i]?.let { code(it) } ?: 0 }, ByteArray(4) { s.homes[it].toByte() }, null, null, 0)).let { seen.add(it.key); heap.add(it) }
        while (heap.size > 0) {
            if (tried++ > budget) return false
            val n = heap.take(); if (n.home.sum() == 52) { val out = ArrayList<FreecellMove>(); var p: Node? = n; while (p?.move != null) { out += p.move!!; p = p.parent }; moves = out.reversed(); return true }
            spread(n) { if (seen.add(it.key)) heap.add(it) }
        }
        full = true; return false
    }

    private inline fun spread(n: Node, out: (Node) -> Unit) {
        // Cards nothing needs any more go home at once.
        for (p in 0..11) { val c = if (p < 4) n.cells[p] else n.cols[p - 4].lastOrNull() ?: 0; if (c.toInt() == 0) continue; val r = rank(c); val u = suit(c); if (n.home[u].toInt() == r - 1 && (r <= 2 || n.home[(u + 1) and 3] >= r - 1 && n.home[(u + 3) and 3] >= r - 1)) { out(go(n, if (p < 4) p else p + 4, 1, Freecell.HOME + u)); return } }
        val free = n.cells.count { it.toInt() == 0 }; val empty = n.cols.count { it.isEmpty() }; val gap = n.cols.indexOfFirst { it.isEmpty() }; val cell = n.cells.indexOfFirst { it.toInt() == 0 }
        for (p in 0..11) {
            val v = if (p < 4) null else n.cols[p - 4]; val c = if (v == null) n.cells[p] else v.lastOrNull() ?: 0; if (c.toInt() == 0) continue; val from = if (p < 4) p else p + 4
            if (n.home[suit(c)].toInt() == rank(c) - 1) out(go(n, from, 1, Freecell.HOME + suit(c)))
            var run = 1; if (v != null) while (run < v.size && fits(v[v.size - run], v[v.size - run - 1])) run++
            val most = (free + 1) shl empty
            for (d in 0..7) { val w = n.cols[d]; if (w.isEmpty() || d == p - 4) continue; val k = rank(w.last()) - rank(c); if (k in 1..minOf(run, most)) { val first = if (v == null) c else v[v.size - k]; if (fits(first, w.last())) out(go(n, from, k, Freecell.COLUMN + d)) } }
            if (gap >= 0 && (v == null || run < v.size)) out(go(n, from, minOf(run, (free + 1) shl (empty - 1)), Freecell.COLUMN + gap))
            if (v != null && cell >= 0) out(go(n, from, 1, cell))
        }
    }
    private fun go(n: Node, from: Int, k: Int, to: Int): Node {
        val cols = n.cols.copyOf(); val cells = n.cells.copyOf(); val home = n.home.copyOf()
        val c = if (from < 4) byteArrayOf(cells[from]).also { cells[from] = 0 } else { val v = cols[from - 8]; cols[from - 8] = v.copyOf(v.size - k); v.copyOfRange(v.size - k, v.size) }
        when { to < 4 -> cells[to] = c[0]; to < 8 -> home[to - 4]++; else -> cols[to - 8] = cols[to - 8] + c }
        return rate(Node(cols, cells, home, n, FreecellMove(from, k, to), n.depth + 1))
    }
    private fun rate(n: Node): Node {
        var v = 0; var all = 0L; var h = 3L
        for (u in 0..3) { v += n.home[u] * 26; h = h * 17 + n.home[u] }
        var free = 0; for (c in n.cells) { if (c.toInt() == 0) free++ else all += mix(c + 900L) }; v += free * 14
        for (w in n.cols) {
            var x = 5L; for (b in w) x = mix(x * 37 + b); all += mix(x); if (w.isEmpty()) { v += 34; continue }
            // Cards lying above a lower one of their suit, or not in order, are work still to do.
            for (i in 1 until w.size) { if (fits(w[i], w[i - 1])) v += 4; var low = false; for (j in 0 until i) if (rank(w[j]) < rank(w[i])) { low = true; break }; if (low) v -= 5 }
            for (i in w.indices) if (n.home[suit(w[i])].toInt() == rank(w[i]) - 1) v -= (w.size - 1 - i) * 5
        }
        n.value = v - n.depth / 2; n.key = mix(h) xor all; return n
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    private class Heap {
        private var a = arrayOfNulls<Node>(1024); var size = 0; private set
        fun add(n: Node) { if (size == a.size) a = a.copyOf(size * 2); var i = size++; while (i > 0) { val p = (i - 1) / 2; if (a[p]!!.value >= n.value) break; a[i] = a[p]; i = p }; a[i] = n }
        fun take(): Node { val top = a[0]!!; val n = a[--size]!!; a[size] = null; if (size > 0) { var i = 0; while (true) { var k = i * 2 + 1; if (k >= size) break; if (k + 1 < size && a[k + 1]!!.value > a[k]!!.value) k++; if (a[k]!!.value <= n.value) break; a[i] = a[k]; i = k }; a[i] = n }; return top }
    }
}

/** The next [move] on a way that really ends in a win ([line] is all of it), or how many steps to go [back] first. */
class FreecellHelp(val move: FreecellMove?, val back: Int = 0, val line: List<FreecellMove> = emptyList())

object FreecellHints {
    fun help(s: FreecellState, budget: Int = 25_000): FreecellHelp {
        val k = FreecellSolver(budget); if (k.solve(s)) return FreecellHelp(k.moves.first(), line = k.moves)
        var good = -1; var lo = 0; var hi = s.past.lastIndex
        while (lo <= hi) { val mid = (lo + hi) / 2; if (FreecellSolver(budget / 2).solve(Freecell.earlier(s, mid))) { good = mid; lo = mid + 1 } else hi = mid - 1 }
        return FreecellHelp(null, if (good < 0) s.past.size else s.past.size - good)
    }
}
