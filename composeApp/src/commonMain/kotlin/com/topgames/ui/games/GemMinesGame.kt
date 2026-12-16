package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.GridOn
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun GemMinesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GemMinesTable(game, state, store, endless) }
}

private val GemGold = Color(0xFFFFD36A)
private val GemGreen = Color(0xFF2ED18A)
private val GemBlast = Color(0xFFFF7A2E)

internal val GemMinesCloth = ChanceCloth(
    Color(0xFF3B4A68) to Color(0xFF151C2E), Color(0xFF252F47) to Color(0xFF080B14), ChanceRim.CHROME,
    Color(0xFFE6EBF2) to Color(0xFF7D8796), Color(0xFF9AA3B0) to Color(0xFF3A414C), Color(0xFFB8E8FF), 79
)

/** The meter (multiplier, next step, ladder) on top or at the left; the 5 by 5 field below or at the right. */
private class GemPlan(val size: Size, d: Density) {
    val dp: Float; val meter: Rect; val ladder: Rect; val field: Rect; val cell: Float; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val a = chanceInner(size, 12.dp.toPx()).deflate(12.dp.toPx()); val g = 10.dp.toPx(); flat = size.height < size.width * .92f
            if (!flat) {
                val band = minOf(a.height * .26f, 150.dp.toPx()); meter = Rect(a.left, a.top, a.right, a.top + band * .56f); ladder = Rect(a.left, meter.bottom + g * .6f, a.right, a.top + band)
                val side = minOf(a.width, a.bottom - ladder.bottom - g); field = Rect(a.center.x - side / 2, ladder.bottom + g + (a.bottom - ladder.bottom - g - side) / 2, a.center.x + side / 2, ladder.bottom + g + (a.bottom - ladder.bottom - g - side) / 2 + side)
            } else {
                val side = minOf(a.height, a.width * .62f); field = Rect(a.right - side, a.center.y - side / 2, a.right, a.center.y + side / 2)
                val col = Rect(a.left, a.top, field.left - g * 1.4f, a.bottom); meter = Rect(col.left, col.top, col.right, col.top + col.height * .48f); ladder = Rect(col.left, meter.bottom + g, col.right, col.bottom)
            }
            cell = field.width / 5f
        }
    }
    fun box(i: Int): Rect { val x = field.left + (i % 5) * cell; val y = field.top + (i / 5) * cell; return Rect(x, y, x + cell, y + cell) }
    fun cellAt(p: Offset): Int? { if (!field.contains(p)) return null; return ((p.y - field.top) / cell).toInt().coerceIn(0, 4) * 5 + ((p.x - field.left) / cell).toInt().coerceIn(0, 4) }
}

