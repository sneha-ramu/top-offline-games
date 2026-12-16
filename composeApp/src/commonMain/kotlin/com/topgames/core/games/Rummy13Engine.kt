package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class RummyPhase { SETUP, DRAW, DISCARD, OVER }

/**
 * Rummy with thirteen cards. Two packs and two printed jokers (ids 104 and 105); one more rank, cut from the pack at the start, is wild too.
 * Player 0 is the person, the others sit clockwise. [groups] is how you laid out your cards. [moves] counts each player's turns in this deal,
 * [out] marks who dropped. [took] and [threw] are what everyone saw each player take from and throw on the open pile.
 */
@Serializable
data class RummyState(
    val level: Int, val endless: Boolean = false, val luck: Long, val players: Int = 2,
    val hands: List<List<Card>> = emptyList(), val groups: List<List<Card>> = emptyList(), val stock: List<Card> = emptyList(), val pile: List<Card> = emptyList(), val wild: Card? = null,
    val turn: Int = 0, val phase: RummyPhase = RummyPhase.SETUP, val drawn: Card? = null, val fromPile: Boolean = false,
    val moves: List<Int> = emptyList(), val out: List<Boolean> = emptyList(), val dealer: Int = 0, val deal: Int = 0,
    val scores: List<Int> = emptyList(), val totals: List<Int> = emptyList(), val winner: Int = -1, val finish: Card? = null,
    val took: List<List<Card>> = emptyList(), val threw: List<List<Card>> = emptyList(),
    val dealsWon: Int = 0, val matches: Int = 0, val hints: Int = 0, val step: Int = 0
)

/** The best way to lay out some cards: the groups, the loose cards, their points, and whether it would be a valid show. */
class RummySplit(val groups: List<List<Card>>, val loose: List<Card>, val penalty: Int, val valid: Boolean)

object Rummy13 {
    const val HAND = 13; const val FIRST_DROP = 20; const val MIDDLE_DROP = 40; const val CAP = 80
    const val PURE = 0; const val SEQ = 1; const val SET = 2; const val BAD = 3
    val KindWords = listOf("Pure sequence", "Sequence", "Set", "")

    fun printed(c: Card) = c.id >= 104
    /** The wild rank: the cut card's rank, or aces when a printed joker is cut. */
    fun wildRank(s: RummyState) = s.wild?.let { if (printed(it)) 1 else it.rank } ?: 0
    fun joker(c: Card, wild: Int) = printed(c) || c.rank == wild
    fun value(c: Card, wild: Int) = if (joker(c, wild)) 0 else if (c.rank == 1 || c.rank > 10) 10 else c.rank
    fun deals(level: Int) = if (level <= 2) 2 else 3
    fun seats(level: Int) = if (level <= 1) 2 else if (level <= 4) 3 else 4

    /** Ranks that all fit in one row of [size] cards, with the ace low or high. */
    private fun fits(ranks: List<Int>, size: Int, exact: Boolean): Boolean {
        for (high in listOf(false, true)) {
            val r = ranks.map { if (it == 1 && high) 14 else it }; if (r.toSet().size != r.size) continue
            val lo = if (high) 2 else 1; val hi = if (high) 14 else 13; val min = r.min(); val max = r.max()
            if (exact) { if (max - min + 1 == size && min >= lo && max <= hi) return true }
            else if (max - min + 1 <= size && maxOf(lo, max - size + 1) <= minOf(min, hi - size + 1)) return true
        }
        return false
    }

    fun kind(g: List<Card>, wild: Int): Int {
        if (g.size < 3) return BAD
        if (g.none { printed(it) } && g.all { it.suit == g[0].suit } && fits(g.map { it.rank }, g.size, true)) return PURE
        val nat = g.filter { !joker(it, wild) }
        if (nat.isEmpty()) return SET
        if (nat.all { it.suit == nat[0].suit } && fits(nat.map { it.rank }, g.size, false)) return SEQ
        if (g.size <= 4 && nat.all { it.rank == nat[0].rank } && nat.map { it.suit }.toSet().size == nat.size) return SET
        return BAD
    }

