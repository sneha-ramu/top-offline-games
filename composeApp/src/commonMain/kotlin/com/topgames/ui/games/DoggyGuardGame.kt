package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class DoggyView { val dust = Motes(160); val path = Path(); var time = 0f; var buzz = 0f; var shake = 0f; var joy = 0f; var ouch = 0f
    fun step(dt: Float) { time += dt; dust.step(dt); buzz -= dt; shake = max(0f, shake - dt * 2.5f); if (joy > 0f) joy += dt; if (ouch > 0f) ouch += dt } }

@Composable
internal fun DoggyGuardGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DoggyGuardBoard(game, state, store, endless) }
}

@Composable
private fun DoggyGuardBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DoggyState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var progress by remember(session) { mutableStateOf(saved ?: Doggy.new(level, endless, Random.nextInt(1, 1_000_000))) }
    val shape = remember(progress.level, progress.saved, progress.endless, progress.seed) { Doggy.shape(progress) }
    var run by remember(session) { mutableStateOf(DoggyRun(shape, progress.seed + progress.tries * 7)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { DoggyView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var phase by remember(session) { mutableIntStateOf(0) }; var hint by remember(session) { mutableStateOf(false) }; var usedHint by remember(session) { mutableStateOf(false) }
    var seconds by remember(session) { mutableIntStateOf(Doggy.HOLD.toInt()) }; var ink by remember(session) { mutableStateOf(1f) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun fresh(p: DoggyState) { progress = p; run = DoggyRun(Doggy.shape(p), p.seed + p.tries * 7); phase = 0; seconds = Doggy.HOLD.toInt(); ink = 1f; view.joy = 0f; view.ouch = 0f; view.dust.clear() }

    fun react() {
        for (e in run.events) when (e.event) {
            DoggyEvent.DRAWN -> { phase = 1; store.playClip("doggy_whoosh.wav", 0, .45f) }
            DoggyEvent.BEE -> if (view.buzz <= 0f) { view.buzz = .55f; store.playClip("doggy_buzz.wav", Random.nextInt(3), .35f) }
            DoggyEvent.BUZZ -> {}
            DoggyEvent.BOUNCE -> { store.playClip("doggy_tick.wav", Random.nextInt(4), .25f); view.dust.add(e.x, e.y, 0f, 0f, .12f, .25f, Color.White, 0f, .8f) }
            DoggyEvent.LAND -> store.playClip("arcade_bump.wav", -3, .4f)
            DoggyEvent.TICK -> {}
            DoggyEvent.STUNG -> { phase = 2; view.ouch = .01f; view.shake = 1f; store.playClip("doggy_yelp.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (endless) { finished = true; val n = progress.saved; store.updateVaultBestScore(game, n); scope.launch { delay(1500); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Ouch, a sting", "You kept $n " + (if (n == 1) "puppy" else "puppies") + " safe." + if (best > n) " Your best is $best." else "") } }
                else { shout("Ouch! Draw again"); scope.launch { delay(1700); fresh(progress.copy(tries = progress.tries + 1)) } } }
            DoggyEvent.SAFE -> { phase = 3; view.joy = .01f; store.playClip("doggy_bark.wav", 0, .7f); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val r = view.dust.rng; repeat(18) { val a = r.nextFloat() * 6.283f; view.dust.add(run.shape.dogX, run.shape.dogY - .6f, cos(a) * 3f, sin(a) * 3f - 2f, .1f, .9f, listOf(Color(0xFFFF7AA8), Color(0xFFFFD54A), Color(0xFF7AD8FF))[it % 3], 4f, 0f, kind = 1, spin = 300f) }
                if (endless) { shout("Safe! Here comes the next one"); scope.launch { delay(1700); fresh(progress.copy(saved = progress.saved + 1, tries = 0)); store.updateVaultBestScore(game, progress.saved) } }
                else { finished = true; val stars = min(if (usedHint) 2 else 3, Doggy.stars(run.length, run.shape)); shout("Safe and sound!"); scope.launch { delay(1500); store.recordVaultWin(game, 100 + stars * 50, "Puppy saved!", stars) } } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt); seconds = kotlin.math.ceil(run.left).toInt() }) { run.step(1f / Doggy.HZ) }

    val title = if (endless) "Puppies kept safe  ·  Best ${max(best, progress.saved)}" else "Level $level  ·  ${run.shape.name}"
    ArcadeTable(tall = .6f..0.72f, wide = .6f..0.9f,
        top = { m, wide -> GoalCard(m, if (wide) (if (endless) "Puppies kept safe" else "Level $level") else title,
            if (wide) when (phase) { 0 -> if (endless) "${progress.saved} safe" else "Draw"; 1 -> "Hold on"; 2 -> "Ouch!"; else -> "Safe!" }
            else when (phase) { 0 -> if (endless) "${progress.saved} safe, draw a line" else "Draw one line"; 1 -> "Hold on: $seconds s"; 2 -> "Ouch!"; else -> "Safe!" },
            if (phase == 0) ink else if (phase == 1) 1f - run.left / Doggy.HOLD else 1f, if (phase == 0) "${(ink * 100).toInt()}%" else "$seconds", if (phase == 0) "ink" else "seconds", low = phase == 0 && ink < .2f) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Draw again", ready = !finished && phase != 2) { store.playTap(); fresh(progress) } },
            { if (!endless) ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint) { store.playTap(); hint = !hint; if (hint) usedHint = true } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && phase == 0) }) }
    ) { wide ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A puppy under a beehive. Draw one line with your finger to shield it, then keep the bees off for ten seconds" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished || run.drawn) return@awaitEachGesture
                val u = min(size.width / Doggy.W, size.height / Doggy.H); val ox = (size.width - u * Doggy.W) / 2; val oy = (size.height - u * Doggy.H) / 2
                fun put(p: Offset) { if (run.draw((p.x - ox) / u, (p.y - oy) / u)) { ink = run.inkLeft / Doggy.INK; if (Random.nextInt(4) == 0) store.playClip("doggy_pen.wav", Random.nextInt(4), .2f) } }
                clock.go(); put(d.position); d.consume()
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                    if (c.position != c.previousPosition) put(c.position)
                    c.consume()
                    if (!c.pressed) break
                }
                if (!run.finish()) { run.ink.clear() } else react()
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawDoggyField(run, view, clock, dark, hint) }
            StartCard(clock, "Draw one line", "Keep the bees away", // On a short sideways board the card would hide a raised puppy; the goal card already says what to do.
            show = !finished && phase == 0 && run.ink.isEmpty() && !(wide && run.shape.dogY < Doggy.H * .75f), at = BiasAlignment(0f, if (run.shape.dogY < Doggy.H * .62f) .55f else -.25f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawDoggyField(r: DoggyRun, v: DoggyView, clock: GameClock, dark: Boolean, hint: Boolean) {
    val u = min(size.width / Doggy.W, size.height / Doggy.H); val ox = (size.width - u * Doggy.W) / 2; val oy = (size.height - u * Doggy.H) / 2
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time; val sh = if (v.shake > 0f) sin(t * 45f) * v.shake * u * .06f else 0f
    fun at(x: Float, y: Float) = Offset(ox + x * u + sh, oy + y * u)
    drawDoggyGarden(dark, u, oy, t)
    for (b in r.shape.blocks) drawDoggyBlock(b, ::at, u, dark, b.y > Doggy.GROUND)
    for ((hx, hy) in r.shape.hives) drawDoggyBranch(at(hx, hy), if (hx < Doggy.W / 2) ox - u * .5f else ox + (Doggy.W + .5f) * u, u, dark, t, v.path)
    for ((hx, hy) in r.shape.hives) drawDoggyHive(at(hx, hy), u, t, r.drawn && !r.over)
    val mood = when { v.ouch > 0f -> 3; v.joy > 0f -> 2; r.drawn -> 1; else -> 0 }
    drawDoggyPup(at(r.shape.dogX, r.shape.dogY), u * Doggy.DOG, mood, t, dark, v.path)
    if (hint && !r.drawn) { val p = r.shape.known; for (j in 1 until p.size) drawLine(Color.White, at(p[j - 1].first, p[j - 1].second), at(p[j].first, p[j].second), u * .1f, StrokeCap.Round, alpha = .45f + .2f * sin(t * 4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .25f, u * .2f))) }
    // The line: as drawn, then solid and falling.
    val ink = if (dark) Color(0xFFEDE6FF) else Color(0xFF2A2350); val core = if (dark) Color(0xFF9A8AF0) else Color(0xFF6A5AE0)
    v.path.rewind()
    if (!r.drawn) { r.ink.forEachIndexed { i, (x, y) -> val p = at(x, y); if (i == 0) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) } }
    else { val a = r.pangle + (r.angle - r.pangle) * k; val cx = r.pcx + (r.cx - r.pcx) * k; val cy = r.pcy + (r.cy - r.pcy) * k; for (i in r.local.indices) { val (x, y) = r.world(i, a, cx, cy); val p = at(x, y); if (i == 0) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) } }
    if (r.ink.size == 1 && !r.drawn) { val p = at(r.ink[0].first, r.ink[0].second); drawCircle(ink, u * Doggy.LINE, p) }
    drawPath(v.path, Color.Black, style = Stroke(u * Doggy.LINE * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .15f)
    drawPath(v.path, ink, style = Stroke(u * Doggy.LINE * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(v.path, core, style = Stroke(u * Doggy.LINE * .7f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .8f)
    for (b in r.bees) { val x = b.px + (b.x - b.px) * k; val y = b.py + (b.y - b.py) * k; drawDoggyBee(at(x, y), u * Doggy.BEE, if (b.vx < 0) -1f else 1f, t * 40f + x, dark) }
    v.dust.each { m -> val c = at(m.x, m.y); if (m.kind == 1) rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u * .5f), Size(m.r * 2 * u, m.r * u), alpha = 1f - m.k) } else drawCircle(m.color, m.r * u, c, style = Stroke(u * .04f), alpha = (1f - m.k) * .7f) }
}

