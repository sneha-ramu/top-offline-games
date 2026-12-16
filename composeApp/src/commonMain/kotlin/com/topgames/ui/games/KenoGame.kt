package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun KenoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { KenoTable(game, state, store, endless) }
}

private val KenoGold = Color(0xFFFFD36A)
private val KenoCrayon = Color(0xFFD62F3A)
private val KenoInk = Color(0xFF2B1B2E)
private const val KenoGap = .16f
private const val KenoFlight = .42f
/** Ball colours by tens: 1-10, 11-20 and so on. */
private val KenoBallColours = listOf(Color(0xFFE5413E), Color(0xFFF08A24), Color(0xFFE8B826), Color(0xFF34A853), Color(0xFF1F9BB8), Color(0xFF3E6FD8), Color(0xFF8A55D6), Color(0xFFD64C9A))
private fun kenoColour(n: Int) = KenoBallColours[((n - 1) / 10).coerceIn(0, 7)]

internal val KenoCloth = ChanceCloth(
    Color(0xFF7446AE) to Color(0xFF2C1250), Color(0xFF4E2C80) to Color(0xFF130724), ChanceRim.BRASS,
    Color(0xFFF3D58A) to Color(0xFF9C6A22), Color(0xFFC9A257) to Color(0xFF5A3A12), Color(0xFFFFE3A0), 53
)

/** The blower and the pay table on top (or at the left), the rack of drawn balls, the board of 80 numbers. */
private class KenoPlan(val size: Size, d: Density) {
    val dp: Float; val globe: Offset; val globeR: Float; val pays: Rect; val rack: Rect; val ballR: Float; val board: Rect; val cellW: Float; val cellH: Float; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val inner = chanceInner(size, 12.dp.toPx()); val pad = 10.dp.toPx(); val g = 8.dp.toPx(); flat = size.height < size.width * .82f
            val a = inner.deflate(pad)
            if (!flat) {
                val band = minOf(a.height * .30f, a.width * .52f); globeR = minOf(band * .44f, a.width * .22f); globe = Offset(a.left + globeR + 4 * dp, a.top + band * .52f)
                pays = Rect(globe.x + globeR + g * 1.6f, a.top, a.right, a.top + band)
                ballR = minOf(a.width / 10f * .4f, 14.dp.toPx()); rack = Rect(a.left, a.top + band + g, a.right, a.top + band + g + ballR * 4.3f + 10.dp.toPx())
                board = Rect(a.left, rack.bottom + g, a.right, a.bottom)
            } else {
                val col = minOf(a.width * .36f, a.height * .9f); globeR = minOf(col * .34f, a.height * .22f); globe = Offset(a.left + col / 2, a.top + globeR + 6 * dp)
                pays = Rect(a.left, globe.y + globeR + g * 1.4f, a.left + col, a.bottom)
                val right = a.left + col + g * 1.5f; ballR = minOf((a.right - right) / 10f * .4f, 13.dp.toPx(), a.height * .045f)
                rack = Rect(right, a.top, a.right, a.top + ballR * 4.3f + 10.dp.toPx()); board = Rect(right, rack.bottom + g, a.right, a.bottom)
            }
            cellW = board.width / 10f; cellH = board.height / 8f
        }
    }
    fun cell(n: Int): Rect { val i = n - 1; val x = board.left + (i % 10) * cellW; val y = board.top + (i / 10) * cellH; return Rect(x, y, x + cellW, y + cellH) }
    fun numberAt(p: Offset): Int? { if (!board.contains(p)) return null; val c = ((p.x - board.left) / cellW).toInt().coerceIn(0, 9); val r = ((p.y - board.top) / cellH).toInt().coerceIn(0, 7); return r * 10 + c + 1 }
    fun slot(i: Int): Offset { val step = (rack.width - 8 * dp) / 10f; return Offset(rack.left + 4 * dp + step * (i % 10 + .5f), rack.center.y + (if (i < 10) -1f else 1f) * (ballR * 1.08f)) }
    val mouth get() = globe - Offset(0f, globeR * 1.02f)
    /** Where ball [i] is at [k] 0..1 of its flight from the blower to the rack. */
    fun flight(i: Int, k: Float): Offset {
        val a = mouth; val b = slot(i); val top = minOf(a.y, b.y) - globeR * .5f
        val e = 1f - (1f - k) * (1f - k); val c = Offset((a.x + b.x) / 2, top)
        return a * ((1 - e) * (1 - e)) + c * (2 * e * (1 - e)) + b * (e * e)
    }
}

