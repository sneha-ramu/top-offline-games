package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun LimboGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { LimboTable(game, state, store, endless) }
}

private val LimGold = Color(0xFFFFD36A)
private val LimWin = Color(0xFF45E08C)
private val LimLoss = Color(0xFFFF6B6B)

internal val LimboCloth = ChanceCloth(
    Color(0xFF26346E) to Color(0xFF0A0F2C), Color(0xFF151C46) to Color(0xFF03050F), ChanceRim.BRASS,
    Color(0xFFF2C29A) to Color(0xFF8A4E2A), Color(0xFFB98868) to Color(0xFF4A2814), Color(0xFFFFE0B8), 97
)

/** The history strip on top, the sky with the rocket and its scale, the three figures (target, chance, win) below or at the side. */
private class LimPlan(val size: Size, d: Density, tall: Boolean = false) {
    val dp: Float; val strip: Rect; val sky: Rect; val figures: List<Rect>; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val a = chanceInner(size, 12.dp.toPx()).deflate(10.dp.toPx()); val g = 8.dp.toPx(); flat = !tall && size.height < size.width * .85f
            strip = Rect(a.left, a.top, a.right, a.top + 30.dp.toPx())
            if (!flat) {
                val fh = minOf(70.dp.toPx(), a.height * .16f); sky = Rect(a.left, strip.bottom + g, a.right, a.bottom - fh - g)
                val w = (a.width - 2 * g) / 3; figures = List(3) { Rect(a.left + it * (w + g), a.bottom - fh, a.left + it * (w + g) + w, a.bottom) }
            } else {
                val fw = minOf(a.width * .3f, 180.dp.toPx()); sky = Rect(a.left, strip.bottom + g, a.right - fw - g, a.bottom)
                val h = (a.bottom - sky.top - 2 * g) / 3; figures = List(3) { Rect(a.right - fw, sky.top + it * (h + g), a.right, sky.top + it * (h + g) + h) }
            }
        }
    }
    val floor get() = sky.bottom - 26 * dp
    val ceiling get() = sky.top + 30 * dp
    /** The scale's top for a target: four times it, at least ten. */
    fun top(target: Int) = maxOf(10.0, target / 100.0 * 4)
    fun y(x: Double, target: Int) = floor - ((log10(x.coerceAtLeast(1.0)) / log10(top(target))).toFloat() * (floor - ceiling))
    fun xAt(y: Float, target: Int) = 10.0.pow(((floor - y) / (floor - ceiling)).toDouble().coerceIn(0.0, 1.0) * log10(top(target)))
    val rocketX get() = sky.left + sky.width * .5f
}

