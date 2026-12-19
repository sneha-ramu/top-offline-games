package com.topgames.ui.games

import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.IslandBridgesState
import com.topgames.core.games.IslandBridges
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Island Bridges: sandy islands in a calm sea, joined by wooden bridges. Each number is how many bridges meet there.

@Composable
internal fun IslandBridgesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<IslandBridgesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.bridges.size == it.answer.size && it.pairs.size == 2 * it.answer.size }
        PreparePuzzle(session, saved, {
            if (endless) IslandBridges.new(level, Random.nextInt(1, Int.MAX_VALUE), true, islandBridgesIsleSize(prefs)) else if (state.dailyModeActive) IslandBridges.new(level, currentEpochDay().toInt() * 31 + 61, size = 8) else IslandBridges.new(level, levelSeed(level, 61))
        }) { IslandBridgesIsleTable(game, state, store, prefs, endless, it) }
    }
}
private fun islandBridgesIsleSize(prefs: PuzzlePrefs) = listOf(6, 8, 10, 11)[prefs.number("size", 1).coerceIn(0, 3)]

@Composable
private fun IslandBridgesIsleTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: IslandBridgesState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<IslandBridgesState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val w = now.w; val h = now.h
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardPx by remember(session) { mutableStateOf(Size(1f, 1f)) }; var held by remember(session) { mutableStateOf<Int?>(null) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }
    val tide = remember(session) { Animatable(0f) }; var fresh by remember(session) { mutableStateOf(-1) }; val pop = remember(session) { Animatable(1f) }
    var told by remember(session) { mutableStateOf(-1) }; val shake = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(session) { while (true) { tide.animateTo(1f, tween(6000, easing = LinearEasing)); tide.snapTo(0f) } }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.3f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val z = islandBridgesIsleSize(prefs); ahead.prepare(z) { IslandBridges.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }
    val map = remember(now.islands) { IslandBridges.map(now) }
    val has = remember(now.bridges) { now.islands.indices.map { IslandBridges.has(now, it) } }

    suspend fun next(done: Int, points: Int) {
        val z = islandBridgesIsleSize(prefs); val f = ahead.take(z) { IslandBridges.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); shine.snapTo(0f); hint = null; held = null; finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun spot(k: Int): Offset { val u = boardPx.width / w; val c = now.islands[k]; return Offset((c % w + .5f) * u, (c / w + .5f) * u) }
    fun finish() {
        if (finished) return
        finished = true; hint = null; held = null
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(160) } }
            launch { for (k in now.islands.indices.shuffled().take(12)) { sparks.burst(spot(k), IslandBridgesIsleSparks.random(), boardPx.width / w, 7, .8f); delay(90) } }
            shine.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) { val points = now.points + IslandBridges.score(now); store.updateVaultBestScore(game, points); cheer = listOf("All joined!", "Bridges built!", "Well done!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(250); kept = false; store.recordVaultWin(game, IslandBridges.score(now), "Level ${now.level} done!", IslandBridges.stars(now)) }
        }
    }
    LaunchedEffect(session) { if (IslandBridges.won(now)) { delay(700); finish() } }

    fun build(p: Int, v: Int? = null) {
        if (finished) return
        val before = now; now = if (v == null) IslandBridges.cycle(now, p) else IslandBridges.set(now, p, v)
        if (now == before) { if (IslandBridges.blocked(now, p)) { told = p; scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420)) }; store.playClip("sugar_no.wav", gain = .35f) }; return }
        hint = null; fresh = p; scope.launch { pop.snapTo(0f); pop.animateTo(1f, tween(320)) }
        val n = now.bridges[p]
        if (n == 0) store.playClip("sand_brush_soft.wav", gain = .5f) else store.playClip("wood_piece_place_heavy.wav", if (n == 2) 3 else 0, .55f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val nowFull = listOf(now.a(p), now.b(p)).filter { IslandBridges.has(now, it) == now.need[it] && IslandBridges.has(before, it) != now.need[it] }
        if (nowFull.isNotEmpty()) scope.launch { delay(120); store.playClip("glass_clink_chime.wav", IslandBridges.fullIslands(now) % 12, .45f); for (k in nowFull) sparks.burst(spot(k), IslandBridgesIsleSparks[1], boardPx.width / w, 5, .5f) }
        if (IslandBridges.won(now)) finish()
    }
    fun askHint() { if (finished) return; val hh = IslandBridges.hint(now) ?: return; hint = hh; held = null; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val hh = hint ?: return; hint = null; build(hh.at.first(), hh.put) }
    fun change(to: IslandBridgesState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .45f); if (IslandBridges.won(now)) finish() }
    fun restart() { if (finished) return; scope.launch { finished = true; next(now.done, now.points) } }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(IslandBridges.redo(now)); true }
            k == Key.Z && cmd -> { change(IslandBridges.undo(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || held != null) -> { hint = null; held = null; true }
            else -> false
        }
    }) { low ->
        val full = IslandBridges.fullIslands(now); val total = now.islands.size
        GameTable(
            ratio = { _ -> w / h.toFloat() }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's islands" else if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) "Level ${now.level}" else "Level ${now.level}  ·  ${IslandBridges.Grades[now.grade]}") + "  ·  $total islands",
                    if (finished) "Solved!" else if (full == total) "Not all joined up yet" else "$full of $total islands done", full / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Fix it" else "Build it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    IslandBridgesTally(full, total, IslandBridges.groups(now), if (low) 48.dp else 56.dp)
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(IslandBridges.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(IslandBridges.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finished && now.bridges.any { it != 0 }) { change(IslandBridges.clear(now)) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                    }
                }
            }
        ) { _ ->
            val buildNow by rememberUpdatedState(::build); val mapNow by rememberUpdatedState(map)
            IslandBridgesIsleBoard(IslandBridgesIsleView(now, map, has, hint, held, finger, fresh, { pop.value }, told, { shake.value }, { glow.value }, { rise.value }, { shine.value }, { tide.value }),
                Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = "Island bridges board with $total islands, $full complete." }.pointerInput(session, w, h) {
                    fun u() = size.width / w.toFloat()
                    fun islandAt(p: Offset): Int? { val u = u(); return now.islands.indices.minByOrNull { val c = now.islands[it]; (Offset((c % w + .5f) * u, (c / w + .5f) * u) - p).getDistance() }?.takeIf { val c = now.islands[it]; (Offset((c % w + .5f) * u, (c / w + .5f) * u) - p).getDistance() < u * .55f } }
                    /** The pair whose bridge line passes under a point. */
                    fun pairAt(p: Offset): Int? { val u = u(); val x = (p.x / u).toInt(); val y = (p.y / u).toInt(); val cell = y * w + x
                        return now.answer.indices.filter { cell in mapNow.span(it) }.minByOrNull { q -> val a = now.islands[now.a(q)]; if (a / w == now.islands[now.b(q)] / w) abs(p.y - (y + .5f) * u) else abs(p.x - (x + .5f) * u) } }
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val from = islandAt(down.position); held = from; finger = null; var to: Int? = null
                        while (true) {
                            val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break
                            if (from != null) { finger = c.position; to = islandAt(c.position)?.takeIf { it != from } }
                        }
                        held = null; finger = null
                        // Drag from island to island, or tap on the water between two islands.
                        if (from != null && to != null) { val q = IslandBridges.pairOf(now, from, to); if (q >= 0) buildNow(q, null) }
                        else if (from == null) pairAt(down.position)?.let { buildNow(it, null) }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("Small", "Medium", "Large", "Huge"), prefs.number("size", 1)) { prefs.set("size", it); options = false; restart() }
            else androidx.compose.material3.Text("Drag from one island to another to build a bridge. Drag again for a second one, a third time to take them away. You can also tap the water between two islands.", color = Look.InkSoft)
        }
    }
}