    /** All layouts of [cards] at once: every subset's best, so that "this hand without card k" is free. */
    class Table(val cards: List<Card>, val wild: Int) {
        val n = cards.size; val full = (1 shl n) - 1
        private val values = IntArray(n) { value(cards[it], wild) }
        private val meldMask: IntArray; private val meldKind: IntArray; private val byLow: Array<IntArray>
        /** Least loose points for each subset and each state: state = pure (0, 1) * 3 + sequences (0, 1, 2+). */
        private val g = IntArray((full + 1) * 6) { INF }; private val how = IntArray((full + 1) * 6); private val from = ByteArray((full + 1) * 6)
        init {
            val masks = ArrayList<Int>(); val kinds = ArrayList<Int>()
            // Only groups whose plain cards share a suit, or share a rank in different suits, can be melds: grow those alone.
            fun grow(from: Int, mask: Int, size: Int, suit: Int, rank: Int, suits: Int, ranks: Long) {
                if (size >= 3) { val k = kind(pick(mask), wild); if (k != BAD) { masks += mask; kinds += k } }
                for (i in from until n) {
                    val c = cards[i]
                    if (joker(c, wild)) { grow(i + 1, mask or (1 shl i), size + 1, suit, rank, suits, ranks); continue }
                    val sameSuit = suit != -2 && (suit == -1 || suit == c.suit) && (ranks shr c.rank and 1L) == 0L
                    val sameRank = rank != -2 && (rank == -1 || rank == c.rank) && (suits shr c.suit and 1) == 0
                    if (!sameSuit && !sameRank) continue
                    grow(i + 1, mask or (1 shl i), size + 1, if (sameSuit) c.suit else -2, if (sameRank) c.rank else -2, suits or (1 shl c.suit), ranks or (1L shl c.rank))
                }
            }
            grow(0, 0, 0, -1, -1, 0, 0L)
            meldMask = masks.toIntArray(); meldKind = kinds.toIntArray()
            byLow = Array(n) { i -> meldMask.indices.filter { lowest(meldMask[it]) == i }.toIntArray() }
            g[0] = 0
            for (mask in 1..full) {
                val i = lowest(mask); val bit = 1 shl i; val rest = mask xor bit; val base = mask * 6
                for (st in 0 until 6) { val v = g[rest * 6 + st]; if (v < INF && v + values[i] < g[base + st]) { g[base + st] = v + values[i]; how[base + st] = 0; from[base + st] = st.toByte() } }
                for (mi in byLow[i]) {
                    val m = meldMask[mi]; if (m and mask != m) continue; val r = mask xor m; val k = meldKind[mi]
                    for (st in 0 until 6) { val v = g[r * 6 + st]; if (v >= INF) continue; val p = st / 3; val q = st % 3
                        val to = (if (k == PURE) 1 else p) * 3 + minOf(2, q + if (k == PURE || k == SEQ) 1 else 0)
                        if (v < g[base + to]) { g[base + to] = v; how[base + to] = mi + 1; from[base + to] = st.toByte() } }
                }
            }
        }
        private fun pick(m: Int) = cards.filterIndexed { i, _ -> m shr i and 1 == 1 }
        fun sum(mask: Int): Int { var s = 0; for (i in 0 until n) if (mask shr i and 1 == 1) s += values[i]; return s }
        /** Points if somebody else declares now. */
        fun penalty(mask: Int = full) = minOf(CAP, minOf(g[mask * 6 + 5], sum(mask)))
        fun valid(mask: Int = full) = g[mask * 6 + 5] == 0
        /** A smooth measure of how far a hand is from a show, for the computer players: lower is better. */
        fun score(mask: Int): Int { var best = INF; for (st in 0 until 6) { val v = g[mask * 6 + st]; if (v >= INF) continue; val p = st / 3; val q = st % 3; best = minOf(best, v + (if (p == 0) 28 else 0) + (2 - q) * 11) }; return best }
        fun without(i: Int) = full xor (1 shl i)
        fun split(mask: Int = full): RummySplit {
            var st = (0 until 6).minByOrNull { val v = g[mask * 6 + it]; if (v >= INF) INF else if (it == 5) v else v + 1000 }!!
            val groups = ArrayList<List<Card>>(); val loose = ArrayList<Card>(); var m = mask
            while (m != 0) { val h = how[m * 6 + st]; val prev = from[m * 6 + st].toInt(); if (h == 0) { val i = lowest(m); loose += cards[i]; m = m xor (1 shl i) } else { val mm = meldMask[h - 1]; groups += sortGroup(pick(mm), wild); m = m xor mm }; st = prev }
            return RummySplit(groups.sortedBy { kind(it, wild) }, loose, penalty(mask), valid(mask))
        }
        companion object { const val INF = 1_000_000 }
    }

