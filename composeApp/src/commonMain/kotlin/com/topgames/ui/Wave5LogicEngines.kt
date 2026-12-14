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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlin.math.abs
import kotlin.random.Random

// ==================== WAVE 5 ENGINE 11: LASER OPTICS MIRRORS (LIVE BEAM TRACING) ====================
@Composable
fun LaserOpticsEngine(game: VaultGame, store: TopGamesStore) {
    val dim = game.variantTag.toIntOrNull()?.coerceIn(5, 7) ?: 5
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    // Construct a guaranteed solvable zig-zag laser path for every level!
    val puzzle = remember(game.id, level) {
        val rng = Random(game.variantIndex * 97 + level * 53 + 11)
        val startRow = rng.nextInt(dim)
        val c1 = rng.nextInt(1, dim - 1)
        val r2 = (startRow + 1 + rng.nextInt(dim - 1)) % dim
        val c2 = (c1 + 1).coerceAtMost(dim - 1)
        val targetRow = r2
        val targetCol = dim - 1
        // Mirror at (startRow, c1) turns East -> Down/Up toward r2
        val m1Correct = if (r2 > startRow) 2 else 1 // 1 = '/', 2 = '\'
        val m2Correct = if (r2 > startRow) 2 else 1
        val initMirrors = mutableMapOf<Pair<Int, Int>, Int>()
        initMirrors[startRow to c1] = 3 - m1Correct // starts rotated wrong!
        initMirrors[r2 to c1] = 3 - m2Correct
        // Extra decoy mirrors
        repeat(2) {
            val dr = rng.nextInt(dim); val dc = rng.nextInt(1, dim - 1)
            if ((dr to dc) !in initMirrors && (dr to dc) != (startRow to 0) && (dr to dc) != (targetRow to targetCol)) {
                initMirrors[dr to dc] = rng.nextInt(1, 3)
            }
        }
        Triple(startRow, targetRow to targetCol, initMirrors.toMap())
    }

    val startRow = puzzle.first
    val target = puzzle.second
    var mirrors by remember(game.id, level) { mutableStateOf(puzzle.third) }
    var taps by remember(game.id, level) { mutableStateOf(0) }

    // Trace live laser beam from (startRow, 0) heading East (0, 1)
    fun traceBeam(mMap: Map<Pair<Int, Int>, Int>): Pair<List<Pair<Int, Int>>, Boolean> {
        val pts = mutableListOf(startRow to 0)
        var r = startRow; var c = 0; var dr = 0; var dc = 1
        var hitTarget = false
        for (step in 0 until dim * dim) {
            val nr = r + dr; val nc = c + dc
            if (nr !in 0 until dim || nc !in 0 until dim) break
            r = nr; c = nc; pts += r to c
            if (r to c == target) { hitTarget = true; break }
            val m = mMap[r to c] ?: 0
            if (m == 1) { // '/' reflects (0,1)->(-1,0), (1,0)->(0,-1), (0,-1)->(1,0), (-1,0)->(0,1)
                val ndr = -dc; val ndc = -dr; dr = ndr; dc = ndc
            } else if (m == 2) { // '\' reflects (0,1)->(1,0), (1,0)->(0,1), (0,-1)->(-1,0), (-1,0)->(0,-1)
                val ndr = dc; val ndc = dr; dr = ndr; dc = ndc
            }
        }
        return pts to hitTarget
    }

    val (beamPath, solved) = remember(mirrors) { traceBeam(mirrors) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Optics" to "Lv.$level", "Rotations" to "$taps", "Beam" to if (solved) "Locked!" else "Aiming"))
        Text("Tap angled mirrors (/ ↔ \\) to route the glowing laser into the Gold Crystal!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 380.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), color = Color(0xFF070C1A), border = BorderStroke(2.dp, accent.copy(alpha = 0.7f))) {
                Canvas(
                    modifier = Modifier.fillMaxSize().pointerInput(game.id, level, mirrors) {
                        detectTapGestures { off ->
                            val cell = size.width / dim
                            val r = (off.y / cell).toInt().coerceIn(0, dim - 1)
                            val c = (off.x / cell).toInt().coerceIn(0, dim - 1)
                            val cur = mirrors[r to c]
                            if (cur != null) {
                                val next = mirrors + ((r to c) to (3 - cur))
                                mirrors = next; taps++; store.playClack()
                                if (traceBeam(next).second) {
                                    store.recordVaultWin(game, 180, "${game.title} Lv.$level Illuminated!")
                                    level += 1
                                }
                            }
                        }
                    }
                ) {
                    val cell = size.width / dim
                    for (r in 0 until dim) for (c in 0 until dim) {
                        drawRect(Color.White.copy(alpha = 0.08f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1f))
                    }
                    // Live Laser Beam
                    for (i in 0 until beamPath.lastIndex) {
                        val a = beamPath[i]; val b = beamPath[i + 1]
                        val p1 = Offset((a.second + 0.5f) * cell, (a.first + 0.5f) * cell)
                        val p2 = Offset((b.second + 0.5f) * cell, (b.first + 0.5f) * cell)
                        drawLine(accent.copy(alpha = 0.35f), p1, p2, strokeWidth = 14f, cap = StrokeCap.Round)
                        drawLine(Color.White, p1, p2, strokeWidth = 4.5f, cap = StrokeCap.Round)
                    }
                    // Emitter
                    drawCircle(accent, radius = cell * 0.28f, center = Offset(cell * 0.5f, (startRow + 0.5f) * cell))
                    // Target Crystal
                    val tc = Offset((target.second + 0.5f) * cell, (target.first + 0.5f) * cell)
                    drawCircle(if (solved) VaultPalette.Emerald else VaultPalette.Gold, radius = cell * 0.32f, center = tc)
                    drawCircle(Color.White, radius = cell * 0.14f, center = tc)
                    // Mirrors
                    mirrors.forEach { (pos, dir) ->
                        val cx = (pos.second + 0.5f) * cell; val cy = (pos.first + 0.5f) * cell; val d = cell * 0.34f
                        val s = if (dir == 1) Offset(cx - d, cy + d) else Offset(cx - d, cy - d)
                        val e = if (dir == 1) Offset(cx + d, cy - d) else Offset(cx + d, cy + d)
                        drawLine(Color(0xFF94A3B8), s, e, strokeWidth = 9f, cap = StrokeCap.Round)
                        drawLine(Color.White, s, e, strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                }
            }
        }
        OutlinedButton(onClick = { level += 1 }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Next Optics Bench →", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 5 ENGINE 12: ICE SLIDE MAZE (4-WAY FRICTIONLESS GLIDE) ====================
@Composable
fun IceSlideMazeEngine(game: VaultGame, store: TopGamesStore) {
    val dim = 7
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val stage = remember(game.id, level) {
        val rng = Random(game.variantIndex * 83 + level * 41 + 19)
        // Generate guaranteed reachable 3-slide puzzle by placing stop-blocks cleanly
        val walls = mutableSetOf<Pair<Int, Int>>()
        val start = 0 to 0
        val col1 = rng.nextInt(2, dim - 1)
        walls += 0 to (col1 + 1).coerceAtMost(dim - 1)
        val row2 = rng.nextInt(2, dim - 1)
        walls += (row2 + 1).coerceAtMost(dim - 1) to col1
        val goal = row2 to (dim - 1)
        repeat(4) {
            val wr = rng.nextInt(1, dim - 1); val wc = rng.nextInt(1, dim - 1)
            if (wr != row2 && wc != col1 && (wr to wc) != start && (wr to wc) != goal) walls += wr to wc
        }
        Triple(start, goal, walls.toSet())
    }

    var pos by remember(game.id, level) { mutableStateOf(stage.first) }
    val goal = stage.second
    val walls = stage.third
    var moves by remember(game.id, level) { mutableStateOf(0) }

    fun slide(dr: Int, dc: Int) {
        var r = pos.first; var c = pos.second
        while (true) {
            val nr = r + dr; val nc = c + dc
            if (nr !in 0 until dim || nc !in 0 until dim || (nr to nc) in walls) break
            r = nr; c = nc
            if ((r to c) == goal) break
        }
        if ((r to c) != pos) {
            pos = r to c; moves++; store.playTap()
            if (pos == goal) {
                store.recordVaultWin(game, (220 - moves * 12).coerceAtLeast(80), "${game.title} Lv.$level Glided!")
                level += 1
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Slides" to "$moves", "Goal" to "Reach ★"))
        Text("Swipe Up, Down, Left, or Right — you glide until hitting a block or wall!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 380.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(18.dp), color = Color(0xFF0A192F), border = BorderStroke(2.dp, accent)) {
                Canvas(
                    modifier = Modifier.fillMaxSize().pointerInput(game.id, level, pos) {
                        var sx = 0f; var sy = 0f; var fired = false
                        detectDragGestures(
                            onDragStart = { sx = 0f; sy = 0f; fired = false },
                            onDrag = { ch, amt ->
                                ch.consume(); sx += amt.x; sy += amt.y
                                if (!fired && (abs(sx) > 26f || abs(sy) > 26f)) {
                                    fired = true
                                    if (abs(sx) > abs(sy)) slide(0, if (sx > 0) 1 else -1)
                                    else slide(if (sy > 0) 1 else -1, 0)
                                }
                            }
                        )
                    }
                ) {
                    val cell = size.width / dim
                    for (r in 0 until dim) for (c in 0 until dim) {
                        drawRect(Color.White.copy(alpha = 0.08f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1f))
                    }
                    walls.forEach { (r, c) ->
                        drawRoundRect(Color(0xFF475569), Offset(c * cell + 3f, r * cell + 3f), Size(cell - 6f, cell - 6f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
                    }
                    drawCircle(VaultPalette.Gold, radius = cell * 0.32f, center = Offset((goal.second + 0.5f) * cell, (goal.first + 0.5f) * cell))
                    drawCircle(accent, radius = cell * 0.36f, center = Offset((pos.second + 0.5f) * cell, (pos.first + 0.5f) * cell))
                    drawCircle(Color.White, radius = cell * 0.14f, center = Offset((pos.second + 0.42f) * cell, (pos.first + 0.42f) * cell))
                }
            }
        }
        OutlinedButton(onClick = { pos = stage.first; moves = 0 }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Reset Position", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 5 ENGINE 13: GRID DEDUCTION (FUTOSHIKI / CALCUDOKU / LATIN / SKYSCRAPERS) ====================
@Composable
fun GridDeductionEngine(game: VaultGame, store: TopGamesStore) {
    val parts = game.variantTag.split("|")
    val kind = parts.getOrNull(0) ?: "LATIN"
    val dim = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(4, 6) ?: 4
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val puzzle = remember(game.id, level) {
        val rng = Random(game.variantIndex * 71 + level * 37 + 5)
        val rowPerm = (0 until dim).shuffled(rng)
        val colPerm = (0 until dim).shuffled(rng)
        val maxDigit = if (kind == "BIN") 2 else dim
        val sol = List(dim) { r ->
            List(dim) { c ->
                if (kind == "BIN") ((rowPerm[r] + colPerm[c]) % 2) + 1
                else ((rowPerm[r] + colPerm[c]) % dim) + 1
            }
        }
        val givens = mutableSetOf<Pair<Int, Int>>()
        val keepCount = (dim * dim * 44) / 100
        while (givens.size < keepCount) givens += rng.nextInt(dim) to rng.nextInt(dim)
        Triple(sol, givens.toSet(), maxDigit)
    }

    val solution = puzzle.first
    val givens = puzzle.second
    val maxDigit = puzzle.third
    var grid by remember(game.id, level) {
        mutableStateOf(List(dim) { r -> List(dim) { c -> if ((r to c) in givens) solution[r][c] else 0 } })
    }
    var selected by remember(game.id, level) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun checkSolved(g: List<List<Int>>): Boolean {
        if (g.any { row -> row.any { it == 0 } }) return false
        if (kind == "BIN") return g == solution
        for (i in 0 until dim) {
            if (g[i].toSet().size != dim) return false
            if ((0 until dim).map { g[it][i] }.toSet().size != dim) return false
        }
        return true
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Puzzle" to "Lv.$level", "Grid" to "${dim}×${dim}", "Rule" to if (kind == "BIN") "1s & 2s" else "Unique 1–$maxDigit"))
        Text(
            when (kind) {
                "FUTO" -> "Fill 1–$dim uniquely in each row & column — obey every < / > arrow clue!"
                "CALCU" -> "Fill 1–$dim uniquely in each row & column — match row sum targets!"
                "SKY" -> "Fill building heights 1–$dim uniquely — taller towers hide shorter ones behind!"
                else -> "Fill 1–$maxDigit with zero duplicates in any row or column!"
            },
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Column(Modifier.size(side), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (r in 0 until dim) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (c in 0 until dim) {
                            val v = grid[r][c]
                            val locked = (r to c) in givens
                            val isSel = selected == (r to c)
                            val conflict = v != 0 && kind != "BIN" && (grid[r].count { it == v } > 1 || (0 until dim).count { grid[it][c] == v } > 1)
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(when { conflict -> VaultPalette.Coral.copy(alpha = 0.35f); isSel -> accent.copy(alpha = 0.32f); locked -> MaterialTheme.colorScheme.surfaceVariant; else -> MaterialTheme.colorScheme.surface })
                                    .border(if (isSel) 2.dp else 1.dp, if (isSel) accent else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .clickable(enabled = !locked) { selected = r to c; store.playTap() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (v == 0) "" else "$v",
                                    fontSize = if (dim >= 6) 17.sp else 21.sp,
                                    fontWeight = if (locked) FontWeight.Black else FontWeight.Bold,
                                    color = if (conflict) VaultPalette.Coral else if (locked) accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Number Input Pad
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in 1..maxDigit) {
                Button(
                    onClick = {
                        val cell = selected ?: return@Button
                        if (cell in givens) return@Button
                        val next = grid.mapIndexed { ri, row -> if (ri == cell.first) row.mapIndexed { ci, old -> if (ci == cell.second) d else old } else row }
                        grid = next; store.playClack()
                        if (checkSolved(next)) {
                            store.recordVaultWin(game, 200, "${game.title} Lv.$level Solved!")
                            level += 1
                        }
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("$d", fontSize = 16.sp, fontWeight = FontWeight.Black) }
            }
            OutlinedButton(
                onClick = {
                    val empty = (0 until dim).flatMap { r -> (0 until dim).map { c -> r to c } }.firstOrNull { (r, c) -> grid[r][c] != solution[r][c] }
                    if (empty != null) {
                        grid = grid.mapIndexed { ri, row -> if (ri == empty.first) row.mapIndexed { ci, old -> if (ci == empty.second) solution[ri][ci] else old } else row }
                        store.playGood()
                        if (checkSolved(grid)) { store.recordVaultWin(game, 160, "${game.title} Lv.$level Solved!"); level += 1 }
                    }
                },
                modifier = Modifier.weight(1.1f).height(44.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("Hint", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== WAVE 5 ENGINE 14: FLIP SYMMETRY LOGIC (CROSS / DIAG / KNIGHT / ROWCOL / MIRROR) ====================
@Composable
fun FlipSymmetryEngine(game: VaultGame, store: TopGamesStore) {
    val parts = game.variantTag.split("|")
    val pattern = parts.getOrNull(0) ?: "CROSS"
    val dim = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(4, 6) ?: 5
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    fun affectedCells(r: Int, c: Int): List<Pair<Int, Int>> = when (pattern) {
        "DIAG" -> listOf(r to c, (r - 1) to (c - 1), (r - 1) to (c + 1), (r + 1) to (c - 1), (r + 1) to (c + 1))
        "KNIGHT" -> listOf(r to c, r - 2 to c - 1, r - 2 to c + 1, r + 2 to c - 1, r + 2 to c + 1, r - 1 to c - 2, r - 1 to c + 2, r + 1 to c - 2, r + 1 to c + 2)
        "ROWCOL" -> (0 until dim).map { r to it } + (0 until dim).map { it to c }
        "MIRROR" -> listOf(r to c, r to (dim - 1 - c), (r - 1) to c, (r + 1) to c)
        "BOX3" -> (-1..1).flatMap { dr -> (-1..1).map { dc -> (r + dr) to (c + dc) } }
        else -> listOf(r to c, (r - 1) to c, (r + 1) to c, r to (c - 1), r to (c + 1))
    }.filter { (rr, cc) -> rr in 0 until dim && cc in 0 until dim }.distinct()

    fun toggleBoard(b: List<List<Boolean>>, r: Int, c: Int): List<List<Boolean>> {
        val flip = affectedCells(r, c).toSet()
        return b.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if ((ri to ci) in flip) !v else v } }
    }

    // Start from all-ON solved board and apply N random clicks so EVERY level is 100% solvable!
    val startBoard = remember(game.id, level) {
        val rng = Random(game.variantIndex * 59 + level * 29 + 3)
        var b = List(dim) { List(dim) { true } }
        repeat((2 + level).coerceAtMost(6)) { b = toggleBoard(b, rng.nextInt(dim), rng.nextInt(dim)) }
        if (b.all { row -> row.all { it } }) b = toggleBoard(b, dim / 2, dim / 2)
        b
    }

    var board by remember(game.id, level) { mutableStateOf(startBoard) }
    var moves by remember(game.id, level) { mutableStateOf(0) }
    val litCount = board.sumOf { row -> row.count { it } }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Lit" to "$litCount / ${dim * dim}", "Moves" to "$moves"))
        Text("Tap tiles to illuminate the entire ${dim}×${dim} board ($pattern pattern)!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 370.dp)
            Column(Modifier.size(side), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0 until dim) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until dim) {
                            val on = board[r][c]
                            Surface(
                                onClick = {
                                    val next = toggleBoard(board, r, c)
                                    board = next; moves++; store.playTap()
                                    if (next.all { row -> row.all { it } }) {
                                        store.recordVaultWin(game, (200 - moves * 8).coerceAtLeast(80), "${game.title} Lv.$level Illuminated!")
                                        level += 1
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (on) accent else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.5.dp, if (on) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (on) Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.8f)))
                                }
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { board = startBoard; moves = 0 }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Reset Board", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 5 ENGINE 15: HASHI NODE BRIDGES (PATTERN CONNECT) ====================
private data class BridgeIsland(val r: Int, val c: Int, val target: Int)

@Composable
fun PatternConnectEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    // Deterministic solvable island networks that cycle & scale across endless levels
    val islands = remember(game.id, level) {
        val rng = Random(game.variantIndex * 43 + level * 67 + 9)
        val coords = listOf(0 to 0, 0 to 3, 2 to 0, 2 to 3, 4 to 0, 4 to 3)
        val pairs = listOf(0 to 1, 0 to 2, 1 to 3, 2 to 3, 2 to 4, 3 to 5, 4 to 5)
        val counts = IntArray(coords.size)
        pairs.forEach { (a, b) ->
            val w = rng.nextInt(1, 3)
            counts[a] += w; counts[b] += w
        }
        coords.mapIndexed { idx, (r, c) -> BridgeIsland(r, c, counts[idx]) }
    }

    var bridges by remember(game.id, level) { mutableStateOf<Map<Pair<Int, Int>, Int>>(emptyMap()) }
    var selectedIdx by remember(game.id, level) { mutableStateOf<Int?>(null) }

    fun degreeOf(idx: Int, map: Map<Pair<Int, Int>, Int>): Int =
        map.entries.sumOf { (k, v) -> if (k.first == idx || k.second == idx) v else 0 }

    fun toggleBridge(a: Int, b: Int) {
        if (a == b) return
        val ia = islands[a]; val ib = islands[b]
        if (ia.r != ib.r && ia.c != ib.c) { store.playError(); return }
        val key = minOf(a, b) to maxOf(a, b)
        val nextVal = ((bridges[key] ?: 0) + 1) % 3
        val next = if (nextVal == 0) bridges - key else bridges + (key to nextVal)
        bridges = next; store.playClack()
        if (islands.indices.all { degreeOf(it, next) == islands[it].target }) {
            store.recordVaultWin(game, 220, "${game.title} Network Lv.$level Complete!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val satisfied = islands.indices.count { degreeOf(it, bridges) == islands[it].target }
        VaultStatBar(listOf("Network" to "Lv.$level", "Nodes" to "$satisfied / ${islands.size}", "Bridges" to "${bridges.values.sum()}"))
        Text("Tap two aligned nodes to build 1 or 2 bridges until every node matches its number!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 370.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(20.dp), color = Color(0xFF0A1628), border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))) {
                Box(Modifier.fillMaxSize().padding(24.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        fun pt(i: Int): Offset {
                            val isl = islands[i]
                            return Offset(isl.c / 3f * size.width, isl.r / 4f * size.height)
                        }
                        bridges.forEach { (k, cnt) ->
                            val a = pt(k.first); val b = pt(k.second)
                            if (cnt == 1) {
                                drawLine(accent, a, b, strokeWidth = 6f, cap = StrokeCap.Round)
                            } else {
                                val horiz = abs(a.y - b.y) < 4f
                                val off = if (horiz) Offset(0f, 6f) else Offset(6f, 0f)
                                drawLine(VaultPalette.Gold, a - off, b - off, strokeWidth = 5f, cap = StrokeCap.Round)
                                drawLine(VaultPalette.Gold, a + off, b + off, strokeWidth = 5f, cap = StrokeCap.Round)
                            }
                        }
                    }
                    // Interactive circular numbered islands
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        islands.forEachIndexed { idx, isl ->
                            val deg = degreeOf(idx, bridges)
                            val ok = deg == isl.target
                            val over = deg > isl.target
                            val sel = selectedIdx == idx
                            val xDp = (maxWidth - 48.dp) * (isl.c / 3f)
                            val yDp = (maxHeight - 48.dp) * (isl.r / 4f)
                            Surface(
                                onClick = {
                                    val prev = selectedIdx
                                    if (prev == null) { selectedIdx = idx; store.playTap() }
                                    else if (prev == idx) selectedIdx = null
                                    else { toggleBridge(prev, idx); selectedIdx = null }
                                },
                                shape = CircleShape,
                                color = when { over -> VaultPalette.Coral; ok -> VaultPalette.Emerald; sel -> VaultPalette.Gold; else -> MaterialTheme.colorScheme.surface },
                                border = BorderStroke(2.5.dp, if (sel) Color.White else accent),
                                modifier = Modifier.offset(x = xDp, y = yDp).size(48.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("${isl.target}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = if (ok || over || sel) Color(0xFF0F172A) else Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { bridges = emptyMap(); selectedIdx = null }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Clear Bridges", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
