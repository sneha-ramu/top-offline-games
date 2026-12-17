package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * Phase Ten with its own pack of 108 cards, held as [Card] ids: 0..95 are the numbers 1 to 12 in four colours, twice;
 * 96..103 are wild cards and 104..107 are skip cards.
 */
object PhaseCards {
    const val SIZE = 108
    fun wild(c: Card) = c.id in 96..103
    fun skip(c: Card) = c.id >= 104
    fun plain(c: Card) = c.id < 96
    /** 1..12 for a number card, 0 otherwise. */
    fun number(c: Card) = if (c.id < 96) c.id % 12 + 1 else 0
    /** 0..3 for a number card (sun, leaf, wave, berry), -1 otherwise. */
    fun colour(c: Card) = if (c.id < 96) c.id / 12 % 4 else -1
    /** What a card left in the hand costs at the end of a hand. */
    fun points(c: Card) = when { skip(c) -> 15; wild(c) -> 25; number(c) >= 10 -> 10; else -> 5 }
    val ColourWords = listOf("sun", "leaf", "wave", "berry")
    fun words(c: Card) = when { wild(c) -> "wild card"; skip(c) -> "skip card"; else -> "${ColourWords[colour(c)]} ${number(c)}" }
    fun pack() = List(SIZE) { Card(it) }
    /** Hand order: numbers low to high, by colour, then wild cards, then skips. */
    fun order(c: Card) = when { wild(c) -> 1000 + c.id; skip(c) -> 2000 + c.id; else -> number(c) * 10 + colour(c) }
}

enum class PhaseKind { SET, RUN, COLOUR }

/** One part of a phase: a set (same number), a run (numbers in a row) or cards of one colour, at least [size] long. */
@Serializable data class PhaseNeed(val kind: PhaseKind, val size: Int)

/** A group laid on the table. A run remembers the number its first card stands for. */
@Serializable data class PhaseGroup(val owner: Int, val kind: PhaseKind, val cards: List<Card>, val low: Int = 0) {
    val high get() = low + cards.size - 1
}

enum class PhaseStep { SETUP, DRAW, PLAY, ROUND, OVER }

@Serializable
data class PhaseTenState(
    val level: Int, val endless: Boolean = false, val luck: Long, val players: Int = 2, val people: Int = 1,
    /** The phase each player is working on, 1..10 (11 once all ten are done). */
    val phase: List<Int> = emptyList(), val score: List<Int> = emptyList(),
    val hands: List<List<Card>> = emptyList(), val deck: List<Card> = emptyList(), val pile: List<Card> = emptyList(),
    val table: List<PhaseGroup> = emptyList(), val laid: List<Boolean> = emptyList(),
    val turn: Int = 0, val step: PhaseStep = PhaseStep.SETUP, val dealer: Int = 0, val skipped: List<Boolean> = emptyList(),
    /** The last phase a level asks for: the first to finish it wins. */
    val goal: Int = 10, val round: Int = 0, val out: Int = -1, val winner: Int = -1,
    /** The cards of the last move, for the screen to show; and what the last hand scored. */
    val lastScore: List<Int> = emptyList(), val passed: List<Boolean> = emptyList(),
    val wins: List<Int> = emptyList(), val show: Boolean = false, val tick: Int = 0
)

object PhaseTen {
    val Phases: List<List<PhaseNeed>> = listOf(
        listOf(PhaseNeed(PhaseKind.SET, 3), PhaseNeed(PhaseKind.SET, 3)),
        listOf(PhaseNeed(PhaseKind.SET, 3), PhaseNeed(PhaseKind.RUN, 4)),
        listOf(PhaseNeed(PhaseKind.SET, 4), PhaseNeed(PhaseKind.RUN, 4)),
        listOf(PhaseNeed(PhaseKind.RUN, 7)),
        listOf(PhaseNeed(PhaseKind.RUN, 8)),
        listOf(PhaseNeed(PhaseKind.RUN, 9)),
        listOf(PhaseNeed(PhaseKind.SET, 4), PhaseNeed(PhaseKind.SET, 4)),
        listOf(PhaseNeed(PhaseKind.COLOUR, 7)),
        listOf(PhaseNeed(PhaseKind.SET, 5), PhaseNeed(PhaseKind.SET, 2)),
        listOf(PhaseNeed(PhaseKind.SET, 5), PhaseNeed(PhaseKind.SET, 3))
    )
    fun needs(phase: Int) = Phases[(phase - 1).coerceIn(0, 9)]
    fun words(n: PhaseNeed) = when (n.kind) { PhaseKind.SET -> "set of ${n.size}"; PhaseKind.RUN -> "run of ${n.size}"; PhaseKind.COLOUR -> "${n.size} of one colour" }
    fun words(phase: Int) = needs(phase).let { l -> if (l.size == 2 && l[0] == l[1]) "2 ${words(l[0]).replace("set", "sets")}" else l.joinToString(" + ") { words(it) } }

