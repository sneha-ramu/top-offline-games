package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ==================== CRISP VECTOR STAUNTON CHESS PIECE RENDERER (ZERO UNICODE BOXES) ====================
@Composable
private fun StauntonChessPiece(
    pieceChar: Char,
    isWhite: Boolean,
    lifted: Boolean,
    modifier: Modifier = Modifier
) {
    val liftScale by animateFloatAsState(
        targetValue = if (lifted) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "chessLiftScale"
    )
    val liftY by animateFloatAsState(
        targetValue = if (lifted) -6f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "chessLiftY"
    )
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = liftScale
                scaleY = liftScale
                translationY = liftY
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val bodyBrush = if (isWhite) {
            Brush.linearGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE0), Color(0xFFD8CCB4)),
                start = Offset(w * 0.25f, h * 0.10f),
                end = Offset(w * 0.80f, h * 0.92f)
            )
        } else {
            Brush.linearGradient(
                listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF090D16)),
                start = Offset(w * 0.22f, h * 0.10f),
                end = Offset(w * 0.82f, h * 0.92f)
            )
        }
        val outlineColor = if (isWhite) Color(0xFF1E293B) else Color(0xFFE2E8F0).copy(alpha = 0.55f)
        val detailColor = if (isWhite) Color(0xFF334155).copy(alpha = 0.72f) else Color(0xFFCBD5E1).copy(alpha = 0.65f)
        val strokeW = (w * 0.055f).coerceIn(1.4f, 3.0f)

        // Layer 1: Soft cast contact shadow on chessboard
        drawOval(
            color = Color.Black.copy(alpha = if (lifted) 0.42f else 0.34f),
            topLeft = Offset(w * 0.16f, h * (if (lifted) 0.82f else 0.77f)),
            size = Size(w * 0.68f, h * 0.17f)
        )

        val p = Path()
        when (pieceChar.lowercaseChar()) {
            'p' -> {
                // Classic Staunton Pawn: turned base + tapered stem + collar + spherical head
                p.moveTo(w * 0.22f, h * 0.85f)
                p.lineTo(w * 0.78f, h * 0.85f)
                p.quadraticTo(w * 0.76f, h * 0.72f, w * 0.64f, h * 0.67f)
                p.quadraticTo(w * 0.59f, h * 0.54f, w * 0.57f, h * 0.45f)
                p.lineTo(w * 0.43f, h * 0.45f)
                p.quadraticTo(w * 0.41f, h * 0.54f, w * 0.36f, h * 0.67f)
                p.quadraticTo(w * 0.24f, h * 0.72f, w * 0.22f, h * 0.85f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                // Collar ring
                drawRoundRect(bodyBrush, Offset(w * 0.36f, h * 0.42f), Size(w * 0.28f, h * 0.07f), CornerRadius(6f, 6f))
                drawRoundRect(outlineColor, Offset(w * 0.36f, h * 0.42f), Size(w * 0.28f, h * 0.07f), CornerRadius(6f, 6f), style = Stroke(strokeW * 0.8f))
                // Spherical head + specular highlight
                drawCircle(bodyBrush, radius = w * 0.165f, center = Offset(cx, h * 0.30f))
                drawCircle(outlineColor, radius = w * 0.165f, center = Offset(cx, h * 0.30f), style = Stroke(strokeW))
                drawCircle(Color.White.copy(alpha = if (isWhite) 0.70f else 0.28f), radius = w * 0.055f, center = Offset(cx - w * 0.05f, h * 0.25f))
            }
            'r' -> {
                // Staunton Rook: crenellated turret battlements + stout tower + pedestal
                p.moveTo(w * 0.20f, h * 0.86f)
                p.lineTo(w * 0.80f, h * 0.86f)
                p.lineTo(w * 0.76f, h * 0.74f)
                p.lineTo(w * 0.68f, h * 0.68f)
                p.lineTo(w * 0.66f, h * 0.36f)
                p.lineTo(w * 0.76f, h * 0.29f)
                p.lineTo(w * 0.76f, h * 0.16f)
                p.lineTo(w * 0.64f, h * 0.16f)
                p.lineTo(w * 0.64f, h * 0.23f)
                p.lineTo(w * 0.56f, h * 0.23f)
                p.lineTo(w * 0.56f, h * 0.16f)
                p.lineTo(w * 0.44f, h * 0.16f)
                p.lineTo(w * 0.44f, h * 0.23f)
                p.lineTo(w * 0.36f, h * 0.23f)
                p.lineTo(w * 0.36f, h * 0.16f)
                p.lineTo(w * 0.24f, h * 0.16f)
                p.lineTo(w * 0.24f, h * 0.29f)
                p.lineTo(w * 0.34f, h * 0.36f)
                p.lineTo(w * 0.32f, h * 0.68f)
                p.lineTo(w * 0.24f, h * 0.74f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                drawLine(detailColor, Offset(w * 0.34f, h * 0.37f), Offset(w * 0.66f, h * 0.37f), strokeW * 0.9f)
                drawLine(detailColor, Offset(w * 0.31f, h * 0.71f), Offset(w * 0.69f, h * 0.71f), strokeW * 0.9f)
            }
            'n' -> {
                // Sculpted Staunton Knight silhouette (curved mane, ear, muzzle, eye, pedestal)
                p.moveTo(w * 0.20f, h * 0.86f)
                p.lineTo(w * 0.80f, h * 0.86f)
                p.quadraticTo(w * 0.78f, h * 0.72f, w * 0.71f, h * 0.64f)
                p.quadraticTo(w * 0.79f, h * 0.42f, w * 0.68f, h * 0.24f)
                p.quadraticTo(w * 0.62f, h * 0.15f, w * 0.48f, h * 0.14f)
                p.lineTo(w * 0.42f, h * 0.20f)
                p.quadraticTo(w * 0.28f, h * 0.27f, w * 0.22f, h * 0.42f)
                p.quadraticTo(w * 0.20f, h * 0.49f, w * 0.28f, h * 0.51f)
                p.lineTo(w * 0.42f, h * 0.45f)
                p.quadraticTo(w * 0.35f, h * 0.58f, w * 0.26f, h * 0.71f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                // Eye & bridle accent
                drawCircle(detailColor, radius = w * 0.042f, center = Offset(w * 0.38f, h * 0.31f))
                drawLine(detailColor, Offset(w * 0.24f, h * 0.77f), Offset(w * 0.76f, h * 0.77f), strokeW * 0.85f)
            }
            'b' -> {
                // Staunton Bishop: mitered dome with diagonal slit + finial orb + collar + base
                p.moveTo(w * 0.21f, h * 0.86f)
                p.lineTo(w * 0.79f, h * 0.86f)
                p.quadraticTo(w * 0.75f, h * 0.73f, w * 0.62f, h * 0.67f)
                p.quadraticTo(w * 0.68f, h * 0.44f, cx, h * 0.22f)
                p.quadraticTo(w * 0.32f, h * 0.44f, w * 0.38f, h * 0.67f)
                p.quadraticTo(w * 0.25f, h * 0.73f, w * 0.21f, h * 0.86f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                drawCircle(bodyBrush, radius = w * 0.075f, center = Offset(cx, h * 0.16f))
                drawCircle(outlineColor, radius = w * 0.075f, center = Offset(cx, h * 0.16f), style = Stroke(strokeW * 0.85f))
                // Diagonal miter slit
                drawLine(detailColor, Offset(w * 0.43f, h * 0.46f), Offset(w * 0.58f, h * 0.32f), strokeW * 1.15f, cap = StrokeCap.Round)
                drawLine(detailColor, Offset(w * 0.35f, h * 0.67f), Offset(w * 0.65f, h * 0.67f), strokeW * 0.9f)
            }
            'q' -> {
                // Staunton Queen: 5-point royal coronet + pearled tips + graceful flared base
                p.moveTo(w * 0.21f, h * 0.86f)
                p.lineTo(w * 0.79f, h * 0.86f)
                p.lineTo(w * 0.74f, h * 0.71f)
                p.lineTo(w * 0.83f, h * 0.30f)
                p.lineTo(w * 0.65f, h * 0.50f)
                p.lineTo(w * 0.63f, h * 0.22f)
                p.lineTo(cx, h * 0.46f)
                p.lineTo(w * 0.37f, h * 0.22f)
                p.lineTo(w * 0.35f, h * 0.50f)
                p.lineTo(w * 0.17f, h * 0.30f)
                p.lineTo(w * 0.26f, h * 0.71f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                listOf(
                    Offset(w * 0.17f, h * 0.27f),
                    Offset(w * 0.37f, h * 0.19f),
                    Offset(cx, h * 0.16f),
                    Offset(w * 0.63f, h * 0.19f),
                    Offset(w * 0.83f, h * 0.27f)
                ).forEach { tip ->
                    drawCircle(bodyBrush, radius = w * 0.052f, center = tip)
                    drawCircle(outlineColor, radius = w * 0.052f, center = tip, style = Stroke(strokeW * 0.75f))
                }
                drawLine(detailColor, Offset(w * 0.27f, h * 0.73f), Offset(w * 0.73f, h * 0.73f), strokeW * 0.9f)
            }
            else -> {
                // Staunton King: regal cross finial + arched twin crown lobes + broad base
                // Cross finial
                drawLine(outlineColor, Offset(cx, h * 0.08f), Offset(cx, h * 0.28f), strokeW * 1.8f, cap = StrokeCap.Round)
                drawLine(outlineColor, Offset(w * 0.39f, h * 0.15f), Offset(w * 0.61f, h * 0.15f), strokeW * 1.6f, cap = StrokeCap.Round)
                drawLine(if (isWhite) Color.White else VaultPalette.Gold, Offset(cx, h * 0.09f), Offset(cx, h * 0.26f), strokeW * 0.9f, cap = StrokeCap.Round)
                drawLine(if (isWhite) Color.White else VaultPalette.Gold, Offset(w * 0.40f, h * 0.15f), Offset(w * 0.60f, h * 0.15f), strokeW * 0.85f, cap = StrokeCap.Round)

                p.moveTo(w * 0.20f, h * 0.86f)
                p.lineTo(w * 0.80f, h * 0.86f)
                p.lineTo(w * 0.74f, h * 0.68f)
                p.quadraticTo(w * 0.84f, h * 0.42f, w * 0.67f, h * 0.31f)
                p.quadraticTo(w * 0.56f, h * 0.25f, cx, h * 0.35f)
                p.quadraticTo(w * 0.44f, h * 0.25f, w * 0.33f, h * 0.31f)
                p.quadraticTo(w * 0.16f, h * 0.42f, w * 0.26f, h * 0.68f)
                p.close()
                drawPath(p, bodyBrush)
                drawPath(p, outlineColor, style = Stroke(strokeW))
                drawLine(detailColor, Offset(w * 0.27f, h * 0.72f), Offset(w * 0.73f, h * 0.72f), strokeW * 0.95f)
                drawLine(detailColor, Offset(w * 0.30f, h * 0.64f), Offset(w * 0.70f, h * 0.64f), strokeW * 0.8f)
            }
        }
    }
}

// ==================== #11 GRANDMASTER CHESS (VECTOR STAUNTON + WHITE/BLACK/2P + AI OPPONENT) ====================
@Composable
fun ChessBotGame(state: TopGamesUiState, store: TopGamesStore) {
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.CHESS_BOT).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 11) }
    val levelAutoSkill = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> BotSkillLevel.CASUAL
        com.topgames.core.DifficultyTier.MEDIUM -> BotSkillLevel.CLUB
        com.topgames.core.DifficultyTier.HARD,
        com.topgames.core.DifficultyTier.MASTER -> BotSkillLevel.GRANDMASTER
    }
    val botSkill = if (currentLevel > 1) levelAutoSkill else BotSkillLevel.fromId(state.config.botSkillId)
    // 0 = Play White vs AI, 1 = Play Black vs AI, 2 = 2P Pass & Play
    var playMode by remember { mutableStateOf(0) }
    val vsBot = playMode != 2
    val humanIsWhite = playMode != 1
    var board by remember { mutableStateOf(ChessEngine.initialBoard()) }
    var history by remember { mutableStateOf<List<Array<CharArray>>>(emptyList()) }
    var whiteTurn by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastMove by remember { mutableStateOf<ChessMove?>(null) }
    var botThinking by remember { mutableStateOf(false) }
    var botNote by remember { mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • Your move (White) vs ${botSkill.label} AI.") }
    var gameEnded by remember { mutableStateOf(false) }

    val legalAll = remember(board, whiteTurn) { ChessEngine.legalMoves(board, whiteTurn) }
    val selectedMoves = remember(legalAll, selected) {
        val sel = selected ?: return@remember emptyList()
        legalAll.filter { it.fromR == sel.first && it.fromC == sel.second }
    }
    val inCheck = remember(board, whiteTurn) { ChessEngine.isInCheck(board, whiteTurn) }
    val isBotTurn = vsBot && (whiteTurn != humanIsWhite)

    fun resetChess(newMode: Int) {
        playMode = newMode
        board = ChessEngine.initialBoard()
        history = emptyList()
        whiteTurn = true
        selected = null
        lastMove = null
        botThinking = false
        gameEnded = false
        botNote = when (newMode) {
            0 -> "Your move (White) vs ${botSkill.label} AI."
            1 -> "Playing Black — ${botSkill.label} AI opening with White…"
            else -> "2-Player Pass & Play • White to move."
        }
        store.clearOutcome()
        store.playTap()
    }

    LaunchedEffect(board, whiteTurn, playMode) {
        if (legalAll.isEmpty() && !gameEnded) {
            gameEnded = true
            if (inCheck) {
                val winnerIsWhite = !whiteTurn
                val humanWon = !vsBot || (winnerIsWhite == humanIsWhite)
                if (humanWon) {
                    val msg = if (vsBot) "Checkmate vs ${botSkill.label} AI!" else if (winnerIsWhite) "White Wins by Checkmate!" else "Black Wins by Checkmate!"
                    botNote = msg
                    store.recordWin(GameId.CHESS_BOT, 500 + botSkill.depth * 150, msg)
                } else {
                    botNote = "Checkmate — ${botSkill.label} AI Wins!"
                    store.recordLoss(GameId.CHESS_BOT, "${botSkill.label} AI Wins!", "Checkmate — ready for a rematch?")
                }
            } else {
                botNote = "Stalemate — Draw!"
                store.recordDraw(GameId.CHESS_BOT, "Stalemate — Draw!", "No legal moves left — evenly matched!")
            }
            return@LaunchedEffect
        }
        if (isBotTurn && !gameEnded) {
            botThinking = true
            botNote = "${botSkill.label} AI thinking…"
            delay(260L)
            val res = ChessEngine.findBestBotMove(board, botPlaysWhite = !humanIsWhite, skill = botSkill)
            botThinking = false
            val m = res.move
            if (m != null) {
                history = history + listOf(ChessEngine.copyBoard(board))
                board = ChessEngine.applyMove(board, m)
                lastMove = m
                whiteTurn = !whiteTurn
                store.playWoodPieceThud()
                val files = "abcdefgh"
                val notation = "${files[m.fromC]}${8 - m.fromR}→${files[m.toC]}${8 - m.toR}"
                botNote = "${botSkill.label} AI played $notation • Your turn!"
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Clean Side & Mode Selector: Play White | Play Black | 2P Pass
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Play White", "Play Black", "2P Pass").forEachIndexed { idx, lbl ->
                val sel = playMode == idx
                Surface(
                    onClick = { resetChess(idx) },
                    shape = CircleShape,
                    color = if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f).height(34.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            lbl,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black,
                            color = if (sel) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (inCheck) VaultPalette.Coral.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (inCheck) VaultPalette.Coral else MaterialTheme.colorScheme.outline)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (inCheck && !gameEnded) "CHECK! $botNote" else botNote,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (inCheck) VaultPalette.Coral else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (botThinking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VaultPalette.Gold)
                }
            }
        }

        // Classic 8×8 Tournament Chessboard with Carved Mahogany Frame & Vector Staunton Pieces
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF2B1810),
                border = BorderStroke(3.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 12.dp
            ) {
                Column(Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(10.dp))) {
                    val files = "abcdefgh"
                    for (vr in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            for (vc in 0..7) {
                                // Flip board smoothly when playing as Black
                                val r = if (humanIsWhite) vr else 7 - vr
                                val c = if (humanIsWhite) vc else 7 - vc
                                val piece = board[r][c]
                                val isDark = (r + c) % 2 == 1
                                val isSel = selected == (r to c)
                                val targetMove = selectedMoves.firstOrNull { it.toR == r && it.toC == c }
                                val isLast = lastMove != null && ((lastMove!!.fromR == r && lastMove!!.fromC == c) || (lastMove!!.toR == r && lastMove!!.toC == c))
                                val isKingInCheck = inCheck && piece.lowercaseChar() == 'k' && ChessEngine.isWhite(piece) == whiteTurn
                                val bg = when {
                                    isKingInCheck -> Color(0xFFDC2626).copy(alpha = 0.78f)
                                    isSel -> VaultPalette.Gold.copy(alpha = 0.85f)
                                    isLast -> Color(0xFFEAB308).copy(alpha = 0.42f)
                                    isDark -> Color(0xFF537A5A)
                                    else -> Color(0xFFEEEBD2)
                                }
                                val coordCol = if (isDark) Color(0xFFEEEBD2).copy(alpha = 0.78f) else Color(0xFF537A5A).copy(alpha = 0.82f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(bg)
                                        .then(if (isSel) Modifier.border(2.dp, Color.White.copy(alpha = 0.85f)) else Modifier)
                                        .clickable(enabled = !botThinking && !gameEnded) {
                                            if (targetMove != null) {
                                                history = history + listOf(ChessEngine.copyBoard(board))
                                                board = ChessEngine.applyMove(board, targetMove)
                                                lastMove = targetMove
                                                selected = null
                                                whiteTurn = !whiteTurn
                                                store.playWoodPieceThud()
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
                                    if (vc == 0) {
                                        Text(
                                            "${8 - r}",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = coordCol,
                                            modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp)
                                        )
                                    }
                                    if (vr == 7) {
                                        Text(
                                            "${files[c]}",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = coordCol,
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 1.dp)
                                        )
                                    }
                                    if (piece != '.') {
                                        StauntonChessPiece(
                                            pieceChar = piece,
                                            isWhite = ChessEngine.isWhite(piece),
                                            lifted = isSel,
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                    if (targetMove != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (piece != '.') 34.dp else 13.dp)
                                                .clip(CircleShape)
                                                .then(
                                                    if (piece != '.') Modifier.border(3.dp, VaultPalette.Gold.copy(alpha = 0.85f), CircleShape)
                                                    else Modifier.background(Color(0xFF0F172A).copy(alpha = 0.34f))
                                                )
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
                        selected = null; lastMove = null; gameEnded = false
                        whiteTurn = if (vsBot) humanIsWhite else !whiteTurn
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
            ) { Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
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

// ==================== #12 CHECKERS / DRAUGHTS (VS THINKING BOT & 2P PASS & PLAY) ====================
@Composable
fun CheckersBotGame(state: TopGamesUiState, store: TopGamesStore) {
    // 0=empty, 1=White man, 2=White king, 3=Red man, 4=Red king
    fun startBoard(): List<List<Int>> {
        val b = MutableList(8) { MutableList(8) { 0 } }
        for (r in 0..2) for (c in 0..7) if ((r + c) % 2 == 1) b[r][c] = 3
        for (r in 5..7) for (c in 0..7) if ((r + c) % 2 == 1) b[r][c] = 1
        return b
    }

    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.CHECKERS_BOT).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 12) }

    var vsBot by remember(sessionKey) { mutableStateOf(true) }
    var board by remember(sessionKey) { mutableStateOf(startBoard()) }
    var playerTurn by remember(sessionKey) { mutableStateOf(true) } // true = Player 1 (Ivory), false = Bot / Player 2 (Crimson)
    var selected by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var chainPiece by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var moveCounter by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • Ivory moves first!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    data class CMove(val fr: Int, val fc: Int, val tr: Int, val tc: Int, val capR: Int = -1, val capC: Int = -1)

    fun capturesForPiece(b: List<List<Int>>, r: Int, c: Int, isPlayer: Boolean): List<CMove> {
        val p = b[r][c]
        val isKing = p == 2 || p == 4
        val rowDirs = when {
            isKing -> listOf(-1, 1)
            isPlayer -> listOf(-1)
            else -> listOf(1)
        }
        val out = mutableListOf<CMove>()
        for (dr in rowDirs) for (dc in listOf(-1, 1)) {
            val nr = r + dr; val nc = c + dc
            val jr = r + dr * 2; val jc = c + dc * 2
            if (jr in 0..7 && jc in 0..7 && b[jr][jc] == 0) {
                val mid = b[nr][nc]
                val isOpp = if (isPlayer) (mid == 3 || mid == 4) else (mid == 1 || mid == 2)
                if (isOpp) out.add(CMove(r, c, jr, jc, nr, nc))
            }
        }
        return out
    }

    fun movesFor(b: List<List<Int>>, isPlayer: Boolean, forcedFrom: Pair<Int, Int>? = null): List<CMove> {
        if (forcedFrom != null) return capturesForPiece(b, forcedFrom.first, forcedFrom.second, isPlayer)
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
            }
            captures.addAll(capturesForPiece(b, r, c, isPlayer))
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

    val allMoves = remember(board, playerTurn, chainPiece) { movesFor(board, playerTurn, chainPiece) }
    val selMoves = remember(allMoves, selected) { selected?.let { s -> allMoves.filter { it.fr == s.first && it.fc == s.second } } ?: emptyList() }

    LaunchedEffect(board, playerTurn, vsBot, finished, chainPiece) {
        if (finished) return@LaunchedEffect
        val curMoves = movesFor(board, playerTurn, chainPiece)
        if (curMoves.isEmpty()) {
            finished = true
            val scoreBonus = 320 + currentLevel * 40
            if (!playerTurn) {
                status = if (vsBot) "You Win Checkers Lv.$currentLevel!" else "Player 1 (Ivory) Wins!"
                store.recordWin(GameId.CHECKERS_BOT, scoreBonus, if (vsBot) "Checkers Lv.$currentLevel Victory!" else "Player 1 (Ivory) Wins Checkers!")
            } else {
                status = if (vsBot) "Thinking Bot Wins Checkers!" else "Player 2 (Crimson) Wins!"
                if (vsBot) store.recordLoss(GameId.CHECKERS_BOT, "Thinking Bot Wins Checkers!", "No legal moves left — tap New Match to bounce back!")
                else store.recordWin(GameId.CHECKERS_BOT, scoreBonus, "Player 2 (Crimson) Wins Checkers!")
            }
            return@LaunchedEffect
        }
        if (vsBot && !playerTurn) {
            delay(280L)
            val rng = Random(levelProfile.seed + moveCounter * 17)
            val pick = when (levelProfile.tier) {
                com.topgames.core.DifficultyTier.EASY -> {
                    // Friendly Lv.1-3 AI: takes captures, otherwise mixes casual moves so players can win cleanly
                    val caps = curMoves.filter { it.capR >= 0 }
                    if (caps.isNotEmpty()) caps[rng.nextInt(caps.size)]
                    else if (rng.nextInt(100) < 48) curMoves[rng.nextInt(curMoves.size)]
                    else curMoves.maxByOrNull { it.tr * 2 + (if (it.tc in 2..5) 2 else 0) }!!
                }
                com.topgames.core.DifficultyTier.MEDIUM -> {
                    curMoves.maxByOrNull { (if (it.capR >= 0) 50 else 0) + it.tr * 4 + (if (it.tc == 0 || it.tc == 7) 4 else 1) }!!
                }
                com.topgames.core.DifficultyTier.HARD, com.topgames.core.DifficultyTier.MASTER -> {
                    // 2-ply lookahead: evaluate resulting material + avoid giving free jumps!
                    curMoves.maxByOrNull { m ->
                        val after = applyCMove(board, m)
                        val oppReplies = movesFor(after, true)
                        val oppCanCapture = oppReplies.any { it.capR >= 0 }
                        val extraJump = if (m.capR >= 0 && capturesForPiece(after, m.tr, m.tc, false).isNotEmpty()) 45 else 0
                        val kingBonus = if (m.tr == 7) 35 else 0
                        (if (m.capR >= 0) 65 else 0) + extraJump + kingBonus + m.tr * 3 - (if (oppCanCapture) 55 else 0)
                    }!!
                }
            }
            val nextBoard = applyCMove(board, pick)
            board = nextBoard
            moveCounter++
            store.playWoodPieceThud()
            val followUps = if (pick.capR >= 0) capturesForPiece(nextBoard, pick.tr, pick.tc, false) else emptyList()
            if (followUps.isNotEmpty()) {
                chainPiece = pick.tr to pick.tc
                status = "Bot double-jumping…"
            } else {
                chainPiece = null
                playerTurn = true
                status = if (pick.capR >= 0) "Bot captured! Your turn." else "Bot moved. Your turn!"
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { vsBot = true; board = startBoard(); playerTurn = true; selected = null; chainPiece = null; finished = false; status = "Lv.$currentLevel (${levelProfile.tier.label}) vs Bot!" },
                shape = CircleShape,
                color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Thinking Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) } }
            Surface(
                onClick = { vsBot = false; board = startBoard(); playerTurn = true; selected = null; chainPiece = null; finished = false; status = "2P Pass & Play — Player 1 (Ivory) starts!" },
                shape = CircleShape,
                color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) } }
        }

        val myCount = board.sumOf { row -> row.count { it == 1 || it == 2 } }
        val oppCount = board.sumOf { row -> row.count { it == 3 || it == 4 } }
        VaultStatBar(
            listOf(
                (if (vsBot) "You" else "P1 Ivory") to "$myCount",
                (if (vsBot) "AI" else "P2 Red") to "$oppCount",
                "Turn" to if (playerTurn) (if (vsBot) "Yours" else "P1 Ivory") else (if (vsBot) "AI…" else "P2 Red")
            )
        )
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 14.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Brass corner brackets
                    Canvas(Modifier.fillMaxSize()) {
                        val b = 18f
                        val gold = VaultPalette.Gold
                        drawLine(gold, Offset(4f, 4f), Offset(4f + b, 4f), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(4f, 4f), Offset(4f, 4f + b), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(size.width - 4f, 4f), Offset(size.width - 4f - b, 4f), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(size.width - 4f, 4f), Offset(size.width - 4f, 4f + b), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(4f, size.height - 4f), Offset(4f + b, size.height - 4f), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(4f, size.height - 4f), Offset(4f, size.height - 4f - b), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(size.width - 4f, size.height - 4f), Offset(size.width - 4f - b, size.height - 4f), 3.5f, StrokeCap.Round)
                        drawLine(gold, Offset(size.width - 4f, size.height - 4f), Offset(size.width - 4f, size.height - 4f - b), 3.5f, StrokeCap.Round)
                    }
                    Column(Modifier.fillMaxSize().padding(7.dp).clip(RoundedCornerShape(11.dp))) {
                        for (r in 0..7) {
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                for (c in 0..7) {
                                    val p = board[r][c]
                                    val dark = (r + c) % 2 == 1
                                    val moveHit = selMoves.firstOrNull { it.tr == r && it.tc == c }
                                    val isSel = selected == (r to c)
                                    val canTap = !finished && (playerTurn || !vsBot)
                                    val liftScale by animateFloatAsState(
                                        targetValue = if (isSel) 1.14f else 1.0f,
                                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                        label = "checkerLift"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f).fillMaxHeight()
                                            .background(if (isSel) VaultPalette.Gold.copy(alpha = 0.55f) else if (dark) Color(0xFF5D3418) else Color(0xFFF3E2C7))
                                            .clickable(enabled = canTap) {
                                                if (moveHit != null) {
                                                    val nextBoard = applyCMove(board, moveHit)
                                                    board = nextBoard
                                                    moveCounter++
                                                    store.playWoodPieceThud()
                                                    val moreJumps = if (moveHit.capR >= 0) capturesForPiece(nextBoard, moveHit.tr, moveHit.tc, playerTurn) else emptyList()
                                                    if (moreJumps.isNotEmpty()) {
                                                        chainPiece = moveHit.tr to moveHit.tc
                                                        selected = moveHit.tr to moveHit.tc
                                                        status = "Multi-jump! Tap the next emerald target!"
                                                    } else {
                                                        chainPiece = null
                                                        selected = null
                                                        playerTurn = !playerTurn
                                                        if (!vsBot) {
                                                            status = if (playerTurn) "Player 1 (Ivory) to move" else "Player 2 (Crimson) to move"
                                                        }
                                                    }
                                                } else if (chainPiece == null) {
                                                    val isOwn = if (playerTurn) (p == 1 || p == 2) else (p == 3 || p == 4)
                                                    if (isOwn) {
                                                        selected = r to c; store.playTap()
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (p != 0) {
                                            val isIvory = p == 1 || p == 2
                                            val isKing = p == 2 || p == 4
                                            // Soft 3D cast drop shadow beneath each turned wooden disc
                                            Box(
                                                Modifier
                                                    .fillMaxSize(0.80f)
                                                    .offset(x = 1.5.dp, y = if (isSel) 4.5.dp else 2.5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = if (isSel) 0.42f else 0.30f))
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isIvory) Color(0xFFF8FAFC) else Color(0xFF991B1B),
                                                border = BorderStroke(if (isKing || isSel) 2.2.dp else 1.4.dp, if (isKing || isSel) VaultPalette.Gold else Color.White.copy(alpha = 0.28f)),
                                                shadowElevation = if (isSel) 12.dp else 6.dp,
                                                modifier = Modifier
                                                    .fillMaxSize(0.80f)
                                                    .graphicsLayer {
                                                        scaleX = liftScale
                                                        scaleY = liftScale
                                                        translationY = if (isSel) -5f else 0f
                                                    }
                                            ) {
                                                Box(
                                                    Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            if (isIvory) Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1E8D6), Color(0xFFBCA88A)))
                                                            else Brush.radialGradient(listOf(Color(0xFFF87171), Color(0xFFB91C1C), Color(0xFF5A0F1B)))
                                                        )
                                                        .padding(3.5.dp)
                                                        .border(1.2.dp, if (isIvory) Color(0x44475569) else Color(0x55FFFFFF), CircleShape)
                                                        .padding(3.dp)
                                                        .border(0.8.dp, if (isIvory) Color(0x33475569) else Color(0x44FFFFFF), CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isKing) Text("♛", fontSize = 15.sp, color = VaultPalette.Gold, fontWeight = FontWeight.Black)
                                                }
                                            }
                                        } else if (moveHit != null) {
                                            Box(
                                                Modifier
                                                    .size(if (moveHit.capR >= 0) 20.dp else 14.dp)
                                                    .clip(CircleShape)
                                                    .background(if (moveHit.capR >= 0) VaultPalette.Gold else VaultPalette.Emerald.copy(alpha = 0.88f))
                                                    .border(2.dp, Color.White, CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { board = startBoard(); playerTurn = true; selected = null; chainPiece = null; finished = false; status = if (vsBot) "Fresh Checkers Lv.$currentLevel match!" else "2P Match — Player 1 starts!" },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text("New Checkers Match", fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
        }
    }
}

// ==================== #13 REVERSI / OTHELLO (3D ROTATION-Y CASCADING FLIP WAVE + 2P PASS) ====================
@Composable
fun ReversiBotGame(state: TopGamesUiState, store: TopGamesStore) {
    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.REVERSI_BOT).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 13) }

    var vsBot by remember(sessionKey) { mutableStateOf(true) }
    var board by remember(sessionKey) { mutableStateOf(ReversiEngine.initialBoard()) }
    var playerTurn by remember(sessionKey) { mutableStateOf(true) } // true = Player 1 (Obsidian), false = AI / Player 2 (Ivory)
    var moveCount by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • Tap any gold dot to flip discs!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }
    var lastMoveOrigin by remember(sessionKey) { mutableStateOf(3 to 3) }

    val valid = remember(board, playerTurn) { ReversiEngine.validMoves(board, if (playerTurn) 1 else 2) }
    val p1 = board.sumOf { row -> row.count { it == 1 } }
    val p2 = board.sumOf { row -> row.count { it == 2 } }
    val p1Share = (p1.toFloat() / (p1 + p2).coerceAtLeast(1).toFloat()).coerceIn(0.05f, 0.95f)

    LaunchedEffect(board, playerTurn, vsBot, finished) {
        if (finished) return@LaunchedEffect
        val m1 = ReversiEngine.validMoves(board, 1)
        val m2 = ReversiEngine.validMoves(board, 2)
        if (m1.isEmpty() && m2.isEmpty()) {
            finished = true
            when {
                p1 > p2 -> {
                    status = if (vsBot) "You Win Reversi $p1 – $p2!" else "Player 1 (Obsidian) Wins $p1 – $p2!"
                    store.recordWin(GameId.REVERSI_BOT, p1 * 12 + currentLevel * 30, status)
                }
                p2 > p1 -> {
                    status = if (vsBot) "AI Opponent Wins $p2 – $p1!" else "Player 2 (Ivory) Wins $p2 – $p1!"
                    if (vsBot) store.recordLoss(GameId.REVERSI_BOT, "AI Opponent Wins Reversi!", "Final discs: AI $p2 – You $p1. Try locking the corners!")
                    else store.recordWin(GameId.REVERSI_BOT, p2 * 12, status)
                }
                else -> {
                    status = "Draw $p1 – $p2!"
                    store.recordDraw(GameId.REVERSI_BOT, "Reversi Draw $p1 – $p2!", "Both players finished with equal discs!")
                }
            }
            return@LaunchedEffect
        }
        if (playerTurn && m1.isEmpty()) {
            status = if (vsBot) "No legal moves — passing to AI…" else "Player 1 has no moves — Player 2's turn!"
            delay(400L); playerTurn = false
        } else if (!playerTurn && !vsBot && m2.isEmpty()) {
            status = "Player 2 has no moves — Player 1's turn!"
            delay(400L); playerTurn = true
        } else if (vsBot && !playerTurn) {
            delay(280L)
            val rng = Random(levelProfile.seed + moveCount * 29)
            val pick = when (levelProfile.tier) {
                com.topgames.core.DifficultyTier.EASY -> {
                    // Friendly Lv.1-3 AI: mixes casual plays with greedy flips so players can lock corners and win!
                    if (m2.isNotEmpty() && rng.nextInt(100) < 55) m2[rng.nextInt(m2.size)]
                    else ReversiEngine.bestBotMove(board)
                }
                com.topgames.core.DifficultyTier.MEDIUM -> {
                    if (m2.isNotEmpty() && rng.nextInt(100) < 22) m2[rng.nextInt(m2.size)]
                    else ReversiEngine.bestBotMove(board)
                }
                else -> ReversiEngine.bestBotMove(board)
            }
            if (pick != null) {
                lastMoveOrigin = pick
                board = ReversiEngine.applyMove(board, pick.first, pick.second, 2)
                moveCount++
                store.playWoodPieceThud()
                status = "AI played (${pick.first + 1}, ${pick.second + 1}). Your turn!"
            } else status = "AI passes — your turn!"
            playerTurn = true
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { vsBot = true; board = ReversiEngine.initialBoard(); playerTurn = true; finished = false; status = "Lv.$currentLevel (${levelProfile.tier.label}) vs AI!" },
                shape = CircleShape,
                color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs AI Opponent", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) } }
            Surface(
                onClick = { vsBot = false; board = ReversiEngine.initialBoard(); playerTurn = true; finished = false; status = "2P Pass & Play — Player 1 (Obsidian) starts!" },
                shape = CircleShape,
                color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f).height(34.dp)
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) } }
        }

        VaultStatBar(
            listOf(
                (if (vsBot) "You (Obsidian)" else "P1 (Obsidian)") to "$p1",
                (if (vsBot) "AI (Ivory)" else "P2 (Ivory)") to "$p2",
                "Turn" to if (playerTurn) (if (vsBot) "Yours" else "P1") else (if (vsBot) "AI…" else "P2")
            )
        )
        // Live Obsidian vs Ivory Disc Territory Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape)
                .border(1.dp, VaultPalette.Gold.copy(alpha = 0.45f), CircleShape)
        ) {
            Box(Modifier.weight(p1Share).fillMaxHeight().background(Color(0xFF1E293B)))
            Box(Modifier.weight(1f - p1Share).fillMaxHeight().background(Color(0xFFF3ECDD)))
        }
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 14.dp
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF062C20))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.5.dp)
                ) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                            for (c in 0..7) {
                                val cell = board[r][c]
                                val humanCanPlay = !finished && (playerTurn || !vsBot)
                                val isValid = humanCanPlay && (r to c) in valid
                                val distFromOrigin = maxOf(abs(r - lastMoveOrigin.first), abs(c - lastMoveOrigin.second))
                                val flipDeg by animateFloatAsState(
                                    targetValue = if (cell == 2) 180f else 0f,
                                    animationSpec = tween(durationMillis = 320, delayMillis = (distFromOrigin * 45).coerceAtMost(280), easing = FastOutSlowInEasing),
                                    label = "reversiFlip_${r}_$c"
                                )
                                val showIvory = flipDeg > 90f

                                Box(
                                    modifier = Modifier
                                        .weight(1f).fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Brush.radialGradient(listOf(Color(0xFF0E6E4E), Color(0xFF074934))))
                                        .clickable(enabled = isValid) {
                                            val token = if (playerTurn) 1 else 2
                                            lastMoveOrigin = r to c
                                            board = ReversiEngine.applyMove(board, r, c, token)
                                            moveCount++
                                            playerTurn = !playerTurn
                                            store.playWoodPieceThud()
                                            if (!vsBot) {
                                                status = if (playerTurn) "Player 1 (Obsidian) to move" else "Player 2 (Ivory) to move"
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Recessed circular disc well
                                    Box(
                                        Modifier
                                            .fillMaxSize(0.86f)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.14f))
                                            .border(0.6.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                    )
                                    if (cell != 0) {
                                        // Soft 3D cast drop shadow beneath each flipping disc
                                        Box(
                                            Modifier
                                                .fillMaxSize(0.82f)
                                                .offset(x = 1.dp, y = 2.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.34f))
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (showIvory) Color(0xFFFFFDF7) else Color(0xFF0F172A),
                                            border = BorderStroke(1.6.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                                            shadowElevation = 7.dp,
                                            modifier = Modifier
                                                .fillMaxSize(0.82f)
                                                .graphicsLayer {
                                                    rotationY = flipDeg
                                                    cameraDistance = 12f * density
                                                }
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        if (showIvory) Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3ECDD), Color(0xFFC2B79E)))
                                                        else Brush.radialGradient(listOf(Color(0xFF475569), Color(0xFF131A26), Color(0xFF05070C)))
                                                    )
                                                    .padding(3.dp)
                                                    .border(0.9.dp, Color.White.copy(alpha = if (showIvory) 0.55f else 0.22f), CircleShape)
                                            )
                                        }
                                    } else if (isValid) {
                                        Box(
                                            Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(VaultPalette.Gold.copy(alpha = 0.88f))
                                                .border(1.5.dp, Color.White, CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { board = ReversiEngine.initialBoard(); playerTurn = true; finished = false; status = if (vsBot) "Fresh Reversi Lv.$currentLevel match!" else "2P Match — Player 1 (Obsidian) starts!" },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text("Restart Reversi", fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
        }
    }
}

// ==================== #14 FOUR-IN-A-ROW — 3D SAPPHIRE RACK, GRAVITY DROP BOUNCE & INFINITE AI LADDER ====================
private fun fourInRowWinningCells(grid: List<List<Int>>): Set<Pair<Int, Int>> {
    val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
    for (r in 0..5) {
        for (c in 0..6) {
            val v = grid[r][c]
            if (v == 0) continue
            for ((dr, dc) in dirs) {
                val line = (0..3).map { k -> (r + dr * k) to (c + dc * k) }
                if (line.all { (nr, nc) -> nr in 0..5 && nc in 0..6 && grid[nr][nc] == v }) {
                    return line.toSet()
                }
            }
        }
    }
    return emptySet()
}

@Composable
fun FourInRowBotGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 14) }
    val skill = remember(activeLevel) {
        when {
            activeLevel <= 3 -> BotSkillLevel.CASUAL
            activeLevel <= 7 -> BotSkillLevel.CLUB
            else -> BotSkillLevel.GRANDMASTER
        }
    }
    var vsBot by remember { mutableStateOf(true) }
    var grid by remember(activeLevel, state.gameSessionKey) { mutableStateOf(List(6) { List(7) { 0 } }) }
    var p1Turn by remember(activeLevel, state.gameSessionKey) { mutableStateOf(true) }
    var winner by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) } // 0 = playing, 1 = Gold, 2 = Ruby, 3 = Draw
    var lastDrop by remember(activeLevel, state.gameSessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var dropAnimTick by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val dropProgress = remember { Animatable(1f) }
    var winCells by remember(activeLevel, state.gameSessionKey) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }

    fun toMutable(g: List<List<Int>>) = g.map { it.toIntArray() }

    LaunchedEffect(dropAnimTick) {
        if (dropAnimTick > 0) {
            dropProgress.snapTo(0f)
            dropProgress.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f)
            )
        }
    }

    LaunchedEffect(grid, p1Turn, vsBot, winner) {
        if (vsBot && !p1Turn && winner == 0) {
            delay(280L)
            val m = toMutable(grid)
            val col = FourInRowBot.bestColumn(m, skill)
            if (col >= 0) {
                val r = FourInRowBot.dropRow(m, col)
                m[r][col] = 2
                val nextGrid = m.map { it.toList() }
                val w = FourInRowBot.checkWinner(m)
                val full = m.all { row -> row.all { it != 0 } }
                grid = nextGrid
                lastDrop = r to col
                dropAnimTick++
                winCells = if (w != 0) fourInRowWinningCells(nextGrid) else emptySet()
                winner = if (w != 0) w else if (full) 3 else 0
                p1Turn = true
                store.playWoodPieceThud()
                if (w == 2) store.recordVaultLoss(state.activeVaultGame, "AI Connects Four!", "Try controlling the center columns on Lv.$activeLevel!")
                else if (w == 0 && full) store.recordVaultDraw(state.activeVaultGame, "Four-in-a-Row Draw!", "Every slot filled — ready for a rematch?")
            }
        }
    }

    val goldCount = grid.sumOf { row -> row.count { it == 1 } }
    val rubyCount = grid.sumOf { row -> row.count { it == 2 } }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = {
                    store.playTap()
                    vsBot = true
                    grid = List(6) { List(7) { 0 } }
                    p1Turn = true; winner = 0; lastDrop = null; winCells = emptySet()
                },
                shape = CircleShape,
                color = if (vsBot) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.dp, if (vsBot) VaultPalette.Gold else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "vs ${profile.tier.label} AI",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (vsBot) Color(0xFF0B0E14) else Color(0xFFE2E8F0),
                        maxLines = 1, softWrap = false
                    )
                }
            }
            Surface(
                onClick = {
                    store.playTap()
                    vsBot = false
                    grid = List(6) { List(7) { 0 } }
                    p1Turn = true; winner = 0; lastDrop = null; winCells = emptySet()
                },
                shape = CircleShape,
                color = if (!vsBot) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.dp, if (!vsBot) VaultPalette.Gold else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "2P Pass & Play",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (!vsBot) Color(0xFF0B0E14) else Color(0xFFE2E8F0),
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }

        VaultStatBar(
            listOf(
                "Gold (You)" to "$goldCount",
                "Level" to "Lv.$activeLevel ${profile.tier.label}",
                (if (vsBot) "Ruby AI" else "Ruby P2") to "$rubyCount"
            )
        )

        // Active Turn Pill
        Surface(
            shape = CircleShape,
            color = Color(0xFF151B26),
            border = BorderStroke(1.2.dp, if (p1Turn) VaultPalette.Gold else VaultPalette.Coral),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(10.dp).clip(CircleShape)
                        .background(if (p1Turn) VaultPalette.Gold else VaultPalette.Coral)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when (winner) {
                        1 -> "Gold Connects Four!"
                        2 -> if (vsBot) "Ruby AI Wins!" else "Ruby Player 2 Wins!"
                        3 -> "Board Full — Draw!"
                        else -> if (p1Turn) "GOLD TURN • Tap any column to drop" else if (vsBot) "RUBY AI THINKING…" else "RUBY TURN • Tap any column to drop"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1, softWrap = false
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val w = minOf(maxWidth, maxHeight * 1.12f, 390.dp)
            val animT = dropProgress.value
            Surface(
                modifier = Modifier.width(w).aspectRatio(7f / 6.35f),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E2559),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 16.dp
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E40AF), Color(0xFF172554), Color(0xFF0B1437))))
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (c in 0..6) {
                            val colHasSpace = grid[0][c] == 0
                            Column(
                                modifier = Modifier
                                    .weight(1f).fillMaxHeight()
                                    .clickable(enabled = winner == 0 && (p1Turn || !vsBot) && colHasSpace) {
                                        val m = toMutable(grid)
                                        val r = FourInRowBot.dropRow(m, c)
                                        if (r >= 0) {
                                            val token = if (p1Turn) 1 else 2
                                            m[r][c] = token
                                            val nextGrid = m.map { it.toList() }
                                            val wRes = FourInRowBot.checkWinner(m)
                                            val full = m.all { row -> row.all { it != 0 } }
                                            grid = nextGrid
                                            lastDrop = r to colOrSelf(c)
                                            dropAnimTick++
                                            winCells = if (wRes != 0) fourInRowWinningCells(nextGrid) else emptySet()
                                            winner = if (wRes != 0) wRes else if (full) 3 else 0
                                            p1Turn = !p1Turn
                                            store.playWoodPieceThud()
                                            if (wRes == 1) store.recordVaultWin(state.activeVaultGame, 260 + activeLevel * 50, if (vsBot) "Four-in-a-Row Lv.$activeLevel Won!" else "Player 1 (Gold) Wins!")
                                            else if (wRes == 2) store.recordVaultWin(state.activeVaultGame, 260 + activeLevel * 50, "Player 2 (Ruby) Wins!")
                                            else if (full) store.recordVaultDraw(state.activeVaultGame, "Four-in-a-Row Draw!", "Every slot filled — rematch?")
                                        } else store.playError()
                                    },
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Subtle top drop chevron
                                Text(
                                    "▾",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (colHasSpace && winner == 0) (if (p1Turn) VaultPalette.Gold else VaultPalette.Coral).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.14f)
                                )
                                for (r in 0..5) {
                                    val cell = grid[r][c]
                                    val isWinning = (r to c) in winCells
                                    val isJustDropped = lastDrop == (r to c)
                                    val yDropOffset = if (isJustDropped) (-((r + 1) * 44f) * (1f - animT)) else 0f
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(Brush.radialGradient(listOf(Color(0xFF060913), Color(0xFF0E162B))))
                                            .border(
                                                if (isWinning) 2.6.dp else 1.4.dp,
                                                if (isWinning) Color(0xFFFDE047) else Color(0xFF3B82F6).copy(alpha = 0.45f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (cell != 0) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize(0.88f)
                                                    .graphicsLayer { translationY = yDropOffset }
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (cell == 1) {
                                                            Brush.radialGradient(listOf(Color(0xFFFEF9C3), VaultPalette.Gold, Color(0xFFB45309)))
                                                        } else {
                                                            Brush.radialGradient(listOf(Color(0xFFFECACA), Color(0xFFEF4444), Color(0xFF991B1B)))
                                                        }
                                                    )
                                                    .border(
                                                        1.5.dp,
                                                        Color.White.copy(alpha = if (isWinning) 0.95f else 0.55f),
                                                        CircleShape
                                                    )
                                            ) {
                                                // Concentric turned-disc inner lathe ring
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .fillMaxSize(0.62f)
                                                        .border(1.4.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                store.playTap()
                grid = List(6) { List(7) { 0 } }
                p1Turn = true; winner = 0; lastDrop = null; winCells = emptySet()
            },
            modifier = Modifier.fillMaxWidth().height(38.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset Rack", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

private fun colOrSelf(c: Int): Int = c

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
        VaultStatBar(listOf("You" to "$s1", "AI" to "$s2", "Turn" to if (s1 + s2 == 9) "Finished" else if (p1Turn) "Yours" else "AI…"))
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            // Editorial Cream Paper (#F7F3EB) Board with Walnut & Brushed Gold Trim
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 12.dp
            ) {
                Box(
                    Modifier
                        .padding(6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFF7F3EB))
                        .border(1.dp, Color(0xFFD6CCB8), RoundedCornerShape(16.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        for (r in 0..3) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                for (c in 0..3) {
                                    // 3-Layer Brushed Brass Anchor Peg
                                    Box(
                                        Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Brush.radialGradient(listOf(Color(0xFFFDE68A), VaultPalette.Gold, Color(0xFF92400E))))
                                            .border(1.2.dp, Color(0xFF451A03), CircleShape)
                                    )
                                    if (c < 3) {
                                        val owner = hEdges[r][c]
                                        Box(
                                            modifier = Modifier.width(66.dp).height(16.dp).clickable(enabled = p1Turn && owner == 0) { claimEdge(true, r, c, 1) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(if (owner != 0) 7.dp else 3.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when (owner) {
                                                            1 -> VaultPalette.Emerald
                                                            2 -> VaultPalette.Coral
                                                            else -> Color(0xFFD1C7B3)
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                            if (r < 3) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    for (c in 0..3) {
                                        val owner = vEdges[r][c]
                                        Box(
                                            modifier = Modifier.width(16.dp).height(66.dp).clickable(enabled = p1Turn && owner == 0) { claimEdge(false, r, c, 1) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxHeight()
                                                    .width(if (owner != 0) 7.dp else 3.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when (owner) {
                                                            1 -> VaultPalette.Emerald
                                                            2 -> VaultPalette.Coral
                                                            else -> Color(0xFFD1C7B3)
                                                        }
                                                    )
                                            )
                                        }
                                        if (c < 3) {
                                            val bOwner = boxes[r][c]
                                            Box(
                                                modifier = Modifier
                                                    .size(66.dp)
                                                    .padding(4.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        when (bOwner) {
                                                            1 -> VaultPalette.Emerald.copy(alpha = 0.24f)
                                                            2 -> VaultPalette.Coral.copy(alpha = 0.24f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .border(
                                                        if (bOwner != 0) 1.dp else 0.dp,
                                                        if (bOwner == 1) VaultPalette.Emerald.copy(alpha = 0.55f) else if (bOwner == 2) VaultPalette.Coral.copy(alpha = 0.55f) else Color.Transparent,
                                                        RoundedCornerShape(10.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (bOwner != 0) Text(if (bOwner == 1) "YOU" else "AI", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (bOwner == 1) Color(0xFF047857) else Color(0xFFB91C1C))
                                            }
                                        }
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

// ==================== #16 MANCALA (KALAH) — ROSEWOOD BOARD, AGATE PEBBLES & SOWING ARC ====================
@Composable
fun MancalaKalahGame(state: TopGamesUiState, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    // Indices 0..5 = Player pits, 6 = Player store, 7..12 = AI pits, 13 = AI store
    var pits by remember { mutableStateOf(listOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0)) }
    var p1Turn by remember { mutableStateOf(true) }
    var sowing by remember { mutableStateOf(false) }
    var activeSowPit by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf("Tap any lower wooden bowl to sow glass pebbles counter-clockwise.") }

    val pebblePalette = remember {
        listOf(
            Color(0xFF38BDF8), Color(0xFF10B981), Color(0xFFF59E0B),
            Color(0xFFEF4444), Color(0xFFA855F7), Color(0xFFFDE047), Color(0xFFEC4899)
        )
    }

    fun sowAnimated(startIdx: Int, isPlayer: Boolean) {
        if (sowing) return
        val initialSeeds = pits[startIdx]
        if (initialSeeds <= 0) return
        sowing = true
        scope.launch {
            val next = pits.toMutableList()
            var seeds = next[startIdx]
            next[startIdx] = 0
            pits = next.toList()
            var idx = startIdx
            val skipStore = if (isPlayer) 13 else 6
            val myStore = if (isPlayer) 6 else 13
            while (seeds > 0) {
                idx = (idx + 1) % 14
                if (idx == skipStore) continue
                activeSowPit = idx
                next[idx] += 1
                seeds -= 1
                pits = next.toList()
                store.playTap()
                delay(85L)
            }
            activeSowPit = null
            val extraTurn = idx == myStore
            val landedMine = if (isPlayer) idx in 0..5 else idx in 7..12
            if (landedMine && next[idx] == 1) {
                val opp = 12 - idx
                if (next[opp] > 0) {
                    next[myStore] += next[opp] + 1
                    next[opp] = 0; next[idx] = 0
                    pits = next.toList()
                    store.playGood()
                }
            }
            if ((0..5).all { next[it] == 0 } || (7..12).all { next[it] == 0 }) {
                for (i in 0..5) { next[6] += next[i]; next[i] = 0 }
                for (i in 7..12) { next[13] += next[i]; next[i] = 0 }
                pits = next.toList()
                sowing = false
                status = when {
                    next[6] > next[13] -> "You Win Mancala ${next[6]} – ${next[13]}!"
                    next[13] > next[6] -> "AI Opponent Wins ${next[13]} – ${next[6]}!"
                    else -> "Mancala Draw ${next[6]} – ${next[13]}!"
                }
                when {
                    next[6] > next[13] -> store.recordWin(GameId.MANCALA_KALAH, next[6] * 10, "Mancala Victory!")
                    next[13] > next[6] -> store.recordLoss(GameId.MANCALA_KALAH, "AI Opponent Wins Mancala ${next[13]} – ${next[6]}!")
                    else -> store.recordDraw(GameId.MANCALA_KALAH, "Mancala Draw!")
                }
                return@launch
            }
            pits = next.toList()
            if (!extraTurn) p1Turn = !p1Turn
            status = if (extraTurn) (if (isPlayer) "Bonus Turn! Landed in your storehouse!" else "AI earned a bonus turn!")
            else if (p1Turn) "Your turn — pick a lower bowl." else "AI sowing pebbles…"
            store.playClack()
            sowing = false
        }
    }

    LaunchedEffect(pits, p1Turn, sowing) {
        if (!p1Turn && !sowing && (7..12).any { pits[it] > 0 }) {
            delay(300L)
            val options = (7..12).filter { pits[it] > 0 }
            val pick = options.firstOrNull { (it + pits[it]) % 14 == 13 } ?: options.maxByOrNull { pits[it] } ?: options.first()
            sowAnimated(pick, false)
        }
    }

    @Composable
    fun AgateBowl(count: Int, pitIndex: Int, isStore: Boolean, clickable: Boolean, accentText: Color, modifier: Modifier, onClick: (() -> Unit)? = null) {
        val isActive = activeSowPit == pitIndex
        val shape = if (isStore) RoundedCornerShape(24.dp) else CircleShape
        val baseMod = if (onClick != null && clickable) modifier.clickable { onClick() } else modifier
        Surface(
            shape = shape,
            color = Color(0xFF2B1206),
            border = BorderStroke(
                if (isActive) 2.2.dp else if (clickable) 1.4.dp else 0.9.dp,
                when {
                    isActive -> VaultPalette.Gold
                    clickable -> VaultPalette.Gold.copy(alpha = 0.65f)
                    else -> Color(0xFF6B3A1E)
                }
            ),
            shadowElevation = if (isActive) 8.dp else 2.dp,
            modifier = baseMod
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    // Deep carved rosewood recess shadow
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0xFF1F0C04), Color(0xFF3A1A0B), Color(0xFF4F2410)),
                            center = Offset(w * 0.5f, h * 0.56f),
                            radius = maxOf(w, h) * 0.65f
                        )
                    )
                    // Translucent glass/agate pebbles resting inside the bowl
                    val drawCount = count.coerceAtMost(if (isStore) 14 else 9)
                    val pr = (minOf(w, h) * if (isStore) 0.14f else 0.16f).coerceIn(4.5f, 9.5f)
                    for (k in 0 until drawCount) {
                        val angle = k * 2.39996f + pitIndex * 0.7f
                        val distFrac = if (drawCount == 1) 0f else (0.16f + (k.toFloat() / drawCount) * 0.24f)
                        val px = w * 0.5f + cos(angle) * w * distFrac
                        val py = h * 0.5f + sin(angle) * h * (if (isStore) distFrac * 0.78f else distFrac)
                        val col = pebblePalette[(pitIndex * 3 + k) % pebblePalette.size]
                        drawCircle(Color.Black.copy(alpha = 0.42f), pr * 1.05f, Offset(px + 1.5f, py + 2f))
                        drawCircle(
                            Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.72f), col, Color(0xFF090D16).copy(alpha = 0.48f)),
                                center = Offset(px - pr * 0.30f, py - pr * 0.30f),
                                radius = pr * 1.35f
                            ),
                            pr,
                            Offset(px, py)
                        )
                        drawCircle(Color.White.copy(alpha = 0.80f), pr * 0.26f, Offset(px - pr * 0.28f, py - pr * 0.28f))
                    }
                }
                // Crisp count pill over pebbles
                Surface(
                    shape = CircleShape,
                    color = Color(0xBF0B0E14),
                    border = BorderStroke(0.8.dp, accentText.copy(alpha = 0.55f))
                ) {
                    Text(
                        "$count",
                        fontSize = if (isStore) 15.sp else 12.sp,
                        fontWeight = FontWeight.Black,
                        color = accentText,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 620.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Store" to "${pits[6]}", "AI Store" to "${pits[13]}", "Turn" to if (p1Turn) "Yours" else "AI…"))
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            // Hand-Carved Rosewood & Mahogany Folding Board with Central Brass Hinges
            Surface(
                modifier = Modifier.fillMaxWidth().height(232.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF4A210D),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.80f)),
                shadowElevation = 14.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.verticalGradient(listOf(Color(0xFF6B3216), Color(0xFF4A210D), Color(0xFF331507))))
                        for (g in 0 until 18) {
                            val gy = (g + 0.5f) * (size.height / 18f)
                            drawLine(Color(0x201E0A03), Offset(0f, gy), Offset(size.width, gy), 1.5f)
                        }
                        // Folding board center seam & brass hinges
                        drawLine(Color(0x66160802), Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), 2.5f)
                        drawRoundRect(VaultPalette.Gold, Offset(size.width * 0.5f - 8f, 4f), Size(16f, 8f), CornerRadius(3f, 3f))
                        drawRoundRect(VaultPalette.Gold, Offset(size.width * 0.5f - 8f, size.height - 12f), Size(16f, 8f), CornerRadius(3f, 3f))
                    }
                    Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // AI Storehouse (13)
                        AgateBowl(pits[13], 13, true, false, VaultPalette.Coral, Modifier.width(56.dp).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Top Row: AI pits 12 downTo 7
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (i in 12 downTo 7) {
                                    AgateBowl(pits[i], i, false, false, Color(0xFFF8FAFC), Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                            // Bottom Row: Player pits 0..5
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (i in 0..5) {
                                    AgateBowl(
                                        count = pits[i],
                                        pitIndex = i,
                                        isStore = false,
                                        clickable = p1Turn && !sowing && pits[i] > 0,
                                        accentText = VaultPalette.Gold,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onClick = { sowAnimated(i, true) }
                                    )
                                }
                            }
                        }
                        // Player Storehouse (6)
                        AgateBowl(pits[6], 6, true, false, VaultPalette.Gold, Modifier.width(56.dp).fillMaxHeight())
                    }
                }
            }
        }

        Button(
            onClick = { if (!sowing) { pits = listOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0); p1Turn = true; activeSowPit = null } },
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Reset Mancala", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== SHARED ANIMATED 3D PIP DIE ====================
@Composable
private fun AnimatedPipDie(
    value: Int,
    rolling: Boolean,
    accentColor: Color,
    enabled: Boolean,
    onRoll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spinAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(1f) }
    var displayFace by remember { mutableStateOf(value.coerceIn(1, 6)) }

    LaunchedEffect(rolling, value) {
        if (rolling) {
            spinAnim.snapTo(0f)
            launch {
                spinAnim.animateTo(
                    targetValue = 720f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
            }
            launch {
                scaleAnim.animateTo(1.18f, tween(200))
                scaleAnim.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
            repeat(6) { step ->
                displayFace = ((step * 2 + value) % 6) + 1
                delay(65L)
            }
            displayFace = value.coerceIn(1, 6)
        } else {
            displayFace = value.coerceIn(1, 6)
        }
    }

    val dieBg = Color(0xFFFFFDF7)
    Surface(
        onClick = onRoll,
        enabled = enabled && !rolling,
        modifier = modifier
            .size(62.dp)
            .graphicsLayer {
                rotationZ = spinAnim.value
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            },
        shape = RoundedCornerShape(15.dp),
        color = dieBg,
        shadowElevation = 6.dp,
        border = BorderStroke(2.5.dp, if (enabled) accentColor else Color(0xFF94A3B8))
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height
            val r = size.minDimension * 0.135f
            val pipColor = if (displayFace == 1 || displayFace == 6) Color(0xFFDC2626) else Color(0xFF0F172A)
            val l = w * 0.2f
            val m = w * 0.5f
            val ri = w * 0.8f
            val t = h * 0.2f
            val c = h * 0.5f
            val b = h * 0.8f
            val pips = when (displayFace) {
                1 -> listOf(Offset(m, c))
                2 -> listOf(Offset(l, t), Offset(ri, b))
                3 -> listOf(Offset(l, t), Offset(m, c), Offset(ri, b))
                4 -> listOf(Offset(l, t), Offset(ri, t), Offset(l, b), Offset(ri, b))
                5 -> listOf(Offset(l, t), Offset(ri, t), Offset(m, c), Offset(l, b), Offset(ri, b))
                else -> listOf(Offset(l, t), Offset(ri, t), Offset(l, c), Offset(ri, c), Offset(l, b), Offset(ri, b))
            }
            pips.forEach { pt ->
                drawCircle(color = pipColor, radius = r, center = pt)
                drawCircle(color = Color.White.copy(alpha = 0.25f), radius = r * 0.35f, center = Offset(pt.x - r * 0.25f, pt.y - r * 0.25f))
            }
        }
    }
}

// ==================== #17 TIC-TAC-TOE & UNBEATABLE MINIMAX BOT ====================
@Composable
fun UltimateTttGame(state: TopGamesUiState, store: TopGamesStore) {
    var board by remember { mutableStateOf(List(9) { 0 }) }
    var vsBot by remember { mutableStateOf(true) }
    var p1Turn by remember { mutableStateOf(true) }
    var outcomeReported by remember { mutableStateOf(false) }
    val w = TicTacToeBot.winner(board)
    val full = board.all { it != 0 }

    val winningLine = remember(board) {
        val lines = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6)
        )
        lines.firstOrNull { (a, b, c) -> board[a] != 0 && board[a] == board[b] && board[b] == board[c] }?.toSet().orEmpty()
    }

    LaunchedEffect(w, full, vsBot) {
        if (!outcomeReported && (w != 0 || full)) {
            outcomeReported = true
            when {
                w == 1 -> store.recordWin(GameId.ULTIMATE_TTT, 150, if (vsBot) "You Beat Minimax!" else "Player X Wins!")
                w == 2 -> {
                    if (vsBot) store.recordLoss(GameId.ULTIMATE_TTT, "Minimax Bot Wins! Try the corners & center.")
                    else store.recordWin(GameId.ULTIMATE_TTT, 150, "Player O Wins!")
                }
                full -> store.recordDraw(GameId.ULTIMATE_TTT, "Perfect Draw! Well played.")
            }
        }
    }

    LaunchedEffect(board, p1Turn, vsBot) {
        if (vsBot && !p1Turn && w == 0 && !full) {
            delay(260L)
            val m = TicTacToeBot.bestMove(board)
            if (m >= 0) {
                board = board.toMutableList().apply { this[m] = 2 }
                p1Turn = true
                store.playClack()
            }
        }
    }

    fun resetTtt(botMode: Boolean = vsBot) {
        vsBot = botMode
        board = List(9) { 0 }
        p1Turn = true
        outcomeReported = false
        store.clearOutcome()
    }

    Column(
        modifier = Modifier.widthIn(max = 460.dp).fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { resetTtt(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("vs Unbeatable Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
            }
            Surface(onClick = { resetTtt(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
                w == 1 || (w == 2 && !vsBot) -> VaultPalette.Emerald.copy(alpha = 0.16f)
                w == 2 -> VaultPalette.Coral.copy(alpha = 0.16f)
                full -> VaultPalette.Sky.copy(alpha = 0.16f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    w == 1 -> if (vsBot) "🎉 You Win (X)!" else "🎉 Player 1 (X) Wins!"
                    w == 2 -> if (vsBot) "😔 Minimax Bot (O) Wins!" else "🎉 Player 2 (O) Wins!"
                    full -> "🤝 Perfect Draw! Nobody Wins"
                    else -> if (p1Turn) (if (vsBot) "Your Turn (X)" else "Player 1 Turn (X)") else (if (vsBot) "Minimax Bot Thinking…" else "Player 2 Turn (O)")
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                color = when {
                    w == 1 || (w == 2 && !vsBot) -> VaultPalette.Emerald
                    w == 2 -> VaultPalette.Coral
                    full -> VaultPalette.Sky
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 340.dp)
            Column(Modifier.size(side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..2) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..2) {
                            val idx = r * 3 + c
                            val v = board[idx]
                            val inWin = idx in winningLine
                            val winTint = if (w == 2 && vsBot) VaultPalette.Coral else VaultPalette.Emerald
                            Surface(
                                onClick = {
                                    if (v == 0 && w == 0 && (p1Turn || !vsBot)) {
                                        val next = board.toMutableList().apply { this[idx] = if (p1Turn) 1 else 2 }
                                        board = next
                                        p1Turn = !p1Turn
                                        store.playClack()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(18.dp),
                                color = if (inWin) winTint.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(if (inWin) 2.5.dp else 1.5.dp, if (inWin) winTint else MaterialTheme.colorScheme.outline)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (v != 0) Text(if (v == 1) "✕" else "◯", fontSize = 44.sp, fontWeight = FontWeight.Black, color = if (v == 1) VaultPalette.Sky else VaultPalette.Gold)
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(onClick = { resetTtt(vsBot) }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Rematch", fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #18 LUDO CLASSIC 4-PLAYER (REAL 15×15 CROSS BOARD + ANIMATED HOPS + 3D PIP DIE) ====================
private val LUDO_OUTER_LOOP: List<Pair<Int, Int>> = listOf(
    // Red start (bottom arm left col going up, starting at (13,6)) -> 52 clockwise cells
    13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6,
    8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0,
    7 to 0, 6 to 0,
    6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5,
    5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6,
    0 to 7, 0 to 8,
    1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8,
    6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14,
    7 to 14, 8 to 14,
    8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9,
    9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8,
    14 to 7, 14 to 6
)
private val LUDO_HOME_LANES: List<List<Pair<Int, Int>>> = listOf(
    listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7, 8 to 7), // 0: Red (Bottom)
    listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5, 7 to 6),     // 1: Green (Left)
    listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7),     // 2: Yellow (Top)
    listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9, 7 to 8)  // 3: Blue (Right)
)
private val LUDO_START_OFFSETS = listOf(0, 13, 26, 39)
private val LUDO_STAR_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)

private fun ludoTokenCoord4P(playerIdx: Int, tokenIdx: Int, progress: Int): Pair<Float, Float> {
    if (progress < 0) {
        val (baseRow, baseCol) = when (playerIdx) {
            0 -> 9f to 0f  // Red
            1 -> 0f to 0f  // Green
            2 -> 0f to 9f  // Yellow
            else -> 9f to 9f // Blue
        }
        val offsets = listOf(1.9f to 1.9f, 1.9f to 4.1f, 4.1f to 1.9f, 4.1f to 4.1f)
        val (dr, dc) = offsets[tokenIdx % 4]
        return (baseRow + dr) to (baseCol + dc)
    }
    if (progress <= 50) {
        val (r, c) = LUDO_OUTER_LOOP[(LUDO_START_OFFSETS[playerIdx] + progress) % 52]
        return (r + 0.5f) to (c + 0.5f)
    }
    val laneIdx = (progress - 51).coerceIn(0, 5)
    val (r, c) = LUDO_HOME_LANES[playerIdx][laneIdx]
    return (r + 0.5f) to (c + 0.5f)
}

@Composable
fun LudoRaceGame(state: TopGamesUiState, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.LUDO_RACE).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 18) }
    // Achievable progressive win goal: Lv.1-3 Quick 2-Pin Sprint, Lv.4-7 3-Pin Pro, Lv.8+ Full 4-Pin Championship!
    val targetPinsHome = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> 2
        com.topgames.core.DifficultyTier.MEDIUM -> 3
        com.topgames.core.DifficultyTier.HARD, com.topgames.core.DifficultyTier.MASTER -> 4
    }
    fun initialTokensForTier(): List<List<Int>> = when (levelProfile.tier) {
        // Start with 2 pins active on Easy so players can immediately race, capture, and win!
        com.topgames.core.DifficultyTier.EASY -> List(4) { listOf(0, 6, -1, -1) }
        else -> List(4) { listOf(0, -1, -1, -1) }
    }

    // 0 = vs 3 Bots (4P), 1 = 2P Pass & Play, 2 = 4P Pass & Play
    var mode by remember(state.gameSessionKey) { mutableStateOf(0) }
    val activePlayers = remember(mode) { if (mode == 1) listOf(0, 2) else listOf(0, 1, 2, 3) }
    val playerNames = remember { listOf("Red", "Green", "Yellow", "Blue") }
    val ludoColors = remember { listOf(Color(0xFFDC2626), Color(0xFF16A34A), Color(0xFFFACC15), Color(0xFF2563EB)) }

    var allTokens by remember(state.gameSessionKey) { mutableStateOf(initialTokensForTier()) }
    var turnIdx by remember(state.gameSessionKey) { mutableStateOf(0) } // index inside activePlayers
    val curPlayer = activePlayers[turnIdx % activePlayers.size]
    val isBotTurn = mode == 0 && curPlayer != 0

    var dieVal by remember(state.gameSessionKey) { mutableStateOf(6) }
    var rolling by remember(state.gameSessionKey) { mutableStateOf(false) }
    var animatingHop by remember(state.gameSessionKey) { mutableStateOf(false) }
    var movingPawn by remember(state.gameSessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hopFromCoord by remember(state.gameSessionKey) { mutableStateOf<Pair<Float, Float>?>(null) }
    var hopToCoord by remember(state.gameSessionKey) { mutableStateOf<Pair<Float, Float>?>(null) }
    val hopProgress = remember(state.gameSessionKey) { Animatable(1f) }
    var awaitingMove by remember(state.gameSessionKey) { mutableStateOf(false) }
    var finished by remember(state.gameSessionKey) { mutableStateOf(false) }
    var rollSeq by remember(state.gameSessionKey) { mutableStateOf(0) }
    var status by remember(state.gameSessionKey) {
        mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • First to get $targetPinsHome pins Home wins!")
    }

    fun legalMoves(tokens: List<Int>, roll: Int): List<Int> =
        tokens.indices.filter { idx ->
            val p = tokens[idx]
            when {
                p == 56 -> false
                p < 0 -> roll == 6
                else -> p + roll <= 56
            }
        }

    fun applyMoveAnimated(player: Int, tokenIdx: Int, roll: Int) {
        awaitingMove = false
        animatingHop = true
        movingPawn = player to tokenIdx
        scope.launch {
            val startP = allTokens[player][tokenIdx]
            val targetP = if (startP < 0) 0 else startP + roll
            if (startP < 0) {
                hopFromCoord = ludoTokenCoord4P(player, tokenIdx, startP)
                hopToCoord = ludoTokenCoord4P(player, tokenIdx, 0)
                hopProgress.snapTo(0f)
                hopProgress.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
                allTokens = allTokens.mapIndexed { pi, list ->
                    if (pi == player) list.toMutableList().apply { this[tokenIdx] = 0 } else list
                }
                store.playWoodPieceThud()
            } else {
                // Smooth single-pawn step-by-step parabolic hop glide (zero jitter on idle pawns!)
                for (step in (startP + 1)..targetP) {
                    hopFromCoord = ludoTokenCoord4P(player, tokenIdx, step - 1)
                    hopToCoord = ludoTokenCoord4P(player, tokenIdx, step)
                    hopProgress.snapTo(0f)
                    hopProgress.animateTo(1f, tween(115, easing = FastOutSlowInEasing))
                    allTokens = allTokens.mapIndexed { pi, list ->
                        if (pi == player) list.toMutableList().apply { this[tokenIdx] = step } else list
                    }
                    store.playWoodPieceThud()
                }
            }
            movingPawn = null
            hopFromCoord = null
            hopToCoord = null

            // Capture check against all other active players on non-star squares
            var capturedName: String? = null
            if (targetP in 0..50) {
                val myTrack = (LUDO_START_OFFSETS[player] + targetP) % 52
                if (myTrack !in LUDO_STAR_INDICES) {
                    val updated = allTokens.map { it.toMutableList() }
                    for (other in activePlayers) {
                        if (other == player) continue
                        for (oi in updated[other].indices) {
                            val op = updated[other][oi]
                            if (op in 0..50 && (LUDO_START_OFFSETS[other] + op) % 52 == myTrack) {
                                updated[other][oi] = -1
                                capturedName = playerNames[other]
                            }
                        }
                    }
                    if (capturedName != null) allTokens = updated
                }
            }

            animatingHop = false
            val homeNow = allTokens[player].count { it == 56 }
            if (homeNow >= targetPinsHome) {
                finished = true
                if (player == 0 || mode != 0) {
                    val label = if (mode == 0) "Ludo Lv.$currentLevel (${levelProfile.tier.label}) Won!" else "${playerNames[player]} Wins Ludo!"
                    status = label
                    val reward = (420 * levelProfile.rewardMultiplier).toInt()
                    store.recordWin(GameId.LUDO_RACE, reward, label)
                } else {
                    status = "${playerNames[player]} Bot reached Home first!"
                    store.recordLoss(GameId.LUDO_RACE, "${playerNames[player]} Bot Wins Ludo!")
                }
                return@launch
            }

            if (capturedName != null) store.playGood() else store.playClack()
            val bonus = roll == 6 || capturedName != null || targetP == 56
            if (!bonus) turnIdx = (turnIdx + 1) % activePlayers.size
            val nextPlayer = activePlayers[turnIdx % activePlayers.size]
            val who = if (mode == 0 && nextPlayer == 0) "Your" else "${playerNames[nextPlayer]}'s"
            status = when {
                capturedName != null -> "Sent $capturedName pin back to yard! Bonus roll — $who turn!"
                targetP == 56 -> "Pin reached Home ($homeNow/$targetPinsHome)! Bonus roll — $who turn!"
                roll == 6 -> "Rolled a 6! Bonus roll — $who turn!"
                else -> "$who turn — tap the top die!"
            }
        }
    }

    fun onLudoRollSettled(rolled: Int) {
        if (!rolling || finished) return
        rolling = false
        val curTokens = allTokens[curPlayer]
        val moves = legalMoves(curTokens, rolled)
        if (moves.isEmpty()) {
            status = "${playerNames[curPlayer]} rolled $rolled — no move. Passing turn!"
            turnIdx = (turnIdx + 1) % activePlayers.size
            return
        }
        scope.launch {
            if (isBotTurn) {
                val pick = moves.maxByOrNull { idx ->
                    val p = curTokens[idx]
                    val np = if (p < 0) 0 else p + rolled
                    var score = np
                    if (np == 56) score += 220
                    if (p < 0 && rolled == 6) score += 95
                    if (np in 0..50) {
                        val tr = (LUDO_START_OFFSETS[curPlayer] + np) % 52
                        if (tr in LUDO_STAR_INDICES) score += 35
                        else if (activePlayers.any { op -> op != curPlayer && allTokens[op].any { it in 0..50 && (LUDO_START_OFFSETS[op] + it) % 52 == tr } }) {
                            score += (115 + (levelProfile.aiStrength * 120).toInt())
                        }
                    }
                    score
                } ?: moves.first()
                delay(140L)
                applyMoveAnimated(curPlayer, pick, rolled)
            } else if (moves.size == 1) {
                delay(120L)
                applyMoveAnimated(curPlayer, moves.first(), rolled)
            } else {
                awaitingMove = true
                status = "${playerNames[curPlayer]} rolled $rolled! Tap any glowing pin to hop."
            }
        }
    }

    fun triggerRoll(isHumanTap: Boolean) {
        if (finished || rolling || awaitingMove || animatingHop) return
        if (isHumanTap && isBotTurn) return
        rolling = true
        val rolled = Random.Default.nextInt(1, 7)
        dieVal = rolled
        rollSeq++
        store.playDiceRattle()
    }

    LaunchedEffect(turnIdx, mode, rolling, awaitingMove, animatingHop, finished) {
        if (isBotTurn && !rolling && !awaitingMove && !animatingHop && !finished) {
            delay(320L)
            triggerRoll(isHumanTap = false)
        }
    }

    fun resetLudo(newMode: Int = mode) {
        mode = newMode
        allTokens = initialTokensForTier()
        turnIdx = 0
        dieVal = 6
        rolling = false
        animatingHop = false
        awaitingMove = false
        finished = false
        status = when (newMode) {
            0 -> "Lv.$currentLevel (${levelProfile.tier.label}) • First to $targetPinsHome pins Home wins!"
            1 -> "2-Player Classic Ludo (Red vs Yellow) • Goal: $targetPinsHome pins Home!"
            else -> "4-Player Pass & Play • Goal: $targetPinsHome pins Home!"
        }
        store.clearOutcome()
    }

    val activeLegalMoves = remember(awaitingMove, curPlayer, allTokens, dieVal) {
        if (!awaitingMove) emptySet() else legalMoves(allTokens[curPlayer], dieVal).toSet()
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("vs 3 AI (4P)", "2P Pass", "4P Pass").forEachIndexed { idx, lbl ->
                val sel = mode == idx
                Surface(
                    onClick = { resetLudo(idx) },
                    shape = CircleShape,
                    color = if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f).height(31.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (sel) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        // Compact Centered Turn Banner (3D Die sits right in the center of the Ludo board for effortless 1-thumb tapping!)
        val turnReadyToRoll = !finished && !awaitingMove && !animatingHop && !isBotTurn && !rolling
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = Color(0xFF111822).copy(alpha = 0.92f),
            border = BorderStroke(1.3.dp, ludoColors[curPlayer].copy(alpha = 0.70f)),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(ludoColors[curPlayer])
                        .border(1.2.dp, Color.White, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isBotTurn) "${playerNames[curPlayer].uppercase()} AI TURN" else "${playerNames[curPlayer].uppercase()} TURN",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    color = ludoColors[curPlayer],
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "  •  " + when {
                        awaitingMove -> "Tap a glowing pawn (+$dieVal)"
                        rolling -> "Rolling…"
                        isBotTurn -> "AI rolling…"
                        else -> "Tap die below to roll"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        VaultStatBar(
            activePlayers.map { pi ->
                playerNames[pi] to "${allTokens[pi].count { it == 56 }}/$targetPinsHome"
            }
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val side = minOf(maxWidth, maxHeight, 386.dp)
            val tokensState by rememberUpdatedState(allTokens)
            val legalState by rememberUpdatedState(activeLegalMoves)
            val playerState by rememberUpdatedState(curPlayer)
            val awaitState by rememberUpdatedState(awaitingMove)
            val dieState by rememberUpdatedState(dieVal)

            // Warm Walnut Parlor Frame + Brushed Gold Inner Trim (moved cleanly UP so Bottom-Center Dice Pod has generous room!)
            Surface(
                modifier = Modifier.padding(top = 4.dp).size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF3E2311),
                shadowElevation = 10.dp,
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .border(2.dp, ludoColors[curPlayer].copy(alpha = 0.85f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (!awaitState) return@detectTapGestures
                                    val cell = size.width / 15f
                                    val tokens = tokensState[playerState]
                                    var bestIdx = -1
                                    var bestDist = Float.MAX_VALUE
                                    legalState.forEach { idx ->
                                        val (tr, tc) = ludoTokenCoord4P(playerState, idx, tokens[idx])
                                        val dx = offset.x - tc * cell
                                        val dy = offset.y - tr * cell
                                        val d = dx * dx + dy * dy
                                        if (d < bestDist) { bestDist = d; bestIdx = idx }
                                    }
                                    if (bestIdx >= 0 && bestDist <= (cell * 2.4f) * (cell * 2.4f)) {
                                        applyMoveAnimated(playerState, bestIdx, dieState)
                                    }
                                }
                            }
                    ) {
                        val cell = size.width / 15f
                        val gridBorder = Color(0xFFCBBBA0)
                        val ludoRed = ludoColors[0]; val ludoGreen = ludoColors[1]
                        val ludoYellow = ludoColors[2]; val ludoBlue = ludoColors[3]

                        // Warm Parchment Board Surface
                        drawRect(Color(0xFFFAF6EE))

                        fun drawYard(startRow: Int, startCol: Int, yardColor: Color, isTurnYard: Boolean) {
                            val ox = startCol * cell; val oy = startRow * cell
                            drawRect(yardColor, Offset(ox, oy), Size(6f * cell, 6f * cell))
                            drawRect(
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent, Color.Black.copy(alpha = 0.16f))),
                                Offset(ox, oy),
                                Size(6f * cell, 6f * cell)
                            )
                            if (isTurnYard) {
                                drawRoundRect(
                                    VaultPalette.Gold,
                                    Offset(ox + 0.22f * cell, oy + 0.22f * cell),
                                    Size(5.56f * cell, 5.56f * cell),
                                    CornerRadius(cell * 0.45f, cell * 0.45f),
                                    style = Stroke(3.6f)
                                )
                            }
                            drawRoundRect(
                                Color(0xFFFFFDF8),
                                Offset(ox + 0.85f * cell, oy + 0.85f * cell),
                                Size(4.3f * cell, 4.3f * cell),
                                CornerRadius(cell * 0.45f, cell * 0.45f)
                            )
                            drawRoundRect(
                                Color(0xFFD9CBB3),
                                Offset(ox + 0.85f * cell, oy + 0.85f * cell),
                                Size(4.3f * cell, 4.3f * cell),
                                CornerRadius(cell * 0.45f, cell * 0.45f),
                                style = Stroke(1.4f)
                            )
                            listOf(1.9f to 1.9f, 1.9f to 4.1f, 4.1f to 1.9f, 4.1f to 4.1f).forEach { (dr, dc) ->
                                val sc = Offset((startCol + dc) * cell, (startRow + dr) * cell)
                                drawCircle(Color.Black.copy(alpha = 0.12f), radius = cell * 0.68f, center = Offset(sc.x + 1.5f, sc.y + 2f))
                                drawCircle(yardColor.copy(alpha = 0.22f), radius = cell * 0.64f, center = sc)
                                drawCircle(yardColor.copy(alpha = 0.85f), radius = cell * 0.64f, center = sc, style = Stroke(1.8f))
                            }
                        }
                        drawYard(0, 0, ludoGreen, curPlayer == 1)
                        drawYard(0, 9, ludoYellow, curPlayer == 2)
                        drawYard(9, 0, ludoRed, curPlayer == 0)
                        drawYard(9, 9, ludoBlue, curPlayer == 3)

                        for (c in 1..5) drawRect(ludoGreen, Offset(c * cell, 7 * cell), Size(cell, cell))
                        drawRect(ludoGreen, Offset(1 * cell, 6 * cell), Size(cell, cell))
                        for (r in 1..5) drawRect(ludoYellow, Offset(7 * cell, r * cell), Size(cell, cell))
                        drawRect(ludoYellow, Offset(8 * cell, 1 * cell), Size(cell, cell))
                        for (c in 9..13) drawRect(ludoBlue, Offset(c * cell, 7 * cell), Size(cell, cell))
                        drawRect(ludoBlue, Offset(13 * cell, 8 * cell), Size(cell, cell))
                        for (r in 9..13) drawRect(ludoRed, Offset(7 * cell, r * cell), Size(cell, cell))
                        drawRect(ludoRed, Offset(6 * cell, 13 * cell), Size(cell, cell))

                        for (r in 0..14) for (c in 0..14) {
                            val inCross = (r in 6..8 || c in 6..8) && !(r in 6..8 && c in 6..8)
                            if (inCross) {
                                drawRect(gridBorder, Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(width = 1.1f))
                            }
                        }

                        // Directional Colored Home-Lane Entry Arrows (Ludo King signature detail!)
                        fun drawEntryArrow(r: Int, c: Int, dirX: Float, dirY: Float, col: Color) {
                            val cx = (c + 0.5f) * cell; val cy = (r + 0.5f) * cell
                            val s = cell * 0.28f
                            val px = -dirY; val py = dirX
                            val arrow = Path().apply {
                                moveTo(cx + dirX * s, cy + dirY * s)
                                lineTo(cx - dirX * s * 0.65f + px * s * 0.72f, cy - dirY * s * 0.65f + py * s * 0.72f)
                                lineTo(cx - dirX * s * 0.65f - px * s * 0.72f, cy - dirY * s * 0.65f - py * s * 0.72f)
                                close()
                            }
                            drawPath(arrow, col)
                        }
                        drawEntryArrow(14, 7, 0f, -1f, ludoRed)
                        drawEntryArrow(7, 0, 1f, 0f, ludoGreen)
                        drawEntryArrow(0, 7, 0f, 1f, ludoYellow)
                        drawEntryArrow(7, 14, -1f, 0f, ludoBlue)

                        fun drawStar(r: Int, c: Int) {
                            val cx = (c + 0.5f) * cell; val cy = (r + 0.5f) * cell
                            val path = Path()
                            for (i in 0 until 10) {
                                val angle = (-90.0 + i * 36.0) * PI / 180.0
                                val rad = if (i % 2 == 0) cell * 0.36f else cell * 0.16f
                                val px = cx + (rad * cos(angle)).toFloat()
                                val py = cy + (rad * sin(angle)).toFloat()
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            path.close()
                            drawPath(path, VaultPalette.Gold.copy(alpha = 0.88f))
                            drawPath(path, Color(0xFF92400E), style = Stroke(width = 1.2f))
                        }
                        drawStar(2, 6); drawStar(6, 12); drawStar(12, 8); drawStar(8, 2)

                        // Royal 4-Triangle Center Home Hub + Brushed-Gold Medallion
                        val cx = 7.5f * cell; val cy = 7.5f * cell
                        val leftX = 6f * cell; val rightX = 9f * cell; val topY = 6f * cell; val botY = 9f * cell
                        drawPath(Path().apply { moveTo(leftX, topY); lineTo(cx, cy); lineTo(leftX, botY); close() }, ludoGreen)
                        drawPath(Path().apply { moveTo(leftX, topY); lineTo(rightX, topY); lineTo(cx, cy); close() }, ludoYellow)
                        drawPath(Path().apply { moveTo(rightX, topY); lineTo(rightX, botY); lineTo(cx, cy); close() }, ludoBlue)
                        drawPath(Path().apply { moveTo(leftX, botY); lineTo(cx, cy); lineTo(rightX, botY); close() }, ludoRed)
                        drawRect(VaultPalette.Gold, Offset(leftX, topY), Size(3f * cell, 3f * cell), style = Stroke(width = 2.6f))
                        drawCircle(Color(0xFF141B29), radius = cell * 0.62f, center = Offset(cx, cy))
                        drawCircle(VaultPalette.Gold, radius = cell * 0.58f, center = Offset(cx, cy), style = Stroke(2.2f))
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.90f), radius = cell * 0.24f, center = Offset(cx, cy))

                        // Depth-sorted 3D Sculpted Teardrop Pawns + smooth single-pawn parabolic hop arc!
                        val activeHop = hopProgress.value
                        val drawQueue = mutableListOf<Triple<Float, Int, Int>>()
                        activePlayers.forEach { pIdx ->
                            allTokens[pIdx].forEachIndexed { idx, prog ->
                                if (prog == 56) return@forEachIndexed
                                val isMovingThis = movingPawn == (pIdx to idx) && hopFromCoord != null && hopToCoord != null
                                val tr = if (isMovingThis) {
                                    hopFromCoord!!.first + (hopToCoord!!.first - hopFromCoord!!.first) * activeHop
                                } else ludoTokenCoord4P(pIdx, idx, prog).first
                                drawQueue += Triple(tr, pIdx, idx)
                            }
                        }
                        drawQueue.sortBy { it.first }
                        drawQueue.forEach { (_, pIdx, idx) ->
                            val prog = allTokens[pIdx][idx]
                            val isMovingThis = movingPawn == (pIdx to idx) && hopFromCoord != null && hopToCoord != null
                            val (tr, tc) = if (isMovingThis) {
                                val f = hopFromCoord!!; val t = hopToCoord!!
                                (f.first + (t.first - f.first) * activeHop) to (f.second + (t.second - f.second) * activeHop)
                            } else ludoTokenCoord4P(pIdx, idx, prog)
                            val jitter = if (prog >= 0 && !isMovingThis) Offset((pIdx - 1.5f) * cell * 0.06f, (idx - 1.5f) * cell * 0.04f) else Offset.Zero
                            val hopLift = if (isMovingThis) sin(activeHop * PI.toFloat()) * cell * 0.50f else 0f
                            val clampedX = (tc * cell + jitter.x).coerceIn(cell * 0.44f, size.width - cell * 0.44f)
                            val clampedY = (tr * cell + jitter.y).coerceIn(cell * 0.54f, size.height - cell * 0.40f)
                            draw3DBoardPawn(
                                center = Offset(clampedX, clampedY),
                                radius = cell * 0.42f,
                                color = ludoColors[pIdx],
                                highlighted = awaitingMove && curPlayer == pIdx && idx in activeLegalMoves,
                                liftPx = hopLift
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM-CENTER 3D IVORY & GOLD DICE DOCK — Right below Red & Blue for effortless one-thumb tapping!
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 74.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0A3626),
                border = BorderStroke(
                    if (turnReadyToRoll) 2.4.dp else 1.6.dp,
                    if (turnReadyToRoll) VaultPalette.Gold else ludoColors[curPlayer].copy(alpha = 0.78f)
                ),
                shadowElevation = if (turnReadyToRoll) 12.dp else 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    if (turnReadyToRoll) Color(0xFF17724F) else Color(0xFF104B35),
                                    Color(0xFF07251A)
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PhysicsLockedPremiumDie3D(
                        targetValue = dieVal,
                        rollTriggerId = rollSeq,
                        enabled = turnReadyToRoll,
                        onRollRequest = { triggerRoll(isHumanTap = true) },
                        onRollAnimationComplete = { settled -> onLudoRollSettled(settled) },
                        onImpactSound = { store.playWoodPieceThud() },
                        dieSize = 60.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isBotTurn) "${playerNames[curPlayer]} AI" else "${playerNames[curPlayer]} ROLL",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (turnReadyToRoll) VaultPalette.Gold else ludoColors[curPlayer],
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (turnReadyToRoll) "Tap Die" else if (awaitingMove) "Pick Pawn" else "Wait…",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { resetLudo(mode) },
                modifier = Modifier.align(Alignment.CenterEnd).height(34.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text("Restart", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #19 SNAKES & LADDERS 4P (TOP GOLD DICE POD + ZERO-SNAP HOPPING + LADDER CLIMB) ====================
private fun snakeBoardCenter(tile: Int, cell: Float): Offset {
    val idx = (tile.coerceIn(1, 100) - 1)
    val rowFromBottom = idx / 10
    val colInRow = idx % 10
    val col = if (rowFromBottom % 2 == 0) colInRow else 9 - colInRow
    val rowFromTop = 9 - rowFromBottom
    return Offset((col + 0.5f) * cell, (rowFromTop + 0.5f) * cell)
}

@Composable
fun SnakesLaddersGame(state: TopGamesUiState, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.SNAKES_LADDERS).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 19) }

    val ladders = remember(currentLevel) {
        when (levelProfile.tier) {
            com.topgames.core.DifficultyTier.EASY -> mapOf(
                3 to 24, 9 to 31, 16 to 45, 22 to 42, 33 to 52, 50 to 71, 63 to 82, 74 to 94
            )
            com.topgames.core.DifficultyTier.MEDIUM -> mapOf(
                4 to 25, 13 to 46, 22 to 42, 33 to 49, 50 to 69, 62 to 81, 74 to 92
            )
            com.topgames.core.DifficultyTier.HARD, com.topgames.core.DifficultyTier.MASTER -> mapOf(
                5 to 26, 15 to 44, 28 to 51, 47 to 68, 61 to 80, 72 to 91
            )
        }
    }
    val snakes = remember(currentLevel) {
        when (levelProfile.tier) {
            com.topgames.core.DifficultyTier.EASY -> mapOf(
                38 to 19, 56 to 34, 67 to 48, 88 to 65, 96 to 79
            )
            com.topgames.core.DifficultyTier.MEDIUM -> mapOf(
                27 to 5, 40 to 3, 43 to 18, 54 to 31, 66 to 45, 89 to 53, 97 to 78
            )
            com.topgames.core.DifficultyTier.HARD, com.topgames.core.DifficultyTier.MASTER -> mapOf(
                24 to 6, 39 to 12, 46 to 19, 58 to 32, 69 to 41, 77 to 53, 86 to 55, 94 to 63, 98 to 74
            )
        }
    }
    val snakePalettes = remember {
        listOf(
            Color(0xFFDC2626) to Color(0xFFFACC15),
            Color(0xFFEA580C) to Color(0xFF2563EB),
            Color(0xFF9333EA) to Color(0xFFFB923C),
            Color(0xFF0EA5E9) to Color(0xFFFDE047),
            Color(0xFF16A34A) to Color(0xFFBEF264),
            Color(0xFFE11D48) to Color(0xFF38BDF8),
            Color(0xFFD97706) to Color(0xFF14B8A6)
        )
    }
    val tileColors = remember {
        listOf(Color(0xFFFEF3C7), Color(0xFF2563EB), Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF65A30D))
    }
    val pawnColors = remember { listOf(Color(0xFF1D4ED8), Color(0xFFDC2626), Color(0xFF16A34A), Color(0xFFEAB308)) }
    val pawnNames = remember { listOf("Blue", "Red", "Green", "Gold") }

    // 0 = vs AI (2P), 1 = 2P Pass, 2 = 4P Pass
    var mode by remember(state.gameSessionKey) { mutableStateOf(0) }
    val playerCount = if (mode == 2) 4 else 2
    var positions by remember(state.gameSessionKey) { mutableStateOf(listOf(1, 1, 1, 1)) }
    var turnIdx by remember(state.gameSessionKey) { mutableStateOf(0) }
    var dieVal by remember(state.gameSessionKey) { mutableStateOf(6) }
    var rolling by remember(state.gameSessionKey) { mutableStateOf(false) }
    var moving by remember(state.gameSessionKey) { mutableStateOf(false) }
    var done by remember(state.gameSessionKey) { mutableStateOf(false) }
    var rollSeq by remember(state.gameSessionKey) { mutableStateOf(0) }
    var glideOverlay by remember(state.gameSessionKey) { mutableStateOf<Pair<Int, Pair<Offset, Offset>>?>(null) }
    val glideAnim = remember(state.gameSessionKey) { Animatable(0f) }
    var log by remember(state.gameSessionKey) {
        mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • ${ladders.size} ladders, ${snakes.size} snakes — tap top die!")
    }

    val isBotTurn = mode == 0 && turnIdx == 1

    fun onSnakesRollSettled(rolled: Int) {
        if (!rolling || done) return
        rolling = false
        moving = true
        val pIdx = turnIdx
        scope.launch {
            val start = positions[pIdx]
            val target = (start + rolled).coerceAtMost(100)

            for (step in (start + 1)..target) {
                positions = positions.toMutableList().apply { this[pIdx] = step }
                store.playWoodPieceThud()
                delay(88L)
            }

            var finalPos = target
            var note = ""
            val ladderDest = ladders[target]
            val snakeDest = snakes[target]
            if (ladderDest != null) {
                note = " — Climbed ladder to #$ladderDest!"
                store.playLadderClimb()
                glideOverlay = pIdx to (snakeBoardCenter(target, 0.1f) to snakeBoardCenter(ladderDest, 0.1f))
                glideAnim.snapTo(0f)
                glideAnim.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                glideOverlay = null
                finalPos = ladderDest
                positions = positions.toMutableList().apply { this[pIdx] = finalPos }
            } else if (snakeDest != null) {
                note = " — Slid down snake to #$snakeDest!"
                store.playSnakeSlide()
                glideOverlay = pIdx to (snakeBoardCenter(target, 0.1f) to snakeBoardCenter(snakeDest, 0.1f))
                glideAnim.snapTo(0f)
                glideAnim.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
                glideOverlay = null
                finalPos = snakeDest
                positions = positions.toMutableList().apply { this[pIdx] = finalPos }
            }

            moving = false
            if (finalPos == 100) {
                done = true
                if (pIdx == 0 || mode != 0) {
                    val label = if (mode == 0) "Snakes & Ladders Lv.$currentLevel Champion!" else "${pawnNames[pIdx]} Reached 100!"
                    log = label
                    val reward = (340 * levelProfile.rewardMultiplier).toInt()
                    store.recordWin(GameId.SNAKES_LADDERS, reward, label)
                } else {
                    log = "AI Opponent reached 100 first!"
                    store.recordLoss(GameId.SNAKES_LADDERS, "AI Opponent Reached 100!")
                }
                return@launch
            }
            if (note.isEmpty()) store.playClack()
            val actor = if (mode == 0 && pIdx == 0) "You" else if (mode == 0) "AI" else pawnNames[pIdx]
            log = "$actor rolled $rolled → #$finalPos$note"
            if (rolled != 6) turnIdx = (turnIdx + 1) % playerCount else log += " (Bonus roll!)"
        }
    }

    fun triggerRoll(isHumanTap: Boolean) {
        if (done || rolling || moving) return
        if (isHumanTap && isBotTurn) return
        rolling = true
        val rolled = Random.Default.nextInt(1, 7)
        dieVal = rolled
        rollSeq++
        store.playDiceRattle()
    }

    LaunchedEffect(turnIdx, mode, rolling, moving, done) {
        if (isBotTurn && !rolling && !moving && !done) {
            delay(360L)
            triggerRoll(isHumanTap = false)
        }
    }

    fun resetSnakes(newMode: Int = mode) {
        mode = newMode
        positions = listOf(1, 1, 1, 1)
        turnIdx = 0
        dieVal = 6
        rolling = false
        moving = false
        done = false
        glideOverlay = null
        log = "Lv.$currentLevel (${levelProfile.tier.label}) • Tap top die to race to 100!"
        store.clearOutcome()
    }

    val activeCol = pawnColors[turnIdx % pawnColors.size]

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("vs AI", "2P Pass", "4P Pass").forEachIndexed { idx, lbl ->
                val sel = mode == idx
                Surface(
                    onClick = { resetSnakes(idx) },
                    shape = CircleShape,
                    color = if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f).height(31.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (sel) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        val snakesReadyToRoll = !done && !moving && !rolling && !isBotTurn
        // Compact Centered Turn Banner (3D Die sits right at Bottom Center for effortless 1-thumb tapping!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = Color(0xFF111822).copy(alpha = 0.92f),
            border = BorderStroke(1.3.dp, activeCol.copy(alpha = 0.72f)),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(activeCol)
                        .border(1.2.dp, Color.White, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (done) "MATCH COMPLETE" else if (isBotTurn) "RED AI TURN" else "${pawnNames[turnIdx % pawnNames.size].uppercase()} TURN",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    color = activeCol,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "  •  " + when {
                        done -> "Tap Reset"
                        rolling -> "Rolling…"
                        moving -> "Hopping…"
                        isBotTurn -> "AI rolling…"
                        else -> "Tap die below to roll"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        VaultStatBar(
            (0 until playerCount).map { i ->
                (if (mode == 0 && i == 0) "You" else if (mode == 0) "AI" else pawnNames[i]) to "#${positions[i]}"
            }
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val side = minOf(maxWidth, maxHeight, 386.dp)
            Surface(
                modifier = Modifier.padding(top = 4.dp).size(side),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF5C2E1E),
                shadowElevation = 12.dp,
                border = BorderStroke(3.dp, VaultPalette.Gold.copy(alpha = 0.72f))
            ) {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
                        for (r in 9 downTo 0) {
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                for (col in 0..9) {
                                    val c = if (r % 2 == 0) col else 9 - col
                                    val num = r * 10 + c + 1
                                    val isFinish = num == 100
                                    val bg = if (isFinish) Color(0xFFF5B041) else tileColors[(r * 3 + col) % tileColors.size]
                                    val darkTile = !isFinish && (bg == Color(0xFF2563EB) || bg == Color(0xFFEF4444))
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(bg)
                                            .border(0.6.dp, if (isFinish) Color(0xFFFFFBEB) else Color.White.copy(alpha = 0.55f))
                                            .padding(2.dp),
                                        contentAlignment = Alignment.TopEnd
                                    ) {
                                        Text(
                                            if (isFinish) "★100" else "$num",
                                            fontSize = if (isFinish) 7.5.sp else 8.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (darkTile) Color.White.copy(alpha = 0.92f) else Color(0xFF1E293B)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Canvas(Modifier.fillMaxSize()) {
                        val cell = size.width / 10f

                        // 1. 3D Wooden Ladders with Cast Board Shadows & Warm Wood Grain Highlights
                        ladders.forEach { (fromTile, toTile) ->
                            val a = snakeBoardCenter(fromTile, cell); val b = snakeBoardCenter(toTile, cell)
                            val dx = b.x - a.x; val dy = b.y - a.y
                            val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                            val nx = -dy / dist * (cell * 0.24f); val ny = dx / dist * (cell * 0.24f)
                            val sh = Offset(3.5f, 4.5f)
                            val railOuter = Color(0xFF3E1805); val railInner = Color(0xFFD97706); val railSpec = Color(0xFFFDE68A).copy(alpha = 0.55f)
                            val steps = (dist / (cell * 0.52f)).toInt().coerceIn(3, 9)
                            drawLine(Color.Black.copy(alpha = 0.28f), Offset(a.x - nx, a.y - ny) + sh, Offset(b.x - nx, b.y - ny) + sh, strokeWidth = 7.5f, cap = StrokeCap.Round)
                            drawLine(Color.Black.copy(alpha = 0.28f), Offset(a.x + nx, a.y + ny) + sh, Offset(b.x + nx, b.y + ny) + sh, strokeWidth = 7.5f, cap = StrokeCap.Round)
                            for (i in 1 until steps) {
                                val t = i.toFloat() / steps
                                val rx = a.x + dx * t; val ry = a.y + dy * t
                                drawLine(Color.Black.copy(alpha = 0.24f), Offset(rx - nx, ry - ny) + sh, Offset(rx + nx, ry + ny) + sh, strokeWidth = 6f, cap = StrokeCap.Round)
                                drawLine(railOuter, Offset(rx - nx, ry - ny), Offset(rx + nx, ry + ny), strokeWidth = 6f, cap = StrokeCap.Round)
                                drawLine(railInner, Offset(rx - nx, ry - ny), Offset(rx + nx, ry + ny), strokeWidth = 3f, cap = StrokeCap.Round)
                            }
                            drawLine(railOuter, Offset(a.x - nx, a.y - ny), Offset(b.x - nx, b.y - ny), strokeWidth = 7f, cap = StrokeCap.Round)
                            drawLine(railInner, Offset(a.x - nx, a.y - ny), Offset(b.x - nx, b.y - ny), strokeWidth = 3.5f, cap = StrokeCap.Round)
                            drawLine(railSpec, Offset(a.x - nx, a.y - ny), Offset(b.x - nx, b.y - ny), strokeWidth = 1.2f, cap = StrokeCap.Round)
                            drawLine(railOuter, Offset(a.x + nx, a.y + ny), Offset(b.x + nx, b.y + ny), strokeWidth = 7f, cap = StrokeCap.Round)
                            drawLine(railInner, Offset(a.x + nx, a.y + ny), Offset(b.x + nx, b.y + ny), strokeWidth = 3.5f, cap = StrokeCap.Round)
                            drawLine(railSpec, Offset(a.x + nx, a.y + ny), Offset(b.x + nx, b.y + ny), strokeWidth = 1.2f, cap = StrokeCap.Round)
                        }

                        // 2. 3D Glossy S-Curved Striped Snakes with Cast Drop Shadows & Specular Ridge
                        snakes.entries.forEachIndexed { idx, (headTile, tailTile) ->
                            val head = snakeBoardCenter(headTile, cell); val tail = snakeBoardCenter(tailTile, cell)
                            val (primary, stripe) = snakePalettes[idx % snakePalettes.size]
                            val dx = tail.x - head.x; val dy = tail.y - head.y
                            val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                            val perpX = -dy / dist; val perpY = dx / dist
                            val wave = cell * 0.85f * (if (idx % 2 == 0) 1f else -1f)
                            val ctrl1 = Offset(head.x + dx * 0.30f + perpX * wave, head.y + dy * 0.30f + perpY * wave)
                            val ctrl2 = Offset(head.x + dx * 0.70f - perpX * wave, head.y + dy * 0.70f - perpY * wave)
                            val shadowPath = Path().apply {
                                moveTo(head.x + 3.5f, head.y + 4.5f)
                                cubicTo(ctrl1.x + 3.5f, ctrl1.y + 4.5f, ctrl2.x + 3.5f, ctrl2.y + 4.5f, tail.x + 3.5f, tail.y + 4.5f)
                            }
                            val bodyPath = Path().apply { moveTo(head.x, head.y); cubicTo(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, tail.x, tail.y) }
                            drawPath(shadowPath, Color.Black.copy(alpha = 0.32f), style = Stroke(width = cell * 0.40f, cap = StrokeCap.Round))
                            drawPath(bodyPath, Color(0xFF0F172A), style = Stroke(width = cell * 0.38f, cap = StrokeCap.Round))
                            drawPath(bodyPath, primary, style = Stroke(width = cell * 0.28f, cap = StrokeCap.Round))
                            drawPath(bodyPath, Color.White.copy(alpha = 0.24f), style = Stroke(width = cell * 0.08f, cap = StrokeCap.Round))
                            for (s in 1 until 9) {
                                val t = s.toFloat() / 9f; val u = 1f - t
                                val sx = u * u * u * head.x + 3 * u * u * t * ctrl1.x + 3 * u * t * t * ctrl2.x + t * t * t * tail.x
                                val sy = u * u * u * head.y + 3 * u * u * t * ctrl1.y + 3 * u * t * t * ctrl2.y + t * t * t * tail.y
                                drawCircle(stripe, radius = cell * 0.11f, center = Offset(sx, sy))
                            }
                            drawLine(Color(0xFFEF4444), head, Offset(head.x - dx / dist * cell * 0.36f, head.y - dy / dist * cell * 0.36f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                            drawCircle(Color.Black.copy(alpha = 0.35f), radius = cell * 0.26f, center = head + Offset(2.5f, 3.5f))
                            drawCircle(Color(0xFF0F172A), radius = cell * 0.25f, center = head)
                            drawCircle(primary, radius = cell * 0.20f, center = head)
                            drawCircle(Color.White, radius = cell * 0.075f, center = Offset(head.x - cell * 0.08f, head.y - cell * 0.05f))
                            drawCircle(Color.White, radius = cell * 0.075f, center = Offset(head.x + cell * 0.08f, head.y - cell * 0.05f))
                            drawCircle(Color.Black, radius = cell * 0.038f, center = Offset(head.x - cell * 0.08f, head.y - cell * 0.05f))
                            drawCircle(Color.Black, radius = cell * 0.038f, center = Offset(head.x + cell * 0.08f, head.y - cell * 0.05f))
                        }

                        // 3. Animated 3D Pawns
                        val offsets = listOf(Offset(-0.16f, -0.14f), Offset(0.16f, -0.14f), Offset(-0.16f, 0.14f), Offset(0.16f, 0.14f))
                        for (i in 0 until playerCount) {
                            val gl = glideOverlay
                            val pt = if (gl != null && gl.first == i) {
                                val (aN, bN) = gl.second
                                val t = glideAnim.value
                                Offset((aN.x + (bN.x - aN.x) * t) * size.width, (aN.y + (bN.y - aN.y) * t) * size.height)
                            } else {
                                val base = snakeBoardCenter(positions[i], cell)
                                val shared = (0 until playerCount).count { positions[it] == positions[i] } > 1
                                if (shared) base + Offset(offsets[i].x * cell, offsets[i].y * cell) else base
                            }
                            draw3DBoardPawn(
                                center = Offset(pt.x.coerceIn(cell * 0.35f, size.width - cell * 0.35f), pt.y.coerceIn(cell * 0.42f, size.height - cell * 0.32f)),
                                radius = cell * 0.30f,
                                color = pawnColors[i],
                                highlighted = !done && turnIdx % playerCount == i,
                                liftPx = if (moving && turnIdx % playerCount == i) cell * 0.20f else 0f
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM-CENTER 3D IVORY & GOLD DICE DOCK — Right below the board for effortless 1-thumb tapping!
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 74.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0A3626),
                border = BorderStroke(
                    if (snakesReadyToRoll) 2.4.dp else 1.6.dp,
                    if (snakesReadyToRoll) VaultPalette.Gold else activeCol.copy(alpha = 0.78f)
                ),
                shadowElevation = if (snakesReadyToRoll) 12.dp else 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    if (snakesReadyToRoll) Color(0xFF17724F) else Color(0xFF104B35),
                                    Color(0xFF07251A)
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PhysicsLockedPremiumDie3D(
                        targetValue = dieVal,
                        rollTriggerId = rollSeq,
                        enabled = snakesReadyToRoll,
                        onRollRequest = { triggerRoll(isHumanTap = true) },
                        onRollAnimationComplete = { settled -> onSnakesRollSettled(settled) },
                        onImpactSound = { store.playWoodPieceThud() },
                        dieSize = 60.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isBotTurn) "AI TURN" else "${pawnNames[turnIdx % pawnNames.size].uppercase()} ROLL",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (snakesReadyToRoll) VaultPalette.Gold else activeCol,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (snakesReadyToRoll) "Tap Die" else if (moving) "Climbing…" else "Wait…",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { resetSnakes(mode) },
                modifier = Modifier.align(Alignment.CenterEnd).height(34.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Text("Reset", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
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

// ==================== #21 BACKGAMMON CLASSIC — WALNUT CASE, TRIANGULAR POINTS & MOTHER-OF-PEARL CHECKERS ====================
@Composable
fun BackgammonClassicGame(state: TopGamesUiState, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    var pCheckers by remember { mutableStateOf(listOf(0, 3, 0, 2, 0, 3, 0, 2, 0, 0, 0, 0)) }
    var bCheckers by remember { mutableStateOf(listOf(0, 0, 0, 0, 2, 0, 3, 0, 2, 0, 3, 0)) }
    var pHome by remember { mutableStateOf(0) }
    var bHome by remember { mutableStateOf(0) }
    var dice by remember { mutableStateOf(listOf(3, 5)) }
    var displayDice by remember { mutableStateOf(3 to 5) }
    var doublingCube by remember { mutableStateOf(2) }
    var rolling by remember { mutableStateOf(false) }
    var rollSeq by remember { mutableStateOf(0) }
    var log by remember { mutableStateOf("Tap any Ivory stack to advance using your dice.") }

    fun rollTwinDice(): List<Int> {
        rollSeq++
        val a = Random.Default.nextInt(1, 7)
        val b = Random.Default.nextInt(1, 7)
        displayDice = a to b
        return if (a == b) listOf(a, a, a, a) else listOf(a, b)
    }

    fun aiTurn() {
        rolling = true
        store.playDiceRattle()
        scope.launch {
            delay(360L)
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
            rolling = false
            if (nh >= 10) {
                log = "AI Opponent bore off all 10 checkers first!"
                store.recordLoss(GameId.BACKGAMMON_CLASSIC, "AI Opponent Wins Backgammon!")
            } else {
                dice = rollTwinDice()
                log = "AI moved. Your roll: ${displayDice.first} & ${displayDice.second}"
            }
        }
    }

    @Composable
    fun BackgammonPoint(pt: Int, isTop: Boolean, mine: Int, opp: Int, modifier: Modifier, onClick: () -> Unit) {
        val canTap = mine > 0 && !rolling && dice.isNotEmpty()
        val triColor = if (pt % 2 == 0) Color(0xFF7B241C) else Color(0xFFF3E5C8)
        Box(
            modifier = modifier
                .fillMaxHeight()
                .clickable(enabled = canTap) { onClick() }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                // Sharp inlaid triangular Backgammon point
                val tri = Path().apply {
                    if (isTop) {
                        moveTo(2f, 0f); lineTo(w - 2f, 0f); lineTo(w * 0.5f, h * 0.88f); close()
                    } else {
                        moveTo(2f, h); lineTo(w - 2f, h); lineTo(w * 0.5f, h * 0.12f); close()
                    }
                }
                drawPath(tri, triColor)
                drawPath(tri, VaultPalette.Gold.copy(alpha = 0.25f), style = Stroke(1f))

                // Draw stacked 3-layer Mother-of-Pearl (Player) & Burgundy (AI) checkers
                val r = (w * 0.36f).coerceAtMost(15f)
                val stepY = r * 1.45f
                for (k in 0 until mine.coerceAtMost(5)) {
                    val cy = if (isTop) (r + 4f + k * stepY) else (h - r - 4f - k * stepY)
                    val cx = w * 0.5f
                    drawCircle(Color.Black.copy(alpha = 0.42f), r * 1.04f, Offset(cx + 1.5f, cy + 2.5f))
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4ECDB), Color(0xFFBFA985)), Offset(cx - r * 0.3f, cy - r * 0.3f), r * 1.35f),
                        r,
                        Offset(cx, cy)
                    )
                    drawCircle(if (canTap) VaultPalette.Gold else Color(0xFF94A3B8), r, Offset(cx, cy), style = Stroke(if (canTap) 2f else 1.1f))
                    drawCircle(Color.White.copy(alpha = 0.65f), r * 0.24f, Offset(cx - r * 0.28f, cy - r * 0.28f))
                }
                for (k in 0 until opp.coerceAtMost(5)) {
                    val cy = if (isTop) (h - r - 4f - k * stepY) else (r + 4f + k * stepY)
                    val cx = w * 0.5f
                    drawCircle(Color.Black.copy(alpha = 0.42f), r * 1.04f, Offset(cx + 1.5f, cy + 2.5f))
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFF87171), Color(0xFF991B1B), Color(0xFF450A0A)), Offset(cx - r * 0.3f, cy - r * 0.3f), r * 1.35f),
                        r,
                        Offset(cx, cy)
                    )
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.45f), r, Offset(cx, cy), style = Stroke(1.1f))
                    drawCircle(Color.White.copy(alpha = 0.40f), r * 0.24f, Offset(cx - r * 0.28f, cy - r * 0.28f))
                }
            }
            if (mine > 5 || opp > 5) {
                Surface(shape = CircleShape, color = Color(0xCC0B0E14), modifier = Modifier.align(Alignment.Center)) {
                    Text("×${maxOf(mine, opp)}", fontSize = 9.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Home" to "$pHome / 10", "AI Home" to "$bHome / 10", "Cube" to "×$doublingCube"))
        Text(log, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)

        // Top Recessed Emerald Felt & Gold Twin-Dice Pod (zero-snap landing before checker moves!)
        TopDiceTrayBar(
            playerLabel = if (dice.isEmpty()) "AI OPPONENT TURN" else "YOUR ROLL • CUBE ×$doublingCube",
            subtitle = if (rolling) "Tumbling twin dice…" else if (dice.isEmpty()) "AI moving…" else "${dice.size} moves left: ${dice.joinToString(" & ")}",
            dieValue = displayDice.first,
            secondDieValue = displayDice.second,
            rollTriggerId = rollSeq,
            enabled = !rolling && dice.isEmpty(),
            accentColor = VaultPalette.Gold,
            onRollClick = { dice = rollTwinDice(); store.playDiceRattle() },
            onImpactSound = { store.playWoodPieceThud() }
        )

        // Stitched Leather & Walnut Folding Backgammon Case
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
            shadowElevation = 14.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF145238), Color(0xFF0B3524), Color(0xFF061E14))))
                    .border(1.2.dp, VaultPalette.Gold.copy(alpha = 0.40f), RoundedCornerShape(15.dp))
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp)) {
                    // Top 6 points (11 downTo 6) with central brass bar
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (pt in 11 downTo 9) {
                            BackgammonPoint(pt, true, pCheckers[pt], bCheckers[pt], Modifier.weight(1f)) {
                                val d = dice.firstOrNull() ?: return@BackgammonPoint
                                val np = pCheckers.toMutableList(); np[pt] -= 1
                                val target = pt + d
                                if (target >= 12) pHome += 1 else np[target] += 1
                                pCheckers = np; dice = dice.drop(1); store.playClack()
                                if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320 * doublingCube, "Backgammon Victory!")
                                else if (dice.isEmpty()) aiTurn()
                            }
                        }
                        Box(Modifier.width(12.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF2B1408), Color(0xFF5C2D14), Color(0xFF2B1408)))).border(0.8.dp, VaultPalette.Gold.copy(alpha = 0.55f)))
                        for (pt in 8 downTo 6) {
                            BackgammonPoint(pt, true, pCheckers[pt], bCheckers[pt], Modifier.weight(1f)) {
                                val d = dice.firstOrNull() ?: return@BackgammonPoint
                                val np = pCheckers.toMutableList(); np[pt] -= 1
                                val target = pt + d
                                if (target >= 12) pHome += 1 else np[target] += 1
                                pCheckers = np; dice = dice.drop(1); store.playClack()
                                if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320 * doublingCube, "Backgammon Victory!")
                                else if (dice.isEmpty()) aiTurn()
                            }
                        }
                    }

                    // Center Brass Divider Bar: Interactive Doubling Cube + Turn Guide
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { doublingCube = if (doublingCube >= 16) 2 else doublingCube * 2; store.playTap() },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF151B26),
                            border = BorderStroke(1.5.dp, VaultPalette.Gold),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                Text("Cube ${doublingCube}×", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0x990B0E14),
                            border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.45f))
                        ) {
                            Text(
                                if (dice.isEmpty()) "AI Moving…" else "Tap Pearl Stack (+${dice.first()})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = VaultPalette.Gold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Bottom 6 points (0..5) with central brass bar
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (pt in 0..2) {
                            BackgammonPoint(pt, false, pCheckers[pt], bCheckers[pt], Modifier.weight(1f)) {
                                val d = dice.firstOrNull() ?: return@BackgammonPoint
                                val np = pCheckers.toMutableList(); np[pt] -= 1
                                val target = pt + d
                                if (target >= 12) pHome += 1 else np[target] += 1
                                pCheckers = np; dice = dice.drop(1); store.playClack()
                                if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320 * doublingCube, "Backgammon Victory!")
                                else if (dice.isEmpty()) aiTurn()
                            }
                        }
                        Box(Modifier.width(12.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF2B1408), Color(0xFF5C2D14), Color(0xFF2B1408)))).border(0.8.dp, VaultPalette.Gold.copy(alpha = 0.55f)))
                        for (pt in 3..5) {
                            BackgammonPoint(pt, false, pCheckers[pt], bCheckers[pt], Modifier.weight(1f)) {
                                val d = dice.firstOrNull() ?: return@BackgammonPoint
                                val np = pCheckers.toMutableList(); np[pt] -= 1
                                val target = pt + d
                                if (target >= 12) pHome += 1 else np[target] += 1
                                pCheckers = np; dice = dice.drop(1); store.playClack()
                                if (pHome >= 10) store.recordWin(GameId.BACKGAMMON_CLASSIC, 320 * doublingCube, "Backgammon Victory!")
                                else if (dice.isEmpty()) aiTurn()
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { pCheckers = listOf(0, 3, 0, 2, 0, 3, 0, 2, 0, 0, 0, 0); bCheckers = listOf(0, 0, 0, 0, 2, 0, 3, 0, 2, 0, 3, 0); pHome = 0; bHome = 0; doublingCube = 2; dice = rollTwinDice() },
            modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(14.dp)
        ) { Text("New Backgammon Match", fontWeight = FontWeight.Black) }
    }
}

// ==================== #22 DOMINOES CLUB — GLOSSY IVORY TILES, COLORED PIPS & BRASS SPINNER PIN ====================
@Composable
private fun IvoryDominoPipFace(value: Int, modifier: Modifier = Modifier) {
    val pipCol = when (value) {
        1 -> Color(0xFFDC2626) // Crimson
        2 -> Color(0xFF2563EB) // Cobalt
        3 -> Color(0xFF059669) // Emerald
        4 -> Color(0xFFD97706) // Amber
        5 -> Color(0xFF7C3AED) // Royal Violet
        6 -> Color(0xFF0F172A) // Obsidian
        else -> Color.Transparent
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val r = (minOf(w, h) * 0.13f).coerceIn(2.6f, 6.2f)
        val l = w * 0.24f; val m = w * 0.50f; val ri = w * 0.76f
        val t = h * 0.24f; val c = h * 0.50f; val b = h * 0.76f
        val pts = when (value) {
            1 -> listOf(Offset(m, c))
            2 -> listOf(Offset(l, t), Offset(ri, b))
            3 -> listOf(Offset(l, t), Offset(m, c), Offset(ri, b))
            4 -> listOf(Offset(l, t), Offset(ri, t), Offset(l, b), Offset(ri, b))
            5 -> listOf(Offset(l, t), Offset(ri, t), Offset(m, c), Offset(l, b), Offset(ri, b))
            6 -> listOf(Offset(l, t), Offset(ri, t), Offset(l, c), Offset(ri, c), Offset(l, b), Offset(ri, b))
            else -> emptyList()
        }
        pts.forEach { pt ->
            drawCircle(Color.Black.copy(alpha = 0.22f), r * 1.1f, Offset(pt.x + 0.8f, pt.y + 1.0f))
            drawCircle(pipCol, r, pt)
            drawCircle(Color.White.copy(alpha = 0.35f), r * 0.32f, Offset(pt.x - r * 0.25f, pt.y - r * 0.25f))
        }
    }
}

@Composable
fun DominoesDrawGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(1) }
    val allTiles = remember(seed) {
        buildList { for (a in 0..6) for (b in a..6) add(a to b) }.shuffled(Random(seed * 67 + 3))
    }
    var myHand by remember(seed) { mutableStateOf(allTiles.take(7)) }
    var aiHand by remember(seed) { mutableStateOf(allTiles.subList(7, 14)) }
    var boneyard by remember(seed) { mutableStateOf(allTiles.drop(14)) }
    var leftEnd by remember(seed) { mutableStateOf(6) }
    var rightEnd by remember(seed) { mutableStateOf(6) }
    var chainCount by remember(seed) { mutableStateOf(1) }
    var bonusScore by remember(seed) { mutableStateOf(0) }
    var log by remember(seed) { mutableStateOf("Match either open pip end ($leftEnd or $rightEnd) to empty your rack.") }

    fun aiPlay(curAi: List<Pair<Int, Int>>, curBone: List<Pair<Int, Int>>, l: Int, r: Int) {
        val m = curAi.firstOrNull { it.first == l || it.second == l || it.first == r || it.second == r }
        if (m != null) {
            val nb = curAi - m
            var nl = l; var nr = r
            when {
                m.first == l -> nl = m.second
                m.second == l -> nl = m.first
                m.first == r -> nr = m.second
                else -> nr = m.first
            }
            aiHand = nb; leftEnd = nl; rightEnd = nr; chainCount += 1
            if (nb.isEmpty()) {
                log = "AI Opponent emptied its rack first!"
                store.recordLoss(GameId.DOMINOES_DRAW, "AI Opponent Wins Dominoes!")
            } else log = "AI played [${m.first}|${m.second}]. Match $nl or $nr."
        } else if (curBone.isNotEmpty()) {
            aiHand = curAi + curBone.first(); boneyard = curBone.drop(1)
            log = "AI drew from boneyard. Your turn."
        } else log = "AI passed. Your turn."
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Your Rack" to "${myHand.size}", "AI Rack" to "${aiHand.size}", "All-5s Bonus" to "+$bonusScore"))
        Text(log, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)

        // Dark Emerald & Walnut Club Domino Table with Glossy Ivory End Tiles & Brass Center Spinner
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
            shadowElevation = 14.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF14583C), Color(0xFF0A3323), Color(0xFF061E14))))
                    .border(1.2.dp, VaultPalette.Gold.copy(alpha = 0.40f), RoundedCornerShape(17.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Surface(shape = CircleShape, color = Color(0x990B0E14), border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.50f))) {
                        Text(
                            "CLUB CHAIN • $chainCount TILES • BONEYARD ${boneyard.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = VaultPalette.Gold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Left Open Ivory Tile
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFFDF8),
                            border = BorderStroke(2.dp, VaultPalette.Gold),
                            shadowElevation = 10.dp,
                            modifier = Modifier.size(width = 76.dp, height = 76.dp)
                        ) {
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3ECDD))))) {
                                IvoryDominoPipFace(leftEnd, Modifier.fillMaxSize().padding(6.dp))
                            }
                        }
                        // Center Brass Spinner Link
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(width = 58.dp, height = 28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.verticalGradient(listOf(Color(0xFFFFFDF8), Color(0xFFE7DEC8))))
                                    .border(1.2.dp, VaultPalette.Gold.copy(alpha = 0.72f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(Modifier.size(9.dp).clip(CircleShape).background(VaultPalette.Gold).border(1.dp, Color(0xFF92400E), CircleShape))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("ENDS: $leftEnd | $rightEnd", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                        }
                        // Right Open Ivory Tile
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFFDF8),
                            border = BorderStroke(2.dp, VaultPalette.Gold),
                            shadowElevation = 10.dp,
                            modifier = Modifier.size(width = 76.dp, height = 76.dp)
                        ) {
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3ECDD))))) {
                                IvoryDominoPipFace(rightEnd, Modifier.fillMaxSize().padding(6.dp))
                            }
                        }
                    }
                }
            }
        }

        // Player Ivory Domino Rack with Color-Coded Recessed Pips & Center Brass Pin
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
                        if ((nl + nr) % 5 == 0 && (nl + nr) > 0) {
                            bonusScore += (nl + nr)
                            store.playGood()
                        }
                        val nextMy = myHand - tile
                        myHand = nextMy; leftEnd = nl; rightEnd = nr; chainCount += 1
                        store.playClack()
                        if (nextMy.isEmpty()) {
                            log = "Domino! You cleared your rack!"
                            store.recordWin(GameId.DOMINOES_DRAW, 280 + bonusScore, "Dominoes Victory!")
                        } else aiPlay(aiHand, boneyard, nl, nr)
                    },
                    modifier = Modifier.weight(1f).height(84.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (playable) Color(0xFFFFFDF8) else Color(0xFF1F2633),
                    shadowElevation = if (playable) 8.dp else 2.dp,
                    border = BorderStroke(if (playable) 1.8.dp else 1.dp, if (playable) VaultPalette.Gold else Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                if (playable) Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3ECDD)))
                                else Brush.verticalGradient(listOf(Color(0xFF283040), Color(0xFF1B222E)))
                            )
                    ) {
                        Column(Modifier.fillMaxSize().padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            IvoryDominoPipFace(tile.first, Modifier.fillMaxWidth().weight(1f))
                            Box(Modifier.fillMaxWidth(0.84f).height(1.4.dp).background(Color(0xFF94A3B8).copy(alpha = 0.65f)))
                            IvoryDominoPipFace(tile.second, Modifier.fillMaxWidth().weight(1f))
                        }
                        // Brass center spinner pin
                        Box(Modifier.align(Alignment.Center).size(5.dp).clip(CircleShape).background(VaultPalette.Gold))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (boneyard.isNotEmpty()) {
                        myHand = myHand + boneyard.first(); boneyard = boneyard.drop(1); store.playTap()
                    } else aiPlay(aiHand, boneyard, leftEnd, rightEnd)
                },
                modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(12.dp)
            ) { Text(if (boneyard.isNotEmpty()) "Draw Tile" else "Pass", fontWeight = FontWeight.Bold) }
            Button(onClick = { seed += 1 }, modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(12.dp)) {
                Text("New Deal", fontWeight = FontWeight.Black)
            }
        }
    }
}
