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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun SandsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SandsMachine(game, state, store, endless) }
}

private val SandsGold = Color(0xFFFFD45E)
private val SandsLapis = Color(0xFF1F3C8F)
private val SandsDrum = Color(0xFFF7EBCB)
private val SandsLineColours = List(10) { Color.hsv((it * 137.5f + 20f) % 360f, .62f, 1f) }

/** The temple cabinet hugs the reels: a frieze and sign on top, ten line gems down each side, a message strip and three readouts below. */
private class SandsPlan(size: Size, d: Density) {
    val dp: Float; val cab: Rect; val inner: Rect; val rim: Float; val marquee: Rect; val window: Rect; val reels: List<Rect>; val cell: Float; val banner: Rect; val leds: List<Rect>; val tabR: Float
    val left: List<Offset>; val right: List<Offset>
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height; rim = 10 * dp; val pad = rim + 7 * dp
            val availW = w - 6 * dp - 2 * pad; val availH = h - 6 * dp - 2 * pad
            val mh = (availH * .14f).coerceIn(38 * dp, 68 * dp); val lh = (availH * .11f).coerceIn(42 * dp, 54 * dp); val bh = (availH * .07f).coerceIn(30 * dp, 36 * dp)
            val tabW = (availW * .035f).coerceIn(10 * dp, 16 * dp); val gap = 7 * dp; val rg = 4 * dp
            val reelW = (availW - 2 * (tabW + gap) - 4 * rg) / 5
            val c = minOf(reelW * 1.2f, (availH - mh - lh - bh - 3 * gap) / 3); cell = c
            val rw = minOf(reelW, c * 1.05f); val winW = 5 * rw + 4 * rg
            val contentW = maxOf(winW + 2 * (tabW + gap), minOf(availW, 320 * dp)); val contentH = mh + gap + 3 * c + gap + bh + gap + lh
            cab = Rect(w / 2 - contentW / 2 - pad, h / 2 - contentH / 2 - pad, w / 2 + contentW / 2 + pad, h / 2 + contentH / 2 + pad)
            inner = cab.deflate(pad)
            marquee = Rect(inner.left, inner.top, inner.right, inner.top + mh)
            window = Rect(inner.center.x - winW / 2, marquee.bottom + gap, inner.center.x + winW / 2, marquee.bottom + gap + 3 * c)
            reels = List(5) { Rect(window.left + it * (rw + rg), window.top, window.left + it * (rw + rg) + rw, window.bottom) }
            banner = Rect(inner.left, window.bottom + gap, inner.right, window.bottom + gap + bh)
            val lr = Rect(inner.left, banner.bottom + gap, inner.right, inner.bottom); val k = (lr.width - gap * 2) / 3
            leds = List(3) { Rect(lr.left + it * (k + gap), lr.top, lr.left + it * (k + gap) + k, lr.bottom) }
            fun tabs(end: Int, x: Float): List<Offset> {
                val y = FloatArray(Sands.LINES)
                for (row in 0..2) { val mine = (0 until Sands.LINES).filter { Sands.Lines[it][end] == row }; mine.forEachIndexed { j, k2 -> y[k2] = window.top + row * c + (j + 1f) / (mine.size + 1f) * c } }
                return List(Sands.LINES) { Offset(x, y[it]) }
            }
            left = tabs(0, window.left - gap / 2 - tabW / 2 + 1 * dp); right = tabs(4, window.right + gap / 2 + tabW / 2 - 1 * dp)
            tabR = minOf(tabW * .38f, c / 5 * .42f).coerceAtLeast(3f * dp)
        }
    }
    fun at(reel: Int, row: Int) = Offset(reels[reel].center.x, window.top + (row + .5f) * cell)
}