@Composable
private fun LimboTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LimboState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !Limbo.reached(it) && it.target in Limbo.Targets }
    var now by remember(session) { mutableStateOf(saved ?: Limbo.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val fly = remember(session) { Animatable(1f) }; val flare = remember(session) { Animatable(0f) }
    var busy by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }; var plan by remember(session) { mutableStateOf<LimPlan?>(null) }
    var shown by remember(session) { mutableStateOf(now.rounds) }; val goal = Limbo.goal(level)

    fun change(next: LimboState) { if (busy || finished) { now = next.copy(shown = now.shown); return }; now = next; view = next }
    fun roll() {
        if (busy || finished) return
        val next = Limbo.roll(now); if (next.lent) store.showToast("The house lends you ${Limbo.LOAN} more chips."); now = next; busy = true
        scope.launch {
            val r = next.result / 100.0; val ms = (650 + 520 * log10(r.coerceAtLeast(1.0))).toInt().coerceIn(650, 2900)
            store.playChipClink(); store.playClip("sugar_rocket.wav", 0, .45f); flare.snapTo(0f)
            fly.snapTo(0f); val crossAt = if (next.result >= next.target) (ln(next.target / 100.0) / ln(r)).toFloat() else 2f
            // The moment the number passes the target (on the eased clock), a chime.
            if (crossAt <= 1f) launch { val tCross = 1f - (1f - crossAt).toDouble().pow(1.0 / 3).toFloat(); tablePause(ms * tCross); store.playClip("glass_clink_chime.wav", 4, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); flare.animateTo(1f, tween(400)) }
            fly.animateTo(1f, tween(ms, easing = LinearEasing))
            view = next; busy = false
        }
    }

    LaunchedEffect(session, view.rounds) {
        val s = view; val p = plan; if (s.rounds <= shown || !s.shown) return@LaunchedEffect; shown = s.rounds
        if (endless) store.updateVaultBestScore(game, s.best)
        if (p != null) {
            val at = Offset(p.rocketX, p.y(s.result / 100.0, s.target).coerceAtLeast(p.ceiling))
            if (s.won > 0) {
                store.playClip("marimba_win_note.wav", minOf(12, 2 + (log10(s.target / 100.0) * 4).toInt()), .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                sparks.burst(at, LimGold, p.sky.width * .12f, 14, 1.1f); sparks.say("+${grouped(s.won - s.staked)}", at + Offset(0f, p.sky.height * .12f), LimGold, s.target >= 1000)
                for (k in 0..2) sparks.fly(p.figures[2].center, Offset(p.size.width / 2, p.size.height + 40 * p.dp), .55f, k * .07f, -.15f, { if (k < 2) store.playChipClink() }) { q, _ -> drawChipPile(q, 12 * p.dp, s.won, ink, 4) }
                if (s.target >= 2500) store.playClip("crowd_cheer.wav", 0, .3f)
            } else { store.playClip("bubble_pop_soft.wav", -7, .5f); sparks.burst(at, Color(0xFFB0B4C8), p.sky.width * .08f, 8, .6f) }
        }
        if (Limbo.reached(s)) { auto = false; tablePause(1100); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", Limbo.stars(s)); return@LaunchedEffect }
        if (auto) { tablePause(650); if (auto && !busy) roll() }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(view.chips), "target" to "×" + Limbo.label(now.target)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(Limbo.Chips, now.bet, { it <= maxOf(now.chips, 1) }, ink, t, if (wide) 38.dp else 44.dp) { c -> store.playChipClink(); change(Limbo.bet(now, c)) } }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(if (auto) "Stop" else if (busy) "Flying" else "Launch", t, quiet = busy && !auto, height = 50.dp) { if (auto) auto = false else roll() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(112.dp)) }
                }
                val lower: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Remove, "Lower", ready = now.target > Limbo.Targets.first() && !busy) { store.playClip("wheel_tick.wav", -2, .5f); change(Limbo.step(now, -1)) } }
                val higher: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Add, "Higher", ready = now.target < Limbo.Targets.last() && !busy) { store.playClip("wheel_tick.wav", 2, .5f); change(Limbo.step(now, 1)) } }
                val repeat: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, "Auto", active = auto) { store.playTap(); auto = !auto; if (auto && !busy) roll() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !auto) }
                ToolGrid(Modifier.fillMaxWidth(), false, lower, higher, repeat, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { LimPlan(area, density) }
            SideEffect { plan = here }
            ChanceFelt(LimboCloth, Modifier.fillMaxSize().graphicsLayer())
            Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache { onDrawBehind { limStill(here) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = limWords(view, now) }.arcadeKeys { k, down ->
                    if (!down) false else when (k) { Key.Spacebar, Key.Enter -> { if (auto) auto = false else roll(); true }; Key.DirectionUp -> { change(Limbo.step(now, 1)); true }; Key.DirectionDown -> { change(Limbo.step(now, -1)); true }; else -> false } }
                .pointerInput(here) { awaitEachGesture { val d = awaitFirstDown(); if (!here.sky.contains(d.position) || busy) return@awaitEachGesture
                    fun pick(y: Float) { val x = here.xAt(y, now.target) * 100; val t = Limbo.Targets.minByOrNull { abs(ln(it / x)) }!!; if (t != now.target) { store.playClip("wheel_tick.wav", 0, .4f); change(Limbo.setTarget(now, t)) } }
                    pick(d.position.y); var id = d.id
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == id } ?: break; if (!c.pressed) break; pick(c.position.y); c.consume() } } }) {
                Canvas(Modifier.fillMaxSize()) {
                    val s = if (busy) now else view; val target = now.target; val k = fly.value
                    val e = 1f - (1f - k).pow(3); val r = s.result / 100.0
                    val x = if (s.shown || busy) exp(ln(r.coerceAtLeast(1.0)) * e) else 1.0
                    clipRect(here.sky.left, here.sky.top, here.sky.right, here.sky.bottom) {
                        limScale(here, target, ink)
                        limTarget(here, target, (busy && x >= target / 100.0) || (!busy && s.shown && s.won > 0 && s.target == target), flare.value, ink)
                        limRocket(here, here.y(x, target), busy && k < 1f, k, x >= here.top(target))
                    }
                    val done = !busy && s.shown; val crossed = x >= s.target / 100.0
                    limCounter(here, x, if (done) (if (s.won > 0) LimWin else LimLoss) else if (busy && crossed) LimWin else Color.White, ink)
                    limHistory(here, view.history, view.wins, ink)
                    limFigures(here, now, ink)
                }
                if (!busy && !view.shown) TablePill(Offset(here.sky.center.x, here.sky.top + here.sky.height * .38f), "Drag the sky to set a target", density)
                else if (!busy && view.shown) { val s = view; TablePill(Offset(here.sky.center.x, here.sky.top + here.sky.height * .38f), if (s.won > 0) "×${Limbo.label(s.target)} reached · +${grouped(s.won - s.staked)}" else "Short at ×${Limbo.label(s.result)}", density, if (s.won > 0) Color(0xFF2E9E5B) else null, big = s.won > 0) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== DRAWING ====================

/** Stars, a far planet and the launch pad: drawn once. */
private fun DrawScope.limStill(p: LimPlan) {
    val s = p.sky; val dp = p.dp
    drawRoundRect(Color.Black.copy(alpha = .25f), s.topLeft, s.size, CornerRadius(16 * dp))
    val rnd = CardRandom(97)
    repeat(70) { val c = Offset(s.left + rnd.next(1000) / 1000f * s.width, s.top + rnd.next(1000) / 1000f * s.height); val big = rnd.next(10) == 0; drawCircle(Color.White.copy(alpha = if (big) .8f else .25f + rnd.next(40) / 100f), (if (big) 1.6f else .8f) * dp, c) }
    val pc = Offset(s.right - s.width * .16f, s.top + s.height * .18f); val pr = minOf(s.width, s.height) * .07f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFB27A), Color(0xFF8A3E5A)), pc - Offset(pr * .3f, pr * .3f), pr * 1.4f), pr, pc)
    drawOval(Color(0xFFFFD8B0).copy(alpha = .55f), Offset(pc.x - pr * 1.7f, pc.y - pr * .22f), Size(pr * 3.4f, pr * .44f), style = Stroke(pr * .12f))
    // The pad.
    val g = p.floor + 10 * dp
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A2F44), Color(0xFF151827)), g, s.bottom), Offset(s.left, g), Size(s.width, s.bottom - g))
    drawLine(LimGold.copy(alpha = .4f), Offset(s.left, g), Offset(s.right, g), 1.5f * dp)
    drawRoundRect(Color(0xFF5A6078), Offset(p.rocketX - 28 * dp, g - 4 * dp), Size(56 * dp, 8 * dp), CornerRadius(3 * dp))
    for (r in p.figures) { drawRoundRect(Color.Black.copy(alpha = .32f), r.topLeft, r.size, CornerRadius(14 * dp)); drawRoundRect(LimGold.copy(alpha = .4f), r.topLeft, r.size, CornerRadius(14 * dp), style = Stroke(dp)) }
    drawRoundRect(Color.Black.copy(alpha = .28f), p.strip.topLeft, p.strip.size, CornerRadius(p.strip.height / 2))
}