private fun DrawScope.drawDoggyGarden(dark: Boolean, u: Float, oy: Float, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2A2660), Color(0xFF5A3F7E), Color(0xFF7E5A80)) else listOf(Color(0xFF8ED2F5), Color(0xFFC8ECFA), Color(0xFFFFF4DA))))
    if (dark) { for (i in 0 until 30) drawCircle(Color.White, u * (.03f + .04f * scatter(i, 3)), Offset(scatter(i, 4) * w, scatter(i, 5) * h * .5f), alpha = .3f + .4f * scatter(i, 6)); drawCircle(Color(0xFFFFF2C8), u * .8f, Offset(w * .8f, oy + u * 1.6f)) }
    else { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFE07A).copy(alpha = 0f)), Offset(w * .15f, oy + u * 1.4f), u * 2.4f), u * 2.4f, Offset(w * .15f, oy + u * 1.4f)); drawCircle(Color(0xFFFFF0A8), u * .8f, Offset(w * .15f, oy + u * 1.4f)) }
    for (i in 0 until 3) drawPuffCloud(Offset(((scatter(i, 7) * w + t * u * .15f * (i + 1)) % (w + u * 4)) - u * 2, oy + u * (2.2f + i * 1.3f)), u * (.6f + .2f * i), if (dark) Color(0xFF8A7AB8).copy(alpha = .35f) else Color.White.copy(alpha = .85f))
    // A hedge and a fence far behind the grass.
    val g = oy + Doggy.GROUND * u
    for (i in 0..12) { val x = w * i / 12f; drawCircle(if (dark) Color(0xFF2E4A4A) else Color(0xFF8CCB7A), u * (.9f + .3f * scatter(i, 8)), Offset(x, g - u * 1.2f)) }
    for (i in 0..14) { val x = w * i / 14f; drawRoundRect(if (dark) Color(0xFF6A5A7A) else Color(0xFFFFFFFF), Offset(x - u * .1f, g - u * 1.4f), Size(u * .2f, u * 1.4f), CornerRadius(u * .08f), alpha = if (dark) .6f else .85f) }
    drawRect(if (dark) Color(0xFF6A5A7A) else Color.White, Offset(0f, g - u * 1.05f), Size(w, u * .12f), alpha = if (dark) .6f else .85f)
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3A6A4A), Color(0xFF24442E)) else listOf(Color(0xFF8AD86A), Color(0xFF5AAE4A)), g, h), Offset(0f, g), Size(w, h - g))
    for (i in 0 until 40) { val x = scatter(i, 9) * w; val y = g + u * .1f + scatter(i, 10) * (h - g - u * .2f); drawLine(if (dark) Color(0xFF4A8A5A) else Color(0xFF4A9A3A), Offset(x, y), Offset(x + u * .06f, y - u * .2f), u * .05f, StrokeCap.Round, alpha = .7f) }
    for (i in 0 until 6) { val c = Offset(scatter(i, 11) * w, g + u * (.4f + .6f * scatter(i, 12))); for (j in 0 until 5) { val a = j * 1.2566f; drawCircle(if (dark) Color(0xFFD8C8F0) else Color.White, u * .07f, c + Offset(cos(a) * u * .08f, sin(a) * u * .08f)) }; drawCircle(Color(0xFFFFD54A), u * .05f, c) }
}

