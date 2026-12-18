package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Just enough to step back to before the last box a person filled. */
@Serializable
data class YatzyBack(val sheets: List<List<Int>>, val dice: List<Int>, val held: List<Boolean>, val rolls: Int, val turn: Int, val seed: Int, val throws: Int)

/**
 * A game of Yatzy for one to four players. Each has a sheet of 15 boxes (-1 empty). On a turn the dice are thrown up to three times;
 * dice that are held stay. Then one empty box is filled with what the dice are worth there (even 0).
 */
@Serializable
data class YatzyState(
    val level: Int,
    /** For each seat: 1 a person, 2 the computer. */
    val seats: List<Int> = listOf(1, 2),
    val sheets: List<List<Int>> = listOf(List(15) { -1 }, List(15) { -1 }),
    val turn: Int = 0,
    /** 0 while not thrown this turn. */
    val dice: List<Int> = List(5) { 0 },
    val held: List<Boolean> = List(5) { false },
    /** Throws made this turn, 0..3. */
    val rolls: Int = 0,
    val seed: Int = 1,
    /** Every throw of the game so far; it decides where the dice land in the tray. */
    val throws: Int = 0,
    val helps: Int = 0,
    /** How well the computer plays (rises in Endless as you win). */
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false,
    /** Games won by each seat (Endless and Players). */
    val wins: List<Int> = listOf(0, 0),
    val tally: Tally = Tally(),
    val back: YatzyBack? = null
) {
    val players get() = seats.size
    val over get() = sheets.all { s -> s.all { it >= 0 } }
    val person get() = seats.getOrElse(turn) { 1 } == 1
}

object Yatzy {
    const val ONES = 0; const val SIXES = 5; const val PAIR = 6; const val TWO_PAIRS = 7; const val THREE = 8; const val FOUR = 9
    const val SMALL = 10; const val LARGE = 11; const val HOUSE = 12; const val CHANCE = 13; const val YATZY = 14
    const val BOXES = 15; const val BONUS_AT = 63; const val BONUS = 50
    val Names = listOf("Ones", "Twos", "Threes", "Fours", "Fives", "Sixes", "One pair", "Two pairs", "Three alike", "Four alike", "Small straight", "Large straight", "Full house", "Chance", "Yatzy")

    fun counts(dice: List<Int>): IntArray { val c = IntArray(6); for (d in dice) if (d in 1..6) c[d - 1]++; return c }

    /** What these dice are worth in box [box]. */
    fun worth(box: Int, dice: List<Int>): Int = worthOf(box, counts(dice))
    fun worthOf(box: Int, c: IntArray): Int {
        val sum = (0..5).sumOf { c[it] * (it + 1) }
        return when (box) {
            in 0..5 -> c[box] * (box + 1)
            PAIR -> (5 downTo 0).firstOrNull { c[it] >= 2 }?.let { (it + 1) * 2 } ?: 0
            TWO_PAIRS -> { val p = (5 downTo 0).filter { c[it] >= 2 }; if (p.size >= 2) (p[0] + 1) * 2 + (p[1] + 1) * 2 else 0 }
            THREE -> (5 downTo 0).firstOrNull { c[it] >= 3 }?.let { (it + 1) * 3 } ?: 0
            FOUR -> (5 downTo 0).firstOrNull { c[it] >= 4 }?.let { (it + 1) * 4 } ?: 0
            SMALL -> if ((0..4).all { c[it] == 1 }) 15 else 0
            LARGE -> if ((1..5).all { c[it] == 1 }) 20 else 0
            HOUSE -> if (c.any { it == 3 } && c.any { it == 2 }) sum else 0
            CHANCE -> sum
            else -> if (c.any { it == 5 }) 50 else 0
        }
    }

    fun upper(sheet: List<Int>) = (0..5).sumOf { sheet[it].coerceAtLeast(0) }
    fun bonus(sheet: List<Int>) = if (upper(sheet) >= BONUS_AT) BONUS else 0
    fun total(sheet: List<Int>) = sheet.sumOf { it.coerceAtLeast(0) } + bonus(sheet)
    /** True while the bonus can still be reached with the boxes left. */
    fun bonusOpen(sheet: List<Int>): Boolean { if (upper(sheet) >= BONUS_AT) return false; return upper(sheet) + (0..5).filter { sheet[it] < 0 }.sumOf { (it + 1) * 5 } >= BONUS_AT }

