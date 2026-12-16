package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class GinPhase { DRAW, DISCARD, OVER }

/** A hand split into melds and the cards left over (deadwood), with the deadwood's value. */
class GinSplit(val melds: List<List<Card>>, val dead: List<Card>, val count: Int)

/**
 * The end of a hand. [kind]: 0 knock, 1 gin, 2 undercut, 3 no winner (the stock ran out). [melds] and [dead] per player, after the
 * defender laid off [laid] onto the knocker's melds. [count] is each player's deadwood; [winner] gains [gained] points.
 */
@Serializable
data class GinShow(val knocker: Int, val kind: Int, val melds: List<List<List<Card>>>, val dead: List<List<Card>>, val laid: List<Card>, val count: List<Int>, val winner: Int, val gained: Int)

/**
 * Two players: 0 is the person, 1 the computer. [pile] is the discard pile, the last card on top. [took] and [threw] remember, for each player,
 * the cards everyone saw them take from the pile and throw away: the computer may use what was seen, never the hidden cards.
 */
@Serializable
data class GinState(
    val level: Int, val endless: Boolean = false, val luck: Long,
    val hands: List<List<Card>> = listOf(emptyList(), emptyList()), val stock: List<Card> = emptyList(), val pile: List<Card> = emptyList(),
    val turn: Int = 0, val phase: GinPhase = GinPhase.DRAW, val drawn: Card? = null, val fromPile: Boolean = false,
    val points: List<Int> = listOf(0, 0), val round: Int = 0, val dealer: Int = 1, val show: GinShow? = null,
    val took: List<List<Card>> = listOf(emptyList(), emptyList()), val threw: List<List<Card>> = listOf(emptyList(), emptyList()),
    /** Hands won by each player in this game, and in Endless the games won in a row of games. */
    val wonHands: List<Int> = listOf(0, 0), val games: Int = 0, val won: Int = 0, val hints: Int = 0, val step: Int = 0,
    /** Two people passing one phone: 0 is Player 1 and 1 is Player 2, and nobody plays for the computer. */
    val two: Boolean = false
)

object Gin {
    const val GOAL = 100; const val KNOCK = 10; const val GIN_BONUS = 25; const val UNDERCUT = 25; const val HAND = 10

    fun value(c: Card) = minOf(c.rank, 10)
    fun count(cards: List<Card>) = cards.sumOf { value(it) }
    fun isSet(m: List<Card>) = m.size >= 3 && m.all { it.rank == m[0].rank }
    fun isRun(m: List<Card>) = m.size >= 3 && m.all { it.suit == m[0].suit } && m.map { it.rank }.sorted().let { r -> r.zipWithNext().all { (a, b) -> b == a + 1 } }
    fun isMeld(m: List<Card>) = isSet(m) || isRun(m)

    /** Every set and run that can be made from [cards]. */
    fun candidates(cards: List<Card>): List<List<Card>> = buildList {
        for ((_, same) in cards.groupBy { it.rank }) if (same.size >= 3) { add(same); if (same.size == 4) for (skip in same) add(same - skip) }
        for ((_, suit) in cards.groupBy { it.suit }) {
            val s = suit.sortedBy { it.rank }
            for (a in s.indices) { var b = a; while (b + 1 < s.size && s[b + 1].rank == s[b].rank + 1) { b++; if (b - a >= 2) add(s.subList(a, b + 1).toList()) } }
        }
    }

    /** The split of [cards] into melds that leaves the least deadwood. */
    fun best(cards: List<Card>): GinSplit {
        val cand = candidates(cards); var bestMelds: List<List<Card>> = emptyList(); var bestValue = -1
        fun go(i: Int, used: Set<Card>, chosen: List<List<Card>>, value: Int) {
            if (value > bestValue) { bestValue = value; bestMelds = chosen }
            for (j in i until cand.size) { val m = cand[j]; if (m.none { it in used }) go(j + 1, used + m, chosen + listOf(m), value + count(m)) }
        }
        go(0, emptySet(), emptyList(), 0)
        val used = bestMelds.flatten().toSet(); val dead = cards.filter { it !in used }
        return GinSplit(bestMelds.map { sortMeld(it) }.sortedWith(compareBy({ if (isRun(it)) 0 else 1 }, { if (isRun(it)) it[0].suit else it[0].rank }, { it[0].rank })), dead.sortedWith(compareBy({ it.rank }, { it.suit })), count(dead))
    }
    fun sortMeld(m: List<Card>) = if (isRun(m)) m.sortedBy { it.rank } else m.sortedBy { it.suit }
    fun deadwood(cards: List<Card>) = best(cards).count