@Composable
private fun GemMinesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GemMinesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !GemMines.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: GemMines.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val flips = remember(session) { List(GemMines.CELLS) { i -> Animatable(if (i in now.open || (!now.live && now.bombs.isNotEmpty())) 1f else 0f) } }
    val boom = remember(session) { Animatable(if (now.blast >= 0) 1f else 0f) }; val rise = remember(session) { Animatable(1f) }
    var busy by remember(session) { mutableStateOf(false) }; var editing by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }
    var plan by remember(session) { mutableStateOf<GemPlan?>(null) }; val goal = GemMines.goal(level)

    suspend fun finish(s: GemMinesState) { if (endless) store.updateVaultBestScore(game, s.best); if (GemMines.reached(s)) { auto = false; tablePause(1100); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", GemMines.stars(s)) } }
    suspend fun cashed(s: GemMinesState) {
        val p = plan ?: return; store.playClip("marimba_win_note.wav", minOf(12, 2 + s.open.size), .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        for (k in 0..3) sparks.fly(p.meter.center, Offset(p.size.width / 2, p.size.height + 40 * p.dp), .55f, k * .07f, -.15f, { if (k < 2) store.playChipClink() }) { q, _ -> drawChipPile(q, p.cell * .2f, s.paid, ink, 4) }
        sparks.say("+${grouped(s.paid - s.stake)}", p.meter.center, GemGold, s.paid >= s.stake * 5)
        for (i in s.bombs) scope.launch { flips[i].animateTo(1f, tween(300)) }
        tablePause(500); for (i in 0 until GemMines.CELLS) if (i !in s.open && i !in s.bombs) scope.launch { flips[i].animateTo(1f, tween(300)) }
        finish(s)
    }
    suspend fun blasted(s: GemMinesState, i: Int) {
        val p = plan; store.playClip("castle_blast.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        boom.snapTo(0f); scope.launch { boom.animateTo(1f, tween(700, easing = LinearEasing)) }
        if (p != null) { val c = p.box(i).center; sparks.burst(c, GemBlast, p.cell * 1.1f, 16, 1.3f); sparks.burst(c, GemGold, p.cell * .7f, 10, .9f) }
        tablePause(420); store.playClip("crowd_ooh.wav", 0, .22f)
        val rest = (0 until GemMines.CELLS).filter { flips[it].value < 1f }.sortedBy { j -> val dx = j % 5 - i % 5; val dy = j / 5 - i / 5; dx * dx + dy * dy }
        rest.forEachIndexed { k, j -> scope.launch { tablePause(k * 22f); flips[j].animateTo(1f, tween(260)) } }
        tablePause(rest.size * 22f + 300); finish(s)
    }
    fun dig(i: Int) {
        if (busy || finished) return
        if (!now.live) { if (editing) { val n = GemMines.togglePattern(now, i); if (n.pattern != now.pattern) store.playClip("board_place_1.wav", if (i in n.pattern) 3 else -3, .5f); now = n }; return }
        if (!GemMines.canDig(now, i)) return
        val next = GemMines.dig(now, i); now = next; busy = true
        scope.launch {
            store.playClip("board_place_3.wav", 0, .35f); flips[i].animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            if (next.blast == i) blasted(next, i)
            else { store.playClip("arcade_gem.wav", minOf(12, next.open.size), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                plan?.let { p -> sparks.burst(p.box(i).center, GemGreen, p.cell * .5f, 8, .7f) }; rise.snapTo(0f); scope.launch { rise.animateTo(1f, tween(380)) }
                if (!next.live) cashed(next) }
            busy = false
        }
    }
    fun begin(): Boolean {
        if (busy || finished || now.live) return false
        val next = GemMines.start(now); if (next.lent) store.showToast("The house lends you ${GemMines.LOAN} more chips."); editing = false
        scope.launch { for (f in flips) f.snapTo(0f); boom.snapTo(0f) }; now = next; store.playChipClink(); store.playClip("board_place_2.wav", 0, .4f); return true
    }
    fun cash() {
        if (busy || !GemMines.canCash(now)) return
        val next = GemMines.cashOut(now); now = next; busy = true; scope.launch { cashed(next); busy = false }
    }
    fun go() { if (auto) { auto = false; return }; if (now.live) { if (GemMines.canCash(now)) cash() else store.showToast("Tap a tile to dig") } else begin() }

    // Autoplay: dig the pattern in order, cash out, breathe, again, until stopped.
    LaunchedEffect(session, auto) {
        while (auto && !finished) {
            if (now.pattern.isEmpty()) { auto = false; break }
            while (busy) tablePause(50)
            if (!begin()) break
            for (i in now.pattern) { tablePause(280); dig(i); while (busy) tablePause(40); if (!now.live) break }
            if (now.live) { cash(); while (busy) tablePause(40) }
            tablePause(900)
        }
    }

    val gems = now.open.size; val live = now.live
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (now.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(now.chips), "mines" to "${now.mines}"), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(GemMines.Chips, now.bet, { it <= maxOf(now.chips, 1) || live }, ink, t, if (wide) 38.dp else 44.dp) { c -> if (!live) { store.playChipClink(); now = GemMines.bet(now, c) } } }
                    val label = when { auto -> "Stop"; live && gems > 0 -> "Cash ${grouped(GemMines.payout(now.stake, now.mines, gems))}"; live -> "Digging"; else -> "Play" }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(label, t, quiet = !auto && (busy || (live && gems == 0)), height = 50.dp) { go() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(128.dp)) }
                }
                val mines: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Diamond, "Mines", ready = !live && !auto) { val c = GemMines.MineChoices; now = GemMines.setMines(now, c[(c.indexOf(now.mines) + 1) % c.size]); scope.launch { for (f in flips) f.snapTo(0f); boom.snapTo(0f) }; store.playClip("board_place_1.wav", 0, .5f) } }
                val pattern: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.GridOn, if (editing) "Done" else "Pattern", active = editing, ready = !live && !auto) { editing = !editing; store.playTap(); if (editing) { scope.launch { for (f in flips) f.snapTo(0f); boom.snapTo(0f) }; now = now.copy(blast = -1, open = emptyList(), bombs = emptyList()); store.showToast("Tap the tiles autoplay should dig") } } }
                val repeat: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, "Auto", active = auto, ready = auto || (now.pattern.isNotEmpty() && !live)) { store.playTap(); editing = false; auto = !auto } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !live && !auto) }
                ToolGrid(Modifier.fillMaxWidth(), false, mines, pattern, repeat, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { GemPlan(area, density) }
            SideEffect { plan = here }
            ChanceFelt(GemMinesCloth, Modifier.fillMaxSize().graphicsLayer())
            Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache { onDrawBehind { gemFrame(here) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = gemWords(now) }.arcadeKeys { k, down -> if (down && (k == Key.Spacebar || k == Key.Enter)) { go(); true } else false }
                .pointerInput(here) { detectTapGestures { p -> here.cellAt(p)?.let { dig(it) } } }) {
                Canvas(Modifier.fillMaxSize()) {
                    val b = boom.value; val shake = if (b in 0.01f..0.5f) Offset(sin(b * 80f) * here.cell * .06f * (1 - b * 2), cos(b * 63f) * here.cell * .04f * (1 - b * 2)) else Offset.Zero
                    gemMeter(here, now, rise.value, ink)
                    translate(shake.x, shake.y) {
                        for (i in 0 until GemMines.CELLS) {
                            val r = here.box(i); val f = flips[i].value; val bomb = i in now.bombs; val dug = i in now.open
                            val shown = f > 0f && (dug || i == now.blast || !now.live); val faint = !dug && i != now.blast
                            gemCell(r, f, if (!shown) 0 else if (bomb) 2 else 1, faint, i == now.blast, b, here.dp)
                            val order = now.pattern.indexOf(i); if (order >= 0 && f < .5f) gemMark(r, order + 1, editing, ink)
                        }
                    }
                    if (b in 0f..0.99f && now.blast >= 0) { val c = here.box(now.blast).center + shake; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f * (1 - b)), GemBlast.copy(alpha = .6f * (1 - b)), Color.Transparent), c, here.cell * (.4f + 2.2f * b)), here.cell * (.4f + 2.2f * b), c, blendMode = BlendMode.Screen) }
                }
                val result = !now.live && now.bombs.isNotEmpty() && !busy && !editing
                if (result) {
                    val text = if (now.blast >= 0) "Boom! ${grouped(now.stake)} lost" else "Cashed out ${grouped(now.paid)} · ×${GemMines.label(GemMines.times(now.mines, now.open.size))}"
                    TablePill(here.ladder.center, text, density, if (now.blast < 0) Color(0xFF2E9E5B) else null, big = now.blast < 0)
                } else if (!now.live && !editing && !auto) TablePill(here.field.center, "Press Play, then dig for gems", density)
                else if (editing) TablePill(Offset(here.field.center.x, here.field.bottom - here.cell * .5f), "${now.pattern.size} tiles in the pattern", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== DRAWING ====================

/** The steel frame the 25 tiles sit in, and the meter's dark glass. */
private fun DrawScope.gemFrame(p: GemPlan) {
    val dp = p.dp; val f = p.field.inflate(6 * dp)
    drawRoundRect(Color.Black.copy(alpha = .35f), f.topLeft + Offset(0f, 4 * dp), f.size, CornerRadius(16 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1A2234), Color(0xFF0A0E18)), f.top, f.bottom), f.topLeft, f.size, CornerRadius(16 * dp))
    drawRoundRect(Color(0xFFB8E8FF).copy(alpha = .35f), f.topLeft, f.size, CornerRadius(16 * dp), style = Stroke(1.5f * dp))
    for (r in listOf(p.meter, p.ladder)) { drawRoundRect(Color.Black.copy(alpha = .32f), r.topLeft, r.size, CornerRadius(14 * dp)); drawRoundRect(Color(0xFFB8E8FF).copy(alpha = .3f), r.topLeft, r.size, CornerRadius(14 * dp), style = Stroke(dp)) }
}