/** The log scale up the left side: x1, x2, x5, x10 and so on. */
private fun DrawScope.limScale(p: LimPlan, target: Int, ink: TextMeasurer) {
    val top = p.top(target); var m = 1.0; val dp = p.dp
    while (m <= top * 1.01) {
        for (f in listOf(1.0, 2.0, 5.0)) { val v = m * f; if (v > top * 1.01) break; val y = p.y(v, target)
            drawLine(Color.White.copy(alpha = .14f), Offset(p.sky.left + 40 * dp, y), Offset(p.sky.right - 8 * dp, y), dp)
            sideWords("×" + (if (v >= 1000) Limbo.label((v * 100).toInt()) else v.toInt().toString()), Offset(p.sky.left + 8 * dp, y), 11 * dp, Color.White.copy(alpha = .55f), ink) }
        m *= 10
    }
}

/** The target line: dashed gold, solid green once the rocket is past it. */
private fun DrawScope.limTarget(p: LimPlan, target: Int, passed: Boolean, flare: Float, ink: TextMeasurer) {
    val y = p.y(target / 100.0, target); val dp = p.dp; val col = if (passed) LimWin else LimGold
    if (flare > 0f && passed) drawRect(Brush.verticalGradient(listOf(Color.Transparent, LimWin.copy(alpha = .35f * (1 - flare)), Color.Transparent), y - 30 * dp, y + 30 * dp), Offset(p.sky.left, y - 30 * dp), Size(p.sky.width, 60 * dp))
    drawLine(col, Offset(p.sky.left + 40 * dp, y), Offset(p.sky.right - 8 * dp, y), 2.2f * dp, pathEffect = if (passed) null else PathEffect.dashPathEffect(floatArrayOf(10 * dp, 7 * dp)))
    val tag = "Target ×" + Limbo.label(target); val w = chanceWidth(tag, 13 * dp, ink) + 18 * dp; val r = Rect(p.sky.right - 10 * dp - w, y - 13 * dp, p.sky.right - 10 * dp, y + 13 * dp)
    drawRoundRect(col, r.topLeft, r.size, CornerRadius(13 * dp)); chanceWords(tag, r.center, 13 * dp, Color(0xFF14182A), ink)
}