    /** Can [c] extend [meld]? */
    fun fits(meld: List<Card>, c: Card) = if (isSet(meld)) meld.size < 4 && c.rank == meld[0].rank else c.suit == meld[0].suit && (c.rank == meld.minOf { it.rank } - 1 || c.rank == meld.maxOf { it.rank } + 1)

    /** Lays [dead] off onto [melds] where it fits, as long as anything fits. Returns the longer melds and the cards laid. */
    fun layOff(melds: List<List<Card>>, dead: List<Card>): Pair<List<List<Card>>, List<Card>> {
        val m = melds.map { it.toMutableList() }; val laid = ArrayList<Card>(); var more = true
        while (more) { more = false; for (c in dead) if (c !in laid) { val to = m.firstOrNull { fits(it, c) } ?: continue; to += c; laid += c; more = true } }
        return m.map { sortMeld(it) } to laid
    }

    /** The defender's best: own melds, then as much as possible laid off on the knocker's. */
    private fun defend(cards: List<Card>, knocker: List<List<Card>>): Triple<List<List<Card>>, List<Card>, List<List<Card>>> {
        val cand = candidates(cards); var best: Triple<List<List<Card>>, List<Card>, List<List<Card>>>? = null; var bestCount = Int.MAX_VALUE
        fun go(i: Int, used: Set<Card>, chosen: List<List<Card>>) {
            val dead = cards.filter { it !in used }; val (longer, laid) = layOff(knocker, dead); val left = dead - laid.toSet(); val n = count(left)
            if (n < bestCount) { bestCount = n; best = Triple(chosen.map { sortMeld(it) }, laid, longer) }
            for (j in i until cand.size) { val m = cand[j]; if (m.none { it in used }) go(j + 1, used + m, chosen + listOf(m)) }
        }
        go(0, emptySet(), emptyList())
        return best!!
    }

    fun new(level: Int, endless: Boolean = false, luck: Long) = deal(GinState(level, endless, luck))

    /** Shuffles and deals ten each; the other player than the dealer starts. After a finished game the tally starts again. */
    fun deal(s: GinState): GinState {
        val r = CardRandom(s.luck); val all = Cards.shuffled(Cards.deck(), r.bits()); val dealer = 1 - s.dealer; val first = 1 - dealer
        val again = gameOver(s); val hands = List(2) { p -> List(HAND) { i -> all[i * 2 + if (p == first) 0 else 1] } }
        return s.copy(luck = r.state, hands = hands, stock = all.subList(21, 52).toList(), pile = listOf(all[20]), turn = first, dealer = dealer, phase = GinPhase.DRAW, drawn = null, fromPile = false, show = null,
            took = listOf(emptyList(), emptyList()), threw = listOf(emptyList(), emptyList()), round = s.round + 1, step = s.step + 1,
            points = if (again) listOf(0, 0) else s.points, wonHands = if (again) listOf(0, 0) else s.wonHands)
    }

