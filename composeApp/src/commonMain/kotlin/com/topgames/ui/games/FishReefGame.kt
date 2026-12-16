package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val ReefNames = listOf("sardines", "clownfish", "blue tangs", "puffers", "rays", "golden fish")
private class ReefView { val dust = Motes(220); val path = Path(); var time = 0f; var ripple = 0f; var rx = 0f; var ry = 0f
    fun step(dt: Float) { time += dt; dust.step(dt); ripple = max(0f, ripple - dt * 1.4f) } }

@Composable
internal fun FishReefGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FishReefBoard(game, state, store, endless) }
}

@Composable
private fun FishReefBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<ReefState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && Reef.progress(it) < Reef.need(level)) }
    var run by remember(session) { mutableStateOf(ReefRun(saved ?: Reef.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { ReefView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var coins by remember(session) { mutableIntStateOf(run.coins) }; var casts by remember(session) { mutableIntStateOf(run.casts) }; var progress by remember(session) { mutableIntStateOf(run.progress) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var bestSeen by remember(session) { mutableIntStateOf(best) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { coins; casts; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1000); if (cheer == s) cheer = null } }
    fun load(s: ReefState) { run = ReefRun(s); coins = s.coins; casts = s.casts; progress = run.progress; finished = false; view.dust.clear(); clock.pause() }
    val goal = Reef.goal(level)

    fun react() {
        for (e in run.events) when (e.event) {
            ReefEvent.CAST -> { casts = run.casts; store.playClip("reef_cast.wav", 0, .5f) }
            ReefEvent.SPLASH -> { view.ripple = 1f; view.rx = e.x; view.ry = e.y; val r = view.dust.rng; repeat(14) { view.dust.add(e.x + (r.nextFloat() - .5f) * 2.5f, e.y + (r.nextFloat() - .5f) * 2.5f, (r.nextFloat() - .5f) * .6f, -.6f - r.nextFloat() * 1.2f, .05f + .09f * r.nextFloat(), 1.2f + r.nextFloat(), Color.White, -.5f, .02f) } }
            ReefEvent.CATCH -> { coins = run.coins; progress = run.progress; store.playClip("reef_catch.wav", min(7, e.count / 2), .6f); repeat(min(5, 1 + e.coins / 8)) { scope.launch { delay(120L * it); store.playClip("arcade_coin.wav", it * 2, .35f) } }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (e.count >= 8) shout("A full net!") else if (e.coins >= 20 && e.kind == null) shout("Lovely catch")
                val r = view.dust.rng; repeat(min(16, 4 + e.coins / 2)) { view.dust.add(e.x + (r.nextFloat() - .5f), e.y - .4f, (r.nextFloat() - .5f) * 2f, -2.5f - r.nextFloat() * 2f, .14f, 1f, Color(0xFFFFD54A), 3f, 0f, kind = 2, spin = 200f) }
                if (endless && run.coins > bestSeen && bestSeen > 0) { bestSeen = run.coins; store.updateVaultBestScore(game, run.coins) } }
            ReefEvent.GOLD -> { store.playClip("reef_gold.wav", 0, .7f); shout("A golden fish!"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            ReefEvent.EMPTY -> store.playClip("arcade_poof.wav", -6, .25f)
            ReefEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val s = run.toState(); scope.launch { delay(1400); store.recordVaultWin(game, s.coins, "Level $level caught!", Reef.stars(s)) } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }) { run.step(1f / Reef.HZ) }

    ArcadeTable(wide = .6f..1.05f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Coins" else "Coins  ·  Best ${grouped(max(best, coins))}", grouped(coins), if (best > 0) coins / best.toFloat() else null, "$casts", "casts")
            else GoalCard(m, "Level $level  ·  par ${Reef.par(level)} casts", if (goal.second != null) "$progress of ${goal.third} ${ReefNames[goal.second!!.ordinal]}" else "${grouped(min(coins, goal.first))} of ${grouped(goal.first)} coins", progress / run.need.toFloat(), "$casts", "casts") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) Reef.new(1, true, Random.nextInt(1, 1_000_000)) else Reef.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "A reef with fish swimming by. Tap where you want to cast the net" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); if (finished) return@awaitEachGesture; clock.go(); val u = size.width / Reef.W; if (run.cast(d.position.x / u, d.position.y / u)) react() } }
        ) {
            Canvas(Modifier.fillMaxSize()) { val u = size.width / Reef.W; if (abs(run.h - size.height / u) > .01f) run.h = size.height / u; clock.frame; drawReef(run, view, clock, dark, u) }
            StartCard(clock, "Tap to cast", "Aim a little ahead of a school", show = !finished, at = BiasAlignment(0f, .1f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

private fun abs(f: Float) = kotlin.math.abs(f)

// ==================== DRAWING ====================

private fun DrawScope.drawReef(r: ReefRun, v: ReefView, clock: GameClock, dark: Boolean, u: Float) {
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    drawReefWater(dark, u, t)
    drawReefFloor(dark, u, t, v.path, back = true)
    // Fish, back to front by size so the big ones swim over the small.
    for (f in r.fish.sortedBy { it.kind.r }) { val x = f.px + (f.x - f.px) * k; val y = f.py + (f.y - f.py) * k; val c = Offset(x * u, y * u)
        val tilt = (atan2(f.vy, kotlin.math.abs(f.vx) + .01f) * 57.3f * .6f).coerceIn(-30f, 30f) * (if (f.vx >= 0) 1 else -1)
        drawReefFish(f.kind, c, f.kind.r * u, if (f.vx >= 0f) 1f else -1f, tilt, t * (4f + f.kind.speed * 2f) + f.phase, dark, v.path, if (f.caught >= 0f) .9f else 1f) }
    drawReefFloor(dark, u, t, v.path, back = false)
    // The net: falls, opens wide, then closes and rises.
    r.net?.let { n -> val c = Offset(n.x * u, n.y * u); val open = (n.t / Reef.OPEN).coerceIn(0f, 1f); val shut = ((n.t - Reef.OPEN) / Reef.PULL).coerceIn(0f, 1f)
        val rad = Reef.NET * u * (.25f + .75f * easeOut(open)) * (1f - .55f * shut); val rise = shut * shut * 3f * u
        drawReefNet(c - Offset(0f, rise), rad, open, shut, dark, t, v.path) }
    if (v.ripple > 0f) { val c = Offset(v.rx * u, v.ry * u); for (j in 0..2) { val q = (1f - v.ripple) + j * .15f; if (q in 0f..1f) drawCircle(Color.White, Reef.NET * u * (.4f + q * 1.1f), c, style = Stroke(u * .05f * (1f - q)), alpha = (1f - q) * .5f) } }
    v.dust.each { m -> val c = Offset(m.x * u, m.y * u); if (m.kind == 2) drawReefCoin(c, m.r * u, m.turn, 1f - m.k) else { drawCircle(Color.White, m.r * u, c, style = Stroke(u * .02f), alpha = (1f - m.k) * .7f); drawCircle(Color.White, m.r * u * .3f, c - Offset(m.r * u * .3f, m.r * u * .3f), alpha = (1f - m.k) * .6f) } }
}

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x)

private fun DrawScope.drawReefWater(dark: Boolean, u: Float, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0E2A55), Color(0xFF0A1B3E), Color(0xFF061128)) else listOf(Color(0xFF7FE0EE), Color(0xFF2DB6CF), Color(0xFF1782A8))))
    // Sun rays from the surface, slowly moving.
    for (i in 0 until 6) { val x = w * (scatter(i, 51) * 1.2f - .1f) + sin(t * .25f + i) * u * .8f; val wd = u * (.6f + 1.2f * scatter(i, 52)); val p = Path().apply { moveTo(x - wd * .3f, 0f); lineTo(x + wd * .3f, 0f); lineTo(x + wd * 1.6f + u * 2f, h * .85f); lineTo(x - wd + u * 2f, h * .85f); close() }
        drawPath(p, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .07f else .2f), Color.Transparent), 0f, h * .85f)) }
    // The rippling surface light.
    for (i in 0 until 14) { val x = (scatter(i, 53) * w + t * u * .2f * (1 + i % 3)) % (w + u * 2) - u; drawOval(Color.White, Offset(x, u * .25f + scatter(i, 54) * u * .5f), Size(u * (.8f + scatter(i, 55)), u * .12f), alpha = if (dark) .08f else .28f) }
    if (dark) for (i in 0 until 26) { val x = scatter(i, 56) * w; val y = (scatter(i, 57) * h - t * u * .15f * (1 + i % 2) + h * 4) % h; drawCircle(Color(0xFF8CF5FF), u * (.03f + .04f * scatter(i, 58)), Offset(x, y), alpha = .35f + .3f * sin(t * 2f + i)) }
    // Far reef silhouettes.
    val base = h * .78f; val p = Path(); p.moveTo(0f, h); for (j in 0..20) { val x = w * j / 20f; p.lineTo(x, base - u * (1.2f + 1.4f * scatter(j, 59) + .6f * sin(j * 1.3f))) }; p.lineTo(w, h); p.close()
    drawPath(p, if (dark) Color(0xFF13305E) else Color(0xFF3FA6C4), alpha = .7f)
}

