package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class CandyView {
    val dust = Motes(160); val path = Path(); var time = 0f; var shake = 0f; var mood = 0; var moodAt = 0f; var spin = 0f; var mouth = 0f
    val trail = ArrayList<Triple<Float, Float, Float>>()
    fun step(dt: Float, r: CandyRun) {
        time += dt; dust.step(dt); shake = max(0f, shake - dt * 2.5f)
        spin += (r.cx - r.pcx) * 1.6f
        val want = if (mood == 0 && !r.over && hypot(r.cx - r.level.mouthX, r.cy - r.level.mouthY) < 3.2f) 1f else if (mood == 2) .4f else 0f
        mouth += (want - mouth) * min(1f, dt * 9f)
        for (i in trail.indices.reversed()) { val (x, y, a) = trail[i]; if (a + dt > .22f) trail.removeAt(i) else trail[i] = Triple(x, y, a + dt) }
    }
}

@Composable
internal fun CandyRopeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CandyRopeBoard(game, state, store, endless) }
}

@Composable
private fun CandyRopeBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<CandyRopeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var progress by remember(session) { mutableStateOf(saved ?: CandyRope.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var run by remember(session) { mutableStateOf(CandyRun(CandyRope.level(progress))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { CandyView() }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf(false) }
    var stars by remember(session) { mutableIntStateOf(0) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var touched by remember(session) { mutableStateOf(false) }
    var board by remember { mutableStateOf(Size.Zero) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }
    fun fresh(p: CandyRopeState) { progress = p; run = CandyRun(CandyRope.level(p)); view.mood = 0; view.mouth = 0f; view.dust.clear(); stars = 0; hint = false }
    LaunchedEffect(session) { delay(350); clock.go() }

    fun react() {
        val u = min(board.width / CandyRope.W, board.height / CandyRope.H); val ox = (board.width - u * CandyRope.W) / 2; val oy = (board.height - u * CandyRope.H) / 2
        fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        for (e in run.events) when (e.event) {
            RopeEvent.CUT -> { store.playClip("candy_snip.wav", Random.nextInt(-2, 3), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); repeat(6) { val a = view.dust.rng.nextFloat() * 6.28f; view.dust.add(e.x, e.y, cos(a) * 2f, sin(a) * 2f - 1f, .05f, .5f, Color(0xFFD9A066), 8f, kind = 1, spin = 400f) } }
            RopeEvent.STAR -> { stars = run.starsGot; store.playClip("cannon_star.wav", e.index * 2, .6f); val c = at(e.x, e.y); sparks.burst(c, Color(0xFFFFD54A), u, 14, 1.3f); sparks.say(if (e.index == 3) "All three!" else "Star!", c - Offset(0f, u * .8f), Color(0xFFFFE27A)) }
            RopeEvent.BUBBLE -> store.playClip("squish_pop_2.wav", 4, .45f)
            RopeEvent.POP -> { store.playClip("bubble_pop_soft.wav", 0, .6f); sparks.burst(at(e.x, e.y), Color(0xFFBFE8FF), u, 12, 1f) }
            RopeEvent.PUFF -> store.playClip("candy_puff.wav", Random.nextInt(-1, 2), .55f)
            RopeEvent.NEAR -> store.playClip("pet_squeak.wav", 2, .35f)
            RopeEvent.EAT -> { view.mood = 2; view.moodAt = view.time; store.playClip("candy_munch.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val c = at(e.x, e.y); sparks.burst(c, Color(0xFFFF7AA8), u, 18, 1.4f); sparks.burst(c, Color(0xFFFFE27A), u, 10, 1f)
                val got = run.starsGot.coerceAtLeast(1)
                if (endless) { val n = progress.fed + 1; store.updateVaultBestScore(game, n); shout("Yum! Here comes the next one"); scope.launch { delay(2000); fresh(progress.copy(fed = n, tries = 0)) } }
                else { finished = true; shout(if (run.starsGot == 3) "Yum! All three stars" else "Yum!"); scope.launch { delay(1700); store.playEffect(FoleyEffect.SUGAR_WIN); store.recordVaultWin(game, 100 + got * 50, "Sweet!", got) } } }
            RopeEvent.BREAK, RopeEvent.LOST -> { view.mood = 3; view.moodAt = view.time; view.shake = if (e.event == RopeEvent.BREAK) 1f else .4f
                store.playClip(if (e.event == RopeEvent.BREAK) "candy_crack.wav" else "pet_squeak.wav", if (e.event == RopeEvent.BREAK) 0 else -5, .6f)
                if (e.event == RopeEvent.BREAK) { val c = at(e.x, e.y); sparks.burst(c, Color(0xFFE8455C), u, 16, 1.2f); sparks.burst(c, Color.White, u, 8, 1f) }
                if (endless) { finished = true; val n = progress.fed; store.updateVaultBestScore(game, n); scope.launch { delay(1600); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Oh no, the sweet", "You fed the little one $n " + (if (n == 1) "time" else "times") + "." + if (best > n) " Your best is $best." else "") } }
                else { shout(if (e.event == RopeEvent.BREAK) "Ouch, spikes! Try again" else "Missed! Try again"); scope.launch { delay(1700); fresh(progress.copy(tries = progress.tries + 1)) } } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt, run) }) { run.step(1f / CandyRope.HZ) }

    val lv = run.level
    ArcadeTable(tall = .6f..0.72f, wide = .6f..0.9f,
        top = { m, wide -> GoalCard(m, if (endless) "Sweets eaten  ·  Best ${max(best, progress.fed)}" else "Level $level  ·  ${lv.name}",
            if (endless) "${progress.fed} eaten" else if (wide) "Feed the little one" else "Feed the little one",
            stars / 3f, "$stars/3", "stars", badgeIcon = null) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Again", ready = !finished && !run.over) { store.playTap(); fresh(progress) } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint, ready = !finished) { store.playTap(); hint = !hint } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A sweet hangs on ${lv.pins.size} " + (if (lv.pins.size == 1) "rope" else "ropes") + ". Swipe across a rope to cut it and drop the sweet into the little creature's mouth" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished) return@awaitEachGesture
                val u = min(size.width / CandyRope.W, size.height / CandyRope.H); val ox = (size.width - u * CandyRope.W) / 2; val oy = (size.height - u * CandyRope.H) / 2
                fun field(p: Offset) = Offset((p.x - ox) / u, (p.y - oy) / u)
                clock.go(); touched = true; d.consume()
                val f0 = field(d.position); var last = f0
                // A tap on the sweet in a bubble pops it; a tap on an air cushion blows it.
                if (run.inBubble >= 0 && hypot(f0.x - run.cx, f0.y - run.cy) < 1.4f) run.pop()
                else run.cushions.indexOfFirst { hypot(f0.x - it.x, f0.y - it.y) < 1.0f }.takeIf { it >= 0 }?.let { run.puff(it) }
                view.trail += Triple(f0.x, f0.y, 0f)
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; val f = field(c.position)
                    if (hypot(f.x - last.x, f.y - last.y) > .05f) { if (run.swipe(last.x, last.y, f.x, f.y) > 0) {}; view.trail += Triple(f.x, f.y, 0f); if (view.trail.size > 2 && Random.nextInt(5) == 0) store.playClip("fruit_swish.wav", Random.nextInt(-2, 3), .12f); last = f }
                    c.consume() }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { board = size; clock.frame; drawCandyScene(run, view, dark, hint) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Sweet ${progress.fed + 1}: swipe a rope to cut it" else "Swipe to cut a rope. Feed the little one!", "$level/$endless/${progress.fed}", gone = touched, icon = Icons.Rounded.ContentCut)
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawCandyScene(r: CandyRun, v: CandyView, dark: Boolean, hint: Boolean) {
    val u = min(size.width / CandyRope.W, size.height / CandyRope.H); val ox = (size.width - u * CandyRope.W) / 2; val oy = (size.height - u * CandyRope.H) / 2
    val t = v.time; val sh = if (v.shake > 0f) sin(t * 45f) * v.shake * u * .06f else 0f
    fun at(x: Float, y: Float) = Offset(ox + x * u + sh, oy + y * u)
    drawCandyWall(dark, u, t)
    drawCandyCounter(oy + 13.85f * u, u, dark)
    val lv = r.level
    for (s in lv.spikes) drawCandySpikes(at(s.x1, s.y1), at(s.x2, s.y2), u, dark)
    for ((i, c) in r.cushions.withIndex()) drawCandyCushion(at(c.x, c.y), c.dir, u, r.puffs.getOrElse(i) { 0f }, t, dark)
    for ((i, s) in lv.stars.withIndex()) if (!r.gotStars[i]) drawCandyStar(at(s.first, s.second), u * .5f, t + i)
    // The creature looks at the sweet.
    val look = Offset(r.cx - lv.mouthX, r.cy - lv.mouthY).let { val d = hypot(it.x, it.y).coerceAtLeast(.01f); Offset(it.x / d, it.y / d) }
    drawCandyCritter(at(lv.mouthX, lv.mouthY), u, v.mood, v.mouth, t - v.moodAt, t, look, dark)
    for ((i, b) in r.bubbles.withIndex()) if (i !in r.usedBubbles) drawCandyBubble(at(b.first, b.second), u * CandyRope.BUBBLE, t + i)
    // Ropes, then pins on top.
    for ((i, l) in r.ropes.withIndex()) {
        v.path.rewind(); val end = if (l.cut >= 0) l.cut else l.n
        for (j in 0..end) { val p = at(l.xs[j], l.ys[j]); if (j == 0) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) }
        drawCandyRope(v.path, u, dark, hint && r.nextPlan()?.let { it.kind == 0 && it.index == i } == true, t)
        if (l.cut >= 0 && l.cut < l.n - 1 && !r.fed && !r.broken) { v.path.rewind(); for (j in l.cut + 1..l.n) { val p = at(l.xs[j], l.ys[j]); if (j == l.cut + 1) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) }; drawCandyRope(v.path, u, dark, false, t) }
    }
    for (l in r.ropes) drawCandyPin(at(l.pin.x, l.pin.y), u, dark)
    if (!r.fed && !r.broken) { val c = at(r.cx, r.cy); drawCandySweet(c, u * CandyRope.CANDY, v.spin, dark); if (r.inBubble >= 0) drawCandyBubble(c, u * CandyRope.BUBBLE, t) }
    if (hint) r.nextPlan()?.let { a -> when (a.kind) {
        0 -> { val l = r.ropes[a.index]; val j = (l.n - 1).coerceAtLeast(0); val p = at((l.xs[j] + r.cx) / 2, (l.ys[j] + r.cy) / 2); drawCandyHintRing(p, u, t) }
        1 -> drawCandyHintRing(at(r.cx, r.cy), u * 1.3f, t)
        else -> r.cushions.getOrNull(a.index)?.let { drawCandyHintRing(at(it.x, it.y), u * 1.1f, t) } } }
    // The swipe: a bright streak that fades.
    if (v.trail.size > 1) for (j in 1 until v.trail.size) { val (x0, y0, a0) = v.trail[j - 1]; val (x1, y1, _) = v.trail[j]; val k = 1f - a0 / .22f
        drawLine(Color.White, at(x0, y0), at(x1, y1), u * .16f * k, StrokeCap.Round, alpha = .85f * k); drawLine(Color(0xFFBFE8FF), at(x0, y0), at(x1, y1), u * .3f * k, StrokeCap.Round, alpha = .25f * k) }
    v.dust.each { m -> val c = at(m.x, m.y); rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u * 2f, m.r * u * .5f), Size(m.r * u * 4f, m.r * u), alpha = 1f - m.k) } }
}

/** A sweet-shop wall: soft stripes, a scattering of dots, and sugar that floats in the light. */
private fun DrawScope.drawCandyWall(dark: Boolean, u: Float, t: Float) {
    val w = size.width; val h = size.height
    val a = if (dark) Color(0xFF3A2752) else Color(0xFFFFE6EE); val b = if (dark) Color(0xFF33224A) else Color(0xFFFFD9E6)
    drawRect(Brush.verticalGradient(listOf(lerp(a, Color.White, if (dark) 0f else .3f), a, lerp(a, Color.Black, if (dark) .3f else .04f))))
    var x = 0f; var i = 0; val stripe = u * .9f; while (x < w) { if (i % 2 == 1) drawRect(b, Offset(x, 0f), Size(stripe, h), alpha = .7f); x += stripe; i++ }
    for (j in 0 until 40) drawCircle(if (dark) Color(0xFF8E6FC0) else Color.White, u * .07f, Offset(w * scatter(j, 61), h * scatter(j, 62)), alpha = if (dark) .35f else .8f)
    // A string of little lights along the top in the dark, bunting in the light.
    val sag = Path().apply { moveTo(0f, u * .3f); quadraticTo(w / 2, u * 1.3f, w, u * .3f) }
    drawPath(sag, if (dark) Color(0xFF5A4A6A) else Color(0xFFE8A0B8), style = Stroke(u * .04f))
    for (k in 0 until 9) { val f = (k + .5f) / 9f; val p = Offset(w * f, u * .3f + u * 1.0f * 4 * f * (1 - f) * .5f * 2f * .5f + u * .25f)
        if (dark) { val tw = .55f + .45f * sin(t * 2.2f + k * 1.7f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = .6f * tw), Color.Transparent), p, u * .5f), u * .5f, p); drawCircle(Color(0xFFFFF1C4), u * .09f, p) }
        else { val c = listOf(Color(0xFFFF8FAB), Color(0xFF8FD3FF), Color(0xFFFFD36E))[k % 3]; drawPath(Path().apply { moveTo(p.x - u * .3f, p.y - u * .22f); lineTo(p.x + u * .3f, p.y - u * .22f); lineTo(p.x, p.y + u * .32f); close() }, c) } }
    for (j in 0 until 16) { val f = (scatter(j, 63) + t * .02f * (1 + scatter(j, 64))) % 1f; val p = Offset(w * scatter(j, 65) + sin(t * .7f + j) * u * .3f, h * (1f - f)); drawCircle(Color.White, u * (.03f + .03f * scatter(j, 66)), p, alpha = (if (dark) .45f else .7f) * sin(f * PI.toFloat())) }
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .4f else .10f)), Offset(w / 2, h * .45f), max(w, h) * .75f))
}

