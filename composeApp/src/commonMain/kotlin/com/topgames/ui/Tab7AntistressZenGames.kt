package com.topgames.ui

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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ==================== #63 INFINITE BUBBLE WRAP (ZERO-AD ASMR POPPING) ====================
@Composable
fun BubbleWrapZenGame(state: TopGamesUiState, store: TopGamesStore) {
    val rows = 8; val cols = 6
    var sheetNum by remember { mutableStateOf(1) }
    var popped by remember(sheetNum) { mutableStateOf(List(rows) { List(cols) { false } }) }
    var totalPopped by remember { mutableStateOf(0) }

    fun popAt(r: Int, c: Int) {
        if (r !in 0 until rows || c !in 0 until cols || popped[r][c]) return
        popped = popped.mapIndexed { ri, row -> row.mapIndexed { ci, p -> if (ri == r && ci == c) true else p } }
        totalPopped++
        store.playBubblePop()
        if (totalPopped % 48 == 0) store.updateBestScore(GameId.BUBBLE_WRAP_ZEN, totalPopped)
    }

    val left = popped.sumOf { row -> row.count { !it } }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Popped" to "$totalPopped", "Sheet" to "#$sheetNum", "Remaining" to "$left / ${rows * cols}"))
        Text("Tap or drag smoothly across bubbles — zero timers, zero ads!", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val w = minOf(maxWidth, maxHeight * 0.78f, 360.dp)
            val h = minOf(maxHeight, w * 1.28f)
            val latestPopped by rememberUpdatedState(popped)

            Surface(
                modifier = Modifier.size(w, h),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0C2D3E),
                border = BorderStroke(2.dp, Color(0xFF38BDF8).copy(alpha = 0.5f))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .pointerInput(sheetNum) {
                            detectTapGestures { offset ->
                                val c = ((offset.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                val r = ((offset.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                if (!latestPopped[r][c]) popAt(r, c)
                            }
                        }
                        .pointerInput(sheetNum) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val pos = change.position
                                if (pos.x in 0f..size.width.toFloat() && pos.y in 0f..size.height.toFloat()) {
                                    val c = ((pos.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                    val r = ((pos.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                    if (!latestPopped[r][c]) popAt(r, c)
                                }
                            }
                        }
                ) {
                    val cw = size.width / cols
                    val ch = size.height / rows
                    val rad = minOf(cw, ch) * 0.42f
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val center = Offset((c + 0.5f) * cw, (r + 0.5f) * ch)
                            if (popped[r][c]) {
                                // Flattened wrinkled popped pocket
                                drawCircle(Color(0xFF08202D), radius = rad * 0.85f, center = center)
                                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.2f), radius = rad * 0.85f, center = center, style = Stroke(2f))
                                drawLine(Color(0xFF38BDF8).copy(alpha = 0.25f), Offset(center.x - rad * 0.35f, center.y - rad * 0.2f), Offset(center.x + rad * 0.35f, center.y + rad * 0.25f), strokeWidth = 2f)
                            } else {
                                // Glossy inflated air dome
                                drawCircle(
                                    brush = com.topgames.ui.SafeBrush.radialGradient(
                                        listOf(Color(0xFFBAE6FD).copy(alpha = 0.85f), Color(0xFF0284C7).copy(alpha = 0.72f), Color(0xFF0369A1)),
                                        center = Offset(center.x - rad * 0.25f, center.y - rad * 0.25f),
                                        radius = rad * 1.4f
                                    ),
                                    radius = rad,
                                    center = center
                                )
                                drawCircle(Color.White.copy(alpha = 0.72f), radius = rad * 0.24f, center = Offset(center.x - rad * 0.32f, center.y - rad * 0.32f))
                                drawCircle(Color.White.copy(alpha = 0.35f), radius = rad, center = center, style = Stroke(1.8f))
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { sheetNum++; store.playTap() },
            modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(14.dp)
        ) { Text(if (left == 0) "✨ Unroll Fresh Bubble Sheet" else "Fresh Bubble Sheet", fontSize = 13.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== #64 BAMBOO WIND CHIMES (PENTATONIC STRUM PHYSICS) ====================
@Composable
fun BambooChimesZenGame(state: TopGamesUiState, store: TopGamesStore) {
    // Serene C-major pentatonic scale spanning 2 octaves
    val notes = remember { listOf(261.63, 293.66, 329.63, 392.00, 440.00, 523.25, 587.33, 659.25) }
    val labels = remember { listOf("C4", "D4", "E4", "G4", "A4", "C5", "D5", "E5") }
    var angles by remember { mutableStateOf(List(8) { 0f }) }
    var vels by remember { mutableStateOf(List(8) { 0f }) }
    var strums by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(18L)
            val na = angles.toMutableList()
            val nv = vels.toMutableList()
            for (i in 0 until 8) {
                val acc = -0.09f * na[i]
                nv[i] = (nv[i] + acc) * 0.94f
                na[i] += nv[i]
            }
            angles = na
            vels = nv
        }
    }

    fun strikeTube(idx: Int, pushDir: Float = 1f) {
        if (idx !in 0..7) return
        vels = vels.mapIndexed { i, v -> if (i == idx) pushDir * 0.16f else v }
        strums++
        store.playChime(notes[idx])
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Scale" to "Pentatonic", "Notes Played" to "$strums", "Tubes" to "8 Bamboo"))
        Text("Swipe gently back and forth across the hanging bamboo tubes to play calm wind melodies.", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E261B),
                border = BorderStroke(2.dp, Color(0xFF15803D))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            var lastTube = -1
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val idx = ((offset.x / size.width) * 8).toInt().coerceIn(0, 7)
                                    lastTube = idx
                                    strikeTube(idx, 1f)
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val idx = ((change.position.x / size.width) * 8).toInt().coerceIn(0, 7)
                                    if (idx != lastTube) {
                                        lastTube = idx
                                        strikeTube(idx, if (drag.x >= 0f) 1f else -1f)
                                    }
                                },
                                onDragEnd = { lastTube = -1 }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val idx = ((offset.x / size.width) * 8).toInt().coerceIn(0, 7)
                                strikeTube(idx, 1f)
                            }
                        }
                ) {
                    val w = size.width; val h = size.height
                    // Wooden top hanger bar
                    drawRoundRect(Color(0xFF78350F), Offset(w * 0.06f, h * 0.08f), Size(w * 0.88f, 18f), CornerRadius(9f, 9f))
                    val spacing = (w * 0.84f) / 8f
                    for (i in 0 until 8) {
                        val anchorX = w * 0.08f + (i + 0.5f) * spacing
                        val anchorY = h * 0.08f + 16f
                        val tubeLen = h * (0.64f - i * 0.045f)
                        val ang = angles[i]
                        val swayX = sin(ang) * tubeLen
                        val endY = anchorY + 34f + cos(ang) * tubeLen
                        val topX = anchorX + sin(ang) * 34f
                        val topY = anchorY + cos(ang) * 34f
                        val endX = anchorX + swayX

                        // Suspension cord
                        drawLine(Color(0xFFD6D3D1).copy(alpha = 0.65f), Offset(anchorX, anchorY), Offset(topX, topY), strokeWidth = 2.5f)
                        // Bamboo chime tube
                        val glow = abs(ang).coerceIn(0f, 0.35f) / 0.35f
                        drawLine(
                            color = Color(0xFFD97706).copy(alpha = 0.85f + glow * 0.15f),
                            start = Offset(topX, topY),
                            end = Offset(endX, endY),
                            strokeWidth = spacing * 0.42f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFFFEF08A).copy(alpha = 0.38f + glow * 0.45f),
                            start = Offset(topX - 3f, topY),
                            end = Offset(endX - 3f, endY),
                            strokeWidth = spacing * 0.12f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { for (i in 0..7) strikeTube(i, if (i % 2 == 0) 1f else -1f) },
                modifier = Modifier.weight(1f).height(40.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("🍃 Gentle Breeze", fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ==================== #65 NEWTON'S CRADLE (PENDULUM MOMENTUM PHYSICS) ====================
@Composable
fun NewtonsCradleZenGame(state: TopGamesUiState, store: TopGamesStore) {
    var liftCount by remember { mutableStateOf(1) } // 1, 2, or 3 balls swinging
    var phase by remember { mutableStateOf(0f) }
    var amplitude by remember { mutableStateOf(0.55f) }
    var running by remember { mutableStateOf(true) }

    LaunchedEffect(running, liftCount) {
        var prevSign = 1
        while (running) {
            delay(16L)
            phase += 0.068f
            amplitude = (amplitude * 0.9992f).coerceAtLeast(0.18f)
            val s = sin(phase)
            val sign = if (s >= 0f) 1 else -1
            if (sign != prevSign) {
                prevSign = sign
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Swinging" to "$liftCount Ball${if (liftCount > 1) "s" else ""}", "Energy" to "${(amplitude * 100).toInt()}%", "Mode" to "Perpetual Zen"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 3).forEach { n ->
                PickChip(
                    selected = liftCount == n,
                    onClick = { liftCount = n; amplitude = 0.65f; running = true; store.playTap() },
                    label = { Text("$n Ball${if (n > 1) "s" else ""}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0F172A),
                border = BorderStroke(2.dp, Color(0xFF475569))
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { amplitude = 0.72f; running = true; store.playClack() }
                        }
                ) {
                    val w = size.width; val h = size.height
                    val barY = h * 0.16f
                    val ropeLen = h * 0.52f
                    val ballR = minOf(w * 0.068f, 26f)
                    val centerIdx = 2f
                    // Chrome stand frame
                    drawLine(Color(0xFF94A3B8), Offset(w * 0.14f, barY), Offset(w * 0.86f, barY), strokeWidth = 9f, cap = StrokeCap.Round)
                    drawLine(Color(0xFF64748B), Offset(w * 0.16f, barY), Offset(w * 0.16f, h * 0.88f), strokeWidth = 7f)
                    drawLine(Color(0xFF64748B), Offset(w * 0.84f, barY), Offset(w * 0.84f, h * 0.88f), strokeWidth = 7f)
                    drawRoundRect(Color(0xFF334155), Offset(w * 0.10f, h * 0.86f), Size(w * 0.80f, 22f), CornerRadius(10f, 10f))

                    val rawSwing = sin(phase) * amplitude
                    for (i in 0 until 5) {
                        val ax = w / 2f + (i - centerIdx) * (ballR * 2.04f)
                        val angle = when {
                            rawSwing < 0f && i < liftCount -> rawSwing
                            rawSwing > 0f && i >= 5 - liftCount -> rawSwing
                            else -> 0f
                        }
                        val bx = ax + sin(angle) * ropeLen
                        val by = barY + cos(angle) * ropeLen
                        drawLine(Color(0xFFCBD5E1).copy(alpha = 0.7f), Offset(ax, barY), Offset(bx, by), strokeWidth = 2.2f)
                        // Polished chrome steel sphere
                        drawCircle(
                            brush = com.topgames.ui.SafeBrush.radialGradient(
                                listOf(Color.White, Color(0xFF94A3B8), Color(0xFF334155)),
                                center = Offset(bx - ballR * 0.3f, by - ballR * 0.3f),
                                radius = ballR * 1.3f
                            ),
                            radius = ballR,
                            center = Offset(bx, by)
                        )
                    }
                }
            }
        }

        Button(
            onClick = { amplitude = 0.72f; running = true; store.playClack() },
            modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)
        ) { Text("Pull & Release Spheres", fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== #66 ZEN SAND GARDEN (RAKE GROOVES & RIVER STONES) ====================
@Composable
fun ZenSandGardenGame(state: TopGamesUiState, store: TopGamesStore) {
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var stones by remember { mutableStateOf(listOf(Offset(0.32f, 0.36f), Offset(0.68f, 0.62f))) }
    var stoneMode by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Strokes" to "${strokes.size}", "Stones" to "${stones.size}", "Tool" to if (stoneMode) "Stone" else "Rake"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickChip(selected = !stoneMode, onClick = { stoneMode = false; store.playTap() }, label = { Text("Bamboo Rake", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
            PickChip(selected = stoneMode, onClick = { stoneMode = true; store.playTap() }, label = { Text("Place Stone", fontSize = 12.sp, fontWeight = FontWeight.Bold) })
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val latestStoneMode by rememberUpdatedState(stoneMode)
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF78350F),
                border = BorderStroke(5.dp, Color(0xFF451A03))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                if (latestStoneMode) {
                                    stones = (stones + Offset(offset.x / size.width, offset.y / size.height)).takeLast(8)
                                    store.playClack()
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (!latestStoneMode) currentStroke = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (!latestStoneMode) currentStroke = currentStroke + change.position
                                },
                                onDragEnd = {
                                    if (currentStroke.size >= 2) {
                                        strokes = (strokes + listOf(currentStroke)).takeLast(40)
                                    }
                                    currentStroke = emptyList()
                                },
                                onDragCancel = { currentStroke = emptyList() }
                            )
                        }
                ) {
                    // Warm sunlit Japanese sand bed
                    drawRoundRect(Color(0xFFF3E5C8), cornerRadius = CornerRadius(14f, 14f))
                    // Subtle background combed lines
                    for (y in 20..size.height.toInt() step 22) {
                        drawLine(Color(0xFFE2CCA4), Offset(8f, y.toFloat()), Offset(size.width - 8f, y.toFloat()), strokeWidth = 2f)
                    }
                    // Raked parallel triple-tine grooves
                    (strokes + listOfNotNull(currentStroke.takeIf { it.size >= 2 })).forEach { pts ->
                        listOf(-12f, 0f, 12f).forEach { off ->
                            val path = Path().apply {
                                pts.forEachIndexed { idx, p ->
                                    if (idx == 0) moveTo(p.x, p.y + off) else lineTo(p.x, p.y + off)
                                }
                            }
                            drawPath(path, Color(0xFFCBB182), style = Stroke(5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(path, Color(0xFFFFF8EB).copy(alpha = 0.7f), style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    // Smooth River Stones
                    stones.forEach { st ->
                        val c = Offset(st.x * size.width, st.y * size.height)
                        drawCircle(Color(0xFFCBB182), radius = 34f, center = c, style = Stroke(3f))
                        drawCircle(Color.Black.copy(alpha = 0.25f), radius = 22f, center = Offset(c.x + 3f, c.y + 4f))
                        drawCircle(Color(0xFF475569), radius = 22f, center = c)
                        drawCircle(Color(0xFF94A3B8).copy(alpha = 0.55f), radius = 8f, center = Offset(c.x - 6f, c.y - 6f))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(onClick = { strokes = emptyList(); store.playTap() }, modifier = Modifier.weight(1f).height(38.dp)) { Text("Smooth Sand", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            QuietButton(onClick = { stones = emptyList(); store.playTap() }, modifier = Modifier.weight(1f).height(38.dp)) { Text("Clear Stones", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #67 FIDGET SWITCH BOARD (MECHANICAL CLICK PANEL) ====================
@Composable
fun FidgetSwitchesZenGame(state: TopGamesUiState, store: TopGamesStore) {
    var switches by remember { mutableStateOf(List(6) { it % 2 == 0 }) }
    var dialStep by remember { mutableStateOf(0) }
    var clicks by remember { mutableStateOf(0) }
    var sliderVal by remember { mutableStateOf(0.5f) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Clicks" to "$clicks", "Switches ON" to "${switches.count { it }}/6", "Dial" to "${dialStep * 30}°"))

        // 6 Chunky Tactile Toggle Switches
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Mechanical Toggle Bank", fontSize = 12.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (row in 0..1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0..2) {
                            val idx = row * 3 + col
                            val on = switches[idx]
                            Surface(
                                onClick = {
                                    switches = switches.mapIndexed { i, b -> if (i == idx) !b else b }
                                    clicks++
                                    if (!on) store.playGood() else store.playClack()
                                },
                                modifier = Modifier.weight(1f).height(64.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = if (on) VaultPalette.Indigo else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(2.dp, if (on) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline)
                            ) {
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(if (on) VaultPalette.Emerald else Color(0xFF475569)))
                                    Spacer(Modifier.height(4.dp))
                                    Text(if (on) "ON" else "OFF", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tactile Rotary Detent Wheel + Squishy Buttons
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                onClick = { dialStep = (dialStep + 1) % 12; clicks++; store.playClack() },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val animAngle by animateFloatAsState(dialStep * 30f, tween(160))
                    Canvas(Modifier.size(110.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.44f
                        drawCircle(Color(0xFF1E293B), radius = r, center = c)
                        drawCircle(VaultPalette.Gold, radius = r, center = c, style = Stroke(4f))
                        val rad = (animAngle - 90.0) * PI / 180.0
                        drawCircle(VaultPalette.Gold, radius = 10f, center = Offset(c.x + cos(rad).toFloat() * r * 0.65f, c.y + sin(rad).toFloat() * r * 0.65f))
                    }
                    Text("Click Dial", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
                }
            }

            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Pop Pad" to VaultPalette.Pink, "Chime Pad" to VaultPalette.Sky, "Clack Pad" to VaultPalette.Emerald).forEach { (lbl, col) ->
                    Surface(
                        onClick = {
                            clicks++
                            when (lbl) {
                                "Pop Pad" -> store.playBubblePop()
                                "Chime Pad" -> store.playChime(523.25)
                                else -> store.playClack()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = col.copy(alpha = 0.22f),
                        border = BorderStroke(2.dp, col)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.Black, color = col)
                        }
                    }
                }
            }
        }

        // Smooth Precision Fidget Slider
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = sliderVal,
                onValueChange = {
                    val oldStep = (sliderVal * 10).toInt()
                    val newStep = (it * 10).toInt()
                    sliderVal = it
                    if (newStep != oldStep) { clicks++; store.playTap() }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }
}

// ==================== #68 WOODEN DOMINO CASCADE (ASMR CHAIN TOPPLE) ====================
@Composable
fun WoodenDominoesZenGame(state: TopGamesUiState, store: TopGamesStore) {
    val count = 24
    var fallen by remember { mutableStateOf(0) }
    var toppling by remember { mutableStateOf(false) }
    var pattern by remember { mutableStateOf(0) } // 0 Spiral, 1 Wave

    LaunchedEffect(toppling) {
        if (!toppling) return@LaunchedEffect
        for (i in (fallen + 1)..count) {
            delay(65L)
            fallen = i
            store.playClack()
        }
        toppling = false
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Standing" to "${count - fallen}", "Toppled" to "$fallen / $count", "Track" to if (pattern == 0) "Spiral" else "S-Wave"))

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1F1610),
                border = BorderStroke(2.dp, Color(0xFF92400E))
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                if (!toppling) {
                                    if (fallen >= count) fallen = 0
                                    toppling = true
                                }
                            }
                        }
                ) {
                    val w = size.width; val h = size.height
                    val palette = listOf(VaultPalette.Gold, VaultPalette.Coral, VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Pink)
                    for (i in 0 until count) {
                        val t = i.toFloat() / (count - 1)
                        val pt = if (pattern == 0) {
                            val ang = t * 3.8f * PI
                            val rad = minOf(w, h) * (0.10f + t * 0.34f)
                            Offset(w / 2f + cos(ang).toFloat() * rad, h / 2f + sin(ang).toFloat() * rad)
                        } else {
                            Offset(w * (0.12f + t * 0.76f), h * 0.5f + sin(t * 2.8f * PI).toFloat() * h * 0.30f)
                        }
                        val isDown = i < fallen
                        val col = palette[i % palette.size]
                        if (isDown) {
                            drawRoundRect(col.copy(alpha = 0.65f), Offset(pt.x - 16f, pt.y - 6f), Size(32f, 12f), CornerRadius(4f, 4f))
                        } else {
                            drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(pt.x - 5f, pt.y - 16f), Size(14f, 34f), CornerRadius(4f, 4f))
                            drawRoundRect(col, Offset(pt.x - 7f, pt.y - 18f), Size(14f, 34f), CornerRadius(4f, 4f))
                            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(pt.x - 7f, pt.y - 18f), Size(14f, 34f), CornerRadius(4f, 4f), style = Stroke(1.5f))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(onClick = { pattern = 1 - pattern; fallen = 0; toppling = false; store.playTap() }, modifier = Modifier.weight(1f).height(40.dp)) {
                Text("Switch Track", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { if (fallen >= count) { fallen = 0; toppling = false } else toppling = true },
                modifier = Modifier.weight(1.3f).height(40.dp)
            ) { Text(if (fallen >= count) "Stand Up All" else "▶ Topple Chain!", fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ==================== #69 GLOW MANDALA STUDIO (8-WAY RADIAL SYMMETRY) ====================
private data class MandalaStroke(val points: List<Offset>, val color: Color)

@Composable
fun GlowMandalaZenGame(state: TopGamesUiState, store: TopGamesStore) {
    val neonColors = remember { listOf(VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Gold, VaultPalette.Emerald, VaultPalette.Violet, Color.White) }
    var colorIdx by remember { mutableStateOf(0) }
    var folds by remember { mutableStateOf(8) }
    var strokes by remember { mutableStateOf<List<MandalaStroke>>(emptyList()) }
    var currentPts by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Symmetry" to "${folds}× Radial", "Strokes" to "${strokes.size}", "Canvas" to "Obsidian"))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            neonColors.forEachIndexed { idx, col ->
                Surface(
                    onClick = { colorIdx = idx; store.playTap() },
                    shape = CircleShape,
                    color = col,
                    border = BorderStroke(if (colorIdx == idx) 3.dp else 1.dp, if (colorIdx == idx) Color.White else Color.Transparent),
                    modifier = Modifier.size(30.dp)
                ) {}
            }
            Spacer(Modifier.width(4.dp))
            PickChip(
                selected = true,
                onClick = { folds = when (folds) { 4 -> 8; 8 -> 12; else -> 4 }; store.playTap() },
                label = { Text("${folds}×", fontSize = 11.5.sp, fontWeight = FontWeight.Black) }
            )
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 370.dp)
            val latestColor by rememberUpdatedState(neonColors[colorIdx])

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF060A15),
                border = BorderStroke(2.dp, latestColor.copy(alpha = 0.65f))
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { currentPts = listOf(it) },
                                onDrag = { ch, _ -> ch.consume(); currentPts = currentPts + ch.position },
                                onDragEnd = {
                                    if (currentPts.size >= 2) strokes = (strokes + MandalaStroke(currentPts, latestColor)).takeLast(45)
                                    currentPts = emptyList()
                                    store.playChime(523.25 + colorIdx * 55.0)
                                },
                                onDragCancel = { currentPts = emptyList() }
                            )
                        }
                ) {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val guideR = size.minDimension * 0.42f
                    // Subtle radial guide rings & symmetry spokes
                    drawCircle(Color.White.copy(alpha = 0.08f), radius = guideR, center = Offset(cx, cy), style = Stroke(1.5f))
                    drawCircle(Color.White.copy(alpha = 0.06f), radius = guideR * 0.55f, center = Offset(cx, cy), style = Stroke(1.2f))
                    for (k in 0 until folds) {
                        val a = (2.0 * PI * k) / folds
                        drawLine(
                            Color.White.copy(alpha = 0.06f),
                            Offset(cx, cy),
                            Offset(cx + cos(a).toFloat() * guideR, cy + sin(a).toFloat() * guideR),
                            strokeWidth = 1.2f
                        )
                    }

                    // Soft luminous starter lotus blossom when canvas is fresh
                    if (strokes.isEmpty() && currentPts.isEmpty()) {
                        for (k in 0 until folds) {
                            val a = (2.0 * PI * k) / folds
                            val tipX = cx + cos(a).toFloat() * guideR * 0.58f
                            val tipY = cy + sin(a).toFloat() * guideR * 0.58f
                            val petalCol = if (k % 2 == 0) VaultPalette.Pink else VaultPalette.Sky
                            drawLine(petalCol.copy(alpha = 0.20f), Offset(cx, cy), Offset(tipX, tipY), strokeWidth = 10f, cap = StrokeCap.Round)
                            drawLine(petalCol.copy(alpha = 0.65f), Offset(cx, cy), Offset(tipX, tipY), strokeWidth = 3f, cap = StrokeCap.Round)
                            drawCircle(petalCol.copy(alpha = 0.85f), radius = 6f, center = Offset(tipX, tipY))
                        }
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.9f), radius = 9f, center = Offset(cx, cy))
                    }

                    fun drawMirrored(pts: List<Offset>, col: Color) {
                        if (pts.size < 2) return
                        for (k in 0 until folds) {
                            val angle = (2.0 * PI * k) / folds
                            val ca = cos(angle).toFloat(); val sa = sin(angle).toFloat()
                            val path = Path().apply {
                                pts.forEachIndexed { idx, p ->
                                    val dx = p.x - cx; val dy = p.y - cy
                                    val rx = cx + dx * ca - dy * sa
                                    val ry = cy + dx * sa + dy * ca
                                    if (idx == 0) moveTo(rx, ry) else lineTo(rx, ry)
                                }
                            }
                            drawPath(path, col.copy(alpha = 0.28f), style = Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(path, col, style = Stroke(4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    strokes.forEach { drawMirrored(it.points, it.color) }
                    if (currentPts.size >= 2) drawMirrored(currentPts, neonColors[colorIdx])
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(onClick = { strokes = strokes.dropLast(1); store.playTap() }, enabled = strokes.isNotEmpty(), modifier = Modifier.weight(1f).height(38.dp)) { Text("Undo", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            QuietButton(onClick = { strokes = emptyList(); store.playTap() }, modifier = Modifier.weight(1f).height(38.dp)) { Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #70 POND RIPPLE & 4-7-8 BREATHING ZEN ====================
private data class WaterRipple(val position: Offset, val born: Long)
private const val RippleDuration = 1_600_000_000L
private const val BreathCycle = 19_000_000_000L

internal fun pondScale(nanos: Long): Float {
    val t = (nanos % BreathCycle) / 1_000_000_000f
    val u = when {
        t < 4f -> t / 4f
        t < 11f -> 1f
        else -> (19f - t) / 8f
    }
    return .55f + .45f * u * u * (3f - 2f * u)
}

internal fun pondCue(second: Int): String = when (val t = second % 19) {
    in 0..3 -> "Breathe in · ${4 - t}"
    in 4..10 -> "Hold · ${11 - t}"
    else -> "Breathe out · ${19 - t}"
}

@Composable
fun PebbleRippleZenGame(state: TopGamesUiState, store: TopGamesStore) {
    val ripples = remember { mutableStateListOf<WaterRipple>() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var start by remember { mutableLongStateOf(0L) }
    var guided by remember { mutableStateOf(true) }
    val reduced = state.config.reduceMotion
    val cue by remember { derivedStateOf { pondCue(((elapsed - start) / 1_000_000_000L).toInt()) } }
    val active by remember { derivedStateOf { guided || ripples.isNotEmpty() } }

    // Read the high-frequency clock only when drawing. Idle free play needs no frames.
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (active) {
            val now = withFrameNanos { it }
            elapsed += now - last
            last = now
            while (ripples.isNotEmpty() && elapsed - ripples.first().born >= RippleDuration) {
                ripples.removeAt(0)
            }
        }
    }
    fun splash(point: Offset, sound: Boolean) {
        if (ripples.size >= 14) ripples.removeAt(0)
        ripples.add(WaterRipple(point, elapsed))
        if (sound) store.playChime(392.0 + point.x * 260.0)
    }

    Column(
        Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Pond" to if (guided) "4-7-8" else "Free play", "Ripples" to "Tap or drag"))
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().semantics {
                contentDescription = "Lily pond"
                onClick("Make a ripple") { splash(Offset(.5f, .32f), true); true }
            }.pointerInput(Unit) {
                awaitPointerEventScope {
                    var lastSound = 0L
                    var lastDrop = Offset.Zero
                    while (true) {
                        val change = awaitPointerEvent().changes.first()
                        if (!change.pressed) continue
                        val p = change.position
                        if (!change.previousPressed || (p - lastDrop).getDistance() >= 22.dp.toPx()) {
                            val ring = !change.previousPressed || change.uptimeMillis - lastSound >= 240L
                            splash(Offset((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f)), ring)
                            if (ring) lastSound = change.uptimeMillis
                            lastDrop = p
                        }
                        change.consume()
                    }
                }
            }) {
                val d = size.minDimension
                drawRect(Brush.verticalGradient(listOf(Color(0xFF22777C), Color(0xFF07374C), Color(0xFF061D37))))
                repeat(34) { i ->
                    drawCircle(Color.White.copy(alpha = .14f), d * (.003f + .001f * (i % 4)),
                        Offset(size.width * (i * 37 % 97) / 97, size.height * (i * 71 % 101) / 101))
                }
                fun lily(x: Float, y: Float, r: Float, flower: Boolean) {
                    val at = Offset(x * size.width, y * size.height)
                    val radius = d * r
                    drawCircle(Color(0x2B00142D), radius, at + Offset(0f, radius * .14f))
                    drawArc(Color(0xFF369A83), 30f, 327f, true, at - Offset(radius, radius), Size(radius * 2, radius * 2))
                    if (flower) {
                        repeat(7) { i ->
                            val a = i * 2 * PI / 7
                            drawCircle(Color(0xFFFFD9DC), radius * .28f, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * (radius * .42f))
                        }
                        drawCircle(Color(0xFFFFCA66), radius * .3f, at)
                    }
                }
                lily(.08f, .19f, .065f, false)
                lily(.21f, .1f, .105f, true)
                lily(.92f, .81f, .075f, false)
                lily(.76f, .91f, .12f, true)
                if (guided) {
                    val radius = d * .31f * if (reduced) 1f else pondScale(elapsed - start)
                    drawCircle(Color(0x195FFFF1), radius * 1.22f)
                    drawCircle(Color(0x503EC1B4), radius)
                    drawCircle(Color(0xCCADFFEB), radius, style = Stroke(1.5.dp.toPx()))
                }
                for (drop in ripples) {
                    val fraction = (elapsed - drop.born).toFloat() / RippleDuration
                    val point = Offset(drop.position.x * size.width, drop.position.y * size.height)
                    val alpha = 1f - fraction
                    val radius = d * if (reduced) .08f else .02f + .4f * (1f - alpha * alpha)
                    drawCircle(Color(0xFF88EDFF).copy(alpha = alpha * .85f), radius, point, style = Stroke(2.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = alpha * .52f), radius * .72f, point, style = Stroke(1.dp.toPx()))
                }
            }
            if (guided) {
                Text(cue, Modifier.background(Color(0xE606263D), CircleShape).padding(14.dp, 8.dp),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            }
        }
        QuietButton(
            onClick = { guided = !guided; start = elapsed; store.playTap() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text(if (guided) "Free pond" else "Start 4-7-8 guide", fontWeight = FontWeight.Bold) }
    }
}
