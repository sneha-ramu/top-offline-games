package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.ClayMove
import com.topgames.core.games.ClayTile
import com.topgames.core.games.ClayWay
import com.topgames.core.games.Tile2048
import com.topgames.core.games.Tile2048State
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Glazes from raw cream to fired gold: light, body, foot. They get richer with every step. */
private val Glazes = listOf(
    Triple(0xFFFFFDF6, 0xFFF3E6D0, 0xFFC9AE87), Triple(0xFFFFF6DC, 0xFFF6DCA2, 0xFFCBA25A), Triple(0xFFFFE2B8, 0xFFFFB25E, 0xFFC77524), Triple(0xFFFFC99A, 0xFFFB8B3C, 0xFFB85412), Triple(0xFFFFB59E, 0xFFF4663F, 0xFFAB3414),
    Triple(0xFFFF9C90, 0xFFE33E36, 0xFF941A1C), Triple(0xFFFFC0D0, 0xFFE94C81, 0xFF98214C), Triple(0xFFE9A8F2, 0xFFB246CB, 0xFF6C1F86), Triple(0xFFB9B2FF, 0xFF6A55E0, 0xFF372A96), Triple(0xFF9AD8FF, 0xFF2687DE, 0xFF134F92),
    Triple(0xFFFFF7C2, 0xFFFFC928, 0xFFB57508), Triple(0xFFA6F2DC, 0xFF16A88C, 0xFF086151), Triple(0xFFFFC7A8, 0xFFC4452A, 0xFF6E1C10), Triple(0xFF8D8FB8, 0xFF34356B, 0xFF17183C), Triple(0xFFF4F7FF, 0xFFB9C6E6, 0xFF6C7BA6), Triple(0xFFFFDDF1, 0xFFF08CC6, 0xFFA23C7E), Triple(0xFFFFF7C2, 0xFFFFC928, 0xFFB57508)
).map { (a, b, c) -> Triple(Color(a), Color(b), Color(c)) }
internal fun clayGlaze(power: Int) = Glazes[(power - 1).coerceIn(0, Glazes.lastIndex)]

/** A fired tile with a thick foot. From 128 on it has a golden rim, from 2048 a golden star too. */
internal fun DrawScope.drawClayTile(c: Offset, s: Float, power: Int, ink: TextMeasurer, words: Boolean = true) {
    val (light, body, deep) = clayGlaze(power); val foot = s * .075f; val a = Size(s, s - foot); val at = c - Offset(s / 2, s / 2); val r = CornerRadius(s * .19f)
    drawRoundRect(lerp(deep, Color.Black, .22f), at + Offset(0f, foot), a, r); drawRoundRect(Brush.verticalGradient(listOf(body, deep), at.y + s * .7f, at.y + s), at + Offset(0f, foot * .75f), a, r)
    val face = Path().apply { addRoundRect(RoundRect(Rect(at, a), r)) }; drawPath(face, Brush.linearGradient(listOf(lerp(light, body, .30f), body, lerp(body, deep, .30f)), at, at + Offset(a.width, a.height)))
    clipPath(face) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(light.copy(alpha = .85f), Color.Transparent), at + Offset(s * .24f, s * .10f), s * .72f), s * .72f, at + Offset(s * .24f, s * .10f))
        // Specks in the clay, and a long soft reflection.
        val rng = Random(power * 7 + 3); repeat(9) { drawCircle(deep.copy(alpha = .16f), s * (.006f + .010f * rng.nextFloat()), at + Offset(rng.nextFloat() * s, rng.nextFloat() * a.height)) }
        val gleam = Path().apply { moveTo(at.x, at.y + s * .40f); cubicTo(at.x + s * .3f, at.y + s * .30f, at.x + s * .62f, at.y + s * .26f, at.x + s, at.y + s * .10f); lineTo(at.x + s, at.y); lineTo(at.x, at.y); close() }; drawPath(gleam, Brush.verticalGradient(listOf(Color.White.copy(alpha = .42f), Color.White.copy(alpha = .06f)), at.y, at.y + s * .42f))
    }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .10f), deep.copy(alpha = .45f)), at.y, at.y + a.height), at + Offset(s * .018f, s * .018f), Size(a.width - s * .036f, a.height - s * .036f), CornerRadius(s * .175f), style = Stroke(s * .026f))
    if (power >= 7) { val gold = if (power == 11 || power >= 17) listOf(Color(0xFFFFFFFF), Color(0xFFFFF0B0), Color(0xFFB87A10)) else listOf(Color(0xFFFFF3B4), Color(0xFFF0B93A), Color(0xFFB87A10)); drawRoundRect(Brush.linearGradient(gold, at, at + Offset(a.width, a.height)), at + Offset(s * .065f, s * .065f), Size(a.width - s * .13f, a.height - s * .13f), CornerRadius(s * .135f), style = Stroke(s * .022f)) }
    val m = at + Offset(a.width / 2, a.height / 2)
    if (power >= 11) for ((x, y) in listOf(-.31f to -.27f, .31f to -.27f, -.31f to .27f, .31f to .27f)) sheet(m + Offset(x * s, y * s), s * .15f) { flat("M50 2L60 40L98 50L60 60L50 98L40 60L2 50L40 40Z", if (power == 11) Color(0xFFFFFFFF) else Color(0xFFFFE08A)) }
    if (!words) return
    val text = "${1 shl power}"; val px = s * when (text.length) { 1 -> .52f; 2 -> .48f; 3 -> .385f; 4 -> .30f; 5 -> .245f; else -> .205f }
    val dark = power <= 3 || power == 11 || power == 15 || power >= 17; val word = if (dark) Color(0xFF6B3D1E) else Color(0xFFFFFDF4)
    matchText(ink, text, m + Offset(0f, s * .016f), px, if (dark) Color.White else deep, if (dark) .70f else .80f); matchText(ink, text, m, px, word)
}

