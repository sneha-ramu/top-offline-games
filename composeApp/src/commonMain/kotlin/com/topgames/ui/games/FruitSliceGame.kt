package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val SliceNames = listOf("melons", "oranges", "apples", "lemons", "kiwis", "plums", "peaches", "strawberries")
private val SliceJuice = listOf(Color(0xFFFF4D6A), Color(0xFFFF9F1A), Color(0xFFF2D35A), Color(0xFFFFE94D), Color(0xFF9CCC45), Color(0xFFB04AD8), Color(0xFFFFA040), Color(0xFFE8304A), Color(0xFF555566))

private class SliceStain(val x: Float, val y: Float, val r: Float, val color: Color, val seed: Int) { var age = 0f }
private class SliceView {
    val dust = Motes(260); val trail = ArrayList<FloatArray>(); val stains = ArrayList<SliceStain>(); val path = Path(); var time = 0f; var flash = 0f; var shake = 0f; var swish = 0f; var cuts = 0
    fun step(dt: Float) { time += dt; flash = max(0f, flash - dt * 2f); shake = max(0f, shake - dt * 3f); swish += dt; dust.step(dt); trail.forEach { it[2] += dt }; trail.removeAll { it[2] > .17f }; stains.forEach { it.age += dt }; stains.removeAll { it.age > 3.6f } }
}

@Composable
internal fun FruitSliceGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FruitSliceBoard(game, state, store, endless) }
}

