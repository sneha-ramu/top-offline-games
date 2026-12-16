package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * GolfSolitaire: seven columns of five open cards, a pack of sixteen and one open card on the green. A column's last card may be played onto the green
 * when it is one higher or one lower (no turning round from king to ace). Every card turned from the pack is a stroke, and so is every card
 * still lying in the columns when the hole ends. Nine holes make a round; each hole has a par a little above the best that can be done.
 * [cards] and [pars] hold the strokes and the par of the holes already played in this round.
 */
@Serializable
data class GolfSolitaireState(
    val level: Int, val endless: Boolean = false, val course: Int = 0, val hole: Int = 0,
    val columns: List<List<Card>>, val stock: List<Card>, val waste: List<Card>, val turned: Int = 0, val par: Int = 0, val best: Int = 0,
    val cards: List<Int> = emptyList(), val pars: List<Int> = emptyList(),
    val streak: Int = 0, val longest: Int = 0, val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val points: Int = 0, val played: Int = 0,
    val past: List<String> = emptyList()
) {
    val left: Int get() = columns.sumOf { it.size }
    /** Strokes so far on this hole, counting the cards still in the columns. */
    val strokes: Int get() = turned + left
}

object GolfSolitaire {
    const val HOLES = 9; const val TURN = -1

    /** How much easier than the best play par is: generous at first, never below the best. */
    fun allowance(level: Int, endless: Boolean, hole: Int) = when {
        endless -> 4; level <= 1 -> 7; level == 2 -> 6; level == 3 -> 5; level <= 6 -> 4; level <= 14 -> 3
        level <= 29 -> 2; level <= 59 -> if (hole % 2 == 1) 1 else 2; else -> 1
    }

    /** The first hole of a round. A level always plays the same course; endless and daily courses come from [course]. */
    fun new(level: Int, endless: Boolean = false, course: Int = level, points: Int = 0, played: Int = 0): GolfSolitaireState = deal(level, endless, course, 0, emptyList(), emptyList(), points, played)

    fun deal(level: Int, endless: Boolean, course: Int, hole: Int, cards: List<Int>, pars: List<Int>, points: Int = 0, played: Int = 0): GolfSolitaireState {
        val pack = Klondike.twisted(Cards.shuffled(Cards.deck(), course * 7919L + hole * 104729L + 17), course + hole)
        val s = from(pack, level, endless, course, hole)
        val best = GolfSolitaireSolver().best(s)
        return s.copy(best = best, par = best + allowance(level, endless, hole), cards = cards, pars = pars, points = points, played = played)
    }
    fun from(pack: List<Card>, level: Int = 1, endless: Boolean = false, course: Int = 0, hole: Int = 0) =
        GolfSolitaireState(level, endless, course, hole, columns = List(7) { c -> pack.subList(c * 5, c * 5 + 5) }, stock = pack.subList(36, 52), waste = listOf(pack[35]))

    fun fits(a: Card, b: Card) = kotlin.math.abs(a.rank - b.rank) == 1
    fun allowed(s: GolfSolitaireState, m: Int) = !over(s) && if (m == TURN) s.stock.isNotEmpty() else m in 0..6 && s.columns[m].isNotEmpty() && fits(s.columns[m].last(), s.waste.last())
    fun playable(s: GolfSolitaireState) = (0..6).filter { s.columns[it].isNotEmpty() && fits(s.columns[it].last(), s.waste.last()) }
    fun cleared(s: GolfSolitaireState) = s.left == 0
    /** The hole is over: every card is gone, or the pack is empty and nothing fits. */
    fun over(s: GolfSolitaireState) = cleared(s) || s.stock.isEmpty() && (0..6).none { s.columns[it].isNotEmpty() && fits(s.columns[it].last(), s.waste.last()) }

    /** What one card is worth now: more for every card in a row. */
    fun worth(streak: Int) = 5 * minOf(streak, 12)
    fun play(s: GolfSolitaireState, m: Int): GolfSolitaireState {
        val t = s.copy(past = s.past + pack(s), moves = s.moves + 1)
        return if (m == TURN) t.copy(stock = s.stock.dropLast(1), waste = s.waste + s.stock.last(), turned = s.turned + 1, streak = 0)
        else { val c = s.columns[m].last(); val streak = s.streak + 1; t.copy(columns = s.columns.toMutableList().also { it[m] = it[m].dropLast(1) }, waste = s.waste + c, streak = streak, longest = maxOf(s.longest, streak)) }
    }
    fun undo(s: GolfSolitaireState): GolfSolitaireState = if (s.past.isEmpty()) s else unpack(s, s.past.last()).copy(undos = s.undos + 1, past = s.past.dropLast(1))
    fun earlier(s: GolfSolitaireState, i: Int) = unpack(s, s.past[i]).copy(past = s.past.take(i))
    fun restart(s: GolfSolitaireState) = if (s.past.isEmpty()) s else unpack(s, s.past.first()).copy(past = s.past + pack(s))
    private fun pack(s: GolfSolitaireState) = "${s.turned},${s.streak},${s.longest},${s.moves}/${Cards.pack(s.stock)}/${Cards.pack(s.waste)}" + s.columns.joinToString("") { "/" + Cards.pack(it) }
    private fun unpack(s: GolfSolitaireState, t: String): GolfSolitaireState { val p = t.split("/"); val v = p[0].split(",").map { it.toInt() }; return s.copy(turned = v[0], streak = v[1], longest = v[2], moves = v[3], stock = Cards.unpack(p[1]), waste = Cards.unpack(p[2]), columns = p.drop(3).map { Cards.unpack(it) }) }

