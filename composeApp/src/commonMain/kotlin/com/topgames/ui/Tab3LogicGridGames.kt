package com.topgames.ui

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.topgames.core.GameId
import com.topgames.core.InfiniteLevelDifficulty
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

// ==================== #23 CLASSIC 9×9 SUDOKU ====================
private fun generateSudoku9x9(seed: Int, cluesCount: Int = 36): Pair<List<List<Int>>, List<List<Int>>> {
    val base = listOf(
        listOf(5, 3, 4, 6, 7, 8, 9, 1, 2),
        listOf(6, 7, 2, 1, 9, 5, 3, 4, 8),
        listOf(1, 9, 8, 3, 4, 2, 5, 6, 7),
        listOf(8, 5, 9, 7, 6, 1, 4, 2, 3),
        listOf(4, 2, 6, 8, 5, 3, 7, 9, 1),
        listOf(7, 1, 3, 9, 2, 4, 8, 5, 6),
        listOf(9, 6, 1, 5, 3, 7, 2, 8, 4),
        listOf(2, 8, 7, 4, 1, 9, 6, 3, 5),
        listOf(3, 4, 5, 2, 8, 6, 1, 7, 9)
    )
    val rng = Random(seed * 73 + 19)
    val digits = (1..9).shuffled(rng)
    val rowBands = (0..2).shuffled(rng)
    val colBands = (0..2).shuffled(rng)
    val rowOrder = rowBands.flatMap { b -> (0..2).shuffled(rng).map { b * 3 + it } }
    val colOrder = colBands.flatMap { b -> (0..2).shuffled(rng).map { b * 3 + it } }
    val solution = List(9) { r ->
        List(9) { c -> digits[base[rowOrder[r]][colOrder[c]] - 1] }
    }
    val allPositions = (0 until 81).shuffled(rng)
    val keep = allPositions.take(cluesCount).toSet()
    val puzzle = List(9) { r ->
        List(9) { c -> if (r * 9 + c in keep) solution[r][c] else 0 }
    }
    return puzzle to solution
}

