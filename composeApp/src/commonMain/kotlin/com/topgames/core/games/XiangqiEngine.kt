package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * Xiangqi, Chinese chess: 9 x 10 points, square = row * 9 + column, row 0 at the top. Red sits at the bottom and moves first.
 * A piece is kind + 8 * side (side 0 red, 1 black): 1 soldier, 2 cannon, 3 chariot, 4 horse, 5 elephant, 6 advisor, 7 general.
 * A move is from + to * 128.
 */
@Serializable
data class XiangqiState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** Whether the player at the bottom plays red against the computer. */
    val red: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

enum class XiangqiEnd { MATE, REPETITION, LONG }

class XiangqiBoard {
    val sq = IntArray(90)
    var side = 0
    val general = IntArray(2)
    var key = 0L
    private val undoCap = IntArray(1024); private val undoKey = LongArray(1024); private var depth = 0

    init {
        val back = intArrayOf(3, 4, 5, 6, 7, 6, 5, 4, 3)
        for (c in 0..8) { sq[c] = back[c] + 8; sq[81 + c] = back[c] }
        for (c in listOf(1, 7)) { sq[2 * 9 + c] = 2 + 8; sq[7 * 9 + c] = 2 }
        for (c in 0..8 step 2) { sq[3 * 9 + c] = 1 + 8; sq[6 * 9 + c] = 1 }
        general[0] = 85; general[1] = 4; key = fullKey()
    }

    fun copy(): XiangqiBoard { val b = XiangqiBoard(); sq.copyInto(b.sq); b.side = side; general.copyInto(b.general); b.key = key; return b }
    fun fullKey(): Long { var k = if (side == 1) sideKey else 0L; for (s in 0..89) if (sq[s] != 0) k = k xor zob[sq[s] * 90 + s]; return k }

    fun make(m: Int) {
        val f = m and 127; val t = m shr 7; val p = sq[f]; val cap = sq[t]
        undoKey[depth] = key; undoCap[depth] = cap; depth++
        if (cap != 0) key = key xor zob[cap * 90 + t]
        key = key xor zob[p * 90 + f] xor zob[p * 90 + t] xor sideKey
        sq[t] = p; sq[f] = 0; if (p and 7 == 7) general[p shr 3] = t; side = side xor 1
    }
    fun unmake(m: Int) {
        depth--; side = side xor 1; val f = m and 127; val t = m shr 7; val p = sq[t]
        sq[f] = p; sq[t] = undoCap[depth]; if (p and 7 == 7) general[p shr 3] = f; key = undoKey[depth]
    }

    private fun mine(p: Int, s: Int) = p != 0 && p shr 3 == s
    /** Whether the generals look at each other down an open column. */
    fun facing(): Boolean { val a = general[0]; val b = general[1]; if (a % 9 != b % 9) return false; var s = b + 9; while (s < a) { if (sq[s] != 0) return false; s += 9 }; return true }

    /** Whether [s] is attacked by [by]. */
    fun attacked(s: Int, by: Int): Boolean {
        val r = s / 9; val c = s % 9
        // Lines: chariots, cannons over one screen, and a general down an open column.
        for (d in 0..3) {
            val dr = dR[d]; val dc = dC[d]; var rr = r + dr; var cc = c + dc; var screens = 0
            while (rr in 0..9 && cc in 0..8) {
                val p = sq[rr * 9 + cc]
                if (p != 0) {
                    if (screens == 0) { if (p shr 3 == by && (p and 7 == 3 || (p and 7 == 7 && dc == 0 && sq[s] and 7 == 7))) return true; screens = 1 }
                    else { if (p shr 3 == by && p and 7 == 2) return true; break }
                }
                rr += dr; cc += dc
            }
        }
        // Horses: a horse at h reaches s unless the point next to it on the way is taken.
        for (i in 0..7) { val hr = r + hR[i]; val hc = c + hC[i]; if (hr !in 0..9 || hc !in 0..8) continue; if (sq[hr * 9 + hc] != 4 + by * 8) continue; val vr = -hR[i]; val vc = -hC[i]; val leg = if (abs(vr) == 2) (hr + vr / 2) * 9 + hc else hr * 9 + hc + vc / 2; if (sq[leg] == 0) return true }
        // Soldiers: from in front, and from the sides once over the river.
        val back = if (by == 0) 1 else -1; val sr = r + back
        if (sr in 0..9 && sq[sr * 9 + c] == 1 + by * 8) return true
        for (dc in intArrayOf(-1, 1)) { val cc = c + dc; if (cc in 0..8 && sq[r * 9 + cc] == 1 + by * 8 && crossed(r, by)) return true }
        // The general, advisors and elephants only near home.
        if (inPalace(r, c, by)) {
            for (d in 0..3) { val rr = r + dR[d]; val cc = c + dC[d]; if (rr in 0..9 && cc in 0..8 && sq[rr * 9 + cc] == 7 + by * 8) return true }
            for (d in 0..3) { val rr = r + xR[d]; val cc = c + xC[d]; if (rr in 0..9 && cc in 0..8 && sq[rr * 9 + cc] == 6 + by * 8) return true }
        }
        if (!crossed(r, by)) for (d in 0..3) { val rr = r + 2 * xR[d]; val cc = c + 2 * xC[d]; if (rr in 0..9 && cc in 0..8 && sq[rr * 9 + cc] == 5 + by * 8 && sq[(r + xR[d]) * 9 + c + xC[d]] == 0) return true }
        return false
    }
    fun inCheck() = attacked(general[side], side xor 1) || facing()

