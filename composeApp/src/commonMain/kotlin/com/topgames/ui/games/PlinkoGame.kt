package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun PlinkoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PlinkoBoard(game, state, store, endless) }
}

private const val PlinkoFirst = .30f
private const val PlinkoSeg = .17f
private const val PlinkoMost = 12

/** The board for [rows] rows: peg spacing, where each peg and slot sits, and the strip of recent results on top. */
private class PlinkoPlan(size: Size, d: Density, val rows: Int) {
    val dp: Float; val history: Rect; val cx: Float; val top: Float; val s: Float; val sy: Float; val pegR: Float; val ballR: Float; val slotTop: Float; val slotH: Float; val board: Rect
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height
            // Many rows make narrow slots: they grow taller and their numbers stand on end.
            val foot = if (rows >= 14) 1.8f else 1.25f
            history = Rect(w / 2 - minOf(w * .48f, 340 * dp), 4 * dp, w / 2 + minOf(w * .48f, 340 * dp), 4 * dp + 32 * dp)
            val areaTop = history.bottom + 10 * dp; val areaH = h - areaTop - 6 * dp
            s = minOf((w - 12 * dp) / (rows + 2.4f), areaH / ((rows - 1) * .9f + 1.4f + .55f + foot), 58 * dp)
            // On a tall screen the pegs spread downwards so the board fills the space.
            sy = ((areaH - s * (2.05f + foot)) / (rows - 1)).coerceIn(s * .9f, s * 1.3f)
            pegR = (s * .1f).coerceIn(2.2f * dp, 6 * dp); ballR = s * .23f
            val used = (rows - 1) * sy + s * 1.4f + s * .55f + s * foot
            top = areaTop + (areaH - used) / 2 + s * 1.4f; cx = w / 2
            slotTop = top + (rows - 1) * sy + s * .55f; slotH = s * (foot - .1f)
            board = Rect(cx - (rows + 2.2f) * s / 2, top - s * 1.3f, cx + (rows + 2.2f) * s / 2, slotTop + slotH + s * .12f)
        }
    }
    fun peg(r: Int, j: Int) = Offset(cx + (j - (r + 2) / 2f) * s, top + r * sy)
    fun slot(k: Int) = Rect(cx + (k - rows / 2f) * s - s / 2 + dp, slotTop, cx + (k - rows / 2f) * s + s / 2 - dp, slotTop + slotH)
    /** Where [b] is, [t] seconds after it was dropped. */
    fun ball(b: PlinkoBall, t: Float): Offset {
        val lift = pegR + ballR
        if (t < PlinkoFirst) { val u = t / PlinkoFirst; return Offset(cx, top - s * 1.25f + (s * 1.25f - lift) * u * u) }
        val k = ((t - PlinkoFirst) / PlinkoSeg).toInt(); val u = ((t - PlinkoFirst) / PlinkoSeg - k).coerceIn(0f, 1f)
        if (k >= rows) { val c = slot(b.slot); return Offset(c.center.x, c.top + slotH * .45f) }
        var right = 0; for (r in 0 until k) if (b.path shr r and 1 == 1) right++
        val x0 = cx + (right - k / 2f) * s; val y0 = top + k * sy - lift; val dir = if (b.path shr k and 1 == 1) 1f else -1f
        val x1 = x0 + dir * s / 2; val y1 = if (k + 1 < rows) top + (k + 1) * sy - lift else slotTop + slotH * .45f
        val hop = s * .22f
        // Off the peg it rises a little, then falls to the next: a short arc for every bounce.
        return Offset(x0 + (x1 - x0) * (1 - (1 - u) * (1 - u) * .6f - .4f * (1 - u)), y0 - 4 * hop * u * (1 - u) + (y1 - y0) * u * u)
    }
}

private class PlinkoFlight(val ball: PlinkoBall, val start: Float) { var next = 0 }