/** Ground and walls look like earth and garden stone; ledges like planks of wood. */
private fun DrawScope.drawDoggyBlock(b: DoggyBlock, at: (Float, Float) -> Offset, u: Float, dark: Boolean, ground: Boolean) {
    if (ground) return
    val c = at(b.x, b.y); val plank = b.h < .8f
    rotate(b.turn * 57.2958f, c) {
        val tl = c - Offset(b.w * u / 2, b.h * u / 2); val s = Size(b.w * u, b.h * u)
        if (plank) { val wood = if (dark) Color(0xFF8A6A4A) else Color(0xFFC8925A)
            drawRoundRect(Color.Black, tl + Offset(0f, u * .1f), s, CornerRadius(u * .12f), alpha = .2f)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(wood, Color.White, .2f), wood, lerp(wood, Color.Black, .25f)), tl.y, tl.y + s.height), tl, s, CornerRadius(u * .12f))
            for (j in 1..2) drawLine(lerp(wood, Color.Black, .3f), tl + Offset(u * .2f, s.height * j / 3f), tl + Offset(s.width - u * .2f, s.height * j / 3f + u * .02f), u * .03f, alpha = .5f)
            for (x in listOf(.08f, .92f)) drawCircle(Color(0xFF5A4A3A), u * .05f, tl + Offset(s.width * x, s.height / 2))
        } else { val stone = if (dark) Color(0xFF6A6488) else Color(0xFFB8A890); val earth = if (dark) Color(0xFF4A3A3A) else Color(0xFF9A6A44)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(earth, Color.White, .1f), earth, lerp(earth, Color.Black, .2f)), tl.y, tl.y + s.height), tl, s, CornerRadius(u * .18f))
            var y = tl.y + u * .45f; var row = 0; while (y < tl.y + s.height - u * .3f) { var x = tl.x + (if (row % 2 == 0) u * .1f else u * .5f); while (x < tl.x + s.width - u * .3f) { val bw = min(u * .8f, tl.x + s.width - u * .1f - x); drawRoundRect(lerp(stone, Color.Black, .08f * (row % 2)), Offset(x, y), Size(bw - u * .08f, u * .42f), CornerRadius(u * .1f), alpha = .55f); x += u * .8f }; y += u * .5f; row++ }
            drawRoundRect(if (dark) Color(0xFF3A7A4A) else Color(0xFF6ACB5A), tl - Offset(u * .04f, u * .08f), Size(s.width + u * .08f, u * .3f), CornerRadius(u * .14f)) }
    }
}