/** The shop counter the little one sits on: a pink-and-cream top edge over a striped front. */
private fun DrawScope.drawCandyCounter(top: Float, u: Float, dark: Boolean) {
    val w = size.width; if (top >= size.height) return
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF5A3A6A), Color(0xFF3A2448)) else listOf(Color(0xFFFFB3C9), Color(0xFFE88AA8)), top, size.height), Offset(0f, top), Size(w, size.height - top))
    var x = 0f; var i = 0; while (x < w) { if (i % 2 == 0) drawRect(Color.White.copy(alpha = if (dark) .06f else .25f), Offset(x, top + u * .3f), Size(u * .45f, size.height - top)); x += u * .45f; i++ }
    drawRoundRect(if (dark) Color(0xFFE8D8F0) else Color(0xFFFFF4E8), Offset(-u, top - u * .12f), Size(w + 2 * u, u * .38f), CornerRadius(u * .19f))
    drawRect(Color.Black.copy(alpha = .12f), Offset(0f, top + u * .26f), Size(w, u * .12f))
}

private fun DrawScope.drawCandyPin(c: Offset, u: Float, dark: Boolean) {
    drawCircle(Color.Black.copy(alpha = .25f), u * .26f, c + Offset(u * .05f, u * .08f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0B8), Color(0xFFE0A93A), Color(0xFF8E5E1A)), c - Offset(u * .08f, u * .08f), u * .34f), u * .24f, c)
    drawCircle(Color(0xFF6A4410), u * .09f, c); drawCircle(Color.White.copy(alpha = .7f), u * .05f, c - Offset(u * .1f, u * .1f))
}

