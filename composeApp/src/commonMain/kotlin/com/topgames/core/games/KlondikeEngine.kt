package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Klondike. [stock] and [waste] have their top card last. [homes] counts the cards laid off per suit. In each column the first [hidden] cards lie face down.
 * [past] holds every earlier position as a short text, so undo has no end.
 */
@Serializable
data class KlondikeState(
    val level: Int, val endless: Boolean = false, val draw: Int = 1, val deal: Int = 0,
    val stock: List<Card>, val waste: List<Card> = emptyList(), val homes: List<Int> = listOf(0, 0, 0, 0),
    val columns: List<List<Card>>, val hidden: List<Int>,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val wins: Int = 0, val past: List<String> = emptyList()
) {
    val home: Int get() = homes.sum()
}

/** [count] cards from pile [from] to pile [to]. Piles: see [Klondike]. `KlondikeMove(STOCK, 0, WASTE)` turns over new cards. */
data class KlondikeMove(val from: Int, val count: Int, val to: Int)

object Klondike {
    const val STOCK = 0; const val WASTE = 1; const val HOME = 2; const val COLUMN = 6
    fun isHome(p: Int) = p in HOME until COLUMN
    private val Turn = KlondikeMove(STOCK, 0, WASTE)

    /** Level 1 to 9 turn one card; after that every other level turns three. The deals get harder slowly and never stop. */
    fun new(level: Int, endless: Boolean = false, draw: Int = if (!endless && level >= 10 && level % 2 == 0) 3 else 1, deal: Int = level, wins: Int = 0): KlondikeState {
        val list = if (draw == 3) KlondikeDeals.three else KlondikeDeals.one; val k = if (draw == 3) deal / 2 else if (deal > 9 && !endless) deal / 2 + 5 else deal
        val at = if (endless) CardRandom(deal.toLong() * 31 + draw).next(list.size) else dealIndex(k, list.size)
        return from(twisted(Cards.shuffled(Cards.deck(), list[at].toLong()), deal), level, endless, draw, deal, wins)
    }

    /** Easy deals first; after the first 70 a mix of the harder ones for ever. */
    internal fun dealIndex(k: Int, size: Int) = if (k < 70) (k * size / 110).coerceIn(0, size - 1) else size / 3 + CardRandom(k * 7919L).next(size - size / 3)