    /** Points for a hole in endless play: more the further under par. */
    fun holePoints(strokes: Int, par: Int) = (100 + 25 * (par - strokes)).coerceAtLeast(10)
    /** Writes the finished hole on the card and tees off on the next one. */
    fun nextHole(s: GolfSolitaireState): GolfSolitaireState {
        val cards = s.cards + s.strokes; val pars = s.pars + s.par; val pts = s.points + holePoints(s.strokes, s.par)
        return if (s.endless) deal(s.level, true, s.course, s.hole + 1, cards.takeLast(HOLES), pars.takeLast(HOLES), pts, s.played + 1).copy(undos = s.undos, hints = s.hints)
        else deal(s.level, false, s.course, s.hole + 1, cards, pars, pts, s.played + 1).copy(undos = s.undos, hints = s.hints)
    }
    /** The round (nine holes) is played; the level is won at or under par. */
    fun roundDone(s: GolfSolitaireState) = !s.endless && s.cards.size >= HOLES
    fun total(s: GolfSolitaireState) = s.cards.sum()
    fun totalPar(s: GolfSolitaireState) = s.pars.sum()
    fun stars(s: GolfSolitaireState) = (totalPar(s) - total(s)).let { if (it >= 3 && s.hints == 0) 3 else if (it >= 1) 2 else 1 }

    /** What a hole's result is called. */
    fun name(strokes: Int, par: Int, cleared: Boolean) = when {
        cleared && strokes == 0 -> "Hole in one!"; strokes <= par - 3 -> "Albatross!"; strokes == par - 2 -> "Eagle!"; strokes == par - 1 -> "Birdie!"
        strokes == par -> "Par"; strokes == par + 1 -> "Bogey"; strokes == par + 2 -> "Double bogey"; else -> "${strokes - par} over par"
    }
}

/** Plays a hole perfectly, knowing every card: the fewest strokes, and the moves that get them. Small enough to be exact. */
class GolfSolitaireSolver {
    // An open table of position -> fewest strokes, without boxing: the hole has at most a few hundred thousand positions.
    private var keys = IntArray(1 shl 16) { -1 }; private var vals = ByteArray(1 shl 16); private var used = 0
    private fun find(key: Int): Int { val m = keys.size - 1; var i = (key * -0x61c88647) ushr 7 and m; while (keys[i] != -1 && keys[i] != key) i = (i + 1) and m; return i }
    private fun put(key: Int, v: Int) {
        if (used * 2 >= keys.size) { val ok = keys; val ov = vals; keys = IntArray(ok.size * 2) { -1 }; vals = ByteArray(ok.size * 2); for (j in ok.indices) if (ok[j] != -1) { val i = find(ok[j]); keys[i] = ok[j]; vals[i] = ov[j] } }
        val i = find(key); if (keys[i] == -1) { keys[i] = key; used++ }; vals[i] = v.toByte()
    }
    private lateinit var cols: Array<IntArray>; private lateinit var stock: IntArray

    /** The fewest strokes still to come from [s] (cards turned plus cards left at the end), counting those already turned. */
    fun best(s: GolfSolitaireState): Int { setUp(s); return s.turned + go(heights(s), s.stock.size, s.waste.last().rank) }

    /** The moves of a perfect hole from [s]. */
    fun way(s: GolfSolitaireState): List<Int> {
        setUp(s); val out = ArrayList<Int>(); var h = heights(s); var k = s.stock.size; var top = s.waste.last().rank
        while (true) {
            val now = go(h, k, top); if (h.all { it == 0 }) break
            var found = false
            for (c in 0..6) if (h[c] > 0 && kotlin.math.abs(cols[c][h[c] - 1] - top) == 1) { val n = h.copyOf(); n[c]--; if (go(n, k, cols[c][h[c] - 1]) == now) { out += c; top = cols[c][h[c] - 1]; h = n; found = true; break } }
            if (found) continue
            if (k > 0 && 1 + go(h, k - 1, stock[k - 1]) == now) { out += GolfSolitaire.TURN; top = stock[k - 1]; k--; continue }
            break
        }
        return out
    }

    private fun setUp(s: GolfSolitaireState) { keys.fill(-1); used = 0; cols = Array(7) { c -> IntArray(s.columns[c].size) { s.columns[c][it].rank } }; stock = IntArray(s.stock.size) { s.stock[it].rank } }
    private fun heights(s: GolfSolitaireState) = IntArray(7) { s.columns[it].size }
    private fun go(h: IntArray, k: Int, top: Int): Int {
        var key = 0; for (x in h) key = key * 6 + x; key = (key * 17 + k) * 14 + top
        find(key).let { if (keys[it] == key) return vals[it].toInt() }
        var best = Int.MAX_VALUE; var any = false
        if (h.all { it == 0 }) best = 0
        else {
            for (c in 0..6) if (h[c] > 0) { val r = cols[c][h[c] - 1]; if (kotlin.math.abs(r - top) == 1) { any = true; val n = h.copyOf(); n[c]--; best = minOf(best, go(n, k, r)) } }
            if (k > 0) { any = true; best = minOf(best, 1 + go(h, k - 1, stock[k - 1])) }
            if (!any) best = h.sum()
        }
        put(key, best); return best
    }
}