@Composable
private fun SandsMachine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SandsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.stops.size == 5 && it.freeLeft >= 0 }
    var now by remember(session) { mutableStateOf(saved ?: Sands.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(200); val sparks = remember(session) { Sparks() }
    val reels = remember(session) { ChanceReels(Sands.Strips.map { it.size }).also { it.place(now.stops) } }
    val counted = remember(session) { Animatable(if (now.spins > 0) now.win.toFloat() else 0f) }
    val mood = remember(session) { Animatable(if (now.freeLeft > 0) 1f else 0f) }
    val grow = remember(session) { Animatable(if (now.spread.isNotEmpty()) 1f else 0f) }
    val pages = remember(session) { Animatable(0f) }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }
    var pays by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var party by remember(session) { mutableStateOf(false) }
    var reading by remember(session) { mutableStateOf(false) }
    var focus by remember(session) { mutableStateOf(-2) }
    val first = remember(session) { now.spins }
    var plan by remember(session) { mutableStateOf<SandsPlan?>(null) }; val goal = Sands.goal(level)
    val clock by rememberChanceClock(busy || party || mood.isRunning || reading)

    fun spin() {
        if (busy || finished || reading) return
        val lent = now.loans; val next = Sands.spin(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        now = next; busy = true; party = false; cheer = null; focus = -2; pays = false
        store.playClip("chance_reels.wav", if (next.wasFree) 3 else 0, .4f); store.playClip("sand_sweep.wav", 0, .25f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        // Two books down and more reels to come: the rest slow down, one by one.
        val times = FloatArray(5); var seen = 0; var extra = 0f
        for (i in 0..4) { if (seen >= 2) extra += if (quick) .3f else .65f; times[i] = (if (quick) .3f + i * .1f else .62f + i * .24f) + extra; if (Sands.shows(next.stops, i, Sands.BOOK)) seen++ }
        scope.launch {
            counted.snapTo(0f); grow.snapTo(0f)
            var books = 0
            reels.spin(next.stops, { times[it] }) { i ->
                store.playClip("chance_reel_stop.wav", i, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (Sands.shows(next.stops, i, Sands.BOOK)) { books++; store.playClip("marimba_win_note.wav", 4 + books * 2, .42f) }
            }
            view = next; busy = false
        }
    }

    LaunchedEffect(session, view.spins) {
        val s = view; if (finished) return@LaunchedEffect
        val fresh = s.spins > first
        if (endless && fresh) store.updateVaultBestScore(game, s.best)
        if (fresh) {
            // The chosen symbol rises to fill its reels before anything is counted.
            if (s.spread.isNotEmpty()) { party = true; store.playClip("sand_brush_soft.wav", 0, .5f); store.playClip("chance_bonus.wav", 2, .4f); grow.animateTo(1f, tween(700)); tablePause(250) }
            if (s.win > 0) {
                val base = (if (s.wasFree) s.freeBet else s.staked).coerceAtLeast(1); val k = s.win / base; val big = k >= 10
                party = true; focus = -1
                store.playClip("coins_in.wav", 0, if (big) .6f else .36f)
                plan?.let { p -> for (i in 0..4) for (row in 0..2) if (sandsLit(s, -1, i, row)) sparks.burst(p.at(i, row), if ((i + row) % 2 == 0) SandsGold else Color(0xFF6FD0FF), p.cell * .4f, if (big) 8 else 3, .9f) }
                haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                if (big) { cheer = if (k >= 50) "Treasure!" else "Big win!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
                val steps = (k + 1).coerceIn(2, 16)
                launch { repeat(steps) { tablePause(70); store.playClip("marimba_win_note.wav", (it * 12 / steps).coerceAtMost(12), .28f) } }
                counted.animateTo(s.win.toFloat(), tween(steps * 70, easing = LinearEasing))
                tablePause(if (big) 1200 else 450); cheer = null
            }
            if (s.started) {
                // The book opens and its pages turn until they settle on the chosen symbol.
                launch { mood.animateTo(1f, tween(700)) }
                store.playClip("chance_bonus.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (!s.wasFree) { reading = true; pages.snapTo(0f); launch { repeat(9) { tablePause(150 + it * 22); store.playClip("sand_brush_soft.wav", it, .3f) } }; pages.animateTo(1f, tween(2300, easing = LinearEasing)); tablePause(500)
                    cheer = "10 free spins: ${Sands.Plural[s.special]}"; tablePause(1500); cheer = null; reading = false }
                else { cheer = "10 more free spins!"; tablePause(1500); cheer = null }
            }
            if (s.wasFree && s.freeLeft == 0) {
                cheer = "Free spins won ${grouped(s.freeWon)}"; store.playClip("glass_clink_chime.wav", 4, .45f); tablePause(1700); cheer = null
                mood.animateTo(0f, tween(600))
            }
            party = false
        }
        if (Sands.reached(s)) { tablePause(500); finished = true; auto = false; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", Sands.stars(s)); return@LaunchedEffect }
        if (s.freeLeft > 0) { tablePause(if (fresh) 650 else 1200); if (!busy) spin(); return@LaunchedEffect }
        if (auto && fresh) { if (s.chips < Sands.Bets[0]) { auto = false; store.showToast("Auto stopped: you are out of chips.") } else { tablePause(if (s.win > 0) 650 else 380); if (auto && !busy) { spin(); return@LaunchedEffect } } }
        if (fresh && s.lines.size > 1) { repeat(2) { for (k in s.lines.indices) { focus = k; party = true; tablePause(1100) } }; focus = -1; party = false }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (sandsShown(now, view, busy, counted.value).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(sandsShown(now, view, busy, counted.value)), "best win" to grouped(view.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val free = if (busy) now.wasFree else now.freeLeft > 0
                ChanceBetBar(now.bet, !busy && !free && now.bet > Sands.Bets[0], !busy && !free && Sands.raise(now) != now, { store.playChipClink(); now = Sands.lower(now); view = view.copy(bet = now.bet) }, { store.playChipClink(); now = Sands.raise(now); view = view.copy(bet = now.bet) },
                    if (busy) "Stop" else if (free) "Free spin" else "Spin", reading, { if (busy) reels.slam() else spin() }, wide)
                val autoTool: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Autorenew, "Auto", active = auto, ready = !finished) { auto = !auto; store.playTap(); if (auto && !busy) spin() } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val table: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Info, "Pays", active = pays, ready = !busy) { pays = !pays; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !auto && !free) }
                if (wide) ToolGrid(Modifier.fillMaxWidth(), false, autoTool, fast, mode) else ToolGrid(Modifier.fillMaxWidth(), false, autoTool, fast, table, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { SandsPlan(area, density) }
            SideEffect { plan = here }
            val icon = (here.cell * .86f).roundToInt().coerceAtLeast(8)
            val sprites = remember(icon, density) { ChanceSprites(icon, icon, density, 10) { sandsSymbol(it) } }
            LaunchedEffect(sprites) { var more = true; while (more) withFrameNanos { more = sprites.warm() } }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = sandsWords(view, busy) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (pays) { pays = false; store.playTap() } else if (!busy && here.banner.contains(down.position)) { pays = true; store.playTap() } else if (busy && here.window.inflate(12 * here.dp).contains(down.position)) reels.slam()
                }
            }) {
                reels.frame
                val m = mood.value
                sandsCabinet(here, dark, m, clock, busy || party, ink)
                val showWin = !busy && view.spins > first && view.win > 0 && focus != -2
                for (i in 0..4) drawChanceReel(reels, i, Sands.Strips[i], here.reels[i], 3, sprites, SandsDrum, { row -> showWin && sandsLit(view, focus, i, row) }, if (showWin) .22f else 0f)
                // The chosen symbol rising to fill whole reels.
                if (!busy && view.spread.isNotEmpty() && view.spins > first) for (i in view.spread) sandsSpread(here, i, view.special, grow.value, clock, sprites)
                chanceChrome(here.window.inflate(6 * here.dp), 12 * here.dp, 6 * here.dp, Color(0xFFE8C77A))
                val shown = if (!showWin) emptyList() else if (focus >= 0) listOfNotNull(view.lines.getOrNull(focus)) else view.lines
                sandsTabs(here, shown.map { it.line }.toSet())
                for (l in shown) sandsLinePath(here, l.line, focus >= 0, clock)
                sandsBanner(here, sandsMessage(now, view, busy, showWin, focus), m, ink)
                chanceLed(here.leds[0], "Chips", grouped(sandsShown(now, view, busy, counted.value)), ink, dp = here.dp)
                val freeNow = if (busy) now.wasFree else now.freeLeft > 0
                chanceLed(here.leds[1], if (freeNow) "Free bet" else "Bet", grouped(if (freeNow) now.freeBet else now.bet), ink, Color(0xFFFF8A5B), here.dp)
                chanceLed(here.leds[2], "Win", grouped(counted.value.roundToInt()), ink, Color(0xFF7CF29A), here.dp)
                if (reading) sandsBookOpen(here, view.special, pages.value, sprites, ink)
                if (pays) sandsPays(here, now.bet, sprites, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }

    LaunchedEffect(session) { if (Sands.reached(now) && !finished && now.spins == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", Sands.stars(now)) } }
}

private fun sandsShown(now: SandsState, view: SandsState, busy: Boolean, counted: Float) = if (busy) now.chips - now.win else view.chips - (view.win - counted.roundToInt()).coerceAtLeast(0)

private fun sandsLit(s: SandsState, focus: Int, reel: Int, row: Int): Boolean {
    val lines = if (focus >= 0) listOfNotNull(s.lines.getOrNull(focus)) else s.lines
    if (lines.any { reel < it.count && Sands.Lines[it.line][reel] == row }) return true
    return focus < 0 && (s.books >= 3 && Sands.at(s.stops, reel, row) == Sands.BOOK || reel in s.spread)
}

private fun sandsMessage(now: SandsState, view: SandsState, busy: Boolean, showWin: Boolean, focus: Int): String = when {
    busy && now.wasFree -> "Free spin ${now.freeTotal - now.freeLeft} of ${now.freeTotal - (if (now.started) Sands.FREE else 0)} · ${Sands.Plural[now.special]} spread"
    busy -> "Good luck!"
    showWin && focus >= 0 -> view.lines.getOrNull(focus)?.let { "Line ${it.line + 1}: ${it.count} ${Sands.Plural[it.symbol]} pay ${grouped(it.pay)}" } ?: ""
    view.freeLeft > 0 -> "${view.freeLeft} free spins left · won ${grouped(view.freeWon)}"
    showWin && view.spreadPay > 0 -> "${view.spread.size} reels of ${Sands.Plural[view.special]} pay ${grouped(view.spreadPay)}"
    showWin && view.bookPay > 0 && view.lines.isEmpty() -> "${view.books} books pay ${grouped(view.bookPay)}"
    showWin -> "${view.lines.size} ${if (view.lines.size == 1) "line wins" else "lines win"} ${grouped(view.win)}"
    view.spins == 0 -> "Tap here for the pay table"
    else -> "10 lines · ${grouped(now.bet / Sands.LINES)} a line"
}

private fun sandsWords(s: SandsState, busy: Boolean) = buildString {
    append("Book of Sands. ${s.chips} chips, bet ${s.bet}. ")
    if (s.freeLeft > 0) append("${s.freeLeft} free spins left, ${Sands.Plural[s.special]} spread. ")
    if (busy) append("The reels are spinning.") else if (s.spins > 0) append(if (s.win > 0) "You win ${s.win}." else "No win.")
}

// ==================== THE TEMPLE CABINET ====================

private fun DrawScope.sandsCabinet(p: SandsPlan, dark: Boolean, mood: Float, t: Float, chase: Boolean, ink: TextMeasurer) {
    val c = p.cab; val round = 22 * p.dp
    // Warm desert light behind the temple; a starry night in the free spins.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(Color(0xFFFFC46A), Color(0xFF5A7BFF), mood).copy(alpha = if (dark) .26f else .3f), Color.Transparent), c.center, c.width * .85f), c.width * .85f, c.center)
    for (i in 0..5) drawRoundRect(Color.Black.copy(alpha = .06f), c.topLeft + Offset(0f, i * 1.4f * p.dp), c.size, CornerRadius(round))
    val sand = if (dark) listOf(Color(0xFF8A6534), Color(0xFF5E4020), Color(0xFF3A2610)) else listOf(Color(0xFFE9C489), Color(0xFFC99A55), Color(0xFF9C6E32))
    val night = listOf(Color(0xFF2B3A86), Color(0xFF1A2260), Color(0xFF0C1036))
    drawRoundRect(Brush.verticalGradient(List(3) { lerp(sand[it], night[it], mood) }, c.top, c.bottom), c.topLeft, c.size, CornerRadius(round))
    // Courses of cut stone.
    clipRect(c.left, c.top, c.right, c.bottom) {
        val course = 18 * p.dp; var y = c.top + course; var row = 0
        while (y < c.bottom) {
            drawLine(Color.Black.copy(alpha = .10f), Offset(c.left, y), Offset(c.right, y), p.dp)
            var x = c.left + (if (row % 2 == 0) 0f else course * 1.4f); while (x < c.right) { drawLine(Color.Black.copy(alpha = .08f), Offset(x, y - course), Offset(x, y), p.dp); x += course * 2.8f }
            y += course; row++
        }
        if (mood > 0f) for (k in 0 until 40) { val sx = c.left + (k * 97.3f % 1f + (k * .618f) % 1f) % 1f * c.width; val sy = c.top + ((k * .382f) % 1f) * c.height; drawCircle(Color.White.copy(alpha = mood * (.35f + .35f * sin(t * 2f + k))), p.dp * (1f + k % 3 * .5f), Offset(sx, sy)) }
    }
    drawRoundRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .2f)), c.left, c.right), c.topLeft, c.size, CornerRadius(round))
    chanceChrome(c, round, p.rim, Color(0xFFF0C766))
    // The sign: lapis glass with a winged sun over the name.
    val m = p.marquee
    chanceGlass(m, 14 * p.dp, lerp(Color(0xFF0B1A4A), Color(0xFF080A2A), mood), lerp(SandsLapis, Color(0xFF3A2A9E), mood), p.dp)
    val title = if (mood > .5f) "Free spins" else "Book of Sands"
    val cap = minOf(m.height * .46f, m.width * .9f / (title.length * .62f))
    sandsWings(Offset(m.center.x, m.top + m.height * .2f), m.height * .2f, minOf(m.width * .3f, m.height * 1.4f), SandsGold.copy(alpha = .75f))
    chanceSign(title, m.center + Offset(0f, m.height * .1f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), SandsGold, Color(0xFFD9860C)), m.center.y - cap * .4f, m.center.y + cap * .6f), lerp(Color(0xFFFFB84A), Color(0xFF8FA8FF), mood).copy(alpha = .8f))
    val lamp = (m.height * .065f).coerceIn(2.4f * p.dp, 4f * p.dp)
    chanceBulbs(m.deflate(lamp * 1.7f), 10 * p.dp, ((m.width + m.height) * 2 / (lamp * 5.6f)).toInt(), lamp, t, chase, lerp(Color(0xFFFFD86A), Color(0xFFB8C8FF), mood))
    drawRoundRect(Color(0xFF1A1206), p.window.topLeft - Offset(2 * p.dp, 2 * p.dp), Size(p.window.width + 4 * p.dp, p.window.height + 4 * p.dp), CornerRadius(8 * p.dp))
}