/** The rocket at height [y]: a white body, red fins, a window, a flame while it climbs, a smoke trail behind. */
private fun DrawScope.limRocket(p: LimPlan, y: Float, burning: Boolean, k: Float, gone: Boolean) {
    val dp = p.dp; val x = p.rocketX; val h = minOf(64 * dp, p.sky.height * .16f); val w = h * .36f
    val c = Offset(x, minOf(maxOf(y + h * .5f, p.ceiling + h * .2f), p.floor - h * .42f))
    // Smoke trail down to the pad.
    if (burning || k < 1f) for (i in 0 until 9) { val t = i / 8f; val yy = c.y + h * .6f + t * (p.floor - c.y - h * .4f); if (yy > p.floor + 6 * dp) break
        drawCircle(Color.White.copy(alpha = .14f * (1 - t)), w * (.5f + t * .9f), Offset(x + sin(i * 1.7f + k * 9f) * w * .3f * t, yy)) }
    if (gone) for (i in 0 until 6) { val xx = p.sky.left + ((i * 97 + (k * 1000).toInt()) % 1000) / 1000f * p.sky.width; drawLine(Color.White.copy(alpha = .35f), Offset(xx, p.sky.top + i * 37 % 120 * dp), Offset(xx, p.sky.top + i * 37 % 120 * dp + 40 * dp), dp) }
    val wobble = if (burning) sin(k * 60f) * 1.5f else 0f
    rotate(wobble, c) {
        if (burning) { val fl = h * (.45f + .12f * sin(k * 90f)); drawPath(Path().apply { moveTo(x - w * .32f, c.y + h * .42f); quadraticTo(x, c.y + h * .42f + fl * 1.2f, x + w * .32f, c.y + h * .42f); close() }, Brush.verticalGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFF9A3C), Color(0x00FF5A1E)), c.y + h * .42f, c.y + h * .42f + fl)) }
        // Fins.
        val fin = Color(0xFFE5484D)
        drawPath(Path().apply { moveTo(x - w * .5f, c.y + h * .1f); lineTo(x - w * .95f, c.y + h * .45f); lineTo(x - w * .5f, c.y + h * .38f); close() }, fin)
        drawPath(Path().apply { moveTo(x + w * .5f, c.y + h * .1f); lineTo(x + w * .95f, c.y + h * .45f); lineTo(x + w * .5f, c.y + h * .38f); close() }, fin)
        // Body.
        val body = Path().apply { moveTo(x, c.y - h * .5f); cubicTo(x + w * .75f, c.y - h * .25f, x + w * .55f, c.y + h * .3f, x + w * .4f, c.y + h * .42f); lineTo(x - w * .4f, c.y + h * .42f); cubicTo(x - w * .55f, c.y + h * .3f, x - w * .75f, c.y - h * .25f, x, c.y - h * .5f); close() }
        drawPath(body, Brush.horizontalGradient(listOf(Color(0xFFB9C0D4), Color.White, Color(0xFFD6DBE8), Color(0xFF8A92A8)), x - w * .6f, x + w * .6f))
        drawPath(Path().apply { moveTo(x, c.y - h * .5f); cubicTo(x + w * .4f, c.y - h * .4f, x + w * .55f, c.y - h * .3f, x + w * .58f, c.y - h * .22f); lineTo(x - w * .58f, c.y - h * .22f); cubicTo(x - w * .55f, c.y - h * .3f, x - w * .4f, c.y - h * .4f, x, c.y - h * .5f); close() }, fin)
        drawCircle(Color(0xFF8A92A8), w * .24f, Offset(x, c.y - h * .04f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFBFE8FF), Color(0xFF2B6CB0)), Offset(x - w * .06f, c.y - h * .08f), w * .2f), w * .18f, Offset(x, c.y - h * .04f))
        drawLine(fin, Offset(x, c.y + h * .2f), Offset(x, c.y + h * .42f), w * .14f)
    }
}