    fun pseudo(out: IntArray, capturesOnly: Boolean = false): Int {
        var n = 0; val me = side
        fun add(f: Int, t: Int) { val q = sq[t]; if (q != 0 && q shr 3 == me) return; if (capturesOnly && q == 0) return; out[n++] = f or (t shl 7) }
        for (f in 0..89) {
            val p = sq[f]; if (!mine(p, me)) continue; val r = f / 9; val c = f % 9
            when (p and 7) {
                1 -> { val fr = if (me == 0) r - 1 else r + 1; if (fr in 0..9) add(f, fr * 9 + c); if (crossed(r, me)) { if (c > 0) add(f, f - 1); if (c < 8) add(f, f + 1) } }
                2 -> for (d in 0..3) { var rr = r + dR[d]; var cc = c + dC[d]; var jumped = false
                    while (rr in 0..9 && cc in 0..8) { val t = rr * 9 + cc; val q = sq[t]
                        if (!jumped) { if (q == 0) { if (!capturesOnly) out[n++] = f or (t shl 7) } else jumped = true }
                        else if (q != 0) { if (q shr 3 != me) out[n++] = f or (t shl 7); break }
                        rr += dR[d]; cc += dC[d] } }
                3 -> for (d in 0..3) { var rr = r + dR[d]; var cc = c + dC[d]
                    while (rr in 0..9 && cc in 0..8) { val t = rr * 9 + cc; val q = sq[t]; if (q == 0) { if (!capturesOnly) out[n++] = f or (t shl 7) } else { if (q shr 3 != me) out[n++] = f or (t shl 7); break }; rr += dR[d]; cc += dC[d] } }
                4 -> for (i in 0..7) { val rr = r + hR[i]; val cc = c + hC[i]; if (rr !in 0..9 || cc !in 0..8) continue; val leg = if (abs(hR[i]) == 2) (r + hR[i] / 2) * 9 + c else r * 9 + c + hC[i] / 2; if (sq[leg] == 0) add(f, rr * 9 + cc) }
                5 -> for (d in 0..3) { val rr = r + 2 * xR[d]; val cc = c + 2 * xC[d]; if (rr !in 0..9 || cc !in 0..8 || crossed(rr, me)) continue; if (sq[(r + xR[d]) * 9 + c + xC[d]] == 0) add(f, rr * 9 + cc) }
                6 -> for (d in 0..3) { val rr = r + xR[d]; val cc = c + xC[d]; if (rr in 0..9 && cc in 0..8 && inPalace(rr, cc, me)) add(f, rr * 9 + cc) }
                7 -> for (d in 0..3) { val rr = r + dR[d]; val cc = c + dC[d]; if (rr in 0..9 && cc in 0..8 && inPalace(rr, cc, me)) add(f, rr * 9 + cc) }
            }
        }
        return n
    }

    private fun safeAfter(me: Int) = !attacked(general[me], me xor 1) && !facing()
    fun legal(): IntArray { val buf = IntArray(160); val n = pseudo(buf); val out = IntArray(n); var k = 0; val me = side; for (i in 0 until n) { make(buf[i]); if (safeAfter(me)) out[k++] = buf[i]; unmake(buf[i]) }; return out.copyOf(k) }
    fun hasLegal(): Boolean { val buf = IntArray(160); val n = pseudo(buf); val me = side; for (i in 0 until n) { make(buf[i]); val ok = safeAfter(me); unmake(buf[i]); if (ok) return true }; return false }
    fun safe(me: Int) = safeAfter(me)

