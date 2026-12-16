package com.topgames.core.games

import kotlinx.serialization.Serializable

/** What is on a card besides its colour. */
enum class ColourSign { NUMBER, SKIP, TURN, TWO, CHOOSE, FOUR }

enum class ColourPhase { PLAY, DREW, CHOOSE, OVER }

/** One thing that just happened, for the screen to show. [who] did it, [other] felt it (-1: nobody). */
@Serializable
data class ColourEvent(val what: What, val who: Int, val other: Int = -1) { enum class What { START, PLAY, DRAW, KEEP, SKIP, TURN, TWO, FOUR, FORGOT, CALL, OUT } }

/**
 * The 108 cards are numbers: colour * 25 + place for the coloured ones, 100 to 103 choose a colour, 104 to 107 also make the next player take four.
 * Player 0 is the person, the others sit clockwise. [way] is 1 clockwise, -1 the other way round. [owes]: has one card left and did not call it yet.
 */
@Serializable
data class ColourState(
    val level: Int, val endless: Boolean = false, val luck: Long, val hands: List<List<Card>> = emptyList(), val deck: List<Card> = emptyList(), val heap: List<Card> = emptyList(),
    val colour: Int = 0, val turn: Int = 0, val way: Int = 1, val phase: ColourPhase = ColourPhase.PLAY, val fresh: Card? = null, val pending: Card? = null, val called: List<Boolean> = List(4) { false }, val owes: Int = -1,
    val points: List<Int> = List(4) { 0 }, val round: Int = 0, val first: Int = 0, val winner: Int = -1, val gained: Int = 0, val wins: Int = 0, val hints: Int = 0,
    /** The colour each player seems not to have, from taking a card. Everyone at the table sees that, so it may be a bluff. */
    val lacks: List<Int> = List(4) { 0 }, val events: List<ColourEvent> = emptyList(), val step: Int = 0
)

object ColourMatch {
    const val PLAYERS = 4; const val START = 7
    val ColourWords = listOf("coral", "amber", "teal", "violet")
    fun goal(level: Int) = if (level <= 3) 100 else if (level <= 10) 150 else if (level <= 30) 200 else 250

    fun colour(c: Card) = if (c.id < 100) c.id / 25 else -1
    fun sign(c: Card) = when { c.id >= 104 -> ColourSign.FOUR; c.id >= 100 -> ColourSign.CHOOSE; c.id % 25 >= 23 -> ColourSign.TWO; c.id % 25 >= 21 -> ColourSign.TURN; c.id % 25 >= 19 -> ColourSign.SKIP; else -> ColourSign.NUMBER }
    fun number(c: Card) = (c.id % 25 + 1) / 2
    fun of(colour: Int, number: Int, second: Boolean = false) = Card(colour * 25 + if (number == 0) 0 else number * 2 - if (second) 0 else 1)
    fun of(colour: Int, sign: ColourSign) = Card(when (sign) { ColourSign.SKIP -> colour * 25 + 19; ColourSign.TURN -> colour * 25 + 21; ColourSign.TWO -> colour * 25 + 23; ColourSign.CHOOSE -> 100; ColourSign.FOUR -> 104; else -> colour * 25 })
    fun words(c: Card): String { val w = when (sign(c)) { ColourSign.NUMBER -> "${number(c)}"; ColourSign.SKIP -> "skip"; ColourSign.TURN -> "turn round"; ColourSign.TWO -> "plus two"; ColourSign.CHOOSE -> return "choose a colour"; ColourSign.FOUR -> return "plus four, choose a colour" }; return "${ColourWords[colour(c)]} $w" }
    fun worth(c: Card) = when (sign(c)) { ColourSign.NUMBER -> number(c); ColourSign.CHOOSE, ColourSign.FOUR -> 50; else -> 20 }

    fun new(level: Int, endless: Boolean = false, luck: Long) = round(ColourState(level, endless, luck))
    /** Shuffles and deals the next round. The winner of the last one starts. */
    fun round(s: ColourState): ColourState {
        val r = CardRandom(s.luck); var all = Cards.shuffled(List(108) { Card(it) }, r.bits())
        while (sign(all[28]) != ColourSign.NUMBER) all = Cards.shuffled(all, r.bits())
        val start = if (s.winner >= 0) s.winner else 0
        return s.copy(luck = r.state, hands = List(4) { p -> all.subList(p * START, (p + 1) * START).toList() }, deck = all.subList(29, 108).toList(), heap = listOf(all[28]), colour = colour(all[28]), turn = start, first = start, way = 1, phase = ColourPhase.PLAY, fresh = null, pending = null, called = List(4) { false }, owes = -1, winner = -1, gained = 0, round = s.round + 1, lacks = List(4) { 0 }, events = listOf(ColourEvent(ColourEvent.What.START, start)), step = s.step + 1)
    }