private fun DrawScope.drawCandyRope(p: Path, u: Float, dark: Boolean, glow: Boolean, t: Float) {
    if (glow) drawPath(p, Color(0xFFFFE27A), style = Stroke(u * .42f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .45f + .25f * sin(t * 6f))
    drawPath(p, Color.Black, style = Stroke(u * .2f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .18f)
    drawPath(p, Color(0xFF8A5A2B), style = Stroke(u * .15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, Color(0xFFE3B676), style = Stroke(u * .10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, Color(0xFF9E6A34), style = Stroke(u * .10f, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .05f, u * .09f))))
}

/** A round wrapped sweet: strawberry swirl with clear twisted ends. */
private fun DrawScope.drawCandySweet(c: Offset, r: Float, spin: Float, dark: Boolean) {
    drawOval(Color.Black.copy(alpha = .18f), Offset(c.x - r * 1.2f, c.y + r * .9f), Size(r * 2.4f, r * .5f))
    rotate(spin * 57.3f, c) {
        for (s in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + s * r * .8f, c.y); lineTo(c.x + s * r * 1.75f, c.y - r * .75f); quadraticTo(c.x + s * r * 1.55f, c.y, c.x + s * r * 1.75f, c.y + r * .75f); close() }
            drawPath(p, Color(0xFFFFB3C9).copy(alpha = .9f)); drawPath(p, Color.White.copy(alpha = .7f), style = Stroke(r * .07f)); drawLine(Color.White.copy(alpha = .6f), c + Offset(s * r * 1.1f, -r * .2f), c + Offset(s * r * 1.5f, -r * .5f), r * .08f, StrokeCap.Round) }
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8FA8), Color(0xFFE8455C), Color(0xFFA81E3A)), c - Offset(r * .35f, r * .35f), r * 1.3f), r, c)
        for (k in 0 until 4) drawArc(Color.White.copy(alpha = .85f), k * 90f, 50f, false, c - Offset(r * .72f, r * .72f), Size(r * 1.44f, r * 1.44f), style = Stroke(r * .2f, cap = StrokeCap.Round))
        drawCircle(Color.White, r * .16f, c)
    }
    drawOval(Color.White.copy(alpha = .55f), Offset(c.x - r * .65f, c.y - r * .75f), Size(r * .6f, r * .3f))
}

