package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A game of Go on a 9 by 9 or 13 by 13 board, kept as the points played (row * size + column, [Go.PASS] for a pass).
 * Black moves first unless black was given handicap stones. Two passes in a row end play; then dead stones are marked and the area is counted.
 */
@Serializable
data class GoState(
    val level: Int,
    val size: Int = 9,
    val handicap: Int = 0,
    val moves: List<Int> = emptyList(),
    /** The colour of the player at the bottom: 1 black, 2 white. */
    val you: Int = 1,
    val komi: Float = 6.5f,
    /** After two passes: stones taken as dead, and whether the count was agreed. */
    val marking: Boolean = false,
    val dead: List<Int> = emptyList(),
    val done: Boolean = false,
    /** The colour that gave up, or 0. */
    val resigned: Int = 0,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** A position. Fast enough for many thousands of quick games a second: a flat array, neighbour lists and a stamp for flood fills. */
class GoBoard(val n: Int) {
    val size = n * n
    val cells = IntArray(size)
    var turn = 1; var ko = -1; var passes = 0; var count = 0
    val caught = IntArray(3)
    val near: Array<IntArray> = Array(size) { p -> val x = p % n; val y = p / n; buildList { if (x > 0) add(p - 1); if (x < n - 1) add(p + 1); if (y > 0) add(p - n); if (y < n - 1) add(p + n) }.toIntArray() }
    val diag: Array<IntArray> = Array(size) { p -> val x = p % n; val y = p / n; buildList { for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) { val xx = x + dx; val yy = y + dy; if (xx in 0 until n && yy in 0 until n) add(yy * n + xx) } }.toIntArray() }
    private val mark = IntArray(size); private var stamp = 0; private val stack = IntArray(size); private val group = IntArray(size)
    var lastGroupSize = 0; private set

    fun copy(): GoBoard { val b = GoBoard(n); cells.copyInto(b.cells); b.turn = turn; b.ko = ko; b.passes = passes; b.count = count; caught.copyInto(b.caught); return b }
    fun copyInto(b: GoBoard) { cells.copyInto(b.cells); b.turn = turn; b.ko = ko; b.passes = passes; b.count = count; caught.copyInto(b.caught) }

    /** Liberties of the group at [p], counting no further than [most]. Fills [group] with its stones (see lastGroupSize). */
    fun liberties(p: Int, most: Int = 999): Int {
        val who = cells[p]; stamp++; var top = 0; var libs = 0; var gs = 0; stack[top++] = p; mark[p] = stamp
        while (top > 0) { val q = stack[--top]; group[gs++] = q
            for (r in near[q]) { if (mark[r] == stamp) continue; mark[r] = stamp; val c = cells[r]; if (c == 0) { libs++; if (libs >= most) { lastGroupSize = gs; return libs } } else if (c == who) stack[top++] = r } }
        lastGroupSize = gs; return libs
    }
    /** The single liberty of a group already known to have one. */
    fun lastLiberty(p: Int): Int {
        val who = cells[p]; stamp++; var top = 0; stack[top++] = p; mark[p] = stamp
        while (top > 0) { val q = stack[--top]; for (r in near[q]) { if (mark[r] == stamp) continue; mark[r] = stamp; val c = cells[r]; if (c == 0) return r; if (c == who) stack[top++] = r } }
        return -1
    }
    fun stonesOf(p: Int): List<Int> { liberties(p); return (0 until lastGroupSize).map { group[it] } }
    private fun remove(p: Int): Int { liberties(p); val k = lastGroupSize; for (i in 0 until k) cells[group[i]] = 0; return k }

    /** A point surrounded by one colour that a quick game should never fill: an eye of [who]. */
    fun eye(p: Int, who: Int): Boolean {
        if (cells[p] != 0) return false
        for (q in near[p]) if (cells[q] != who) return false
        var bad = 0; for (q in diag[p]) if (cells[q] == 3 - who) bad++
        return if (diag[p].size < 4) bad == 0 else bad < 2
    }

    fun legal(p: Int): Boolean {
        if (p == Go.PASS) return true
        if (cells[p] != 0 || p == ko) return false
        val me = turn; val you = 3 - me
        for (q in near[p]) { val c = cells[q]; if (c == 0) return true }
        // No empty neighbour: legal only if it takes something, or joins a group that keeps a liberty.
        cells[p] = me
        var ok = false
        for (q in near[p]) { val c = cells[q]; if (c == you && liberties(q, 1) == 0) { ok = true; break }; if (c == me && liberties(q, 1) > 0) { ok = true; break } }
        cells[p] = 0
        return ok
    }

    /** Plays [p] for the side to move; false (and nothing changes) if it is not allowed. */
    fun play(p: Int): Boolean {
        if (p == Go.PASS) { turn = 3 - turn; ko = -1; passes++; count++; return true }
        if (!legal(p)) return false
        val me = turn; val you = 3 - me; cells[p] = me
        var took = 0; var takenAt = -1
        for (q in near[p]) if (cells[q] == you && liberties(q, 1) == 0) { val k = remove(q); took += k; takenAt = q }
        caught[me] += took
        ko = if (took == 1 && liberties(p) == 1 && lastGroupSize == 1) takenAt else -1
        turn = you; passes = 0; count++
        return true
    }

    /** Points owned at the end of a quick game: stones and the empty points next to only one colour. Black minus white. */
    fun area(): Int {
        var s = 0
        for (p in 0 until size) { val c = cells[p]; if (c == 1) s++ else if (c == 2) s-- else { var b = false; var w = false; for (q in near[p]) { if (cells[q] == 1) b = true else if (cells[q] == 2) w = true }; if (b && !w) s++ else if (w && !b) s-- } }
        return s
    }
}