@Composable
private fun PlinkoBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PlinkoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.rows in 8..16 && it.risk in 0..2 }
    var now by remember(session) { mutableStateOf(saved ?: Plinko.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(200); val sparks = remember(session) { Sparks() }
    val flights = remember(session) { mutableStateListOf<PlinkoFlight>() }
    var time by remember(session) { mutableFloatStateOf(0f) }; var running by remember(session) { mutableStateOf(false) }; var lastEvent by remember(session) { mutableFloatStateOf(-9f) }
    val pegHit = remember(session) { HashMap<Int, Float>() }; val slotHit = remember(session) { FloatArray(17) { -9f } }
    var landed by remember(session) { mutableStateOf(0) }; var auto by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<PlinkoPlan?>(null) }; val goal = Plinko.goal(level); var lastSound by remember(session) { mutableFloatStateOf(-1f) }
    val first = remember(session) { now.drops }

    fun land(f: PlinkoFlight) {
        val b = f.ball; slotHit[b.slot] = time; lastEvent = time; landed++
        store.playClip("chance_cup.wav", (b.tenths / 10).coerceIn(0, 10) - 2, .45f)
        val p = plan
        if (b.pay > b.bet && p != null) {
            val c = p.slot(b.slot).center; val big = b.tenths >= 50
            sparks.burst(c, lerp(Color(0xFFFFD45E), Color(0xFFFF5A7A), (b.tenths / 200f).coerceAtMost(1f)), p.s * .8f, if (big) 14 else 5, .8f)
            sparks.say("+${grouped(b.pay)}", Offset(c.x, c.y - p.s), Color(0xFFFFF1A8), big)
            if (big) { store.playClip("coins_in.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (b.tenths >= 100) { cheer = "×${Plinko.label(b.tenths)}!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
        }
    }
    fun loop() {
        if (running) return
        running = true
        scope.launch {
            var last = withFrameNanos { it }
            while (flights.isNotEmpty() || time - lastEvent < .8f) withFrameNanos { nowNs ->
                val dt = ((nowNs - last) / 1e9f).coerceIn(0f, .05f); last = nowNs; time += dt
                val done = ArrayList<PlinkoFlight>()
                for (f in flights) {
                    val e = time - f.start; val b = f.ball
                    while (f.next < b.rows && e >= PlinkoFirst + f.next * PlinkoSeg) {
                        var right = 0; for (r in 0 until f.next) if (b.path shr r and 1 == 1) right++
                        pegHit[f.next * 32 + right + 1] = time; lastEvent = time
                        if (time - lastSound > .035f) { lastSound = time; store.playClip("chance_peg.wav", (f.next * 12 / b.rows) - 2 + (b.id % 3), .22f) }
                        f.next++
                    }
                    if (e >= PlinkoFirst + b.rows * PlinkoSeg) done += f
                }
                for (f in done) { flights.remove(f); land(f) }
            }
            running = false
        }
    }
    fun drop() {
        if (finished || flights.size >= PlinkoMost) return
        val lent = now.loans; val next = Plinko.drop(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        now = next; flights += PlinkoFlight(next.recent.last(), time); lastEvent = time
        store.playClip("chance_lever.wav", 7, .18f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        loop()
    }

    // After every landing: the best score, a cheer that fades, and the level once the chips reach the goal with no ball in the air.
    LaunchedEffect(session, landed) {
        if (landed == 0 || finished) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, now.best)
        if (cheer != null) { tablePause(1100); cheer = null }
        if (flights.isEmpty() && Plinko.reached(now)) { auto = false; tablePause(600); if (flights.isEmpty()) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", Plinko.stars(now)) } }
    }
    LaunchedEffect(session, auto) {
        while (auto && !finished) {
            if (now.chips < Plinko.Bets[0] && flights.isEmpty()) { auto = false; store.showToast("Auto stopped: you are out of chips."); break }
            if (now.chips >= Plinko.Bets[0]) drop()
            tablePause(420)
        }
    }

    val shown = now.chips - flights.sumOf { it.ball.pay }
    val calm = flights.isEmpty()
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (shown.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(shown), "best win" to grouped(now.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChanceBetBar(now.bet, now.bet > Plinko.Bets[0], Plinko.raise(now) != now, { store.playChipClink(); now = Plinko.lower(now) }, { store.playChipClink(); now = Plinko.raise(now) },
                    "Drop", flights.size >= PlinkoMost || finished, { drop() }, wide)
                val risk: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Speed, listOf("Low risk", "Mid risk", "High risk")[now.risk], ready = calm && !auto) { store.playTap(); now = Plinko.withRisk(now, (now.risk + 1) % 3) } }
                val rows: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Reorder, "${now.rows} rows", ready = calm && !auto) { store.playTap(); val i = Plinko.RowChoices.indexOf(now.rows); now = Plinko.withRows(now, Plinko.RowChoices[(i + 1) % Plinko.RowChoices.size]) } }
                val autoTool: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, if (auto) "Stop auto" else "Auto", active = auto, ready = !finished) { store.playTap(); auto = !auto } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, calm && !auto) }
                ToolGrid(Modifier.fillMaxWidth(), wide, risk, rows, autoTool, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, now.rows) { PlinkoPlan(area, density, now.rows) }
            SideEffect { plan = here }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = plinkoWords(now, flights.size) }.pointerInput(here) {
                awaitEachGesture { val down = awaitFirstDown(); if (here.board.contains(down.position)) drop() }
            }) {
                val t = time
                plinkoBackboard(here, dark, now.risk)
                plinkoPegs(here, pegHit, t)
                plinkoSlots(here, Plinko.table(now.risk, now.rows), slotHit, t, ink)
                for (f in flights) plinkoBall(here.ball(f.ball, t - f.start), here.ballR, f.ball.id)
                plinkoHistory(here, now.recent.filter { r -> flights.none { it.ball.id == r.id } }.takeLast(8), ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }

    LaunchedEffect(session) { if (Plinko.reached(now) && !finished && now.drops == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", Plinko.stars(now)) } }
}

private fun plinkoWords(s: PlinkoState, flying: Int) = buildString {
    append("Plinko board, ${s.rows} rows, ${Plinko.Risks[s.risk].lowercase()} risk. ${s.chips} chips, bet ${s.bet}. ")
    if (flying > 0) append("$flying balls falling. ") else s.recent.lastOrNull()?.let { append("Last ball paid times ${Plinko.label(it.tenths)}.") }
}

/** A slot's colour by what it pays: cool and quiet in the middle, hot at the edges. */
private fun plinkoColour(tenths: Int): Color {
    val k = (ln(tenths.coerceAtLeast(1) / 10f) / ln(100f)).coerceIn(-1f, 1f)
    return if (k < 0) lerp(Color(0xFFFFD45E), Color(0xFF3FC8B8), -k * 1.4f) else lerp(Color(0xFFFFB13A), Color(0xFFFF2E63), (k * 1.6f).coerceAtMost(1f))
}

private fun DrawScope.plinkoBackboard(p: PlinkoPlan, dark: Boolean, risk: Int) {
    val b = p.board; val round = p.s * .6f
    val hue = listOf(Color(0xFF2A7BE0), Color(0xFF7A3AE0), Color(0xFFE0367A))[risk]
    drawRoundRect(Color.Black.copy(alpha = .22f), b.topLeft + Offset(0f, 5 * p.dp), b.size, CornerRadius(round))
    val deep = if (dark) Color(0xFF0E0A2A) else Color(0xFF221A5A)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(deep, hue, .35f), deep, lerp(deep, Color.Black, .3f)), b.top, b.bottom), b.topLeft, b.size, CornerRadius(round))
    // The pyramid glows faintly where the pegs stand.
    val tri = Path().apply { moveTo(p.cx, p.top - p.s * .9f); lineTo(p.cx + (p.rows + 1.6f) * p.s / 2, p.slotTop); lineTo(p.cx - (p.rows + 1.6f) * p.s / 2, p.slotTop); close() }
    drawPath(tri, Brush.verticalGradient(listOf(hue.copy(alpha = .05f), hue.copy(alpha = .22f)), p.top, p.slotTop))
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent, Color.Transparent), b.topLeft, Offset(b.left + b.width * .5f, b.bottom)), b.topLeft, b.size, CornerRadius(round))
    drawRoundRect(lerp(hue, Color.White, .45f).copy(alpha = .7f), b.topLeft, b.size, CornerRadius(round), style = Stroke(2 * p.dp))
    // The chute the balls fall from.
    val chute = Rect(p.cx - p.ballR * 1.6f, b.top + 3 * p.dp, p.cx + p.ballR * 1.6f, p.top - p.s * 1.05f)
    if (chute.height > 2 * p.dp) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF9AA2B0), Color.White, Color(0xFF6A707A)), chute.left, chute.right), chute.topLeft, chute.size, CornerRadius(p.ballR * .6f))
}

