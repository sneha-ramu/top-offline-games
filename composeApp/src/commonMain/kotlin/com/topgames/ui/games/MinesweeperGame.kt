package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Garden
import com.topgames.core.games.GardenState
import com.topgames.core.games.GardenTap
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Minesweeper as a garden: flower bulbs sleep under the grass, and bloom when every other square is open.

@Composable
internal fun MinesweeperGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<GardenState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val lying = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
            val first = remember(session) { saved ?: if (endless) Garden.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1), lying) else Garden.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else levelSeed(level, 25), lying = lying) }
            GardenTable(game, state, store, prefs, endless, lying, first)
        }
    }
}

@Composable
private fun GardenTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, lying: Boolean, first: GardenState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }; var busy by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }

    val strict = prefs.on("strict", false)
    var marking by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var under by remember(session) { mutableStateOf<Int?>(null) }; var cursor by remember(session) { mutableStateOf<Int?>(null) }
    val pz = remember(now.w, now.h, session) { PanZoom(now.w, now.h) }
    // Squares that are opening right now and how long each waits.
    var opening by remember(session) { mutableStateOf<Map<Int, Float>>(emptyMap()) }; val sweep = remember(session) { Animatable(9f) }
    var popped by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }; val pop = remember(session) { Animatable(1f) }
    val bloom = remember(session) { Animatable(0f) }; var heart by remember(session) { mutableStateOf(0) }; val jolt = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }

    suspend fun next(done: Int, points: Int) {
        rise.animateTo(0f, tween(260)); now = Garden.new(now.level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1), lying, done, points); bloom.snapTo(0f); opening = emptyMap(); hint = null; marking = false; cursor = null; finished = false
        store.playClip("sand_brush_soft.wav", gain = .5f); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun finish(from: Int) {
        if (finished) return
        finished = true; hint = null; heart = from
        scope.launch {
            delay(260); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 12, 16)[k], .75f); delay(170) } }
            launch { for (b in now.bulbs.sortedBy { hypot((it % now.w - from % now.w).toFloat(), (it / now.w - from / now.w).toFloat()) }.take(24)) { delay(45); sparks.burst(pz.centre(b), Petals[b % Petals.size], pz.cell, 5, .6f) } }
            bloom.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + Garden.score(now); store.updateVaultBestScore(game, points); cheer = listOf("In full bloom!", "Lovely garden!", "Beautiful!").random(); delay(1500); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, Garden.score(now), "Level ${now.level} in bloom!", Garden.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (Garden.won(now)) { delay(700); finish(now.w * now.h / 2) } }

    /** Shows what a tap did: squares open outwards, a bulb dug up by mistake jumps out. */
    fun apply(t: GardenTap, at: Int) {
        val before = now; now = t.state; hint = null
        if (t.opened.isNotEmpty()) {
            opening = t.opened.associateWith { (hypot((it % now.w - at % now.w).toFloat(), (it / now.w - at / now.w).toFloat()) * .035f).coerceAtMost(.55f) }
            scope.launch { sweep.snapTo(0f); sweep.animateTo(1f, tween(1000, easing = LinearEasing)); opening = emptyMap() }
            for (i in t.opened.take(10)) sparks.burst(pz.centre(i), if (i % 3 == 0) Color(0xFFB98A5A) else Color(0xFF74C05A), pz.cell, 4, .55f)
            store.playClip("paper_swipe_brush.wav", if (t.opened.size > 1) -3 else 2, .55f); if (t.opened.size > 5) store.playClip("sand_brush_soft.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (t.slip != null) {
            popped = setOf(t.slip); scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .35f, stiffness = 300f)) }; scope.launch { jolt.snapTo(1f); jolt.animateTo(0f, tween(380, easing = LinearEasing)) }
            store.playClip("wood_capture_thock.wav", -4, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(pz.centre(t.slip), Color(0xFFB98A5A), pz.cell, 12)
            if (strict) { finished = true; scope.launch { delay(1300); kept = false; if (endless) store.updateVaultBestScore(game, now.points); store.recordVaultLoss(game, "You woke a bulb", if (endless && now.done > 0) "You finished ${now.done} ${if (now.done == 1) "garden" else "gardens"} in a row" else "Count the bulbs around each number") }; return }
            cheer = "Oops, a bulb! It's marked now."; scope.launch { delay(1500); cheer = null }
        }
        if (now !== before && Garden.won(now)) finish(at)
    }
    fun dig(i: Int) {
        if (finished || busy) return
        if (now.bulbs.isEmpty()) {
            if (now.cells[i] != GardenState.COVERED) { now = Garden.mark(now, i); return }
            busy = true; scope.launch { val ready = withContext(Dispatchers.Default) { Garden.plant(now, i) }; now = ready.copy(cells = now.cells); busy = false; apply(Garden.tap(now, i), i) }; return
        }
        if (now.cells[i] >= GardenState.MARKED) { store.playClip("sugar_no.wav", gain = .35f); popped = setOf(i); scope.launch { pop.snapTo(.75f); pop.animateTo(1f, spring(dampingRatio = .35f, stiffness = 500f)) }; return }
        val t = Garden.tap(now, i)
        if (t.opened.isEmpty() && t.slip == null) { if (now.cells[i] == GardenState.OPEN) { val m = Garden.mark(now, i); if (m !== now) { popped = m.cells.indices.filter { m.cells[it] != now.cells[it] }.toSet(); now = m; hint = null; scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 420f)) }; store.playClip("wood_piece_lift.wav", gain = .8f) } } }
        else apply(t, i)
    }
    fun mark(i: Int) {
        if (finished || busy) return
        if (now.cells[i] == GardenState.OPEN) { dig(i); return }
        val m = Garden.mark(now, i); if (m === now) return
        val on = m.cells[i] == GardenState.MARKED; now = m; hint = null; popped = setOf(i); scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .46f, stiffness = 420f)) }
        store.playClip(if (on) "wood_piece_place_heavy.wav" else "wood_piece_lift.wav", if (on) 4 else 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun askHint() { if (finished || busy) return; val h = Garden.hint(now) ?: return; hint = h; (h.at + h.because).firstOrNull()?.let { pz.show(it) }; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; if (h.put == 0 && !h.wrong) return; if (h.put == 2) { popped = h.at; scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 420f)) }; store.playClip("wood_piece_place_heavy.wav", 4, .6f) }; apply(Garden.follow(now, h), h.at.first()) }

    val touchTap by rememberUpdatedState { i: Int -> cursor = null; if (marking) mark(i) else dig(i) }; val touchHold by rememberUpdatedState { i: Int -> cursor = null; if (marking) dig(i) else mark(i) }
    PuzzleRoom({ k, _ ->
        val go = arrowOf(k); val c = cursor ?: (now.h / 2 * now.w + now.w / 2)
        when {
            options -> false
            go != null -> { if (cursor != null) cursor = (c / now.w + go.second).coerceIn(0, now.h - 1) * now.w + (c % now.w + go.first).coerceIn(0, now.w - 1) else cursor = c; pz.show(cursor!!); true }
            (k == Key.Spacebar || k == Key.Enter) && cursor != null -> { if (marking) mark(c) else dig(c); true }
            (k == Key.F || k == Key.M) && cursor != null -> { mark(c); true }
            k == Key.F || k == Key.M -> { marking = !marking; true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val left = now.count - Garden.marked(now)
        GameTable(
            ratio = { wide -> if (wide) maxOf(now.w / now.h.toFloat(), 1.28f) else (now.w / now.h.toFloat()).coerceIn(.62f, 1f) }, side = if (low) 290.dp else 300.dp,
            top = { m, wide ->
                val open = now.cells.count { it == GardenState.OPEN }
                PuzzleTop(m, if (endless) "Endless  ·  ${Garden.Grades[now.grade]}" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's garden" else "Level ${now.level}  ·  ${Garden.Grades[now.grade]}",
                    if (finished && Garden.won(now)) "In full bloom!"
                    else if (busy && now.bulbs.isEmpty()) "Planting…"
                    else if (now.bulbs.isEmpty() && !marking && left == now.count) "Tap any square"
                    else if (left == 1) "1 bulb left" else if (left >= 0) "$left bulbs left" else "${-left} too many markers", open.toFloat() / (now.w * now.h - now.count), { options = true; store.playTap() }) {
                    if (!wide) Canvas(Modifier.size(44.dp)) { flower(0, Offset(size.width / 2, size.height * .30f), size.width * .30f, 1f); }
                }
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it away" else if (hint?.put == 2) "Mark" else if (hint?.put == 1) "Open" else "Got it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeSwitch(marking, "Open", "Mark", if (low) 50.dp else 58.dp, { marking = it; store.playTap() }) { if (it) sign(center + Offset(0f, size.height * .02f), size.width * .52f) else trowel(center, size.width * .46f) }
                        val tools = buildList {
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                            if (pz.most > 1.15f) { val near = pz.zoom > (1f + pz.most) / 2f * .8f; add(PuzzleTool(if (near) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn, if (near) "Smaller" else "Bigger") { pz.zoomBy(if (near) .01f else (pz.most * .72f).coerceAtLeast(1.2f) / pz.zoom, Offset(pz.view.width / 2, pz.view.height / 2)); store.playTap() }) }
                            if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        }
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { tools.forEach { RoundTool(it) } }
                        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { tools.forEach { ToolTile(Modifier.weight(1f), it.icon, it.label, ready = it.ready, onClick = it.onClick) } }
                    }
                }
            }
        ) { _ ->
            GardenBoard(now, pz, under, cursor, hint, finished, opening, { sweep.value }, popped, { pop.value }, { bloom.value }, heart, { jolt.value }, { glow.value }, { rise.value },
                Modifier.fillMaxSize().semantics { contentDescription = "Garden of ${now.w} by ${now.h}. ${if (marking) "Mark" else "Open"} mode. $left bulbs to find, ${now.cells.count { it == GardenState.COVERED }} squares covered." }
                    .boardTouch(session, pz, { under = if (finished) null else it }, { touchTap(it) }, { touchHold(it) }))
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("One mistake ends it", "The strict old rule. Otherwise a bulb you dig up is marked and you go on.", strict) { prefs.set("strict", it) }
            if (endless) ChoiceRow("How big?", "Starts a new garden", Garden.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next(now.done, now.points) } } }
            Text("Tip: tap a number when enough bulbs around it are marked, and the rest opens by itself.", Modifier.padding(4.dp), fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
        }
    }
}

