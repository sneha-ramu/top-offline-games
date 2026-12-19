package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.GameId
import com.topgames.core.SugarCandy
import com.topgames.core.SugarGoal
import com.topgames.core.SugarMove
import com.topgames.core.SugarPopEngine
import com.topgames.core.SugarPopState
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val COLS = SugarPopEngine.COLS
private const val ROWS = SugarPopEngine.ROWS

/** A sugar crumb flying off a popped sweet. Positions are in cells, so it looks the same on every screen. */
private class Crumb(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Color, val size: Float, var life: Float = 1f)

private class ScorePop(val text: String, val x: Float, val y: Float, val big: Boolean, var age: Float = 0f)

private const val FALL_MS = 118f
private const val BOUNCE_MS = 170f

/** Where a falling sweet is [ms] after release: speeds up like a real drop, then one small soft bounce. */
private fun fallRow(from: Int, to: Int, ms: Float): Float {
    val dist = (to - from).toFloat()
    val t = FALL_MS * sqrt(dist)
    if (ms < t) return from + dist * (ms / t) * (ms / t)
    val q = ((ms - t) / BOUNCE_MS).coerceIn(0f, 1f)
    return to - sin(q * PI.toFloat()) * .10f * (1f - q * .5f)
}

@Composable
fun SugarPopGame(state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && state.activeVaultGame.id in state.config.endlessGames
    key(endless) { SugarPopBoard(state, store, endless) }
}

