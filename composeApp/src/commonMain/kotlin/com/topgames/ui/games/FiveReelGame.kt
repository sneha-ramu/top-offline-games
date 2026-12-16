package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun FiveReelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FiveReelMachine(game, state, store, endless) }
}

private val FiveGold = Color(0xFFFFD45E)
private val FivePink = Color(0xFFFF6FD8)
private val FiveDrum = Color(0xFFF3FAFF)
/** Each line has its own colour, for its two tabs and its path across the reels. */
private val FiveLineColours = List(20) { Color.hsv((it * 137.5f + 40f) % 360f, .66f, 1f) }
private val FivePlural = listOf("cherries", "lemons", "plums", "melons", "emeralds", "sapphires", "rubies", "diamonds")

/** Where everything sits: the cabinet hugs the reels, so nothing floats in empty space. */
private class FivePlan(size: Size, d: Density) {
    val dp: Float; val cab: Rect; val inner: Rect; val rim: Float; val marquee: Rect; val window: Rect; val reels: List<Rect>; val cell: Float; val banner: Rect; val leds: List<Rect>; val tabR: Float
    val left: List<Offset>; val right: List<Offset>
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height; rim = 9 * dp; val pad = rim + 7 * dp
            val availW = w - 6 * dp - 2 * pad; val availH = h - 6 * dp - 2 * pad
            val mh = (availH * .13f).coerceIn(34 * dp, 64 * dp); val lh = (availH * .11f).coerceIn(42 * dp, 54 * dp); val bh = (availH * .07f).coerceIn(30 * dp, 36 * dp)
            val tabW = (availW * .035f).coerceIn(10 * dp, 16 * dp); val gap = 7 * dp; val rg = 4 * dp
            val reelW = (availW - 2 * (tabW + gap) - 4 * rg) / 5
            val c = minOf(reelW * 1.22f, (availH - mh - lh - bh - 3 * gap) / 3); cell = c
            val rw = minOf(reelW, c * 1.1f); val winW = 5 * rw + 4 * rg
            val contentW = maxOf(winW + 2 * (tabW + gap), minOf(availW, 320 * dp)); val contentH = mh + gap + 3 * c + gap + bh + gap + lh
            cab = Rect(w / 2 - contentW / 2 - pad, h / 2 - contentH / 2 - pad, w / 2 + contentW / 2 + pad, h / 2 + contentH / 2 + pad)
            inner = cab.deflate(pad)
            marquee = Rect(inner.left, inner.top, inner.right, inner.top + mh)
            window = Rect(inner.center.x - winW / 2, marquee.bottom + gap, inner.center.x + winW / 2, marquee.bottom + gap + 3 * c)
            reels = List(5) { Rect(window.left + it * (rw + rg), window.top, window.left + it * (rw + rg) + rw, window.bottom) }
            banner = Rect(inner.left, window.bottom + gap, inner.right, window.bottom + gap + bh)
            val lr = Rect(inner.left, banner.bottom + gap, inner.right, inner.bottom); val k = (lr.width - gap * 2) / 3
            leds = List(3) { Rect(lr.left + it * (k + gap), lr.top, lr.left + it * (k + gap) + k, lr.bottom) }
            // The tabs: each line's start (left) and end (right), shared out down the band of the row it starts or ends on.
            fun tabs(end: Int, x: Float): List<Offset> {
                val y = FloatArray(20)
                for (row in 0..2) { val mine = (0 until 20).filter { FiveReel.Lines[it][end] == row }; mine.forEachIndexed { j, k2 -> y[k2] = window.top + row * c + (j + 1f) / (mine.size + 1f) * c } }
                return List(20) { Offset(x, y[it]) }
            }
            left = tabs(0, window.left - gap / 2 - tabW / 2 + 1 * dp); right = tabs(4, window.right + gap / 2 + tabW / 2 - 1 * dp)
            tabR = minOf(tabW * .36f, c / 8 * .42f).coerceAtLeast(2.5f * dp)
        }
    }
    fun at(reel: Int, row: Int) = Offset(reels[reel].center.x, window.top + (row + .5f) * cell)
}