@Composable
private fun FruitSliceBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<SliceState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && Slice.progress(it) < Slice.need(it)) }
    var run by remember(session) { mutableStateOf(SliceRun(saved ?: Slice.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { SliceView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var progress by remember(session) { mutableIntStateOf(run.progress) }; var points by remember(session) { mutableIntStateOf(run.points) }; var sliced by remember(session) { mutableIntStateOf(run.sliced) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var bestSeen by remember(session) { mutableIntStateOf(best) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress; sliced; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1000); if (cheer == s) cheer = null } }
    fun load(s: SliceState) { run = SliceRun(s); progress = run.progress; points = s.points; sliced = s.sliced; finished = false; view.dust.clear(); view.stains.clear(); clock.pause() }
    val goal = Slice.goal(level)

    fun react() {
        for (e in run.events) when (e.event) {
            SliceEvent.TOSS -> store.playClip("fruit_toss.wav", if (e.fruit == SliceFruit.BOMB) -5 else 0, .3f)
            SliceEvent.CUT -> { val f = e.fruit!!.ordinal; view.cuts++; sliced = run.sliced; progress = run.progress; points = run.points
                store.playClip("fruit_slice.wav", listOf(0, 2, 4, 5, 7, 9)[min(5, e.count - 1)], .75f); if (e.fruit == SliceFruit.MELON) store.playClip("fruit_splat.wav", 0, .45f)
                val c = SliceJuice[f]; val r = view.dust.rng; repeat(14) { val a = r.nextFloat() * 6.283f; val v = 2f + r.nextFloat() * 5f; view.dust.add(e.x, e.y, cos(a) * v, sin(a) * v - 2f, .07f + .1f * r.nextFloat(), .6f + .4f * r.nextFloat(), if (it % 4 == 0) lerp(c, Color.White, .35f) else c, Slice.G, 0f) }
                view.stains += SliceStain(e.x, e.y, e.fruit.r * (1.3f + .5f * r.nextFloat()), c, r.nextInt(1000)); if (view.stains.size > 14) view.stains.removeAt(0); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (endless && run.points > bestSeen && bestSeen > 0) { bestSeen = run.points; store.updateVaultBestScore(game, run.points) } }
            SliceEvent.COMBO -> { points = run.points; progress = run.progress; store.playClip("arcade_gem.wav", min(7, e.count - 3) * 2, .7f); shout("Combo of ${e.count}!"); view.flash = .35f }
            SliceEvent.BOMB -> { view.flash = 1f; view.shake = 1f; store.playClip("fruit_bomb.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Oops, a bomb"); val r = view.dust.rng; repeat(30) { val a = r.nextFloat() * 6.283f; val v = 3f + r.nextFloat() * 6f; view.dust.add(e.x, e.y, cos(a) * v, sin(a) * v, .08f + .1f * r.nextFloat(), .5f + .4f * r.nextFloat(), if (it % 3 == 0) Color(0xFFFFE27A) else if (it % 3 == 1) Color(0xFFFF7A3C) else Color(0xFF6A6A80), 2f, 0f, kind = 1) } }
            SliceEvent.MISS -> {}
            SliceEvent.SWISH -> {}
            SliceEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Juicy!"); val s = run.toState(); scope.launch { delay(1200); store.recordVaultWin(game, s.points, "Level $level sliced!", Slice.stars(s)) } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }) { run.step(1f / Slice.HZ) }

    val kindName = SliceNames[goal.third.ordinal]
    ArcadeTable(
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Zen, no bombs" else "Zen, no bombs  ·  Best ${grouped(max(best, points))}", grouped(points), if (best > 0) points / best.toFloat() else null, "$sliced", "cut")
            else { val v = when (goal.first) { SliceGoal.FRUIT -> "$progress of ${goal.second} fruit"; SliceGoal.KIND -> "$progress of ${goal.second} $kindName"; SliceGoal.COMBO -> "$progress of ${goal.second} combos" }
                GoalCard(m, if (wide) "Level $level" else "Level $level  ·  ${if (goal.first == SliceGoal.COMBO) "three or more in one swipe" else "slice the fruit"}", v, progress / goal.second.toFloat(), grouped(points), "points") } },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) Slice.new(1, true, Random.nextInt(1, 1_000_000)) else Slice.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Fruit flies up from below. Swipe across it to slice it, and leave the bombs alone" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); d.consume(); val u = min(size.width, size.height) / 10f
                if (!finished) clock.go(); run.beginStroke(); var last = d.position; view.trail += floatArrayOf(last.x / u, last.y / u, 0f)
                while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed && c.position == last) break
                    val p = c.position; run.swipe(last.x / u, last.y / u, p.x / u, p.y / u); val moved = (p - last).getDistance() / u; if (moved > .02f) { view.trail += floatArrayOf(p.x / u, p.y / u, 0f); if (view.trail.size > 40) view.trail.removeAt(0) }
                    if (moved > .9f && view.swish > .28f) { view.swish = 0f; store.playClip("fruit_swish.wav", 0, .35f) }; last = p; react(); c.consume()
                    if (!c.pressed) break
                }
                run.endStroke() } }
        ) {
            Canvas(Modifier.fillMaxSize()) { val u = min(size.width, size.height) / 10f; run.w = size.width / u; run.h = size.height / u; clock.frame; drawSliceField(run, view, clock, dark, u) }
            StartCard(clock, "Swipe to slice", if (endless) "Calm and endless, with no bombs" else "Leave the bombs alone", show = !finished, at = BiasAlignment(0f, .2f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawSliceField(r: SliceRun, v: SliceView, clock: GameClock, dark: Boolean, u: Float) {
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val sh = if (v.shake > 0f) Offset(sin(t * 60f) * v.shake * u * .12f, cos(t * 53f) * v.shake * u * .1f) else Offset.Zero
    drawSliceBoard(dark, u, t)
    for (s in v.stains) drawSliceStain(Offset(s.x * u, s.y * u), s.r * u, s.color, (1f - s.age / 3.6f).coerceIn(0f, 1f) * .55f, s.seed, v.path)
    translate(sh.x, sh.y) {
        for (q in r.halves) { val c = Offset((q.px + (q.x - q.px) * k) * u, (q.py + (q.y - q.py) * k) * u); drawSliceHalf(q.fruit, c, q.fruit.r * u, q.cutAngle * 57.3f + q.pa + (q.angle - q.pa) * k, q.side, v.path) }
        for (p in r.pieces) { val c = Offset((p.px + (p.x - p.px) * k) * u, (p.py + (p.y - p.py) * k) * u); val a = p.pa + (p.angle - p.pa) * k
            drawOval(Color.Black, Offset(c.x - p.fruit.r * u * .8f, c.y + p.fruit.r * u * .85f), Size(p.fruit.r * u * 1.6f, p.fruit.r * u * .35f), alpha = .12f)
            if (p.fruit == SliceFruit.BOMB) drawSliceBomb(c, p.fruit.r * u, a, t, v.path) else drawSliceFruit(p.fruit, c, p.fruit.r * u, a, v.path) }
        v.dust.each { m -> val c = Offset(m.x * u, m.y * u); if (m.kind == 1) rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u * .6f), Size(m.r * 2 * u, m.r * 1.2f * u), alpha = 1f - m.k) } else { drawCircle(m.color, m.r * u * (1f - .4f * m.k), c, alpha = (1f - m.k * m.k)); drawCircle(Color.White, m.r * u * .3f, c - Offset(m.r * u * .3f, m.r * u * .3f), alpha = .5f * (1f - m.k)) } }
    }
    drawSliceTrail(v.trail, u)
    if (v.flash > 0f) drawRect(Color.White, alpha = v.flash * .45f)
}

