package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.time.TimeSource

/**
 * Spider with two packs in 1, 2 or 4 suits. [stock] is dealt from its end, ten cards at a time. In each column the first [hidden] cards lie face down.
 * A finished run king to ace stays on its column until [Spider.collect] takes it to [done], so the screen can show it complete first.
 */
@Serializable
data class SpiderState(
    val level: Int, val endless: Boolean = false, val suits: Int = 1, val deal: Int = 0,
    val stock: List<Card>, val columns: List<List<Card>>, val hidden: List<Int>, val done: List<List<Card>> = emptyList(),
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val past: List<String> = emptyList()
)

/** [count] cards from column [from] to column [to]; [from] -1 deals ten new cards. */
data class SpiderMove(val from: Int, val count: Int, val to: Int)

object Spider {
    val Deal = SpiderMove(-1, 10, -1)

    fun suitsFor(level: Int) = when { level <= 10 -> 1; level < 25 -> if (level % 5 == 0) 1 else 2; level % 2 == 0 -> 4; else -> 2 }

    private fun place(level: Int, endless: Boolean, suits: Int, deal: Int): Int {
        val size = when (suits) { 1 -> SpiderDeals.one.size; 2 -> SpiderDeals.two.size; else -> SpiderDeals.four.size }
        return if (endless) CardRandom(deal * 37L + suits).next(size) else if (suits == 1 && deal <= 20) (if (deal <= 10) deal * 3 - 3 else deal * 4).coerceIn(0, size - 1) else Klondike.dealIndex(when { suits == 1 -> deal; suits == 4 -> (deal - 23) * 2; deal < 25 -> (deal - 10) * 2; else -> deal }.coerceAtLeast(0), size)
    }
    fun new(level: Int, endless: Boolean = false, suits: Int = suitsFor(level), deal: Int = level, wins: Int = 0): SpiderState {
        val at = place(level, endless, suits, deal)
        val cards = if (suits == 4) { val used = IntArray(52); SpiderDeals.four[at].take(104).map { c -> val f = if (c < 'a') c - 'A' else c - 'a' + 26; Card(f + 52 * used[f]++) } } else pack(when (suits) { 1 -> SpiderDeals.one; else -> SpiderDeals.two }[at].toLong(), suits)
        return twisted(from(cards, level, endless, suits, deal, wins), deal)
    }
    /** The way this four-suit deal was won, for the player's own order of columns. Empty for deals with fewer suits. */
    fun known(s: SpiderState): List<SpiderMove> {
        if (s.suits != 4) return emptyList()
        val order = order(s.deal); val here = IntArray(10); order.forEachIndexed { i, c -> here[c] = i }
        return SpiderDeals.four[place(s.level, s.endless, 4, s.deal)].substring(105).chunked(2).map { t -> if (t == "zz") Deal else { val v = t.toInt(36); SpiderMove(here[v / 120], v % 12 + 1, here[v / 12 % 10]) } }
    }
    fun pack(seed: Long, suits: Int) = Cards.shuffled(when (suits) { 1 -> Cards.deck(8, listOf(Cards.SPADES)); 2 -> Cards.deck(4, listOf(Cards.SPADES, Cards.HEARTS)); else -> Cards.deck(2) }, seed)

    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, suits: Int = 1, deal: Int = 0, wins: Int = 0): SpiderState {
        var i = 0; val columns = List(10) { c -> List(if (c < 4) 6 else 5) { pack[i++] } }
        return SpiderState(level, endless, suits, deal, pack.subList(i, 104), columns, columns.map { it.size - 1 }, wins = wins)
    }

    private fun order(by: Int): List<Int> { val r = CardRandom(by * 7717L + 3); fun mix(a: MutableList<Int>) { for (i in a.lastIndex downTo 1) { val k = r.next(i + 1); val t = a[i]; a[i] = a[k]; a[k] = t } }; return (0..3).toMutableList().also(::mix) + (4..9).toMutableList().also(::mix) }
    /** Changes columns of the same height over, with their share of every later row: looks new, plays the same. */
    internal fun twisted(s: SpiderState, by: Int): SpiderState {
        // A row is taken from the end of the stock: its last card goes to the first column.
        val order = order(by); val stock = s.stock.chunked(10).flatMap { row -> val lie = row.reversed(); order.map { lie[it] }.reversed() }
        return s.copy(columns = order.map { s.columns[it] }, hidden = order.map { s.hidden[it] }, stock = stock)
    }

    fun won(s: SpiderState) = s.done.size == 8

    /** How many cards at the end of a column hang together: one suit, each one lower. */
    fun run(s: SpiderState, column: Int): Int { val c = s.columns[column]; if (c.isEmpty()) return 0; var n = 1; while (c.size - n > s.hidden[column] && c[c.size - n - 1].let { it.suit == c[c.size - n].suit && it.rank == c[c.size - n].rank + 1 }) n++; return n }
    fun pick(s: SpiderState, column: Int, index: Int): Int { val n = s.columns[column].size - index; return if (index >= 0 && n in 1..run(s, column)) n else 0 }

    fun allowed(s: SpiderState, m: SpiderMove): Boolean {
        if (m == Deal) return s.stock.isNotEmpty() && (s.columns.none { it.isEmpty() } || s.columns.sumOf { it.size } < 10)
        if (m.from == m.to || m.from !in 0..9 || m.to !in 0..9 || m.count !in 1..run(s, m.from)) return false
        val on = s.columns[m.to].lastOrNull() ?: return true; val c = s.columns[m.from]; return on.rank == c[c.size - m.count].rank + 1
    }

    /** The position after [m]. Look at [ready] next. */
    fun play(s: SpiderState, m: SpiderMove): SpiderState = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))
    internal fun step(s: SpiderState, m: SpiderMove): SpiderState {
        val columns = s.columns.toMutableList(); val hidden = s.hidden.toMutableList()
        if (m == Deal) { val row = s.stock.takeLast(10).reversed(); for (i in row.indices) columns[i] = columns[i] + row[i]; return s.copy(stock = s.stock.dropLast(10), columns = columns) }
        val cards = columns[m.from].takeLast(m.count); columns[m.from] = columns[m.from].dropLast(m.count); if (hidden[m.from] > 0 && hidden[m.from] == columns[m.from].size) hidden[m.from]--
        columns[m.to] = columns[m.to] + cards; return s.copy(columns = columns, hidden = hidden)
    }
    /** The column holding a whole run from king to ace, or -1. */
    fun ready(s: SpiderState) = (0..9).firstOrNull { run(s, it) == 13 } ?: -1
    /** Takes a whole run off the table. Belongs to the move before it. */
    fun collect(s: SpiderState): SpiderState {
        val c = ready(s); if (c < 0) return s
        val columns = s.columns.toMutableList(); val hidden = s.hidden.toMutableList(); val cards = columns[c].takeLast(13); columns[c] = columns[c].dropLast(13); if (hidden[c] > 0 && hidden[c] == columns[c].size) hidden[c]--
        return s.copy(columns = columns, hidden = hidden, done = s.done + listOf(cards))
    }

    fun undo(s: SpiderState): SpiderState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    /** The deal as it was at the beginning. */
    fun start(s: SpiderState) = new(s.level, s.endless, s.suits, s.deal, s.wins)
    fun earlier(s: SpiderState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: SpiderState): SpiderState = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))
    private fun pack(s: SpiderState) = "${Cards.pack(s.stock)}/${Cards.pack(s.done.flatten())}/" + s.columns.indices.joinToString("/") { "${s.hidden[it]}${Cards.pack(s.columns[it])}" }
    private fun unpack(s: SpiderState, t: String): SpiderState { val p = t.split("/"); return s.copy(stock = Cards.unpack(p[0]), done = Cards.unpack(p[1]).chunked(13), columns = p.drop(2).map { Cards.unpack(it.drop(1)) }, hidden = p.drop(2).map { it[0].digitToInt() }) }

    /** Where a tapped card goes by itself: onto its own suit first, then the longest run it fits, a space last. */
    fun best(s: SpiderState, column: Int, index: Int): SpiderMove? {
        val n = pick(s, column, index); if (n == 0) return null; val card = s.columns[column][index]
        return (0..9).map { SpiderMove(column, n, it) }.filter { allowed(s, it) && !(index == 0 && s.columns[it.to].isEmpty()) }
            .maxByOrNull { m -> val on = s.columns[m.to].lastOrNull(); if (on == null) 0 else if (on.suit == card.suit) 100 + run(s, m.to) else 10 - s.hidden[m.to] }
    }

    fun stars(s: SpiderState) = if (s.hints == 0 && s.undos <= 10) 3 else if (s.hints <= 5) 2 else 1
    fun points(s: SpiderState) = 500 * (if (s.suits == 4) 3 else s.suits) + (400 - s.moves).coerceAtLeast(0)
}