/** The big number in the sky. */
private fun DrawScope.limCounter(p: LimPlan, x: Double, colour: Color, ink: TextMeasurer) {
    val t = "×" + Limbo.label((x * 100).toInt().coerceAtLeast(100)); val cap = chanceFit(t, minOf(p.sky.height * .12f, 54 * p.dp), p.sky.width * .55f, ink)
    val c = Offset(p.sky.left + p.sky.width * .3f, p.sky.top + p.sky.height * .2f)
    chanceWords(t, c + Offset(0f, 2 * p.dp), cap, Color.Black.copy(alpha = .45f), ink); chanceWords(t, c, cap, colour, ink)
}

/** The last results, newest at the left: filled when they won, outlined when they did not. */
private fun DrawScope.limHistory(p: LimPlan, history: List<Int>, wins: List<Boolean>, ink: TextMeasurer) {
    val s = p.strip; val dp = p.dp; var x = s.left + 6 * dp
    if (history.isEmpty()) { chanceWords("Last results show here", s.center, 12 * dp, Color.White.copy(alpha = .55f), ink, FontWeight.Bold); return }
    history.forEachIndexed { i, h -> val t = "×" + Limbo.label(h); val w = chanceWidth(t, 12 * dp, ink) + 14 * dp; if (x + w > s.right - 6 * dp) return
        val r = Rect(x, s.top + 4 * dp, x + w, s.bottom - 4 * dp); val win = wins.getOrElse(i) { false }
        if (win) drawRoundRect(LimWin, r.topLeft, r.size, CornerRadius(r.height / 2)) else drawRoundRect(LimLoss.copy(alpha = .8f), r.topLeft, r.size, CornerRadius(r.height / 2), style = Stroke(1.4f * dp))
        chanceWords(t, r.center, 12 * dp, if (win) Color(0xFF0C2A18) else Color.White, ink); x += w + 5 * dp }
}