@Composable
private fun FiveReelMachine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FiveReelState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.stops.size == 5 && it.freeLeft >= 0 }
    var now by remember(session) { mutableStateOf(saved ?: FiveReel.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(200); val sparks = remember(session) { Sparks() }
    val reels = remember(session) { ChanceReels(FiveReel.Strips.map { it.size }).also { it.place(now.stops) } }
    val counted = remember(session) { Animatable(if (now.spins > 0) now.win.toFloat() else 0f) }
    val mood = remember(session) { Animatable(if (now.freeLeft > 0) 1f else 0f) }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }
    var pays by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var party by remember(session) { mutableStateOf(false) }
    var focus by remember(session) { mutableStateOf(-2) }   // -2 nothing shown, -1 every winning line, else one line
    val first = remember(session) { now.spins }
    var plan by remember(session) { mutableStateOf<FivePlan?>(null) }; val goal = FiveReel.goal(level)
    val clock by rememberChanceClock(busy || party || mood.isRunning)

    fun spin() {
        if (busy || finished) return
        val lent = now.loans; val next = FiveReel.spin(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        now = next; busy = true; party = false; cheer = null; focus = -2; pays = false
        store.playClip("chance_reels.wav", if (next.wasFree) 3 else 0, .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        // Two stars down and more reels to come: the rest slow down, one by one, to build the moment.
        val times = FloatArray(5); var seen = 0; var extra = 0f
        for (i in 0..4) { if (seen >= 2) extra += if (quick) .3f else .6f; times[i] = (if (quick) .3f + i * .1f else .62f + i * .24f) + extra; if ((0..2).any { FiveReel.at(next.stops, i, it) == FiveReel.STAR }) seen++ }
        scope.launch {
            counted.snapTo(0f)
            var stars = 0
            reels.spin(next.stops, { times[it] }) { i ->
                store.playClip("chance_reel_stop.wav", i, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if ((0..2).any { FiveReel.at(next.stops, i, it) == FiveReel.STAR }) { stars++; store.playClip("marimba_win_note.wav", 5 + stars * 2, .4f) }
            }
            view = next; busy = false
        }
    }

    LaunchedEffect(session, view.spins) {
        val s = view; if (finished) return@LaunchedEffect
        val fresh = s.spins > first
        if (endless && fresh) store.updateVaultBestScore(game, s.best)
        if (fresh) {
            if (s.win > 0) {
                val base = (if (s.wasFree) s.freeBet else s.staked).coerceAtLeast(1); val k = s.win / base; val big = k >= 10
                party = true; focus = -1
                store.playClip("coins_in.wav", 0, if (big) .6f else .36f)
                plan?.let { p -> for (i in 0..4) for (row in 0..2) if (fiveLit(s, -1, i, row)) sparks.burst(p.at(i, row), if ((i + row) % 2 == 0) FiveGold else FivePink, p.cell * .4f, if (big) 8 else 3, .9f) }
                haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                if (big) { cheer = if (k >= 50) "Huge win!" else "Big win!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
                val steps = (k + 1).coerceIn(2, 16)
                launch { repeat(steps) { tablePause(70); store.playClip("marimba_win_note.wav", (it * 12 / steps).coerceAtMost(12), .28f) } }
                counted.animateTo(s.win.toFloat(), tween(steps * 70, easing = LinearEasing))
                tablePause(if (big) 1200 else 450); cheer = null
            }
            if (s.started) {
                launch { mood.animateTo(1f, tween(600)) }
                cheer = if (s.wasFree) "10 more free spins!" else "10 free spins!"; store.playClip("chance_bonus.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                tablePause(1600); cheer = null
            }
            if (s.wasFree && s.freeLeft == 0) {
                cheer = "Free spins won ${grouped(s.freeWon)}"; store.playClip("glass_clink_chime.wav", 4, .45f); tablePause(1700); cheer = null
                mood.animateTo(0f, tween(600))
            }
            party = false
        }
        if (FiveReel.reached(s)) { tablePause(500); finished = true; auto = false; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", FiveReel.stars(s)); return@LaunchedEffect }
        // Free spins carry on by themselves; auto spins until it is stopped or the chips run out.
        if (s.freeLeft > 0) { tablePause(if (fresh) 650 else 1200); if (!busy) spin(); return@LaunchedEffect }
        if (auto && fresh) { if (s.chips < FiveReel.Bets[0]) { auto = false; store.showToast("Auto stopped: you are out of chips.") } else { tablePause(if (s.win > 0) 650 else 380); if (auto && !busy) { spin(); return@LaunchedEffect } } }
        // Resting: walk through the winning lines one at a time, then show them all again.
        if (fresh && s.lines.size > 1) { repeat(2) { for (k in s.lines.indices) { focus = k; party = true; tablePause(1100) } }; focus = -1; party = false }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (fiveShown(now, view, busy, counted.value).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(fiveShown(now, view, busy, counted.value)), "best win" to grouped(view.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val free = now.freeLeft > 0
                ChanceBetBar(now.bet, !busy && !free && now.bet > FiveReel.Bets[0], !busy && !free && FiveReel.raise(now) != now, { store.playChipClink(); now = FiveReel.lower(now); view = view.copy(bet = now.bet) }, { store.playChipClink(); now = FiveReel.raise(now); view = view.copy(bet = now.bet) },
                    if (busy) "Stop" else if (free) "Free spin" else "Spin", false, { if (busy) reels.slam() else spin() }, wide)
                val autoTool: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, "Auto", active = auto, ready = !finished) { auto = !auto; store.playTap(); if (auto && !busy) spin() } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val table: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Info, "Pays", active = pays, ready = !busy) { pays = !pays; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !auto && !free) }
                // Beside the table there is room for three; the pay table also opens from the message strip.
                if (wide) ToolGrid(Modifier.fillMaxWidth(), false, autoTool, fast, mode) else ToolGrid(Modifier.fillMaxWidth(), false, autoTool, fast, table, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { FivePlan(area, density) }
            SideEffect { plan = here }
            val icon = (here.cell * .86f).roundToInt().coerceAtLeast(8)
            val sprites = remember(icon, density) { ChanceSprites(icon, icon, density, 10) { fiveSymbol(it, ink) } }
            LaunchedEffect(sprites) { var more = true; while (more) withFrameNanos { more = sprites.warm() } }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = fiveWords(view, busy) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (pays) { pays = false; store.playTap() } else if (!busy && here.banner.contains(down.position)) { pays = true; store.playTap() } else if (busy && here.window.inflate(12 * here.dp).contains(down.position)) reels.slam()
                }
            }) {
                reels.frame
                val m = mood.value
                fiveCabinet(here, dark, m, clock, busy || party, ink)
                val showWin = !busy && view.spins > first && view.win > 0 && focus != -2
                for (i in 0..4) drawChanceReel(reels, i, FiveReel.Strips[i], here.reels[i], 3, sprites, FiveDrum, { row -> showWin && fiveLit(view, focus, i, row) }, if (showWin) .22f else 0f)
                chanceChrome(here.window.inflate(6 * here.dp), 12 * here.dp, 6 * here.dp, Color(0xFFF2D9A0))
                val shown = if (!showWin) emptyList() else if (focus >= 0) listOfNotNull(view.lines.getOrNull(focus)) else view.lines
                fiveTabs(here, shown.map { it.line }.toSet(), clock)
                for (l in shown) fiveLinePath(here, l.line, focus >= 0, clock)
                fiveBanner(here, fiveMessage(now, view, busy, showWin, focus), m, ink)
                chanceLed(here.leds[0], "Chips", grouped(fiveShown(now, view, busy, counted.value)), ink, dp = here.dp)
                chanceLed(here.leds[1], if (now.freeLeft > 0 || (busy && now.wasFree)) "Free bet" else "Bet", grouped(if (now.freeLeft > 0 || (busy && now.wasFree)) now.freeBet else now.bet), ink, Color(0xFFFF8A5B), here.dp)
                chanceLed(here.leds[2], "Win", grouped(counted.value.roundToInt()), ink, Color(0xFF7CF29A), here.dp)
                if (pays) fivePays(here, now.bet, sprites, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }

    LaunchedEffect(session) { if (FiveReel.reached(now) && !finished && now.spins == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", FiveReel.stars(now)) } }
}

/** The chips on show: the stake is gone while the reels run, and a win is added as the meter counts it. */
private fun fiveShown(now: FiveReelState, view: FiveReelState, busy: Boolean, counted: Float) = if (busy) now.chips - now.win else view.chips - (view.win - counted.roundToInt()).coerceAtLeast(0)

/** Is the symbol on [reel], [row] part of what is shown: one line ([focus] ≥ 0) or every win (stars included)? */
private fun fiveLit(s: FiveReelState, focus: Int, reel: Int, row: Int): Boolean {
    val lines = if (focus >= 0) listOfNotNull(s.lines.getOrNull(focus)) else s.lines
    if (lines.any { reel < it.count && FiveReel.Lines[it.line][reel] == row }) return true
    return focus < 0 && s.stars >= 3 && FiveReel.at(s.stops, reel, row) == FiveReel.STAR
}

private fun fiveMessage(now: FiveReelState, view: FiveReelState, busy: Boolean, showWin: Boolean, focus: Int): String = when {
    busy && now.wasFree -> "Free spin ${now.freeTotal - now.freeLeft} of ${now.freeTotal - (if (now.started) FiveReel.FREE else 0)}"
    busy -> "Good luck!"
    showWin && focus >= 0 -> view.lines.getOrNull(focus)?.let { "Line ${it.line + 1}: ${it.count} ${FivePlural[it.symbol]} pay ${grouped(it.pay)}" } ?: ""
    view.freeLeft > 0 -> "${view.freeLeft} free spins left · won ${grouped(view.freeWon)}"
    showWin && view.starPay > 0 && view.lines.isEmpty() -> "${view.stars} stars pay ${grouped(view.starPay)}"
    showWin -> "${view.lines.size} ${if (view.lines.size == 1) "line wins" else "lines win"} ${grouped(view.win)}"
    view.spins == 0 -> "Tap here for the pay table"
    else -> "20 lines · ${grouped(now.bet / 20)} a line"
}

private fun fiveWords(s: FiveReelState, busy: Boolean) = buildString {
    append("Five Reel Spin. ${s.chips} chips, bet ${s.bet}. ")
    if (s.freeLeft > 0) append("${s.freeLeft} free spins left. ")
    if (busy) append("The reels are spinning.") else if (s.spins > 0) append(if (s.win > 0) "${s.lines.size} lines win ${s.win}." else "No win.")
}

// ==================== THE CABINET ====================

private fun DrawScope.fiveCabinet(p: FivePlan, dark: Boolean, mood: Float, t: Float, chase: Boolean, ink: TextMeasurer) {
    val c = p.cab; val round = 26 * p.dp
    // A soft glow behind the machine; magenta while the free spins run.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(Color(0xFF3FE0C8), FivePink, mood).copy(alpha = if (dark) .28f else .22f), Color.Transparent), c.center, c.width * .8f), c.width * .8f, c.center)
    for (i in 0..5) drawRoundRect(Color.Black.copy(alpha = .06f), c.topLeft + Offset(0f, i * 1.4f * p.dp), c.size, CornerRadius(round))
    val teal = if (dark) listOf(Color(0xFF136C70), Color(0xFF0A3F48), Color(0xFF05222A)) else listOf(Color(0xFF1FB5A8), Color(0xFF0D7C80), Color(0xFF07474F))
    val violet = if (dark) listOf(Color(0xFF7A2AB4), Color(0xFF481070), Color(0xFF26063E)) else listOf(Color(0xFFB146E8), Color(0xFF7A1FB8), Color(0xFF45106E))
    drawRoundRect(Brush.linearGradient(List(3) { lerp(teal[it], violet[it], mood) }, c.topLeft, Offset(c.right, c.bottom)), c.topLeft, c.size, CornerRadius(round))
    // A fine diamond pattern pressed into the panel.
    clipRect(c.left, c.top, c.right, c.bottom) {
        val step = 22 * p.dp; var x = c.left - c.height
        while (x < c.right) { drawLine(Color.White.copy(alpha = .05f), Offset(x, c.top), Offset(x + c.height, c.bottom), p.dp); drawLine(Color.White.copy(alpha = .05f), Offset(x + c.height, c.top), Offset(x, c.bottom), p.dp); x += step }
    }
    drawRoundRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .2f)), c.left, c.right), c.topLeft, c.size, CornerRadius(round))
    chanceChrome(c, round, p.rim, Color(0xFFF4D58A))
    val m = p.marquee
    chanceGlass(m, 16 * p.dp, lerp(Color(0xFF062A36), Color(0xFF2A0846), mood), lerp(Color(0xFF138A8C), Color(0xFF8A2AC4), mood), p.dp)
    val title = if (mood > .5f) "Free spins" else "Five Reel Spin"
    val cap = minOf(m.height * .48f, m.width * .9f / (title.length * .62f))
    chanceSign(title, m.center + Offset(0f, cap * .05f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), FiveGold, Color(0xFFE5900F)), m.center.y - cap * .5f, m.center.y + cap * .5f), lerp(Color(0xFF3FE0C8), FivePink, mood).copy(alpha = .85f))
    val lamp = (m.height * .07f).coerceIn(2.6f * p.dp, 4.4f * p.dp)
    chanceBulbs(m.deflate(lamp * 1.7f), 12 * p.dp, ((m.width + m.height) * 2 / (lamp * 5.4f)).toInt(), lamp, t, chase, lerp(Color(0xFFFFD86A), Color(0xFFFF9BE6), mood))
    // The dark box the reels turn in.
    drawRoundRect(Color(0xFF061218), p.window.topLeft - Offset(2 * p.dp, 2 * p.dp), Size(p.window.width + 4 * p.dp, p.window.height + 4 * p.dp), CornerRadius(8 * p.dp))
}

/** Twenty little jewels down each side, one per line; a winning line's jewels swell and shine. */
private fun DrawScope.fiveTabs(p: FivePlan, lit: Set<Int>, t: Float) {
    for (k in 0 until 20) for (c in listOf(p.left[k], p.right[k])) {
        val on = k in lit; val r = if (on) p.tabR * 1.45f else p.tabR; val col = FiveLineColours[k]
        if (on) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .7f), Color.Transparent), c, r * 3.2f), r * 3.2f, c)
        drawCircle(Color.Black.copy(alpha = .35f), r * 1.15f, c + Offset(0f, r * .2f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .6f), col, lerp(col, Color.Black, .45f)), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
        drawCircle(Color.White.copy(alpha = if (on) .9f else .55f), r * .3f, c - Offset(r * .3f, r * .3f))
    }
}