/** A winged sun disc: a gold disc with two swept wings of feathers. */
private fun DrawScope.sandsWings(c: Offset, r: Float, span: Float, colour: Color) {
    for (sx in listOf(-1f, 1f)) for (k in 0..3) {
        val y = c.y - r * .3f + k * r * .28f; val len = span * (1f - k * .18f)
        drawLine(colour.copy(alpha = colour.alpha * (1f - k * .15f)), Offset(c.x + sx * r * 1.1f, y), Offset(c.x + sx * len, y - r * .25f), r * .22f, StrokeCap.Round)
    }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C4), SandsGold, Color(0xFFD9860C)), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c)
}

private fun DrawScope.sandsTabs(p: SandsPlan, lit: Set<Int>) {
    for (k in 0 until Sands.LINES) for (c in listOf(p.left[k], p.right[k])) {
        val on = k in lit; val r = if (on) p.tabR * 1.45f else p.tabR; val col = SandsLineColours[k]
        if (on) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .7f), Color.Transparent), c, r * 3.2f), r * 3.2f, c)
        drawCircle(Color.Black.copy(alpha = .35f), r * 1.15f, c + Offset(0f, r * .2f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .6f), col, lerp(col, Color.Black, .45f)), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
        drawCircle(Color.White.copy(alpha = if (on) .9f else .55f), r * .3f, c - Offset(r * .3f, r * .3f))
    }
}

