package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowUp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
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
internal fun LuckySlotsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { LuckyMachine(game, state, store, endless) }
}

private val LuckyGold = Color(0xFFFFD45E)
private val LuckyRed = Color(0xFFE0203A)
private val LuckyDrum = Color(0xFFFFF7EA)

/** Where everything sits on the machine. */
private class LuckyPlan(val size: Size, d: Density) {
    val dp: Float; val cab: Rect; val rim: Float; val marquee: Rect; val pay: Rect; val payCols: Int; val window: Rect; val reels: List<Rect>; val cell: Float; val leds: List<Rect>
    val pivot: Offset; val leverLen: Float; val knob: Float
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height
            val leverW = (w * .11f).coerceIn(34.dp.toPx(), 58.dp.toPx())
            cab = Rect(3 * dp, 3 * dp, w - leverW - 2 * dp, h - 3 * dp); rim = 9.dp.toPx()
            val inner = cab.deflate(rim + 7 * dp); val gap = 8 * dp
            // Short tables (small phones, sideways, computers) put the pay table beside the reels.
            val side = inner.width > inner.height * .85f
            val mh = (inner.height * .13f).coerceIn(32 * dp, 72 * dp); marquee = Rect(inner.left, inner.top, inner.right, inner.top + mh)
            val lh = (inner.height * .1f).coerceIn(36 * dp, 52 * dp)
            fun windowIn(room: Rect, c: Float, rw: Float): Rect { val total = rw * 3 + gap * 1.5f; return Rect(room.center.x - total / 2, room.center.y - c * 1.5f, room.center.x + total / 2, room.center.y + c * 1.5f) }
            if (!side) {
                payCols = 2; leds = ledsIn(Rect(inner.left, inner.bottom - lh, inner.right, inner.bottom), gap)
                val rest = inner.height - mh - lh - 3 * gap; val reelW = (inner.width - gap * 1.5f) / 3; var c = reelW * .84f
                val rowH = ((rest - 3 * c - 12 * dp) / 5).coerceIn(16 * dp, 30 * dp); val payH = rowH * 5 + 12 * dp
                c = minOf(c, (rest - payH) / 3); cell = c
                pay = Rect(inner.left, marquee.bottom + gap, inner.right, marquee.bottom + gap + payH)
                val room = Rect(inner.left, pay.bottom + gap, inner.right, inner.bottom - lh - gap)
                window = windowIn(room, c, minOf(reelW, c * 1.2f))
            } else {
                payCols = 1; val col = inner.width * .36f
                val body = Rect(inner.left + col + gap, marquee.bottom + gap, inner.right, inner.bottom)
                pay = Rect(inner.left, marquee.bottom + gap, inner.left + col, inner.bottom)
                leds = ledsIn(Rect(body.left, body.bottom - lh, body.right, body.bottom), gap)
                val room = Rect(body.left, body.top, body.right, body.bottom - lh - gap)
                val reelW = (room.width - gap * 1.5f) / 3; cell = minOf(reelW * .86f, room.height / 3)
                window = windowIn(room, cell, minOf(reelW, cell * 1.2f))
            }
            val rw = (window.width - gap * 1.5f) / 3
            reels = List(3) { Rect(window.left + it * (rw + gap * .75f), window.top, window.left + it * (rw + gap * .75f) + rw, window.bottom) }
            pivot = Offset(cab.right + leverW * .42f, window.center.y + cell * .35f); leverLen = minOf(cell * 1.55f, pivot.y - cab.top - 22 * dp); knob = (leverW * .34f).coerceAtMost(17 * dp)
        }
    }
    private fun ledsIn(r: Rect, gap: Float): List<Rect> { val k = (r.width - gap * 2) / 3; return List(3) { Rect(r.left + it * (k + gap), r.top, r.left + it * (k + gap) + k, r.bottom) } }
    /** The knob at pull [a] (0 up .. 1 down): the arm swings towards you, so it shortens and the ball grows. */
    fun knobAt(a: Float): Pair<Offset, Float> { val th = a * 2.0f; return Offset(pivot.x, pivot.y - leverLen * cos(th)) to knob * (1f + .28f * sin(th)) }
}