    private fun lowest(m: Int): Int { var i = 0; while (m shr i and 1 == 0) i++; return i }

    /** A group in reading order: a sequence from low to high with its jokers in the gaps, a set by suit. */
    fun sortGroup(g: List<Card>, wild: Int): List<Card> {
        val k = kind(g, wild)
        if (k == PURE) { val high = g.any { it.rank == 13 } && g.any { it.rank == 1 }; return g.sortedBy { if (it.rank == 1 && high) 14 else it.rank } }
        if (k == SEQ) {
            val nat = g.filter { !joker(it, wild) }; val js = g.filter { joker(it, wild) }.toMutableList(); val high = nat.any { it.rank >= 10 } && nat.any { it.rank == 1 }
            val r = nat.associateBy { if (it.rank == 1 && high) 14 else it.rank }; val lo = r.keys.min(); val start = minOf(lo, (if (high) 14 else 13) - g.size + 1).coerceAtLeast(if (high) 2 else 1)
            return (start until start + g.size).map { r[it] ?: js.removeAt(0) }
        }
        return g.sortedWith(compareBy({ joker(it, wild) }, { it.suit }))
    }
    /** Loose cards sorted into one group per suit, jokers on their own. */
    fun bySuit(cards: List<Card>, wild: Int): List<List<Card>> {
        val js = cards.filter { joker(it, wild) }; val rest = cards.filter { !joker(it, wild) }
        return rest.groupBy { it.suit }.entries.sortedBy { it.key }.map { e -> e.value.sortedBy { it.rank } } + (if (js.isEmpty()) emptyList() else listOf(js))
    }
    /** Your cards laid out the best way: melds first, the rest by suit. */
    fun tidy(cards: List<Card>, wild: Int): List<List<Card>> { val sp = Table(cards, wild).split(); return sp.groups + bySuit(sp.loose, wild) }

    /** Is the layout [groups] a valid show? Every group a meld, two sequences or more, one of them pure. */
    fun validShow(groups: List<List<Card>>, wild: Int): Boolean {
        val ks = groups.filter { it.isNotEmpty() }.map { kind(it, wild) }
        return ks.isNotEmpty() && ks.none { it == BAD } && ks.count { it == PURE } >= 1 && ks.count { it == PURE || it == SEQ } >= 2
    }
    /** Why [groups] is not a show yet, in a few words. */
    fun whyNot(groups: List<List<Card>>, wild: Int): String {
        val ks = groups.filter { it.isNotEmpty() }.map { kind(it, wild) }
        return when { ks.none { it == PURE } -> "You need a pure sequence"; ks.count { it == PURE || it == SEQ } < 2 -> "You need a second sequence"; else -> "Every group must be a sequence or a set" }
    }
    /** The card to finish with so that the rest of your layout is a show, or null. */
    fun finishCard(s: RummyState): Card? {
        if (s.phase != RummyPhase.DISCARD || s.turn != 0) return null; val w = wildRank(s)
        return s.hands[0].firstOrNull { c -> validShow(s.groups.map { g -> g - c }.filter { it.isNotEmpty() }, w) }
    }