/** A winning line's path across the reels, from its tab on the left to its tab on the right. */
private fun DrawScope.fiveLinePath(p: FivePlan, line: Int, alone: Boolean, t: Float) {
    val rows = FiveReel.Lines[line]; val col = FiveLineColours[line]
    val path = Path().apply { moveTo(p.left[line].x, p.left[line].y); for (i in 0..4) { val c = p.at(i, rows[i]); lineTo(c.x, c.y) }; lineTo(p.right[line].x, p.right[line].y) }
    val pulse = if (alone) .75f + .25f * sin(t * 7f) else 1f
    drawPath(path, col.copy(alpha = .32f * pulse), style = Stroke(10 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.Black.copy(alpha = .35f), style = Stroke(4.6f * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, col, style = Stroke(3 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = .6f), style = Stroke(1 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.fiveBanner(p: FivePlan, text: String, mood: Float, ink: TextMeasurer) {
    val b = p.banner
    chanceGlass(b, 10 * p.dp, lerp(Color(0xFF041A20), Color(0xFF1C0430), mood), lerp(Color(0xFF0E4E58), Color(0xFF5A1A88), mood), p.dp)
    fiveFit(text, b.center, (b.height * .46f).coerceIn(13 * p.dp, 16 * p.dp), b.width - 20 * p.dp, lerp(FiveGold, Color(0xFFFFD6F4), mood), ink)
}

/** Words centred on [c], shrunk only if they would not fit in [maxW]. */
private fun DrawScope.fiveFit(text: String, c: Offset, cap: Float, maxW: Float, color: Color, ink: TextMeasurer, weight: FontWeight = FontWeight.Black) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = weight))
    val k = minOf(1f, maxW / m.size.width.coerceAtLeast(1))
    withTransform({ scale(k, k, c) }) { drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

/** The pay sheet, over the reels: what each symbol pays at the bet now, the wild, and the stars. */
private fun DrawScope.fivePays(p: FivePlan, bet: Int, sprites: ChanceSprites, ink: TextMeasurer) {
    val r = Rect(p.inner.left, p.marquee.bottom + 4 * p.dp, p.inner.right, p.inner.bottom)
    drawRoundRect(Color.Black.copy(alpha = .4f), r.topLeft + Offset(0f, 3 * p.dp), r.size, CornerRadius(14 * p.dp))
    chanceGlass(r, 14 * p.dp, Color(0xFF051C24), Color(0xFF10606A), p.dp)
    val body = r.deflate(10 * p.dp); val rows = 12; val h = body.height / rows; val cap = (h * .5f).coerceIn(13 * p.dp, 16 * p.dp)
    val cols = listOf(body.left + body.width * .52f, body.left + body.width * .74f, body.right - 4 * p.dp)
    sideWords("Line pays", Offset(body.left + 4 * p.dp, body.top + h / 2), cap, Color.White.copy(alpha = .7f), ink)
    listOf("3", "4", "5").forEachIndexed { j, s -> sideWords(s, Offset(cols[j], body.top + h / 2), cap, Color.White.copy(alpha = .7f), ink, right = true) }
    val s = (h * .86f).coerceAtMost(body.width * .12f)
    for (k in 0..9) {
        val y = body.top + (k + 1.5f) * h; val sym = if (k < 8) 7 - k else k
        if (k % 2 == 0) drawRoundRect(Color.White.copy(alpha = .05f), Offset(body.left, y - h / 2), Size(body.width, h), CornerRadius(6 * p.dp))
        chanceImage(sprites.sharp(sym), Rect(body.left + 4 * p.dp, y - s / 2, body.left + 4 * p.dp + s, y + s / 2))
        when (sym) {
            FiveReel.WILD -> sideWords("Fills in for all but the star", Offset(body.left + s + 12 * p.dp, y), cap, Color(0xFFBFF6EA), ink)
            FiveReel.STAR -> FiveReel.StarPays.forEachIndexed { j, x -> sideWords(grouped(x * bet), Offset(cols[j], y), cap, Color(0xFFFFA8EC), ink, right = true, weight = FontWeight.Black) }
            else -> FiveReel.Pays[sym].forEachIndexed { j, x -> sideWords(grouped(x * bet / 20), Offset(cols[j], y), cap, FiveGold, ink, right = true, weight = FontWeight.Black) }
        }
    }
    fiveFit("Stars anywhere: 10 free spins, wins double", Offset(r.center.x, body.bottom - h / 2), cap * .92f, body.width, Color.White.copy(alpha = .8f), ink, FontWeight.Bold)
}

// ==================== THE SYMBOLS ====================

internal fun DrawScope.fiveSymbol(sym: Int, ink: TextMeasurer) = fiveSymbolAt(sym, center, minOf(size.width, size.height), ink)

internal fun DrawScope.fiveSymbolAt(sym: Int, c: Offset, s: Float, ink: TextMeasurer) {
    when (sym) {
        FiveReel.CHERRY -> luckyCherries(c, s * .96f)
        FiveReel.LEMON -> fiveLemon(c, s)
        FiveReel.PLUM -> fivePlum(c, s)
        FiveReel.MELON -> fiveMelon(c, s)
        FiveReel.EMERALD -> fiveEmerald(c, s)
        FiveReel.SAPPHIRE -> fiveSapphire(c, s)
        FiveReel.RUBY -> fiveRuby(c, s)
        FiveReel.DIAMOND -> fiveDiamond(c, s)
        FiveReel.WILD -> fiveWild(c, s, ink)
        else -> fiveBonusStar(c, s)
    }
}

private fun DrawScope.fiveShadow(c: Offset, w: Float, h: Float) = drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h))

private fun DrawScope.fiveLeaf(at: Offset, len: Float, angle: Float) {
    rotate(angle, at) {
        val leaf = Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + len * .5f, at.y - len * .42f, at.x + len, at.y); quadraticTo(at.x + len * .5f, at.y + len * .42f, at.x, at.y); close() }
        drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF8FE26A), Color(0xFF2E9A3A)), at, at + Offset(len, 0f)))
        drawLine(Color(0xFF1E6A28).copy(alpha = .6f), at, at + Offset(len * .9f, 0f), len * .05f)
    }
}