object Go {
    const val PASS = -1

    fun stars(n: Int): List<Int> = if (n == 9) listOf(2 to 2, 6 to 2, 2 to 6, 6 to 6, 4 to 4).map { it.second * 9 + it.first } else listOf(3 to 3, 9 to 3, 3 to 9, 9 to 9, 6 to 6, 3 to 6, 9 to 6, 6 to 3, 6 to 9).map { it.second * 13 + it.first }
    /** Where handicap stones go: upper right and lower left first, then the other corners, then the middle. */
    fun handicapPoints(n: Int, k: Int): List<Int> {
        val c = if (n == 9) 2 else 3; val f = n - 1 - c; val m = n / 2
        val order = listOf(c * n + f, f * n + c, f * n + f, c * n + c, m * n + m)
        return order.take(k.coerceIn(0, 5)).let { if (k < 2) emptyList() else it }
    }

    fun board(s: GoState): GoBoard {
        val b = GoBoard(s.size); val hc = handicapPoints(s.size, s.handicap); for (p in hc) b.cells[p] = 1
        if (hc.isNotEmpty()) b.turn = 2
        for (m in s.moves) b.play(m)
        return b
    }
    fun toMove(s: GoState) = board(s).turn
    fun play(s: GoState, p: Int): GoState {
        val b = board(s); if (!b.legal(p)) return s
        val after = s.copy(moves = s.moves + p)
        val ends = p == PASS && s.moves.lastOrNull() == PASS
        return if (ends) after.copy(marking = true, dead = guessDead(after)) else after
    }
    fun canPlay(s: GoState, p: Int) = !s.marking && !s.done && s.resigned == 0 && board(s).legal(p)