private fun DrawScope.sandsLinePath(p: SandsPlan, line: Int, alone: Boolean, t: Float) {
    val rows = Sands.Lines[line]; val col = SandsLineColours[line]
    val path = Path().apply { moveTo(p.left[line].x, p.left[line].y); for (i in 0..4) { val c = p.at(i, rows[i]); lineTo(c.x, c.y) }; lineTo(p.right[line].x, p.right[line].y) }
    val pulse = if (alone) .75f + .25f * sin(t * 7f) else 1f
    drawPath(path, col.copy(alpha = .32f * pulse), style = Stroke(10 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.Black.copy(alpha = .35f), style = Stroke(4.6f * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, col, style = Stroke(3 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = .6f), style = Stroke(1 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The chosen symbol filling reel [i]: a gold-framed panel rising from the middle, the symbol large inside. */
private fun DrawScope.sandsSpread(p: SandsPlan, i: Int, sym: Int, k: Float, t: Float, sprites: ChanceSprites) {
    if (sym < 0) return
    val r = p.reels[i]; val h = r.height * (.34f + .66f * k); val box = Rect(r.left, r.center.y - h / 2, r.right, r.center.y + h / 2)
    // A glowing gold column; the symbol fills every row of it as it grows from the middle.
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFEDB8), Color(0xFFE9B256), Color(0xFFFFEDB8)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(8 * p.dp))
    drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = .35f), Color.White.copy(alpha = 0f)), r.left + r.width * ((t * .7f) % 1.6f - .5f), r.left + r.width * ((t * .7f) % 1.6f + .1f)), box.topLeft, box.size)
    val cell = r.height / 3; val s = minOf(r.width, cell) * .9f
    clipRect(box.left, box.top, box.right, box.bottom) { for (row in 0..2) { val cy = r.top + cell * (row + .5f); chanceImage(sprites.sharp(sym), Rect(r.center.x - s / 2, cy - s / 2, r.center.x + s / 2, cy + s / 2)) } }
    drawRoundRect(SandsGold.copy(alpha = .7f + .3f * sin(t * 5f)), box.topLeft, box.size, CornerRadius(8 * p.dp), style = Stroke(3 * p.dp))
}

/** The open book over the reels, its pages turning to show symbol after symbol until [k] reaches 1 on the chosen one. */
private fun DrawScope.sandsBookOpen(p: SandsPlan, sym: Int, k: Float, sprites: ChanceSprites, ink: TextMeasurer) {
    drawRect(Color.Black.copy(alpha = .45f), p.window.topLeft, p.window.size)
    val w = minOf(p.window.width * .8f, p.window.height * 1.3f); val h = w * .62f; val c = p.window.center; val book = Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
    drawRoundRect(Color(0xFF5A2A10), book.topLeft - Offset(6 * p.dp, 6 * p.dp), Size(book.width + 12 * p.dp, book.height + 12 * p.dp), CornerRadius(10 * p.dp))
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE8D3A0), Color(0xFFFFF4D6), Color(0xFFD9BE84), Color(0xFFFFF4D6), Color(0xFFE8D3A0)), book.left, book.right), book.topLeft, book.size, CornerRadius(6 * p.dp))
    drawLine(Color(0xFF8A6A3A), Offset(c.x, book.top), Offset(c.x, book.bottom), 2 * p.dp)
    // Pages flip ever slower; each shows a symbol on the right-hand page.
    val flips = 12; val pos = (1f - (1f - k) * (1f - k)) * flips; val shown = if (k >= 1f) sym else ((pos.toInt() * 5 + sym + 1) % Sands.BOOK)
    val s = minOf(book.width * .4f, book.height * .8f); val right = Offset(book.left + book.width * .75f, c.y)
    chanceImage(sprites.sharp(shown), Rect(right.x - s / 2, right.y - s / 2, right.x + s / 2, right.y + s / 2))
    sandsGlyphs(Rect(book.left + book.width * .08f, book.top + book.height * .14f, c.x - book.width * .06f, book.bottom - book.height * .14f), p.dp)
    val f = pos - pos.toInt(); if (k < 1f) { val x = c.x + (book.width / 2) * cos(f * PI.toFloat()); val page = Path().apply { moveTo(c.x, book.top); lineTo(x, book.top + h * .04f); lineTo(x, book.bottom - h * .04f); lineTo(c.x, book.bottom); close() }; drawPath(page, Color(0xFFFFF8E2).copy(alpha = .92f)); drawPath(page, Color(0xFF8A6A3A).copy(alpha = .5f), style = Stroke(p.dp)) }
    if (k >= 1f) drawWinGlow(right, s * .9f, .8f)
}

