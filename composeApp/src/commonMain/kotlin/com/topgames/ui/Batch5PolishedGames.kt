package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// BATCH #5 POLISH KIT — shared segmented pills, tier progress bar, turn pill & tool keys
// =====================================================================================

@Composable
internal fun B5ModePills(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { idx, label ->
            val on = idx == selected
            Surface(
                onClick = { onSelect(idx) },
                shape = CircleShape,
                color = if (on) VaultPalette.Gold else Color(0xFF151B26),
                border = BorderStroke(1.dp, if (on) VaultPalette.Gold else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(Modifier.fillMaxSize().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (on) Color(0xFF0B0E14) else Color(0xFFE2E8F0),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun B5TierProgress(left: String, right: String, progress: Float) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                left, Modifier.weight(1f),
                fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Text(right, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = VaultPalette.Gold, maxLines = 1, softWrap = false)
        }
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                Modifier.fillMaxWidth(progress.coerceIn(0.03f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(VaultPalette.Gold.copy(alpha = 0.85f), Color(0xFFFDE047))))
            )
        }
    }
}

@Composable
internal fun B5TurnPill(text: String, accent: Color) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF0C1220).copy(alpha = 0.62f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(7.dp))
            Text(
                text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun B5ToolButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (active) VaultPalette.Gold else Color(0xFF151B26),
        border = BorderStroke(1.2.dp, if (active) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = if (enabled) 0.45f else 0.15f)),
        modifier = modifier.height(40.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tint = when {
                active -> Color(0xFF0B0E14)
                enabled -> VaultPalette.Gold
                else -> Color(0xFF64748B)
            }
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = when {
                    active -> Color(0xFF0B0E14)
                    enabled -> Color(0xFFE2E8F0)
                    else -> Color(0xFF64748B)
                },
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun B5PrimaryButton(label: String, icon: ImageVector, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = VaultPalette.Gold,
            contentColor = Color(0xFF0B0E14),
            disabledContainerColor = Color(0xFF2A3140),
            disabledContentColor = Color(0xFF94A3B8)
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
    ) {
        Icon(icon, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

internal fun b5TierIndex(level: Int): Int = when {
    level <= 2 -> 0
    level <= 6 -> 1
    else -> 2
}

// =====================================================================================
// #23 DOTS & BOXES — cream paper grid, brass pegs, chain-aware AI, hints & 2P pass-and-play
// =====================================================================================

private class DotsGeo(val n: Int) {
    val hCount = (n + 1) * n
    val total = hCount + n * (n + 1)
    fun h(r: Int, c: Int) = r * n + c
    fun v(r: Int, c: Int) = hCount + r * (n + 1) + c
    fun sides(b: Int): IntArray {
        val r = b / n
        val c = b % n
        return intArrayOf(h(r, c), h(r + 1, c), v(r, c), v(r, c + 1))
    }
    fun boxesOf(e: Int): List<Int> {
        val out = ArrayList<Int>(2)
        if (e < hCount) {
            val r = e / n
            val c = e % n
            if (r > 0) out += (r - 1) * n + c
            if (r < n) out += r * n + c
        } else {
            val k = e - hCount
            val r = k / (n + 1)
            val c = k % (n + 1)
            if (c > 0) out += r * n + c - 1
            if (c < n) out += r * n + c
        }
        return out
    }
    fun filled(edges: IntArray, b: Int): Int = sides(b).count { edges[it] != 0 }
}

/** Number of boxes the opponent can greedily harvest after this position (chain length). */
private fun dotsGreedyChain(geo: DotsGeo, edges: IntArray): Int {
    val e = edges.copyOf()
    var taken = 0
    while (true) {
        var found = -1
        for (i in 0 until geo.total) {
            if (e[i] == 0 && geo.boxesOf(i).any { geo.filled(e, it) == 3 }) { found = i; break }
        }
        if (found < 0) break
        e[found] = 9
        taken += geo.boxesOf(found).count { geo.filled(e, it) == 4 }
    }
    return taken
}

private fun dotsPickEdge(geo: DotsGeo, edges: IntArray, tier: Int, rnd: Random): Int {
    val free = (0 until geo.total).filter { edges[it] == 0 }
    if (free.isEmpty()) return -1
    val completing = free.filter { e -> geo.boxesOf(e).any { geo.filled(edges, it) == 3 } }
    val safe = free.filter { e -> geo.boxesOf(e).none { geo.filled(edges, it) == 2 } }
    return when (tier) {
        0 -> when {
            completing.isNotEmpty() && rnd.nextFloat() < 0.7f -> completing.random(rnd)
            safe.isNotEmpty() && rnd.nextFloat() < 0.6f -> safe.random(rnd)
            else -> free.random(rnd)
        }
        1 -> completing.firstOrNull() ?: safe.randomOrNull(rnd) ?: free.random(rnd)
        else -> completing.firstOrNull() ?: safe.randomOrNull(rnd) ?: (free.minByOrNull { e ->
            val t = edges.copyOf(); t[e] = 9; dotsGreedyChain(geo, t)
        } ?: free.first())
    }
}

@Composable
fun DotsAndBoxesGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 15) }
    val n = remember(activeLevel) {
        when {
            activeLevel <= 2 -> 3
            activeLevel <= 5 -> 4
            else -> 5
        }
    }
    val botTier = remember(activeLevel) { b5TierIndex(activeLevel) }
    val geo = remember(n) { DotsGeo(n) }
    val textMeasurer = rememberTextMeasurer()

    var vsBot by remember { mutableStateOf(true) }
    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$round-$vsBot"
    var edges by remember(matchKey) { mutableStateOf(List(geo.total) { 0 }) }
    var boxes by remember(matchKey) { mutableStateOf(List(n * n) { 0 }) }
    var p1Turn by remember(matchKey) { mutableStateOf(true) }
    var lastEdge by remember(matchKey) { mutableStateOf(-1) }
    var hintEdge by remember(matchKey) { mutableStateOf(-1) }
    var hintsLeft by remember(matchKey) { mutableStateOf(if (activeLevel <= 3) 5 else 3) }
    var finished by remember(matchKey) { mutableStateOf(false) }
    var popBoxes by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var combo by remember(matchKey) { mutableStateOf(0) }
    var popTick by remember { mutableStateOf(0) }
    val popAnim = remember { Animatable(1f) }
    val pulse by rememberInfiniteTransition(label = "dotsHint").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "dotsHintPulse"
    )

    LaunchedEffect(popTick) {
        if (popTick > 0) {
            popAnim.snapTo(0f)
            popAnim.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f))
        }
    }

    val total = n * n
    val s1 = boxes.count { it == 1 }
    val s2 = boxes.count { it == 2 }

    fun finish(nb: List<Int>) {
        val a = nb.count { it == 1 }
        val b = nb.count { it == 2 }
        finished = true
        if (vsBot) {
            when {
                a > b -> store.recordVaultWin(state.activeVaultGame, 180 + a * 30 + activeLevel * 40, "Dots & Boxes Lv.$activeLevel Won $a–$b!")
                b > a -> store.recordVaultLoss(state.activeVaultGame, "AI Claims the Grid $b–$a", "Avoid drawing the 3rd side of a box on Lv.$activeLevel!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Dots & Boxes Draw $a–$b!", "Perfectly split grid — rematch?")
            }
        } else {
            when {
                a > b -> store.recordVaultWin(state.activeVaultGame, 180 + a * 30, "Player 1 (Emerald) Wins $a–$b!")
                b > a -> store.recordVaultWin(state.activeVaultGame, 180 + b * 30, "Player 2 (Coral) Wins $b–$a!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Dots & Boxes Draw $a–$b!", "Perfectly split grid — rematch?")
            }
        }
    }

    fun claim(edge: Int, player: Int) {
        if (finished || edge < 0 || edge >= edges.size || edges[edge] != 0) return
        val ne = edges.toMutableList()
        ne[edge] = player
        val arr = ne.toIntArray()
        val nb = boxes.toMutableList()
        val newly = geo.boxesOf(edge).filter { nb[it] == 0 && geo.filled(arr, it) == 4 }
        newly.forEach { nb[it] = player }
        edges = ne
        boxes = nb
        lastEdge = edge
        hintEdge = -1
        if (newly.isNotEmpty()) {
            combo += newly.size
            popBoxes = newly.toSet()
            popTick++
            store.playGood(combo)
        } else {
            combo = 0
            p1Turn = !p1Turn
            store.playClack()
        }
        if (nb.none { it == 0 }) finish(nb)
    }

    LaunchedEffect(matchKey, edges, p1Turn, finished) {
        if (vsBot && !p1Turn && !finished) {
            delay(430L)
            val pick = dotsPickEdge(
                geo, edges.toIntArray(), botTier,
                Random(activeLevel * 977 + round * 131 + edges.count { it != 0 } * 7)
            )
            if (pick >= 0) claim(pick, 2)
        }
    }

    val p1Name = if (vsBot) "You" else "P1"
    val p2Name = if (vsBot) "AI" else "P2"
    val pillText = when {
        finished -> when {
            s1 > s2 -> "$p1Name win the grid $s1–$s2!"
            s2 > s1 -> "$p2Name wins the grid $s2–$s1!"
            else -> "Draw $s1–$s2 — perfectly split!"
        }
        hintEdge >= 0 -> "HINT • Draw the glowing gold line"
        p1Turn -> if (vsBot) "YOUR TURN • Tap between two dots" else "P1 EMERALD • Tap between two dots"
        vsBot -> "AI THINKING…"
        else -> "P2 CORAL • Tap between two dots"
    }
    val pillAccent = when {
        finished || hintEdge >= 0 -> VaultPalette.Gold
        p1Turn -> VaultPalette.Emerald
        else -> VaultPalette.Coral
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("vs ${profile.tier.label} AI", "2P Pass & Play"), if (vsBot) 0 else 1) { idx ->
            store.playTap()
            vsBot = idx == 0
            round++
        }
        VaultStatBar(listOf(p1Name to "$s1", "Level" to "Lv.$activeLevel", p2Name to "$s2"))
        B5TierProgress(
            "${profile.tier.label} • ${n}×$n Boxes • ${if (vsBot) listOf("Casual", "Club", "Chain Master")[botTier] + " AI" else "Pass & Play"}",
            "${s1 + s2}/$total Claimed",
            (s1 + s2).toFloat() / total
        )
        B5TurnPill(pillText, pillAccent)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 384.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.76f)),
                shadowElevation = 16.dp
            ) {
                Box(
                    Modifier
                        .padding(7.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFCF8F0), Color(0xFFF1E8D7))))
                        .border(1.dp, Color(0xFFD6CCB8), RoundedCornerShape(16.dp))
                ) {
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(geo, matchKey) {
                                detectTapGestures { pos ->
                                    if (finished || (vsBot && !p1Turn)) return@detectTapGestures
                                    val w = size.width.toFloat()
                                    val pad = w * 0.09f
                                    val cell = (w - pad * 2f) / n
                                    val gx = (pos.x - pad) / cell
                                    val gy = (pos.y - pad) / cell
                                    val hr = kotlin.math.round(gy).toInt()
                                    val hc = floor(gx).toInt()
                                    val hd = abs(gy - hr)
                                    val vc = kotlin.math.round(gx).toInt()
                                    val vr = floor(gy).toInt()
                                    val vd = abs(gx - vc)
                                    val hOk = hr in 0..n && hc in 0 until n
                                    val vOk = vr in 0 until n && vc in 0..n
                                    val e = when {
                                        hOk && (!vOk || hd <= vd) && hd < 0.42f -> geo.h(hr, hc)
                                        vOk && vd < 0.42f -> geo.v(vr, vc)
                                        else -> -1
                                    }
                                    if (e >= 0 && edges[e] == 0) claim(e, if (p1Turn) 1 else 2)
                                    else if (e >= 0) store.playError()
                                }
                            }
                    ) {
                        val w = size.width
                        val pad = w * 0.09f
                        val cell = (w - pad * 2f) / n
                        fun dot(r: Int, c: Int) = Offset(pad + c * cell, pad + r * cell)
                        fun ends(e: Int): Pair<Offset, Offset> = if (e < geo.hCount) {
                            val r = e / n; val c = e % n
                            dot(r, c) to dot(r, c + 1)
                        } else {
                            val k = e - geo.hCount; val r = k / (n + 1); val c = k % (n + 1)
                            dot(r, c) to dot(r + 1, c)
                        }

                        // 1. Claimed boxes — tinted paper + 3D owner coin token
                        for (b in 0 until total) {
                            val owner = boxes[b]
                            if (owner == 0) continue
                            val r = b / n; val c = b % n
                            val col = if (owner == 1) VaultPalette.Emerald else VaultPalette.Coral
                            val dark = if (owner == 1) Color(0xFF065F46) else Color(0xFF991B1B)
                            val inset = cell * 0.08f
                            drawRoundRect(
                                col.copy(alpha = 0.16f),
                                topLeft = Offset(pad + c * cell + inset, pad + r * cell + inset),
                                size = Size(cell - inset * 2f, cell - inset * 2f),
                                cornerRadius = CornerRadius(cell * 0.12f)
                            )
                            val s = if (b in popBoxes) (0.55f + 0.45f * popAnim.value) else 1f
                            val center = Offset(pad + (c + 0.5f) * cell, pad + (r + 0.5f) * cell)
                            val tr = cell * 0.25f * s
                            drawCircle(Color.Black.copy(alpha = 0.22f), tr, center + Offset(tr * 0.10f, tr * 0.22f))
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = 0.9f), col, dark),
                                    center = center - Offset(tr * 0.35f, tr * 0.35f),
                                    radius = tr * 1.55f
                                ),
                                tr, center
                            )
                            drawCircle(Color.White.copy(alpha = 0.55f), tr * 0.74f, center, style = Stroke(1.4f))
                            val label = if (owner == 1) (if (vsBot) "Y" else "1") else (if (vsBot) "AI" else "2")
                            val layout = textMeasurer.measure(
                                label,
                                TextStyle(fontSize = (tr * 0.78f).toSp(), fontWeight = FontWeight.Black, color = Color.White)
                            )
                            drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
                        }

                        // 2. Edges — faint dashed guides, pulsing hint, inked owned lines with shadow
                        val guide = PathEffect.dashPathEffect(floatArrayOf(cell * 0.07f, cell * 0.07f))
                        for (e in 0 until geo.total) {
                            val (a, b) = ends(e)
                            val owner = edges[e]
                            when {
                                owner == 0 && e == hintEdge -> {
                                    drawLine(VaultPalette.Gold.copy(alpha = 0.35f * pulse), a, b, strokeWidth = cell * 0.22f, cap = StrokeCap.Round)
                                    drawLine(VaultPalette.Gold.copy(alpha = 0.5f + 0.5f * pulse), a, b, strokeWidth = cell * 0.08f, cap = StrokeCap.Round)
                                }
                                owner == 0 -> drawLine(Color(0xFFCDBF9F), a, b, strokeWidth = cell * 0.03f, cap = StrokeCap.Round, pathEffect = guide)
                                else -> {
                                    val col = if (owner == 1) VaultPalette.Emerald else VaultPalette.Coral
                                    if (e == lastEdge) drawLine(col.copy(alpha = 0.30f), a, b, strokeWidth = cell * 0.22f, cap = StrokeCap.Round)
                                    val sh = Offset(cell * 0.015f, cell * 0.03f)
                                    drawLine(Color.Black.copy(alpha = 0.20f), a + sh, b + sh, strokeWidth = cell * 0.09f, cap = StrokeCap.Round)
                                    drawLine(col, a, b, strokeWidth = cell * 0.085f, cap = StrokeCap.Round)
                                    drawLine(Color.White.copy(alpha = 0.35f), a, b, strokeWidth = cell * 0.025f, cap = StrokeCap.Round)
                                }
                            }
                        }

                        // 3. Brushed brass anchor pegs with cast shadows
                        val pr = cell * 0.085f
                        for (r in 0..n) for (c in 0..n) {
                            val p = dot(r, c)
                            drawCircle(Color.Black.copy(alpha = 0.28f), pr, p + Offset(pr * 0.25f, pr * 0.4f))
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(Color(0xFFFEF3C7), VaultPalette.Gold, Color(0xFF92400E)),
                                    center = p - Offset(pr * 0.35f, pr * 0.35f),
                                    radius = pr * 1.6f
                                ),
                                pr, p
                            )
                            drawCircle(Color(0xFF451A03), pr, p, style = Stroke(1.2f))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = "Hint ($hintsLeft)",
                icon = Icons.Rounded.Lightbulb,
                modifier = Modifier.weight(1f),
                enabled = hintsLeft > 0 && !finished && (p1Turn || !vsBot)
            ) {
                hintEdge = dotsPickEdge(geo, edges.toIntArray(), 2, Random(17))
                if (hintEdge >= 0) { hintsLeft--; store.playTap() }
            }
            B5PrimaryButton("New Grid", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap()
                store.clearOutcome()
                round++
            }
        }
    }
}