    fun seats(level: Int) = if (level <= 2) 2 else if (level <= 5) 3 else 4
    fun goal(level: Int) = minOf(10, level + 2)

    fun new(level: Int, endless: Boolean = false, luck: Long) = PhaseTenState(level, endless, luck, players = if (endless) 3 else seats(level), goal = if (endless) 10 else goal(level))
    fun seat(s: PhaseTenState, players: Int, people: Int) = if (s.step != PhaseStep.SETUP && s.step != PhaseStep.OVER) s else s.copy(players = players.coerceIn(2, 4), people = people.coerceIn(1, players.coerceIn(2, 4)))
    fun human(s: PhaseTenState, p: Int) = p < s.people

    /** A fresh game: everyone on phase 1. */
    fun begin(s: PhaseTenState): PhaseTenState {
        val n = s.players; val wins = if (s.wins.size == n) s.wins else List(n) { 0 }
        return deal(s.copy(phase = List(n) { 1 }, score = List(n) { 0 }, dealer = n - 1, round = 0, winner = -1, wins = wins))
    }

    /** Deals a hand of ten cards each. The player after the dealer starts. */
    fun deal(s: PhaseTenState): PhaseTenState {
        val r = CardRandom(s.luck); val pack = Cards.shuffled(PhaseCards.pack(), r.bits()); val n = s.players; val dealer = (s.dealer + 1) % n
        val hands = List(n) { p -> pack.subList(p * 10, p * 10 + 10).sortedBy { PhaseCards.order(it) } }
        val rest = pack.drop(n * 10); val first = rest.first(); val start = (dealer + 1) % n
        // A skip turned up to start the discard pile makes the first player miss their turn.
        val skipped = List(n) { false }
        val t = s.copy(luck = r.state, hands = hands, deck = rest.drop(1), pile = listOf(first), table = emptyList(), laid = List(n) { false }, dealer = dealer,
            turn = start, step = PhaseStep.DRAW, skipped = skipped, round = s.round + 1, out = -1, passed = List(n) { false }, tick = s.tick + 1)
        return if (PhaseCards.skip(first)) t.copy(turn = (start + 1) % n) else t
    }

    fun canTakePile(s: PhaseTenState) = s.step == PhaseStep.DRAW && s.pile.isNotEmpty() && !PhaseCards.skip(s.pile.last())

    /** Draws the top card of the deck (or of the discard pile). An empty deck is made again from the discard pile. */
    fun draw(s: PhaseTenState, fromPile: Boolean): PhaseTenState {
        if (s.step != PhaseStep.DRAW) return s
        if (fromPile) {
            if (!canTakePile(s)) return s
            val c = s.pile.last(); return s.copy(hands = s.hands.put(s.turn, s.hands[s.turn] + c), pile = s.pile.dropLast(1), step = PhaseStep.PLAY, tick = s.tick + 1)
        }
        var t = s
        if (t.deck.isEmpty()) { val r = CardRandom(t.luck); t = t.copy(luck = r.state, deck = Cards.shuffled(t.pile.dropLast(1), r.bits()), pile = listOf(t.pile.last())) }
        if (t.deck.isEmpty()) return t.copy(step = PhaseStep.PLAY, tick = t.tick + 1)
        return t.copy(hands = t.hands.put(t.turn, t.hands[t.turn] + t.deck.first()), deck = t.deck.drop(1), step = PhaseStep.PLAY, tick = t.tick + 1)
    }

    // ---------- Groups ----------