@Composable
private fun LuckyMachine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LuckySlotsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.stops.size == 3 }
    var now by remember(session) { mutableStateOf(saved ?: LuckySlots.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val reels = remember(session) { ChanceReels(LuckySlots.Strips.map { it.size }).also { it.place(now.stops) } }
    val lever = remember(session) { Animatable(0f) }; val counted = remember(session) { Animatable(if (now.spins > 0) now.win.toFloat() else 0f) }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var party by remember(session) { mutableStateOf(false) }; val first = remember(session) { now.spins }
    var plan by remember(session) { mutableStateOf<LuckyPlan?>(null) }; val goal = LuckySlots.goal(level)
    val clock by rememberChanceClock(busy || party)

    fun spin(pulled: Boolean) {
        if (busy || finished) return
        val lent = now.loans; val next = LuckySlots.spin(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        now = next; busy = true; party = false; cheer = null
        store.playClip("chance_lever.wav", 0, if (pulled) .55f else .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            counted.snapTo(0f)
            if (!pulled) { lever.animateTo(1f, tween(150)) }
            launch { lever.animateTo(0f, spring(dampingRatio = .32f, stiffness = 260f)) }
            store.playClip("chance_reels.wav", 0, .42f)
            reels.spin(next.stops, { i -> if (quick) .32f + i * .16f else .78f + i * .42f }) { i ->
                store.playClip("chance_reel_stop.wav", i, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            view = next; busy = false
        }
    }

    // A win: the line lights, the meter counts, the lamps race; the level ends once the chips reach the goal.
    LaunchedEffect(session, view.spins) {
        val s = view; if (finished) return@LaunchedEffect
        if (endless && s.spins > first) store.updateVaultBestScore(game, s.best)
        if (s.spins > first && s.win > 0) {
            val k = s.win / s.staked.coerceAtLeast(1); val big = k >= 20
            party = true
            store.playClip("coins_in.wav", 0, if (big) .6f else .38f)
            plan?.let { p -> for (i in 0..2) if (luckyLit(s, i)) sparks.burst(p.reels[i].center, if (i % 2 == 0) LuckyGold else Color(0xFFFF7A9A), p.cell * .45f, if (big) 16 else 7, 1f) }
            haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            if (big) { cheer = if (k >= 100) "Jackpot!" else "Big win!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
            val steps = k.coerceIn(2, 16)
            launch { repeat(steps) { tablePause(70); store.playClip("marimba_win_note.wav", (it * 12 / steps).coerceAtMost(12), .3f) } }
            counted.animateTo(s.win.toFloat(), tween(steps * 70, easing = LinearEasing))
            tablePause(if (big) 1400 else 700); cheer = null; party = false
        }
        if (LuckySlots.reached(s)) { tablePause(500); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", LuckySlots.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (luckyShown(now, view, busy, counted.value).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(luckyShown(now, view, busy, counted.value)), "best win" to grouped(view.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChanceBetBar(now.bet, !busy && now.bet > ChanceBank.Bets[0], !busy && ChanceBank.raise(now.bet, now.chips) != now.bet, { store.playChipClink(); now = LuckySlots.lower(now); view = view.copy(bet = now.bet) }, { store.playChipClink(); now = LuckySlots.raise(now); view = view.copy(bet = now.bet) },
                    if (busy) "Stop" else "Spin", false, { if (busy) reels.slam() else spin(false) }, wide)
                val most: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.KeyboardDoubleArrowUp, "Max bet", ready = !busy) { store.playChipClink(); now = LuckySlots.most(now); view = view.copy(bet = now.bet) } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), false, most, fast, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { LuckyPlan(area, density) }
            SideEffect { plan = here }
            val icon = (here.cell * .9f).roundToInt().coerceAtLeast(8)
            val sprites = remember(icon, density) { ChanceSprites((icon * 1.0f).roundToInt(), icon, density, 7) { luckySymbol(it, ink) } }
            LaunchedEffect(sprites) { var more = true; while (more) withFrameNanos { more = sprites.warm() } }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = luckyWords(view, busy) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown(); val (k, kr) = here.knobAt(lever.value)
                    if ((down.position - k).getDistance() < kr * 2.6f && !busy && !finished) {
                        var a = 0f; var fired = false
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                            if (!c.pressed) break
                            a = ((c.position.y - down.position.y) / (here.leverLen * 1.3f)).coerceIn(0f, 1f); scope.launch { lever.snapTo(a) }
                            if (c.positionChange() != Offset.Zero) c.consume()
                            if (a > .62f && !fired) { fired = true; spin(true) }
                        }
                        if (!fired) { if (a < .05f) spin(false) else scope.launch { lever.animateTo(0f, spring(dampingRatio = .35f, stiffness = 300f)) } }
                    } else if (busy && here.window.inflate(12 * here.dp).contains(down.position)) reels.slam()
                }
            }) {
                reels.frame
                luckyCabinet(here, dark, clock, busy || party, ink)
                luckyPayTable(here, sprites, if (!busy && party) view.row else -1, clock, ink)
                val showWin = !busy && view.win > 0 && view.spins > first
                for (i in 0..2) drawChanceReel(reels, i, LuckySlots.Strips[i], here.reels[i], 3, sprites, LuckyDrum, { row -> row == 1 && showWin && luckyLit(view, i) }, if (showWin) .18f else 0f)
                luckyWindowFrame(here, showWin, clock)
                val shownChips = luckyShown(now, view, busy, counted.value)
                chanceLed(here.leds[0], "Chips", grouped(shownChips), ink, dp = here.dp)
                chanceLed(here.leds[1], "Bet", grouped(now.bet), ink, Color(0xFFFF8A5B), here.dp)
                chanceLed(here.leds[2], "Win", grouped(counted.value.roundToInt()), ink, Color(0xFF7CF29A), here.dp)
                luckyLever(here, lever.value)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(androidx.compose.ui.Alignment.Center)) { Cheer(cheer) }
        }
    }

    // A level won while away is counted as soon as the game opens again.
    LaunchedEffect(session) { if (LuckySlots.reached(now) && !finished && now.spins == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", LuckySlots.stars(now)) } }
}

/** The chips on show: the stake is gone while the reels run, and a win is added as the meter counts it. */
private fun luckyShown(now: LuckySlotsState, view: LuckySlotsState, busy: Boolean, counted: Float) = if (busy) now.chips - now.win else view.chips - (view.win - counted.roundToInt()).coerceAtLeast(0)

/** Is reel [i]'s symbol part of the win? Cherry wins light only the cherries. */
private fun luckyLit(s: LuckySlotsState, i: Int): Boolean {
    if (s.row < 0) return false
    val sym = LuckySlots.line(s.stops)[i]; return if (s.row >= 7) sym == LuckySlots.CHERRY else true
}

private fun luckyWords(s: LuckySlotsState, busy: Boolean) = buildString {
    append("Lucky 777 slot machine. ${s.chips} chips, bet ${s.bet}. ")
    if (busy) append("The reels are spinning.") else if (s.spins > 0) { append("The line shows ${LuckySlots.line(s.stops).joinToString { LuckySlots.Names[it] }}. "); append(if (s.win > 0) "You win ${s.win}." else "No win.") }
}

// ==================== THE MACHINE ====================

private fun DrawScope.luckyCabinet(p: LuckyPlan, dark: Boolean, t: Float, chase: Boolean, ink: TextMeasurer) {
    val c = p.cab; val round = 26 * p.dp
    // Contact shadow, then the lacquered body with chrome trim.
    for (i in 0..5) drawRoundRect(Color.Black.copy(alpha = .06f), c.topLeft + Offset(0f, i * 1.4f * p.dp), c.size, CornerRadius(round))
    val paint = if (dark) listOf(Color(0xFFB21E36), Color(0xFF6E0A1E), Color(0xFF3E0410)) else listOf(Color(0xFFF0384F), Color(0xFFC0142E), Color(0xFF7C0819))
    drawRoundRect(Brush.linearGradient(paint, c.topLeft, Offset(c.right, c.bottom)), c.topLeft, c.size, CornerRadius(round))
    drawRoundRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .18f)), c.left, c.right), c.topLeft, c.size, CornerRadius(round))
    chanceChrome(c, round, p.rim)
    // The marquee: dark glass, the name in gold, lamps all round.
    val m = p.marquee
    chanceGlass(m, 16 * p.dp, if (dark) Color(0xFF12082E) else Color(0xFF1E0C48), Color(0xFF4A2A8E), p.dp)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF4FA0).copy(alpha = .35f), Color.Transparent), m.center, m.width * .5f), m.topLeft, m.size, CornerRadius(16 * p.dp))
    val cap = minOf(m.height * .52f, m.width * .13f)
    chanceSign("Lucky 777", m.center + Offset(0f, cap * .05f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFD45E), Color(0xFFE58A0F)), m.center.y - cap * .5f, m.center.y + cap * .5f), Color(0xFFFF9A3D).copy(alpha = .8f))
    val lamp = (m.height * .07f).coerceIn(2.6f * p.dp, 4.6f * p.dp)
    chanceBulbs(m.deflate(lamp * 1.7f), 12 * p.dp, ((m.width + m.height) * 2 / (lamp * 5.2f)).toInt(), lamp, t, chase)
    // Behind the reels: a dark box, so the gaps between the drums read as depth.
    drawRoundRect(Color(0xFF14080C), p.window.topLeft - Offset(2 * p.dp, 2 * p.dp), Size(p.window.width + 4 * p.dp, p.window.height + 4 * p.dp), CornerRadius(8 * p.dp))
    // The base of the lever on the side.
    val piv = p.pivot; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFEEF2F6), Color(0xFF8A939E), Color(0xFF4A515A)), piv.y - 16 * p.dp, piv.y + 16 * p.dp), Offset(c.right - 4 * p.dp, piv.y - 15 * p.dp), Size(piv.x - c.right + 12 * p.dp, 30 * p.dp), CornerRadius(8 * p.dp))
}

