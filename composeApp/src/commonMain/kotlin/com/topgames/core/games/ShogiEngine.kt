package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Shogi, Japanese chess, on 9 x 9 squares. Square = row * 9 + column, row 0 at the top. The first player (sente) sits at the bottom and moves up.
 * A piece is kind + 16 * side: kinds 1 pawn, 2 lance, 3 knight, 4 silver, 5 gold, 6 bishop, 7 rook, 8 king; promoted 9 pawn, 10 lance, 11 knight, 12 silver, 14 bishop (horse), 15 rook (dragon).
 * A move is from + to * 128 + promote * 16384; a drop has from = 81 + kind.
 */
@Serializable
data class ShogiState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** Whether the player at the bottom moves first against the computer. */
    val first: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

enum class ShogiEnd { MATE, REPETITION, LONG }

class ShogiBoard {
    val sq = IntArray(81)
    /** Pieces in hand: side * 8 + kind, kinds 1..7. */
    val hand = IntArray(16)
    var side = 0
    val king = IntArray(2)
    var key = 0L
    private val undoCap = IntArray(1024); private val undoKey = LongArray(1024); private var depth = 0

    init {
        val back = intArrayOf(2, 3, 4, 5, 8, 5, 4, 3, 2)
        for (c in 0..8) { sq[c] = back[c] + 16; sq[72 + c] = back[c]; sq[18 + c] = 1 + 16; sq[54 + c] = 1 }
        sq[10] = 7 + 16; sq[16] = 6 + 16; sq[64] = 6; sq[70] = 7
        king[0] = 76; king[1] = 4; key = fullKey()
    }

    fun copy(): ShogiBoard { val b = ShogiBoard(); sq.copyInto(b.sq); hand.copyInto(b.hand); b.side = side; king.copyInto(b.king); b.key = key; return b }

    fun fullKey(): Long { var k = if (side == 1) sideKey else 0L; for (s in 0..80) if (sq[s] != 0) k = k xor zob[sq[s] * 81 + s]; for (i in 0..15) k = k xor handKey[i * 20 + hand[i].coerceAtMost(19)]; return k }

    private fun setHand(i: Int, n: Int) { key = key xor handKey[i * 20 + hand[i].coerceAtMost(19)] xor handKey[i * 20 + n.coerceAtMost(19)]; hand[i] = n }

    fun make(m: Int) {
        val f = m and 127; val t = (m shr 7) and 127; val pro = m shr 14 != 0; val me = side
        undoKey[depth] = key
        if (f >= 81) { val k = f - 81; setHand(me * 8 + k, hand[me * 8 + k] - 1); val p = k + me * 16; sq[t] = p; key = key xor zob[p * 81 + t]; undoCap[depth] = 0 }
        else {
            val p = sq[f]; val cap = sq[t]; undoCap[depth] = cap
            if (cap != 0) { key = key xor zob[cap * 81 + t]; val b = base(cap and 15); setHand(me * 8 + b, hand[me * 8 + b] + 1) }
            val np = if (pro) p + 8 else p; sq[f] = 0; key = key xor zob[p * 81 + f]; sq[t] = np; key = key xor zob[np * 81 + t]
            if (p and 15 == 8) king[me] = t
        }
        depth++; side = side xor 1; key = key xor sideKey
    }

    fun unmake(m: Int) {
        depth--; side = side xor 1; val f = m and 127; val t = (m shr 7) and 127; val pro = m shr 14 != 0; val me = side
        if (f >= 81) { val k = f - 81; hand[me * 8 + k]++; sq[t] = 0 }
        else {
            val np = sq[t]; val p = if (pro) np - 8 else np; val cap = undoCap[depth]; sq[f] = p; sq[t] = cap
            if (cap != 0) hand[me * 8 + base(cap and 15)]--
            if (p and 15 == 8) king[me] = f
        }
        key = undoKey[depth]
    }