private fun DrawScope.drawCandyBubble(c: Offset, r: Float, t: Float) {
    val wob = sin(t * 3f) * .04f
    scale(1f + wob, 1f - wob, c) {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0x00BFE8FF), Color(0x55BFE8FF), Color(0xAAFFFFFF)), c, r), r, c)
        drawArc(Brush.sweepGradient(listOf(Color(0x66FF9AE0), Color(0x669AE8FF), Color(0x66FFF29A), Color(0x66FF9AE0)), c), 0f, 360f, false, c - Offset(r * .92f, r * .92f), Size(r * 1.84f, r * 1.84f), style = Stroke(r * .08f))
        drawOval(Color.White.copy(alpha = .8f), Offset(c.x - r * .6f, c.y - r * .7f), Size(r * .45f, r * .25f))
    }
}

private fun DrawScope.drawCandyStar(c: Offset, r: Float, t: Float) {
    val bob = sin(t * 2.4f) * r * .08f; val q = c + Offset(0f, bob)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .55f), Color.Transparent), q, r * 2f), r * 2f, q)
    val p = Path(); for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5 + sin(t) * .1f; val rr = if (i % 2 == 0) r else r * .45f; val x = q.x + cos(a) * rr; val y = q.y + sin(a) * rr; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    drawPath(p, Color(0xFFB8860B), style = Stroke(r * .2f, join = StrokeJoin.Round))
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF3A8), Color(0xFFFFC21A), Color(0xFFE89A10)), q.y - r, q.y + r))
    drawCircle(Color.White.copy(alpha = .7f), r * .14f, q - Offset(r * .25f, r * .3f))
}

