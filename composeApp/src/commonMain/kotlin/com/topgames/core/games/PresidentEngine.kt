package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class PresidentPhase { SETUP, SWAP, PLAY, OVER }

/**
 * President (also called Scum) for four seats. Cards rank 3 low up to king, ace, and 2 highest. The leader plays one, two, three or four cards of one rank;
 * the others in turn must play the same number of a higher rank, or pass. When everyone else has passed, the last player to play clears the pile and leads.
 * The first out is President, then Vice President, Vice Scum and Scum. Next round the Scum gives the President their two best cards and gets two back,
 * the Vice Scum gives one to the Vice President. [pile] holds this trick's plays, [lastBy] who played last. [order] is who went out, first first.
 * [titles] is each seat's title from the round before (0 President .. 3 Scum, -1 none). [owe] is how many cards each seat must still give back.
 */
@Serializable
data class PresidentState(
    val level: Int, val endless: Boolean = false, val friends: Boolean = false, val people: Int = 1, val luck: Long, val rounds: Int = 5,
    val hands: List<List<Card>> = emptyList(), val pile: List<List<Card>> = emptyList(), val pileBy: List<Int> = emptyList(), val lastBy: Int = -1, val passes: Int = 0,
    val turn: Int = 0, val phase: PresidentPhase = PresidentPhase.SETUP, val round: Int = 0, val order: List<Int> = emptyList(), val titles: List<Int> = listOf(-1, -1, -1, -1),
    val owe: List<Int> = listOf(0, 0, 0, 0), val given: List<List<Card>> = listOf(emptyList(), emptyList(), emptyList(), emptyList()), val got: List<List<Card>> = listOf(emptyList(), emptyList(), emptyList(), emptyList()),
    val totals: List<Int> = listOf(0, 0, 0, 0), val cleared: Int = 0, val said: String = "",
    val games: Int = 0, val wonGames: Int = 0, val hints: Int = 0, val showMoves: Boolean = false, val step: Int = 0
)

object President {
    val Titles = listOf("President", "Vice President", "Vice Scum", "Scum")
    val Points = listOf(3, 2, 1, 0)
    fun human(s: PresidentState, p: Int) = p == 0 || s.friends && p < s.people
    fun new(level: Int, endless: Boolean = false, luck: Long, friends: Boolean = false, people: Int = 1) = PresidentState(level, endless, friends, if (friends) people.coerceIn(2, 4) else 1, luck, rounds = if (!friends && !endless && level <= 1) 3 else 5)

    /** How high a card is: 3 is lowest, then up to king, ace, and the 2 above all. */
    fun power(c: Card) = when (c.rank) { 1 -> 14; 2 -> 15; else -> c.rank }
    fun sortHand(h: List<Card>) = h.sortedWith(compareBy({ power(it) }, { it.suit }))
    fun top(s: PresidentState) = s.pile.lastOrNull()
    fun leading(s: PresidentState) = s.phase == PresidentPhase.PLAY && s.pile.isEmpty()