@Composable
fun ClassicSudoku9x9Game(state: TopGamesUiState, store: TopGamesStore) {
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.SUDOKU_CLASSIC).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 23) }
    val initialDiff = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> 0
        com.topgames.core.DifficultyTier.MEDIUM -> 1
        com.topgames.core.DifficultyTier.HARD, com.topgames.core.DifficultyTier.MASTER -> 2
    }
    var difficulty by remember(state.gameSessionKey) { mutableStateOf(initialDiff) } // 0 Easy (42), 1 Medium (35), 2 Hard/Master (28/25)
    var seed by remember(state.gameSessionKey) { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 2300 + currentLevel * 17) }
    val cluesCount = when {
        difficulty == 0 -> 42
        difficulty == 1 -> 35
        levelProfile.tier == com.topgames.core.DifficultyTier.MASTER -> 25
        else -> 28
    }
    val (fixed, solution) = remember(seed, difficulty) { generateSudoku9x9(seed, cluesCount) }
    var board by remember(seed, difficulty) { mutableStateOf(fixed.map { it.toList() }) }
    var notes by remember(seed, difficulty) { mutableStateOf(List(9) { List(9) { emptySet<Int>() } }) }
    var undoStack by remember(seed, difficulty) { mutableStateOf<List<Pair<List<List<Int>>, List<List<Set<Int>>>>>>(emptyList()) }
    var noteMode by remember(seed, difficulty) { mutableStateOf(false) }
    var paperCreamMode by remember { mutableStateOf(true) }
    var selected by remember(seed, difficulty) {
        val firstOpen = (0..8).firstNotNullOfOrNull { r -> (0..8).firstOrNull { c -> fixed[r][c] == 0 }?.let { c -> r to c } } ?: (4 to 4)
        mutableStateOf<Pair<Int, Int>?>(firstOpen)
    }
    var mistakes by remember(seed, difficulty) { mutableStateOf(0) }
    var won by remember(seed, difficulty) { mutableStateOf(false) }

    val remainingByDigit = remember(board, solution) {
        (1..9).associateWith { d ->
            val placedCorrect = (0..8).sumOf { r -> (0..8).count { c -> board[r][c] == d && solution[r][c] == d } }
            (9 - placedCorrect).coerceAtLeast(0)
        }
    }

    fun pushUndo() {
        undoStack = (undoStack + (board to notes)).takeLast(40)
    }

    val paperBg = if (paperCreamMode) Color(0xFF1E2430) else Color(0xFF090D16)
    val paperCellBg = if (paperCreamMode) Color(0xFFFFFDF8) else Color(0xFF151B26)
    val paperCrosshair = if (paperCreamMode) Color(0xFFEEE5D2) else Color(0xFF212B3E)
    val paperInk = if (paperCreamMode) Color(0xFF1E2430) else Color(0xFFF8FAFC)
    val paperUserInk = if (paperCreamMode) Color(0xFF1D4ED8) else Color(0xFF60A5FA)
    val paperGridLine = if (paperCreamMode) Color(0xFFCBBFA8) else Color(0xFF2D3A4F)
    val paperBoxLine = if (paperCreamMode) Color(0xFF1E2430) else VaultPalette.Gold.copy(alpha = 0.82f)

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Mode" to listOf("Easy", "Medium", "Hard")[difficulty],
                "Mistakes" to "$mistakes",
                "Left" to "${board.sumOf { row -> row.count { it == 0 } }}"
            )
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Easy", "Medium", "Hard").forEachIndexed { idx, label ->
                FilterChip(
                    selected = difficulty == idx,
                    onClick = { store.playTap(); difficulty = idx },
                    label = { Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                )
            }
            FilterChip(
                selected = noteMode,
                onClick = { store.playTap(); noteMode = !noteMode },
                label = { Text(if (noteMode) "Pencil ON" else "Pencil", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            )
            FilterChip(
                selected = paperCreamMode,
                onClick = { store.playTap(); paperCreamMode = !paperCreamMode },
                label = { Text(if (paperCreamMode) "Paper" else "OLED", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(14.dp),
                color = paperBg,
                border = BorderStroke(2.4.dp, paperBoxLine),
                shadowElevation = 10.dp
            ) {
                // Dark ink/gold 3×3 structural backdrop shows crisp thick dividers between the nine 3×3 blocks!
                Column(Modifier.fillMaxSize().padding(3.dp)) {
                    for (r in 0..8) {
                        val bottomGap = if (r == 2 || r == 5) 3.dp else 0.7.dp
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = if (r < 8) bottomGap else 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            for (c in 0..8) {
                                val rightGap = if (c == 2 || c == 5) 3.dp else 0.7.dp
                                val v = board[r][c]
                                val isFixed = fixed[r][c] != 0
                                val isSel = selected == (r to c)
                                val sameRowOrCol = selected?.let { (sr, sc) -> sr == r || sc == c || (sr / 3 == r / 3 && sc / 3 == c / 3) } == true
                                val sameDigit = selected?.let { (sr, sc) -> board[sr][sc] != 0 && board[sr][sc] == v } == true
                                val isWrong = v != 0 && v != solution[r][c]
                                val bg = when {
                                    isSel -> VaultPalette.Gold.copy(alpha = if (paperCreamMode) 0.45f else 0.36f)
                                    isWrong -> VaultPalette.Coral.copy(alpha = 0.28f)
                                    sameDigit -> VaultPalette.Sky.copy(alpha = if (paperCreamMode) 0.30f else 0.25f)
                                    sameRowOrCol -> paperCrosshair
                                    else -> paperCellBg
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(end = if (c < 8) rightGap else 0.dp)
                                        .background(bg)
                                        .border(
                                            if (isSel) 2.dp else 0.4.dp,
                                            if (isSel) VaultPalette.Gold else paperGridLine.copy(alpha = 0.55f)
                                        )
                                        .clickable(enabled = !won) {
                                            store.playTap()
                                            selected = r to c
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (v != 0) {
                                        Text(
                                            "$v",
                                            fontSize = 16.sp,
                                            fontWeight = if (isFixed) FontWeight.Black else FontWeight.Bold,
                                            color = when {
                                                isWrong -> VaultPalette.Coral
                                                isFixed -> paperInk
                                                else -> paperUserInk
                                            }
                                        )
                                    } else if (notes[r][c].isNotEmpty()) {
                                        // Crisp 3×3 Pencil-Notes Sub-Grid (NYT / Good Sudoku style)
                                        Column(Modifier.fillMaxSize().padding(1.5.dp)) {
                                            for (nr in 0..2) {
                                                Row(Modifier.fillMaxWidth().weight(1f)) {
                                                    for (nc in 0..2) {
                                                        val d = nr * 3 + nc + 1
                                                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                                            if (d in notes[r][c]) {
                                                                Text(
                                                                    "$d",
                                                                    fontSize = 7.sp,
                                                                    lineHeight = 7.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = paperInk.copy(alpha = 0.65f)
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
                    }
                }
            }
        }

        // Number Pad 1..9 with Remaining Digit Counters
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (d in 1..9) {
                val left = remainingByDigit[d] ?: 0
                val doneDigit = left == 0 && !noteMode
                Surface(
                    onClick = {
                        val pos = selected ?: return@Surface
                        val (r, c) = pos
                        if (fixed[r][c] != 0 || won) return@Surface
                        pushUndo()
                        if (noteMode) {
                            store.playTap()
                            val cur = notes[r][c]
                            val nextSet = if (d in cur) cur - d else cur + d
                            notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) nextSet else s } }
                        } else {
                            val nb = board.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) d else v } }
                            board = nb
                            notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) emptySet() else s } }
                            if (d != solution[r][c]) {
                                mistakes++
                                store.playError()
                            } else {
                                store.playClack()
                                if (nb == solution) {
                                    won = true
                                    store.recordWin(GameId.SUDOKU_CLASSIC, score = (260 - mistakes * 20).coerceAtLeast(80))
                                }
                            }
                        }
                    },
                    enabled = !won && !doneDigit,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (doneDigit) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                ) {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "$d",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = if (doneDigit) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f) else Color.White
                        )
                        Text(
                            if (left == 0) "✓" else "$left",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (doneDigit) VaultPalette.Emerald else Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val prev = undoStack.lastOrNull() ?: return@OutlinedButton
                    board = prev.first
                    notes = prev.second
                    undoStack = undoStack.dropLast(1)
                    store.playTap()
                },
                enabled = undoStack.isNotEmpty() && !won,
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

            OutlinedButton(
                onClick = {
                    val pos = selected ?: return@OutlinedButton
                    val (r, c) = pos
                    if (fixed[r][c] == 0 && !won) {
                        pushUndo()
                        store.playTap()
                        board = board.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) 0 else v } }
                        notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) emptySet() else s } }
                    }
                },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Erase", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val target = selected?.takeIf { (r, c) -> board[r][c] != solution[r][c] }
                        ?: (0..8).flatMap { r -> (0..8).map { c -> r to c } }.firstOrNull { (r, c) -> board[r][c] != solution[r][c] }
                    if (target != null) {
                        pushUndo()
                        val (r, c) = target
                        val nb = board.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) solution[r][c] else v } }
                        board = nb
                        selected = target
                        store.playGood()
                        if (nb == solution) {
                            won = true
                            store.recordWin(GameId.SUDOKU_CLASSIC, score = 180)
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Hint", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.weight(1.25f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text(if (won) "Next" else "New", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #24 NONOGRAM (PICROSS — CONTINUOUS DRAG PAINTING) ====================
private data class NonogramLevel(val title: String, val grid: List<String>)

private val NONOGRAM_LEVELS = listOf(
    NonogramLevel("Heart", listOf(".#.#.", "#####", "#####", ".###.", "..#..")),
    NonogramLevel("Rocket", listOf("..#..", ".###.", ".###.", "#####", "#.#.#")),
    NonogramLevel("Anchor", listOf("..#..", ".###.", "..#..", "#.#.#", ".###.")),
    NonogramLevel("Crown", listOf("#.#.#", "#.#.#", "#####", "#####", "#####")),
    NonogramLevel("Hourglass", listOf("#####", ".###.", "..#..", ".###.", "#####")),
    NonogramLevel("Coffee Cup", listOf(".#.#..", "#####.", "#####.", "#####.", ".###..")),
    NonogramLevel("Pine Tree", listOf("..#...", ".###..", "#####.", "#####.", "..#...")),
    NonogramLevel("Sailboat", listOf("..#...", "..##..", "..###.", "######", ".####."))
)

private fun lineClues(bits: List<Boolean>): List<Int> {
    val out = mutableListOf<Int>()
    var run = 0
    for (b in bits) {
        if (b) run++ else if (run > 0) { out += run; run = 0 }
    }
    if (run > 0) out += run
    return if (out.isEmpty()) listOf(0) else out
}

@Composable
fun NonogramPicrossGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(if (state.dailyModeActive) (currentEpochDay().toInt().let { if (it < 0) -it else it }) % NONOGRAM_LEVELS.size else 0) }
    val level = remember(levelIdx) {
        if (levelIdx < NONOGRAM_LEVELS.size) NONOGRAM_LEVELS[levelIdx]
        else {
            val rng = Random(levelIdx * 91 + 7)
            val rows = List(5) { List(5) { if (rng.nextInt(100) < 56) '#' else '.' }.joinToString("") }
            NonogramLevel("Pixel Pattern #${levelIdx + 1}", rows)
        }
    }
    val rowsCount = level.grid.size
    val colsCount = level.grid.first().length
    val target = remember(level) { List(rowsCount) { r -> List(colsCount) { c -> level.grid[r][c] == '#' } } }
    val rowClues = remember(target) { target.map { lineClues(it) } }
    val colClues = remember(target) { List(colsCount) { c -> lineClues(List(rowsCount) { r -> target[r][c] }) } }

    // 0 = empty, 1 = filled, 2 = crossed X
    var cells by remember(levelIdx) { mutableStateOf(List(rowsCount) { List(colsCount) { 0 } }) }
    var markXMode by remember(levelIdx) { mutableStateOf(false) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    fun applyPaint(r: Int, c: Int, paintVal: Int) {
        if (won || r !in 0 until rowsCount || c !in 0 until colsCount) return
        if (cells[r][c] == paintVal) return
        val updated = cells.mapIndexed { ri, row ->
            row.mapIndexed { ci, v -> if (ri == r && ci == c) paintVal else v }
        }
        cells = updated
        store.playClack()
        val solved = (0 until rowsCount).all { ri ->
            lineClues(updated[ri].map { it == 1 }) == rowClues[ri]
        } && (0 until colsCount).all { ci ->
            lineClues(List(rowsCount) { ri -> updated[ri][ci] == 1 }) == colClues[ci]
        }
        if (solved) {
            won = true
            store.recordWin(GameId.NONOGRAM_PICROSS, score = 150, message = "Revealed: ${level.title}!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Puzzle" to "#${levelIdx + 1}",
                "Grid" to "${rowsCount}×${colsCount}",
                "Reveal" to if (won) level.title else "Hidden Art"
            )
        )
        Text(
            if (won) "Revealed ${level.title}!" else "Drag across rows or columns to paint smoothly, or tap any cell!",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !markXMode,
                onClick = { store.playTap(); markXMode = false },
                label = { Text("Fill Square", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            )
            FilterChip(
                selected = markXMode,
                onClick = { store.playTap(); markXMode = true },
                label = { Text("Mark ×", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            val latestCells by rememberUpdatedState(cells)
            val latestMarkX by rememberUpdatedState(markXMode)
            val latestWon by rememberUpdatedState(won)

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Column clue header row
                    Row(Modifier.fillMaxWidth().height(42.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Spacer(Modifier.width(46.dp))
                        for (c in 0 until colsCount) {
                            val colDone = lineClues(List(rowsCount) { r -> cells[r][c] == 1 }) == colClues[c]
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(
                                    colClues[c].joinToString("\n"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    color = if (colDone) VaultPalette.Emerald.copy(alpha = 0.45f) else VaultPalette.Gold
                                )
                            }
                        }
                    }
                    // Row clues + Interactive Drag-Paintable Editorial Grid
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(Modifier.width(46.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (r in 0 until rowsCount) {
                                val rowDone = lineClues(cells[r].map { it == 1 }) == rowClues[r]
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterEnd) {
                                    Text(
                                        rowClues[r].joinToString(" "),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (rowDone) VaultPalette.Emerald.copy(alpha = 0.45f) else VaultPalette.Gold,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                            }
                        }
                        // Continuous finger-drag & tap grid with 3-layer beveled cells
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E2430))
                                .padding(3.dp)
                                .pointerInput(levelIdx, rowsCount, colsCount) {
                                    detectTapGestures { offset ->
                                        if (latestWon) return@detectTapGestures
                                        val c = ((offset.x / size.width) * colsCount).toInt().coerceIn(0, colsCount - 1)
                                        val r = ((offset.y / size.height) * rowsCount).toInt().coerceIn(0, rowsCount - 1)
                                        val st = latestCells[r][c]
                                        val targetVal = if (latestMarkX) (if (st == 2) 0 else 2) else (if (st == 1) 0 else 1)
                                        applyPaint(r, c, targetVal)
                                    }
                                }
                                .pointerInput(levelIdx, rowsCount, colsCount) {
                                    var dragPaintVal = 1
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            if (latestWon) return@detectDragGestures
                                            val c = ((offset.x / size.width) * colsCount).toInt().coerceIn(0, colsCount - 1)
                                            val r = ((offset.y / size.height) * rowsCount).toInt().coerceIn(0, rowsCount - 1)
                                            val st = latestCells[r][c]
                                            dragPaintVal = if (latestMarkX) (if (st == 2) 0 else 2) else (if (st == 1) 0 else 1)
                                            applyPaint(r, c, dragPaintVal)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            if (latestWon) return@detectDragGestures
                                            val pos = change.position
                                            if (pos.x in 0f..size.width.toFloat() && pos.y in 0f..size.height.toFloat()) {
                                                val c = ((pos.x / size.width) * colsCount).toInt().coerceIn(0, colsCount - 1)
                                                val r = ((pos.y / size.height) * rowsCount).toInt().coerceIn(0, rowsCount - 1)
                                                applyPaint(r, c, dragPaintVal)
                                            }
                                        }
                                    )
                                }
                        ) {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (r in 0 until rowsCount) {
                                    val majorRowPad = if (rowsCount > 5 && r == 4) 3.dp else 0.dp
                                    Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = majorRowPad), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        for (c in 0 until colsCount) {
                                            val st = cells[r][c]
                                            val majorColPad = if (colsCount > 5 && c == 4) 3.dp else 0.dp
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .padding(end = majorColPad)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        when {
                                                            st == 1 && won -> Brush.verticalGradient(listOf(Color(0xFFFDE68A), VaultPalette.Gold))
                                                            st == 1 -> Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A)))
                                                            st == 2 -> Brush.verticalGradient(listOf(Color(0xFFEBE4D6), Color(0xFFE0D7C5)))
                                                            else -> Brush.verticalGradient(listOf(Color(0xFFFFFDF8), Color(0xFFF5EFE2)))
                                                        }
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (st == 1) Color.White.copy(alpha = 0.24f) else Color(0xFFCBBFA8),
                                                        RoundedCornerShape(6.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (st == 2) {
                                                    Text("×", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF64748B))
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
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { if (levelIdx > 0) { store.playTap(); levelIdx-- } },
                enabled = levelIdx > 0,
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Prev", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val miss = (0 until rowsCount).flatMap { r -> (0 until colsCount).map { c -> r to c } }
                        .firstOrNull { (r, c) -> (target[r][c] && cells[r][c] != 1) || (!target[r][c] && cells[r][c] == 1) }
                    if (miss != null) {
                        val (r, c) = miss
                        applyPaint(r, c, if (target[r][c]) 1 else 2)
                        store.playGood()
                    }
                },
                enabled = !won,
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Hint", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { store.playTap(); cells = List(rowsCount) { List(colsCount) { 0 } }; won = false },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = { store.playTap(); levelIdx++ },
                modifier = Modifier.weight(1.2f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text(if (won) "Next" else "Skip", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #25 MINESWEEPER — 3D BEVELED SLATE TILES, CHORDING & INFINITE EASY -> MASTER LADDER ====================
@Composable
fun MinesweeperGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 25) }
    val size = remember(activeLevel) {
        when {
            activeLevel <= 2 -> 7
            activeLevel <= 5 -> 8
            else -> 9
        }
    }
    val mineTotal = remember(activeLevel, size) {
        when {
            activeLevel == 1 -> 6
            activeLevel == 2 -> 7
            activeLevel <= 4 -> 9
            activeLevel == 5 -> 11
            else -> (12 + (activeLevel - 6)).coerceAtMost(18)
        }
    }
    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(activeLevel * 13 + (if (state.dailyModeActive) currentEpochDay().toInt() else 1)) }
    var mines by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var revealed by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var flagged by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var flagMode by remember(round) { mutableStateOf(false) }
    var hintsLeft by remember(round) { mutableStateOf(if (activeLevel <= 3) 2 else 1) }
    var status by remember(round) { mutableStateOf("Lv.$activeLevel ${profile.tier.label} • Tap any slate tile — first sweep is always safe!") }
    var gameOver by remember(round) { mutableStateOf(false) }
    var won by remember(round) { mutableStateOf(false) }

    fun adjCount(mineSet: Set<Pair<Int, Int>>, r: Int, c: Int): Int {
        var n = 0
        for (dr in -1..1) for (dc in -1..1) {
            if ((dr != 0 || dc != 0) && (r + dr to c + dc) in mineSet) n++
        }
        return n
    }

    fun floodReveal(mineSet: Set<Pair<Int, Int>>, start: Pair<Int, Int>, currentRev: Set<Pair<Int, Int>>): Set<Pair<Int, Int>> {
        val rev = currentRev.toMutableSet()
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur in rev) continue
            rev.add(cur)
            if (adjCount(mineSet, cur.first, cur.second) == 0) {
                for (dr in -1..1) for (dc in -1..1) {
                    val nr = cur.first + dr; val nc = cur.second + dc
                    if (nr in 0 until size && nc in 0 until size && (nr to nc) !in rev && (nr to nc) !in mineSet) {
                        queue.add(nr to nc)
                    }
                }
            }
        }
        return rev
    }

    fun ensureMines(safeCenter: Pair<Int, Int>): Set<Pair<Int, Int>> {
        if (mines.isNotEmpty()) return mines
        val (r, c) = safeCenter
        val safeZone = (-1..1).flatMap { dr -> (-1..1).map { dc -> (r + dr) to (c + dc) } }.toSet()
        val candidates = (0 until size).flatMap { ri -> (0 until size).map { ci -> ri to ci } }
            .filterNot { it in safeZone }
            .shuffled(Random(round * 37 + r * 9 + c))
        return candidates.take(mineTotal).toSet().also { mines = it }
    }

    fun checkVictory(nextRev: Set<Pair<Int, Int>>) {
        if (nextRev.size >= size * size - mineTotal) {
            won = true
            status = "Minefield Swept Clean!"
            store.recordVaultWin(state.activeVaultGame, score = 200 + activeLevel * 50, message = "Minefield Lv.$activeLevel Cleared!")
        }
    }

    fun triggerDetonation() {
        gameOver = true
        status = "Mine detonated — try again!"
        store.playError()
        store.recordVaultLoss(
            state.activeVaultGame,
            title = "Mine Detonated!",
            subtitle = "Cleared ${revealed.size}/${size * size - mineTotal} safe tiles on Lv.$activeLevel."
        )
    }

    val numColors = listOf(
        Color.Transparent, Color(0xFF2563EB), Color(0xFF059669), Color(0xFFDC2626),
        Color(0xFF4F46E5), Color(0xFFB45309), Color(0xFF0D9488), Color(0xFF1E293B), Color(0xFF64748B)
    )
    val safeTarget = size * size - mineTotal
    val progress = (revealed.size.toFloat() / safeTarget.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Level" to "Lv.$activeLevel",
                "Mines" to "${(mineTotal - flagged.size).coerceAtLeast(0)}",
                "Safe" to "${revealed.size}/$safeTarget"
            )
        )

        // Swept progress bar
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${profile.tier.label} • ${size}×${size} Field • $mineTotal Mines",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = VaultPalette.Gold
                )
                Text(
                    "${(progress * 100).roundToInt()}% Swept",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFCBD5E1)
                )
            }
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    Modifier.fillMaxWidth(progress.coerceAtLeast(0.03f)).fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Gold)))
                )
            }
        }

        // Tactile Tool Segmented Bar: Sweep / Gold Flag
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { store.playTap(); flagMode = false },
                shape = RoundedCornerShape(12.dp),
                color = if (!flagMode) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.2.dp, if (!flagMode) VaultPalette.Gold else Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.weight(1f).height(36.dp)
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.TouchApp, null, tint = if (!flagMode) Color(0xFF0B0E14) else Color(0xFFCBD5E1), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sweep Tile", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (!flagMode) Color(0xFF0B0E14) else Color(0xFFE2E8F0))
                }
            }
            Surface(
                onClick = { store.playTap(); flagMode = true },
                shape = RoundedCornerShape(12.dp),
                color = if (flagMode) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.2.dp, if (flagMode) VaultPalette.Gold else Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.weight(1f).height(36.dp)
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Flag, null, tint = if (flagMode) Color(0xFF0B0E14) else VaultPalette.Gold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gold Flag", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (flagMode) Color(0xFF0B0E14) else Color(0xFFE2E8F0))
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 384.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0B0E14),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 14.dp
            ) {
                Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until size) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until size) {
                                val cell = r to c
                                val isRev = cell in revealed
                                val isMine = cell in mines
                                val isFlag = cell in flagged
                                val count = if (mines.isNotEmpty()) adjCount(mines, r, c) else 0
                                val tileBrush = when {
                                    gameOver && isMine -> Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF7F1D1D)))
                                    isRev -> Brush.verticalGradient(listOf(Color(0xFFF9F6EE), Color(0xFFEAE2D0)))
                                    isFlag -> Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF172033)))
                                    else -> Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF283449), Color(0xFF1A2333)))
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(tileBrush)
                                        .border(
                                            if (!isRev && isFlag) 1.6.dp else 1.dp,
                                            when {
                                                !isRev && isFlag -> VaultPalette.Gold
                                                isRev -> Color(0xFFD4C9B2)
                                                else -> Color.White.copy(alpha = 0.28f)
                                            },
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable(enabled = !gameOver && !won) {
                                            if (flagMode) {
                                                if (!isRev) {
                                                    store.playTap()
                                                    flagged = if (isFlag) flagged - cell else flagged + cell
                                                }
                                            } else if (isRev && count > 0) {
                                                // Smart Chord: if matching flags surround this number, sweep remaining neighbors!
                                                val neighbors = (-1..1).flatMap { dr -> (-1..1).map { dc -> (r + dr) to (c + dc) } }
                                                    .filter { (nr, nc) -> (nr != r || nc != c) && nr in 0 until size && nc in 0 until size }
                                                val adjFlags = neighbors.count { it in flagged }
                                                if (adjFlags == count) {
                                                    var nextRev = revealed
                                                    var boom = false
                                                    neighbors.filterNot { it in flagged || it in revealed }.forEach { nCell ->
                                                        if (nCell in mines) boom = true
                                                        else nextRev = floodReveal(mines, nCell, nextRev)
                                                    }
                                                    if (boom) triggerDetonation()
                                                    else if (nextRev != revealed) {
                                                        revealed = nextRev
                                                        store.playClack()
                                                        checkVictory(nextRev)
                                                    }
                                                }
                                            } else {
                                                if (isFlag || isRev) return@clickable
                                                val activeMines = ensureMines(cell)
                                                if (cell in activeMines) {
                                                    triggerDetonation()
                                                } else {
                                                    val nextRev = floodReveal(activeMines, cell, revealed)
                                                    revealed = nextRev
                                                    store.playClack()
                                                    checkVictory(nextRev)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Subtle 3D bottom ledge on unrevealed slate tiles
                                    if (!isRev && !(gameOver && isMine)) {
                                        Box(
                                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
                                                .background(Color.Black.copy(alpha = 0.34f))
                                        )
                                    }
                                    when {
                                        gameOver && isMine -> Icon(Icons.Rounded.BrightnessHigh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        isRev && count > 0 -> Text(
                                            "$count",
                                            fontSize = if (size <= 7) 17.sp else 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = numColors[count]
                                        )
                                        !isRev && isFlag -> Icon(Icons.Rounded.Flag, null, tint = VaultPalette.Gold, modifier = Modifier.size(17.dp))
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
                    if (hintsLeft <= 0 || won || gameOver) return@OutlinedButton
                    val activeMines = if (mines.isEmpty()) ensureMines(size / 2 to size / 2) else mines
                    val safePick = (0 until size).flatMap { ri -> (0 until size).map { ci -> ri to ci } }
                        .firstOrNull { it !in activeMines && it !in revealed && it !in flagged }
                    if (safePick != null) {
                        hintsLeft--
                        val nextRev = floodReveal(activeMines, safePick, revealed)
                        revealed = nextRev
                        store.playGood()
                        checkVictory(nextRev)
                    }
                },
                enabled = hintsLeft > 0 && !won && !gameOver,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Lightbulb, null, tint = VaultPalette.Gold, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Safe Hint ($hintsLeft)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { store.playTap(); round++ },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("New Field", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #26 COLOR FLOW — GLOWING NEON PIPES & INFINITE SOLVABLE LEVEL LADDER ====================
private data class FlowPuzzle(
    val size: Int,
    val pairs: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>
)

private val FLOW_PUZZLES = listOf(
    // 5×5 Easy Starters (100% verified non-crossing solutions)
    FlowPuzzle(
        5, listOf(
            (0 to 0) to (4 to 1),
            (0 to 2) to (3 to 1),
            (0 to 4) to (3 to 3),
            (1 to 2) to (4 to 2),
            (1 to 4) to (4 to 4)
        )
    ),
    FlowPuzzle(
        5, listOf(
            (0 to 0) to (2 to 2),
            (0 to 4) to (4 to 0),
            (1 to 1) to (3 to 3),
            (1 to 3) to (4 to 4)
        )
    ),
    FlowPuzzle(
        5, listOf(
            (0 to 1) to (3 to 0),
            (0 to 4) to (4 to 2),
            (1 to 2) to (4 to 4),
            (2 to 1) to (4 to 0)
        )
    ),
    // 6×6 Medium Boards
    FlowPuzzle(
        6, listOf(
            (0 to 0) to (5 to 1),
            (0 to 2) to (4 to 2),
            (0 to 5) to (5 to 4),
            (1 to 3) to (4 to 4),
            (2 to 1) to (5 to 2)
        )
    ),
    FlowPuzzle(
        6, listOf(
            (0 to 0) to (3 to 2),
            (0 to 5) to (5 to 0),
            (1 to 2) to (4 to 4),
            (2 to 0) to (5 to 3),
            (2 to 4) to (5 to 5)
        )
    ),
    // 7×7 Hard/Master Boards
    FlowPuzzle(
        7, listOf(
            (0 to 0) to (6 to 1),
            (0 to 3) to (5 to 2),
            (0 to 6) to (6 to 5),
            (1 to 2) to (4 to 4),
            (2 to 5) to (6 to 6),
            (3 to 1) to (6 to 3)
        )
    )
)

private fun transformFlowPuzzle(base: FlowPuzzle, rotQuarter: Int, flipX: Boolean): FlowPuzzle {
    val n = base.size
    fun xform(pt: Pair<Int, Int>): Pair<Int, Int> {
        var r = pt.first
        var c = pt.second
        repeat(rotQuarter and 3) {
            val nr = c
            val nc = n - 1 - r
            r = nr; c = nc
        }
        if (flipX) c = n - 1 - c
        return r to c
    }
    return FlowPuzzle(n, base.pairs.map { (a, b) -> xform(a) to xform(b) })
}

@Composable
fun ColorFlowGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 25) }
    val puzzle = remember(activeLevel) {
        val base = when {
            activeLevel <= 3 -> FLOW_PUZZLES[(activeLevel - 1) % 3]
            activeLevel <= 6 -> FLOW_PUZZLES[3 + ((activeLevel - 4) % 2)]
            else -> FLOW_PUZZLES[(activeLevel - 1) % FLOW_PUZZLES.size]
        }
        val rot = (activeLevel / 3) % 4
        val flip = (activeLevel / 6) % 2 == 1
        transformFlowPuzzle(base, rot, flip)
    }
    val palette = listOf(
        Color(0xFFEF4444), Color(0xFF38BDF8), Color(0xFF22C55E),
        Color(0xFFF59E0B), Color(0xFFA855F7), Color(0xFFEC4899)
    )

    var paths by remember(activeLevel, state.gameSessionKey) {
        mutableStateOf(puzzle.pairs.indices.associateWith { emptyList<Pair<Int, Int>>() })
    }
    var activeColor by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    var won by remember(activeLevel, state.gameSessionKey) { mutableStateOf(false) }

    fun endpointOwner(cell: Pair<Int, Int>): Int? =
        puzzle.pairs.indexOfFirst { (a, b) -> a == cell || b == cell }.takeIf { it >= 0 }

    fun isPairComplete(colorIdx: Int, map: Map<Int, List<Pair<Int, Int>>>): Boolean {
        val (a, b) = puzzle.pairs[colorIdx]
        val p = map[colorIdx].orEmpty()
        return p.size >= 2 && ((p.first() == a && p.last() == b) || (p.first() == b && p.last() == a))
    }

    fun startPathAt(cell: Pair<Int, Int>): Int? {
        if (won) return null
        val ep = endpointOwner(cell)
        if (ep != null) {
            activeColor = ep
            paths = paths + (ep to listOf(cell))
            store.playTap()
            return ep
        }
        val existingOwner = paths.entries.firstOrNull { cell in it.value }?.key
        if (existingOwner != null) {
            activeColor = existingOwner
            val cur = paths[existingOwner].orEmpty()
            val idx = cur.indexOf(cell)
            paths = paths + (existingOwner to cur.take(idx + 1))
            store.playTap()
            return existingOwner
        }
        return null
    }

    fun stepPipe(colorIdx: Int, cell: Pair<Int, Int>) {
        if (won) return
        val cur = paths[colorIdx].orEmpty()
        val last = cur.lastOrNull() ?: return
        if (cell == last) return

        val backIdx = cur.indexOf(cell)
        if (backIdx >= 0) {
            paths = paths + (colorIdx to cur.take(backIdx + 1))
            store.playTap()
            return
        }
        if (isPairComplete(colorIdx, paths)) return
        val dist = abs(last.first - cell.first) + abs(last.second - cell.second)
        if (dist != 1) return

        val ep = endpointOwner(cell)
        if (ep != null && ep != colorIdx) return

        val cleaned = paths.mapValues { (k, v) ->
            if (k == colorIdx) v + cell
            else if (cell in v) v.take(v.indexOf(cell))
            else v
        }
        paths = cleaned
        if (ep == colorIdx) {
            store.playGood(comboStreak = puzzle.pairs.indices.count { isPairComplete(it, cleaned) })
            if (puzzle.pairs.indices.all { isPairComplete(it, cleaned) }) {
                won = true
                store.recordVaultWin(
                    state.activeVaultGame,
                    score = 180 + activeLevel * 45,
                    message = "Flow Lv.$activeLevel Connected!"
                )
            }
        } else {
            store.playSwipeNote(cur.size % 8)
        }
    }

    val completedCount = puzzle.pairs.indices.count { isPairComplete(it, paths) }
    val filledCells = paths.values.flatten().toSet().size
    val totalCells = puzzle.size * puzzle.size
    val pipeProgress = (completedCount.toFloat() / puzzle.pairs.size.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Level" to "Lv.$activeLevel",
                "Flows" to "$completedCount / ${puzzle.pairs.size}",
                "Grid" to "${puzzle.size}×${puzzle.size}"
            )
        )

        // Glowing Pipe Progress Bar
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${profile.tier.label} • Drag glowing nodes to link all ${puzzle.pairs.size} pairs",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = VaultPalette.Gold
                )
                Text(
                    "${((filledCells.toFloat() / totalCells) * 100).roundToInt()}% Pipe",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFCBD5E1)
                )
            }
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    Modifier.fillMaxWidth(pipeProgress.coerceAtLeast(0.04f)).fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(VaultPalette.Coral, VaultPalette.Sky, VaultPalette.Emerald)))
                )
            }
        }

        // Color Node Status Pills
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            puzzle.pairs.indices.forEach { idx ->
                val done = isPairComplete(idx, paths)
                val col = palette[idx % palette.size]
                Surface(
                    onClick = { store.playTap(); activeColor = idx },
                    shape = CircleShape,
                    color = col.copy(alpha = if (done) 1f else if (activeColor == idx) 0.92f else 0.36f),
                    border = BorderStroke(if (activeColor == idx || done) 2.dp else 1.dp, if (done) VaultPalette.Gold else Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (done) "✓" else "${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 384.dp)
            val latestPaths by rememberUpdatedState(paths)
            val latestActive by rememberUpdatedState(activeColor)
            val latestWon by rememberUpdatedState(won)
            val gridN = puzzle.size

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0A0F1C),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.70f)),
                shadowElevation = 14.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .pointerInput(activeLevel, state.gameSessionKey, gridN) {
                            var dragColor: Int? = null
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (latestWon) return@detectDragGestures
                                    val c = ((offset.x / size.width) * gridN).toInt().coerceIn(0, gridN - 1)
                                    val r = ((offset.y / size.height) * gridN).toInt().coerceIn(0, gridN - 1)
                                    dragColor = startPathAt(r to c)
                                },
                                onDragEnd = { dragColor = null },
                                onDragCancel = { dragColor = null },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val col = dragColor ?: return@detectDragGestures
                                    val pos = change.position
                                    if (pos.x in 0f..size.width.toFloat() && pos.y in 0f..size.height.toFloat()) {
                                        val c = ((pos.x / size.width) * gridN).toInt().coerceIn(0, gridN - 1)
                                        val r = ((pos.y / size.height) * gridN).toInt().coerceIn(0, gridN - 1)
                                        stepPipe(col, r to c)
                                    }
                                }
                            )
                        }
                        .pointerInput(activeLevel, state.gameSessionKey, gridN) {
                            detectTapGestures { offset ->
                                if (latestWon) return@detectTapGestures
                                val c = ((offset.x / size.width) * gridN).toInt().coerceIn(0, gridN - 1)
                                val r = ((offset.y / size.height) * gridN).toInt().coerceIn(0, gridN - 1)
                                val cell = r to c
                                if (endpointOwner(cell) != null) {
                                    val ep = endpointOwner(cell)!!
                                    val cur = latestPaths[latestActive].orEmpty()
                                    val last = cur.lastOrNull()
                                    if (ep == latestActive && last != null && abs(last.first - r) + abs(last.second - c) == 1 && cell !in cur) {
                                        stepPipe(latestActive, cell)
                                    } else {
                                        startPathAt(cell)
                                    }
                                } else {
                                    stepPipe(latestActive, cell)
                                }
                            }
                        }
                ) {
                    val cellW = size.width / gridN
                    val cellH = size.height / gridN
                    val cellMin = minOf(cellW, cellH)

                    // 1. Recessed 3D Dark-Obsidian Channels with ambient pipe tint
                    for (r in 0 until gridN) {
                        for (c in 0 until gridN) {
                            val cell = r to c
                            val pathOwner = paths.entries.firstOrNull { cell in it.value }?.key
                            val tint = pathOwner?.let { palette[it % palette.size].copy(alpha = 0.20f) } ?: Color(0xFF141E33)
                            drawRoundRect(
                                color = tint,
                                topLeft = Offset(c * cellW + 3f, r * cellH + 3f),
                                size = androidx.compose.ui.geometry.Size(cellW - 6f, cellH - 6f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(11f, 11f)
                            )
                            drawRoundRect(
                                color = pathOwner?.let { palette[it % palette.size].copy(alpha = 0.42f) } ?: Color(0xFF24324D),
                                topLeft = Offset(c * cellW + 3f, r * cellH + 3f),
                                size = androidx.compose.ui.geometry.Size(cellW - 6f, cellH - 6f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(11f, 11f),
                                style = Stroke(width = 1.3f)
                            )
                        }
                    }

                    // 2. 3D Neon Glass Pipe Tubes with Shadow & Inner Specular Core
                    paths.forEach { (colorIdx, cellsList) ->
                        if (cellsList.size >= 2) {
                            val col = palette[colorIdx % palette.size]
                            val pipePath = Path().apply {
                                cellsList.forEachIndexed { i, (r, c) ->
                                    val pt = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                                    if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                                }
                            }
                            drawPath(
                                path = pipePath,
                                color = col.copy(alpha = 0.34f),
                                style = Stroke(width = cellMin * 0.54f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = pipePath,
                                color = col,
                                style = Stroke(width = cellMin * 0.31f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = pipePath,
                                color = Color.White.copy(alpha = 0.46f),
                                style = Stroke(width = cellMin * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // 3. 3D Sculpted Glowing Gem Endpoints
                    puzzle.pairs.forEachIndexed { idx, (a, b) ->
                        val col = palette[idx % palette.size]
                        val done = isPairComplete(idx, paths)
                        listOf(a, b).forEach { (r, c) ->
                            val center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                            val rad = cellMin * 0.35f
                            // Cast drop shadow
                            drawCircle(Color.Black.copy(alpha = 0.45f), radius = rad * 1.06f, center = Offset(center.x + 2f, center.y + 3.5f))
                            if (done) {
                                drawCircle(col.copy(alpha = 0.42f), radius = rad * 1.38f, center = center)
                            }
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = 0.65f), col, Color(0xFF090D16).copy(alpha = 0.42f)),
                                    center = Offset(center.x - rad * 0.28f, center.y - rad * 0.28f),
                                    radius = rad * 1.4f
                                ),
                                radius = rad,
                                center = center
                            )
                            drawCircle(
                                if (done) VaultPalette.Gold else Color.White.copy(alpha = 0.85f),
                                radius = rad,
                                center = center,
                                style = Stroke(width = if (done) 2.4f else 1.8f)
                            )
                            drawCircle(Color.White.copy(alpha = 0.72f), radius = rad * 0.26f, center = Offset(center.x - rad * 0.28f, center.y - rad * 0.28f))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    store.playTap()
                    paths = puzzle.pairs.indices.associateWith { emptyList<Pair<Int, Int>>() }
                    won = false
                },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Pipes", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #27 UNBLOCK ESCAPE (6×6 RUSH HOUR) ====================
private data class RushBlock(
    val id: Int,
    val r: Int,
    val c: Int,
    val len: Int,
    val horizontal: Boolean,
    val isTarget: Boolean = false
)

private val UNBLOCK_LEVELS = listOf(
    listOf(
        RushBlock(0, 2, 1, 2, true, isTarget = true),
        RushBlock(1, 0, 3, 3, false),
        RushBlock(2, 3, 2, 2, true),
        RushBlock(3, 1, 5, 3, false),
        RushBlock(4, 4, 4, 2, true),
        RushBlock(5, 0, 0, 2, false)
    ),
    listOf(
        RushBlock(0, 2, 0, 2, true, isTarget = true),
        RushBlock(1, 0, 2, 3, false),
        RushBlock(2, 3, 1, 3, true),
        RushBlock(3, 0, 4, 3, false),
        RushBlock(4, 4, 4, 2, false),
        RushBlock(5, 5, 0, 3, true)
    ),
    listOf(
        RushBlock(0, 2, 1, 2, true, isTarget = true),
        RushBlock(1, 0, 0, 3, true),
        RushBlock(2, 1, 3, 3, false),
        RushBlock(3, 4, 2, 3, true),
        RushBlock(4, 0, 5, 3, false),
        RushBlock(5, 3, 0, 2, false)
    )
)

@Composable
fun UnblockEscapeGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(0) }
    var blocks by remember(levelIdx) { mutableStateOf(UNBLOCK_LEVELS[levelIdx % UNBLOCK_LEVELS.size]) }
    var selectedId by remember(levelIdx) { mutableStateOf(0) }
    var moves by remember(levelIdx) { mutableStateOf(0) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    fun occupied(list: List<RushBlock>, excludeId: Int): Set<Pair<Int, Int>> = buildSet {
        for (b in list) {
            if (b.id == excludeId) continue
            for (k in 0 until b.len) {
                add(if (b.horizontal) b.r to (b.c + k) else (b.r + k) to b.c)
            }
        }
    }

    fun slideSelected(delta: Int) {
        if (won) return
        val blk = blocks.firstOrNull { it.id == selectedId } ?: return
        val nr = if (blk.horizontal) blk.r else blk.r + delta
        val nc = if (blk.horizontal) blk.c + delta else blk.c
        val cells = (0 until blk.len).map { k -> if (blk.horizontal) nr to (nc + k) else (nr + k) to nc }
        if (cells.any { (r, c) -> r !in 0..5 || c !in 0..5 }) {
            store.playError(); return
        }
        val occ = occupied(blocks, blk.id)
        if (cells.any { it in occ }) {
            store.playError(); return
        }
        val updated = blocks.map { if (it.id == blk.id) it.copy(r = nr, c = nc) else it }
        blocks = updated
        moves++
        store.playClack()
        val red = updated.first { it.isTarget }
        if (red.c + red.len == 6) {
            won = true
            store.recordWin(GameId.UNBLOCK_ESCAPE, score = (220 - moves * 4).coerceAtLeast(80))
        }
    }

    val woodPalette = listOf(
        VaultPalette.Coral, Color(0xFFD97706), Color(0xFF0EA5E9),
        Color(0xFF10B981), Color(0xFF8B5CF6), Color(0xFF64748B)
    )

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "#${levelIdx + 1}", "Moves" to "$moves", "Goal" to "Slide Red → Exit"))
        Text(
            if (won) "Crimson block escaped in $moves moves!"
            else "Tap any block to select it, then use Slide Back / Slide Forward to clear Row 3's exit.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..5) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..5) {
                                val blk = blocks.firstOrNull { b ->
                                    (0 until b.len).any { k ->
                                        val br = if (b.horizontal) b.r else b.r + k
                                        val bc = if (b.horizontal) b.c + k else b.c
                                        br == r && bc == c
                                    }
                                }
                                val isSel = blk?.id == selectedId
                                val bg = when {
                                    blk == null -> MaterialTheme.colorScheme.background
                                    blk.isTarget -> VaultPalette.Coral
                                    else -> woodPalette[blk.id % woodPalette.size]
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .border(
                                            if (isSel) 2.5.dp else if (r == 2 && c == 5) 2.dp else 0.7.dp,
                                            when {
                                                isSel -> Color.White
                                                r == 2 && c == 5 -> VaultPalette.Emerald
                                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                            },
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            if (blk != null) {
                                                store.playTap()
                                                selectedId = blk.id
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (blk?.isTarget == true && c == blk.c + blk.len - 1) {
                                        Text("→", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    } else if (blk == null && r == 2 && c == 5) {
                                        Text("EXIT", fontSize = 9.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                                    } else if (blk != null && r == blk.r && c == blk.c) {
                                        Text(if (blk.horizontal) "↔" else "↕", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val sel = blocks.firstOrNull { it.id == selectedId }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { slideSelected(-1) },
                modifier = Modifier.height(38.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) {
                Text(if (sel?.horizontal == true) "← Slide Left" else "↑ Slide Up", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { slideSelected(1) },
                modifier = Modifier.height(38.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) {
                Text(if (sel?.horizontal == true) "Slide Right →" else "Slide Down ↓", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { store.playTap(); levelIdx++ },
                modifier = Modifier.height(38.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                Text(if (won) "Next Level" else "Skip", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== #28 KAKURO CROSS SUMS ====================
@Composable
fun KakuroSumsGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 280) }
    val solution = remember(seed) {
        val rng = Random(seed * 41 + 13)
        // Build a valid 3×3 unique-digit-per-row-and-column Latin sub-square from digits 1..9
        val row0 = (1..9).shuffled(rng).take(3)
        val avail1 = (1..9).filterNot { it in row0 }.shuffled(rng)
        val row1 = listOf(avail1[0], avail1[1], avail1[2])
        val avail2 = (1..9).filterNot { it in row0 || it in row1 }.shuffled(rng)
        val row2 = listOf(avail2[0], avail2[1], avail2[2])
        listOf(row0, row1, row2)
    }
    val rowTargets = remember(solution) { solution.map { it.sum() } }
    val colTargets = remember(solution) { List(3) { c -> (0..2).sumOf { r -> solution[r][c] } } }
    var grid by remember(seed) {
        mutableStateOf(
            List(3) { r -> List(3) { c -> if (r == 0 && c == 0) solution[0][0] else 0 } }
        )
    }
    var selected by remember(seed) { mutableStateOf(0 to 1) }
    var won by remember(seed) { mutableStateOf(false) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Puzzle" to "#$seed", "Rule" to "Unique 1–9", "Status" to if (won) "Solved!" else "Active"))
        Text(
            "Fill digits 1–9 (no repeats in any row or column) so every row & column equals its target sum.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 340.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF151B26),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 12.dp
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Top sum header row (Slate target clue badges)
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0B0E14))
                                .border(1.dp, VaultPalette.Gold.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Σ", fontSize = 22.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                        }
                        for (c in 0..2) {
                            val colVals = (0..2).map { r -> grid[r][c] }
                            val colSum = colVals.sum()
                            val colOk = colVals.all { it != 0 } && colVals.distinct().size == 3 && colSum == colTargets[c]
                            val colOver = colSum > colTargets[c]
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(when { colOk -> VaultPalette.Emerald.copy(alpha = 0.25f); colOver -> VaultPalette.Coral.copy(alpha = 0.25f); else -> Color(0xFF1E293B) })
                                    .border(1.dp, when { colOk -> VaultPalette.Emerald; colOver -> VaultPalette.Coral; else -> VaultPalette.Gold.copy(alpha = 0.35f) }, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("↓ ${colTargets[c]}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = when { colOk -> VaultPalette.Emerald; colOver -> VaultPalette.Coral; else -> VaultPalette.Gold })
                            }
                        }
                    }
                    // 3 playable Editorial Cream Paper rows with crosshair illumination
                    for (r in 0..2) {
                        val rowVals = grid[r]
                        val rowSum = rowVals.sum()
                        val rowOk = rowVals.all { it != 0 } && rowVals.distinct().size == 3 && rowSum == rowTargets[r]
                        val rowOver = rowSum > rowTargets[r]
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(when { rowOk -> VaultPalette.Emerald.copy(alpha = 0.25f); rowOver -> VaultPalette.Coral.copy(alpha = 0.25f); else -> Color(0xFF1E293B) })
                                    .border(1.dp, when { rowOk -> VaultPalette.Emerald; rowOver -> VaultPalette.Coral; else -> VaultPalette.Gold.copy(alpha = 0.35f) }, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${rowTargets[r]} →", fontSize = 15.sp, fontWeight = FontWeight.Black, color = when { rowOk -> VaultPalette.Emerald; rowOver -> VaultPalette.Coral; else -> VaultPalette.Gold })
                            }
                            for (c in 0..2) {
                                val isSel = selected == (r to c)
                                val inCross = selected.first == r || selected.second == c
                                val v = grid[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isSel -> VaultPalette.Gold.copy(alpha = 0.45f)
                                                inCross -> Color(0xFFEEE5D2)
                                                else -> Color(0xFFFFFDF8)
                                            }
                                        )
                                        .border(if (isSel) 2.2.dp else 1.dp, if (isSel) VaultPalette.Gold else Color(0xFFCBBFA8), RoundedCornerShape(10.dp))
                                        .clickable(enabled = !won && !(r == 0 && c == 0)) {
                                            store.playTap()
                                            selected = r to c
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (v == 0) "" else "$v",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (r == 0 && c == 0) Color(0xFF1E2430) else Color(0xFF1D4ED8)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (d in 1..9) {
                Button(
                    onClick = {
                        if (won) return@Button
                        val (r, c) = selected
                        if (r == 0 && c == 0) return@Button
                        val next = grid.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) d else v } }
                        grid = next
                        store.playClack()
                        val rowsGood = (0..2).all { ri -> next[ri].all { it != 0 } && next[ri].distinct().size == 3 && next[ri].sum() == rowTargets[ri] }
                        val colsGood = (0..2).all { ci ->
                            val col = (0..2).map { ri -> next[ri][ci] }
                            col.all { it != 0 } && col.distinct().size == 3 && col.sum() == colTargets[ci]
                        }
                        if (rowsGood && colsGood) {
                            won = true
                            store.recordWin(GameId.KAKURO_SUMS, score = 160)
                        }
                    },
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("$d", fontSize = 14.sp, fontWeight = FontWeight.Black) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val (r, c) = selected
                    if (!(r == 0 && c == 0)) {
                        grid = grid.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) solution[r][c] else v } }
                        store.playGood()
                    }
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("New Kakuro", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #29 SLITHERLINK LOOP ====================
private data class SlitherPuzzle(val clues: List<List<Int?>>) // 3×3 cells -> 4×4 dots

private val SLITHER_PUZZLES = listOf(
    SlitherPuzzle(
        listOf(
            listOf(3, 2, 3),
            listOf(2, null, 2),
            listOf(3, 2, 3)
        )
    ),
    SlitherPuzzle(
        listOf(
            listOf(3, 3, null),
            listOf(2, null, 2),
            listOf(null, 3, 3)
        )
    ),
    SlitherPuzzle(
        listOf(
            listOf(null, 3, 2),
            listOf(3, 1, 2),
            listOf(2, 2, null)
        )
    ),
    SlitherPuzzle(
        listOf(
            listOf(2, 2, 2),
            listOf(2, 0, 2),
            listOf(2, 2, 2)
        )
    ),
    SlitherPuzzle(
        listOf(
            listOf(3, 1, 3),
            listOf(null, 2, null),
            listOf(3, 1, 3)
        )
    ),
    SlitherPuzzle(
        listOf(
            listOf(null, 2, 3),
            listOf(2, 2, 1),
            listOf(3, 2, null)
        )
    )
)

@Composable
fun SlitherlinkLoopGame(state: TopGamesUiState, store: TopGamesStore) {
    var puzzleIdx by remember { mutableStateOf(0) }
    val puzzle = SLITHER_PUZZLES[puzzleIdx % SLITHER_PUZZLES.size]
    val n = 3 // 3×3 cells -> 4×4 dots
    var hEdges by remember(puzzleIdx) { mutableStateOf(List(n + 1) { List(n) { false } }) }
    var vEdges by remember(puzzleIdx) { mutableStateOf(List(n) { List(n + 1) { false } }) }
    var undoStack by remember(puzzleIdx) { mutableStateOf<List<Pair<List<List<Boolean>>, List<List<Boolean>>>>>(emptyList()) }
    var won by remember(puzzleIdx) { mutableStateOf(false) }

    fun cellEdgeCount(h: List<List<Boolean>>, v: List<List<Boolean>>, r: Int, c: Int): Int {
        var cnt = 0
        if (h[r][c]) cnt++
        if (h[r + 1][c]) cnt++
        if (v[r][c]) cnt++
        if (v[r][c + 1]) cnt++
        return cnt
    }

    fun isSingleClosedLoop(h: List<List<Boolean>>, v: List<List<Boolean>>): Boolean {
        val adj = mutableMapOf<Pair<Int, Int>, MutableList<Pair<Int, Int>>>()
        var edgeCount = 0
        for (r in 0..n) for (c in 0 until n) if (h[r][c]) {
            val a = r to c; val b = r to (c + 1)
            adj.getOrPut(a) { mutableListOf() }.add(b)
            adj.getOrPut(b) { mutableListOf() }.add(a)
            edgeCount++
        }
        for (r in 0 until n) for (c in 0..n) if (v[r][c]) {
            val a = r to c; val b = (r + 1) to c
            adj.getOrPut(a) { mutableListOf() }.add(b)
            adj.getOrPut(b) { mutableListOf() }.add(a)
            edgeCount++
        }
        if (edgeCount < 4) return false
        if (adj.values.any { it.size != 2 }) return false
        val start = adj.keys.first()
        val visited = mutableSetOf<Pair<Int, Int>>()
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.add(start)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            if (cur in visited) continue
            visited.add(cur)
            adj[cur].orEmpty().forEach { if (it !in visited) stack.add(it) }
        }
        return visited.size == adj.size
    }

    fun checkSolved(h: List<List<Boolean>>, v: List<List<Boolean>>) {
        val cluesOk = (0 until n).all { r ->
            (0 until n).all { c ->
                val cl = puzzle.clues[r][c]
                cl == null || cellEdgeCount(h, v, r, c) == cl
            }
        }
        if (cluesOk && isSingleClosedLoop(h, v)) {
            won = true
            store.recordWin(GameId.SLITHERLINK_LOOP, score = 170, message = "Loop #${puzzleIdx + 1} Closed!")
        }
    }

    fun setEdge(isHorizontal: Boolean, r: Int, c: Int, newVal: Boolean? = null) {
        if (won) return
        if (isHorizontal) {
            if (r !in 0..n || c !in 0 until n) return
            val target = newVal ?: !hEdges[r][c]
            if (hEdges[r][c] == target) return
            undoStack = (undoStack + (hEdges to vEdges)).takeLast(35)
            val nh = hEdges.mapIndexed { ri, row -> row.mapIndexed { ci, b -> if (ri == r && ci == c) target else b } }
            hEdges = nh
            store.playClack()
            checkSolved(nh, vEdges)
        } else {
            if (r !in 0 until n || c !in 0..n) return
            val target = newVal ?: !vEdges[r][c]
            if (vEdges[r][c] == target) return
            undoStack = (undoStack + (hEdges to vEdges)).takeLast(35)
            val nv = vEdges.mapIndexed { ri, row -> row.mapIndexed { ci, b -> if (ri == r && ci == c) target else b } }
            vEdges = nv
            store.playClack()
            checkSolved(hEdges, nv)
        }
    }

    // Nearest edge detector for smooth drag-along-dots AND tap gestures
    fun nearestEdge(pt: Offset, width: Float, height: Float, pad: Float): Triple<Boolean, Int, Int>? {
        val cellW = (width - pad * 2f) / n
        val cellH = (height - pad * 2f) / n
        var best: Triple<Boolean, Int, Int>? = null
        var bestDist = Float.MAX_VALUE
        for (r in 0..n) {
            val y = pad + r * cellH
            for (c in 0 until n) {
                val xMid = pad + (c + 0.5f) * cellW
                val dx = pt.x - xMid
                val dy = pt.y - y
                val d = dx * dx + dy * dy
                if (d < bestDist) {
                    bestDist = d
                    best = Triple(true, r, c)
                }
            }
        }
        for (r in 0 until n) {
            val yMid = pad + (r + 0.5f) * cellH
            for (c in 0..n) {
                val x = pad + c * cellW
                val dx = pt.x - x
                val dy = pt.y - yMid
                val d = dx * dx + dy * dy
                if (d < bestDist) {
                    bestDist = d
                    best = Triple(false, r, c)
                }
            }
        }
        val thresh = (minOf(cellW, cellH) * 0.42f).let { it * it }
        return if (bestDist <= thresh) best else null
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Loop" to "#${puzzleIdx + 1} / ${SLITHER_PUZZLES.size}",
                "Edges" to "${hEdges.sumOf { r -> r.count { it } } + vEdges.sumOf { r -> r.count { it } }}",
                "State" to if (won) "Closed!" else "Drawing"
            )
        )
        Text(
            if (won) "Closed single loop solved cleanly!"
            else "Drag along the dots (or tap dashes) to form ONE closed loop matching every number.",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            val latestH by rememberUpdatedState(hEdges)
            val latestV by rememberUpdatedState(vEdges)
            val latestWon by rememberUpdatedState(won)
            val dotColor = MaterialTheme.colorScheme.onSurface
            val dashIdle = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E1420),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.68f)),
                shadowElevation = 12.dp
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(Color(0xFF172033), Color(0xFF0B0F1A))))
                ) {
                    // Luminous numbers centered inside each circuit cell
                    Column(Modifier.fillMaxSize().padding(28.dp)) {
                        for (r in 0 until n) {
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                for (c in 0 until n) {
                                    val cl = puzzle.clues[r][c]
                                    val cnt = cellEdgeCount(hEdges, vEdges, r, c)
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        if (cl != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = when {
                                                    cnt == cl -> VaultPalette.Emerald.copy(alpha = 0.22f)
                                                    cnt > cl -> VaultPalette.Coral.copy(alpha = 0.22f)
                                                    else -> Color(0xFF1E293B).copy(alpha = 0.70f)
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    when {
                                                        cnt == cl -> VaultPalette.Emerald
                                                        cnt > cl -> VaultPalette.Coral
                                                        else -> VaultPalette.Gold.copy(alpha = 0.30f)
                                                    }
                                                ),
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        "$cl",
                                                        fontSize = 24.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = when {
                                                            cnt == cl -> VaultPalette.Emerald
                                                            cnt > cl -> VaultPalette.Coral
                                                            else -> Color(0xFFF8FAFC)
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

                    // Interactive Canvas for glowing loop lines + dots + finger-drag gesture
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(puzzleIdx) {
                                detectTapGestures { offset ->
                                    if (latestWon) return@detectTapGestures
                                    val pad = 28.dp.toPx()
                                    nearestEdge(offset, size.width.toFloat(), size.height.toFloat(), pad)?.let { (isH, r, c) ->
                                        setEdge(isH, r, c)
                                    }
                                }
                            }
                            .pointerInput(puzzleIdx) {
                                var dragMode = true
                                var lastEdge: Triple<Boolean, Int, Int>? = null
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        if (latestWon) return@detectDragGestures
                                        val pad = 28.dp.toPx()
                                        val hit = nearestEdge(offset, size.width.toFloat(), size.height.toFloat(), pad)
                                        if (hit != null) {
                                            val (isH, r, c) = hit
                                            val curOn = if (isH) latestH[r][c] else latestV[r][c]
                                            dragMode = !curOn
                                            lastEdge = hit
                                            setEdge(isH, r, c, dragMode)
                                        }
                                    },
                                    onDragEnd = { lastEdge = null },
                                    onDragCancel = { lastEdge = null },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (latestWon) return@detectDragGestures
                                        val pad = 28.dp.toPx()
                                        val hit = nearestEdge(change.position, size.width.toFloat(), size.height.toFloat(), pad)
                                        if (hit != null && hit != lastEdge) {
                                            lastEdge = hit
                                            setEdge(hit.first, hit.second, hit.third, dragMode)
                                        }
                                    }
                                )
                            }
                    ) {
                        val pad = 28.dp.toPx()
                        val cellW = (size.width - pad * 2f) / n
                        val cellH = (size.height - pad * 2f) / n

                        // Horizontal edges
                        for (r in 0..n) {
                            val y = pad + r * cellH
                            for (c in 0 until n) {
                                val a = Offset(pad + c * cellW, y)
                                val b = Offset(pad + (c + 1) * cellW, y)
                                if (hEdges[r][c]) {
                                    drawLine(VaultPalette.Indigo.copy(alpha = 0.28f), a, b, strokeWidth = 18f, cap = StrokeCap.Round)
                                    drawLine(if (won) VaultPalette.Emerald else VaultPalette.Indigo, a, b, strokeWidth = 9f, cap = StrokeCap.Round)
                                } else {
                                    drawLine(dashIdle, a, b, strokeWidth = 3f, cap = StrokeCap.Round)
                                }
                            }
                        }
                        // Vertical edges
                        for (r in 0 until n) {
                            for (c in 0..n) {
                                val x = pad + c * cellW
                                val a = Offset(x, pad + r * cellH)
                                val b = Offset(x, pad + (r + 1) * cellH)
                                if (vEdges[r][c]) {
                                    drawLine(VaultPalette.Indigo.copy(alpha = 0.28f), a, b, strokeWidth = 18f, cap = StrokeCap.Round)
                                    drawLine(if (won) VaultPalette.Emerald else VaultPalette.Indigo, a, b, strokeWidth = 9f, cap = StrokeCap.Round)
                                } else {
                                    drawLine(dashIdle, a, b, strokeWidth = 3f, cap = StrokeCap.Round)
                                }
                            }
                        }
                        // Corner dots
                        for (r in 0..n) {
                            for (c in 0..n) {
                                val pt = Offset(pad + c * cellW, pad + r * cellH)
                                drawCircle(dotColor, radius = 6.5f, center = pt)
                            }
                        }
                    }
                }
            }
        }

        // Prev / Undo / Clear / Next action bar
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    store.playTap()
                    puzzleIdx = (puzzleIdx - 1 + SLITHER_PUZZLES.size) % SLITHER_PUZZLES.size
                },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("← Prev", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    val prev = undoStack.lastOrNull() ?: return@OutlinedButton
                    hEdges = prev.first
                    vEdges = prev.second
                    undoStack = undoStack.dropLast(1)
                    store.playTap()
                },
                enabled = undoStack.isNotEmpty() && !won,
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    store.playTap()
                    undoStack = emptyList()
                    hEdges = List(n + 1) { List(n) { false } }
                    vEdges = List(n) { List(n + 1) { false } }
                    won = false
                },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = {
                    store.playTap()
                    puzzleIdx = (puzzleIdx + 1) % SLITHER_PUZZLES.size
                },
                modifier = Modifier.weight(1.2f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Next →", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}

// ==================== #30 SOKOBAN CRATES ====================
private val SOKOBAN_MAPS = listOf(
    listOf(
        "#######",
        "#.. . #",
        "# $ $ #",
        "#  @  #",
        "#  .  #",
        "#######"
    ),
    listOf(
        "#######",
        "# . . #",
        "# $$  #",
        "# @   #",
        "#   . #",
        "#######"
    ),
    listOf(
        "#######",
        "# .   #",
        "#  $  #",
        "#.$@$ #",
        "#  .  #",
        "#######"
    )
)

@Composable
fun SokobanCratesGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(0) }
    val raw = SOKOBAN_MAPS[levelIdx % SOKOBAN_MAPS.size]
    val rows = raw.size
    val cols = raw.first().length

    val walls = remember(levelIdx) {
        buildSet { for (r in 0 until rows) for (c in 0 until cols) if (raw[r][c] == '#') add(r to c) }
    }
    val docks = remember(levelIdx) {
        buildSet { for (r in 0 until rows) for (c in 0 until cols) if (raw[r][c] == '.') add(r to c) }
    }
    val initPlayer = remember(levelIdx) {
        (0 until rows).flatMap { r -> (0 until cols).map { c -> r to c } }.first { (r, c) -> raw[r][c] == '@' }
    }
    val initCrates = remember(levelIdx) {
        buildSet { for (r in 0 until rows) for (c in 0 until cols) if (raw[r][c] == '$') add(r to c) }
    }

    var player by remember(levelIdx) { mutableStateOf(initPlayer) }
    var crates by remember(levelIdx) { mutableStateOf(initCrates) }
    var undoStack by remember(levelIdx) { mutableStateOf<List<Pair<Pair<Int, Int>, Set<Pair<Int, Int>>>>>(emptyList()) }
    var moves by remember(levelIdx) { mutableStateOf(0) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    fun step(dr: Int, dc: Int) {
        if (won) return
        val next = (player.first + dr) to (player.second + dc)
        if (next in walls) { store.playError(); return }
        if (next in crates) {
            val pushTo = (next.first + dr) to (next.second + dc)
            if (pushTo in walls || pushTo in crates) { store.playError(); return }
            undoStack = (undoStack + (player to crates)).takeLast(40)
            val newCrates = (crates - next) + pushTo
            crates = newCrates
            player = next
            moves++
            store.playClack()
            if (newCrates.all { it in docks }) {
                won = true
                store.recordWin(GameId.SOKOBAN_CRATES, score = 150)
            }
        } else {
            undoStack = (undoStack + (player to crates)).takeLast(40)
            player = next
            moves++
            store.playTap()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Warehouse" to "#${levelIdx + 1}",
                "Docked" to "${crates.count { it in docks }}/${crates.size}",
                "Steps" to "$moves"
            )
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 380.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until rows) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until cols) {
                                val cell = r to c
                                val isWall = cell in walls
                                val isDock = cell in docks
                                val isCrate = cell in crates
                                val isPlayer = cell == player
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            when {
                                                isWall -> Color(0xFF334155)
                                                isCrate && isDock -> VaultPalette.Emerald
                                                isCrate -> VaultPalette.Gold
                                                isPlayer -> VaultPalette.Indigo
                                                isDock -> VaultPalette.Emerald.copy(alpha = 0.2f)
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isPlayer -> Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        isCrate -> Icon(Icons.Rounded.Inventory2, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        isDock -> Box(Modifier.size(10.dp).clip(CircleShape).background(VaultPalette.Emerald))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // D-pad + Undo/Reset
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { step(0, -1) }) { Icon(Icons.Rounded.ArrowBack, "Left") }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(onClick = { step(-1, 0) }) { Icon(Icons.Rounded.ArrowUpward, "Up") }
                FilledTonalIconButton(onClick = { step(1, 0) }) { Icon(Icons.Rounded.ArrowDownward, "Down") }
            }
            FilledTonalIconButton(onClick = { step(0, 1) }) { Icon(Icons.Rounded.ArrowForward, "Right") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    val prev = undoStack.lastOrNull() ?: return@OutlinedButton
                    undoStack = undoStack.dropLast(1)
                    player = prev.first
                    crates = prev.second
                    store.playTap()
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); if (won) levelIdx++ else { player = initPlayer; crates = initCrates; moves = 0; undoStack = emptyList() } },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Level" else "Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #31 POLYOMINO / TANGRAM FIT ====================
private data class PolyPiece(val id: Int, val name: String, val cells: List<Pair<Int, Int>>, val color: Color)

private data class PolyLevel(val title: String, val pieces: List<PolyPiece>)

private val POLY_LEVELS = listOf(
    PolyLevel(
        "Classic Quartet",
        listOf(
            PolyPiece(0, "L-Tile", listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), VaultPalette.Pink),
            PolyPiece(1, "Square", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), VaultPalette.Sky),
            PolyPiece(2, "Bar-4", listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), VaultPalette.Emerald),
            PolyPiece(3, "T-Tile", listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1), VaultPalette.Gold)
        )
    ),
    PolyLevel(
        "Twin L's & Blocks",
        listOf(
            PolyPiece(0, "L-Gold", listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), VaultPalette.Gold),
            PolyPiece(1, "L-Coral", listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), VaultPalette.Coral),
            PolyPiece(2, "Box-A", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), VaultPalette.Sky),
            PolyPiece(3, "Box-B", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), VaultPalette.Violet)
        )
    ),
    PolyLevel(
        "Zigzag Fit",
        listOf(
            PolyPiece(0, "S-Tile", listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1), VaultPalette.Emerald),
            PolyPiece(1, "L-Tile", listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), VaultPalette.Sky),
            PolyPiece(2, "J-Tile", listOf(0 to 1, 1 to 1, 2 to 0, 2 to 1), VaultPalette.Coral),
            PolyPiece(3, "Bar-4", listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), VaultPalette.Gold)
        )
    )
)