/** The multiplier now, the win, the next step and its chance; the ladder of the steps ahead. */
private fun DrawScope.gemMeter(p: GemPlan, s: GemMinesState, rise: Float, ink: TextMeasurer) {
    val m = p.meter; val dp = p.dp; val k = s.open.size; val x = GemMines.times(s.mines, k)
    val over = !s.live && s.bombs.isNotEmpty(); val lost = over && s.blast >= 0
    val big = if (lost) "Boom" else "×" + GemMines.label(x); val pad = 10 * dp
    val cap = chanceFit(big, minOf(m.height * .42f, 40 * dp), m.width * .5f - pad, ink)
    val pop = 1f + .12f * sin(rise * PI.toFloat())
    scale(pop, Offset(m.left + m.width * .27f, m.top + m.height * .42f)) { chanceWords(big, Offset(m.left + m.width * .27f, m.top + m.height * .42f), cap, if (lost) GemBlast else if (k > 0) GemGold else Color.White.copy(alpha = .8f), ink) }
    val sub = if (s.live && k > 0) "Win ${grouped(GemMines.payout(s.stake, s.mines, k))}" else if (lost) "${grouped(s.stake)} lost" else if (over) "Paid ${grouped(s.paid)}" else "${s.mines} mines · edge 1%"
    chanceWords(sub, Offset(m.left + m.width * .27f, m.top + m.height * .8f), chanceFit(sub, minOf(13 * dp, m.height * .18f), m.width * .5f - pad, ink, FontWeight.Bold), Color.White, ink, FontWeight.Bold)
    val kk = if (over) 0 else k; val safe = GemMines.CELLS - s.mines - kk
    val nx = if (over) "First gem ×" + GemMines.label(GemMines.times(s.mines, 1)) else if (safe > 0) "Next ×" + GemMines.label(GemMines.times(s.mines, k + 1)) else "All gems found"
    chanceWords(nx, Offset(m.left + m.width * .74f, m.top + m.height * .38f), chanceFit(nx, minOf(15 * dp, m.height * .22f), m.width * .46f - pad, ink), GemGreen, ink)
    val ch = if (safe > 0) "${(GemMines.safe(s.mines, kk) * 100).toInt()}% safe" else ""
    if (ch.isNotEmpty()) chanceWords(ch, Offset(m.left + m.width * .74f, m.top + m.height * .7f), chanceFit(ch, minOf(13 * dp, m.height * .2f), m.width * .46f - pad, ink, FontWeight.Bold), Color.White.copy(alpha = .85f), ink, FontWeight.Bold)
    drawLine(Color.White.copy(alpha = .15f), Offset(m.left + m.width * .52f, m.top + m.height * .18f), Offset(m.left + m.width * .52f, m.bottom - m.height * .18f), dp)
    // The ladder: the steps around the one you are on.
    val l = p.ladder; val most = GemMines.CELLS - s.mines; val n = 5
    if (p.flat) {
        val first = (k - 1).coerceIn(1, maxOf(1, most - n + 1)); val h = (l.height - 2 * pad) / n
        for (j in 0 until n) { val step = first + j; if (step > most) break; val r = Rect(l.left + pad, l.top + pad + j * h + 2 * dp, l.right - pad, l.top + pad + (j + 1) * h - 2 * dp); gemRung(r, step, s, ink, dp) }
    } else {
        val first = (k - 1).coerceIn(1, maxOf(1, most - n + 1)); val w = (l.width - 2 * pad) / n
        for (j in 0 until n) { val step = first + j; if (step > most) break; val r = Rect(l.left + pad + j * w + 3 * dp, l.top + 6 * dp, l.left + pad + (j + 1) * w - 3 * dp, l.bottom - 6 * dp); gemRung(r, step, s, ink, dp) }
    }
}

