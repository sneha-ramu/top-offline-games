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
import androidx.compose.material.icons.rounded.WaterDrop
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class GlassView { val dust = Motes(140); val path = Path(); var time = 0f; var shake = 0f; var joy = 0f; var sad = 0f; var lemon = 0f; var level = 0f; var plink = 0f
    fun step(dt: Float, target: Float) { time += dt; dust.step(dt); shake = max(0f, shake - dt * 2.5f); if (joy > 0f) { joy += dt; lemon = min(1f, lemon + dt * 2.2f) }; if (sad > 0f) sad += dt; level += (target - level) * min(1f, dt * 5f); plink -= dt } }

@Composable
internal fun GlassFillGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GlassFillBoard(game, state, store, endless) }
}

@Composable
private fun GlassFillBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<GlassFillState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var progress by remember(session) { mutableStateOf(saved ?: GlassFill.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var run by remember(session) { mutableStateOf(GlassRun(GlassFill.level(progress), progress.seed + progress.tries * 7)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { GlassView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var phase by remember(session) { mutableIntStateOf(0) }; var hint by remember(session) { mutableStateOf(false) }; var usedHint by remember(session) { mutableStateOf(false) }
    var ink by remember(session) { mutableStateOf(1f) }; var fill by remember(session) { mutableStateOf(0f) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var round by remember(session) { mutableIntStateOf(0) }
    val sparks = remember(session) { Sparks() }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }
    fun fresh(p: GlassFillState) { progress = p; run = GlassRun(GlassFill.level(p), p.seed + p.tries * 7); phase = 0; ink = 1f; fill = 0f; view.joy = 0f; view.sad = 0f; view.lemon = 0f; view.level = 0f; view.dust.clear(); round++ }

    fun react(size: Size) {
        val u = min(size.width / GlassFill.W, size.height / GlassFill.H); val ox = (size.width - u * GlassFill.W) / 2; val oy = (size.height - u * GlassFill.H) / 2
        for (e in run.events) when (e.event) {
            GlassEvent.POUR -> { phase = 1; store.playClip("liquid_pour_start.wav", 0, .55f) }
            GlassEvent.HIT -> store.playClip("glass_drip.wav", Random.nextInt(-2, 5), .22f)
            GlassEvent.IN -> if (view.plink <= 0f) { view.plink = .18f; store.playClip("glass_drip.wav", (e.count / 6).coerceAtMost(12), .32f) }
            GlassEvent.FULL -> { store.playClip("glass_clink_chime.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val c = Offset(ox + e.x * u, oy + (run.level.cup.bottom - run.level.cup.markHeight(GlassFill.R)) * u); sparks.burst(c, Color(0xFFFFE27A), u, 14, 1.2f); sparks.say("To the mark!", c - Offset(0f, u * 1.2f), Color(0xFFFFE27A)) }
            GlassEvent.DONE -> { phase = 3; view.joy = .01f; store.playClip("glass_splash.wav", 2, .5f); store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val c = Offset(ox + run.level.cup.x * u, oy + (run.level.cup.bottom - run.level.cup.tall) * u); sparks.burst(c, Color(0xFF7AD8FF), u, 18, 1.4f); sparks.burst(c, Color(0xFFFFE27A), u, 12, 1.2f)
                if (endless) { val n = progress.filled + 1; store.updateVaultBestScore(game, n); shout("Full! Here comes the next glass"); scope.launch { delay(1900); fresh(progress.copy(filled = n, tries = 0)) } }
                else { finished = true; val stars = min(if (usedHint) 2 else 3, GlassFill.stars(run.length, run.level)); shout(if (stars == 3) "Perfect pour!" else "Glass filled!"); scope.launch { delay(1500); store.recordVaultWin(game, 100 + stars * 50, "Glass filled!", stars) } } }
            GlassEvent.SHORT -> { phase = 2; view.sad = .01f; view.shake = .6f; store.playClip("glass_drip.wav", -8, .5f)
                if (endless) { finished = true; val n = progress.filled; store.updateVaultBestScore(game, n); scope.launch { delay(1500); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Not quite full", "You filled $n " + (if (n == 1) "glass" else "glasses") + "." + if (best > n) " Your best is $best." else "") } }
                else { shout("Not quite! Draw again"); scope.launch { delay(1900); fresh(progress.copy(tries = progress.tries + 1)) } } }
        }
        run.events.clear()
    }
    var board by remember { mutableStateOf(Size.Zero) }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(board); view.step(dt, run.inGlass.toFloat()); fill = run.inGlass / run.level.cup.need.toFloat() }) { run.step(1f / GlassFill.HZ) }

    val lv = run.level
    ArcadeTable(tall = .6f..0.72f, wide = .6f..0.9f,
        top = { m, wide -> GoalCard(m, if (endless) "Glasses filled  ·  Best ${max(best, progress.filled)}" else "Level $level  ·  ${lv.name}",
            when (phase) { 0 -> if (wide) "Draw" else "Draw one line"; 1 -> "Filling ${(fill.coerceAtMost(1f) * 100).toInt()}%"; 2 -> "Not quite"; else -> "Full!" },
            if (phase == 0) ink else fill.coerceIn(0f, 1f), if (phase == 0) "${(ink * 100).toInt()}%" else "${(fill.coerceAtMost(1f) * 100).toInt()}", if (phase == 0) "ink" else "full", low = phase == 0 && ink < .2f) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Draw again", ready = !finished && phase != 2 && phase != 3) { store.playTap(); fresh(progress) } },
            { if (!endless) ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint) { store.playTap(); hint = !hint; if (hint) usedHint = true } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && phase == 0) }) }
    ) { _ ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A tap above a glass. Draw one line with your finger to lead the water into the glass, up to the mark" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished || run.drawn) return@awaitEachGesture
                val u = min(size.width / GlassFill.W, size.height / GlassFill.H); val ox = (size.width - u * GlassFill.W) / 2; val oy = (size.height - u * GlassFill.H) / 2
                fun put(p: Offset) { if (run.draw((p.x - ox) / u, (p.y - oy) / u)) { ink = run.inkLeft / run.inkMax; if (Random.nextInt(4) == 0) store.playClip("doggy_pen.wav", Random.nextInt(4), .18f) } }
                clock.go(); put(d.position); d.consume()
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; put(c.position); c.consume() }
                if (!run.finish()) run.ink.clear()
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { board = size; clock.frame; drawGlassScene(run, view, clock, dark, hint) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Glass ${progress.filled + 1}: fill it to the mark" else "Draw a line to lead the water into the glass", "$level/$endless/${progress.filled}", gone = run.ink.isNotEmpty(), icon = Icons.Rounded.WaterDrop)
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawGlassScene(r: GlassRun, v: GlassView, clock: GameClock, dark: Boolean, hint: Boolean) {
    val u = min(size.width / GlassFill.W, size.height / GlassFill.H); val ox = (size.width - u * GlassFill.W) / 2; val oy = (size.height - u * GlassFill.H) / 2
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time; val sh = if (v.shake > 0f) sin(t * 40f) * v.shake * u * .05f else 0f
    fun at(x: Float, y: Float) = Offset(ox + x * u + sh, oy + y * u)
    drawGlassKitchen(dark, u, ox, oy, t, v)
    for (b in r.level.blocks) drawGlassShelf(b, ::at, u, dark)
    val lv = r.level; val cup = lv.cup
    drawGlassBack(cup, ::at, u, dark)
    // Water already in the glass, drawn as one body with a moving surface.
    val inside = v.level.coerceAtLeast(0f)
    if (inside > .5f) { val each = (2 * GlassFill.R) * (2 * GlassFill.R) * .80f; var h = 0f; var area = 0f; while (area < inside * each && h < cup.tall) { area += (cup.base + (cup.mouth - cup.base) * h / cup.tall) * .02f; h += .02f }
        drawGlassWaterBody(cup, min(h, cup.tall - .05f), ::at, u, t, dark, r.inGlass >= cup.need) }
    // The drops, drawn in layers so touching drops melt into one body of water: an outline, the body over it
    // (hiding the inner outlines), a lighter core and a few glints.
    val rim = if (dark) Color(0xFF1E5FA8) else Color(0xFF1F74C4); val deep = if (dark) Color(0xFF3A8EDB) else Color(0xFF3B9BEB); val shine = if (dark) Color(0xFF6FB8F2) else Color(0xFF7CC4F8)
    val ru = GlassFill.R * u
    for (pass in 0..3) for (i in 0 until r.count) { if (!r.alive[i]) continue; val x = r.px[i] + (r.xs[i] - r.px[i]) * k; val y = r.py[i] + (r.ys[i] - r.py[i]) * k; val c = at(x, y)
        when (pass) { 0 -> drawCircle(rim, ru * 2.3f, c); 1 -> drawCircle(deep, ru * 2.0f, c); 2 -> drawCircle(shine, ru * 1.05f, c - Offset(ru * .45f, ru * .6f), alpha = .55f); else -> if (i % 4 == 0) drawCircle(Color.White, ru * .3f, c - Offset(ru * .7f, ru * .8f), alpha = .7f) } }
    drawGlassFront(cup, ::at, u, dark, t, r.inGlass >= cup.need, v.lemon)
    drawGlassTap(at(lv.tapX, lv.tapY), u, dark, r.drawn && !r.over, t, oy)
    if (hint && !r.drawn) { val p = lv.known; for (j in 1 until p.size) drawLine(Color.White, at(p[j - 1].first, p[j - 1].second), at(p[j].first, p[j].second), u * .12f, StrokeCap.Round, alpha = .45f + .2f * sin(t * 4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .28f, u * .2f))) }
    // The line: a glossy marker stroke.
    val ink = if (dark) Color(0xFFF2E9FF) else Color(0xFF243A63); val core = if (dark) Color(0xFFB9A6FF) else Color(0xFF5C8DF0)
    v.path.rewind(); r.ink.forEachIndexed { i, (x, y) -> val p = at(x, y); if (i == 0) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) }
    if (r.ink.size == 1) drawCircle(ink, u * GlassFill.LINE, at(r.ink[0].first, r.ink[0].second))
    drawPath(v.path, Color.Black, style = Stroke(u * GlassFill.LINE * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .16f)
    drawPath(v.path, ink, style = Stroke(u * GlassFill.LINE * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(v.path, core, style = Stroke(u * GlassFill.LINE * .7f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .85f)
    if (!r.drawn && r.ink.isNotEmpty()) { val p = at(r.ink.last().first, r.ink.last().second); drawCircle(SafeBrush.radialGradient(listOf(core.copy(alpha = .55f), Color.Transparent), p, u * .7f), u * .7f, p) }
    v.dust.each { m -> drawCircle(m.color, m.r * u, at(m.x, m.y), alpha = (1f - m.k) * .8f) }
}

/** A tiled kitchen wall with a sunny window, a wooden counter, and dust that drifts in the light. */
private fun DrawScope.drawGlassKitchen(dark: Boolean, u: Float, ox: Float, oy: Float, t: Float, v: GlassView) {
    val w = size.width; val h = size.height; val floor = oy + GlassFill.FLOOR * u
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF20304A), Color(0xFF2B3D5C)) else listOf(Color(0xFFEAF4F6), Color(0xFFD5E9EE)), 0f, floor))
    // The window, upper corner, with sky and a cloud or the moon.
    val win = Offset(w * .62f, oy + u * .8f); val ws = Size(u * 3.0f, u * 3.4f)
    drawRoundRect(Color.Black.copy(alpha = .12f), win + Offset(u * .1f, u * .14f), ws, CornerRadius(u * .2f))
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0F1838), Color(0xFF34407A)) else listOf(Color(0xFF7CC8F2), Color(0xFFCDEFFF)), win.y, win.y + ws.height), win, ws, CornerRadius(u * .2f))
    if (dark) { drawCircle(Color(0xFFFFF4D2), u * .38f, win + Offset(ws.width * .68f, ws.height * .3f)); for (i in 0 until 7) drawCircle(Color.White, u * .03f, win + Offset(ws.width * scatter(i, 21), ws.height * scatter(i, 22) * .8f), alpha = .7f) }
    else drawPuffCloud(win + Offset(((t * u * .12f) % (ws.width + u * 2)) - u * .6f, ws.height * .35f), u * .3f, Color.White.copy(alpha = .9f))
    val frame = if (dark) Color(0xFF5B6A8F) else Color.White
    drawRoundRect(frame, win, ws, CornerRadius(u * .2f), style = Stroke(u * .16f)); drawLine(frame, win + Offset(ws.width / 2, 0f), win + Offset(ws.width / 2, ws.height), u * .1f); drawLine(frame, win + Offset(0f, ws.height / 2), win + Offset(ws.width, ws.height / 2), u * .1f)
    // Wall tiles.
    val tw = u * 1.25f; val th = u * .62f; var y = 0f; var row = 0; val line = if (dark) Color(0xFF16223A) else Color(0xFFBFD8DE)
    while (y < floor) { drawLine(line, Offset(0f, y), Offset(w, y), u * .035f); var x = if (row % 2 == 0) 0f else tw / 2; while (x < w) { if (!(x > win.x && x < win.x + ws.width && y > win.y && y < win.y + ws.height)) drawLine(line, Offset(x, y), Offset(x, min(floor, y + th)), u * .035f); x += tw }; y += th; row++ }
    drawRoundRect(frame, win, ws, CornerRadius(u * .2f), style = Stroke(u * .16f))
    // The slanting beam of light with drifting dust.
    val beam = Path().apply { moveTo(win.x, win.y); lineTo(win.x + ws.width, win.y); lineTo(win.x - u * 2f, floor); lineTo(win.x - u * 6f, floor); close() }
    drawPath(beam, Brush.verticalGradient(listOf(Color(0xFFFFF4CC).copy(alpha = (if (dark) .07f else .22f) * (.85f + .15f * sin(t * .6f))), Color.Transparent), win.y, floor))
    for (i in 0 until 14) { val f = (scatter(i, 31) + t * .025f * (1 + scatter(i, 32))) % 1f; val p = Offset(win.x - u * 4f * f + u * (scatter(i, 33) - .5f) * 2.4f, win.y + (floor - win.y) * f + sin(t * .8f + i) * u * .15f); drawCircle(Color.White, u * (.025f + .025f * scatter(i, 34)), p, alpha = (if (dark) .25f else .55f) * sin(f * PI.toFloat())) }
    // The counter.
    val wood = if (dark) MatchWood.Walnut else MatchWood.Maple
    drawRect(Brush.verticalGradient(listOf(wood.light, wood.body), floor, floor + u * .3f), Offset(0f, floor), Size(w, u * .3f))
    drawRect(Brush.verticalGradient(listOf(wood.body, lerp(wood.deep, Color.Black, .2f)), floor + u * .3f, h), Offset(0f, floor + u * .3f), Size(w, h - floor - u * .3f))
    drawLine(Color.White.copy(alpha = .4f), Offset(0f, floor + u * .02f), Offset(w, floor + u * .02f), u * .04f)
    for (i in 0 until 6) drawLine(wood.deep.copy(alpha = .35f), Offset(w * scatter(i, 41), floor + u * .5f + i * u * .18f), Offset(w * scatter(i, 41) + u * 2f, floor + u * .52f + i * u * .18f), u * .025f)
}

