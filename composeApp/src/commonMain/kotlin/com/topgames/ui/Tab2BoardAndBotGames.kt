package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

// ==================== #11 CHESS VS THINKING BOT (REAL ALPHA-BETA MINIMAX + 2P) ====================
@Composable
fun ChessBotGame(state: TopGamesUiState, store: TopGamesStore) {
    val botSkill = BotSkillLevel.fromId(state.config.botSkillId)
    var vsBot by remember { mutableStateOf(true) }
    var board by remember { mutableStateOf(ChessEngine.initialBoard()) }
    var history by remember { mutableStateOf<List<Array<CharArray>>>(emptyList()) }
    var whiteTurn by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastMove by remember { mutableStateOf<ChessMove?>(null) }
    var botThinking by remember { mutableStateOf(false) }
    var botNote by remember { mutableStateOf("Your move (White). Tap any white piece.") }
    var gameEnded by remember { mutableStateOf(false) }

    val legalAll = remember(board, whiteTurn) { ChessEngine.legalMoves(board, whiteTurn) }
    val selectedMoves = remember(legalAll, selected) {
        val sel = selected ?: return@remember emptyList()
        legalAll.filter { it.fromR == sel.first && it.fromC == sel.second }
    }
    val inCheck = remember(board, whiteTurn) { ChessEngine.isInCheck(board, whiteTurn) }

    LaunchedEffect(board, whiteTurn, vsBot) {
        if (legalAll.isEmpty() && !gameEnded) {
            gameEnded = true
            if (inCheck) {
                val winnerText = if (whiteTurn) "Black (Bot)" else "White (You)"
                botNote = "Checkmate! $winnerText wins!"
                if (!whiteTurn) store.recordWin(GameId.CHESS_BOT, 500 + botSkill.depth * 150, "Checkmate vs ${botSkill.label} Bot!")
                else store.playError()
            } else {
                botNote = "Stalemate — Draw!"
            }
            return@LaunchedEffect
        }
        if (vsBot && !whiteTurn && !gameEnded) {
            botThinking = true
            botNote = "Thinking Bot (${botSkill.label}) calculating…"
            delay(260L)
            val res = ChessEngine.findBestBotMove(board, botPlaysWhite = false, skill = botSkill)
            botThinking = false
            val m = res.move
            if (m != null) {
                history = history + listOf(ChessEngine.copyBoard(board))
                board = ChessEngine.applyMove(board, m)
                lastMove = m
                whiteTurn = true
                store.playClack()
                val files = "abcdefgh"
                val notation = "${files[m.fromC]}${8 - m.fromR}→${files[m.toC]}${8 - m.toR}"
                botNote = "Bot played $notation (${res.nodesEvaluated} positions analyzed)"
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = { vsBot = true; store.playTap() },
                shape = CircleShape,
                color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Thinking Bot (${botSkill.label})", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) } }
            Surface(
                onClick = { vsBot = false; store.playTap() },
                shape = CircleShape,
                color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) } }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (inCheck) VaultPalette.Coral.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (inCheck) VaultPalette.Coral else MaterialTheme.colorScheme.outline)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (inCheck && !gameEnded) "CHECK! $botNote" else botNote,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (inCheck) VaultPalette.Coral else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (botThinking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VaultPalette.Gold)
                }
            }
        }

        // Classic 8×8 Tournament Chessboard
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
                shadowElevation = 6.dp
            ) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            for (c in 0..7) {
                                val piece = board[r][c]
                                val isDark = (r + c) % 2 == 1
                                val isSel = selected == (r to c)
                                val targetMove = selectedMoves.firstOrNull { it.toR == r && it.toC == c }
                                val isLast = lastMove != null && ((lastMove!!.fromR == r && lastMove!!.fromC == c) || (lastMove!!.toR == r && lastMove!!.toC == c))
                                val bg = when {
                                    isSel -> VaultPalette.Gold.copy(alpha = 0.85f)
                                    isLast -> Color(0xFF84CC16).copy(alpha = 0.45f)
                                    isDark -> Color(0xFF476351)
                                    else -> Color(0xFFECEAD9)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(bg)
                                        .clickable(enabled = !botThinking && !gameEnded) {
                                            if (targetMove != null) {
                                                history = history + listOf(ChessEngine.copyBoard(board))
                                                board = ChessEngine.applyMove(board, targetMove)
                                                lastMove = targetMove
                                                selected = null
                                                whiteTurn = !whiteTurn
                                                store.playClack()
                                                if (!vsBot) botNote = if (whiteTurn) "White to move" else "Black to move"
                                            } else if (ChessEngine.belongsTo(piece, whiteTurn)) {
                                                selected = r to c
                                                store.playTap()
                                            } else {
                                                selected = null
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (piece != '.') {
                                        val isW = ChessEngine.isWhite(piece)
                                        Text(
                                            ChessEngine.unicodePiece(piece.lowercaseChar()),
                                            fontSize = 28.sp,
                                            color = if (isW) Color(0xFFFFFDF7) else Color(0xFF0F172A),
                                            fontWeight = FontWeight.Black,
                                            style = androidx.compose.ui.text.TextStyle(
                                                shadow = androidx.compose.ui.graphics.Shadow(
                                                    color = if (isW) Color(0xF00F172A) else Color(0x99FFFDF7),
                                                    offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
                                                    blurRadius = if (isW) 4.5f else 2.5f
                                                )
                                            )
                                        )
                                    }
                                    if (targetMove != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (piece != '.') 34.dp else 13.dp)
                                                .clip(CircleShape)
                                                .background(if (piece != '.') VaultPalette.Coral.copy(alpha = 0.35f) else Color(0xFF0F172A).copy(alpha = 0.35f))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val stepsBack = if (vsBot && history.size >= 2) 2 else 1
                    if (history.size >= stepsBack) {
                        board = history[history.size - stepsBack]
                        history = history.dropLast(stepsBack)
                        selected = null; lastMove = null; gameEnded = false; whiteTurn = true
                        botNote = "Move undone. Your turn!"
                    }
                },
                enabled = history.isNotEmpty() && !botThinking,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = {
                    if (!botThinking && !gameEnded) {
                        val hint = ChessEngine.findBestBotMove(board, whiteTurn, BotSkillLevel.CLUB)
                        hint.move?.let {
                            selected = it.fromR to it.fromC
                            botNote = "Hint: Highlighted strong piece!"
                            store.playGood()
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Bot Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = {
                    board = ChessEngine.initialBoard(); history = emptyList(); whiteTurn = true
                    selected = null; lastMove = null; gameEnded = false; botNote = "Fresh Chess game — White to move!"
                },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("New Game", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #12 CHECKERS / DRAUGHTS VS BOT ====================
@Composable
fun CheckersBotGame(state: TopGamesUiState, store: TopGamesStore) {
    // 0=empty, 1=White man, 2=White king, 3=Red/Bot man, 4=Red/Bot king
    fun startBoard(): List<List<Int>> {
        val b = MutableList(8) { MutableList(8) { 0 } }
        for (r in 0..2) for (c in 0..7) if ((r + c) % 2 == 1) b[r][c] = 3
        for (r in 5..7) for (c in 0..7) if ((r + c) % 2 == 1) b[r][c] = 1
        return b
    }

    var board by remember { mutableStateOf(startBoard()) }
    var playerTurn by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var status by remember { mutableStateOf("Your move (Ivory). Jump opponent pieces to capture!") }

    data class CMove(val fr: Int, val fc: Int, val tr: Int, val tc: Int, val capR: Int = -1, val capC: Int = -1)

    fun movesFor(b: List<List<Int>>, isPlayer: Boolean): List<CMove> {
        val captures = mutableListOf<CMove>()
        val slides = mutableListOf<CMove>()
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            val mine = if (isPlayer) (p == 1 || p == 2) else (p == 3 || p == 4)
            if (!mine) continue
            val isKing = p == 2 || p == 4
            val rowDirs = when {
                isKing -> listOf(-1, 1)
                isPlayer -> listOf(-1)
                else -> listOf(1)
            }
            for (dr in rowDirs) for (dc in listOf(-1, 1)) {
                val nr = r + dr; val nc = c + dc
                if (nr in 0..7 && nc in 0..7 && b[nr][nc] == 0) {
                    slides.add(CMove(r, c, nr, nc))
                }
                val jr = r + dr * 2; val jc = c + dc * 2
                if (jr in 0..7 && jc in 0..7 && b[jr][jc] == 0) {
                    val mid = b[nr][nc]
                    val isOpp = if (isPlayer) (mid == 3 || mid == 4) else (mid == 1 || mid == 2)
                    if (isOpp) captures.add(CMove(r, c, jr, jc, nr, nc))
                }
            }
        }
        return if (captures.isNotEmpty()) captures else slides
    }

    fun applyCMove(b: List<List<Int>>, m: CMove): List<List<Int>> {
        val next = b.map { it.toMutableList() }
        var p = next[m.fr][m.fc]
        next[m.fr][m.fc] = 0
        if (m.capR >= 0) next[m.capR][m.capC] = 0
        if (p == 1 && m.tr == 0) p = 2
        if (p == 3 && m.tr == 7) p = 4
        next[m.tr][m.tc] = p
        return next
    }

    val allMoves = remember(board, playerTurn) { movesFor(board, playerTurn) }
    val selMoves = remember(allMoves, selected) { selected?.let { s -> allMoves.filter { it.fr == s.first && it.fc == s.second } } ?: emptyList() }

    LaunchedEffect(board, playerTurn) {
        if (!playerTurn) {
            delay(260L)
            val botMoves = movesFor(board, false)
            if (botMoves.isEmpty()) {
                status = "You win Checkers!"
                store.recordWin(GameId.CHECKERS_BOT, 320, "Checkers Victory vs Bot!")
            } else {
                val pick = botMoves.maxByOrNull { (if (it.capR >= 0) 50 else 0) + it.tr * 3 }!!
                board = applyCMove(board, pick)
                playerTurn = true
                store.playClack()
                status = if (pick.capR >= 0) "Bot jumped your piece! Your turn." else "Bot moved. Your turn!"
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val myCount = board.sumOf { row -> row.count { it == 1 || it == 2 } }
        val botCount = board.sumOf { row -> row.count { it == 3 || it == 4 } }
        VaultStatBar(listOf("You" to "$myCount", "Thinking Bot" to "$botCount", "Turn" to if (playerTurn) "Yours" else "Bot…"))
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(14.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            for (c in 0..7) {
                                val p = board[r][c]
                                val dark = (r + c) % 2 == 1
                                val moveHit = selMoves.firstOrNull { it.tr == r && it.tc == c }
                                val isSel = selected == (r to c)
                                Box(
                                    modifier = Modifier
                                        .weight(1f).fillMaxHeight()
                                        .background(if (isSel) VaultPalette.Gold.copy(alpha = 0.65f) else if (dark) Color(0xFF78350F) else Color(0xFFFEF3C7))
                                        .clickable(enabled = playerTurn) {
                                            if (moveHit != null) {
                                                board = applyCMove(board, moveHit)
                                                selected = null; playerTurn = false
                                                store.playClack()
                                            } else if (p == 1 || p == 2) {
                                                selected = r to c; store.playTap()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (p != 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (p == 1 || p == 2) Color(0xFFF8FAFC) else Color(0xFFDC2626),
                                            border = BorderStroke(2.dp, if (p == 2 || p == 4) VaultPalette.Gold else Color(0xFF0F172A).copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxSize(0.76f)
                                        ) {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                if (p == 2 || p == 4) Text("♛", fontSize = 14.sp, color = VaultPalette.Gold, fontWeight = FontWeight.Black)
                                            }
                                        }
                                    } else if (moveHit != null) {
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(VaultPalette.Emerald))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(onClick = { board = startBoard(); playerTurn = true; selected = null; status = "Fresh Checkers match!" }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("New Checkers Match", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #13 REVERSI / OTHELLO VS BOT ====================
@Composable
fun ReversiBotGame(state: TopGamesUiState, store: TopGamesStore) {
    var board by remember { mutableStateOf(ReversiEngine.initialBoard()) }
    var playerTurn by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Your move (Dark). Tap any green dot to flip Bot's discs!") }
    val valid = remember(board, playerTurn) { ReversiEngine.validMoves(board, if (playerTurn) 1 else 2) }
    val p1 = board.sumOf { row -> row.count { it == 1 } }
    val p2 = board.sumOf { row -> row.count { it == 2 } }

    LaunchedEffect(board, playerTurn) {
        val m1 = ReversiEngine.validMoves(board, 1)
        val m2 = ReversiEngine.validMoves(board, 2)
        if (m1.isEmpty() && m2.isEmpty()) {
            status = if (p1 > p2) "You win $p1 – $p2!" else if (p2 > p1) "Bot wins $p2 – $p1!" else "Draw $p1 – $p2!"
            if (p1 > p2) store.recordWin(GameId.REVERSI_BOT, p1 * 10, "Reversi Win $p1–$p2!")
            return@LaunchedEffect
        }
        if (playerTurn && m1.isEmpty()) {
            status = "No legal moves — passing to Bot…"
            delay(400L); playerTurn = false
        } else if (!playerTurn) {
            delay(280L)
            val pick = ReversiEngine.bestBotMove(board)
            if (pick != null) {
                board = ReversiEngine.applyMove(board, pick.first, pick.second, 2)
                store.playClack()
                status = "Bot played (${pick.first + 1}, ${pick.second + 1}). Your turn!"
            } else status = "Bot passes — your turn!"
            playerTurn = true
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You (Dark)" to "$p1", "Bot (White)" to "$p2", "Valid Moves" to "${valid.size}"))
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(16.dp), color = Color(0xFF065F46), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.6f))) {
                Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0..7) {
                                val cell = board[r][c]
                                val isValid = playerTurn && (r to c) in valid
                                Box(
                                    modifier = Modifier
                                        .weight(1f).fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF047857))
                                        .clickable(enabled = isValid) {
                                            board = ReversiEngine.applyMove(board, r, c, 1)
                                            playerTurn = false
                                            store.playClack()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (cell) {
                                        1 -> Box(Modifier.fillMaxSize(0.78f).clip(CircleShape).background(Color(0xFF0F172A)).border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape))
                                        2 -> Box(Modifier.fillMaxSize(0.78f).clip(CircleShape).background(Color(0xFFF8FAFC)))
                                        else -> if (isValid) Box(Modifier.size(10.dp).clip(CircleShape).background(VaultPalette.Gold.copy(alpha = 0.75f)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { board = ReversiEngine.initialBoard(); playerTurn = true }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Restart Reversi", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #14 FOUR-IN-A-ROW VS ALPHA-BETA BOT ====================
@Composable
fun FourInRowBotGame(state: TopGamesUiState, store: TopGamesStore) {
    val skill = BotSkillLevel.fromId(state.config.botSkillId)
    var vsBot by remember { mutableStateOf(true) }
    var grid by remember { mutableStateOf(List(6) { List(7) { 0 } }) }
    var p1Turn by remember { mutableStateOf(true) }
    var winner by remember { mutableStateOf(0) }

    fun toMutable(g: List<List<Int>>) = g.map { it.toIntArray() }

    LaunchedEffect(grid, p1Turn, vsBot, winner) {
        if (vsBot && !p1Turn && winner == 0) {
            delay(240L)
            val m = toMutable(grid)
            val col = FourInRowBot.bestColumn(m, skill)
            if (col >= 0) {
                val r = FourInRowBot.dropRow(m, col)
                m[r][col] = 2
                val w = FourInRowBot.checkWinner(m)
                grid = m.map { it.toList() }
                winner = w
                p1Turn = true
                store.playClack()
                if (w == 2) store.playError()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vsBot = true }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Thinking Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { vsBot = false }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        Text(
            when (winner) {
                1 -> "Gold Wins Four-in-a-Row!"
                2 -> if (vsBot) "Thinking Bot Wins!" else "Coral Wins!"
                else -> if (p1Turn) "Tap any column to drop a Gold disc!" else if (vsBot) "Bot calculating…" else "Player 2 (Coral) to drop!"
            },
            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (winner == 1) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val w = minOf(maxWidth, maxHeight * 1.15f)
            Surface(
                modifier = Modifier.width(w).aspectRatio(7f / 6f),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1D4ED8),
                border = BorderStroke(2.dp, Color(0xFF3B82F6)),
                shadowElevation = 6.dp
            ) {
                Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0..6) {
                        Column(
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .clickable(enabled = winner == 0 && (p1Turn || !vsBot)) {
                                    val m = toMutable(grid)
                                    val r = FourInRowBot.dropRow(m, c)
                                    if (r >= 0) {
                                        val token = if (p1Turn) 1 else 2
                                        m[r][c] = token
                                        val wRes = FourInRowBot.checkWinner(m)
                                        grid = m.map { it.toList() }
                                        winner = wRes
                                        p1Turn = !p1Turn
                                        store.playClack()
                                        if (wRes == 1) store.recordWin(GameId.FOUR_IN_ROW_BOT, 260, "Four-in-a-Row Victory!")
                                    } else store.playError()
                                },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (r in 0..5) {
                                val cell = grid[r][c]
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth().aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(
                                            when (cell) {
                                                1 -> VaultPalette.Gold
                                                2 -> VaultPalette.Coral
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(onClick = { grid = List(6) { List(7) { 0 } }; p1Turn = true; winner = 0 }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Play Again", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #15 DOTS & BOXES VS SMART BOT ====================
@Composable
fun DotsAndBoxesGame(state: TopGamesUiState, store: TopGamesStore) {
    // 4x4 dots = 3x3 boxes (9 boxes)
    var hEdges by remember { mutableStateOf(List(4) { List(3) { 0 } }) }
    var vEdges by remember { mutableStateOf(List(3) { List(4) { 0 } }) }
    var boxes by remember { mutableStateOf(List(3) { List(3) { 0 } }) }
    var p1Turn by remember { mutableStateOf(true) }

    fun countSides(h: List<List<Int>>, v: List<List<Int>>, r: Int, c: Int): Int =
        (if (h[r][c] != 0) 1 else 0) + (if (h[r + 1][c] != 0) 1 else 0) +
            (if (v[r][c] != 0) 1 else 0) + (if (v[r][c + 1] != 0) 1 else 0)

    fun claimEdge(isHoriz: Boolean, r: Int, c: Int, player: Int) {
        val nh = hEdges.map { it.toMutableList() }
        val nv = vEdges.map { it.toMutableList() }
        if (isHoriz) { if (nh[r][c] != 0) return; nh[r][c] = player }
        else { if (nv[r][c] != 0) return; nv[r][c] = player }
        val nb = boxes.map { it.toMutableList() }
        var scored = 0
        for (br in 0..2) for (bc in 0..2) {
            if (nb[br][bc] == 0 && countSides(nh, nv, br, bc) == 4) {
                nb[br][bc] = player; scored++
            }
        }
        hEdges = nh; vEdges = nv; boxes = nb
        if (scored > 0) store.playGood() else { p1Turn = !p1Turn; store.playClack() }
        val totalClaimed = nb.sumOf { row -> row.count { it != 0 } }
        if (totalClaimed == 9) {
            val s1 = nb.sumOf { row -> row.count { it == 1 } }
            val s2 = nb.sumOf { row -> row.count { it == 2 } }
            if (s1 > s2) store.recordWin(GameId.DOTS_AND_BOXES, s1 * 40, "Dots & Boxes Win $s1–$s2!")
        }
    }

    LaunchedEffect(hEdges, vEdges, p1Turn) {
        val total = boxes.sumOf { row -> row.count { it != 0 } }
        if (!p1Turn && total < 9) {
            delay(260L)
            val allEdges = buildList {
                for (r in 0..3) for (c in 0..2) if (hEdges[r][c] == 0) add(Triple(true, r, c))
                for (r in 0..2) for (c in 0..3) if (vEdges[r][c] == 0) add(Triple(false, r, c))
            }
            if (allEdges.isNotEmpty()) {
                // Smart Bot: take completing edge first, else prefer edge that doesn't create a 3-sided box!
                val pick = allEdges.firstOrNull { (isH, r, c) ->
                    val nh = hEdges.map { it.toMutableList() }; val nv = vEdges.map { it.toMutableList() }
                    if (isH) nh[r][c] = 2 else nv[r][c] = 2
                    (0..2).any { br -> (0..2).any { bc -> boxes[br][bc] == 0 && countSides(nh, nv, br, bc) == 4 } }
                } ?: allEdges.firstOrNull { (isH, r, c) ->
                    val nh = hEdges.map { it.toMutableList() }; val nv = vEdges.map { it.toMutableList() }
                    if (isH) nh[r][c] = 2 else nv[r][c] = 2
                    (0..2).none { br -> (0..2).any { bc -> boxes[br][bc] == 0 && countSides(nh, nv, br, bc) == 3 } }
                } ?: allEdges.first()
                claimEdge(pick.first, pick.second, pick.third, 2)
            }
        }
    }

    val s1 = boxes.sumOf { row -> row.count { it == 1 } }
    val s2 = boxes.sumOf { row -> row.count { it == 2 } }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You" to "$s1", "Bot" to "$s2", "Turn" to if (s1 + s2 == 9) "Finished" else if (p1Turn) "Yours" else "Bot…"))
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                for (r in 0..3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0..3) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                            if (c < 3) {
                                val owner = hEdges[r][c]
                                Box(
                                    modifier = Modifier.width(68.dp).height(14.dp).clickable(enabled = p1Turn && owner == 0) { claimEdge(true, r, c, 1) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.fillMaxWidth().height(if (owner != 0) 6.dp else 3.dp).clip(CircleShape).background(when (owner) { 1 -> VaultPalette.Indigo; 2 -> VaultPalette.Coral; else -> MaterialTheme.colorScheme.outline }))
                                }
                            }
                        }
                    }
                    if (r < 3) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            for (c in 0..3) {
                                val owner = vEdges[r][c]
                                Box(
                                    modifier = Modifier.width(14.dp).height(68.dp).clickable(enabled = p1Turn && owner == 0) { claimEdge(false, r, c, 1) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.fillMaxHeight().width(if (owner != 0) 6.dp else 3.dp).clip(CircleShape).background(when (owner) { 1 -> VaultPalette.Indigo; 2 -> VaultPalette.Coral; else -> MaterialTheme.colorScheme.outline }))
                                }
                                if (c < 3) {
                                    val bOwner = boxes[r][c]
                                    Box(
                                        modifier = Modifier.size(68.dp).padding(4.dp).clip(RoundedCornerShape(10.dp))
                                            .background(when (bOwner) { 1 -> VaultPalette.Indigo.copy(alpha = 0.28f); 2 -> VaultPalette.Coral.copy(alpha = 0.28f); else -> Color.Transparent }),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (bOwner != 0) Text(if (bOwner == 1) "YOU" else "BOT", fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (bOwner == 1) VaultPalette.Indigo else VaultPalette.Coral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { hEdges = List(4) { List(3) { 0 } }; vEdges = List(3) { List(4) { 0 } }; boxes = List(3) { List(3) { 0 } }; p1Turn = true }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("New Dots & Boxes", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #16 MANCALA (KALAH) VS BOT ====================
@Composable
fun MancalaKalahGame(state: TopGamesUiState, store: TopGamesStore) {
    // Indices 0..5 = Player pits, 6 = Player store, 7..12 = Bot pits, 13 = Bot store
    var pits by remember { mutableStateOf(listOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0)) }
    var p1Turn by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Tap one of your bottom wooden pits to sow seeds counter-clockwise!") }

    fun sow(startIdx: Int, isPlayer: Boolean) {
        val next = pits.toMutableList()
        var seeds = next[startIdx]
        if (seeds <= 0) return
        next[startIdx] = 0
        var idx = startIdx
        val skipStore = if (isPlayer) 13 else 6
        val myStore = if (isPlayer) 6 else 13
        while (seeds > 0) {
            idx = (idx + 1) % 14
            if (idx == skipStore) continue
            next[idx] += 1; seeds -= 1
        }
        val extraTurn = idx == myStore
        // Opposite pit capture
        val landedMine = if (isPlayer) idx in 0..5 else idx in 7..12
        if (landedMine && next[idx] == 1) {
            val opp = 12 - idx
            if (next[opp] > 0) {
                next[myStore] += next[opp] + 1
                next[opp] = 0; next[idx] = 0
                store.playGood()
            }
        }
        // End-of-game sweep
        if ((0..5).all { next[it] == 0 } || (7..12).all { next[it] == 0 }) {
            for (i in 0..5) { next[6] += next[i]; next[i] = 0 }
            for (i in 7..12) { next[13] += next[i]; next[i] = 0 }
            pits = next
            status = if (next[6] > next[13]) "You Win Mancala ${next[6]} – ${next[13]}!" else "Bot Wins ${next[13]} – ${next[6]}!"
            if (next[6] > next[13]) store.recordWin(GameId.MANCALA_KALAH, next[6] * 10, "Mancala Victory!")
            return
        }
        pits = next
        if (!extraTurn) p1Turn = !p1Turn
        status = if (extraTurn) (if (isPlayer) "Bonus Turn! Landed in your store!" else "Bot earned a bonus turn!")
        else if (p1Turn) "Your turn!" else "Bot sowing seeds…"
        store.playClack()
    }

    LaunchedEffect(pits, p1Turn) {
        if (!p1Turn && (7..12).any { pits[it] > 0 }) {
            delay(320L)
            val options = (7..12).filter { pits[it] > 0 }
            val pick = options.firstOrNull { (it + pits[it]) % 14 == 13 } ?: options.maxByOrNull { pits[it] } ?: options.first()
            sow(pick, false)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 620.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Store" to "${pits[6]}", "Bot Store" to "${pits[13]}", "Turn" to if (p1Turn) "Yours" else "Bot"))
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF78350F),
                border = BorderStroke(2.5.dp, Color(0xFFD97706))
            ) {
                Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Bot Store (13)
                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF451A03), modifier = Modifier.width(56.dp).fillMaxHeight()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("${pits[13]}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = VaultPalette.Coral)
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Top Row: Bot pits 12 downTo 7
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 12 downTo 7) {
                                Surface(shape = CircleShape, color = Color(0xFF451A03), modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("${pits[i]}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                        // Bottom Row: Player pits 0..5
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0..5) {
                                Surface(
                                    onClick = { if (p1Turn && pits[i] > 0) sow(i, true) },
                                    shape = CircleShape,
                                    color = Color(0xFF92400E),
                                    border = BorderStroke(1.5.dp, if (p1Turn && pits[i] > 0) VaultPalette.Gold else Color.Transparent),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("${pits[i]}", fontSize = 19.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                    }
                                }
                            }
                        }
                    }
                    // Player Store (6)
                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF451A03), modifier = Modifier.width(56.dp).fillMaxHeight()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("${pits[6]}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                        }
                    }
                }
            }
        }

        Button(onClick = { pits = listOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0); p1Turn = true }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Reset Mancala", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #17 TIC-TAC-TOE & UNBEATABLE MINIMAX BOT ====================
@Composable
fun UltimateTttGame(state: TopGamesUiState, store: TopGamesStore) {
    var board by remember { mutableStateOf(List(9) { 0 }) }
    var vsBot by remember { mutableStateOf(true) }
    var p1Turn by remember { mutableStateOf(true) }
    val w = TicTacToeBot.winner(board)
    val full = board.all { it != 0 }

    LaunchedEffect(board, p1Turn, vsBot) {
        if (vsBot && !p1Turn && w == 0 && !full) {
            delay(220L)
            val m = TicTacToeBot.bestMove(board)
            if (m >= 0) {
                board = board.toMutableList().apply { this[m] = 2 }
                p1Turn = true
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 460.dp).fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vsBot = true; board = List(9) { 0 }; p1Turn = true }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Unbeatable Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { vsBot = false; board = List(9) { 0 }; p1Turn = true }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Local", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        Text(
            when {
                w == 1 -> "X Wins!"
                w == 2 -> if (vsBot) "Minimax Bot Wins!" else "O Wins!"
                full -> "Perfect Draw!"
                else -> if (p1Turn) "Your turn (X)" else "Bot thinking…"
            },
            fontSize = 14.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 340.dp)
            Column(Modifier.size(side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..2) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..2) {
                            val idx = r * 3 + c
                            val v = board[idx]
                            Surface(
                                onClick = {
                                    if (v == 0 && w == 0 && (p1Turn || !vsBot)) {
                                        val next = board.toMutableList().apply { this[idx] = if (p1Turn) 1 else 2 }
                                        board = next
                                        p1Turn = !p1Turn
                                        store.playClack()
                                        if (TicTacToeBot.winner(next) == 1) store.recordWin(GameId.ULTIMATE_TTT, 150)
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (v != 0) Text(if (v == 1) "✕" else "◯", fontSize = 42.sp, fontWeight = FontWeight.Black, color = if (v == 1) VaultPalette.Sky else VaultPalette.Gold)
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { board = List(9) { 0 }; p1Turn = true }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Rematch", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #18 LUDO CLASSIC (RACE VS BOT) ====================
@Composable
fun LudoRaceGame(state: TopGamesUiState, store: TopGamesStore) {
    val safeTiles = remember { setOf(0, 8, 13, 21, 26) }
    var pPos by remember { mutableStateOf(0) }
    var bPos by remember { mutableStateOf(0) }
    var die by remember { mutableStateOf(6) }
    var log by remember { mutableStateOf("Tap Roll Die to race around the 32-tile Ludo track to Home!") }
    var finished by remember { mutableStateOf(false) }
    var rollCount by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You (Gold)" to "$pPos / 32", "Bot (Coral)" to "$bPos / 32", "Last Roll" to "🎲 $die"))
        Text(log, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                for (row in 0..3) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (col in 0..7) {
                            val idx = row * 8 + col
                            val isSafe = idx in safeTiles
                            val hasP = pPos == idx
                            val hasB = bPos == idx
                            Surface(
                                modifier = Modifier.weight(1f).height(54.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    idx == 31 -> VaultPalette.Emerald.copy(alpha = 0.30f)
                                    isSafe -> VaultPalette.Gold.copy(alpha = 0.16f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (idx == 31) "🏠" else if (isSafe) "★" else "${idx + 1}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (hasP) Box(Modifier.size(16.dp).clip(CircleShape).background(VaultPalette.Gold).border(1.5.dp, Color.White, CircleShape))
                                        if (hasB) Box(Modifier.size(16.dp).clip(CircleShape).background(VaultPalette.Coral).border(1.5.dp, Color.White, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (finished) return@Button
                    rollCount++
                    val r = Random(currentEpochMillis().toInt() + rollCount * 37)
                    val myRoll = r.nextInt(1, 7)
                    die = myRoll
                    val np = (pPos + myRoll).coerceAtMost(31)
                    var captureMsg = ""
                    if (np == bPos && np !in safeTiles && np < 31) { bPos = 0; captureMsg = " Captured Bot back to start!" }
                    pPos = np
                    if (pPos >= 31) {
                        finished = true; log = "You reached Home first! Ludo Champion!"
                        store.recordWin(GameId.LUDO_RACE, 300, "Ludo Victory!")
                        return@Button
                    }
                    val botRoll = r.nextInt(1, 7)
                    val nb = (bPos + botRoll).coerceAtMost(31)
                    if (nb == pPos && nb !in safeTiles && nb < 31) { pPos = 0; captureMsg += " Bot sent you back!" }
                    bPos = nb
                    if (bPos >= 31) { finished = true; log = "Bot rolled $botRoll and reached Home!"; store.playError() }
                    else { log = "You rolled $myRoll → tile ${pPos + 1}. Bot rolled $botRoll → tile ${bPos + 1}.$captureMsg"; store.playClack() }
                },
                enabled = !finished,
                modifier = Modifier.weight(1.5f).height(48.dp), shape = RoundedCornerShape(14.dp)
            ) { Text("🎲 Roll Ludo Die", fontSize = 15.sp, fontWeight = FontWeight.Black) }
            OutlinedButton(onClick = { pPos = 0; bPos = 0; finished = false; log = "New Ludo race started!" }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Restart", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== #19 SNAKES & LADDERS VS BOT ====================
@Composable
fun SnakesLaddersGame(state: TopGamesUiState, store: TopGamesStore) {
    val ladders = remember { mapOf(4 to 14, 9 to 31, 20 to 38, 28 to 54, 40 to 59, 63 to 81, 71 to 91) }
    val snakes = remember { mapOf(17 to 7, 52 to 34, 62 to 19, 64 to 60, 87 to 24, 93 to 73, 98 to 79) }
    var pPos by remember { mutableStateOf(1) }
    var bPos by remember { mutableStateOf(1) }
    var log by remember { mutableStateOf("Roll the die to climb ladders & dodge snakes to tile 100!") }
    var done by remember { mutableStateOf(false) }
    var turn by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You" to "#$pPos / 100", "Bot" to "#$bPos / 100", "Ladders / Snakes" to "${ladders.size} / ${snakes.size}"))
        Text(log, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(Modifier.size(side), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 9 downTo 0) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (col in 0..9) {
                                val c = if (r % 2 == 0) col else 9 - col
                                val num = r * 10 + c + 1
                                val isLad = num in ladders
                                val isSnk = num in snakes
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                        .background(
                                            when {
                                                num == 100 -> VaultPalette.Gold.copy(alpha = 0.35f)
                                                isLad -> VaultPalette.Emerald.copy(alpha = 0.24f)
                                                isSnk -> VaultPalette.Coral.copy(alpha = 0.24f)
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (isLad) "🪜" else if (isSnk) "🐍" else "$num", fontSize = 8.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (pPos == num) Box(Modifier.size(12.dp).clip(CircleShape).background(VaultPalette.Gold).border(1.dp, Color.White, CircleShape))
                                    if (bPos == num) Box(Modifier.align(Alignment.BottomEnd).size(10.dp).clip(CircleShape).background(VaultPalette.Sky))
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (done) return@Button
                    turn++
                    val r = Random(currentEpochMillis().toInt() + turn * 29)
                    val d1 = r.nextInt(1, 7)
                    var np = (pPos + d1).coerceAtMost(100)
                    var extra = ""
                    ladders[np]?.let { extra = " Climbed ladder to $it!"; np = it; store.playGood() }
                    snakes[np]?.let { extra = " Slid down snake to $it!"; np = it; store.playError() }
                    pPos = np
                    if (pPos == 100) { done = true; log = "You reached 100! Winner!"; store.recordWin(GameId.SNAKES_LADDERS, 240); return@Button }
                    val d2 = r.nextInt(1, 7)
                    var nb = (bPos + d2).coerceAtMost(100)
                    ladders[nb]?.let { nb = it }; snakes[nb]?.let { nb = it }
                    bPos = nb
                    if (bPos == 100) { done = true; log = "Bot rolled $d2 and reached 100!" }
                    else { log = "You rolled $d1 → #$pPos.$extra Bot rolled $d2 → #$bPos."; store.playClack() }
                },
                enabled = !done, modifier = Modifier.weight(1.4f).height(46.dp), shape = RoundedCornerShape(14.dp)
            ) { Text("🎲 Roll Die", fontSize = 15.sp, fontWeight = FontWeight.Black) }
            OutlinedButton(onClick = { pPos = 1; bPos = 1; done = false; log = "Fresh Snakes & Ladders!" }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Reset", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== #20 NAVAL FLEET GRID (BATTLESHIP VS BOT) ====================
@Composable
fun NavalGridGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(1) }
    val fleet = remember(seed) {
        val r = Random(seed * 211 + 5)
        val shipCells = mutableSetOf<Pair<Int, Int>>()
        listOf(4, 3, 3, 2).forEach { len ->
            var placed = false
            while (!placed) {
                val horiz = r.nextBoolean()
                val sr = r.nextInt(if (horiz) 8 else 8 - len)
                val sc = r.nextInt(if (horiz) 8 - len else 8)
                val cand = (0 until len).map { k -> if (horiz) sr to (sc + k) else (sr + k) to sc }
                if (cand.none { it in shipCells }) { shipCells.addAll(cand); placed = true }
            }
        }
        shipCells.toSet()
    }
    var shots by remember(seed) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    val hits = shots.count { it in fleet }
    val won = hits == fleet.size

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Ships Hit" to "$hits / ${fleet.size}", "Torpedoes" to "${shots.size}", "Accuracy" to if (shots.isEmpty()) "—" else "${hits * 100 / shots.size}%"))
        Text(
            if (won) "Enemy Fleet Sunk in ${shots.size} shots!" else "Tap any radar square to fire a sonar torpedo and sink all 4 hidden vessels (12 cells).",
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(Modifier.size(side), shape = RoundedCornerShape(16.dp), color = Color(0xFF0C4A6E), border = BorderStroke(2.dp, Color(0xFF38BDF8))) {
                Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0..7) {
                                val cell = r to c
                                val fired = cell in shots
                                val isHit = fired && cell in fleet
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                isHit -> VaultPalette.Coral
                                                fired -> Color(0xFF075985)
                                                else -> Color(0xFF0369A1)
                                            }
                                        )
                                        .clickable(enabled = !fired && !won) {
                                            val next = shots + cell
                                            shots = next
                                            if (cell in fleet) {
                                                store.playGood()
                                                if (next.count { it in fleet } == fleet.size) {
                                                    store.recordWin(GameId.NAVAL_GRID, (400 - next.size * 5).coerceAtLeast(100), "Fleet Sunk!")
                                                }
                                            } else store.playClack()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isHit) Text("💥", fontSize = 15.sp)
                                    else if (fired) Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { seed += 1 }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Deploy New Fleet", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #21 BACKGAMMON CLASSIC VS BOT ====================
@Composable
fun BackgammonClassicGame(state: TopGamesUiState, store: TopGamesStore) {
    // Simplified tactile 12-point race Backgammon with twin dice & bearing off!
    var pCheckers by remember { mutableStateOf(listOf(0, 3, 0, 2, 0, 3, 0, 2, 0, 0, 0, 0)) } // Move toward index 12 (Home)
    var bCheckers by remember { mutableStateOf(listOf(0, 0, 0, 0, 2, 0, 3, 0, 2, 0, 3, 0)) } // Move toward index -1 (Home)
    var pHome by remember { mutableStateOf(0) }
    var bHome by remember { mutableStateOf(0) }
    var dice by remember { mutableStateOf(listOf(3, 5)) }
    var log by remember { mutableStateOf("Tap any of your Gold stacks to advance using your dice!") }
    var rollSeq by remember { mutableStateOf(0) }

    fun rollTwinDice(): List<Int> {
        rollSeq++
        val r = Random(currentEpochMillis().toInt() + rollSeq * 43)
        val a = r.nextInt(1, 7); val b = r.nextInt(1, 7)
        return if (a == b) listOf(a, a, a, a) else listOf(a, b)
    }

    fun botTurn() {
        val bDice = rollTwinDice()
        val nb = bCheckers.toMutableList()
        var nh = bHome
        bDice.forEach { d ->
            val from = nb.indexOfLast { it > 0 }
            if (from >= 0) {
                nb[from] -= 1
                val to = from - d
                if (to < 0) nh += 1 else nb[to] += 1
            }
        }
        bCheckers = nb; bHome = nh
        if (nh >= 10) { log = "Bot bore off all 10 checkers first!"; store.playError() }
        else { dice = rollTwinDice(); log = "Bot moved. Your new dice: ${dice.joinToString(" & ")}" }
    }

    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Home" to "$pHome / 10", "Bot Home" to "$bHome / 10", "Dice" to dice.joinToString(" • ")))
        Text(log, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF451A03),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.6f))
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                // Top 6 points (11 downTo 6)
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (pt in 11 downTo 6) {
                        val mine = pCheckers[pt]; val bot = bCheckers[pt]
                        Surface(
                            onClick = {
                                val d = dice.firstOrNull() ?: return@Surface
                                if (mine > 0) {
                                    val np = pCheckers.toMutableList(); np[pt] -= 1
                                    val target = pt + d
                                    if (target >= 12) pHome += 1 else np[target] += 1
                                    pCheckers = np; dice = dice.drop(1); store.playClack()
                                    if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320, "Backgammon Victory!")
                                    else if (dice.isEmpty()) botTurn()
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (pt % 2 == 0) Color(0xFF78350F) else Color(0xFF92400E)
                        ) {
                            Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                Text("${pt + 1}", fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f))
                                if (mine > 0) Surface(shape = CircleShape, color = VaultPalette.Gold, modifier = Modifier.size(28.dp)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$mine", fontWeight = FontWeight.Black, color = Color(0xFF0F172A)) } }
                                if (bot > 0) Surface(shape = CircleShape, color = VaultPalette.Coral, modifier = Modifier.size(26.dp)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$bot", fontWeight = FontWeight.Black, color = Color.White) } }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // Bottom 6 points (0..5)
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (pt in 0..5) {
                        val mine = pCheckers[pt]; val bot = bCheckers[pt]
                        Surface(
                            onClick = {
                                val d = dice.firstOrNull() ?: return@Surface
                                if (mine > 0) {
                                    val np = pCheckers.toMutableList(); np[pt] -= 1
                                    val target = pt + d
                                    if (target >= 12) pHome += 1 else np[target] += 1
                                    pCheckers = np; dice = dice.drop(1); store.playClack()
                                    if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320, "Backgammon Victory!")
                                    else if (dice.isEmpty()) botTurn()
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (pt % 2 == 0) Color(0xFF92400E) else Color(0xFF78350F)
                        ) {
                            Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                if (bot > 0) Surface(shape = CircleShape, color = VaultPalette.Coral, modifier = Modifier.size(26.dp)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$bot", fontWeight = FontWeight.Black, color = Color.White) } }
                                if (mine > 0) Surface(shape = CircleShape, color = VaultPalette.Gold, modifier = Modifier.size(28.dp)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$mine", fontWeight = FontWeight.Black, color = Color(0xFF0F172A)) } }
                                Text("${pt + 1}", fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { pCheckers = listOf(0, 3, 0, 2, 0, 3, 0, 2, 0, 0, 0, 0); bCheckers = listOf(0, 0, 0, 0, 2, 0, 3, 0, 2, 0, 3, 0); pHome = 0; bHome = 0; dice = rollTwinDice() },
            modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)
        ) { Text("New Backgammon Match", fontWeight = FontWeight.Black) }
    }
}

// ==================== #22 DOMINOES DRAW VS BOT ====================
@Composable
fun DominoesDrawGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(1) }
    val allTiles = remember(seed) {
        buildList { for (a in 0..6) for (b in a..6) add(a to b) }.shuffled(Random(seed * 67 + 3))
    }
    var myHand by remember(seed) { mutableStateOf(allTiles.take(7)) }
    var botHand by remember(seed) { mutableStateOf(allTiles.subList(7, 14)) }
    var boneyard by remember(seed) { mutableStateOf(allTiles.drop(14)) }
    var leftEnd by remember(seed) { mutableStateOf(6) }
    var rightEnd by remember(seed) { mutableStateOf(6) }
    var chainCount by remember(seed) { mutableStateOf(1) }
    var log by remember(seed) { mutableStateOf("Match either end ($leftEnd or $rightEnd) to empty your hand first!") }

    fun botPlay(curBot: List<Pair<Int, Int>>, curBone: List<Pair<Int, Int>>, l: Int, r: Int) {
        val m = curBot.firstOrNull { it.first == l || it.second == l || it.first == r || it.second == r }
        if (m != null) {
            val nb = curBot - m
            var nl = l; var nr = r
            when {
                m.first == l -> nl = m.second
                m.second == l -> nl = m.first
                m.first == r -> nr = m.second
                else -> nr = m.first
            }
            botHand = nb; leftEnd = nl; rightEnd = nr; chainCount += 1
            if (nb.isEmpty()) { log = "Bot emptied its hand first!"; store.playError() }
            else log = "Bot played [${m.first}|${m.second}]. Match $nl or $nr!"
        } else if (curBone.isNotEmpty()) {
            botHand = curBot + curBone.first(); boneyard = curBone.drop(1)
            log = "Bot drew from boneyard. Your turn!"
        } else log = "Bot passed! Your turn!"
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Tiles" to "${myHand.size}", "Bot Tiles" to "${botHand.size}", "Boneyard" to "${boneyard.size}"))
        Text(log, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        // Open Chain Ends Display
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF064E3B),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f))
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("TABLE CHAIN ($chainCount TILES)", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, letterSpacing = 1.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White, modifier = Modifier.size(64.dp), shadowElevation = 4.dp) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$leftEnd", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A)) }
                    }
                    Text("━━━", fontSize = 20.sp, color = VaultPalette.Gold, fontWeight = FontWeight.Black)
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White, modifier = Modifier.size(64.dp), shadowElevation = 4.dp) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$rightEnd", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A)) }
                    }
                }
            }
        }

        // Your Hand Tiles
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            myHand.take(7).forEach { tile ->
                val playable = tile.first == leftEnd || tile.second == leftEnd || tile.first == rightEnd || tile.second == rightEnd
                Surface(
                    onClick = {
                        if (!playable) { store.playError(); return@Surface }
                        var nl = leftEnd; var nr = rightEnd
                        when {
                            tile.first == nl -> nl = tile.second
                            tile.second == nl -> nl = tile.first
                            tile.first == nr -> nr = tile.second
                            else -> nr = tile.first
                        }
                        val nextMy = myHand - tile
                        myHand = nextMy; leftEnd = nl; rightEnd = nr; chainCount += 1
                        store.playClack()
                        if (nextMy.isEmpty()) {
                            log = "Domino! You emptied your hand!"
                            store.recordWin(GameId.DOMINOES_DRAW, 280, "Dominoes Victory!")
                        } else botPlay(botHand, boneyard, nl, nr)
                    },
                    modifier = Modifier.weight(1f).height(66.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (playable) Color.White else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(if (playable) 2.dp else 1.dp, if (playable) VaultPalette.Gold else MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                        Text("${tile.first}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (playable) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        Text("${tile.second}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (playable) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (boneyard.isNotEmpty()) {
                        myHand = myHand + boneyard.first(); boneyard = boneyard.drop(1); store.playTap()
                    } else botPlay(botHand, boneyard, leftEnd, rightEnd)
                },
                modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)
            ) { Text(if (boneyard.isNotEmpty()) "Draw Tile" else "Pass", fontWeight = FontWeight.Bold) }
            Button(onClick = { seed += 1 }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("New Deal", fontWeight = FontWeight.Black)
            }
        }
    }
}