private fun DrawScope.drawCandySpikes(a: Offset, b: Offset, u: Float, dark: Boolean) {
    val d = b - a; val len = hypot(d.x, d.y); val ang = atan2(d.y, d.x) * 57.3f
    rotate(ang, a) {
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF9AA6B8), Color(0xFF4A5468)), a.y, a.y + u * .26f), Offset(a.x, a.y), Size(len, u * .24f), CornerRadius(u * .08f))
        val n = (len / (u * .32f)).toInt().coerceAtLeast(2); val step = len / n
        for (k in 0 until n) { val x = a.x + k * step; for (s in listOf(-1f, 1f)) { val base = if (s < 0) a.y else a.y + u * .24f; val p = Path().apply { moveTo(x, base); lineTo(x + step / 2, base + s * u * .34f); lineTo(x + step, base); close() }
            drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFF2F5FA), Color(0xFF8A96AA)), x, x + step)) } }
    }
}

private fun DrawScope.drawCandyCushion(c: Offset, dir: Float, u: Float, puff: Float, t: Float, dark: Boolean) {
    val k = puff / .35f; val squash = 1f - .3f * k
    rotate(dir * 57.3f, c) {
        drawRoundRect(Color.Black.copy(alpha = .2f), c - Offset(u * .55f, u * .42f) + Offset(u * .05f, u * .08f), Size(u * 1.0f * squash, u * .84f), CornerRadius(u * .3f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB8F0E0), Color(0xFF4CC2A8)), c.y - u * .42f, c.y + u * .42f), c - Offset(u * .55f, u * .42f), Size(u * 1.0f * squash, u * .84f), CornerRadius(u * .3f))
        for (j in 0..2) drawLine(Color.White.copy(alpha = .5f), c + Offset(-u * .4f + j * u * .25f * squash, -u * .3f), c + Offset(-u * .4f + j * u * .25f * squash, u * .3f), u * .04f)
        drawRoundRect(Color(0xFF2E8A76), c + Offset(u * .45f * squash - u * .05f, -u * .2f), Size(u * .26f, u * .4f), CornerRadius(u * .08f))
        if (k > 0f) for (j in 0 until 4) { val f = 1f - k; drawCircle(Color.White, u * (.12f + .1f * f), c + Offset(u * (.8f + f * 1.6f), (j - 1.5f) * u * .22f * (1f + f)), alpha = .7f * k) }
    }
}