    /** Deals all 52 cards. From the second round, the Scum and Vice Scum hand over their best cards at once; the President and Vice President then give some back. */
    fun deal(s: PresidentState): PresidentState {
        val fresh = s.phase == PresidentPhase.SETUP || gameOver(s)
        val r = CardRandom(s.luck); val deck = Cards.shuffled(Cards.deck(), r.bits())
        var hands = List(4) { p -> sortHand(deck.subList(p * 13, p * 13 + 13)) }
        val titles = if (fresh) listOf(-1, -1, -1, -1) else s.titles
        var t = s.copy(luck = r.state, hands = hands, pile = emptyList(), pileBy = emptyList(), lastBy = -1, passes = 0, order = emptyList(), titles = titles, owe = listOf(0, 0, 0, 0),
            given = List(4) { emptyList() }, got = List(4) { emptyList() }, totals = if (fresh) listOf(0, 0, 0, 0) else s.totals, round = if (fresh) 1 else s.round + 1, cleared = 0, said = "", step = s.step + 1)
        if (titles.any { it < 0 }) {
            val first = (0..3).first { Cards.of("3C") in hands[it] }
            return t.copy(phase = PresidentPhase.PLAY, turn = first)
        }
        val owe = MutableList(4) { 0 }; val given = MutableList(4) { emptyList<Card>() }; val got = MutableList(4) { emptyList<Card>() }
        for ((low, high, n) in listOf(Triple(3, 0, 2), Triple(2, 1, 1))) {
            val from = titles.indexOf(low); val to = titles.indexOf(high); val best = hands[from].sortedBy { power(it) }.takeLast(n)
            hands = hands.mapIndexed { i, h -> when (i) { from -> h - best.toSet(); to -> sortHand(h + best); else -> h } }
            given[from] = best; got[to] = best; owe[to] = n
        }
        t = t.copy(hands = hands, owe = owe, given = given, got = got, phase = PresidentPhase.SWAP, turn = titles.indexOf(0))
        return t
    }
    /** The President or Vice President gives back cards of their choice to the Scum or Vice Scum. */
    fun giveBack(s: PresidentState, p: Int, cards: List<Card>): PresidentState {
        if (s.phase != PresidentPhase.SWAP || s.owe[p] == 0 || cards.size != s.owe[p] || cards.toSet().size != cards.size || !s.hands[p].containsAll(cards)) return s
        val to = s.titles.indexOf(3 - s.titles[p])
        val hands = s.hands.mapIndexed { i, h -> when (i) { p -> h - cards.toSet(); to -> sortHand(h + cards); else -> h } }
        val owe = s.owe.mapIndexed { i, n -> if (i == p) 0 else n }
        val t = s.copy(hands = hands, owe = owe, given = s.given.mapIndexed { i, g -> if (i == p) cards else g }, got = s.got.mapIndexed { i, g -> if (i == to) cards else g }, step = s.step + 1)
        return if (owe.all { it == 0 }) t.copy(phase = PresidentPhase.PLAY, turn = s.titles.indexOf(3)) else t.copy(turn = owe.indexOfFirst { it > 0 })
    }

    /** Why these cards can't be played now, in plain words, or null when they can. */
    fun why(s: PresidentState, cards: List<Card>): String? {
        if (cards.isEmpty()) return "Choose some cards"
        if (cards.any { it.rank != cards[0].rank }) return "Cards played together must match"
        val top = top(s) ?: return null
        if (cards.size != top.size) return when (top.size) { 1 -> "Play a single card"; 2 -> "Play a pair"; 3 -> "Play three of a kind"; else -> "Play four of a kind" }
        if (power(cards[0]) <= power(top[0])) return "Play higher than ${Cards.rankWord(top[0].rank).let { if (top.size == 1) "the $it" else if (it.endsWith("x")) it + "es" else it + "s" }}"
        return null
    }
    fun canPlay(s: PresidentState, p: Int, cards: List<Card>) = s.phase == PresidentPhase.PLAY && p == s.turn && s.hands[p].containsAll(cards) && cards.toSet().size == cards.size && why(s, cards) == null
    /** Every play the player could make: one set per rank and size. */
    fun plays(s: PresidentState, p: Int = s.turn): List<List<Card>> {
        if (s.phase != PresidentPhase.PLAY || p != s.turn) return emptyList()
        val top = top(s); val groups = s.hands[p].groupBy { it.rank }.values
        return groups.flatMap { g -> (1..g.size).map { g.take(it) } }.filter { top == null || it.size == top.size && power(it[0]) > power(top[0]) }
    }
    fun playable(s: PresidentState, p: Int = s.turn): Set<Card> = plays(s, p).flatten().toSet()

    fun active(s: PresidentState) = (0..3).filter { s.hands[it].isNotEmpty() }
    private fun nextFrom(s: PresidentState, p: Int): Int { var q = (p + 1) % 4; repeat(4) { if (s.hands[q].isNotEmpty()) return q; q = (q + 1) % 4 }; return p }