/** The blade's trail: a bright tapering ribbon that fades within a moment. */
private fun DrawScope.drawSliceTrail(trail: List<FloatArray>, u: Float) {
    if (trail.size < 2) return
    for (i in 1 until trail.size) { val a = trail[i - 1]; val b = trail[i]; val k = 1f - b[2] / .17f; if (k <= 0f) continue; val along = i / trail.size.toFloat()
        val p0 = Offset(a[0] * u, a[1] * u); val p1 = Offset(b[0] * u, b[1] * u)
        drawLine(Color(0xFF8CE6FF), p0, p1, u * .32f * k * along, StrokeCap.Round, alpha = .35f * k)
        drawLine(Color.White, p0, p1, u * .14f * k * along, StrokeCap.Round, alpha = .95f * k) }
}

/** A board of warm wooden planks, lit from the upper left; walnut under a lamp at night. */
private fun DrawScope.drawSliceBoard(dark: Boolean, u: Float, t: Float) {
    val w = size.width; val h = size.height; val n = max(5, (w / (u * 2.1f)).toInt()); val pw = w / n
    val base = if (dark) listOf(Color(0xFF6A452C), Color(0xFF5A3A24), Color(0xFF734B30), Color(0xFF613F27)) else listOf(Color(0xFFE6BE88), Color(0xFFDDB27A), Color(0xFFEAC793), Color(0xFFD9AC72))
    for (i in 0 until n) { val c = base[i % base.size]; val x = i * pw
        drawRect(Brush.horizontalGradient(listOf(lerp(c, Color.White, .08f), c, lerp(c, Color.Black, .12f)), x, x + pw), Offset(x, 0f), Size(pw, h))
        for (j in 0..3) { val gx = x + pw * (.15f + .22f * j + .05f * scatter(i, j)); val p = Path(); p.moveTo(gx, 0f); var y = 0f; while (y < h) { val ny = y + u * 2f; p.quadraticTo(gx + (scatter(i * 9 + j, (y / u).toInt()) - .5f) * u * .5f, y + u, gx + (scatter(i * 7 + j, (ny / u).toInt()) - .5f) * u * .2f, ny); y = ny }
            drawPath(p, lerp(c, Color.Black, .25f), style = Stroke(u * .035f), alpha = .35f) }
        if (scatter(i, 5) > .45f) { val ky = h * scatter(i, 6); val kc = Offset(x + pw * (.3f + .4f * scatter(i, 7)), ky); drawOval(lerp(c, Color.Black, .35f), kc - Offset(u * .3f, u * .45f), Size(u * .6f, u * .9f), alpha = .5f); drawOval(lerp(c, Color.Black, .2f), kc - Offset(u * .5f, u * .7f), Size(u * 1f, u * 1.4f), style = Stroke(u * .04f), alpha = .4f) }
        drawLine(lerp(c, Color.Black, .45f), Offset(x, 0f), Offset(x, h), u * .07f, alpha = .6f); drawLine(Color.White, Offset(x + u * .06f, 0f), Offset(x + u * .06f, h), u * .03f, alpha = if (dark) .06f else .22f) }
    if (dark) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD08A).copy(alpha = .28f), Color.Transparent), Offset(w * .4f, -h * .05f), max(w, h) * .8f), max(w, h) * .8f, Offset(w * .4f, -h * .05f))
    else drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .25f), Color.Transparent), Offset(w * .2f, h * .1f), max(w, h) * .7f), max(w, h) * .7f, Offset(w * .2f, h * .1f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .45f else .18f)), Offset(w / 2, h / 2), max(w, h) * .75f))
}