/** Shelves and slanted boards: painted wood with brackets. */
private fun DrawScope.drawGlassShelf(b: GlassBlock, at: (Float, Float) -> Offset, u: Float, dark: Boolean) {
    val c = at(b.x, b.y); val wood = if (dark) Color(0xFF8E6A52) else Color(0xFFE2B07A)
    rotate(b.turn * 57.2958f, c) {
        val tl = c - Offset(b.w * u / 2, b.h * u / 2); val s = Size(b.w * u, b.h * u)
        drawRoundRect(Color.Black, tl + Offset(u * .06f, u * .14f), s, CornerRadius(u * .12f), alpha = .18f)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(wood, Color.White, .3f), wood, lerp(wood, Color.Black, .3f)), tl.y, tl.y + s.height), tl, s, CornerRadius(u * .12f))
        drawLine(lerp(wood, Color.Black, .3f), tl + Offset(u * .2f, s.height * .55f), tl + Offset(s.width - u * .2f, s.height * .58f), u * .025f, alpha = .5f)
        drawLine(Color.White.copy(alpha = .45f), tl + Offset(u * .14f, u * .06f), tl + Offset(s.width - u * .14f, u * .06f), u * .04f, StrokeCap.Round)
        for (x in listOf(.15f, .85f)) drawCircle(Color(0xFF6A5A4A), u * .05f, tl + Offset(s.width * x, s.height / 2))
    }
}