/**
 * Looks for a way to finish a Spider game, knowing all cards. Between two deals it follows the most orderly positions first; the best few of each
 * stage are dealt on. Not finding one proves nothing, finding one gives every move.
 */
class SpiderSolver(private val perStage: Int = 4000, private val keep: Int = 60, private val millis: Long = Long.MAX_VALUE) {
    private class Node(val cols: Array<ByteArray>, val hid: ByteArray, val left: Int, val done: Int, val parent: Node?, val move: SpiderMove?) { var value = 0; var key = 0L }
    private lateinit var stock: ByteArray
    var moves: List<SpiderMove> = emptyList(); private set

    fun solve(s: SpiderState): Boolean {
        stock = ByteArray(s.stock.size) { code(s.stock[it]) }; val clock = TimeSource.Monotonic.markNow()
        var stage = listOf(rate(Node(Array(10) { c -> ByteArray(s.columns[c].size) { code(s.columns[c][it]) } }, ByteArray(10) { s.hidden[it].toByte() }, s.stock.size, s.done.size, null, null)))
        while (true) {
            val seen = HashSet<Long>(); val heap = Heap(); for (n in stage) if (seen.add(n.key)) heap.add(n)
            val ends = ArrayList<Node>(); var count = 0
            while (heap.size > 0 && count++ < perStage) {
                if (count and 63 == 0 && clock.elapsedNow().inWholeMilliseconds > millis) return false
                val n = heap.take(); if (n.done == 8) { val out = ArrayList<SpiderMove>(); var p: Node? = n; while (p?.move != null) { out += p.move!!; p = p.parent }; moves = out.reversed(); return true }
                if (n.left > 0 && (n.cols.none { it.isEmpty() } || n.cols.sumOf { it.size } < 10)) ends += n
                spread(n) { if (seen.add(it.key)) heap.add(it) }
            }
            if (ends.isEmpty()) return false
            stage = ends.sortedByDescending { it.value }.take(keep).map { n -> val cols = Array(10) { c -> n.cols[c] + stock[n.left - 1 - c] }; tidy(cols, n.hid.copyOf(), n.left - 10, n.done, n, Spider.Deal) }
        }
    }
    private fun code(c: Card) = (c.suit * 16 + c.rank).toByte()