@Composable
private fun SugarPopBoard(state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val sessionKey = state.gameSessionKey
    val gameId = state.activeVaultGame.id
    val level = remember(sessionKey) { store.statsFor(GameId.GEM_CRUSH).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SugarPopState>(store, gameId, sessionKey) {
        it.endless == endless && (endless || it.level == level) && it.board.size == SugarPopEngine.CELLS
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // `game` is always the settled truth and is what gets saved. The fields below are what is on screen right now.
    var game by remember(sessionKey) {
        val seed = if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000)
        mutableStateOf(saved ?: if (endless) SugarPopEngine.newEndless(seed) else SugarPopEngine.newGame(level, seed))
    }
    val spec = remember(level, endless) { SugarPopEngine.specOf(game) }
    var board by remember(sessionKey) { mutableStateOf(game.board) }
    var frost by remember(sessionKey) { mutableStateOf(game.jelly) }
    var orders by remember(sessionKey) { mutableStateOf(game.ordersLeft) }
    var score by remember(sessionKey) { mutableStateOf(game.score) }
    var finished by remember(sessionKey) { mutableStateOf(false) }
    var busy by remember(sessionKey) { mutableStateOf(false) }

    var selected by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var hint by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hammerArmed by remember(sessionKey) { mutableStateOf(false) }
    var banner by remember(sessionKey) { mutableStateOf<String?>(null) }

    var swap by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    val swapT = remember(sessionKey) { Animatable(0f) }
    var dragCell by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var dragShift by remember(sessionKey) { mutableStateOf(Offset.Zero) } // in cells
    var popping by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var rowBeams by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var colBeams by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var blasts by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    val popT = remember(sessionKey) { Animatable(0f) }
    var falling by remember(sessionKey) { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var newborn by remember(sessionKey) { mutableStateOf<Set<Long>>(emptySet()) }
    val fallMs = remember(sessionKey) { Animatable(0f) }
    val entrance = remember(sessionKey) { Animatable(if (saved == null) 0f else 1f) }

    val crumbs = remember(sessionKey) { mutableListOf<Crumb>() }
    val scorePops = remember(sessionKey) { mutableStateListOf<ScorePop>() }
    var frame by remember(sessionKey) { mutableStateOf(0L) }
    var clock by remember(sessionKey) { mutableStateOf(0f) }
    var fxOn by remember(sessionKey) { mutableStateOf(false) }

    AutoSaveGame(store, gameId, sessionKey, inProgress = !finished) { game }

    // Runs only while something is moving, so an idle board costs no battery.
    LaunchedEffect(sessionKey, fxOn, hint != null, hammerArmed) {
        if (!fxOn && hint == null && !hammerArmed) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceIn(0f, .04f); last = now
                clock += dt
                val it = crumbs.iterator()
                while (it.hasNext()) {
                    val c = it.next()
                    c.vy += 15f * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.life -= dt * 1.7f
                    if (c.life <= 0f) it.remove()
                }
                scorePops.forEach { p -> p.age += dt }
                scorePops.removeAll { p -> p.age > .95f }
                frame = now
                if (crumbs.isEmpty() && scorePops.isEmpty()) fxOn = false
            }
            if (!fxOn && hint == null && !hammerArmed) break
        }
    }

    fun crumble(cells: Set<Int>, from: List<SugarCandy>, iced: Set<Int>) {
        val rng = Random(cells.hashCode())
        val each = if (cells.size > 24) 3 else 6
        for (i in cells) {
            val color = if (from[i].special == SugarPopEngine.RAINBOW) Color.White else SweetTones[from[i].type.coerceIn(0, 5)].body
            repeat(each + if (i in iced) 4 else 0) { k ->
                val a = rng.nextFloat() * 6.283f; val v = 1.4f + rng.nextFloat() * 3.4f
                crumbs += Crumb(
                    i % COLS + .5f, i / COLS + .5f, cos(a) * v, sin(a) * v - 2.2f,
                    if (k >= each) Color(0xFFE6FAFF) else if (k % 3 == 0) Color.White else color, .05f + rng.nextFloat() * .07f
                )
            }
        }
        fxOn = true
    }

    suspend fun play(move: SugarMove) {
        for (step in move.steps) {
            board = step.before
            popping = step.popped; rowBeams = step.rowBlasts; colBeams = step.colBlasts; blasts = step.bombs
            val strong = step.rowBlasts.isNotEmpty() || step.colBlasts.isNotEmpty() || step.bombs.isNotEmpty() || step.popped.size > 12
            store.playEffect(FoleyEffect.SUGAR_POP, (step.chain - 1).coerceIn(0, 7))
            if (step.rowBlasts.isNotEmpty() || step.colBlasts.isNotEmpty()) store.playEffect(FoleyEffect.SUGAR_ROCKET)
            if (step.bombs.isNotEmpty() || step.popped.size > 20) store.playEffect(FoleyEffect.SUGAR_BURST)
            if (step.created.isNotEmpty()) store.playEffect(FoleyEffect.SUGAR_SPECIAL)
            haptic.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            crumble(step.popped, step.before, frost - step.jellyAfter)
            scorePops += ScorePop(
                "+${step.points}",
                step.popped.sumOf { it % COLS }.toFloat() / step.popped.size + .5f,
                step.popped.sumOf { it / COLS }.toFloat() / step.popped.size + .5f, strong
            )
            fxOn = true
            frost = step.jellyAfter; orders = step.ordersAfter; score += step.points
            when {
                step.chain == 3 -> banner = "Nice chain!"
                step.chain == 4 -> banner = "Sugar storm!"
                step.chain >= 5 -> banner = "Unstoppable!  ×${step.chain}"
                step.popped.size > 20 -> banner = "Big one!"
            }
            popT.snapTo(0f)
            popT.animateTo(1f, tween(if (strong) 300 else 210, easing = LinearEasing))

            val known = step.before.mapTo(HashSet()) { it.uid }
            newborn = step.after.filter { it.special != 0 && it.uid !in known }.mapTo(HashSet()) { it.uid }
            board = step.after; falling = step.fallFrom
            popping = emptySet(); rowBeams = emptySet(); colBeams = emptySet(); blasts = emptySet()
            val rowOf = step.after.withIndex().associate { (i, c) -> c.uid to i / COLS }
            val longest = step.fallFrom.maxOfOrNull { (uid, from) -> (rowOf.getValue(uid) - from) } ?: 0
            val total = FALL_MS * sqrt(longest.toFloat()) + BOUNCE_MS
            fallMs.snapTo(0f)
            fallMs.animateTo(total, tween(total.roundToInt().coerceAtLeast(1), easing = LinearEasing))
            store.playEffect(FoleyEffect.SUGAR_LAND)
            falling = emptyMap(); newborn = emptySet()
        }
        if (move.reshuffled) {
            banner = "No moves left, shuffling"
            entrance.snapTo(0f); board = move.end.board
            entrance.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        board = move.end.board
    }

    /** Win or lose once everything has settled. Also runs on resume, so a win can never be lost by closing the app. */
    suspend fun settle() {
        if (finished) return
        if (SugarPopEngine.isWon(game)) {
            val stars = SugarPopEngine.stars(game)
            var total = game.score
            if (!state.config.reduceMotion) delay(260)
            SugarPopEngine.finale(game)?.let { bonus ->
                banner = "Level clear!  ${game.movesLeft} moves to spare"
                store.playEffect(FoleyEffect.SUGAR_SPECIAL)
                if (!state.config.reduceMotion) {
                    delay(620)
                    play(bonus)
                } else board = bonus.end.board
                total = bonus.end.score
            }
            if (!state.config.reduceMotion) delay(380)
            finished = true
            store.recordWin(GameId.GEM_CRUSH, total, "Level $level clear!", stars)
        } else if (SugarPopEngine.isLost(game)) {
            delay(420)
            finished = true
            store.recordLoss(GameId.GEM_CRUSH, "Out of moves", "You were ${(SugarPopEngine.progress(game) * 100).toInt()}% of the way there")
        }
    }

    fun run(move: SugarMove, before: suspend () -> Unit = {}) {
        busy = true; selected = null; hint = null; hammerArmed = false
        val gift = endless && move.end.score / SugarPopEngine.GIFT_EVERY > game.score / SugarPopEngine.GIFT_EVERY
        game = move.end
        scope.launch {
            before()
            play(move)
            if (gift) { banner = "A gift: hammer and shuffle"; store.playEffect(FoleyEffect.SUGAR_SPECIAL); delay(500) }
            settle()
            busy = false
            delay(700); banner = null
        }
    }

    fun trySwap(a: Int, z: Int, startAt: Float = 0f) {
        if (busy || finished || !SugarPopEngine.adjacent(a, z)) return
        val move = SugarPopEngine.play(game, a, z)
        store.playEffect(FoleyEffect.SUGAR_SWAP)
        if (move == null) {
            busy = true; selected = null; hint = null
            scope.launch {
                swap = a to z
                swapT.snapTo(startAt)
                swapT.animateTo(.62f, tween(95, easing = FastOutSlowInEasing))
                store.playEffect(FoleyEffect.SUGAR_NO)
                swapT.animateTo(0f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMedium))
                swap = null; busy = false
            }
            return
        }
        run(move) {
            swap = a to z
            swapT.snapTo(startAt)
            swapT.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
            board = SugarPopEngine.swapped(board, a, z); swap = null
        }
    }

    fun tap(cell: Int) {
        if (busy || finished) return
        if (hammerArmed) {
            SugarPopEngine.hammer(game, cell)?.let { run(it) }
            return
        }
        val prev = selected
        when {
            prev == null -> { selected = cell; store.playTap() }
            prev == cell -> selected = null
            SugarPopEngine.adjacent(prev, cell) -> trySwap(prev, cell)
            else -> { selected = cell; store.playTap() }
        }
    }

    LaunchedEffect(sessionKey) {
        if (saved == null && !state.config.reduceMotion) entrance.animateTo(1f, tween(760, easing = LinearEasing)) else entrance.snapTo(1f)
        if (saved == null && endless) { banner = "Play as long as you like"; delay(1900); banner = null }
        if (SugarPopEngine.isWon(game) || SugarPopEngine.isLost(game)) { busy = true; settle(); busy = false }
    }
    // A quiet nudge after eight still seconds.
    val guideSeen = GameId.GEM_CRUSH.id in state.config.seenGuides
    LaunchedEffect(sessionKey, game, busy, selected, hammerArmed, guideSeen) {
        if (busy || finished || !guideSeen) return@LaunchedEffect
        delay(8000)
        hint = SugarPopEngine.hint(game)
    }

    val tapNow by rememberUpdatedState(::tap)
    val swapNow by rememberUpdatedState { a: Int, z: Int, f: Float -> trySwap(a, z, f) }
    val locked by rememberUpdatedState(busy || finished)

    val goal: @Composable (Modifier) -> Unit = { m ->
        if (endless) SugarEndlessCard(m, score) else SugarGoalCard(m, level, spec.goal, score, spec.targetScore, orders, frost.size, spec.jelly.size, game.movesLeft)
    }
    val tools: @Composable (Modifier, Boolean) -> Unit = { m, vertical ->
        val first: @Composable (Modifier) -> Unit = { each ->
            ToolTile(each, Icons.Rounded.Gavel, if (hammerArmed) "Tap one" else "Hammer", game.hammers, hammerArmed, !busy && !finished) {
                hammerArmed = !hammerArmed; selected = null; store.playTap()
            }
            ToolTile(each, Icons.Rounded.Shuffle, "Shuffle", game.shuffles, false, !busy && !finished) {
                game = SugarPopEngine.useShuffle(game); selected = null; hint = null; busy = true
                store.playEffect(FoleyEffect.SUGAR_SWAP)
                scope.launch {
                    entrance.snapTo(0f); board = game.board
                    entrance.animateTo(1f, tween(520, easing = FastOutSlowInEasing)); busy = false
                }
            }
        }
        val second: @Composable (Modifier) -> Unit = { each ->
            ToolTile(each, Icons.Rounded.Lightbulb, "Hint", null, hint != null, !busy && !finished) {
                hint = SugarPopEngine.hint(game); store.playTap()
            }
            // Named after the place it takes you to. Both games wait for you, so switching never loses anything.
            if (!state.dailyModeActive) ToolTile(each, if (endless) Icons.Rounded.Flag else Icons.Rounded.AllInclusive, if (endless) "Levels" else "Endless", null, false, !busy && !finished) {
                store.playTap(); store.setEndless(gameId, !endless)
            }
        }
        if (vertical) Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { second(Modifier.weight(1f)) }
        } else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
    }

    val boardView: @Composable (Dp) -> Unit = { cellDp ->
        val cellPx = with(LocalDensity.current) { cellDp.toPx() }
        val sprites = remember(cellPx.roundToInt()) { SweetSprites((cellPx * 1.5f).roundToInt().coerceIn(48, 360)) }
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .padding(8.dp)
                    .size(cellDp * COLS, cellDp * ROWS)
                    .semantics { contentDescription = (if (endless) "Sugar Pop board, no move limit" else "Sugar Pop board, ${game.movesLeft} moves left") +
                        (if (busy || finished) ". Resolving." else ". Slide one sweet or tap two neighbours to swap.") }
                    .pointerInput(sessionKey) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val cell = size.width / COLS.toFloat()
                            val c = (down.position.x / cell).toInt().coerceIn(0, COLS - 1)
                            val r = (down.position.y / cell).toInt().coerceIn(0, ROWS - 1)
                            val from = r * COLS + c
                            if (locked) return@awaitEachGesture
                            down.consume()
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                val d = (ch.position - down.position) / cell
                                // A quick swipe can arrive as just a press and a release.
                                if (!ch.pressed && maxOf(abs(d.x), abs(d.y)) < .34f) {
                                    if (ch.changedToUp()) tapNow(from)
                                    break
                                }
                                ch.consume()
                                // The sweet follows the finger along one axis, then commits a third of the way over.
                                val sideways = abs(d.x) > abs(d.y)
                                val along = if (sideways) d.x else d.y
                                dragCell = from
                                dragShift = if (sideways) Offset(along.coerceIn(-.34f, .34f), 0f) else Offset(0f, along.coerceIn(-.34f, .34f))
                                if (abs(along) >= .34f) {
                                    val nc = c + if (sideways) (if (along > 0) 1 else -1) else 0
                                    val nr = r + if (sideways) 0 else (if (along > 0) 1 else -1)
                                    if (nc in 0 until COLS && nr in 0 until ROWS) swapNow(from, nr * COLS + nc, .34f)
                                    break
                                }
                            }
                            dragCell = null; dragShift = Offset.Zero
                        }
                    }
            ) {
                frame // redraw while effects run
                val cell = size.width / COLS
                fun at(col: Float, row: Float) = Offset((col + .5f) * cell, (row + .5f) * cell)

                drawRoundRect(Color(0xFF2A1844).copy(alpha = .80f), Offset(-8.dp.toPx(), -8.dp.toPx()), Size(size.width + 16.dp.toPx(), size.height + 16.dp.toPx()), CornerRadius(26.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = .30f), Offset(-8.dp.toPx(), -8.dp.toPx()), Size(size.width + 16.dp.toPx(), size.height + 16.dp.toPx()), CornerRadius(26.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                for (i in 0 until SugarPopEngine.CELLS) {
                    val c = i % COLS; val r = i / COLS
                    drawRoundRect(
                        Color.White.copy(alpha = if ((r + c) % 2 == 0) .085f else .045f),
                        Offset(c * cell + cell * .03f, r * cell + cell * .03f), Size(cell * .94f, cell * .94f), CornerRadius(cell * .20f)
                    )
                    if (i in frost) drawFrost(Offset(c * cell, r * cell), cell)
                    if (i == selected) drawRoundRect(Color.White, Offset(c * cell + cell * .04f, r * cell + cell * .04f), Size(cell * .92f, cell * .92f), CornerRadius(cell * .20f), style = Stroke(cell * .055f))
                }

                val pt = popT.value; val sw = swap; val ms = fallMs.value
                clipRect(-8.dp.toPx(), -6.dp.toPx(), size.width + 8.dp.toPx(), size.height + 8.dp.toPx()) { with(sprites) {
                    board.forEachIndexed { i, sweet ->
                        val c = i % COLS; val r = i / COLS
                        var x = c.toFloat(); var y = r.toFloat(); var sx = 1f; var sy = 1f; var alpha = 1f
                        falling[sweet.uid]?.let { from ->
                            y = fallRow(from, r, ms)
                            val landed = ms - FALL_MS * sqrt((r - from).toFloat())
                            if (landed in 0f..110f) { val q = sin(landed / 110f * PI.toFloat()); sx = 1f + .09f * q; sy = 1f - .11f * q }
                        }
                        if (sweet.uid in newborn) { val g = (ms / 190f).coerceIn(0f, 1f); sx *= .5f + .5f * g + .28f * sin(g * PI.toFloat()); sy = sx }
                        if (sw != null) {
                            val other = if (i == sw.first) sw.second else if (i == sw.second) sw.first else -1
                            if (other >= 0) {
                                x += (other % COLS - c) * swapT.value; y += (other / COLS - r) * swapT.value
                                if (i == sw.first) { val lift = 1f + .12f * sin(swapT.value.coerceIn(0f, 1f) * PI.toFloat()); sx *= lift; sy *= lift }
                            }
                        } else if (i == dragCell) { x += dragShift.x; y += dragShift.y; sx *= 1.08f; sy *= 1.08f }
                        if (i in popping) {
                            // Quick puff up, then gone.
                            val k = if (pt < .25f) 1f + .20f * (pt / .25f) else 1.20f * (1f - (pt - .25f) / .75f)
                            sx *= k; sy *= k; alpha = (1.5f - pt * 1.5f).coerceIn(0f, 1f)
                        }
                        val e = entrance.value
                        if (e < 1f) {
                            val local = ((e * 1.6f) - (r + c) * .045f).coerceIn(0f, 1f)
                            val g = local * (2f - local)
                            y -= (1f - g) * 1.4f; alpha *= g; sx *= .6f + .4f * g; sy *= .6f + .4f * g
                        }
                        if (i == selected) { sx *= 1.10f; sy *= 1.10f }
                        hint?.let { (a, b) ->
                            if (i == a || i == b) {
                                val k = 1f + .085f * sin(clock * 5.2f); sx *= k; sy *= k
                                val o = if (i == a) b else a
                                val pull = .07f * max(0f, sin(clock * 5.2f))
                                x += (o % COLS - c) * pull; y += (o / COLS - r) * pull
                            }
                        }
                        if (hammerArmed) x += .022f * sin(clock * 26f + i)
                        if (y > -1.2f) draw(sweet.type, sweet.special, at(x, y), cell, sx, sy, alpha)
                    }
                } }

                if (rowBeams.isNotEmpty() || colBeams.isNotEmpty()) {
                    val reach = (pt * 1.7f).coerceAtMost(1f); val fade = (1.25f - pt * 1.25f).coerceIn(0f, 1f)
                    for (r in rowBeams) {
                        val y = (r + .5f) * cell; val half = size.width * .5f * reach
                        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFE08A), Color.White, Color(0xFFFFE08A), Color.Transparent)), Offset(size.width / 2 - half, y), Offset(size.width / 2 + half, y), cell * .62f * fade, alpha = fade * .9f)
                        drawLine(Color.White, Offset(size.width / 2 - half, y), Offset(size.width / 2 + half, y), cell * .16f * fade, alpha = fade)
                    }
                    for (c in colBeams) {
                        val x = (c + .5f) * cell; val half = size.height * .5f * reach
                        drawLine(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFFFE08A), Color.White, Color(0xFFFFE08A), Color.Transparent)), Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), cell * .62f * fade, alpha = fade * .9f)
                        drawLine(Color.White, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), cell * .16f * fade, alpha = fade)
                    }
                }
                for (b in blasts) {
                    val p = at((b % COLS).toFloat(), (b / COLS).toFloat())
                    drawCircle(Color.White.copy(alpha = (1f - pt) * .85f), cell * (.4f + 1.5f * pt), p, style = Stroke(cell * .26f * (1f - pt) + 1f))
                    drawCircle(Color(0xFFFFE08A).copy(alpha = (1f - pt) * .40f), cell * 1.5f * pt, p)
                }
                for (k in crumbs) drawCircle(k.color, k.size * cell * (.35f + .65f * k.life), Offset(k.x * cell, k.y * cell), alpha = k.life.coerceIn(0f, 1f))
            }
            // Floating points
            Box(Modifier.size(cellDp * COLS, cellDp * ROWS)) {
                for (p in scorePops) com.topgames.ui.games.ReadableText(
                    p.text, color = Color.White, fontWeight = FontWeight.Black, fontSize = if (p.big) 30.sp else 21.sp,
                    modifier = Modifier.offset(cellDp * p.x - 28.dp, cellDp * p.y - 14.dp).graphicsLayer {
                        frame
                        translationY = -p.age * 46.dp.toPx(); alpha = (1.9f - p.age * 2f).coerceIn(0f, 1f)
                        val k = if (p.age < .12f) .6f + p.age / .12f * .5f else 1.1f - ((p.age - .12f) * .4f).coerceAtMost(.1f)
                        scaleX = k; scaleY = k
                    }
                )
            }
            banner?.let { text ->
                val grow = remember(text) { Animatable(.6f) }
                LaunchedEffect(text) { grow.animateTo(1f, spring(dampingRatio = .5f, stiffness = 420f)) }
                Surface(
                    Modifier.graphicsLayer { scaleX = grow.value; scaleY = grow.value },
                    shape = CircleShape, color = Look.Cream, shadowElevation = 10.dp
                ) { Text(text, Modifier.padding(horizontal = 22.dp, vertical = 11.dp), color = Look.Ink, fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1) }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > 680.dp && maxWidth > maxHeight
        if (wide) {
            val cell = minOf((maxHeight - 40.dp) / ROWS, (maxWidth - 400.dp) / COLS, 104.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(290.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { goal(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth(), true) }
                boardView(cell)
            }
        } else {
            val cell = minOf((maxWidth - 36.dp) / COLS, (maxHeight - 244.dp) / ROWS)
            Column(
                Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
            ) {
                goal(Modifier.width(cell * COLS + 16.dp)); boardView(cell); tools(Modifier.width(cell * COLS + 16.dp), false)
            }
        }
    }
}

