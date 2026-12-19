package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Letter Tiles: a crossword tile game for two on an 11 by 11 board. Lay tiles in one row or one column, joined to the
// tiles already down; every line of two or more letters must be a word. Coloured squares double or triple a letter or
// the whole word. Using all seven tiles in one go earns 30 more. The game ends when the bag is empty and a player has
// no tiles left, or after four turns in a row without a word.

@Serializable
data class TilePlace(val cell: Int, val ch: Char)

@Serializable
data class LetterTilesState(
    /** 121 squares, row by row; ' ' is empty. */
    val board: String = " ".repeat(LetterTiles.N * LetterTiles.N),
    /** The two racks. 0 = you (or Player 1), 1 = the computer (or Player 2). Tiles on the board this turn are not in it. */
    val racks: List<String>,
    /** Tiles put down this turn but not played yet, for the player whose turn it is. */
    val trial: List<TilePlace> = emptyList(),
    val bag: String,
    val scores: List<Int> = listOf(0, 0),
    val turn: Int = 0,
    /** Turns in a row that scored nothing. */
    val quiet: Int = 0,
    val over: Boolean = false,
    val level: Int = 1,
    /** 0 levels, 1 endless, 2 two players. */
    val mode: Int = 0,
    val hints: Int = 0,
    /** Squares of the last word laid, and what it was, for both players to see. */
    val last: List<Int> = emptyList(),
    val lastWord: String = "",
    val lastBy: Int = -1,
    val lastScore: Int = 0,
    val tally: Tally = Tally(),
    val starter: Int = 0,
    val settled: Boolean = false,
    val seed: Int = 1,
)

object LetterTiles {
    const val N = 11; const val Centre = 60; const val Rack = 7; const val AllTiles = 30
    const val LEVELS = 0; const val ENDLESS = 1; const val FRIENDS = 2

    /** The board's coloured squares: T triple word, D double word, t triple letter, d double letter, * the centre (double word). */
    private val Layout = listOf("T..d...d..T", ".D...t...D.", "..D.....D..", "d..D.d.D..d", "....D.D....", ".t.d.*.d.t.", "....D.D....", "d..D.d.D..d", "..D.....D..", ".D...t...D.", "T..d...d..T").joinToString("")
    fun bonus(cell: Int): Char = Layout[cell]
    fun letterTimes(cell: Int) = when (Layout[cell]) { 't' -> 3; 'd' -> 2; else -> 1 }
    fun wordTimes(cell: Int) = when (Layout[cell]) { 'T' -> 3; 'D', '*' -> 2; else -> 1 }

    private const val Full = "aaaaaaaabbccdddeeeeeeeeeffgghhiiiiiiijklllmmnnnnoooooopprrrrssssttttuuuvwwxyyz"
    private val Values = mapOf('a' to 1, 'b' to 3, 'c' to 3, 'd' to 2, 'e' to 1, 'f' to 4, 'g' to 2, 'h' to 4, 'i' to 1, 'j' to 8, 'k' to 5, 'l' to 1, 'm' to 3, 'n' to 1, 'o' to 1,
        'p' to 3, 'r' to 1, 's' to 1, 't' to 1, 'u' to 1, 'v' to 4, 'w' to 4, 'x' to 8, 'y' to 4, 'z' to 10)
    fun value(c: Char) = Values[c] ?: 0
    val bagSize get() = Full.length
    /** Two-letter words everyone knows; every longer word comes from the word list. */
    val Short = setOf("am", "an", "as", "at", "be", "by", "do", "go", "he", "hi", "if", "in", "is", "it", "me", "my", "no", "of", "oh", "ok", "on", "or", "ox", "so", "to", "up", "us", "we")
    fun isWord(w: String) = if (w.length == 2) w in Short else w.length > 2 && WordBank.isWord(w)

    fun row(c: Int) = c / N; fun col(c: Int) = c % N
    fun at(s: LetterTilesState, c: Int): Char? = s.board[c].takeIf { it != ' ' } ?: s.trial.firstOrNull { it.cell == c }?.ch

    private fun draw(rack: String, bag: String): Pair<String, String> { val k = (Rack - rack.length).coerceIn(0, bag.length); return (rack + bag.take(k)) to bag.drop(k) }

    fun new(level: Int, mode: Int, seed: Int, tally: Tally = Tally(), starter: Int = 0): LetterTilesState {
        val r = Random(seed); var bag = Full.toList().shuffled(r).joinToString("")
        val (a, b1) = draw("", bag); bag = b1; val (b, b2) = draw("", bag); bag = b2
        return LetterTilesState(racks = listOf(a, b), bag = bag, turn = starter, level = level, mode = mode, tally = tally, starter = starter, seed = r.nextInt(1, Int.MAX_VALUE))
    }
    fun empty(s: LetterTilesState) = s.board.all { it == ' ' }