private class ClayLayout(size: Size, val n: Int) {
    val all = minOf(size.width, size.height); val at = Offset((size.width - all) / 2, (size.height - all) / 2); val rim = all * .042f; val gap = all * .020f * 4 / n.coerceAtLeast(4); val s = (all - rim * 2 - gap * (n - 1)) / n
    fun cell(i: Int) = at + Offset(rim + (i % n) * (s + gap) + s / 2, rim + (i / n) * (s + gap) + s / 2)
    fun hit(p: Offset): Int? { val q = (p - at - Offset(rim, rim)) / (s + gap); val x = q.x.toInt(); val y = q.y.toInt(); return if (q.x < 0 || q.y < 0 || x >= n || y >= n) null else y * n + x }
}
private fun DrawScope.drawClayTray(l: ClayLayout) {
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66080418), Color.Transparent), l.at + Offset(l.all / 2, l.all), l.all * .56f), l.at + Offset(-l.all * .04f, l.all * .95f), Size(l.all * 1.08f, l.all * .10f))
    drawWood(l.at, Size(l.all, l.all - l.all * .012f), l.all * .062f, MatchWood.Walnut, 5, foot = l.all * .022f); for (i in 0 until l.n * l.n) drawHollow(l.cell(i) - Offset(l.s / 2, l.s / 2), Size(l.s, l.s), l.s * .19f, MatchWood.Walnut, .40f)
}

/** One swipe on its way: old tiles glide, then the new ones appear. */
private class ClayShow(val before: List<ClayTile>, val move: ClayMove) { companion object { const val GLIDE = 118f; const val POP = 190f } }

@Composable
internal fun Tile2048Game(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { Tile2048Board(game, state, store, endless) }
}