private fun DrawScope.plinkoPegs(p: PlinkoPlan, hit: Map<Int, Float>, t: Float) {
    for (r in 0 until p.rows) for (j in 0..r + 2) {
        val c = p.peg(r, j); val glow = hit[r * 32 + j]?.let { (1f - (t - it) / .35f).coerceIn(0f, 1f) } ?: 0f
        if (glow > 0f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1A8).copy(alpha = .8f * glow), Color.Transparent), c, p.pegR * 4.5f), p.pegR * 4.5f, c)
        drawCircle(Color.Black.copy(alpha = .35f), p.pegR * 1.1f, c + Offset(0f, p.pegR * .35f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, lerp(Color(0xFFC8D0E8), Color(0xFFFFE27A), glow)), c - Offset(p.pegR * .3f, p.pegR * .3f), p.pegR * 1.4f), p.pegR * (1f + .35f * glow), c)
    }
}

private fun DrawScope.plinkoSlots(p: PlinkoPlan, table: List<Int>, hit: FloatArray, t: Float, ink: TextMeasurer) {
    for (k in 0..p.rows) {
        val since = t - hit[k]; val bump = if (since in 0f..0.4f) sin(since / .4f * kotlin.math.PI.toFloat()) * p.s * .16f else 0f
        val r = p.slot(k).translate(0f, bump); val col = plinkoColour(table[k]); val round = p.s * .16f
        if (since in 0f..0.6f) drawRoundRect(col.copy(alpha = .5f * (1 - since / .6f)), r.topLeft - Offset(3 * p.dp, 3 * p.dp), Size(r.width + 6 * p.dp, r.height + 6 * p.dp), CornerRadius(round))
        drawRoundRect(lerp(col, Color.Black, .45f), r.topLeft + Offset(0f, p.s * .08f), r.size, CornerRadius(round))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col), r.top, r.bottom), r.topLeft, r.size, CornerRadius(round))
        val label = Plinko.label(table[k])
        val upright = r.height > r.width * 1.3f
        val cap = if (upright) minOf(r.width * .78f, 15 * p.dp) else (r.height * .42f).coerceAtMost(15 * p.dp)
        val m = ink.measure(label, TextStyle(lerp(col, Color.Black, .72f), fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black, letterSpacing = (-.03f * cap / density).sp / fontScale))
        val fit = minOf(1f, (if (upright) r.height * .9f else r.width * .92f) / m.size.width)
        withTransform({ if (upright) rotate(-90f, r.center); scale(fit, fit, r.center) }) { drawText(m, topLeft = r.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
    }
}