private fun DrawScope.fiveSparkle(c: Offset, r: Float, alpha: Float = .9f) {
    val star = Path().apply { moveTo(c.x, c.y - r); quadraticTo(c.x, c.y, c.x + r, c.y); quadraticTo(c.x, c.y, c.x, c.y + r); quadraticTo(c.x, c.y, c.x - r, c.y); quadraticTo(c.x, c.y, c.x, c.y - r); close() }
    drawPath(star, Color.White.copy(alpha = alpha))
}

private fun DrawScope.fiveLemon(c: Offset, s: Float) {
    val w = s * .74f; val h = s * .54f; val o = c + Offset(0f, s * .04f)
    fiveShadow(o + Offset(0f, h * .5f), w * .8f, h * .22f)
    val body = Path().apply {
        moveTo(o.x - w / 2, o.y); cubicTo(o.x - w * .42f, o.y - h * .66f, o.x + w * .42f, o.y - h * .66f, o.x + w / 2, o.y)
        cubicTo(o.x + w * .42f, o.y + h * .66f, o.x - w * .42f, o.y + h * .66f, o.x - w / 2, o.y); close()
    }
    drawPath(body, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFAB8), Color(0xFFFFDA2A), Color(0xFFD99A00)), o - Offset(w * .15f, h * .25f), w * .62f))
    drawPath(body, Color(0xFF9A6A00).copy(alpha = .5f), style = Stroke(s * .015f))
    for (k in 0..14) { val a = k * .9f; drawCircle(Color(0xFFB88400).copy(alpha = .22f), s * .008f, o + Offset(cos(a) * w * .3f, sin(a * 1.3f) * h * .25f)) }
    drawOval(Color.White.copy(alpha = .55f), Offset(o.x - w * .28f, o.y - h * .36f), Size(w * .26f, h * .16f))
    fiveLeaf(Offset(o.x + w * .12f, o.y - h * .42f), s * .26f, -30f)
}

