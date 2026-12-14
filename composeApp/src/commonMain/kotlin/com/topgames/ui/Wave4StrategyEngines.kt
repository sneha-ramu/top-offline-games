package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

// ==================== WAVE 4 ENGINE 7: GOMOKU / CONNECT-N GOBAN (AI BOT + 2P PASS) ====================
@Composable
fun GomokuBoardEngine(game: VaultGame, store: TopGamesStore) {
    val parts = game.variantTag.split("|")
    val winLen = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(4, 6) ?: 5
    val gridDim = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(6, 13) ?: 11
    val accent = Color(game.accentHex)

    var vsBot by remember(game.id) { mutableStateOf(true) }
    var board by remember(game.id) { mutableStateOf(List(gridDim) { List(gridDim) { 0 } }) }
    var p1Turn by remember(game.id) { mutableStateOf(true) }
    var done by remember(game.id) { mutableStateOf(false) }
    var lastMove by remember(game.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun hasWin(b: List<List<Int>>, r: Int, c: Int, p: Int): Boolean {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for ((dr, dc) in dirs) {
            var count = 1
            var k = 1
            while (r + dr * k in 0 until gridDim && c + dc * k in 0 until gridDim && b[r + dr * k][c + dc * k] == p) { count++; k++ }
            k = 1
            while (r - dr * k in 0 until gridDim && c - dc * k in 0 until gridDim && b[r - dr * k][c - dc * k] == p) { count++; k++ }
            if (count >= winLen) return true
        }
        return false
    }

    fun botBestMove(b: List<List<Int>>): Pair<Int, Int>? {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        fun scoreCell(r: Int, c: Int, p: Int): Int {
            var best = 0
            for ((dr, dc) in dirs) {
                var cnt = 1
                var k = 1; while (r + dr * k in 0 until gridDim && c + dc * k in 0 until gridDim && b[r + dr * k][c + dc * k] == p) { cnt++; k++ }
                k = 1; while (r - dr * k in 0 until gridDim && c - dc * k in 0 until gridDim && b[r - dr * k][c - dc * k] == p) { cnt++; k++ }
                best += when {
                    cnt >= winLen -> 50_000
                    cnt == winLen - 1 -> 2_200
                    cnt == winLen - 2 -> 180
                    cnt >= 2 -> 24
                    else -> 2
                }
            }
            return best
        }
        var bestCell: Pair<Int, Int>? = null
        var bestScore = Int.MIN_VALUE
        val mid = gridDim / 2
        for (r in 0 until gridDim) for (c in 0 until gridDim) {
            if (b[r][c] != 0) continue
            val atk = scoreCell(r, c, 2)
            val def = scoreCell(r, c, 1)
            val centerBonus = (gridDim - abs(r - mid) - abs(c - mid)) * 3
            val total = atk * 11 / 10 + def + centerBonus
            if (total > bestScore) { bestScore = total; bestCell = r to c }
        }
        return bestCell
    }

    fun place(r: Int, c: Int) {
        if (done || r !in 0 until gridDim || c !in 0 until gridDim || board[r][c] != 0) return
        val who = if (p1Turn) 1 else 2
        val next = board.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, v -> if (ci == c) who else v } else row }
        board = next; lastMove = r to c; store.playClack()
        if (hasWin(next, r, c, who)) {
            done = true
            if (who == 1 || !vsBot) store.recordVaultWin(game, 240, if (vsBot) "You Connected $winLen!" else "Player $who Wins!")
            else store.recordVaultLoss(game, "Thinking Bot Connected $winLen!")
            return
        }
        if (next.all { row -> row.all { it != 0 } }) {
            done = true; store.recordVaultDraw(game, "Board Full — Draw!"); return
        }
        p1Turn = !p1Turn
    }

    LaunchedEffect(board, p1Turn, vsBot, done) {
        if (vsBot && !p1Turn && !done) {
            delay(260L)
            botBestMove(board)?.let { (r, c) -> place(r, c) }
        }
    }

    fun reset(botMode: Boolean = vsBot) {
        vsBot = botMode; board = List(gridDim) { List(gridDim) { 0 } }; p1Turn = true; done = false; lastMove = null; store.clearOutcome()
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { reset(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Thinking Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { reset(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        VaultStatBar(listOf("Goal" to "$winLen in a Row", "Board" to "${gridDim}×${gridDim}", "Turn" to if (p1Turn) "Black" else "White"))

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 390.dp)
            val boardBg = if (game.variantIndex % 3 == 0) Color(0xFFD9A66C) else if (game.variantIndex % 3 == 1) Color(0xFF0E2920) else Color(0xFF141B30)
            val lineCol = if (game.variantIndex % 3 == 0) Color(0xFF5C3A16) else Color.White.copy(alpha = 0.25f)
            Surface(modifier = Modifier.size(side), shape = RoundedCornerShape(16.dp), color = boardBg, border = BorderStroke(2.5.dp, accent)) {
                Canvas(
                    modifier = Modifier.fillMaxSize().pointerInput(game.id, gridDim, p1Turn, vsBot, done) {
                        detectTapGestures { off ->
                            if (done || (vsBot && !p1Turn)) return@detectTapGestures
                            val step = size.width / gridDim
                            place((off.y / step).toInt(), (off.x / step).toInt())
                        }
                    }
                ) {
                    val step = size.width / gridDim
                    for (i in 0 until gridDim) {
                        val p = (i + 0.5f) * step
                        drawLine(lineCol, Offset(step * 0.5f, p), Offset(size.width - step * 0.5f, p), strokeWidth = 1.6f)
                        drawLine(lineCol, Offset(p, step * 0.5f), Offset(p, size.height - step * 0.5f), strokeWidth = 1.6f)
                    }
                    for (r in 0 until gridDim) for (c in 0 until gridDim) {
                        val v = board[r][c]
                        if (v != 0) {
                            val cx = (c + 0.5f) * step; val cy = (r + 0.5f) * step; val rad = step * 0.42f
                            drawCircle(Color.Black.copy(alpha = 0.28f), radius = rad, center = Offset(cx + 1.5f, cy + 2f))
                            drawCircle(if (v == 1) Color(0xFF111827) else Color(0xFFF8FAFC), radius = rad, center = Offset(cx, cy))
                            if (lastMove == (r to c)) {
                                drawCircle(accent, radius = rad * 0.35f, center = Offset(cx, cy))
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { reset(vsBot) }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("New ${game.title} Match", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 4 ENGINE 8: HEX / TERRITORY CONQUEST (AI + 2P FLIP) ====================
@Composable
fun HexTerritoryEngine(game: VaultGame, store: TopGamesStore) {
    val dim = game.variantTag.toIntOrNull()?.coerceIn(6, 8) ?: 7
    val accent = Color(game.accentHex)
    var vsBot by remember(game.id) { mutableStateOf(true) }
    var board by remember(game.id) { mutableStateOf(List(dim) { List(dim) { 0 } }) }
    var p1Turn by remember(game.id) { mutableStateOf(true) }
    var done by remember(game.id) { mutableStateOf(false) }

    fun applyClaim(b: List<List<Int>>, r: Int, c: Int, who: Int): List<List<Int>> {
        val next = b.map { it.toMutableList() }
        next[r][c] = who
        val opp = 3 - who
        // Tactical flank: convert orthogonally adjacent opponent tiles if they touch >=2 of my tiles!
        for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            val nr = r + dr; val nc = c + dc
            if (nr in 0 until dim && nc in 0 until dim && next[nr][nc] == opp) {
                val myAdj = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1).count { (ar, ac) ->
                    val rr = nr + ar; val cc = nc + ac
                    rr in 0 until dim && cc in 0 until dim && next[rr][cc] == who
                }
                if (myAdj >= 2) next[nr][nc] = who
            }
        }
        return next
    }

    fun playMove(r: Int, c: Int) {
        if (done || board[r][c] != 0) return
        val who = if (p1Turn) 1 else 2
        val next = applyClaim(board, r, c, who)
        board = next; store.playClack()
        if (next.all { row -> row.all { it != 0 } }) {
            done = true
            val p1 = next.sumOf { row -> row.count { it == 1 } }
            val p2 = next.sumOf { row -> row.count { it == 2 } }
            when {
                p1 > p2 -> store.recordVaultWin(game, p1 * 12, "Territory Victory $p1–$p2!")
                p2 > p1 && !vsBot -> store.recordVaultWin(game, p2 * 12, "Player 2 Territory Win $p2–$p1!")
                p2 > p1 -> store.recordVaultLoss(game, "Bot Conquered $p2–$p1!")
                else -> store.recordVaultDraw(game, "Even Split $p1–$p2!")
            }
        } else p1Turn = !p1Turn
    }

    LaunchedEffect(board, p1Turn, vsBot, done) {
        if (vsBot && !p1Turn && !done) {
            delay(240L)
            var best: Pair<Int, Int>? = null; var bestGain = -1
            for (r in 0 until dim) for (c in 0 until dim) if (board[r][c] == 0) {
                val sim = applyClaim(board, r, c, 2)
                val gain = sim.sumOf { row -> row.count { it == 2 } }
                if (gain > bestGain) { bestGain = gain; best = r to c }
            }
            best?.let { (r, c) -> playMove(r, c) }
        }
    }

    val p1Cnt = board.sumOf { row -> row.count { it == 1 } }
    val p2Cnt = board.sumOf { row -> row.count { it == 2 } }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vsBot = true; board = List(dim) { List(dim) { 0 } }; p1Turn = true; done = false }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { vsBot = false; board = List(dim) { List(dim) { 0 } }; p1Turn = true; done = false }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        VaultStatBar(listOf("P1 Tiles" to "$p1Cnt", (if (vsBot) "Bot Tiles" else "P2 Tiles") to "$p2Cnt", "Turn" to if (p1Turn) "P1" else if (vsBot) "Bot" else "P2"))

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 370.dp)
            Column(Modifier.size(side), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until dim) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until dim) {
                            val v = board[r][c]
                            val bg = when (v) { 1 -> accent; 2 -> VaultPalette.Coral; else -> MaterialTheme.colorScheme.surface }
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp))
                                    .background(bg)
                                    .border(1.dp, if (v == 0) MaterialTheme.colorScheme.outline else Color.White.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                    .clickable(enabled = !done && v == 0 && (p1Turn || !vsBot)) { playMove(r, c) }
                            )
                        }
                    }
                }
            }
        }
        Text("Surround an enemy tile on 2+ sides to capture it!", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ==================== WAVE 4 ENGINE 9: TOWER DEFENSE PATH ENGINE ====================
private data class TdTower(val padIdx: Int, val x: Float, val y: Float, val type: Int, val cooldown: Int = 0)
private data class TdCreep(val progress: Float, val hp: Int, val maxHp: Int)

@Composable
fun TowerDefenseEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    val pathPts = remember {
        listOf(Offset(0.06f, 0.18f), Offset(0.84f, 0.18f), Offset(0.84f, 0.50f), Offset(0.16f, 0.50f), Offset(0.16f, 0.82f), Offset(0.92f, 0.82f))
    }
    val pads = remember {
        listOf(Offset(0.32f, 0.34f), Offset(0.62f, 0.34f), Offset(0.38f, 0.66f), Offset(0.68f, 0.66f), Offset(0.50f, 0.08f), Offset(0.50f, 0.92f))
    }
    var gold by remember(game.id, level) { mutableStateOf(120) }
    var hp by remember(game.id, level) { mutableStateOf(10) }
    var selectedType by remember(game.id) { mutableStateOf(0) } // 0 Arrow(40g), 1 Frost(55g), 2 Cannon(75g)
    var towers by remember(game.id, level) { mutableStateOf(listOf(TdTower(0, pads[0].x, pads[0].y, 0))) }
    var creeps by remember(game.id, level) { mutableStateOf<List<TdCreep>>(emptyList()) }
    var waveActive by remember(game.id, level) { mutableStateOf(false) }
    var beams by remember(game.id) { mutableStateOf<List<Pair<Offset, Offset>>>(emptyList()) }

    fun samplePath(t: Float): Offset {
        val segs = pathPts.size - 1
        val scaled = (t.coerceIn(0f, 0.999f)) * segs
        val idx = scaled.toInt().coerceIn(0, segs - 1)
        val f = scaled - idx
        val a = pathPts[idx]; val b = pathPts[idx + 1]
        return Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    }

    LaunchedEffect(waveActive, level, game.id) {
        if (!waveActive) return@LaunchedEffect
        val totalToSpawn = 7 + level * 2
        var spawned = 0; var tick = 0
        while (waveActive) {
            delay(40L)
            tick++
            val curCreeps = creeps.toMutableList()
            if (spawned < totalToSpawn && tick % 18 == 1) {
                val maxHp = 3 + level
                curCreeps += TdCreep(0f, maxHp, maxHp)
                spawned++
            }
            val activeBeams = mutableListOf<Pair<Offset, Offset>>()
            val updatedTowers = towers.map { tw ->
                if (tw.cooldown > 0) tw.copy(cooldown = tw.cooldown - 1)
                else {
                    val targetIdx = curCreeps.indexOfFirst { c ->
                        val p = samplePath(c.progress)
                        hypot(p.x - tw.x, p.y - tw.y) < 0.28f
                    }
                    if (targetIdx >= 0) {
                        val c = curCreeps[targetIdx]
                        val dmg = when (tw.type) { 2 -> 3; 1 -> 2; else -> 1 }
                        curCreeps[targetIdx] = c.copy(hp = c.hp - dmg)
                        activeBeams += Offset(tw.x, tw.y) to samplePath(c.progress)
                        tw.copy(cooldown = if (tw.type == 0) 7 else if (tw.type == 1) 11 else 15)
                    } else tw
                }
            }
            beams = activeBeams
            towers = updatedTowers

            var escaped = 0
            val survivors = mutableListOf<TdCreep>()
            curCreeps.forEach { c ->
                if (c.hp <= 0) { gold += 18; store.playTap() }
                else {
                    val np = c.progress + 0.0042f + (level * 0.0002f).coerceAtMost(0.003f)
                    if (np >= 1f) escaped++ else survivors += c.copy(progress = np)
                }
            }
            creeps = survivors
            if (escaped > 0) { hp = (hp - escaped).coerceAtLeast(0); store.playError() }
            if (hp <= 0) {
                waveActive = false; store.recordVaultLoss(game, "Citadel Breached on Wave $level!"); hp = 10; gold = 120; creeps = emptyList()
            } else if (spawned >= totalToSpawn && survivors.isEmpty()) {
                waveActive = false; beams = emptyList()
                store.recordVaultWin(game, 180 + gold, "${game.title} Wave $level Defended!")
                level += 1
            }
        }
    }

    val costs = listOf(40, 55, 75)
    val names = listOf("Archer 40g", "Frost 55g", "Cannon 75g")

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Wave" to "Lv.$level", "Gold" to "${gold}g", "Base HP" to "$hp"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEachIndexed { idx, lbl ->
                val sel = selectedType == idx
                Surface(onClick = { selectedType = idx; store.playTap() }, shape = CircleShape, color = if (sel) accent else MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.weight(1f).height(32.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(lbl, fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        Surface(modifier = Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(18.dp), color = Color(0xFF0E1B16), border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, selectedType, gold, towers) {
                    detectTapGestures { off ->
                        val nx = off.x / size.width; val ny = off.y / size.height
                        val padIdx = pads.indexOfFirst { hypot(it.x - nx, it.y - ny) < 0.085f }
                        if (padIdx >= 0 && towers.none { it.padIdx == padIdx } && gold >= costs[selectedType]) {
                            gold -= costs[selectedType]
                            towers = towers + TdTower(padIdx, pads[padIdx].x, pads[padIdx].y, selectedType)
                            store.playGood()
                        }
                    }
                }
            ) {
                val w = size.width; val h = size.height
                val road = Path().apply {
                    pathPts.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x * w, pt.y * h) else lineTo(pt.x * w, pt.y * h) }
                }
                drawPath(road, Color(0xFF3F2E21), style = Stroke(32f, cap = StrokeCap.Round))
                drawPath(road, Color(0xFF785A3A), style = Stroke(22f, cap = StrokeCap.Round))

                // Build pads
                pads.forEachIndexed { idx, p ->
                    val pt = Offset(p.x * w, p.y * h)
                    val built = towers.firstOrNull { it.padIdx == idx }
                    if (built == null) {
                        drawCircle(Color.White.copy(alpha = 0.14f), radius = 20f, center = pt)
                        drawCircle(accent.copy(alpha = 0.7f), radius = 20f, center = pt, style = Stroke(2f))
                    } else {
                        val col = when (built.type) { 2 -> VaultPalette.Coral; 1 -> VaultPalette.Sky; else -> VaultPalette.Gold }
                        drawCircle(col, radius = 20f, center = pt)
                        drawCircle(Color.White, radius = 7f, center = pt)
                    }
                }
                // Laser / arrow shots
                beams.forEach { (a, b) ->
                    drawLine(VaultPalette.Gold, Offset(a.x * w, a.y * h), Offset(b.x * w, b.y * h), strokeWidth = 3.5f, cap = StrokeCap.Round)
                }
                // Creeps
                creeps.forEach { c ->
                    val pt = samplePath(c.progress)
                    drawCircle(VaultPalette.Coral, radius = 12f, center = Offset(pt.x * w, pt.y * h))
                    drawCircle(Color.White, radius = 4f, center = Offset(pt.x * w, pt.y * h))
                }
            }
        }
        Button(onClick = { if (!waveActive) waveActive = true }, enabled = !waveActive, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (waveActive) "Defending Wave $level…" else "Tap Pads to Build • ▶ Send Wave $level", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== WAVE 4 ENGINE 10: ANIMATED 3D DICE STRATEGY (FARKLE / PIG / SHUTBOX) ====================
@Composable
fun DiceStrategyEngine(game: VaultGame, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    val targetGoal = 100 + (level - 1) * 35
    val diceCount = if (game.variantTag == "PIG" || game.variantTag == "SHUTBOX" || game.variantTag == "SEVEN") 2 else 5

    var banked by remember(game.id, level) { mutableStateOf(0) }
    var turnPot by remember(game.id, level) { mutableStateOf(0) }
    var dice by remember(game.id, level) { mutableStateOf(List(diceCount) { (it % 6) + 1 }) }
    var rolling by remember(game.id) { mutableStateOf(false) }
    var msg by remember(game.id, level) { mutableStateOf("Roll to build turn points — Bank before hitting a Bust!") }
    val spin = remember { Animatable(0f) }

    fun rollNow() {
        if (rolling) return
        rolling = true; store.playDiceRattle()
        scope.launch {
            spin.snapTo(0f)
            launch { spin.animateTo(360f, tween(340, easing = FastOutSlowInEasing)) }
            val rng = Random(currentEpochMillis().toInt() + banked * 17 + turnPot * 7)
            repeat(4) { dice = List(diceCount) { rng.nextInt(1, 7) }; delay(70L) }
            val rolled = List(diceCount) { rng.nextInt(1, 7) }
            dice = rolled; rolling = false
            val sum = rolled.sum()
            val bust = if (diceCount == 2) (1 in rolled && rolled[0] != rolled[1]) else (rolled.count { it == 1 } == 0 && rolled.count { it == 5 } == 0 && rolled.distinct().size == diceCount)
            if (bust) {
                turnPot = 0; msg = "Bust! Lost turn pot — roll fresh!"; store.playError()
            } else {
                val gain = if (diceCount == 2) sum * 2 else (rolled.count { it == 1 } * 15 + rolled.count { it == 5 } * 10 + (if (rolled.groupingBy { it }.eachCount().values.any { it >= 3 }) 45 else sum))
                turnPot += gain; msg = "Hot Roll! +$gain in pot ($turnPot total) — Roll again or Bank!"
                store.playGood()
            }
        }
    }

    fun bankNow() {
        if (turnPot <= 0 || rolling) return
        banked += turnPot; turnPot = 0; store.playClack()
        if (banked >= targetGoal) {
            store.recordVaultWin(game, banked, "${game.title} Lv.$level Goal Reached!")
            level += 1; banked = 0; turnPot = 0
        } else msg = "Banked safely! Reach $targetGoal to level up."
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$level", "Banked" to "$banked / $targetGoal", "Turn Pot" to "+$turnPot"))
        Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0E2920),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().height(210.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dice.forEach { face ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFFDF7),
                            border = BorderStroke(2.dp, accent),
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(if (diceCount == 2) 76.dp else 56.dp).graphicsLayer { rotationZ = spin.value }
                        ) {
                            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                                val w = size.width; val h = size.height; val r = size.minDimension * 0.14f
                                val col = if (face == 1 || face == 6) Color(0xFFDC2626) else Color(0xFF0F172A)
                                val pts = when (face) {
                                    1 -> listOf(Offset(w * .5f, h * .5f))
                                    2 -> listOf(Offset(w * .22f, h * .22f), Offset(w * .78f, h * .78f))
                                    3 -> listOf(Offset(w * .22f, h * .22f), Offset(w * .5f, h * .5f), Offset(w * .78f, h * .78f))
                                    4 -> listOf(Offset(w * .22f, h * .22f), Offset(w * .78f, h * .22f), Offset(w * .22f, h * .78f), Offset(w * .78f, h * .78f))
                                    5 -> listOf(Offset(w * .22f, h * .22f), Offset(w * .78f, h * .22f), Offset(w * .5f, h * .5f), Offset(w * .22f, h * .78f), Offset(w * .78f, h * .78f))
                                    else -> listOf(Offset(w * .22f, h * .2f), Offset(w * .78f, h * .2f), Offset(w * .22f, h * .5f), Offset(w * .78f, h * .5f), Offset(w * .22f, h * .8f), Offset(w * .78f, h * .8f))
                                }
                                pts.forEach { drawCircle(col, radius = r, center = it) }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { rollNow() }, enabled = !rolling, modifier = Modifier.weight(1.3f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("🎲 Roll Dice", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            OutlinedButton(onClick = { bankNow() }, enabled = turnPot > 0 && !rolling, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Bank +$turnPot", fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
