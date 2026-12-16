package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.GridState
import com.topgames.core.games.MemoryGrid
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Memory Grid: glass tiles in a sea-green tray. A pattern glows, fades, and must be tapped back.

@Composable
internal fun MemoryGridGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<GridState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.pattern.size == it.tiles && it.pattern.all { c -> c in 0 until MemoryGrid.side(it.tiles).let { n -> n * n } } }
        // A round saved while the pattern was showing shows it again from the start.
        val first = remember(session) { saved?.let { if (it.phase == 0) it.copy(found = emptyList(), misses = emptyList()) else it } ?: if (endless) MemoryGrid.endless(Random.nextInt(1, Int.MAX_VALUE)) else MemoryGrid.new(level) }
        GridTable(game, store, session, endless, first)
    }
}

private object GridTone {
    val trayTop get() = if (Look.dark) Color(0xFF0F3A3D) else Color(0xFF1E7A7A)
    val trayLow get() = if (Look.dark) Color(0xFF0A2629) else Color(0xFF145B5E)
    val rim get() = if (Look.dark) Color(0xFF5FA8A0) else Color(0xFF8FD6CC)
    val tile get() = if (Look.dark) Color(0xFF1D5257) else Color(0xFF2B8F8C)
    val lit = Color(0xFFFFE07A)
    val found = Color(0xFFFFC94A)
    val miss = Color(0xFFE5484D)
}

@Composable
private fun GridTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: GridState) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    val spin = remember(session) { Animatable(0f) }
    val glow = remember(session) { Animatable(if (now.phase == 0) 0f else 0f) }
    val pop = remember(session) { mutableStateMapOf<Int, Animatable<Float, *>>() }
    var note by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }

    // Show the pattern, let it fade, turn the grid if this round turns, then wait for taps.
    LaunchedEffect(now.round, now.tiles, now.phase == 0, now.seed) {
        if (now.phase != 0) return@LaunchedEffect
        pop.clear(); spin.snapTo(0f); glow.snapTo(0f); delay(350)
        store.playClip("grid_flash.wav", (now.tiles - 3).coerceIn(0, 8), .5f)
        glow.animateTo(1f, tween(220)); delay(MemoryGrid.showFor(now.tiles).toLong()); glow.animateTo(0f, tween(260))
        if (now.turned) { delay(120); store.playClip("grid_turn.wav", gain = .5f); spin.animateTo(90f, tween(560, easing = FastOutSlowInEasing)) }
        spin.snapTo(0f); now = MemoryGrid.recall(now)
    }
    fun after(done: GridState) {
        val clean = MemoryGrid.lastClean(done)
        if (clean) { store.playClip("grid_clear.wav", (done.tiles - 3).coerceIn(0, 8), .55f); sparks.burst(Offset(boardSize.width / 2, boardSize.height / 2), GridTone.found, boardSize.width / 6f, 16, 1f) }
        if (endless) store.updateVaultBestScore(game, done.bestTiles)
        scope.launch {
            delay(1300)
            if (MemoryGrid.levelDone(done)) {
                now = now.copy(settled = true); delay(400)
                if (MemoryGrid.won(done)) store.recordVaultWin(game, done.score, MemoryGrid.praise(done), MemoryGrid.stars(done))
                else store.recordVaultLoss(game, "${MemoryGrid.cleanCount(done)} of ${MemoryGrid.Rounds} clean", "Five clean rounds move you on. Fewer tiles come after a slip.")
            } else {
                note = if (clean) "One more tile" else if (done.tiles > 3) "One tile fewer" else null
                scope.launch { delay(1400); note = null }
                now = MemoryGrid.next(done)
            }
        }
    }
    fun tap(cell: Int) {
        val before = now; now = MemoryGrid.tap(now, cell); if (now === before) return
        val hit = now.found.size > before.found.size
        pop[cell] = Animatable(0f).also { a -> scope.launch { a.animateTo(1f, spring(dampingRatio = .45f, stiffness = 500f)) } }
        if (hit) { store.playClip("grid_tap.wav", (now.found.size - 1).coerceIn(0, 12), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        else { store.playClip("grid_miss.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        if (now.phase == 2) after(now)
    }

    PuzzleRoom({ _, _ -> false }) { low ->
        ArcadeTable(tall = .62f..1.0f, wide = 1.1f..1.6f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                if (endless) PuzzleTop(m, "Endless  ·  best ${maxOf(s.bestTiles, 0)} tiles", "${s.tiles} tiles", null, null)
                else PuzzleTop(m, "Level ${s.level}  ·  round ${minOf(s.round + 1, MemoryGrid.Rounds)} of ${MemoryGrid.Rounds}  ·  ${MemoryGrid.cleanCount(s)} clean", "${s.tiles} tiles", s.results.size / MemoryGrid.Rounds.toFloat(), null)
            },
            tools = { m, wide -> ToolGrid(m, wide, { mm -> EndlessTool(mm, store, game.id, endless) }) }
        ) { _ ->
            Box(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }) {
                GridBoard(Modifier.fillMaxSize(), now, endless, glow.value, spin.value, pop, ::tap)
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) { WordNote(note ?: when { now.phase == 0 && glow.value > 0f -> "Remember the lit tiles"; now.phase == 0 && spin.value > 0f -> "The grid turns!"; else -> null }) }
            }
        }
    }
}