private fun DrawScope.drawSliceStain(c: Offset, r: Float, color: Color, alpha: Float, seed: Int, p: Path) {
    for (j in 0 until 7) { val a = scatter(seed, j) * 6.283f; val d = r * (.3f + .7f * scatter(seed, j + 10)); drawCircle(color, r * (.12f + .18f * scatter(seed, j + 20)), c + Offset(cos(a) * d, sin(a) * d), alpha = alpha) }
    drawCircle(color, r * .55f, c, alpha = alpha * .9f)
}

/** Whole fruit, each with its own skin, stem and shine. */
internal fun DrawScope.drawSliceFruit(f: SliceFruit, c: Offset, r: Float, angle: Float, p: Path) = rotate(angle, c) {
    fun shine() { drawOval(Color.White, Offset(c.x - r * .55f, c.y - r * .62f), Size(r * .42f, r * .26f), alpha = .55f) }
    when (f) {
        SliceFruit.MELON -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7BC86C), Color(0xFF2E8B3A), Color(0xFF14501F)), c - Offset(r * .35f, r * .4f), r * 1.6f), Offset(c.x - r * 1.08f, c.y - r * .95f), Size(r * 2.16f, r * 1.9f))
            for (j in -3..3) { val k = j / 3.4f; p.rewind(); p.moveTo(c.x + k * r * .3f, c.y - r * .92f); p.cubicTo(c.x + k * r * 1.1f + r * .06f, c.y - r * .45f, c.x + k * r * 1.1f - r * .06f, c.y + r * .45f, c.x + k * r * .3f, c.y + r * .92f); drawPath(p, Color(0xFF0F3F18), style = Stroke(r * .13f, cap = StrokeCap.Round), alpha = .6f); drawPath(p, Color(0xFF9AD88A), style = Stroke(r * .03f), alpha = .35f) }
            shine() }
        SliceFruit.ORANGE -> { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFCC70), Color(0xFFFF9419), Color(0xFFC85A0A)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c); for (j in 0 until 22) { val a = scatter(j, 3) * 6.283f; val d = r * .85f * kotlin.math.sqrt(scatter(j, 4)); drawCircle(Color(0xFFB8520A), r * .035f, c + Offset(cos(a) * d, sin(a) * d), alpha = .4f) }
            drawCircle(Color(0xFF5E7A1E), r * .09f, c + Offset(0f, -r * .88f)); drawOval(Color(0xFF4FA83A), Offset(c.x, c.y - r * 1.12f), Size(r * .5f, r * .24f)); shine() }
        SliceFruit.APPLE -> { p.rewind(); p.moveTo(c.x, c.y - r * .7f); p.cubicTo(c.x + r * .5f, c.y - r * 1.05f, c.x + r * 1.1f, c.y - r * .6f, c.x + r * .95f, c.y + r * .2f); p.cubicTo(c.x + r * .8f, c.y + r * .95f, c.x + r * .25f, c.y + r * 1.0f, c.x, c.y + r * .85f); p.cubicTo(c.x - r * .25f, c.y + r * 1.0f, c.x - r * .8f, c.y + r * .95f, c.x - r * .95f, c.y + r * .2f); p.cubicTo(c.x - r * 1.1f, c.y - r * .6f, c.x - r * .5f, c.y - r * 1.05f, c.x, c.y - r * .7f); p.close()
            drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A7A), Color(0xFFE5303A), Color(0xFF8E1020)), c - Offset(r * .35f, r * .3f), r * 1.5f)); drawOval(Color(0xFFFFD25A), Offset(c.x + r * .25f, c.y + r * .1f), Size(r * .45f, r * .5f), alpha = .25f)
            drawLine(Color(0xFF6B4423), c + Offset(0f, -r * .65f), c + Offset(r * .1f, -r * 1.05f), r * .1f, StrokeCap.Round); drawOval(Color(0xFF4FA83A), Offset(c.x + r * .1f, c.y - r * 1.1f), Size(r * .5f, r * .22f)); shine() }
        SliceFruit.LEMON -> { p.rewind(); p.moveTo(c.x - r * 1.2f, c.y); p.cubicTo(c.x - r * 1.0f, c.y - r * .95f, c.x + r * 1.0f, c.y - r * .95f, c.x + r * 1.2f, c.y); p.cubicTo(c.x + r * 1.0f, c.y + r * .95f, c.x - r * 1.0f, c.y + r * .95f, c.x - r * 1.2f, c.y); p.close()
            drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF7A8), Color(0xFFFFDD2E), Color(0xFFC9A00C)), c - Offset(r * .35f, r * .35f), r * 1.5f)); for (j in 0 until 14) { val a = scatter(j, 13) * 6.283f; val d = r * .7f * kotlin.math.sqrt(scatter(j, 14)); drawCircle(Color(0xFFC9A00C), r * .03f, c + Offset(cos(a) * d * 1.2f, sin(a) * d), alpha = .4f) }; shine() }
        SliceFruit.KIWI -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB08A60), Color(0xFF8A6238), Color(0xFF4F3418)), c - Offset(r * .3f, r * .35f), r * 1.5f), Offset(c.x - r * 1.1f, c.y - r * .9f), Size(r * 2.2f, r * 1.8f)); for (j in 0 until 40) { val a = scatter(j, 23) * 6.283f; val d = r * .95f * kotlin.math.sqrt(scatter(j, 24)); drawLine(Color(0xFF3E2810), c + Offset(cos(a) * d, sin(a) * d * .82f), c + Offset(cos(a) * d + r * .05f, sin(a) * d * .82f + r * .05f), r * .03f, alpha = .5f) }; shine() }
        SliceFruit.PLUM -> { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFC78AE8), Color(0xFF7A2AA8), Color(0xFF3A0E5A)), c - Offset(r * .35f, r * .35f), r * 1.5f), r, c); drawArc(Color(0xFF3A0E5A), -80f, 160f, false, Offset(c.x - r * .4f, c.y - r), Size(r * .8f, r * 2f), style = Stroke(r * .05f), alpha = .5f); drawCircle(Color.White, r * .9f, c, alpha = .08f); drawLine(Color(0xFF6B4423), c + Offset(0f, -r * .9f), c + Offset(-r * .1f, -r * 1.2f), r * .08f, StrokeCap.Round); shine() }
        SliceFruit.PEACH -> { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE0A8), Color(0xFFFFA25E), Color(0xFFD4462A)), c - Offset(r * .35f, r * .4f), r * 1.6f), r, c); drawArc(Color(0xFFC0442A), -70f, 140f, false, Offset(c.x - r * .2f, c.y - r * .95f), Size(r * .5f, r * 1.9f), style = Stroke(r * .06f), alpha = .55f); drawOval(Color(0xFF4FA83A), Offset(c.x - r * .05f, c.y - r * 1.15f), Size(r * .55f, r * .25f)); shine() }
        SliceFruit.BERRY -> { p.rewind(); p.moveTo(c.x, c.y + r * 1.05f); p.cubicTo(c.x + r * .5f, c.y + r * .7f, c.x + r * 1.1f, c.y - r * .1f, c.x + r * .9f, c.y - r * .6f); p.cubicTo(c.x + r * .6f, c.y - r * .95f, c.x - r * .6f, c.y - r * .95f, c.x - r * .9f, c.y - r * .6f); p.cubicTo(c.x - r * 1.1f, c.y - r * .1f, c.x - r * .5f, c.y + r * .7f, c.x, c.y + r * 1.05f); p.close()
            drawPath(p, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF7A86), Color(0xFFE5203A), Color(0xFF8E0A1E)), c - Offset(r * .3f, r * .4f), r * 1.6f)); for (j in 0 until 14) { val sx = c.x + (scatter(j, 33) - .5f) * r * 1.4f * (1f - (scatter(j, 34))); val sy = c.y - r * .5f + scatter(j, 34) * r * 1.3f; drawOval(Color(0xFFFFE27A), Offset(sx, sy), Size(r * .07f, r * .11f)) }
            for (j in 0 until 5) { val a = -1.5708f + (j - 2) * .5f; drawOval(Color(0xFF3F9A34), Offset(c.x + cos(a) * r * .35f - r * .18f, c.y - r * .78f + sin(a) * r * .1f - r * .08f), Size(r * .36f, r * .16f)) }; shine() }
        SliceFruit.BOMB -> {}
    }
}