/** The branch a hive hangs from, reaching in from the side of the garden. */
private fun DrawScope.drawDoggyBranch(hive: Offset, edge: Float, u: Float, dark: Boolean, t: Float, p: Path) {
    val y = hive.y - u * 1.6f; val bark = if (dark) Color(0xFF5A4A5A) else Color(0xFF8A5A3A); val leaf = if (dark) Color(0xFF2E5A4A) else Color(0xFF5DB85A); val dir = if (edge < hive.x) 1f else -1f
    p.rewind(); p.moveTo(edge, y - u * .7f); p.quadraticTo((edge + hive.x) / 2, y + u * .25f, hive.x + dir * u * .6f, y - u * .05f)
    drawPath(p, Color.Black, style = Stroke(u * .42f, cap = StrokeCap.Round), alpha = .12f); drawPath(p, bark, style = Stroke(u * .34f, cap = StrokeCap.Round)); drawPath(p, lerp(bark, Color.White, .25f), style = Stroke(u * .08f, cap = StrokeCap.Round), alpha = .5f)
    val n = (kotlin.math.abs(hive.x - edge) / (u * .9f)).toInt().coerceAtLeast(2)
    for (j in 0..n) { val k = j / n.toFloat(); val x = edge + (hive.x + dir * u * .6f - edge) * k; val yy = y - u * .7f * (1 - k) * (1 - k) + u * .1f * k; val sway = sin(t * 1.2f + j) * u * .05f
        for (q in 0..2) { val a = -1.2f + q * 1.2f + scatter(j, q) * .5f; drawOval(lerp(leaf, Color.White, .1f * q), Offset(x + cos(a) * u * .45f - u * .32f + sway, yy - u * .35f + sin(a) * u * .3f - u * .15f), Size(u * .64f, u * .4f)) } }
}