private fun cupPoints(cup: GlassCup, at: (Float, Float) -> Offset) = listOf(at(cup.x - cup.mouth / 2, cup.bottom - cup.tall), at(cup.x - cup.base / 2, cup.bottom), at(cup.x + cup.base / 2, cup.bottom), at(cup.x + cup.mouth / 2, cup.bottom - cup.tall))

private fun DrawScope.drawGlassBack(cup: GlassCup, at: (Float, Float) -> Offset, u: Float, dark: Boolean) {
    val (tl, bl, br, tr) = cupPoints(cup, at)
    drawOval(Color.Black.copy(alpha = .20f), Offset(bl.x - u * .3f, bl.y - u * .08f), Size(br.x - bl.x + u * .6f, u * .26f))
    val p = Path().apply { moveTo(tl.x, tl.y); lineTo(bl.x, bl.y); lineTo(br.x, br.y); lineTo(tr.x, tr.y); close() }
    drawPath(p, Brush.horizontalGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .35f), Color(0xFFBFE6F5).copy(alpha = if (dark) .06f else .18f), Color.White.copy(alpha = if (dark) .12f else .30f)), tl.x, tr.x))
    drawOval(Color.White.copy(alpha = if (dark) .10f else .25f), Offset(tl.x, tl.y - u * .14f), Size(tr.x - tl.x, u * .28f), style = Stroke(u * .04f))
}