private fun DrawScope.fivePlum(c: Offset, s: Float) {
    val r = s * .32f; val o = c + Offset(0f, s * .06f)
    fiveShadow(o + Offset(0f, r * .95f), r * 1.5f, r * .35f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD69BFF), Color(0xFF8A36C8), Color(0xFF3C0E68)), o - Offset(r * .35f, r * .4f), r * 1.5f), r, o)
    // The seam and the soft bloom of a ripe plum.
    drawArc(Color(0xFF2A0848).copy(alpha = .45f), -80f, 150f, false, Offset(o.x - r * .3f, o.y - r), Size(r * .9f, r * 2f), style = Stroke(s * .018f, cap = StrokeCap.Round))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), o - Offset(r * .35f, r * .4f), r * .6f), r * .6f, o - Offset(r * .35f, r * .4f))
    drawLine(Color(0xFF6A4020), o - Offset(0f, r * .9f), o + Offset(r * .15f, -r * 1.35f), s * .035f, StrokeCap.Round)
    fiveLeaf(o + Offset(r * .12f, -r * 1.2f), s * .26f, -20f)
}

private fun DrawScope.fiveMelon(c: Offset, s: Float) {
    val R = s * .42f; val o = c + Offset(0f, -s * .1f)
    fiveShadow(Offset(o.x, o.y + R * .98f), R * 1.4f, R * .2f)
    fun half(r: Float) = Path().apply { moveTo(o.x - r, o.y); arcTo(Rect(o.x - r, o.y - r, o.x + r, o.y + r), 180f, -180f, false); close() }
    drawPath(half(R), Brush.verticalGradient(listOf(Color(0xFF3FAE4A), Color(0xFF1A6A2A)), o.y, o.y + R))
    drawPath(half(R * .9f), Color(0xFFE8FFD8))
    drawPath(half(R * .84f), com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), Color(0xFFF2324A), Color(0xFFC0122E)), o, R * .9f))
    for (k in 0..4) {
        val a = (PI * (.18 + k * .16)).toFloat(); val d = R * (if (k % 2 == 0) .5f else .62f); val p = Offset(o.x + cos(a) * d, o.y + sin(a) * d)
        rotate(a * 57.3f + 90f, p) { drawOval(Color(0xFF2A0A0A), Offset(p.x - s * .02f, p.y - s * .035f), Size(s * .04f, s * .07f)) }
    }
    drawLine(Color.White.copy(alpha = .5f), Offset(o.x - R * .8f, o.y + s * .01f), Offset(o.x + R * .8f, o.y + s * .01f), s * .02f, StrokeCap.Round)
}