private fun DrawScope.luckyPayTable(p: LuckyPlan, sprites: ChanceSprites, lit: Int, t: Float, ink: TextMeasurer) {
    val r = p.pay; chanceGlass(r, 12 * p.dp, Color(0xFF0D1638), Color(0xFF243A86), p.dp)
    val rows = LuckySlots.Table; val perCol = if (p.payCols == 2) 5 else rows.size
    val inner = r.deflate(6 * p.dp); val colW = inner.width / p.payCols; val rowH = inner.height / perCol
    rows.forEachIndexed { k, row ->
        val col = k / perCol; val line = k % perCol; val box = Rect(inner.left + col * colW, inner.top + line * rowH, inner.left + (col + 1) * colW, inner.top + (line + 1) * rowH)
        val on = k == lit
        if (on) { val flash = if ((t * 6).toInt() % 2 == 0) 1f else .65f; drawRoundRect(LuckyGold.copy(alpha = .85f * flash), box.topLeft + Offset(2 * p.dp, 1 * p.dp), Size(box.width - 4 * p.dp, box.height - 2 * p.dp), CornerRadius(6 * p.dp)) }
        // Leave room for the number on the right however narrow the column is.
        val fs = (rowH * .62f).coerceAtMost(15 * p.dp); val s = minOf(rowH * .86f, colW * .16f, (colW - 14 * p.dp - fs * 2.1f) / 3.3f)
        for (j in 0..2) {
            val c = Offset(box.left + 6 * p.dp + s * (j + .5f) * 1.05f, box.center.y)
            val sym = row.icons.getOrNull(j)
            if (sym != null) chanceImage(sprites.sharp(sym), Rect(c.x - s / 2, c.y - s / 2, c.x + s / 2, c.y + s / 2))
            else drawLine((if (on) Color(0xFF5A2A00) else Color.White).copy(alpha = .45f), c - Offset(s * .22f, 0f), c + Offset(s * .22f, 0f), 2 * p.dp, StrokeCap.Round)
        }
        sideWords(grouped(row.pays), Offset(box.right - 8 * p.dp, box.center.y), fs, if (on) Color(0xFF4A1A00) else LuckyGold, ink, right = true, weight = FontWeight.Black)
    }
}