private fun DrawScope.drawCandyHintRing(c: Offset, u: Float, t: Float) {
    val k = (t * 1.4f) % 1f
    drawCircle(Color(0xFFFFE27A), u * (.4f + .6f * k), c, style = Stroke(u * .08f), alpha = 1f - k)
    drawCircle(Color.White, u * .14f, c, alpha = .8f)
}

/**
 * The little one: a round, fluffy lilac creature with two soft horns, sitting in a paper cake case.
 * [mood] 0 waiting, 2 eating, 3 sad. [open] opens the mouth when the sweet comes near. [since] is the time in the mood.
 */
internal fun DrawScope.drawCandyCritter(mouth: Offset, u: Float, mood: Int, open: Float, since: Float, t: Float, look: Offset, dark: Boolean) {
    val r = u * .95f; val breathe = sin(t * 2.2f) * .03f; val chew = if (mood == 2 && since < 1.6f) sin(since * 18f) * .08f else 0f
    val c = mouth + Offset(0f, r * .55f); val sx = 1f + breathe + chew; val sy = 1f - breathe - chew
    // The cake case it sits in.
    val cy = c.y + r * .45f
    drawOval(Color.Black.copy(alpha = .22f), Offset(c.x - r * 1.25f, cy + r * .72f), Size(r * 2.5f, r * .4f))
    val case = Path().apply { moveTo(c.x - r * 1.15f, cy); lineTo(c.x - r * .85f, cy + r * .85f); lineTo(c.x + r * .85f, cy + r * .85f); lineTo(c.x + r * 1.15f, cy); close() }
    drawPath(case, Brush.verticalGradient(listOf(Color(0xFF8FD3FF), Color(0xFF4A9AD8)), cy, cy + r * .85f))
    for (k in 0..8) { val f = k / 8f; drawLine(Color.White.copy(alpha = .5f), Offset(c.x - r * 1.15f + f * r * 2.3f, cy), Offset(c.x - r * .85f + f * r * 1.7f, cy + r * .85f), r * .05f) }
    scale(sx, sy, Offset(c.x, cy)) {
        val fur = Color(0xFFC8A6F0); val deep = Color(0xFF8A62C8)
        // Horns.
        for (s in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + s * r * .35f, c.y - r * .75f); quadraticTo(c.x + s * r * .55f, c.y - r * 1.35f, c.x + s * r * .72f, c.y - r * 1.25f); quadraticTo(c.x + s * r * .65f, c.y - r * .9f, c.x + s * r * .62f, c.y - r * .6f); close() }; drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF1D6), Color(0xFFF2C88A)), c.y - r * 1.3f, c.y - r * .6f)) }
        // Fluffy body: a ring of soft bumps round a smooth middle.
        for (k in 0 until 14) { val a = k * PI.toFloat() * 2 / 14; drawCircle(deep, r * .26f, c + Offset(cos(a) * r * .86f, sin(a) * r * .86f)) }
        drawCircle(SafeBrush.radialGradient(listOf(lerp(fur, Color.White, .35f), fur, deep), c - Offset(r * .3f, r * .4f), r * 1.4f), r * .98f, c)
        // Feet peeking over the case.
        for (s in listOf(-1f, 1f)) drawOval(lerp(fur, Color.White, .2f), Offset(c.x + s * r * .45f - r * .22f, cy - r * .05f), Size(r * .44f, r * .26f))
        // Eyes.
        val ey = c.y - r * .28f
        for (s in listOf(-1f, 1f)) { val e = Offset(c.x + s * r * .36f, ey)
            when { mood == 2 -> drawArc(Color(0xFF2A1640), 200f, 140f, false, e - Offset(r * .16f, r * .1f), Size(r * .32f, r * .24f), style = Stroke(r * .08f, cap = StrokeCap.Round))
                mood == 3 -> { drawCircle(Color.White, r * .2f, e); drawCircle(Color(0xFF2A1640), r * .1f, e + Offset(0f, r * .06f)); drawLine(Color(0xFF2A1640), e + Offset(-s * r * .22f, -r * .26f), e + Offset(s * r * .12f, -r * .2f), r * .06f, StrokeCap.Round); drawCircle(Color(0xFF8FD3FF), r * .07f, e + Offset(s * r * .1f, r * .3f + (since * r * .3f) % (r * .4f))) }
                else -> { val blink = (t % 3.6f) < .12f; val big = .22f + .05f * open
                    if (blink) drawLine(Color(0xFF2A1640), e - Offset(r * .16f, 0f), e + Offset(r * .16f, 0f), r * .07f, StrokeCap.Round)
                    else { drawCircle(Color.White, r * big, e); val pu = e + look * (r * .08f); drawCircle(Color(0xFF2A1640), r * (big * .55f), pu); drawCircle(Color.White, r * .06f, pu - Offset(r * .05f, r * .06f)) } } } }
        for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFFF8FB0), r * .13f, Offset(c.x + s * r * .62f, c.y + r * .02f), alpha = .6f)
        // Mouth.
        val m = Offset(c.x, c.y + r * .2f)
        when {
            mood == 3 -> drawArc(Color(0xFF2A1640), 200f, 140f, false, m - Offset(r * .2f, r * .02f), Size(r * .4f, r * .26f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            mood == 2 && since < 1.6f -> drawOval(Color(0xFF5A2040), Offset(m.x - r * .18f, m.y - r * .06f), Size(r * .36f, r * (.12f + .12f * (.5f + .5f * sin(since * 18f)))))
            mood == 2 -> drawArc(Color(0xFF2A1640), 20f, 140f, false, m - Offset(r * .24f, r * .16f), Size(r * .48f, r * .3f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            open > .05f -> { val hgt = r * (.12f + .42f * open); drawOval(Color(0xFF5A2040), Offset(m.x - r * (.2f + .14f * open), m.y - hgt * .4f), Size(r * (.4f + .28f * open), hgt)); drawOval(Color(0xFFFF7A9A), Offset(m.x - r * .14f, m.y + hgt * .2f), Size(r * .28f, hgt * .35f)) }
            else -> drawArc(Color(0xFF2A1640), 20f, 140f, false, m - Offset(r * .16f, r * .12f), Size(r * .32f, r * .2f), style = Stroke(r * .06f, cap = StrokeCap.Round))
        }
        if (mood == 2 && since < 2f) for (k in 0 until 3) { val f = ((since * .8f + k * .33f) % 1f); val p = c + Offset((k - 1) * r * .8f, -r * 1.2f - f * r * 1.2f); drawCandyHeart(p, r * .18f, 1f - f) }
    }
}

private fun DrawScope.drawCandyHeart(c: Offset, s: Float, a: Float) {
    val p = Path().apply { moveTo(c.x, c.y + s); cubicTo(c.x - s * 1.6f, c.y - s * .2f, c.x - s * .6f, c.y - s * 1.4f, c.x, c.y - s * .5f); cubicTo(c.x + s * .6f, c.y - s * 1.4f, c.x + s * 1.6f, c.y - s * .2f, c.x, c.y + s); close() }
    drawPath(p, Color(0xFFFF5C8A), alpha = a.coerceIn(0f, 1f))
}

// ==================== COVER AND GUIDE ====================

internal val CandyRopeCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val u = s / 6f; val c = Offset(size.width / 2, size.height * .38f)
    val pin = Offset(size.width / 2 - u * 1.4f, size.height * .1f); val pin2 = Offset(size.width / 2 + u * 1.6f, size.height * .14f)
    val p = Path().apply { moveTo(pin.x, pin.y); quadraticTo((pin.x + c.x) / 2, (pin.y + c.y) / 2 + u * .2f, c.x, c.y) }; drawCandyRope(p, u, false, false, 0f)
    val p2 = Path().apply { moveTo(pin2.x, pin2.y); quadraticTo((pin2.x + c.x) / 2, (pin2.y + c.y) / 2 + u * .3f, c.x, c.y) }; drawCandyRope(p2, u, false, false, 0f)
    drawCandyPin(pin, u, false); drawCandyPin(pin2, u, false); drawCandySweet(c, u * .45f, .3f, false)
    drawCandyStar(Offset(size.width * .26f, size.height * .55f), u * .35f, 0f)
    drawCandyCritter(Offset(size.width / 2, size.height * .70f), u, 0, 1f, 0f, 1f, Offset(0f, -1f), false)
}

private fun DrawScope.candyDemo(t: Float): Pair<Float, Offset> { val u = min(size.width / CandyRope.W, size.height / CandyRope.H); drawCandyWall(Look.dark, u, t); return u to Offset((size.width - u * CandyRope.W) / 2, (size.height - u * CandyRope.H) / 2) }

internal val CandyRopeGuide = arcadeGuide(
    GuidePage("Swipe to cut", "Swipe across a rope to cut it. The sweet swings and falls.", 3f) { t, _ ->
        val (u, o) = candyDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        
        val cut = t > 1.1f; val fall = if (cut) (t - 1.1f) else 0f; val sweet = at(5f, 6f + fall * fall * 6f)
        drawCandyCritter(at(5f, 12.2f), u, 0, if (fall > .5f) 1f else 0f, 0f, t, Offset(0f, -1f), Look.dark)
        val pin = at(5f, 2f); val p = Path().apply { moveTo(pin.x, pin.y); lineTo(pin.x, if (cut) pin.y + u * 1.6f else sweet.y) }; drawCandyRope(p, u, Look.dark, false, t)
        if (cut) { val q = Path().apply { moveTo(sweet.x, sweet.y - u * 1.2f); lineTo(sweet.x, sweet.y) }; drawCandyRope(q, u, Look.dark, false, t) }
        drawCandyPin(pin, u, Look.dark); if (sweet.y < at(0f, 11.6f).y) drawCandySweet(sweet, u * CandyRope.CANDY, fall, Look.dark)
        val k = matchEase(t, .5f, 1.2f); if (t < 1.4f) { val f = at(3f + 4f * k, 4.2f); drawLine(Color.White, at(3f, 4.2f), f, u * .14f, StrokeCap.Round, alpha = .8f); drawFinger(f, size.width * .16f, 1f, true) }
    },
    GuidePage("Feed the little one", "Drop the sweet into its mouth. It opens wide when the sweet comes close.", 3f) { t, _ ->
        val (u, o) = candyDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        
        val k = (t / 1.4f).coerceAtMost(1f); val eaten = t > 1.4f
        drawCandyCritter(at(5f, 10.5f), u, if (eaten) 2 else 0, if (k > .4f) 1f else 0f, t - 1.4f, t, Offset(0f, -1f), Look.dark)
        if (!eaten) drawCandySweet(at(5f, 4f + k * 6.5f), u * CandyRope.CANDY, k * 3f, Look.dark)
    },
    GuidePage("Pick up the stars", "Three stars hang on the way. Catch them all for three stars.", 3f) { t, _ ->
        val (u, o) = candyDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        
        val k = (t / 2.2f).coerceAtMost(1f); val path = listOf(at(2f, 3f), at(4f, 6f), at(6f, 8f), at(7f, 11f)); val idx = (k * 3).toInt().coerceAtMost(2); val f = k * 3 - idx; val pos = path[idx] + (path[idx + 1] - path[idx]) * f
        for (i in 1..3) if (k * 3 < i - .05f) drawCandyStar(path[i] + Offset(-u * .3f, -u * .4f), u * .45f, t + i)
        drawCandySweet(pos, u * CandyRope.CANDY, k * 4f, Look.dark)
    },
    GuidePage("Bubbles, puffs and spikes", "Bubbles carry the sweet up: tap to pop. Tap a cushion to blow. Keep off the spikes.", 3f) { t, _ ->
        val (u, o) = candyDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        
        val c = at(3.2f, 8f - min(2f, t) * 1.2f); drawCandySweet(c, u * CandyRope.CANDY, 0f, Look.dark); drawCandyBubble(c, u * CandyRope.BUBBLE, t)
        drawCandyCushion(at(5.6f, 6f), PI.toFloat(), u, if ((t % 1.5f) < .35f) .35f - (t % 1.5f) else 0f, t, Look.dark)
        drawCandySpikes(at(2f, 12f), at(8f, 12f), u, Look.dark)
    }
)