@Composable
private fun KenoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KenoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !Keno.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: Keno.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(220); val sparks = remember(session) { Sparks() }
    val run = remember(session) { Animatable(99f) }; val blow = remember(session) { Animatable(0f) }; var tick by remember(session) { mutableStateOf(0f) }
    var busy by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }; var plan by remember(session) { mutableStateOf<KenoPlan?>(null) }
    var shownDraws by remember(session) { mutableStateOf(now.draws) }; val goal = Keno.goal(level)

    // The balls in the blower only move while air blows.
    LaunchedEffect(session, busy) { if (busy) { var last = withFrameNanos { it }; while (busy || blow.value > 0f) withFrameNanos { t -> tick += (t - last) / 1e9f * (.4f + 2.2f * blow.value); last = t } } }

    fun change(next: KenoState) { if (busy || finished) return; now = next; view = next }
    fun draw() {
        if (busy || finished) return
        if (!Keno.canDraw(now)) { store.showToast("Pick 1 to 10 numbers first"); auto = false; return }
        val next = Keno.draw(now); if (next.lent) store.showToast("The house lends you ${Keno.LOAN} more chips."); now = next; busy = true; store.playChipClink()
        scope.launch {
            val total = (Keno.DRAWN - 1) * KenoGap + KenoFlight
            launch { blow.animateTo(1f, tween(260)) }
            store.playClip("kite_wind.wav", -5, .25f)
            run.snapTo(0f); launch { run.animateTo(total, tween((total * 1000).toInt(), easing = LinearEasing)) }
            var hits = 0
            for (i in 0 until Keno.DRAWN) {
                tablePause(if (i == 0) KenoFlight * 1000 else KenoGap * 1000); val n = next.drawn[i]
                if (n in next.picks) { hits++; store.playClip("marimba_win_note.wav", minOf(12, hits * 2), .32f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); plan?.let { p -> sparks.burst(p.cell(n).center, KenoGold, p.cellW * .8f, 8, .6f) } }
                else store.playClip("wheel_tick.wav", (i % 5) - 2, .35f)
            }
            blow.animateTo(0f, tween(400)); view = next; busy = false
        }
    }

    // What the draw paid: chips to you, a cheer for a big hit. Auto draws again after a breath.
    LaunchedEffect(session, view.draws) {
        val s = view; val p = plan; if (s.draws <= shownDraws) return@LaunchedEffect; shownDraws = s.draws
        if (endless) store.updateVaultBestScore(game, s.best)
        if (p != null && s.won > 0) {
            for (k in 0..3) sparks.fly(p.pays.center, Offset(p.size.width / 2, p.size.height + 40 * p.dp), .55f, k * .07f, -.15f, { if (k < 2) store.playChipClink() }) { q, _ -> drawChipPile(q, p.ballR * 1.2f, s.won, ink, 3) }
            if (s.won > s.staked) { sparks.say("+${grouped(s.won - s.staked)}", p.pays.center, KenoGold, s.won >= s.staked * 10); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (s.won >= s.staked * 20) { store.playClip("crowd_cheer.wav", 0, .35f); for (k in 0..2) sparks.burst(p.board.center + Offset((k - 1) * p.board.width * .3f, 0f), KenoGold, p.cellW * 1.4f, 14, 1.1f) }
        }
        if (Keno.reached(s)) { auto = false; tablePause(1100); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", Keno.stars(s)); return@LaunchedEffect }
        if (auto) { tablePause(900); if (auto && !busy) draw() }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(view.chips), "picked" to "${now.picks.size} of 10"), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(Keno.Chips, now.bet, { it <= maxOf(now.chips, 1) }, ink, t, if (wide) 38.dp else 44.dp) { c -> store.playChipClink(); if (!busy) change(Keno.bet(now, c)) else now = Keno.bet(now, c) } }
                    val label = if (auto) "Stop" else if (busy) "Drawing" else "Draw"
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(label, t, quiet = !auto && (busy || !Keno.canDraw(now)), height = 50.dp) { if (auto) { auto = false; store.playTap() } else draw() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(112.dp)) }
                }
                val quick: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Shuffle, "Quick", ready = !busy) { val n = if (now.picks.isEmpty()) 6 else now.picks.size; change(Keno.quick(now, n)); scope.launch { repeat(3) { store.playClip("paper_pencil_tap.wav", it, .5f); tablePause(70) } } } }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Backspace, "Clear", ready = !busy && now.picks.isNotEmpty()) { store.playClip("eraser_swish.wav", 0, .5f); change(Keno.clear(now)) } }
                val repeat: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, "Auto", active = auto, ready = Keno.canDraw(now) || auto) { store.playTap(); auto = !auto; if (auto && !busy) draw() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !auto) }
                ToolGrid(Modifier.fillMaxWidth(), false, quick, wipe, repeat, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { KenoPlan(area, density) }
            SideEffect { plan = here }
            ChanceFelt(KenoCloth, Modifier.fillMaxSize().graphicsLayer())
            Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache { onDrawBehind { kenoStill(here, ink) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = kenoWords(view, now) }.arcadeKeys { k, down -> if (down && (k == Key.Spacebar || k == Key.Enter)) { draw(); true } else false }
                .pointerInput(here) { detectTapGestures(onPress = { p -> here.numberAt(p)?.let { n -> if (!busy && !finished) { val next = Keno.toggle(now, n); if (next.picks == now.picks) store.showToast("Ten numbers at most"); else { store.playClip("paper_pencil_tap.wav", if (n in next.picks) 2 else -2, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; change(next) } } }) }) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = run.value; val shown = if (busy) now else view
                    val revealed = if (busy) (0 until Keno.DRAWN).count { it * KenoGap + KenoFlight <= t } else if (shown.shown) Keno.DRAWN else 0
                    val drawn = shown.drawn.take(revealed).toSet(); val hits = shown.picks.count { it in drawn }
                    kenoBlower(here, blow.value, tick, if (busy) Keno.DRAWN - revealed else Keno.DRAWN, ink)
                    kenoPays(here, now.picks.size, if (busy || shown.shown) hits else -1, ink)
                    kenoRack(here, shown.drawn.take(revealed), shown.picks, ink)
                    for (n in 1..Keno.BALLS) { val r = here.cell(n); val lit = n in drawn; val picked = n in now.picks
                        val fresh = if (busy && lit) { val i = shown.drawn.indexOf(n); ((t - i * KenoGap - KenoFlight) / .3f).coerceIn(0f, 1f) } else 1f
                        kenoCell(r, n, picked, lit, fresh, here.dp, ink) }
                    if (busy) for (i in 0 until Keno.DRAWN) { val k = (t - i * KenoGap) / KenoFlight; if (k in 0f..1f) { val n = shown.drawn[i]; drawChanceBall(here.flight(i, k), here.ballR * (1.9f - .9f * k), kenoColour(n), n, ink, k) } }
                }
                if (!busy && now.picks.isEmpty()) TablePill(here.board.center, "Tap up to 10 numbers", density)
                else if (!busy && view.shown && view.picks == now.picks) {
                    val s = view; val money = if (s.won > s.staked) "You win ${grouped(s.won - s.staked)}" else if (s.won > 0) "${grouped(s.won)} back" else "No win this time"
                    TablePill(here.rack.center, "${s.hits} of ${s.picks.size} hit · $money", density, if (s.won > s.staked) Color(0xFF2E9E5B) else null, big = s.won > s.staked)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== DRAWING ====================

/** What never moves: the board's frame and the rack's channel. */
private fun DrawScope.kenoStill(p: KenoPlan, ink: TextMeasurer) {
    val dp = p.dp; val b = p.board.inflate(4 * dp)
    drawRoundRect(Color.Black.copy(alpha = .30f), b.topLeft + Offset(0f, 3 * dp), b.size, CornerRadius(12 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A2150), Color(0xFF1C0E2A)), b.top, b.bottom), b.topLeft, b.size, CornerRadius(12 * dp))
    drawRoundRect(KenoGold.copy(alpha = .7f), b.topLeft, b.size, CornerRadius(12 * dp), style = Stroke(1.5f * dp))
    val r = p.rack; drawRoundRect(Color.Black.copy(alpha = .34f), r.topLeft, r.size, CornerRadius(r.height / 3)); drawRoundRect(KenoGold.copy(alpha = .55f), r.topLeft, r.size, CornerRadius(r.height / 3), style = Stroke(dp))
    for (i in 0 until Keno.DRAWN) drawCircle(Color.Black.copy(alpha = .35f), p.ballR * .86f, p.slot(i))
    val pr = p.pays; drawRoundRect(Color.Black.copy(alpha = .30f), pr.topLeft, pr.size, CornerRadius(14 * dp)); drawRoundRect(KenoGold.copy(alpha = .6f), pr.topLeft, pr.size, CornerRadius(14 * dp), style = Stroke(dp))
    // The tube from the blower's mouth.
    val m = p.mouth; drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8C6A2A), Color(0xFFF3D58A), Color(0xFF8C6A2A)), m.x - p.globeR * .3f, m.x + p.globeR * .3f), Offset(m.x - p.globeR * .3f, m.y - p.globeR * .16f), Size(p.globeR * .6f, p.globeR * .24f), CornerRadius(p.globeR * .08f))
    // The stand under the globe.
    val foot = p.globe + Offset(0f, p.globeR * .92f)
    drawPath(Path().apply { moveTo(foot.x - p.globeR * .5f, foot.y + p.globeR * .28f); lineTo(foot.x - p.globeR * .28f, foot.y - p.globeR * .05f); lineTo(foot.x + p.globeR * .28f, foot.y - p.globeR * .05f); lineTo(foot.x + p.globeR * .5f, foot.y + p.globeR * .28f); close() },
        Brush.horizontalGradient(listOf(Color(0xFF7A5420), Color(0xFFF3D58A), Color(0xFF9C6A22), Color(0xFF5A3A12)), foot.x - p.globeR * .5f, foot.x + p.globeR * .5f))
}