// =====================================================================================
// #24 MANCALA (KALAH) — vertical rosewood board, agate pebbles, minimax AI, hints & 2P
// =====================================================================================

private class KalahResult(val pits: IntArray, val extraTurn: Boolean, val captured: Int)

private fun kalahSow(pits: IntArray, start: Int, isPlayer: Boolean): KalahResult {
    val p = pits.copyOf()
    var seeds = p[start]
    p[start] = 0
    var idx = start
    val skip = if (isPlayer) 13 else 6
    val myStore = if (isPlayer) 6 else 13
    while (seeds > 0) {
        idx = (idx + 1) % 14
        if (idx == skip) continue
        p[idx]++
        seeds--
    }
    var captured = 0
    val landedMine = if (isPlayer) idx in 0..5 else idx in 7..12
    if (landedMine && p[idx] == 1) {
        val opp = 12 - idx
        if (p[opp] > 0) {
            captured = p[opp] + 1
            p[myStore] += captured
            p[opp] = 0
            p[idx] = 0
        }
    }
    if ((0..5).all { p[it] == 0 } || (7..12).all { p[it] == 0 }) {
        for (i in 0..5) { p[6] += p[i]; p[i] = 0 }
        for (i in 7..12) { p[13] += p[i]; p[i] = 0 }
    }
    return KalahResult(p, idx == myStore, captured)
}

private fun kalahOver(p: IntArray): Boolean = (0..5).all { p[it] == 0 } && (7..12).all { p[it] == 0 }