    /** The player at the bottom moves when it is their colour (or always, for two people). */
    fun mine(s: GoState) = s.friend || toMove(s) == s.you
    fun canUndo(s: GoState) = !s.done && s.resigned == 0 && (if (s.friend) s.moves.isNotEmpty() else lastOwn(s) >= 0)
    fun undo(s: GoState): GoState {
        val base = s.copy(marking = false, dead = emptyList())
        if (s.friend) return base.copy(moves = s.moves.dropLast(1))
        val n = lastOwn(s); return if (n < 0) s else base.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    private fun lastOwn(s: GoState): Int { val first = if (s.handicap >= 2) 2 else 1; var last = -1; s.moves.indices.forEach { i -> val who = if (i % 2 == 0) first else 3 - first; if (who == s.you) last = i }; return last }

    // ==================== COUNTING ====================

    /** How often each point ended up black (1) or white (-1) in quick games from here; near 0 means unsettled. */
    fun ownership(s: GoState, games: Int = 160, seed: Int = 7): FloatArray {
        val b = board(s); val own = FloatArray(b.size); val rng = Random(seed); val work = GoBoard(s.size)
        repeat(games) { b.copyInto(work); GoPlayout.run(work, rng, true); for (p in 0 until b.size) { val c = work.cells[p]; own[p] += when { c == 1 -> 1f; c == 2 -> -1f; else -> { var bl = false; var wh = false; for (q in work.near[p]) { if (work.cells[q] == 1) bl = true else if (work.cells[q] == 2) wh = true }; if (bl && !wh) 1f else if (wh && !bl) -1f else 0f } } } }
        for (p in own.indices) own[p] /= games
        return own
    }
    /** Groups that quick games say would be taken. */
    fun guessDead(s: GoState): List<Int> {
        val b = board(s); val own = ownership(s, 240, s.seed); val dead = HashSet<Int>()
        for (p in 0 until b.size) { val c = b.cells[p]; if (c == 0 || p in dead) continue; val g = b.stonesOf(p); val avg = g.sumOf { own[it].toDouble() } / g.size; val lean = if (c == 1) avg else -avg
            if (lean < -.35 || ((g.size <= 6 || lean < .15) && sealed(b, g, c))) dead += g }
        return dead.sorted()
    }
    /**
     * A group shut inside the other side's area: everything it can reach through empty points and its own stones holds
     * few of its own stones, and it has fewer than two eyes. Random quick games sometimes let such a group live; this does not.
     */
    private fun sealed(b: GoBoard, g: List<Int>, c: Int): Boolean {
        val seen = BooleanArray(b.size); val st = ArrayDeque(g); for (p in g) seen[p] = true; var room = 0; var mine = 0
        while (st.isNotEmpty()) { val q = st.removeLast(); room++; if (b.cells[q] == c) mine++; for (r in b.near[q]) if (!seen[r] && b.cells[r] != 3 - c) { seen[r] = true; st.add(r) } }
        val eyes = (0 until b.size).count { b.cells[it] == 0 && seen[it] && b.eye(it, c) }
        return eyes < 2 && room <= b.size / 3 && mine * 4 < room
    }
    /** Marks a whole group dead or alive again. */
    fun toggleDead(s: GoState, p: Int): GoState { val b = board(s); if (b.cells[p] == 0) return s; val g = b.stonesOf(p); return s.copy(dead = if (p in s.dead) s.dead - g.toSet() else (s.dead + g).distinct().sorted()) }

    class Count(val black: Float, val white: Float, val owner: IntArray) { val winner get() = if (black > white) 1 else 2; val margin get() = kotlin.math.abs(black - white) }
    /** Area count: living stones and empty regions that touch one colour only (dead stones count for the other side). */
    fun count(s: GoState): Count {
        val b = board(s); val c = b.cells.copyOf(); for (p in s.dead) c[p] = 0
        val owner = IntArray(b.size); var bl = 0f; var wh = s.komi; val seen = BooleanArray(b.size)
        for (p in 0 until b.size) {
            if (c[p] != 0) { owner[p] = c[p]; if (c[p] == 1) bl++ else wh++; continue }
            if (seen[p]) continue
            val region = ArrayList<Int>(); var touchB = false; var touchW = false; val st = ArrayDeque<Int>().apply { add(p) }; seen[p] = true
            while (st.isNotEmpty()) { val q = st.removeLast(); region += q; for (r in b.near[q]) { if (c[r] == 0) { if (!seen[r]) { seen[r] = true; st.add(r) } } else if (c[r] == 1) touchB = true else touchW = true } }
            val who = if (touchB && !touchW) 1 else if (touchW && !touchB) 2 else 0
            for (q in region) owner[q] = who; if (who == 1) bl += region.size else if (who == 2) wh += region.size
        }
        return Count(bl, wh, owner)
    }
    fun finish(s: GoState) = s.copy(done = true)
    fun resign(s: GoState, who: Int) = s.copy(resigned = who, done = true)
    /** Who won a finished game: 1 black, 2 white. */
    fun winner(s: GoState) = if (s.resigned != 0) 3 - s.resigned else count(s).winner

    fun new(level: Int, seed: Int, size: Int = 9, handicap: Int = 0, endless: Boolean = false, friend: Boolean = false, you: Int = 1, strength: Int = level) =
        GoState(level, size, handicap, you = you, komi = if (handicap >= 2) .5f else 6.5f, seed = seed, endless = endless, friend = friend, strength = strength)
    fun next(s: GoState, youWon: Boolean?, seed: Int) = new(s.level, seed, s.size, s.handicap, s.endless, s.friend, if (s.friend) 1 else s.you, when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength }).copy(tally = s.tally)
    fun stars(s: GoState) = (when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 } - (if (s.handicap >= 2) 1 else 0)).coerceAtLeast(1)
    fun score(s: GoState, level: Int = s.level): Int { val c = count(s); val m = if (s.resigned != 0) 20f else c.margin; return 150 + level * 40 + (m * 4).toInt().coerceAtMost(200) - s.helps.coerceAtMost(8) * 15 - s.handicap * 25 }

    // ==================== THE COMPUTER ====================

    class Plan(val playouts: Int, val ms: Int, val wander: Float, val greedy: Boolean)
    fun plan(level: Int, n: Int) = Plan(
        playouts = when { level <= 1 -> 0; level <= 2 -> 120; level <= 3 -> 300; level <= 5 -> 700; level <= 7 -> 1500; level <= 10 -> 5000; level <= 14 -> 10000; level <= 20 -> 20000; else -> 30000 } / (if (n > 9) 2 else 1),
        ms = rise(level, 1 to 200f, 6 to 700f, 12 to 1400f, 20 to 2600f).toInt() * (if (n > 9) 2 else 1),
        wander = rise(level, 1 to .55f, 3 to .30f, 6 to .12f, 9 to .04f, 12 to 0f),
        greedy = level <= 1
    )

    /** The computer's move: a point, [PASS], or -2 to give up. A beginner plays loosely; higher up it reads thousands of quick games. */
    fun think(s: GoState, strength: Int = s.strength, stop: () -> Boolean = { false }, allowResign: Boolean = true): Int {
        val b = board(s); val me = b.turn; val p = plan(strength, s.size); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        val clock = SearchClock(p.ms, stop)
        // The other side passed: pass too if that wins, so a finished game ends.
        val settledEnough = s.moves.size >= s.size * s.size / 3
        if (s.moves.lastOrNull() == PASS && settledEnough) { val own = ownership(s, 120, s.seed + s.moves.size); val est = own.sum() - s.komi; if ((me == 1 && est > 0) || (me == 2 && est < 0) || strength <= 5) return PASS }
        if (p.greedy || p.playouts == 0) return GoPlayout.pick(b, rng, true).let { if (it < 0) PASS else it }
        val tree = GoTree(b, rng, clock); val (best, rate) = tree.search(p.playouts, s.komi)
        if (best < 0) return PASS
        if (allowResign && rate < .04f && s.moves.size > s.size * s.size / 2 && strength >= 4) return -2
        // Nothing left worth playing: every empty point is settled.
        if (settledEnough && s.moves.size > s.size * s.size * 2 / 3) { val own = ownership(s, 100, s.seed); if ((0 until b.size).all { b.cells[it] != 0 || kotlin.math.abs(own[it]) > .9f } && rate > .5f) return PASS }
        if (p.wander > 0f && rng.nextFloat() < p.wander) { val alt = tree.top(5).filter { it != best }; if (alt.isNotEmpty()) return alt.random(rng) }
        return best
    }
    fun hint(s: GoState, stop: () -> Boolean = { false }) = think(s.copy(seed = 1), 16, stop, allowResign = false).let { if (it == -2) PASS else it }
}