/** The glass globe: [n] balls heaped at the bottom, swirling as [blow] rises. */
private fun DrawScope.kenoBlower(p: KenoPlan, blow: Float, tick: Float, n: Int, ink: TextMeasurer) {
    val c = p.globe; val R = p.globeR; val br = R * .17f
    drawCircle(Color.Black.copy(alpha = .3f), R * 1.02f, c + Offset(R * .04f, R * .08f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6A4A9A).copy(alpha = .55f), Color(0xFF1B0E30).copy(alpha = .85f)), c, R), R, c)
    val inside = Path().apply { addOval(Rect(c, R * .96f)) }
    clipPath(inside) {
        val count = n.coerceIn(0, 22)
        for (i in 0 until count) {
            val row = when { i < 6 -> 0; i < 11 -> 1; i < 15 -> 2; i < 18 -> 3; else -> 4 }; val inRow = listOf(0, 6, 11, 15, 18)[row]; val many = listOf(6, 5, 4, 3, 4)[row]
            val heap = Offset(c.x + ((i - inRow) - (many - 1) / 2f) * br * 2.02f, c.y + R * .80f - br - row * br * 1.72f)
            val a = tick * (1.6f + (i % 5) * .37f) + i * 1.7f; val b = tick * (1.25f + (i % 7) * .29f) + i * 2.3f
            val fly = c + Offset(sin(a) * R * .62f, cos(b) * R * .6f)
            val at = heap + (fly - heap) * blow
            drawChanceBall(at, br, KenoBallColours[i % 8], 1 + (i * 37) % 80, ink, ((a / 3f) % 1f + 1f) % 1f, shadow = false)
        }
    }
    // Glass: rim, reflection, a bright window of light.
    drawCircle(Color.White.copy(alpha = .55f), R, c, style = Stroke(R * .035f))
    drawArc(Color.White.copy(alpha = .5f), 200f, 70f, false, c - Offset(R * .8f, R * .8f), Size(R * 1.6f, R * 1.6f), style = Stroke(R * .07f, cap = StrokeCap.Round))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c + Offset(R * .35f, -R * .45f), R * .3f), c + Offset(R * .12f, -R * .62f), Size(R * .46f, R * .3f))
}