// ==================== THE BOARD ====================

private val NumbersDay = listOf(Color(0xFF2F6FD0), Color(0xFF2C8A4B), Color(0xFFD43A4C), Color(0xFF6B3FB4), Color(0xFFB35A12), Color(0xFF12828C), Color(0xFF3A2140), Color(0xFF7A6A72))
private val NumbersNight = listOf(Color(0xFF8CC2FF), Color(0xFF86E39B), Color(0xFFFF9AA6), Color(0xFFCFA9FF), Color(0xFFFFBE7A), Color(0xFF7FE3E6), Color(0xFFFBF0E2), Color(0xFFC9BBC4))
private val Petals = listOf(Color(0xFFFF6F91), Color(0xFFFFD24A), Color(0xFFFFFFFF), Color(0xFFB98CFF), Color(0xFFFF9A5A))

private class GardenSprites(val grass: List<ImageBitmap>, val soil: List<ImageBitmap>, val sign: ImageBitmap)

private fun GardenState.numberAt(i: Int) = Garden.number(this, i)

@Composable
private fun GardenBoard(
    s: GardenState, pz: PanZoom, under: Int?, cursor: Int?, hint: LogicHint?, finished: Boolean, opening: Map<Int, Float>, sweep: () -> Float, popped: Set<Int>, pop: () -> Float,
    bloom: () -> Float, heart: Int, jolt: () -> Float, glow: () -> Float, rise: () -> Float, modifier: Modifier
) {
    val ink = rememberPuzzleInk(); val density = LocalDensity.current; val dark = Look.dark
    val numbers = remember(s.bulbs, s.w) { if (s.bulbs.isEmpty()) emptyList() else List(s.w * s.h) { s.numberAt(it) } }; val bulbs = remember(s.bulbs) { s.bulbs.toSet() }
    val px = with(density) { ceil((pz.fit * minOf(pz.most, 2.2f)).coerceIn(24f, 190f)).toInt() }
    val sprites = remember(px, dark) { GardenSprites(List(6) { v -> makeSprite(px, density) { grass(v) } }, List(2) { v -> makeSprite(px, density) { soil(v) } }, makeSprite(px, density) { sign(center + Offset(0f, size.height * .03f), size.width * .44f) }) }
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { val t = 8.dp.toPx(); drawWoodFrame(21.dp.toPx(), t, Size(size.width + 2 * t, size.height + 2 * t), Offset(-t, -t)); drawRoundRect(if (dark) Color(0xFF2B2036) else Color(0xFF9C7450), size = size, cornerRadius = CornerRadius(13.dp.toPx())) } }) { } }
    Canvas(modifier.onSizeChanged { with(density) { pz.fitTo(Size(it.width.toFloat(), it.height.toFloat()), 31.dp.toPx(), 39.dp.toPx(), 64.dp.toPx()) } }) {
        val u = pz.cell; if (u <= 0f) return@Canvas
        val window = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(13.dp.toPx()))) }
        clipPath(window) {
            val o = pz.corner + Offset(sin(jolt() * 24f) * jolt() * u * .10f, 0f); val t = sweep(); val b = bloom(); val up = rise(); val cell = IntSize(ceil(u).toInt(), ceil(u).toInt())
            fun stamp(p: ImageBitmap, at: Offset, k: Float = 1f, alpha: Float = 1f) { if (k < .02f) return; if (k == 1f) drawImage(p, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = cell, alpha = alpha, filterQuality = FilterQuality.Medium) else scale(k, k, at + Offset(u / 2, u / 2)) { drawImage(p, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = cell, alpha = alpha, filterQuality = FilterQuality.Medium) } }
            for (i in s.cells.indices) {
                val x = i % s.w; val y = i / s.w; val at = o + Offset(x * u, y * u); if (at.x > size.width || at.y > size.height || at.x < -u || at.y < -u) continue
                val c = at + Offset(u / 2, u / 2); val tone = (x + y) % 2; val cellNow = s.cells[i]; val k0 = (up * 1.7f - (x + y) * .7f / (s.w + s.h)).coerceIn(0f, 1f).let { it * (2 - it) }
                stamp(sprites.soil[tone], at)
                val gone = opening[i]?.let { w -> ((t - w) / .24f).coerceIn(0f, 1f) } ?: 1f
                if (cellNow == GardenState.OPEN) {
                    val n = numbers.getOrElse(i) { 0 }; if (n > 0 && gone > .3f) with(ink) { val k = ((gone - .3f) / .7f).let { if (it < 1f) .6f + .4f * it + .25f * sin(it * PI.toFloat()) else 1f }; word("$n", c, u * .60f * k, (if (dark) NumbersNight else NumbersDay)[n - 1], FontWeight.Black) }
                    if (gone < 1f) stamp(sprites.grass[(x * 7 + y * 3) % 3 * 2 + tone], at, 1f + .12f * sin(gone * PI.toFloat()) - gone * .9f, 1f - gone)
                } else if (cellNow == GardenState.SLIP) {
                    val j = if (i in popped) pop() else 1f; bulb(c - Offset(0f, u * .34f * sin(j.coerceIn(0f, 1f) * PI.toFloat())), u * .33f * (.5f + .5f * j), awake = true)
                } else {
                    val press = if (i == under && cellNow == GardenState.COVERED) .90f else 1f; stamp(sprites.grass[(x * 7 + y * 3) % 3 * 2 + tone], at, k0 * press)
                    if (cellNow == GardenState.MARKED && b < .02f) { val j = if (i in popped) pop() else 1f; translate(0f, -(1f - j) * u * .45f) { stamp(sprites.sign, at, .72f + .28f * j, j.coerceIn(0f, 1f)) } }
                    else if (i in popped && cellNow == GardenState.COVERED && pop() < .98f && b < .02f) translate(0f, -pop() * u * .4f) { stamp(sprites.sign, at, 1f, (1f - pop()).coerceIn(0f, 1f)) }
                }
            }
            // Open ground lies lower than the grass around it.
            val shade = Color(0xFF3A2414).copy(alpha = if (dark) .38f else .20f)
            for (i in s.cells.indices) if (s.cells[i] == GardenState.OPEN || s.cells[i] == GardenState.SLIP) { val x = i % s.w; val y = i / s.w; val at = o + Offset(x * u, y * u); if (at.x > size.width || at.y > size.height || at.x < -u || at.y < -u) continue
                fun high(dx: Int, dy: Int) = x + dx !in 0 until s.w || y + dy !in 0 until s.h || s.cells[(y + dy) * s.w + x + dx] != GardenState.OPEN && s.cells[(y + dy) * s.w + x + dx] != GardenState.SLIP
                if (high(0, -1)) drawRect(Brush.verticalGradient(listOf(shade, Color.Transparent), at.y, at.y + u * .20f), at, Size(u, u * .20f)); if (high(-1, 0)) drawRect(Brush.horizontalGradient(listOf(shade.copy(alpha = shade.alpha * .7f), Color.Transparent), at.x, at.x + u * .14f), at, Size(u * .14f, u)) }
            hint?.let { h ->
                val g = glow(); val r = CornerRadius(u * .24f)
                for (i in h.because) { val at = o + Offset(i % s.w * u, i / s.w * u); drawRoundRect(Color(0xFF2FB2C9), at + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), r, style = Stroke(u * .085f)) }
                for (i in h.at) { val at = o + Offset(i % s.w * u, i / s.w * u); drawRoundRect(if (h.wrong) Paper.wrong else Color(0xFFFFE27A), at + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), r, alpha = .25f + .35f * g); drawRoundRect(if (h.wrong) Paper.wrong else Color.White, at + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), r, style = Stroke(u * .07f), alpha = .4f + .6f * g) }
            }
            if (cursor != null) { val at = o + Offset(cursor % s.w * u, cursor / s.w * u); drawRoundRect(Color.White, at + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .24f), style = Stroke(u * .09f)); drawRoundRect(Color(0xFF3F1B45), at + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .24f), style = Stroke(u * .03f)) }
            // Every bulb blooms, from the last square outwards.
            if (b > .01f) for (i in s.bulbs) { val c = o + Offset((i % s.w + .5f) * u, (i / s.w + .5f) * u); val far = hypot((i % s.w - heart % s.w).toFloat(), (i / s.w - heart / s.w).toFloat()) / hypot(s.w.toFloat(), s.h.toFloat()); val k = ((b - far * .62f) / .30f).coerceIn(0f, 1f); if (k > 0f) flower((i * 5 + i / s.w) % 5, c - Offset(0f, u * .10f), u * .36f, k) }
        }
        drawInnerShade(Offset.Zero, size, 13.dp.toPx(), 7.dp.toPx())
    }
}