    /** Where a run of [n] cards with these numbers could start, lowest first, or null when it can't be one. */
    fun runStart(numbers: List<Int>, n: Int): Int? {
        if (numbers.isEmpty() || numbers.toSet().size != numbers.size || n > 12) return null
        val lo = numbers.min(); val hi = numbers.max(); if (hi - lo + 1 > n) return null
        // Start as low as the cards allow, so wild cards go at the top: that leaves both ends open as long as it can.
        val start = maxOf(1, hi - n + 1); return if (start <= lo && start + n - 1 <= 12) start else null
    }
    /** Whether [cards] make a group of [kind] at least [size] long. Every group needs at least one number card; skips never go in one. */
    fun fits(kind: PhaseKind, size: Int, cards: List<Card>): Boolean {
        if (cards.size < size || cards.any { PhaseCards.skip(it) }) return false
        val plain = cards.filter { PhaseCards.plain(it) }; if (plain.isEmpty()) return false
        return when (kind) {
            PhaseKind.SET -> plain.all { PhaseCards.number(it) == PhaseCards.number(plain[0]) }
            PhaseKind.COLOUR -> plain.all { PhaseCards.colour(it) == PhaseCards.colour(plain[0]) }
            PhaseKind.RUN -> runStart(plain.map { PhaseCards.number(it) }, cards.size) != null
        }
    }
    /** A run laid out in order, wild cards in the gaps; [low] is the number of its first card. */
    fun orderRun(cards: List<Card>): Pair<List<Card>, Int> {
        val plain = cards.filter { PhaseCards.plain(it) }.sortedBy { PhaseCards.number(it) }; val wilds = cards.filter { PhaseCards.wild(it) }.toMutableList()
        val low = runStart(plain.map { PhaseCards.number(it) }, cards.size) ?: return cards to 1
        val out = (low until low + cards.size).map { k -> plain.firstOrNull { PhaseCards.number(it) == k } ?: wilds.removeAt(0) }
        return out to low
    }

    /**
     * Lays down player [p]'s phase as the given groups, each meant for the need at the same place. Any groups that together fit the phase
     * are fine, however they are split; the order of the groups doesn't matter.
     */
    fun layPhase(s: PhaseTenState, p: Int, groups: List<List<Card>>): PhaseTenState? {
        if (s.step != PhaseStep.PLAY || s.turn != p || s.laid[p]) return null
        val need = needs(s.phase[p]); if (groups.size != need.size) return null
        val all = groups.flatten(); if (all.toSet().size != all.size || !s.hands[p].containsAll(all)) return null
        val match = if (need.size == 1) listOf(0) else listOf(0, 1).takeIf { fits(need[0].kind, need[0].size, groups[0]) && fits(need[1].kind, need[1].size, groups[1]) } ?: listOf(1, 0)
        if (!groups.indices.all { i -> fits(need[match[i]].kind, need[match[i]].size, groups[i]) }) return null
        val laid = groups.mapIndexed { i, g -> val kind = need[match[i]].kind; if (kind == PhaseKind.RUN) orderRun(g).let { (c, low) -> PhaseGroup(p, kind, c, low) } else PhaseGroup(p, kind, g.sortedBy { PhaseCards.order(it) }) }
        return after(s.copy(hands = s.hands.put(p, s.hands[p] - all.toSet()), table = s.table + laid, laid = s.laid.put(p, true), tick = s.tick + 1))
    }

    /** Whether card [c] can go on table group [g]; for a run, at which end (-1 low, 1 high). */
    fun hitEnd(g: PhaseGroup, c: Card): Int? = when {
        PhaseCards.skip(c) -> null
        g.kind == PhaseKind.SET -> if (PhaseCards.wild(c) || PhaseCards.number(c) == g.cards.first { PhaseCards.plain(it) }.let { PhaseCards.number(it) }) 1 else null
        g.kind == PhaseKind.COLOUR -> if (PhaseCards.wild(c) || PhaseCards.colour(c) == g.cards.first { PhaseCards.plain(it) }.let { PhaseCards.colour(it) }) 1 else null
        PhaseCards.wild(c) -> if (g.high < 12) 1 else if (g.low > 1) -1 else null
        PhaseCards.number(c) == g.high + 1 -> 1
        PhaseCards.number(c) == g.low - 1 -> -1
        else -> null
    }
    /** Player [p], with their own phase laid, adds card [c] to table group [i]. [end] chooses the end of a run for a wild card. */
    fun hit(s: PhaseTenState, p: Int, c: Card, i: Int, end: Int? = null): PhaseTenState? {
        if (s.step != PhaseStep.PLAY || s.turn != p || !s.laid[p] || c !in s.hands[p] || i !in s.table.indices) return null
        val g = s.table[i]; val at = hitEnd(g, c) ?: return null
        val side = if (g.kind == PhaseKind.RUN && PhaseCards.wild(c) && end != null && (end == 1 && g.high < 12 || end == -1 && g.low > 1)) end else at
        val ng = if (side < 0) g.copy(cards = listOf(c) + g.cards, low = g.low - 1) else g.copy(cards = g.cards + c)
        return after(s.copy(hands = s.hands.put(p, s.hands[p] - c), table = s.table.put(i, ng), tick = s.tick + 1))
    }