private fun DrawScope.luckyWindowFrame(p: LuckyPlan, win: Boolean, t: Float) {
    val w = p.window; val f = 7 * p.dp
    chanceChrome(Rect(w.left - f, w.top - f, w.right + f, w.bottom + f), 12 * p.dp, f, Color(0xFFF2D9A0))
    // The line across the middle, with a tab at each end; gold and glowing on a win.
    val y = w.center.y; val glow = if (win) .6f + .4f * sin(t * 9f) else 0f
    if (win) drawLine(LuckyGold.copy(alpha = .35f + .25f * glow), Offset(w.left, y), Offset(w.right, y), 9 * p.dp)
    drawLine(if (win) LuckyGold else LuckyRed.copy(alpha = .85f), Offset(w.left, y), Offset(w.right, y), 2.4f * p.dp)
    for (s in listOf(-1f, 1f)) {
        val x = if (s < 0) w.left - f else w.right + f; val tab = Path().apply { moveTo(x, y - 9 * p.dp); lineTo(x - s * 11 * p.dp, y); lineTo(x, y + 9 * p.dp); close() }
        drawPath(tab, if (win) LuckyGold else LuckyRed); drawPath(tab, Color.White.copy(alpha = .5f), style = Stroke(p.dp))
    }
}

private fun DrawScope.luckyLever(p: LuckyPlan, a: Float) {
    val (k, r) = p.knobAt(a); val base = p.pivot
    drawLine(Color.Black.copy(alpha = .25f), base + Offset(3 * p.dp, 3 * p.dp), k + Offset(3 * p.dp, 3 * p.dp), 7 * p.dp, StrokeCap.Round)
    drawLine(Brush.horizontalGradient(listOf(Color(0xFF6E7782), Color.White, Color(0xFFB8C0C9), Color(0xFF5A626C)), base.x - 4 * p.dp, base.x + 4 * p.dp), base, k, 7 * p.dp, StrokeCap.Round)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFEEF2F6), Color(0xFF59616C)), base - Offset(3 * p.dp, 3 * p.dp), 12 * p.dp), 10 * p.dp, base)
    drawCircle(Color.Black.copy(alpha = .3f), r * 1.05f, k + Offset(r * .12f, r * .2f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), LuckyRed, Color(0xFF7A0A18)), k - Offset(r * .35f, r * .4f), r * 1.5f), r, k)
    drawCircle(Color.White.copy(alpha = .7f), r * .26f, k - Offset(r * .35f, r * .35f))
}