// ==================== GRASS, SOIL, SIGN, BULB, FLOWERS ====================

private fun DrawScope.grass(variant: Int) {
    val u = size.width; val dark = Look.dark; val base = if (variant % 2 == 0) (if (dark) Color(0xFF3C8A5C) else Color(0xFF8FD468)) else (if (dark) Color(0xFF337B52) else Color(0xFF7EC75A)); val foot = if (dark) Color(0xFF1E5238) else Color(0xFF4E9638); val g = u * .02f; val r = CornerRadius(u * .20f)
    drawRoundRect(foot, Offset(g, g), Size(u - 2 * g, u - 2 * g), r); drawRoundRect(Brush.verticalGradient(listOf(lerp(base, Color.White, if (dark) .14f else .30f), base)), Offset(g, g), Size(u - 2 * g, u * .89f), r)
    drawRoundRect(Color.White.copy(alpha = if (dark) .14f else .38f), Offset(u * .13f, u * .07f), Size(u * .42f, u * .055f), CornerRadius(u * .03f))
    val rng = Random(variant * 13 + 5); val blade = lerp(foot, base, .35f)
    repeat(3) { val x = u * (.20f + rng.nextFloat() * .58f); val y = u * (.36f + rng.nextFloat() * .42f); for (q in -1..1) { val p = Path().apply { moveTo(x + q * u * .035f, y); quadraticTo(x + q * u * .05f, y - u * .08f, x + q * u * .085f, y - u * (.13f - .02f * q * q)) }; drawPath(p, blade.copy(alpha = .75f), style = Stroke(u * .028f, cap = StrokeCap.Round)) } }
}
private fun DrawScope.soil(variant: Int) {
    val u = size.width; val dark = Look.dark; val base = if (variant == 0) (if (dark) Color(0xFF4A3A58) else Color(0xFFF6E6C8)) else (if (dark) Color(0xFF433450) else Color(0xFFF0DCB8)); drawRect(base)
    val rng = Random(variant + 2); val dot = if (dark) Color(0xFF5E4C6E) else Color(0xFFDDC296); repeat(7) { drawCircle(dot, u * (.012f + rng.nextFloat() * .018f), Offset(u * rng.nextFloat(), u * rng.nextFloat()), alpha = .8f) }
}