    fun play(s: PresidentState, cards: List<Card>): PresidentState {
        val p = s.turn; if (!canPlay(s, p, cards)) return s
        val hands = s.hands.mapIndexed { i, h -> if (i == p) h - cards.toSet() else h }
        var t = s.copy(hands = hands, pile = s.pile + listOf(cards), pileBy = s.pileBy + p, lastBy = p, passes = 0, said = "", step = s.step + 1)
        if (hands[p].isEmpty()) t = t.copy(order = t.order + p)
        if (active(t).size <= 1) return finish(t)
        // Nobody can beat four 2s... but they may still pass; the trick goes on as usual.
        return t.copy(turn = nextFrom(t, p))
    }
    fun pass(s: PresidentState): PresidentState {
        if (s.phase != PresidentPhase.PLAY || leading(s)) return s
        val p = s.turn; val passes = s.passes + 1
        val need = active(s).count { it != s.lastBy }
        if (passes >= need) {
            val lead = if (s.hands[s.lastBy].isNotEmpty()) s.lastBy else nextFrom(s, s.lastBy)
            return s.copy(pile = emptyList(), pileBy = emptyList(), lastBy = -1, passes = 0, turn = lead, cleared = s.cleared + 1, said = "Pass", step = s.step + 1)
        }
        return s.copy(passes = passes, turn = nextFrom(s, p), said = "Pass", step = s.step + 1)
    }
    private fun finish(s: PresidentState): PresidentState {
        val order = s.order + (0..3).filter { it !in s.order }
        val titles = List(4) { order.indexOf(it) }
        val t = s.copy(order = order, titles = titles, totals = s.totals.mapIndexed { i, v -> v + Points[titles[i]] }, phase = PresidentPhase.OVER, pile = emptyList(), pileBy = emptyList(), lastBy = -1)
        return if (gameOver(t)) t.copy(games = t.games + 1, wonGames = t.wonGames + if (youWon(t)) 1 else 0) else t
    }
    fun gameOver(s: PresidentState) = s.phase == PresidentPhase.OVER && s.round >= s.rounds
    fun leader(s: PresidentState) = (0..3).maxWith(compareBy({ s.totals[it] }, { -s.titles[it] }))
    fun youWon(s: PresidentState) = (1..3).all { s.totals[it] <= s.totals[0] }
    fun stars(s: PresidentState) = when { s.totals[0] >= s.rounds * 3 - 1 -> 3; s.totals[0] >= s.rounds * 2 -> 2; else -> 1 }
}

/** What a computer may know: its own cards, the pile, how many cards each player holds, what has gone, and the titles. */
class PresidentView(val seat: Int, val mine: List<Card>, val pile: List<List<Card>>, val lastBy: Int, val counts: List<Int>, val gone: List<Card>, val titles: List<Int>, val plays: List<List<Card>>, val owe: Int)

object PresidentBot {
    fun view(s: PresidentState, p: Int = s.turn) = PresidentView(p, s.hands[p], s.pile, s.lastBy, s.hands.map { it.size }, Cards.deck().filter { c -> s.hands.none { c in it } } , s.titles, President.plays(s, p), s.owe[p])
    fun skill(level: Int) = if (level <= 1) .15f else ((level - 1f) / (level + 3f)).coerceIn(.2f, .95f)

    /** Cards to give back: the lowest, keeping pairs whole where it costs nothing. */
    fun giveBack(v: PresidentView): List<Card> { val single = v.mine.groupBy { it.rank }.filter { it.value.size == 1 }.values.flatten().sortedBy { President.power(it) }
        return (single + v.mine.sortedBy { President.power(it) }).distinct().take(v.owe) }

    /** The play to make, or null to pass. */
    fun play(v: PresidentView, skill: Float, luck: CardRandom): List<Card>? {
        val plays = v.plays; val groups = v.mine.groupBy { it.rank }
        if (plays.isEmpty()) return null
        if (luck.next(100) < ((1 - skill) * 40).toInt()) return plays[luck.next(plays.size)]
        val leading = v.pile.isEmpty()
        // Whole groups first, lowest first; breaking a pair or spending a 2 costs extra.
        fun cost(p: List<Card>): Float { val g = groups[p[0].rank]!!.size; val pw = President.power(p[0]); return pw + (if (g > p.size) 6f else 0f) + (if (pw >= 15) 8f else if (pw == 14) 3f else 0f) - (if (leading) p.size * 1.5f else 0f) }
        val best = if (leading) plays.filter { it.size == groups[it[0].rank]!!.size }.ifEmpty { plays } .minBy { cost(it) } else plays.minBy { cost(it) }
        // Close to going out: play out the strongest first so as not to be stuck.
        if (v.mine.size <= best.size + 1 && v.mine.size - best.size <= 1) return best
        val pw = President.power(best[0]); val early = v.mine.size > 6
        if (!leading && skill > .4f && early && groups[best[0].rank]!!.size > best.size && pw >= 13) return null
        return best
    }
    fun act(s: PresidentState, skill: Float, luck: CardRandom): PresidentState = when (s.phase) {
        PresidentPhase.SWAP -> { val p = s.turn; if (s.owe[p] == 0) s else President.giveBack(s, p, giveBack(view(s, p))) }
        PresidentPhase.PLAY -> play(view(s), skill, luck)?.let { President.play(s, it) } ?: if (President.leading(s)) President.play(s, President.plays(s).first()) else President.pass(s)
        else -> s
    }
}