    private fun tidy(cols: Array<ByteArray>, hid: ByteArray, left: Int, done0: Int, parent: Node, move: SpiderMove): Node {
        var done = done0
        for (c in 0..9) { val v = cols[c]; if (v.size - hid[c] >= 13 && v.last().toInt() and 15 == 1) { var n = 1; while (n < 13 && v[v.size - n - 1] == (v[v.size - n] + 1).toByte()) n++; if (n == 13) { cols[c] = v.copyOf(v.size - 13); done++; if (hid[c] > 0 && hid[c].toInt() == cols[c].size) hid[c]-- } } }
        return rate(Node(cols, hid, left, done, parent, move))
    }

    private inline fun spread(n: Node, out: (Node) -> Unit) {
        val empty = n.cols.indexOfFirst { it.isEmpty() }
        for (a in 0..9) {
            val v = n.cols[a]; if (v.isEmpty()) continue
            var run = 1; while (v.size - run > n.hid[a] && v[v.size - run - 1] == (v[v.size - run] + 1).toByte()) run++
            for (b in 0..9) {
                if (a == b) continue; val w = n.cols[b]
                if (w.isEmpty()) { if (b != empty) continue; for (k in if (run == 1) intArrayOf(1) else intArrayOf(run, 1)) if (k < v.size) out(shift(n, a, k, b)) }
                else { val need = (w.last().toInt() and 15) - 1; val low = v.last().toInt() and 15; val k = need - low + 1; if (k in 1..run) out(shift(n, a, k, b)) }
            }
        }
    }
    private fun shift(n: Node, a: Int, k: Int, b: Int): Node {
        val cols = n.cols.copyOf(); val hid = n.hid.copyOf(); val v = cols[a]; cols[b] = cols[b] + v.copyOfRange(v.size - k, v.size); cols[a] = v.copyOf(v.size - k); if (hid[a] > 0 && hid[a].toInt() == v.size - k) hid[a]--
        return tidy(cols, hid, n.left, n.done, n, SpiderMove(a, k, b))
    }

