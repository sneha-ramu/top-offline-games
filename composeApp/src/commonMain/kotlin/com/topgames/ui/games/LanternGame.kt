package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Lantern
import com.topgames.core.games.LanternState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Lights Out: paper lanterns hung on a night-blue lacquer lattice. A tap flips a lantern and its four neighbours; put them all out.

@Composable
internal fun LanternGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<LanternState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.n * it.n && it.start.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) Lantern.new(level, Random.nextInt(1, Int.MAX_VALUE), true, lanternSize(prefs)) else if (state.dailyModeActive) Lantern.new(level, currentEpochDay().toInt() * 43 + 71, size = 5) else Lantern.new(level, levelSeed(level, 71))
        }) { LanternTable(game, state, store, prefs, endless, it) }
    }
}
private fun lanternSize(prefs: PuzzlePrefs) = 3 + prefs.number("size", 2)

@Composable
private fun LanternTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: LanternState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<LanternState>(scope) }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }; var cursor by remember(session) { mutableStateOf(-1) }
    val glowOf = remember(session, now.start, now.n) { List(now.n * now.n) { Animatable(now.cells[it].toFloat()) } }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val fly = remember(session) { Animatable(0f) }; val ripple = remember(session) { Animatable(1f) }; var rippleAt by remember(session) { mutableStateOf(-1) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    LaunchedEffect(now.cells, glowOf) { for (i in glowOf.indices) if (glowOf[i].targetValue != now.cells[i].toFloat()) launch { if (rippleAt >= 0 && i != rippleAt) delay(60); glowOf[i].animateTo(now.cells[i].toFloat(), tween(300)) } }
    fun prepareNext() { if (endless) { val z = lanternSize(prefs); ahead.prepare(z) { Lantern.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) } } }
    LaunchedEffect(session) { prepareNext() }

    suspend fun next(done: Int, points: Int) {
        val z = lanternSize(prefs); val f = ahead.take(z) { Lantern.new(1, Random.nextInt(1, Int.MAX_VALUE), true, z) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); fly.snapTo(0f); hint = null; rippleAt = -1; finished = false
        store.playClip("paper_swipe_brush.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val g = LanternGeo(boardSize, n); return g.centre(i) }
    fun finish() {
        if (finished) return
        finished = true; hint = null; cursor = -1
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(350)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .65f); delay(160) } }
            launch { delay(500); store.playClip("hop_bell.wav", 0, .45f) }
            launch { for (i in (0 until n * n).shuffled().take(n * 2)) { sparks.burst(mid(i), LanternSparks.random(), LanternGeo(boardSize, n).u * .7f, 5, .5f); delay(70) } }
            fly.animateTo(1f, tween(2000, easing = LinearEasing))
            val stars = Lantern.stars(now)
            if (endless) { val points = now.points + Lantern.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Lights out, in par!" else listOf("Lights out!", "All dark and calm", "Well done!").random(); delay(900); cheer = null; next(now.done + 1, points) }
            else { delay(100); kept = false; store.recordVaultWin(game, Lantern.score(now), if (stars == 3) "In par!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (Lantern.solved(now)) { delay(600); finish() } }

    fun press(i: Int) {
        if (finished) return
        rippleAt = i; scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(460)) }
        val before = Lantern.lit(now); now = Lantern.tap(now, i); hint = null; val after = Lantern.lit(now)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playClip("bead_note.wav", (12 - after).coerceIn(-6, 12), .45f); if (after < before) store.playClip("paper_pencil_tap.wav", 0, .3f)
        if (Lantern.solved(now)) finish()
    }
    fun change(to: LanternState) { if (finished || to == now) return; rippleAt = -1; now = to; hint = null; store.playClip("paper_swipe_brush.wav", gain = .4f); if (Lantern.solved(now)) finish() }
    fun askHint() { if (finished) return; val h = Lantern.hint(now) ?: return; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; press(h.at.first()) }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null -> { val c = if (cursor < 0) (n / 2) * n + n / 2 else cursor; val x = (c % n + go.first).coerceIn(0, n - 1); val y = (c / n + go.second).coerceIn(0, n - 1); cursor = y * n + x; true }
            (k == Key.Spacebar || k == Key.Enter) && cursor >= 0 -> { press(cursor); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Lantern.redo(now)); true }
            k == Key.Z && cmd -> { change(Lantern.undo(now)); true }
            k == Key.R -> { change(Lantern.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val lit = Lantern.lit(now); val total = n * n
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's lanterns" else "Level ${now.level}  ·  ${Lantern.Grades[now.grade]}") + "  ·  $n by $n",
                    if (finished) "All out!" else if (lit == 1) "1 lantern still lit" else "$lit lanterns still lit", 1f - lit / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        LanternStrip(now.taps, now.par, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Lantern.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Lantern.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(Lantern.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val pressNow by rememberUpdatedState(::press)
            LanternBoard(LanternView(now, glowOf, hint, { glow.value }, { rise.value }, { fly.value }, rippleAt, { ripple.value }, cursor),
                Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Lantern board, $n by $n, $lit of $total lit. Taps ${now.taps}, par ${now.par}." }
                    .pointerInput(session, n) { awaitEachGesture { val down = awaitFirstDown(); down.consume(); LanternGeo(size.width.toFloat(), n).cellAt(down.position)?.let { pressNow(it) } } })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How big?", "Starts a new board", listOf("3 by 3", "4 by 4", "5 by 5", "6 by 6", "7 by 7"), prefs.number("size", 2)) { prefs.set("size", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("A tap flips a lantern and the ones above, below and beside it. Put them all out within the par for three stars.", color = Look.InkSoft)
        }
    }
}

/** Taps against par, with the stars they keep. */
@Composable
private fun LanternStrip(taps: Int, par: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(2, par / 2); val stars = when { taps <= par -> 3; taps <= two -> 2; else -> 1 }
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$taps taps, par $par. $stars stars if you finish now." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            lanternDraw(Offset(r * 1.3f, y), r * 1.05f, 1f)
            with(ink) { word("$taps", Offset(r * 3.9f, y), size.height * .38f, Look.Ink, FontWeight.Black); word("taps · par $par", Offset(r * 3.9f + size.height * 1.7f, y), size.height * .24f, Look.InkSoft, FontWeight.Bold) }
            for (i in 0..2) lanternStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.lanternStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE LATTICE ====================

private class LanternGeo(val w: Float, val n: Int) {
    val u = w / (n + 2 * RIM); val o = Offset(u * RIM, u * RIM)
    fun centre(i: Int) = o + Offset((i % n + .5f) * u, (i / n + .5f) * u)
    fun cellAt(p: Offset): Int? { val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until n && y in 0 until n) y * n + x else null }
    companion object { const val RIM = .34f }
}

private val LanternSparks = listOf(Color(0xFFFFD27A), Color(0xFFFFA65A), Color(0xFFFFF1C9), Color(0xFFFF8A65))

/** The night-blue lacquer panel in a gilt frame, with a thin lattice and studs where the lines meet. */
private fun DrawScope.lanternPanel(n: Int) {
    val g = LanternGeo(size.width, n); val u = g.u; val r = CornerRadius(u * .5f); val night = Look.dark
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(u * .02f * i, u * .06f * i), size, r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF5D68A), Color(0xFFC9973F), Color(0xFF8E6224), Color(0xFFDDB264)), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, r)
    val inner = Size(size.width - 2 * g.o.x + u * .16f, size.height - 2 * g.o.y + u * .16f); val io = g.o - Offset(u * .08f, u * .08f)
    drawRoundRect(Brush.verticalGradient(listOf(if (night) Color(0xFF151538) else Color(0xFF232457), if (night) Color(0xFF0C0C24) else Color(0xFF15163A)), io.y, io.y + inner.height), io, inner, CornerRadius(u * .32f))
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF4A3F8A).copy(alpha = .45f), Color.Transparent), io + Offset(inner.width * .3f, inner.height * .2f), inner.width * .8f), io, inner, CornerRadius(u * .32f))
    val line = Color(0xFFC9973F).copy(alpha = .28f)
    for (k in 1 until n) { drawLine(line, g.o + Offset(k * u, 0f), g.o + Offset(k * u, n * u), u * .03f); drawLine(line, g.o + Offset(0f, k * u), g.o + Offset(n * u, k * u), u * .03f) }
    for (y in 1 until n) for (x in 1 until n) { val c = g.o + Offset(x * u, y * u); drawCircle(Color(0xFF8E6224), u * .05f, c); drawCircle(Color(0xFFF5D68A), u * .03f, c - Offset(u * .01f, u * .01f)) }
    drawInnerShade(io, inner, u * .32f, u * .3f)
}

