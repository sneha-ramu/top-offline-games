package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * What one roll did to one bet. [paid] chips came to the player (the win, plus the stake when the bet came home); [paid] 0 and [to] -1 means the
 * stake was lost; [to] >= 0 means a come bet travelled to that place number spot. [stays] is true when the stake is still on the table.
 */
@Serializable
data class CrapsNews(val spot: Int, val stake: Int, val paid: Int, val to: Int = -1, val stays: Boolean = false)

/**
 * Craps with you as the shooter. Two dice from [seed] and [rolls]. [point] 0 means the puck is off (the next roll is a come-out roll).
 * [chips] are in hand; everything else on the table is in the bets: pass line, don't pass, odds behind the pass line, the come box, the field,
 * place bets on 4 5 6 8 9 10 ([place]) and come bets that have travelled to those numbers ([comes]).
 */
@Serializable
data class CrapsState(
    val level: Int, val endless: Boolean = false, val seed: Long, val rolls: Int = 0, val chips: Int = Craps.START, val chip: Int = 5,
    val point: Int = 0, val pass: Int = 0, val dont: Int = 0, val odds: Int = 0, val come: Int = 0, val field: Int = 0,
    val place: List<Int> = List(6) { 0 }, val comes: List<Int> = List(6) { 0 },
    val dice: List<Int> = listOf(5, 2), val news: List<CrapsNews> = emptyList(), val history: List<Int> = emptyList(), val laid: List<Int> = emptyList(),
    val loans: Int = 0, val lent: Boolean = false, val best: Int = Craps.START, val pointsMade: Int = 0
)

object Craps {
    const val START = 500; const val LOAN = 500
    const val PASS = 0; const val DONT = 1; const val COME = 2; const val FIELD = 3; const val ODDS = 4
    /** Place bet on number index i is spot PLACE + i; a come bet resting on it is COMES + i. */
    const val PLACE = 10; const val COMES = 20
    val Numbers = listOf(4, 5, 6, 8, 9, 10)
    val Chips = listOf(1, 5, 25, 100, 500)

    fun goal(level: Int) = if (level <= 10) 575 + level * 25 else if (level <= 50) 825 + (level - 10) / 2 * 25 else 1325 + (level - 50) / 5 * 25
    fun new(level: Int, endless: Boolean, seed: Long) = CrapsState(level, endless, seed)

    // ---------- what pays what ----------
    /** True odds behind the pass line: 2 to 1 on 4 and 10, 3 to 2 on 5 and 9, 6 to 5 on 6 and 8. */
    fun trueOdds(n: Int) = when (n) { 4, 10 -> 2 to 1; 5, 9 -> 3 to 2; else -> 6 to 5 }
    /** Place bets: 9 to 5 on 4 and 10, 7 to 5 on 5 and 9, 7 to 6 on 6 and 8. */
    fun placePays(n: Int) = when (n) { 4, 10 -> 9 to 5; 5, 9 -> 7 to 5; else -> 7 to 6 }
    /** The field: 2 pays double, 12 triple, 3 4 9 10 11 even money; 5 6 7 8 lose. Returns the win for one chip, 0 for a loss. */
    fun fieldPays(total: Int) = when (total) { 2 -> 2; 12 -> 3; 3, 4, 9, 10, 11 -> 1; else -> 0 }
    /** How many times the pass bet the odds may be: 3 4 5 times on 4/10, 5/9, 6/8. */
    fun oddsTimes(n: Int) = when (n) { 4, 10 -> 3; 5, 9 -> 4; else -> 5 }
    private fun win(amount: Int, pays: Pair<Int, Int>) = amount * pays.first / pays.second

    // ---------- chips on the table ----------
    fun onTable(s: CrapsState) = s.pass + s.dont + s.odds + s.come + s.field + s.place.sum() + s.comes.sum()
    fun wealth(s: CrapsState) = s.chips + onTable(s)
    fun amountAt(s: CrapsState, spot: Int) = when (spot) { PASS -> s.pass; DONT -> s.dont; ODDS -> s.odds; COME -> s.come; FIELD -> s.field; in PLACE..PLACE + 5 -> s.place[spot - PLACE]; in COMES..COMES + 5 -> s.comes[spot - COMES]; else -> 0 }
    fun oddsRoom(s: CrapsState) = if (s.point == 0 || s.pass == 0) 0 else s.pass * oddsTimes(s.point) - s.odds