// ==================== THE SYMBOLS ====================

/** One symbol, filling the drawing area (a little narrower than its height). */
internal fun DrawScope.luckySymbol(sym: Int, ink: TextMeasurer) = luckySymbolAt(sym, center, minOf(size.width, size.height), ink)

internal fun DrawScope.luckySymbolAt(sym: Int, c: Offset, s: Float, ink: TextMeasurer) {
    when (sym) {
        LuckySlots.CHERRY -> luckyCherries(c, s)
        LuckySlots.BELL -> luckyBell(c, s)
        LuckySlots.BAR -> luckyBar(Rect(c.x - s * .42f, c.y - s * .17f, c.x + s * .42f, c.y + s * .17f), s * .2f, ink)
        LuckySlots.BAR3 -> for (k in -1..1) luckyBar(Rect(c.x - s * .36f, c.y + k * s * .25f - s * .105f, c.x + s * .36f, c.y + k * s * .25f + s * .105f), s * .13f, ink)
        LuckySlots.STAR -> luckyStar(c, s * .42f)
        LuckySlots.SEVEN -> luckySeven(c, s)
        else -> { }
    }
}

internal fun DrawScope.luckyCherries(c: Offset, s: Float) {
    val stem = Color(0xFF4E7A1E)
    val top = c + Offset(s * .06f, -s * .36f)
    for ((x, y) in listOf(-.2f to .16f, .2f to .2f)) {
        val b = c + Offset(x * s, y * s); val path = Path().apply { moveTo(b.x, b.y - s * .12f); quadraticTo(b.x + (top.x - b.x) * .2f, top.y + s * .2f, top.x, top.y) }
        drawPath(path, stem, style = Stroke(s * .045f, cap = StrokeCap.Round))
    }
    // A leaf at the top.
    val leaf = Path().apply { moveTo(top.x, top.y); cubicTo(top.x + s * .12f, top.y - s * .16f, top.x + s * .34f, top.y - s * .1f, top.x + s * .36f, top.y - s * .02f); cubicTo(top.x + s * .26f, top.y + s * .08f, top.x + s * .08f, top.y + s * .06f, top.x, top.y); close() }
    drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF9BD84A), Color(0xFF3E8A1E)), top, top + Offset(s * .36f, 0f)))
    drawLine(Color(0xFF2E6A12), top, top + Offset(s * .3f, -s * .03f), s * .012f)
    for ((x, y) in listOf(-.2f to .16f, .2f to .2f)) {
        val b = c + Offset(x * s, y * s); val r = s * .19f
        drawCircle(Color.Black.copy(alpha = .18f), r, b + Offset(r * .1f, r * .16f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF7A86), Color(0xFFE21C38), Color(0xFF7A0618)), b - Offset(r * .35f, r * .4f), r * 1.5f), r, b)
        drawOval(Color.White.copy(alpha = .75f), b - Offset(r * .55f, r * .55f), Size(r * .38f, r * .26f))
    }
}