/**
 * A round paper lantern of radius [r] around [c]. [k] runs from dark (0) to fully lit (1): the paper warms, the ribs glow
 * and the light spills onto the lacquer around it.
 */
private fun DrawScope.lanternDraw(c: Offset, r: Float, k: Float, alpha: Float = 1f, halo: Boolean = true) {
    if (halo && k > .01f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFC46B).copy(alpha = .55f * k * alpha), Color(0xFFFF8A3D).copy(alpha = .18f * k * alpha), Color.Transparent), c, r * 2.3f), r * 2.3f, c)
    val gold = listOf(Color(0xFFF5D68A), Color(0xFFB8862F))
    drawLine(gold[1].copy(alpha = .8f * alpha), c - Offset(0f, r * 1.35f), c - Offset(0f, r * .95f), r * .07f)
    val bw = r * 1.72f; val bh = r * 1.66f; val top = c - Offset(bw / 2, bh / 2)
    drawOval(Color.Black.copy(alpha = .3f * alpha * (1f - k * .6f)), top + Offset(r * .06f, r * .14f), Size(bw, bh))
    val lit = listOf(Color(0xFFFFF7D2), Color(0xFFFFC65A), Color(0xFFF07A2E)); val dark = listOf(Color(0xFF9A3442), Color(0xFF66202D), Color(0xFF34101A))
    val tone = List(3) { lerp(dark[it], lit[it], k) }
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(tone[0], tone[1], tone[2]), c - Offset(r * .15f, r * .2f), r * 1.05f), top, Size(bw, bh), alpha = alpha)
    val rib = lerp(Color(0xFF2A0A12), Color(0xFFD5652B), k).copy(alpha = .55f * alpha)
    for (f in listOf(.25f, .55f, .82f)) drawOval(rib, Offset(c.x - bw * f / 2, top.y), Size(bw * f, bh), style = Stroke(r * .045f))
    for (f in listOf(-.42f, -.15f, .15f, .42f)) { val y = c.y + bh * f; val half = bw / 2 * kotlin.math.sqrt(1f - (2 * f) * (2 * f)).coerceAtLeast(.0f); drawLine(rib.copy(alpha = rib.alpha * .6f), Offset(c.x - half, y), Offset(c.x + half, y), r * .03f) }
    drawOval(Color.White.copy(alpha = (.20f + .25f * k) * alpha), c + Offset(-bw * .32f, -bh * .36f), Size(bw * .28f, bh * .22f))
    for ((y, w) in listOf(-bh / 2 - r * .06f to r * .9f, bh / 2 - r * .1f to r * .7f)) drawRoundRect(Brush.verticalGradient(listOf(gold[0], gold[1]), c.y + y, c.y + y + r * .2f), Offset(c.x - w / 2, c.y + y), Size(w, r * .2f), CornerRadius(r * .06f), alpha = alpha)
    drawLine(Color(0xFFE8455A).copy(alpha = .85f * alpha), c + Offset(0f, bh / 2 + r * .1f), c + Offset(0f, bh / 2 + r * .42f), r * .07f, StrokeCap.Round)
    if (k > .5f) drawCircle(Color.White.copy(alpha = (k - .5f) * .7f * alpha), r * .22f, c + Offset(0f, r * .05f))
}

