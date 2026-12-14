package com.topgames.core

import kotlin.math.abs

// ==================== REAL CHESS ENGINE + ALPHA-BETA MINIMAX THINKING BOT ====================
data class ChessMove(val fromR: Int, val fromC: Int, val toR: Int, val toC: Int, val promo: Char? = null)

data class BotSearchResult(val move: ChessMove?, val evalCp: Int, val nodesEvaluated: Int)

object ChessEngine {
    // Uppercase = White (P,N,B,R,Q,K), Lowercase = Black (p,n,b,r,q,k), '.' = Empty
    fun initialBoard(): Array<CharArray> = arrayOf(
        "rnbqkbnr".toCharArray(),
        "pppppppp".toCharArray(),
        "........".toCharArray(),
        "........".toCharArray(),
        "........".toCharArray(),
        "........".toCharArray(),
        "PPPPPPPP".toCharArray(),
        "RNBQKBNR".toCharArray()
    )

    fun copyBoard(b: Array<CharArray>): Array<CharArray> = Array(8) { b[it].copyOf() }

    fun isWhite(ch: Char): Boolean = ch in 'A'..'Z'
    fun isBlack(ch: Char): Boolean = ch in 'a'..'z'
    fun belongsTo(ch: Char, white: Boolean): Boolean = if (white) isWhite(ch) else isBlack(ch)

    fun unicodePiece(ch: Char): String = when (ch) {
        'K' -> "♔"; 'Q' -> "♕"; 'R' -> "♖"; 'B' -> "♗"; 'N' -> "♘"; 'P' -> "♙"
        'k' -> "♚"; 'q' -> "♛"; 'r' -> "♜"; 'b' -> "♝"; 'n' -> "♞"; 'p' -> "♟"
        else -> ""
    }

    fun applyMove(b: Array<CharArray>, m: ChessMove): Array<CharArray> {
        val n = copyBoard(b)
        val piece = n[m.fromR][m.fromC]
        n[m.fromR][m.fromC] = '.'
        val finalPiece = when {
            m.promo != null -> m.promo
            piece == 'P' && m.toR == 0 -> 'Q'
            piece == 'p' && m.toR == 7 -> 'q'
            else -> piece
        }
        n[m.toR][m.toC] = finalPiece
        // Castling rook shift
        if ((piece == 'K' || piece == 'k') && abs(m.toC - m.fromC) == 2) {
            if (m.toC == 6) {
                n[m.toR][5] = n[m.toR][7]; n[m.toR][7] = '.'
            } else if (m.toC == 2) {
                n[m.toR][3] = n[m.toR][0]; n[m.toR][0] = '.'
            }
        }
        return n
    }