    /** Whether [s] is attacked by [by]. */
    fun attacked(s: Int, by: Int): Boolean {
        val r = s / 9; val c = s % 9
        for (i in 0..7) {
            val dc = dirC[i]; val dr = dirR[i]; var rr = r + dr; var cc = c + dc; var n = 1
            while (rr in 0..8 && cc in 0..8) {
                val p = sq[rr * 9 + cc]
                if (p != 0) {
                    if (p shr 4 == by) { val k = p and 15; val j = if (by == 0) opp[i] else flipOpp[i]; if ((n == 1 && stepAt[k * 8 + j]) || slideAt[k * 8 + j]) return true }
                    break
                }
                rr += dr; cc += dc; n++
            }
        }
        val kr = if (by == 0) r + 2 else r - 2
        if (kr in 0..8) for (dc in intArrayOf(-1, 1)) { val kc = c + dc; if (kc in 0..8 && sq[kr * 9 + kc] == 3 + by * 16) return true }
        return false
    }
    fun inCheck() = attacked(king[side], side xor 1)

    /** Every move by the side to move that obeys how pieces go, before asking whether the king is left in check. */
    fun pseudo(out: IntArray, capturesOnly: Boolean = false): Int {
        var n = 0; val me = side
        for (f in 0..80) {
            val p = sq[f]; if (p == 0 || p shr 4 != me) continue; val k = p and 15
            for (t in steps[me][k][f]) { val q = sq[t]; if (q != 0 && q shr 4 == me) continue; if (capturesOnly && q == 0) continue; n = add(out, n, f, t, k, me) }
            for (ray in rays[me][k][f]) for (t in ray) { val q = sq[t]; if (q != 0 && q shr 4 == me) break; if (!capturesOnly || q != 0) n = add(out, n, f, t, k, me); if (q != 0) break }
        }
        if (capturesOnly) return n
        var pawnCols = 0; for (s in 0..80) if (sq[s] == 1 + me * 16) pawnCols = pawnCols or (1 shl (s % 9))
        for (k in 7 downTo 1) {
            if (hand[me * 8 + k] == 0) continue
            for (t in 0..80) {
                if (sq[t] != 0) continue; val row = if (me == 0) t / 9 else 8 - t / 9
                if ((k == 1 || k == 2) && row == 0) continue; if (k == 3 && row <= 1) continue; if (k == 1 && pawnCols and (1 shl (t % 9)) != 0) continue
                out[n++] = (81 + k) or (t shl 7)
            }
        }
        return n
    }
    private fun add(out: IntArray, n0: Int, f: Int, t: Int, k: Int, me: Int): Int {
        var n = n0; val rowF = if (me == 0) f / 9 else 8 - f / 9; val rowT = if (me == 0) t / 9 else 8 - t / 9
        if (k <= 7 && k != 5 && (rowF <= 2 || rowT <= 2)) {
            out[n++] = f or (t shl 7) or (1 shl 14)
            val must = ((k == 1 || k == 2) && rowT == 0) || (k == 3 && rowT <= 1)
            if (!must) out[n++] = f or (t shl 7)
        } else out[n++] = f or (t shl 7)
        return n
    }

    /** The legal moves, with the pawn-drop mate left out as the rules say. */
    fun legal(): IntArray {
        val buf = IntArray(700); val n = pseudo(buf); val out = IntArray(n); var k = 0; val me = side
        for (i in 0 until n) {
            val m = buf[i]; make(m); var ok = !attacked(king[me], me xor 1)
            if (ok && (m and 127) == 82 && givesPawnCheck(m, me) && !hasLegal()) ok = false
            unmake(m); if (ok) out[k++] = m
        }
        return out.copyOf(k)
    }
    private fun givesPawnCheck(m: Int, me: Int): Boolean { val t = (m shr 7) and 127; val ahead = if (me == 0) t - 9 else t + 9; return ahead == king[me xor 1] }
    fun hasLegal(): Boolean { val buf = IntArray(700); val n = pseudo(buf); val me = side; for (i in 0 until n) { make(buf[i]); val ok = !attacked(king[me], me xor 1); unmake(buf[i]); if (ok) return true }; return false }