    fun draw(s: GinState, fromPile: Boolean): GinState {
        if (s.phase != GinPhase.DRAW || (fromPile && s.pile.isEmpty()) || (!fromPile && s.stock.isEmpty())) return s
        val p = s.turn; val c = if (fromPile) s.pile.last() else s.stock.last()
        return s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h + c else h }, pile = if (fromPile) s.pile.dropLast(1) else s.pile, stock = if (fromPile) s.stock else s.stock.dropLast(1),
            phase = GinPhase.DISCARD, drawn = c, fromPile = fromPile, took = if (fromPile) s.took.mapIndexed { i, t -> if (i == p) t + c else t } else s.took, step = s.step + 1)
    }

    /** The card just taken from the pile may not go straight back. */
    fun mayDiscard(s: GinState, c: Card) = s.phase == GinPhase.DISCARD && c in s.hands[s.turn] && !(s.fromPile && c == s.drawn)

    fun discard(s: GinState, c: Card): GinState {
        if (!mayDiscard(s, c)) return s
        val p = s.turn; val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) h - c else h }, pile = s.pile + c, threw = s.threw.mapIndexed { i, x -> if (i == p) x + c else x }, drawn = null, fromPile = false, step = s.step + 1)
        // Only two cards left in the stock: nobody won this hand.
        if (t.stock.size <= 2) return t.copy(phase = GinPhase.OVER, show = dead(t))
        return t.copy(turn = 1 - p, phase = GinPhase.DRAW)
    }
    private fun dead(s: GinState): GinShow { val sp = s.hands.map { best(it) }; return GinShow(-1, 3, sp.map { it.melds }, sp.map { it.dead }, emptyList(), sp.map { it.count }, -1, 0) }

    /** Knocking with [c] as the last discard is allowed when the ten cards left have at most ten points of deadwood. */
    fun mayKnock(s: GinState, c: Card) = mayDiscard(s, c) && deadwood(s.hands[s.turn] - c) <= KNOCK
    /** The discard that leaves the least deadwood, or null if no discard allows a knock. */
    fun knockCard(s: GinState): Card? = if (s.phase != GinPhase.DISCARD) null else s.hands[s.turn].filter { mayDiscard(s, it) }.map { it to deadwood(s.hands[s.turn] - it) }.filter { it.second <= KNOCK }.minWithOrNull(compareBy({ it.second }, { -value(it.first) }))?.first

    fun knock(s: GinState, c: Card): GinState {
        if (!mayKnock(s, c)) return s
        val p = s.turn; val o = 1 - p; val hand = s.hands[p] - c; val mine = best(hand); val gin = mine.count == 0
        val (theirMelds, laid, longer) = if (gin) Triple(best(s.hands[o]).melds, emptyList(), mine.melds) else defend(s.hands[o], mine.melds)
        val theirDead = (s.hands[o].filter { card -> theirMelds.none { card in it } } - laid.toSet()).sortedWith(compareBy({ it.rank }, { it.suit }))
        val theirs = count(theirDead)
        val (kind, winner, gained) = when { gin -> Triple(1, p, GIN_BONUS + theirs); theirs <= mine.count -> Triple(2, o, UNDERCUT + mine.count - theirs); else -> Triple(0, p, theirs - mine.count) }
        val show = GinShow(p, kind, List(2) { if (it == p) longer else theirMelds }, List(2) { if (it == p) mine.dead else theirDead }, laid, List(2) { if (it == p) mine.count else theirs }, winner, gained)
        val points = s.points.mapIndexed { i, v -> if (i == winner) v + gained else v }
        val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == p) hand else h }, pile = s.pile + c, threw = s.threw.mapIndexed { i, x -> if (i == p) x + c else x }, phase = GinPhase.OVER, drawn = null, fromPile = false, show = show,
            points = points, wonHands = s.wonHands.mapIndexed { i, v -> if (i == winner) v + 1 else v }, step = s.step + 1)
        return if (points.any { it >= GOAL }) t.copy(games = t.games + 1, won = if (points[0] >= GOAL) t.won + 1 else t.won) else t
    }

    /** Somebody reached the goal with the last hand. */
    fun gameOver(s: GinState) = s.phase == GinPhase.OVER && s.points.any { it >= GOAL }
    fun youWon(s: GinState) = s.points[0] >= GOAL && s.points[0] > s.points[1]
    fun stars(s: GinState) = if (s.points[1] == 0) 3 else if (s.points[1] * 2 < GOAL) 2 else 1
}

/** What the computer may know: its own cards, the open discard pile, the size of the stock, and what the other player was seen to take and throw. */
class GinView(val mine: List<Card>, val pile: List<Card>, val stock: Int, val theyTook: List<Card>, val theyThrew: List<Card>, val drawn: Card?, val fromPile: Boolean)