private fun DrawScope.drawGlassWaterBody(cup: GlassCup, hgt: Float, at: (Float, Float) -> Offset, u: Float, t: Float, dark: Boolean, full: Boolean) {
    val y = cup.bottom - hgt; val half = cup.halfAt(y) - GlassFill.WALL * .3f; val bh = cup.base / 2 - GlassFill.WALL * .3f
    val p = Path(); val l = at(cup.x - half, y); val r = at(cup.x + half, y)
    p.moveTo(l.x, l.y); for (i in 0..16) { val x = l.x + (r.x - l.x) * i / 16f; p.lineTo(x, l.y + sin(t * 3f + i * .8f) * u * .04f) }
    p.lineTo(at(cup.x + bh, cup.bottom - .04f).x, at(0f, cup.bottom - .04f).y); p.lineTo(at(cup.x - bh, cup.bottom - .04f).x, at(0f, cup.bottom - .04f).y); p.close()
    val top = if (full) Color(0xFF6FD0FF) else Color(0xFF58B8F5); val low = if (dark) Color(0xFF1C5FA8) else Color(0xFF2A7FD6)
    drawPath(p, Brush.verticalGradient(listOf(top.copy(alpha = .92f), low.copy(alpha = .95f)), l.y, at(0f, cup.bottom).y))
    drawOval(Color.White.copy(alpha = .45f), Offset(l.x + u * .05f, l.y - u * .07f), Size(r.x - l.x - u * .1f, u * .14f))
    // Bubbles rising in the water.
    for (i in 0 until 6) { val f = (t * (.25f + .1f * scatter(i, 51)) + scatter(i, 52)) % 1f; val by = cup.bottom - hgt * f; if (by < y + .1f) continue
        drawCircle(Color.White, u * (.035f + .03f * scatter(i, 53)), at(cup.x + (scatter(i, 54) - .5f) * half * 1.4f, by), alpha = .55f * (1f - f), style = Stroke(u * .015f)) }
}