/** One half of a cut fruit: the skin behind and the wet, bright inside facing us. */
private fun DrawScope.drawSliceHalf(f: SliceFruit, c: Offset, r: Float, angle: Float, side: Int, p: Path) = rotate(angle, c) {
    val top = side < 0; val big = r * 1.4f
    clipRect(c.x - big, if (top) c.y - big else c.y, c.x + big, if (top) c.y else c.y + big) {
        drawSliceFruit(f, c, r, 0f, p)
        val (flesh, edge, mid) = when (f) { SliceFruit.MELON -> Triple(Color(0xFFFF4D62), Color(0xFFDDF5C4), Color(0xFFFF8090)); SliceFruit.ORANGE -> Triple(Color(0xFFFFA62B), Color(0xFFFFF0D8), Color(0xFFFFC870)); SliceFruit.APPLE -> Triple(Color(0xFFFFF2C8), Color(0xFFFFFBE8), Color(0xFFF4DFA0)); SliceFruit.LEMON -> Triple(Color(0xFFFFF27A), Color(0xFFFFFDE8), Color(0xFFFFF8B0))
            SliceFruit.KIWI -> Triple(Color(0xFF8CC63E), Color(0xFFC8E6A0), Color(0xFFF4FBE6)); SliceFruit.PLUM -> Triple(Color(0xFFFFB52E), Color(0xFFFFD27A), Color(0xFF8A4A26)); SliceFruit.PEACH -> Triple(Color(0xFFFFB04A), Color(0xFFFFD28A), Color(0xFFA0522A)); else -> Triple(Color(0xFFF0384E), Color(0xFFFF8090), Color(0xFFFFE0E6)) }
        val fw = r * (if (f == SliceFruit.LEMON) 2.2f else if (f == SliceFruit.MELON || f == SliceFruit.KIWI) 2.05f else 1.86f); val fh = r * .62f
        drawOval(edge, Offset(c.x - fw / 2, c.y - fh / 2), Size(fw, fh)); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(mid, flesh), c, fw * .45f), Offset(c.x - fw * .44f, c.y - fh * .42f), Size(fw * .88f, fh * .84f))
        when (f) {
            SliceFruit.MELON -> for (j in -2..2) drawOval(Color(0xFF2A1A1A), Offset(c.x + j * r * .32f - r * .04f, c.y + (if (top) -1 else 1) * r * .1f), Size(r * .09f, r * .14f))
            SliceFruit.ORANGE, SliceFruit.LEMON -> for (j in 0 until 8) { val a = j * .785f; drawLine(edge, c, c + Offset(cos(a) * fw * .42f, sin(a) * fh * .4f), r * .03f, alpha = .8f) }
            SliceFruit.KIWI -> for (j in 0 until 12) { val a = j * .5236f; drawOval(Color(0xFF1A1A12), Offset(c.x + cos(a) * fw * .22f - r * .03f, c.y + sin(a) * fh * .22f - r * .02f), Size(r * .06f, r * .045f)) }
            SliceFruit.APPLE -> { drawOval(Color(0xFFE8CC80), Offset(c.x - r * .25f, c.y - r * .12f), Size(r * .5f, r * .24f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFF5A3418), Offset(c.x + s * r * .12f - r * .04f, c.y - r * .04f), Size(r * .08f, r * .1f)) }
            SliceFruit.PLUM, SliceFruit.PEACH -> drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(mid, Color.White, .2f), mid), c, r * .3f), Offset(c.x - r * .26f, c.y - r * .14f), Size(r * .52f, r * .28f))
            else -> {}
        }
        drawOval(Color.White, Offset(c.x - fw * .3f, c.y - fh * (if (top) .3f else .05f)), Size(fw * .25f, fh * .16f), alpha = .4f)
    }
}