/** Coral, weed and sand: [back] draws what is behind the fish, otherwise the near plants that sway in front. */
private fun DrawScope.drawReefFloor(dark: Boolean, u: Float, t: Float, p: Path, back: Boolean) {
    val w = size.width; val h = size.height; val sand = h - u * 1.1f
    if (back) {
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3A3A5E), Color(0xFF26243E)) else listOf(Color(0xFFF2DDA8), Color(0xFFD8B97A)), sand, h), Offset(0f, sand), Size(w, h - sand))
        for (i in 0 until 18) drawOval(if (dark) Color(0xFF4A4A6E) else Color(0xFFE8CC8A), Offset(scatter(i, 61) * w, sand + u * (.2f + .7f * scatter(i, 62))), Size(u * .3f, u * .1f), alpha = .8f)
        // Coral fans and brain coral along the bottom.
        for (i in 0 until 7) { val x = w * (.05f + .15f * i + .05f * scatter(i, 63)); val col = listOf(Color(0xFFFF7A8A), Color(0xFFFFA24A), Color(0xFFB46AE8), Color(0xFFFF5AA0), Color(0xFF5AC8A8))[i % 5].let { if (dark) lerp(it, Color(0xFF1A2050), .45f) else it }
            when (i % 3) {
                0 -> { for (b in 0 until 5) { val a = -1.5708f + (b - 2) * .38f + sin(t * .8f + i) * .04f; val len = u * (1.1f + .5f * scatter(i * 5 + b, 64)); p.rewind(); p.moveTo(x, sand + u * .1f); p.quadraticTo(x + cos(a) * len * .4f + u * .2f, sand + sin(a) * len * .5f, x + cos(a) * len, sand + sin(a) * len); drawPath(p, col, style = Stroke(u * .14f, cap = StrokeCap.Round)); drawCircle(lerp(col, Color.White, .3f), u * .1f, Offset(x + cos(a) * len, sand + sin(a) * len)) } }
                1 -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .25f), col, lerp(col, Color.Black, .25f)), Offset(x - u * .2f, sand - u * .5f), u * 1f), Offset(x - u * .7f, sand - u * .8f), Size(u * 1.4f, u * 1f)); for (b in 0 until 4) drawArc(lerp(col, Color.Black, .3f), 200f, 140f, false, Offset(x - u * .55f + b * u * .12f, sand - u * .7f + b * u * .1f), Size(u * 1.1f - b * u * .24f, u * .8f - b * u * .15f), style = Stroke(u * .04f), alpha = .5f) }
                else -> { val stalks = 4; for (b in 0 until stalks) { val bx = x + (b - 1.5f) * u * .25f; val tall = u * (.8f + .6f * scatter(i * 3 + b, 65)); drawLine(col, Offset(bx, sand), Offset(bx + sin(t + b) * u * .05f, sand - tall), u * .18f, StrokeCap.Round); drawCircle(lerp(col, Color.White, .4f), u * .12f, Offset(bx + sin(t + b) * u * .05f, sand - tall)) } }
            } }
        // Anemone with swaying arms.
        for (i in 0 until 2) { val x = w * (.3f + .45f * i); val col = if (dark) Color(0xFF7A4AA8) else Color(0xFFFF9AC0); for (a in 0 until 9) { val ang = -1.5708f + (a - 4) * .28f; val sway = sin(t * 1.4f + a * .5f) * .25f; p.rewind(); p.moveTo(x, sand); p.quadraticTo(x + cos(ang) * u * .5f, sand + sin(ang) * u * .5f, x + cos(ang + sway) * u * .9f, sand + sin(ang + sway) * u * .9f); drawPath(p, col, style = Stroke(u * .09f, cap = StrokeCap.Round)) } }
    } else {
        // Tall weed in front, at the very edges so it never hides the fish.
        for (i in 0 until 4) { val x = if (i < 2) w * (.02f + .05f * i) else w * (.93f + .04f * (i - 2)); val tall = h * (.22f + .1f * scatter(i, 66)); val col = if (dark) Color(0xFF1E5A4A) else Color(0xFF3FA65A)
            p.rewind(); p.moveTo(x - u * .15f, h); var y = h; var j = 0; while (y > h - tall) { val ny = y - u * .6f; p.quadraticTo(x + sin(t * 1.1f + j * .7f + i) * u * .35f, y - u * .3f, x + sin(t * 1.1f + (j + 1) * .7f + i) * u * .2f, ny); y = ny; j++ }
            drawPath(p, col, style = Stroke(u * .22f, cap = StrokeCap.Round)) }
    }
}