// ==================== SEA, SAND AND WOOD ====================

private val IslandBridgesIsleSparks = listOf(Color(0xFFFFF2C2), Color(0xFF8EF0D0), Color(0xFFFFFFFF), Color(0xFFFFD27A))

/** Two little signs on the jetty: islands with all their bridges, and how many groups are still apart. */
@Composable
private fun IslandBridgesTally(full: Int, total: Int, groups: Int, height: Dp) {
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun sign(m: Modifier, words: String, good: Boolean, mark: DrawScope.() -> Unit) = Surface(m.fillMaxHeight(), shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Canvas(Modifier.size(height * .52f)) { mark() }
                Text(words, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = if (good) Color(0xFF2E8B57) else Look.Ink)
            }
        }
        sign(Modifier.weight(1f).semantics { contentDescription = "$full of $total islands have all their bridges" }, "$full / $total full", full == total) {
            val r = size.minDimension / 2; drawCircle(Color(0xFFE9CF95), r, center); drawCircle(Color(0xFFB08A4A), r, center, style = Stroke(r * .14f))
            drawArc(Color(0xFF5DAE5B), 180f, 180f, true, center - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f))
        }
        sign(Modifier.weight(1.15f).semantics { contentDescription = if (groups <= 1) "All islands joined" else "$groups groups still apart" }, if (groups <= 1) "All joined" else "$groups groups apart", groups <= 1) {
            val r = size.minDimension * .2f; val a = Offset(r, size.height / 2); val b = Offset(size.width - r, size.height / 2)
            drawLine(Color(0xFF9A6B3C), a, b, strokeWidth = r * .9f); drawLine(Color(0xFFC8955A), a, b, strokeWidth = r * .45f)
            for (c in listOf(a, b)) { drawCircle(Color(0xFFE9CF95), r, c); drawCircle(Color(0xFFB08A4A), r, c, style = Stroke(r * .25f)) }
        }
    }
}