    /** How orderly a position is, and a number to recognise it by. */
    private fun rate(n: Node): Node {
        var v = n.done * 700; var all = n.left * 1_000_003L
        for (c in 0..9) {
            val w = n.cols[c]; val h = n.hid[c].toInt(); var x = h + 5L; for (b in w) x = mix(x * 37 + b); all += mix(x)
            if (w.isEmpty()) { v += 75; continue }
            v -= h * 22 + (if (h > 0) 10 else 0); var run = 1
            for (i in h + 1 until w.size) { if (w[i] + 1 == w[i - 1].toInt()) { run++; v += 6 + run * 2 } else { run = 1; v += if ((w[i].toInt() and 15) + 1 == w[i - 1].toInt() and 15) 1 else if (w[i].toInt() and 15 < w[i - 1].toInt() and 15) -9 else -16 } }
            if (h == 0 && w[0].toInt() and 15 == 13) v += 12
        }
        n.value = v; n.key = all; return n
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    /** Best value first. */
    private class Heap {
        private var a = arrayOfNulls<Node>(1024); var size = 0; private set
        fun add(n: Node) { if (size == a.size) a = a.copyOf(size * 2); var i = size++; while (i > 0) { val p = (i - 1) / 2; if (a[p]!!.value >= n.value) break; a[i] = a[p]; i = p }; a[i] = n }
        fun take(): Node { val top = a[0]!!; val n = a[--size]!!; a[size] = null; if (size > 0) { var i = 0; while (true) { var k = i * 2 + 1; if (k >= size) break; if (k + 1 < size && a[k + 1]!!.value > a[k]!!.value) k++; if (a[k]!!.value <= n.value) break; a[i] = a[k]; i = k }; a[i] = n }; return top }
    }
}

/** The next [move]; [line] is the whole way to the end when one was found. Without a move: how many steps to go [back] first (0: not known). */
class SpiderHelp(val move: SpiderMove?, val line: List<SpiderMove> = emptyList(), val back: Int = 0)

object SpiderHints {
    fun help(s: SpiderState, millis: Long = 2000): SpiderHelp {
        // Four suits: where does the player still follow the way this deal was won before?
        val way = Spider.known(s); var last = -1; var rest = emptyList<SpiderMove>()
        if (way.isNotEmpty()) {
            val seen = HashMap<List<List<Card>>, Int>(); for (i in s.past.indices) seen[Spider.earlier(s, i).columns] = i; seen[s.columns] = s.past.size
            var n = Spider.start(s); for (i in way.indices) { seen[n.columns]?.let { if (it >= last) { last = it; rest = way.drop(i) } }; n = Spider.step(n, way[i]); seen[n.columns]?.let { if (it > last) { last = it; rest = way.drop(i + 1) } }; while (Spider.ready(n) >= 0) n = Spider.collect(n) }
            if (last == s.past.size && rest.isNotEmpty()) return SpiderHelp(rest.first(), rest)
        }
        fun look(p: SpiderState, ms: Long) = SpiderSolver(if (p.suits == 4) 5000 else 2500, if (p.suits == 4) 60 else 30, ms).let { if (it.solve(p)) it.moves else emptyList() }
        val line = look(s, millis); if (line.isNotEmpty()) return SpiderHelp(line.first(), line)
        guess(s)?.let { return SpiderHelp(it) }
        if (way.isNotEmpty()) return SpiderHelp(null, back = s.past.size - last.coerceAtLeast(0))
        // Nothing left to do: look for the nearest earlier position with a way out.
        var back = 1; while (back < s.past.size) { if (look(Spider.earlier(s, s.past.size - back), millis / 3).isNotEmpty()) return SpiderHelp(null, back = back); back = back * 2 + 1 }
        return SpiderHelp(null, back = s.past.size)
    }

    /** What a careful person would do without looking ahead. */
    fun guess(s: SpiderState): SpiderMove? {
        var best: SpiderMove? = null; var top = 0
        for (a in 0..9) {
            val v = s.columns[a]; val run = Spider.run(s, a); if (run == 0) continue
            for (b in 0..9) for (n in 1..run) {
                val m = SpiderMove(a, n, b); if (a == b || !Spider.allowed(s, m)) continue; val to = s.columns[b]; val left = v.size - n; val card = v[left]
                val under = v.getOrNull(left - 1); val joined = left > s.hidden[a] && under != null && under.suit == card.suit && under.rank == card.rank + 1
                val was = left > s.hidden[a] && under != null && under.rank == card.rank + 1
                var p = when { to.isEmpty() -> if (n < run || left == 0) -9 else if (left == s.hidden[a]) 14 else 4; to.last().suit == card.suit -> if (joined) 0 else 40 + Spider.run(s, b); else -> if (joined || was) -9 else 10 }
                if (p > 0 && to.isNotEmpty()) { if (left == 0) p += 30 else if (left == s.hidden[a]) p += 26 - s.hidden[a] }
                if (joined && to.isNotEmpty() && to.last().suit == card.suit) p = (Spider.run(s, b) + n - run) * 3 // a longer run than before
                if (p > top) { top = p; best = m }
            }
        }
        if (best == null && Spider.allowed(s, Spider.Deal)) best = Spider.Deal
        if (best == null) { val gap = s.columns.indexOfFirst { it.isEmpty() }; if (gap >= 0 && s.stock.isNotEmpty()) { val a = (0..9).filter { s.columns[it].size > 1 }.minByOrNull { Spider.run(s, it) }; if (a != null) best = SpiderMove(a, if (Spider.run(s, a) == s.columns[a].size) 1 else Spider.run(s, a), gap) } }
        return best
    }
}