/** A fish of each kind, facing [face] (1 right, -1 left), with a beating tail. */
internal fun DrawScope.drawReefFish(kind: ReefKind, c: Offset, r: Float, face: Float, tilt: Float, beat: Float, dark: Boolean, p: Path, alpha: Float = 1f) = rotate(tilt, c) { scale(face, 1f, c) {
    val wag = sin(beat) * r * .25f
    fun dim(col: Color) = if (dark) lerp(col, Color(0xFF203070), .25f) else col
    when (kind) {
        ReefKind.RAY -> { p.rewind(); p.moveTo(c.x + r * 1.1f, c.y); p.cubicTo(c.x + r * .4f, c.y - r * .5f - wag, c.x - r * .2f, c.y - r * 1.0f - wag, c.x - r * .6f, c.y - r * .9f - wag); p.cubicTo(c.x - r * .5f, c.y - r * .3f, c.x - r * .7f, c.y, c.x - r * .7f, c.y); p.cubicTo(c.x - r * .7f, c.y, c.x - r * .5f, c.y + r * .3f, c.x - r * .6f, c.y + r * .9f + wag); p.cubicTo(c.x - r * .2f, c.y + r * 1.0f + wag, c.x + r * .4f, c.y + r * .5f + wag, c.x + r * 1.1f, c.y); p.close()
            drawPath(p, Brush.linearGradient(listOf(dim(Color(0xFF6A7AB8)), dim(Color(0xFF3A4A88))), c - Offset(0f, r), c + Offset(0f, r)), alpha = alpha); drawLine(dim(Color(0xFF3A4A88)), c - Offset(r * .7f, 0f), c - Offset(r * 1.9f, -sin(beat * .5f) * r * .2f), r * .07f, StrokeCap.Round, alpha = alpha)
            for (j in 0 until 6) drawCircle(Color.White, r * .05f, c + Offset(-r * .1f + j % 3 * r * .2f, (j / 3 - .5f) * r * .5f), alpha = .5f * alpha); drawCircle(Color(0xFF1A1A2A), r * .06f, c + Offset(r * .6f, -r * .15f), alpha = alpha); return@scale }
        else -> {}
    }
    val (body, belly, fin) = when (kind) { ReefKind.SARDINE -> Triple(Color(0xFF9AB8D8), Color(0xFFEAF2FA), Color(0xFF6A8AB0)); ReefKind.CLOWN -> Triple(Color(0xFFFF7A1E), Color(0xFFFFB060), Color(0xFFFF5A00)); ReefKind.TANG -> Triple(Color(0xFF2A6AE8), Color(0xFF4A8AFF), Color(0xFF1A3A9A)); ReefKind.PUFFER -> Triple(Color(0xFFE8C860), Color(0xFFFFF4D0), Color(0xFFC89A30)); ReefKind.GOLD -> Triple(Color(0xFFFFD23A), Color(0xFFFFF0A0), Color(0xFFFFA81A)); else -> Triple(Color.Gray, Color.White, Color.Gray) }
    val bw = if (kind == ReefKind.PUFFER) r * 1.0f else if (kind == ReefKind.SARDINE) r * 1.35f else r * 1.15f; val bh = if (kind == ReefKind.PUFFER) r * .95f else if (kind == ReefKind.SARDINE) r * .5f else r * .75f
    if (kind == ReefKind.GOLD) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0A0).copy(alpha = .5f), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
    // Tail.
    p.rewind(); p.moveTo(c.x - bw * .8f, c.y); p.lineTo(c.x - bw * 1.45f, c.y - bh * .9f + wag); p.quadraticTo(c.x - bw * 1.2f, c.y + wag * .5f, c.x - bw * 1.45f, c.y + bh * .9f + wag); p.close(); drawPath(p, dim(fin), alpha = alpha)
    // Top fin.
    p.rewind(); p.moveTo(c.x - bw * .4f, c.y - bh * .8f); p.quadraticTo(c.x, c.y - bh * 1.6f, c.x + bw * .3f, c.y - bh * .85f); p.close(); drawPath(p, dim(fin), alpha = alpha)
    drawOval(Brush.verticalGradient(listOf(dim(lerp(body, Color.White, .15f)), dim(body), dim(belly)), c.y - bh, c.y + bh), Offset(c.x - bw, c.y - bh), Size(bw * 2, bh * 2), alpha = alpha)
    when (kind) {
        ReefKind.CLOWN -> for (x in listOf(.45f, -.15f, -.7f)) { drawOval(Color.White, Offset(c.x + bw * x - r * .1f, c.y - bh * .95f), Size(r * .2f, bh * 1.9f), alpha = alpha); drawOval(Color(0xFF1A1A1A), Offset(c.x + bw * x - r * .12f, c.y - bh * .95f), Size(r * .24f, bh * 1.9f), style = Stroke(r * .03f), alpha = .6f * alpha) }
        ReefKind.TANG -> { p.rewind(); p.moveTo(c.x + bw * .5f, c.y - bh * .4f); p.quadraticTo(c.x - bw * .2f, c.y - bh * .9f, c.x - bw * .7f, c.y - bh * .1f); p.quadraticTo(c.x - bw * .1f, c.y - bh * .2f, c.x + bw * .5f, c.y - bh * .4f); drawPath(p, Color(0xFF0A1A4A), alpha = alpha); drawOval(Color(0xFFFFD23A), Offset(c.x - bw * 1.35f, c.y - bh * .4f + wag), Size(bw * .4f, bh * .8f), alpha = alpha) }
        ReefKind.PUFFER -> for (j in 0 until 10) { val a = j * .628f; drawLine(dim(fin), c + Offset(cos(a) * bw * .9f, sin(a) * bh * .9f), c + Offset(cos(a) * bw * 1.12f, sin(a) * bh * 1.12f), r * .06f, StrokeCap.Round, alpha = alpha); if (j < 5) drawCircle(Color(0xFF8A6A2A), r * .05f, c + Offset(cos(a + .3f) * bw * .5f, sin(a + .3f) * bh * .4f - bh * .2f), alpha = .6f * alpha) }
        ReefKind.SARDINE -> drawLine(Color(0xFF4A6A9A), c + Offset(-bw * .8f, -bh * .1f), c + Offset(bw * .7f, -bh * .1f), r * .06f, alpha = .6f * alpha)
        ReefKind.GOLD -> for (j in 0 until 5) { drawArc(Color(0xFFFFA81A), 100f, 160f, false, Offset(c.x - bw * .5f + j * bw * .25f - r * .15f, c.y - bh * .4f), Size(r * .3f, bh * .8f), style = Stroke(r * .04f), alpha = .6f * alpha) }
        else -> {}
    }
    drawOval(Color.White, Offset(c.x - bw * .4f, c.y - bh * .75f), Size(bw * .9f, bh * .3f), alpha = .3f * alpha)
    // Eye and a side fin.
    val e = c + Offset(bw * .55f, -bh * .2f); drawCircle(Color.White, r * .17f, e, alpha = alpha); drawCircle(Color(0xFF14142A), r * .1f, e + Offset(r * .03f, 0f), alpha = alpha); drawCircle(Color.White, r * .04f, e + Offset(r * .06f, -r * .04f), alpha = alpha)
    p.rewind(); p.moveTo(c.x + bw * .1f, c.y + bh * .15f); p.quadraticTo(c.x - bw * .2f, c.y + bh * .5f + wag * .4f, c.x - bw * .3f, c.y + bh * .25f); p.close(); drawPath(p, dim(fin), alpha = .8f * alpha)
} }