    // ---------- Putting tiles down and picking them up: always allowed. ----------

    fun put(s: LetterTilesState, rackIndex: Int, cell: Int): LetterTilesState {
        val rack = s.racks[s.turn]; if (s.over || rackIndex !in rack.indices || cell !in 0 until N * N || s.board[cell] != ' ') return s
        val back = s.trial.firstOrNull { it.cell == cell }
        var r = rack.removeRange(rackIndex, rackIndex + 1); if (back != null) r += back.ch
        return s.copy(racks = s.racks.mapIndexed { i, x -> if (i == s.turn) r else x }, trial = s.trial.filter { it.cell != cell } + TilePlace(cell, rack[rackIndex]))
    }
    fun take(s: LetterTilesState, cell: Int): LetterTilesState {
        val t = s.trial.firstOrNull { it.cell == cell } ?: return s
        return s.copy(racks = s.racks.mapIndexed { i, x -> if (i == s.turn) x + t.ch else x }, trial = s.trial - t)
    }
    fun move(s: LetterTilesState, from: Int, to: Int): LetterTilesState {
        val t = s.trial.firstOrNull { it.cell == from } ?: return s; if (s.board[to] != ' ' || s.trial.any { it.cell == to }) return s
        return s.copy(trial = s.trial.map { if (it === t) it.copy(cell = to) else it })
    }
    fun recall(s: LetterTilesState) = s.copy(racks = s.racks.mapIndexed { i, x -> if (i == s.turn) x + s.trial.joinToString("") { it.ch.toString() } else x }, trial = emptyList())
    fun shuffle(s: LetterTilesState, seed: Int) = s.copy(racks = s.racks.mapIndexed { i, x -> if (i == s.turn) x.toList().shuffled(Random(seed)).joinToString("") else x })

    // ---------- Checking and scoring a move. ----------

    class Word(val text: String, val cells: List<Int>, val score: Int)
    sealed class Check { class No(val why: String) : Check(); class Yes(val words: List<Word>, val score: Int, val cells: List<Int>) : Check() }

    private fun wordThrough(cellAt: (Int) -> Char?, c: Int, across: Boolean): List<Int> {
        val step = if (across) 1 else N; fun ok(x: Int, from: Int) = x in 0 until N * N && (if (across) row(x) == row(from) else true) && cellAt(x) != null
        var a = c; while (ok(a - step, a)) a -= step
        val out = ArrayList<Int>(); var b = a; while (ok(b, a)) { out += b; b += step }
        return out
    }
    private fun scoreWord(cells: List<Int>, cellAt: (Int) -> Char?, fresh: Set<Int>): Int {
        var sum = 0; var times = 1
        for (c in cells) { val v = value(cellAt(c)!!); if (c in fresh) { sum += v * letterTimes(c); times *= wordTimes(c) } else sum += v }
        return sum * times
    }

    /** Checks the tiles in [places] laid on [s]'s board, as a move. */
    fun check(s: LetterTilesState, places: List<TilePlace> = s.trial, words: (String) -> Boolean = ::isWord): Check {
        if (places.isEmpty()) return Check.No("Put some tiles on the board first")
        val cells = places.map { it.cell }; val fresh = cells.toSet()
        val rows = cells.map { row(it) }.toSet(); val cols = cells.map { col(it) }.toSet()
        if (rows.size > 1 && cols.size > 1) return Check.No("Tiles go in one row or one column")
        val map = HashMap<Int, Char>(); for (p in places) map[p.cell] = p.ch
        val cellAt = { c: Int -> s.board[c].takeIf { it != ' ' } ?: map[c] }
        val across = if (places.size > 1) rows.size == 1 else true
        val sorted = cells.sorted(); val step = if (across) 1 else N
        var x = sorted.first(); while (x < sorted.last()) { x += step; if (cellAt(x) == null) return Check.No("The tiles must touch with no gaps") }
        val first = empty(s)
        if (first && Centre !in fresh) return Check.No("The first word must cover the star")
        if (first && places.size < 2) return Check.No("The first word needs two tiles or more")
        val found = ArrayList<List<Int>>()
        val main = wordThrough(cellAt, sorted.first(), across); if (main.size >= 2) found += main
        for (c in cells) { val cross = wordThrough(cellAt, c, !across); if (cross.size >= 2) found += cross }
        if (found.isEmpty()) return Check.No("Make a word of two letters or more")
        if (!first && found.all { w -> w.all { it in fresh } }) return Check.No("Join your word to the tiles on the board")
        val out = ArrayList<Word>()
        for (w in found.distinct()) {
            val t = w.map { cellAt(it)!! }.joinToString("")
            if (!words(t)) return Check.No(if (t.length == 2) "${t.uppercase()} is not one of the two-letter words" else "${t.uppercase()} is not in the word list")
            out += Word(t, w, scoreWord(w, cellAt, fresh))
        }
        val total = out.sumOf { it.score } + if (places.size == Rack) AllTiles else 0
        return Check.Yes(out, total, cells)
    }