/** Where the grid sits on the board and how big each cell is. */
private fun gridLayout(area: Size, n: Int): Pair<Offset, Float> {
    val side = minOf(area.width * .88f, area.height * .78f); val cell = side / n
    return Offset((area.width - side) / 2, (area.height - side) / 2 + area.height * .03f) to cell
}

@Composable
private fun GridBoard(modifier: Modifier, s: GridState, endless: Boolean, glow: Float, spin: Float, pop: Map<Int, Animatable<Float, *>>, tap: (Int) -> Unit) {
    val n = MemoryGrid.side(s.tiles); val cur by rememberUpdatedState(s)
    val shimmer = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart))
    val k = remember(s.round, s.tiles) { Animatable(0f) }; LaunchedEffect(s.round, s.tiles) { k.animateTo(1f, spring(dampingRatio = .7f, stiffness = 260f)) }
    val gridClock = rememberBrainClock()
    Canvas(modifier.semantics { contentDescription = "A grid of $n by $n tiles. ${when (s.phase) { 0 -> "Watch the lit tiles."; 1 -> "${s.found.size} of ${s.tiles} found, ${s.misses.size} wrong."; else -> "Round over." }}" }
        .pointerInput(n) {
            detectTapGestures { p ->
                val st = cur; if (st.phase != 1) return@detectTapGestures
                val nn = MemoryGrid.side(st.tiles); val (o, c) = gridLayout(Size(size.width.toFloat(), size.height.toFloat()), nn)
                val col = ((p.x - o.x) / c).toInt(); val row = ((p.y - o.y) / c).toInt()
                if (p.x >= o.x && p.y >= o.y && col in 0 until nn && row in 0 until nn) tap(row * nn + col)
            }
        }) {
        drawGridTray(s, endless); drawBrainMotes(gridClock.value, 5, 12, Color(0xFFD8FFF4).copy(alpha = .4f), 2.dp.toPx(), .5f)
        val (o, c) = gridLayout(size, n); val side = c * n
        // The pattern is drawn where it was shown; once the grid has turned the targets are drawn in their new places.
        val targets = MemoryGrid.targets(s)
        rotate(spin, Offset(o.x + side / 2, o.y + side / 2)) {
            drawRoundRect(Color.Black.copy(alpha = .25f), o - Offset(c * .12f, c * .12f) + Offset(0f, c * .06f), Size(side + c * .24f, side + c * .24f), CornerRadius(c * .3f))
            drawRoundRect(lerp(GridTone.trayLow, Color.Black, .3f), o - Offset(c * .12f, c * .12f), Size(side + c * .24f, side + c * .24f), CornerRadius(c * .3f))
            for (cell in 0 until n * n) {
                val r = cell / n; val col = cell % n
                val tl = o + Offset(col * c + c * .07f, r * c + c * .07f); val ts = Size(c * .86f, c * .86f)
                val shown = s.phase == 0 && cell in s.pattern
                val found = s.phase != 0 && cell in s.found; val missed = s.phase != 0 && cell in s.misses
                val reveal = s.phase == 2 && cell in targets && cell !in s.found
                val p = pop[cell]?.value ?: 1f; val grow = if (found || missed) .9f + .1f * p else 1f
                val sc = k.value.coerceIn(0f, 1f)
                val inset = ts.width * (1f - grow * sc) / 2
                drawGridTile(Rect(tl + Offset(inset, inset), Size(ts.width - inset * 2, ts.height - inset * 2)),
                    when { shown -> lerp(GridTone.tile, GridTone.lit, glow); found -> GridTone.found; missed -> GridTone.miss; else -> GridTone.tile },
                    if (shown) glow else if (found) 1f else 0f, shimmer.value, cell)
                if (missed) drawBrainCross(tl + Offset(ts.width / 2, ts.height / 2), ts.width * .18f, Color.White)
                if (reveal) drawRoundRect(GridTone.lit, tl + Offset(ts.width * .1f, ts.height * .1f), Size(ts.width * .8f, ts.height * .8f), CornerRadius(ts.width * .18f), style = Stroke(ts.width * .07f))
            }
        }
        // Rounds of the level as small lamps, and the wrong taps left before the round ends.
        if (!endless) for (i in 0 until MemoryGrid.Rounds) {
            val res = s.results.getOrNull(i); val x = size.width / 2 + (i - (MemoryGrid.Rounds - 1) / 2f) * 22.dp.toPx(); val y = o.y - c * .12f - 18.dp.toPx()
            drawCircle(when (res) { 1 -> GridTone.found; 0 -> GridTone.miss; else -> Color.White.copy(alpha = .25f) }, 6.dp.toPx(), Offset(x, y))
        }
        val by = o.y + side + c * .12f + 18.dp.toPx()
        for (i in 0 until MemoryGrid.MaxMisses) drawGridHeart(Offset(size.width / 2 + (i - 1) * 26.dp.toPx(), by), 9.dp.toPx(), i >= s.misses.size)
    }
}