    /** How good this is for the side to move. A pawn is worth 100. */
    fun value(): Int {
        var v = 0; val k0 = king[0]; val k1 = king[1]
        for (s in 0..80) {
            val p = sq[s]; if (p == 0) continue; val side = p shr 4; val k = p and 15; var x = worth[k]
            if (k != 8) {
                val enemyK = if (side == 0) k1 else k0; val ownK = if (side == 0) k0 else k1
                val de = max(abs(s / 9 - enemyK / 9), abs(s % 9 - enemyK % 9)); val dw = max(abs(s / 9 - ownK / 9), abs(s % 9 - ownK % 9))
                if (k != 1) x += (9 - de) * attackW[k]
                if ((k == 5 || k == 4 || k >= 9 && k <= 12) && dw <= 2) x += 18
                if (k == 1) x += (if (side == 0) 6 - s / 9 else s / 9 - 2).coerceIn(0, 4) * 3
            } else { val row = if (side == 0) s / 9 else 8 - s / 9; x += if (row >= 7) 30 else if (row >= 6) 10 else -20 }
            v += if (side == 0) x else -x
        }
        for (k in 1..7) v += (hand[k] - hand[8 + k]) * inHand[k]
        return (if (side == 0) v else -v) + 10
    }

    companion object {
        val dirC = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dirR = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        /** For a piece of the first side seen from where it attacks: the direction reversed. */
        private val opp = IntArray(8) { i -> (0..7).first { dirC[it] == -dirC[i] && dirR[it] == -dirR[i] } }
        private val flipOpp = IntArray(8) { i -> (0..7).first { dirC[it] == -dirC[i] && dirR[it] == dirR[i] } }
        private fun vecs(k: Int): Pair<List<Int>, List<Int>> {
            val gold = listOf(0, 1, 2, 3, 4, 6); val all = (0..7).toList(); val diag = listOf(0, 2, 5, 7); val orth = listOf(1, 3, 4, 6)
            return when (k) { 1 -> listOf(1) to listOf(); 2 -> listOf<Int>() to listOf(1); 4 -> listOf(0, 1, 2, 5, 7) to listOf(); 5, 9, 10, 11, 12 -> gold to listOf(); 6 -> listOf<Int>() to diag; 7 -> listOf<Int>() to orth; 8 -> all to listOf(); 14 -> orth to diag; 15 -> diag to orth; else -> listOf<Int>() to listOf() }
        }
        val stepAt = BooleanArray(16 * 8).also { a -> for (k in 1..15) for (j in vecs(k).first) a[k * 8 + j] = true }
        val slideAt = BooleanArray(16 * 8).also { a -> for (k in 1..15) for (j in vecs(k).second) a[k * 8 + j] = true }
        /** steps[side][kind][square]: where one step goes; rays the same for sliding. */
        val steps: Array<Array<Array<IntArray>>> = Array(2) { side -> Array(16) { k -> Array(81) { s ->
            val r = s / 9; val c = s % 9; val out = ArrayList<Int>()
            for (j in vecs(k).first) { val rr = r + if (side == 0) dirR[j] else -dirR[j]; val cc = c + dirC[j]; if (rr in 0..8 && cc in 0..8) out += rr * 9 + cc }
            if (k == 3) for (dc in intArrayOf(-1, 1)) { val rr = r + if (side == 0) -2 else 2; val cc = c + dc; if (rr in 0..8 && cc in 0..8) out += rr * 9 + cc }
            out.toIntArray() } } }
        val rays: Array<Array<Array<Array<IntArray>>>> = Array(2) { side -> Array(16) { k -> Array(81) { s ->
            vecs(k).second.map { j -> val out = ArrayList<Int>(); var rr = s / 9; var cc = s % 9; while (true) { rr += if (side == 0) dirR[j] else -dirR[j]; cc += dirC[j]; if (rr !in 0..8 || cc !in 0..8) break; out += rr * 9 + cc }; out.toIntArray() }.toTypedArray() } } }
        fun base(k: Int) = if (k >= 9) k - 8 else k
        val worth = intArrayOf(0, 90, 315, 405, 495, 540, 855, 990, 0, 540, 540, 540, 540, 0, 945, 1395)
        private val inHand = intArrayOf(0, 105, 345, 445, 560, 610, 955, 1100)
        private val attackW = intArrayOf(0, 0, 1, 2, 4, 4, 3, 3, 0, 4, 4, 4, 4, 0, 5, 5)
        private val rng = Random(1234); val zob = LongArray(32 * 81) { rng.nextLong() }; private val handKey = LongArray(16 * 20) { rng.nextLong() }; private val sideKey = rng.nextLong()
    }
}