    fun new(level: Int, seed: Int, seats: List<Int> = listOf(1, 2), endless: Boolean = false, friend: Boolean = false, strength: Int = level, wins: List<Int>? = null, tally: Tally = Tally()) =
        YatzyState(level, seats, seats.map { List(BOXES) { -1 } }, seed = seed, strength = strength, endless = endless, friend = friend, wins = wins?.takeIf { it.size == seats.size } ?: seats.map { 0 }, tally = tally)

    fun canRoll(s: YatzyState) = !s.over && s.rolls < 3 && !(s.rolls > 0 && s.held.all { it })
    /** Throws every die that is not held. */
    fun roll(s: YatzyState): YatzyState {
        if (!canRoll(s)) return s
        var seed = s.seed; val dice = s.dice.toMutableList()
        for (i in 0 until 5) if (s.rolls == 0 || !s.held[i]) { val r = FairDice.roll(seed); dice[i] = r.face; seed = r.next }
        return s.copy(dice = dice, held = if (s.rolls == 0) List(5) { false } else s.held, rolls = s.rolls + 1, seed = seed, throws = s.throws + 1, back = if (s.person) null else s.back)
    }
    fun canHold(s: YatzyState) = s.rolls in 1..2 && !s.over
    fun hold(s: YatzyState, i: Int, on: Boolean = !s.held[i]) = if (!canHold(s)) s else s.copy(held = s.held.mapIndexed { k, h -> if (k == i) on else h })
    fun holdAll(s: YatzyState, keep: List<Boolean>) = if (!canHold(s)) s else s.copy(held = keep)

    fun open(s: YatzyState, box: Int) = s.rolls > 0 && !s.over && s.sheets[s.turn][box] < 0
    /** Writes the dice into [box] and passes the dice on. */
    fun score(s: YatzyState, box: Int): YatzyState {
        if (!open(s, box)) return s
        val sheets = s.sheets.mapIndexed { p, sh -> if (p == s.turn) sh.mapIndexed { b, v -> if (b == box) worth(box, s.dice) else v } else sh }
        val back = if (s.person) YatzyBack(s.sheets, s.dice, s.held, s.rolls, s.turn, s.seed, s.throws) else s.back
        val after = s.copy(sheets = sheets, turn = (s.turn + 1) % s.players, dice = List(5) { 0 }, held = List(5) { false }, rolls = 0, back = back)
        if (!after.over) return after
        val w = winner(after)
        return after.copy(turn = s.turn, wins = if (w >= 0) after.wins.mapIndexed { i, v -> if (i == w) v + 1 else v } else after.wins)
    }
    fun canUndo(s: YatzyState) = s.back != null && !s.over
    fun undo(s: YatzyState): YatzyState = s.back?.let { b -> s.copy(sheets = b.sheets, dice = b.dice, held = b.held, rolls = b.rolls, turn = b.turn, seed = b.seed, throws = b.throws, back = null, helps = s.helps + 1) } ?: s

    /** The seat with the most points, or -1 when two or more share the top. */
    fun winner(s: YatzyState): Int { val t = s.sheets.map { total(it) }; val top = t.max(); return if (t.count { it == top } > 1) -1 else t.indexOf(top) }