private fun DrawScope.drawGridTray(s: GridState, endless: Boolean) {
    val r = CornerRadius(26.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, r)
    drawRoundRect(GridTone.rim, size = size, cornerRadius = r)
    val e = 5.dp.toPx(); val inner = Size(size.width - e * 2, size.height - e * 2)
    drawRoundRect(Brush.verticalGradient(listOf(GridTone.trayTop, GridTone.trayLow)), Offset(e, e), inner, CornerRadius(r.x - e))
    drawRect(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent), Offset(size.width * .3f, size.height * .2f), size.maxDimension * .7f), Offset(e, e), inner)
    // Soft bubbles rising in the glass.
    val rnd = Random(3)
    repeat(18) { drawCircle(Color.White.copy(alpha = .05f + rnd.nextFloat() * .06f), (2 + rnd.nextFloat() * 5).dp.toPx(), Offset(e + rnd.nextFloat() * inner.width, e + rnd.nextFloat() * inner.height), style = Stroke(1.dp.toPx())) }
}

/** One glass tile. [light] 0..1 makes it glow. */
private fun DrawScope.drawGridTile(r: Rect, face: Color, light: Float, shimmer: Float, cell: Int) {
    val cr = CornerRadius(r.width * .18f)
    if (light > 0f) drawRoundRect(GridTone.lit.copy(alpha = .35f * light), r.topLeft - Offset(r.width * .08f, r.width * .08f), Size(r.width * 1.16f, r.height * 1.16f), CornerRadius(r.width * .26f))
    drawRoundRect(lerp(face, Color.Black, .3f), r.topLeft + Offset(0f, r.height * .05f), r.size, cr)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .25f), face), r.top, r.bottom), r.topLeft, Size(r.width, r.height * .95f), cr)
    drawRoundRect(Color.White.copy(alpha = .22f), r.topLeft + Offset(r.width * .12f, r.height * .1f), Size(r.width * .45f, r.height * .1f), CornerRadius(r.height * .05f))
    // A slow glint crosses the tiles one after another.
    val g = ((shimmer * 3f - cell * .07f) % 3f); if (g in 0f..1f) drawRoundRect(Color.White.copy(alpha = .10f * sin(g * PI.toFloat())), r.topLeft, Size(r.width, r.height * .95f), cr)
}