    /** The same deal with suits of one colour, or the two colours, changed over: looks new, plays the same, so it can still be won. */
    internal fun twisted(cards: List<Card>, by: Int): List<Card> {
        val t = CardRandom(by * 104729L + 5).next(8); val suits = intArrayOf(0, 1, 2, 3); if (t and 1 != 0) { suits[0] = 2; suits[2] = 0 }; if (t and 2 != 0) { suits[1] = 3; suits[3] = 1 }
        return cards.map { c -> val s = suits[c.suit]; Cards.of(c.rank, if (t and 4 != 0) s xor 1 else s, c.id / 52) }
    }

    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, draw: Int = 1, deal: Int = 0, wins: Int = 0): KlondikeState {
        var i = 0; val columns = List(7) { c -> List(c + 1) { pack[i++] } }
        return KlondikeState(level, endless, draw, deal, pack.subList(i, 52).reversed(), columns = columns, hidden = List(7) { it }, wins = wins)
    }

    fun won(s: KlondikeState) = s.home == 52
    fun top(s: KlondikeState, pile: Int): Card? = when { pile == STOCK -> null; pile == WASTE -> s.waste.lastOrNull(); pile < COLUMN -> s.homes[pile - HOME].let { if (it == 0) null else Cards.of(it, pile - HOME) }; else -> s.columns[pile - COLUMN].lastOrNull() }

    /** How many cards come along when card [index] of a pile is picked up; 0 when it can't be. */
    fun pick(s: KlondikeState, pile: Int, index: Int): Int = when {
        pile == WASTE -> if (index == s.waste.lastIndex && index >= 0) 1 else 0
        isHome(pile) -> if (index >= 0 && index == s.homes[pile - HOME] - 1) 1 else 0
        pile >= COLUMN -> { val c = s.columns[pile - COLUMN]; if (index < s.hidden[pile - COLUMN] || index > c.lastIndex) 0 else c.size - index }
        else -> 0
    }

    fun fits(card: Card, on: Card?) = if (on == null) card.rank == 13 else on.red != card.red && on.rank == card.rank + 1

    fun allowed(s: KlondikeState, m: KlondikeMove): Boolean {
        if (m == Turn) return s.stock.isNotEmpty() || s.waste.isNotEmpty()
        if (m.from == m.to || m.count < 1) return false
        val cards = cardsOf(s, m) ?: return false
        return when { isHome(m.to) -> m.count == 1 && !isHome(m.from) && cards[0].suit == m.to - HOME && cards[0].rank == s.homes[cards[0].suit] + 1; m.to >= COLUMN -> fits(cards[0], s.columns[m.to - COLUMN].lastOrNull()); else -> false }
    }
    private fun cardsOf(s: KlondikeState, m: KlondikeMove): List<Card>? = when {
        m.from == WASTE || isHome(m.from) -> if (m.count == 1) top(s, m.from)?.let { listOf(it) } else null
        m.from >= COLUMN -> { val c = s.columns[m.from - COLUMN]; if (m.count <= c.size - s.hidden[m.from - COLUMN]) c.takeLast(m.count) else null }
        else -> null
    }

    /** The position after [m], remembered for undo. The move must be [allowed]. */
    fun play(s: KlondikeState, m: KlondikeMove): KlondikeState = step(s, m).copy(moves = s.moves + 1, past = s.past + pack(s))

    private fun step(s: KlondikeState, m: KlondikeMove): KlondikeState {
        if (m == Turn) return if (s.stock.isEmpty()) s.copy(stock = s.waste.reversed(), waste = emptyList()) else { val n = minOf(s.draw, s.stock.size); s.copy(stock = s.stock.dropLast(n), waste = s.waste + s.stock.takeLast(n).reversed()) }
        val cards = cardsOf(s, m)!!; var waste = s.waste; val homes = s.homes.toMutableList(); val columns = s.columns.toMutableList(); val hidden = s.hidden.toMutableList()
        when { m.from == WASTE -> waste = waste.dropLast(1); isHome(m.from) -> homes[m.from - HOME]--; else -> { val c = m.from - COLUMN; columns[c] = columns[c].dropLast(m.count); if (hidden[c] > 0 && hidden[c] == columns[c].size) hidden[c]-- } }
        if (isHome(m.to)) homes[m.to - HOME]++ else columns[m.to - COLUMN] = columns[m.to - COLUMN] + cards
        return s.copy(waste = waste, homes = homes, columns = columns, hidden = hidden)
    }

    fun undo(s: KlondikeState): KlondikeState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, moves = s.moves + 1, past = s.past.dropLast(1))
    /** The position before move number [i]. */
    fun earlier(s: KlondikeState, i: Int): KlondikeState = unpack(s, s.past[i]).copy(past = s.past.take(i))
    /** Back to the first position of this deal. Can be undone too. */
    fun restart(s: KlondikeState): KlondikeState = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(moves = 0, past = s.past + pack(s))

    private fun pack(s: KlondikeState) = (listOf(Cards.pack(s.stock), Cards.pack(s.waste), s.homes.joinToString(",")) + s.columns.mapIndexed { i, c -> "${s.hidden[i]}${Cards.pack(c)}" }).joinToString("/")
    private fun unpack(s: KlondikeState, text: String): KlondikeState { val p = text.split("/"); return s.copy(stock = Cards.unpack(p[0]), waste = Cards.unpack(p[1]), homes = p[2].split(",").map { it.toInt() }, columns = p.drop(3).map { Cards.unpack(it.drop(1)) }, hidden = p.drop(3).map { it[0].digitToInt() }) }

    /** Where a tapped card goes by itself: home first, then the column where it helps most. */
    fun best(s: KlondikeState, pile: Int, index: Int): KlondikeMove? {
        val n = pick(s, pile, index); if (n == 0) return null
        if (n == 1 && !isHome(pile)) { val c = top(s, pile)!!; KlondikeMove(pile, 1, HOME + c.suit).takeIf { allowed(s, it) }?.let { return it } }
        val at = pile - COLUMN
        return (0..6).map { KlondikeMove(pile, n, COLUMN + it) }.filter { allowed(s, it) && !(pile >= COLUMN && index == 0 && s.columns[it.to - COLUMN].isEmpty()) }
            .maxByOrNull { m -> val to = s.columns[m.to - COLUMN]; (if (to.isEmpty()) 0 else 10 + s.hidden[m.to - COLUMN]) - (if (m.to - COLUMN == at) 99 else 0) }
    }

    /** True when nothing is face down any more and the rest runs home by itself. */
    fun canFinish(s: KlondikeState): Boolean = !won(s) && s.hidden.all { it == 0 } && finishing(s) != null
    /** The moves that bring everything home, or null. */
    fun finishing(s: KlondikeState): List<KlondikeMove>? {
        var now = s.copy(past = emptyList()); val out = ArrayList<KlondikeMove>(); var idle = 0
        while (!won(now)) {
            val up = (listOf(WASTE) + (COLUMN..COLUMN + 6)).firstNotNullOfOrNull { p -> top(now, p)?.let { c -> KlondikeMove(p, 1, HOME + c.suit).takeIf { allowed(now, it) } } }
            val m = up ?: Turn.takeIf { allowed(now, it) && idle < 2 * (now.stock.size + now.waste.size) / now.draw + 4 } ?: return null
            idle = if (up != null) 0 else idle + 1; now = step(now, m); out += m
        }
        return out
    }

    fun stars(s: KlondikeState) = if (s.hints == 0 && s.undos <= 6) 3 else if (s.hints <= 4) 2 else 1
    fun points(s: KlondikeState) = 500 + (300 - s.moves).coerceAtLeast(0) * 2 + (if (s.draw == 3) 200 else 0)
    val turn: KlondikeMove get() = Turn
}