/** Quick random games: never fill your own eye, take a group in atari next to the last move, save your own. */
internal object GoPlayout {
    fun pick(b: GoBoard, rng: Random, smart: Boolean): Int {
        val me = b.turn; val n = b.size
        if (smart && b.count > 0) for (p in 0 until n) if (b.cells[p] == 3 - me && b.liberties(p, 2) == 1) { val l = b.lastLiberty(p); if (l >= 0 && b.legal(l) && rng.nextFloat() < .8f) return l }; val start = rng.nextInt(n)
        for (i in 0 until n) { val p = (start + i * 7) % n; if (b.cells[p] == 0 && !b.eye(p, me) && b.legal(p)) return p }
        for (p in 0 until n) if (b.cells[p] == 0 && !b.eye(p, me) && b.legal(p)) return p
        return -1
    }
    /** Captures or saves near [around], if any. */
    fun tactic(b: GoBoard, around: Int, rng: Random): Int {
        if (around < 0) return -1
        val me = b.turn; val you = 3 - me
        for (q in b.near[around]) { val c = b.cells[q]; if (c == you && b.liberties(q, 2) == 1) { val l = b.lastLiberty(q); if (l >= 0 && b.legal(l)) return l } }
        for (q in b.near[around]) { val c = b.cells[q]; if (c == me && b.liberties(q, 2) == 1) { val l = b.lastLiberty(q); if (l >= 0 && b.legal(l)) { b.cells[l] = me; val libs = b.liberties(l, 3); b.cells[l] = 0; if (libs >= 2) return l } } }
        return -1
    }
    /** Plays to the end; records who first played each point in [first] (1 black, 2 white) for the all-moves-as-first counts. */
    fun run(b: GoBoard, rng: Random, smart: Boolean, first: IntArray? = null, lastIn: Int = -1): Int {
        var last = lastIn; val limit = b.size * 3; var moves = 0; val n = b.size
        val empties = IntArray(n); var ne = 0
        while (b.passes < 2 && moves < limit) {
            var m = -1
            if (smart && rng.nextFloat() < .85f) m = tactic(b, last, rng)
            if (m < 0) {
                ne = 0; for (p in 0 until n) if (b.cells[p] == 0) empties[ne++] = p
                while (ne > 0) { val i = rng.nextInt(ne); val p = empties[i]; if (!b.eye(p, b.turn) && b.legal(p)) { m = p; break }; empties[i] = empties[--ne] }
            }
            if (m >= 0 && first != null && first[m] == 0) first[m] = b.turn
            b.play(if (m < 0) Go.PASS else m); last = m; moves++
        }
        return b.area()
    }
}