/** The pay table for the number of picks, the row of the hits lit. */
private fun DrawScope.kenoPays(p: KenoPlan, spots: Int, hits: Int, ink: TextMeasurer) {
    val r = p.pays; val dp = p.dp; val pad = 8 * dp
    if (spots == 0) {
        chanceWords("Pay table", Offset(r.center.x, r.top + r.height * .3f), chanceFit("Pay table", 17 * dp, r.width - 2 * pad, ink), KenoGold, ink)
        val l = "Pick 1 to 10 numbers"; chanceWords(l, Offset(r.center.x, r.top + r.height * .55f), chanceFit(l, 13 * dp, r.width - 2 * pad, ink, FontWeight.Bold), Color.White, ink, FontWeight.Bold)
        val m = "Top prize 100,000 times"; chanceWords(m, Offset(r.center.x, r.top + r.height * .75f), chanceFit(m, 13 * dp, r.width - 2 * pad, ink, FontWeight.Bold), Color.White.copy(alpha = .75f), ink, FontWeight.Bold)
        return
    }
    val rows = Keno.Pays.getValue(spots).entries.sortedByDescending { it.key }
    val head = "$spots picked · returns ${((Keno.returns(spots) * 1000).roundToInt() / 10.0)}%"
    val headH = minOf(22 * dp, r.height * .2f); chanceWords(head, Offset(r.center.x, r.top + headH * .7f), chanceFit(head, minOf(13 * dp, headH * .7f), r.width - 2 * pad, ink, FontWeight.Bold), KenoGold, ink, FontWeight.Bold)
    val top = r.top + headH + 2 * dp; val rowH = minOf((r.bottom - pad * .5f - top) / rows.size, 24 * dp); val cap = minOf(rowH * .62f, 15 * dp)
    rows.forEachIndexed { i, (h, _) ->
        val y = top + rowH * i; val on = h == hits; val row = Rect(r.left + pad * .6f, y, r.right - pad * .6f, y + rowH)
        if (on) { drawRoundRect(KenoGold, row.topLeft, row.size, CornerRadius(rowH / 2)); }
        val col = if (on) KenoInk else Color.White
        sideWordsK("$h hit" + if (h == 1) "" else "s", Offset(row.left + 8 * dp, row.center.y), cap, col, ink)
        sideWordsK("× " + Keno.times(spots, h), Offset(row.right - 8 * dp, row.center.y), cap, if (on) KenoInk else KenoGold, ink, right = true)
    }
}

