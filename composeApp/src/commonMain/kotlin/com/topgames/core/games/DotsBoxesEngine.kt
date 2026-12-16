package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Dots and Boxes on a grid of 5 by 5 boxes (6 by 6 dots). [moves] are the lines drawn in order: first the 30 lines across
 * (row by row), then the 30 lines down. Completing a box scores it and gives another turn. [youFirst]: the bottom player starts.
 */
@Serializable
data class DotsBoxesState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    val youFirst: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

class DotsBoxesBoard {
    val lines = BooleanArray(DotsBoxes.L); val sides = IntArray(DotsBoxes.B); val owner = IntArray(DotsBoxes.B) { -1 }
    /** 0 is the player at the bottom, 1 the other. */
    var turn = 0
    val score = IntArray(2); var count = 0; private set
    private val hist = IntArray(DotsBoxes.L); private val histTurn = IntArray(DotsBoxes.L); private val histDone = IntArray(DotsBoxes.L)
    fun over() = count == DotsBoxes.L
    /** Draws [l]; returns how many boxes it closed. */
    fun play(l: Int): Int {
        lines[l] = true; hist[count] = l; histTurn[count] = turn; var done = 0
        for (b in DotsBoxes.boxesOf[l]) { sides[b]++; if (sides[b] == 4) { owner[b] = turn; score[turn]++; done++ } }
        histDone[count] = done; count++; if (done == 0) turn = 1 - turn; return done
    }
    fun undo() { count--; val l = hist[count]; lines[l] = false; turn = histTurn[count]; for (b in DotsBoxes.boxesOf[l]) { if (sides[b] == 4) { score[owner[b]]--; owner[b] = -1 }; sides[b]-- } }
    fun free() = (0 until DotsBoxes.L).filter { !lines[it] }
    fun safe(l: Int) = !lines[l] && DotsBoxes.boxesOf[l].all { sides[it] <= 1 }
    fun closes(l: Int) = !lines[l] && DotsBoxes.boxesOf[l].any { sides[it] == 3 }
    fun key(): Long { var k = 0L; for (i in 0 until 60) if (lines[i]) k = k or (1L shl i); return k }
}

object DotsBoxes {
    const val R = 5; const val C = 5
    const val H = (R + 1) * C; const val L = H + R * (C + 1); const val B = R * C
    fun across(r: Int, c: Int) = r * C + c
    fun down(r: Int, c: Int) = H + r * (C + 1) + c
    /** The boxes each line borders (one at the edge, else two). */
    val boxesOf: Array<IntArray> = Array(L) { l -> if (l < H) { val r = l / C; val c = l % C; listOfNotNull(if (r > 0) (r - 1) * C + c else null, if (r < R) r * C + c else null).toIntArray() } else { val k = l - H; val r = k / (C + 1); val c = k % (C + 1); listOfNotNull(if (c > 0) r * C + c - 1 else null, if (c < C) r * C + c else null).toIntArray() } }
    val linesOf: Array<IntArray> = Array(B) { b -> val r = b / C; val c = b % C; intArrayOf(across(r, c), across(r + 1, c), down(r, c), down(r, c + 1)) }

    fun board(s: DotsBoxesState) = DotsBoxesBoard().also { b -> b.turn = if (s.youFirst) 0 else 1; for (m in s.moves) b.play(m) }
    fun movers(s: DotsBoxesState): List<Int> { val b = DotsBoxesBoard(); b.turn = if (s.youFirst) 0 else 1; return s.moves.map { m -> val t = b.turn; b.play(m); t } }

    // ==================== CHAINS ====================