/** A small wooden plant sign with a tulip on it. */
private fun DrawScope.sign(c: Offset, r: Float) {
    val wood = Color(0xFFF3CB8E); val low = Color(0xFFB57C43); val w = r * 1.50f; val h = r * 1.18f; val o = c + Offset(-w / 2, -r * .86f)
    drawOval(Color.Black.copy(alpha = .25f), c + Offset(-r * .42f, r * .78f), Size(r * .84f, r * .22f))
    drawRoundRect(low, c + Offset(-r * .12f, -r * .1f), Size(r * .24f, r * 1.02f), CornerRadius(r * .08f)); drawRoundRect(lerp(wood, low, .35f), c + Offset(-r * .12f, -r * .1f), Size(r * .12f, r * 1.0f), CornerRadius(r * .06f))
    drawRoundRect(Color.Black.copy(alpha = .20f), o + Offset(r * .04f, r * .12f), Size(w, h), CornerRadius(r * .26f)); drawRoundRect(low, o + Offset(0f, r * .07f), Size(w, h), CornerRadius(r * .26f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFEBC6), wood), o.y, o.y + h), o, Size(w, h), CornerRadius(r * .26f))
    tulipHead(o + Offset(w / 2, h * .50f), r * .40f, Color(0xFFE8476B))
}
private fun DrawScope.tulipHead(c: Offset, r: Float, col: Color) {
    val p = Path().apply { moveTo(c.x - r * .86f, c.y - r * .80f); quadraticTo(c.x - r * .50f, c.y - r * .62f, c.x - r * .36f, c.y - r * .34f); quadraticTo(c.x - r * .12f, c.y - r * .85f, c.x, c.y - r * 1.10f); quadraticTo(c.x + r * .12f, c.y - r * .85f, c.x + r * .36f, c.y - r * .34f); quadraticTo(c.x + r * .50f, c.y - r * .62f, c.x + r * .86f, c.y - r * .80f); cubicTo(c.x + r * 1.10f, c.y + r * .20f, c.x + r * .70f, c.y + r, c.x, c.y + r); cubicTo(c.x - r * .70f, c.y + r, c.x - r * 1.10f, c.y + r * .20f, c.x - r * .86f, c.y - r * .80f); close() }
    drawPath(p, Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col), c.y - r, c.y + r)); drawPath(Path().apply { moveTo(c.x, c.y - r * 1.05f); cubicTo(c.x + r * .5f, c.y - r * .4f, c.x + r * .42f, c.y + r * .6f, c.x, c.y + r * .92f); cubicTo(c.x - r * .42f, c.y + r * .6f, c.x - r * .5f, c.y - r * .4f, c.x, c.y - r * 1.05f); close() }, lerp(col, Color.White, .22f).copy(alpha = .8f)); drawCircle(Color.White.copy(alpha = .5f), r * .12f, c + Offset(-r * .52f, -r * .05f))
}
private fun DrawScope.trowel(c: Offset, r: Float) = rotate(38f, c) {
    drawRoundRect(Color(0xFFA5642F), c + Offset(-r * .17f, -r * 1.05f), Size(r * .34f, r * .82f), CornerRadius(r * .17f)); drawRoundRect(Color(0xFFD99050), c + Offset(-r * .17f, -r * 1.05f), Size(r * .17f, r * .80f), CornerRadius(r * .10f)); drawRect(Color(0xFF8A95A5), c + Offset(-r * .07f, -r * .26f), Size(r * .14f, r * .30f))
    val p = Path().apply { moveTo(c.x - r * .40f, c.y); quadraticTo(c.x, c.y - r * .16f, c.x + r * .40f, c.y); cubicTo(c.x + r * .46f, c.y + r * .55f, c.x + r * .2f, c.y + r * .9f, c.x, c.y + r * 1.10f); cubicTo(c.x - r * .2f, c.y + r * .9f, c.x - r * .46f, c.y + r * .55f, c.x - r * .40f, c.y); close() }
    drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFE6ECF3), Color(0xFF9AA8BA)), c.x - r * .4f, c.x + r * .4f)); drawLine(Color.White.copy(alpha = .8f), c + Offset(-r * .14f, r * .16f), c + Offset(-r * .10f, r * .68f), r * .07f, StrokeCap.Round)
}
/** An onion-shaped bulb. Asleep under the ground, wide awake when dug up by mistake. */
private fun DrawScope.bulb(c: Offset, r: Float, awake: Boolean) {
    drawOval(Color.Black.copy(alpha = .22f), c + Offset(-r * .8f, r * .72f), Size(r * 1.6f, r * .34f))
    for (q in -2..2) drawLine(Color(0xFFD9B98A), c + Offset(q * r * .16f, r * .80f), c + Offset(q * r * .26f, r * 1.08f), r * .07f, StrokeCap.Round)
    val p = Path().apply { moveTo(c.x, c.y - r * 1.12f); cubicTo(c.x + r * .12f, c.y - r * .62f, c.x + r, c.y - r * .46f, c.x + r * .94f, c.y + r * .26f); cubicTo(c.x + r * .88f, c.y + r * .80f, c.x + r * .42f, c.y + r * .92f, c.x, c.y + r * .92f); cubicTo(c.x - r * .42f, c.y + r * .92f, c.x - r * .88f, c.y + r * .80f, c.x - r * .94f, c.y + r * .26f); cubicTo(c.x - r, c.y - r * .46f, c.x - r * .12f, c.y - r * .62f, c.x, c.y - r * 1.12f); close() }
    drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF6CF9A), Color(0xFFCF8A52)), c + Offset(-r * .3f, -r * .2f), r * 1.5f)); for (q in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(c.x, c.y - r * .95f); cubicTo(c.x + q * r * .4f, c.y - r * .4f, c.x + q * r * .62f, c.y + r * .3f, c.x + q * r * .30f, c.y + r * .88f) }, Color(0xFFB06E3C).copy(alpha = .45f), style = Stroke(r * .05f))
    val leaf = Path().apply { moveTo(c.x, c.y - r * 1.02f); quadraticTo(c.x - r * .42f, c.y - r * 1.2f, c.x - r * .34f, c.y - r * 1.62f); quadraticTo(c.x + r * .02f, c.y - r * 1.5f, c.x, c.y - r * 1.02f); close(); moveTo(c.x, c.y - r * 1.02f); quadraticTo(c.x + r * .34f, c.y - r * 1.12f, c.x + r * .40f, c.y - r * 1.46f); quadraticTo(c.x + r * .05f, c.y - r * 1.42f, c.x, c.y - r * 1.02f); close() }; drawPath(leaf, Color(0xFF6FBF4F))
    val ink = Color(0xFF4A2A22)
    if (awake) { for (q in listOf(-1f, 1f)) { drawCircle(Color.White, r * .20f, c + Offset(q * r * .33f, r * .10f)); drawCircle(ink, r * .10f, c + Offset(q * r * .33f, r * .12f)) }; drawOval(ink, c + Offset(-r * .10f, r * .40f), Size(r * .20f, r * .24f)) }
    else { for (q in listOf(-1f, 1f)) drawArc(ink, 20f, 140f, false, c + Offset(q * r * .33f - r * .15f, -r * .02f), Size(r * .30f, r * .22f), style = Stroke(r * .07f, cap = StrokeCap.Round)); drawArc(ink, 20f, 140f, false, c + Offset(-r * .10f, r * .28f), Size(r * .20f, r * .16f), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
    for (q in listOf(-1f, 1f)) drawCircle(Color(0xFFFF8F8F).copy(alpha = .55f), r * .12f, c + Offset(q * r * .60f, r * .36f))
}

/** Tulip, daisy, poppy, cornflower, sunflower. [k] is how far it has opened. */
internal fun DrawScope.flower(kind: Int, c: Offset, r: Float, k: Float) {
    val grow = k.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val open = ((k - .35f) / .65f).coerceIn(0f, 1f).let { it + .35f * sin(it * PI.toFloat()) * (1 - it) }; val green = Color(0xFF4FA03E)
    val foot = c + Offset(0f, r * 1.20f); val head = foot + (c - foot) * grow
    drawLine(green, foot, head, r * .15f, StrokeCap.Round)
    for (q in listOf(-1f, 1f)) { val p = Path().apply { moveTo(foot.x, foot.y - r * .05f); quadraticTo(foot.x + q * r * .75f * grow, foot.y - r * .25f, foot.x + q * r * .72f * grow, foot.y - r * .85f * grow); quadraticTo(foot.x + q * r * .18f, foot.y - r * .62f * grow, foot.x, foot.y - r * .05f); close() }; drawPath(p, if (q < 0) green else Color(0xFF6DBB55)) }
    val s = r * open; if (s < 1f) return
    drawCircle(Color.Black.copy(alpha = .12f), s * .75f, head + Offset(s * .08f, s * .16f))
    when (kind) {
        0 -> tulipHead(head, s * .72f, Color(0xFFF0507A))
        1 -> { for (i in 0 until 10) rotate(i * 36f, head) { drawOval(Brush.verticalGradient(listOf(Color.White, Color(0xFFE7E3F3)), head.y - s * .9f, head.y), head + Offset(-s * .16f, -s * .92f), Size(s * .32f, s * .74f)) }; drawCircle(Color(0xFFE79A1C), s * .29f, head); drawCircle(Color(0xFFFFC93C), s * .24f, head - Offset(s * .03f, s * .04f)) }
        2 -> { for (i in 0 until 4) rotate(i * 90f + 45f, head) { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFC9232B), Color(0xFFFF6A55)), head, s), head + Offset(-s * .52f, -s * .92f), Size(s * 1.04f, s * .84f)) }; drawCircle(Color(0xFF3A2230), s * .24f, head); for (i in 0 until 8) drawCircle(Color(0xFFFFD98A), s * .045f, head + Offset(cos(i * .785f), sin(i * .785f)) * (s * .34f)) }
        3 -> { for (i in 0 until 8) rotate(i * 45f, head) { val p = Path().apply { moveTo(head.x, head.y); lineTo(head.x - s * .26f, head.y - s * .72f); lineTo(head.x - s * .10f, head.y - s * .62f); lineTo(head.x, head.y - s * .92f); lineTo(head.x + s * .10f, head.y - s * .62f); lineTo(head.x + s * .26f, head.y - s * .72f); close() }; drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6B4FE0), Color(0xFF9DB0FF)), head, s)) }; drawCircle(Color(0xFF4B2FA8), s * .20f, head) }
        else -> { for (ring in 0..1) for (i in 0 until 12) rotate(i * 30f + ring * 15f, head) { drawOval(if (ring == 0) Color(0xFFF2A01E) else Color(0xFFFFCB35), head + Offset(-s * .13f, -s * (.96f - ring * .08f)), Size(s * .26f, s * .62f)) }; drawCircle(Color(0xFF7A4522), s * .42f, head); drawCircle(Color(0xFF9A5C2E), s * .30f, head - Offset(s * .04f, s * .05f)); for (i in 0 until 6) drawCircle(Color(0xFF5E3218), s * .04f, head + Offset(cos(i * 1.05f), sin(i * 1.05f)) * (s * .20f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A little corner of garden for the cover and the guide. Letters: g grass, digits open ground, m sign, f flower, b bulb. */
private fun DrawScope.patch(ink: PuzzleInk, rows: List<String>, u: Float, o: Offset, extra: DrawScope.(u: Float, mid: (Int, Int) -> Offset) -> Unit = { _, _ -> }) {
    val w = rows[0].length * u; val h = rows.size * u; val t = u * .20f
    translate(o.x, o.y) {
        drawWoodFrame(u * .36f, t, Size(w + 2 * t, h + 2 * t), Offset(-t, -t)); drawRoundRect(if (Look.dark) Color(0xFF2B2036) else Color(0xFF9C7450), size = Size(w, h), cornerRadius = CornerRadius(u * .16f))
        clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(u * .16f))) }) {
            rows.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> translate(x * u, y * u) { val cell = Size(u, u); val mid = Offset(u / 2, u / 2)
                tileScope(cell) { soil((x + y) % 2) }
                when (ch) { 'g' -> tileScope(cell) { grass((x * 7 + y * 3) % 3 * 2 + (x + y) % 2) }; 'm' -> { tileScope(cell) { grass((x * 7 + y * 3) % 3 * 2 + (x + y) % 2) }; sign(mid + Offset(0f, u * .03f), u * .44f) }; 'b' -> bulb(mid, u * .32f, true); in '1'..'8' -> with(ink) { word("$ch", mid, u * .62f, (if (Look.dark) NumbersNight else NumbersDay)[ch - '1'], FontWeight.Black) }; 'f' -> { tileScope(cell) { grass((x + y) % 2) } } }
            } } }
        }
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> if (ch == 'f') flower((x * 2 + y) % 5, Offset((x + .5f) * u, (y + .42f) * u), u * .42f, 1f) } }
        extra(u) { x, y -> Offset((x + .5f) * u, (y + .5f) * u) }
    }
}
/** Lets a drawing made for a whole canvas fill just one tile. */
private inline fun DrawScope.tileScope(area: Size, draw: DrawScope.() -> Unit) { val was = drawContext.size; drawContext.size = area; draw(); drawContext.size = was }