/** A cut stone: [outline] the shape, [table] the flat top, joined facet to facet. */
private fun DrawScope.fiveCut(outline: List<Offset>, table: List<Offset>, light: Color, mid: Color, deep: Color, c: Offset, s: Float) {
    val out = Path().apply { moveTo(outline[0].x, outline[0].y); outline.drop(1).forEach { lineTo(it.x, it.y) }; close() }
    drawPath(out.also { }, Color.Black.copy(alpha = .22f), style = Stroke(s * .05f, join = StrokeJoin.Round))
    drawPath(out, Brush.linearGradient(listOf(light, mid, deep), Offset(c.x - s * .3f, c.y - s * .35f), Offset(c.x + s * .3f, c.y + s * .35f)))
    // Facets: each wedge between the edge and the table, lit or shaded by which way it faces.
    for (i in outline.indices) {
        val a = outline[i]; val b = outline[(i + 1) % outline.size]; val ta = table[i % table.size]; val tb = table[(i + 1) % table.size]
        val f = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(tb.x, tb.y); lineTo(ta.x, ta.y); close() }
        val face = ((a + b) / 2f - c); val lit = (-face.x - face.y) / (face.getDistance().coerceAtLeast(1f))
        drawPath(f, if (lit > 0) Color.White.copy(alpha = .22f * lit) else Color.Black.copy(alpha = -.22f * lit))
    }
    val top = Path().apply { moveTo(table[0].x, table[0].y); table.drop(1).forEach { lineTo(it.x, it.y) }; close() }
    drawPath(top, Brush.linearGradient(listOf(lerp(light, Color.White, .45f), mid), table[0], table[table.size / 2]))
    for (i in outline.indices) drawLine(Color.White.copy(alpha = .35f), outline[i], table[i % table.size], s * .008f)
    drawPath(top, Color.White.copy(alpha = .5f), style = Stroke(s * .01f))
    drawPath(out, lerp(deep, Color.Black, .3f), style = Stroke(s * .016f, join = StrokeJoin.Round))
    fiveSparkle(Offset(c.x - s * .14f, c.y - s * .16f), s * .09f)
}

private fun fiveOctagon(c: Offset, w: Float, h: Float, k: Float) = listOf(
    Offset(c.x - w / 2 + k, c.y - h / 2), Offset(c.x + w / 2 - k, c.y - h / 2), Offset(c.x + w / 2, c.y - h / 2 + k), Offset(c.x + w / 2, c.y + h / 2 - k),
    Offset(c.x + w / 2 - k, c.y + h / 2), Offset(c.x - w / 2 + k, c.y + h / 2), Offset(c.x - w / 2, c.y + h / 2 - k), Offset(c.x - w / 2, c.y - h / 2 + k)
)

private fun DrawScope.fiveEmerald(c: Offset, s: Float) {
    fiveShadow(c + Offset(0f, s * .38f), s * .5f, s * .1f)
    fiveCut(fiveOctagon(c, s * .6f, s * .72f, s * .13f), fiveOctagon(c, s * .34f, s * .44f, s * .07f), Color(0xFF9CFFD0), Color(0xFF14B064), Color(0xFF04502C), c, s)
}

private fun DrawScope.fiveSapphire(c: Offset, s: Float) {
    fiveShadow(c + Offset(0f, s * .38f), s * .5f, s * .1f)
    val n = 12; val out = List(n) { val a = 2 * PI.toFloat() * it / n - PI.toFloat() / 2; Offset(c.x + cos(a) * s * .33f, c.y + sin(a) * s * .38f) }
    val table = List(n) { val a = 2 * PI.toFloat() * (it + .5f) / n - PI.toFloat() / 2; Offset(c.x + cos(a) * s * .18f, c.y + sin(a) * s * .2f) }
    fiveCut(out, table, Color(0xFFA8D4FF), Color(0xFF2A62E8), Color(0xFF0A1E70), c, s)
}

private fun DrawScope.fiveRuby(c: Offset, s: Float) {
    fiveShadow(c + Offset(0f, s * .38f), s * .5f, s * .1f)
    // A heart cut.
    val n = 16; fun heart(k: Float) = List(n) { val t = 2 * PI.toFloat() * it / n; val x = 16 * sin(t).let { it * it * it }; val y = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)); Offset(c.x + x * s * .021f * k, c.y + y * s * .021f * k + s * .02f) }
    fiveCut(heart(1f), heart(.52f), Color(0xFFFFA0B0), Color(0xFFE0163C), Color(0xFF64021A), c, s)
}

private fun DrawScope.fiveDiamond(c: Offset, s: Float) {
    fiveShadow(c + Offset(0f, s * .4f), s * .46f, s * .09f)
    val gy = c.y - s * .08f; val ty = c.y - s * .3f; val cy = c.y + s * .38f
    val girdle = listOf(-.4f, -.2f, 0f, .2f, .4f).map { Offset(c.x + it * s, gy) }; val table = listOf(-.2f, 0f, .2f).map { Offset(c.x + it * s, ty) }
    val outline = Path().apply { moveTo(table[0].x, ty); lineTo(table[2].x, ty); lineTo(girdle[4].x, gy); lineTo(c.x, cy); lineTo(girdle[0].x, gy); close() }
    drawPath(outline, Color.Black.copy(alpha = .2f), style = Stroke(s * .05f, join = StrokeJoin.Round))
    drawPath(outline, Brush.linearGradient(listOf(Color.White, Color(0xFFC6F4FF), Color(0xFF5CC6E6), Color(0xFFE9FCFF)), Offset(c.x - s * .4f, ty), Offset(c.x + s * .4f, cy)))
    // Crown facets above the girdle, long pavilion facets below, shaded in turn.
    for (i in 0 until 4) {
        val f = Path().apply { moveTo(girdle[i].x, gy); lineTo(girdle[i + 1].x, gy); lineTo(c.x, cy); close() }
        drawPath(f, if (i % 2 == 0) Color.White.copy(alpha = .28f) else Color(0xFF1A7FA8).copy(alpha = .22f))
    }
    val crown = listOf(listOf(girdle[0], table[0], girdle[1]), listOf(girdle[1], table[0], table[1], girdle[2]), listOf(girdle[2], table[1], table[2], girdle[3]), listOf(girdle[3], table[2], girdle[4]))
    crown.forEachIndexed { i, pts -> val f = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }; drawPath(f, if (i % 2 == 0) Color.White.copy(alpha = .4f) else Color(0xFF8ADCF2).copy(alpha = .35f)) }
    for (g in girdle) drawLine(Color(0xFF2A8AB0).copy(alpha = .5f), g, Offset(c.x, cy), s * .008f)
    drawLine(Color(0xFF2A8AB0).copy(alpha = .6f), girdle[0], girdle[4], s * .012f)
    drawPath(outline, Color(0xFF1A6A8E), style = Stroke(s * .016f, join = StrokeJoin.Round))
    fiveSparkle(Offset(c.x + s * .2f, ty + s * .02f), s * .1f); fiveSparkle(Offset(c.x - s * .12f, gy + s * .1f), s * .06f, .7f)
}