    /** The chains and loops left when every open box has two sides drawn; null if the board is not like that yet. */
    fun parts(b: DotsBoxesBoard): Pair<List<Int>, List<Int>>? {
        val open = (0 until B).filter { b.owner[it] < 0 }; if (open.any { b.sides[it] != 2 }) return null
        val seen = BooleanArray(B); val chains = ArrayList<Int>(); val loops = ArrayList<Int>()
        for (s in open) { if (seen[s]) continue
            // Walk both ways from s along the missing lines.
            val comp = ArrayList<Int>(); val stack = ArrayDeque<Int>().apply { add(s) }; seen[s] = true; var ground = 0
            while (stack.isNotEmpty()) { val x = stack.removeLast(); comp += x
                for (l in linesOf[x]) { if (b.lines[l]) continue; val other = boxesOf[l].firstOrNull { it != x }; if (other == null) ground++ else if (!seen[other]) { seen[other] = true; stack.add(other) } } }
            if (ground == 0) loops += comp.size else chains += comp.size }
        return chains.sorted() to loops.sorted()
    }
    private val memo = HashMap<String, Int>()
    /** The best the player who must open a part can do, in boxes won minus boxes lost from here, against perfect play. */
    fun value(chains: List<Int>, loops: List<Int>): Int {
        if (chains.isEmpty() && loops.isEmpty()) return 0
        val key = chains.joinToString(",") + "|" + loops.joinToString(",")
        memo[key]?.let { return it }
        var best = Int.MIN_VALUE
        for (i in chains.indices.distinctBy { chains[it] }) { val n = chains[i]; val rest = chains.toMutableList().also { it.removeAt(i) }; val f = value(rest, loops)
            val all = -(n + f); val keep = if (n >= 3) -(n - 2) + 2 + f else Int.MAX_VALUE; best = maxOf(best, minOf(all, keep)) }
        for (i in loops.indices.distinctBy { loops[it] }) { val n = loops[i]; val rest = loops.toMutableList().also { it.removeAt(i) }; val f = value(chains, rest)
            val all = -(n + f); val keep = -(n - 4) + 4 + f; best = maxOf(best, minOf(all, keep)) }
        if (memo.size > 50_000) memo.clear(); memo[key] = best; return best
    }

    // ==================== THE COMPUTER ====================

    /** How many boxes the other side would take at once if [l] were drawn now (taking greedily). */
    private fun gives(b: DotsBoxesBoard, l: Int): Int { b.play(l); var n = 0; var go = true; while (go) { go = false; for (x in 0 until L) if (b.closes(x)) { n += b.play(x); go = true; break } }; val back = n; undoTo(b, l); return back }
    private fun undoTo(b: DotsBoxesBoard, l: Int) { while (true) { b.undo(); if (!b.lines[l]) break } }

    /** The score of the endgame for the player to move, when no safe line is left: boxes already won count too. */
    private fun endValue(b: DotsBoxesBoard): Int {
        val me = b.turn; val base = b.score[me] - b.score[1 - me]
        val p = parts(b) ?: return base
        return base + value(p.first, p.second)
    }
    private class Mind(val clock: SearchClock) { var out = false; val memo = HashMap<Long, Int>(); var nodes = 0
        /** Only safe lines are tried; when none is left the chains decide. */
        fun look(b: DotsBoxesBoard): Int {
            if (nodes++ and 255 == 0 && clock.late()) out = true
            if (out) return 0
            val safe = (0 until L).filter { b.safe(it) }; if (safe.isEmpty()) return endValue(b)
            val k = b.key(); memo[k]?.let { return it }
            var best = Int.MIN_VALUE
            for (l in safe) { b.play(l); val v = -look(b); b.undo(); if (out) return 0; if (v > best) best = v }
            memo[k] = best; return best
        }
    }