private fun rotateCells90(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val rotated = cells.map { (r, c) -> c to -r }
    val minR = rotated.minOf { it.first }
    val minC = rotated.minOf { it.second }
    return rotated.map { (r, c) -> (r - minR) to (c - minC) }
}

@Composable
fun TangramFitGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(0) }
    val level = POLY_LEVELS[levelIdx % POLY_LEVELS.size]
    val pieces = level.pieces
    var board by remember(levelIdx) { mutableStateOf(List(4) { List(4) { -1 } }) }
    var selectedPiece by remember(levelIdx) { mutableStateOf(0) }
    var rotations by remember(levelIdx) { mutableStateOf(List(4) { 0 }) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    // Drag-and-drop coordinates in root space
    var boardTopLeft by remember { mutableStateOf(Offset.Zero) }
    var boardSizePx by remember { mutableStateOf(0f) }
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }
    var draggingPieceId by remember(levelIdx) { mutableStateOf<Int?>(null) }
    var dragFingerRoot by remember(levelIdx) { mutableStateOf(Offset.Zero) }

    fun orientedCells(id: Int): List<Pair<Int, Int>> {
        var c = pieces[id].cells
        repeat(rotations[id] % 4) { c = rotateCells90(c) }
        return c
    }

    fun tryPlaceAt(pieceId: Int, anchorR: Int, anchorC: Int): Boolean {
        val shape = orientedCells(pieceId)
        val cleaned = board.map { row -> row.map { if (it == pieceId) -1 else it } }
        val targets = shape.map { (dr, dc) -> (anchorR + dr) to (anchorC + dc) }
        if (targets.all { (tr, tc) -> tr in 0..3 && tc in 0..3 && cleaned[tr][tc] == -1 }) {
            val next = cleaned.mapIndexed { ri, row ->
                row.mapIndexed { ci, v -> if ((ri to ci) in targets) pieceId else v }
            }
            board = next
            store.playClack()
            val nextFree = (0..3).firstOrNull { id -> next.flatten().none { it == id } }
            if (nextFree != null) selectedPiece = nextFree
            if (next.flatten().all { it >= 0 }) {
                won = true
                store.recordWin(GameId.TANGRAM_FIT, score = 160, message = "${level.title} Fitted!")
            }
            return true
        }
        return false
    }

    val ghostAnchor = remember(draggingPieceId, dragFingerRoot, boardTopLeft, boardSizePx, rotations) {
        val pid = draggingPieceId ?: return@remember null
        if (boardSizePx <= 1f) return@remember null
        val cellPx = boardSizePx / 4f
        val shape = orientedCells(pid)
        val maxR = shape.maxOf { it.first }
        val maxC = shape.maxOf { it.second }
        val relX = dragFingerRoot.x - boardTopLeft.x - (maxC + 1) * cellPx * 0.5f
        val relY = dragFingerRoot.y - boardTopLeft.y - (maxR + 1) * cellPx * 0.5f - cellPx * 0.65f
        val r = (relY / cellPx).roundToInt()
        val c = (relX / cellPx).roundToInt()
        if (r in -1..4 && c in -1..4) r to c else null
    }

    val ghostTargets = remember(ghostAnchor, draggingPieceId, board, rotations) {
        val pid = draggingPieceId ?: return@remember Pair(emptySet<Pair<Int, Int>>(), false)
        val (ar, ac) = ghostAnchor ?: return@remember Pair(emptySet<Pair<Int, Int>>(), false)
        val shape = orientedCells(pid)
        val cleaned = board.map { row -> row.map { if (it == pid) -1 else it } }
        val cells = shape.map { (dr, dc) -> (ar + dr) to (ac + dc) }
        val valid = cells.all { (tr, tc) -> tr in 0..3 && tc in 0..3 && cleaned[tr][tc] == -1 }
        cells.filter { (tr, tc) -> tr in 0..3 && tc in 0..3 }.toSet() to valid
    }

    val placedIds = board.flatten().filter { it >= 0 }.toSet()
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .widthIn(max = 540.dp)
            .fillMaxSize()
            .onGloballyPositioned { rootTopLeft = it.boundsInRoot().topLeft }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultStatBar(
                listOf(
                    "Level" to "#${levelIdx + 1} / ${POLY_LEVELS.size}",
                    "Placed" to "${placedIds.size}/4",
                    "Filled" to "${board.flatten().count { it >= 0 }}/16"
                )
            )
            Text(
                if (won) "Perfect 100% geometric fit!"
                else "Drag any block shape onto the 4×4 frame (tap a shape to select/rotate, tap placed blocks to lift).",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 310.dp)
                Surface(
                    modifier = Modifier
                        .size(side)
                        .onGloballyPositioned { coords ->
                            val rect = coords.boundsInRoot()
                            boardTopLeft = rect.topLeft
                            boardSizePx = rect.width
                        },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (r in 0..3) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (c in 0..3) {
                                    val owner = board[r][c]
                                    val inGhost = (r to c) in ghostTargets.first
                                    val ghostColor = if (ghostTargets.second) VaultPalette.Emerald.copy(alpha = 0.45f) else VaultPalette.Coral.copy(alpha = 0.45f)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    inGhost -> ghostColor
                                                    owner >= 0 -> pieces[owner].color
                                                    else -> MaterialTheme.colorScheme.background
                                                }
                                            )
                                            .border(
                                                if (inGhost) 2.dp else 1.dp,
                                                if (inGhost) (if (ghostTargets.second) VaultPalette.Emerald else VaultPalette.Coral)
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable(enabled = !won) {
                                                if (owner >= 0) {
                                                    board = board.map { row -> row.map { if (it == owner) -1 else it } }
                                                    selectedPiece = owner
                                                    store.playTap()
                                                    return@clickable
                                                }
                                                if (!tryPlaceAt(selectedPiece, r, c)) {
                                                    store.playError()
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Visual Polyomino Tray with Real Block Previews + Direct Drag-and-Drop
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pieces.forEach { piece ->
                    val isSel = selectedPiece == piece.id
                    val isPlaced = piece.id in placedIds
                    val shape = orientedCells(piece.id)
                    val rows = shape.maxOf { it.first } + 1
                    val cols = shape.maxOf { it.second } + 1
                    var slotRoot by remember { mutableStateOf(Offset.Zero) }
                    val latestGhost by rememberUpdatedState(ghostAnchor)
                    val latestWon by rememberUpdatedState(won)

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(68.dp)
                            .onGloballyPositioned { slotRoot = it.boundsInRoot().topLeft }
                            .pointerInput(levelIdx, piece.id) {
                                detectTapGestures {
                                    if (latestWon) return@detectTapGestures
                                    store.playTap()
                                    if (selectedPiece == piece.id) {
                                        rotations = rotations.mapIndexed { idx, rot -> if (idx == piece.id) (rot + 1) % 4 else rot }
                                    } else {
                                        selectedPiece = piece.id
                                    }
                                }
                            }
                            .pointerInput(levelIdx, piece.id) {
                                detectDragGestures(
                                    onDragStart = { local ->
                                        if (latestWon) return@detectDragGestures
                                        selectedPiece = piece.id
                                        draggingPieceId = piece.id
                                        dragFingerRoot = slotRoot + local
                                        store.playTap()
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        dragFingerRoot = slotRoot + change.position
                                    },
                                    onDragEnd = {
                                        val anchor = latestGhost
                                        if (anchor != null) {
                                            if (!tryPlaceAt(piece.id, anchor.first, anchor.second)) {
                                                store.playError()
                                            }
                                        }
                                        draggingPieceId = null
                                    },
                                    onDragCancel = { draggingPieceId = null }
                                )
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPlaced) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) piece.color else MaterialTheme.colorScheme.outline)
                    ) {
                        Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
                            if (isPlaced) {
                                Text("✓ Placed", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    for (rr in 0 until rows) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            for (cc in 0 until cols) {
                                                val filled = (rr to cc) in shape
                                                Box(
                                                    Modifier
                                                        .size(11.dp)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(if (filled) piece.color else Color.Transparent)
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

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { store.playTap(); levelIdx = (levelIdx - 1 + POLY_LEVELS.size) % POLY_LEVELS.size },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("← Prev", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                OutlinedButton(
                    onClick = {
                        store.playTap()
                        rotations = rotations.mapIndexed { idx, rot -> if (idx == selectedPiece) (rot + 1) % 4 else rot }
                    },
                    modifier = Modifier.weight(1.25f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("Rotate 90°", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                OutlinedButton(
                    onClick = { store.playTap(); board = List(4) { List(4) { -1 } }; won = false },
                    modifier = Modifier.weight(0.95f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                Button(
                    onClick = { store.playTap(); levelIdx = (levelIdx + 1) % POLY_LEVELS.size },
                    modifier = Modifier.weight(1.1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("Next →", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            }
        }

        // Floating dragged polyomino preview under finger
        draggingPieceId?.let { pid ->
            val shape = orientedCells(pid)
            val rows = shape.maxOf { it.first } + 1
            val cols = shape.maxOf { it.second } + 1
            val cellDp = with(density) { (if (boardSizePx > 1f) boardSizePx / 4.5f else 48f).toDp() }
            val pieceW = with(density) { (cellDp * cols).toPx() }
            val pieceH = with(density) { (cellDp * rows).toPx() }
            val rel = dragFingerRoot - rootTopLeft
            Box(
                modifier = Modifier
                    .zIndex(20f)
                    .offset {
                        IntOffset(
                            (rel.x - pieceW / 2f).roundToInt(),
                            (rel.y - pieceH * 0.95f).roundToInt()
                        )
                    }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (rr in 0 until rows) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (cc in 0 until cols) {
                                val filled = (rr to cc) in shape
                                Box(
                                    Modifier
                                        .size(cellDp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (filled) pieces[pid].color.copy(alpha = 0.92f) else Color.Transparent)
                                        .then(
                                            if (filled) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                                            else Modifier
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

// ==================== #32 LIGHTS OUT ====================
@Composable
fun LightsOutGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 320) }

    fun toggleCross(grid: List<List<Boolean>>, r: Int, c: Int): List<List<Boolean>> =
        grid.mapIndexed { ri, row ->
            row.mapIndexed { ci, lit ->
                if ((ri == r && ci == c) || abs(ri - r) + abs(ci - c) == 1) !lit else lit
            }
        }

    // Generate guaranteed-solvable board via 6 random reverse taps from all-off
    val initialBoard = remember(seed) {
        val rng = Random(seed * 53 + 9)
        var g = List(5) { List(5) { false } }
        repeat(6) {
            g = toggleCross(g, rng.nextInt(5), rng.nextInt(5))
        }
        if (g.flatten().none { it }) toggleCross(g, 2, 2) else g
    }

    var board by remember(seed) { mutableStateOf(initialBoard) }
    var moves by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Lit Lamps" to "${board.flatten().count { it }}", "Moves" to "$moves", "Puzzle" to "#$seed"))
        Text(
            if (won) "All lights extinguished in $moves moves!"
            else "Tap any lamp to flip it and its 4 orthogonal neighbors. Turn every lamp OFF.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0..4) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (c in 0..4) {
                                val lit = board[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (lit) VaultPalette.Gold else MaterialTheme.colorScheme.background)
                                        .border(
                                            1.2.dp,
                                            if (lit) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = !won) {
                                            val next = toggleCross(board, r, c)
                                            board = next
                                            moves++
                                            store.playClack()
                                            if (next.flatten().none { it }) {
                                                won = true
                                                store.recordWin(GameId.LIGHTS_OUT, score = (180 - moves * 4).coerceAtLeast(70))
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Lightbulb,
                                        null,
                                        tint = if (lit) Color(0xFF1E1B4B) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); board = initialBoard; moves = 0; won = false },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("New Grid", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #33 PIPE CIRCUIT ROTATE ====================
// Bitmask connections: 1 = Up, 2 = Right, 4 = Down, 8 = Left
private fun rotateMask90(mask: Int): Int {
    var out = 0
    if (mask and 1 != 0) out = out or 2
    if (mask and 2 != 0) out = out or 4
    if (mask and 4 != 0) out = out or 8
    if (mask and 8 != 0) out = out or 1
    return out
}

private fun generatePipeTree(seed: Int): List<List<Int>> {
    // Build a spanning tree on a 4×4 grid via DFS so 100% of tiles are guaranteed connectable
    val rng = Random(seed * 61 + 5)
    val masks = Array(4) { IntArray(4) }
    val visited = Array(4) { BooleanArray(4) }
    val dirs = listOf(Triple(-1, 0, 1 to 4), Triple(0, 1, 2 to 8), Triple(1, 0, 4 to 1), Triple(0, -1, 8 to 2))

    fun dfs(r: Int, c: Int) {
        visited[r][c] = true
        for ((dr, dc, bits) in dirs.shuffled(rng)) {
            val nr = r + dr; val nc = c + dc
            if (nr in 0..3 && nc in 0..3 && !visited[nr][nc]) {
                masks[r][c] = masks[r][c] or bits.first
                masks[nr][nc] = masks[nr][nc] or bits.second
                dfs(nr, nc)
            }
        }
    }
    dfs(1, 1)
    return List(4) { r -> List(4) { c -> masks[r][c] } }
}

private fun poweredNodes(grid: List<List<Int>>, src: Pair<Int, Int> = 1 to 1): Set<Pair<Int, Int>> {
    val powered = mutableSetOf<Pair<Int, Int>>()
    val q = ArrayDeque<Pair<Int, Int>>()
    q.add(src)
    val dirs = listOf(Triple(-1, 0, 1 to 4), Triple(0, 1, 2 to 8), Triple(1, 0, 4 to 1), Triple(0, -1, 8 to 2))
    while (q.isNotEmpty()) {
        val (r, c) = q.removeFirst()
        if ((r to c) in powered) continue
        powered.add(r to c)
        val m = grid[r][c]
        for ((dr, dc, bits) in dirs) {
            val nr = r + dr; val nc = c + dc
            if (nr in 0..3 && nc in 0..3 && (m and bits.first) != 0 && (grid[nr][nc] and bits.second) != 0) {
                if ((nr to nc) !in powered) q.add(nr to nc)
            }
        }
    }
    return powered
}

@Composable
fun PipeRotateGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 330) }
    val scrambled = remember(seed) {
        val solved = generatePipeTree(seed)
        val rng = Random(seed * 29 + 11)
        solved.map { row ->
            row.map { m ->
                var cur = m
                repeat(rng.nextInt(4)) { cur = rotateMask90(cur) }
                cur
            }
        }
    }
    var grid by remember(seed) { mutableStateOf(scrambled) }
    var moves by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    val powered = remember(grid) { poweredNodes(grid) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Powered" to "${powered.size}/16", "Rotations" to "$moves", "Circuit" to "#$seed"))
        Text(
            if (won) "Full copper circuit energized!"
            else "Tap any tile to rotate it 90° and route power from the glowing hub to all 16 tiles.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (r in 0..3) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (c in 0..3) {
                                val mask = grid[r][c]
                                val isPow = (r to c) in powered
                                val isSrc = r == 1 && c == 1
                                val pipeColor = if (isPow) VaultPalette.Sky else Color(0xFF64748B)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSrc) VaultPalette.Sky.copy(alpha = 0.22f) else MaterialTheme.colorScheme.background)
                                        .border(1.dp, if (isPow) VaultPalette.Sky.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                        .clickable(enabled = !won) {
                                            val next = grid.mapIndexed { ri, row ->
                                                row.mapIndexed { ci, m -> if (ri == r && ci == c) rotateMask90(m) else m }
                                            }
                                            grid = next
                                            moves++
                                            store.playClack()
                                            if (poweredNodes(next).size == 16) {
                                                won = true
                                                store.recordWin(GameId.PIPE_ROTATE, score = 160)
                                            }
                                        }
                                ) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val sw = size.minDimension * 0.22f
                                        if (mask and 1 != 0) drawLine(pipeColor, Offset(cx, cy), Offset(cx, 0f), strokeWidth = sw, cap = StrokeCap.Round)
                                        if (mask and 2 != 0) drawLine(pipeColor, Offset(cx, cy), Offset(size.width, cy), strokeWidth = sw, cap = StrokeCap.Round)
                                        if (mask and 4 != 0) drawLine(pipeColor, Offset(cx, cy), Offset(cx, size.height), strokeWidth = sw, cap = StrokeCap.Round)
                                        if (mask and 8 != 0) drawLine(pipeColor, Offset(cx, cy), Offset(0f, cy), strokeWidth = sw, cap = StrokeCap.Round)
                                        drawCircle(
                                            color = if (isSrc) VaultPalette.Gold else pipeColor,
                                            radius = if (isSrc) size.minDimension * 0.24f else sw * 0.65f,
                                            center = Offset(cx, cy)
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
            onClick = { store.playTap(); seed++ },
            modifier = Modifier.height(36.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
        ) { Text("New Circuit", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== #34 15-SLIDE PUZZLE (SWIPE & MULTI-TILE SLIDE GESTURES) ====================
@Composable
fun Slide15Game(state: TopGamesUiState, store: TopGamesStore) {
    var dim by remember { mutableStateOf(4) } // 3×3 or 4×4
    var seed by remember { mutableStateOf(1) }

    val initialTiles = remember(dim, seed) {
        val total = dim * dim
        val arr = MutableList(total) { if (it == total - 1) 0 else it + 1 }
        var blank = total - 1
        val rng = Random(seed * 97 + dim * 13)
        var lastBlank = -1
        repeat(dim * dim * 8) {
            val br = blank / dim; val bc = blank % dim
            val neighbors = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                .map { (dr, dc) -> (br + dr) to (bc + dc) }
                .filter { (r, c) -> r in 0 until dim && c in 0 until dim }
                .map { (r, c) -> r * dim + c }
                .filter { it != lastBlank }
            val pick = neighbors[rng.nextInt(neighbors.size)]
            arr[blank] = arr[pick]
            arr[pick] = 0
            lastBlank = blank
            blank = pick
        }
        arr.toList()
    }

    var tiles by remember(dim, seed) { mutableStateOf(initialTiles) }
    var undoStack by remember(dim, seed) { mutableStateOf<List<List<Int>>>(emptyList()) }
    var moves by remember(dim, seed) { mutableStateOf(0) }
    var won by remember(dim, seed) { mutableStateOf(false) }

    val targetSolved = remember(dim) { List(dim * dim) { if (it == dim * dim - 1) 0 else it + 1 } }

    fun slideFrom(r: Int, c: Int): Boolean {
        if (won || r !in 0 until dim || c !in 0 until dim) return false
        val blank = tiles.indexOf(0)
        val br = blank / dim; val bc = blank % dim
        if (r == br && c == bc) return false
        if (r != br && c != bc) return false
        val next = tiles.toMutableList()
        if (r == br) {
            val step = if (c < bc) -1 else 1
            var cur = bc
            while (cur != c) {
                next[br * dim + cur] = next[br * dim + (cur + step)]
                cur += step
            }
            next[r * dim + c] = 0
        } else {
            val step = if (r < br) -1 else 1
            var cur = br
            while (cur != r) {
                next[cur * dim + bc] = next[(cur + step) * dim + bc]
                cur += step
            }
            next[r * dim + c] = 0
        }
        undoStack = (undoStack + listOf(tiles)).takeLast(40)
        tiles = next
        moves++
        store.playClack()
        if (next == targetSolved) {
            won = true
            store.recordWin(GameId.SLIDE_15, score = (240 - moves).coerceAtLeast(90), message = "15-Slide Solved in $moves moves!")
        }
        return true
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Grid" to "${dim}×${dim}", "Moves" to "$moves", "Board" to "#$seed"))
        Text(
            if (won) "Perfectly ordered in $moves slides!"
            else "Swipe any tile (or whole row/column) toward the empty pocket, or tap to slide.",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = dim == 3, onClick = { store.playTap(); dim = 3 }, label = { Text("3×3 Quick", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) })
            FilterChip(selected = dim == 4, onClick = { store.playTap(); dim = 4 }, label = { Text("4×4 Classic 15", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) })
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            val latestTiles by rememberUpdatedState(tiles)
            val latestWon by rememberUpdatedState(won)

            Surface(
                modifier = Modifier
                    .size(side)
                    .pointerInput(dim, seed) {
                        var startOffset = Offset.Zero
                        var totalDrag = Offset.Zero
                        var fired = false
                        detectDragGestures(
                            onDragStart = { offset ->
                                startOffset = offset
                                totalDrag = Offset.Zero
                                fired = false
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (fired || latestWon) return@detectDragGestures
                                totalDrag += dragAmount
                                if (abs(totalDrag.x) > 22f || abs(totalDrag.y) > 22f) {
                                    fired = true
                                    val c0 = ((startOffset.x / size.width) * dim).toInt().coerceIn(0, dim - 1)
                                    val r0 = ((startOffset.y / size.height) * dim).toInt().coerceIn(0, dim - 1)
                                    val blank = latestTiles.indexOf(0)
                                    val br = blank / dim; val bc = blank % dim
                                    val dx = totalDrag.x; val dy = totalDrag.y
                                    val swipeHoriz = abs(dx) >= abs(dy)
                                    // Try sliding the touched tile in the swiped direction first
                                    val touchedMatches = if (swipeHoriz) {
                                        r0 == br && ((dx > 0 && c0 < bc) || (dx < 0 && c0 > bc))
                                    } else {
                                        c0 == bc && ((dy > 0 && r0 < br) || (dy < 0 && r0 > br))
                                    }
                                    if (touchedMatches) {
                                        slideFrom(r0, c0)
                                    } else {
                                        // Fallback: swipe direction anywhere slides the neighbor into the empty pocket
                                        val nr = if (!swipeHoriz) br + (if (dy > 0) -1 else 1) else br
                                        val nc = if (swipeHoriz) bc + (if (dx > 0) -1 else 1) else bc
                                        slideFrom(nr, nc)
                                    }
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until dim) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (c in 0 until dim) {
                                val idx = r * dim + c
                                val num = tiles[idx]
                                val correct = num != 0 && num == idx + 1
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                num == 0 -> MaterialTheme.colorScheme.background.copy(alpha = 0.7f)
                                                correct -> VaultPalette.Emerald.copy(alpha = 0.88f)
                                                else -> VaultPalette.Indigo
                                            }
                                        )
                                        .border(
                                            if (num == 0) 1.5.dp else 1.dp,
                                            if (num == 0) MaterialTheme.colorScheme.outline.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.25f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = !won && num != 0) {
                                            slideFrom(r, c)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (num != 0) {
                                        Text("$num", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    } else {
                                        Text("•", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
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
                    val prev = undoStack.lastOrNull() ?: return@OutlinedButton
                    tiles = prev
                    undoStack = undoStack.dropLast(1)
                    moves = (moves - 1).coerceAtLeast(0)
                    store.playTap()
                },
                enabled = undoStack.isNotEmpty() && !won,
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.weight(1.4f).height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("New Board", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
}
