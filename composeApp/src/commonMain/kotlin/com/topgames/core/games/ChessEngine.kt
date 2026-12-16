package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/**
 * A game of chess, kept as the list of its moves; the board follows from them. A move is from + to * 64 + promotion * 4096,
 * with squares 0 (a1) to 63 (h8) and promotion 0, or 2 knight, 3 bishop, 4 rook, 5 queen.
 */
@Serializable
data class ChessState(
    val level: Int,
    val moves: List<Int> = emptyList(),
    /** Which colour the player at the bottom has against the computer. */
    val white: Boolean = true,
    val helps: Int = 0,
    val seed: Int = 1,
    val tally: Tally = Tally(),
    /** How strong the computer plays in endless rounds; it goes up when you win and down when you lose. */
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

enum class ChessEnd { MATE, STALEMATE, REPETITION, FIFTY, MATERIAL }

/** The board and everything needed to make and take back moves quickly. Squares inside are 0x88: rank * 16 + file. */
class ChessBoard {
    val sq = IntArray(128)                       // 0 empty, 1..6 white pawn knight bishop rook queen king, 9..14 black
    var white = true
    private var castle = 15                      // 1 white short, 2 white long, 4 black short, 8 black long
    private var ep = -1
    var half = 0; private set
    private val kings = IntArray(2)
    var key = 0L; private set
    private var mg = 0; private var eg = 0; private var phase = 0    // seen from white
    private val undo = IntArray(6 * MOST); private val undoKey = LongArray(MOST); var ply = 0; private set
    private val keys = LongArray(MOST)

    init {
        val back = intArrayOf(4, 2, 3, 5, 6, 3, 2, 4)
        for (f in 0..7) { put(f, back[f]); put(16 + f, 1); put(96 + f, 9); put(112 + f, back[f] + 8) }
        key = key xor castleKey[15]
    }

    private fun put(s: Int, p: Int) {
        sq[s] = p; key = key xor zobrist[p * 128 + s]; val t = p and 7; val w = p < 8; val i = if (w) s xor 112 else s
        val sign = if (w) 1 else -1; mg += sign * mgTable[t * 128 + i]; eg += sign * egTable[t * 128 + i]; phase += weight[t]
        if (t == 6) kings[if (w) 0 else 1] = s
    }
    private fun take(s: Int) {
        val p = sq[s]; sq[s] = 0; key = key xor zobrist[p * 128 + s]; val t = p and 7; val w = p < 8; val i = if (w) s xor 112 else s
        val sign = if (w) 1 else -1; mg -= sign * mgTable[t * 128 + i]; eg -= sign * egTable[t * 128 + i]; phase -= weight[t]
    }

    /** Sets up a position in the usual notation. For tests. */
    fun setUp(fen: String) {
        for (s in 0..127) if (s and 0x88 == 0 && sq[s] != 0) take(s)
        val part = fen.split(" "); var r = 7; var f = 0
        for (ch in part[0]) when { ch == '/' -> { r--; f = 0 }; ch.isDigit() -> f += ch - '0'; else -> { put(r * 16 + f, "pnbrqk".indexOf(ch.lowercaseChar()) + 1 + if (ch.isUpperCase()) 0 else 8); f++ } }
        white = part[1] == "w"; castle = 0; for (ch in part[2]) castle = castle or when (ch) { 'K' -> 1; 'Q' -> 2; 'k' -> 4; 'q' -> 8; else -> 0 }
        ep = if (part[3] == "-") -1 else (part[3][1] - '1') * 16 + (part[3][0] - 'a'); half = part.getOrNull(4)?.toInt() ?: 0; ply = 0
        key = 0L; for (s in 0..127) if (s and 0x88 == 0 && sq[s] != 0) key = key xor zobrist[sq[s] * 128 + s]
        key = key xor castleKey[castle]; if (ep >= 0) key = key xor epKey[ep and 7]; if (!white) key = key xor sideKey
    }

    fun attacked(s: Int, byWhite: Boolean): Boolean {
        val c = if (byWhite) 0 else 8
        val d = if (byWhite) -16 else 16
        var t = s + d - 1; if (t and 0x88 == 0 && sq[t] == 1 + c) return true
        t = s + d + 1; if (t and 0x88 == 0 && sq[t] == 1 + c) return true
        for (o in knight) { t = s + o; if (t and 0x88 == 0 && sq[t] == 2 + c) return true }
        for (i in 0..7) {
            val o = royal[i]; t = s + o; var first = true
            while (t and 0x88 == 0) { val p = sq[t]; if (p != 0) { if (p and 8 == c) { val k = p and 7; if (k == 5 || (k == 4 && i < 4) || (k == 3 && i >= 4) || (k == 6 && first)) return true }; break }; first = false; t += o }
        }
        return false
    }
    fun inCheck(side: Boolean = white) = attacked(kings[if (side) 0 else 1], !side)
    fun kingAt(side: Boolean) = kings[if (side) 0 else 1]

    /** Writes every move that could be possible (some may leave the king in check) and returns how many. */
    fun moves(out: IntArray, at: Int, takesOnly: Boolean = false): Int {
        var n = at; val c = if (white) 0 else 8
        fun add(from: Int, to: Int) { out[n++] = from or (to shl 7) }
        for (s in 0..119) {
            if (s and 0x88 != 0) continue
            val p = sq[s]; if (p == 0 || p and 8 != c) continue
            when (p and 7) {
                1 -> {
                    val d = if (white) 16 else -16; val last = if (white) 7 else 0; val t = s + d
                    if (t and 0x88 == 0 && sq[t] == 0) {
                        if (t shr 4 == last) { for (k in (if (takesOnly) 5..5 else 5 downTo 2)) out[n++] = s or (t shl 7) or (k shl 14) }
                        else if (!takesOnly) { add(s, t); if (s shr 4 == (if (white) 1 else 6) && sq[t + d] == 0) add(s, t + d) }
                    }
                    for (dx in -1..1 step 2) { val u = t + dx; if (u and 0x88 == 0 && ((sq[u] != 0 && sq[u] and 8 != c) || (u == ep && u >= 0))) { if (u shr 4 == last) { for (k in 5 downTo 2) out[n++] = s or (u shl 7) or (k shl 14) } else add(s, u) } }
                }
                2 -> for (o in knight) { val t = s + o; if (t and 0x88 == 0) { val q = sq[t]; if (q == 0) { if (!takesOnly) add(s, t) } else if (q and 8 != c) add(s, t) } }
                6 -> {
                    for (o in royal) { val t = s + o; if (t and 0x88 == 0) { val q = sq[t]; if (q == 0) { if (!takesOnly) add(s, t) } else if (q and 8 != c) add(s, t) } }
                    if (!takesOnly) {
                        val r = if (white) 0 else 112; val bits = if (white) castle else castle shr 2
                        if (s == r + 4 && bits != 0 && !attacked(s, !white)) {
                            if (bits and 1 != 0 && sq[r + 5] == 0 && sq[r + 6] == 0 && sq[r + 7] == 4 + c && !attacked(r + 5, !white)) add(s, r + 6)
                            if (bits and 2 != 0 && sq[r + 3] == 0 && sq[r + 2] == 0 && sq[r + 1] == 0 && sq[r] == 4 + c && !attacked(r + 3, !white)) add(s, r + 2)
                        }
                    }
                }
                else -> { val k = p and 7; val a = if (k == 3) 4 else 0; val b = if (k == 4) 3 else 7
                    for (i in a..b) { val o = royal[i]; var t = s + o; while (t and 0x88 == 0) { val q = sq[t]; if (q == 0) { if (!takesOnly) add(s, t) } else { if (q and 8 != c) add(s, t); break }; t += o } } }
            }
        }
        return n
    }

    /** Makes the move. Returns false, with nothing changed, if it would leave the own king in check. */
    fun make(m: Int): Boolean {
        val from = m and 127; val to = (m shr 7) and 127; val promo = (m shr 14) and 7; val p = sq[from]; val k = p and 7
        val epTake = k == 1 && to == ep && sq[to] == 0 && (from xor to) and 7 != 0
        val gone = if (epTake) to + (if (white) -16 else 16) else to; val taken = sq[gone]
        val u = ply * 6; undo[u] = m; undo[u + 1] = taken; undo[u + 2] = castle; undo[u + 3] = ep; undo[u + 4] = half; undo[u + 5] = gone; undoKey[ply] = key; keys[ply] = key; ply++
        if (taken != 0) take(gone)
        take(from); put(to, if (promo != 0) promo or (p and 8) else p)
        if (k == 6 && abs(to - from) == 2) { val r = from and 112; if (to > from) { val rook = sq[r + 7]; take(r + 7); put(r + 5, rook) } else { val rook = sq[r]; take(r); put(r + 3, rook) } }
        key = key xor castleKey[castle]; castle = castle and keeps[from] and keeps[to]; key = key xor castleKey[castle]
        if (ep >= 0) key = key xor epKey[ep and 7]
        ep = if (k == 1 && abs(to - from) == 32 && (pawnAt(to - 1, p xor 8) || pawnAt(to + 1, p xor 8))) (from + to) / 2 else -1
        if (ep >= 0) key = key xor epKey[ep and 7]
        half = if (k == 1 || taken != 0) 0 else half + 1
        white = !white; key = key xor sideKey
        if (attacked(kings[if (white) 1 else 0], white)) { back(); return false }
        return true
    }
    private fun pawnAt(s: Int, p: Int) = s and 0x88 == 0 && sq[s] == p
    fun back() {
        ply--; val u = ply * 6; val m = undo[u]; val from = m and 127; val to = (m shr 7) and 127; white = !white
        val p = sq[to]; val mine = if (white) 0 else 8; val was = if ((m shr 14) and 7 != 0) 1 + mine else p
        if (was and 7 == 6 && abs(to - from) == 2) { val r = from and 112; if (to > from) { val rook = sq[r + 5]; take(r + 5); put(r + 7, rook) } else { val rook = sq[r + 3]; take(r + 3); put(r, rook) } }
        take(to); put(from, was); if (undo[u + 1] != 0) put(undo[u + 5], undo[u + 1])
        castle = undo[u + 2]; ep = undo[u + 3]; half = undo[u + 4]; key = undoKey[ply]
    }
    /** Passes the turn, for the search. */
    fun pass() { val u = ply * 6; undo[u + 3] = ep; undo[u + 4] = half; undoKey[ply] = key; keys[ply] = key; ply++; if (ep >= 0) key = key xor epKey[ep and 7]; ep = -1; half = 0; white = !white; key = key xor sideKey }
    fun unpass() { ply--; val u = ply * 6; ep = undo[u + 3]; half = undo[u + 4]; white = !white; key = undoKey[ply] }

    /** How often this very position has been on the board before. */
    fun seen(most: Int = 2): Int { var n = 0; var i = ply - 2; val end = maxOf(0, ply - half); while (i >= end) { if (keys[i] == key && ++n >= most) return n; i -= 2 }; return n }

    /** Neither side could ever give mate. */
    fun tooFew(): Boolean {
        var minor = 0; var dark = 0; var bishops = 0
        for (s in 0..119) { if (s and 0x88 != 0) continue; when (sq[s] and 7) { 0, 6 -> {}; 2 -> minor++; 3 -> { minor++; bishops++; if (((s shr 4) + s) and 1 == 0) dark++ }; else -> return false } }
        return minor <= 1 || (minor == bishops && (dark == 0 || dark == bishops))
    }
    fun heavy() = phase
    fun bigPieces(w: Boolean): Boolean { val c = if (w) 0 else 8; for (s in 0..119) if (s and 0x88 == 0) { val p = sq[s]; if (p != 0 && p and 8 == c && (p and 7) in 2..5) return true }; return false }

    /** How good this is for the side to move, in hundredths of a pawn. */
    fun value(): Int {
        val files = pawnFiles; files.fill(0); var b = 0; var wb = 0; var bb = 0; var extra = 0
        for (s in 0..119) { if (s and 0x88 != 0) continue; when (sq[s]) { 1 -> files[s and 7] += 1; 9 -> files[8 + (s and 7)] += 1; 3 -> wb++; 11 -> bb++ } }
        if (wb >= 2) b += 30; if (bb >= 2) b -= 30
        for (s in 0..119) {
            if (s and 0x88 != 0) continue
            val p = sq[s]; if (p == 0) continue; val f = s and 7; val w = p < 8; val sign = if (w) 1 else -1; val own = if (w) 0 else 8; val his = 8 - own
            when (p and 7) {
                1 -> {
                    if (files[own + f] > 1) extra -= sign * 9
                    if ((f == 0 || files[own + f - 1] == 0) && (f == 7 || files[own + f + 1] == 0)) extra -= sign * 11
                    if (passed(s, w, f, his)) { val far = if (w) s shr 4 else 7 - (s shr 4); extra += sign * passedPrize[far] * (24 - phase.coerceAtMost(24) + 10) / 34 }
                }
                4 -> if (files[own + f] == 0) extra += sign * if (files[his + f] == 0) 22 else 11
                3, 5 -> { var n = 0; for (i in (if (p and 7 == 3) 4 else 0)..7) { var t = s + royal[i]; while (t and 0x88 == 0) { n++; if (sq[t] != 0) break; t += royal[i] } }; extra += sign * if (p and 7 == 3) n * 4 - 20 else n - 10 }
                6 -> if (phase > 8) { var shield = 0; val up = if (w) 16 else -16; for (dx in -1..1) { val t = s + up + dx; if (t and 0x88 == 0 && sq[t] == 1 + own) shield++; if (f + dx in 0..7 && files[own + f + dx] == 0) shield-- }; extra += sign * shield * 9 }
            }
        }
        val ph = phase.coerceAtMost(24); var v = (mg * ph + eg * (24 - ph)) / 24 + b + extra
        // Nearly won: drive the lone king to the edge.
        if (phase <= 10 && abs(v) > 350) { val w = kings[0]; val k = kings[1]; val lose = if (v > 0) k else w; val far = maxOf(3 - (lose and 7), (lose and 7) - 4) + maxOf(3 - (lose shr 4), (lose shr 4) - 4); val near = 14 - abs((w and 7) - (k and 7)) - abs((w shr 4) - (k shr 4)); v += (if (v > 0) 1 else -1) * (far * 12 + near * 5) }
        return (if (white) v else -v) + 8
    }
    private val pawnFiles = IntArray(16)
    private fun passed(s: Int, w: Boolean, f: Int, his: Int): Boolean {
        if (files3(his, f) == 0) return true
        val enemy = if (w) 9 else 1; val d = if (w) 16 else -16
        for (dx in -1..1) { if (f + dx !in 0..7) continue; var t = s + dx + d; while (t and 0x88 == 0) { if (sq[t] == enemy) return false; t += d } }
        return true
    }
    private fun files3(his: Int, f: Int) = pawnFiles[his + f] + (if (f > 0) pawnFiles[his + f - 1] else 0) + (if (f < 7) pawnFiles[his + f + 1] else 0)

    companion object {
        private const val MOST = 4000
        private val knight = intArrayOf(33, 31, 18, 14, -33, -31, -18, -14)
        private val royal = intArrayOf(16, -16, 1, -1, 17, 15, -17, -15)      // straight first, then slanted
        private val weight = intArrayOf(0, 0, 1, 1, 2, 4, 0)
        private val passedPrize = intArrayOf(0, 6, 12, 24, 46, 82, 130, 0)
        private val keeps = IntArray(128) { 15 }.also { it[0] = 13; it[7] = 14; it[4] = 12; it[112] = 7; it[119] = 11; it[116] = 3 }
        private val rng = Random(20250)
        private val zobrist = LongArray(15 * 128) { rng.nextLong() }
        private val castleKey = LongArray(16) { rng.nextLong() }; private val epKey = LongArray(8) { rng.nextLong() }; private val sideKey = rng.nextLong()

        /** Worth of a piece plus where it likes to stand, seen from white with the far rank first. */
        private fun table(vararg rows: String) = rows.flatMap { it.trim().split(Regex("\\s+")).map(String::toInt) }
        private val pawnMg = table("0 0 0 0 0 0 0 0", "50 50 50 50 50 50 50 50", "10 10 20 30 30 20 10 10", "5 5 10 27 27 10 5 5", "0 0 0 25 25 0 0 0", "5 -5 -10 0 0 -10 -5 5", "5 10 10 -25 -25 10 10 5", "0 0 0 0 0 0 0 0")
        private val pawnEg = table("0 0 0 0 0 0 0 0", "80 80 80 80 80 80 80 80", "50 50 50 50 50 50 50 50", "30 30 30 30 30 30 30 30", "16 16 16 16 16 16 16 16", "8 8 8 8 8 8 8 8", "4 4 4 4 4 4 4 4", "0 0 0 0 0 0 0 0")
        private val knightT = table("-50 -40 -30 -30 -30 -30 -40 -50", "-40 -20 0 0 0 0 -20 -40", "-30 0 10 15 15 10 0 -30", "-30 5 15 20 20 15 5 -30", "-30 0 15 20 20 15 0 -30", "-30 5 10 15 15 10 5 -30", "-40 -20 0 5 5 0 -20 -40", "-50 -40 -30 -30 -30 -30 -40 -50")
        private val bishopT = table("-20 -10 -10 -10 -10 -10 -10 -20", "-10 0 0 0 0 0 0 -10", "-10 0 5 10 10 5 0 -10", "-10 5 5 10 10 5 5 -10", "-10 0 10 10 10 10 0 -10", "-10 10 10 10 10 10 10 -10", "-10 8 0 0 0 0 8 -10", "-20 -10 -18 -10 -10 -18 -10 -20")
        private val rookT = table("0 0 0 0 0 0 0 0", "5 12 12 12 12 12 12 5", "-5 0 0 0 0 0 0 -5", "-5 0 0 0 0 0 0 -5", "-5 0 0 0 0 0 0 -5", "-5 0 0 0 0 0 0 -5", "-5 0 0 0 0 0 0 -5", "0 0 2 7 7 2 0 0")
        private val queenT = table("-20 -10 -10 -5 -5 -10 -10 -20", "-10 0 0 0 0 0 0 -10", "-10 0 5 5 5 5 0 -10", "-5 0 5 5 5 5 0 -5", "0 0 5 5 5 5 0 -5", "-10 5 5 5 5 5 0 -10", "-10 0 5 0 0 0 0 -10", "-20 -10 -10 -5 -5 -10 -10 -20")
        private val kingMg = table("-30 -40 -40 -50 -50 -40 -40 -30", "-30 -40 -40 -50 -50 -40 -40 -30", "-30 -40 -40 -50 -50 -40 -40 -30", "-30 -40 -40 -50 -50 -40 -40 -30", "-20 -30 -30 -40 -40 -30 -30 -20", "-10 -20 -20 -20 -20 -20 -20 -10", "15 15 -5 -15 -15 -5 15 15", "15 30 12 -5 0 5 34 18")
        private val kingEg = table("-50 -40 -30 -20 -20 -30 -40 -50", "-30 -20 -10 0 0 -10 -20 -30", "-30 -10 20 30 30 20 -10 -30", "-30 -10 30 40 40 30 -10 -30", "-30 -10 30 40 40 30 -10 -30", "-30 -10 20 30 30 20 -10 -30", "-30 -30 0 0 0 0 -30 -30", "-50 -30 -30 -30 -30 -30 -30 -50")
        val worth = intArrayOf(0, 100, 325, 335, 500, 975, 0)
        private val worthEg = intArrayOf(0, 110, 300, 325, 530, 980, 0)
        private fun spread(t: List<List<Int>>, w: IntArray) = IntArray(8 * 128).also { for (p in 1..6) for (s in 0..127) if (s and 0x88 == 0) it[p * 128 + s] = w[p] + t[p - 1][(s shr 4) * 8 + (s and 7)] }
        private val mgTable = spread(listOf(pawnMg, knightT, bishopT, rookT, queenT, kingMg), worth)
        private val egTable = spread(listOf(pawnEg, knightT, bishopT, rookT, queenT, kingEg), worthEg)
    }
}

/** Looks for a good move. Deeper and wider with more time; calm and wrong on purpose when told to be. */
class ChessMind(private val b: ChessBoard, private val clock: SearchClock) {
    private val buf = IntArray(256 * 80); private val rank = IntArray(256 * 80)
    private val killers = IntArray(160); private val history = IntArray(16 * 128)
    private val size = 1 shl 16; private val tKey = LongArray(size); private val tData = IntArray(size); private val tMove = IntArray(size)
    var nodes = 0; private set
    var depthDone = 0; private set
    private var out = false

    fun best(depth: Int): Int {
        val roots = legal(b).toMutableList(); if (roots.isEmpty()) return 0; if (roots.size == 1) return roots[0]
        var best = roots[0]
        for (d in 1..depth) {
            var alpha = -INF; var top = 0
            for ((i, m) in roots.withIndex()) {
                b.make(m)
                val v = if (i == 0) -look(d - 1, -INF, INF, 1) else { val t = -look(d - 1, -alpha - 1, -alpha, 1); if (t > alpha && !out) -look(d - 1, -INF, -alpha, 1) else t }
                b.back(); if (out) break
                if (v > alpha) { alpha = v; top = m }
            }
            if (top != 0 && (!out || alpha > -INF)) { if (!out || roots[0] == best) best = top; roots.remove(top); roots.add(0, top) }
            if (out) break
            depthDone = d; if (abs(alpha) > MATE - 200 || clock.spent * 5 / 2 > limit) break
        }
        return best
    }
    var limit = 800L

    /** The worth of every move on its own, for the weaker players. [calm]: look at captures at the end of each line. */
    fun all(depth: Int, calm: Boolean): List<Pair<Int, Int>> = legal(b).map { m -> b.make(m); val v = if (depth <= 1 && !calm) -b.value() else -look(depth - 1, -INF, INF, 1); b.back(); m to v }

    private fun look(depth0: Int, alpha0: Int, beta: Int, ply: Int): Int {
        if (nodes and 1023 == 0 && clock.late()) out = true
        if (out) return 0
        nodes++
        if (b.half >= 100 || b.seen(1) > 0 || (b.heavy() <= 2 && b.tooFew())) return 0
        val check = b.inCheck(); var depth = if (check) depth0 + 1 else depth0
        if (depth <= 0 || ply >= 60) return calm(alpha0, beta, ply)
        var alpha = alpha0; val slot = (b.key xor (b.key ushr 32)).toInt() and (size - 1); var first = 0
        if (tKey[slot] == b.key) {
            first = tMove[slot]; val data = tData[slot]; val v = fromTable((data shr 10) - 40000, ply); val kind = data and 3
            if ((data shr 2) and 255 >= depth) { if (kind == 0) return v; if (kind == 1 && v >= beta) return v; if (kind == 2 && v <= alpha) return v }
        } else if (depth > 5) depth--
        if (!check && depth >= 3 && beta - alpha0 == 1 && b.bigPieces(b.white) && b.value() >= beta) { b.pass(); val v = -look(depth - 3, -beta, -beta + 1, ply + 1); b.unpass(); if (out) return 0; if (v >= beta) return beta }
        val at = ply * 256; val n = b.moves(buf, at); order(at, n, first, ply)
        var best = -INF; var move = 0; var done = 0
        for (i in at until n) {
            val m = pickNext(i, n); val quiet = b.sq[(m shr 7) and 127] == 0 && m shr 14 == 0
            if (!b.make(m)) continue
            done++
            val v = if (done == 1) -look(depth - 1, -beta, -alpha, ply + 1) else {
                val less = if (quiet && depth >= 3 && done > 4 && !check && !b.inCheck()) (if (done > 12) 2 else 1) else 0
                var t = -look(depth - 1 - less, -alpha - 1, -alpha, ply + 1)
                if (t > alpha && less > 0) t = -look(depth - 1, -alpha - 1, -alpha, ply + 1)
                if (t > alpha && t < beta) -look(depth - 1, -beta, -alpha, ply + 1) else t
            }
            b.back(); if (out) return 0
            if (v > best) { best = v; move = m; if (v > alpha) alpha = v }
            if (alpha >= beta) { if (quiet) { if (killers[ply * 2] != m) { killers[ply * 2 + 1] = killers[ply * 2]; killers[ply * 2] = m }; val h = b.sq[m and 127] * 128 + ((m shr 7) and 127); history[h] = (history[h] + depth * depth).coerceAtMost(60000) }; break }
        }
        if (done == 0) return if (check) -MATE + ply else 0
        tKey[slot] = b.key; tMove[slot] = move; tData[slot] = ((toTable(best, ply) + 40000) shl 10) or (depth.coerceAtMost(255) shl 2) or (if (best >= beta) 1 else if (best > alpha0) 0 else 2)
        return best
    }

    private fun calm(alpha0: Int, beta: Int, ply: Int): Int {
        nodes++
        val stand = b.value(); if (stand >= beta || ply >= 76) return stand
        var alpha = maxOf(alpha0, stand); val at = ply * 256; val n = b.moves(buf, at, takesOnly = true); order(at, n, 0, ply)
        var best = stand
        for (i in at until n) {
            val m = pickNext(i, n); val hit = b.sq[(m shr 7) and 127] and 7
            if (stand + ChessBoard.worth[hit] + (if (m shr 14 != 0) 800 else 0) + 120 < alpha) continue
            if (!b.make(m)) continue
            val v = -calm(-beta, -alpha, ply + 1); b.back()
            if (v > best) { best = v; if (v > alpha) alpha = v; if (alpha >= beta) break }
        }
        return best
    }

    private fun order(at: Int, n: Int, first: Int, ply: Int) {
        for (i in at until n) { val m = buf[i]; val p = b.sq[m and 127]; val to = (m shr 7) and 127; val hit = b.sq[to] and 7
            rank[i] = if (m == first) 1 shl 28 else if (hit != 0 || m shr 14 != 0) (1 shl 20) + ChessBoard.worth[hit] * 16 - (p and 7) + (m shr 14) * 900 else if (ply < 80 && m == killers[ply * 2]) 90000 else if (ply < 80 && m == killers[ply * 2 + 1]) 80000 else history[p * 128 + to] }
    }
    private fun pickNext(i: Int, n: Int): Int { var k = i; for (j in i + 1 until n) if (rank[j] > rank[k]) k = j; if (k != i) { val a = buf[i]; buf[i] = buf[k]; buf[k] = a; val r = rank[i]; rank[i] = rank[k]; rank[k] = r }; return buf[i] }
    private fun toTable(v: Int, ply: Int) = if (v > MATE - 200) v + ply else if (v < -MATE + 200) v - ply else v
    private fun fromTable(v: Int, ply: Int) = if (v > MATE - 200) v - ply else if (v < -MATE + 200) v + ply else v

    companion object {
        const val INF = 32000; const val MATE = 30000
        fun legal(b: ChessBoard): List<Int> { val buf = IntArray(256); val n = b.moves(buf, 0); return (0 until n).map { buf[it] }.filter { m -> b.make(m).also { if (it) b.back() } } }
    }
}

object Chess {
    fun squareName(s: Int) = "${'a' + s % 8}${s / 8 + 1}"
    private fun inner(m: Int) = wide(m and 63) or (wide((m shr 6) and 63) shl 7) or ((m shr 12) shl 14)
    private fun outer(m: Int) = flat(m and 127) or (flat((m shr 7) and 127) shl 6) or ((m shr 14) shl 12)
    private fun wide(s: Int) = (s / 8) * 16 + s % 8
    private fun flat(s: Int) = (s shr 4) * 8 + (s and 7)
    fun from(m: Int) = m and 63
    fun to(m: Int) = (m shr 6) and 63
    fun promo(m: Int) = m shr 12

    fun board(moves: List<Int>): ChessBoard = ChessBoard().also { b -> for (m in moves) b.make(inner(m)) }
    /** The 64 squares from a1 to h8: 0 empty, 1..6 white pawn knight bishop rook queen king, 9..14 black. */
    fun squares(b: ChessBoard): List<Int> = List(64) { b.sq[wide(it)] }
    fun whiteToMove(s: ChessState) = s.moves.size % 2 == 0
    fun legal(b: ChessBoard): List<Int> = ChessMind.legal(b).map(::outer)

    fun ended(b: ChessBoard): ChessEnd? {
        if (ChessMind.legal(b).isEmpty()) return if (b.inCheck()) ChessEnd.MATE else ChessEnd.STALEMATE
        return if (b.tooFew()) ChessEnd.MATERIAL else if (b.half >= 100) ChessEnd.FIFTY else if (b.seen(2) >= 2) ChessEnd.REPETITION else null
    }

    /** How the computer plays at a level: the chance of a careless move, how unsure it is, how far it looks, and for how long. */
    class Plan(val careless: Float, val unsure: Int, val depth: Int, val ms: Int, val calm: Boolean, val book: Boolean)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .60f, 3 to .45f, 6 to .30f, 10 to .18f, 15 to .08f, 20 to .03f, 25 to 0f),
        unsure = rise(level, 1 to 200f, 5 to 140f, 10 to 90f, 15 to 55f, 20 to 30f, 26 to 10f, 30 to 0f).toInt(),
        depth = when { level <= 5 -> 1; level <= 10 -> 2; level <= 18 -> 3; level <= 24 -> 4; level <= 30 -> 5; level <= 35 -> 6; level <= 40 -> 8; else -> 30 },
        ms = rise(level, 1 to 250f, 20 to 450f, 40 to 700f, 60 to 850f).toInt(), calm = level >= 4, book = level >= 8
    )

    /** The computer's move. Knows nothing the player cannot see. */
    fun think(s: ChessState, strength: Int = s.strength, stop: () -> Boolean = { false }): Int {
        val b = board(s.moves); val legal = ChessMind.legal(b); val rng = Random(s.seed * 7919 + s.moves.size * 104729); val p = plan(strength)
        if (p.book) ChessBook.next(s.moves, rng)?.let { m -> if (inner(m) in legal) return m }
        if (rng.nextFloat() < p.careless) return outer(legal[rng.nextInt(legal.size)])
        val mind = ChessMind(b, SearchClock(p.ms, stop)).also { it.limit = p.ms.toLong() }
        if (p.unsure == 0) return outer(mind.best(p.depth))
        val all = mind.all(p.depth.coerceAtMost(3), p.calm)
        if (all.isEmpty()) return 0
        if (p.depth > 3) { val good = mind.best(p.depth); if (rng.nextFloat() > p.unsure / 60f) return outer(good) }
        return outer(all.maxBy { (_, v) -> v + (rng.nextFloat() + rng.nextFloat() - 1f) * p.unsure * 1.6f }.first)
    }
    fun hint(s: ChessState, stop: () -> Boolean = { false }): Int = ChessMind(board(s.moves), SearchClock(650, stop)).also { it.limit = 650 }.best(30).let(::outer)

    fun play(s: ChessState, m: Int) = s.copy(moves = s.moves + m)
    /** Takes back your last move and the answer to it. */
    fun undo(s: ChessState): ChessState {
        if (s.friend) return s.copy(moves = s.moves.dropLast(1))
        val mine = if (s.white) 0 else 1; var n = s.moves.size - 1
        while (n >= 0 && n % 2 != mine) n--
        return if (n < 0) s else s.copy(moves = s.moves.take(n), helps = s.helps + 1)
    }
    fun canUndo(s: ChessState) = if (s.friend) s.moves.isNotEmpty() else s.moves.size > (if (s.white) 0 else 1)
    /** The level opens with the player as white, then the colours take turns. */
    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false) = ChessState(level, white = friend || level % 2 == 1 || level == 2, seed = seed, endless = endless, friend = friend)
    fun next(s: ChessState, tally: Tally, youWon: Boolean?, seed: Int) = ChessState(
        s.level, white = if (s.friend) true else !s.white, seed = seed, tally = tally, endless = s.endless, friend = s.friend,
        strength = when (youWon) { true -> s.strength + if (s.helps == 0 && s.moves.size < 90) 2 else 1; false -> (s.strength - 1).coerceAtLeast(1); null -> s.strength })
    fun stars(s: ChessState) = when { s.helps == 0 -> 3; s.helps <= 3 -> 2; else -> 1 }
    fun score(s: ChessState, level: Int = s.level) = 200 + level * 50 + (60 - s.moves.size / 2).coerceAtLeast(0) * 5 - s.helps.coerceAtMost(8) * 20
}