private fun DrawScope.drawGridHeart(c: Offset, q: Float, full: Boolean) {
    val p = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y + q * .85f); cubicTo(c.x - q * 1.3f, c.y - q * .1f, c.x - q * .6f, c.y - q * 1.1f, c.x, c.y - q * .4f); cubicTo(c.x + q * .6f, c.y - q * 1.1f, c.x + q * 1.3f, c.y - q * .1f, c.x, c.y + q * .85f); close() }
    if (full) drawPath(p, Color(0xFFFF7A8A)) else drawPath(p, Color.White.copy(alpha = .35f), style = Stroke(q * .18f))
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.gridMini(n: Int, lit: Set<Int>, light: Float, found: Set<Int> = emptySet(), miss: Set<Int> = emptySet(), turn: Float = 0f) {
    val side = minOf(size.width * .62f, size.height * .74f); val c = side / n; val o = Offset((size.width - side) / 2, (size.height - side) / 2)
    rotate(turn, Offset(size.width / 2, size.height / 2)) {
        drawRoundRect(Color(0xFF145B5E), o - Offset(c * .14f, c * .14f), Size(side + c * .28f, side + c * .28f), CornerRadius(c * .3f))
        for (cell in 0 until n * n) {
            val r = Rect(o + Offset(cell % n * c + c * .07f, cell / n * c + c * .07f), Size(c * .86f, c * .86f))
            val face = when { cell in found -> GridTone.found; cell in miss -> GridTone.miss; cell in lit -> lerp(Color(0xFF2B8F8C), GridTone.lit, light); else -> Color(0xFF2B8F8C) }
            drawGridTile(r, face, if (cell in lit) light else 0f, 0f, cell)
            if (cell in miss) drawBrainCross(r.center, r.width * .18f, Color.White)
        }
    }
}

internal val MemoryGridCover: DrawScope.(TextMeasurer) -> Unit = { _ -> gridMini(4, setOf(1, 6, 8, 15), 1f) }

internal val MemoryGridGuide = listOf(
    GuidePage("Watch the glow", "Some tiles light up for a moment, then go dark.", 3.6f) { t, _ -> gridMini(4, setOf(1, 6, 8, 15), if (t < 2.2f) smooth(t, .3f, .6f) else 1f - smooth(t, 2.2f, 2.6f)) },
    GuidePage("Tap them back", "Tap every tile that was lit. Three wrong taps end the round.", 4f) { t, _ ->
        val order = listOf(1, 6, 8, 15); val got = order.filterIndexed { i, _ -> t > .6f + i * .7f }.toSet()
        gridMini(4, emptySet(), 0f, got)
        val next = order.firstOrNull { it !in got }
        if (next != null) { val side = minOf(size.width * .62f, size.height * .74f); val c = side / 4; val o = Offset((size.width - side) / 2, (size.height - side) / 2)
            drawFinger(o + Offset((next % 4 + .5f) * c, (next / 4 + .6f) * c), size.width * .11f, 1f, (t - .6f) % .7f > .45f) }
    },
    GuidePage("It grows with you", "A clean round adds a tile and the grid grows. A slip takes a tile away.", 3.6f) { t, _ -> if (t < 1.8f) gridMini(3, setOf(0, 4, 8), 1f) else gridMini(4, setOf(0, 5, 10, 12), 1f) },
    GuidePage("Then it turns", "On later levels the grid turns after the glow. Find the tiles in their new places.", 4f) { t, _ -> gridMini(4, setOf(0, 1, 6), if (t < 1.4f) 1f else 0f, turn = 90f * smooth(t, 1.6f, 2.4f)) },
)