    // ---------- Turns. ----------

    private fun next(s: LetterTilesState) = s.copy(turn = 1 - s.turn, trial = emptyList())

    /** Plays the tiles on the board. Returns the same state when the move is not allowed. */
    fun play(s: LetterTilesState): LetterTilesState {
        if (s.over) return s
        val c = check(s) as? Check.Yes ?: return s
        val board = s.board.toCharArray(); for (p in s.trial) board[p.cell] = p.ch
        val (rack, bag) = draw(s.racks[s.turn], s.bag)
        val main = c.words.maxByOrNull { it.text.length }!!
        val t = s.copy(board = board.concatToString(), racks = s.racks.mapIndexed { i, x -> if (i == s.turn) rack else x }, bag = bag,
            scores = s.scores.mapIndexed { i, x -> if (i == s.turn) x + c.score else x }, quiet = 0, last = c.cells, lastWord = main.text, lastBy = s.turn, lastScore = c.score)
        return endCheck(next(t), rackEmptied = rack.isEmpty())
    }
    /** Changes every tile on the rack for new ones from the bag; the turn passes. */
    fun swap(s: LetterTilesState, seed: Int): LetterTilesState {
        val u = recall(s); if (u.over || u.bag.length < Rack) return s
        val r = Random(seed); val mine = u.racks[u.turn]; val bag = (u.bag.drop(mine.length) + mine).toList().shuffled(r).joinToString("")
        val t = u.copy(racks = u.racks.mapIndexed { i, x -> if (i == u.turn) u.bag.take(mine.length) else x }, bag = bag, quiet = u.quiet + 1, lastBy = u.turn, lastWord = "", lastScore = 0, last = emptyList())
        return endCheck(next(t), false)
    }
    // A saved frame can contain just the first tiles of an animated computer move.
    // Replan from the full rack. Both human players must keep their drafts.
    fun resumeTurn(s: LetterTilesState) =
        if (s.mode != FRIENDS && s.turn == 1 && s.trial.isNotEmpty()) recall(s) else s

    fun finishComputerMove(s: LetterTilesState): LetterTilesState {
        val played = play(s)
        return if (played === s) pass(s) else played
    }

    fun canSwap(s: LetterTilesState) = !s.over && s.bag.length >= Rack
    fun pass(s: LetterTilesState): LetterTilesState { val u = recall(s); if (u.over) return s; return endCheck(next(u.copy(quiet = u.quiet + 1, lastBy = u.turn, lastWord = "", lastScore = 0, last = emptyList())), false) }

    private fun endCheck(s: LetterTilesState, rackEmptied: Boolean): LetterTilesState {
        if (!(rackEmptied && s.bag.isEmpty()) && s.quiet < 4) return s
        // Tiles left on a rack count against it; whoever went out gains them.
        val left = s.racks.map { r -> r.sumOf { value(it) } }
        val out = s.racks.indexOfFirst { it.isEmpty() }
        val sc = s.scores.mapIndexed { i, x -> x - left[i] + if (i == out) left[1 - i] else 0 }
        return s.copy(scores = sc, over = true)
    }
    fun winner(s: LetterTilesState) = when { !s.over -> -1; s.scores[0] > s.scores[1] -> 0; s.scores[1] > s.scores[0] -> 1; else -> 2 }
    fun settle(s: LetterTilesState): LetterTilesState {
        if (s.settled || !s.over) return s
        val t = when (winner(s)) { 0 -> s.tally.youWon(); 1 -> s.tally.theyWon(); else -> s.tally.drawn() }
        return s.copy(settled = true, tally = t)
    }

    // ---------- Finding moves, for the computer and for hints. ----------

    class Found(val places: List<TilePlace>, val score: Int, val word: String)