private fun DrawScope.drawSliceBomb(c: Offset, r: Float, angle: Float, t: Float, p: Path) {
    val pulse = .5f + .5f * sin(t * 9f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF4040).copy(alpha = .35f * pulse), Color.Transparent), c, r * 2f), r * 2f, c)
    rotate(angle * .3f, c) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6A6E8A), Color(0xFF2A2D44), Color(0xFF0E0F1A)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFD8DCE8), Color(0xFF7A8098)), c.x - r * .3f, c.x + r * .3f), Offset(c.x - r * .3f, c.y - r * 1.12f), Size(r * .6f, r * .3f), CornerRadius(r * .08f))
        p.rewind(); p.moveTo(c.x, c.y - r * 1.1f); p.quadraticTo(c.x + r * .2f, c.y - r * 1.6f, c.x + r * .55f, c.y - r * 1.5f); drawPath(p, Color(0xFFC8A060), style = Stroke(r * .1f, cap = StrokeCap.Round))
        val s = Offset(c.x + r * .55f, c.y - r * 1.5f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFD84A), Color(0xFFFF6A1E).copy(alpha = 0f)), s, r * (.45f + .15f * pulse)), r * (.45f + .15f * pulse), s)
        for (j in 0 until 6) { val a = j * 1.047f + t * 8f; drawLine(Color(0xFFFFE27A), s, s + Offset(cos(a), sin(a)) * (r * (.3f + .2f * scatter(j, (t * 10f).toInt()))), r * .05f, StrokeCap.Round) }
        drawOval(Color.White, Offset(c.x - r * .6f, c.y - r * .6f), Size(r * .38f, r * .24f), alpha = .4f)
        for (s2 in listOf(-1f, 1f)) drawLine(Color(0xFFFF5050), c + Offset(-r * .28f, s2 * r * .28f), c + Offset(r * .28f, -s2 * r * .28f), r * .1f, StrokeCap.Round, alpha = .85f)
    }
}