/** Rows of small made-up picture writing for a page. */
private fun DrawScope.sandsGlyphs(r: Rect, dp: Float) {
    val ink = Color(0xFF6A4A20).copy(alpha = .6f); val rows = 5; val h = r.height / rows
    for (j in 0 until rows) for (i in 0 until 5) { val c = Offset(r.left + (i + .5f) * r.width / 5, r.top + (j + .5f) * h); val s = minOf(h, r.width / 5) * .3f
        when ((i * 3 + j * 7) % 5) { 0 -> drawCircle(ink, s * .5f, c, style = Stroke(dp)); 1 -> drawLine(ink, c - Offset(s, 0f), c + Offset(s, 0f), dp * 1.4f); 2 -> drawPath(Path().apply { moveTo(c.x - s * .6f, c.y + s * .5f); lineTo(c.x, c.y - s * .6f); lineTo(c.x + s * .6f, c.y + s * .5f) }, ink, style = Stroke(dp)); 3 -> drawArc(ink, 180f, 180f, false, c - Offset(s * .6f, s * .4f), Size(s * 1.2f, s * .8f), style = Stroke(dp)); else -> drawLine(ink, c - Offset(0f, s * .6f), c + Offset(0f, s * .6f), dp * 1.4f) } }
}

private fun DrawScope.sandsBanner(p: SandsPlan, text: String, mood: Float, ink: TextMeasurer) {
    val b = p.banner
    chanceGlass(b, 10 * p.dp, lerp(Color(0xFF1E1206), Color(0xFF0A0C2E), mood), lerp(Color(0xFF6A4614), Color(0xFF2A3A9E), mood), p.dp)
    sandsFit(text, b.center, (b.height * .46f).coerceIn(13 * p.dp, 16 * p.dp), b.width - 20 * p.dp, lerp(SandsGold, Color(0xFFD6E0FF), mood), ink)
}

private fun DrawScope.sandsFit(text: String, c: Offset, cap: Float, maxW: Float, color: Color, ink: TextMeasurer, weight: FontWeight = FontWeight.Black) {
    val m = ink.measure(text, TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = weight))
    val k = minOf(1f, maxW / m.size.width.coerceAtLeast(1))
    withTransform({ scale(k, k, c) }) { drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

/** The pay sheet over the reels: each symbol's pays at the bet now, then the book. */
private fun DrawScope.sandsPays(p: SandsPlan, bet: Int, sprites: ChanceSprites, ink: TextMeasurer) {
    val r = Rect(p.inner.left, p.marquee.bottom + 4 * p.dp, p.inner.right, p.inner.bottom)
    drawRoundRect(Color.Black.copy(alpha = .4f), r.topLeft + Offset(0f, 3 * p.dp), r.size, CornerRadius(14 * p.dp))
    chanceGlass(r, 14 * p.dp, Color(0xFF140C04), Color(0xFF5A3A12), p.dp)
    val body = r.deflate(10 * p.dp); val rows = 13; val h = body.height / rows; val cap = (h * .5f).coerceIn(11 * p.dp, 15 * p.dp)
    val cols = listOf(body.left + body.width * .44f, body.left + body.width * .6f, body.left + body.width * .78f, body.right - 4 * p.dp)
    sideWords("Line pays", Offset(body.left + 4 * p.dp, body.top + h / 2), cap, Color.White.copy(alpha = .7f), ink)
    listOf("2", "3", "4", "5").forEachIndexed { j, s -> sideWords(s, Offset(cols[j], body.top + h / 2), cap, Color.White.copy(alpha = .7f), ink, right = true) }
    val s = (h * .9f).coerceAtMost(body.width * .11f)
    for (k in 0..9) {
        val y = body.top + (k + 1.5f) * h; val sym = 9 - k
        if (k % 2 == 0) drawRoundRect(Color.White.copy(alpha = .05f), Offset(body.left, y - h / 2), Size(body.width, h), CornerRadius(6 * p.dp))
        chanceImage(sprites.sharp(sym), Rect(body.left + 4 * p.dp, y - s / 2, body.left + 4 * p.dp + s, y + s / 2))
        if (sym == Sands.BOOK) Sands.BookPays.forEachIndexed { j, x -> sideWords(grouped(x * bet), Offset(cols[j + 1], y), cap, Color(0xFF9FC4FF), ink, right = true, weight = FontWeight.Black) }
        else Sands.Pays[sym].forEachIndexed { j, x -> if (x > 0) sideWords(grouped(x * bet / Sands.LINES), Offset(cols[j], y), cap, SandsGold, ink, right = true, weight = FontWeight.Black) }
    }
    sandsFit("The book fills in for all and pays anywhere", Offset(r.center.x, body.bottom - h * 1.5f), cap * .9f, body.width, Color.White.copy(alpha = .85f), ink, FontWeight.Bold)
    sandsFit("3 books: 10 free spins with a spreading symbol", Offset(r.center.x, body.bottom - h / 2), cap * .9f, body.width, Color.White.copy(alpha = .85f), ink, FontWeight.Bold)
}

// ==================== THE SYMBOLS ====================

internal fun DrawScope.sandsSymbol(sym: Int) = sandsSymbolAt(sym, center, minOf(size.width, size.height))

internal fun DrawScope.sandsSymbolAt(sym: Int, c: Offset, s: Float) {
    when (sym) {
        Sands.PAPYRUS -> sandsPapyrus(c, s); Sands.LOTUS -> sandsLotus(c, s); Sands.ANKH -> sandsAnkh(c, s); Sands.JAR -> sandsJar(c, s); Sands.SCARAB -> sandsScarab(c, s)
        Sands.CAT -> sandsCat(c, s); Sands.FALCON -> sandsFalcon(c, s); Sands.MASK -> sandsMask(c, s); Sands.EXPLORER -> sandsExplorer(c, s); else -> sandsBook(c, s)
    }
}

private fun DrawScope.sandsShadow(c: Offset, w: Float, h: Float) = drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h))
private val SandsGoldRamp = listOf(Color(0xFFFFF4C4), Color(0xFFF2C14E), Color(0xFFB07A1A))
private fun sandsGilt(a: Offset, b: Offset) = Brush.linearGradient(SandsGoldRamp, a, b)