/** Target, chance and what a win pays. */
private fun DrawScope.limFigures(p: LimPlan, s: LimboState, ink: TextMeasurer) {
    val dp = p.dp
    listOf("Target" to "×" + Limbo.label(s.target), "Chance" to Limbo.chanceLabel(s.target), "Win pays" to grouped(Limbo.payout(s.bet, s.target))).forEachIndexed { i, (a, b) ->
        val r = p.figures[i]; chanceWords(a, Offset(r.center.x, r.top + r.height * .3f), chanceFit(a, minOf(12 * dp, r.height * .2f), r.width * .9f, ink, FontWeight.Bold), Color.White.copy(alpha = .7f), ink, FontWeight.Bold)
        chanceWords(b, Offset(r.center.x, r.top + r.height * .66f), chanceFit(b, minOf(22 * dp, r.height * .34f), r.width * .9f, ink), if (i == 0) LimGold else Color.White, ink)
    }
}

private fun limWords(view: LimboState, now: LimboState) = buildString {
    append("Limbo. ${view.chips} chips. Target ${Limbo.label(now.target)} times, chance ${Limbo.chanceLabel(now.target)}. ")
    if (view.shown) append("Last roll ${Limbo.label(view.result)} times, " + if (view.won > 0) "a win of ${view.won}." else "no win.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.limGuideSky() { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF26346E), Color(0xFF0A0F2C))), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.limMini(t: Float, target: Int, result: Int, ink: TextMeasurer) {
    val p = LimPlan(size, Density(size.width / 300f)); val k = (t / 2f).coerceIn(0f, 1f); val e = 1f - (1f - k).pow(3); val x = exp(ln(result / 100.0) * e)
    limScale(p, target, ink); limTarget(p, target, x >= target / 100.0, 1f, ink); limRocket(p, p.y(x, target), k < 1f, k, false)
    limCounter(p, x, if (k >= 1f) (if (result >= target) LimWin else LimLoss) else Color.White, ink)
}

internal val LimboGuide = listOf(
    GuidePage("Set your target", "Drag the sky, or use Lower and Higher. The higher the target, the bigger the win.", 3.2f) { t, ink ->
        limGuideSky(); val tg = listOf(150, 200, 300, 500)[((t * 1.2f).toInt()) % 4]; limMini(0f, tg, 100, ink)
    },
    GuidePage("Launch and watch", "The rocket climbs to a random multiplier. If it reaches your target, you win.", 3.6f) { t, ink ->
        limGuideSky(); limMini(t, 200, 347, ink)
    },
    GuidePage("The chance is shown", "A 2x target wins 49.5 times in 100, a 10x target 9.9 times. The house keeps one chip in a hundred.", 3.4f) { t, ink ->
        limGuideSky(); limMini(t, 1000, 412, ink)
    },
    GuidePage("Results stay in view", "The strip on top keeps your last results. Auto launches again and again until you stop.", 3f) { _, ink ->
        limGuideSky(); val p = LimPlan(size, Density(size.width / 300f)); limHistory(p, listOf(347, 112, 2041, 101, 655, 198), listOf(true, false, true, false, true, false), ink)
    }
)

/** A rocket climbing past a gold target line. */
internal fun DrawScope.limboCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); drawWinGlow(center, u * .5f, .55f, LimGold)
    val p = LimPlan(size, Density(u / 220f))
    val y = center.y - u * .05f; drawLine(LimWin, Offset(size.width * .12f, y), Offset(size.width * .88f, y), u * .015f)
    limRocket(p, center.y - u * .12f, true, .4f, false)
}