private fun kalahMinimax(p: IntArray, depth: Int, aiToMove: Boolean, alpha0: Int, beta0: Int): Int {
    if (depth == 0 || kalahOver(p)) return p[13] - p[6]
    var alpha = alpha0
    var beta = beta0
    val moves = if (aiToMove) (7..12).filter { p[it] > 0 } else (0..5).filter { p[it] > 0 }
    if (moves.isEmpty()) return p[13] - p[6]
    return if (aiToMove) {
        var best = Int.MIN_VALUE
        for (m in moves) {
            val r = kalahSow(p, m, false)
            val v = kalahMinimax(r.pits, depth - 1, r.extraTurn, alpha, beta)
            if (v > best) best = v
            if (best > alpha) alpha = best
            if (alpha >= beta) break
        }
        best
    } else {
        var best = Int.MAX_VALUE
        for (m in moves) {
            val r = kalahSow(p, m, true)
            val v = kalahMinimax(r.pits, depth - 1, !r.extraTurn, alpha, beta)
            if (v < best) best = v
            if (best < beta) beta = best
            if (alpha >= beta) break
        }
        best
    }
}

private fun kalahBestMove(p: IntArray, forAi: Boolean, depth: Int): Int {
    val moves = if (forAi) (7..12).filter { p[it] > 0 } else (0..5).filter { p[it] > 0 }
    if (moves.isEmpty()) return -1
    return if (forAi) {
        moves.maxByOrNull { m ->
            val r = kalahSow(p, m, false)
            kalahMinimax(r.pits, depth - 1, r.extraTurn, Int.MIN_VALUE, Int.MAX_VALUE)
        } ?: moves.first()
    } else {
        moves.minByOrNull { m ->
            val r = kalahSow(p, m, true)
            kalahMinimax(r.pits, depth - 1, !r.extraTurn, Int.MIN_VALUE, Int.MAX_VALUE)
        } ?: moves.first()
    }
}

private val B5PebblePalette = listOf(
    Color(0xFF38BDF8), Color(0xFF10B981), Color(0xFFF59E0B),
    Color(0xFFEF4444), Color(0xFFA855F7), Color(0xFFFDE047), Color(0xFFEC4899)
)

@Composable
private fun B5AgateBowl(
    count: Int,
    pitIndex: Int,
    isStore: Boolean,
    clickable: Boolean,
    active: Boolean,
    hinted: Boolean,
    accentText: Color,
    modifier: Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = if (isStore) RoundedCornerShape(24.dp) else CircleShape
    val baseMod = if (onClick != null && clickable) modifier.clickable { onClick() } else modifier
    Surface(
        shape = shape,
        color = Color(0xFF2B1206),
        border = BorderStroke(
            when {
                hinted -> 2.8.dp
                active -> 2.2.dp
                clickable -> 1.5.dp
                else -> 0.9.dp
            },
            when {
                hinted -> Color(0xFF7DD3FC)
                active -> VaultPalette.Gold
                clickable -> VaultPalette.Gold.copy(alpha = 0.70f)
                else -> Color(0xFF6B3A1E)
            }
        ),
        shadowElevation = if (active || hinted) 8.dp else 2.dp,
        modifier = baseMod
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0xFF1F0C04), Color(0xFF3A1A0B), Color(0xFF4F2410)),
                        center = Offset(w * 0.5f, h * 0.56f),
                        radius = maxOf(w, h) * 0.65f
                    )
                )
                val drawCount = count.coerceAtMost(if (isStore) 26 else 10)
                val pr = (minOf(w, h) * if (isStore) 0.13f else 0.15f).coerceIn(4.5f, 9.5f)
                for (k in 0 until drawCount) {
                    val angle = k * 2.39996f + pitIndex * 0.7f
                    val distFrac = if (drawCount == 1) 0f else (0.14f + (k.toFloat() / drawCount) * 0.26f)
                    val px = w * 0.5f + cos(angle) * w * distFrac
                    val py = h * 0.5f + sin(angle) * h * (if (isStore) distFrac * 0.85f else distFrac)
                    val col = B5PebblePalette[(pitIndex * 3 + k) % B5PebblePalette.size]
                    drawCircle(Color.Black.copy(alpha = 0.42f), pr * 1.05f, Offset(px + 1.5f, py + 2f))
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.72f), col, Color(0xFF090D16).copy(alpha = 0.48f)),
                            center = Offset(px - pr * 0.30f, py - pr * 0.30f),
                            radius = pr * 1.35f
                        ),
                        pr, Offset(px, py)
                    )
                    drawCircle(Color.White.copy(alpha = 0.80f), pr * 0.26f, Offset(px - pr * 0.28f, py - pr * 0.28f))
                }
            }
            Surface(
                shape = CircleShape,
                color = Color(0xBF0B0E14),
                border = BorderStroke(0.8.dp, accentText.copy(alpha = 0.55f))
            ) {
                Text(
                    "$count",
                    fontSize = if (isStore) 15.sp else 12.sp,
                    fontWeight = FontWeight.Black,
                    color = accentText,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun MancalaKalahGame(state: TopGamesUiState, store: TopGamesStore) {
    val scope = rememberCoroutineScope()
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 16) }
    val botTier = remember(activeLevel) { b5TierIndex(activeLevel) }
    val depth = when (botTier) { 0 -> 1; 1 -> 3; else -> 6 }

    var vsBot by remember { mutableStateOf(true) }
    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$round-$vsBot"
    val startPits = listOf(4, 4, 4, 4, 4, 4, 0, 4, 4, 4, 4, 4, 4, 0)
    var pits by remember(matchKey) { mutableStateOf(startPits) }
    var p1Turn by remember(matchKey) { mutableStateOf(true) }
    var sowing by remember(matchKey) { mutableStateOf(false) }
    var activeSowPit by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintPit by remember(matchKey) { mutableStateOf(-1) }
    var hintsLeft by remember(matchKey) { mutableStateOf(if (activeLevel <= 3) 5 else 3) }
    var finished by remember(matchKey) { mutableStateOf(false) }
    var eventText by remember(matchKey) { mutableStateOf("") }

    val p1Name = if (vsBot) "You" else "P1"
    val p2Name = if (vsBot) "AI" else "P2"

    fun finish(p: IntArray) {
        finished = true
        val mine = p[6]
        val opp = p[13]
        if (vsBot) {
            when {
                mine > opp -> store.recordVaultWin(state.activeVaultGame, 150 + mine * 10 + activeLevel * 40, "Mancala Lv.$activeLevel Won $mine–$opp!")
                opp > mine -> store.recordVaultLoss(state.activeVaultGame, "AI Wins Mancala $opp–$mine", "Aim for bonus turns & captures on Lv.$activeLevel!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Mancala Draw $mine–$opp!", "Perfectly balanced stores — rematch?")
            }
        } else {
            when {
                mine > opp -> store.recordVaultWin(state.activeVaultGame, 150 + mine * 10, "Player 1 Wins Mancala $mine–$opp!")
                opp > mine -> store.recordVaultWin(state.activeVaultGame, 150 + opp * 10, "Player 2 Wins Mancala $opp–$mine!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Mancala Draw $mine–$opp!", "Perfectly balanced stores — rematch?")
            }
        }
    }

    fun sow(start: Int, isPlayer: Boolean) {
        if (sowing || finished || pits[start] <= 0) return
        sowing = true
        hintPit = -1
        eventText = ""
        val res = kalahSow(pits.toIntArray(), start, isPlayer)
        scope.launch {
            val anim = pits.toMutableList()
            var seeds = anim[start]
            anim[start] = 0
            pits = anim.toList()
            var idx = start
            val skip = if (isPlayer) 13 else 6
            while (seeds > 0) {
                idx = (idx + 1) % 14
                if (idx == skip) continue
                activeSowPit = idx
                anim[idx]++
                seeds--
                pits = anim.toList()
                store.playTap()
                delay(90L)
            }
            delay(120L)
            activeSowPit = null
            pits = res.pits.toList()
            val who = if (isPlayer) p1Name else p2Name
            if (res.captured > 0) store.playGood(2)
            if (kalahOver(res.pits)) {
                sowing = false
                finish(res.pits)
                return@launch
            }
            eventText = when {
                res.captured > 0 -> "$who captured ${res.captured} pebbles!"
                res.extraTurn -> "$who landed in the store — bonus turn!"
                else -> ""
            }
            if (!res.extraTurn) p1Turn = !p1Turn
            store.playClack()
            sowing = false
        }
    }

    LaunchedEffect(matchKey, p1Turn, sowing, finished) {
        if (vsBot && !p1Turn && !sowing && !finished) {
            delay(560L)
            val arr = pits.toIntArray()
            val moves = (7..12).filter { arr[it] > 0 }
            if (moves.isEmpty()) return@LaunchedEffect
            val pick = if (botTier == 0 && Random.nextFloat() < 0.5f) moves.random() else kalahBestMove(arr, true, depth)
            if (pick >= 0) sow(pick, false)
        }
    }

    val pillText = when {
        finished -> when {
            pits[6] > pits[13] -> "$p1Name win ${pits[6]}–${pits[13]}!"
            pits[13] > pits[6] -> "$p2Name wins ${pits[13]}–${pits[6]}!"
            else -> "Draw ${pits[6]}–${pits[13]}!"
        }
        hintPit >= 0 -> "HINT • Sow the glowing blue bowl"
        eventText.isNotEmpty() -> eventText
        sowing -> "Sowing pebbles…"
        p1Turn -> if (vsBot) "YOUR TURN • Tap a glowing left bowl" else "P1 TURN • Tap a left bowl"
        vsBot -> "AI THINKING…"
        else -> "P2 TURN • Tap a right bowl"
    }
    val pillAccent = when {
        finished || hintPit >= 0 || eventText.isNotEmpty() -> VaultPalette.Gold
        p1Turn -> VaultPalette.Emerald
        else -> VaultPalette.Coral
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("vs ${profile.tier.label} AI", "2P Pass & Play"), if (vsBot) 0 else 1) { idx ->
            if (!sowing) {
                store.playTap()
                vsBot = idx == 0
                round++
            }
        }
        VaultStatBar(listOf("$p1Name Store" to "${pits[6]}", "Level" to "Lv.$activeLevel", "$p2Name Store" to "${pits[13]}"))
        B5TierProgress(
            "${profile.tier.label} • ${if (vsBot) listOf("Casual", "Club", "Grandmaster")[botTier] + " AI" else "Pass & Play"} • 25 wins",
            "${pits[6]}/25 to clinch",
            pits[6] / 25f
        )
        B5TurnPill(pillText, pillAccent)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val boardW = minOf(maxWidth, 360.dp)
            val boardH = minOf(maxHeight, boardW * 1.5f)
            Surface(
                modifier = Modifier.width(boardW).height(boardH),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF4A210D),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.80f)),
                shadowElevation = 16.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.horizontalGradient(listOf(Color(0xFF6B3216), Color(0xFF4A210D), Color(0xFF331507), Color(0xFF4A210D), Color(0xFF6B3216))))
                        for (g in 0 until 22) {
                            val gx = (g + 0.5f) * (size.width / 22f)
                            drawLine(Color(0x1E1E0A03), Offset(gx, 0f), Offset(gx + 6f, size.height), 1.5f)
                        }
                        drawLine(Color(0x66160802), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 2.5f)
                        drawRoundRect(VaultPalette.Gold, Offset(4f, size.height * 0.5f - 8f), Size(8f, 16f), CornerRadius(3f, 3f))
                        drawRoundRect(VaultPalette.Gold, Offset(size.width - 12f, size.height * 0.5f - 8f), Size(8f, 16f), CornerRadius(3f, 3f))
                    }
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Opponent storehouse (13) across the top
                        B5AgateBowl(
                            pits[13], 13, true, false, activeSowPit == 13, false, VaultPalette.Coral,
                            Modifier.fillMaxWidth().height(54.dp)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$p1Name ▼", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, maxLines = 1, softWrap = false)
                            Text("▲ $p2Name", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Color(0xFFFCA5A5), maxLines = 1, softWrap = false)
                        }
                        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (k in 0..5) {
                                val myPit = k
                                val oppPit = 12 - k
                                Row(
                                    Modifier.fillMaxWidth().weight(1f),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        B5AgateBowl(
                                            count = pits[myPit],
                                            pitIndex = myPit,
                                            isStore = false,
                                            clickable = p1Turn && !sowing && !finished && pits[myPit] > 0,
                                            active = activeSowPit == myPit,
                                            hinted = hintPit == myPit,
                                            accentText = VaultPalette.Gold,
                                            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                                            onClick = { sow(myPit, true) }
                                        )
                                    }
                                    Box(Modifier.width(2.dp).fillMaxHeight().background(Color(0x55160802)))
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        B5AgateBowl(
                                            count = pits[oppPit],
                                            pitIndex = oppPit,
                                            isStore = false,
                                            clickable = !vsBot && !p1Turn && !sowing && !finished && pits[oppPit] > 0,
                                            active = activeSowPit == oppPit,
                                            hinted = hintPit == oppPit,
                                            accentText = Color(0xFFF8FAFC),
                                            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                                            onClick = { sow(oppPit, false) }
                                        )
                                    }
                                }
                            }
                        }
                        // Player storehouse (6) across the bottom — nearest the thumb
                        B5AgateBowl(
                            pits[6], 6, true, false, activeSowPit == 6, false, VaultPalette.Gold,
                            Modifier.fillMaxWidth().height(54.dp)
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = "Hint ($hintsLeft)",
                icon = Icons.Rounded.Lightbulb,
                modifier = Modifier.weight(1f),
                enabled = hintsLeft > 0 && !finished && !sowing && (p1Turn || !vsBot)
            ) {
                hintPit = kalahBestMove(pits.toIntArray(), forAi = !p1Turn, depth = 6)
                if (hintPit >= 0) { hintsLeft--; store.playTap() }
            }
            B5PrimaryButton("New Match", Icons.Rounded.Refresh, Modifier.weight(1f), enabled = !sowing) {
                store.playTap()
                store.clearOutcome()
                round++
            }
        }
    }
}