private fun DrawScope.sandsPapyrus(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .42f), s * .4f, s * .08f)
    for (k in -1..1) { val top = c + Offset(k * s * .16f, -s * .12f); drawLine(Color(0xFF3E8A3A), c + Offset(k * s * .04f, s * .42f), top, s * .045f, StrokeCap.Round)
        val fan = Path().apply { moveTo(top.x, top.y); for (j in 0..8) { val a = (-150f + j * 15f + k * 10f) * PI.toFloat() / 180f; lineTo(top.x + cos(a) * s * .24f, top.y + sin(a) * s * .24f) }; close() }
        drawPath(fan, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB8E86A), Color(0xFF4E9A2E)), top, s * .26f)); drawPath(fan, Color(0xFF2A5A1A).copy(alpha = .5f), style = Stroke(s * .012f)) }
}

private fun DrawScope.sandsLotus(c: Offset, s: Float) {
    val o = c + Offset(0f, s * .08f)
    drawOval(Color(0xFF3E9A7A), Offset(o.x - s * .36f, o.y + s * .18f), Size(s * .72f, s * .16f))
    for (k in -3..3) { val a = k * 22f; val tip = o + Offset(sin(a * PI.toFloat() / 180f) * s * .36f, -cos(a * PI.toFloat() / 180f) * s * .36f)
        val petal = Path().apply { moveTo(o.x, o.y + s * .16f); quadraticTo(o.x + (tip.x - o.x) * .4f - s * .1f, (o.y + tip.y) / 2, tip.x, tip.y); quadraticTo(o.x + (tip.x - o.x) * .4f + s * .1f, (o.y + tip.y) / 2, o.x, o.y + s * .16f); close() }
        drawPath(petal, Brush.verticalGradient(listOf(Color(0xFFFFE0EE), Color(0xFFF27AAE), Color(0xFFC23A7A)), tip.y, o.y + s * .16f)); drawPath(petal, Color(0xFF8A1A50).copy(alpha = .4f), style = Stroke(s * .01f)) }
}

private fun DrawScope.sandsAnkh(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .43f), s * .36f, s * .08f)
    val stroke = s * .11f; val b = sandsGilt(c - Offset(s * .3f, s * .4f), c + Offset(s * .3f, s * .4f))
    drawOval(b, Offset(c.x - s * .14f, c.y - s * .44f), Size(s * .28f, s * .34f), style = Stroke(stroke))
    drawLine(b, Offset(c.x - s * .3f, c.y - s * .04f), Offset(c.x + s * .3f, c.y - s * .04f), stroke, StrokeCap.Round)
    drawLine(b, Offset(c.x, c.y - s * .06f), Offset(c.x, c.y + s * .42f), stroke, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = .5f), Offset(c.x - s * .02f, c.y + s * .02f), Offset(c.x - s * .02f, c.y + s * .36f), stroke * .25f, StrokeCap.Round)
}

private fun DrawScope.sandsJar(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .43f), s * .4f, s * .08f)
    val body = Path().apply { moveTo(c.x - s * .14f, c.y - s * .16f); cubicTo(c.x - s * .34f, c.y, c.x - s * .26f, c.y + s * .38f, c.x - s * .12f, c.y + s * .42f); lineTo(c.x + s * .12f, c.y + s * .42f); cubicTo(c.x + s * .26f, c.y + s * .38f, c.x + s * .34f, c.y, c.x + s * .14f, c.y - s * .16f); close() }
    drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF8FD6E8), Color(0xFF2E8AB0), Color(0xFF145A7A)), c.x - s * .3f, c.x + s * .3f))
    for (k in 0..2) drawLine(SandsGold, Offset(c.x - s * .24f, c.y + s * (.02f + k * .12f)), Offset(c.x + s * .24f, c.y + s * (.02f + k * .12f)), s * .022f)
    drawOval(sandsGilt(c - Offset(s * .2f, s * .4f), c + Offset(s * .2f, 0f)), Offset(c.x - s * .17f, c.y - s * .42f), Size(s * .34f, s * .3f))
    drawCircle(Color(0xFF1A2A4A), s * .025f, c + Offset(-s * .06f, -s * .28f)); drawCircle(Color(0xFF1A2A4A), s * .025f, c + Offset(s * .06f, -s * .28f))
}

private fun DrawScope.sandsScarab(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .42f), s * .46f, s * .08f)
    for (k in 0..2) for (sx in listOf(-1f, 1f)) drawLine(Color(0xFF2A1A0A), c + Offset(sx * s * .12f, s * (-.02f + k * .14f)), c + Offset(sx * s * .34f, s * (-.1f + k * .2f)), s * .03f, StrokeCap.Round)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8FF0D0), Color(0xFF1F9A8A), Color(0xFF0A4A50)), c - Offset(s * .08f, 0f), s * .4f), Offset(c.x - s * .22f, c.y - s * .14f), Size(s * .44f, s * .54f))
    drawLine(Color(0xFF0A3A3A), Offset(c.x, c.y - s * .12f), Offset(c.x, c.y + s * .4f), s * .02f)
    drawOval(sandsGilt(c - Offset(s * .14f, s * .36f), c + Offset(s * .14f, -s * .14f)), Offset(c.x - s * .14f, c.y - s * .32f), Size(s * .28f, s * .2f))
    drawCircle(sandsGilt(c - Offset(s * .3f, s * .5f), c + Offset(s * .3f, -s * .3f)), s * .12f, c + Offset(0f, -s * .38f), style = Stroke(s * .03f))
}

private fun DrawScope.sandsCat(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .44f), s * .44f, s * .08f)
    val body = Path().apply {
        moveTo(c.x - s * .2f, c.y + s * .42f); cubicTo(c.x - s * .26f, c.y + s * .1f, c.x - s * .12f, c.y - s * .04f, c.x - s * .1f, c.y - s * .14f)
        lineTo(c.x - s * .14f, c.y - s * .42f); lineTo(c.x - s * .03f, c.y - s * .3f); lineTo(c.x + s * .05f, c.y - s * .3f); lineTo(c.x + s * .14f, c.y - s * .42f); lineTo(c.x + s * .12f, c.y - s * .12f)
        cubicTo(c.x + s * .16f, c.y, c.x + s * .28f, c.y + s * .2f, c.x + s * .22f, c.y + s * .42f); close()
    }
    drawPath(body, Brush.linearGradient(listOf(Color(0xFF4A4A6A), Color(0xFF14142A)), c - Offset(s * .2f, s * .4f), c + Offset(s * .2f, s * .4f)))
    drawArc(Color(0xFF14142A), 0f, 160f, false, Offset(c.x + s * .12f, c.y + s * .2f), Size(s * .22f, s * .22f), style = Stroke(s * .04f, cap = StrokeCap.Round))
    drawCircle(SandsGold, s * .03f, c + Offset(-s * .05f, -s * .22f)); drawCircle(SandsGold, s * .03f, c + Offset(s * .06f, -s * .22f))
    drawCircle(sandsGilt(c, c + Offset(s * .1f, s * .1f)), s * .035f, c + Offset(-s * .1f, -s * .1f), style = Stroke(s * .015f))
    drawLine(SandsGold, Offset(c.x - s * .1f, c.y - s * .06f), Offset(c.x + s * .1f, c.y - s * .06f), s * .03f)
}