private fun DrawScope.drawDoggyHive(c: Offset, u: Float, t: Float, busy: Boolean) {
    val sway = sin(t * 1.5f) * 3f * (if (busy) 2f else 1f)
    drawLine(Color(0xFF6A4A2A), c - Offset(0f, u * 1.6f), c - Offset(0f, u * .55f), u * .06f)
    rotate(sway, c - Offset(0f, u * 1.6f)) {
        val bands = listOf(.36f, .5f, .58f, .54f, .42f); for ((j, wd) in bands.withIndex()) { val y = c.y - u * .55f + j * u * .24f; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD86A), Color(0xFFE8A030)), y, y + u * .26f), Offset(c.x - wd * u, y), Size(wd * 2 * u, u * .28f), CornerRadius(u * .14f)); drawLine(Color(0xFFB87818), Offset(c.x - wd * u * .9f, y + u * .26f), Offset(c.x + wd * u * .9f, y + u * .26f), u * .03f, alpha = .6f) }
        drawOval(Color(0xFF4A2A10), Offset(c.x - u * .14f, c.y + u * .12f), Size(u * .28f, u * .2f))
        drawOval(Color.White, Offset(c.x - u * .4f, c.y - u * .45f), Size(u * .25f, u * .12f), alpha = .4f)
    }
}

