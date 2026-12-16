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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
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
            QuietButton(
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
            QuietButton(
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
            QuietButton(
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
            QuietButton(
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
            QuietButton(
                onClick = { if (path.size > 1) path = path.dropLast(1) },
                enabled = path.size > 1,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            QuietButton(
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
            QuietButton(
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
                modifier = Modifier.height(38.dp),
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