private fun DrawScope.luckyBell(c: Offset, s: Float) {
    val w = s * .36f; val top = c.y - s * .34f; val foot = c.y + s * .24f
    val bell = Path().apply {
        moveTo(c.x, top); cubicTo(c.x + w * .75f, top, c.x + w * .82f, c.y - s * .05f, c.x + w * .9f, foot - s * .06f)
        quadraticTo(c.x + w * 1.12f, foot, c.x + w * 1.1f, foot + s * .02f); lineTo(c.x - w * 1.1f, foot + s * .02f); quadraticTo(c.x - w * 1.12f, foot, c.x - w * .9f, foot - s * .06f)
        cubicTo(c.x - w * .82f, c.y - s * .05f, c.x - w * .75f, top, c.x, top); close()
    }
    drawPath(bell, Color.Black.copy(alpha = .18f).let { it }, style = Stroke(s * .02f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE9A0), Color(0xFFC07C10)), c + Offset(0f, foot - c.y + s * .07f), s * .1f), s * .075f, Offset(c.x, foot + s * .075f))
    drawPath(bell, Brush.linearGradient(listOf(Color(0xFFFFF1B0), Color(0xFFF7C437), Color(0xFFD68E12), Color(0xFF8A5206)), Offset(c.x - w, top), Offset(c.x + w, foot)))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFB0700A)), foot - s * .02f, foot + s * .05f), Offset(c.x - w * 1.12f, foot - s * .02f), Size(w * 2.24f, s * .06f), CornerRadius(s * .03f))
    drawCircle(Color(0xFFB0700A), s * .045f, Offset(c.x, top - s * .02f), style = Stroke(s * .025f))
    val shine = Path().apply { moveTo(c.x - w * .45f, top + s * .1f); quadraticTo(c.x - w * .6f, c.y, c.x - w * .62f, foot - s * .1f) }
    drawPath(shine, Color.White.copy(alpha = .6f), style = Stroke(s * .05f, cap = StrokeCap.Round))
}

private fun DrawScope.luckyBar(r: Rect, round: Float, ink: TextMeasurer) {
    drawRoundRect(Color.Black.copy(alpha = .2f), r.topLeft + Offset(0f, r.height * .1f), r.size, CornerRadius(round))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE9A0), Color(0xFFC9871C)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(round))
    val i = r.deflate(r.height * .12f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A3A48), Color(0xFF101018)), i.top, i.bottom), i.topLeft, i.size, CornerRadius(round * .7f))
    // The word is the symbol itself: heavy white letters.
    val cap = i.height * .9f
    val m = ink.measure("BAR", TextStyle(Color.White, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black, letterSpacing = (cap * .04f / density).sp / fontScale))
    val k = minOf(1f, i.width * .86f / m.size.width)
    withTransform({ scale(k, k, i.center) }) { drawText(m, topLeft = i.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
    drawRoundRect(Color.White.copy(alpha = .14f), i.topLeft, Size(i.width, i.height * .45f), CornerRadius(round * .7f))
}

private fun DrawScope.luckyStar(c: Offset, r: Float) {
    fun star(radius: Float, inner: Float, o: Offset) = Path().apply { for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val d = if (k % 2 == 0) radius else radius * inner; val p = o + Offset(cos(a), sin(a)) * d; if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    drawPath(star(r, .46f, c + Offset(r * .04f, r * .08f)), Color.Black.copy(alpha = .2f))
    drawPath(star(r, .46f, c), Brush.linearGradient(listOf(Color(0xFFFFF4B8), Color(0xFFFFC72C), Color(0xFFE8771A)), c - Offset(r, r), c + Offset(r, r)))
    drawPath(star(r * .62f, .46f, c - Offset(r * .02f, r * .03f)), Brush.linearGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFD84E)), c - Offset(r * .6f, r * .6f), c + Offset(r * .6f, r * .6f)))
    drawPath(star(r, .46f, c), Color(0xFFA0450A), style = Stroke(r * .05f))
    drawCircle(Color.White.copy(alpha = .9f), r * .08f, c - Offset(r * .32f, r * .42f))
}