/** A round little puppy sitting up: [mood] 0 calm, 1 worried, 2 happy, 3 stung. */
internal fun DrawScope.drawDoggyPup(c: Offset, r: Float, mood: Int, t: Float, dark: Boolean, p: Path) {
    val fur = Color(0xFFF2B26A); val cream = Color(0xFFFFF0DC); val deep = Color(0xFFC8783A)
    val bob = if (mood == 2) sin(t * 12f) * r * .06f else if (mood == 1) sin(t * 30f) * r * .02f else 0f
    drawOval(Color.Black, Offset(c.x - r * 1.0f, c.y + r * .85f), Size(r * 2f, r * .35f), alpha = .18f)
    // Tail, wagging when happy.
    val wag = sin(t * (if (mood == 2) 22f else 4f)) * (if (mood == 3) 0f else 1f)
    p.rewind(); p.moveTo(c.x + r * .6f, c.y + r * .55f); p.quadraticTo(c.x + r * 1.2f, c.y + r * .4f, c.x + r * (1.0f + .2f * wag), c.y - r * .1f); drawPath(p, deep, style = Stroke(r * .2f, cap = StrokeCap.Round))
    // Body and front paws.
    drawOval(Brush.verticalGradient(listOf(fur, deep), c.y, c.y + r), Offset(c.x - r * .75f, c.y + r * .05f), Size(r * 1.5f, r * .9f))
    drawOval(cream, Offset(c.x - r * .35f, c.y + r * .2f), Size(r * .7f, r * .65f))
    for (s in listOf(-1f, 1f)) drawOval(cream, Offset(c.x + s * r * .32f - r * .18f, c.y + r * .75f), Size(r * .36f, r * .22f))
    // Head.
    val h = c + Offset(0f, -r * .35f + bob); val hr = r * .62f
    for (s in listOf(-1f, 1f)) { p.rewind(); p.moveTo(h.x + s * hr * .45f, h.y - hr * .7f); p.lineTo(h.x + s * hr * 1.0f, h.y - hr * 1.25f + (if (mood == 1) hr * .5f else 0f)); p.lineTo(h.x + s * hr * .95f, h.y - hr * .25f); p.close(); drawPath(p, deep); }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(fur, Color.White, .2f), fur, deep), h - Offset(hr * .3f, hr * .35f), hr * 1.5f), hr, h)
    drawOval(cream, Offset(h.x - hr * .55f, h.y - hr * .05f), Size(hr * 1.1f, hr * .9f))
    // Face.
    val ey = h.y - hr * .12f
    for (s in listOf(-1f, 1f)) { val e = Offset(h.x + s * hr * .38f, ey)
        when (mood) { 2 -> drawArc(Color(0xFF2A1A10), 200f, 140f, false, e - Offset(hr * .14f, hr * .08f), Size(hr * .28f, hr * .22f), style = Stroke(hr * .07f, cap = StrokeCap.Round))
            3 -> { drawLine(Color(0xFF2A1A10), e - Offset(hr * .12f, hr * .08f), e + Offset(hr * .12f, hr * .08f), hr * .07f, StrokeCap.Round); drawLine(Color(0xFF2A1A10), e + Offset(-hr * .12f, hr * .08f), e + Offset(hr * .12f, -hr * .08f), hr * .07f, StrokeCap.Round) }
            else -> { drawCircle(Color(0xFF2A1A10), hr * (if (mood == 1) .16f else .13f), e); drawCircle(Color.White, hr * .05f, e - Offset(hr * .04f, hr * .05f)) } } }
    drawOval(Color(0xFF2A1A10), Offset(h.x - hr * .13f, h.y + hr * .12f), Size(hr * .26f, hr * .18f))
    if (mood == 2) { drawOval(Color(0xFFFF7A8A), Offset(h.x - hr * .12f, h.y + hr * .34f), Size(hr * .24f, hr * .3f)) }
    else if (mood == 1) drawArc(Color(0xFF2A1A10), 200f, 140f, false, Offset(h.x - hr * .16f, h.y + hr * .38f), Size(hr * .32f, hr * .2f), style = Stroke(hr * .05f, cap = StrokeCap.Round))
    else drawArc(Color(0xFF2A1A10), 20f, 140f, false, Offset(h.x - hr * .18f, h.y + hr * .22f), Size(hr * .36f, hr * .2f), style = Stroke(hr * .05f, cap = StrokeCap.Round))
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFFF9AA8), hr * .12f, Offset(h.x + s * hr * .62f, h.y + hr * .2f), alpha = .6f)
    if (mood == 3) { drawCircle(Color(0xFFFF6A6A), hr * .2f, h + Offset(hr * .5f, -hr * .6f), alpha = .8f); for (j in 0 until 3) { val a = t * 3f + j * 2.09f; drawCircle(Color(0xFFFFE07A), hr * .08f, h + Offset(cos(a) * hr * 1.1f, -hr * 1.1f + sin(a) * hr * .25f)) } }
    if (mood == 1) drawOval(Color(0xFF8ACCF5), Offset(h.x + hr * .75f, h.y - hr * .5f), Size(hr * .16f, hr * .26f), alpha = .8f)
}