    fun after(s: ColourState, p: Int = s.turn, way: Int = s.way) = (p + way + 4) % 4
    fun fits(s: ColourState, c: Card): Boolean { val top = s.heap.last(); val k = sign(c); return k == ColourSign.CHOOSE || k == ColourSign.FOUR || colour(c) == s.colour || k == sign(top) && k != ColourSign.NUMBER || k == ColourSign.NUMBER && sign(top) == ColourSign.NUMBER && number(c) == number(top) }
    fun canPlay(s: ColourState, c: Card) = when (s.phase) { ColourPhase.PLAY -> c in s.hands[s.turn] && fits(s, c); ColourPhase.DREW -> c == s.fresh && fits(s, c); else -> false }
    fun playable(s: ColourState) = if (s.phase == ColourPhase.PLAY || s.phase == ColourPhase.DREW) s.hands[s.turn].filter { canPlay(s, it) } else emptyList()

    private fun give(s: ColourState, p: Int, n: Int): ColourState {
        var t = s
        repeat(n) {
            if (t.deck.isEmpty()) { if (t.heap.size < 2) return t; val r = CardRandom(t.luck); t = t.copy(deck = Cards.shuffled(t.heap.dropLast(1), r.bits()), heap = t.heap.takeLast(1), luck = r.state) }
            t = t.copy(deck = t.deck.dropLast(1), hands = t.hands.mapIndexed { i, h -> if (i == p) h + t.deck.last() else h })
        }
        // With more than one card again, the call counts anew.
        return t.copy(lacks = t.lacks.mapIndexed { i, v -> if (i == p) 0 else v }, called = t.called.mapIndexed { i, c -> if (i == p) false else c }, owes = if (t.owes == p) -1 else t.owes)
    }
    /** Says "last card": just before playing the last but one, or right after. */
    fun call(s: ColourState, p: Int): ColourState = if (mayCall(s, p)) s.copy(called = s.called.mapIndexed { i, c -> c || i == p }, owes = if (s.owes == p) -1 else s.owes, events = listOf(ColourEvent(ColourEvent.What.CALL, p)), step = s.step + 1) else s
    fun mayCall(s: ColourState, p: Int) = !s.called[p] && s.phase != ColourPhase.OVER && (s.owes == p || s.hands[p].size == 2 && s.turn == p && s.hands[p].any { canPlay(s, it) } || s.hands[p].size == 1 && s.pending != null && s.turn == p)
    /** The next player begins: whoever forgot to call takes two cards. */
    fun forgot(s: ColourState): ColourState { val p = s.owes; return if (p < 0) s else give(s, p, 2).copy(owes = -1, events = listOf(ColourEvent(ColourEvent.What.FORGOT, p)), step = s.step + 1) }

    /** Lays a card. For a card that chooses, [pick] is the colour; without it the game waits in phase CHOOSE. */
    fun play(s: ColourState, c: Card, pick: Int = -1): ColourState {
        if (!canPlay(s, c)) return s
        val t = s.copy(hands = s.hands.mapIndexed { i, h -> if (i == s.turn) h - c else h }, heap = s.heap + c, fresh = null, step = s.step + 1)
        if (colour(c) < 0 && pick < 0) return t.copy(phase = ColourPhase.CHOOSE, pending = c, events = listOf(ColourEvent(ColourEvent.What.PLAY, s.turn)))
        return effect(t, c, if (colour(c) < 0) pick else colour(c))
    }
    fun choose(s: ColourState, colour: Int): ColourState = if (s.phase != ColourPhase.CHOOSE || colour !in 0..3) s else effect(s.copy(step = s.step + 1), s.pending!!, colour)

    private fun effect(s: ColourState, c: Card, colour: Int): ColourState {
        val p = s.turn; val left = s.hands[p].size; var t = s.copy(colour = colour, pending = null, phase = ColourPhase.PLAY); val ev = arrayListOf(ColourEvent(ColourEvent.What.PLAY, p)); val k = sign(c)
        val way = if (k == ColourSign.TURN) -s.way else s.way; val next = after(t, p, way); t = t.copy(way = way)
        when (k) {
            ColourSign.SKIP -> ev += ColourEvent(ColourEvent.What.SKIP, p, next); ColourSign.TURN -> ev += ColourEvent(ColourEvent.What.TURN, p)
            ColourSign.TWO -> { t = give(t, next, 2); ev += ColourEvent(ColourEvent.What.TWO, p, next) }; ColourSign.FOUR -> { t = give(t, next, 4); ev += ColourEvent(ColourEvent.What.FOUR, p, next) }; else -> {}
        }
        if (left == 0) {
            val gained = t.hands.sumOf { h -> h.sumOf { worth(it) } }; val mine = p == 0; ev += ColourEvent(ColourEvent.What.OUT, p)
            return t.copy(phase = ColourPhase.OVER, winner = p, gained = gained, points = t.points.mapIndexed { i, v -> if (i == p) v + gained else v }, wins = t.wins + if (mine) 1 else 0, owes = -1, events = ev)
        }
        val skips = k == ColourSign.SKIP || k == ColourSign.TWO || k == ColourSign.FOUR
        return t.copy(turn = if (skips) after(t, next, way) else next, owes = if (left == 1 && !t.called[p]) p else t.owes, events = ev)
    }