    fun new(level: Int, endless: Boolean = false, luck: Long) = RummyState(level, endless, luck, players = seats(level))
    fun seat(s: RummyState, players: Int) = if (s.phase != RummyPhase.SETUP) s else s.copy(players = players.coerceIn(2, 6))

    /** Shuffles and deals the next deal. A finished match starts again from nothing. */
    fun deal(s: RummyState): RummyState {
        val n = s.players; val fresh = s.phase == RummyPhase.SETUP || matchOver(s) || s.totals.size != n
        val r = CardRandom(s.luck); val all = Cards.shuffled(List(106) { Card(it) }, r.bits()); val dealer = if (fresh && s.deal == 0) n - 1 else (s.dealer + 1) % n
        val hands = List(n) { p -> List(HAND) { i -> all[i * n + p] } }; val used = HAND * n
        val wild = all[used]; val pile = listOf(all[used + 1]); val stock = all.subList(used + 2, all.size).toList()
        val first = (dealer + 1) % n; val w = if (printed(wild)) 1 else wild.rank
        return s.copy(luck = r.state, hands = hands, groups = tidy(hands[0], w), stock = stock, pile = pile, wild = wild, turn = first, phase = RummyPhase.DRAW, drawn = null, fromPile = false,
            moves = List(n) { 0 }, out = List(n) { false }, dealer = dealer, deal = if (fresh) 1 else s.deal + 1, scores = List(n) { 0 }, totals = if (fresh) List(n) { 0 } else s.totals,
            winner = -1, finish = null, took = List(n) { emptyList() }, threw = List(n) { emptyList() }, matches = if (fresh && s.phase != RummyPhase.SETUP) s.matches + 1 else s.matches, step = s.step + 1)
    }

    /** A joker on the open pile stays there. */
    fun mayTakePile(s: RummyState) = s.phase == RummyPhase.DRAW && s.pile.isNotEmpty() && !joker(s.pile.last(), wildRank(s))

    fun draw(s: RummyState, fromPile: Boolean): RummyState {
        if (s.phase != RummyPhase.DRAW || fromPile && !mayTakePile(s)) return s
        var t = s
        if (!fromPile && t.stock.isEmpty()) { val r = CardRandom(t.luck); t = t.copy(stock = Cards.shuffled(t.pile.dropLast(1), r.bits()), pile = t.pile.takeLast(1), luck = r.state) }
        if (!fromPile && t.stock.isEmpty()) return t
        val p = t.turn; val c = if (fromPile) t.pile.last() else t.stock.last()
        return t.copy(hands = t.hands.mapIndexed { i, h -> if (i == p) h + c else h }, groups = if (p == 0) t.groups + listOf(listOf(c)) else t.groups,
            pile = if (fromPile) t.pile.dropLast(1) else t.pile, stock = if (fromPile) t.stock else t.stock.dropLast(1), phase = RummyPhase.DISCARD, drawn = c, fromPile = fromPile,
            took = if (fromPile) t.took.mapIndexed { i, x -> if (i == p) x + c else x } else t.took, step = t.step + 1)
    }

    private fun nextLive(s: RummyState, p: Int): Int { var q = p; repeat(s.players) { q = (q + 1) % s.players; if (!s.out[q]) return q }; return p }