private fun DrawScope.drawGlassFront(cup: GlassCup, at: (Float, Float) -> Offset, u: Float, dark: Boolean, t: Float, full: Boolean, lemon: Float) {
    val (tl, bl, br, tr) = cupPoints(cup, at); val wall = GlassFill.WALL * u
    val edge = if (dark) Color(0xFFD9F2FF) else Color(0xFF8CC7DD)
    drawLine(edge.copy(alpha = .85f), tl, bl, wall, StrokeCap.Round); drawLine(edge.copy(alpha = .85f), tr, br, wall, StrokeCap.Round)
    drawRoundRect(Brush.verticalGradient(listOf(edge.copy(alpha = .9f), lerp(edge, Color.White, .4f).copy(alpha = .7f)), bl.y - u * .05f, bl.y + u * .2f), Offset(bl.x - wall * .6f, bl.y - u * .06f), Size(br.x - bl.x + wall * 1.2f, u * .26f), CornerRadius(u * .1f))
    drawLine(Color.White.copy(alpha = .75f), tl + Offset(wall * 1.2f, u * .25f), bl + Offset(wall * 1.0f, -u * .35f), u * .07f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = .35f), tr + Offset(-wall * 1.6f, u * .3f), br + Offset(-wall * 1.3f, -u * .5f), u * .04f, StrokeCap.Round)
    drawOval(Color.White.copy(alpha = .85f), Offset(tl.x - wall * .4f, tl.y - u * .12f), Size(tr.x - tl.x + wall * .8f, u * .24f), style = Stroke(u * .05f))
    // The mark: a dotted line with a tick at each side, gold once the water reaches it.
    val mh = cup.markHeight(GlassFill.R); val my = cup.bottom - mh; val half = cup.halfAt(my); val ml = at(cup.x - half, my); val mr = at(cup.x + half, my)
    val gold = Color(0xFFFFC94A); val mark = if (full) gold else if (dark) Color.White else Color(0xFF243A63)
    drawLine(mark, ml + Offset(wall * .6f, 0f), mr - Offset(wall * .6f, 0f), u * .055f, StrokeCap.Round, alpha = if (full) 1f else .75f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .14f, u * .1f)))
    for ((p, s) in listOf(ml to -1f, mr to 1f)) drawPath(Path().apply { moveTo(p.x + s * u * .08f, p.y); lineTo(p.x + s * u * .34f, p.y - u * .14f); lineTo(p.x + s * u * .34f, p.y + u * .14f); close() }, mark)
    if (full) drawCircle(SafeBrush.radialGradient(listOf(gold.copy(alpha = .35f + .15f * sin(t * 5f)), Color.Transparent), (ml + mr) / 2f, u * 1.4f), u * 1.4f, (ml + mr) / 2f)
    // A lemon slice that hops onto the rim when the glass is full.
    if (lemon > 0f) { val e = 1f - (1f - lemon) * (1f - lemon); val c = tr + Offset(-u * .1f, -u * .1f - (1f - e) * u * 1.4f - sin(e * PI.toFloat()) * u * .3f)
        rotate(-20f + 30f * e, c) { drawCircle(Color(0xFFF2C21B), u * .48f, c); drawCircle(Color(0xFFFFF0A0), u * .40f, c); for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawLine(Color(0xFFF2C21B), c, c + Offset(cos(a), sin(a)) * u * .38f, u * .04f) }; drawCircle(Color.White.copy(alpha = .7f), u * .06f, c) } }
}