    /** Takes one card. If it fits it may be played at once, otherwise the turn is over. */
    fun draw(s: ColourState): ColourState {
        if (s.phase != ColourPhase.PLAY) return s
        val p = s.turn; var t = give(s, p, 1); val got = if (t.hands[p].size > s.hands[p].size) t.hands[p].last() else null
        t = t.copy(step = s.step + 1, events = listOf(ColourEvent(ColourEvent.What.DRAW, p)), lacks = s.lacks.mapIndexed { i, v -> if (i == p) 1 shl s.colour else v })
        return if (got != null && fits(t, got)) t.copy(phase = ColourPhase.DREW, fresh = got) else t.copy(turn = after(t), fresh = null)
    }
    fun keep(s: ColourState): ColourState = if (s.phase != ColourPhase.DREW) s else s.copy(phase = ColourPhase.PLAY, fresh = null, turn = after(s), step = s.step + 1, events = listOf(ColourEvent(ColourEvent.What.KEEP, s.turn)))

    fun matchOver(s: ColourState) = !s.endless && s.phase == ColourPhase.OVER && s.points.any { it >= goal(s.level) }
    fun stars(s: ColourState): Int { val best = s.points.drop(1).max(); val g = goal(s.level); return if (best * 2 <= g) 3 else if (best * 4 <= g * 3) 2 else 1 }
}

/** Everything a player may know: the own cards, what lies open, and how many cards the others hold. Computers decide from this alone. */
class ColourView(val mine: List<Card>, val can: List<Card>, val colour: Int, val counts: List<Int>, val lacks: List<Int>, val next: Int, val before: Int, val opposite: Int)

object ColourBot {
    fun view(s: ColourState): ColourView { val n = ColourMatch.after(s); val b = ColourMatch.after(s, s.turn, -s.way); return ColourView(s.hands[s.turn], ColourMatch.playable(s), s.colour, s.hands.map { it.size }, s.lacks, n, b, (s.turn + 2) % 4) }
    /** 0 plays anything that fits, 1 plays well. Grows slowly with the level. Below 0, on the first levels, they sometimes overlook a card that fits. */
    fun skill(level: Int) = if (level < 4) (level - 4) * .10f else (level - 4f) / (level + 8f)
    /** Computers forget to call now and then, more often on early levels. */
    fun calls(level: Int, luck: CardRandom) = luck.next(100) >= (34 - level).coerceIn(6, 33)

    /** The card to lay (null: take one) and the colour to choose. */
    fun choose(v: ColourView, skill: Float, luck: CardRandom): Pair<Card?, Int> {
        if (v.can.isEmpty() || skill < 0f && luck.next(1000) < -skill * 1000) return null to -1
        val count = IntArray(4).also { a -> for (c in v.mine) { val k = ColourMatch.colour(c); if (k >= 0) a[k] += if (ColourMatch.sign(c) == ColourSign.NUMBER) 2 else 3 } }
        if (luck.next(1000) >= skill * 1000) { val c = v.can[luck.next(v.can.size)]; val have = v.mine.filter { it != c }.map { ColourMatch.colour(it) }.filter { it >= 0 }; return c to if (have.isEmpty()) luck.next(4) else have[luck.next(have.size)] }
        val danger = v.counts[v.next] <= 2; val shut = v.lacks[v.next]
        fun colourWorth(k: Int) = count[k] * 3 + (if (shut shr k and 1 == 1) (if (danger) 9 else 3) else 0)
        val card = v.can.maxByOrNull { c ->
            val k = ColourMatch.colour(c); var p = 0
            if (k >= 0) { p += colourWorth(k) + ColourMatch.worth(c) / 3 } else p += if (v.mine.size <= 2 || danger) 18 else -14
            when (ColourMatch.sign(c)) { ColourSign.SKIP, ColourSign.TWO -> p += if (danger) 26 else 5; ColourSign.FOUR -> p += if (danger) 34 else 0; ColourSign.TURN -> p += if (danger && v.counts[v.before] > v.counts[v.next]) 22 else if (v.counts[v.before] <= 2) -12 else 3; else -> {} }
            p * 100 + luck.next(60)
        }!!
        val rest = IntArray(4) { k -> colourWorth(k) - if (ColourMatch.colour(card) == k) 4 else 0 }
        return card to (0..3).maxByOrNull { rest[it] * 10 + luck.next(5) }!!
    }
}
