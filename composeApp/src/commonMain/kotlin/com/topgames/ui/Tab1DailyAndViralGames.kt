package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ==================== #1 BLOCK CLEAR 8×8 (REAL DRAG-AND-DROP + FALLING BLOCKS MODE) ====================
private data class BlockShape(val id: Int, val cells: List<Pair<Int, Int>>, val colorHex: Long)

private val BLOCK_SHAPES = listOf(
    BlockShape(0, listOf(0 to 0), 0xFF6366F1),
    BlockShape(1, listOf(0 to 0, 0 to 1), 0xFF0EA5E9),
    BlockShape(2, listOf(0 to 0, 1 to 0), 0xFF0EA5E9),
    BlockShape(3, listOf(0 to 0, 0 to 1, 0 to 2), 0xFF10B981),
    BlockShape(4, listOf(0 to 0, 1 to 0, 2 to 0), 0xFF10B981),
    BlockShape(5, listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), 0xFFF59E0B),
    BlockShape(6, listOf(0 to 0, 1 to 0, 1 to 1), 0xFFEC4899),
    BlockShape(7, listOf(0 to 0, 0 to 1, 1 to 1), 0xFF8B5CF6),
    BlockShape(8, listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), 0xFF14B8A6),
    BlockShape(9, listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2), 0xFFEF4444),
    BlockShape(10, listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), 0xFFD97706),
    BlockShape(11, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2), 0xFF3B82F6)
)