private fun DrawScope.gemRung(r: Rect, step: Int, s: GemMinesState, ink: TextMeasurer, dp: Float) {
    val k = s.open.size; val here = step == k && k > 0; val next = step == k + 1 && s.live; val past = step < k
    val round = CornerRadius(minOf(r.height, r.width) * .3f)
    drawRoundRect(when { here -> GemGold; next -> GemGreen.copy(alpha = .28f); past -> Color.White.copy(alpha = .12f); else -> Color.White.copy(alpha = .06f) }, r.topLeft, r.size, round)
    if (next) drawRoundRect(GemGreen, r.topLeft, r.size, round, style = Stroke(1.5f * dp))
    val col = if (here) Color(0xFF2A1E05) else Color.White
    val t = "×" + GemMines.label(GemMines.times(s.mines, step)); val g = "$step gem" + if (step == 1) "" else "s"
    if (r.width > r.height * 2.2f) { sideWords(g, Offset(r.left + 10 * dp, r.center.y), minOf(14 * dp, r.height * .42f), col.copy(alpha = .8f), ink); sideWords(t, Offset(r.right - 10 * dp, r.center.y), minOf(16 * dp, r.height * .48f), col, ink, true, FontWeight.Black) }
    else { chanceWords(t, Offset(r.center.x, r.top + r.height * .4f), chanceFit(t, minOf(14 * dp, r.height * .3f), r.width * .88f, ink), col, ink); chanceWords(g, Offset(r.center.x, r.top + r.height * .75f), chanceFit(g, minOf(12 * dp, r.height * .26f), r.width * .88f, ink, FontWeight.Bold), col.copy(alpha = .75f), ink, FontWeight.Bold) }
}