private fun DrawScope.sideWordsK(text: String, at: Offset, cap: Float, color: Color, ink: TextMeasurer, right: Boolean = false) = sideWords(text, at, cap, color, ink, right, FontWeight.Black)

/** Drawn balls in the order they came, picked ones with a gold ring. */
private fun DrawScope.kenoRack(p: KenoPlan, balls: List<Int>, picks: List<Int>, ink: TextMeasurer) {
    balls.forEachIndexed { i, n -> val c = p.slot(i); if (n in picks) drawCircle(KenoGold, p.ballR * 1.08f, c); drawChanceBall(c, p.ballR * .94f, kenoColour(n), n, ink, shadow = false) }
}

/** One number on the board: an ivory tile; lit amber when drawn, ringed in red crayon when picked, a star when both. */
private fun DrawScope.kenoCell(r0: Rect, n: Int, picked: Boolean, lit: Boolean, fresh: Float, dp: Float, ink: TextMeasurer) {
    val g = minOf(r0.width, r0.height) * .07f; val pop = if (lit && fresh < 1f) 1f + .18f * sin(fresh * PI.toFloat()) else 1f
    val hw = (r0.width / 2 - g) * pop; val hh = (r0.height / 2 - g) * pop; val r = Rect(r0.center.x - hw, r0.center.y - hh, r0.center.x + hw, r0.center.y + hh); val round = CornerRadius(minOf(r.width, r.height) * .22f)
    val face = if (lit) listOf(Color(0xFFFFE9A6), Color(0xFFF5B23A)) else listOf(Color(0xFFFFFBF2), Color(0xFFE8DCC8))
    drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft + Offset(0f, g * .7f), r.size, round)
    drawRoundRect(Brush.verticalGradient(face, r.top, r.bottom), r.topLeft, r.size, round)
    drawRoundRect(Color.White.copy(alpha = .7f), r.topLeft + Offset(r.width * .12f, r.height * .08f), Size(r.width * .76f, r.height * .16f), CornerRadius(r.height * .08f))
    if (lit && picked) { drawRoundRect(Color(0xFFFFF4C8).copy(alpha = .9f * fresh), r.topLeft, r.size, round, blendMode = BlendMode.Screen); drawRoundRect(Color(0xFF2E9E5B), r.topLeft, r.size, round, style = Stroke(2.4f * dp)) }
    chanceWords("$n", r.center, minOf(r.height * .48f, r.width * .44f), if (lit) Color(0xFF5A2A06) else KenoInk, ink)
    if (picked) rotate(-12f, r.center) {
        val o = Rect(r.center.x - r.width * .44f, r.center.y - r.height * .40f, r.center.x + r.width * .44f, r.center.y + r.height * .40f)
        drawOval(KenoCrayon.copy(alpha = .9f), o.topLeft, o.size, style = Stroke(2.2f * dp, cap = StrokeCap.Round))
        drawArc(KenoCrayon.copy(alpha = .6f), -40f, 80f, false, o.topLeft + Offset(dp, -dp), o.size, style = Stroke(1.4f * dp, cap = StrokeCap.Round))
    }
    if (lit && picked) kenoStar(Offset(r.right - r.width * .16f, r.top + r.height * .2f), minOf(r.width, r.height) * .16f * fresh)
}