private fun DrawScope.drawReefNet(c: Offset, r: Float, open: Float, shut: Float, dark: Boolean, t: Float, p: Path) {
    val rope = if (dark) Color(0xFFE8D8B0) else Color(0xFFF4E4C0)
    drawCircle(Color.White, r, c, alpha = .08f)
    // Mesh: a lattice inside the ring.
    val n = 7; for (j in -n..n) { val k = j / n.toFloat(); val half = r * kotlin.math.sqrt(max(0f, 1f - k * k)); drawLine(rope, Offset(c.x + k * r - half * .0f, c.y - half), Offset(c.x + k * r, c.y + half), r * .02f, alpha = .55f); drawLine(rope, Offset(c.x - half, c.y + k * r), Offset(c.x + half, c.y + k * r), r * .02f, alpha = .55f) }
    drawCircle(rope, r, c, style = Stroke(r * .06f))
    drawCircle(Color(0xFF8A6A3A), r, c, style = Stroke(r * .02f), alpha = .6f)
    // Floats round the edge, and the rope up to the boat.
    for (j in 0 until 10) { val a = j * .628f + t * .1f; val q = c + Offset(cos(a) * r, sin(a) * r); drawCircle(Color(0xFFFF6A3A), r * .07f, q); drawCircle(Color.White, r * .025f, q - Offset(r * .02f, r * .02f), alpha = .7f) }
    drawLine(rope, c - Offset(0f, r), Offset(c.x + sin(t) * r * .1f, 0f), r * .035f, alpha = .8f)
}