private object IslandBridgesSea {
    val deep get() = if (Look.dark) Color(0xFF0D3446) else Color(0xFF5CC6D0)
    val shallow get() = if (Look.dark) Color(0xFF15526A) else Color(0xFF9BE3E2)
    val foam get() = if (Look.dark) Color(0xFF6FB9CC) else Color(0xFFFFFFFF)
    val sand = Color(0xFFF2D9A6)
    val sandLow = Color(0xFFD9B57A)
    val grass = Color(0xFF7BC67E)
    val ink = Color(0xFF5A3A1C)
    val wood = Color(0xFFB07A45)
    val woodLow = Color(0xFF7A4E27)
    val rope = Color(0xFF5E3C1E)
}

private fun DrawScope.islandBridgesDrawSea(w: Int, h: Int) {
    // The water reaches a little past the outer islands so their rings never sit on the rim.
    val u = size.width / w; val o = -u * .1f; val at = Offset(o, o); val big = Size(size.width - 2 * o, size.height - 2 * o); val r = CornerRadius(u * .56f)
    drawRoundRect(Color.Black.copy(alpha = .14f), at + Offset(0f, u * .12f), big, r)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(IslandBridgesSea.shallow, IslandBridgesSea.deep), Offset(size.width * .4f, size.height * .35f), size.maxDimension * .8f), at, big, r)
    drawRoundRect(Color.White.copy(alpha = if (Look.dark) .08f else .5f), at, big, r, style = Stroke(u * .08f))
    drawInnerShade(at, big, r.x, u * .2f)
}

private class IslandBridgesIsleView(val s: IslandBridgesState, val map: IslandBridges.Map, val has: List<Int>, val hint: LogicHint?, val held: Int?, val finger: Offset?, val fresh: Int, val pop: () -> Float, val told: Int, val shake: () -> Float, val glow: () -> Float, val rise: () -> Float, val shine: () -> Float, val tide: () -> Float)

/** One plank bridge from [a] to [b]; [n] is 1 or 2 side by side. */
private fun DrawScope.islandBridgesDrawBridge(a: Offset, b: Offset, n: Int, u: Float, alpha: Float = 1f, tint: Color? = null) {
    val d = b - a; val len = d.getDistance(); if (len < 1f) return; val dir = d / len; val side = Offset(-dir.y, dir.x)
    val offs = if (n == 2) listOf(-.14f, .14f) else listOf(0f)
    for (o in offs) {
        val s0 = a + dir * u * .34f + side * o * u; val s1 = b - dir * u * .34f + side * o * u; val wide = u * (if (n == 2) .13f else .17f)
        drawLine(Color.Black.copy(alpha = .22f * alpha), s0 + Offset(0f, u * .05f), s1 + Offset(0f, u * .05f), wide * 1.1f)
        drawLine(tint ?: IslandBridgesSea.wood, s0, s1, wide, alpha = alpha)
        val planks = (len / (u * .16f)).toInt(); for (k in 1 until planks) { val p = s0 + (s1 - s0) * (k / planks.toFloat()); drawLine(IslandBridgesSea.woodLow, p - side * wide * .5f, p + side * wide * .5f, u * .018f, alpha = alpha * .8f) }
        drawLine(IslandBridgesSea.rope, s0 - side * wide * .52f, s1 - side * wide * .52f, u * .022f, alpha = alpha); drawLine(IslandBridgesSea.rope, s0 + side * wide * .52f, s1 + side * wide * .52f, u * .022f, alpha = alpha)
    }
}
private fun DrawScope.islandBridgesDrawIsland(ink: PuzzleInk, c: Offset, u: Float, n: Int, state: Int, alpha: Float, tide: Float, seed: Int) {
    // state: 0 open, 1 complete, 2 too many.
    val r = u * .40f
    drawCircle(IslandBridgesSea.foam.copy(alpha = (.35f + .15f * sin((tide + seed * .13f) * 6.283f)) * alpha), r * 1.22f, c)
    drawCircle(IslandBridgesSea.sandLow, r, c + Offset(0f, r * .1f), alpha = alpha)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0CF), IslandBridgesSea.sand), c - Offset(r * .3f, r * .35f), r * 1.2f), r * .94f, c, alpha = alpha)
    if (state == 1) { val p = Path().apply { moveTo(c.x - r * .8f, c.y - r * .2f); quadraticTo(c.x, c.y - r * 1.25f, c.x + r * .8f, c.y - r * .2f); quadraticTo(c.x, c.y - r * .55f, c.x - r * .8f, c.y - r * .2f) }; drawPath(p, IslandBridgesSea.grass, alpha = alpha) }
    if (state == 2) drawCircle(Paper.wrong, r * .94f, c, style = Stroke(r * .14f), alpha = alpha)
    with(ink) { word("$n", c + Offset(0f, r * .08f), r * 1.05f, if (state == 2) Paper.wrong else IslandBridgesSea.ink, FontWeight.Black, alpha) }
}