    /** Why a chip can't go on [spot] now, or null if it can. */
    fun refusal(s: CrapsState, spot: Int): String? = when (spot) {
        PASS -> if (s.point != 0) "The pass line takes chips before the point is set" else null
        DONT -> if (s.point != 0) "Don't pass takes chips before the point is set" else null
        COME -> if (s.point == 0) "Come bets open once the point is set" else null
        ODDS -> if (s.point == 0) "Odds open once the point is set" else if (s.pass == 0) "Odds go behind a pass line bet" else if (oddsRoom(s) <= 0) "The odds are full: ${oddsTimes(s.point)} times your pass bet" else null
        FIELD, in PLACE..PLACE + 5 -> null
        else -> "Not a place for chips"
    }

    fun chip(s: CrapsState, v: Int) = if (v in Chips) s.copy(chip = v) else s
    private fun lend(s: CrapsState) = if (s.chips < Chips[0] && onTable(s) == 0) s.copy(chips = s.chips + LOAN, loans = s.loans + 1, lent = true) else s
    private fun add(s: CrapsState, spot: Int, a: Int) = when (spot) {
        PASS -> s.copy(pass = s.pass + a); DONT -> s.copy(dont = s.dont + a); ODDS -> s.copy(odds = s.odds + a); COME -> s.copy(come = s.come + a); FIELD -> s.copy(field = s.field + a)
        else -> s.copy(place = s.place.mapIndexed { i, v -> if (i == spot - PLACE) v + a else v })
    }

    /** Puts the chosen chip (or as much of it as fits) on [spot]. */
    fun bet(s0: CrapsState, spot: Int): CrapsState {
        val s = lend(s0.copy(lent = false)); if (refusal(s, spot) != null) return s
        var most = minOf(s.chip, s.chips); if (spot == ODDS) most = minOf(most, oddsRoom(s))
        if (most <= 0) return s
        return add(s, spot, most).copy(chips = s.chips - most)
    }

    /** Can this bet still be taken back? Pass line and come bets that have travelled are promises until they are decided. */
    fun canTake(s: CrapsState, spot: Int) = amountAt(s, spot) > 0 && when (spot) { PASS, DONT -> s.point == 0; in COMES..COMES + 5 -> false; else -> true }
    fun canClear(s: CrapsState) = listOf(PASS, DONT, ODDS, COME, FIELD).any { canTake(s, it) } || (0..5).any { canTake(s, PLACE + it) }
    /** Takes every bet that may be taken back into hand. */
    fun clear(s: CrapsState): CrapsState {
        var t = s; var back = 0
        for (spot in listOf(PASS, DONT, ODDS, COME, FIELD) + (0..5).map { PLACE + it }) if (canTake(t, spot)) { back += amountAt(t, spot); t = when (spot) { PASS -> t.copy(pass = 0); DONT -> t.copy(dont = 0); ODDS -> t.copy(odds = 0); COME -> t.copy(come = 0); FIELD -> t.copy(field = 0); else -> t.copy(place = t.place.mapIndexed { i, v -> if (i == spot - PLACE) 0 else v }) } }
        return t.copy(chips = t.chips + back)
    }

    /** The last roll's bets, as pairs of spot and amount in one flat list. */
    private fun laidOut(s: CrapsState) = buildList { for (spot in listOf(PASS, DONT, FIELD) + (0..5).map { PLACE + it }) { val a = amountAt(s, spot); if (a > 0) { add(spot); add(a) } } }
    fun canRebet(s: CrapsState) = onTable(s) == 0 && s.laid.isNotEmpty()
    /** Lays the bets of the last roll out again, as far as the chips go. */
    fun rebet(s0: CrapsState): CrapsState {
        if (!canRebet(s0)) return s0
        var s = lend(s0.copy(lent = false))
        for (k in s.laid.indices step 2) { val spot = s.laid[k]; val a = minOf(s.laid[k + 1], s.chips); if (a > 0 && refusal(s, spot) == null) s = add(s, spot, a).copy(chips = s.chips - a) }
        return s
    }

    fun canRoll(s: CrapsState) = onTable(s) > 0

    /** The dice of roll number [n]. */
    fun diceFor(seed: Long, n: Int): List<Int> { val r = CardRandom(seed * 1_000_003L + n * 7919L); return listOf(1 + r.next(6), 1 + r.next(6)) }