/** A chrome tap on a pipe from the top of the wall. */
private fun DrawScope.drawGlassTap(spout: Offset, u: Float, dark: Boolean, open: Boolean, t: Float, oy: Float) {
    val lt = if (dark) Color(0xFFDDE6F2) else Color(0xFFFAFCFF); val dk = if (dark) Color(0xFF59667E) else Color(0xFF8C9AAE)
    fun chrome(x0: Float, x1: Float) = Brush.horizontalGradient(listOf(dk, lt, lerp(dk, lt, .5f), dk), x0, x1)
    val px = spout.x - u * .9f
    drawRect(chrome(px - u * .22f, px + u * .22f), Offset(px - u * .22f, 0f), Size(u * .44f, spout.y - u * .7f))
    drawRoundRect(chrome(px - u * .3f, px + u * .3f), Offset(px - u * .32f, spout.y - u * 1.1f), Size(u * .64f, u * .5f), CornerRadius(u * .14f))
    // The spout curving over to the right place.
    val p = Path().apply { moveTo(px, spout.y - u * .85f); quadraticTo(spout.x, spout.y - u * 1.05f, spout.x, spout.y - u * .15f) }
    drawPath(p, Color.Black.copy(alpha = .18f), style = Stroke(u * .36f, cap = StrokeCap.Butt)); drawPath(p, dk, style = Stroke(u * .3f)); drawPath(p, lt, style = Stroke(u * .1f), alpha = .8f)
    drawRoundRect(chrome(spout.x - u * .2f, spout.x + u * .2f), Offset(spout.x - u * .2f, spout.y - u * .25f), Size(u * .4f, u * .26f), CornerRadius(u * .06f))
    // The handle turns when the water runs.
    val hc = Offset(px, spout.y - u * 1.25f); rotate(if (open) -60f else 0f, hc) { drawRoundRect(chrome(hc.x - u * .55f, hc.x + u * .55f), hc - Offset(u * .55f, u * .09f), Size(u * 1.1f, u * .18f), CornerRadius(u * .09f)); drawCircle(Color(0xFF4A9AF0), u * .12f, hc + Offset(u * .55f, 0f)) }
    drawCircle(chrome(hc.x - u * .16f, hc.x + u * .16f), u * .16f, hc)
    if (!open) { val f = (t * .7f) % 1f; drawCircle(Color(0xFF58B8F5), u * .07f * (if (f < .5f) f * 2f else 1f), spout + Offset(0f, if (f < .5f) 0f else (f - .5f) * u * 2f), alpha = if (f < .5f) 1f else 2f - f * 2f) }
}