internal val MinesweeperCover: DrawScope.(TextMeasurer) -> Unit = { m -> val u = minOf(size.width * .84f / 4.4f, size.height * .80f / 3.4f); patch(PuzzleInk(m), listOf("g2fg", "m32f", "g211"), u, Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2 + u * .08f)) }

internal val MinesweeperGuide = listOf(
    GuidePage("Find the safe squares", "Bulbs sleep under the grass. Open every square that hides none. Your first tap is always safe.", 3.4f) { t, m ->
        val u = minOf(size.width * .84f / 5f, size.height * .80f / 4f); val o = Offset((size.width - 5 * u) / 2, size.height * .12f); val k = smooth(t, .9f, 1.5f); val to = o + Offset(2.5f * u, 1.5f * u)
        patch(PuzzleInk(m), if (t < .9f) listOf("ggggg", "ggggg", "ggggg", "ggggg") else listOf("g1 1g", "g1 2g", "g2 1g", "g1 1g"), u, o) { v, mid -> if (k in .001f..0.999f) for (y in 0..3) for (x in 1..3) { val w = 1f - (k * 1.6f - hypot(x - 2f, y - 1f) * .25f).coerceIn(0f, 1f); if (w > .02f) { val c = mid(x, y); scale(w, w, c) { translate(c.x - v / 2, c.y - v / 2) { tileScope(Size(v, v)) { grass((x * 7 + y * 3) % 3 * 2 + (x + y) % 2) } } } } } }
        val c = to + (Offset(size.width * .9f, size.height * .9f) - to) * (1f - smooth(t, .2f, .75f)); drawFinger(c + Offset(u * .1f, u * .2f), u * .9f, 1f - smooth(t, 1.4f, 1.9f), pressed = t in .75f..1.1f)
    },
    GuidePage("Numbers count bulbs", "A 1 touches one bulb, a 2 touches two, also at the corners.", 3.6f) { t, m ->
        val u = minOf(size.width * .84f / 5f, size.height * .80f / 3f) * .96f; val o = Offset((size.width - 5 * u) / 2, (size.height - 3 * u) / 2); val a = smooth(t, .5f, 1f); val b = smooth(t, 1.2f, 1.6f)
        patch(PuzzleInk(m), listOf("1g21 ", "12g1 ", " 111 "), u, o) { v, mid -> drawRoundRect(Color(0xFFFFE27A), mid(2, 1) - Offset(v * 1.46f, v * 1.46f), Size(v * 2.92f, v * 2.92f), CornerRadius(v * .3f), alpha = a * (1 - smooth(t, 3.2f, 3.6f)), style = Stroke(v * .07f)); if (b > 0f) { for ((x, y) in listOf(1 to 0, 2 to 1)) bulb(mid(x, y) - Offset(0f, v * .05f), v * .30f * (b + .3f * sin(b * PI.toFloat())), false) } }
    },
    GuidePage("Mark bulbs with a sign", "Hold a square, or switch to Mark and tap. When a number has enough signs, tap it to open the rest.", 4f) { t, m ->
        val u = minOf(size.width * .84f / 4f, size.height * .80f / 3f) * .94f; val o = Offset((size.width - 4 * u) / 2, (size.height - 3 * u) / 2); val on = t > 1.5f; val open = t > 2.9f
        patch(PuzzleInk(m), listOf("11${if (open) "2" else "g"}g", "1${if (on) "m" else "g"}${if (open) "2" else "g"}g", "111g").map { it.take(4) }, u, o) { v, mid -> if (t in .7f..1.5f) drawArc(Color.White, -90f, 360f * smooth(t, .7f, 1.5f), false, mid(1, 1) - Offset(v * .42f, v * .42f), Size(v * .84f, v * .84f), style = Stroke(v * .09f, cap = StrokeCap.Round)) }
        val a = o + Offset(1.5f * u, 1.5f * u); val b = o + Offset(1.5f * u, .5f * u); val far = Offset(size.width * .9f, size.height * .95f); val c = far + (a - far) * smooth(t, .1f, .6f) + (b - a) * smooth(t, 2f, 2.6f)
        drawFinger(c + Offset(u * .1f, u * .22f), u * .85f, 1f - smooth(t, 3.2f, 3.6f), pressed = t in .65f..1.6f || t in 2.65f..2.95f)
    },
    GuidePage("The garden blooms", "When all other squares are open, every bulb grows into a flower. You never have to guess.", 3.2f) { t, m ->
        val u = minOf(size.width * .84f / 5f, size.height * .74f / 3f); val o = Offset((size.width - 5 * u) / 2, (size.height - 3 * u) / 2 + u * .1f)
        patch(PuzzleInk(m), listOf("g22g1", "2g321", "12g1 "), u, o) { v, mid -> listOf(0 to 0, 3 to 0, 1 to 1, 2 to 2).forEachIndexed { i, (x, y) -> flower(listOf(0, 4, 1, 2)[i], mid(x, y) - Offset(0f, v * .1f), v * .42f, smooth(t, .3f + i * .3f, 1.1f + i * .3f)) } }
    }
)
