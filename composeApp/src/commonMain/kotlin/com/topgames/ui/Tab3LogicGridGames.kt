package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
    var difficulty by remember { mutableStateOf(0) } // 0 Easy (40), 1 Medium (34), 2 Hard (28)
    var seed by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 2301) }
    val cluesCount = when (difficulty) { 0 -> 40; 1 -> 34; else -> 28 }
    val (fixed, solution) = remember(seed, difficulty) { generateSudoku9x9(seed, cluesCount) }
    var board by remember(seed, difficulty) { mutableStateOf(fixed.map { it.toList() }) }
    var notes by remember(seed, difficulty) { mutableStateOf(List(9) { List(9) { emptySet<Int>() } }) }
    var noteMode by remember(seed, difficulty) { mutableStateOf(false) }
    var selected by remember(seed, difficulty) { mutableStateOf<Pair<Int, Int>?>(null) }
    var mistakes by remember(seed, difficulty) { mutableStateOf(0) }
    var won by remember(seed, difficulty) { mutableStateOf(false) }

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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Easy", "Medium", "Hard").forEachIndexed { idx, label ->
                FilterChip(
                    selected = difficulty == idx,
                    onClick = { store.playTap(); difficulty = idx },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }
            FilterChip(
                selected = noteMode,
                onClick = { store.playTap(); noteMode = !noteMode },
                label = { Text(if (noteMode) "Notes ON" else "Notes", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
            ) {
                Column(Modifier.fillMaxSize().padding(4.dp)) {
                    for (r in 0..8) {
                        val bottomGap = if (r == 2 || r == 5) 3.dp else 1.dp
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = if (r < 8) bottomGap else 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            for (c in 0..8) {
                                val rightGap = if (c == 2 || c == 5) 3.dp else 1.dp
                                val v = board[r][c]
                                val isFixed = fixed[r][c] != 0
                                val isSel = selected == (r to c)
                                val sameRowOrCol = selected?.let { (sr, sc) -> sr == r || sc == c || (sr / 3 == r / 3 && sc / 3 == c / 3) } == true
                                val sameDigit = selected?.let { (sr, sc) -> board[sr][sc] != 0 && board[sr][sc] == v } == true
                                val isWrong = v != 0 && v != solution[r][c]
                                val bg = when {
                                    isSel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                    isWrong -> VaultPalette.Coral.copy(alpha = 0.22f)
                                    sameDigit -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    sameRowOrCol -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                                    else -> MaterialTheme.colorScheme.background
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(end = if (c < 8) rightGap else 0.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(bg)
                                        .border(
                                            if (isSel) 1.5.dp else 0.5.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                            RoundedCornerShape(4.dp)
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
                                            fontSize = 15.sp,
                                            fontWeight = if (isFixed) FontWeight.Black else FontWeight.Bold,
                                            color = when {
                                                isWrong -> VaultPalette.Coral
                                                isFixed -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    } else if (notes[r][c].isNotEmpty()) {
                                        Text(
                                            notes[r][c].sorted().joinToString(""),
                                            fontSize = 8.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                    }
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
                        val pos = selected ?: return@Button
                        val (r, c) = pos
                        if (fixed[r][c] != 0 || won) return@Button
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
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("$d", fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val pos = selected ?: return@OutlinedButton
                    val (r, c) = pos
                    if (fixed[r][c] == 0 && !won) {
                        store.playTap()
                        board = board.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) 0 else v } }
                        notes = notes.mapIndexed { ri, row -> row.mapIndexed { ci, s -> if (ri == r && ci == c) emptySet() else s } }
                    }
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Erase", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val target = selected?.takeIf { (r, c) -> board[r][c] != solution[r][c] }
                        ?: (0..8).flatMap { r -> (0..8).map { c -> r to c } }.firstOrNull { (r, c) -> board[r][c] != solution[r][c] }
                    if (target != null) {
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
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Puzzle" else "New Board", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #24 NONOGRAM (PICROSS) ====================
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

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Puzzle" to "#${levelIdx + 1}",
                "Grid" to "${rowsCount}×${colsCount}",
                "Reveal" to if (won) level.title else "Hidden Art"
            )
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !markXMode,
                onClick = { store.playTap(); markXMode = false },
                label = { Text("Fill Square", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = markXMode,
                onClick = { store.playTap(); markXMode = true },
                label = { Text("Mark ×", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Column clue header row
                    Row(Modifier.fillMaxWidth().height(42.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Spacer(Modifier.width(48.dp))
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
                                    color = if (colDone) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    // Rows
                    for (r in 0 until rowsCount) {
                        val rowDone = lineClues(cells[r].map { it == 1 }) == rowClues[r]
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.width(48.dp), contentAlignment = Alignment.CenterEnd) {
                                Text(
                                    rowClues[r].joinToString(" "),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (rowDone) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }
                            for (c in 0 until colsCount) {
                                val st = cells[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            when (st) {
                                                1 -> VaultPalette.Violet
                                                2 -> MaterialTheme.colorScheme.surfaceVariant
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                                        .clickable(enabled = !won) {
                                            val nextVal = if (markXMode) {
                                                if (st == 2) 0 else 2
                                            } else {
                                                if (st == 1) 0 else 1
                                            }
                                            val updated = cells.mapIndexed { ri, row ->
                                                row.mapIndexed { ci, v -> if (ri == r && ci == c) nextVal else v }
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
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (st == 2) {
                                        Text("×", fontSize = 16.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); cells = List(rowsCount) { List(colsCount) { 0 } }; won = false },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); levelIdx++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Picross" else "Skip Puzzle", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #25 MINESWEEPER ====================
@Composable
fun MinesweeperGame(state: TopGamesUiState, store: TopGamesStore) {
    val size = 8
    val mineTotal = 10
    var round by remember { mutableStateOf(if (state.dailyModeActive) currentEpochDay().toInt() else 1) }
    var mines by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var revealed by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var flagged by remember(round) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var flagMode by remember(round) { mutableStateOf(false) }
    var status by remember(round) { mutableStateOf("Tap any cell — your first tap is always safe!") }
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

    val numColors = listOf(
        Color.Transparent, VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Coral,
        VaultPalette.Indigo, VaultPalette.Gold, VaultPalette.Pink, VaultPalette.Violet, Color.White
    )

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Mines" to "${(mineTotal - flagged.size).coerceAtLeast(0)}",
                "Cleared" to "${revealed.size}/${size * size - mineTotal}",
                "Tool" to if (flagMode) "Flag" else "Dig"
            )
        )
        Text(
            status,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                won -> VaultPalette.Emerald
                gameOver -> VaultPalette.Coral
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !flagMode,
                onClick = { store.playTap(); flagMode = false },
                label = { Text("Dig Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = flagMode,
                onClick = { store.playTap(); flagMode = true },
                label = { Text("Flag Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until size) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until size) {
                                val cell = r to c
                                val isRev = cell in revealed
                                val isMine = cell in mines
                                val isFlag = cell in flagged
                                val count = if (mines.isNotEmpty()) adjCount(mines, r, c) else 0
                                val bg = when {
                                    gameOver && isMine -> VaultPalette.Coral.copy(alpha = 0.85f)
                                    isRev -> MaterialTheme.colorScheme.background
                                    isFlag -> VaultPalette.Gold.copy(alpha = 0.25f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(bg)
                                        .border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                        .clickable(enabled = !gameOver && !won) {
                                            if (flagMode) {
                                                if (!isRev) {
                                                    store.playTap()
                                                    flagged = if (isFlag) flagged - cell else flagged + cell
                                                }
                                            } else {
                                                if (isFlag || isRev) return@clickable
                                                val activeMines = if (mines.isEmpty()) {
                                                    val safeZone = (-1..1).flatMap { dr -> (-1..1).map { dc -> (r + dr) to (c + dc) } }.toSet()
                                                    val candidates = (0 until size).flatMap { ri -> (0 until size).map { ci -> ri to ci } }
                                                        .filterNot { it in safeZone }
                                                        .shuffled(Random(round * 37 + r * 9 + c))
                                                    candidates.take(mineTotal).toSet().also { mines = it }
                                                } else mines

                                                if (cell in activeMines) {
                                                    gameOver = true
                                                    status = "Boom! Mine detonated — tap New Field to retry."
                                                    store.playError()
                                                } else {
                                                    val nextRev = floodReveal(activeMines, cell, revealed)
                                                    revealed = nextRev
                                                    store.playClack()
                                                    if (nextRev.size >= size * size - mineTotal) {
                                                        won = true
                                                        status = "Minefield Swept Clean!"
                                                        store.recordWin(GameId.MINESWEEPER, score = 180)
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        gameOver && isMine -> Icon(Icons.Rounded.BrightnessHigh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        isRev && count > 0 -> Text("$count", fontSize = 15.sp, fontWeight = FontWeight.Black, color = numColors[count])
                                        !isRev && isFlag -> Icon(Icons.Rounded.Flag, null, tint = VaultPalette.Gold, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { store.playTap(); round++ },
            modifier = Modifier.height(36.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
        ) { Text("New Minefield", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== #26 COLOR FLOW (NUMBERLINK) ====================
private data class FlowPuzzle(
    val size: Int,
    val pairs: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>
)

private val FLOW_PUZZLES = listOf(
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
    )
)

@Composable
fun ColorFlowGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(0) }
    val puzzle = FLOW_PUZZLES[levelIdx % FLOW_PUZZLES.size]
    val palette = listOf(VaultPalette.Coral, VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Gold, VaultPalette.Violet)

    var paths by remember(levelIdx) {
        mutableStateOf(puzzle.pairs.mapIndexed { idx, (a, _) -> idx to listOf(a) }.toMap())
    }
    var activeColor by remember(levelIdx) { mutableStateOf(0) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    fun endpointOwner(cell: Pair<Int, Int>): Int? =
        puzzle.pairs.indexOfFirst { (a, b) -> a == cell || b == cell }.takeIf { it >= 0 }

    fun isPairComplete(colorIdx: Int, map: Map<Int, List<Pair<Int, Int>>>): Boolean {
        val (a, b) = puzzle.pairs[colorIdx]
        val p = map[colorIdx].orEmpty()
        return p.size >= 2 && ((p.first() == a && p.last() == b) || (p.first() == b && p.last() == a))
    }

    val completedCount = puzzle.pairs.indices.count { isPairComplete(it, paths) }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Level" to "#${levelIdx + 1}",
                "Connected" to "$completedCount/${puzzle.pairs.size}",
                "Active" to "Pipe ${activeColor + 1}"
            )
        )
        Text(
            if (won) "All glowing pipes connected cleanly!"
            else "Select a colored dot, then tap adjacent tiles step-by-step to link its twin without crossing.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            puzzle.pairs.indices.forEach { idx ->
                val done = isPairComplete(idx, paths)
                Surface(
                    onClick = { store.playTap(); activeColor = idx },
                    shape = CircleShape,
                    color = palette[idx % palette.size].copy(alpha = if (activeColor == idx) 1f else 0.35f),
                    border = BorderStroke(if (activeColor == idx) 2.5.dp else 1.dp, Color.White.copy(alpha = 0.8f)),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (done) "✓" else "${idx + 1}", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (r in 0 until puzzle.size) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (c in 0 until puzzle.size) {
                                val cell = r to c
                                val epOwner = endpointOwner(cell)
                                val pathOwner = paths.entries.firstOrNull { cell in it.value }?.key
                                val owner = epOwner ?: pathOwner
                                val tint = owner?.let { palette[it % palette.size] }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tint?.copy(alpha = if (epOwner != null) 0.32f else 0.62f) ?: MaterialTheme.colorScheme.background)
                                        .border(
                                            if (owner == activeColor) 2.dp else 1.dp,
                                            tint ?: MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable(enabled = !won) {
                                            if (epOwner != null && epOwner != activeColor) {
                                                // Switch active pipe & restart from that endpoint
                                                activeColor = epOwner
                                                paths = paths + (epOwner to listOf(cell))
                                                store.playTap()
                                                return@clickable
                                            }
                                            if (epOwner == activeColor) {
                                                val cur = paths[activeColor].orEmpty()
                                                val last = cur.lastOrNull()
                                                if (last != null && abs(last.first - r) + abs(last.second - c) == 1 && cell !in cur) {
                                                    val nextPaths = paths + (activeColor to (cur + cell))
                                                    paths = nextPaths
                                                    store.playGood()
                                                    if (puzzle.pairs.indices.all { isPairComplete(it, nextPaths) }) {
                                                        won = true
                                                        store.recordWin(GameId.COLOR_FLOW, score = 140)
                                                    }
                                                } else {
                                                    paths = paths + (activeColor to listOf(cell))
                                                    store.playTap()
                                                }
                                                return@clickable
                                            }
                                            val cur = paths[activeColor].orEmpty()
                                            val last = cur.lastOrNull()
                                            if (cell in cur) {
                                                val idxIn = cur.indexOf(cell)
                                                paths = paths + (activeColor to cur.take(idxIn + 1))
                                                store.playTap()
                                            } else if (last != null && abs(last.first - r) + abs(last.second - c) == 1) {
                                                // Do not cross another pipe's endpoint; trim conflicting pipe cleanly
                                                val cleaned = paths.mapValues { (k, v) ->
                                                    if (k == activeColor) v + cell
                                                    else if (cell in v) v.take(v.indexOf(cell))
                                                    else v
                                                }
                                                paths = cleaned
                                                store.playClack()
                                            } else {
                                                store.playError()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (epOwner != null) {
                                        Box(
                                            modifier = Modifier.size(26.dp).clip(CircleShape).background(palette[epOwner % palette.size]),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("${epOwner + 1}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                                        }
                                    } else if (pathOwner != null) {
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    store.playTap()
                    paths = puzzle.pairs.mapIndexed { idx, (a, _) -> idx to listOf(a) }.toMap()
                    won = false
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); levelIdx++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Board" else "Switch Level", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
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
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Top sum header row
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Σ", fontSize = 20.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                        }
                        for (c in 0..2) {
                            val colVals = (0..2).map { r -> grid[r][c] }
                            val colOk = colVals.all { it != 0 } && colVals.distinct().size == 3 && colVals.sum() == colTargets[c]
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(if (colOk) VaultPalette.Emerald.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("↓ ${colTargets[c]}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (colOk) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    // 3 playable rows
                    for (r in 0..2) {
                        val rowVals = grid[r]
                        val rowOk = rowVals.all { it != 0 } && rowVals.distinct().size == 3 && rowVals.sum() == rowTargets[r]
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(if (rowOk) VaultPalette.Emerald.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${rowTargets[r]} →", fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (rowOk) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurface)
                            }
                            for (c in 0..2) {
                                val isSel = selected == (r to c)
                                val v = grid[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else MaterialTheme.colorScheme.background)
                                        .border(if (isSel) 2.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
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
                                        color = if (r == 0 && c == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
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
    )
)

@Composable
fun SlitherlinkLoopGame(state: TopGamesUiState, store: TopGamesStore) {
    var puzzleIdx by remember { mutableStateOf(0) }
    val puzzle = SLITHER_PUZZLES[puzzleIdx % SLITHER_PUZZLES.size]
    val n = 3 // 3×3 cells
    var hEdges by remember(puzzleIdx) { mutableStateOf(List(n + 1) { List(n) { false } }) }
    var vEdges by remember(puzzleIdx) { mutableStateOf(List(n) { List(n + 1) { false } }) }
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
            store.recordWin(GameId.SLITHERLINK_LOOP, score = 170)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Loop" to "#${puzzleIdx + 1}", "Edges" to "${hEdges.sumOf { r -> r.count { it } } + vEdges.sumOf { r -> r.count { it } }}", "State" to if (won) "Closed!" else "Building"))
        Text(
            "Tap the dashes between dots to form ONE closed loop matching every cell's edge number.",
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
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    for (r in 0..n) {
                        // Horizontal edge row (dot - hEdge - dot ...)
                        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            for (c in 0 until n) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                                val on = hEdges[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(18.dp)
                                        .clickable(enabled = !won) {
                                            val nh = hEdges.mapIndexed { ri, row -> row.mapIndexed { ci, b -> if (ri == r && ci == c) !b else b } }
                                            hEdges = nh
                                            store.playClack()
                                            checkSolved(nh, vEdges)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(if (on) 5.dp else 2.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (on) VaultPalette.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                    )
                                }
                            }
                            Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                        }

                        if (r < n) {
                            // Vertical edges + Clue numbers row
                            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                for (c in 0 until n) {
                                    val onL = vEdges[r][c]
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .fillMaxHeight()
                                            .clickable(enabled = !won) {
                                                val nv = vEdges.mapIndexed { ri, row -> row.mapIndexed { ci, b -> if (ri == r && ci == c) !b else b } }
                                                vEdges = nv
                                                store.playClack()
                                                checkSolved(hEdges, nv)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            Modifier.fillMaxHeight().padding(vertical = 4.dp).width(if (onL) 5.dp else 2.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (onL) VaultPalette.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                        )
                                    }
                                    val cl = puzzle.clues[r][c]
                                    val cnt = cellEdgeCount(hEdges, vEdges, r, c)
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        if (cl != null) {
                                            Text(
                                                "$cl",
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Black,
                                                color = when {
                                                    cnt == cl -> VaultPalette.Emerald
                                                    cnt > cl -> VaultPalette.Coral
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    }
                                }
                                // Rightmost vertical edge
                                val onR = vEdges[r][n]
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .fillMaxHeight()
                                        .clickable(enabled = !won) {
                                            val nv = vEdges.mapIndexed { ri, row -> row.mapIndexed { ci, b -> if (ri == r && ci == n) !b else b } }
                                            vEdges = nv
                                            store.playClack()
                                            checkSolved(hEdges, nv)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.fillMaxHeight().padding(vertical = 4.dp).width(if (onR) 5.dp else 2.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (onR) VaultPalette.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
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
                onClick = {
                    store.playTap()
                    hEdges = List(n + 1) { List(n) { false } }
                    vEdges = List(n) { List(n + 1) { false } }
                    won = false
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); puzzleIdx++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Loop" else "Next Puzzle", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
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

private val POLY_PIECES = listOf(
    PolyPiece(0, "L-Tile", listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), VaultPalette.Pink),
    PolyPiece(1, "Square", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), VaultPalette.Sky),
    PolyPiece(2, "Bar-4", listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), VaultPalette.Emerald),
    PolyPiece(3, "T-Tile", listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1), VaultPalette.Gold)
)

private fun rotateCells90(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val rotated = cells.map { (r, c) -> c to -r }
    val minR = rotated.minOf { it.first }
    val minC = rotated.minOf { it.second }
    return rotated.map { (r, c) -> (r - minR) to (c - minC) }
}

@Composable
fun TangramFitGame(state: TopGamesUiState, store: TopGamesStore) {
    var round by remember { mutableStateOf(1) }
    var board by remember(round) { mutableStateOf(List(4) { List(4) { -1 } }) }
    var selectedPiece by remember(round) { mutableStateOf(0) }
    var rotations by remember(round) { mutableStateOf(List(4) { 0 }) }
    var won by remember(round) { mutableStateOf(false) }

    fun orientedCells(id: Int): List<Pair<Int, Int>> {
        var c = POLY_PIECES[id].cells
        repeat(rotations[id] % 4) { c = rotateCells90(c) }
        return c
    }

    val placedIds = board.flatten().filter { it >= 0 }.toSet()

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Placed" to "${placedIds.size}/4", "Filled" to "${board.flatten().count { it >= 0 }}/16", "Round" to "#$round"))
        Text(
            if (won) "Perfect 100% geometric coverage!"
            else "Choose a polyomino, rotate it if needed, and tap any cell on the 4×4 silhouette to snap it in.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 320.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (r in 0..3) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (c in 0..3) {
                                val owner = board[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (owner >= 0) POLY_PIECES[owner].color else MaterialTheme.colorScheme.background)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .clickable(enabled = !won) {
                                            if (owner >= 0) {
                                                // Remove tapped piece
                                                board = board.map { row -> row.map { if (it == owner) -1 else it } }
                                                selectedPiece = owner
                                                store.playTap()
                                                return@clickable
                                            }
                                            val shape = orientedCells(selectedPiece)
                                            // Remove old placement of selectedPiece first
                                            val cleaned = board.map { row -> row.map { if (it == selectedPiece) -1 else it } }
                                            val targets = shape.map { (dr, dc) -> (r + dr) to (c + dc) }
                                            if (targets.all { (tr, tc) -> tr in 0..3 && tc in 0..3 && cleaned[tr][tc] == -1 }) {
                                                val next = cleaned.mapIndexed { ri, row ->
                                                    row.mapIndexed { ci, v -> if ((ri to ci) in targets) selectedPiece else v }
                                                }
                                                board = next
                                                store.playClack()
                                                val nextFree = (0..3).firstOrNull { id -> next.flatten().none { it == id } }
                                                if (nextFree != null) selectedPiece = nextFree
                                                if (next.flatten().all { it >= 0 }) {
                                                    won = true
                                                    store.recordWin(GameId.TANGRAM_FIT, score = 150)
                                                }
                                            } else {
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

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            POLY_PIECES.forEach { piece ->
                val isSel = selectedPiece == piece.id
                val isPlaced = piece.id in placedIds
                Surface(
                    onClick = { store.playTap(); selectedPiece = piece.id },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = piece.color.copy(alpha = if (isPlaced) 0.22f else if (isSel) 0.9f else 0.45f),
                    border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color.White else piece.color)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (isPlaced) "${piece.name} ✓" else piece.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    store.playTap()
                    rotations = rotations.mapIndexed { idx, rot -> if (idx == selectedPiece) (rot + 1) % 4 else rot }
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Rotate 90°", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); round++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("Reset Board", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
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

// ==================== #34 15-SLIDE PUZZLE ====================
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
    var moves by remember(dim, seed) { mutableStateOf(0) }
    var won by remember(dim, seed) { mutableStateOf(false) }

    val targetSolved = remember(dim) { List(dim * dim) { if (it == dim * dim - 1) 0 else it + 1 } }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Grid" to "${dim}×${dim}", "Moves" to "$moves", "Status" to if (won) "Solved!" else "Sliding"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = dim == 3, onClick = { store.playTap(); dim = 3 }, label = { Text("3×3 Quick", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
            FilterChip(selected = dim == 4, onClick = { store.playTap(); dim = 4 }, label = { Text("4×4 Classic 15", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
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
                                                num == 0 -> MaterialTheme.colorScheme.background
                                                correct -> VaultPalette.Emerald.copy(alpha = 0.85f)
                                                else -> VaultPalette.Indigo
                                            }
                                        )
                                        .clickable(enabled = !won && num != 0) {
                                            val blank = tiles.indexOf(0)
                                            val br = blank / dim; val bc = blank % dim
                                            if (abs(br - r) + abs(bc - c) == 1) {
                                                val next = tiles.toMutableList()
                                                next[blank] = num
                                                next[idx] = 0
                                                tiles = next
                                                moves++
                                                store.playClack()
                                                if (next == targetSolved) {
                                                    won = true
                                                    store.recordWin(GameId.SLIDE_15, score = (220 - moves).coerceAtLeast(90))
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (num != 0) {
                                        Text("$num", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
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
        ) { Text("Shuffle New Board", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}