/** A search tree over quick games with all-moves-as-first counts (UCT with RAVE). */
internal class GoTree(private val root: GoBoard, private val rng: Random, private val clock: SearchClock) {
    private class Node(val move: Int, val parent: Node?) {
        var kids: Array<Node>? = null; var n = 0; var w = 0f; var an = 0; var aw = 0f
        fun rate() = if (n == 0) .5f else w / n
    }
    private val top = Node(-1, null); private val work = GoBoard(root.n)
    private var komiNow = 6.5f

    private fun expand(node: Node, b: GoBoard) {
        val me = b.turn; val list = ArrayList<Node>()
        for (p in 0 until b.size) if (b.cells[p] == 0 && !b.eye(p, me) && b.legal(p)) {
            val k = Node(p, node)
            // A little prior knowledge: the first line is rarely good early, taking stones in atari often is.
            val x = p % b.n; val y = p / b.n; val edge = minOf(x, y, b.n - 1 - x, b.n - 1 - y)
            var prior = .5f; if (edge == 0 && b.count < b.size / 2) prior = .30f else if (edge == 1 && b.count < 6) prior = .42f else if (edge >= 2) prior = .55f
            var takes = false; for (q in b.near[p]) if (b.cells[q] == 3 - me && b.liberties(q, 2) == 1) takes = true
            if (takes) prior = .80f
            k.n = 8; k.w = prior * 8; list += k
        }
        node.kids = list.toTypedArray()
    }

    private fun choose(node: Node): Node {
        val kids = node.kids!!; var best = kids[0]; var bv = -1f; val logN = ln(node.n.toFloat() + 1f)
        for (k in kids) {
            val beta = if (k.an == 0) 0f else k.an / (k.n + k.an + k.n * k.an / 2000f + 1f)
            val v = (1 - beta) * k.rate() + beta * (if (k.an == 0) .5f else k.aw / k.an) + .25f * sqrt(logN / (k.n + 1))
            if (v > bv) { bv = v; best = k }
        }
        return best
    }

    /** Runs up to [games] quick games; gives the most visited move and how often it won. */
    fun search(games: Int, komi: Float = komiNow): Pair<Int, Float> {
        komiNow = komi
        val first = IntArray(root.size)
        var done = 0
        while (done < games) {
            if (done and 31 == 0 && clock.late() && done > 60) break
            root.copyInto(work); var node = top; val path = ArrayList<Node>(); path += node
            while (true) {
                if (node.kids == null) { if (node.n >= 1 || node === top) expand(node, work); break }
                if (node.kids!!.isEmpty()) break
                node = choose(node); work.play(node.move); path += node
            }
            if (node.kids != null && node.kids!!.isNotEmpty()) { node = choose(node); work.play(node.move); path += node }
            first.fill(0)
            val last = path.last().move
            val area = GoPlayout.run(work, rng, true, first, last)
            val blackWins = area - komiNow > 0
            // Walk back: each node is scored for the side that played its move.
            for (i in path.indices.reversed()) {
                val nd = path[i]; nd.n++
                val mover = moverAt(i)
                if ((mover == 1) == blackWins) nd.w += 1f
                // All moves as first: brothers of the next step that the side to move here played first in the quick game.
                val kids = nd.kids ?: continue; val toMove = 3 - mover
                for (k in kids) if (first[k.move] == toMove || isOnPath(path, i, k.move, toMove)) { k.an++; if ((toMove == 1) == blackWins) k.aw += 1f }
            }
            done++
        }
        val kids = top.kids ?: return -1 to .5f
        if (kids.isEmpty()) return -1 to .5f
        val best = kids.maxBy { it.n }
        return best.move to best.rate()
    }
    private fun moverAt(depth: Int): Int = if (depth % 2 == 0) 3 - root.turn else root.turn
    private fun isOnPath(path: List<Node>, from: Int, move: Int, who: Int): Boolean { var j = from + 1; while (j < path.size) { if (path[j].move == move && moverAt(j) == who) return true; j += 2 }; return false }
    fun top(k: Int): List<Int> = top.kids?.sortedByDescending { it.n }?.take(k)?.map { it.move } ?: emptyList()
}
