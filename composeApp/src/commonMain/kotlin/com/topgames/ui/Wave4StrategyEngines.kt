package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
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
    var hoverCell by remember(game.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var winLine by remember(game.id) { mutableStateOf<Pair<Pair<Int, Int>, Pair<Int, Int>>?>(null) }

    fun findWinSegment(b: List<List<Int>>, r: Int, c: Int, p: Int): Pair<Pair<Int, Int>, Pair<Int, Int>>? {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for ((dr, dc) in dirs) {
            var r1 = r; var c1 = c
            while (r1 - dr in 0 until gridDim && c1 - dc in 0 until gridDim && b[r1 - dr][c1 - dc] == p) { r1 -= dr; c1 -= dc }
            var r2 = r; var c2 = c
            while (r2 + dr in 0 until gridDim && c2 + dc in 0 until gridDim && b[r2 + dr][c2 + dc] == p) { r2 += dr; c2 += dc }
            val len = maxOf(abs(r2 - r1), abs(c2 - c1)) + 1
            if (len >= winLen) return (r1 to c1) to (r2 to c2)
        }
        return null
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
        board = next; lastMove = r to c; hoverCell = null; store.playClack()
        val seg = findWinSegment(next, r, c, who)
        if (seg != null) {
            winLine = seg
            done = true
            if (who == 1 || !vsBot) store.recordVaultWin(game, 240, if (vsBot) "You Connected $winLen!" else "Player $who Wins!")
            else store.recordVaultLoss(game, "AI Opponent Connected $winLen!")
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
        vsBot = botMode; board = List(gridDim) { List(gridDim) { 0 } }; p1Turn = true; done = false; lastMove = null; hoverCell = null; winLine = null; store.clearOutcome()
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { reset(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs AI Opponent", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { reset(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        VaultStatBar(listOf("Goal" to "$winLen in a Row", "Board" to "${gridDim}×${gridDim}", "Turn" to if (p1Turn) "Slate Black" else "Clam White"))

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 396.dp)
            // Signature Kaya-wood block (#D8A657) or warm walnut studio variation
            val boardBg = Color(0xFFD8A657)
            val boardEdge = Color(0xFFB58038)
            val lineCol = Color(0xFF2B1B0C)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 14.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(game.id, gridDim, p1Turn, vsBot, done) {
                            detectTapGestures { off ->
                                if (done || (vsBot && !p1Turn)) return@detectTapGestures
                                val step = size.width / gridDim
                                place((off.y / step).toInt(), (off.x / step).toInt())
                            }
                        }
                        .pointerInput(game.id, gridDim, p1Turn, vsBot, done) {
                            detectDragGestures(
                                onDragStart = { off ->
                                    if (done || (vsBot && !p1Turn)) return@detectDragGestures
                                    val step = size.width / gridDim
                                    val liftedY = (off.y - 28.dp.toPx()).coerceIn(0f, size.height - 1f)
                                    hoverCell = (liftedY / step).toInt().coerceIn(0, gridDim - 1) to (off.x / step).toInt().coerceIn(0, gridDim - 1)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (done || (vsBot && !p1Turn)) return@detectDragGestures
                                    val step = size.width / gridDim
                                    val liftedY = (change.position.y - 28.dp.toPx()).coerceIn(0f, size.height - 1f)
                                    hoverCell = (liftedY / step).toInt().coerceIn(0, gridDim - 1) to (change.position.x / step).toInt().coerceIn(0, gridDim - 1)
                                },
                                onDragEnd = {
                                    hoverCell?.let { (hr, hc) -> place(hr, hc) }
                                    hoverCell = null
                                },
                                onDragCancel = { hoverCell = null }
                            )
                        }
                ) {
                    val step = size.width / gridDim
                    // Thick golden Kaya-wood radial sheen surface
                    drawRect(
                        com.topgames.ui.SafeBrush.radialGradient(
                            colors = listOf(boardBg, boardEdge),
                            center = Offset(size.width * 0.44f, size.height * 0.34f),
                            radius = size.maxDimension * 0.85f
                        )
                    )
                    // Fine kaya wood grain lines
                    for (g in 0 until 26) {
                        val gy = (g + 0.5f) * (size.height / 26f)
                        drawLine(Color(0x1A5C3A16), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.3f)
                    }
                    // India-ink grid lines
                    for (i in 0 until gridDim) {
                        val p = (i + 0.5f) * step
                        drawLine(lineCol.copy(alpha = 0.78f), Offset(step * 0.5f, p), Offset(size.width - step * 0.5f, p), strokeWidth = 1.6f)
                        drawLine(lineCol.copy(alpha = 0.78f), Offset(p, step * 0.5f), Offset(p, size.height - step * 0.5f), strokeWidth = 1.6f)
                    }
                    // Traditional Hoshi star points
                    val mid = gridDim / 2
                    val hoshi = if (gridDim >= 9) listOf(2 to 2, 2 to (gridDim - 3), (gridDim - 3) to 2, (gridDim - 3) to (gridDim - 3), mid to mid) else listOf(mid to mid)
                    hoshi.forEach { (hr, hc) ->
                        drawCircle(lineCol, radius = 4.2f, center = Offset((hc + 0.5f) * step, (hr + 0.5f) * step))
                    }
                    // Finger-offset hover placement reticle (28dp above fingertip so thumb never hides intersection)
                    hoverCell?.let { (hr, hc) ->
                        if (board[hr][hc] == 0) {
                            val hx = (hc + 0.5f) * step; val hy = (hr + 0.5f) * step; val rad = step * 0.45f
                            drawLine(VaultPalette.Gold.copy(alpha = 0.55f), Offset(step * 0.5f, hy), Offset(size.width - step * 0.5f, hy), strokeWidth = 2f)
                            drawLine(VaultPalette.Gold.copy(alpha = 0.55f), Offset(hx, step * 0.5f), Offset(hx, size.height - step * 0.5f), strokeWidth = 2f)
                            drawCircle(if (p1Turn) Color(0x990F172A) else Color(0xCCFFFFFF), radius = rad, center = Offset(hx, hy))
                            drawCircle(VaultPalette.Gold, radius = rad * 1.06f, center = Offset(hx, hy), style = Stroke(2.4f))
                        }
                    }
                    // 3-Layer Biconvex Slate-Black & Clam-Shell White Stones
                    for (r in 0 until gridDim) for (c in 0 until gridDim) {
                        val v = board[r][c]
                        if (v != 0) {
                            val cx = (c + 0.5f) * step; val cy = (r + 0.5f) * step; val rad = step * 0.44f
                            // Layer 1: Cast drop shadow
                            drawCircle(Color.Black.copy(alpha = 0.44f), radius = rad * 1.04f, center = Offset(cx + 2.4f, cy + 3.4f))
                            // Layer 2: Biconvex stone dome gradient
                            val stoneBrush = if (v == 1) {
                                com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF526074), Color(0xFF1A2230), Color(0xFF06090F)), center = Offset(cx - rad * 0.30f, cy - rad * 0.30f), radius = rad * 1.38f)
                            } else {
                                com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F1E5), Color(0xFFC5BDA8)), center = Offset(cx - rad * 0.30f, cy - rad * 0.30f), radius = rad * 1.38f)
                            }
                            drawCircle(stoneBrush, radius = rad, center = Offset(cx, cy))
                            // Layer 3: 1dp top-edge specular rim & overhead catchlight
                            drawCircle(Color.White.copy(alpha = if (v == 1) 0.24f else 0.55f), radius = rad * 0.94f, center = Offset(cx, cy), style = Stroke(1.1f))
                            drawCircle(Color.White.copy(alpha = if (v == 1) 0.34f else 0.78f), radius = rad * 0.22f, center = Offset(cx - rad * 0.30f, cy - rad * 0.30f))
                            // Last move radial ripple + gold marker
                            if (lastMove == (r to c)) {
                                drawCircle(VaultPalette.Gold.copy(alpha = 0.35f), radius = rad * 1.18f, center = Offset(cx, cy), style = Stroke(1.8f))
                                drawCircle(VaultPalette.Gold, radius = rad * 0.36f, center = Offset(cx, cy), style = Stroke(2.4f))
                            }
                        }
                    }
                    // Glowing Gold Winning Laser Line (Mill / 5-in-a-row)
                    winLine?.let { (a, b) ->
                        val pA = Offset((a.second + 0.5f) * step, (a.first + 0.5f) * step)
                        val pB = Offset((b.second + 0.5f) * step, (b.first + 0.5f) * step)
                        drawLine(VaultPalette.Gold.copy(alpha = 0.36f), pA, pB, strokeWidth = 10f, cap = StrokeCap.Round)
                        drawLine(VaultPalette.Gold, pA, pB, strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                }
            }
        }
        QuietButton(onClick = { reset(vsBot) }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text("New ${game.title} Match", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 4 ENGINE 8: TRUE HONEYCOMB HEX TERRITORY CONQUEST (AI + 2P FLIP) ====================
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
        // Tactical flank: convert adjacent opponent hex tiles if they touch >=2 of my tiles!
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
        VaultStatBar(listOf("P1 Hexes" to "$p1Cnt", (if (vsBot) "Bot Hexes" else "P2 Hexes") to "$p2Cnt", "Turn" to if (p1Turn) "P1" else if (vsBot) "Bot" else "P2"))

        // True 3D Beveled Honeycomb Hexagonal Board Canvas
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0D1422),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            shadowElevation = 10.dp
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, dim, board, p1Turn, vsBot, done) {
                    detectTapGestures { tap ->
                        if (done || (vsBot && !p1Turn)) return@detectTapGestures
                        val w = size.width; val h = size.height
                        val colsSpan = dim + (dim - 1) * 0.5f + 0.6f
                        val hexW = (w * 0.90f) / colsSpan
                        val hexR = minOf(hexW / 1.732f, (h * 0.86f) / (dim * 1.5f + 0.6f))
                        val dxStep = hexR * 1.732f
                        val dyStep = hexR * 1.50f
                        val totalW = (dim - 1) * dxStep + (dim - 1) * (dxStep * 0.5f)
                        val totalH = (dim - 1) * dyStep
                        val startX = (w - totalW) / 2f
                        val startY = (h - totalH) / 2f
                        var bestCell: Pair<Int, Int>? = null
                        var bestDist = hexR * 0.95f
                        for (r in 0 until dim) for (c in 0 until dim) {
                            val cx = startX + c * dxStep + r * (dxStep * 0.5f)
                            val cy = startY + r * dyStep
                            val d = hypot(tap.x - cx, tap.y - cy)
                            if (d < bestDist) { bestDist = d; bestCell = r to c }
                        }
                        bestCell?.let { (r, c) -> playMove(r, c) }
                    }
                }
            ) {
                val w = size.width; val h = size.height
                drawRect(
                    com.topgames.ui.SafeBrush.radialGradient(
                        listOf(Color(0xFF1A263D), Color(0xFF0B0E14)),
                        center = Offset(w * 0.5f, h * 0.45f),
                        radius = maxOf(w, h) * 0.75f
                    )
                )
                val colsSpan = dim + (dim - 1) * 0.5f + 0.6f
                val hexW = (w * 0.90f) / colsSpan
                val hexR = minOf(hexW / 1.732f, (h * 0.86f) / (dim * 1.5f + 0.6f))
                val dxStep = hexR * 1.732f
                val dyStep = hexR * 1.50f
                val totalW = (dim - 1) * dxStep + (dim - 1) * (dxStep * 0.5f)
                val totalH = (dim - 1) * dyStep
                val startX = (w - totalW) / 2f
                val startY = (h - totalH) / 2f

                fun hexPath(cx: Float, cy: Float, rad: Float): Path = Path().apply {
                    for (k in 0 until 6) {
                        val ang = ((60 * k - 30) * PI / 180.0)
                        val px = cx + (cos(ang) * rad).toFloat()
                        val py = cy + (sin(ang) * rad).toFloat()
                        if (k == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }

                // Glowing territory edge bars (P1 Gold Top/Bottom, P2 Coral Left/Right)
                drawLine(VaultPalette.Gold.copy(alpha = 0.65f), Offset(startX - hexR * 0.5f, startY - hexR * 1.25f), Offset(startX + (dim - 1) * dxStep + hexR * 0.5f, startY - hexR * 1.25f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(VaultPalette.Gold.copy(alpha = 0.65f), Offset(startX + (dim - 1) * (dxStep * 0.5f) - hexR * 0.5f, startY + totalH + hexR * 1.25f), Offset(startX + totalW + hexR * 0.5f, startY + totalH + hexR * 1.25f), strokeWidth = 5f, cap = StrokeCap.Round)

                for (r in 0 until dim) for (c in 0 until dim) {
                    val cx = startX + c * dxStep + r * (dxStep * 0.5f)
                    val cy = startY + r * dyStep
                    val v = board[r][c]
                    val rad = hexR * 0.90f
                    // 1. Cast drop shadow
                    drawPath(hexPath(cx + 1.5f, cy + 3f, rad), Color.Black.copy(alpha = 0.45f))
                    // 2. Beveled radial hex fill
                    val fillBrush = when (v) {
                        1 -> com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFDE68A), accent, Color(0xFF0369A1)), center = Offset(cx - rad * 0.25f, cy - rad * 0.25f), radius = rad * 1.4f)
                        2 -> com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFCA5A5), VaultPalette.Coral, Color(0xFF991B1B)), center = Offset(cx - rad * 0.25f, cy - rad * 0.25f), radius = rad * 1.4f)
                        else -> com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF28354D), Color(0xFF161F31)), center = Offset(cx - rad * 0.2f, cy - rad * 0.2f), radius = rad * 1.3f)
                    }
                    drawPath(hexPath(cx, cy, rad), fillBrush)
                    // 3. Inner bevel stroke + active specular
                    drawPath(hexPath(cx, cy, rad), if (v == 0) Color(0xFF475569).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.65f), style = Stroke(if (v == 0) 1.6f else 2.2f))
                    if (v != 0) {
                        drawCircle(Color.White.copy(alpha = 0.35f), radius = rad * 0.24f, center = Offset(cx - rad * 0.22f, cy - rad * 0.24f))
                    }
                }
            }
        }
        Text("Tap any hex to claim territory — surround opponent hexes on 2+ sides to capture!", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
        Surface(modifier = Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(18.dp), color = Color(0xFF0E1B16), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)), shadowElevation = 10.dp) {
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
                // Rich tactical emerald-meadow terrain gradient
                drawRect(
                    com.topgames.ui.SafeBrush.radialGradient(
                        listOf(Color(0xFF193528), Color(0xFF0C1A14)),
                        center = Offset(w * 0.5f, h * 0.45f),
                        radius = maxOf(w, h) * 0.8f
                    )
                )
                // Decorative forest shrubs
                listOf(Offset(0.12f, 0.34f), Offset(0.88f, 0.66f), Offset(0.14f, 0.07f), Offset(0.86f, 0.92f)).forEach { tree ->
                    val tp = Offset(tree.x * w, tree.y * h)
                    drawCircle(Color.Black.copy(alpha = 0.30f), radius = 18f, center = Offset(tp.x + 3f, tp.y + 4f))
                    drawCircle(Color(0xFF14532D), radius = 16f, center = tp)
                    drawCircle(Color(0xFF22C55E).copy(alpha = 0.35f), radius = 10f, center = Offset(tp.x - 3f, tp.y - 3f))
                }
                val road = Path().apply {
                    pathPts.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x * w, pt.y * h) else lineTo(pt.x * w, pt.y * h) }
                }
                // 3-Layer Stone Curbed Road
                drawPath(road, Color(0xFF231810), style = Stroke(38f, cap = StrokeCap.Round))
                drawPath(road, Color(0xFF6B4F35), style = Stroke(30f, cap = StrokeCap.Round))
                drawPath(road, Color(0xFF9A7856), style = Stroke(22f, cap = StrokeCap.Round))
                drawPath(road, Color(0x44FDE68A), style = Stroke(2.5f, cap = StrokeCap.Round))

                // Spawn Portal & Citadel Gate
                val startPt = Offset(pathPts.first().x * w, pathPts.first().y * h)
                val endPt = Offset(pathPts.last().x * w, pathPts.last().y * h)
                drawCircle(VaultPalette.Coral.copy(alpha = 0.35f), radius = 20f, center = startPt)
                drawCircle(VaultPalette.Coral, radius = 10f, center = startPt)
                drawCircle(VaultPalette.Gold.copy(alpha = 0.35f), radius = 22f, center = endPt)
                drawCircle(VaultPalette.Gold, radius = 12f, center = endPt)
                drawCircle(Color.White, radius = 5f, center = endPt)

                // Build pads & 4-Layer Sculpted Towers
                pads.forEachIndexed { idx, p ->
                    val pt = Offset(p.x * w, p.y * h)
                    val built = towers.firstOrNull { it.padIdx == idx }
                    if (built == null) {
                        drawCircle(Color.Black.copy(alpha = 0.35f), radius = 22f, center = Offset(pt.x + 2f, pt.y + 3f))
                        drawCircle(Color(0xFF1E293B), radius = 21f, center = pt)
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.65f), radius = 21f, center = pt, style = Stroke(2f))
                        drawLine(VaultPalette.Gold.copy(alpha = 0.7f), Offset(pt.x - 7f, pt.y), Offset(pt.x + 7f, pt.y), strokeWidth = 2.5f, cap = StrokeCap.Round)
                        drawLine(VaultPalette.Gold.copy(alpha = 0.7f), Offset(pt.x, pt.y - 7f), Offset(pt.x, pt.y + 7f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                    } else {
                        val col = when (built.type) { 2 -> VaultPalette.Coral; 1 -> VaultPalette.Sky; else -> VaultPalette.Gold }
                        // Subtle range ring
                        drawCircle(col.copy(alpha = 0.12f), radius = w * 0.25f, center = pt, style = Stroke(1.2f))
                        // Stone tower base shadow + octagon plinth
                        drawCircle(Color.Black.copy(alpha = 0.45f), radius = 24f, center = Offset(pt.x + 2.5f, pt.y + 3.5f))
                        drawCircle(Color(0xFF334155), radius = 23f, center = pt)
                        drawCircle(
                            com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = 0.7f), col, Color(0xFF0F172A)), center = Offset(pt.x - 6f, pt.y - 6f), radius = 24f),
                            radius = 19f,
                            center = pt
                        )
                        drawCircle(Color.White.copy(alpha = 0.75f), radius = 19f, center = pt, style = Stroke(1.8f))
                        drawCircle(Color.White, radius = 6.5f, center = pt)
                    }
                }
                // Glowing Plasma / Frost / Cannon Beams
                beams.forEach { (a, b) ->
                    val pa = Offset(a.x * w, a.y * h); val pb = Offset(b.x * w, b.y * h)
                    drawLine(VaultPalette.Gold.copy(alpha = 0.35f), pa, pb, strokeWidth = 9f, cap = StrokeCap.Round)
                    drawLine(Color.White, pa, pb, strokeWidth = 3f, cap = StrokeCap.Round)
                }
                // 4-Layer Armored Creeps with live HP bars
                creeps.forEach { c ->
                    val pt = samplePath(c.progress)
                    val cp = Offset(pt.x * w, pt.y * h)
                    drawCircle(Color.Black.copy(alpha = 0.4f), radius = 13f, center = Offset(cp.x + 2f, cp.y + 3f))
                    drawCircle(
                        com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFCA5A5), VaultPalette.Coral, Color(0xFF7F1D1D)), center = Offset(cp.x - 4f, cp.y - 4f), radius = 14f),
                        radius = 12.5f,
                        center = cp
                    )
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = 4f, center = Offset(cp.x - 3f, cp.y - 3f))
                    // Live HP bar above creep
                    val frac = (c.hp.toFloat() / c.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
                    drawRect(Color(0xCC0B0E14), Offset(cp.x - 14f, cp.y - 21f), Size(28f, 5f))
                    drawRect(if (frac > 0.45f) VaultPalette.Emerald else VaultPalette.Gold, Offset(cp.x - 13f, cp.y - 20f), Size(26f * frac, 3f))
                }
            }
        }
        Button(onClick = { if (!waveActive) waveActive = true }, enabled = !waveActive, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (waveActive) "Defending Wave $level…" else "Tap Pads to Build • ▶ Send Wave $level", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== WAVE 4 ENGINE 10: SHUT THE BOX & 3D DICE TRAY (HINGED WOODEN FLAPS + 3D IVORY DICE) ====================
@Composable
fun DiceStrategyEngine(game: VaultGame, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    val targetGoal = 100 + (level - 1) * 35
    val isShutBox = game.variantTag == "SHUTBOX" || game.title.contains("Shut", ignoreCase = true)
    val diceCount = if (game.variantTag == "PIG" || isShutBox || game.variantTag == "SEVEN") 2 else 5

    var banked by remember(game.id, level) { mutableStateOf(0) }
    var turnPot by remember(game.id, level) { mutableStateOf(0) }
    var dice by remember(game.id, level) { mutableStateOf(List(diceCount) { (it % 6) + 1 }) }
    var shutFlaps by remember(game.id, level) { mutableStateOf<Set<Int>>(emptySet()) }
    var remainingSum by remember(game.id, level) { mutableStateOf(0) }
    var rolling by remember(game.id) { mutableStateOf(false) }
    var rollSeq by remember(game.id) { mutableStateOf(0) }
    var msg by remember(game.id, level) {
        mutableStateOf(
            if (isShutBox) "Roll the ivory dice, then tap wooden flaps summing to your roll!"
            else "Roll the 3D ivory dice — Bank before hitting a Bust!"
        )
    }

    fun rollNow() {
        if (rolling) return
        rolling = true
        val rolled = List(diceCount) { Random.Default.nextInt(1, 7) }
        dice = rolled
        rollSeq++
        store.playDiceRattle()
        scope.launch {
            delay(420L)
            rolling = false
            val sum = rolled.sum()
            if (isShutBox) {
                remainingSum = sum
                msg = "Rolled $sum! Slam wooden flaps totaling $sum."
                store.playGood()
            } else {
                val bust = if (diceCount == 2) (1 in rolled && rolled[0] != rolled[1]) else (rolled.count { it == 1 } == 0 && rolled.count { it == 5 } == 0 && rolled.distinct().size == diceCount)
                if (bust) {
                    turnPot = 0; msg = "Bust! Turn pot cleared — roll again."; store.playError()
                } else {
                    val gain = if (diceCount == 2) sum * 2 else (rolled.count { it == 1 } * 15 + rolled.count { it == 5 } * 10 + (if (rolled.groupingBy { it }.eachCount().values.any { it >= 3 }) 45 else sum))
                    turnPot += gain; msg = "Hot Roll! +$gain in pot ($turnPot total) — Roll or Bank!"
                    store.playGood()
                }
            }
        }
    }

    fun bankNow() {
        if (turnPot <= 0 || rolling) return
        banked += turnPot; turnPot = 0; store.playWoodPieceThud()
        if (banked >= targetGoal) {
            store.recordVaultWin(game, banked, "${game.title} Lv.$level Goal Reached!")
            level += 1; banked = 0; turnPot = 0
        } else msg = "Banked safely! Reach $targetGoal to level up."
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            if (isShutBox) listOf("Level" to "Lv.$level", "Shut" to "${shutFlaps.size} / 9", "To Match" to "$remainingSum")
            else listOf("Level" to "Lv.$level", "Banked" to "$banked / $targetGoal", "Turn Pot" to "+$turnPot")
        )
        Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        // Top Recessed Emerald Felt & Gold Dice Tray (zero-snap landing before flaps unlock)
        TopDiceTrayBar(
            playerLabel = if (isShutBox) "SHUT THE BOX • LV.$level" else "DICE ROLLER • LV.$level",
            subtitle = if (rolling) "Tumbling ivory dice…" else if (isShutBox && remainingSum > 0) "Tap flaps summing to $remainingSum" else "Tap die to roll",
            dieValue = dice.firstOrNull() ?: 6,
            secondDieValue = if (dice.size >= 2) dice[1] else null,
            rollTriggerId = rollSeq,
            enabled = !rolling && (!isShutBox || remainingSum == 0),
            accentColor = VaultPalette.Gold,
            onRollClick = { rollNow() },
            onImpactSound = { store.playWoodPieceThud() }
        )

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            // Mahogany Dice Box with Green Baize Tray & 3D Hinged Wooden Number Flaps (1..9)
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                shadowElevation = 14.dp,
                modifier = Modifier.fillMaxWidth().height(if (isShutBox) 256.dp else 196.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF14583C), Color(0xFF0A3323), Color(0xFF061E14))))
                        .border(1.5.dp, VaultPalette.Gold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isShutBox) {
                        // Hinged Wooden Number Flaps (1..9) stamped in Gold Foil with 3D rotationX slam!
                        Row(
                            modifier = Modifier.fillMaxWidth().height(76.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            for (n in 1..9) {
                                val isShut = n in shutFlaps
                                val flapAngle by animateFloatAsState(
                                    targetValue = if (isShut) 78f else 0f,
                                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    label = "flap_$n"
                                )
                                val canShut = !isShut && !rolling && remainingSum >= n
                                Surface(
                                    onClick = {
                                        if (canShut) {
                                            shutFlaps = shutFlaps + n
                                            remainingSum -= n
                                            store.playWoodPieceThud()
                                            if (shutFlaps.size == 9) {
                                                store.recordVaultWin(game, 300 + level * 40, "Box Shut Cleanly!")
                                                level += 1; shutFlaps = emptySet(); remainingSum = 0
                                            } else if (remainingSum == 0) {
                                                msg = "Clean slam! Roll again to shut remaining flaps."
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isShut) Color(0xFF2B1408) else Color(0xFF6B3216),
                                    border = BorderStroke(
                                        if (canShut) 1.8.dp else 1.dp,
                                        if (canShut) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f)
                                    ),
                                    shadowElevation = if (isShut) 1.dp else 7.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .graphicsLayer {
                                            rotationX = flapAngle
                                            cameraDistance = 12f * density
                                            alpha = if (isShut) 0.50f else 1f
                                        }
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(Brush.verticalGradient(listOf(Color(0xFF8C4620), Color(0xFF5A2A10)))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .background(VaultPalette.Gold.copy(alpha = 0.65f))
                                        )
                                        Text("$n", fontSize = 18.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                    }
                                }
                            }
                        }
                    }

                    // Baize Tray Sum Readout
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (isShutBox && remainingSum > 0) "REMAINING: $remainingSum" else "SUM: ${dice.sum()}",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = VaultPalette.Gold,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                if (isShutBox) "${9 - shutFlaps.size} wooden flaps standing" else "Roll dice to beat the high mark",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD1FAE5)
                            )
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { rollNow() },
                enabled = !rolling,
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                modifier = Modifier.weight(1.3f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Toss 3D Dice", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            if (isShutBox) {
                QuietButton(
                    onClick = { shutFlaps = emptySet(); remainingSum = 0; msg = "Flaps reset! Toss the dice." },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Reset Box", fontSize = 13.sp, fontWeight = FontWeight.Black) }
            } else {
                QuietButton(
                    onClick = { bankNow() },
                    enabled = turnPot > 0 && !rolling,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Bank +$turnPot", fontSize = 13.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}