private fun DrawScope.fiveWild(c: Offset, s: Float, ink: TextMeasurer) {
    val w = s * .9f; val h = s * .52f; val r = Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
    drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, s * .03f), r.size, CornerRadius(h * .3f))
    drawRoundRect(Brush.sweepGradient(listOf(Color(0xFFFF5A7A), Color(0xFFFFC23A), Color(0xFF6CF06A), Color(0xFF3AC8FF), Color(0xFFB85AFF), Color(0xFFFF5A7A)), c), r.topLeft, r.size, CornerRadius(h * .3f))
    val i = r.deflate(s * .045f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A1A8E), Color(0xFF240A48)), i.top, i.bottom), i.topLeft, i.size, CornerRadius(h * .24f))
    val cap = i.height * .82f
    val m = ink.measure("WILD", TextStyle(fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black))
    val k = minOf(1f, i.width * .86f / m.size.width); val at = c - Offset(m.size.width / 2f, m.size.height / 2f)
    withTransform({ scale(k, k, c) }) {
        drawText(ink.measure("WILD", TextStyle(Color(0xFF2A0A0A), fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)), topLeft = at + Offset(0f, cap * .06f))
        drawText(m, topLeft = at, brush = Brush.verticalGradient(listOf(Color(0xFFFFFBE0), FiveGold, Color(0xFFE58A0F)), c.y - cap * .45f, c.y + cap * .45f))
    }
    drawRoundRect(Color.White.copy(alpha = .16f), i.topLeft, Size(i.width, i.height * .42f), CornerRadius(h * .24f))
    fiveSparkle(Offset(r.right - s * .06f, r.top + s * .04f), s * .08f)
}

private fun fiveStarPath(c: Offset, R: Float, r: Float) = Path().apply {
    for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val d = if (k % 2 == 0) R else r; val p = Offset(c.x + cos(a) * d, c.y + sin(a) * d); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close()
}

private fun DrawScope.fiveBonusStar(c: Offset, s: Float) {
    val o = c + Offset(0f, s * .03f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(FivePink.copy(alpha = .55f), Color.Transparent), o, s * .5f), s * .5f, o)
    drawPath(fiveStarPath(o + Offset(0f, s * .03f), s * .44f, s * .2f), Color.Black.copy(alpha = .25f))
    drawPath(fiveStarPath(o, s * .44f, s * .2f), Brush.linearGradient(listOf(Color(0xFFFFF2B0), FiveGold, Color(0xFFD9820A)), o - Offset(s * .3f, s * .4f), o + Offset(s * .3f, s * .4f)))
    drawPath(fiveStarPath(o, s * .33f, s * .15f), com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFC6F2), Color(0xFFE23BC0), Color(0xFF7A0D8A)), o - Offset(s * .08f, s * .1f), s * .36f))
    drawPath(fiveStarPath(o, s * .44f, s * .2f), Color(0xFF8A4A00), style = Stroke(s * .016f, join = StrokeJoin.Round))
    fiveSparkle(o - Offset(s * .1f, s * .1f), s * .09f); fiveSparkle(o + Offset(s * .3f, -s * .3f), s * .07f, .8f)
}

// ==================== GUIDE AND COVER ====================

