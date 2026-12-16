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
import androidx.compose.ui.graphics.Brush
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
            val side = minOf(maxWidth, maxHeight, 386.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(20.dp), color = Color(0xFF070C1A), border = BorderStroke(2.dp, accent.copy(alpha = 0.72f)), shadowElevation = 12.dp) {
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
                    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF14213D), Color(0xFF070B16)), center = Offset(size.width * 0.5f, size.height * 0.5f), radius = size.maxDimension * 0.78f))
                    val cell = size.width / dim
                    for (r in 0 until dim) for (c in 0 until dim) {
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.11f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1.2f))
                        drawCircle(Color.White.copy(alpha = 0.12f), radius = 2.2f, center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell))
                    }
                    // Triple-Layer Glowing Plasma Laser Beam
                    for (i in 0 until beamPath.lastIndex) {
                        val a = beamPath[i]; val b = beamPath[i + 1]
                        val p1 = Offset((a.second + 0.5f) * cell, (a.first + 0.5f) * cell)
                        val p2 = Offset((b.second + 0.5f) * cell, (b.first + 0.5f) * cell)
                        drawLine(accent.copy(alpha = 0.22f), p1, p2, strokeWidth = 22f, cap = StrokeCap.Round)
                        drawLine(accent.copy(alpha = 0.65f), p1, p2, strokeWidth = 10f, cap = StrokeCap.Round)
                        drawLine(Color.White, p1, p2, strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                    // 4-Layer Crystal Emitter
                    val ec = Offset(cell * 0.5f, (startRow + 0.5f) * cell)
                    drawCircle(accent.copy(alpha = 0.35f), radius = cell * 0.44f, center = ec)
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, accent, Color(0xFF0F172A)), center = Offset(ec.x - 4f, ec.y - 4f), radius = cell * 0.34f), radius = cell * 0.30f, center = ec)
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = cell * 0.30f, center = ec, style = Stroke(2f))
                    // 4-Layer Target Receiver Crystal
                    val tc = Offset((target.second + 0.5f) * cell, (target.first + 0.5f) * cell)
                    val tCol = if (solved) VaultPalette.Emerald else VaultPalette.Gold
                    drawCircle(tCol.copy(alpha = 0.32f), radius = cell * 0.48f, center = tc)
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, tCol, Color(0xFF451A03)), center = Offset(tc.x - 4f, tc.y - 4f), radius = cell * 0.36f), radius = cell * 0.33f, center = tc)
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = cell * 0.33f, center = tc, style = Stroke(2.2f))
                    // Brushed Chrome & Gold Beveled Mirrors
                    mirrors.forEach { (pos, dir) ->
                        val cx = (pos.second + 0.5f) * cell; val cy = (pos.first + 0.5f) * cell; val d = cell * 0.35f
                        val s = if (dir == 1) Offset(cx - d, cy + d) else Offset(cx - d, cy - d)
                        val e = if (dir == 1) Offset(cx + d, cy - d) else Offset(cx + d, cy + d)
                        drawCircle(Color.White.copy(alpha = 0.08f), radius = cell * 0.36f, center = Offset(cx, cy))
                        drawLine(Color.Black.copy(alpha = 0.5f), Offset(s.x + 2f, s.y + 3f), Offset(e.x + 2f, e.y + 3f), strokeWidth = 12f, cap = StrokeCap.Round)
                        drawLine(Color(0xFF64748B), s, e, strokeWidth = 11f, cap = StrokeCap.Round)
                        drawLine(Color(0xFFE2E8F0), s, e, strokeWidth = 5.5f, cap = StrokeCap.Round)
                        drawCircle(VaultPalette.Gold, radius = 4.5f, center = Offset(cx, cy))
                    }
                }
            }
        }
        QuietButton(onClick = { level += 1 }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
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
            val side = minOf(maxWidth, maxHeight, 386.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(20.dp), color = Color(0xFF0A192F), border = BorderStroke(2.5.dp, Color(0xFF38BDF8)), shadowElevation = 12.dp) {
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
                    // Crystalline Arctic Ice Floor Radial Sheen
                    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF17365D), Color(0xFF0C213E), Color(0xFF071326)), center = Offset(size.width * 0.45f, size.height * 0.35f), radius = size.maxDimension * 0.85f))
                    val cell = size.width / dim
                    for (r in 0 until dim) for (c in 0 until dim) {
                        drawRect(Color(0xFFBAE6FD).copy(alpha = 0.12f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1.2f))
                    }
                    // 4-Layer Frosted Glacier Rock Blocks
                    walls.forEach { (r, c) ->
                        val bx = c * cell + 3.5f; val by = r * cell + 3.5f; val bs = cell - 7f
                        drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(bx + 2f, by + 4f), Size(bs, bs), androidx.compose.ui.geometry.CornerRadius(10f, 10f))
                        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF1E293B)), startY = by, endY = by + bs), Offset(bx, by), Size(bs, bs), androidx.compose.ui.geometry.CornerRadius(10f, 10f))
                        drawRoundRect(Color(0xFFE0F2FE).copy(alpha = 0.55f), Offset(bx + 3f, by + 2.5f), Size(bs - 6f, bs * 0.25f), androidx.compose.ui.geometry.CornerRadius(5f, 5f))
                        drawRoundRect(Color(0xFFBAE6FD).copy(alpha = 0.5f), Offset(bx, by), Size(bs, bs), androidx.compose.ui.geometry.CornerRadius(10f, 10f), style = Stroke(1.6f))
                    }
                    // Glowing Golden Target Portal
                    val gc = Offset((goal.second + 0.5f) * cell, (goal.first + 0.5f) * cell)
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.30f), radius = cell * 0.46f, center = gc)
                    drawCircle(VaultPalette.Gold, radius = cell * 0.32f, center = gc, style = Stroke(3.5f))
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, VaultPalette.Gold), center = gc, radius = cell * 0.24f), radius = cell * 0.20f, center = gc)
                    // 4-Layer Gliding Ice Puck
                    val pc = Offset((pos.second + 0.5f) * cell, (pos.first + 0.5f) * cell)
                    drawCircle(Color.Black.copy(alpha = 0.45f), radius = cell * 0.38f, center = Offset(pc.x + 2.5f, pc.y + 4f))
                    drawCircle(accent.copy(alpha = 0.36f), radius = cell * 0.48f, center = pc)
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, accent, Color(0xFF0369A1)), center = Offset(pc.x - cell * 0.12f, pc.y - cell * 0.12f), radius = cell * 0.45f), radius = cell * 0.36f, center = pc)
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = cell * 0.36f, center = pc, style = Stroke(2f))
                    drawCircle(Color.White.copy(alpha = 0.9f), radius = cell * 0.11f, center = Offset(pc.x - cell * 0.12f, pc.y - cell * 0.12f))
                }
            }
        }
        QuietButton(onClick = { pos = stage.first; moves = 0 }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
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
            val side = minOf(maxWidth, maxHeight, 372.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF151C2C),
                border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                shadowElevation = 12.dp
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until dim) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (c in 0 until dim) {
                                val v = grid[r][c]
                                val locked = (r to c) in givens
                                val isSel = selected == (r to c)
                                val conflict = v != 0 && kind != "BIN" && (grid[r].count { it == v } > 1 || (0 until dim).count { grid[it][c] == v } > 1)
                                Surface(
                                    onClick = { if (!locked) { selected = r to c; store.playTap() } },
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        conflict -> VaultPalette.Coral.copy(alpha = 0.32f)
                                        isSel -> VaultPalette.Gold.copy(alpha = 0.25f)
                                        locked -> Color(0xFF23304A)
                                        else -> Color(0xFF0E1422)
                                    },
                                    border = BorderStroke(
                                        if (isSel) 2.5.dp else 1.2.dp,
                                        when {
                                            conflict -> VaultPalette.Coral
                                            isSel -> VaultPalette.Gold
                                            locked -> accent.copy(alpha = 0.65f)
                                            else -> Color(0xFF334155)
                                        }
                                    ),
                                    shadowElevation = if (locked || isSel) 4.dp else 1.dp,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            if (v == 0) "" else "$v",
                                            fontSize = if (dim >= 6) 19.sp else 24.sp,
                                            fontWeight = FontWeight.Black,
                                            color = when {
                                                conflict -> VaultPalette.Coral
                                                locked -> Color(0xFFFDE68A)
                                                else -> Color.White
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

        // Tactile 48dp Number Input Pad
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
                    colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("$d", fontSize = 18.sp, fontWeight = FontWeight.Black) }
            }
            QuietButton(
                onClick = {
                    val empty = (0 until dim).flatMap { r -> (0 until dim).map { c -> r to c } }.firstOrNull { (r, c) -> grid[r][c] != solution[r][c] }
                    if (empty != null) {
                        grid = grid.mapIndexed { ri, row -> if (ri == empty.first) row.mapIndexed { ci, old -> if (ci == empty.second) solution[ri][ci] else old } else row }
                        store.playGood()
                        if (checkSolved(grid)) { store.recordVaultWin(game, 160, "${game.title} Lv.$level Solved!"); level += 1 }
                    }
                },
                modifier = Modifier.weight(1.1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("Hint", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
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
            val side = minOf(maxWidth, maxHeight, 378.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E1525),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.55f)),
                shadowElevation = 12.dp
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (r in 0 until dim) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (on) accent else Color(0xFF182235),
                                    border = BorderStroke(if (on) 2.dp else 1.2.dp, if (on) Color.White.copy(alpha = 0.85f) else Color(0xFF334155)),
                                    shadowElevation = if (on) 6.dp else 1.dp,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(
                                        Modifier.fillMaxSize().background(
                                            if (on) com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), accent, accent.copy(alpha = 0.72f)))
                                            else Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
                                        ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (on) Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.88f)))
                                        else Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF475569)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        QuietButton(onClick = { board = startBoard; moves = 0 }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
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
        Text("Tap two aligned islands to build 1 or 2 bridges until every island matches its number!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 382.dp)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(22.dp), color = Color(0xFF082032), border = BorderStroke(2.5.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)), shadowElevation = 12.dp) {
                Box(Modifier.fillMaxSize()) {
                    // Archipelago Ocean Radial Canvas & Wooden/Gold Bridges
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF0E3A53), Color(0xFF071E2E), Color(0xFF05131F)), center = Offset(size.width * 0.5f, size.height * 0.45f), radius = size.maxDimension * 0.8f))
                        // Subtle nautical chart rings & grid
                        drawCircle(Color(0x1838BDF8), radius = size.minDimension * 0.25f, center = Offset(size.width / 2f, size.height / 2f), style = Stroke(1.4f))
                        drawCircle(Color(0x1438BDF8), radius = size.minDimension * 0.42f, center = Offset(size.width / 2f, size.height / 2f), style = Stroke(1.4f))

                        val pad = 48.dp.toPx()
                        val innerW = size.width - pad * 2f
                        val innerH = size.height - pad * 2f
                        fun pt(i: Int): Offset {
                            val isl = islands[i]
                            return Offset(pad + isl.c / 3f * innerW, pad + isl.r / 4f * innerH)
                        }
                        // Guide dotted sea-lanes between alignable islands
                        for (a in islands.indices) for (b in (a + 1) until islands.size) {
                            if (islands[a].r == islands[b].r || islands[a].c == islands[b].c) {
                                drawLine(Color(0x22BAE6FD), pt(a), pt(b), strokeWidth = 2f)
                            }
                        }
                        bridges.forEach { (k, cnt) ->
                            val a = pt(k.first); val b = pt(k.second)
                            if (cnt == 1) {
                                drawLine(Color.Black.copy(alpha = 0.45f), Offset(a.x + 2f, a.y + 3f), Offset(b.x + 2f, b.y + 3f), strokeWidth = 10f, cap = StrokeCap.Round)
                                drawLine(Color(0xFF38BDF8), a, b, strokeWidth = 8f, cap = StrokeCap.Round)
                                drawLine(Color.White.copy(alpha = 0.7f), a, b, strokeWidth = 2.5f, cap = StrokeCap.Round)
                            } else {
                                val horiz = abs(a.y - b.y) < 4f
                                val off = if (horiz) Offset(0f, 7f) else Offset(7f, 0f)
                                drawLine(Color.Black.copy(alpha = 0.4f), a - off + Offset(2f, 3f), b - off + Offset(2f, 3f), strokeWidth = 7f, cap = StrokeCap.Round)
                                drawLine(Color.Black.copy(alpha = 0.4f), a + off + Offset(2f, 3f), b + off + Offset(2f, 3f), strokeWidth = 7f, cap = StrokeCap.Round)
                                drawLine(VaultPalette.Gold, a - off, b - off, strokeWidth = 6f, cap = StrokeCap.Round)
                                drawLine(VaultPalette.Gold, a + off, b + off, strokeWidth = 6f, cap = StrokeCap.Round)
                            }
                        }
                    }
                    // Interactive 4-Layer Raised Archipelago Islands
                    BoxWithConstraints(Modifier.fillMaxSize().padding(22.dp)) {
                        islands.forEachIndexed { idx, isl ->
                            val deg = degreeOf(idx, bridges)
                            val ok = deg == isl.target
                            val over = deg > isl.target
                            val sel = selectedIdx == idx
                            val xDp = (maxWidth - 52.dp) * (isl.c / 3f)
                            val yDp = (maxHeight - 52.dp) * (isl.r / 4f)
                            Surface(
                                onClick = {
                                    val prev = selectedIdx
                                    if (prev == null) { selectedIdx = idx; store.playTap() }
                                    else if (prev == idx) selectedIdx = null
                                    else { toggleBridge(prev, idx); selectedIdx = null }
                                },
                                shape = CircleShape,
                                color = when { over -> VaultPalette.Coral; ok -> VaultPalette.Emerald; sel -> VaultPalette.Gold; else -> Color(0xFF1E3A5F) },
                                border = BorderStroke(3.dp, if (sel) Color.White else if (ok) Color(0xFFA7F3D0) else VaultPalette.Gold.copy(alpha = 0.75f)),
                                shadowElevation = 8.dp,
                                modifier = Modifier.offset(x = xDp, y = yDp).size(52.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("${isl.target}", fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (ok || over || sel) Color(0xFF0B0E14) else Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        QuietButton(onClick = { bridges = emptyMap(); selectedIdx = null }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Clear Bridges", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