    /** Ends the turn with a discard. A skip makes the next player miss their next turn. */
    fun discard(s: PhaseTenState, p: Int, c: Card): PhaseTenState? {
        if (s.step != PhaseStep.PLAY || s.turn != p || c !in s.hands[p]) return null
        var t = s.copy(hands = s.hands.put(p, s.hands[p] - c), pile = s.pile + c, tick = s.tick + 1)
        if (PhaseCards.skip(c)) t = t.copy(skipped = t.skipped.put(next(t, p), true))
        if (t.hands[p].isEmpty()) return endHand(t, p)
        return pass(t)
    }
    private fun next(s: PhaseTenState, p: Int) = (p + 1) % s.players
    /** The turn moves on, past anyone told to skip. */
    private fun pass(s: PhaseTenState): PhaseTenState {
        var t = s; var q = next(t, t.turn); var guard = 0
        val passed = MutableList(t.players) { false }
        while (t.skipped[q] && guard++ < t.players) { t = t.copy(skipped = t.skipped.put(q, false)); passed[q] = true; q = next(t, q) }
        return t.copy(turn = q, step = PhaseStep.DRAW, passed = passed)
    }
    /** After laying or hitting: going out with no cards ends the hand at once. */
    private fun after(s: PhaseTenState): PhaseTenState = if (s.hands[s.turn].isEmpty()) endHand(s, s.turn) else s

    private fun endHand(s: PhaseTenState, out: Int): PhaseTenState {
        val add = s.hands.map { h -> h.sumOf { PhaseCards.points(it) } }
        val phase = s.phase.mapIndexed { p, ph -> if (s.laid[p]) ph + 1 else ph }
        val score = s.score.zip(add) { a, b -> a + b }
        val done = (0 until s.players).filter { phase[it] > s.goal }
        if (done.isEmpty()) return s.copy(phase = phase, score = score, lastScore = add, out = out, step = PhaseStep.ROUND, tick = s.tick + 1)
        // The lowest score among those who finished the last phase wins; on a tie, the one who went out, then the earlier seat.
        val w = done.minWith(compareBy<Int>({ score[it] }, { if (it == out) 0 else 1 }, { it }))
        return s.copy(phase = phase, score = score, lastScore = add, out = out, step = PhaseStep.OVER, winner = w, wins = s.wins.put(w, s.wins[w] + 1), tick = s.tick + 1)
    }
    fun nextHand(s: PhaseTenState) = if (s.step == PhaseStep.ROUND) deal(s) else s

    fun youWon(s: PhaseTenState) = s.step == PhaseStep.OVER && s.winner == 0
    fun stars(s: PhaseTenState): Int { val others = (1 until s.players).map { s.phase[it] }; val lead = s.phase[0] - (others.maxOrNull() ?: 0); return if (lead >= 2) 3 else if (lead >= 1 || s.round <= s.goal + 1) 2 else 1 }

    // ---------- Finding groups (for the computer, and for Hint) ----------