internal fun DrawScope.drawDoggyBee(c: Offset, r: Float, face: Float, beat: Float, dark: Boolean) {
    val flap = sin(beat) * .5f + .5f
    for (s in listOf(-.25f, .25f)) drawOval(Color.White, Offset(c.x + s * r * 2f - r * .45f, c.y - r * (1.1f + .5f * flap)), Size(r * .9f, r * (.9f + .4f * flap)), alpha = .75f)
    drawOval(Color(0xFFFFC82A), Offset(c.x - r * 1.2f, c.y - r * .85f), Size(r * 2.4f, r * 1.7f))
    for (j in listOf(-.3f, .3f)) drawRect(Color(0xFF2A1A10), Offset(c.x + j * r * 1.4f - r * .18f, c.y - r * .8f), Size(r * .36f, r * 1.6f))
    drawCircle(Color(0xFF2A1A10), r * .55f, c + Offset(face * r * 1.05f, 0f))
    drawCircle(Color.White, r * .16f, c + Offset(face * r * 1.2f, -r * .12f))
    drawLine(Color(0xFF2A1A10), c + Offset(-face * r * 1.1f, 0f), c + Offset(-face * r * 1.5f, r * .1f), r * .2f, StrokeCap.Round)
}

// ==================== COVER AND GUIDE ====================

internal val DoggyGuardCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w, h) / 5.5f; val p = Path(); val c = Offset(w / 2, h * .72f)
    drawRoundRect(Color(0xFF8AD86A), Offset(w * .08f, c.y + u * .7f), Size(w * .84f, u * .5f), CornerRadius(u * .25f))
    drawDoggyPup(c, u * .75f, 1, 0f, false, p)
    p.rewind(); for (j in 0..18) { val a = 3.1416f * j / 18f; val q = Offset(c.x + cos(a) * u * 1.6f, c.y + u * .7f - sin(a) * u * 1.75f); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
    drawPath(p, Color(0xFF2A2350), style = Stroke(u * .2f, cap = StrokeCap.Round)); drawPath(p, Color(0xFF6A5AE0), style = Stroke(u * .07f, cap = StrokeCap.Round))
    drawDoggyHive(Offset(w * .78f, h * .2f), u * .7f, 0f, false)
    for ((x, y) in listOf(.3f to .22f, .45f to .3f, .62f to .38f, .25f to .45f)) drawDoggyBee(Offset(w * x, h * y), u * .14f, 1f, x * 20f, false)
}

private fun DrawScope.doggyDemo(t: Float): Pair<Float, Offset> { val u = min(size.width / Doggy.W, size.height / Doggy.H); val oy = (size.height - u * Doggy.H) / 2; drawDoggyGarden(Look.dark, u, oy, t); return u to Offset((size.width - u * Doggy.W) / 2, oy) }