// =====================================================================================
// #25 MINI 6×6 SUDOKU — unique-solution generator, 3 lives, notes, unit-complete flashes
// =====================================================================================

private fun mini6CanPlace(g: IntArray, r: Int, c: Int, v: Int): Boolean {
    for (i in 0..5) {
        if (g[r * 6 + i] == v || g[i * 6 + c] == v) return false
    }
    val br = (r / 2) * 2
    val bc = (c / 3) * 3
    for (dr in 0..1) for (dc in 0..2) if (g[(br + dr) * 6 + bc + dc] == v) return false
    return true
}

private fun mini6CountSolutions(g: IntArray, limit: Int = 2): Int {
    val idx = g.indexOfFirst { it == 0 }
    if (idx < 0) return 1
    val r = idx / 6
    val c = idx % 6
    var count = 0
    for (v in 1..6) {
        if (mini6CanPlace(g, r, c, v)) {
            g[idx] = v
            count += mini6CountSolutions(g, limit)
            g[idx] = 0
            if (count >= limit) return count
        }
    }
    return count
}

private val MINI6_BASE = arrayOf(
    intArrayOf(1, 2, 3, 4, 5, 6),
    intArrayOf(4, 5, 6, 1, 2, 3),
    intArrayOf(2, 3, 1, 6, 4, 5),
    intArrayOf(5, 6, 4, 3, 1, 2),
    intArrayOf(3, 1, 2, 5, 6, 4),
    intArrayOf(6, 4, 5, 2, 3, 1)
)

/** Returns (solution, puzzle) — puzzle has a single unique solution. */
private fun mini6Puzzle(seed: Int, targetGivens: Int): Pair<List<Int>, List<Int>> {
    val rnd = Random(seed)
    val perm = (1..6).shuffled(rnd)
    val rowOrder = (0..2).shuffled(rnd).flatMap { b -> (0..1).shuffled(rnd).map { b * 2 + it } }
    val colOrder = (0..1).shuffled(rnd).flatMap { s -> (0..2).shuffled(rnd).map { s * 3 + it } }
    val sol = IntArray(36) { i -> perm[MINI6_BASE[rowOrder[i / 6]][colOrder[i % 6]] - 1] }
    val puzzle = sol.copyOf()
    var givens = 36
    for (cell in (0 until 36).shuffled(rnd)) {
        if (givens <= targetGivens) break
        val keep = puzzle[cell]
        puzzle[cell] = 0
        if (mini6CountSolutions(puzzle.copyOf()) != 1) puzzle[cell] = keep else givens--
    }
    return sol.toList() to puzzle.toList()
}

private fun mini6Peers(a: Int, b: Int): Boolean {
    val ar = a / 6; val ac = a % 6; val br = b / 6; val bc = b % 6
    return ar == br || ac == bc || (ar / 2 == br / 2 && ac / 3 == bc / 3)
}