    class Plan(val careless: Float, val take: Float, val safe: Float, val least: Boolean, val chains: Boolean, val search: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .70f, 3 to .45f, 6 to .2f, 9 to .05f, 11 to 0f),
        take = rise(level, 1 to .55f, 3 to .85f, 5 to 1f),
        safe = rise(level, 1 to .2f, 3 to .6f, 6 to .9f, 8 to 1f),
        least = level >= 6, chains = level >= 11,
        search = when { level < 15 -> 0; level < 20 -> 4; level < 25 -> 6; level < 30 -> 8; else -> 14 },
        ms = rise(level, 15 to 400f, 32 to 2000f).toInt()
    )

    /** The computer's line. A beginner draws anywhere; then it takes boxes and stops giving them away; higher up it gives away the shortest chains, keeps control by leaving the last two boxes of a chain, and in the end looks ahead to win the long chains. */
    fun think(s: DotsBoxesState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s); val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val free = b.free(); if (free.size <= 1) return free.firstOrNull() ?: 0
        if (rng.nextFloat() < p.careless) return free[rng.nextInt(free.size)]
        val takes = free.filter { b.closes(it) }
        if (takes.isNotEmpty() && rng.nextFloat() < p.take) {
            if (p.chains) doubleDeal(b, takes)?.let { return it }
            return takes[rng.nextInt(takes.size)]
        }
        val safe = free.filter { b.safe(it) }
        if (safe.isNotEmpty() && rng.nextFloat() < p.safe) {
            if (p.search > 0 && safe.size <= p.search) {
                val mind = Mind(SearchClock(p.ms, stop)); var best = safe[0]; var bv = Int.MIN_VALUE
                var done = 0
                for (l in safe.shuffled(rng)) { b.play(l); val v = -mind.look(b); b.undo(); if (mind.out) break; done++; if (v > bv) { bv = v; best = l } }
                // Out of time: the best of the lines looked at fully is still better than a guess.
                if (done > 0) return best
            }
            return safe[rng.nextInt(safe.size)]
        }
        if (!p.least) return (if (safe.isNotEmpty()) safe else free).let { it[rng.nextInt(it.size)] }
        // Every line now gives boxes away: give the fewest, opening a short chain in its middle so it cannot be handed back.
        val pool = free.filter { !b.closes(it) }.ifEmpty { free }
        if (p.chains) { parts(b)?.let { return openPart(b, pool, rng) } }
        val cost = pool.associateWith { gives(b, it) }; val low = cost.values.min()
        return cost.filter { it.value == low }.keys.toList().let { it[rng.nextInt(it.size)] }
    }
    /** When taking boxes: take them all, or take all but the last two and hand those over, whichever the chains say is better. */
    private fun doubleDeal(b: DotsBoxesBoard, takes: List<Int>): Int? {
        val me = b.turn; var k = 0; val copy = DotsBoxesBoard().also { c -> c.turn = b.turn; for (l in 0 until L) if (b.lines[l]) c.play(l); c.turn = me }
        // How many are there to take in a row?
        val seq = ArrayList<Int>(); var go = true; while (go) { go = false; for (x in 0 until L) if (copy.closes(x)) { seq += x; k += copy.play(x); go = true; break } }
        val rest = parts(copy) ?: return null
        if (rest.first.isEmpty() && rest.second.isEmpty()) return null
        val f = value(rest.first, rest.second)
        val all = k + f; val keep = (k - 2) - (2 + f)
        if (keep <= all || k < 2) return null
        // Keep control: take while more than two are left, then hand over the last two.
        if (k > 2) return takes.first()
        for (a in 0 until B) { if (b.owner[a] >= 0 || b.sides[a] != 3) continue
            val shared = linesOf[a].first { !b.lines[it] }; val other = boxesOf[shared].firstOrNull { it != a } ?: continue
            if (b.sides[other] != 2) continue
            linesOf[other].firstOrNull { !b.lines[it] && it != shared }?.let { return it } }
        return null
    }
    /** Opens the part that the chain sums say is best; a chain of two is opened in its middle. */
    private fun openPart(b: DotsBoxesBoard, pool: List<Int>, rng: Random): Int {
        var best = pool[0]; var bv = Int.MIN_VALUE
        for (l in pool.shuffled(rng)) {
            val g = gives(b, l)
            // After l, the other side takes g boxes or keeps control; score it with the chain sums of what is left.
            b.play(l); var n = 0; var go = true; val taken = ArrayList<Int>()
            while (go) { go = false; for (x in 0 until L) if (b.closes(x)) { n += b.play(x); taken += x; go = true; break } }
            val rest = parts(b); val f = if (rest == null) 0 else value(rest.first, rest.second)
            val canKeep = g >= 2 && !middleOfTwo(b, l, g); val restEmpty = rest == null || (rest.first.isEmpty() && rest.second.isEmpty())
            val v = -maxOf(g + f, if (canKeep && !restEmpty) (g - 2) - 2 - f else Int.MIN_VALUE)
            repeat(taken.size + 1) { b.undo() }
            if (v > bv) { bv = v; best = l }
        }
        return best
    }
    /** True when [l] split a chain of two in its middle, so the boxes cannot be handed back. */
    private fun middleOfTwo(b: DotsBoxesBoard, l: Int, g: Int) = g == 2 && boxesOf[l].size == 2
    fun hint(s: DotsBoxesState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 30, stop)

    fun play(s: DotsBoxesState, l: Int) = s.copy(moves = s.moves + l)
    fun undo(s: DotsBoxesState): DotsBoxesState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val who = movers(s); var i = who.lastIndexOf(0); if (i < 0) return s
        while (i > 0 && who[i - 1] == 0) i--; return s.copy(moves = s.moves.take(i), helps = s.helps + 1)
    }
    fun canUndo(s: DotsBoxesState) = if (s.friend) s.moves.isNotEmpty() else movers(s).contains(0)
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = DotsBoxesState(level, youFirst = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: DotsBoxesState, youWon: Boolean?, seed: Int) = DotsBoxesState(s.level, youFirst = if (s.friend) true else !s.youFirst, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: DotsBoxesState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: DotsBoxesState, level: Int = s.level): Int { val b = board(s); return 120 + level * 40 + (b.score[0] - b.score[1]).coerceAtLeast(0) * 8 - s.helps.coerceAtMost(8) * 15 }
}