/** Well-trodden openings, so strong games start in a sensible and varied way. */
object ChessBook {
    private val lines = """
e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6
e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3 d7d6 e1g1 e8g8
e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8e7 e1g1 e8g8
e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6 b1c3 f8b4
e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4 d2d4 d6d5 f1d3
e2e4 e7e5 b1c3 g8f6 f2f4 d7d5
e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6 c1e3 e7e5
e2e4 c7c5 g1f3 b8c6 d2d4 c5d4 f3d4 g8f6 b1c3 e7e5
e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 a7a6 f1d3 g8f6
e2e4 c7c5 c2c3 g8f6 e4e5 f6d5 d2d4 c5d4 g1f3
e2e4 e7e6 d2d4 d7d5 b1c3 g8f6 c1g5 f8e7 e4e5 f6d7
e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3
e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5 e4g3 f5g6
e2e4 c7c6 d2d4 d7d5 e4e5 c8f5 g1f3 e7e6
e2e4 d7d5 e4d5 d8d5 b1c3 d5a5 d2d4 g8f6 g1f3
e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 g1f3 f8g7
d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5 f8e7 e2e3 e8g8 g1f3
d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5
d2d4 d7d5 c2c4 d5c4 g1f3 g8f6 e2e3 e7e6 f1c4 c7c5
d2d4 d7d5 g1f3 g8f6 c1f4 e7e6 e2e3 f8d6
d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2 e7e5
d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 e2e3 e8g8 f1d3 d7d5
d2d4 g8f6 c2c4 e7e6 g1f3 b7b6 g2g3 c8b7 f1g2 f8e7
d2d4 f7f5 g2g3 g8f6 f1g2 e7e6
c2c4 e7e5 b1c3 g8f6 g1f3 b8c6 g2g3
c2c4 c7c5 g1f3 g8f6 b1c3 b8c6
g1f3 d7d5 g2g3 g8f6 f1g2 e7e6 e1g1 f8e7 d2d3
""".trim().lines().map { l -> l.split(" ").map { m -> (m[0] - 'a') + (m[1] - '1') * 8 + ((m[2] - 'a') + (m[3] - '1') * 8) * 64 } }

    fun next(moves: List<Int>, rng: Random): Int? = lines.filter { it.size > moves.size && it.subList(0, moves.size) == moves }.map { it[moves.size] }.let { if (it.isEmpty()) null else it[rng.nextInt(it.size)] }
    val allLines: List<List<Int>> get() = lines
}