// ==================== COVER AND GUIDE ====================

internal val GlassFillCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val u = s / 6.2f; val ox = size.width / 2 - u * 3f; val oy = size.height / 2 - u * 3.2f
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    val cup = GlassCup(4.2f, 6f, 1.35f, 1.75f, 2.3f, 50)
    drawGlassBack(cup, ::at, u, false); drawGlassWaterBody(cup, 1.4f, ::at, u, 0f, false, true); drawGlassFront(cup, ::at, u, false, 0f, true, 1f)
    val p = Path().apply { moveTo(at(.6f, 1.6f).x, at(.6f, 1.6f).y); quadraticTo(at(2.4f, 2.0f).x, at(2.4f, 2.0f).y, at(4.0f, 3.2f).x, at(4.0f, 3.2f).y) }
    drawPath(p, Color(0xFF243A63), style = Stroke(u * .24f, cap = StrokeCap.Round)); drawPath(p, Color(0xFF5C8DF0), style = Stroke(u * .08f, cap = StrokeCap.Round))
    for (i in 0 until 14) { val k = i / 13f; val c = if (k < .6f) at(.9f + k * 4.6f, 1.25f + k * k * 2.2f) else at(4.0f + (k - .6f) * .4f, 3.4f + (k - .6f) * 4f); drawCircle(Color(0xFF9BDCFF), u * .2f, c, alpha = .3f); drawCircle(Color(0xFF2F8FE0), u * .13f, c) }
}

private fun DrawScope.glassDemo(t: Float, v: GlassView = GlassView()): Pair<Float, Offset> { val u = min(size.width / GlassFill.W, size.height / GlassFill.H); val o = Offset((size.width - u * GlassFill.W) / 2, (size.height - u * GlassFill.H) / 2); v.time = t; drawGlassKitchen(Look.dark, u, o.x, o.y, t, v); return u to o }