private fun DrawScope.kenoStar(c: Offset, r: Float) {
    if (r <= .5f) return
    val path = Path().apply { for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val d = if (i % 2 == 0) r else r * .45f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(path, Color(0xFF8A4A00).copy(alpha = .5f), style = Stroke(r * .25f)); drawPath(path, KenoGold)
}

private fun kenoWords(view: KenoState, now: KenoState) = buildString {
    append("Keno board. ${view.chips} chips. ")
    if (now.picks.isEmpty()) append("No numbers picked. ") else append("Picked: ${now.picks.sorted().joinToString()}. ")
    if (view.shown) append("Drawn: ${view.drawn.joinToString()}. ${view.hits} hits, paid ${view.won}.")
}

// ==================== HOW TO PLAY ====================

private fun kenoEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.kenoGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7446AE), Color(0xFF2C1250)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.kenoMiniBoard(t: Float, picks: List<Int>, drawn: List<Int>, from: Float, ink: TextMeasurer) {
    val w = size.width * .86f; val cw = w / 10f; val ch = cw * .82f; val left = (size.width - w) / 2; val top = size.height * .30f
    for (n in 1..40) { val r = Rect(left + ((n - 1) % 10) * cw, top + ((n - 1) / 10) * ch, left + ((n - 1) % 10 + 1) * cw, top + ((n - 1) / 10 + 1) * ch)
        val pi = picks.indexOf(n); val di = drawn.indexOf(n); val lit = di >= 0 && t > from + di * .2f; kenoCell(r, n, pi >= 0 && t > .3f + pi * .25f, lit, 1f, size.width / 360f, ink) }
}