private fun DrawScope.luckySeven(c: Offset, s: Float) {
    val h = s * .78f; val w = s * .62f; val l = c.x - w / 2; val t = c.y - h / 2
    val seven = Path().apply {
        moveTo(l, t); lineTo(l + w, t); lineTo(l + w, t + h * .2f)
        cubicTo(l + w * .72f, t + h * .42f, l + w * .58f, t + h * .7f, l + w * .56f, t + h); lineTo(l + w * .2f, t + h)
        cubicTo(l + w * .24f, t + h * .7f, l + w * .44f, t + h * .42f, l + w * .64f, t + h * .23f); lineTo(l + w * .14f, t + h * .23f); lineTo(l + w * .1f, t + h * .3f); lineTo(l, t + h * .3f); close()
    }
    withTransform({ translate(s * .025f, s * .04f) }) { drawPath(seven, Color.Black.copy(alpha = .22f)) }
    drawPath(seven, Color(0xFFFFC93C), style = Stroke(s * .07f))
    drawPath(seven, Brush.verticalGradient(listOf(Color(0xFFFF6A6A), Color(0xFFE0142E), Color(0xFF8A0418)), t, t + h))
    drawPath(seven, Color(0xFF6A0010), style = Stroke(s * .015f))
    drawLine(Color.White.copy(alpha = .55f), Offset(l + w * .08f, t + h * .07f), Offset(l + w * .88f, t + h * .07f), s * .03f, StrokeCap.Round)
}

// ==================== HOW TO PLAY ====================

private fun luckyEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** A small machine for the guide and the cover: three reels at [syms], [spin] 0..1 blurs them, [lit] lights the line. */
private fun DrawScope.luckyMini(box: Rect, syms: List<Int>, spin: Float, lit: Boolean, lever: Float, ink: TextMeasurer) {
    val u = box.width; val round = u * .08f
    drawRoundRect(Color.Black.copy(alpha = .18f), box.topLeft + Offset(0f, u * .02f), box.size, CornerRadius(round))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0384F), Color(0xFFC0142E), Color(0xFF7C0819)), box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, CornerRadius(round))
    chanceChrome(box, round, u * .025f)
    val win = Rect(box.left + u * .1f, box.top + box.height * .3f, box.right - u * .1f, box.top + box.height * .3f + u * .3f)
    val sign = Rect(box.left + u * .1f, box.top + box.height * .07f, box.right - u * .1f, box.top + box.height * .22f)
    chanceGlass(sign, u * .04f, Color(0xFF1E0C48), Color(0xFF4A2A8E), u * .004f)
    chanceSign("777", sign.center, sign.height * .7f, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFB02E))), Color(0xFFFF9A3D))
    val cw = win.width / 3
    for (i in 0..2) {
        val r = Rect(win.left + i * cw + u * .01f, win.top, win.left + (i + 1) * cw - u * .01f, win.bottom)
        drawRect(Brush.verticalGradient(listOf(Color(0xFFD8CCBA), LuckyDrum, Color(0xFFD8CCBA)), r.top, r.bottom), r.topLeft, r.size)
        val blur = if (spin >= 1f) 0f else (spin * 3f - i * .6f).coerceIn(0f, 1f)
        clipRect(r.left, r.top, r.right, r.bottom) {
            if (blur > .05f) { val shift = (spin * 40f + i * 1.3f) % 1f
                for (k in -2..2) luckyFaded(listOf(1, 6, 2, 5, 3, 4, 2)[(i * 3 + k + 7) % 7], Offset(r.center.x, r.center.y + (k + shift) * r.height * .55f), r.height * .8f, .28f, ink) }
            else luckySymbolAt(syms[i], r.center, r.height * .8f, ink)
        }
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .35f), .3f to Color.Transparent, .7f to Color.Transparent, 1f to Color.Black.copy(alpha = .35f), startY = r.top, endY = r.bottom), r.topLeft, r.size)
    }
    drawLine(if (lit) LuckyGold else LuckyRed, Offset(win.left, win.center.y), Offset(win.right, win.center.y), u * (if (lit) .014f else .007f))
    if (lit) drawRect(LuckyGold.copy(alpha = .25f), Offset(win.left, win.center.y - u * .05f), Size(win.width, u * .1f))
    chanceChrome(win.inflate(u * .015f), u * .02f, u * .015f, Color(0xFFF2D9A0))
    val lamps = chanceLampPlaces(sign.inflate(u * .02f), u * .04f, 18); lamps.forEachIndexed { k, c -> chanceLamp(c, u * .009f, if (lit) (if (k % 2 == 0) 1f else .3f) else .5f) }
    // The lever on the right.
    val piv = Offset(box.right + u * .05f, win.center.y + u * .05f); val th = lever * 2f; val k = Offset(piv.x, piv.y - u * .3f * cos(th)); val kr = u * .04f * (1f + .28f * sin(th))
    drawLine(Color(0xFFC9D0D8), piv, k, u * .016f, StrokeCap.Round); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), LuckyRed, Color(0xFF7A0A18)), k - Offset(kr * .3f, kr * .3f), kr * 1.5f), kr, k)
}