    /** The computer's strength in a game of Players: easy, good, best. */
    val Skills = listOf(2, 7, 16)
    fun stars(s: YatzyState, you: Int = 0) = (when { total(s.sheets[you]) >= 250 -> 3; total(s.sheets[you]) >= 190 -> 2; else -> 1 } - s.helps.coerceAtMost(4) / 2).coerceIn(1, 3)
    fun next(s: YatzyState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.seats, s.endless, s.friend, when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }, s.wins, s.tally)

    // ==================== THE COMPUTER ====================

    /** What the computer does now: throw, hold these dice and throw, or fill a box. */
    sealed class Move { object Roll : Move(); class Keep(val held: List<Boolean>) : Move(); class Fill(val box: Int) : Move() }

    class Plan(val depth: Int, val par: Float, val bonus: Float, val noise: Float, val slip: Float)
    fun plan(level: Int) = Plan(
        depth = when { level <= 2 -> 0; level <= 6 -> 1; else -> 2 },
        par = rise(level, 1 to 0f, 5 to .5f, 10 to 1f),
        bonus = rise(level, 1 to 0f, 4 to .35f, 9 to .8f, 13 to 1f),
        noise = rise(level, 1 to 7f, 5 to 3.5f, 9 to 1.2f, 13 to 0f),
        slip = rise(level, 1 to .32f, 4 to .16f, 8 to .05f, 11 to 0f)
    )

    /** About what a careful player scores in each box over a game; leaving a box open is worth this much. */
    private val par = floatArrayOf(2.1f, 4.2f, 6.3f, 8.4f, 10.5f, 12.6f, 9.5f, 15f, 11f, 6.5f, 6.5f, 8f, 13f, 21.5f, 14f)

    // Every way five dice can fall (252), every group of up to four kept dice (210), and what throwing the rest can bring.
    private fun code(c: IntArray) = c[0] + c[1] * 6 + c[2] * 36 + c[3] * 216 + c[4] * 1296 + c[5] * 7776
    private class Tables {
        val hands = ArrayList<IntArray>(); val handAt = IntArray(46656) { -1 }
        val keeps = ArrayList<IntArray>(); val keepAt = IntArray(46656) { -1 }
        lateinit var to: Array<IntArray>; lateinit var chance: Array<FloatArray>
        lateinit var worth: Array<IntArray>
        /** For each hand, the kept groups smaller than all five (as keep indexes) and which dice each holds. */
        lateinit var subs: Array<IntArray>
        init {
            fun all(n: Int, out: ArrayList<IntArray>) { val c = IntArray(6); fun go(f: Int, left: Int) { if (f == 5) { c[5] = left; out += c.copyOf(); return }; for (k in 0..left) { c[f] = k; go(f + 1, left - k) } }; go(0, n) }
            all(5, hands); hands.forEachIndexed { i, c -> handAt[code(c)] = i }
            for (n in 0..4) all(n, keeps); keeps.forEachIndexed { i, c -> keepAt[code(c)] = i }
            val fact = intArrayOf(1, 1, 2, 6, 24, 120)
            val rolls = (0..5).map { n -> ArrayList<IntArray>().also { all(n, it) } }
            to = Array(keeps.size) { IntArray(0) }; chance = Array(keeps.size) { FloatArray(0) }
            for ((k, kc) in keeps.withIndex()) {
                val n = 5 - kc.sum(); val outs = rolls[n]; var whole = 1f; repeat(n) { whole *= 6f }
                to[k] = IntArray(outs.size) { o -> handAt[code(IntArray(6) { kc[it] + outs[o][it] })] }
                chance[k] = FloatArray(outs.size) { o -> var ways = fact[n].toFloat(); for (f in 0..5) ways /= fact[outs[o][f]]; ways / whole }
            }
            worth = Array(BOXES) { b -> IntArray(hands.size) { worthOf(b, hands[it]) } }
            subs = Array(hands.size) { h -> val c = hands[h]; val out = ArrayList<Int>(); val k = IntArray(6)
                fun go(f: Int) { if (f == 6) { if (k.sum() < 5) out += keepAt[code(k)]; return }; for (n in 0..c[f]) { k[f] = n; go(f + 1) } }; go(0); out.toIntArray() }
        }
    }
    private val tables by lazy { Tables() }

    /** What filling [box] with hand [h] is worth to this sheet, beyond what the box would bring later anyway. */
    private fun value(sheet: List<Int>, box: Int, h: Int, p: Plan, bonusOpen: Boolean, up: Int): Float {
        val s = tables.worth[box][h]; var v = s - par[box] * p.par
        if (box <= SIXES && bonusOpen) { val face = box + 1; v += (s - 3 * face) * p.bonus * .9f; if (up < BONUS_AT && up + s >= BONUS_AT) v += 18f * p.bonus }
        if (box == YATZY && s == 0 && sheet.count { it < 0 } > 3) v -= 4f * p.par
        return v
    }
    /** The best box for each hand, with its value. */
    private fun finals(sheet: List<Int>, p: Plan): Pair<FloatArray, IntArray> {
        val t = tables; val open = (0 until BOXES).filter { sheet[it] < 0 }; val bo = bonusOpen(sheet); val up = upper(sheet)
        val v = FloatArray(t.hands.size); val b = IntArray(t.hands.size)
        for (h in t.hands.indices) { var best = -1e9f; var box = open.first(); for (o in open) { val x = value(sheet, o, h, p, bo, up); if (x > best) { best = x; box = o } }; v[h] = best; b[h] = box }
        return v to b
    }
    private fun keepValues(next: FloatArray): FloatArray { val t = tables; return FloatArray(t.keeps.size) { k -> var e = 0f; val to = t.to[k]; val ch = t.chance[k]; for (o in to.indices) e += ch[o] * next[to[o]]; e } }
    private fun lift(now: FloatArray, keep: FloatArray): FloatArray { val t = tables; return FloatArray(t.hands.size) { h -> var best = now[h]; for (k in t.subs[h]) if (keep[k] > best) best = keep[k]; best } }

    private fun keepOf(dice: List<Int>, k: IntArray): List<Boolean> { val left = k.copyOf(); return dice.map { d -> if (left[d - 1] > 0) { left[d - 1]--; true } else false } }

    /** The computer's next step for the player whose turn it is. */
    fun think(s: YatzyState, strength: Int = s.strength): Move {
        if (s.rolls == 0) return Move.Roll
        val p = plan(strength); val t = tables; val sheet = s.sheets[s.turn]; val rng = Random(s.seed * 31 + s.throws * 7 + s.turn)
        val h = t.handAt[code(counts(s.dice))]
        val (fin, boxes) = finals(sheet, p)
        fun fill(): Move {
            if (rng.nextFloat() < p.slip) { val open = (0 until BOXES).filter { sheet[it] < 0 }.sortedByDescending { t.worth[it][h] }; return Move.Fill(open.take(2).random(rng)) }
            if (p.depth == 0) return Move.Fill((0 until BOXES).filter { sheet[it] < 0 }.maxBy { t.worth[it][h] * 100 - it })
            return Move.Fill(boxes[h])
        }
        if (s.rolls >= 3) return fill()
        if (p.depth == 0) {
            // A beginner keeps its biggest group, a straight it nearly has, or nothing.
            val c = counts(s.dice); val most = (5 downTo 0).maxBy { c[it] * 10 + it }
            if (c[most] >= 4 && rng.nextFloat() < .5f || s.dice.toSet().size == 5) return fill()
            val keep = if (c[most] >= 2) s.dice.map { it == most + 1 } else s.dice.map { it >= 5 }
            val k = if (rng.nextFloat() < p.slip) List(5) { rng.nextBoolean() } else keep
            return if (k.all { it }) fill() else Move.Keep(k)
        }
        val left = 3 - s.rolls
        val e0 = keepValues(fin); val keep = if (left >= 2 && p.depth >= 2) keepValues(lift(fin, e0)) else e0
        var best = fin[h] + (rng.nextFloat() - .5f) * p.noise; var choice = -1
        for (k in t.subs[h]) { val v = keep[k] + (rng.nextFloat() - .5f) * p.noise; if (v > best) { best = v; choice = k } }
        if (choice < 0) return fill()
        if (rng.nextFloat() < p.slip) { val others = t.subs[h].sortedByDescending { keep[it] }.take(4); choice = others.random(rng) }
        val k = keepOf(s.dice, t.keeps[choice]); return if (k.all { it }) fill() else Move.Keep(k)
    }
    /** What the best player would do: hold these dice (true) or fill this box. */
    fun hint(s: YatzyState): Move = think(s, 30)
}