    /** Throws the dice and settles every bet. */
    fun roll(s: CrapsState): CrapsState {
        if (!canRoll(s)) return s
        val dice = diceFor(s.seed, s.rolls); val t = dice.sum(); val news = ArrayList<CrapsNews>(); var chips = s.chips
        var field = s.field; var come = s.come; var pass = s.pass; var dont = s.dont; var odds = s.odds; var point = s.point; var made = s.pointsMade
        val place = s.place.toMutableList(); val comes = s.comes.toMutableList()
        // The field is decided on every roll; a win is paid and the bet stays.
        if (field > 0) { val k = fieldPays(t); if (k > 0) { news += CrapsNews(FIELD, field, field * k, stays = true); chips += field * k } else { news += CrapsNews(FIELD, field, 0); field = 0 } }
        // Come bets resting on numbers: home with their win on their number, lost on a seven.
        for (i in 0..5) if (comes[i] > 0) { val n = Numbers[i]
            if (t == n) { news += CrapsNews(COMES + i, comes[i], comes[i] * 2); chips += comes[i] * 2; comes[i] = 0 } else if (t == 7) { news += CrapsNews(COMES + i, comes[i], 0); comes[i] = 0 } }
        // A fresh come bet plays its own come-out roll.
        if (come > 0) when (t) {
            7, 11 -> { news += CrapsNews(COME, come, come, stays = true); chips += come }
            2, 3, 12 -> { news += CrapsNews(COME, come, 0); come = 0 }
            else -> { val i = Numbers.indexOf(t); news += CrapsNews(COME, come, 0, COMES + i); comes[i] += come; come = 0 }
        }
        // Place bets work while the puck is on: paid and left up on their number, lost on a seven.
        if (point != 0) for (i in 0..5) if (place[i] > 0) { val n = Numbers[i]
            if (t == n) { val w = win(place[i], placePays(n)); news += CrapsNews(PLACE + i, place[i], w, stays = true); chips += w } else if (t == 7) { news += CrapsNews(PLACE + i, place[i], 0); place[i] = 0 } }
        if (point == 0) when (t) {
            7, 11 -> { if (pass > 0) { news += CrapsNews(PASS, pass, pass, stays = true); chips += pass }; if (dont > 0) { news += CrapsNews(DONT, dont, 0); dont = 0 } }
            2, 3 -> { if (pass > 0) { news += CrapsNews(PASS, pass, 0); pass = 0 }; if (dont > 0) { news += CrapsNews(DONT, dont, dont, stays = true); chips += dont } }
            12 -> { if (pass > 0) { news += CrapsNews(PASS, pass, 0); pass = 0 } } // Don't pass stands off on twelve.
            else -> point = t
        } else if (t == point) {
            if (pass > 0) { news += CrapsNews(PASS, pass, pass, stays = true); chips += pass }
            if (odds > 0) { val w = odds + win(odds, trueOdds(point)); news += CrapsNews(ODDS, odds, w); chips += w; odds = 0 }
            if (dont > 0) { news += CrapsNews(DONT, dont, 0); dont = 0 }
            point = 0; made++
        } else if (t == 7) {
            if (pass > 0) { news += CrapsNews(PASS, pass, 0); pass = 0 }
            if (odds > 0) { news += CrapsNews(ODDS, odds, 0); odds = 0 }
            if (dont > 0) { news += CrapsNews(DONT, dont, dont, stays = true); chips += dont }
            point = 0
        }
        var next = s.copy(rolls = s.rolls + 1, chips = chips, point = point, pass = pass, dont = dont, odds = odds, come = come, field = field, place = place, comes = comes,
            dice = dice, news = news, history = (listOf(t) + s.history).take(24), laid = laidOut(s).ifEmpty { s.laid }, lent = false, pointsMade = made)
        if (wealth(next) < Chips[0]) next = next.copy(chips = next.chips + LOAN, loans = next.loans + 1, lent = true)
        return next.copy(best = maxOf(next.best, wealth(next)))
    }

    /** Chips won this roll, not counting stakes that came home. */
    fun gained(s: CrapsState) = s.news.sumOf { if (it.paid == 0) 0 else if (it.stays) it.paid else it.paid - it.stake }
    /** Chips lost this roll. */
    fun lost(s: CrapsState) = s.news.sumOf { if (it.paid == 0 && it.to < 0) it.stake else 0 }

    fun reached(s: CrapsState) = !s.endless && s.rolls > 0 && wealth(s) >= goal(s.level)
    fun stars(s: CrapsState) = when { s.loans == 0 -> 3; s.loans <= 2 -> 2; else -> 1 }

    /** What the stickman calls for a roll. */
    fun call(dice: List<Int>, pointBefore: Int): String {
        val t = dice.sum(); val hard = dice[0] == dice[1] && t in setOf(4, 6, 8, 10)
        val name = when (t) { 2 -> "Two, snake eyes"; 3 -> "Three"; 11 -> "Yo, eleven"; 12 -> "Twelve, boxcars"; else -> (if (hard) "Hard " else "") + listOf("", "", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")[t] }.replaceFirstChar { it.uppercase() }
        return when {
            pointBefore == 0 && t in setOf(7, 11) -> "$name, a winner"
            pointBefore == 0 && t in setOf(2, 3, 12) -> "$name, craps"
            pointBefore == 0 -> "$name is the point"
            t == pointBefore -> "$name, point made"
            t == 7 -> "Seven out"
            else -> name
        }
    }
}