// ==================== COVER AND GUIDE ====================

internal val FruitSliceCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f, h * .86f) / 5f; val p = Path(); val cx = w / 2
    drawSliceStain(Offset(cx - u * .3f, h * .55f), u * 1.2f, SliceJuice[0], .45f, 3, p)
    drawSliceFruit(SliceFruit.ORANGE, Offset(cx + u * 1.75f, h * .3f), u * .72f, 20f, p); drawSliceFruit(SliceFruit.LEMON, Offset(cx - u * 1.9f, h * .28f), u * .6f, -25f, p)
    drawSliceHalf(SliceFruit.MELON, Offset(cx - u * .25f, h * .47f), u * 1.05f, -18f, -1, p); drawSliceHalf(SliceFruit.MELON, Offset(cx + u * .05f, h * .63f), u * 1.05f, -18f, 1, p)
    for (j in 0 until 9) { val a = scatter(j, 91) * 6.283f; drawCircle(SliceJuice[0], u * (.06f + .06f * scatter(j, 92)), Offset(cx + cos(a) * u * 1.4f, h * .55f + sin(a) * u * .9f)) }
    val trail = List(12) { i -> floatArrayOf((cx - u * 2.3f + i * u * .42f) / u, (h * .82f - i * u * .3f - (i * i) * u * .01f) / u, (11 - i) * .012f) }; drawSliceTrail(trail, u)
}