/**
 * Finds a way to win a Klondike position, knowing all cards. Used to choose deals that can be won, and for hints that really lead to the end.
 * The stock is seen as one row in which every card the player could reach by turning over is one move away.
 */
class KlondikeSolver(private val draw: Int, private val budget: Int = 60_000) {
    enum class Answer { WON, LOST, UNKNOWN }
    private class Node(val cols: Array<IntArray>, val hid: IntArray, val home: IntArray, val talon: IntArray, val p: Int)
    private class Step(val m: KlondikeMove, val turns: Int, val rank: Int)

    private val seen = HashSet<Long>(); private var nodes = 0; private val path = ArrayList<Step>(); private var full = true
    val tried: Int get() = nodes
    /** The winning moves in player's steps, after [solve] said WON. */
    val solution: List<KlondikeMove> get() = path.flatMap { s -> List(s.turns) { Klondike.turn } + s.m }

    fun solve(s: KlondikeState): Answer {
        seen.clear(); path.clear(); nodes = 0; full = true
        val ok = search(Node(Array(7) { c -> IntArray(s.columns[c].size) { s.columns[c][it].id } }, s.hidden.toIntArray(), s.homes.toIntArray(), (s.waste + s.stock.reversed()).map { it.id }.toIntArray(), s.waste.size), -1, -1)
        return if (ok) Answer.WON else if (full) Answer.LOST else Answer.UNKNOWN
    }

    private fun rank(c: Int) = c % 13 + 1
    private fun suit(c: Int) = c / 13
    private fun red(c: Int) = c / 13 and 1 == 1
    private fun fits(c: Int, on: Int) = red(c) != red(on) && rank(on) == rank(c) + 1

    private fun key(n: Node): Long {
        var h = 17L; for (i in 0..3) h = h * 31 + n.home[i]
        var all = 0L
        for (c in 0..6) { var x = n.hid[c] + 7L; for (v in n.cols[c]) x = mix(x * 131 + v + 1); all += mix(x) }
        var t = if (draw == 1) 3L else n.p + 3L; for (v in n.talon) t = mix(t * 131 + v + 1)
        return mix(h) xor mix(all + 99) xor mix(t * 7 + 1)
    }
    private fun mix(v: Long): Long { var z = v * -0x61c8864680b583ebL; z = (z xor (z ushr 29)) * -0x40a7b892e31b1a47L; return z xor (z ushr 32) }