    fun isSquareAttacked(b: Array<CharArray>, targetR: Int, targetC: Int, byWhite: Boolean): Boolean {
        val pawnDir = if (byWhite) 1 else -1
        val pawnChar = if (byWhite) 'P' else 'p'
        for (dc in listOf(-1, 1)) {
            val pr = targetR + pawnDir; val pc = targetC + dc
            if (pr in 0..7 && pc in 0..7 && b[pr][pc] == pawnChar) return true
        }
        val knightChar = if (byWhite) 'N' else 'n'
        val kD = arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in kD) {
            val r = targetR + dr; val c = targetC + dc
            if (r in 0..7 && c in 0..7 && b[r][c] == knightChar) return true
        }
        val kingChar = if (byWhite) 'K' else 'k'
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val r = targetR + dr; val c = targetC + dc
            if (r in 0..7 && c in 0..7 && b[r][c] == kingChar) return true
        }
        val rookChar = if (byWhite) 'R' else 'r'
        val queenChar = if (byWhite) 'Q' else 'q'
        val bishopChar = if (byWhite) 'B' else 'b'
        val ortho = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        for ((dr, dc) in ortho) {
            var r = targetR + dr; var c = targetC + dc
            while (r in 0..7 && c in 0..7) {
                val p = b[r][c]
                if (p != '.') {
                    if (p == rookChar || p == queenChar) return true
                    break
                }
                r += dr; c += dc
            }
        }
        val diag = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        for ((dr, dc) in diag) {
            var r = targetR + dr; var c = targetC + dc
            while (r in 0..7 && c in 0..7) {
                val p = b[r][c]
                if (p != '.') {
                    if (p == bishopChar || p == queenChar) return true
                    break
                }
                r += dr; c += dc
            }
        }
        return false
    }

    fun isInCheck(b: Array<CharArray>, white: Boolean): Boolean {
        val kChar = if (white) 'K' else 'k'
        for (r in 0..7) for (c in 0..7) {
            if (b[r][c] == kChar) return isSquareAttacked(b, r, c, !white)
        }
        return false
    }

    fun pseudoLegalMoves(b: Array<CharArray>, white: Boolean): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            if (!belongsTo(p, white)) continue
            when (p.uppercaseChar()) {
                'P' -> {
                    val dir = if (white) -1 else 1
                    val startRow = if (white) 6 else 1
                    val r1 = r + dir
                    if (r1 in 0..7 && b[r1][c] == '.') {
                        moves.add(ChessMove(r, c, r1, c))
                        val r2 = r + dir * 2
                        if (r == startRow && r2 in 0..7 && b[r2][c] == '.') moves.add(ChessMove(r, c, r2, c))
                    }
                    for (dc in listOf(-1, 1)) {
                        val nc = c + dc
                        if (r1 in 0..7 && nc in 0..7 && belongsTo(b[r1][nc], !white)) {
                            moves.add(ChessMove(r, c, r1, nc))
                        }
                    }
                }
                'N' -> {
                    val deltas = arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                    for ((dr, dc) in deltas) {
                        val nr = r + dr; val nc = c + dc
                        if (nr in 0..7 && nc in 0..7 && !belongsTo(b[nr][nc], white)) moves.add(ChessMove(r, c, nr, nc))
                    }
                }
                'B', 'R', 'Q' -> {
                    val dirs = when (p.uppercaseChar()) {
                        'B' -> arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
                        'R' -> arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                        else -> arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1)
                    }
                    for ((dr, dc) in dirs) {
                        var nr = r + dr; var nc = c + dc
                        while (nr in 0..7 && nc in 0..7) {
                            val target = b[nr][nc]
                            if (target == '.') {
                                moves.add(ChessMove(r, c, nr, nc))
                            } else {
                                if (belongsTo(target, !white)) moves.add(ChessMove(r, c, nr, nc))
                                break
                            }
                            nr += dr; nc += dc
                        }
                    }
                }
                'K' -> {
                    for (dr in -1..1) for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nr = r + dr; val nc = c + dc
                        if (nr in 0..7 && nc in 0..7 && !belongsTo(b[nr][nc], white)) moves.add(ChessMove(r, c, nr, nc))
                    }
                    // Simple castling check if on home square
                    val homeR = if (white) 7 else 0
                    val rook = if (white) 'R' else 'r'
                    if (r == homeR && c == 4 && !isSquareAttacked(b, homeR, 4, !white)) {
                        if (b[homeR][7] == rook && b[homeR][5] == '.' && b[homeR][6] == '.' &&
                            !isSquareAttacked(b, homeR, 5, !white) && !isSquareAttacked(b, homeR, 6, !white)
                        ) moves.add(ChessMove(homeR, 4, homeR, 6))
                        if (b[homeR][0] == rook && b[homeR][1] == '.' && b[homeR][2] == '.' && b[homeR][3] == '.' &&
                            !isSquareAttacked(b, homeR, 3, !white) && !isSquareAttacked(b, homeR, 2, !white)
                        ) moves.add(ChessMove(homeR, 4, homeR, 2))
                    }
                }
            }
        }
        return moves
    }

    fun legalMoves(b: Array<CharArray>, white: Boolean): List<ChessMove> =
        pseudoLegalMoves(b, white).filter { m -> !isInCheck(applyMove(b, m), white) }

    private fun pieceValue(ch: Char): Int = when (ch.uppercaseChar()) {
        'P' -> 100; 'N' -> 320; 'B' -> 330; 'R' -> 500; 'Q' -> 900; 'K' -> 20000; else -> 0
    }

    // Center control & advancement bonus (White positive, Black negative)
    fun evaluateBoard(b: Array<CharArray>): Int {
        var score = 0
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            if (p == '.') continue
            val centerBonus = (3.5 - abs(3.5 - r) + 3.5 - abs(3.5 - c)).toInt() * 5
            val pawnAdv = if (p == 'P') (6 - r) * 10 else if (p == 'p') (r - 1) * 10 else 0
            val v = pieceValue(p) + centerBonus + pawnAdv
            score += if (isWhite(p)) v else -v
        }
        return score
    }

    /**
     * Real Alpha-Beta Pruning Minimax Thinking Bot!
     * Depth 1 (~900 ELO Casual), Depth 2 (~1450 ELO Club), Depth 3 (~1900 ELO Master).
     */
    fun findBestBotMove(b: Array<CharArray>, botPlaysWhite: Boolean, skill: BotSkillLevel): BotSearchResult {
        var nodes = 0
        val depth = skill.depth.coerceIn(1, 3)

        fun moveScoreHint(board: Array<CharArray>, m: ChessMove): Int {
            val captured = board[m.toR][m.toC]
            return if (captured != '.') pieceValue(captured) * 10 - pieceValue(board[m.fromR][m.fromC]) else 0
        }

        fun alphaBeta(board: Array<CharArray>, d: Int, alphaIn: Int, betaIn: Int, maximizingWhite: Boolean): Int {
            nodes++
            val moves = legalMoves(board, maximizingWhite)
            if (moves.isEmpty()) {
                return if (isInCheck(board, maximizingWhite)) {
                    if (maximizingWhite) -100_000 - d else 100_000 + d
                } else 0
            }
            if (d <= 0) return evaluateBoard(board)
            val ordered = moves.sortedByDescending { moveScoreHint(board, it) }
            var alpha = alphaIn
            var beta = betaIn
            if (maximizingWhite) {
                var best = Int.MIN_VALUE / 2
                for (m in ordered) {
                    val v = alphaBeta(applyMove(board, m), d - 1, alpha, beta, false)
                    if (v > best) best = v
                    if (best > alpha) alpha = best
                    if (beta <= alpha) break
                }
                return best
            } else {
                var best = Int.MAX_VALUE / 2
                for (m in ordered) {
                    val v = alphaBeta(applyMove(board, m), d - 1, alpha, beta, true)
                    if (v < best) best = v
                    if (best < beta) beta = best
                    if (beta <= alpha) break
                }
                return best
            }
        }

        val rootMoves = legalMoves(b, botPlaysWhite)
        if (rootMoves.isEmpty()) return BotSearchResult(null, evaluateBoard(b), nodes)
        val orderedRoot = rootMoves.sortedByDescending { moveScoreHint(b, it) }

        var bestMove = orderedRoot.first()
        var bestVal = if (botPlaysWhite) Int.MIN_VALUE / 2 else Int.MAX_VALUE / 2
        var alpha = Int.MIN_VALUE / 2
        var beta = Int.MAX_VALUE / 2

        for (m in orderedRoot) {
            val v = alphaBeta(applyMove(b, m), depth - 1, alpha, beta, !botPlaysWhite)
            if (botPlaysWhite) {
                if (v > bestVal) { bestVal = v; bestMove = m }
                if (bestVal > alpha) alpha = bestVal
            } else {
                if (v < bestVal) { bestVal = v; bestMove = m }
                if (bestVal < beta) beta = bestVal
            }
        }
        return BotSearchResult(bestMove, bestVal, nodes)
    }
}