    /** How good this is for the side to move. A soldier is worth 100. */
    fun value(): Int {
        var v = 0
        for (s in 0..89) {
            val p = sq[s]; if (p == 0) continue; val side = p shr 3; val k = p and 7; val r = s / 9; val c = s % 9; val ahead = if (side == 0) 9 - r else r
            var x = worth[k]
            when (k) {
                1 -> if (ahead >= 5) x += 70 + (if (ahead in 6..8) 25 else 0) + (if (c in 3..5) 20 else 0) - (if (ahead == 9) 50 else 0)
                4 -> x += (if (c in 2..6) 14 else 0) + (if (ahead in 3..7) 16 else 0) - (if (ahead == 0) 18 else 0)
                3 -> x += (if (ahead >= 4) 14 else 0) + (if (c == 3 || c == 5 || c == 4) 6 else 0)
                2 -> x += (if (c == 4) 18 else 0) + (if (ahead in 2..3) 6 else 0)
            }
            v += if (side == 0) x else -x
        }
        return (if (side == 0) v else -v) + 8
    }

    companion object {
        val dR = intArrayOf(-1, 1, 0, 0); val dC = intArrayOf(0, 0, -1, 1)
        val xR = intArrayOf(-1, -1, 1, 1); val xC = intArrayOf(-1, 1, -1, 1)
        val hR = intArrayOf(-2, -2, 2, 2, -1, 1, -1, 1); val hC = intArrayOf(-1, 1, -1, 1, -2, -2, 2, 2)
        fun crossed(r: Int, side: Int) = if (side == 0) r <= 4 else r >= 5
        fun inPalace(r: Int, c: Int, side: Int) = c in 3..5 && (if (side == 0) r >= 7 else r <= 2)
        val worth = intArrayOf(0, 100, 450, 900, 400, 200, 200, 0)
        private val rng = Random(4321); val zob = LongArray(16 * 90) { rng.nextLong() }; private val sideKey = rng.nextLong()
    }
}

private class XiangqiMind(private val b: XiangqiBoard, private val clock: SearchClock) {
    private val size = 1 shl 16; private val tKey = LongArray(size); private val tData = IntArray(size); private val tMove = IntArray(size)
    private val bufs = Array(48) { IntArray(160) }; private val scores = Array(48) { IntArray(160) }; private val killer = IntArray(96)
    private var nodes = 0; var out = false
    private fun order(n: Int, ply: Int, first: Int) { val buf = bufs[ply]; val sc = scores[ply]; for (i in 0 until n) { val m = buf[i]; val v = b.sq[m shr 7] and 7; sc[i] = when { m == first -> 1_000_000; v != 0 -> 100_000 + XiangqiBoard.worth[v] * 10 - XiangqiBoard.worth[b.sq[m and 127] and 7] / 10; m == killer[ply] -> 50_000; else -> 0 } } }
    private fun pick(n: Int, ply: Int, i: Int): Int { val buf = bufs[ply]; val sc = scores[ply]; var best = i; for (j in i + 1 until n) if (sc[j] > sc[best]) best = j; val m = buf[best]; buf[best] = buf[i]; buf[i] = m; val s = sc[best]; sc[best] = sc[i]; sc[i] = s; return m }

    fun look(depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
        if (nodes++ and 1023 == 0 && clock.late()) out = true
        if (out) return 0
        if (depth <= 0 || ply >= 44) return calm(alpha0, beta, ply, 0)
        val me = b.side; val check = b.inCheck(); val d = if (check && ply < 24) depth + 1 else depth
        val k = b.key; val slot = (k xor (k ushr 29)).toInt() and (size - 1); var first = 0
        if (tKey[slot] == k) { first = tMove[slot]; val e = tData[slot]; val v = (e shr 10) - 40000; if ((e shr 2) and 255 >= d && abs(v) < 20000) when (e and 3) { 0 -> return v; 1 -> if (v >= beta) return v; 2 -> if (v <= alpha0) return v } }
        val n = b.pseudo(bufs[ply]); order(n, ply, first)
        var alpha = alpha0; var best = -40000; var bestM = 0; var any = false
        for (i in 0 until n) {
            val m = pick(n, ply, i); b.make(m); if (!b.safe(me)) { b.unmake(m); continue }
            any = true; val v = -look(d - 1, -beta, -alpha, ply + 1); b.unmake(m); if (out) return 0
            if (v > best) { best = v; bestM = m; if (v > alpha) { alpha = v; if (alpha >= beta) { if (b.sq[m shr 7] == 0) killer[ply] = m; break } } }
        }
        if (!any) return -30000 + ply
        tKey[slot] = k; tMove[slot] = bestM; tData[slot] = ((best + 40000) shl 10) or (d.coerceIn(0, 255) shl 2) or (if (best >= beta) 1 else if (best > alpha0) 0 else 2)
        return best
    }
    private fun calm(alpha0: Int, beta: Int, ply: Int, q: Int): Int {
        val stand = b.value(); if (stand >= beta || q >= 6 || ply >= 46) return stand
        var alpha = maxOf(alpha0, stand); val me = b.side; val n = b.pseudo(bufs[ply], true); order(n, ply, 0)
        for (i in 0 until n) { val m = pick(n, ply, i); b.make(m); if (!b.safe(me)) { b.unmake(m); continue }; val v = -calm(-beta, -alpha, ply + 1, q + 1); b.unmake(m); if (out) return 0; if (v > alpha) { alpha = v; if (alpha >= beta) break } }
        return alpha
    }
    fun choose(legal: IntArray, depth: Int, sway: (Int) -> Int): Int {
        var order = legal.map { it to 0 }; var best = order[0].first; val ways = legal.associateWith { sway(it) }
        for (d in 1..depth) {
            var alpha = -40000; val next = ArrayList<Pair<Int, Int>>()
            for ((m, _) in order) { b.make(m); val v = -look(d - 1, -40000, -(alpha - 160).coerceAtLeast(-40000), 1); b.unmake(m); if (out) break; if (v > alpha) alpha = v; next += m to v + ways.getValue(m) }
            if (out) { if (next.isNotEmpty()) { val top = next.maxBy { it.second }; if (d == 1 || top.second >= (order.firstOrNull()?.second ?: -40000) - 60) best = top.first }; break }
            order = next.sortedByDescending { it.second }; best = order[0].first; if (abs(alpha) > 20000) break
        }
        return best
    }
}