    private fun search(n: Node, lastFrom: Int, lastTo: Int): Boolean {
        if (n.home.sum() == 52) return true
        if (nodes >= budget) { full = false; return false }
        if (path.size > 400) { full = false; return false }
        if (!seen.add(key(n))) return false
        nodes++
        val safe = safeHome(n)
        if (safe != null) { path += safe; if (search(after(n, safe), -1, -1)) return true; path.removeAt(path.lastIndex); return false }
        for (s in steps(n)) {
            if (s.m.from == lastTo && s.m.to == lastFrom && s.m.from >= Klondike.COLUMN) continue
            path += s; if (search(after(n, s), s.m.from, s.m.to)) return true; path.removeAt(path.lastIndex)
        }
        return false
    }

    /** A card nothing could need any more goes home without a thought. */
    private fun safeHome(n: Node): Step? {
        fun safe(c: Int): Boolean { val r = rank(c); if (n.home[suit(c)] != r - 1) return false; if (r <= 2) return true; val o = if (red(c)) intArrayOf(0, 2) else intArrayOf(1, 3); return n.home[o[0]] >= r - 1 && n.home[o[1]] >= r - 1 }
        for (c in 0..6) { val v = n.cols[c]; if (v.isNotEmpty() && safe(v.last())) return Step(KlondikeMove(Klondike.COLUMN + c, 1, Klondike.HOME + suit(v.last())), 0, 0) }
        if (n.p > 0 && draw == 1 && safe(n.talon[n.p - 1])) return Step(KlondikeMove(Klondike.WASTE, 1, Klondike.HOME + suit(n.talon[n.p - 1])), 0, 0)
        return null
    }

    private fun steps(n: Node): List<Step> {
        val out = ArrayList<Step>(24); var empty = -1; for (c in 0..6) if (n.cols[c].isEmpty()) { empty = c; break }
        for (c in 0..6) {
            val v = n.cols[c]; if (v.isEmpty()) continue; val h = n.hid[c]; val last = v.last()
            if (n.home[suit(last)] == rank(last) - 1) out += Step(KlondikeMove(Klondike.COLUMN + c, 1, Klondike.HOME + suit(last)), 0, if (v.size - 1 == h && h > 0) 95 + h else 60)
            for (d in 0..6) {
                if (d == c) continue; val w = n.cols[d]
                if (w.isEmpty()) { if (d == empty && h > 0 && rank(v[h]) == 13) out += Step(KlondikeMove(Klondike.COLUMN + c, v.size - h, Klondike.COLUMN + d), 0, 80 + h); continue }
                for (i in h until v.size) if (fits(v[i], w.last())) {
                    // A whole run uncovers a card or a space; part of a run only helps when the card under it can go home.
                    if (i == h) out += Step(KlondikeMove(Klondike.COLUMN + c, v.size - i, Klondike.COLUMN + d), 0, if (h > 0) 90 + h else 40)
                    else if (n.home[suit(v[i - 1])] == rank(v[i - 1]) - 1) out += Step(KlondikeMove(Klondike.COLUMN + c, v.size - i, Klondike.COLUMN + d), 0, 45)
                }
            }
        }
        // Every card of the stock that can be reached by turning over.
        val size = n.talon.size
        if (size > 0) {
            var p = n.p; var turns = 0; var round = false; val hit = HashSet<Int>()
            while (true) {
                if (p > 0 && hit.add(p - 1)) {
                    val v = n.talon[p - 1]; val cost = turns.coerceAtMost(12)
                    if (n.home[suit(v)] == rank(v) - 1) out += Step(KlondikeMove(Klondike.WASTE, 1, Klondike.HOME + suit(v)), turns, 58 - cost / 3)
                    for (d in 0..6) { val w = n.cols[d]; if (if (w.isEmpty()) d == empty && rank(v) == 13 else fits(v, w.last())) out += Step(KlondikeMove(Klondike.WASTE, 1, Klondike.COLUMN + d), turns, 50 - cost) }
                }
                if (p >= size) { if (round) break; round = true; p = 0; turns++; continue }
                p = minOf(size, p + draw); turns++
                if (round && p > n.p + draw) break
            }
        }
        // Taking a card back from home is rarely needed but sometimes the only way.
        for (s in 0..3) if (n.home[s] > 2) { val v = s * 13 + n.home[s] - 1; for (d in 0..6) { val w = n.cols[d]; if (w.isNotEmpty() && fits(v, w.last())) out += Step(KlondikeMove(Klondike.HOME + s, 1, Klondike.COLUMN + d), 0, 5) } }
        out.sortByDescending { it.rank }
        return out
    }