internal val GlassFillGuide = arcadeGuide(
    GuidePage("Draw one line", "Draw with one finger. Your line stays where you draw it, like a slide for the water.", 3f) { t, _ ->
        val (u, o) = glassDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
         val lv = GlassFill.made[0]
        drawGlassBack(lv.cup, ::at, u, Look.dark); drawGlassFront(lv.cup, ::at, u, Look.dark, t, false, 0f); drawGlassTap(at(lv.tapX, lv.tapY), u, Look.dark, false, t, o.y)
        val k = min(1f, t / 1.6f); val p = Path(); val pts = lv.known; val total = GlassFill.length(pts); var left = total * k; p.moveTo(at(pts[0].first, pts[0].second).x, at(pts[0].first, pts[0].second).y); var tip = at(pts[0].first, pts[0].second)
        for ((a, b) in pts.zipWithNext()) { val d = kotlin.math.hypot(b.first - a.first, b.second - a.second); val f = (left / d).coerceIn(0f, 1f); tip = at(a.first + (b.first - a.first) * f, a.second + (b.second - a.second) * f); p.lineTo(tip.x, tip.y); left -= d; if (left <= 0f) break }
        drawPath(p, Color(0xFF243A63), style = Stroke(u * .24f, cap = StrokeCap.Round, join = StrokeJoin.Round)); if (t < 1.8f) drawFinger(tip, size.width * .16f, 1f, true)
    },
    GuidePage("Lift to pour", "When you lift your finger, the tap opens and the water runs along your line.", 3f) { t, _ ->
        val (u, o) = glassDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
         val lv = GlassFill.made[0]
        drawGlassBack(lv.cup, ::at, u, Look.dark); drawGlassWaterBody(lv.cup, 1.6f * min(1f, t / 2.6f) + .05f, ::at, u, t, Look.dark, false); drawGlassFront(lv.cup, ::at, u, Look.dark, t, false, 0f); drawGlassTap(at(lv.tapX, lv.tapY), u, Look.dark, true, t, o.y)
        val p = Path(); lv.known.forEachIndexed { i, (x, y) -> val q = at(x, y); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, Color(0xFF243A63), style = Stroke(u * .24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in 0 until 18) { val f = (t * .9f + i / 18f) % 1f; val c = if (f < .25f) at(lv.tapX, lv.tapY + .5f + f * 16f) else if (f < .8f) { val g = (f - .25f) / .55f; at(1.8f + g * 4.4f, 6.0f + g * 2.4f) } else at(6.5f, 8.8f + (f - .8f) * 18f)
            drawCircle(Color(0xFF9BDCFF), u * .3f, c, alpha = .25f); drawCircle(Color(0xFF2F8FE0), u * .2f, c) }
    },
    GuidePage("Fill to the mark", "Get the water up to the dotted mark. A short line earns three stars.", 3f) { t, _ ->
        val (u, o) = glassDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
         val cup = GlassFill.made[0].cup.copy(x = 5f)
        val h = cup.markHeight(GlassFill.R) * min(1f, t / 1.8f) + .05f; val full = t > 1.8f
        drawGlassBack(cup, ::at, u, Look.dark); drawGlassWaterBody(cup, h, ::at, u, t, Look.dark, full); drawGlassFront(cup, ::at, u, Look.dark, t, full, if (full) min(1f, (t - 1.8f) * 2f) else 0f)
    },
    GuidePage("Stuck? Ask for a hint", "Hint shows a line that works, for at most two stars. Endless brings glass after glass.", 3f) { t, _ ->
        val (u, o) = glassDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
         val lv = GlassFill.made[1]
        drawGlassBack(lv.cup, ::at, u, Look.dark); drawGlassFront(lv.cup, ::at, u, Look.dark, t, false, 0f); drawGlassTap(at(lv.tapX, lv.tapY), u, Look.dark, false, t, o.y)
        val p = lv.known; for (j in 1 until p.size) drawLine(Color.White, at(p[j - 1].first, p[j - 1].second), at(p[j].first, p[j].second), u * .12f, StrokeCap.Round, alpha = .5f + .3f * sin(t * 4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .28f, u * .2f)))
    }
)