private fun DrawScope.sliceDemo(t: Float): Float { val u = min(size.width, size.height) / 10f; drawSliceBoard(Look.dark, u, t); return u }

internal val FruitSliceGuide = arcadeGuide(
    GuidePage("Swipe to slice", "Fruit is tossed up from below. Swipe across it and it falls apart in two halves.", 3f) { t, _ ->
        val u = sliceDemo(t); val p = Path(); val c = Offset(size.width / 2, size.height * (.75f - .5f * sin(min(t, 1.2f) / 1.2f * 1.5708f)))
        if (t < 1.4f) drawSliceFruit(SliceFruit.ORANGE, c, u * 1.1f, t * 60f, p) else { val q = t - 1.4f; drawSliceStain(Offset(size.width / 2, size.height * .25f), u * 1.6f, SliceJuice[1], .4f, 5, p); for (s in listOf(-1, 1)) drawSliceHalf(SliceFruit.ORANGE, Offset(size.width / 2 + s * q * u * 1.5f, size.height * .25f + q * q * u * 3f), u * 1.1f, -20f + s * q * 60f, s, p) }
        val tr = List(10) { i -> val k = ((t - 1.15f) * 4f - i * .06f); floatArrayOf((size.width * (.15f + .7f * k.coerceIn(0f, 1f))) / u, (size.height * (.32f - .1f * k.coerceIn(0f, 1f))) / u, i * .015f) }; if (t in 1.1f..1.7f) drawSliceTrail(tr.reversed(), u)
        drawFinger(Offset(size.width * (.15f + .7f * ((t - 1.15f) * 4f).coerceIn(0f, 1f)), size.height * .32f + u * 1.2f), size.width * .16f, 1f, t in 1.1f..1.5f)
    },
    GuidePage("Three in one swipe", "Cut three or more fruit with one swipe for a combo and extra points.", 3f) { t, _ ->
        val u = sliceDemo(t); val p = Path(); val fr = listOf(SliceFruit.APPLE, SliceFruit.KIWI, SliceFruit.PEACH)
        for ((i, f) in fr.withIndex()) { val c = Offset(size.width * (.25f + .25f * i), size.height * (.4f + .06f * (i % 2))); if (t < 1.3f + i * .08f) drawSliceFruit(f, c, u * .95f, t * 40f, p) else { val q = t - 1.3f; for (s in listOf(-1, 1)) drawSliceHalf(f, c + Offset(s * q * u, q * q * u * 3f), u * .95f, 10f, s, p) } }
        if (t in 1.1f..1.8f) drawSliceTrail(List(12) { i -> val k = ((t - 1.1f) * 3f - i * .05f).coerceIn(0f, 1f); floatArrayOf(size.width * (.1f + .8f * k) / u, size.height * .42f / u, i * .014f) }.reversed(), u)
    },
    GuidePage("Leave the bombs", "Bombs fizz and glow red. Cutting one clears the air and costs a star.", 3f) { t, _ ->
        val u = sliceDemo(t); val p = Path(); drawSliceBomb(Offset(size.width * .5f, size.height * (.45f + .05f * sin(t * 2f))), u * 1.1f, t * 20f, t, p); drawSliceFruit(SliceFruit.PLUM, Offset(size.width * .22f, size.height * .35f), u * .9f, 0f, p); drawSliceFruit(SliceFruit.LEMON, Offset(size.width * .78f, size.height * .6f), u * .9f, 30f, p)
    },
    GuidePage("Zen for ever", "Endless has no bombs at all: just fruit, calm and for as long as you like.", 3f) { t, _ ->
        val u = sliceDemo(t); val p = Path(); for (i in 0..4) { val q = ((t * .6f + i * .2f) % 1f); val c = Offset(size.width * (.15f + .17f * i), size.height * (.85f - 1.6f * q + 1.6f * q * q)); drawSliceFruit(SliceFruit.entries[i * 2 % 8], c, u * .85f, t * 50f + i * 40f, p) }
    }
)