internal val KenoGuide = listOf(
    GuidePage("Pick up to ten", "Tap 1 to 10 numbers on the board, or let Quick choose for you.", 3.4f) { t, ink ->
        kenoGuideCloth(); kenoMiniBoard(t, listOf(7, 12, 23, 31, 38), emptyList(), 9f, ink)
    },
    GuidePage("Twenty balls come out", "The blower draws 20 of the 80 numbers, one at a time. Your numbers that come up are hits.", 4f) { t, ink ->
        kenoGuideCloth(); val n = (t / .2f).toInt().coerceAtMost(8)
        kenoMiniBoard(t, listOf(7, 12, 23, 31, 38), listOf(3, 12, 19, 23, 27, 35, 38, 40), .2f, ink)
        for (i in 0 until n) { val b = listOf(3, 12, 19, 23, 27, 35, 38, 40)[i]; drawChanceBall(Offset(size.width * (.12f + i * .108f), size.height * .16f), size.width * .045f, kenoColour(b), b, ink) }
    },
    GuidePage("Hits pay by the table", "The more of your numbers come up, the more you win. The table shows every prize and the return.", 3.4f) { t, ink ->
        kenoGuideCloth(); val rows = listOf("5 hits" to "× 500", "4 hits" to "× 15", "3 hits" to "× 2", "2 hits" to "× 1"); val on = ((t * 1.3f).toInt()) % 4
        rows.forEachIndexed { i, (a, b) -> val y = size.height * (.22f + i * .17f); val row = Rect(size.width * .14f, y - size.height * .065f, size.width * .86f, y + size.height * .065f)
            if (i == 3 - on) drawRoundRect(KenoGold, row.topLeft, row.size, CornerRadius(row.height / 2))
            sideWords(a, Offset(row.left + size.width * .05f, y), size.width * .06f, if (i == 3 - on) KenoInk else Color.White, ink, weight = FontWeight.Black); sideWords(b, Offset(row.right - size.width * .05f, y), size.width * .06f, if (i == 3 - on) KenoInk else KenoGold, ink, true, FontWeight.Black) }
    },
    GuidePage("Let it run", "Auto plays draw after draw with the same numbers until you stop it.", 3.2f) { t, ink ->
        kenoGuideCloth(); val k = (t % 1.6f) / 1.6f; val n = (k * 12).toInt()
        for (i in 0 until n) { val b = 1 + (i * 29 + (t / 1.6f).toInt() * 13) % 80; drawChanceBall(Offset(size.width * (.1f + (i % 6) * .16f), size.height * (.32f + (i / 6) * .22f)), size.width * .06f, kenoColour(b), b, ink) }
        chanceWords("Auto", Offset(size.width / 2, size.height * .82f), size.width * .08f, KenoGold, ink)
    }
)

/** A glass blower with balls, two out in front. */
internal fun DrawScope.kenoCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = center + Offset(0f, -u * .05f); val R = u * .3f
    drawWinGlow(c, u * .48f, .6f, KenoGold)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6A4A9A).copy(alpha = .6f), Color(0xFF1B0E30).copy(alpha = .9f)), c, R), R, c)
    for (i in 0 until 9) drawChanceBall(c + Offset(sin(i * 2.1f) * R * .55f, cos(i * 1.7f) * R * .5f), R * .2f, KenoBallColours[i % 8], 7 + i * 9, ink, shadow = false)
    drawCircle(Color.White.copy(alpha = .55f), R, c, style = Stroke(R * .04f)); drawArc(Color.White.copy(alpha = .5f), 200f, 70f, false, c - Offset(R * .8f, R * .8f), Size(R * 1.6f, R * 1.6f), style = Stroke(R * .08f, cap = StrokeCap.Round))
    drawChanceBall(c + Offset(-u * .2f, u * .3f), u * .1f, KenoBallColours[0], 7, ink); drawChanceBall(c + Offset(u * .18f, u * .32f), u * .1f, KenoBallColours[4], 42, ink)
}