object Xiangqi {
    fun board(moves: List<Int>): XiangqiBoard = XiangqiBoard().also { b -> for (m in moves) b.make(m) }
    fun from(m: Int) = m and 127
    fun to(m: Int) = m shr 7
    fun redToMove(s: XiangqiState) = s.moves.size % 2 == 0
    fun pointName(s: Int) = "${'a' + s % 9}${10 - s / 9}"

    fun ended(s: XiangqiState, b: XiangqiBoard = board(s.moves)): XiangqiEnd? {
        if (!b.hasLegal()) return XiangqiEnd.MATE
        if (s.moves.size >= 8) { val c = XiangqiBoard(); var n = 0; if (c.key == b.key) n++; for (m in s.moves) { c.make(m); if (c.key == b.key) n++ }; if (n >= 3) return XiangqiEnd.REPETITION }
        if (s.moves.size >= 400) return XiangqiEnd.LONG
        return null
    }

    class Plan(val careless: Float, val unsure: Int, val depth: Int, val ms: Int)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .50f, 3 to .34f, 6 to .20f, 10 to .10f, 15 to .04f, 20 to 0f),
        unsure = rise(level, 1 to 240f, 5 to 150f, 10 to 80f, 16 to 35f, 22 to 12f, 28 to 0f).toInt(),
        depth = when { level <= 4 -> 1; level <= 9 -> 2; level <= 15 -> 3; level <= 22 -> 4; level <= 30 -> 5; else -> 8 },
        ms = rise(level, 1 to 250f, 15 to 500f, 30 to 900f, 50 to 1200f).toInt()
    )

    fun think(s: XiangqiState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val legal = b.legal(); if (legal.isEmpty()) return 0; if (legal.size == 1) return legal[0]
        val p = plan(strength); val rng = Random(s.seed * 7919 + s.moves.size * 104729)
        if (rng.nextFloat() < p.careless) { val calm = legal.filter { m -> b.make(m); val t = to(m); val bad = b.attacked(t, b.side) && !b.attacked(t, b.side xor 1); b.unmake(m); !bad }; val pool = calm.ifEmpty { legal.toList() }; return pool[rng.nextInt(pool.size)] }
        return XiangqiMind(b, SearchClock(p.ms, stop)).choose(legal, p.depth) { ((rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure).toInt() + rng.nextInt(4) }
    }
    fun hint(s: XiangqiState, stop: () -> Boolean = { false }): Int { val b = board(s.moves); val legal = b.legal(); if (legal.isEmpty()) return 0; return XiangqiMind(b, SearchClock(800, stop)).choose(legal, 9) { 0 } }

    fun play(s: XiangqiState, m: Int) = s.copy(moves = s.moves + m)
    fun canUndo(s: XiangqiState) = if (s.friend) s.moves.isNotEmpty() else s.moves.size > (if (s.red) 0 else 1)
    fun undo(s: XiangqiState): XiangqiState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val mine = if (s.red) 0 else 1; var n = s.moves.size - 1; while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = XiangqiState(level, red = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: XiangqiState, youWon: Boolean?, seed: Int) = XiangqiState(s.level, red = if (s.friend) true else !s.red, seed = seed, tally = s.tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: XiangqiState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: XiangqiState, level: Int = s.level) = 220 + level * 50 + (70 - s.moves.size / 2).coerceAtLeast(0) * 5 - s.helps.coerceAtMost(8) * 20
}