private fun fiveEase(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/** A small machine for the guide and the cover: [grid] is five reels of three, [lines] are drawn across, [lit] cells glow. */
private fun DrawScope.fiveMini(box: Rect, grid: List<List<Int>>, lines: List<Int>, lit: Set<Pair<Int, Int>>, mood: Float, ink: TextMeasurer, banner: String? = null) {
    val u = box.width; val round = u * .07f
    val teal = listOf(Color(0xFF1FB5A8), Color(0xFF0D7C80), Color(0xFF07474F)); val violet = listOf(Color(0xFFB146E8), Color(0xFF7A1FB8), Color(0xFF45106E))
    drawRoundRect(Color.Black.copy(alpha = .18f), box.topLeft + Offset(0f, u * .02f), box.size, CornerRadius(round))
    drawRoundRect(Brush.linearGradient(List(3) { lerp(teal[it], violet[it], mood) }, box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, CornerRadius(round))
    chanceChrome(box, round, u * .025f, Color(0xFFF4D58A))
    val inner = box.deflate(u * .05f); val cell = minOf((inner.width - u * .08f) / 5, (inner.height - u * .03f) * .62f / 3)
    val m = Rect(inner.left, inner.top, inner.right, inner.top + (inner.height - cell * 3) * .55f)
    chanceGlass(m, u * .03f, lerp(Color(0xFF062A36), Color(0xFF2A0846), mood), lerp(Color(0xFF138A8C), Color(0xFF8A2AC4), mood), u * .003f)
    val title = banner ?: "5 Reels"; val cap = minOf(m.height * .5f, m.width * .9f / (title.length * .62f))
    chanceSign(title, m.center, cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), FiveGold, Color(0xFFE5900F)), m.center.y - cap / 2, m.center.y + cap / 2), lerp(Color(0xFF3FE0C8), FivePink, mood))
    val win = Rect(inner.center.x - cell * 2.5f - u * .03f, m.bottom + u * .03f, inner.center.x + cell * 2.5f + u * .03f, m.bottom + u * .03f + cell * 3)
    drawRoundRect(Color(0xFF061218), win.topLeft, win.size, CornerRadius(u * .02f))
    fun at(i: Int, row: Int) = Offset(win.left + u * .03f + cell * (i + .5f), win.top + cell * (row + .5f))
    for (i in 0..4) {
        val rr = Rect(win.left + u * .03f + cell * i + u * .004f, win.top, win.left + u * .03f + cell * (i + 1) - u * .004f, win.bottom)
        drawRect(Brush.verticalGradient(listOf(lerp(FiveDrum, Color.Black, .25f), FiveDrum, lerp(FiveDrum, Color.Black, .25f)), rr.top, rr.bottom), rr.topLeft, rr.size)
        for (row in 0..2) {
            val c = at(i, row); val on = (i to row) in lit
            if (on) drawRoundRect(FiveGold.copy(alpha = .5f), Offset(rr.left, c.y - cell / 2 + u * .004f), Size(rr.width, cell - u * .008f), CornerRadius(u * .015f))
            grid[i].getOrNull(row)?.let { fiveSymbolAt(it, c, cell * .84f, ink) }
            if (on) drawRoundRect(FiveGold, Offset(rr.left, c.y - cell / 2 + u * .004f), Size(rr.width, cell - u * .008f), CornerRadius(u * .015f), style = Stroke(u * .008f))
        }
    }
    chanceChrome(win.inflate(u * .015f), u * .03f, u * .015f, Color(0xFFF2D9A0))
    for (l in lines) {
        val rows = FiveReel.Lines[l]; val col = FiveLineColours[l]
        val path = Path().apply { moveTo(win.left - u * .01f, at(0, rows[0]).y); for (i in 0..4) { val c = at(i, rows[i]); lineTo(c.x, c.y) }; lineTo(win.right + u * .01f, at(4, rows[4]).y) }
        drawPath(path, col.copy(alpha = .35f), style = Stroke(u * .03f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, col, style = Stroke(u * .01f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private val FiveGuideGrid = listOf(listOf(3, 0, 1), listOf(2, 4, 1), listOf(0, 5, 2), listOf(1, 3, 6), listOf(4, 1, 0))

internal val FiveReelGuide = listOf(
    GuidePage("Twenty lines at once", "Every spin plays all 20 lines. Three or more alike from the left reel along a line win.", 4f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .1f, size.width / 2 + u * .46f, size.height * .9f)
        val k = (t / .2f).toInt().coerceAtMost(19)
        fiveMini(box, FiveGuideGrid, (0..k).toList().takeLast(4), emptySet(), 0f, ink)
    },
    GuidePage("The wild fills in", "A wild stands in for any fruit or gem, so a near miss can still win.", 3.4f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .1f, size.width / 2 + u * .46f, size.height * .9f)
        val g = listOf(listOf(3, 2, 1), listOf(0, if (t > .9f) 8 else 5, 4), listOf(1, 2, 0), listOf(5, 2, 3), listOf(0, 6, 1))
        val on = t > 1.4f; fiveMini(box, g, if (on) listOf(0) else emptyList(), if (on) (0..3).map { it to 1 }.toSet() else emptySet(), 0f, ink)
        if (t in .4f..1.2f) drawFinger(Offset(box.left + box.width * .34f, box.center.y + u * .08f), u * .15f, 1f - fiveEase(t, 1f, 1.2f), pressed = t > .8f)
    },
    GuidePage("Three stars, free spins", "Three bonus stars anywhere give ten free spins. Every win in them counts double.", 3.8f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .1f, size.width / 2 + u * .46f, size.height * .9f)
        val n = when { t < .7f -> 0; t < 1.2f -> 1; t < 1.7f -> 2; else -> 3 }
        val g = FiveGuideGrid.mapIndexed { i, col -> col.mapIndexed { row, s -> if ((i == 0 && row == 0 && n >= 1) || (i == 2 && row == 1 && n >= 2) || (i == 4 && row == 2 && n >= 3)) FiveReel.STAR else s } }
        val m = fiveEase(t, 2f, 2.5f)
        fiveMini(box, g, emptyList(), if (n >= 3) setOf(0 to 0, 2 to 1, 4 to 2) else emptySet(), m, ink, if (m > .5f) "10 free spins" else null)
    },
    GuidePage("Auto spin, fair play", "Auto keeps spinning until you stop it. Over time it pays back 97 of every 100 chips.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = fiveEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.56f + (i / 3) * .24f) - (1f - k) * u * .2f), u * .07f, listOf(25, 100, 5, 100, 500, 25)[i], ink, 3 + i % 3) }
        rotate(t * 120f, Offset(size.width / 2, size.height * .24f)) {
            val c = Offset(size.width / 2, size.height * .24f); val r = u * .16f
            drawArc(Color(0xFF14A098).copy(alpha = .35f), 0f, 300f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(u * .03f, cap = StrokeCap.Round))
        }
        chanceSign("97 in 100", Offset(size.width / 2, size.height * .24f), u * .12f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFB02E))), Color(0xFF3FE0C8))
    }
)

/** The cover: the teal jewel machine with a wild line lit. */
internal fun DrawScope.fiveReelCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height) * .92f
    val box = Rect(center.x - u * .48f, center.y - u * .36f, center.x + u * .48f, center.y + u * .36f)
    drawWinGlow(center, u * .6f, .6f, Color(0xFF6FF0D8))
    fiveMini(box, listOf(listOf(3, 7, 1), listOf(2, 8, 4), listOf(0, 7, 5), listOf(6, 7, 3), listOf(4, 7, 2)), listOf(0), (0..4).map { it to 1 }.toSet(), 0f, ink, "Five Reels")
}