    private fun after(n: Node, s: Step): Node {
        val cols = n.cols.copyOf(); val hid = n.hid.copyOf(); val home = n.home.copyOf(); var talon = n.talon; var p = n.p; val m = s.m; val cards: IntArray
        when {
            m.from == Klondike.WASTE -> {
                var q = n.p; repeat(s.turns) { q = if (q >= talon.size) 0 else minOf(talon.size, q + draw) }
                cards = intArrayOf(talon[q - 1]); talon = IntArray(talon.size - 1) { if (it < q - 1) n.talon[it] else n.talon[it + 1] }; p = q - 1
            }
            Klondike.isHome(m.from) -> { val u = m.from - Klondike.HOME; cards = intArrayOf(u * 13 + home[u] - 1); home[u]-- }
            else -> { val c = m.from - Klondike.COLUMN; val v = cols[c]; cards = v.copyOfRange(v.size - m.count, v.size); cols[c] = v.copyOf(v.size - m.count); if (hid[c] > 0 && hid[c] == cols[c].size) hid[c]-- }
        }
        if (Klondike.isHome(m.to)) home[m.to - Klondike.HOME]++ else cols[m.to - Klondike.COLUMN] = cols[m.to - Klondike.COLUMN] + cards
        return Node(cols, hid, home, talon, p)
    }
}

/** A hint: the next move, whether it really leads to the win ([line] is then the whole way), or how many steps to go back first. */
class KlondikeHelp(val move: KlondikeMove?, val sure: Boolean, val back: Int = 0, val line: List<KlondikeMove> = emptyList())

object KlondikeHints {
    /** Looks for a whole way to win. When the game can't be won any more it finds the latest earlier position that can. Takes part of a second: call it away from the screen's thread. */
    fun help(s: KlondikeState, budget: Int = 40_000): KlondikeHelp {
        val solver = KlondikeSolver(s.draw, budget); val a = solver.solve(s)
        if (a == KlondikeSolver.Answer.WON) return KlondikeHelp(solver.solution.first(), true, line = solver.solution)
        if (a == KlondikeSolver.Answer.LOST && s.past.isNotEmpty()) {
            // Whatever can be won now could be won before, so halving the way back finds the last good position quickly.
            var good = -1; var lo = 0; var hi = s.past.lastIndex
            while (lo <= hi) { val mid = (lo + hi) / 2; if (KlondikeSolver(s.draw, budget / 2).solve(Klondike.earlier(s, mid)) == KlondikeSolver.Answer.WON) { good = mid; lo = mid + 1 } else hi = mid - 1 }
            return KlondikeHelp(null, true, if (good < 0) s.past.size else s.past.size - good)
        }
        return KlondikeHelp(guess(s), false)
    }

    /** A sensible move without looking ahead, the way a person plays. */
    fun guess(s: KlondikeState): KlondikeMove? {
        var best: KlondikeMove? = null; var top = -1
        fun offer(m: KlondikeMove, v: Int) { if (v > top && Klondike.allowed(s, m)) { top = v; best = m } }
        for (c in 0..6) {
            val v = s.columns[c]; if (v.isEmpty()) continue; val h = s.hidden[c]; val last = v.last()
            offer(KlondikeMove(Klondike.COLUMN + c, 1, Klondike.HOME + last.suit), if (last.rank <= 2 || v.size - 1 == h) 100 else 60)
            for (d in 0..6) if (d != c && !(h == 0 && s.columns[d].isEmpty())) offer(KlondikeMove(Klondike.COLUMN + c, v.size - h, Klondike.COLUMN + d), if (h > 0) 80 + h else if (kingWaits(s)) 55 else -5)
        }
        s.waste.lastOrNull()?.let { w -> offer(KlondikeMove(Klondike.WASTE, 1, Klondike.HOME + w.suit), if (w.rank <= 2) 99 else 58); for (d in 0..6) offer(KlondikeMove(Klondike.WASTE, 1, Klondike.COLUMN + d), 50) }
        offer(Klondike.turn, 10)
        return best
    }
    private fun kingWaits(s: KlondikeState) = s.waste.lastOrNull()?.rank == 13 || s.columns.indices.any { s.hidden[it] > 0 && s.columns[it].getOrNull(s.hidden[it])?.rank == 13 }
}