    fun discard(s: RummyState, c: Card): RummyState {
        if (s.phase != RummyPhase.DISCARD || c !in s.hands[s.turn]) return s
        val p = s.turn
        return s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, groups = if (p == 0) s.groups.map { it - c }.filter { it.isNotEmpty() } else s.groups,
            pile = s.pile + c, threw = s.threw.mapIndexed { i, x -> if (i == p) x + c else x }, moves = s.moves.mapIndexed { i, m -> if (i == p) m + 1 else m },
            turn = nextLive(s, p), phase = RummyPhase.DRAW, drawn = null, fromPile = false, step = s.step + 1)
    }

    /** Drop out of this deal: 20 points before your first card, 40 later. Only before drawing. */
    fun mayDrop(s: RummyState, p: Int = s.turn) = s.phase == RummyPhase.DRAW && s.turn == p && !s.out[p] && s.out.count { !it } > 1
    fun drop(s: RummyState): RummyState {
        if (!mayDrop(s)) return s
        val p = s.turn; val cost = if (s.moves[p] == 0) FIRST_DROP else MIDDLE_DROP; val out = s.out.mapIndexed { i, o -> o || i == p }
        val t = s.copy(out = out, scores = s.scores.mapIndexed { i, v -> if (i == p) cost else v }, step = s.step + 1)
        if (out.count { !it } == 1) return end(t, out.indexOfFirst { !it }, null)
        return t.copy(turn = nextLive(t, p))
    }

    /** Declares with [finish] laid face down: the player's other cards must make a show. For you, your own layout counts. */
    fun declare(s: RummyState, finish: Card): RummyState {
        if (s.phase != RummyPhase.DISCARD || finish !in s.hands[s.turn]) return s
        val p = s.turn; val w = wildRank(s)
        // Your own layout counts as it stands; when it is not a show but the cards can make one, the table lays them out for you.
        val laid = s.groups.map { it - finish }.filter { it.isNotEmpty() }
        val best = Table(s.hands[p] - finish, w)
        if (!(p == 0 && validShow(laid, w)) && !best.valid()) return s
        val groups = if (p != 0) s.groups else if (validShow(laid, w)) laid else best.split().groups
        val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - finish else h }, groups = groups)
        return end(t, p, finish)
    }

    private fun end(s: RummyState, winner: Int, finish: Card?): RummyState {
        val w = wildRank(s)
        val scores = List(s.players) { i -> when { i == winner -> 0; s.out[i] -> s.scores[i]; else -> Table(s.hands[i], w).penalty() } }
        val totals = s.totals.mapIndexed { i, v -> v + scores[i] }
        return s.copy(phase = RummyPhase.OVER, winner = winner, finish = finish, scores = scores, totals = totals, dealsWon = s.dealsWon + if (winner == 0) 1 else 0, drawn = null, step = s.step + 1)
    }

    /** Moves card [c] of your hand into group [to] at place [at]; [to] equal to the number of groups makes a new group at the end. */
    fun regroup(s: RummyState, c: Card, to: Int, at: Int): RummyState {
        if (c !in s.hands[0] || s.phase == RummyPhase.OVER) return s
        val from = s.groups.indexOfFirst { c in it }; val gs = s.groups.map { it.toMutableList() }.toMutableList()
        val wasAt = gs[from].indexOf(c); gs[from].remove(c)
        if (to >= gs.size) gs += mutableListOf(c) else { val k = if (to == from && at > wasAt) at - 1 else at; gs[to].add(k.coerceIn(0, gs[to].size), c) }
        return s.copy(groups = gs.filter { it.isNotEmpty() }, step = s.step + 1)
    }
    fun sort(s: RummyState) = if (s.hands.isEmpty()) s else s.copy(groups = tidy(s.hands[0], wildRank(s)), step = s.step + 1)

    fun matchOver(s: RummyState) = !s.endless && s.phase == RummyPhase.OVER && s.deal >= deals(s.level)
    fun youWon(s: RummyState) = s.totals.isNotEmpty() && s.totals[0] <= s.totals.drop(1).min()
    fun stars(s: RummyState): Int { val gap = s.totals.drop(1).min() - s.totals[0]; return if (gap >= 60) 3 else if (gap >= 20) 2 else 1 }
}

/** What a computer player may know: its own cards, the open pile, the wild rank, how many players are still in, and what was seen taken and thrown. */
class RummyView(val mine: List<Card>, val pile: List<Card>, val wild: Int, val live: Int, val turns: Int, val nextTook: List<Card>, val nextThrew: List<Card>, val drawn: Card?, val stock: Int)

object RummyBot {
    fun view(s: RummyState, p: Int = s.turn): RummyView {
        var n = (p + 1) % s.players; while (s.out[n] && n != p) n = (n + 1) % s.players
        return RummyView(s.hands[p], s.pile, Rummy13.wildRank(s), s.out.count { !it }, s.moves[p], s.took[n], s.threw[n], if (s.turn == p) s.drawn else null, s.stock.size)
    }
    fun skill(level: Int) = if (level <= 1) .1f else ((level - 1f) / (level + 4f)).coerceIn(.12f, .95f)