    /** Every move made only of words from [vocab] (and the short words), best first. */
    fun moves(s: LetterTilesState, rack: String, vocab: List<String>, limit: Int = 4000): List<Found> {
        val out = ArrayList<Found>(); val board = s.board; val first = empty(s)
        val rackCount = IntArray(26); for (ch in rack) rackCount[ch - 'a']++
        val all = vocab + Short
        for (across in listOf(true, false)) for (line in 0 until N) {
            val cellOf = { i: Int -> if (across) line * N + i else i * N + line }
            val lineCount = IntArray(26); var any = false
            for (i in 0 until N) { val ch = board[cellOf(i)]; if (ch != ' ') { lineCount[ch - 'a']++; any = true } }
            // A line with no tiles can only be used if a tile next to it (or the centre) can be reached.
            if (!any && !first) { var near = false; for (i in 0 until N) { val c = cellOf(i); for (n in listOf(c - 1, c + 1, c - N, c + N)) if (n in 0 until N * N && (row(n) == row(c) || col(n) == col(c)) && board[n] != ' ') near = true }; if (!near) continue }
            if (first && (if (across) line != row(Centre) else line != col(Centre))) continue
            val fit = all.filter { w -> w.length <= N && run { val need = IntArray(26); for (ch in w) need[ch - 'a']++; (0 until 26).all { need[it] <= rackCount[it] + lineCount[it] } } }
            for (w in fit) for (start in 0..(N - w.length)) {
                if (start > 0 && board[cellOf(start - 1)] != ' ') continue
                if (start + w.length < N && board[cellOf(start + w.length)] != ' ') continue
                val use = IntArray(26); val places = ArrayList<TilePlace>(); var ok = true; var touches = false
                for (k in w.indices) { val c = cellOf(start + k); val b = board[c]
                    if (b == ' ') { val i = w[k] - 'a'; use[i]++; if (use[i] > rackCount[i]) { ok = false; break }; places += TilePlace(c, w[k]) } else if (b != w[k]) { ok = false; break } else touches = true }
                if (!ok || places.isEmpty()) continue
                if (first && places.none { it.cell == Centre }) continue
                if (!first && !touches && places.none { p -> listOf(p.cell - 1, p.cell + 1, p.cell - N, p.cell + N).any { n -> n in 0 until N * N && (row(n) == row(p.cell) || col(n) == col(p.cell)) && board[n] != ' ' } }) continue
                val c = check(s.copy(trial = emptyList()), places) as? Check.Yes ?: continue
                out += Found(places, c.score, w)
                if (out.size >= limit) return out.sortedByDescending { it.score }
            }
        }
        return out.distinctBy { f -> f.places.map { it.cell to it.ch }.toSet() }.sortedByDescending { it.score }
    }

    /** How much of the everyday word list the computer knows, and how well it picks. */
    fun knows(level: Int) = (.35f + level * .04f).coerceAtMost(.95f)
    fun aim(level: Int) = (.25f + level * .05f).coerceAtMost(1f)
    fun vocab(level: Int): List<String> { val k = knows(level); return WordCommon.all().filter { it.length in 3..9 && (it.hashCode() and 0xffff) / 65535f < k } }

    /** The computer's move: a word it knows, picked better as the levels go on. Null means it swaps or passes. */
    fun computerMove(s: LetterTilesState, r: Random, vocab: List<String> = vocab(s.level)): Found? {
        val ms = moves(s, s.racks[s.turn], vocab); if (ms.isEmpty()) return null
        val a = aim(s.level); val k = ((1f - a) * (ms.size - 1) * r.nextFloat()).toInt().coerceIn(0, ms.size - 1)
        return ms[k]
    }
    /** A hint: a good everyday move for the player whose turn it is, laid down as trial tiles. */
    fun hint(s: LetterTilesState): LetterTilesState? {
        val u = recall(s); val ms = moves(u, u.racks[u.turn], WordCommon.all().filter { it.length in 3..9 }); if (ms.isEmpty()) return null
        val pick = ms[minOf(ms.size - 1, ms.size / 5)]
        var t = u; for (p in pick.places) { val i = t.racks[t.turn].indexOf(p.ch); t = put(t, i, p.cell) }
        return t.copy(hints = t.hints + 1)
    }
    /** Lays a found move as trial tiles for whoever's turn it is. */
    fun lay(s: LetterTilesState, f: Found): LetterTilesState { var t = recall(s); for (p in f.places) { val i = t.racks[t.turn].indexOf(p.ch); if (i >= 0) t = put(t, i, p.cell) }; return t }

    fun finalScore(s: LetterTilesState) = (s.scores[0] + (s.scores[0] - s.scores[1]).coerceAtLeast(0) - s.hints * 15).coerceAtLeast(20)
    fun stars(s: LetterTilesState) = when { s.hints == 0 && s.scores[0] >= s.scores[1] + 40 -> 3; s.hints <= 1 -> 2; else -> 1 }
}