@Composable
private fun Tile2048Board(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<Tile2048State>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.tiles.isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: Tile2048.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer(); val keys = remember { FocusRequester() }
    var show by remember(session) { mutableStateOf<ClayShow?>(null) }; var clock by remember(session) { mutableFloatStateOf(999f) }; var lean by remember(session) { mutableStateOf(Offset.Zero) }; var playing by remember(session) { mutableStateOf<Job?>(null) }
    var enter by remember(session) { mutableFloatStateOf(if (saved == null) 0f else 1f) }; var breaking by remember(session) { mutableStateOf(false) }; var area by remember(session) { mutableStateOf(IntSize.Zero) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun layout() = ClayLayout(Size(area.width.toFloat(), area.height.toFloat()), now.side)
    LaunchedEffect(session) { runCatching { keys.requestFocus() }; if (enter < 1f) { var last = withFrameNanos { it }; while (enter < 1f) withFrameNanos { t -> enter = (enter + (t - last) / 1e9f / .42f).coerceAtMost(1f); last = t }; store.playClip("tile_set.wav") } }

    fun checkEnd() {
        if (finished) return
        if (Tile2048.won(now)) { finished = true; val l = layout(); for (t in now.tiles.filter { it.power >= now.goal }) { sparks.burst(l.cell(t.cell), clayGlaze(t.power).second, l.s, 26, 1.5f); sparks.burst(l.cell(t.cell), Color(0xFFFFE9A0), l.s, 16, 1.2f) }
            store.playClip("tile_trio.wav", 5); haptic.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { delay(900); store.recordVaultWin(game, now.score.coerceAtLeast(100), "You made ${1 shl now.goal}!", Tile2048.stars(now)) } }
        else if (Tile2048.lost(now)) { finished = true; scope.launch { delay(900); if (endless) store.updateVaultBestScore(game, now.score); store.recordVaultLoss(game, "The board is full", if (endless) "You scored ${grouped(now.score)}" else "Keep your biggest tile in a corner and build next to it") } }
        else if (Tile2048.stuck(now)) store.showToast("No move left. ${if (now.undos > 0 && now.past.isNotEmpty()) "Undo a step" else if (now.breaks > 0) "Take a tile away" else "Use Sort"} to go on.")
    }
    LaunchedEffect(session) { delay(900); checkEnd() }

    fun swipe(way: ClayWay) {
        if (finished || enter < 1f) return; breaking = false
        val m = Tile2048.move(now, way); if (m == null) { scope.launch { val w = Offset(way.dx.toFloat(), way.dy.toFloat()); for (k in listOf(.05f, .03f, -.015f, 0f)) { lean = w * k; delay(32) } }; return }
        val before = now; now = m.state; lean = Offset.Zero; if (endless) store.updateVaultBestScore(game, now.score)
        store.playClip("clay_slide.wav", Random.nextInt(0, 3), .6f); if (m.merged.isEmpty()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        playing?.cancel(); show = ClayShow(before.tiles, m); clock = 0f
        playing = scope.launch {
            var last = withFrameNanos { it }; var met = false
            while (clock < ClayShow.GLIDE + ClayShow.POP) withFrameNanos { t ->
                clock += ((t - last) / 1e6f).coerceIn(0f, 34f); last = t
                if (!met && clock >= ClayShow.GLIDE) { met = true
                    if (m.merged.isNotEmpty()) { val best = m.merged.maxOf { it.power }; store.playClip("clay_merge.wav", (best - 2).coerceIn(0, 12)); haptic.performHapticFeedback(if (best >= 6) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                        val l = layout(); for (x in m.merged) { sparks.burst(l.cell(x.cell), clayGlaze(x.power).second, l.s * .8f, (3 + x.power).coerceAtMost(14), .8f + x.power * .04f); if (x.power >= 5) sparks.say("+${grouped(x.value)}", l.cell(x.cell) - Offset(0f, l.s * .45f), big = x.power >= 8) }
                        if (now.top > before.top && now.top >= 7 && (endless || now.top < now.goal)) shout("${1 shl now.top}!") } }
            }
            show = null; checkEnd()
        }
    }
    val go by rememberUpdatedState(::swipe)
    fun tap(p: Offset) {
        if (!breaking || finished) return; val l = layout(); val i = l.hit(p) ?: return; val t = now.tiles.firstOrNull { it.cell == i }; val n = Tile2048.smash(now, i)
        if (t == null || n == null) return; now = n; breaking = false; show = null; sparks.burst(l.cell(i), clayGlaze(t.power).second, l.s, 20, 1.2f); sparks.burst(l.cell(i), clayGlaze(t.power).third, l.s, 10, .9f); store.playClip("castle_stone.wav", 2); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val tapNow by rememberUpdatedState(::tap)

    Box(Modifier.fillMaxSize().focusRequester(keys)
        .onPreviewKeyEvent { e ->
            val way = when (e.key) { Key.DirectionLeft, Key.A -> ClayWay.LEFT; Key.DirectionRight, Key.D -> ClayWay.RIGHT; Key.DirectionUp, Key.W -> ClayWay.UP; Key.DirectionDown, Key.S -> ClayWay.DOWN; else -> null }
            if (way != null && e.type == KeyEventType.KeyDown) go(way); way != null
        }.focusable()
        .pointerInput(session) {
            // Anywhere on the screen will do; the swipe counts as soon as its direction is clear.
            val far = 22.dp.toPx()
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false); runCatching { keys.requestFocus() }; var done = false
                while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (done) {
                        ch.consume()
                        if (!ch.pressed) break
                        continue
                    }
                    if (ch.isConsumed) break
                    val v = ch.position - d.position; val side = abs(v.x) > abs(v.y); if (maxOf(abs(v.x), abs(v.y)) > far * .3f) { ch.consume(); if (show == null) lean = (if (side) Offset(v.x, 0f) else Offset(0f, v.y)) / far * .022f }
                    if (maxOf(abs(v.x), abs(v.y)) >= far) { done = true; lean = Offset.Zero; go(if (side) (if (v.x > 0) ClayWay.RIGHT else ClayWay.LEFT) else if (v.y > 0) ClayWay.DOWN else ClayWay.UP) }
                    if (!ch.pressed) break
                }
                if (!done) lean = Offset.Zero
            }
        }
    ) {
        MatchTable(
            slim = 1f, stout = 1f, wide = 1f,
            top = { m, _ ->
                if (endless) GoalCard(m, "Endless  ·  Biggest ${grouped(1 shl now.top)}", grouped(now.score), badge = grouped(maxOf(store.statsFor(game).bestScore, now.score)), badgeLabel = "best")
                else { val have = now.tiles.count { it.power >= now.goal }; val part = if (now.count > 1) (have + (now.tiles.filter { it.power < now.goal }.maxOfOrNull { it.power } ?: 0) / now.goal.toFloat()) / now.count else (now.tiles.maxOf { it.power } - 1f) / (now.goal - 1f); GoalCard(m, "Level $level  ·  ${if (now.moves == 0 && now.count == 1) "Swipe to" else "Make"} ${if (now.count > 1) "${now.count} × " else ""}${1 shl now.goal}", grouped(now.score), part.coerceIn(0f, 1f), grouped(now.tiles.maxOf { it.value }), "biggest") }
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = now.past.isNotEmpty() && !finished) { Tile2048.undo(now)?.let { b -> playing?.cancel(); show = null; now = b; store.playClip("clay_slide.wav", -3) } } },
                    { ToolTile(it, Icons.Rounded.Gavel, "Remove", now.breaks, active = breaking, ready = !finished && now.tiles.size > 2) { breaking = !breaking; store.playTap(); if (breaking) store.showToast("Tap a tile to take it away") } },
                    { ToolTile(it, Icons.Rounded.Shuffle, "Sort", now.mixes, ready = !finished) { Tile2048.mix(now)?.let { b -> val before = now.tiles; playing?.cancel(); now = b; show = ClayShow(before, ClayMove(b, b.tiles.associate { t -> t.id to t.cell }, emptyList(), null, 0)); store.playClip("tile_lift.wav"); clock = 0f
                        playing = scope.launch { var last = withFrameNanos { it }; while (clock < ClayShow.GLIDE) withFrameNanos { t -> clock += ((t - last) / 1e6f).coerceIn(0f, 34f) * .36f; last = t }; show = null; store.playClip("tile_set.wav") } } } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { _ ->
            Canvas(Modifier.fillMaxSize()) { drawClayTray(ClayLayout(size, now.side)) }
            Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }
                .semantics { contentDescription = "Board ${now.side} by ${now.side}: " + (0 until now.side).joinToString("; ") { r -> (0 until now.side).joinToString(" ") { c -> now.tiles.firstOrNull { it.cell == r * now.side + c }?.value?.toString() ?: "empty" } } }
                .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); if (breaking) { d.consume(); tapNow(d.position) } } }
            ) {
                val l = ClayLayout(size, now.side); val px = l.s.roundToInt().coerceAtLeast(8); val box = (px * 1.10f).roundToInt(); val sh = show; val t = clock; val off = lean * l.all
                fun tile(power: Int, c: Offset, k: Float = 1f, seen: Float = 1f) = putSprite(sprites.get("clay$power", box) { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x77160A04), Color.Transparent), Offset(box / 2f, box * .90f), box * .5f), Offset(box * .03f, box * .80f), Size(box * .94f, box * .20f)); drawClayTile(Offset(box / 2f, box / 2f), px * .985f, power, ink) }, c, box * k * l.s / px, box * k * l.s / px, seen)
                if (sh == null) now.tiles.forEachIndexed { i, x -> val e = if (enter >= 1f) 1f else (enter * (1f + now.tiles.size * .10f) - i * .10f).coerceIn(0f, 1f); tile(x.power, l.cell(x.cell) + off, if (enter >= 1f) 1f else e + .18f * sin(e * 3.1416f), if (e > 0f) 1f else 0f) }
                else if (t < ClayShow.GLIDE) { val q = (t / ClayShow.GLIDE); val k = 1f - (1f - q) * (1f - q) * (1f - q * .4f); for (x in sh.before.sortedBy { it.power }) tile(x.power, matchMix(l.cell(x.cell), l.cell(sh.move.to[x.id] ?: x.cell), k.coerceIn(0f, 1f))) }
                else { val q = (t - ClayShow.GLIDE) / ClayShow.POP; val grown = sh.move.merged.map { it.id }.toSet()
                    for (x in now.tiles.sortedBy { it.id in grown }) when { x.id in grown -> tile(x.power, l.cell(x.cell), 1f + .17f * sin(q.coerceIn(0f, 1f) * 3.1416f) * (1f - q * .3f)); x.id == sh.move.born?.id -> { val e = matchEase(q, 0f, .8f); tile(x.power, l.cell(x.cell), e + .16f * sin(e * 3.1416f), if (e > .02f) 1f else 0f) }; else -> tile(x.power, l.cell(x.cell)) } }
                if (breaking) for (x in now.tiles) drawRoundRect(Color(0xFFFFE08A), l.cell(x.cell) - Offset(l.s / 2, l.s / 2), Size(l.s, l.s), CornerRadius(l.s * .19f), style = Stroke(l.s * .05f))
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideTray(): ClayLayout = (minOf(size.width, size.height) * .90f).let { ClayLayout(Size(it, it), 3) }
private fun DrawScope.onTray(paint: DrawScope.(ClayLayout) -> Unit) { val l = guideTray(); translate((size.width - l.all) / 2, (size.height - l.all) / 2) { drawClayTray(l); paint(l) } }
private fun DrawScope.drawArrow(c: Offset, s: Float, turn: Float, alpha: Float) = sheet(c, s, turn) { line("M14 50L80 50M54 24L82 50L54 76", Color(0xFF5E3820).copy(alpha = alpha), 24f); line("M14 50L80 50M54 24L82 50L54 76", Color.White.copy(alpha = alpha), 13f) }