@Composable
private fun IslandBridgesIsleBoard(v: IslandBridgesIsleView, modifier: Modifier) {
    val s = v.s; val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark, s.w, s.h) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { islandBridgesDrawSea(s.w, s.h) } }) { } }
    Canvas(modifier) {
        val w = s.w; val u = size.width / w; val rise = v.rise(); val tide = v.tide(); val hh = v.hint
        fun c(k: Int) = Offset((s.islands[k] % w + .5f) * u, (s.islands[k] / w + .5f) * u)
        // Gentle ripples.
        for (k in 0 until 18) { val x = ((k * 0.37f + tide * (.4f + k % 3 * .1f)) % 1f) * size.width; val y = ((k * 0.61f) % 1f) * size.height; drawLine(IslandBridgesSea.foam.copy(alpha = .16f), Offset(x, y), Offset(x + u * .5f, y), u * .03f, StrokeCap.Round) }
        if (hh != null) for (p in hh.at) drawLine(if (hh.wrong) Paper.wrongFill else Paper.answer, c(s.a(p)), c(s.b(p)), u * .5f, StrokeCap.Round, alpha = v.glow())
        // A held island shows where it can reach.
        v.held?.let { k -> for (p in v.map.mine[k]) drawLine(Color.White.copy(alpha = .25f), c(k), c(v.map.other(p, k)), u * .08f, StrokeCap.Round) }
        for (p in s.bridges.indices) { val n = s.bridges[p]; if (n == 0) continue; val f = if (p == v.fresh) v.pop() else 1f; val a = c(s.a(p)); val b = c(s.b(p)); val m = (a + b) / 2f; islandBridgesDrawBridge(m + (a - m) * f, m + (b - m) * f, n, u, rise) }
        if (hh != null && !hh.wrong) for (p in hh.at) islandBridgesDrawBridge(c(s.a(p)), c(s.b(p)), hh.put, u, .45f * v.glow())
        if (v.told >= 0 && v.shake() > 0f) drawLine(Paper.wrong.copy(alpha = v.shake() * .6f), c(s.a(v.told)), c(s.b(v.told)), u * .1f, StrokeCap.Round)
        v.held?.let { k -> v.finger?.let { f -> drawLine(IslandBridgesSea.wood.copy(alpha = .7f), c(k), f, u * .12f, StrokeCap.Round) } }
        val shine = v.shine()
        for (k in s.islands.indices) { val st = if (v.has[k] == s.need[k]) 1 else if (v.has[k] > s.need[k]) 2 else 0; val lift = if (k == v.held) 1.08f else 1f; islandBridgesDrawIsland(ink, c(k), u * lift * (1f + .06f * sin(shine * 3.14f)), s.need[k], st, rise, tide, k)
            if (hh != null && k in hh.because) drawCircle(Paper.proof, u * .46f, c(k), style = Stroke(u * .06f)) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.islandBridgesMiniIsles(ink: PuzzleInk, w: Int, h: Int, isles: List<Pair<Int, Int>>, bridges: List<Triple<Int, Int, Int>>, u: Float, o: Offset, done: Set<Int> = emptySet(), extra: DrawScope.(at: (Int) -> Offset) -> Unit = {}) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w * u, h * u); islandBridgesDrawSea(w, h); drawContext.size = old
    fun at(k: Int) = Offset((isles[k].first % w + .5f) * u, (isles[k].first / w + .5f) * u)
    for ((a, b, n) in bridges) if (n > 0) islandBridgesDrawBridge(at(a), at(b), n, u)
    extra(::at)
    for (k in isles.indices) islandBridgesDrawIsland(ink, at(k), u, isles[k].second, if (k in done) 1 else 0, 1f, 0f, k)
}