@Composable
fun MiniSudoku6x6Game(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 8) }
    val targetGivens = remember(activeLevel) {
        when {
            activeLevel <= 1 -> 22
            activeLevel == 2 -> 20
            activeLevel == 3 -> 18
            activeLevel == 4 -> 17
            activeLevel == 5 -> 16
            activeLevel <= 7 -> 15
            else -> 14
        }
    }
    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val key = "${state.gameSessionKey}-$activeLevel-$round"
    val puzzle = remember(key) {
        mini6Puzzle(
            activeLevel * 7919 + round * 131 + (if (state.dailyModeActive) currentEpochDay().toInt() else 0),
            targetGivens
        )
    }
    val sol = puzzle.first
    val givenMask = remember(key) { puzzle.second.map { it != 0 } }
    val givenCount = givenMask.count { it }
    var grid by remember(key) { mutableStateOf(puzzle.second) }
    var notes by remember(key) { mutableStateOf(List(36) { emptySet<Int>() }) }
    var undoStack by remember(key) { mutableStateOf<List<Pair<List<Int>, List<Set<Int>>>>>(emptyList()) }
    var noteMode by remember(key) { mutableStateOf(false) }
    var sel by remember(key) { mutableStateOf(-1) }
    var mistakes by remember(key) { mutableStateOf(0) }
    var hintsLeft by remember(key) { mutableStateOf(if (activeLevel <= 3) 3 else 2) }
    var solved by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var flash by remember(key) { mutableStateOf<Set<Int>>(emptySet()) }
    var flashTick by remember { mutableStateOf(0) }
    val flashAnim = remember { Animatable(0f) }

    LaunchedEffect(flashTick) {
        if (flashTick > 0) {
            flashAnim.snapTo(1f)
            flashAnim.animateTo(0f, tween(800))
        }
    }

    val empties = 36 - givenCount
    val correctFilled = (0 until 36).count { !givenMask[it] && grid[it] == sol[it] }
    val progress = correctFilled.toFloat() / empties.coerceAtLeast(1)

    fun checkUnitsAndWin(ng: List<Int>, cell: Int, comboBase: Int) {
        val r = cell / 6; val c = cell % 6
        val row = (0..5).map { r * 6 + it }
        val col = (0..5).map { it * 6 + c }
        val br = (r / 2) * 2; val bc = (c / 3) * 3
        val box = (0..1).flatMap { dr -> (0..2).map { dc -> (br + dr) * 6 + bc + dc } }
        val done = listOf(row, col, box).filter { u -> u.all { ng[it] == sol[it] } }
        if (done.isNotEmpty()) {
            flash = done.flatten().toSet()
            flashTick++
            store.playGood(comboBase + done.size)
        } else {
            flash = setOf(cell)
            flashTick++
            store.playGood(comboBase)
        }
        if (ng == sol) {
            solved = true
            store.recordVaultWin(
                state.activeVaultGame,
                (220 + activeLevel * 40 - mistakes * 25).coerceAtLeast(120),
                "Mini Sudoku Lv.$activeLevel Solved!"
            )
        }
    }

    fun place(n: Int) {
        if (sel < 0 || givenMask[sel] || solved || failed) return
        if (noteMode) {
            if (grid[sel] != 0) return
            val cur = notes[sel]
            notes = notes.mapIndexed { i, s -> if (i == sel) (if (n in cur) cur - n else cur + n) else s }
            store.playTap()
            return
        }
        if (grid[sel] == n) return
        undoStack = (undoStack + (grid to notes)).takeLast(30)
        val ng = grid.toMutableList()
        ng[sel] = n
        grid = ng
        if (n == sol[sel]) {
            val target = sel
            notes = notes.mapIndexed { i, s -> if (i == target) emptySet() else if (mini6Peers(i, target)) s - n else s }
            checkUnitsAndWin(ng, target, 1)
        } else {
            notes = notes.mapIndexed { i, s -> if (i == sel) emptySet() else s }
            mistakes++
            store.playError()
            if (mistakes >= 3) {
                failed = true
                store.recordVaultLoss(state.activeVaultGame, "Out of Lives!", "3 mistakes on Lv.$activeLevel — use Notes & Hints next time.")
            }
        }
    }

    fun hint() {
        if (hintsLeft <= 0 || solved || failed) return
        val target = sel.takeIf { it >= 0 && !givenMask[it] && grid[it] != sol[it] }
            ?: run {
                val base = IntArray(36) { i -> if (grid[i] == sol[i]) grid[i] else 0 }
                (0 until 36).filter { !givenMask[it] && grid[it] != sol[it] }.minByOrNull { cell ->
                    (1..6).count { v -> mini6CanPlace(base, cell / 6, cell % 6, v) }
                }
            }
            ?: return
        undoStack = (undoStack + (grid to notes)).takeLast(30)
        val ng = grid.toMutableList()
        ng[target] = sol[target]
        grid = ng
        val v = sol[target]
        notes = notes.mapIndexed { i, s -> if (i == target) emptySet() else if (mini6Peers(i, target)) s - v else s }
        sel = target
        hintsLeft--
        checkUnitsAndWin(ng, target, 1)
    }

    val selectedVal = if (sel >= 0) grid[sel] else 0

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$activeLevel", "Mistakes" to "$mistakes/3", "Hints" to "$hintsLeft"))
        B5TierProgress(
            "${profile.tier.label} • 6×6 • $givenCount Givens • Unique Solution",
            "${(progress * 100).toInt()}% Filled",
            progress
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 384.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF334155),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.74f)),
                shadowElevation = 16.dp
            ) {
                Column(Modifier.fillMaxSize().padding(5.dp)) {
                    for (r in 0..5) {
                        if (r > 0) Spacer(Modifier.height(if (r % 2 == 0) 4.dp else 1.5.dp))
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            for (c in 0..5) {
                                if (c > 0) Spacer(Modifier.width(if (c == 3) 4.dp else 1.5.dp))
                                val i = r * 6 + c
                                val v = grid[i]
                                val isGiven = givenMask[i]
                                val isSel = sel == i
                                val wrong = v != 0 && v != sol[i]
                                val peer = sel >= 0 && mini6Peers(i, sel)
                                val sameNum = selectedVal != 0 && v == selectedVal
                                val bg = when {
                                    isSel -> Color(0xFFFCD34D)
                                    wrong -> Color(0xFFFEE2E2)
                                    sameNum -> Color(0xFFFDE9B5)
                                    peer -> Color(0xFFE6EDF8)
                                    isGiven -> Color(0xFFF1EBDD)
                                    else -> Color(0xFFFFFDF8)
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(bg)
                                        .clickable(enabled = !solved && !failed) { sel = i; store.playTap() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (i in flash && flashAnim.value > 0f) {
                                        Box(Modifier.matchParentSize().background(VaultPalette.Gold.copy(alpha = 0.55f * flashAnim.value)))
                                    }
                                    if (v > 0) {
                                        Text(
                                            "$v",
                                            fontSize = 24.sp,
                                            fontWeight = if (isGiven) FontWeight.Black else FontWeight.Bold,
                                            color = when {
                                                wrong -> Color(0xFFDC2626)
                                                isGiven -> Color(0xFF0F172A)
                                                else -> Color(0xFF1D4ED8)
                                            },
                                            maxLines = 1, softWrap = false
                                        )
                                    } else if (notes[i].isNotEmpty()) {
                                        Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                                            for (nr in 0..1) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                    for (nc in 0..2) {
                                                        val d = nr * 3 + nc + 1
                                                        Text(
                                                            if (d in notes[i]) "$d" else " ",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1, softWrap = false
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

        // 3D number keys with live remaining counts
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..6) {
                val rem = (6 - grid.indices.count { grid[it] == n && grid[it] == sol[it] }).coerceAtLeast(0)
                val enabled = (rem > 0 || noteMode) && !solved && !failed
                Surface(
                    onClick = { place(n) },
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = if (enabled) 0.55f else 0.15f)),
                    shadowElevation = if (enabled) 6.dp else 0.dp,
                    modifier = Modifier.weight(1f).height(54.dp)
                ) {
                    Column(
                        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF243044), Color(0xFF0F172A)))),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("$n", fontSize = 21.sp, fontWeight = FontWeight.Black, color = if (enabled) (if (noteMode) Color(0xFF93C5FD) else VaultPalette.Gold) else Color(0xFF475569), maxLines = 1, softWrap = false)
                        Text("$rem left", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(1f), enabled = undoStack.isNotEmpty() && !solved && !failed) {
                val (g, nts) = undoStack.last()
                grid = g; notes = nts
                undoStack = undoStack.dropLast(1)
                store.playTap()
            }
            B5ToolButton(if (noteMode) "Notes ON" else "Notes", Icons.Rounded.Edit, Modifier.weight(1f), active = noteMode) {
                noteMode = !noteMode
                store.playTap()
            }
            B5ToolButton("Erase", Icons.Rounded.Clear, Modifier.weight(1f), enabled = !solved && !failed) {
                if (sel >= 0 && !givenMask[sel]) {
                    undoStack = (undoStack + (grid to notes)).takeLast(30)
                    val ng = grid.toMutableList(); ng[sel] = 0; grid = ng
                    notes = notes.mapIndexed { i, s -> if (i == sel) emptySet() else s }
                    store.playTap()
                }
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1.15f), enabled = hintsLeft > 0 && !solved && !failed) {
                hint()
            }
        }
    }
}

// =====================================================================================
// #26 YATZY 5-DICE — full 13-category scorecard, upper bonus, real AI turns, hints & 2P
// =====================================================================================

private enum class YzCat(val label: String, val upper: Boolean, val scratchCost: Int) {
    ONES("Ones", true, 2), TWOS("Twos", true, 5), THREES("Threes", true, 8),
    FOURS("Fours", true, 11), FIVES("Fives", true, 14), SIXES("Sixes", true, 17),
    THREE_KIND("3 of a Kind", false, 15), FOUR_KIND("4 of a Kind", false, 10), FULL_HOUSE("Full House", false, 12),
    SMALL_STRAIGHT("Sm Straight", false, 18), LARGE_STRAIGHT("Lg Straight", false, 12), YATZY("YATZY", false, 6),
    CHANCE("Chance", false, 22)
}

private fun yzScore(cat: YzCat, d: List<Int>): Int {
    val counts = IntArray(7)
    d.forEach { counts[it]++ }
    val sum = d.sum()
    val set = d.toSet()
    fun hasRun(len: Int) = (1..(7 - len)).any { s -> (s until s + len).all { it in set } }
    return when (cat) {
        YzCat.ONES, YzCat.TWOS, YzCat.THREES, YzCat.FOURS, YzCat.FIVES, YzCat.SIXES -> {
            val face = cat.ordinal + 1
            counts[face] * face
        }
        YzCat.THREE_KIND -> if (counts.any { it >= 3 }) sum else 0
        YzCat.FOUR_KIND -> if (counts.any { it >= 4 }) sum else 0
        YzCat.FULL_HOUSE -> if (counts.count { it == 3 } == 1 && counts.count { it == 2 } == 1) 25 else 0
        YzCat.SMALL_STRAIGHT -> if (hasRun(4)) 30 else 0
        YzCat.LARGE_STRAIGHT -> if (hasRun(5)) 40 else 0
        YzCat.YATZY -> if (counts.any { it == 5 }) 50 else 0
        YzCat.CHANCE -> sum
    }
}

private fun yzUpper(card: Map<YzCat, Int>): Int = card.filterKeys { it.upper }.values.sum()
private fun yzTotal(card: Map<YzCat, Int>): Int = card.values.sum() + if (yzUpper(card) >= 63) 35 else 0

private fun yzSuggestHolds(d: List<Int>, card: Map<YzCat, Int>): List<Boolean> {
    val counts = IntArray(7)
    d.forEach { counts[it]++ }
    val set = d.toSet()
    val maxCount = (1..6).maxOf { counts[it] }
    if ((YzCat.LARGE_STRAIGHT !in card || YzCat.SMALL_STRAIGHT !in card) && maxCount < 3) {
        val runs = listOf(listOf(1, 2, 3, 4, 5), listOf(2, 3, 4, 5, 6), listOf(1, 2, 3, 4), listOf(2, 3, 4, 5), listOf(3, 4, 5, 6))
        val bestRun = runs.maxByOrNull { r -> r.count { it in set } * 10 + r.size } ?: runs.first()
        if (bestRun.count { it in set } >= 3) {
            val used = mutableSetOf<Int>()
            return d.map { v -> v in bestRun && used.add(v) }
        }
    }
    if (YzCat.FULL_HOUSE !in card && counts.count { it == 2 } == 2) return d.map { counts[it] == 2 }
    if (YzCat.FULL_HOUSE !in card && counts.count { it == 3 } == 1 && counts.count { it == 2 } == 1) return d.map { true }
    val target = (1..6).maxByOrNull { v -> counts[v] * 10 + v + (if (YzCat.entries[v - 1] !in card) 3 else 0) } ?: 6
    return d.map { it == target }
}

private fun yzBestCategory(d: List<Int>, card: Map<YzCat, Int>): YzCat {
    val open = YzCat.entries.filter { it !in card }
    return open.maxByOrNull { cat ->
        val s = yzScore(cat, d)
        if (s == 0) {
            -cat.scratchCost.toFloat()
        } else {
            var value = s.toFloat()
            if (cat.upper) {
                val face = cat.ordinal + 1
                val n = d.count { it == face }
                value += if (n >= 3) 10f else -((3 - n) * face) * 0.7f
            }
            if (cat == YzCat.CHANCE) value -= 9f
            if (cat == YzCat.THREE_KIND || cat == YzCat.FOUR_KIND) value -= 3f
            value
        }
    } ?: YzCat.CHANCE
}

@Composable
private fun YzScoreRow(
    label: String,
    v0: String, c0: Color,
    v1: String, c1: Color,
    selectable: Boolean,
    hinted: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = selectable,
        shape = RoundedCornerShape(8.dp),
        color = when {
            hinted -> Color(0xFFFFF1BF)
            selectable -> Color(0xFFFFFDF8)
            else -> Color(0xFFF5EFE2)
        },
        border = BorderStroke(
            if (hinted) 1.8.dp else 0.8.dp,
            when {
                hinted -> VaultPalette.Gold
                selectable -> Color(0xFFE0B65A)
                else -> Color(0xFFE2D8C3)
            }
        ),
        modifier = modifier
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text(v0, Modifier.width(30.dp), textAlign = TextAlign.End, fontSize = 12.sp, fontWeight = FontWeight.Black, color = c0, maxLines = 1, softWrap = false)
            Text(v1, Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, fontWeight = FontWeight.Black, color = c1, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun YatzyDiceGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 47) }
    val botTier = remember(activeLevel) { b5TierIndex(activeLevel) }

    var vsBot by remember { mutableStateOf(true) }
    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$round-$vsBot"
    var card0 by remember(matchKey) { mutableStateOf<Map<YzCat, Int>>(emptyMap()) }
    var card1 by remember(matchKey) { mutableStateOf<Map<YzCat, Int>>(emptyMap()) }
    var current by remember(matchKey) { mutableStateOf(0) }
    var dice by remember(matchKey) { mutableStateOf(listOf(1, 2, 3, 4, 5)) }
    var held by remember(matchKey) { mutableStateOf(List(5) { false }) }
    var rollSeqs by remember(matchKey) { mutableStateOf(List(5) { 0 }) }
    var rollsLeft by remember(matchKey) { mutableStateOf(3) }
    var hasRolled by remember(matchKey) { mutableStateOf(false) }
    var aiBusy by remember(matchKey) { mutableStateOf(false) }
    var hintCat by remember(matchKey) { mutableStateOf<YzCat?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(if (activeLevel <= 3) 5 else 3) }
    var finished by remember(matchKey) { mutableStateOf(false) }
    var eventText by remember(matchKey) { mutableStateOf("") }

    val p0Name = if (vsBot) "You" else "P1"
    val p1Name = if (vsBot) "AI" else "P2"
    val humanTurn = !finished && !aiBusy && (current == 0 || !vsBot)
    val t0 = yzTotal(card0)
    val t1 = yzTotal(card1)

    fun rollDice() {
        if (rollsLeft <= 0 || finished) return
        val keep = hasRolled
        dice = dice.mapIndexed { i, v -> if (keep && held[i]) v else Random.nextInt(1, 7) }
        rollSeqs = rollSeqs.mapIndexed { i, s -> if (keep && held[i]) s else s + 1 }
        if (!keep) held = List(5) { false }
        rollsLeft--
        hasRolled = true
        hintCat = null
        store.playDiceRattle()
    }

    fun finishMatch() {
        finished = true
        val a = yzTotal(card0)
        val b = yzTotal(card1)
        if (vsBot) {
            when {
                a > b -> store.recordVaultWin(state.activeVaultGame, a + activeLevel * 25, "Yatzy Lv.$activeLevel Won $a–$b!")
                b > a -> store.recordVaultLoss(state.activeVaultGame, "AI Wins Yatzy $b–$a", "Chase the +35 upper bonus on Lv.$activeLevel!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Yatzy Draw $a–$b!", "Identical scorecards — rematch?")
            }
        } else {
            when {
                a > b -> store.recordVaultWin(state.activeVaultGame, a, "Player 1 Wins Yatzy $a–$b!")
                b > a -> store.recordVaultWin(state.activeVaultGame, b, "Player 2 Wins Yatzy $b–$a!")
                else -> store.recordVaultDraw(state.activeVaultGame, "Yatzy Draw $a–$b!", "Identical scorecards — rematch?")
            }
        }
    }

    fun scoreCategory(cat: YzCat) {
        if (!hasRolled || finished) return
        val card = if (current == 0) card0 else card1
        if (cat in card) return
        val pts = yzScore(cat, dice)
        val nc = card + (cat to pts)
        if (current == 0) card0 = nc else card1 = nc
        when {
            cat == YzCat.YATZY && pts == 50 -> { store.playGood(4); store.speakPraise("Yatzy!") }
            pts >= 25 -> store.playGood(2)
            pts > 0 -> store.playGood()
            else -> store.playClack()
        }
        eventText = "${if (current == 0) p0Name else p1Name} scored $pts in ${cat.label}"
        held = List(5) { false }
        hasRolled = false
        rollsLeft = 3
        hintCat = null
        if (card0.size == YzCat.entries.size && card1.size == YzCat.entries.size) {
            finishMatch()
        } else {
            current = 1 - current
        }
    }

    // AI rival turn — rolls the same tray, holds smartly, then scores
    LaunchedEffect(matchKey, current, finished) {
        if (vsBot && current == 1 && !finished) {
            aiBusy = true
            delay(900L)
            rollDice()
            delay(850L)
            val maxRolls = if (botTier == 0) 2 else 3
            for (k in 2..maxRolls) {
                val holds = yzSuggestHolds(dice, card1)
                if (holds.all { it }) break
                held = holds
                delay(500L)
                rollDice()
                delay(850L)
            }
            var cat = yzBestCategory(dice, card1)
            if (botTier == 0 && Random.nextFloat() < 0.35f) {
                cat = YzCat.entries.filter { it !in card1 }.random()
            }
            delay(350L)
            aiBusy = false
            scoreCategory(cat)
        }
    }

    val pillText = when {
        finished -> when {
            t0 > t1 -> "$p0Name win $t0–$t1!"
            t1 > t0 -> "$p1Name wins $t1–$t0!"
            else -> "Draw $t0–$t1!"
        }
        aiBusy -> "AI ROLLING… ${if (eventText.isNotEmpty()) "• $eventText" else ""}".trim()
        hintCat != null -> "HINT • Hold glowing dice or score ${hintCat?.label}"
        !hasRolled && eventText.isNotEmpty() -> "$eventText • ${if (current == 0) p0Name else p1Name}: ROLL!"
        !hasRolled -> "${if (current == 0) p0Name.uppercase() else p1Name.uppercase()} • Tap ROLL to throw 5 dice"
        rollsLeft > 0 -> "Tap dice to HOLD • Roll again or pick a score"
        else -> "No rolls left • Pick a category to score"
    }
    val pillAccent = when {
        finished || hintCat != null -> VaultPalette.Gold
        current == 0 -> VaultPalette.Emerald
        else -> VaultPalette.Coral
    }

    fun cellValue(card: Map<YzCat, Int>, idx: Int, cat: YzCat): Pair<String, Color> {
        val locked = card[cat]
        return when {
            locked != null -> "$locked" to (if (idx == 0) Color(0xFF15803D) else Color(0xFF9F1239))
            idx == current && hasRolled && humanTurn -> {
                val s = yzScore(cat, dice)
                "+$s" to (if (s > 0) Color(0xFFB45309) else Color(0xFF94A3B8))
            }
            else -> "–" to Color(0xFFB8AE9A)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("vs ${profile.tier.label} AI", "2P Pass & Play"), if (vsBot) 0 else 1) { idx ->
            if (!aiBusy) {
                store.playTap()
                vsBot = idx == 0
                round++
            }
        }
        VaultStatBar(listOf(p0Name to "$t0", "Round" to "${(minOf(card0.size, card1.size) + 1).coerceAtMost(13)}/13", p1Name to "$t1"))
        val up0 = yzUpper(card0)
        B5TierProgress(
            "${profile.tier.label} • Upper $up0/63 → +35 Bonus",
            "${card0.size}/13 Scored",
            card0.size / 13f
        )

        // Parchment scorecard — upper & lower halves side by side
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFF7F1E4),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.70f)),
            shadowElevation = 10.dp
        ) {
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val halves = listOf(YzCat.entries.filter { it.upper }, YzCat.entries.filter { !it.upper })
                halves.forEachIndexed { hIdx, cats ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (hIdx == 0) "UPPER" else "LOWER", Modifier.weight(1f), fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF92400E), maxLines = 1, softWrap = false)
                            Text(p0Name, Modifier.width(30.dp), textAlign = TextAlign.End, fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF15803D), maxLines = 1, softWrap = false)
                            Text(p1Name, Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF9F1239), maxLines = 1, softWrap = false)
                        }
                        cats.forEach { cat ->
                            val (a, ac) = cellValue(card0, 0, cat)
                            val (b, bc) = cellValue(card1, 1, cat)
                            val activeCard = if (current == 0) card0 else card1
                            YzScoreRow(
                                label = cat.label,
                                v0 = a, c0 = ac, v1 = b, c1 = bc,
                                selectable = humanTurn && hasRolled && cat !in activeCard,
                                hinted = hintCat == cat,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                onClick = { scoreCategory(cat) }
                            )
                        }
                        if (hIdx == 0) {
                            val u0 = yzUpper(card0)
                            val u1 = yzUpper(card1)
                            YzScoreRow(
                                label = "Bonus 63+",
                                v0 = if (u0 >= 63) "35" else "0", c0 = if (u0 >= 63) Color(0xFF15803D) else Color(0xFFB8AE9A),
                                v1 = if (u1 >= 63) "35" else "0", c1 = if (u1 >= 63) Color(0xFF9F1239) else Color(0xFFB8AE9A),
                                selectable = false,
                                hinted = false,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }

        B5TurnPill(pillText, pillAccent)

        // Burgundy velvet dice tray in the bottom-center thumb zone
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF4A1221),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
            shadowElevation = 12.dp
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.radialGradient(listOf(Color(0xFF6B1830), Color(0xFF3E0E1B), Color(0xFF240710))))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    dice.forEachIndexed { idx, v ->
                        val isHeld = held[idx] && hasRolled
                        val suggested = hintCat != null && held[idx]
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isHeld) VaultPalette.Gold.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        if (isHeld || suggested) 1.6.dp else 0.dp,
                                        if (suggested) Color(0xFF7DD3FC) else if (isHeld) VaultPalette.Gold else Color.Transparent,
                                        RoundedCornerShape(14.dp)
                                    )
                            ) {
                                PhysicsLockedPremiumDie3D(
                                    targetValue = v,
                                    rollTriggerId = rollSeqs[idx],
                                    onRollRequest = {
                                        store.playTap()
                                        held = held.mapIndexed { i, h -> if (i == idx) !h else h }
                                    },
                                    onImpactSound = { if (idx == 0) store.playWoodPieceThud() },
                                    enabled = humanTurn && hasRolled && rollsLeft > 0,
                                    dieSize = 42.dp
                                )
                            }
                            Text(
                                if (isHeld) "HELD" else "HOLD",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isHeld) VaultPalette.Gold else Color(0xFFE2E8F0).copy(alpha = if (hasRolled) 0.8f else 0.35f),
                                maxLines = 1, softWrap = false
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    B5ToolButton(
                        "Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(0.9f),
                        enabled = humanTurn && hasRolled && hintsLeft > 0
                    ) {
                        val card = if (current == 0) card0 else card1
                        if (rollsLeft > 0) held = yzSuggestHolds(dice, card)
                        hintCat = yzBestCategory(dice, card)
                        hintsLeft--
                        store.playTap()
                    }
                    B5PrimaryButton(
                        label = when {
                            aiBusy -> "AI Rolling…"
                            !hasRolled -> "ROLL DICE"
                            rollsLeft > 0 -> "ROLL • $rollsLeft left"
                            else -> "Pick a Score"
                        },
                        icon = Icons.Rounded.Casino,
                        modifier = Modifier.weight(1.4f),
                        enabled = humanTurn && rollsLeft > 0
                    ) { rollDice() }
                }
            }
        }
    }
}