private class ShogiMind(private val b: ShogiBoard, private val clock: SearchClock) {
    private val size = 1 shl 16; private val tKey = LongArray(size); private val tData = IntArray(size); private val tMove = IntArray(size)
    private val bufs = Array(40) { IntArray(700) }; private val scores = Array(40) { IntArray(700) }; private val killer = IntArray(80)
    private var nodes = 0; var out = false

    private fun victim(m: Int): Int { val f = m and 127; if (f >= 81) return 0; val t = (m shr 7) and 127; return b.sq[t] and 15 }
    private fun order(n: Int, ply: Int, first: Int) {
        val buf = bufs[ply]; val sc = scores[ply]
        for (i in 0 until n) { val m = buf[i]; val f = m and 127; val v = victim(m); sc[i] = when { m == first -> 1_000_000; v != 0 -> 100_000 + ShogiBoard.worth[v] * 10 - (if (f < 81) ShogiBoard.worth[b.sq[f] and 15] / 10 else 0); m shr 14 != 0 -> 60_000; m == killer[ply] -> 50_000; f >= 81 -> 1_000 + (f - 81); else -> 0 } }
    }
    private fun pick(n: Int, ply: Int, i: Int): Int { val buf = bufs[ply]; val sc = scores[ply]; var best = i; for (j in i + 1 until n) if (sc[j] > sc[best]) best = j; val m = buf[best]; buf[best] = buf[i]; buf[i] = m; val s = sc[best]; sc[best] = sc[i]; sc[i] = s; return m }

    fun look(depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
        if (nodes++ and 1023 == 0 && clock.late()) out = true
        if (out) return 0
        if (depth <= 0 || ply >= 36) return calm(alpha0, beta, ply, 0)
        val me = b.side; val check = b.inCheck(); val d = if (check && ply < 20) depth + 1 else depth
        val k = b.key; val slot = (k xor (k ushr 29)).toInt() and (size - 1); var first = 0
        if (tKey[slot] == k) { first = tMove[slot]; val e = tData[slot]; val v = (e shr 10) - 40000; if ((e shr 2) and 255 >= d && abs(v) < 20000) when (e and 3) { 0 -> return v; 1 -> if (v >= beta) return v; 2 -> if (v <= alpha0) return v } }
        val n = b.pseudo(bufs[ply]); order(n, ply, first)
        var alpha = alpha0; var best = -40000; var bestM = 0; var any = false
        for (i in 0 until n) {
            val m = pick(n, ply, i); b.make(m)
            if (b.attacked(b.king[me], me xor 1)) { b.unmake(m); continue }
            any = true; val v = -look(d - 1, -beta, -alpha, ply + 1); b.unmake(m); if (out) return 0
            if (v > best) { best = v; bestM = m; if (v > alpha) { alpha = v; if (alpha >= beta) { if (victim(m) == 0) killer[ply] = m; break } } }
        }
        if (!any) return -30000 + ply
        tKey[slot] = k; tMove[slot] = bestM; tData[slot] = ((best + 40000) shl 10) or (d.coerceIn(0, 255) shl 2) or (if (best >= beta) 1 else if (best > alpha0) 0 else 2)
        return best
    }
    private fun calm(alpha0: Int, beta: Int, ply: Int, q: Int): Int {
        val stand = b.value(); if (stand >= beta || q >= 5 || ply >= 38) return stand
        var alpha = maxOf(alpha0, stand); val me = b.side; val n = b.pseudo(bufs[ply], true); order(n, ply, 0)
        for (i in 0 until n) {
            val m = pick(n, ply, i); b.make(m); if (b.attacked(b.king[me], me xor 1)) { b.unmake(m); continue }
            val v = -calm(-beta, -alpha, ply + 1, q + 1); b.unmake(m); if (out) return 0
            if (v > alpha) { alpha = v; if (alpha >= beta) break }
        }
        return alpha
    }