internal val Tile2048Guide = listOf(
    GuidePage("Swipe to slide all tiles", "Every tile runs to that side. Arrow keys work too.", 2.6f) { t, ink -> onTray { l ->
        val a = matchEase(t, .6f, .82f); for ((p, from, to) in listOf(Triple(1, 0, 2), Triple(3, 4, 5), Triple(2, 6, 8))) drawClayTile(matchMix(l.cell(from), l.cell(to), a), l.s * .97f, p, ink); val b = matchEase(t, .9f, 1.15f); if (b > 0f) drawClayTile(l.cell(3), l.s * .97f * (b + .14f * matchBump(b)), 1, ink)
        drawFinger(l.cell(3) + Offset(matchEase(t, .3f, .8f) * l.s * 1.6f, l.s * .25f), l.s * .95f, 1f - matchEase(t, 1.1f, 1.5f), pressed = t in .25f..0.85f) } },
    GuidePage("Equal tiles join", "Two and two make four, four and four make eight, and so on.", 2.4f) { t, ink -> onTray { l ->
        val a = matchEase(t, .6f, .82f); val hit = a >= 1f; val k = if (hit) 1f + .2f * matchBump((t - .82f) / .3f) else 1f
        if (!hit) { drawClayTile(matchMix(l.cell(3), l.cell(4), a), l.s * .97f, 5, ink); drawClayTile(matchMix(l.cell(5), l.cell(5), a), l.s * .97f, 5, ink); if (a > 0f) drawClayTile(matchMix(l.cell(3), l.cell(5), a), l.s * .97f, 5, ink) } else drawClayTile(l.cell(5), l.s * .97f * k, 6, ink)
        drawClayTile(l.cell(8), l.s * .97f, 2, ink); drawClayTile(l.cell(2), l.s * .97f, 1, ink); if (!hit) drawArrow(l.cell(7) - Offset(0f, 0f), l.s * .6f, 0f, .9f) } },
    GuidePage("Reach the number", "Each level asks for a tile. Keep your biggest one in a corner and build next to it.", 3f) { t, ink -> onTray { l ->
        val ps = listOf(9, 8, 7, 4, 5, 6, 3, 2, 1); for (i in 0..8) { val e = matchEase(t, (8 - listOf(0, 1, 2, 5, 4, 3, 6, 7, 8).indexOf(i)) * .1f, (8 - listOf(0, 1, 2, 5, 4, 3, 6, 7, 8).indexOf(i)) * .1f + .3f); if (e > 0f) drawClayTile(l.cell(i), l.s * .97f * (e + .12f * matchBump(e)), ps[i], ink) }
        val g = matchBump((t - 1.3f) / 1.2f); if (g > 0f) drawRoundRect(Color(0xFFFFE08A).copy(alpha = g), l.cell(0) - Offset(l.s / 2, l.s / 2), Size(l.s, l.s), CornerRadius(l.s * .19f), style = Stroke(l.s * .06f)) } },
    GuidePage("No room left? No worry", "Undo a step, take one tile away, or sort the whole board.", 3f) { t, ink -> onTray { l ->
        val ps = listOf(3, 1, 4, 2, 5, 1, 6, 3, 2); val b = matchEase(t, .9f, 1.1f); val m = matchEase(t, 1.6f, 2.1f); val order = ps.indices.filter { it != 5 }.sortedByDescending { ps[it] }; val snake = listOf(0, 1, 2, 5, 4, 3, 6, 7, 8)
        for (i in 0..8) if (i != 5) drawClayTile(matchMix(l.cell(i), l.cell(snake[order.indexOf(i)]), m), l.s * .97f, ps[i], ink) else if (b < 1f) drawClayTile(l.cell(5), l.s * .97f * (1f - b), 1, ink)
        drawFinger(l.cell(5) + Offset(l.s * .1f, l.s * .2f), l.s * .95f, 1f - matchEase(t, 1.2f, 1.5f), pressed = t in .6f..1f) } }
)

internal val Tile2048Cover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val u = minOf(size.width, size.height) * .40f; val c = Offset(size.width / 2, size.height / 2)
    for ((i, p) in listOf(5, 8, 9, 11).withIndex()) drawClayTile(c + Offset((i % 2 - .5f) * u * 1.08f, (i / 2 - .5f) * u * 1.08f), u, p, ink)
}