private class LanternView(val s: LanternState, val glowOf: List<Animatable<Float, *>>, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val fly: () -> Float, val rippleAt: Int, val ripple: () -> Float, val cursor: Int)

@Composable
private fun LanternBoard(v: LanternView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { lanternPanel(s.n) } }) { } }
    Canvas(modifier) {
        val g = LanternGeo(size.width, s.n); val u = g.u; val n = s.n; val rise = v.rise(); val fly = v.fly(); val h = v.hint
        if (h != null) {
            for (i in h.because) drawRoundRect(Color(0xFFFFE08A).copy(alpha = .14f + .14f * v.glow()), g.o + Offset(i % n * u + u * .06f, i / n * u + u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .2f))
            val c = g.centre(h.at.first()); drawCircle(Color(0xFFFFE08A).copy(alpha = .9f * v.glow()), u * .47f, c, style = Stroke(u * .06f))
        }
        val near = if (v.rippleAt >= 0) Lantern.cross(n, v.rippleAt).toSet() else emptySet()
        for (i in 0 until n * n) {
            val enter = smooth(rise, (i % n + i / n) * .03f, .45f + (i % n + i / n) * .03f); if (enter <= 0f) continue
            val bounce = if (i in near) sin(smooth(v.ripple(), if (i == v.rippleAt) 0f else .12f, if (i == v.rippleAt) .7f else .85f) * PI.toFloat()) * .12f else 0f
            var c = g.centre(i); var k = v.glowOf[i].value; var a = enter
            if (fly > 0f) { val f = smooth(fly, .15f + (i % n * .7f + (n - 1 - i / n)) * .03f, .8f + (i % n) * .02f); k = maxOf(k, sin(smooth(fly, 0f, .55f) * PI.toFloat()) * .9f); c += Offset(sin(f * 6f + i) * u * .1f, -f * size.height * .6f); a *= 1f - smooth(f, .4f, 1f) }
            val sway = sin((i * 1.7f)) * 3f
            rotate(sway, c - Offset(0f, u * .45f)) { lanternDraw(c + Offset(0f, (1f - enter) * -u * .4f), u * .34f * (1f + bounce), k, a) }
        }
        if (v.cursor >= 0) { val c = g.centre(v.cursor); drawRoundRect(Color.White.copy(alpha = .8f), c - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .2f), style = Stroke(u * .05f)) }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small lattice of [n] by [n] with lanterns lit as [k] says (0..1 each). */