private fun DrawScope.drawReefCoin(c: Offset, r: Float, turn: Float, alpha: Float) { val sx = kotlin.math.abs(cos(turn * .0174f)).coerceAtLeast(.15f); drawOval(Color(0xFFC88A10), Offset(c.x - r * sx, c.y - r), Size(r * 2 * sx, r * 2), alpha = alpha); drawOval(Color(0xFFFFD54A), Offset(c.x - r * .8f * sx, c.y - r * .8f), Size(r * 1.6f * sx, r * 1.6f), alpha = alpha); drawOval(Color.White, Offset(c.x - r * .5f * sx, c.y - r * .6f), Size(r * .5f * sx, r * .3f), alpha = alpha * .6f) }

// ==================== COVER AND GUIDE ====================

internal val FishReefCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w, h) / 6f; val p = Path(); val c = Offset(w / 2, h * .48f)
    drawReefNet(c, u * 2.2f, 1f, 0f, false, 0f, p)
    drawReefFish(ReefKind.CLOWN, c + Offset(-u * .7f, -u * .5f), u * .55f, 1f, -8f, 0f, false, p); drawReefFish(ReefKind.TANG, c + Offset(u * .8f, u * .3f), u * .6f, -1f, 5f, 1f, false, p); drawReefFish(ReefKind.GOLD, c + Offset(-u * .2f, u * 1.0f), u * .5f, 1f, 0f, 2f, false, p)
    for (j in 0 until 5) drawReefFish(ReefKind.SARDINE, Offset(w * .12f + j * u * .35f, h * .12f + (j % 2) * u * .3f), u * .3f, 1f, 0f, j.toFloat(), false, p)
}