private fun DrawScope.sandsFalcon(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .43f), s * .44f, s * .08f)
    val head = Path().apply { moveTo(c.x - s * .26f, c.y + s * .42f); lineTo(c.x - s * .26f, c.y - s * .06f); cubicTo(c.x - s * .24f, c.y - s * .38f, c.x + s * .08f, c.y - s * .44f, c.x + s * .2f, c.y - s * .24f); quadraticTo(c.x + s * .36f, c.y - s * .16f, c.x + s * .3f, c.y - s * .02f); lineTo(c.x + s * .14f, c.y - s * .08f); lineTo(c.x + s * .16f, c.y + s * .42f); close() }
    drawPath(head, Brush.linearGradient(listOf(Color(0xFFC88A4A), Color(0xFF7A4A1E)), c - Offset(s * .3f, s * .4f), c + Offset(s * .3f, s * .4f)))
    // The cloth headdress in blue and gold stripes.
    for (k in 0..4) drawLine(if (k % 2 == 0) SandsLapis else SandsGold, Offset(c.x - s * .26f, c.y + s * (.0f + k * .09f)), Offset(c.x + s * .1f, c.y + s * (.0f + k * .09f)), s * .05f)
    drawCircle(Color.White, s * .055f, c + Offset(s * .06f, -s * .2f)); drawCircle(Color(0xFF1A1A1A), s * .03f, c + Offset(s * .07f, -s * .2f))
    drawLine(Color(0xFF1A1A1A), c + Offset(s * .03f, -s * .14f), c + Offset(-s * .02f, -s * .02f), s * .025f, StrokeCap.Round)
}

private fun DrawScope.sandsMask(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .44f), s * .5f, s * .08f)
    val hood = Path().apply { moveTo(c.x, c.y - s * .44f); cubicTo(c.x + s * .3f, c.y - s * .44f, c.x + s * .34f, c.y - s * .1f, c.x + s * .4f, c.y + s * .38f); lineTo(c.x - s * .4f, c.y + s * .38f); cubicTo(c.x - s * .34f, c.y - s * .1f, c.x - s * .3f, c.y - s * .44f, c.x, c.y - s * .44f); close() }
    drawPath(hood, sandsGilt(c - Offset(s * .4f, s * .44f), c + Offset(s * .4f, s * .4f)))
    for (k in 0..6) { val y = c.y - s * .3f + k * s * .1f; drawLine(SandsLapis, Offset(c.x - s * .34f, y), Offset(c.x - s * .2f, y + s * .02f), s * .035f); drawLine(SandsLapis, Offset(c.x + s * .34f, y), Offset(c.x + s * .2f, y + s * .02f), s * .035f) }
    drawOval(Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFD9A030)), c.y - s * .28f, c.y + s * .24f), Offset(c.x - s * .18f, c.y - s * .28f), Size(s * .36f, s * .5f))
    for (sx in listOf(-1f, 1f)) { drawOval(Color.White, Offset(c.x + sx * s * .085f - s * .05f, c.y - s * .1f), Size(s * .1f, s * .05f)); drawCircle(Color(0xFF1A1A2A), s * .02f, c + Offset(sx * s * .085f, -s * .075f)); drawLine(Color(0xFF1A1A2A), c + Offset(sx * s * .13f, -s * .075f), c + Offset(sx * s * .19f, -s * .06f), s * .015f) }
    drawRoundRect(SandsLapis, Offset(c.x - s * .03f, c.y + s * .16f), Size(s * .06f, s * .16f), CornerRadius(s * .02f))
}

private fun DrawScope.sandsExplorer(c: Offset, s: Float) {
    sandsShadow(c + Offset(0f, s * .44f), s * .5f, s * .08f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC89A5A), Color(0xFF8A5A2A)), c.y + s * .14f, c.y + s * .44f), Offset(c.x - s * .32f, c.y + s * .16f), Size(s * .64f, s * .28f), CornerRadius(s * .14f))
    drawPath(Path().apply { moveTo(c.x - s * .1f, c.y + s * .16f); lineTo(c.x, c.y + s * .32f); lineTo(c.x + s * .1f, c.y + s * .16f); close() }, Color(0xFFD23A2A))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD9B0), Color(0xFFD89A6A)), c - Offset(s * .05f, s * .05f), s * .26f), s * .2f, c + Offset(0f, -s * .02f))
    drawCircle(Color(0xFF2A1A0A), s * .025f, c + Offset(-s * .07f, -s * .02f)); drawCircle(Color(0xFF2A1A0A), s * .025f, c + Offset(s * .07f, -s * .02f))
    drawArc(Color(0xFF8A3A2A), 20f, 140f, false, Offset(c.x - s * .07f, c.y + s * .02f), Size(s * .14f, s * .08f), style = Stroke(s * .02f, cap = StrokeCap.Round))
    // The sun helmet: a dome over a wide brim.
    drawOval(Color(0xFFB8925A), Offset(c.x - s * .36f, c.y - s * .2f), Size(s * .72f, s * .12f))
    drawArc(Brush.verticalGradient(listOf(Color(0xFFF2DDB0), Color(0xFFC8A46A)), c.y - s * .44f, c.y - s * .12f), 180f, 180f, true, Offset(c.x - s * .22f, c.y - s * .44f), Size(s * .44f, s * .5f))
    drawLine(Color(0xFF6A4A2A), Offset(c.x - s * .21f, c.y - s * .2f), Offset(c.x + s * .21f, c.y - s * .2f), s * .03f)
}