/** One tile: a stone slab that lifts away ([f] 0..1) to show a pit with a gem (what 1) or a mine (what 2). */
private fun DrawScope.gemCell(box: Rect, f: Float, what: Int, faint: Boolean, blasted: Boolean, boom: Float, dp: Float) {
    val g = box.width * .06f; val r = box.deflate(g); val round = CornerRadius(r.width * .16f)
    // The pit under the slab.
    drawRoundRect(Color(0xFF070A12), r.topLeft, r.size, round)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .7f), Color.Transparent), r.top, r.top + r.height * .35f), r.topLeft, r.size, round)
    if (f > 0f && what != 0) {
        val a = if (faint) .42f else 1f; val k = ((f - .3f) / .7f).coerceIn(0f, 1f); val c = r.center
        if (what == 1) { if (!faint) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(GemGreen.copy(alpha = .45f), Color.Transparent), c, r.width * .55f), r.width * .55f, c); gemStone(c, r.width * .34f * (.6f + .4f * k), a * k) }
        else { if (blasted) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(GemBlast.copy(alpha = .55f), Color.Transparent), c, r.width * .6f), r.width * .6f, c); gemBomb(c, r.width * .3f * (.6f + .4f * k), a * k, if (blasted) boom else 1f) }
    }
    // The slab, lifting and tipping away.
    if (f < 1f) {
        val lift = f; val s = 1f + .12f * lift; val o = Offset(0f, -r.height * .25f * lift)
        translate(o.x, o.y) { scale(s, r.center) { rotate(lift * 14f, r.center) {
            val alpha = 1f - lift
            drawRoundRect(Color.Black.copy(alpha = .4f * alpha), r.topLeft + Offset(0f, r.height * .06f + lift * r.height * .2f), r.size, round)
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF7B8BA8), Color(0xFF4A5874), Color(0xFF323D55)), r.topLeft, r.bottomRight), r.topLeft, r.size, round, alpha = alpha)
            val top = r.deflate(r.width * .08f); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8D9CB8), Color(0xFF56647F)), top.top, top.bottom), top.topLeft, top.size, CornerRadius(top.width * .14f), alpha = alpha)
            drawRoundRect(Color.White.copy(alpha = .35f * alpha), top.topLeft, top.size, CornerRadius(top.width * .14f), style = Stroke(1.2f * dp))
            // A little chiselled diamond on each slab.
            val c = top.center; val q = top.width * .12f
            drawPath(Path().apply { moveTo(c.x, c.y - q); lineTo(c.x + q * .8f, c.y); lineTo(c.x, c.y + q); lineTo(c.x - q * .8f, c.y); close() }, Color(0xFF2A3348).copy(alpha = .45f * alpha))
        } } }
    }
}