/** A symbol seen through a spinning blur: drawn see-through. */
private fun DrawScope.luckyFaded(sym: Int, c: Offset, s: Float, alpha: Float, ink: TextMeasurer) {
    drawIntoCanvas { it.saveLayer(Rect(c.x - s, c.y - s, c.x + s, c.y + s), Paint().apply { this.alpha = alpha }) }
    luckySymbolAt(sym, c, s, ink); drawIntoCanvas { it.restore() }
}

internal val LuckySlotsGuide = listOf(
    GuidePage("Pull the lever", "Choose your bet, then pull the lever or tap Spin. Tap the reels to stop them sooner.", 3.4f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .38f, size.height * .1f, size.width / 2 + u * .32f, size.height * .88f)
        val pull = if (t < .5f) 0f else if (t < 1f) luckyEase(t, .5f, 1f) else 1f - luckyEase(t, 1f, 1.5f)
        luckyMini(box, listOf(6, 2, 1), if (t > 1f && t < 2.6f) (t - 1f) / 1.6f * .99f else 1f, false, pull, ink)
        val piv = Offset(box.right + box.width * .05f, box.top + box.height * .3f + box.width * .2f)
        drawFinger(Offset(piv.x + u * .01f, piv.y - box.width * .3f * cos(pull * 2f) + u * .03f), u * .16f, 1f - luckyEase(t, 2.8f, 3.2f), pressed = t in .45f..1.1f)
    },
    GuidePage("Three alike on the line", "Three the same on the middle line win. Cherries pay even on their own.", 3.2f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .38f, size.height * .1f, size.width / 2 + u * .32f, size.height * .88f)
        val lit = t > 1.4f; luckyMini(box, listOf(6, 6, 6), if (t < 1.3f) t / 1.3f * .99f else 1f, lit, 0f, ink)
    },
    GuidePage("Read the pay table", "A win pays your bet times the number shown. Three sevens pay 250 times your bet.", 3.6f) { t, ink ->
        val u = size.minDimension; val rows = listOf(0, 1, 3, 8); val r = Rect(size.width * .1f, size.height * .12f, size.width * .9f, size.height * .88f)
        chanceGlass(r, u * .05f, Color(0xFF0D1638), Color(0xFF243A86), u * .004f)
        val h = r.height / rows.size; val lit = ((t / .8f).toInt()) % rows.size
        rows.forEachIndexed { k, idx ->
            val row = LuckySlots.Table[idx]; val box = Rect(r.left + u * .03f, r.top + k * h + u * .015f, r.right - u * .03f, r.top + (k + 1) * h - u * .015f)
            if (k == lit) drawRoundRect(LuckyGold.copy(alpha = .9f), box.topLeft, box.size, CornerRadius(u * .03f))
            for (j in 0..2) { val s = box.height * .8f; val c = Offset(box.left + u * .03f + s * (j + .5f) * 1.08f, box.center.y); val sym = row.icons.getOrNull(j)
                if (sym != null) luckySymbolAt(sym, c, s, ink) else drawLine(Color.White.copy(alpha = .5f), c - Offset(s * .2f, 0f), c + Offset(s * .2f, 0f), u * .01f) }
            sideWords(grouped(row.pays), Offset(box.right - u * .04f, box.center.y), box.height * .5f, if (k == lit) Color(0xFF4A1A00) else LuckyGold, ink, right = true, weight = FontWeight.Black)
        }
    },
    GuidePage("Fair, and only for fun", "Over time it pays back 96 of every 100 chips. Run out and the house lends you more.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = luckyEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.55f + (i / 3) * .25f) - (1f - k) * u * .2f), u * .07f, listOf(100, 25, 5, 500, 25, 100)[i], ink, 3 + i % 3) }
        chanceSign("96 in 100", Offset(size.width / 2, size.height * .22f), u * .13f, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFB02E))), Color(0xFFFF9A3D))
    }
)

/** The cover: the cherry-red machine with three sevens lit. */
internal fun DrawScope.luckySlotsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height) * .86f
    val box = Rect(center.x - u * .40f, center.y - u * .46f, center.x + u * .32f, center.y + u * .46f)
    drawWinGlow(center, u * .62f, .6f, LuckyGold)
    luckyMini(box, listOf(6, 6, 6), 1f, true, 0f, ink)
}