    /** The fewest cards still missing to make phase [phase] from [hand] (0 = it can be laid), with the cards that make the best try. */
    fun reach(hand: List<Card>, phase: Int): Pair<Int, List<List<Card>>> {
        val need = needs(phase); val wild = hand.filter { PhaseCards.wild(it) }; val plain = hand.filter { PhaseCards.plain(it) }
        var best = 99 to emptyList<List<Card>>()
        fun take(groups: List<List<Card>>, missing: Int) { if (missing < best.first) best = missing to groups }
        // For each need, the ways to build it from the plain cards (no wilds yet); then wilds go where they are short.
        fun options(n: PhaseNeed, from: List<Card>): List<List<Card>> = when (n.kind) {
            PhaseKind.SET -> from.groupBy { PhaseCards.number(it) }.values.map { it.take(n.size) }
            PhaseKind.COLOUR -> from.groupBy { PhaseCards.colour(it) }.values.map { it.take(n.size) }
            PhaseKind.RUN -> (1..13 - n.size).map { s -> (s until s + n.size).mapNotNull { k -> from.firstOrNull { PhaseCards.number(it) == k } } }.filter { it.isNotEmpty() }
        }
        fun fill(groups: List<List<Card>>) {
            var w = wild.toMutableList(); val out = groups.mapIndexed { i, g -> val short = need[i].size - g.size; val use = w.take(short.coerceAtLeast(0)); w = w.drop(use.size).toMutableList(); g + use }
            val missing = out.indices.sumOf { i -> need[i].size - out[i].size }
            take(out, missing)
        }
        if (need.size == 1) for (o in options(need[0], plain)) fill(listOf(o))
        else for (a in options(need[0], plain)) { val rest = plain - a.toSet(); val bs = options(need[1], rest); if (bs.isEmpty()) fill(listOf(a, emptyList())); for (b in bs) fill(listOf(a, b)) }
        if (best.first == 99) best = need.sumOf { it.size } to need.map { emptyList() }
        return best
    }
    fun canLay(hand: List<Card>, phase: Int) = reach(hand, phase).let { it.first == 0 && it.second.all { g -> g.any { c -> PhaseCards.plain(c) } } }

    /** Every place card [c] could go on the table now. */
    fun hits(s: PhaseTenState, c: Card) = s.table.indices.filter { hitEnd(s.table[it], c) != null }
}

/** The computer players: they see only their own hand, the table and the discard pile. */
object PhaseTenBot {
    /** Takes the discard when it brings the phase closer (or, with the phase laid, when it fits on the table). */
    fun wantsPile(s: PhaseTenState, p: Int): Boolean {
        if (!PhaseTen.canTakePile(s)) return false
        val c = s.pile.last(); val hand = s.hands[p]
        if (PhaseCards.wild(c)) return true
        if (s.laid[p]) return PhaseTen.hits(s, c).isNotEmpty()
        val before = PhaseTen.reach(hand, s.phase[p]).first; val after = PhaseTen.reach(hand + c, s.phase[p]).first
        return after < before
    }

    /** One step of play: lay, hit, or (finally) discard. Returns the new state; call until the turn passes. */
    fun act(s: PhaseTenState, p: Int, level: Int): PhaseTenState {
        if (s.step == PhaseStep.DRAW) return PhaseTen.draw(s, wantsPile(s, p))
        val hand = s.hands[p]
        if (!s.laid[p]) {
            val (miss, groups) = PhaseTen.reach(hand, s.phase[p])
            if (miss == 0) PhaseTen.layPhase(s, p, groups)?.let { return it }
        } else {
            // Hit every card that fits, keeping one card to discard unless every card can go.
            for (c in hand.sortedByDescending { PhaseCards.points(it) }) {
                val at = PhaseTen.hits(s, c).firstOrNull() ?: continue
                if (hand.size == 1) break
                PhaseTen.hit(s, p, c, at)?.let { return it }
            }
        }
        return PhaseTen.discard(s, p, pick(s, p, level))!!
    }

    /** The card to throw away: a skip first, then the card the phase needs least, the costlier the sooner. */
    fun pick(s: PhaseTenState, p: Int, level: Int): Card {
        val hand = s.hands[p]
        hand.firstOrNull { PhaseCards.skip(it) }?.let { return it }
        if (s.laid[p]) return hand.filter { PhaseTen.hits(s, it).isEmpty() && !PhaseCards.wild(it) }.maxByOrNull { PhaseCards.points(it) } ?: hand.filterNot { PhaseCards.wild(it) }.maxByOrNull { PhaseCards.points(it) } ?: hand.first()
        val phase = s.phase[p]; val (_, keep) = PhaseTen.reach(hand, phase); val kept = keep.flatten().toSet()
        val loose = hand.filter { it !in kept && !PhaseCards.wild(it) }
        if (loose.isNotEmpty()) {
            // Weaker players throw away more carelessly.
            if (level <= 2 && loose.size > 1 && (s.tick + p) % 3 == 0) return loose[(s.tick / 3) % loose.size]
            return loose.minWith(compareBy<Card>({ PhaseTen.reach(hand - it, phase).first }, { -PhaseCards.points(it) }, { it.id }))
        }
        return hand.filterNot { PhaseCards.wild(it) }.minWithOrNull(compareBy<Card>({ PhaseTen.reach(hand - it, phase).first }, { -PhaseCards.points(it) })) ?: hand.first()
    }
}

private fun <T> List<T>.put(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