// =====================================================================================
// #27 CLASSIC SNAKE — apple-target levels, speed ladder, stone mazes, golden apples, D-pad
// =====================================================================================

private fun snakeWallsFor(level: Int): Set<Pair<Int, Int>> {
    if (level < 5) return emptySet()
    val out = mutableSetOf<Pair<Int, Int>>()
    val corners = listOf(2 to 2, 2 to 12, 12 to 2, 12 to 12)
    for ((r, c) in corners) {
        val dr = if (r < 7) 1 else -1
        val dc = if (c < 7) 1 else -1
        out += r to c
        out += r to (c + dc)
        out += r to (c + 2 * dc)
        out += (r + dr) to c
        out += (r + 2 * dr) to c
    }
    if (level >= 7) {
        for (c in 5..9) { out += 4 to c; out += 10 to c }
    }
    return out
}

@Composable
private fun B5PadKey(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1E293B),
        border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = Modifier.size(50.dp)
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF111827)))), contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = VaultPalette.Gold, modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
fun ClassicSnakeGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 49) }
    val dim = 15
    val target = remember(activeLevel) { (6 + activeLevel * 2).coerceAtMost(30) }
    val tickMs = remember(activeLevel) { (200 - activeLevel * 9).coerceAtLeast(92).toLong() }
    val wrapEdges = activeLevel <= 2
    val walls = remember(activeLevel) { snakeWallsFor(activeLevel) }
    val startSnake = listOf(7 to 5, 7 to 4, 7 to 3)

    var round by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    val key = "${state.gameSessionKey}-$activeLevel-$round"
    val rng = remember(key) { Random(activeLevel * 97 + round * 13 + 5) }
    var snake by remember(key) { mutableStateOf(startSnake) }
    var dir by remember(key) { mutableStateOf(0 to 1) }
    var queued by remember(key) { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var food by remember(key) { mutableStateOf(7 to 10) }
    var golden by remember(key) { mutableStateOf<Pair<Int, Int>?>(null) }
    var goldenTtl by remember(key) { mutableStateOf(0) }
    var eaten by remember(key) { mutableStateOf(0) }
    var score by remember(key) { mutableStateOf(0) }
    var running by remember(key) { mutableStateOf(false) }
    var gameOver by remember(key) { mutableStateOf(false) }
    var won by remember(key) { mutableStateOf(false) }
    val best = maxOf(score, store.statsFor(state.activeVaultGame).bestScore)

    val pulse by rememberInfiniteTransition(label = "snakeApple").animateFloat(
        initialValue = 0.90f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "snakeApplePulse"
    )

    fun openCell(body: List<Pair<Int, Int>>, avoid: Pair<Int, Int>?): Pair<Int, Int>? {
        val open = (0 until dim).flatMap { r -> (0 until dim).map { c -> r to c } }
            .filter { it !in body && it !in walls && it != avoid }
        return if (open.isEmpty()) null else open[rng.nextInt(open.size)]
    }

    fun steer(t: Pair<Int, Int>) {
        if (gameOver || won) return
        val last = queued.lastOrNull() ?: dir
        if (t == last || (t.first + last.first == 0 && t.second + last.second == 0)) {
            if (!running) running = true
            return
        }
        queued = (queued + t).takeLast(2)
        if (!running) running = true
        store.playTap()
    }

    LaunchedEffect(key, running) {
        while (running && !gameOver && !won) {
            delay(tickMs)
            if (queued.isNotEmpty()) {
                dir = queued.first()
                queued = queued.drop(1)
            }
            val head = snake.first()
            var nr = head.first + dir.first
            var nc = head.second + dir.second
            if (wrapEdges) {
                nr = (nr + dim) % dim
                nc = (nc + dim) % dim
            }
            val next = nr to nc
            val ateApple = next == food
            val ateGolden = golden != null && next == golden
            val body = if (ateApple || ateGolden) snake else snake.dropLast(1)
            val hitWall = nr !in 0 until dim || nc !in 0 until dim || next in walls
            if (hitWall || next in body) {
                gameOver = true
                running = false
                store.playError()
                store.updateBestScore(GameId.CLASSIC_SNAKE, score)
                store.recordVaultLoss(state.activeVaultGame, "Snake Crashed!", "Ate $eaten/$target apples on Lv.$activeLevel — swipe early to turn!")
                break
            }
            val ns = listOf(next) + body
            snake = ns
            if (goldenTtl > 0) {
                goldenTtl--
                if (goldenTtl == 0) golden = null
            }
            if (ateApple || ateGolden) {
                eaten++
                score += if (ateGolden) 50 else 10 * (1 + activeLevel / 3)
                store.playBubblePop(eaten)
                if (ateGolden) { golden = null; goldenTtl = 0; store.playGood(3) }
                if (eaten >= target) {
                    won = true
                    running = false
                    store.updateBestScore(GameId.CLASSIC_SNAKE, score)
                    store.recordVaultWin(state.activeVaultGame, score + activeLevel * 50, "Snake Lv.$activeLevel — $target Apples Eaten!")
                    break
                }
                if (ateApple) {
                    food = openCell(ns, golden) ?: food
                    if (eaten % 5 == 0 && golden == null) {
                        golden = openCell(ns, food)
                        goldenTtl = 34
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Level" to "Lv.$activeLevel", "Best" to "$best"))
        B5TierProgress(
            "${profile.tier.label} • ${if (wrapEdges) "Wrap Walls" else if (walls.isEmpty()) "Solid Walls" else "Stone Maze"} • ${(1000 / tickMs)} moves/s",
            "$eaten/$target Apples",
            eaten.toFloat() / target
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 384.dp)
            Surface(
                modifier = Modifier
                    .size(side)
                    .pointerInput(key) {
                        var acc = Offset.Zero
                        var steered = false
                        detectDragGestures(
                            onDragStart = { acc = Offset.Zero; steered = false },
                            onDrag = { change, amount ->
                                change.consume()
                                if (steered) return@detectDragGestures
                                acc += amount
                                if (abs(acc.x) > 18f || abs(acc.y) > 18f) {
                                    steered = true
                                    if (abs(acc.x) >= abs(acc.y)) steer(if (acc.x > 0f) 0 to 1 else 0 to -1)
                                    else steer(if (acc.y > 0f) 1 to 0 else -1 to 0)
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0D2818),
                border = BorderStroke(2.4.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 16.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                        val cell = size.width / dim
                        for (r in 0 until dim) for (c in 0 until dim) {
                            drawRect(
                                if ((r + c) % 2 == 0) Color(0xFF16432B) else Color(0xFF113723),
                                Offset(c * cell, r * cell), Size(cell + 0.5f, cell + 0.5f)
                            )
                        }
                        if (wrapEdges) {
                            drawRect(
                                Color(0xFF22D3EE).copy(alpha = 0.45f),
                                style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                            )
                        }
                        // Stone maze blocks
                        walls.forEach { (r, c) ->
                            val tl = Offset(c * cell + 1f, r * cell + 1f)
                            val s = Size(cell - 2f, cell - 2f)
                            drawRoundRect(Color.Black.copy(alpha = 0.35f), tl + Offset(2f, 3f), s, CornerRadius(cell * 0.18f))
                            drawRoundRect(
                                Brush.verticalGradient(listOf(Color(0xFFA8B3C4), Color(0xFF475569)), startY = tl.y, endY = tl.y + s.height),
                                tl, s, CornerRadius(cell * 0.18f)
                            )
                            drawRoundRect(Color.White.copy(alpha = 0.25f), tl + Offset(cell * 0.12f, cell * 0.10f), Size(s.width * 0.7f, cell * 0.16f), CornerRadius(cell * 0.08f))
                        }
                        // Juicy apple with shadow & pulse
                        val fc = Offset((food.second + 0.5f) * cell, (food.first + 0.5f) * cell)
                        val ar = cell * 0.40f * pulse
                        drawCircle(Color.Black.copy(alpha = 0.30f), ar, fc + Offset(cell * 0.06f, cell * 0.12f))
                        drawCircle(Color(0xFFEF4444).copy(alpha = 0.25f), cell * 0.62f * pulse, fc)
                        drawCircle(
                            Brush.radialGradient(listOf(Color(0xFFFF9B9B), Color(0xFFDC2626), Color(0xFF7F1D1D)), center = fc - Offset(ar * 0.35f, ar * 0.35f), radius = ar * 1.5f),
                            ar, fc
                        )
                        drawLine(Color(0xFF92400E), Offset(fc.x, fc.y - ar * 0.85f), Offset(fc.x + cell * 0.05f, fc.y - ar * 1.25f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                        drawOval(Color(0xFF4ADE80), topLeft = Offset(fc.x + cell * 0.03f, fc.y - ar * 1.3f), size = Size(cell * 0.22f, cell * 0.12f))
                        // Golden bonus apple
                        golden?.let { g ->
                            val gc = Offset((g.second + 0.5f) * cell, (g.first + 0.5f) * cell)
                            val gr = cell * 0.40f * pulse
                            drawCircle(VaultPalette.Gold.copy(alpha = 0.35f), cell * 0.75f * pulse, gc)
                            drawCircle(
                                Brush.radialGradient(listOf(Color(0xFFFFFBEB), VaultPalette.Gold, Color(0xFF92400E)), center = gc - Offset(gr * 0.35f, gr * 0.35f), radius = gr * 1.5f),
                                gr, gc
                            )
                            drawArc(
                                Color.White.copy(alpha = 0.85f), -90f, 360f * (goldenTtl / 34f), false,
                                topLeft = gc - Offset(cell * 0.55f, cell * 0.55f), size = Size(cell * 1.1f, cell * 1.1f),
                                style = Stroke(2f)
                            )
                        }
                        // 3D snake — shadow pass, then tapered gradient body
                        val pts = snake.map { (r, c) -> Offset((c + 0.5f) * cell, (r + 0.5f) * cell) }
                        fun adjacent(i: Int) = abs(snake[i].first - snake[i + 1].first) + abs(snake[i].second - snake[i + 1].second) == 1
                        val sh = Offset(cell * 0.08f, cell * 0.14f)
                        for (i in 0 until pts.size - 1) {
                            if (adjacent(i)) drawLine(Color.Black.copy(alpha = 0.28f), pts[i] + sh, pts[i + 1] + sh, strokeWidth = cell * 0.74f, cap = StrokeCap.Round)
                        }
                        val last = (pts.size - 1).coerceAtLeast(1)
                        for (i in pts.indices.reversed()) {
                            val t = i.toFloat() / last
                            val col = lerp(Color(0xFF4ADE80), Color(0xFF166534), t)
                            val rad = cell * 0.38f * (1f - 0.30f * t)
                            if (i < pts.size - 1 && adjacent(i)) {
                                drawLine(col, pts[i], pts[i + 1], strokeWidth = rad * 2f, cap = StrokeCap.Round)
                            }
                            drawCircle(col, rad, pts[i])
                            drawCircle(Color.White.copy(alpha = 0.18f), rad * 0.42f, pts[i] - Offset(rad * 0.3f, rad * 0.35f))
                        }
                        // Head, eyes & forked tongue
                        val hc = pts.first()
                        if (running) {
                            val tongue = Offset(hc.x + dir.second * cell * 0.62f, hc.y + dir.first * cell * 0.62f)
                            drawLine(Color(0xFFEF4444), hc, tongue, strokeWidth = 3f, cap = StrokeCap.Round)
                        }
                        drawCircle(
                            Brush.radialGradient(listOf(Color(0xFFBBF7D0), Color(0xFF22C55E), Color(0xFF15803D)), center = hc - Offset(cell * 0.12f, cell * 0.12f), radius = cell * 0.6f),
                            cell * 0.46f, hc
                        )
                        val perpX = -dir.first * cell * 0.18f
                        val perpY = dir.second * cell * 0.18f
                        val fwdX = dir.second * cell * 0.14f
                        val fwdY = dir.first * cell * 0.14f
                        val e1 = Offset(hc.x + fwdX + perpX, hc.y + fwdY + perpY)
                        val e2 = Offset(hc.x + fwdX - perpX, hc.y + fwdY - perpY)
                        drawCircle(Color.White, cell * 0.12f, e1)
                        drawCircle(Color.White, cell * 0.12f, e2)
                        drawCircle(Color(0xFF0F172A), cell * 0.06f, Offset(e1.x + fwdX * 0.25f, e1.y + fwdY * 0.25f))
                        drawCircle(Color(0xFF0F172A), cell * 0.06f, Offset(e2.x + fwdX * 0.25f, e2.y + fwdY * 0.25f))
                    }
                    if (!running && !gameOver && !won) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xD90B0E14),
                            border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.6f)),
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                        ) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (snake == startSnake && eaten == 0) "Eat $target apples to clear Lv.$activeLevel" else "Paused", fontSize = 13.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, maxLines = 1, softWrap = false)
                                Text("Swipe or tap an arrow to slither", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Cross D-pad with center Play/Pause — bottom-center thumb zone
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            B5PadKey(Icons.Rounded.KeyboardArrowUp, "Up") { steer(-1 to 0) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                B5PadKey(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left") { steer(0 to -1) }
                Surface(
                    onClick = {
                        store.playTap()
                        if (gameOver || won) { store.clearOutcome(); round++ } else running = !running
                    },
                    shape = CircleShape,
                    color = VaultPalette.Gold,
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            when {
                                gameOver || won -> Icons.Rounded.Refresh
                                running -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            "Play or pause",
                            tint = Color(0xFF0B0E14),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                B5PadKey(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right") { steer(0 to 1) }
            }
            B5PadKey(Icons.Rounded.KeyboardArrowDown, "Down") { steer(1 to 0) }
        }
    }
}