private fun DrawScope.sandsBook(c: Offset, s: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(SandsGold.copy(alpha = .55f), Color.Transparent), c, s * .5f), s * .5f, c)
    val w = s * .7f; val h = s * .82f; val r = Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
    drawRoundRect(Color(0xFFF6E9C8), r.topLeft + Offset(s * .04f, s * .03f), r.size, CornerRadius(s * .04f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF8A2A1A), Color(0xFF4A1208)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(s * .05f))
    drawRoundRect(sandsGilt(r.topLeft, r.bottomRight), r.topLeft + Offset(s * .04f, s * .04f), Size(w - s * .08f, h - s * .08f), CornerRadius(s * .03f), style = Stroke(s * .025f))
    for (sx in listOf(-1f, 1f)) for (k in 0..2) drawLine(SandsGold.copy(alpha = .9f), Offset(c.x + sx * s * .08f, c.y - s * .1f + k * s * .05f), Offset(c.x + sx * s * .24f, c.y - s * .16f + k * s * .07f), s * .03f, StrokeCap.Round)
    drawCircle(sandsGilt(c - Offset(s * .1f, s * .2f), c + Offset(s * .1f, 0f)), s * .08f, c + Offset(0f, -s * .1f))
    drawLine(SandsGold, Offset(c.x - s * .16f, c.y + s * .18f), Offset(c.x + s * .16f, c.y + s * .18f), s * .02f); drawLine(SandsGold, Offset(c.x - s * .12f, c.y + s * .25f), Offset(c.x + s * .12f, c.y + s * .25f), s * .02f)
}

// ==================== HOW TO PLAY ====================

/** A small machine for the guide pages and the cover: [grid] holds each reel's three symbols. */
private fun DrawScope.sandsMini(box: Rect, grid: List<List<Int>>, lit: Set<Pair<Int, Int>>, spread: Set<Int> = emptySet(), spreadSym: Int = -1, sign: String? = null, ink: TextMeasurer) {
    val u = box.width; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9C489), Color(0xFF9C6E32)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(u * .06f))
    chanceChrome(box, u * .06f, u * .02f, Color(0xFFF0C766))
    val win = Rect(box.left + u * .06f, box.top + box.height * (if (sign != null) .26f else .08f), box.right - u * .06f, box.bottom - box.height * .08f)
    if (sign != null) chanceSign(sign, Offset(box.center.x, box.top + box.height * .14f), box.height * .1f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), SandsGold, Color(0xFFD9860C))), Color(0xFFFFB84A))
    drawRoundRect(SandsDrum, win.topLeft, win.size, CornerRadius(u * .02f))
    val cw = win.width / 5; val ch = win.height / 3; val s = minOf(cw, ch) * .86f
    for (i in 0..4) {
        if (i in spread) { val r = Rect(win.left + i * cw, win.top, win.left + (i + 1) * cw, win.bottom); drawRect(Color(0xFF221650), r.topLeft, r.size); val big = minOf(cw, win.height) * .95f; sandsSymbolAt(spreadSym, r.center, big); drawRect(SandsGold, r.topLeft, r.size, style = Stroke(u * .008f)); continue }
        for (row in 0..2) { val c = Offset(win.left + (i + .5f) * cw, win.top + (row + .5f) * ch); if ((i to row) in lit) drawRoundRect(SandsGold.copy(alpha = .45f), Offset(c.x - cw / 2 + 2f, c.y - ch / 2 + 2f), Size(cw - 4f, ch - 4f), CornerRadius(ch * .12f)); sandsSymbolAt(grid[i][row], c, s) }
    }
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .35f), .25f to Color.Transparent, .75f to Color.Transparent, 1f to Color.Black.copy(alpha = .35f), startY = win.top, endY = win.bottom), win.topLeft, win.size)
}

private val SandsGuideGrid = listOf(listOf(3, 8, 1), listOf(2, 8, 0), listOf(4, 8, 5), listOf(1, 2, 6), listOf(0, 3, 4))

internal val SandsGuide = listOf(
    GuidePage("Ten lines, left to right", "Every spin plays 10 lines. Matching symbols from the left reel along a line win; the best ones pay from just two.", 3.6f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .12f, size.width / 2 + u * .46f, size.height * .88f)
        val n = (t / .5f).toInt().coerceIn(0, 3); sandsMini(box, SandsGuideGrid, (0 until n).map { it to 1 }.toSet(), ink = ink)
    },
    GuidePage("The book does both", "The book fills in for any symbol on a line. Three or more books anywhere pay on their own.", 3.6f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .12f, size.width / 2 + u * .46f, size.height * .88f)
        val g = listOf(listOf(3, 9, 1), listOf(2, 5, 0), listOf(9, 1, 5), listOf(1, 2, 6), listOf(0, 3, 9))
        sandsMini(box, g, if (t > 1.2f) setOf(0 to 1, 2 to 0, 4 to 2) else emptySet(), ink = ink)
    },
    GuidePage("A symbol that spreads", "Three books give ten free spins with one chosen symbol. It fills every reel it lands on and pays on all lines.", 4f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .46f, size.height * .12f, size.width / 2 + u * .46f, size.height * .88f)
        val g = listOf(listOf(3, 6, 1), listOf(2, 4, 0), listOf(4, 0, 6), listOf(1, 2, 3), listOf(6, 3, 4))
        sandsMini(box, g, emptySet(), if (t > 1.2f) setOf(0, 2, 4) else emptySet(), Sands.FALCON, if (t > 1.2f) "Free spins" else null, ink)
    },
    GuidePage("Fair play, play chips", "Over time the machine pays back about 96 of every 100 chips. Only play chips, never real money.", 3.2f) { t, ink ->
        val u = size.minDimension
        sandsBook(Offset(size.width / 2, size.height * .34f), u * .4f * (1f + .04f * sin(t * 3f)))
        chanceSign("96 in 100", Offset(size.width / 2, size.height * .78f), u * .11f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), SandsGold, Color(0xFFD9860C))), Color(0xFFFFB84A))
    }
)

/** The cover: the temple machine with the falcon spread across three reels. */
internal fun DrawScope.sandsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height) * .92f
    val box = Rect(center.x - u * .48f, center.y - u * .38f, center.x + u * .48f, center.y + u * .38f)
    drawWinGlow(center, u * .6f, .6f, Color(0xFFFFC46A))
    sandsMini(box, listOf(listOf(3, 9, 1), listOf(2, 6, 0), listOf(9, 7, 5), listOf(1, 6, 3), listOf(0, 9, 4)), emptySet(), setOf(1, 3), Sands.FALCON, "Book of Sands", ink)
}