@Composable
fun BlockClear8x8Game(state: TopGamesUiState, store: TopGamesStore) {
    var mode by remember { mutableStateOf(0) } // 0 = Drag & Drop 8×8, 1 = Falling Blocks (Top-to-Bottom)

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Mode Switcher: Drag & Drop vs Falling Blocks
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Drag & Drop 8×8", "Falling Blocks").forEachIndexed { idx, label ->
                val sel = mode == idx
                Surface(
                    onClick = { mode = idx },
                    modifier = Modifier.weight(1f).height(34.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (mode == 0) {
            BlockClearDragMode(state = state, store = store, modifier = Modifier.weight(1f).fillMaxWidth())
        } else {
            BlockClearFallingMode(store = store, modifier = Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun BlockClearDragMode(state: TopGamesUiState, store: TopGamesStore, modifier: Modifier = Modifier) {
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.BLOCK_CLEAR).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 1) }
    val targetScore = remember(currentLevel) {
        when (levelProfile.tier) {
            com.topgames.core.DifficultyTier.EASY -> 240 + currentLevel * 120       // Lv.1=360, Lv.2=480, Lv.3=600 (fun & achievable!)
            com.topgames.core.DifficultyTier.MEDIUM -> 500 + currentLevel * 140     // Lv.4-7: 1060..1480
            com.topgames.core.DifficultyTier.HARD -> 700 + currentLevel * 165       // Lv.8-12
            com.topgames.core.DifficultyTier.MASTER -> 1000 + currentLevel * 190    // Endless Master!
        }
    }
    var seed by remember(state.gameSessionKey) { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 100 + currentLevel * 19) }
    fun buildStarterGrid(s: Int): List<List<Long>> {
        val mutable = MutableList(8) { MutableList(8) { 0L } }
        val r = Random(s * 53 + 19)
        val jewelColors = listOf(0xFF38BDF8, 0xFFF59E0B, 0xFF10B981, 0xFFF43F5E, 0xFFA855F7)
        val coords = listOf(
            0 to 0, 0 to 1, 1 to 0,
            0 to 6, 0 to 7,
            6 to 0, 7 to 0, 7 to 1,
            6 to 7, 7 to 6, 7 to 7
        )
        coords.forEachIndexed { idx, (rr, cc) ->
            mutable[rr][cc] = jewelColors[(idx + r.nextInt(jewelColors.size)) % jewelColors.size]
        }
        return mutable.map { it.toList() }
    }
    var grid by remember(seed, state.gameSessionKey) { mutableStateOf(buildStarterGrid(seed)) }
    var rngCounter by remember(seed, state.gameSessionKey) { mutableStateOf(0) }
    fun dealThree(base: Int): List<BlockShape?> {
        val r = Random(seed * 97 + base * 31)
        return List(3) { BLOCK_SHAPES[r.nextInt(BLOCK_SHAPES.size)] }
    }
    var tray by remember(seed, state.gameSessionKey) { mutableStateOf(dealThree(0)) }
    var selectedSlot by remember(seed, state.gameSessionKey) { mutableStateOf(0) }
    var score by remember(seed, state.gameSessionKey) { mutableStateOf(0) }
    var combo by remember(seed, state.gameSessionKey) { mutableStateOf(0) }
    var levelCleared by remember(seed, state.gameSessionKey) { mutableStateOf(false) }
    var gameOver by remember(seed, state.gameSessionKey) { mutableStateOf(false) }

    // Root-space coordinates for buttery smooth drag-and-drop with live ghost cell preview
    var containerRootPos by remember { mutableStateOf(Offset.Zero) }
    var boardRootPos by remember { mutableStateOf(Offset.Zero) }
    var boardSizePx by remember { mutableStateOf(Size.Zero) }
    var draggingSlot by remember { mutableStateOf<Int?>(null) }
    var dragFingerRoot by remember { mutableStateOf(Offset.Zero) }
    val slotRootPositions = remember { mutableStateMapOf<Int, Offset>() }
    val density = LocalDensity.current
    val liftUpPx = with(density) { 56.dp.toPx() }

    fun canPlace(board: List<List<Long>>, shape: BlockShape, r0: Int, c0: Int): Boolean =
        shape.cells.all { (dr, dc) ->
            val r = r0 + dr; val c = c0 + dc
            r in 0..7 && c in 0..7 && board[r][c] == 0L
        }

    fun anyMoveLeft(board: List<List<Long>>, pieces: List<BlockShape?>): Boolean =
        pieces.filterNotNull().any { sh ->
            (0..7).any { r -> (0..7).any { c -> canPlace(board, sh, r, c) } }
        }

    fun hoverOriginFor(piece: BlockShape, fingerRoot: Offset): Pair<Int, Int>? {
        if (boardSizePx.width <= 1f || boardSizePx.height <= 1f) return null
        val cellW = boardSizePx.width / 8f
        val cellH = boardSizePx.height / 8f
        val maxR = piece.cells.maxOf { it.first } + 1
        val maxC = piece.cells.maxOf { it.second } + 1
        val localX = fingerRoot.x - boardRootPos.x
        val localY = (fingerRoot.y - liftUpPx) - boardRootPos.y
        if (localX < -cellW * 1.5f || localX > boardSizePx.width + cellW * 1.5f) return null
        if (localY < -cellH * 1.5f || localY > boardSizePx.height + cellH * 1.5f) return null
        val c0 = floor((localX - (maxC * cellW) / 2f) / cellW + 0.5f).toInt()
        val r0 = floor((localY - (maxR * cellH) / 2f) / cellH + 0.5f).toInt()
        return r0 to c0
    }

    fun commitPlacement(slotIdx: Int, r0: Int, c0: Int): Boolean {
        if (gameOver || levelCleared) return false
        val piece = tray.getOrNull(slotIdx) ?: return false
        if (!canPlace(grid, piece, r0, c0)) {
            store.playError()
            return false
        }
        val next = grid.map { it.toMutableList() }
        piece.cells.forEach { (dr, dc) -> next[r0 + dr][c0 + dc] = piece.colorHex }
        val fullRows = (0..7).filter { rr -> next[rr].all { it != 0L } }
        val fullCols = (0..7).filter { cc -> (0..7).all { rr -> next[rr][cc] != 0L } }
        fullRows.forEach { rr -> for (cc in 0..7) next[rr][cc] = 0L }
        fullCols.forEach { cc -> for (rr in 0..7) next[rr][cc] = 0L }
        val lines = fullRows.size + fullCols.size
        val gained = piece.cells.size * 12 + lines * lines * 140
        score += gained
        combo = if (lines > 0) combo + 1 else 0
        if (lines > 0) store.playCandyCascade(combo.coerceAtMost(6)) else store.playWoodPieceThud()
        store.updateBestScore(GameId.BLOCK_CLEAR, score)
        grid = next
        if (score >= targetScore && !levelCleared) {
            levelCleared = true
            val finalPts = (score * levelProfile.rewardMultiplier).toInt()
            store.recordWin(GameId.BLOCK_CLEAR, finalPts, "Block Clear Lv.$currentLevel (${levelProfile.tier.label}) Cleared!")
            return true
        }
        val nextTray = tray.toMutableList().apply { this[slotIdx] = null }
        val finalTray = if (nextTray.all { it == null }) {
            rngCounter += 1
            dealThree(rngCounter)
        } else nextTray
        tray = finalTray
        selectedSlot = finalTray.indexOfFirst { it != null }.coerceAtLeast(0)
        if (!anyMoveLeft(next, finalTray)) {
            gameOver = true
            store.updateBestScore(GameId.BLOCK_CLEAR, score)
            store.recordLoss(GameId.BLOCK_CLEAR, "No Moves Left!", "Reached $score / $targetScore pts — tap Try Again!")
        }
        return true
    }

    // Compute live ghost cells & line-clear preview during drag
    val activeDragPiece = draggingSlot?.let { tray.getOrNull(it) }
    val dragOrigin = if (activeDragPiece != null) hoverOriginFor(activeDragPiece, dragFingerRoot) else null
    val dragValid = if (activeDragPiece != null && dragOrigin != null) canPlace(grid, activeDragPiece, dragOrigin.first, dragOrigin.second) else false
    val ghostCells: Set<Pair<Int, Int>> = if (activeDragPiece != null && dragOrigin != null) {
        activeDragPiece.cells.map { (dr, dc) -> (dragOrigin.first + dr) to (dragOrigin.second + dc) }
            .filter { (r, c) -> r in 0..7 && c in 0..7 }.toSet()
    } else emptySet()

    val previewClearRows: Set<Int>
    val previewClearCols: Set<Int>
    if (dragValid && activeDragPiece != null && dragOrigin != null) {
        val sim = grid.map { it.toMutableList() }
        activeDragPiece.cells.forEach { (dr, dc) -> sim[dragOrigin.first + dr][dragOrigin.second + dc] = activeDragPiece.colorHex }
        previewClearRows = (0..7).filter { rr -> sim[rr].all { it != 0L } }.toSet()
        previewClearCols = (0..7).filter { cc -> (0..7).all { rr -> sim[rr][cc] != 0L } }.toSet()
    } else {
        previewClearRows = emptySet()
        previewClearCols = emptySet()
    }

    val progressFrac = (score.toFloat() / targetScore.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier.onGloballyPositioned { containerRootPos = it.positionInRoot() }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultStatBar(
                listOf(
                    "Score / Goal" to "$score / $targetScore",
                    "Combo" to if (combo > 1) "${combo}×" else "1×",
                    "Tier" to "Lv.$currentLevel ${levelProfile.tier.label}"
                )
            )
            // Sleek Golden Level Goal Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF17223B))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFrac.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(VaultPalette.Gold, Color(0xFF10B981))))
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                Surface(
                    modifier = Modifier.size(side).shadow(16.dp, RoundedCornerShape(20.dp)),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF0E162B),
                    border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.50f))
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .onGloballyPositioned { coords ->
                                boardRootPos = coords.positionInRoot()
                                boardSizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                            },
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (r in 0..7) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0..7) {
                                    val colVal = grid[r][c]
                                    val isGhost = (r to c) in ghostCells
                                    val willClear = r in previewClearRows || c in previewClearCols
                                    val isFilled = colVal != 0L
                                    val bg = when {
                                        willClear && isGhost -> VaultPalette.Gold
                                        willClear -> Color(if (isFilled) colVal else 0xFFF59E0B).copy(alpha = 0.90f)
                                        isGhost && dragValid && activeDragPiece != null -> Color(activeDragPiece.colorHex).copy(alpha = 0.58f)
                                        isGhost && !dragValid -> VaultPalette.Coral.copy(alpha = 0.35f)
                                        isFilled -> Color(colVal)
                                        else -> Color(0xFF17223B)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(
                                                if (isFilled || willClear) {
                                                    Brush.linearGradient(
                                                        listOf(
                                                            bg.copy(alpha = 1f),
                                                            Color(
                                                                (bg.red * 0.62f).coerceIn(0f, 1f),
                                                                (bg.green * 0.62f).coerceIn(0f, 1f),
                                                                (bg.blue * 0.62f).coerceIn(0f, 1f),
                                                                1f
                                                            )
                                                        )
                                                    )
                                                } else {
                                                    Brush.verticalGradient(listOf(bg, Color(0xFF10192E)))
                                                }
                                            )
                                            .border(
                                                if (willClear || isGhost || isFilled) 1.4.dp else 0.7.dp,
                                                when {
                                                    willClear -> VaultPalette.Gold
                                                    isGhost && dragValid -> Color.White.copy(alpha = 0.9f)
                                                    isGhost -> VaultPalette.Coral
                                                    isFilled -> Color.White.copy(alpha = 0.45f)
                                                    else -> Color.White.copy(alpha = 0.08f)
                                                },
                                                RoundedCornerShape(7.dp)
                                            )
                                            .clickable(enabled = !gameOver && !levelCleared) {
                                                commitPlacement(selectedSlot, r, c)
                                            }
                                    ) {
                                        if (isFilled || willClear) {
                                            // Top 3D Glass Specular Lip
                                            Box(
                                                Modifier
                                                    .align(Alignment.TopCenter)
                                                    .fillMaxWidth()
                                                    .fillMaxHeight(0.32f)
                                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color.White.copy(alpha = 0.36f))
                                            )
                                            // Bottom 3D Extruded Acrylic Bevel Ledge
                                            Box(
                                                Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .height(3.5.dp)
                                                    .background(Color.Black.copy(alpha = 0.32f))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3-Piece Draggable Polyomino Tray + Restart
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                tray.forEachIndexed { idx, piece ->
                    val isDraggingThis = draggingSlot == idx
                    val sel = idx == selectedSlot && piece != null
                    val latestPiece by rememberUpdatedState(piece)
                    val latestBoardPos by rememberUpdatedState(boardRootPos)
                    val latestBoardSize by rememberUpdatedState(boardSizePx)
                    val latestCommit by rememberUpdatedState(::commitPlacement)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(82.dp)
                            .onGloballyPositioned { slotRootPositions[idx] = it.positionInRoot() }
                            .pointerInput(idx, seed, rngCounter) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val p = latestPiece ?: return@detectDragGestures
                                        selectedSlot = idx
                                        draggingSlot = idx
                                        val slotOrigin = slotRootPositions[idx] ?: Offset.Zero
                                        dragFingerRoot = slotOrigin + startOffset
                                        store.playTap()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (draggingSlot == idx) {
                                            dragFingerRoot += dragAmount
                                        }
                                    },
                                    onDragEnd = {
                                        val p = latestPiece
                                        if (draggingSlot == idx && p != null && latestBoardSize.width > 1f) {
                                            val origin = hoverOriginFor(p, dragFingerRoot)
                                            if (origin != null) latestCommit(idx, origin.first, origin.second)
                                        }
                                        draggingSlot = null
                                    },
                                    onDragCancel = { draggingSlot = null }
                                )
                            }
                            .clickable(enabled = piece != null) { selectedSlot = idx },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF131D36),
                        border = BorderStroke(if (sel || isDraggingThis) 2.dp else 1.dp, if (sel || isDraggingThis) VaultPalette.Gold else Color.White.copy(alpha = 0.14f))
                    ) {
                        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                            if (piece != null && !isDraggingThis) {
                                val maxR = piece.cells.maxOf { it.first } + 1
                                val maxC = piece.cells.maxOf { it.second } + 1
                                val pCol = Color(piece.colorHex)
                                Column(verticalArrangement = Arrangement.spacedBy(2.5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    for (pr in 0 until maxR) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                            for (pc in 0 until maxC) {
                                                val filled = (pr to pc) in piece.cells
                                                Box(
                                                    Modifier.size(14.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(
                                                            if (filled) Brush.verticalGradient(listOf(pCol, pCol.copy(alpha = 0.72f)))
                                                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                                        )
                                                        .then(
                                                            if (filled) Modifier.border(0.8.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(4.dp))
                                                            else Modifier
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (isDraggingThis) {
                                Text("Drop on Grid", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold)
                            } else {
                                Text("Placed", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { seed += 1 },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(82.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Restart")
                }
            }
        }

        // Floating dragged piece overlay lifted above finger/cursor!
        if (activeDragPiece != null && boardSizePx.width > 1f) {
            val cellDp = with(density) { (boardSizePx.width / 8f).toDp() }
            val maxR = activeDragPiece.cells.maxOf { it.first } + 1
            val maxC = activeDragPiece.cells.maxOf { it.second } + 1
            val pieceW = (boardSizePx.width / 8f) * maxC
            val pieceH = (boardSizePx.height / 8f) * maxR
            val localX = (dragFingerRoot.x - containerRootPos.x - pieceW / 2f).roundToInt()
            val localY = (dragFingerRoot.y - liftUpPx - containerRootPos.y - pieceH / 2f).roundToInt()
            Column(
                modifier = Modifier
                    .offset { IntOffset(localX, localY) }
                    .graphicsLayer { alpha = 0.92f; scaleX = 1.04f; scaleY = 1.04f },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (pr in 0 until maxR) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (pc in 0 until maxC) {
                            val filled = (pr to pc) in activeDragPiece.cells
                            Box(
                                Modifier.size(cellDp - 3.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (filled) Color(activeDragPiece.colorHex) else Color.Transparent)
                                    .border(
                                        if (filled) 1.5.dp else 0.dp,
                                        if (filled) Color.White.copy(alpha = 0.8f) else Color.Transparent,
                                        RoundedCornerShape(6.dp)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockClearFallingMode(store: TopGamesStore, modifier: Modifier = Modifier) {
    val rows = 12
    val cols = 8
    val tetros = remember {
        listOf(
            listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3) to 0xFF06B6D4, // I
            listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1) to 0xFFF59E0B, // O
            listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2) to 0xFFA855F7, // T
            listOf(0 to 0, 1 to 0, 1 to 1, 1 to 2) to 0xFF3B82F6, // J
            listOf(0 to 2, 1 to 0, 1 to 1, 1 to 2) to 0xFFF97316, // L
            listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1) to 0xFF10B981, // S
            listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2) to 0xFFEF4444  // Z
        )
    }

    var board by remember { mutableStateOf(List(rows) { List(cols) { 0L } }) }
    var pieceCells by remember { mutableStateOf(tetros[2].first) }
    var pieceColor by remember { mutableStateOf(tetros[2].second) }
    var pieceR by remember { mutableStateOf(0) }
    var pieceC by remember { mutableStateOf(3) }
    var score by remember { mutableStateOf(0) }
    var linesCleared by remember { mutableStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    fun valid(b: List<List<Long>>, cells: List<Pair<Int, Int>>, r0: Int, c0: Int): Boolean =
        cells.all { (dr, dc) ->
            val r = r0 + dr; val c = c0 + dc
            r in 0 until rows && c in 0 until cols && b[r][c] == 0L
        }

    fun rotate(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val rot = cells.map { (r, c) -> c to -r }
        val minR = rot.minOf { it.first }; val minC = rot.minOf { it.second }
        return rot.map { (r, c) -> (r - minR) to (c - minC) }
    }

    fun spawnNext(b: List<List<Long>>) {
        val (cells, col) = tetros[Random.nextInt(tetros.size)]
        val startC = 2
        if (!valid(b, cells, 0, startC)) {
            gameOver = true
            store.playError()
            store.updateBestScore(GameId.BLOCK_CLEAR, score)
        } else {
            pieceCells = cells; pieceColor = col; pieceR = 0; pieceC = startC
        }
    }

    fun lockAndSpawn() {
        val mut = board.map { it.toMutableList() }.toMutableList()
        pieceCells.forEach { (dr, dc) ->
            val r = pieceR + dr; val c = pieceC + dc
            if (r in 0 until rows && c in 0 until cols) mut[r][c] = pieceColor
        }
        val remaining = mut.filterNot { row -> row.all { it != 0L } }
        val cleared = rows - remaining.size
        val nextBoard = List(cleared) { List(cols) { 0L } } + remaining
        board = nextBoard
        if (cleared > 0) {
            linesCleared += cleared
            score += cleared * cleared * 150
            store.playGood()
            store.updateBestScore(GameId.BLOCK_CLEAR, score)
        } else {
            score += 15
            store.playClack()
        }
        spawnNext(nextBoard)
    }

    fun stepDown() {
        if (gameOver || paused) return
        if (valid(board, pieceCells, pieceR + 1, pieceC)) pieceR++ else lockAndSpawn()
    }

    LaunchedEffect(paused, gameOver, linesCleared) {
        while (!paused && !gameOver) {
            val tickMs = (540L - linesCleared * 16L).coerceAtLeast(180L)
            delay(tickMs)
            stepDown()
        }
    }

    // Ghost landing row
    var ghostR = pieceR
    while (valid(board, pieceCells, ghostR + 1, pieceC)) ghostR++
    val activeSet = pieceCells.map { (dr, dc) -> (pieceR + dr) to (pieceC + dc) }.toSet()
    val ghostSet = pieceCells.map { (dr, dc) -> (ghostR + dr) to (pieceC + dc) }.toSet()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Lines" to "$linesCleared", "State" to if (gameOver) "Game Over" else if (paused) "Paused" else "Falling"))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val cellSize = minOf(maxWidth / cols, maxHeight / rows)
            Surface(
                modifier = Modifier.width(cellSize * cols + 12.dp).height(cellSize * rows + 12.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0 until rows) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0 until cols) {
                                val cell = r to c
                                val fixedCol = board[r][c]
                                val bg = when {
                                    cell in activeSet -> Color(pieceColor)
                                    cell in ghostSet && !gameOver -> Color(pieceColor).copy(alpha = 0.25f)
                                    fixedCol != 0L -> Color(fixedCol)
                                    else -> MaterialTheme.colorScheme.background
                                }
                                Box(
                                    Modifier.weight(1f).fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(bg)
                                        .border(
                                            if (cell in ghostSet) 1.dp else 0.5.dp,
                                            if (cell in ghostSet) Color(pieceColor).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            RoundedCornerShape(4.dp)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { if (!gameOver && valid(board, pieceCells, pieceR, pieceC - 1)) { pieceC--; store.playTap() } },
                modifier = Modifier.weight(1f).height(40.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("←", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            Button(
                onClick = {
                    if (!gameOver) {
                        val rot = rotate(pieceCells)
                        if (valid(board, rot, pieceR, pieceC)) { pieceCells = rot; store.playTap() }
                        else if (valid(board, rot, pieceR, pieceC - 1)) { pieceCells = rot; pieceC--; store.playTap() }
                    }
                },
                modifier = Modifier.weight(1.2f).height(40.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("Rotate", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            Button(
                onClick = { if (!gameOver && valid(board, pieceCells, pieceR, pieceC + 1)) { pieceC++; store.playTap() } },
                modifier = Modifier.weight(1f).height(40.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("→", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            Button(
                onClick = {
                    if (gameOver) {
                        board = List(rows) { List(cols) { 0L } }; score = 0; linesCleared = 0; gameOver = false; paused = false
                        spawnNext(List(rows) { List(cols) { 0L } })
                    } else {
                        pieceR = ghostR; lockAndSpawn()
                    }
                },
                modifier = Modifier.weight(1.2f).height(40.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(0.dp)
            ) { Text(if (gameOver) "Retry" else "Drop ↓", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #2 SUGAR POP MATCH-3 (3D SCULPTED CANDIES + SMOOTH SWAP/GRAVITY + SPECIAL POWER-UPS) ====================
private data class CandyCell(
    val uid: Long,
    val type: Int,      // 0..5 sculpted 3D candies
    val special: Int = 0 // 0=normal, 1=Horiz Striped, 2=Vert Striped, 3=Wrapped 3x3 Bomb, 4=Color Swirl Bomb
)

private data class CandyFallOffset(val fromRow: Float, val toRow: Float)

@Composable
fun GemCrushMatch3Game(state: TopGamesUiState, store: TopGamesStore) {
    val candyPalette = remember {
        listOf(
            Color(0xFFFF4757), Color(0xFFFF9F43), Color(0xFFFECA57),
            Color(0xFF10B981), Color(0xFF3B82F6), Color(0xFFA855F7)
        )
    }
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 26.dp.toPx() }
    val scope = rememberCoroutineScope()

    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(GameId.GEM_CRUSH).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(level) { com.topgames.core.InfiniteLevelDifficulty.forLevel(level, gameNumber = 2) }
    val numColors = if (levelProfile.tier == com.topgames.core.DifficultyTier.EASY) 5 else 6
    val startingMoves = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> 24
        com.topgames.core.DifficultyTier.MEDIUM -> 22
        com.topgames.core.DifficultyTier.HARD -> 20
        com.topgames.core.DifficultyTier.MASTER -> 18
    }
    val targetScore = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> 420 + (level - 1) * 160
        com.topgames.core.DifficultyTier.MEDIUM -> 920 + (level - 4) * 200
        com.topgames.core.DifficultyTier.HARD -> 1750 + (level - 8) * 260
        com.topgames.core.DifficultyTier.MASTER -> 3050 + (level - 13) * 320
    }
    var movesLeft by remember(sessionKey) { mutableStateOf(startingMoves) }
    var score by remember(sessionKey) { mutableStateOf(0) }
    var won by remember(sessionKey) { mutableStateOf(false) }
    var uidCounter by remember(sessionKey) { mutableStateOf(1L) }
    var selected by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintPair by remember(sessionKey) { mutableStateOf<Pair<Pair<Int, Int>, Pair<Int, Int>>?>(null) }
    var comboPraise by remember(sessionKey) { mutableStateOf<String?>(null) }
    var animating by remember(sessionKey) { mutableStateOf(false) }

    // Smooth visual interpolation states (swap, invalid bounce, gravity drop, popping shrink, 60fps particles)
    var swapPair by remember(sessionKey) { mutableStateOf<Pair<Pair<Int, Int>, Pair<Int, Int>>?>(null) }
    val swapAnim = remember(sessionKey) { Animatable(0f) }
    var fallMap by remember(sessionKey) { mutableStateOf<Map<Long, CandyFallOffset>>(emptyMap()) }
    val fallAnim = remember(sessionKey) { Animatable(1f) }
    var poppingCells by remember(sessionKey) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    val popAnim = remember(sessionKey) { Animatable(0f) }
    var particles by remember(sessionKey) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var beamFlashRow by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var beamFlashCol by remember(sessionKey) { mutableStateOf<Int?>(null) }

    fun nextUid(): Long = uidCounter++

    fun findMatchGroups(b: List<List<CandyCell>>): Pair<Set<Pair<Int, Int>>, List<Triple<Int, Int, Int>>> {
        val hits = mutableSetOf<Pair<Int, Int>>()
        val specialsToSpawn = mutableListOf<Triple<Int, Int, Int>>() // (r, c, specialType)
        val horizRuns = mutableListOf<List<Pair<Int, Int>>>()
        val vertRuns = mutableListOf<List<Pair<Int, Int>>>()

        for (r in 0..6) {
            var c = 0
            while (c < 7) {
                var end = c + 1
                while (end < 7 && b[r][end].type == b[r][c].type && b[r][c].type >= 0) end++
                if (end - c >= 3) {
                    val run = (c until end).map { r to it }
                    horizRuns += run
                    hits.addAll(run)
                }
                c = end
            }
        }
        for (c in 0..6) {
            var r = 0
            while (r < 7) {
                var end = r + 1
                while (end < 7 && b[end][c].type == b[r][c].type && b[r][c].type >= 0) end++
                if (end - r >= 3) {
                    val run = (r until end).map { it to c }
                    vertRuns += run
                    hits.addAll(run)
                }
                r = end
            }
        }

        // Detect L/T intersections (Wrapped 3x3 Bomb = 3), 5-in-a-row (Color Swirl Bomb = 4), 4-in-a-row (Striped = 1/2)
        val horizSet = horizRuns.flatten().toSet()
        val vertSet = vertRuns.flatten().toSet()
        val intersections = horizSet.intersect(vertSet)
        intersections.forEach { (r, c) -> specialsToSpawn += Triple(r, c, 3) }
        horizRuns.forEach { run ->
            if (run.size >= 5) specialsToSpawn += Triple(run[2].first, run[2].second, 4)
            else if (run.size == 4 && run.none { it in intersections }) specialsToSpawn += Triple(run[1].first, run[1].second, 1)
        }
        vertRuns.forEach { run ->
            if (run.size >= 5) specialsToSpawn += Triple(run[2].first, run[2].second, 4)
            else if (run.size == 4 && run.none { it in intersections }) specialsToSpawn += Triple(run[1].first, run[1].second, 2)
        }
        return hits to specialsToSpawn
    }

    fun findValidSwap(b: List<List<CandyCell>>): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        for (r in 0..6) for (c in 0..6) {
            for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
                val nr = r + dr; val nc = c + dc
                if (nr !in 0..6 || nc !in 0..6) continue
                if (b[r][c].special == 4 || b[nr][nc].special == 4) return (r to c) to (nr to nc)
                val copy = b.map { it.toMutableList() }
                val tmp = copy[r][c]; copy[r][c] = copy[nr][nc]; copy[nr][nc] = tmp
                if (findMatchGroups(copy).first.isNotEmpty()) return (r to c) to (nr to nc)
            }
        }
        return null
    }

    fun makeBoard(seedVal: Int): List<List<CandyCell>> {
        var attempt = 0
        while (attempt < 20) {
            val r = Random(seedVal * 131 + 7 + attempt * 59)
            val b = MutableList(7) { MutableList(7) { CandyCell(0L, 0) } }
            for (row in 0..6) for (col in 0..6) {
                var g = r.nextInt(numColors)
                while ((col >= 2 && b[row][col - 1].type == g && b[row][col - 2].type == g) ||
                    (row >= 2 && b[row - 1][col].type == g && b[row - 2][col].type == g)
                ) g = (g + 1) % numColors
                b[row][col] = CandyCell(nextUid(), g, 0)
            }
            if (findValidSwap(b) != null) return b
            attempt++
        }
        return List(7) { row -> List(7) { col -> CandyCell(nextUid(), (row + col) % numColors, 0) } }
    }

    var board by remember(sessionKey) { mutableStateOf(makeBoard(level)) }
    var cascadeRng by remember(sessionKey) { mutableStateOf(level * 913 + 17) }

    // 60fps particle physics ticker whenever particles exist
    LaunchedEffect(particles.isNotEmpty()) {
        while (particles.isNotEmpty()) {
            delay(16L)
            particles = stepJuiceParticles(particles, gravity = 0.0012f)
        }
    }

    fun expandSpecialHits(b: List<List<CandyCell>>, initialHits: Set<Pair<Int, Int>>): Set<Pair<Int, Int>> {
        val out = initialHits.toMutableSet()
        val queue = ArrayDeque(initialHits)
        while (queue.isNotEmpty()) {
            val (r, c) = queue.removeFirst()
            val sp = b[r][c].special
            if (sp == 1) {
                beamFlashRow = r
                for (cc in 0..6) if (out.add(r to cc)) queue.add(r to cc)
            } else if (sp == 2) {
                beamFlashCol = c
                for (rr in 0..6) if (out.add(rr to c)) queue.add(rr to c)
            } else if (sp == 3) {
                for (dr in -1..1) for (dc in -1..1) {
                    val nr = r + dr; val nc = c + dc
                    if (nr in 0..6 && nc in 0..6 && out.add(nr to nc)) queue.add(nr to nc)
                }
            }
        }
        return out
    }

    fun trySwap(a: Pair<Int, Int>, bPos: Pair<Int, Int>) {
        if (won || movesLeft <= 0 || animating) return
        if (bPos.first !in 0..6 || bPos.second !in 0..6) return
        if (abs(a.first - bPos.first) + abs(a.second - bPos.second) != 1) return

        animating = true
        selected = null
        hintPair = null

        scope.launch {
            // 1) Smooth 145ms swipe-swap glide!
            swapPair = a to bPos
            swapAnim.snapTo(0f)
            swapAnim.animateTo(1f, tween(145, easing = FastOutSlowInEasing))

            val cur = board.map { it.toMutableList() }
            val cellA = cur[a.first][a.second]
            val cellB = cur[bPos.first][bPos.second]
            val isColorBombSwap = cellA.special == 4 || cellB.special == 4
            cur[a.first][a.second] = cellB
            cur[bPos.first][bPos.second] = cellA

            val (initHits, _) = findMatchGroups(cur)
            if (!isColorBombSwap && initHits.isEmpty()) {
                // Smooth bounce-back spring on invalid swap (just like real Candy Crush!)
                store.playError()
                swapAnim.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
                swapPair = null
                animating = false
                return@launch
            }

            // Commit swap
            swapPair = null
            board = cur.map { it.toList() }
            movesLeft -= 1

            var mult = 1
            val rng = Random(cascadeRng++)
            var firstPassColorBomb = isColorBombSwap

            while (true) {
                val (rawHits, specialsToSpawn) = if (firstPassColorBomb) {
                    firstPassColorBomb = false
                    val targetType = if (cellA.special == 4) cellB.type else cellA.type
                    val bombHits = mutableSetOf(a, bPos)
                    for (r in 0..6) for (c in 0..6) {
                        if (cur[r][c].type == targetType) bombHits += (r to c)
                    }
                    bombHits to emptyList<Triple<Int, Int, Int>>()
                } else {
                    findMatchGroups(cur)
                }

                if (rawHits.isEmpty()) break
                val hits = expandSpecialHits(cur, rawHits)

                // Spawn juicy burst particles at every matched candy!
                val burst = buildList {
                    hits.forEach { (r, c) ->
                        val col = candyPalette[cur[r][c].type.coerceIn(0, 5)]
                        addAll(spawnJuiceBurst((c + 0.5f) / 7f, (r + 0.5f) / 7f, col, count = 6, speed = 0.015f, seed = r * 31 + c * 17 + mult * 7))
                    }
                }
                particles = (particles + burst).takeLast(120)

                val pts = hits.size * 30 * mult
                score += pts
                val (praiseWord, praiseLabel) = when {
                    mult >= 4 || hits.size >= 7 -> "Divine!" to "DIVINE! ${mult}×  +$pts"
                    mult == 3 || hits.size >= 5 -> "Delicious!" to "DELICIOUS! ${mult}×  +$pts"
                    mult == 2 || hits.size == 4 -> "Tasty!" to "TASTY! ${mult}×  +$pts"
                    else -> "Sweet!" to "SWEET!  +$pts"
                }
                comboPraise = praiseLabel
                store.playCandyCascade(mult - 1)
                store.speakPraise(praiseWord)

                // 30ms tactile impact hit-stop followed by squash-and-stretch pop burst!
                poppingCells = hits
                popAnim.snapTo(0f)
                delay(30L)
                popAnim.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
                beamFlashRow = null
                beamFlashCol = null
                poppingCells = emptySet()

                // Spawn earned Striped / Wrapped / Color Swirl specials before clearing!
                val spawnLookup = specialsToSpawn.associate { (sr, sc, sp) -> (sr to sc) to sp }
                for ((r, c) in hits) {
                    val sp = spawnLookup[r to c]
                    if (sp != null) {
                        cur[r][c] = CandyCell(nextUid(), cur[r][c].type, sp)
                    } else {
                        cur[r][c] = CandyCell(-1L, -1, 0)
                    }
                }

                // Gravity collapse with exact fromRow -> toRow drop interpolation!
                val drops = mutableMapOf<Long, CandyFallOffset>()
                for (c in 0..6) {
                    val survivors = (6 downTo 0).mapNotNull { r ->
                        cur[r][c].takeIf { it.type >= 0 }?.let { r to it }
                    }
                    var writeR = 6
                    survivors.forEach { (oldR, cell) ->
                        cur[writeR][c] = cell
                        if (oldR != writeR) drops[cell.uid] = CandyFallOffset(oldR.toFloat(), writeR.toFloat())
                        writeR--
                    }
                    var spawnAbove = -1
                    while (writeR >= 0) {
                        val fresh = CandyCell(nextUid(), rng.nextInt(numColors), 0)
                        cur[writeR][c] = fresh
                        drops[fresh.uid] = CandyFallOffset(spawnAbove.toFloat(), writeR.toFloat())
                        spawnAbove--
                        writeR--
                    }
                }

                board = cur.map { it.toList() }
                if (drops.isNotEmpty()) {
                    fallMap = drops
                    fallAnim.snapTo(0f)
                    fallAnim.animateTo(1f, tween(210, easing = FastOutSlowInEasing))
                    fallMap = emptyMap()
                }
                mult += 1
            }

            if (findValidSwap(cur) == null) board = makeBoard(level + cascadeRng)
            animating = false
            if (!won && score >= targetScore) {
                won = true
                val bonus = movesLeft * 25
                store.recordWin(GameId.GEM_CRUSH, score + bonus, "Sugar Pop Lv.$level Cleared!")
            } else if (!won && movesLeft <= 0) {
                store.recordLoss(GameId.GEM_CRUSH, "Out of Moves on Lv.$level")
            }
            delay(850L)
            comboPraise = null
        }
    }

    val latestSwap by rememberUpdatedState(::trySwap)
    val latestBoard by rememberUpdatedState(board)

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$level", "Goal" to "$score / $targetScore", "Moves" to "$movesLeft"))
        // Sleek Ruby & Gold Goal Progress Bar
        val goalPct = (score.toFloat() / targetScore.toFloat()).coerceIn(0f, 1f)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${levelProfile.tier.label} • ${numColors} Flavors",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = VaultPalette.Gold
                )
                Text(
                    "${(goalPct * 100f).toInt()}% to Clear",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    color = if (goalPct >= 1f) Color(0xFF34D399) else Color(0xFFE2E8F0)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A1432))
                    .border(1.dp, VaultPalette.Gold.copy(alpha = 0.45f), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(goalPct.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (goalPct >= 1f) listOf(Color(0xFF10B981), Color(0xFF34D399))
                                else listOf(Color(0xFFEC4899), Color(0xFFF5B041))
                            )
                        )
                )
            }
        }
        // Fixed-height praise slot so the 7x7 candy board NEVER shifts up or down!
        Box(
            modifier = Modifier.fillMaxWidth().height(30.dp),
            contentAlignment = Alignment.Center
        ) {
            if (comboPraise != null) {
                Surface(
                    shape = CircleShape,
                    color = VaultPalette.Gold.copy(alpha = 0.22f),
                    border = BorderStroke(1.2.dp, VaultPalette.Gold)
                ) {
                    Text(
                        comboPraise!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = VaultPalette.Gold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1432),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
                shadowElevation = 10.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .pointerInput(level) {
                            var startCell: Pair<Int, Int>? = null
                            var accX = 0f; var accY = 0f; var swiped = false
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val cell = size.width / 7f
                                    val c = (pos.x / cell).toInt().coerceIn(0, 6)
                                    val r = (pos.y / cell).toInt().coerceIn(0, 6)
                                    startCell = r to c
                                    accX = 0f; accY = 0f; swiped = false
                                },
                                onDrag = { ch, amt ->
                                    ch.consume()
                                    if (swiped) return@detectDragGestures
                                    val sc = startCell ?: return@detectDragGestures
                                    accX += amt.x; accY += amt.y
                                    if (abs(accX) > swipeThresholdPx || abs(accY) > swipeThresholdPx) {
                                        swiped = true
                                        val dst = if (abs(accX) > abs(accY)) {
                                            sc.first to (sc.second + if (accX > 0) 1 else -1)
                                        } else {
                                            (sc.first + if (accY > 0) 1 else -1) to sc.second
                                        }
                                        latestSwap(sc, dst)
                                    }
                                },
                                onDragEnd = { startCell = null },
                                onDragCancel = { startCell = null }
                            )
                        }
                        .pointerInput(level) {
                            detectTapGestures { pos ->
                                if (movesLeft <= 0 || animating) return@detectTapGestures
                                val cell = size.width / 7f
                                val c = (pos.x / cell).toInt().coerceIn(0, 6)
                                val r = (pos.y / cell).toInt().coerceIn(0, 6)
                                val prev = selected
                                if (prev == null) {
                                    selected = r to c; store.playTap()
                                } else if (prev == (r to c)) {
                                    selected = null
                                } else if (abs(prev.first - r) + abs(prev.second - c) == 1) {
                                    latestSwap(prev, r to c)
                                } else {
                                    selected = r to c; store.playTap()
                                }
                            }
                        }
                ) {
                    val cell = size.width / 7f
                    // Glossy checkerboard candy board cells
                    for (r in 0..6) for (c in 0..6) {
                        val isAlt = (r + c) % 2 == 0
                        val isSel = selected == (r to c)
                        val isHint = hintPair?.let { it.first == (r to c) || it.second == (r to c) } == true
                        drawRoundRect(
                            color = when {
                                isSel -> VaultPalette.Pink.copy(alpha = 0.34f)
                                isHint -> VaultPalette.Gold.copy(alpha = 0.28f)
                                isAlt -> Color(0xFF28204D)
                                else -> Color(0xFF20193F)
                            },
                            topLeft = Offset(c * cell + 2f, r * cell + 2f),
                            size = Size(cell - 4f, cell - 4f),
                            cornerRadius = CornerRadius(9f, 9f)
                        )
                        if (isSel || isHint) {
                            drawRoundRect(
                                color = if (isHint) VaultPalette.Gold else Color.White,
                                topLeft = Offset(c * cell + 2f, r * cell + 2f),
                                size = Size(cell - 4f, cell - 4f),
                                cornerRadius = CornerRadius(9f, 9f),
                                style = Stroke(2.4f)
                            )
                        }
                    }

                    // Striped laser beam flash on row/col clear!
                    beamFlashRow?.let { br ->
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.65f),
                            topLeft = Offset(0f, br * cell + cell * 0.25f),
                            size = Size(size.width, cell * 0.50f),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                    beamFlashCol?.let { bc ->
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.65f),
                            topLeft = Offset(bc * cell + cell * 0.25f, 0f),
                            size = Size(cell * 0.50f, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }

                    // Draw all 3D Sculpted Glossy Candies with real swap + gravity + pop interpolation!
                    val sp = swapPair
                    val sv = swapAnim.value
                    val fv = fallAnim.value
                    val pv = popAnim.value

                    for (r in 0..6) for (c in 0..6) {
                        val candy = board[r][c]
                        if (candy.type < 0) continue

                        var drawCol = c.toFloat()
                        var drawRow = r.toFloat()

                        if (sp != null) {
                            if (sp.first == (r to c)) {
                                drawRow = r + (sp.second.first - r) * sv
                                drawCol = c + (sp.second.second - c) * sv
                            } else if (sp.second == (r to c)) {
                                drawRow = r + (sp.first.first - r) * sv
                                drawCol = c + (sp.first.second - c) * sv
                            }
                        }

                        val isFalling = fallMap.containsKey(candy.uid)
                        fallMap[candy.uid]?.let { fall ->
                            drawRow = fall.fromRow + (fall.toRow - fall.fromRow) * fv
                        }

                        val isPop = (r to c) in poppingCells
                        val centerPt = Offset((drawCol + 0.5f) * cell, (drawRow + 0.5f) * cell)
                        val uniformScale = if (isPop) (1f + 0.24f * sin(pv * PI.toFloat())) * (1f - pv * 0.85f) else if (selected == (r to c)) 1.12f else 1f
                        // Squash-and-stretch impact frames (scaleX 1.2f, scaleY 0.82f) on match pop & gravity landing!
                        val impactFactor = when {
                            isPop && pv < 0.38f -> sin((pv / 0.38f) * PI.toFloat())
                            isFalling && fv > 0.72f -> sin(((fv - 0.72f) / 0.28f) * PI.toFloat())
                            else -> 0f
                        }
                        val sx = 1f + 0.20f * impactFactor
                        val sy = 1f - 0.18f * impactFactor
                        val alpha = if (isPop) (1f - pv).coerceIn(0f, 1f) else 1f

                        scale(scaleX = sx, scaleY = sy, pivot = centerPt) {
                            drawSculptedCandy(
                                type = candy.type,
                                special = candy.special,
                                center = centerPt,
                                cellSize = cell,
                                scale = uniformScale,
                                alpha = alpha
                            )
                        }
                    }

                    // 60fps Candy Sparkle Explosion Particles!
                    drawJuiceParticles(particles)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { hintPair = findValidSwap(board); store.playGood() },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Lightbulb, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { board = makeBoard(level + movesLeft + cascadeRng++); selected = null; hintPair = null; store.playCandyCascade(0) },
                enabled = !won && !animating && movesLeft > 0,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Shuffle", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            if (movesLeft <= 0 && score < targetScore) {
                Button(
                    onClick = { movesLeft = startingMoves; score = 0; won = false; board = makeBoard(level + 99); hintPair = null; store.playTap() },
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ==================== #3 LIQUID SORT (REAL CURVED GLASS FLASKS + ANIMATED TILT & POUR STREAM) ====================
private data class LiquidPourAnim(
    val fromIdx: Int,
    val toIdx: Int,
    val colorIdx: Int,
    val amount: Int
)

@Composable
fun LiquidSortGame(state: TopGamesUiState, store: TopGamesStore) {
    val palette = remember {
        listOf(
            0xFFEF4444, 0xFF38BDF8, 0xFF10B981, 0xFFF59E0B,
            0xFFA855F7, 0xFFEC4899, 0xFF14B8A6
        )
    }
    val sessionKey = state.gameSessionKey
    var level by remember(sessionKey) { mutableStateOf(store.statsFor(GameId.LIQUID_SORT).currentLevel.coerceAtLeast(1)) }
    val levelProfile = remember(level) { com.topgames.core.InfiniteLevelDifficulty.forLevel(level, gameNumber = 3) }
    val numColors = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> (3 + (level - 1) / 2).coerceIn(3, 4)
        com.topgames.core.DifficultyTier.MEDIUM -> 5
        com.topgames.core.DifficultyTier.HARD -> 6
        com.topgames.core.DifficultyTier.MASTER -> 7
    }

    fun buildVials(lvl: Int): List<List<Int>> {
        val prof = com.topgames.core.InfiniteLevelDifficulty.forLevel(lvl, gameNumber = 3)
        val colors = when (prof.tier) {
            com.topgames.core.DifficultyTier.EASY -> (3 + (lvl - 1) / 2).coerceIn(3, 4)
            com.topgames.core.DifficultyTier.MEDIUM -> 5
            com.topgames.core.DifficultyTier.HARD -> 6
            com.topgames.core.DifficultyTier.MASTER -> 7
        }
        val r = Random(lvl * 317 + 41)
        var filled: List<List<Int>>
        var guard = 0
        do {
            val pool = (0 until colors).flatMap { c -> List(4) { c } }.shuffled(r)
            filled = (0 until colors).map { i -> pool.subList(i * 4, i * 4 + 4) }
            guard++
        } while (guard < 12 && filled.any { it.distinct().size == 1 })
        return filled + listOf(emptyList(), emptyList())
    }

    var vials by remember(level, sessionKey) { mutableStateOf(buildVials(level)) }
    var history by remember(level, sessionKey) { mutableStateOf<List<List<List<Int>>>>(emptyList()) }
    var selectedIdx by remember(level, sessionKey) { mutableStateOf<Int?>(null) }
    var moves by remember(level, sessionKey) { mutableStateOf(0) }
    var activePour by remember(level, sessionKey) { mutableStateOf<LiquidPourAnim?>(null) }
    val pourProgress = remember(level, sessionKey) { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val inf = rememberInfiniteTransition(label = "liquidWave")
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wavePhase"
    )

    val solved = activePour == null && vials.all { it.isEmpty() || (it.size == 4 && it.distinct().size == 1) }

    fun triggerAnimatedPour(from: Int, to: Int) {
        val src = vials[from]
        val dst = vials[to]
        val topColor = src.lastOrNull() ?: return
        if (dst.size >= 4 || (dst.isNotEmpty() && dst.last() != topColor)) {
            store.playError()
            selectedIdx = null
            return
        }
        var count = 0
        var idx = src.lastIndex
        while (idx >= 0 && src[idx] == topColor && dst.size + count < 4) {
            count++; idx--
        }
        if (count <= 0) return

        history = history + listOf(vials)
        selectedIdx = null
        activePour = LiquidPourAnim(from, to, topColor, count)
        store.playLiquidPour()

        scope.launch {
            pourProgress.snapTo(0f)
            pourProgress.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
            val newSrc = src.dropLast(count)
            val newDst = dst + List(count) { topColor }
            val next = vials.toMutableList().apply {
                this[from] = newSrc
                this[to] = newDst
            }
            vials = next
            moves += 1
            activePour = null
            pourProgress.snapTo(0f)
            if (next.all { it.isEmpty() || (it.size == 4 && it.distinct().size == 1) }) {
                store.recordWin(GameId.LIQUID_SORT, 150 + level * 20)
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "$level", "Flasks" to "${vials.size}", "Moves" to "$moves"))
        if (solved || activePour != null) {
            Text(
                if (solved) "All glass flasks pure & corked!" else "Pouring…",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = if (solved) VaultPalette.Emerald else VaultPalette.Sky,
                textAlign = TextAlign.Center
            )
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val rows = vials.indices.chunked(if (vials.size <= 4) 4 else if (vials.size <= 6) 3 else 4)
            Column(verticalArrangement = Arrangement.spacedBy(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                rows.forEach { rowIndices ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                        rowIndices.forEach { idx ->
                            val tube = vials[idx]
                            val sel = selectedIdx == idx
                            val pour = activePour
                            val isPourSource = pour?.fromIdx == idx
                            val isPourTarget = pour?.toIdx == idx
                            val isComplete = tube.size == 4 && tube.distinct().size == 1 && !isPourSource && !isPourTarget
                            val pVal = pourProgress.value

                            // Smooth lift & tilt physics
                            val liftDp by animateDpAsState(
                                targetValue = when {
                                    isPourSource -> (-28).dp
                                    sel -> (-16).dp
                                    else -> 0.dp
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "lift"
                            )
                            val tiltDeg = if (isPourSource) {
                                val dir = if (pour != null && pour.toIdx >= pour.fromIdx) 1f else -1f
                                // Smooth tilt up -> hold while pouring -> return upright
                                val curve = when {
                                    pVal < 0.2f -> pVal / 0.2f
                                    pVal > 0.85f -> (1f - pVal) / 0.15f
                                    else -> 1f
                                }
                                dir * 48f * curve
                            } else 0f

                            // Liquid drain/fill interpolation during pour stream
                            val streamPhase = ((pVal - 0.15f) / 0.7f).coerceIn(0f, 1f)
                            val renderLayers: List<Pair<Int, Float>> = buildList {
                                val baseCount = if (isPourSource && pour != null) tube.size - pour.amount else tube.size
                                for (i in 0 until baseCount) add(tube[i] to 1f)
                                if (isPourSource && pour != null) {
                                    val rem = (pour.amount * (1f - streamPhase)).coerceAtLeast(0f)
                                    if (rem > 0.01f) add(pour.colorIdx to rem)
                                }
                                if (isPourTarget && pour != null) {
                                    val added = (pour.amount * streamPhase).coerceAtLeast(0f)
                                    if (added > 0.01f) add(pour.colorIdx to added)
                                }
                            }
                            val topTint = renderLayers.lastOrNull()?.let { Color(palette[it.first % palette.size]) } ?: Color(0xFF38BDF8)

                            Box(
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(172.dp)
                                    .offset(y = liftDp)
                                    .graphicsLayer { rotationZ = tiltDeg }
                                    .clickable(enabled = !solved && activePour == null) {
                                        val from = selectedIdx
                                        if (from == null) {
                                            if (tube.isNotEmpty()) { selectedIdx = idx; store.playTap() }
                                        } else if (from == idx) {
                                            selectedIdx = null
                                        } else {
                                            triggerAnimatedPour(from, idx)
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (renderLayers.isNotEmpty()) {
                                    // AGSL liquid caustic shimmer clipped tightly to curved U-bottom glass interior
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(start = 11.dp, end = 11.dp, top = 22.dp, bottom = 7.dp)
                                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 24.dp, bottomEnd = 24.dp))
                                            .agslLiquidWave(timeSec = wavePhase, tint = topTint, amplitude = if (isPourTarget) 0.022f else 0.012f)
                                    )
                                }
                                Canvas(Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val rimY = h * 0.12f
                                    val tubeLeft = w * 0.16f
                                    val tubeRight = w * 0.84f
                                    val tubeW = tubeRight - tubeLeft
                                    val bottomR = tubeW / 2f
                                    val bodyBottomY = h - 6f

                                    // Real curved U-bottom glass flask path
                                    val glassPath = Path().apply {
                                        moveTo(tubeLeft, rimY)
                                        lineTo(tubeLeft, bodyBottomY - bottomR)
                                        arcTo(
                                            rect = Rect(tubeLeft, bodyBottomY - 2f * bottomR, tubeRight, bodyBottomY),
                                            startAngleDegrees = 180f,
                                            sweepAngleDegrees = -180f,
                                            forceMoveTo = false
                                        )
                                        lineTo(tubeRight, rimY)
                                        close()
                                    }

                                    // Subtle frosted glass backdrop
                                    drawPath(glassPath, color = Color.White.copy(alpha = 0.08f))

                                    // Clip continuous flowing liquid inside curved glass flask!
                                    clipPath(glassPath) {
                                        val liquidAreaH = (bodyBottomY - rimY) * 0.86f
                                        val unitH = liquidAreaH / 4f
                                        var cursorY = bodyBottomY
                                        val totalUnits = renderLayers.sumOf { it.second.toDouble() }.toFloat()
                                        renderLayers.forEachIndexed { layerIdx, (cIdx, units) ->
                                            val segH = units * unitH
                                            val topY = cursorY - segH
                                            val baseCol = Color(palette[cIdx % palette.size])
                                            val isTopLayer = layerIdx == renderLayers.lastIndex
                                            val liqPath = Path().apply {
                                                moveTo(tubeLeft - 4f, cursorY + 2f)
                                                lineTo(tubeLeft - 4f, topY)
                                                if (isTopLayer && totalUnits > 0.05f) {
                                                    val amp = if (isPourTarget && streamPhase in 0.05f..0.95f) 5.5f else 2.6f
                                                    val steps = 12
                                                    for (s in 0..steps) {
                                                        val fx = s.toFloat() / steps
                                                        val x = tubeLeft + fx * tubeW
                                                        val y = topY + sin(wavePhase + fx * PI.toFloat() * 2f) * amp
                                                        lineTo(x, y)
                                                    }
                                                } else {
                                                    lineTo(tubeRight + 4f, topY)
                                                }
                                                lineTo(tubeRight + 4f, cursorY + 2f)
                                                close()
                                            }
                                            drawPath(
                                                path = liqPath,
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(baseCol.copy(alpha = 0.86f), baseCol, baseCol.copy(alpha = 0.72f)),
                                                    startX = tubeLeft,
                                                    endX = tubeRight
                                                )
                                            )
                                            // Luminous meniscus highlight on top liquid surface
                                            if (isTopLayer && totalUnits > 0.05f) {
                                                drawLine(
                                                    color = Color.White.copy(alpha = 0.45f),
                                                    start = Offset(tubeLeft + 4f, topY + 1.5f),
                                                    end = Offset(tubeRight - 4f, topY + 1.5f),
                                                    strokeWidth = 2.2f,
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                            cursorY = topY
                                        }
                                    }

                                    // Pouring stream cascading into target tube!
                                    if (isPourTarget && pour != null && streamPhase in 0.04f..0.96f) {
                                        val streamCol = Color(palette[pour.colorIdx % palette.size])
                                        val fillHeight = ((tube.size + pour.amount * streamPhase) / 4f) * (bodyBottomY - rimY) * 0.86f
                                        val splashY = bodyBottomY - fillHeight
                                        drawLine(
                                            color = streamCol,
                                            start = Offset(w * 0.5f, 0f),
                                            end = Offset(w * 0.5f, splashY),
                                            strokeWidth = 7f,
                                            cap = StrokeCap.Round
                                        )
                                        // Splash droplet glow
                                        drawCircle(Color.White.copy(alpha = 0.75f), radius = 4.5f, center = Offset(w * 0.5f, splashY))
                                        drawCircle(streamCol.copy(alpha = 0.8f), radius = 3f, center = Offset(w * 0.38f, splashY - 7f))
                                        drawCircle(streamCol.copy(alpha = 0.8f), radius = 2.8f, center = Offset(w * 0.62f, splashY - 6f))
                                    }

                                    // Crisp glass outline + flared rim + specular shine streak
                                    drawPath(
                                        glassPath,
                                        color = when {
                                            isComplete -> VaultPalette.Gold
                                            sel || isPourSource -> VaultPalette.Gold
                                            else -> Color.White.copy(alpha = 0.55f)
                                        },
                                        style = Stroke(width = if (sel || isComplete) 3.2f else 2.2f)
                                    )
                                    // Top flared glass lip
                                    drawRoundRect(
                                        color = if (sel || isComplete) VaultPalette.Gold else Color.White.copy(alpha = 0.72f),
                                        topLeft = Offset(tubeLeft - 4f, rimY - 5f),
                                        size = Size(tubeW + 8f, 6f),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                    // Vertical curved glass reflection streak
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.38f),
                                        start = Offset(tubeLeft + 6f, rimY + 12f),
                                        end = Offset(tubeLeft + 6f, bodyBottomY - bottomR - 4f),
                                        strokeWidth = 3f,
                                        cap = StrokeCap.Round
                                    )
                                    // Wooden cork & gold seal when tube is 100% pure!
                                    if (isComplete) {
                                        drawRoundRect(
                                            color = Color(0xFFD97706),
                                            topLeft = Offset(tubeLeft + 6f, rimY - 14f),
                                            size = Size(tubeW - 12f, 11f),
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .width((rowIndices.size * 76 + 18).dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))))
                            .border(1.dp, VaultPalette.Gold.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { if (history.isNotEmpty() && activePour == null) { vials = history.last(); history = history.dropLast(1); selectedIdx = null; store.playTap() } },
                enabled = history.isNotEmpty() && activePour == null,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { if (activePour == null) { vials = buildVials(level); history = emptyList(); moves = 0; selectedIdx = null } },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            if (solved) {
                Button(
                    onClick = { level += 1 },
                    modifier = Modifier.weight(1.3f).height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Next Level →", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ==================== #4 2048 CERAMIC SLIDE (PERSISTENT TILE IDS + REAL CELL-TO-CELL GLIDE + 36DP SWIPE) ====================
private data class Tile2048(
    val uid: Long,
    val value: Int,
    val fromR: Int,
    val fromC: Int,
    val r: Int,
    val c: Int,
    val merged: Boolean = false,
    val spawned: Boolean = false
)

@Composable
fun Tile2048Game(state: TopGamesUiState, store: TopGamesStore) {
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 32.dp.toPx() }
    val scope = rememberCoroutineScope()

    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.TILE_2048).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 4) }
    // Achievable escalating tile milestones: Lv.1=256 (fun ~90s win!), Lv.2=512, Lv.3=1024, Lv.4-7=2048, Lv.8+=4096!
    val targetTile = when {
        currentLevel == 1 -> 256
        currentLevel == 2 -> 512
        currentLevel == 3 -> 1024
        currentLevel <= 7 -> 2048
        else -> 4096
    }

    var resetOffset by remember(sessionKey) { mutableStateOf(0) }
    val seed = currentLevel * 100 + resetOffset + 1
    var uidSeq by remember(seed) { mutableStateOf(1L) }

    fun spawnOne(tiles: List<Tile2048>, rngSeed: Int): List<Tile2048> {
        val occupied = tiles.map { it.r to it.c }.toSet()
        val empty = buildList {
            for (r in 0..3) for (c in 0..3) if ((r to c) !in occupied) add(r to c)
        }
        if (empty.isEmpty()) return tiles
        val rng = Random(rngSeed)
        val (er, ec) = empty[rng.nextInt(empty.size)]
        val v = if (rng.nextInt(10) == 0) 4 else 2
        val id = uidSeq++
        return tiles + Tile2048(id, v, er, ec, er, ec, merged = false, spawned = true)
    }

    fun hasAnyMove(list: List<Tile2048>): Boolean {
        if (list.size < 16) return true
        val g = Array(4) { IntArray(4) }
        list.forEach { g[it.r][it.c] = it.value }
        for (r in 0..3) for (c in 0..3) {
            if (r + 1 < 4 && g[r][c] == g[r + 1][c]) return true
            if (c + 1 < 4 && g[r][c] == g[r][c + 1]) return true
        }
        return false
    }

    var tiles by remember(seed) {
        val t1 = spawnOne(emptyList(), seed * 17 + 3)
        mutableStateOf(spawnOne(t1, seed * 31 + 11))
    }
    var score by remember(seed) { mutableStateOf(0) }
    var undoStack by remember(seed) { mutableStateOf<List<Pair<List<Tile2048>, Int>>>(emptyList()) }
    var step by remember(seed) { mutableStateOf(0) }
    var wonLevel by remember(seed) { mutableStateOf(false) }
    var lostLevel by remember(seed) { mutableStateOf(false) }
    var lastGainText by remember(seed) { mutableStateOf<String?>(null) }

    val slideAnim = remember(seed) { Animatable(1f) }
    val popAnim = remember(seed) { Animatable(1f) }

    fun move(dir: Int) { // 0=L, 1=R, 2=U, 3=D
        if (wonLevel || lostLevel) return
        val grid = Array(4) { arrayOfNulls<Tile2048>(4) }
        tiles.forEach { grid[it.r][it.c] = it }

        val nextTiles = mutableListOf<Tile2048>()
        var pts = 0
        var movedAny = false

        for (k in 0..3) {
            val coords = when (dir) {
                0 -> (0..3).map { k to it }
                1 -> (3 downTo 0).map { k to it }
                2 -> (0..3).map { it to k }
                else -> (3 downTo 0).map { it to k }
            }
            val line = coords.mapNotNull { (r, c) -> grid[r][c] }
            var writeIdx = 0
            var i = 0
            while (i < line.size) {
                val (tr, tc) = coords[writeIdx]
                val a = line[i]
                if (i + 1 < line.size && a.value == line[i + 1].value) {
                    val b = line[i + 1]
                    val mergedVal = a.value * 2
                    pts += mergedVal
                    movedAny = true
                    nextTiles += Tile2048(
                        uid = uidSeq++,
                        value = mergedVal,
                        fromR = b.r,
                        fromC = b.c,
                        r = tr,
                        c = tc,
                        merged = true,
                        spawned = false
                    )
                    i += 2
                } else {
                    if (a.r != tr || a.c != tc) movedAny = true
                    nextTiles += Tile2048(
                        uid = a.uid,
                        value = a.value,
                        fromR = a.r,
                        fromC = a.c,
                        r = tr,
                        c = tc,
                        merged = false,
                        spawned = false
                    )
                    i += 1
                }
                writeIdx++
            }
        }

        if (!movedAny) {
            store.playError()
            return
        }

        val settledPrev = tiles.map { it.copy(fromR = it.r, fromC = it.c, merged = false, spawned = false) }
        undoStack = (undoStack + (settledPrev to score)).takeLast(25)
        step += 1
        val withSpawn = spawnOne(nextTiles, seed * 997 + step * 53)
        tiles = withSpawn
        score += pts
        lastGainText = if (pts > 0) "+$pts Merged!" else null
        if (pts > 0) store.playCandyCascade((pts / 16).coerceIn(0, 6)) else store.playWoodPieceThud()
        store.updateBestScore(GameId.TILE_2048, score)
        if (!wonLevel && withSpawn.any { it.value >= targetTile }) {
            wonLevel = true
            store.recordWin(GameId.TILE_2048, score, "Reached $targetTile Tile on Lv.$currentLevel!")
        } else if (!wonLevel && !hasAnyMove(withSpawn)) {
            lostLevel = true
            store.recordLoss(GameId.TILE_2048, "Board Full on Lv.$currentLevel!", "No merges left — use Undo or tap Retry!")
        }

        scope.launch {
            slideAnim.snapTo(0f)
            popAnim.snapTo(0f)
            slideAnim.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
            popAnim.animateTo(1f, tween(125, easing = FastOutSlowInEasing))
        }
    }

    fun tileColors(v: Int): Pair<Color, Color> = when (v) { // topFace to bottom3DLedge
        2 -> Color(0xFFF3ECE1) to Color(0xFFCBBFA9)
        4 -> Color(0xFFEDE0C8) to Color(0xFFC3AF8D)
        8 -> Color(0xFFF5A962) to Color(0xFFC9732B)
        16 -> Color(0xFFF5824E) to Color(0xFFC44D1B)
        32 -> Color(0xFFF6664B) to Color(0xFFB92E18)
        64 -> Color(0xFFEF4444) to Color(0xFF991B1B)
        128 -> Color(0xFFF4CE65) to Color(0xFFB88D1D)
        256 -> Color(0xFFF5B041) to Color(0xFFB4690E)
        512 -> Color(0xFF10B981) to Color(0xFF047857)
        1024 -> Color(0xFF38BDF8) to Color(0xFF0369A1)
        else -> Color(0xFF8B5CF6) to Color(0xFF5B21B6)
    }

    val latestMove by rememberUpdatedState(::move)
    val maxTileVal = tiles.maxOfOrNull { it.value } ?: 2
    val milestonePct = (kotlin.math.ln(maxTileVal.toDouble().coerceAtLeast(2.0)) / kotlin.math.ln(targetTile.toDouble())).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Goal Tile" to "$maxTileVal / $targetTile",
                "Score" to "$score",
                "Best" to "${maxOf(score, store.statsFor(GameId.TILE_2048).bestScore)}"
            )
        )
        // Live Ceramic Milestone Progress Bar
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    lastGainText ?: "Lv.$currentLevel (${levelProfile.tier.label}) • Forge a $targetTile Tile",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (lastGainText != null) VaultPalette.Gold else Color(0xFFCBD5E1)
                )
                Text(
                    "${(milestonePct * 100f).toInt()}%",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    color = VaultPalette.Gold
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF141B29))
                    .border(1.dp, VaultPalette.Gold.copy(alpha = 0.42f), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(milestonePct.coerceAtLeast(0.05f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFF34D399))))
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(seed) {
                    var sx = 0f; var sy = 0f; var triggered = false
                    detectDragGestures(
                        onDragStart = { sx = 0f; sy = 0f; triggered = false },
                        onDrag = { change, amount ->
                            change.consume()
                            if (triggered) return@detectDragGestures
                            sx += amount.x; sy += amount.y
                            if (abs(sx) >= swipeThresholdPx || abs(sy) >= swipeThresholdPx) {
                                triggered = true
                                if (abs(sx) > abs(sy)) latestMove(if (sx > 0) 1 else 0)
                                else latestMove(if (sy > 0) 3 else 2)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val side = minOf(maxWidth, maxHeight, 376.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1C2333),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.62f)),
                shadowElevation = 12.dp
            ) {
                BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
                    val gap = 8.dp
                    val cellDp = (maxWidth - gap * 3) / 4f
                    val stepDp = cellDp + gap
                    val sProg = slideAnim.value
                    val pProg = popAnim.value

                    // Recessed ceramic empty slot background grid
                    for (r in 0..3) {
                        for (c in 0..3) {
                            Box(
                                modifier = Modifier
                                    .offset(x = stepDp * c, y = stepDp * r)
                                    .size(cellDp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(Color(0xFF0E131F))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(13.dp))
                            )
                        }
                    }

                    // Smoothly Gliding 3D Extruded Ceramic Tiles!
                    tiles.forEach { t ->
                        key(t.uid) {
                            val drawC = t.fromC + (t.c - t.fromC) * sProg
                            val drawR = t.fromR + (t.r - t.fromR) * sProg
                            val tileScale = when {
                                t.spawned -> (0.35f + 0.65f * pProg).coerceIn(0.35f, 1f)
                                t.merged -> 1f + 0.16f * sin(pProg * PI.toFloat())
                                else -> 1f
                            }
                            val (faceCol, ledgeCol) = tileColors(t.value)
                            Box(
                                modifier = Modifier
                                    .offset(x = stepDp * drawC, y = stepDp * drawR)
                                    .size(cellDp)
                                    .graphicsLayer {
                                        scaleX = tileScale
                                        scaleY = tileScale
                                    }
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(ledgeCol)
                                    .padding(bottom = 4.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(11.dp),
                                    color = faceCol,
                                    shadowElevation = if (t.value >= 128) 6.dp else 2.dp,
                                    border = BorderStroke(
                                        if (t.merged) 2.dp else 1.dp,
                                        if (t.merged) Color.White else Color.White.copy(alpha = 0.35f)
                                    )
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.White.copy(alpha = 0.24f), Color.Transparent, Color.Black.copy(alpha = 0.08f))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "${t.value}",
                                            fontSize = if (t.value >= 1024) 18.sp else if (t.value >= 128) 22.sp else 26.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (t.value <= 4) Color(0xFF1E293B) else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clean gesture-first bottom bar (no cluttered arrows!)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        val (b, s) = undoStack.last()
                        tiles = b; score = s; undoStack = undoStack.dropLast(1)
                        lostLevel = false; lastGainText = null
                        store.playTap()
                    }
                },
                enabled = undoStack.isNotEmpty() && !wonLevel,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Undo Move", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { resetOffset += 1; store.playTap() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "New game", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("New Board", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #5 CROWN QUEENS (LINKEDIN QUEENS STYLE + AUTO-X HELPER + CRISP SINGLE-LINE UI) ====================
private data class QueensPuzzle(val n: Int, val regions: List<List<Int>>, val solution: List<Pair<Int, Int>>)

private val QUEENS_PUZZLES = listOf(
    QueensPuzzle(
        5,
        listOf(
            listOf(0, 0, 1, 1, 1),
            listOf(0, 2, 2, 1, 3),
            listOf(0, 2, 4, 3, 3),
            listOf(4, 2, 4, 4, 3),
            listOf(4, 4, 4, 3, 3)
        ),
        listOf(0 to 0, 1 to 3, 2 to 1, 3 to 4, 4 to 2)
    ),
    QueensPuzzle(
        6,
        listOf(
            listOf(0, 0, 0, 1, 1, 1),
            listOf(0, 2, 2, 1, 3, 1),
            listOf(2, 2, 4, 3, 3, 3),
            listOf(2, 4, 4, 4, 5, 3),
            listOf(4, 4, 5, 5, 5, 3),
            listOf(5, 5, 5, 5, 5, 5)
        ),
        listOf(0 to 1, 1 to 3, 2 to 5, 3 to 0, 4 to 2, 5 to 4)
    ),
    QueensPuzzle(
        6,
        listOf(
            listOf(0, 0, 1, 1, 2, 2),
            listOf(0, 3, 1, 2, 2, 2),
            listOf(0, 3, 3, 1, 4, 2),
            listOf(3, 3, 4, 4, 4, 5),
            listOf(3, 4, 4, 5, 5, 5),
            listOf(5, 5, 5, 5, 5, 5)
        ),
        listOf(0 to 4, 1 to 1, 2 to 3, 3 to 0, 4 to 2, 5 to 5)
    )
)

@Composable
fun CrownQueensGame(state: TopGamesUiState, store: TopGamesStore) {
    val regionColors = remember { listOf(0xFF6366F1, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF0EA5E9, 0xFFA855F7) }
    var puzzleIdx by remember { mutableStateOf(if (state.dailyModeActive) (currentEpochDay().toInt().let { abs(it) }) % QUEENS_PUZZLES.size else (store.statsFor(GameId.CROWN_QUEENS).currentLevel - 1) % QUEENS_PUZZLES.size) }
    val puz = QUEENS_PUZZLES[puzzleIdx % QUEENS_PUZZLES.size]
    // 0 = empty, 1 = X mark, 2 = Crown
    var marks by remember(puzzleIdx) { mutableStateOf(List(puz.n) { List(puz.n) { 0 } }) }
    var autoX by remember { mutableStateOf(true) }
    var solved by remember(puzzleIdx) { mutableStateOf(false) }

    val crowns = remember(marks) {
        buildList { for (r in 0 until puz.n) for (c in 0 until puz.n) if (marks[r][c] == 2) add(r to c) }
    }
    val autoBlocked = remember(crowns, autoX) {
        if (!autoX) emptySet()
        else buildSet {
            for ((cr, cc) in crowns) {
                val cReg = puz.regions[cr][cc]
                for (r in 0 until puz.n) for (c in 0 until puz.n) {
                    if (r == cr && c == cc) continue
                    if (r == cr || c == cc || puz.regions[r][c] == cReg || (abs(r - cr) <= 1 && abs(c - cc) <= 1)) {
                        add(r to c)
                    }
                }
            }
        }
    }
    val conflicts = remember(crowns) {
        val bad = mutableSetOf<Pair<Int, Int>>()
        for (i in crowns.indices) for (j in i + 1 until crowns.size) {
            val (r1, c1) = crowns[i]; val (r2, c2) = crowns[j]
            val sameRow = r1 == r2
            val sameCol = c1 == c2
            val sameRegion = puz.regions[r1][c1] == puz.regions[r2][c2]
            val touching = abs(r1 - r2) <= 1 && abs(c1 - c2) <= 1
            if (sameRow || sameCol || sameRegion || touching) {
                bad.add(r1 to c1); bad.add(r2 to c2)
            }
        }
        bad
    }

    LaunchedEffect(crowns, conflicts) {
        if (!solved && crowns.size == puz.n && conflicts.isEmpty()) {
            solved = true
            store.recordWin(GameId.CROWN_QUEENS, 220, "Crown Queens Cleared!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Grid" to "${puz.n}×${puz.n}", "Crowns" to "${crowns.size}/${puz.n}", "Conflicts" to "${conflicts.size}"))

        // Crystal-clear 3-Rule Guide Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (solved) "Solved! Every row, column & color holds 1 peaceful ♛!"
                    else "Place 1 ♛ per Row, Column & Color. Crowns cannot touch!",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = autoX,
                    onClick = { autoX = !autoX },
                    label = { Text("Auto ×", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until puz.n) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until puz.n) {
                                val reg = puz.regions[r][c]
                                val cellVal = marks[r][c]
                                val isAutoX = cellVal == 0 && (r to c) in autoBlocked
                                val isBad = (r to c) in conflicts
                                Surface(
                                    onClick = {
                                        if (solved) return@Surface
                                        val next = marks.map { it.toMutableList() }
                                        // 1st tap places Crown directly when Auto-X is on (super intuitive!), 2nd tap marks X, 3rd clears
                                        next[r][c] = if (autoX) {
                                            when (next[r][c]) {
                                                0 -> 2
                                                2 -> 1
                                                else -> 0
                                            }
                                        } else {
                                            (next[r][c] + 1) % 3
                                        }
                                        marks = next
                                        if (next[r][c] == 2) store.playGood() else store.playTap()
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(9.dp),
                                    color = Color(regionColors[reg % regionColors.size]).copy(alpha = if (cellVal == 2) 0.45f else 0.28f),
                                    border = BorderStroke(
                                        if (isBad) 2.5.dp else if (cellVal == 2) 2.dp else 1.dp,
                                        when {
                                            isBad -> VaultPalette.Coral
                                            cellVal == 2 -> VaultPalette.Gold
                                            else -> Color(regionColors[reg % regionColors.size]).copy(alpha = 0.7f)
                                        }
                                    )
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        when {
                                            cellVal == 2 -> Text("♛", fontSize = 26.sp, fontWeight = FontWeight.Black, color = if (isBad) VaultPalette.Coral else VaultPalette.Gold)
                                            cellVal == 1 -> Text("×", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            isAutoX -> Text("·", fontSize = 20.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Crisp single-line bottom action bar — zero wrapping!
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val missing = puz.solution.firstOrNull { (r, c) -> marks[r][c] != 2 }
                    if (missing != null) {
                        val next = marks.map { it.toMutableList() }
                        next[missing.first][missing.second] = 2
                        marks = next
                        store.playGood()
                    }
                },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { marks = List(puz.n) { List(puz.n) { 0 } }; solved = false },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { puzzleIdx = (puzzleIdx + 1) % QUEENS_PUZZLES.size },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Next", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #6 SUN & MOON BINARY (LINKEDIN TANGO / TAKUZU STYLE) ====================
@Composable
fun SunMoonBinaryGame(state: TopGamesUiState, store: TopGamesStore) {
    // 1 = Sun, 2 = Moon (Valid 6x6 Takuzu solution)
    val solutions = remember {
        listOf(
            listOf(
                listOf(1, 2, 1, 2, 1, 2),
                listOf(2, 1, 2, 1, 2, 1),
                listOf(1, 1, 2, 2, 1, 2),
                listOf(2, 2, 1, 1, 2, 1),
                listOf(1, 2, 2, 1, 1, 2),
                listOf(2, 1, 1, 2, 2, 1)
            ),
            listOf(
                listOf(2, 1, 1, 2, 1, 2),
                listOf(1, 2, 2, 1, 2, 1),
                listOf(2, 2, 1, 1, 2, 1),
                listOf(1, 1, 2, 2, 1, 2),
                listOf(2, 1, 2, 1, 1, 2),
                listOf(1, 2, 1, 2, 2, 1)
            )
        )
    }
    var round by remember { mutableStateOf(0) }
    val sol = solutions[round % solutions.size]
    val fixedMask = remember(round) {
        val r = Random(round * 73 + 19)
        List(6) { row -> List(6) { col -> r.nextInt(10) < 4 } }
    }
    var grid by remember(round) {
        mutableStateOf(List(6) { r -> List(6) { c -> if (fixedMask[r][c]) sol[r][c] else 0 } })
    }
    var solved by remember(round) { mutableStateOf(false) }

    fun hasThreeInRow(line: List<Int>): Boolean {
        for (i in 0..3) if (line[i] != 0 && line[i] == line[i + 1] && line[i] == line[i + 2]) return true
        return false
    }

    val errorMsg = remember(grid) {
        for (r in 0..5) {
            if (hasThreeInRow(grid[r])) return@remember "Row ${r + 1} has 3 identical icons in a row!"
            if (grid[r].count { it == 1 } > 3 || grid[r].count { it == 2 } > 3) return@remember "Row ${r + 1} needs exactly 3 Suns & 3 Moons."
        }
        for (c in 0..5) {
            val col = (0..5).map { grid[it][c] }
            if (hasThreeInRow(col)) return@remember "Column ${c + 1} has 3 identical icons in a row!"
            if (col.count { it == 1 } > 3 || col.count { it == 2 } > 3) return@remember "Column ${c + 1} needs exactly 3 Suns & 3 Moons."
        }
        null
    }

    LaunchedEffect(grid, errorMsg) {
        val full = grid.all { row -> row.all { it != 0 } }
        if (!solved && full && errorMsg == null) {
            solved = true
            store.recordWin(GameId.SUN_MOON_BINARY, 200, "Sun & Moon Balanced!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Puzzle" to "#${round + 1}", "Rule" to "3☀ & 3☾ / line", "Limit" to "Max 2 in a row"))
        Text(
            when {
                solved -> "Perfect harmonic balance!"
                errorMsg != null -> errorMsg
                else -> "Tap empty cells to cycle ☀ Sun → ☾ Moon. Locked tiles have a solid outline."
            },
            fontSize = 12.sp,
            color = when {
                solved -> VaultPalette.Emerald
                errorMsg != null -> VaultPalette.Coral
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..5) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..5) {
                                val v = grid[r][c]
                                val locked = fixedMask[r][c]
                                Surface(
                                    onClick = {
                                        if (locked || solved) return@Surface
                                        val next = grid.map { it.toMutableList() }
                                        next[r][c] = (next[r][c] + 1) % 3
                                        grid = next
                                        store.playTap()
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (locked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(if (locked) 1.5.dp else 1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        when (v) {
                                            1 -> Text("☀", fontSize = 24.sp, color = VaultPalette.Gold, fontWeight = FontWeight.Black)
                                            2 -> Text("☾", fontSize = 24.sp, color = VaultPalette.Sky, fontWeight = FontWeight.Black)
                                        }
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
                    outer@ for (r in 0..5) for (c in 0..5) if (grid[r][c] != sol[r][c]) {
                        val next = grid.map { it.toMutableList() }
                        next[r][c] = sol[r][c]
                        grid = next
                        store.playGood()
                        break@outer
                    }
                },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = { round += 1 },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Next Board", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #7 PATH ZIP (LINKEDIN ZIP STYLE CONTINUOUS FINGER-DRAG TRAIL) ====================
@Composable
fun PathZipGame(state: TopGamesUiState, store: TopGamesStore) {
    val puzzles = remember {
        listOf(
            Pair(
                mapOf((0 to 0) to 1, (0 to 4) to 2, (2 to 2) to 3, (4 to 0) to 4, (4 to 4) to 5),
                5
            ),
            Pair(
                mapOf((0 to 0) to 1, (4 to 0) to 2, (2 to 2) to 3, (0 to 4) to 4, (4 to 4) to 5),
                5
            )
        )
    }
    var round by remember { mutableStateOf(0) }
    val (anchors, maxNum) = puzzles[round % puzzles.size]
    val startCell = anchors.entries.first { it.value == 1 }.key
    var path by remember(round) { mutableStateOf(listOf(startCell)) }
    var solved by remember(round) { mutableStateOf(false) }

    fun nextRequiredAnchor(curPath: List<Pair<Int, Int>>): Int {
        var highest = 1
        curPath.forEach { cell -> anchors[cell]?.let { if (it > highest) highest = it } }
        return (highest + 1).coerceAtMost(maxNum)
    }

    fun stepToCell(cell: Pair<Int, Int>) {
        if (solved) return
        val curPath = path
        val idxInPath = curPath.indexOf(cell)
        if (idxInPath >= 0) {
            // Smoothly backtrack when finger glides back onto previous cell(s)
            if (idxInPath < curPath.lastIndex) {
                path = curPath.take(idxInPath + 1)
                store.playTap()
            }
            return
        }
        val head = curPath.last()
        val adj = abs(head.first - cell.first) + abs(head.second - cell.second) == 1
        if (!adj) return
        val anchor = anchors[cell]
        val expected = nextRequiredAnchor(curPath)
        if (anchor != null && anchor != expected) {
            store.playError()
            return
        }
        val updated = curPath + cell
        path = updated
        store.playClack()
        if (updated.size == 25 && anchor == maxNum) {
            solved = true
            store.recordWin(GameId.PATH_ZIP, 240, "Path Zip Complete!")
        }
    }

    val latestStepToCell by rememberUpdatedState(::stepToCell)

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Visited" to "${path.size}/25", "Next #" to "${nextRequiredAnchor(path)}", "Puzzle" to "#${round + 1}"))
        Text(
            if (solved) "Zip Complete! All 25 cells connected in order!"
            else "Drag your finger smoothly across tiles from #1 → #2 → #3 → #4 → #5 covering all 25 squares!",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .pointerInput(round) {
                            fun offsetToCell(off: Offset): Pair<Int, Int>? {
                                if (size.width <= 0 || size.height <= 0) return null
                                val c = ((off.x / size.width) * 5f).toInt()
                                val r = ((off.y / size.height) * 5f).toInt()
                                return if (r in 0..4 && c in 0..4) r to c else null
                            }
                            detectDragGestures(
                                onDragStart = { startOff ->
                                    offsetToCell(startOff)?.let { latestStepToCell(it) }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    offsetToCell(change.position)?.let { latestStepToCell(it) }
                                }
                            )
                        }
                ) {
                    // 5×5 Tile Grid
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0..4) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0..4) {
                                    val cell = r to c
                                    val idxInPath = path.indexOf(cell)
                                    val isHead = path.lastOrNull() == cell
                                    val anchor = anchors[cell]
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    isHead -> VaultPalette.Gold
                                                    idxInPath >= 0 -> VaultPalette.Emerald.copy(alpha = 0.38f)
                                                    anchor != null -> VaultPalette.Indigo.copy(alpha = 0.25f)
                                                    else -> MaterialTheme.colorScheme.background
                                                }
                                            )
                                            .border(
                                                if (anchor != null || isHead) 2.dp else 1.dp,
                                                if (isHead) Color.White else if (anchor != null) VaultPalette.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable(enabled = !solved) { stepToCell(cell) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (anchor != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isHead) Color(0xFF0F172A) else if (idxInPath >= 0) VaultPalette.Emerald else VaultPalette.Indigo,
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text("$anchor", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Smooth glowing trail connector line drawn over the grid!
                    Canvas(Modifier.fillMaxSize()) {
                        if (path.size >= 2) {
                            val cellW = size.width / 5f
                            val cellH = size.height / 5f
                            for (i in 0 until path.lastIndex) {
                                val (r1, c1) = path[i]
                                val (r2, c2) = path[i + 1]
                                drawLine(
                                    color = VaultPalette.Emerald,
                                    start = Offset((c1 + 0.5f) * cellW, (r1 + 0.5f) * cellH),
                                    end = Offset((c2 + 0.5f) * cellW, (r2 + 0.5f) * cellH),
                                    strokeWidth = cellW * 0.24f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { if (path.size > 1) path = path.dropLast(1) },
                enabled = path.size > 1,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { path = listOf(startCell); solved = false },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = { round += 1 },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Next", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #8 MINI 6×6 SUDOKU (REAL SUDOKU: 2×3 BOXES + SMART HIGHLIGHTS + NOTES + DIGIT COUNTS) ====================
@Composable
fun MiniSudoku6x6Game(state: TopGamesUiState, store: TopGamesStore) {
    val baseSol = remember {
        listOf(
            listOf(1, 2, 3, 4, 5, 6),
            listOf(4, 5, 6, 1, 2, 3),
            listOf(2, 3, 1, 6, 4, 5),
            listOf(5, 6, 4, 3, 1, 2),
            listOf(3, 1, 2, 5, 6, 4),
            listOf(6, 4, 5, 2, 3, 1)
        )
    }
    var level by remember { mutableStateOf(store.statsFor(GameId.MINI_SUDOKU_6X6).currentLevel) }
    val sol = remember(level) {
        val perm = (1..6).shuffled(Random(level * 41 + 9))
        baseSol.map { row -> row.map { v -> perm[v - 1] } }
    }
    val givens = remember(level) {
        val r = Random(level * 97 + 3)
        List(6) { List(6) { r.nextInt(10) < 4 } }
    }
    var grid by remember(level) { mutableStateOf(List(6) { r -> List(6) { c -> if (givens[r][c]) sol[r][c] else 0 } }) }
    var notes by remember(level) { mutableStateOf(List(6) { List(6) { emptySet<Int>() } }) }
    var undoStack by remember(level) { mutableStateOf<List<List<List<Int>>>>(emptyList()) }
    var noteMode by remember(level) { mutableStateOf(false) }
    var selCell by remember(level) { mutableStateOf<Pair<Int, Int>?>(null) }
    var mistakes by remember(level) { mutableStateOf(0) }
    var solved by remember(level) { mutableStateOf(false) }

    val selectedVal = selCell?.let { (sr, sc) -> grid[sr][sc] } ?: 0

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Mini 6×6" to "Lv.$level", "Mistakes" to "$mistakes", "Left" to "${grid.sumOf { row -> row.count { it == 0 } }}"))
        Text(
            if (solved) "Mini Sudoku Cleared!" else "Fill each Row, Column & 2×3 Box with 1–6 (no repeats). Toggle Notes for pencil marks!",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
            ) {
                Column(Modifier.fillMaxSize().padding(5.dp)) {
                    for (r in 0..5) {
                        val bottomGap = if (r == 1 || r == 3) 4.dp else 1.5.dp
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = if (r < 5) bottomGap else 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            for (c in 0..5) {
                                val rightGap = if (c == 2) 4.dp else 1.5.dp
                                val v = grid[r][c]
                                val isGiven = givens[r][c]
                                val isSel = selCell == (r to c)
                                val samePeer = selCell?.let { (sr, sc) ->
                                    sr == r || sc == c || (sr / 2 == r / 2 && sc / 3 == c / 3)
                                } == true
                                val sameNum = selectedVal != 0 && v == selectedVal
                                val wrong = v != 0 && v != sol[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(end = if (c < 5) rightGap else 0.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                isSel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                                wrong -> VaultPalette.Coral.copy(alpha = 0.24f)
                                                sameNum -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                samePeer -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                isGiven -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        )
                                        .border(
                                            if (isSel) 2.dp else 0.8.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable(enabled = !solved) {
                                            selCell = r to c
                                            store.playTap()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (v > 0) {
                                        Text(
                                            "$v",
                                            fontSize = 21.sp,
                                            fontWeight = if (isGiven) FontWeight.Black else FontWeight.Bold,
                                            color = when {
                                                wrong -> VaultPalette.Coral
                                                isGiven -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    } else if (notes[r][c].isNotEmpty()) {
                                        Text(
                                            notes[r][c].sorted().joinToString(" "),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Number Pad 1–6 with live remaining count badges (dims digits already placed 6×!)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..6) {
                val placedCount = grid.sumOf { row -> row.count { it == n } }
                val rem = (6 - placedCount).coerceAtLeast(0)
                Button(
                    onClick = {
                        val (r, c) = selCell ?: return@Button
                        if (givens[r][c] || solved) return@Button
                        if (noteMode) {
                            val cur = notes[r][c]
                            val nextSet = if (n in cur) cur - n else cur + n
                            notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) nextSet else s } }
                            store.playTap()
                        } else {
                            undoStack = (undoStack + listOf(grid)).takeLast(25)
                            val next = grid.map { it.toMutableList() }
                            next[r][c] = n
                            grid = next
                            notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) emptySet() else s } }
                            if (n == sol[r][c]) store.playGood() else { mistakes++; store.playError() }
                            if (next == sol) {
                                solved = true
                                store.recordWin(GameId.MINI_SUDOKU_6X6, (200 - mistakes * 15).coerceAtLeast(90))
                            }
                        }
                    },
                    enabled = rem > 0 || noteMode,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$n", fontSize = 16.sp, fontWeight = FontWeight.Black)
                        Text("$rem", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f))
                    }
                }
            }
        }

        // Action Bar: Undo, Notes, Erase, Hint / Next
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        grid = undoStack.last(); undoStack = undoStack.dropLast(1)
                    }
                },
                enabled = undoStack.isNotEmpty() && !solved,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { noteMode = !noteMode },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                border = BorderStroke(if (noteMode) 2.dp else 1.dp, if (noteMode) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text(if (noteMode) "Notes ON" else "Notes", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    val (r, c) = selCell ?: return@OutlinedButton
                    if (!givens[r][c] && !solved) {
                        val next = grid.map { it.toMutableList() }; next[r][c] = 0; grid = next
                        notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) emptySet() else s } }
                    }
                },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Erase", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = {
                    if (solved) {
                        level += 1
                    } else {
                        val target = selCell?.takeIf { (r, c) -> grid[r][c] != sol[r][c] }
                            ?: (0..5).flatMap { r -> (0..5).map { c -> r to c } }.firstOrNull { (r, c) -> grid[r][c] != sol[r][c] }
                        if (target != null) {
                            val (r, c) = target
                            val next = grid.map { it.toMutableList() }; next[r][c] = sol[r][c]; grid = next
                            selCell = target; store.playGood()
                            if (next == sol) { solved = true; store.recordWin(GameId.MINI_SUDOKU_6X6, 160) }
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text(if (solved) "Next" else "Hint", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #9 FIVE-LETTER GUESS (WORDLE-STYLE OFFLINE) ====================
private val FIVE_LETTER_WORDS = listOf(
    "PLANE", "CLOUD", "BRAIN", "CHESS", "CROWN", "SPARK", "LIGHT", "TRAIN", "OCEAN", "RIVER",
    "STONE", "FLAME", "STORM", "EARTH", "PEARL", "QUEST", "SWIFT", "MAGIC", "PRISM", "SOLAR",
    "LUNAR", "COMET", "ORBIT", "DRIFT", "FROST", "BLOOM", "CEDAR", "MAPLE", "TIGER", "EAGLE",
    "WHALE", "SHARK", "ZEBRA", "PANDA", "KOALA", "OTTER", "ROBIN", "CRANE", "BRAVE", "SMART",
    "CLEAN", "FRESH", "QUIET", "CALM", "PEACE", "SMILE", "LAUGH", "DREAM", "HEART", "WORLD",
    "GLOBE", "ATLAS", "COMPASS".take(5), "TRAIL", "PILOT", "CABIN", "WINGS", "TRACK", "BOARD", "SCORE"
).filter { it.length == 5 }.distinct()

@Composable
fun FiveLetterGuessGame(state: TopGamesUiState, store: TopGamesStore) {
    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.FIVE_LETTER_GUESS).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 9) }
    val round = remember(sessionKey, state.dailyModeActive) {
        if (state.dailyModeActive) abs(currentEpochDay().toInt()) % FIVE_LETTER_WORDS.size
        else ((currentLevel - 1) * 7 + 3) % FIVE_LETTER_WORDS.size
    }
    val secret = FIVE_LETTER_WORDS[round]
    var guesses by remember(sessionKey) { mutableStateOf<List<String>>(emptyList()) }
    var current by remember(sessionKey) { mutableStateOf("") }
    var hintedIndices by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var outcomeRecorded by remember(sessionKey) { mutableStateOf(false) }
    val won = guesses.any { it == secret }
    val lost = !won && guesses.size >= 6

    fun cellStatus(guess: String, idx: Int): Int { // 2=exact green, 1=present gold, 0=absent
        val ch = guess[idx]
        if (secret[idx] == ch) return 2
        if (ch in secret) return 1
        return 0
    }

    val clueSummary = if (hintedIndices.isNotEmpty()) {
        hintedIndices.sorted().joinToString(" • ") { "#${it + 1}=${secret[it]}" }
    } else if (won) "Solved!" else if (lost) secret else levelProfile.tier.label

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Level" to "Lv.$currentLevel",
                "Tries" to "${guesses.size}/6",
                "Clue" to clueSummary
            )
        )

        // Editorial Obsidian & Gold Board with Sequential 3D rotationX (110ms stagger) Tile Flip & 3D Ledges!
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF111827),
            border = BorderStroke(1.8.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in 0..5) {
                    val word = guesses.getOrNull(row) ?: if (row == guesses.size) current else ""
                    val submitted = row < guesses.size
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (col in 0..4) {
                            val ch = word.getOrNull(col)?.toString() ?: ""
                            val isHintGhost = !submitted && row == guesses.size && ch.isEmpty() && col in hintedIndices
                            val flipDeg by animateFloatAsState(
                                targetValue = if (submitted) 180f else 0f,
                                animationSpec = tween(durationMillis = 340, delayMillis = col * 110, easing = FastOutSlowInEasing),
                                label = "wordFlip_${row}_${col}"
                            )
                            val revealed = submitted && flipDeg >= 90f
                            val bg = if (revealed) {
                                when (cellStatus(word, col)) {
                                    2 -> Color(0xFF15803D) // Emerald Exact
                                    1 -> Color(0xFFD97706) // Amber Present
                                    else -> Color(0xFF334155) // Slate Absent
                                }
                            } else Color(0xFF1E293B)
                            val ledge = if (revealed) {
                                when (cellStatus(word, col)) {
                                    2 -> Color(0xFF0E5328)
                                    1 -> Color(0xFF92400E)
                                    else -> Color(0xFF1E293B)
                                }
                            } else Color(0xFF0B111E)

                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer {
                                        rotationX = if (flipDeg <= 90f) flipDeg else flipDeg - 180f
                                        cameraDistance = 12f * density
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ledge)
                                    .padding(bottom = 3.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(9.dp),
                                    color = bg,
                                    border = BorderStroke(
                                        if ((ch.isNotEmpty() && !revealed) || isHintGhost) 2.dp else 1.3.dp,
                                        when {
                                            revealed -> Color.White.copy(alpha = 0.26f)
                                            isHintGhost -> VaultPalette.Gold
                                            ch.isNotEmpty() -> VaultPalette.Gold.copy(alpha = 0.85f)
                                            else -> Color(0xFF475569)
                                        }
                                    ),
                                    shadowElevation = if (revealed) 5.dp else 2.dp
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (ch.isNotEmpty()) ch else if (isHintGhost) "${secret[col]}" else "",
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isHintGhost) VaultPalette.Gold.copy(alpha = 0.78f) else Color(0xFFF8FAFC)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Always-Available Smart Hint Bar (Reveals next unsolved letter anytime player is stuck!)
        val unhintedRemaining = (0..4).count { idx -> idx !in hintedIndices && guesses.none { g -> g[idx] == secret[idx] } }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (hintedIndices.isNotEmpty()) "Gold Clues: $clueSummary"
                else "Green = exact • Gold = in word • Tap Hint anytime",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (hintedIndices.isNotEmpty()) VaultPalette.Gold else Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            OutlinedButton(
                onClick = {
                    val alreadySolved = (0..4).filter { idx -> guesses.any { g -> g[idx] == secret[idx] } }.toSet()
                    val candidate = (0..4).firstOrNull { it !in alreadySolved && it !in hintedIndices }
                        ?: (0..4).firstOrNull { it !in hintedIndices }
                    if (candidate != null) {
                        hintedIndices = hintedIndices + candidate
                        store.playGood()
                    }
                },
                enabled = unhintedRemaining > 0 && !won && !lost,
                border = BorderStroke(1.2.dp, if (unhintedRemaining > 0 && !won && !lost) VaultPalette.Gold else Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.height(30.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Lightbulb, null, modifier = Modifier.size(13.dp), tint = VaultPalette.Gold)
                Spacer(Modifier.width(4.dp))
                Text(
                    if (hintedIndices.isEmpty()) "Hint" else "Next Hint",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = VaultPalette.Gold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Crisp Sculpted QWERTY Offline Keyboard
        val keyRows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            keyRows.forEachIndexed { rIdx, keys ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rIdx == 2) {
                        Surface(
                            onClick = {
                                if (!won && !lost && current.length == 5) {
                                    val next = guesses + current
                                    guesses = next
                                    if (current == secret && !outcomeRecorded) {
                                        outcomeRecorded = true
                                        val pts = (7 - next.size) * 80 + currentLevel * 20
                                        store.recordWin(GameId.FIVE_LETTER_GUESS, pts, "Cracked \"$secret\" on Lv.$currentLevel!")
                                    } else if (next.size >= 6 && !outcomeRecorded) {
                                        outcomeRecorded = true
                                        store.recordLoss(GameId.FIVE_LETTER_GUESS, "Word was $secret!", "So close — tap Try Again for a fresh word!")
                                    } else {
                                        store.playWoodPieceThud()
                                    }
                                    current = ""
                                } else store.playError()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = VaultPalette.Emerald,
                            modifier = Modifier.height(40.dp)
                        ) { Box(Modifier.fillMaxHeight().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { Text("ENTER", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White) } }
                    }
                    keys.forEach { k ->
                        val bestState = guesses.flatMap { g -> g.mapIndexedNotNull { i, ch -> if (ch == k) cellStatus(g, i) else null } }.maxOrNull() ?: -1
                        val keyBg = when (bestState) {
                            2 -> VaultPalette.Emerald
                            1 -> VaultPalette.Gold
                            0 -> Color(0xFF334155)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Surface(
                            onClick = { if (!won && !lost && current.length < 5) { current += k; store.playTap() } },
                            shape = RoundedCornerShape(8.dp),
                            color = keyBg,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.width(30.dp).height(40.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("$k", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (bestState >= 0) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    if (rIdx == 2) {
                        Surface(
                            onClick = { if (current.isNotEmpty()) current = current.dropLast(1) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.height(40.dp)
                        ) { Box(Modifier.fillMaxHeight().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { Text("⌫", fontSize = 14.sp, fontWeight = FontWeight.Black) } }
                    }
                }
            }
        }
    }
}

// ==================== #10 WORD LINKS 4×4 (CONNECTIONS STYLE) ====================
private data class LinkGroup(val title: String, val words: List<String>, val colorHex: Long)

private val WORD_LINK_BOARDS = listOf(
    listOf(
        LinkGroup("CHESS PIECES", listOf("ROOK", "KNIGHT", "BISHOP", "QUEEN"), 0xFFF59E0B),
        LinkGroup("FLIGHT ESSENTIALS", listOf("PASSPORT", "TICKET", "WINDOW", "PILLOW"), 0xFF10B981),
        LinkGroup("PLANETS", listOf("MARS", "VENUS", "SATURN", "MERCURY"), 0xFF3B82F6),
        LinkGroup("THINGS WITH KEYS", listOf("PIANO", "LOCK", "MAP", "LAPTOP"), 0xFFA855F7)
    ),
    listOf(
        LinkGroup("COFFEE DRINKS", listOf("LATTE", "MOCHA", "ESPRESSO", "FLAT WHITE"), 0xFFF59E0B),
        LinkGroup("CARD SUITS", listOf("HEARTS", "SPADES", "CLUBS", "DIAMONDS"), 0xFF10B981),
        LinkGroup("LONDON LANDMARKS", listOf("SOHO", "THAMES", "HYDE", "TOWER"), 0xFF3B82F6),
        LinkGroup("PRECIOUS STONES", listOf("RUBY", "OPAL", "JADE", "AMBER"), 0xFFA855F7)
    )
)

@Composable
fun WordLinks4x4Game(state: TopGamesUiState, store: TopGamesStore) {
    var boardIdx by remember { mutableStateOf(0) }
    val groups = WORD_LINK_BOARDS[boardIdx % WORD_LINK_BOARDS.size]
    var solvedGroups by remember(boardIdx) { mutableStateOf<List<LinkGroup>>(emptyList()) }
    var selected by remember(boardIdx) { mutableStateOf<Set<String>>(emptySet()) }
    var mistakesLeft by remember(boardIdx) { mutableStateOf(4) }
    val remainingWords = remember(boardIdx, solvedGroups) {
        val solvedSet = solvedGroups.flatMap { it.words }.toSet()
        groups.flatMap { it.words }.filterNot { it in solvedSet }.shuffled(Random(boardIdx * 47 + 11))
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Groups" to "${solvedGroups.size}/4", "Mistakes Left" to "$mistakesLeft", "Board" to "#${boardIdx + 1}"))

        solvedGroups.forEach { grp ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(grp.colorHex).copy(alpha = 0.24f),
                border = BorderStroke(1.5.dp, Color(grp.colorHex))
            ) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(grp.title, fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(grp.colorHex))
                    Text(grp.words.joinToString(" • "), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            remainingWords.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { word ->
                        val isSel = word in selected
                        Surface(
                            onClick = {
                                if (mistakesLeft <= 0) return@Surface
                                selected = if (isSel) selected - word else if (selected.size < 4) selected + word else selected
                                store.playTap()
                            },
                            modifier = Modifier.weight(1f).height(62.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color.White else MaterialTheme.colorScheme.outline)
                        ) {
                            Box(Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
                                Text(word, fontSize = 11.5.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { selected = emptySet() }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Deselect", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    if (selected.size != 4) return@Button
                    val match = groups.firstOrNull { g -> g !in solvedGroups && g.words.toSet() == selected }
                    if (match != null) {
                        solvedGroups = solvedGroups + match
                        selected = emptySet()
                        store.playGood()
                        if (solvedGroups.size == 4) {
                            store.recordWin(GameId.WORD_LINKS_4X4, 250, "All 4 Connections Found!")
                        }
                    } else {
                        val oneAway = groups.any { g -> g !in solvedGroups && g.words.count { it in selected } == 3 }
                        mistakesLeft = (mistakesLeft - 1).coerceAtLeast(0)
                        store.playError()
                        store.showToast(if (oneAway) "One away! Try swapping 1 word." else "Not a group — $mistakesLeft tries left")
                        selected = emptySet()
                    }
                },
                enabled = selected.size == 4 && mistakesLeft > 0,
                modifier = Modifier.weight(1.3f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Submit 4 Words", fontWeight = FontWeight.Black) }
            if (solvedGroups.size == 4 || mistakesLeft == 0) {
                Button(onClick = { boardIdx = (boardIdx + 1) % WORD_LINK_BOARDS.size }, modifier = Modifier.height(46.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Next →", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