object GinBot {
    fun view(s: GinState, p: Int = s.turn) = GinView(s.hands[p], s.pile, s.stock.size, s.took[1 - p], s.threw[1 - p], if (s.turn == p) s.drawn else null, s.turn == p && s.fromPile)

    /** 0 plays loosely, 1 plays well and watches what you take and throw. */
    fun skill(level: Int) = if (level <= 1) .12f else ((level - 1f) / (level + 5f)).coerceIn(.15f, .96f)

    /** Take the open card? */
    fun takePile(v: GinView, skill: Float, luck: CardRandom): Boolean {
        val top = v.pile.lastOrNull() ?: return false; val with = v.mine + top
        val now = Gin.deadwood(v.mine); val after = with.filter { it != top }.minOf { Gin.deadwood(with - it) }
        val joins = Gin.best(with).melds.any { top in it }
        if (skill < .3f && luck.next(100) < 35) return joins && luck.next(2) == 0
        return joins && after < now || skill > .55f && after <= now - 7 && Gin.value(top) <= 3
    }

    /** How much a card still might become part of a meld: cards of the same rank and neighbours in suit that nobody has thrown. */
    private fun hope(c: Card, v: GinView, keep: List<Card>): Int {
        val gone = (v.pile + v.theyThrew).toSet(); var h = 0
        for (s in 0..3) if (s != c.suit) { val o = Cards.of(c.rank, s); if (o in keep) h += 3 else if (o !in gone) h += 1 }
        for (d in listOf(-2, -1, 1, 2)) { val r = c.rank + d; if (r in 1..13) { val o = Cards.of(r, c.suit); if (o in keep) h += if (d == -1 || d == 1) 3 else 2 else if (o !in gone && (d == -1 || d == 1)) h += 1 } }
        return h
    }
    /** Would the other player like this card, from what they were seen to take? */
    private fun feeds(c: Card, v: GinView): Int {
        var f = 0
        for (t in v.theyTook) { if (t.rank == c.rank) f += 4; if (t.suit == c.suit && kotlin.math.abs(t.rank - c.rank) <= 2) f += 3 }
        for (t in v.theyThrew) { if (t.rank == c.rank) f -= 2; if (t.suit == c.suit && kotlin.math.abs(t.rank - c.rank) == 1) f -= 1 }
        return f
    }

    fun discard(v: GinView, skill: Float, luck: CardRandom): Card {
        val options = v.mine.filter { !(v.fromPile && it == v.drawn) }; val split = Gin.best(v.mine)
        val scored = options.map { c -> val rest = v.mine - c; val d = Gin.deadwood(rest); val inMeld = split.melds.any { c in it }
            val score = d * 10 - (if (inMeld) 0 else hope(c, v, rest) * (2 + (skill * 4).toInt())) + (if (skill > .45f) feeds(c, v) * (skill * 9).toInt() else 0) - Gin.value(c)
            c to score }
        if (skill < .35f && luck.next(100) < 40) { val loose = split.dead.filter { it in options }; if (loose.isNotEmpty()) return loose[luck.next(loose.size)] }
        return scored.minByOrNull { it.second * 100 + luck.next(100) * (1f - skill).let { k -> (k * 6).toInt() } }!!.first
    }

    /** Knock now with [left] points of deadwood, or wait for a better hand? */
    fun knocks(v: GinView, left: Int, skill: Float): Boolean {
        if (left == 0) return true; if (left > Gin.KNOCK) return false
        if (skill < .5f) return true
        // A careful player goes on for gin early in the hand when the other one seems far away.
        return !(left >= 6 && v.stock > 22 && v.theyTook.size <= 1 && skill > .75f)
    }

    /** One whole action for the player on turn: draw, or discard / knock. */
    fun act(s: GinState, skill: Float, luck: CardRandom): GinState {
        val v = view(s)
        return when (s.phase) {
            GinPhase.DRAW -> Gin.draw(s, takePile(v, skill, luck))
            GinPhase.DISCARD -> { val c = discard(v, skill, luck); val k = Gin.knockCard(s); if (k != null && knocks(v, Gin.deadwood(s.hands[s.turn] - k), skill)) Gin.knock(s, k) else Gin.discard(s, c) }
            GinPhase.OVER -> s
        }
    }
}