private fun DrawScope.islandBridgesIsleBox(cols: Int, rows: Int): Pair<Float, Offset> { val u = minOf(size.width * .62f / cols, size.height * .64f / rows); return u to Offset((size.width - cols * u) / 2, size.height * .06f + (size.height * .64f - rows * u) / 2) }
private fun DrawScope.islandBridgesIsleCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .87f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .065f), Size(size.width * .64f, size.height * .13f), CornerRadius(size.height * .065f)); with(ink) { word(text, c, size.height * .058f, Look.Ink, FontWeight.Black) } }

internal val IslandBridgesCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val u = minOf(size.width * .8f / 4f, size.height * .8f / 4f)
    islandBridgesMiniIsles(PuzzleInk(m), 4, 4, listOf(0 to 3, 3 to 2, 8 to 3, 11 to 2), listOf(Triple(0, 1, 1), Triple(0, 2, 2), Triple(1, 3, 1), Triple(2, 3, 1)), u, Offset((size.width - 4 * u) / 2, (size.height - 4 * u) / 2), done = setOf(0, 1, 2, 3))
}

internal val IslandBridgesGuide = listOf(
    GuidePage("Numbers count bridges", "Each island's number is how many bridges meet it.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = islandBridgesIsleBox(4, 4); val k = (t / .8f).toInt().coerceIn(0, 4)
        val isles = listOf(0 to 3, 3 to 2, 8 to 3, 11 to 2); val all = listOf(Triple(0, 1, 1), Triple(0, 2, 2), Triple(1, 3, 1), Triple(2, 3, 1))
        islandBridgesMiniIsles(ink, 4, 4, isles, all.take(k), u, o, done = if (k >= 4) setOf(0, 1, 2, 3) else if (k >= 2) setOf(0) else emptySet()); islandBridgesIsleCaption(ink, if (k >= 2) "3 = 1 + 2" else "3 needs three")
    },
    GuidePage("Straight, one or two", "Bridges run straight along a row or column, one or two side by side. They never cross.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = islandBridgesIsleBox(4, 4); val two = t > 1.6f
        islandBridgesMiniIsles(ink, 4, 4, listOf(0 to 2, 3 to 2, 12 to 1, 15 to 1), listOf(Triple(0, 1, if (two) 2 else 1)), u, o); islandBridgesIsleCaption(ink, if (two) "two side by side" else "one bridge")
    },
    GuidePage("Join them all", "When you are done, every island can reach every other over the bridges.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = islandBridgesIsleBox(4, 4); val k = (smooth(t, .2f, 2.6f) * 4).toInt()
        val isles = listOf(0 to 3, 3 to 2, 8 to 3, 11 to 2); val all = listOf(Triple(0, 1, 1), Triple(1, 3, 1), Triple(0, 2, 2), Triple(2, 3, 1))
        islandBridgesMiniIsles(ink, 4, 4, isles, all.take(k), u, o, done = if (k >= 4) setOf(0, 1, 2, 3) else emptySet()); islandBridgesIsleCaption(ink, if (k >= 4) "all joined" else "${k} of 4 bridges")
    },
    GuidePage("Drag to build", "Drag from island to island: once for one bridge, again for two, again to take them away.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (u, o) = islandBridgesIsleBox(4, 4); val f = smooth(t % 1.8f, .2f, 1.2f); val n = if (t > 1.8f) 2 else 1
        islandBridgesMiniIsles(ink, 4, 4, listOf(0 to 2, 3 to 2), if (f >= 1f) listOf(Triple(0, 1, n)) else if (t > 1.8f) listOf(Triple(0, 1, 1)) else emptyList(), u, o) { at ->
            val a = at(0); val b = at(1); val p = a + (b - a) * f; if (f < 1f) drawLine(IslandBridgesSea.wood.copy(alpha = .7f), a, p, u * .12f, StrokeCap.Round); drawFinger(p + Offset(u * .1f, u * .2f), u * .8f, 1f, pressed = f < 1f)
        }
        islandBridgesIsleCaption(ink, if (n == 2) "again: two" else "drag: one")
    }
)