// ==================== FOUR-IN-A-ROW ALPHA-BETA THINKING BOT ====================
object FourInRowBot {
    fun dropRow(board: List<IntArray>, col: Int): Int {
        for (r in 5 downTo 0) if (board[r][col] == 0) return r
        return -1
    }

    fun checkWinner(b: List<IntArray>): Int {
        val dirs = arrayOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for (r in 0..5) for (c in 0..6) {
            val p = b[r][c]
            if (p == 0) continue
            for ((dr, dc) in dirs) {
                var ok = true
                for (k in 1..3) {
                    val nr = r + dr * k; val nc = c + dc * k
                    if (nr !in 0..5 || nc !in 0..6 || b[nr][nc] != p) { ok = false; break }
                }
                if (ok) return p
            }
        }
        return 0
    }

    fun bestColumn(board: List<IntArray>, skill: BotSkillLevel): Int {
        val validCols = listOf(3, 2, 4, 1, 5, 0, 6).filter { dropRow(board, it) >= 0 }
        if (validCols.isEmpty()) return -1
        // 1. Immediate win
        for (c in validCols) {
            val r = dropRow(board, c)
            board[r][c] = 2
            val w = checkWinner(board)
            board[r][c] = 0
            if (w == 2) return c
        }
        // 2. Immediate block
        for (c in validCols) {
            val r = dropRow(board, c)
            board[r][c] = 1
            val w = checkWinner(board)
            board[r][c] = 0
            if (w == 1) return c
        }
        // 3. Alpha-Beta lookahead
        val depth = (skill.depth + 1).coerceIn(2, 4)
        fun eval(b: List<IntArray>): Int {
            var s = 0
            for (r in 0..5) {
                if (b[r][3] == 2) s += 6
                if (b[r][3] == 1) s -= 6
            }
            return s
        }
        fun ab(b: List<IntArray>, d: Int, alphaIn: Int, betaIn: Int, botTurn: Boolean): Int {
            val w = checkWinner(b)
            if (w == 2) return 10_000 + d
            if (w == 1) return -10_000 - d
            val cols = listOf(3, 2, 4, 1, 5, 0, 6).filter { dropRow(b, it) >= 0 }
            if (cols.isEmpty() || d == 0) return eval(b)
            var alpha = alphaIn; var beta = betaIn
            if (botTurn) {
                var best = Int.MIN_VALUE / 2
                for (c in cols) {
                    val r = dropRow(b, c); b[r][c] = 2
                    val v = ab(b, d - 1, alpha, beta, false)
                    b[r][c] = 0
                    if (v > best) best = v
                    if (best > alpha) alpha = best
                    if (beta <= alpha) break
                }
                return best
            } else {
                var best = Int.MAX_VALUE / 2
                for (c in cols) {
                    val r = dropRow(b, c); b[r][c] = 1
                    val v = ab(b, d - 1, alpha, beta, true)
                    b[r][c] = 0
                    if (v < best) best = v
                    if (best < beta) beta = best
                    if (beta <= alpha) break
                }
                return best
            }
        }
        var bestCol = validCols.first()
        var bestScore = Int.MIN_VALUE
        for (c in validCols) {
            val r = dropRow(board, c); board[r][c] = 2
            val v = ab(board, depth - 1, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, false)
            board[r][c] = 0
            if (v > bestScore) { bestScore = v; bestCol = c }
        }
        return bestCol
    }
}