/** A cut emerald seen from above: a table, crown facets in four shades, a glint. */
private fun DrawScope.gemStone(c: Offset, r: Float, alpha: Float) {
    if (alpha <= 0f) return
    val pts = (0 until 8).map { val a = PI.toFloat() / 8 + it * PI.toFloat() / 4; c + Offset(cos(a) * r, sin(a) * r * .92f) }
    val inner = pts.map { c + (it - c) * .52f }
    val shades = listOf(Color(0xFF7CF5C0), Color(0xFF3FE0A0), Color(0xFF1FB57A), Color(0xFF0E8A5A), Color(0xFF0A6B46), Color(0xFF138C5E), Color(0xFF2BC488), Color(0xFF5BEBB0))
    for (i in 0 until 8) { val j = (i + 1) % 8; drawPath(Path().apply { moveTo(pts[i].x, pts[i].y); lineTo(pts[j].x, pts[j].y); lineTo(inner[j].x, inner[j].y); lineTo(inner[i].x, inner[i].y); close() }, shades[i], alpha = alpha) }
    drawPath(Path().apply { inner.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }, Brush.linearGradient(listOf(Color(0xFFB8FFE0), Color(0xFF34D896)), inner[5], inner[1]), alpha = alpha)
    drawPath(Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }, Color(0xFF064A30).copy(alpha = alpha), style = Stroke(r * .05f))
    drawCircle(Color.White.copy(alpha = .9f * alpha), r * .1f, c + Offset(-r * .22f, -r * .25f))
}

/** A round black mine with a lit fuse; [boom] under 1 while it goes off. */
private fun DrawScope.gemBomb(c: Offset, r: Float, alpha: Float, boom: Float) {
    if (alpha <= 0f) return
    val s = if (boom < 1f) 1f + .25f * sin(boom * PI.toFloat()) else 1f
    scale(s, c) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF5A5F6E), Color(0xFF15171E)), c + Offset(-r * .3f, -r * .35f), r * 1.3f), r, c, alpha = alpha)
        drawRoundRect(Color(0xFF3A3E4A), Offset(c.x - r * .22f, c.y - r * 1.15f), Size(r * .44f, r * .3f), CornerRadius(r * .06f), alpha = alpha)
        drawArc(Color(0xFFC9A26A), 200f, 90f, false, Offset(c.x - r * .1f, c.y - r * 1.6f), Size(r * .8f, r * .8f), style = Stroke(r * .09f, cap = StrokeCap.Round), alpha = alpha)
        drawCircle(GemBlast.copy(alpha = alpha), r * .13f, c + Offset(r * .55f, -r * 1.35f)); drawCircle(Color(0xFFFFF2B0).copy(alpha = alpha), r * .06f, c + Offset(r * .55f, -r * 1.35f))
        drawCircle(Color.White.copy(alpha = .35f * alpha), r * .22f, c + Offset(-r * .35f, -r * .35f))
    }
}

/** A gold numbered marker for a tile in the autoplay pattern. */
private fun DrawScope.gemMark(r: Rect, n: Int, editing: Boolean, ink: TextMeasurer) {
    val c = Offset(r.right - r.width * .24f, r.top + r.height * .24f); val rr = r.width * .14f
    drawCircle(Color.Black.copy(alpha = .35f), rr, c + Offset(0f, rr * .15f)); drawCircle(GemGold.copy(alpha = if (editing) 1f else .8f), rr, c)
    chanceWords("$n", c, rr * 1.1f, Color(0xFF2A1E05), ink)
}

