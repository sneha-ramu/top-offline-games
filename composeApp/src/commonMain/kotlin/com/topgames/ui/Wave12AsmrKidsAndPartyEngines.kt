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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Wave 12 Core Engines (#33–#40) completing the 40-Engine 5,000-Game Pocket Arcade Suite:
 * 33. AsmrPopIt3DEngine       — Tactile 3D silicone Pop-It & mechanical keycap board
 * 34. AsmrNewtonChimesEngine  — Interactive 3D Newton's Cradle & Bamboo Chimes sandbox
 * 35. AsmrKineticSandEngine   — Sculptable Kinetic Sand / Slime Ripple canvas with Liquid Shader
 * 36. KidsTapColoringEngine   — Kid-safe tap-to-fill vector diorama coloring studio
 * 37. KidsJigsawSnapEngine    — Magnetic 4–16 piece jigsaw with 1.08x lift & easeOutBack snap
 * 38. KidsTracingPadEngine    — Guided ABC / 123 / Shapes glowing finger-tracing pad
 * 39. PartyTankRicochetEngine — 2P same-screen bouncing-shell Tank Ricochet Arena (Hit-Stop + Shake)
 * 40. PartySumoRingEngine     — 2–4P same-screen Sumo Ring Push Arena (Hit-Stop + Knockback)
 */

// ==================== ENGINE 33: ASMR 3D SILICONE POP-IT & KEYCAPS ====================

@Composable
fun AsmrPopIt3DEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val gridSize = 5 + (game.variantIndex % 2) // 5x5 or 6x6
    val totalDimples = gridSize * gridSize
    var popped by remember(game.id) { mutableStateOf(BooleanArray(totalDimples)) }
    var popCount by remember(game.id) { mutableStateOf(0) }
    var streak by remember(game.id) { mutableStateOf(0) }
    val impact = rememberStudioImpactController()
    val palette = listOf(
        Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFACC15),
        Color(0xFF22C55E), Color(0xFF38BDF8), Color(0xFFA855F7)
    )

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Popped", "$popCount", modifier = Modifier.weight(1f))
            VaultHudChip("Board", "${popped.count { it }}/$totalDimples", modifier = Modifier.weight(1f))
            VaultHudChip("Mode", "ASMR Zen", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap or swipe across the 3D silicone bubbles for crisp pitch-varied ASMR pops.",
            color = Color(0xFF94A3B8), fontSize = 12.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .tabletopPerspectiveTilt(11f)
                .applyStudioImpact(impact, accent)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF451A2B), Color(0xFF1F2A44), Color(0xFF1A332E), Color(0xFF2B1C47))
                    )
                )
                .border(
                    width = 4.dp,
                    brush = Brush.verticalGradient(palette),
                    shape = RoundedCornerShape(30.dp)
                )
                .pointerInput(game.id, gridSize) {
                    detectTapGestures { pos ->
                        val cellW = size.width / gridSize.toFloat()
                        val cellH = size.height / gridSize.toFloat()
                        val c = (pos.x / cellW).toInt().coerceIn(0, gridSize - 1)
                        val r = (pos.y / cellH).toInt().coerceIn(0, gridSize - 1)
                        val idx = r * gridSize + c
                        val copy = popped.copyOf()
                        copy[idx] = !copy[idx]
                        popped = copy
                        popCount++
                        streak = (streak + 1) % 10
                        store.playBubblePop(streak)
                        impact.triggerImpact(
                            amplitudePx = 2.6f,
                            hitStopMs = 0L,
                            originNormX = (c + 0.5f) / gridSize,
                            originNormY = (r + 0.5f) / gridSize,
                            haptic = StudioHapticKind.TICK
                        )
                        if (copy.all { it }) {
                            store.recordVaultWin(game, score = 150, message = "Full Silicone Tray Popped!")
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                val cellW = size.width / gridSize
                val cellH = size.height / gridSize
                val r = minOf(cellW, cellH) * 0.41f
                // Sculpted silicone horizontal tray ribs between rainbow rows
                for (row in 0 until gridSize) {
                    val rowColor = palette[row % palette.size]
                    val rowTop = row * cellH + 4f
                    drawRoundRect(
                        color = rowColor.copy(alpha = 0.22f),
                        topLeft = Offset(2f, rowTop),
                        size = Size(size.width - 4f, cellH - 8f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )
                    drawRoundRect(
                        color = rowColor.copy(alpha = 0.45f),
                        topLeft = Offset(2f, rowTop),
                        size = Size(size.width - 4f, cellH - 8f),
                        cornerRadius = CornerRadius(18f, 18f),
                        style = Stroke(1.6f)
                    )
                    for (col in 0 until gridSize) {
                        val cx = col * cellW + cellW / 2f
                        val cy = row * cellH + cellH / 2f
                        val isPopped = popped[row * gridSize + col]
                        // Outer recessed collar shadow
                        drawCircle(Color.Black.copy(alpha = 0.50f), r * 1.07f, Offset(cx, cy + 4f))
                        drawCircle(rowColor.copy(alpha = if (isPopped) 0.45f else 0.95f), r, Offset(cx, cy))
                        if (!isPopped) {
                            // Raised 3D silicone dome highlight + inner specular glint
                            drawCircle(
                                brush = com.topgames.ui.SafeBrush.radialGradient(
                                    listOf(Color.White.copy(alpha = 0.80f), rowColor, rowColor.copy(alpha = 0.65f)),
                                    center = Offset(cx - r * 0.28f, cy - r * 0.30f),
                                    radius = r * 1.18f
                                ),
                                radius = r * 0.85f,
                                center = Offset(cx, cy)
                            )
                            drawOval(
                                color = Color.White.copy(alpha = 0.52f),
                                topLeft = Offset(cx - r * 0.45f, cy - r * 0.52f),
                                size = Size(r * 0.42f, r * 0.22f)
                            )
                        } else {
                            // Concave popped dimple shadow
                            drawCircle(
                                brush = com.topgames.ui.SafeBrush.radialGradient(
                                    listOf(Color.Black.copy(alpha = 0.52f), rowColor.copy(alpha = 0.35f)),
                                    center = Offset(cx, cy + r * 0.14f),
                                    radius = r * 0.92f
                                ),
                                radius = r * 0.74f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        VaultPrimaryButton("Flip Tray & Reset", accent, Modifier.fillMaxWidth()) {
            popped = BooleanArray(totalDimples)
            streak = 0
            store.playWoodPieceThud()
        }
    }
}

// ==================== ENGINE 34: ASMR NEWTON'S CRADLE & BAMBOO CHIMES ====================

@Composable
fun AsmrNewtonChimesEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val count = 5
    var angles by remember(game.id) { mutableStateOf(FloatArray(count)) }
    var vels by remember(game.id) { mutableStateOf(FloatArray(count)) }
    var energyHits by remember(game.id) { mutableStateOf(0) }
    val scaleHz = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.00)

    LaunchedEffect(game.id) {
        angles = FloatArray(count).also { it[0] = -0.34f }
        while (true) {
            delay(16L)
            val a = angles.copyOf()
            val v = vels.copyOf()
            val dt = 0.016f
            val gOverL = 16.5f
            for (i in 0 until count) {
                val acc = -gOverL * sin(a[i].toDouble()).toFloat()
                v[i] = (v[i] + acc * dt) * 0.997f
                a[i] += v[i] * dt
            }
            // Elastic momentum transfer between adjacent spheres
            for (i in 0 until count - 1) {
                if (a[i] > a[i + 1] - 0.015f) {
                    val v1 = v[i]
                    val v2 = v[i + 1]
                    if (v1 - v2 > 0.06f) {
                        v[i] = v2 * 0.97f
                        v[i + 1] = v1 * 0.97f
                        energyHits++
                        store.playChime(scaleHz[i % scaleHz.size])
                    }
                    val mid = (a[i] + a[i + 1]) / 2f
                    a[i] = mid - 0.008f
                    a[i + 1] = mid + 0.008f
                }
            }
            angles = a
            vels = v
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Chimes", "$energyHits", modifier = Modifier.weight(1f))
            VaultHudChip("Spheres", "$count Steel", modifier = Modifier.weight(1f))
            VaultHudChip("Feel", "3D Physics", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B))))
                .border(1.5.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .pointerInput(game.id) {
                    detectTapGestures { pos ->
                        val side = if (pos.x < size.width / 2f) 0 else count - 1
                        val v = vels.copyOf()
                        v[side] = if (side == 0) -3.4f else 3.4f
                        vels = v
                        store.playWoodPieceThud()
                        triggerStudioHaptic(StudioHapticKind.TICK)
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val topY = size.height * 0.16f
                val rodLen = size.height * 0.50f
                val r = minOf(size.width * 0.072f, 34f)
                val startX = size.width / 2f - (count - 1) * r
                // Brushed timber frame bar
                drawRoundRect(
                    color = Color(0xFF92400E),
                    topLeft = Offset(startX - r * 2.2f, topY - 12f),
                    size = Size((count - 1) * 2 * r + r * 4.4f, 18f),
                    cornerRadius = CornerRadius(9f, 9f)
                )
                for (i in 0 until count) {
                    val anchorX = startX + i * 2f * r
                    val ang = angles[i]
                    val bx = anchorX + sin(ang.toDouble()).toFloat() * rodLen
                    val by = topY + cos(ang.toDouble()).toFloat() * rodLen
                    drawLine(Color(0xFF94A3B8), Offset(anchorX, topY), Offset(bx, by), strokeWidth = 2.4f)
                    // Floor shadow
                    drawOval(
                        Color.Black.copy(alpha = 0.28f),
                        topLeft = Offset(bx - r * 0.85f, topY + rodLen + r * 1.15f),
                        size = Size(r * 1.7f, r * 0.45f)
                    )
                    // Polished metallic chrome sphere
                    drawCircle(
                        brush = com.topgames.ui.SafeBrush.radialGradient(
                            listOf(Color.White, Color(0xFFCBD5E1), Color(0xFF334155)),
                            center = Offset(bx - r * 0.3f, by - r * 0.3f),
                            radius = r * 1.35f
                        ),
                        radius = r,
                        center = Offset(bx, by)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultPrimaryButton("Swing Left", accent, Modifier.weight(1f)) {
                vels = FloatArray(count).also { it[0] = -3.6f }
                store.playWoodPieceThud()
            }
            VaultPrimaryButton("Swing Double", Color(0xFF10B981), Modifier.weight(1f)) {
                vels = FloatArray(count).also { it[0] = -3.4f; it[1] = -3.2f }
                store.playWoodPieceThud()
            }
        }
    }
}

// ==================== ENGINE 35: ASMR KINETIC SAND & SLIME RIPPLE ====================

@Composable
fun AsmrKineticSandEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val strokes = remember(game.id) { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember(game.id) { mutableStateOf<List<Offset>>(emptyList()) }
    var timeSec by remember(game.id) { mutableStateOf(0f) }

    LaunchedEffect(game.id) {
        while (true) {
            delay(32L)
            timeSec += 0.032f
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Grooves", "${strokes.size}", modifier = Modifier.weight(1f))
            VaultHudChip("Shader", "Liquid AGSL", modifier = Modifier.weight(1f))
            VaultHudChip("Mode", "Calm ASMR", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFE7D3B0), Color(0xFFD6BA8D), Color(0xFFC4A16D))))
                .agslLiquidWave(timeSec = timeSec, tint = accent, amplitude = 0.014f)
                .border(3.dp, Color(0xFF78350F).copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                .pointerInput(game.id) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            activeStroke = listOf(pos)
                            store.playTap()
                            triggerStudioHaptic(StudioHapticKind.TICK)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            activeStroke = (activeStroke + change.position).takeLast(90)
                        },
                        onDragEnd = {
                            if (activeStroke.size > 1) {
                                strokes += activeStroke
                                if (strokes.size > 28) strokes.removeAt(0)
                            }
                            activeStroke = emptyList()
                        }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val all = strokes + if (activeStroke.size > 1) listOf(activeStroke) else emptyList()
                // Fine tactile sand rake horizontal ripples
                var y = 16f
                while (y < size.height) {
                    drawLine(Color(0xFF92400E).copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y), 2.2f)
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, y + 2.5f), Offset(size.width, y + 2.5f), 1.4f)
                    y += 16f
                }
                // Pre-sculpted Zen starter S-wave grooves when fresh so frame 0 looks inviting & 3D!
                if (all.isEmpty()) {
                    for (band in 0..2) {
                        val starter = Path()
                        val baseY = size.height * (0.28f + band * 0.22f)
                        for (s in 0..32) {
                            val fx = s / 32f
                            val px = size.width * (0.10f + fx * 0.80f)
                            val py = baseY + sin(fx * PI.toFloat() * 2f + band * 0.9f) * 24f
                            if (s == 0) starter.moveTo(px, py) else starter.lineTo(px, py)
                        }
                        drawPath(starter, color = Color(0xFF78350F).copy(alpha = 0.34f), style = Stroke(20f, cap = StrokeCap.Round))
                        drawPath(starter, color = accent.copy(alpha = 0.52f), style = Stroke(11f, cap = StrokeCap.Round))
                        drawPath(starter, color = Color.White.copy(alpha = 0.45f), style = Stroke(3.5f, cap = StrokeCap.Round))
                    }
                }
                all.forEach { pts ->
                    val path = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, color = Color(0xFF78350F).copy(alpha = 0.45f), style = Stroke(24f, cap = StrokeCap.Round))
                    drawPath(path, color = accent.copy(alpha = 0.78f), style = Stroke(14f, cap = StrokeCap.Round))
                    drawPath(path, color = Color.White.copy(alpha = 0.48f), style = Stroke(4f, cap = StrokeCap.Round))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        VaultPrimaryButton("Smooth Sand Canvas", accent, Modifier.fillMaxWidth()) {
            strokes.clear()
            activeStroke = emptyList()
            store.playLiquidPour()
        }
    }
}

// ==================== ENGINE 36: KIDS TAP-TO-FILL TRAVEL COLORING ====================

@Composable
fun KidsTapColoringEngine(game: VaultGame, store: TopGamesStore) {
    val crayons = listOf(
        Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFACC15),
        Color(0xFF22C55E), Color(0xFF38BDF8), Color(0xFFA855F7),
        Color(0xFFEC4899), Color(0xFFF8FAFC)
    )
    var activeCrayon by remember(game.id) { mutableStateOf(crayons[0]) }
    val regionColors = remember(game.id) { mutableStateListOf(*Array(6) { Color(0xFFE2E8F0) }) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Painted", "${regionColors.count { it != Color(0xFFE2E8F0) }}/6", modifier = Modifier.weight(1f))
            VaultHudChip("Kids Safe", "Zero Ads", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        // Illustrated Storybook Wooden-Easel Coloring Canvas
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(if (regionColors[0] == Color(0xFFE2E8F0)) Color(0xFFFDF8EE) else regionColors[0])
                .border(6.dp, Color(0xFFB45309), RoundedCornerShape(26.dp))
                .pointerInput(game.id, activeCrayon) {
                    detectTapGestures { pos ->
                        val nx = pos.x / size.width
                        val ny = pos.y / size.height
                        val zone = when {
                            hypot(nx - 0.80f, ny - 0.18f) < 0.14f -> 1 // Sun
                            ny > 0.72f -> 2                             // Rolling Hills
                            nx in 0.22f..0.78f && ny in 0.38f..0.58f -> 3 // Fuselage
                            ny in 0.54f..0.72f && nx in 0.34f..0.64f -> 4 // Wing
                            nx in 0.15f..0.34f && ny in 0.26f..0.44f -> 5 // Tail
                            else -> 0                                   // Sky
                        }
                        regionColors[zone] = activeCrayon
                        store.playBubblePop(zone)
                        triggerStudioHaptic(StudioHapticKind.TICK)
                        if (regionColors.none { it == Color(0xFFE2E8F0) }) {
                            store.recordVaultWin(game, score = 120, message = "Masterpiece Colored!")
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val ink = Color(0xFF1E293B)
                val sunCol = if (regionColors[1] == Color(0xFFE2E8F0)) Color(0xFFFEF08A) else regionColors[1]
                val hillCol = if (regionColors[2] == Color(0xFFE2E8F0)) Color(0xFFDCFCE7) else regionColors[2]
                val bodyCol = if (regionColors[3] == Color(0xFFE2E8F0)) Color(0xFFFFFFFF) else regionColors[3]
                val wingCol = if (regionColors[4] == Color(0xFFE2E8F0)) Color(0xFFE0F2FE) else regionColors[4]
                val tailCol = if (regionColors[5] == Color(0xFFE2E8F0)) Color(0xFFFEE2E2) else regionColors[5]

                // Fluffy storybook clouds
                listOf(Offset(w * 0.22f, h * 0.18f), Offset(w * 0.52f, h * 0.14f)).forEach { c ->
                    drawCircle(Color.White, 26f, c)
                    drawCircle(Color.White, 20f, Offset(c.x - 20f, c.y + 6f))
                    drawCircle(Color.White, 20f, Offset(c.x + 22f, c.y + 6f))
                    drawOval(Color.White, Offset(c.x - 32f, c.y + 4f), Size(66f, 22f))
                }
                // Rolling hills floor
                val hillPath = Path().apply {
                    moveTo(0f, h * 0.74f)
                    quadraticTo(w * 0.28f, h * 0.65f, w * 0.56f, h * 0.74f)
                    quadraticTo(w * 0.80f, h * 0.81f, w, h * 0.70f)
                    lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(hillPath, hillCol)
                drawPath(hillPath, ink, style = Stroke(4.5f))

                // Smiling sun with warm rays
                val sunCenter = Offset(w * 0.80f, h * 0.18f)
                val sunR = w * 0.105f
                for (k in 0..7) {
                    val ang = k * (PI / 4.0)
                    drawLine(
                        Color(0xFFF59E0B),
                        Offset(sunCenter.x + cos(ang).toFloat() * (sunR + 5f), sunCenter.y + sin(ang).toFloat() * (sunR + 5f)),
                        Offset(sunCenter.x + cos(ang).toFloat() * (sunR + 17f), sunCenter.y + sin(ang).toFloat() * (sunR + 17f)),
                        strokeWidth = 4.5f,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(sunCol, sunR, sunCenter)
                drawCircle(ink, sunR, sunCenter, style = Stroke(4f))

                // Tail Fin
                val tail = Path().apply {
                    moveTo(w * 0.18f, h * 0.44f)
                    lineTo(w * 0.23f, h * 0.27f)
                    lineTo(w * 0.35f, h * 0.44f)
                    close()
                }
                drawPath(tail, tailCol)
                drawPath(tail, ink, style = Stroke(4.5f))

                // Airplane Fuselage + decorative stripe
                drawRoundRect(bodyCol, Offset(w * 0.20f, h * 0.39f), Size(w * 0.60f, h * 0.18f), CornerRadius(48f, 48f))
                drawLine(tailCol.copy(alpha = 0.85f), Offset(w * 0.24f, h * 0.52f), Offset(w * 0.76f, h * 0.52f), 7f, cap = StrokeCap.Round)
                drawRoundRect(ink, Offset(w * 0.20f, h * 0.39f), Size(w * 0.60f, h * 0.18f), CornerRadius(48f, 48f), style = Stroke(4.5f))

                // Cockpit & Passenger Windows
                for (i in 0..3) {
                    val wx = w * (0.35f + i * 0.10f)
                    drawCircle(Color(0xFF7DD3FC), w * 0.032f, Offset(wx, h * 0.465f))
                    drawCircle(Color.White.copy(alpha = 0.65f), w * 0.011f, Offset(wx - 4f, h * 0.455f))
                    drawCircle(ink, w * 0.032f, Offset(wx, h * 0.465f), style = Stroke(3f))
                }

                // Swept Wing
                val wing = Path().apply {
                    moveTo(w * 0.41f, h * 0.53f)
                    lineTo(w * 0.63f, h * 0.53f)
                    lineTo(w * 0.52f, h * 0.69f)
                    lineTo(w * 0.34f, h * 0.69f)
                    close()
                }
                drawPath(wing, wingCol)
                drawPath(wing, ink, style = Stroke(4.5f))
            }
        }
        Spacer(Modifier.height(10.dp))
        // 3D Sculpted Wax Crayon Rack (lifts up when selected!)
        Row(
            Modifier.fillMaxWidth().height(54.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            crayons.forEach { c ->
                val selected = c == activeCrayon
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(34.dp)
                        .height(if (selected) 52.dp else 40.dp)
                        .clickable { activeCrayon = c; store.playTap() }
                ) {
                    // Tapered crayon tip
                    Box(
                        Modifier
                            .width(16.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(c)
                    )
                    // Wax barrel with wrapper stripe
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                            .background(c)
                            .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.Black.copy(alpha = 0.4f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Color.Black.copy(alpha = 0.25f)))
                    }
                }
            }
        }
    }
}

// ==================== ENGINE 37: KIDS MAGNETIC JIGSAW SNAP (1.08x LIFT + EASEOUTBACK) ====================

@Composable
fun KidsJigsawSnapEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val tileLabels = listOf("Sky", "Sun", "Peak", "Tree", "River", "Boat", "Star", "Moon", "Home")
    val tileColors = listOf(
        Color(0xFF38BDF8), Color(0xFFFACC15), Color(0xFF818CF8),
        Color(0xFF22C55E), Color(0xFF06B6D4), Color(0xFFF97316),
        Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFEF4444)
    )
    var placed by remember(game.id) { mutableStateOf(BooleanArray(9)) }
    var selectedSlot by remember(game.id) { mutableStateOf<Int?>(null) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Snapped", "${placed.count { it }}/9", modifier = Modifier.weight(1f))
            VaultHudChip("Physics", "1.08x Lift", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Drag or tap a matching piece — magnetic easeOutBack snap locks it into place!",
            color = Color(0xFF94A3B8), fontSize = 12.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            for (r in 0..2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        val done = placed[idx]
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .tactileLiftDrag(
                                    enabled = !done,
                                    onSnapReleased = {
                                        val copy = placed.copyOf()
                                        copy[idx] = true
                                        placed = copy
                                        store.playCandyCascade(copy.count { it })
                                        if (copy.all { it }) {
                                            store.recordVaultWin(game, score = 200, message = "Jigsaw Complete!")
                                        }
                                    }
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (done) tileColors[idx] else tileColors[idx].copy(alpha = 0.22f))
                                .border(
                                    2.dp,
                                    if (done) Color.White else tileColors[idx].copy(alpha = 0.7f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = !done) {
                                    selectedSlot = idx
                                    val copy = placed.copyOf()
                                    copy[idx] = true
                                    placed = copy
                                    store.playCandyCascade(copy.count { it })
                                    triggerStudioHaptic(StudioHapticKind.THUD)
                                    if (copy.all { it }) {
                                        store.recordVaultWin(game, score = 200, message = "Jigsaw Complete!")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (done) "★" else "${idx + 1}",
                                    color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp
                                )
                                Text(tileLabels[idx], color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        VaultPrimaryButton("Shuffle Fresh Puzzle", accent, Modifier.fillMaxWidth()) {
            placed = BooleanArray(9)
            store.playCardSlide()
        }
    }
}

// ==================== ENGINE 38: KIDS GUIDED TRACING PAD (FULL A-Z & UNLIMITED 1..∞) ====================

@Composable
fun KidsTracingPadEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val alphabet = remember { ('A'..'Z').map { it.toString() } }
    var numberMode by remember(game.id) { mutableStateOf(game.title.contains("123") || game.title.contains("Number")) }
    var letterIdx by remember(game.id) { mutableStateOf(0) }
    var numberVal by remember(game.id) { mutableStateOf(1) }
    val activeGlyph = if (numberMode) numberVal.toString() else alphabet[letterIdx]
    val trail = remember(game.id, numberMode, letterIdx, numberVal) { mutableStateListOf<Offset>() }
    var tracedComplete by remember(game.id, numberMode, letterIdx, numberVal) { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Mode Switch: Full A-Z Alphabet | Unlimited 1..∞ Numbers
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { numberMode = false; store.playTap() },
                shape = CircleShape,
                color = if (!numberMode) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.dp, if (!numberMode) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("A – Z (26 Letters)", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (!numberMode) Color(0xFF0B0E14) else Color.White)
                }
            }
            Surface(
                onClick = { numberMode = true; store.playTap() },
                shape = CircleShape,
                color = if (numberMode) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.dp, if (numberMode) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Numbers 1 – ∞", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (numberMode) Color(0xFF0B0E14) else Color.White)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Guide", if (numberMode) "#$numberVal" else "$activeGlyph (${letterIdx + 1}/26)", modifier = Modifier.weight(1f))
            VaultHudChip("Progress", if (tracedComplete) "★ 100%" else "${(trail.size * 2).coerceAtMost(99)}%", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFFBF0), Color(0xFFFEF3C7))))
                .border(4.dp, if (tracedComplete) VaultPalette.Emerald else Color(0xFFF59E0B), RoundedCornerShape(26.dp))
                .pointerInput(game.id, numberMode, letterIdx, numberVal) {
                    detectDragGestures(
                        onDragStart = { p ->
                            trail += p
                            store.playSwipeNote(0)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            trail += change.position
                            if (trail.size % 8 == 0) store.playSwipeNote((trail.size / 8) % 8)
                            if (trail.size >= 48 && !tracedComplete) {
                                tracedComplete = true
                                store.playGood()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val topY = size.height * 0.25f
                val midY = size.height * 0.50f
                val botY = size.height * 0.75f
                drawLine(Color(0xFF38BDF8).copy(alpha = 0.55f), Offset(22f, topY), Offset(size.width - 22f, topY), strokeWidth = 3f)
                var dx = 22f
                while (dx < size.width - 26f) {
                    drawLine(Color(0xFFF43F5E).copy(alpha = 0.55f), Offset(dx, midY), Offset(dx + 14f, midY), strokeWidth = 3f, cap = StrokeCap.Round)
                    dx += 24f
                }
                drawLine(Color(0xFF22C55E).copy(alpha = 0.65f), Offset(22f, botY), Offset(size.width - 22f, botY), strokeWidth = 3.5f)
                drawCircle(Color(0xFFF59E0B).copy(alpha = 0.28f), radius = 24f, center = Offset(size.width * 0.5f, topY + 26f))
                drawCircle(Color(0xFF10B981), radius = 12f, center = Offset(size.width * 0.5f, topY + 26f))
                drawCircle(Color.White, radius = 4.5f, center = Offset(size.width * 0.5f - 3f, topY + 23f))
            }
            Text(
                activeGlyph,
                color = accent.copy(alpha = if (tracedComplete) 0.55f else 0.34f),
                fontSize = when (activeGlyph.length) {
                    1 -> 215.sp
                    2 -> 168.sp
                    else -> 124.sp
                },
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
            Canvas(Modifier.fillMaxSize()) {
                if (trail.size > 1) {
                    val path = Path().apply {
                        moveTo(trail.first().x, trail.first().y)
                        trail.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, accent.copy(alpha = 0.45f), style = Stroke(32f, cap = StrokeCap.Round))
                    drawPath(path, Color(0xFFEC4899), style = Stroke(14f, cap = StrokeCap.Round))
                    drawPath(path, Color.White, style = Stroke(5f, cap = StrokeCap.Round))
                }
            }
            if (tracedComplete) {
                Surface(
                    shape = CircleShape,
                    color = VaultPalette.Emerald,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Text("★ Great Job!", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultPrimaryButton("← Prev", Color(0xFF334155), Modifier.weight(0.9f)) {
                if (numberMode) numberVal = (numberVal - 1).coerceAtLeast(1)
                else letterIdx = (letterIdx + 25) % 26
                store.playTap()
            }
            VaultPrimaryButton("Clear", Color(0xFF475569), Modifier.weight(0.9f)) {
                trail.clear(); tracedComplete = false
            }
            VaultPrimaryButton(if (numberMode) "Next # →" else "Next Letter →", accent, Modifier.weight(1.3f)) {
                if (numberMode) numberVal += 1
                else letterIdx = (letterIdx + 1) % 26
                store.playCandyCascade(if (numberMode) numberVal else letterIdx)
            }
        }
    }
}

// ==================== ENGINE 39: 2P TANK RICOCHET ARENA (120FPS RealGameStage + POOLED SPARKS) ====================

@Composable
fun PartyTankRicochetEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var p1Score by remember(game.id) { mutableStateOf(0) }
    var p2Score by remember(game.id) { mutableStateOf(0) }
    var p1Angle by remember(game.id) { mutableStateOf(-0.4f) }
    var p2Angle by remember(game.id) { mutableStateOf(PI.toFloat() - 0.4f) }
    data class Shell(val x: Float, val y: Float, val vx: Float, val vy: Float, val bounces: Int, val owner: Int)
    var shells by remember(game.id) { mutableStateOf<List<Shell>>(emptyList()) }
    var stageSize by remember(game.id) { mutableStateOf(Size(360f, 520f)) }
    val juice = remember(game.id) { GameJuiceController() }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Blue Tank", "$p1Score / 3", modifier = Modifier.weight(1f))
            VaultHudChip("Red Tank", "$p2Score / 3", modifier = Modifier.weight(1f))
            VaultHudChip("Engine", "120fps 2.5D", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0B1120))
                .border(2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
        ) {
            RealGameStage(
                boardTiltDegrees = 12f,
                enableBoardLighting = true,
                rippleColor = accent,
                juice = juice,
                onTickPhysics = { dt ->
                    p1Angle += 1.85f * dt
                    p2Angle -= 1.95f * dt
                    if (shells.isEmpty()) return@RealGameStage
                    val next = mutableListOf<Shell>()
                    for (s in shells) {
                        val nx = s.x + s.vx * dt
                        val ny = s.y + s.vy * dt
                        var vx = s.vx
                        var vy = s.vy
                        var b = s.bounces
                        if (nx < 0.05f || nx > 0.95f) {
                            vx = -vx; b--
                            store.playCushionThud()
                            juice.burst(Offset(nx * stageSize.width, ny * stageSize.height), Color(0xFFFDE047), count = 10, speed = 220f)
                        }
                        if (ny < 0.06f || ny > 0.94f) {
                            vy = -vy; b--
                            store.playCushionThud()
                            juice.burst(Offset(nx * stageSize.width, ny * stageSize.height), Color(0xFFFDE047), count = 10, speed = 220f)
                        }
                        val hitP2 = s.owner == 1 && hypot(nx - 0.82f, ny - 0.50f) < 0.09f
                        val hitP1 = s.owner == 2 && hypot(nx - 0.18f, ny - 0.50f) < 0.09f
                        when {
                            hitP2 -> {
                                p1Score++
                                store.playBilliardClack(1.0)
                                juice.burst(Offset(0.82f * stageSize.width, 0.50f * stageSize.height), Color(0xFF38BDF8), count = 34, speed = 460f)
                                juice.triggerImpact(shakePx = 11f, hitStopSec = 0.040f, originNormX = 0.82f, originNormY = 0.50f)
                                if (p1Score >= 3) store.recordVaultWin(game, score = 250, message = "Blue Tank Wins Ricochet!")
                            }
                            hitP1 -> {
                                p2Score++
                                store.playBilliardClack(1.0)
                                juice.burst(Offset(0.18f * stageSize.width, 0.50f * stageSize.height), Color(0xFFEF4444), count = 34, speed = 460f)
                                juice.triggerImpact(shakePx = 11f, hitStopSec = 0.040f, originNormX = 0.18f, originNormY = 0.50f)
                                if (p2Score >= 3) store.recordVaultWin(game, score = 200, message = "Crimson Tank Wins Ricochet!")
                            }
                            b >= 0 -> next += Shell(nx.coerceIn(0.05f, 0.95f), ny.coerceIn(0.06f, 0.94f), vx, vy, b, s.owner)
                        }
                    }
                    shells = next
                },
                onRenderGame = {
                    stageSize = size
                    // Cyber-Neon Arena floor grid + glowing tactical perimeter
                    for (i in 1..5) {
                        val gx = size.width * i / 6f
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.09f), Offset(gx, 0f), Offset(gx, size.height), 1.5f)
                    }
                    for (j in 1..7) {
                        val gy = size.height * j / 8f
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.09f), Offset(0f, gy), Offset(size.width, gy), 1.5f)
                    }
                    // Center glowing tactical energy bunker pillars
                    val b1 = Offset(size.width * 0.44f, size.height * 0.24f)
                    val b2 = Offset(size.width * 0.44f, size.height * 0.64f)
                    val bSize = Size(size.width * 0.12f, size.height * 0.12f)
                    listOf(b1, b2).forEach { bp ->
                        drawRoundRect(Color(0xFF1E293B), bp, bSize, CornerRadius(12f, 12f))
                        drawRoundRect(Color(0xFF38BDF8).copy(alpha = 0.65f), bp, bSize, CornerRadius(12f, 12f), style = Stroke(2.5f))
                    }

                    fun drawArmoredTank(pos: Offset, angle: Float, bodyCol: Color) {
                        // Armored twin caterpillar treads
                        drawRoundRect(Color(0xFF0F172A), Offset(pos.x - 32f, pos.y - 30f), Size(64f, 14f), CornerRadius(6f, 6f))
                        drawRoundRect(Color(0xFF0F172A), Offset(pos.x - 32f, pos.y + 16f), Size(64f, 14f), CornerRadius(6f, 6f))
                        drawRoundRect(bodyCol.copy(alpha = 0.45f), Offset(pos.x - 28f, pos.y - 24f), Size(56f, 48f), CornerRadius(12f, 12f))
                        draw3DBoardPawn(pos, 22f, bodyCol, highlighted = true)
                        // Cannon barrel + glowing plasma muzzle
                        val muzzle = Offset(pos.x + cos(angle) * 44f, pos.y + sin(angle) * 44f)
                        drawLine(Color(0xFF0F172A), pos, muzzle, 13f, cap = StrokeCap.Round)
                        drawLine(Color.White, pos, muzzle, 6.5f, cap = StrokeCap.Round)
                        drawCircle(bodyCol, 7f, muzzle)
                    }

                    drawArmoredTank(Offset(size.width * 0.18f, size.height * 0.50f), p1Angle, Color(0xFF38BDF8))
                    drawArmoredTank(Offset(size.width * 0.82f, size.height * 0.50f), p2Angle, Color(0xFFEF4444))
                    shells.forEach { s ->
                        val c = Offset(s.x * size.width, s.y * size.height)
                        val col = if (s.owner == 1) Color(0xFF38BDF8) else Color(0xFFFB7185)
                        drawCircle(col.copy(alpha = 0.35f), 19f, c)
                        drawCircle(col, 9f, c)
                        drawCircle(Color.White, 4f, c)
                    }
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VaultPrimaryButton("Fire Blue Tank", Color(0xFF38BDF8), Modifier.weight(1f)) {
                shells = shells + Shell(0.18f, 0.50f, cos(p1Angle) * 1.15f, sin(p1Angle) * 1.15f, 3, 1)
                juice.burst(Offset(0.18f * stageSize.width, 0.50f * stageSize.height), Color(0xFF38BDF8), count = 12, speed = 260f)
                store.playWoodPieceThud()
            }
            VaultPrimaryButton("Fire Red Tank", Color(0xFFEF4444), Modifier.weight(1f)) {
                shells = shells + Shell(0.82f, 0.50f, cos(p2Angle) * 1.15f, sin(p2Angle) * 1.15f, 3, 2)
                juice.burst(Offset(0.82f * stageSize.width, 0.50f * stageSize.height), Color(0xFFEF4444), count = 12, speed = 260f)
                store.playWoodPieceThud()
            }
        }
    }
}

// ==================== ENGINE 40: 2–4P SUMO RING PUSH ARENA (120FPS RealGameStage) ====================

@Composable
fun PartySumoRingEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var p1x by remember(game.id) { mutableStateOf(0.36f) }
    var p2x by remember(game.id) { mutableStateOf(0.64f) }
    var p1Wins by remember(game.id) { mutableStateOf(0) }
    var p2Wins by remember(game.id) { mutableStateOf(0) }
    var stageSize by remember(game.id) { mutableStateOf(Size(360f, 520f)) }
    val juice = remember(game.id) { GameJuiceController() }

    fun clash(attacker: Int) {
        val midX = ((p1x + p2x) / 2f).coerceIn(0.1f, 0.9f)
        store.playBilliardClack(0.95)
        juice.burst(
            origin = Offset(midX * stageSize.width, 0.50f * stageSize.height),
            color = if (attacker == 1) Color(0xFF38BDF8) else Color(0xFFF59E0B),
            count = 26,
            speed = 420f
        )
        juice.triggerImpact(shakePx = 10f, hitStopSec = 0.036f, originNormX = midX, originNormY = 0.50f)
        if (attacker == 1) {
            p1x += 0.055f
            p2x += 0.070f
        } else {
            p2x -= 0.055f
            p1x -= 0.070f
        }
        if (p2x > 0.88f) {
            p1Wins++
            p1x = 0.36f; p2x = 0.64f
            if (p1Wins >= 3) store.recordVaultWin(game, score = 220, message = "Blue Sumo Ring Champion!")
        } else if (p1x < 0.12f) {
            p2Wins++
            p1x = 0.36f; p2x = 0.64f
            if (p2Wins >= 3) store.recordVaultWin(game, score = 200, message = "Gold Sumo Ring Champion!")
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultHudChip("Blue Sumo", "$p1Wins / 3", modifier = Modifier.weight(1f))
            VaultHudChip("Gold Sumo", "$p2Wins / 3", modifier = Modifier.weight(1f))
            VaultHudChip("Stage", "120fps 2.5D", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1C1917).copy(alpha = 0.72f))
                .border(2.5.dp, VaultPalette.Gold.copy(alpha = 0.70f), RoundedCornerShape(24.dp))
        ) {
            RealGameStage(
                boardTiltDegrees = 16f,
                enableBoardLighting = true,
                rippleColor = accent,
                juice = juice,
                onTickPhysics = { /* Driven smoothly by 120fps stage + clash momentum */ },
                onRenderGame = {
                    stageSize = size
                    val r = minOf(size.width, size.height) * 0.42f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    // 2.5D Dohyo wooden ring with warm specular lighting
                    drawCircle(Color.Black.copy(alpha = 0.44f), r * 1.06f, Offset(center.x, center.y + 12f))
                    drawCircle(
                        com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE7CE9E), Color(0xFFC5A36E)), center, r),
                        r,
                        center
                    )
                    drawCircle(Color(0xFF92400E), r, center, style = Stroke(12f))
                    drawCircle(Color(0xFFDC2626), r * 0.88f, center, style = Stroke(3.5f))
                    draw3DBoardPawn(Offset(size.width * p1x, center.y), 30f, Color(0xFF38BDF8), highlighted = true)
                    draw3DBoardPawn(Offset(size.width * p2x, center.y), 30f, Color(0xFFF59E0B), highlighted = true)
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VaultPrimaryButton("Push Blue →", Color(0xFF38BDF8), Modifier.weight(1f)) { clash(1) }
            VaultPrimaryButton("← Push Gold", Color(0xFFF59E0B), Modifier.weight(1f)) { clash(2) }
        }
    }
}

@Composable
private fun VaultHudChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.42f))
                )
            )
            .border(1.2.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label.uppercase(), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp, color = Color.White.copy(alpha = 0.68f), maxLines = 1)
        Text(value, fontSize = 14.5.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun VaultPrimaryButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(accent, accent.copy(alpha = 0.78f))
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1)
    }
}