@Composable
private fun SugarGoalCard(
    modifier: Modifier, level: Int, goal: SugarGoal, score: Int, target: Int,
    orders: Map<Int, Int>, frostLeft: Int, frostTotal: Int, moves: Int
) {
    val low = moves <= 5
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, shadowElevation = 8.dp) {
        Row(Modifier.padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when (goal) {
                        SugarGoal.SCORE -> "Level $level  ·  Score ${grouped(target)} points"
                        SugarGoal.COLLECT -> "Level $level  ·  Collect"
                        SugarGoal.JELLY -> "Level $level  ·  Clear the frost"
                    }, color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1
                )
                when (goal) {
                    SugarGoal.SCORE -> {
                        Text("$score", color = Look.Ink, fontSize = 25.sp, lineHeight = 27.sp, fontWeight = FontWeight.Black)
                        SugarBar(score.toFloat() / target)
                    }
                    SugarGoal.COLLECT -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        orders.forEach { (type, left) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Canvas(Modifier.size(36.dp)) { drawSweet(type, 0, center, size.width) }
                                Text(if (left > 0) "$left" else "✓", color = if (left > 0) Look.Ink else Look.Leaf, fontSize = 21.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    SugarGoal.JELLY -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF6B4A86))) { Canvas(Modifier.fillMaxSize()) { drawFrost(Offset.Zero, size.width) } }
                            Text("$frostLeft left", color = Look.Ink, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        }
                        SugarBar(1f - frostLeft.toFloat() / frostTotal.coerceAtLeast(1))
                    }
                }
            }
            Column(
                Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)).background(if (low) Color(0xFFD8315B) else Look.Plum),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text("$moves", color = Color.White, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                Text("moves", color = Color.White.copy(alpha = .88f), fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Endless play: the score only ever climbs, and the bar fills towards the next gift. */
@Composable
private fun SugarEndlessCard(modifier: Modifier, score: Int) {
    val toGo = SugarPopEngine.GIFT_EVERY - score % SugarPopEngine.GIFT_EVERY
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, shadowElevation = 8.dp) {
        Row(Modifier.padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Endless  ·  Gift in ${grouped(toGo)}", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(grouped(score), color = Look.Ink, fontSize = 25.sp, lineHeight = 27.sp, fontWeight = FontWeight.Black, maxLines = 1)
                SugarBar(1f - toGo.toFloat() / SugarPopEngine.GIFT_EVERY)
            }
            Column(
                Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)).background(Look.Plum),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.AllInclusive, null, tint = Color.White, modifier = Modifier.size(30.dp))
                Text("moves", color = Color.White.copy(alpha = .88f), fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SugarBar(value: Float) {
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow))
    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Look.CreamDeep)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(.03f)).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFF2385F), Color(0xFFFF9A3D)))))
    }
}