internal val DoggyGuardGuide = arcadeGuide(
    GuidePage("Draw one line", "Draw with one finger. When you lift it, the line turns solid and drops with gravity.", 3f) { t, _ ->
        val (u, o) = doggyDemo(t); val p = Path(); val dog = o + Offset(5f * u, (Doggy.GROUND - Doggy.DOG) * u); drawDoggyPup(dog, u * Doggy.DOG, 0, t, Look.dark, p)
        val n = (min(1f, t / 1.6f) * 18).toInt(); p.rewind(); for (j in 0..n) { val a = 3.1416f * (1f - j / 18f); val q = o + Offset((5f + cos(a) * 1.7f) * u, (Doggy.GROUND - .13f - sin(a) * 1.7f) * u); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        drawPath(p, Color(0xFF2A2350), style = Stroke(u * .26f, cap = StrokeCap.Round)); if (t < 1.7f) { val a = 3.1416f * (1f - n / 18f); drawFinger(o + Offset((5f + cos(a) * 1.7f) * u, (Doggy.GROUND - sin(a) * 1.7f) * u), size.width * .16f, 1f, true) }
    },
    GuidePage("Keep the bees off", "The bees fly at the puppy and bounce off your line. Hold out for ten seconds.", 3f) { t, _ ->
        val (u, o) = doggyDemo(t); val p = Path(); val dog = o + Offset(5f * u, (Doggy.GROUND - Doggy.DOG) * u); drawDoggyPup(dog, u * Doggy.DOG, 1, t, Look.dark, p)
        p.rewind(); for (j in 0..18) { val a = 3.1416f * j / 18f; val q = o + Offset((5f + cos(a) * 1.7f) * u, (Doggy.GROUND - .13f - sin(a) * 1.7f) * u); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, Color(0xFF2A2350), style = Stroke(u * .26f, cap = StrokeCap.Round))
        for (j in 0 until 6) { val a = t * 1.6f + j * 1.05f; drawDoggyBee(dog + Offset(cos(a) * u * 2.4f, -u * 1.2f + sin(a) * u * 1.3f), u * .17f, if (sin(a) > 0) -1f else 1f, t * 40f + j, Look.dark) }
    },
    GuidePage("Short lines, more stars", "Every level can be saved. A short, neat line earns three stars.", 3f) { t, _ ->
        val (u, o) = doggyDemo(t); val p = Path(); val dog = o + Offset(5f * u, (Doggy.GROUND - Doggy.DOG) * u); drawDoggyPup(dog, u * Doggy.DOG, 2, t, Look.dark, p)
        p.rewind(); for (j in 0..18) { val a = 3.1416f * j / 18f; val q = o + Offset((5f + cos(a) * 1.5f) * u, (Doggy.GROUND - .13f - sin(a) * 1.6f) * u); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, Color(0xFF2A2350), style = Stroke(u * .26f, cap = StrokeCap.Round))
    },
    GuidePage("Stuck? Ask for a hint", "Hint shows a line that works, for at most two stars. Endless brings puppy after puppy.", 3f) { t, _ ->
        val (u, o) = doggyDemo(t); val p = Path(); val dog = o + Offset(5f * u, (Doggy.GROUND - Doggy.DOG) * u); drawDoggyPup(dog, u * Doggy.DOG, 0, t, Look.dark, p)
        for (j in 1..18) { val a0 = 3.1416f * (j - 1) / 18f; val a1 = 3.1416f * j / 18f; drawLine(Color.White, o + Offset((5f + cos(a0) * 1.7f) * u, (Doggy.GROUND - .13f - sin(a0) * 1.7f) * u), o + Offset((5f + cos(a1) * 1.7f) * u, (Doggy.GROUND - .13f - sin(a1) * 1.7f) * u), u * .12f, StrokeCap.Round, alpha = .5f + .3f * sin(t * 4f)) }
    }
)