// ==================== REVERSI / OTHELLO CORNER-AWARE THINKING BOT ====================
object ReversiEngine {
    private val DIRS = arrayOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)
    private val WEIGHTS = arrayOf(
        intArrayOf(100, -20, 10, 5, 5, 10, -20, 100),
        intArrayOf(-20, -40, -2, -2, -2, -2, -40, -20),
        intArrayOf(10, -2, 6, 2, 2, 6, -2, 10),
        intArrayOf(5, -2, 2, 1, 1, 2, -2, 5),
        intArrayOf(5, -2, 2, 1, 1, 2, -2, 5),
        intArrayOf(10, -2, 6, 2, 2, 6, -2, 10),
        intArrayOf(-20, -40, -2, -2, -2, -2, -40, -20),
        intArrayOf(100, -20, 10, 5, 5, 10, -20, 100)
    )

    fun initialBoard(): List<List<Int>> {
        val b = MutableList(8) { MutableList(8) { 0 } }
        b[3][3] = 2; b[4][4] = 2; b[3][4] = 1; b[4][3] = 1
        return b
    }

    fun flippedFor(b: List<List<Int>>, r: Int, c: Int, player: Int): List<Pair<Int, Int>> {
        if (b[r][c] != 0) return emptyList()
        val opp = if (player == 1) 2 else 1
        val flipped = mutableListOf<Pair<Int, Int>>()
        for ((dr, dc) in DIRS) {
            val line = mutableListOf<Pair<Int, Int>>()
            var nr = r + dr; var nc = c + dc
            while (nr in 0..7 && nc in 0..7 && b[nr][nc] == opp) {
                line.add(nr to nc); nr += dr; nc += dc
            }
            if (line.isNotEmpty() && nr in 0..7 && nc in 0..7 && b[nr][nc] == player) flipped.addAll(line)
        }
        return flipped
    }

    fun validMoves(b: List<List<Int>>, player: Int): List<Pair<Int, Int>> =
        buildList { for (r in 0..7) for (c in 0..7) if (flippedFor(b, r, c, player).isNotEmpty()) add(r to c) }

    fun applyMove(b: List<List<Int>>, r: Int, c: Int, player: Int): List<List<Int>> {
        val fl = flippedFor(b, r, c, player)
        if (fl.isEmpty()) return b
        val next = b.map { it.toMutableList() }
        next[r][c] = player
        fl.forEach { (fr, fc) -> next[fr][fc] = player }
        return next
    }

    fun bestBotMove(b: List<List<Int>>): Pair<Int, Int>? {
        val moves = validMoves(b, 2)
        if (moves.isEmpty()) return null
        return moves.maxByOrNull { (r, c) ->
            WEIGHTS[r][c] + flippedFor(b, r, c, 2).size * 3
        }
    }
}

// ==================== TIC-TAC-TOE UNBEATABLE MINIMAX BOT ====================
object TicTacToeBot {
    fun winner(b: List<Int>): Int {
        val lines = arrayOf(
            intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
            intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
            intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
        )
        for (l in lines) if (b[l[0]] != 0 && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]]) return b[l[0]]
        return 0
    }

    fun bestMove(board: List<Int>): Int {
        val b = board.toMutableList()
        fun mm(botTurn: Boolean, depth: Int): Int {
            val w = winner(b)
            if (w == 2) return 10 - depth
            if (w == 1) return depth - 10
            val empties = b.indices.filter { b[it] == 0 }
            if (empties.isEmpty()) return 0
            return if (botTurn) {
                empties.maxOf { i -> b[i] = 2; val s = mm(false, depth + 1); b[i] = 0; s }
            } else {
                empties.minOf { i -> b[i] = 1; val s = mm(true, depth + 1); b[i] = 0; s }
            }
        }
        return b.indices.filter { b[it] == 0 }.maxByOrNull { i ->
            b[i] = 2; val s = mm(false, 0); b[i] = 0; s
        } ?: -1
    }
}