    /** Values for each root move at growing depth; the best found in time. [sway] makes a weaker player unsure. */
    fun choose(legal: IntArray, depth: Int, sway: (Int) -> Int): Int {
        var order = legal.map { it to 0 }; var best = order[0].first; val ways = legal.associateWith { sway(it) }
        for (d in 1..depth) {
            var alpha = -40000; val next = ArrayList<Pair<Int, Int>>()
            for ((m, _) in order) { b.make(m); val v = -look(d - 1, -40000, -(alpha - 160).coerceAtLeast(-40000), 1); b.unmake(m); if (out) break; if (v > alpha) alpha = v; next += m to v + ways.getValue(m) }
            if (out) { if (next.isNotEmpty() && d > 1) { val top = next.maxBy { it.second }; if (top.second >= (order.firstOrNull()?.second ?: -40000) - 60) best = top.first } else if (next.isNotEmpty()) best = next.maxBy { it.second }.first; break }
            order = next.sortedByDescending { it.second }; best = order[0].first; if (abs(alpha) > 20000) break
        }
        return best
    }
}

object Shogi {
    fun board(moves: List<Int>): ShogiBoard = ShogiBoard().also { b -> for (m in moves) b.make(m) }
    fun from(m: Int) = m and 127
    fun to(m: Int) = (m shr 7) and 127
    fun promotes(m: Int) = m shr 14 != 0
    fun dropKind(m: Int) = if (from(m) >= 81) from(m) - 81 else 0
    fun firstToMove(s: ShogiState) = s.moves.size % 2 == 0
    fun squareName(s: Int) = "${9 - s % 9}${'a' + s / 9}"
    val names = arrayOf("", "Pawn", "Lance", "Knight", "Silver", "Gold", "Bishop", "Rook", "King", "Tokin", "Gold lance", "Gold knight", "Gold silver", "", "Horse", "Dragon")

    fun ended(s: ShogiState, b: ShogiBoard = board(s.moves)): ShogiEnd? {
        if (!b.hasLegal()) return ShogiEnd.MATE
        if (s.moves.size >= 8) { val c = ShogiBoard(); val keys = HashMap<Long, Int>(); keys[c.key] = 1; for (m in s.moves) { c.make(m); keys[c.key] = (keys[c.key] ?: 0) + 1 }; if ((keys[b.key] ?: 0) >= 4) return ShogiEnd.REPETITION }
        if (s.moves.size >= 500) return ShogiEnd.LONG
        return null
    }

    class Plan(val careless: Float, val unsure: Int, val depth: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .50f, 3 to .34f, 6 to .20f, 10 to .10f, 15 to .04f, 20 to 0f),
        unsure = rise(level, 1 to 260f, 5 to 160f, 10 to 80f, 16 to 35f, 22 to 12f, 28 to 0f).toInt(),
        depth = when { level <= 4 -> 1; level <= 10 -> 2; level <= 18 -> 3; level <= 26 -> 4; else -> 7 },
        ms = rise(level, 1 to 250f, 15 to 500f, 30 to 900f, 50 to 1200f).toInt()
    )

    /** The computer's move. It sees only the board and the hands, like the player. */
    fun think(s: ShogiState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val legal = b.legal(); if (legal.isEmpty()) return 0; if (legal.size == 1) return legal[0]
        val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        if (rng.nextFloat() < p.careless) { val calm = legal.filter { m -> b.make(m); val bad = b.attacked(to(m), b.side) && !b.attacked(to(m), b.side xor 1); b.unmake(m); !bad }; val pool = calm.ifEmpty { legal.toList() }; return pool[rng.nextInt(pool.size)] }
        val mind = ShogiMind(b, SearchClock(p.ms, stop))
        return mind.choose(legal, p.depth) { ((rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure).toInt() + rng.nextInt(4) }
    }
    fun hint(s: ShogiState, stop: () -> Boolean = { false }): Int { val b = board(s.moves); val legal = b.legal(); if (legal.isEmpty()) return 0; return ShogiMind(b, SearchClock(800, stop)).choose(legal, 8) { 0 } }

    fun play(s: ShogiState, m: Int) = s.copy(moves = s.moves + m)
    fun canUndo(s: ShogiState) = if (s.friend) s.moves.isNotEmpty() else s.moves.size > (if (s.first) 0 else 1)
    fun undo(s: ShogiState): ShogiState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val mine = if (s.first) 0 else 1; var n = s.moves.size - 1; while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = ShogiState(level, first = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: ShogiState, youWon: Boolean?, seed: Int) = ShogiState(s.level, first = if (s.friend) true else !s.first, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: ShogiState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: ShogiState, level: Int = s.level) = 250 + level * 50 + (90 - s.moves.size / 2).coerceAtLeast(0) * 4 - s.helps.coerceAtMost(8) * 20
}