private fun gemWords(s: GemMinesState) = buildString {
    append("Gem mines. ${s.chips} chips, ${s.mines} mines. ")
    if (s.live) append("${s.open.size} gems found, multiplier ${GemMines.label(GemMines.times(s.mines, s.open.size))}. ")
    else if (s.blast >= 0) append("A mine went off. ") else if (s.paid > 0) append("Cashed out ${s.paid}. ")
}

// ==================== HOW TO PLAY ====================

private fun gemEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.gemGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3B4A68), Color(0xFF151C2E)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.gemMiniField(t: Float, order: List<Int>, mine: Int, step: Float) {
    val side = minOf(size.width, size.height) * .7f; val cell = side / 5; val o = Offset((size.width - side) / 2, (size.height - side) / 2 + size.height * .04f)
    for (i in 0 until 25) { val idx = order.indexOf(i); val f = if (idx >= 0) gemEase(t, .3f + idx * step, .5f + idx * step) else 0f
        gemCell(Rect(o.x + (i % 5) * cell, o.y + (i / 5) * cell, o.x + (i % 5 + 1) * cell, o.y + (i / 5 + 1) * cell), f, if (i == mine) 2 else 1, false, i == mine, 1f, size.width / 360f) }
}

internal val GemMinesGuide = listOf(
    GuidePage("Pick a stake and mines", "Choose your chips and how many mines hide in the 25 tiles. More mines, faster growth.", 3.2f) { t, ink ->
        gemGuideCloth(); gemMiniField(t, emptyList(), -1, .3f); val m = listOf(1, 3, 8, 24)[((t * 1.2f).toInt()) % 4]
        chanceWords("$m mine" + (if (m == 1) "" else "s") + " · first gem ×" + GemMines.label(GemMines.times(m, 1)), Offset(size.width / 2, size.height * .09f), size.width * .055f, GemGold, ink)
    },
    GuidePage("Dig for gems", "Each gem you find raises the multiplier. The next step and its chance are always shown.", 3.6f) { t, _ ->
        gemGuideCloth(); gemMiniField(t, listOf(6, 12, 8, 17), -1, .5f)
    },
    GuidePage("Cash out in time", "Take your win whenever you like. Hit a mine and the stake is gone.", 3.4f) { t, _ ->
        gemGuideCloth(); gemMiniField(t, listOf(6, 12, 18), 18, .5f)
    },
    GuidePage("Set a pattern", "Mark tiles with Pattern, then Auto digs them and cashes out, round after round.", 3.2f) { t, ink ->
        gemGuideCloth(); val side = minOf(size.width, size.height) * .7f; val cell = side / 5; val o = Offset((size.width - side) / 2, (size.height - side) / 2 + size.height * .04f)
        for (i in 0 until 25) { val r = Rect(o.x + (i % 5) * cell, o.y + (i / 5) * cell, o.x + (i % 5 + 1) * cell, o.y + (i / 5 + 1) * cell); gemCell(r, 0f, 0, false, false, 1f, size.width / 360f)
            val order = listOf(0, 6, 12, 18, 24).indexOf(i); if (order >= 0 && t > .3f + order * .4f) gemMark(r, order + 1, true, ink) }
    }
)

/** An emerald on a dark slab, a mine beside it. */
internal fun DrawScope.gemMinesCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = center
    drawWinGlow(c, u * .5f, .6f, GemGreen)
    val cell = u * .28f
    for (i in 0 until 9) { val r = Rect(c.x + (i % 3 - 1.5f) * cell, c.y + (i / 3 - 1.5f) * cell, c.x + (i % 3 - .5f) * cell, c.y + (i / 3 - .5f) * cell); gemCell(r, if (i == 4 || i == 2) 1f else 0f, if (i == 2) 2 else 1, false, i == 2, 1f, u / 300f) }
    gemStone(c, u * .16f, 1f)
}