private fun DrawScope.lanternMini(n: Int, k: (Int) -> Float, w: Float, o: Offset, finger: Int = -1, pressed: Boolean = false) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, w); lanternPanel(n); drawContext.size = old
    val g = LanternGeo(w, n); for (i in 0 until n * n) lanternDraw(g.centre(i), g.u * .34f, k(i))
    if (finger >= 0) drawFinger(g.centre(finger) + Offset(g.u * .1f, g.u * .25f), g.u * 1.0f, 1f, pressed)
}
private fun DrawScope.lanternBox(): Pair<Float, Offset> { val w = minOf(size.width * .62f, size.height * .68f); return w to Offset((size.width - w) / 2, size.height * .04f + (size.height * .70f - w) / 2) }
private fun DrawScope.lanternCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .3f, size.height * .06f), Size(size.width * .6f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val LanternCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .84f; val on = setOf(1, 3, 4, 5, 7, 9, 12, 14)
    lanternMini(4, { if (it in on) 1f else 0f }, w, Offset((size.width - w) / 2, (size.height - w) / 2))
}

internal val LanternGuide = listOf(
    GuidePage("Put every lantern out", "Tap lanterns until none of them is lit.", 3.6f) { t, m ->
        val (w, o) = lanternBox(); val k = smooth(t, .8f, 1.3f); val lit = setOf(1, 3, 4, 5, 7)
        lanternMini(3, { if (it in lit) 1f - k else 0f }, w, o, 4, t in .5f..1.2f); lanternCaption(PuzzleInk(m), if (k > .5f) "all out!" else "tap the middle")
    },
    GuidePage("A tap flips five", "A tap flips that lantern and the ones above, below and beside it.", 4f) { t, m ->
        val (w, o) = lanternBox(); val k = smooth(t, .8f, 1.3f); val cross = setOf(6, 1, 11, 5, 7); val lit = setOf(1, 7, 12)
        lanternMini(5, { i -> val before = if (i in lit) 1f else 0f; if (i in cross) before + (1f - 2 * before) * k else before }, w, o, 6, t in .5f..1.2f); lanternCaption(PuzzleInk(m), "five lanterns flip")
    },
    GuidePage("Order does not matter", "Two taps on one lantern undo each other. Only which ones you tap counts.", 4f) { t, m ->
        val (w, o) = lanternBox(); val a = smooth(t, .5f, .9f); val b = smooth(t, 2f, 2.4f); val cross = setOf(4, 1, 7, 3, 5)
        lanternMini(3, { i -> if (i in cross) (a - b).coerceIn(0f, 1f) else 0f }, w, o, 4, t in .3f..0.9f || t in 1.8f..2.4f); lanternCaption(PuzzleInk(m), if (b > .5f) "back to dark" else "tap twice")
    },
    GuidePage("Beat the par", "Finish in the fewest taps for three stars. A hint shows a tap that helps.", 3.6f) { t, m ->
        val (w, o) = lanternBox(); val on = setOf(0, 2, 4, 6, 8)
        lanternMini(3, { if (it in on) 1f else 0f }, w, o)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) lanternStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