    /** Cards that almost make a meld with [c]: same rank in another suit, or a near neighbour in suit. */
    private fun near(c: Card, rest: List<Card>, wild: Int): Int {
        if (Rummy13.joker(c, wild)) return 12
        var h = 0; for (o in rest) if (!Rummy13.joker(o, wild)) { if (o.rank == c.rank && o.suit != c.suit) h += 2; if (o.suit == c.suit) { val d = kotlin.math.abs(o.rank - c.rank).let { minOf(it, 14 - it) }; if (d == 1) h += 3 else if (d == 2) h += 2 } }
        return h
    }
    private fun feeds(c: Card, v: RummyView): Int { var f = 0; for (t in v.nextTook) { if (t.rank == c.rank) f += 3; if (t.suit == c.suit && kotlin.math.abs(t.rank - c.rank) <= 2) f += 3 }; for (t in v.nextThrew) if (t.rank == c.rank || t.suit == c.suit && kotlin.math.abs(t.rank - c.rank) == 1) f -= 1; return f }

    fun dropFirst(v: RummyView, skill: Float, luck: CardRandom): Boolean {
        if (v.turns > 0 || skill < .35f || v.live <= 2) return false
        val t = Rummy13.Table(v.mine, v.wild); val bad = t.score(t.full) >= 92 && v.mine.count { Rummy13.joker(it, v.wild) } == 0
        return bad && luck.next(100) < (skill * 60).toInt()
    }
    fun takePile(v: RummyView, skill: Float, luck: CardRandom): Boolean {
        val top = v.pile.lastOrNull() ?: return false; if (Rummy13.joker(top, v.wild)) return false
        val t = Rummy13.Table(v.mine + top, v.wild); val k = v.mine.size; val now = t.score(t.without(k))
        val after = (0 until k).minOf { t.score(t.without(it)) }
        if (skill < .3f && luck.next(100) < 30) return luck.next(4) == 0
        return after < now - (if (skill > .6f) 1 else 4)
    }
    /** The card to throw (or to finish with) and whether to declare. */
    fun discard(v: RummyView, skill: Float, luck: CardRandom): Pair<Card, Boolean> {
        val t = Rummy13.Table(v.mine, v.wild)
        // Weaker players sometimes miss a show that is there, and sometimes throw a card without much thought.
        val sees = skill >= .5f || luck.next(100) >= ((.5f - skill) * 120).toInt()
        if (sees) for (i in v.mine.indices) if (t.valid(t.without(i))) return v.mine[i] to true
        if (luck.next(100) < ((1 - skill) * 45).toInt()) { val any = v.mine.filter { !Rummy13.joker(it, v.wild) }; if (any.isNotEmpty()) return any[luck.next(any.size)] to false }
        val best = v.mine.indices.minBy { i -> val c = v.mine[i]; val rest = v.mine - c
            t.score(t.without(i)) * 10 - near(c, rest, v.wild) * (3 + (skill * 5).toInt()) + (if (skill > .5f) feeds(c, v) * (skill * 10).toInt() else 0) + (if (Rummy13.joker(c, v.wild)) 400 else 0) + luck.next(1 + ((1 - skill) * 40).toInt()) }
        return v.mine[best] to false
    }

    /** One action of the player on turn. */
    fun act(s: RummyState, skill: Float, luck: CardRandom): RummyState {
        val v = view(s)
        return when (s.phase) {
            RummyPhase.DRAW -> if (dropFirst(v, skill, luck)) Rummy13.drop(s) else Rummy13.draw(s, Rummy13.mayTakePile(s) && takePile(v, skill, luck))
            RummyPhase.DISCARD -> { val (c, show) = discard(v, skill, luck); if (show) Rummy13.declare(s, c) else Rummy13.discard(s, c) }
            else -> s
        }
    }
}