private fun DrawScope.plinkoBall(c: Offset, r: Float, id: Int) {
    val hue = listOf(Color(0xFFFF4F8B), Color(0xFFFFB02E), Color(0xFF4FD8FF), Color(0xFF8CFF6A))[id % 4]
    drawCircle(Color.Black.copy(alpha = .3f), r, c + Offset(r * .15f, r * .3f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, lerp(hue, Color.White, .3f), hue, lerp(hue, Color.Black, .4f)), c - Offset(r * .35f, r * .4f), r * 1.6f), r, c)
    drawCircle(Color.White.copy(alpha = .75f), r * .25f, c - Offset(r * .35f, r * .38f))
}

/** The last few results, newest on the right. */
private fun DrawScope.plinkoHistory(p: PlinkoPlan, recent: List<PlinkoBall>, ink: TextMeasurer) {
    val h = p.history; val w = 52 * p.dp; val gap = 6 * p.dp; val fit = ((h.width + gap) / (w + gap)).toInt().coerceAtMost(8)
    val list = recent.takeLast(fit)
    if (list.isEmpty()) {
        drawRoundRect(Look.Cream, h.topLeft, h.size, CornerRadius(h.height / 2))
        val m = ink.measure("Tap Drop or the board", TextStyle(Look.Ink, fontSize = (14 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold))
        drawText(m, topLeft = h.center - Offset(m.size.width / 2f, m.size.height / 2f)); return
    }
    var x = h.right - list.size * (w + gap) + gap
    for (b in list) {
        val r = Rect(x, h.top, x + w, h.bottom); val col = plinkoColour(b.tenths)
        drawRoundRect(lerp(col, Color.Black, .35f), r.topLeft + Offset(0f, 2 * p.dp), r.size, CornerRadius(r.height / 2))
        drawRoundRect(col, r.topLeft, r.size, CornerRadius(r.height / 2))
        val m = ink.measure("×" + Plinko.label(b.tenths), TextStyle(lerp(col, Color.Black, .75f), fontSize = (14 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Black))
        val k = minOf(1f, w * .9f / m.size.width)
        withTransform({ scale(k, k, r.center) }) { drawText(m, topLeft = r.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
        x += w + gap
    }
}

// ==================== GUIDE AND COVER ====================

private fun plinkoEase(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/** A small board for the guide and the cover, with balls on their way down. */
private fun DrawScope.plinkoMini(rows: Int, risk: Int, balls: List<Pair<PlinkoBall, Float>>, ink: TextMeasurer, lit: Int = -1) {
    val p = PlinkoPlan(Size(size.width, size.height + 40 * density), this, rows)
    val lift = 40 * density * .9f
    withTransform({ translate(0f, -lift) }) {
        plinkoBackboard(p, false, risk); plinkoPegs(p, emptyMap(), 0f)
        val hits = FloatArray(17) { -9f }; if (lit >= 0) hits[lit] = 0.15f
        plinkoSlots(p, Plinko.table(risk, rows), hits, 0.3f, ink)
        for ((b, t) in balls) plinkoBall(p.ball(b, t), p.ballR, b.id)
    }
}

private fun plinkoPath(vararg rights: Int) = rights.foldIndexed(0) { r, acc, v -> if (v == 1) acc or (1 shl r) else acc }
private fun plinkoGuideBall(id: Int, rows: Int, path: Int) = PlinkoBall(id, rows, 1, path, path.countOneBits(), 0, 10, 0)

internal val PlinkoGuide = listOf(
    GuidePage("Drop a ball", "Tap Drop or the board. The ball bounces off each peg, left or right, and lands in a slot.", 3.4f) { t, ink ->
        val b = plinkoGuideBall(0, 8, plinkoPath(1, 0, 1, 1, 0, 1, 1, 0))
        plinkoMini(8, 1, listOf(b to (t - .4f).coerceIn(0f, PlinkoFirst + 8 * PlinkoSeg)), ink, if (t > .4f + PlinkoFirst + 8 * PlinkoSeg) b.slot else -1)
    },
    GuidePage("Edges pay the most", "The slot pays your bet times its number. The middle is likely and small; the edges are rare and big.", 3f) { t, ink ->
        val balls = List(5) { i -> plinkoGuideBall(i, 8, listOf(plinkoPath(0, 1, 0, 1, 1, 0, 1, 0), plinkoPath(1, 1, 0, 0, 1, 0, 0, 1), plinkoPath(1, 1, 1, 1, 1, 1, 1, 1), plinkoPath(0, 0, 1, 0, 1, 1, 0, 1), plinkoPath(1, 0, 0, 1, 0, 1, 0, 1))[i]) to (t - i * .35f).coerceIn(0f, PlinkoFirst + 8 * PlinkoSeg) }
        plinkoMini(8, 1, balls, ink, if (t > 2.2f) 8 else -1)
    },
    GuidePage("Choose risk and rows", "Higher risk and more rows spread the numbers further: more misses, bigger hits.", 3.6f) { t, ink ->
        val high = t > 1.8f; plinkoMini(if (high) 12 else 8, if (high) 2 else 0, emptyList(), ink)
    },
    GuidePage("Many balls at once", "Drop as many as you like, or let Auto drop them. Over time it pays back about 97 of every 100 chips.", 3.4f) { t, ink ->
        val balls = List(7) { i -> plinkoGuideBall(i, 10, (i * 397 + 113) and 1023) to ((t - i * .25f).coerceIn(0f, PlinkoFirst + 10 * PlinkoSeg)) }.filter { it.second > 0f }
        plinkoMini(10, 1, balls, ink)
    }
)

/** The cover: a peg pyramid with balls falling towards the hot edge slots. */
internal fun DrawScope.plinkoCover(ink: TextMeasurer) {
    val balls = listOf(plinkoGuideBall(0, 8, plinkoPath(1, 0, 1, 1, 0, 1, 0, 0)) to .9f, plinkoGuideBall(1, 8, plinkoPath(0, 1, 1, 0, 1, 1, 1, 1)) to 1.3f, plinkoGuideBall(2, 8, plinkoPath(1, 1, 0, 1)) to .62f)
    plinkoMini(8, 1, balls, ink, 7)
}
