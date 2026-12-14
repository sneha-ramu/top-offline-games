package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlin.math.abs
import kotlin.random.Random

// ==================== #1 BLOCK CLEAR 8×8 (BLOCK BLAST / WOODOKU STYLE) ====================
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
    var seed by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 101) }
    var grid by remember(seed) { mutableStateOf(List(8) { List(8) { 0L } }) }
    var rngCounter by remember(seed) { mutableStateOf(0) }
    fun dealThree(base: Int): List<BlockShape?> {
        val r = Random(seed * 97 + base * 31)
        return List(3) { BLOCK_SHAPES[r.nextInt(BLOCK_SHAPES.size)] }
    }
    var tray by remember(seed) { mutableStateOf(dealThree(0)) }
    var selectedSlot by remember(seed) { mutableStateOf(0) }
    var score by remember(seed) { mutableStateOf(0) }
    var combo by remember(seed) { mutableStateOf(0) }
    var gameOver by remember(seed) { mutableStateOf(false) }

    fun canPlace(board: List<List<Long>>, shape: BlockShape, r0: Int, c0: Int): Boolean =
        shape.cells.all { (dr, dc) ->
            val r = r0 + dr; val c = c0 + dc
            r in 0..7 && c in 0..7 && board[r][c] == 0L
        }

    fun anyMoveLeft(board: List<List<Long>>, pieces: List<BlockShape?>): Boolean =
        pieces.filterNotNull().any { sh ->
            (0..7).any { r -> (0..7).any { c -> canPlace(board, sh, r, c) } }
        }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Score" to "$score",
                "Combo" to if (combo > 1) "${combo}×" else "1×",
                "Best" to "${maxOf(score, store.statsFor(GameId.BLOCK_CLEAR).bestScore)}"
            )
        )
        Text(
            if (gameOver) "No moves left! Final Score: $score"
            else "Select a block below, then tap any open cell on the 8×8 board to place.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (gameOver) VaultPalette.Coral else MaterialTheme.colorScheme.onSurfaceVariant,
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
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0..7) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0..7) {
                                val colVal = grid[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (colVal != 0L) Color(colVal) else MaterialTheme.colorScheme.background)
                                        .border(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .clickable(enabled = !gameOver) {
                                            val piece = tray.getOrNull(selectedSlot) ?: return@clickable
                                            if (!canPlace(grid, piece, r, c)) {
                                                store.playError()
                                                return@clickable
                                            }
                                            val next = grid.map { it.toMutableList() }
                                            piece.cells.forEach { (dr, dc) -> next[r + dr][c + dc] = piece.colorHex }
                                            val fullRows = (0..7).filter { rr -> next[rr].all { it != 0L } }
                                            val fullCols = (0..7).filter { cc -> (0..7).all { rr -> next[rr][cc] != 0L } }
                                            fullRows.forEach { rr -> for (cc in 0..7) next[rr][cc] = 0L }
                                            fullCols.forEach { cc -> for (rr in 0..7) next[rr][cc] = 0L }
                                            val lines = fullRows.size + fullCols.size
                                            val gained = piece.cells.size * 10 + lines * lines * 120
                                            score += gained
                                            combo = if (lines > 0) combo + 1 else 0
                                            if (lines > 0) store.playGood() else store.playClack()
                                            store.updateBestScore(GameId.BLOCK_CLEAR, score)
                                            if (score >= 1000 && score - gained < 1000) {
                                                store.recordWin(GameId.BLOCK_CLEAR, score, "1,000+ Block Clear Milestone!")
                                            }
                                            grid = next
                                            val nextTray = tray.toMutableList().apply { this[selectedSlot] = null }
                                            val finalTray = if (nextTray.all { it == null }) {
                                                rngCounter += 1
                                                dealThree(rngCounter)
                                            } else nextTray
                                            tray = finalTray
                                            selectedSlot = finalTray.indexOfFirst { it != null }.coerceAtLeast(0)
                                            if (!anyMoveLeft(next, finalTray)) {
                                                gameOver = true
                                                store.updateBestScore(GameId.BLOCK_CLEAR, score)
                                            }
                                        }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3-Piece Polyomino Tray + New Game
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            tray.forEachIndexed { idx, piece ->
                val sel = idx == selectedSlot && piece != null
                Surface(
                    onClick = { if (piece != null) { selectedSlot = idx; store.playTap() } },
                    modifier = Modifier.weight(1f).height(76.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline)
                ) {
                    Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                        if (piece != null) {
                            val maxR = piece.cells.maxOf { it.first } + 1
                            val maxC = piece.cells.maxOf { it.second } + 1
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                for (pr in 0 until maxR) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        for (pc in 0 until maxC) {
                                            val filled = (pr to pc) in piece.cells
                                            Box(
                                                Modifier.size(13.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(if (filled) Color(piece.colorHex) else Color.Transparent)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text("Placed", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { seed += 1; store.playTap() },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(76.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Restart")
            }
        }
    }
}

// ==================== #2 GEM CRUSH MATCH-3 (CANDY CRUSH STYLE) ====================
@Composable
fun GemCrushMatch3Game(state: TopGamesUiState, store: TopGamesStore) {
    val gemColors = remember { listOf(0xFFEF4444, 0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFA855F7, 0xFFEC4899) }
    val gemGlyphs = remember { listOf("◆", "●", "▲", "★", "■", "♥") }
    var level by remember { mutableStateOf(store.statsFor(GameId.GEM_CRUSH).currentLevel) }
    val targetScore = 450 + level * 150
    var movesLeft by remember(level) { mutableStateOf(20) }
    var score by remember(level) { mutableStateOf(0) }
    var selected by remember(level) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun makeBoard(seedVal: Int): List<List<Int>> {
        val r = Random(seedVal * 131 + 7)
        val b = MutableList(7) { MutableList(7) { 0 } }
        for (row in 0..6) for (col in 0..6) {
            var g = r.nextInt(gemColors.size)
            while ((col >= 2 && b[row][col - 1] == g && b[row][col - 2] == g) ||
                (row >= 2 && b[row - 1][col] == g && b[row - 2][col] == g)
            ) g = (g + 1) % gemColors.size
            b[row][col] = g
        }
        return b
    }

    var board by remember(level) { mutableStateOf(makeBoard(level)) }
    var cascadeRng by remember(level) { mutableStateOf(level * 913 + 17) }

    fun findMatches(b: List<List<Int>>): Set<Pair<Int, Int>> {
        val hits = mutableSetOf<Pair<Int, Int>>()
        for (r in 0..6) {
            var c = 0
            while (c < 7) {
                var end = c + 1
                while (end < 7 && b[r][end] == b[r][c]) end++
                if (end - c >= 3) for (k in c until end) hits.add(r to k)
                c = end
            }
        }
        for (c in 0..6) {
            var r = 0
            while (r < 7) {
                var end = r + 1
                while (end < 7 && b[end][c] == b[r][c]) end++
                if (end - r >= 3) for (k in r until end) hits.add(k to c)
                r = end
            }
        }
        return hits
    }

    fun resolveCascades(initial: List<MutableList<Int>>): Pair<List<List<Int>>, Int> {
        var gained = 0
        var mult = 1
        val rng = Random(cascadeRng++)
        while (true) {
            val hits = findMatches(initial)
            if (hits.isEmpty()) break
            gained += hits.size * 25 * mult
            mult += 1
            for ((r, c) in hits) initial[r][c] = -1
            for (c in 0..6) {
                val kept = (6 downTo 0).mapNotNull { r -> initial[r][c].takeIf { it >= 0 } }
                var idx = 6
                kept.forEach { initial[idx--][c] = it }
                while (idx >= 0) initial[idx--][c] = rng.nextInt(gemColors.size)
            }
        }
        return initial to gained
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "$level", "Score" to "$score / $targetScore", "Moves" to "$movesLeft"))
        LinearProgressIndicator(
            progress = { (score.toFloat() / targetScore).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            color = VaultPalette.Pink
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..6) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..6) {
                                val gIdx = board[r][c]
                                val isSel = selected == (r to c)
                                Surface(
                                    onClick = {
                                        if (movesLeft <= 0) return@Surface
                                        val prev = selected
                                        if (prev == null) {
                                            selected = r to c
                                            store.playTap()
                                        } else if (prev == (r to c)) {
                                            selected = null
                                        } else if (abs(prev.first - r) + abs(prev.second - c) == 1) {
                                            val copy = board.map { it.toMutableList() }
                                            val tmp = copy[prev.first][prev.second]
                                            copy[prev.first][prev.second] = copy[r][c]
                                            copy[r][c] = tmp
                                            if (findMatches(copy).isNotEmpty()) {
                                                val (resolved, pts) = resolveCascades(copy)
                                                board = resolved
                                                score += pts
                                                movesLeft -= 1
                                                selected = null
                                                store.playGood()
                                                if (score >= targetScore) {
                                                    store.recordWin(GameId.GEM_CRUSH, score, "Gem Crush Lv.$level Cleared!")
                                                    level += 1
                                                }
                                            } else {
                                                store.playError()
                                                selected = null
                                            }
                                        } else {
                                            selected = r to c
                                            store.playTap()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(gemColors[gIdx]).copy(alpha = if (isSel) 0.95f else 0.78f),
                                    border = BorderStroke(if (isSel) 2.5.dp else 1.dp, if (isSel) Color.White else Color.White.copy(alpha = 0.25f))
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(gemGlyphs[gIdx], fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { board = makeBoard(level + movesLeft + 1); movesLeft = 20; score = 0; selected = null }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Shuffle Board", fontWeight = FontWeight.Bold)
            }
            if (movesLeft <= 0 && score < targetScore) {
                Button(onClick = { movesLeft = 20; score = 0; board = makeBoard(level + 99) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Retry Lv.$level", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

// ==================== #3 LIQUID SORT (WATER SORT PUZZLE) ====================
@Composable
fun LiquidSortGame(state: TopGamesUiState, store: TopGamesStore) {
    val palette = remember { listOf(0xFFEF4444, 0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFA855F7, 0xFFEC4899, 0xFF06B6D4) }
    var level by remember { mutableStateOf(store.statsFor(GameId.LIQUID_SORT).currentLevel) }
    val numColors = (4 + (level - 1) / 3).coerceIn(4, 7)

    fun buildVials(lvl: Int): List<List<Int>> {
        val r = Random(lvl * 317 + 41)
        val pool = (0 until numColors).flatMap { c -> List(4) { c } }.shuffled(r)
        val filled = (0 until numColors).map { i -> pool.subList(i * 4, i * 4 + 4) }
        return filled + listOf(emptyList(), emptyList())
    }

    var vials by remember(level) { mutableStateOf(buildVials(level)) }
    var history by remember(level) { mutableStateOf<List<List<List<Int>>>>(emptyList()) }
    var selectedIdx by remember(level) { mutableStateOf<Int?>(null) }
    var moves by remember(level) { mutableStateOf(0) }

    val solved = vials.all { it.isEmpty() || (it.size == 4 && it.distinct().size == 1) }

    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "$level", "Colors" to "$numColors", "Moves" to "$moves"))
        Text(
            if (solved) "All flasks sorted cleanly! Ready for Level ${level + 1}!"
            else if (selectedIdx == null) "Tap a flask to lift its top color, then tap a target flask to pour."
            else "Selected Flask #${selectedIdx!! + 1} — tap another flask with matching top color or empty space.",
            fontSize = 12.sp, color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val rows = vials.indices.chunked(if (vials.size <= 6) 3 else 5)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                rows.forEach { rowIndices ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                        rowIndices.forEach { idx ->
                            val tube = vials[idx]
                            val sel = selectedIdx == idx
                            Surface(
                                onClick = {
                                    if (solved) return@Surface
                                    val from = selectedIdx
                                    if (from == null) {
                                        if (tube.isNotEmpty()) { selectedIdx = idx; store.playTap() }
                                    } else if (from == idx) {
                                        selectedIdx = null
                                    } else {
                                        val src = vials[from]
                                        val dst = vials[idx]
                                        val topColor = src.lastOrNull()
                                        if (topColor != null && dst.size < 4 && (dst.isEmpty() || dst.last() == topColor)) {
                                            history = history + listOf(vials)
                                            val newSrc = src.toMutableList()
                                            val newDst = dst.toMutableList()
                                            while (newSrc.isNotEmpty() && newSrc.last() == topColor && newDst.size < 4) {
                                                newDst.add(newSrc.removeAt(newSrc.lastIndex))
                                            }
                                            val next = vials.toMutableList()
                                            next[from] = newSrc
                                            next[idx] = newDst
                                            vials = next
                                            moves += 1
                                            selectedIdx = null
                                            store.playGood()
                                            if (next.all { it.isEmpty() || (it.size == 4 && it.distinct().size == 1) }) {
                                                store.recordWin(GameId.LIQUID_SORT, 150 + level * 20)
                                            }
                                        } else {
                                            store.playError()
                                            selectedIdx = null
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp, topStart = 8.dp, topEnd = 8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(if (sel) 3.dp else 1.5.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.width(56.dp).height(152.dp).offset(y = if (sel) (-10).dp else 0.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    for (layer in 3 downTo 0) {
                                        val cIdx = tube.getOrNull(layer)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .padding(vertical = 1.dp)
                                                .clip(RoundedCornerShape(if (layer == 0) 14.dp else 5.dp))
                                                .background(if (cIdx != null) Color(palette[cIdx % palette.size]) else Color.Transparent)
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
                onClick = { if (history.isNotEmpty()) { vials = history.last(); history = history.dropLast(1); selectedIdx = null; store.playTap() } },
                enabled = history.isNotEmpty(),
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Undo", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { vials = buildVials(level); history = emptyList(); moves = 0; selectedIdx = null }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Reset", fontWeight = FontWeight.Bold)
            }
            if (solved) {
                Button(onClick = { level += 1 }, modifier = Modifier.weight(1.3f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Next Level →", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

// ==================== #4 2048 TILE MERGE ====================
@Composable
fun Tile2048Game(state: TopGamesUiState, store: TopGamesStore) {
    fun spawnTile(b: List<Int>, seed: Int): List<Int> {
        val empty = b.indices.filter { b[it] == 0 }
        if (empty.isEmpty()) return b
        val r = Random(seed)
        val pos = empty[r.nextInt(empty.size)]
        return b.toMutableList().apply { this[pos] = if (r.nextInt(10) == 0) 4 else 2 }
    }

    var seed by remember { mutableStateOf(1) }
    var board by remember(seed) { mutableStateOf(spawnTile(spawnTile(List(16) { 0 }, seed * 17), seed * 31)) }
    var score by remember(seed) { mutableStateOf(0) }
    var undoStack by remember(seed) { mutableStateOf<List<Pair<List<Int>, Int>>>(emptyList()) }
    var step by remember(seed) { mutableStateOf(0) }
    var won2048 by remember(seed) { mutableStateOf(false) }

    fun slideLine(line: List<Int>): Pair<List<Int>, Int> {
        val nz = line.filter { it != 0 }.toMutableList()
        var pts = 0
        val out = mutableListOf<Int>()
        var i = 0
        while (i < nz.size) {
            if (i + 1 < nz.size && nz[i] == nz[i + 1]) {
                val merged = nz[i] * 2
                out.add(merged)
                pts += merged
                i += 2
            } else {
                out.add(nz[i])
                i += 1
            }
        }
        while (out.size < 4) out.add(0)
        return out to pts
    }

    fun move(dir: Int) { // 0=L, 1=R, 2=U, 3=D
        val next = board.toMutableList()
        var pts = 0
        for (k in 0..3) {
            val indices = when (dir) {
                0 -> (0..3).map { k * 4 + it }
                1 -> (3 downTo 0).map { k * 4 + it }
                2 -> (0..3).map { it * 4 + k }
                else -> (3 downTo 0).map { it * 4 + k }
            }
            val (slid, g) = slideLine(indices.map { board[it] })
            pts += g
            indices.forEachIndexed { idx, cellIdx -> next[cellIdx] = slid[idx] }
        }
        if (next != board) {
            undoStack = (undoStack + (board to score)).takeLast(25)
            step += 1
            board = spawnTile(next, seed * 997 + step * 53)
            score += pts
            if (pts > 0) store.playGood() else store.playClack()
            store.updateBestScore(GameId.TILE_2048, score)
            if (!won2048 && board.any { it >= 2048 }) {
                won2048 = true
                store.recordWin(GameId.TILE_2048, score, "You Reached 2048!")
            }
        } else {
            store.playError()
        }
    }

    fun tileColor(v: Int): Color = when (v) {
        0 -> Color(0xFF1E293B).copy(alpha = 0.22f)
        2 -> Color(0xFFE2E8F0)
        4 -> Color(0xFFCBD5E1)
        8 -> Color(0xFFFDBA74)
        16 -> Color(0xFFFB923C)
        32 -> Color(0xFFF87171)
        64 -> Color(0xFFEF4444)
        128 -> Color(0xFFFDE047)
        256 -> Color(0xFFFACC15)
        512 -> Color(0xFFEAB308)
        1024 -> Color(0xFF34D399)
        else -> Color(0xFF6366F1)
    }

    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Max Tile" to "${board.maxOrNull() ?: 2}", "Best" to "${maxOf(score, store.statsFor(GameId.TILE_2048).bestScore)}"))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(board) {
                    detectDragGestures(
                        onDragStart = { dragX = 0f; dragY = 0f },
                        onDragEnd = {
                            if (abs(dragX) > abs(dragY) && abs(dragX) > 24f) move(if (dragX > 0) 1 else 0)
                            else if (abs(dragY) > 24f) move(if (dragY > 0) 3 else 2)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragX += amount.x; dragY += amount.y
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (r in 0..3) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            for (c in 0..3) {
                                val v = board[r * 4 + c]
                                Surface(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = tileColor(v)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (v > 0) {
                                            Text(
                                                "$v",
                                                fontSize = if (v >= 1024) 18.sp else if (v >= 128) 22.sp else 26.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (v <= 4) Color(0xFF1E293B) else Color.White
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

        // Crisp D-Pad Controls (great for both Desktop Mouse & One-Handed Phone!)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { if (undoStack.isNotEmpty()) { val (b, s) = undoStack.last(); board = b; score = s; undoStack = undoStack.dropLast(1) } }, enabled = undoStack.isNotEmpty(), shape = RoundedCornerShape(12.dp), modifier = Modifier.height(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
            }
            Button(onClick = { move(0) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(12.dp)) { Text("←", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            Button(onClick = { move(2) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(12.dp)) { Text("↑", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            Button(onClick = { move(3) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(12.dp)) { Text("↓", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            Button(onClick = { move(1) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(12.dp)) { Text("→", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            OutlinedButton(onClick = { seed += 1 }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(44.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "New game")
            }
        }
    }
}

// ==================== #5 CROWN QUEENS (LINKEDIN QUEENS STYLE) ====================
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
    var solved by remember(puzzleIdx) { mutableStateOf(false) }

    val crowns = remember(marks) {
        buildList { for (r in 0 until puz.n) for (c in 0 until puz.n) if (marks[r][c] == 2) add(r to c) }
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Grid" to "${puz.n}×${puz.n}", "Crowns" to "${crowns.size}/${puz.n}", "Conflicts" to "${conflicts.size}"))
        Text(
            if (solved) "Brilliant! Every row, column & color zone holds 1 peaceful Crown!"
            else "Tap once for × (exclude), tap twice for ♛ Crown. Crowns cannot touch — not even diagonally!",
            fontSize = 12.sp,
            color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until puz.n) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until puz.n) {
                                val reg = puz.regions[r][c]
                                val cellVal = marks[r][c]
                                val isBad = (r to c) in conflicts
                                Surface(
                                    onClick = {
                                        if (solved) return@Surface
                                        val next = marks.map { it.toMutableList() }
                                        next[r][c] = (next[r][c] + 1) % 3
                                        marks = next
                                        if (next[r][c] == 2) store.playGood() else store.playTap()
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(9.dp),
                                    color = Color(regionColors[reg % regionColors.size]).copy(alpha = 0.28f),
                                    border = BorderStroke(if (isBad) 2.5.dp else 1.dp, if (isBad) VaultPalette.Coral else Color(regionColors[reg % regionColors.size]).copy(alpha = 0.7f))
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        when (cellVal) {
                                            1 -> Text("×", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            2 -> Text("♛", fontSize = 24.sp, fontWeight = FontWeight.Black, color = if (isBad) VaultPalette.Coral else VaultPalette.Gold)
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
                    val missing = puz.solution.firstOrNull { (r, c) -> marks[r][c] != 2 }
                    if (missing != null) {
                        val next = marks.map { it.toMutableList() }
                        next[missing.first][missing.second] = 2
                        marks = next
                        store.playGood()
                    }
                },
                modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)
            ) { Text("Smart Hint", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = { marks = List(puz.n) { List(puz.n) { 0 } }; solved = false }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Clear", fontWeight = FontWeight.Bold)
            }
            Button(onClick = { puzzleIdx = (puzzleIdx + 1) % QUEENS_PUZZLES.size }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Next Board", fontWeight = FontWeight.Black)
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
                modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)
            ) { Text("Hint", fontWeight = FontWeight.Bold) }
            Button(onClick = { round += 1 }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Next Puzzle", fontWeight = FontWeight.Black)
            }
        }
    }
}

// ==================== #7 PATH ZIP (LINKEDIN ZIP STYLE HAMILTONIAN TRAIL) ====================
@Composable
fun PathZipGame(state: TopGamesUiState, store: TopGamesStore) {
    // Serpentine Hamiltonian paths on 5x5 with numbered checkpoints!
    val puzzles = remember {
        listOf(
            // Path 1: snake across rows
            Pair(
                mapOf((0 to 0) to 1, (0 to 4) to 2, (2 to 2) to 3, (4 to 0) to 4, (4 to 4) to 5),
                5
            ),
            // Path 2: vertical serpentine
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

    fun nextRequiredAnchor(): Int {
        var highest = 1
        path.forEach { cell -> anchors[cell]?.let { if (it > highest) highest = it } }
        return (highest + 1).coerceAtMost(maxNum)
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Visited" to "${path.size}/25", "Next #" to "${nextRequiredAnchor()}", "Puzzle" to "#${round + 1}"))
        Text(
            if (solved) "Zip Complete! All 25 cells connected in order!"
            else "Tap adjacent tiles to extend one unbroken trail visiting 1 → 2 → 3 → 4 → 5 across all 25 squares.",
            fontSize = 12.sp, color = if (solved) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..4) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..4) {
                                val cell = r to c
                                val idxInPath = path.indexOf(cell)
                                val isHead = path.lastOrNull() == cell
                                val anchor = anchors[cell]
                                Surface(
                                    onClick = {
                                        if (solved) return@Surface
                                        if (idxInPath >= 0 && idxInPath < path.lastIndex) {
                                            // Backtrack cleanly to tapped tile
                                            path = path.take(idxInPath + 1)
                                            store.playTap()
                                            return@Surface
                                        }
                                        val head = path.last()
                                        val adj = abs(head.first - r) + abs(head.second - c) == 1
                                        if (adj && idxInPath < 0) {
                                            val expected = nextRequiredAnchor()
                                            if (anchor != null && anchor != expected) {
                                                store.playError()
                                                return@Surface
                                            }
                                            val updated = path + cell
                                            path = updated
                                            store.playClack()
                                            if (updated.size == 25 && anchor == maxNum) {
                                                solved = true
                                                store.recordWin(GameId.PATH_ZIP, 240, "Path Zip Complete!")
                                            }
                                        } else {
                                            store.playError()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isHead -> VaultPalette.Gold
                                        idxInPath >= 0 -> VaultPalette.Emerald.copy(alpha = 0.72f)
                                        anchor != null -> VaultPalette.Indigo.copy(alpha = 0.25f)
                                        else -> MaterialTheme.colorScheme.background
                                    },
                                    border = BorderStroke(if (anchor != null) 2.dp else 1.dp, if (isHead) Color.White else MaterialTheme.colorScheme.outline)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (anchor != null) {
                                            Text("$anchor", fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (idxInPath >= 0) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface)
                                        } else if (idxInPath >= 0) {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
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
            OutlinedButton(onClick = { if (path.size > 1) path = path.dropLast(1) }, enabled = path.size > 1, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Step Back", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { path = listOf(startCell); solved = false }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Reset", fontWeight = FontWeight.Bold)
            }
            Button(onClick = { round += 1 }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Next Zip", fontWeight = FontWeight.Black)
            }
        }
    }
}

// ==================== #8 MINI 6×6 SUDOKU ====================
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
    var selCell by remember(level) { mutableStateOf<Pair<Int, Int>?>(null) }
    var solved by remember(level) { mutableStateOf(false) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Mini 6×6" to "Lv.$level", "Filled" to "${grid.sumOf { row -> row.count { it > 0 } }}/36", "Mode" to "90s Sprint"))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0..5) {
                        if (r == 2 || r == 4) HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0..5) {
                                if (c == 3) VerticalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                val v = grid[r][c]
                                val isGiven = givens[r][c]
                                val isSel = selCell == (r to c)
                                val wrong = v != 0 && v != sol[r][c]
                                Surface(
                                    onClick = { selCell = r to c; store.playTap() },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        isGiven -> MaterialTheme.colorScheme.surfaceVariant
                                        else -> MaterialTheme.colorScheme.background
                                    },
                                    border = BorderStroke(if (isSel) 2.dp else 0.8.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (v > 0) {
                                            Text(
                                                "$v",
                                                fontSize = 20.sp,
                                                fontWeight = if (isGiven) FontWeight.Black else FontWeight.Bold,
                                                color = when {
                                                    wrong -> VaultPalette.Coral
                                                    isGiven -> MaterialTheme.colorScheme.onSurface
                                                    else -> MaterialTheme.colorScheme.primary
                                                }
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

        // Number Pad 1–6 + Erase + Hint
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..6) {
                Button(
                    onClick = {
                        val (r, c) = selCell ?: return@Button
                        if (givens[r][c] || solved) return@Button
                        val next = grid.map { it.toMutableList() }
                        next[r][c] = n
                        grid = next
                        if (n == sol[r][c]) store.playGood() else store.playError()
                        if (next == sol) {
                            solved = true
                            store.recordWin(GameId.MINI_SUDOKU_6X6, 180)
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("$n", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            }
            OutlinedButton(
                onClick = {
                    val (r, c) = selCell ?: return@OutlinedButton
                    if (!givens[r][c]) {
                        val next = grid.map { it.toMutableList() }; next[r][c] = 0; grid = next
                    }
                },
                modifier = Modifier.height(46.dp), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) { Text("✕", fontWeight = FontWeight.Black) }
        }
        if (solved) {
            Button(onClick = { level += 1 }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Next Mini Sudoku →", fontWeight = FontWeight.Black)
            }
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
    var round by remember { mutableStateOf(if (state.dailyModeActive) abs(currentEpochDay().toInt()) % FIVE_LETTER_WORDS.size else 0) }
    val secret = FIVE_LETTER_WORDS[round % FIVE_LETTER_WORDS.size]
    var guesses by remember(round) { mutableStateOf<List<String>>(emptyList()) }
    var current by remember(round) { mutableStateOf("") }
    val won = guesses.any { it == secret }
    val lost = !won && guesses.size >= 6

    fun cellStatus(guess: String, idx: Int): Int { // 2=exact green, 1=present gold, 0=absent
        val ch = guess[idx]
        if (secret[idx] == ch) return 2
        if (ch in secret) return 1
        return 0
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Word" to "#${round + 1}", "Tries" to "${guesses.size}/6", "Status" to when { won -> "Solved!"; lost -> secret; else -> "Playing" }))

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            for (row in 0..5) {
                val word = guesses.getOrNull(row) ?: if (row == guesses.size) current else ""
                val submitted = row < guesses.size
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (col in 0..4) {
                        val ch = word.getOrNull(col)?.toString() ?: ""
                        val bg = if (submitted) {
                            when (cellStatus(word, col)) {
                                2 -> VaultPalette.Emerald
                                1 -> VaultPalette.Gold
                                else -> Color(0xFF334155)
                            }
                        } else MaterialTheme.colorScheme.surface
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(1.5.dp, if (submitted) Color.Transparent else MaterialTheme.colorScheme.outline)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(ch, fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (submitted) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // Crisp QWERTY Offline Keyboard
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
                                    if (current == secret) {
                                        store.recordWin(GameId.FIVE_LETTER_GUESS, (7 - next.size) * 50, "Cracked \"$secret\"!")
                                    } else store.playClack()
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

        if (won || lost) {
            Button(onClick = { round = (round + 1) % FIVE_LETTER_WORDS.size }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
                Text(if (won) "Next Word →" else "Word was $secret — Next Word →", fontWeight = FontWeight.Black)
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