private fun DrawScope.reefDemo(t: Float): Float { val u = size.width / Reef.W; drawReefWater(Look.dark, u, t); drawReefFloor(Look.dark, u, t, Path(), true); return u }

internal val FishReefGuide = arcadeGuide(
    GuidePage("Tap to cast the net", "Tap anywhere on the reef. The net sinks, opens wide and closes round every fish inside.", 3f) { t, _ ->
        val u = reefDemo(t); val p = Path(); val c = Offset(size.width * .5f, size.height * .45f)
        for (j in 0 until 4) drawReefFish(ReefKind.CLOWN, c + Offset((j - 1.5f) * u * .9f + (t - 1.5f) * u, (j % 2 - .5f) * u * .8f), u * .4f, 1f, 0f, t * 6f + j, Look.dark, p)
        if (t > 1f) drawReefNet(c, Reef.NET * u * (.3f + .7f * min(1f, (t - 1f) * 2.5f)), 1f, 0f, Look.dark, t, p)
        drawFinger(c + Offset(u * .4f, u * .6f), size.width * .16f, 1f, t in .8f..1.1f)
    },
    GuidePage("Aim ahead of a school", "Fish shy away from a net as it opens, so cast a little ahead of where they swim.", 3f) { t, _ ->
        val u = reefDemo(t); val p = Path(); val c = Offset(size.width * .62f, size.height * .45f); for (j in 0 until 8) drawReefFish(ReefKind.SARDINE, Offset(size.width * .1f + (j % 4) * u * .6f + t * u * 1.2f, size.height * .42f + (j / 4) * u * .5f), u * .3f, 1f, 0f, t * 9f + j, Look.dark, p)
        drawReefNet(c, Reef.NET * u, 1f, 0f, Look.dark, t, p)
    },
    GuidePage("Golden fish are rare", "Now and then a golden fish darts past. It is worth thirty coins.", 3f) { t, _ ->
        val u = reefDemo(t); val p = Path(); drawReefFish(ReefKind.GOLD, Offset(size.width * (.1f + .3f * t), size.height * .45f + sin(t * 3f) * u * .4f), u * .6f, 1f, 0f, t * 10f, Look.dark, p)
    },
    GuidePage("Fewer casts, more stars", "A level is a catch to make. Every level can be finished; fewer casts earn more stars. Endless is the reef for ever.", 3f) { t, _ ->
        val u = reefDemo(t); val p = Path(); for (j in 0 until 3) drawReefFish(listOf(ReefKind.PUFFER, ReefKind.TANG, ReefKind.CLOWN)[j], Offset(size.width * (.25f + .25f * j), size.height * .45f), u * .55f, if (j % 2 == 0) 1f else -1f, 0f, t * 5f + j, Look.dark, p)
    }
)
