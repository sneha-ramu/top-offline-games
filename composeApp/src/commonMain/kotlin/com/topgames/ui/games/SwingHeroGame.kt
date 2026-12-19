package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Timeline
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class SwingView(var camX: Float) { val motes = Motes(260); var time = 0f; var shootAt = -9f; var bounceAt = -9f; var bounceX = 0f; var flash = 0f
    fun step(dt: Float) { time += dt; motes.step(dt); flash = max(0f, flash - dt * 3f) } }

@Composable
internal fun SwingHeroGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SwingHeroBoard(game, state, store, endless) }
}

@Composable
private fun SwingHeroBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<SwingState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(SwingRun(saved ?: SwingRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { SwingView(run.state.x) }; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var metres by remember(session) { mutableIntStateOf(run.state.x.toInt()) }; var stars by remember(session) { mutableIntStateOf(run.state.stars) }; var round by remember(session) { mutableIntStateOf(0) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { metres / 5; stars; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; swingWait(ms); if (cheer == s) cheer = null } }
    val goal = SwingRules.goal(level).toInt()

    fun react() {
        val rng = view.motes.rng
        for (e in run.events) when (e.event) {
            SwingEvent.SHOOT -> { store.playClip("swing_shoot.wav", 0, .4f); view.shootAt = view.time }
            SwingEvent.GRAB -> { store.playClip("swing_grab.wav", min(5, e.count % 6), .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            SwingEvent.MISS -> { store.playClip("swing_shoot.wav", -5, .3f) }
            SwingEvent.LET_GO -> store.playClip("swing_whoosh.wav", 0, .35f)
            SwingEvent.STAR -> { store.playClip("sky_star.wav", min(8, e.count % 9), .38f); repeat(8) { val a = rng.nextFloat() * 6.283f; view.motes.add(e.x, e.y, cos(a) * 3f, sin(a) * 3f, .07f, .45f, Color(0xFFFFE27A), 0f, kind = 1) } }
            SwingEvent.RING -> { store.playClip("swing_ring.wav", 0, .45f); view.flash = .6f; shout("Speed ring!", 800) }
            SwingEvent.BOUNCE -> { store.playClip("swing_bounce.wav", 0, .55f); view.bounceAt = view.time; view.bounceX = e.x; haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Boing! Up you go", 900) }
            SwingEvent.FAR -> { shout("${e.count} m!", 900); store.playEffect(FoleyEffect.CANDY_CHIME, min(8, e.count / 100)) }
            SwingEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal m! Level $level done!", 1500)
                val s = run.toState(); scope.launch { swingWait(1400); store.recordVaultWin(game, s.x.toInt() + s.stars * 10, "Level $level done!", when (s.fails) { 0 -> 3; 1, 2 -> 2; else -> 1 }) } }
            SwingEvent.OVER -> { finished = true; val s = run.toState(); val score = s.x.toInt(); store.updateVaultBestScore(game, score); store.playClip("swing_bounce.wav", -5, .5f); shout("Touched down!", 1200)
                scope.launch { swingWait(1500); store.recordVaultLoss(game, if (score > best && best > 0) "A new best!" else "Touched down", "You swung $score m and caught ${s.stars} stars." + if (best > score) " Your best is $best m." else "") } }
        }
        run.events.clear()
    }
    fun press() { if (finished) return; clock.go(); run.grab(); if (run.events.isNotEmpty()) react() }
    fun lift() { run.release(); if (run.events.isNotEmpty()) react() }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt); val s = run.state
        view.camX = followArcadeCamera(view.camX, s.x, dt, 8f)
        if (hypot(s.vx, s.vy) > 15f && run.state.hook < 0) { val rng = view.motes.rng; view.motes.add(s.x - .3f, s.y + (rng.nextFloat() - .5f) * .8f, -2f, 0f, .05f, .3f, Color.White, kind = 2) }
        if (s.x.toInt() != metres) metres = s.x.toInt(); if (s.stars != stars) stars = s.stars }) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() }
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; val t0 = view.time; while (view.time - t0 < 1.6f) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    ArcadeTable(tall = .78f..1.1f, wide = 1.3f..1.9f,
        top = { m, _ -> if (endless) GoalCard(m, "Endless  ·  Best ${max(best, metres)} m", "$metres m", if (best > 0) min(1f, metres / best.toFloat()) else null, "$stars", "stars")
            else GoalCard(m, "Level $level  ·  Swing $goal m", "$metres m", min(1f, metres / goal.toFloat()), "$stars", "stars") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = SwingRun(SwingRules.new(level, endless, Random.nextInt(1, 1_000_000))); metres = 0; stars = 0; round++; view.camX = run.state.x; view.motes.clear(); clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in UpKeys) { if (d) { if (run.state.hook < 0) press() } else lift(); true } else false }
            .semantics { contentDescription = "Swing Hero. Hold to shoot a rope to the hook ahead and swing, let go to fly. $metres metres, $stars stars." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); press()
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break }
                lift()
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawSwingScene(run, view, dark, ink, endless, goal.toFloat(), best.toFloat()) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Hold to swing", "Let go to fly", show = !finished, at = BiasAlignment(0f, .35f))
            LevelGoalRibbon(if (endless) "Endless · How far can you swing?" else "Level $level · Swing $goal m to the finish", "$level/$endless/$round", gone = !clock.waiting, icon = Icons.Rounded.Timeline)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawSwingScene(r: SwingRun, v: SwingView, dark: Boolean, ink: TextMeasurer, endless: Boolean, goal: Float, best: Float) {
    val s = r.state; val u = size.height / 18.6f; val wideM = size.width / u
    val cam = v.camX - wideM * .32f
    fun at(x: Float, y: Float) = Offset((x - cam) * u, size.height - (y + 1.3f) * u)
    val jungle = SwingRules.jungle(s.level, s.endless, s.x)
    drawSwingWorld(jungle, dark, cam, u, v.time)
    // Distance signs every 50 m, the finish arch, the best line.
    var m = (floor(cam / 50f).toInt() + 1) * 50
    while (m < cam + wideM + 2f) { if (!endless && m.toFloat() >= goal) break; val p = at(m.toFloat(), 0f); drawLine(Color(0xFF8A5A32), p, p - Offset(0f, u * 1.3f), u * .1f)
        drawRoundRect(Color(0xFFFFF1D6), p - Offset(u * .75f, u * 1.75f), Size(u * 1.5f, u * .6f), CornerRadius(u * .12f)); readableText(ink, "$m m", p - Offset(0f, u * 1.45f), u * .4f, Color(0xFF3F1B45), rim = Color(0xFFFFF1D6)); m += 50 }
    if (!endless && goal < cam + wideM + 4f) drawSwingFinish(at(goal, 0f), u, v.time, ink)
    if (endless && best > 30f && best < cam + wideM + 2f && best > cam - 2f) { val p = at(best, 0f); drawLine(Color(0xFFFFD54A), p, Offset(p.x, 0f), u * .08f, alpha = .7f); readableText(ink, "Best", Offset(p.x, u * 1.2f), u * .5f, Color(0xFFFFE89A)) }
    // Hooks with their cables, stars and rings.
    val things = r.near(cam, wideM + 4f)
    for (t in things) { val tx = t.xAt(s.time); if (tx < cam - 2f || tx > cam + wideM + 2f) continue
        when (t.kind) {
            SwingRules.HOOK -> drawSwingHook(at(tx, t.y), u, jungle, t.range > 0f, at(t.x - t.range, t.y), at(t.x + t.range, t.y), s.hook == t.id)
            SwingRules.STAR -> if (!r.isTaken(t.id)) drawSwingStar(at(t.x, t.y + sin(v.time * 3f + t.id) * .1f), u * .34f, v.time + t.id)
            else -> if (!r.isTaken(t.id)) drawSwingRing(at(t.x, t.y), u, v.time)
        } }
    // The bouncy awning or mushroom where the hero touched down.
    val ba = v.time - v.bounceAt
    if (ba < 1.2f) drawSwingBouncer(at(v.bounceX, 0f), u, jungle, ba)
    // The rope, shooting out first, then taut from hand to hook.
    val hero = at(s.x, s.y)
    val h = if (s.hook >= 0) r.hookAt(s.hook) else null
    val extension = ((v.time - v.shootAt) / .08f).coerceIn(0f, 1f)
    v.motes.each { mo -> val p = at(mo.x, mo.y); when (mo.kind) {
        1 -> drawCircle(mo.color, mo.r * u * (1f - mo.k * .5f), p, alpha = 1f - mo.k)
        else -> drawLine(Color.White, p, p - Offset(u * .9f, 0f), u * .05f, alpha = (1f - mo.k) * .5f) } }
    drawSwingHero(hero, u, s, h?.let { at(it.xAt(s.time), it.y) }, extension, v.time, if (s.safe > 0f && sin(v.time * 30f) < 0f) .5f else 1f)
    if (v.flash > 0f) drawRect(Color(0xFF9DE7FF), alpha = v.flash * .25f)
}

/** City rooftops or jungle trees, each in three depths that slide by at different speeds, over sky and ground. */
private fun DrawScope.drawSwingWorld(jungle: Boolean, dark: Boolean, cam: Float, u: Float, t: Float) {
    val w = size.width; val h = size.height; val ground = h - u * 1.3f
    val sky = when { jungle && dark -> listOf(Color(0xFF0E2030), Color(0xFF1E4048), Color(0xFF2E5A4C)); jungle -> listOf(Color(0xFF7FD3E8), Color(0xFFBFEBD8), Color(0xFFF2F8D8))
        dark -> listOf(Color(0xFF0E1236), Color(0xFF28306A), Color(0xFF5A4C8A)); else -> listOf(Color(0xFF6FB8F0), Color(0xFFB4DCF6), Color(0xFFFFE6C8)) }
    drawRect(Brush.verticalGradient(sky, 0f, ground))
    if (dark) { for (k in 0 until 30) drawCircle(Color.White, u * (.03f + .03f * scatter(k, 2)), Offset(w * scatter(k, 1), h * .5f * scatter(k, 3)), alpha = .4f + .4f * abs(sin(t + k)))
        val mc = Offset(w * .82f, h * .14f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF4C8), Color.Transparent), mc, u * 3f), u * 3f, mc); drawCircle(Color(0xFFFFF6DA), u * .9f, mc) }
    else { val sc = Offset(w * .82f, h * .15f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x99FFF3B0), Color.Transparent), sc, u * 3.4f), u * 3.4f, sc); drawCircle(Color(0xFFFFF0B0), u * 1f, sc) }
    for (k in 0..2) { val cx = ((w * scatter(k, 9) - cam * u * .08f) % (w * 1.3f) + w * 1.3f) % (w * 1.3f) - w * .15f; drawPuffCloud(Offset(cx, h * (.12f + .08f * k)), u * (.5f + .15f * k), Color.White.copy(alpha = if (dark) .1f else .8f)) }
    if (!jungle) {
        // Far skyline, nearer buildings with windows, then the street.
        for (layer in 0..1) { val par = if (layer == 0) .2f else .45f; val bw = u * (if (layer == 0) 2.2f else 3.2f); val off = cam * u * par; val first = floor(off / bw).toInt() - 1
            val col = if (dark) (if (layer == 0) Color(0xFF1E2450) else Color(0xFF2A2F62)) else (if (layer == 0) Color(0xFFA8B8D8) else Color(0xFF7F8FB8))
            for (i in first..first + (w / bw).toInt() + 2) { val x = i * bw - off; val bh = u * ((if (layer == 0) 6f else 4f) + scatter(i, 30 + layer) * (if (layer == 0) 6f else 6.5f)); val top = ground - bh
                drawRect(col, Offset(x, top), Size(bw * .92f, bh))
                if (scatter(i, 40 + layer) > .7f) { drawRect(col, Offset(x + bw * .3f, top - u * .9f), Size(u * .12f, u * .9f)); drawCircle(Color(0xFFFF5A5A), u * .1f, Offset(x + bw * .3f + u * .06f, top - u * .95f), alpha = .5f + .5f * sin(t * 3f + i)) }
                if (layer == 1 && scatter(i, 44) > .6f) { drawRoundRect(lerp(col, Color.Black, .2f), Offset(x + bw * .55f, top - u * .9f), Size(u * .8f, u * .7f), CornerRadius(u * .2f)); drawLine(lerp(col, Color.Black, .2f), Offset(x + bw * .6f, top - u * .2f), Offset(x + bw * .6f, top), u * .06f) }
                val win = if (dark) Color(0xFFFFE08A) else Color(0xFFDDEBFA); val rows = (bh / (u * .9f)).toInt(); val cols = 3
                for (rr in 0 until rows) for (cc in 0 until cols) if (scatter(i * 97 + rr * 7 + cc, 50 + layer) > (if (dark) .45f else .3f)) drawRect(win, Offset(x + bw * (.14f + cc * .27f), top + u * (.45f + rr * .9f)), Size(bw * .16f, u * .4f), alpha = if (dark) .85f else (if (layer == 0) .35f else .55f)) } }
        drawRect(Brush.verticalGradient(listOf(Color(0xFF5A5F70), Color(0xFF3A3F4E)), ground, h), Offset(0f, ground), Size(w, h - ground))
        val dash = u * 1.4f; var dx = -(cam * u) % (dash * 2); while (dx < w) { drawRect(Color(0xFFFFE08A), Offset(dx, ground + u * .65f), Size(dash, u * .1f), alpha = .8f); dx += dash * 2 }
        drawRect(Color(0xFF8A90A0), Offset(0f, ground), Size(w, u * .14f))
    } else {
        // Far hills, a row of big round trees, hanging vines and the mossy floor with a stream.
        val hills = Path(); drawRidge(cam * u * .15f, ground - u * 3f, u * 3f, if (dark) Color(0xFF1C3A34) else Color(0xFF8CC9A0), if (dark) Color(0xFF15302A) else Color(0xFF6DB088), hills, 24) { x -> .5f + .5f * sin(x / w * 5f) * sin(x / w * 2.3f + 1f) }
        val tw = u * 3.4f; val off = cam * u * .45f; val first = floor(off / tw).toInt() - 1
        for (i in first..first + (w / tw).toInt() + 2) { val x = i * tw - off; val th = u * (5f + scatter(i, 60) * 4f); val crown = u * (1.6f + scatter(i, 61) * .9f)
            drawRect(if (dark) Color(0xFF3A2A1E) else Color(0xFF7A5232), Offset(x + tw * .45f, ground - th), Size(u * .5f, th))
            val cc = Offset(x + tw * .5f, ground - th); val green = if (dark) Color(0xFF1E4A34) else Color(0xFF3E9A55)
            for ((dx, dy, k) in listOf(Triple(-.6f, .1f, .8f), Triple(.6f, .15f, .75f), Triple(0f, -.3f, 1f))) drawCircle(lerp(green, Color.Black, if (k < 1f) .12f else 0f), crown * k, cc + Offset(dx * crown, dy * crown))
            drawCircle(Color.White, crown * .25f, cc + Offset(-crown * .3f, -crown * .6f), alpha = if (dark) .04f else .12f) }
        for (k in 0 until 7) { val vx = ((k * w / 6f - cam * u * .7f) % w + w) % w; val len = u * (2f + 2.5f * scatter(k, 70)); val sway = sin(t * 1.3f + k) * u * .2f
            drawPath(Path().apply { moveTo(vx, 0f); quadraticTo(vx + sway, len * .5f, vx - sway * .5f, len) }, if (dark) Color(0xFF2A5A3A) else Color(0xFF4E9A45), style = Stroke(u * .1f))
            for (q in 1..3) drawOval(if (dark) Color(0xFF2E6A44) else Color(0xFF6CC25C), Offset(vx + sway * q / 3f - u * .15f, len * q / 3.5f), Size(u * .3f, u * .16f)) }
        drawRect(Brush.verticalGradient(listOf(Color(0xFF5A8A3A), Color(0xFF3A5A28)), ground, h), Offset(0f, ground), Size(w, h - ground))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4FB8D8), Color(0xFF2E7EA8)), ground + u * .35f, h), Offset(0f, ground + u * .35f), Size(w, u * .55f), alpha = .85f)
        for (k in 0 until 6) { val rx = ((k * w / 5f - cam * u + t * u * .6f) % w + w) % w; drawLine(Color.White, Offset(rx, ground + u * .6f), Offset(rx + u * .6f, ground + u * .6f), u * .04f, alpha = .5f) }
    }
}

private fun DrawScope.drawSwingHook(c: Offset, u: Float, jungle: Boolean, slides: Boolean, a: Offset, b: Offset, held: Boolean) {
    if (slides) { drawLine(Color(0xFF5A6070), Offset(a.x - u * .5f, 0f + u * .4f), Offset(b.x + u * .5f, u * .4f), u * .16f, StrokeCap.Round); drawLine(Color(0xFFB8C0D0), Offset(a.x - u * .5f, u * .36f), Offset(b.x + u * .5f, u * .36f), u * .05f) }
    val top = Offset(c.x, if (slides) u * .4f else 0f)
    if (jungle) drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + u * .3f, (top.y + c.y) / 2, c.x, c.y - u * .4f) }, Color(0xFF3E7A35), style = Stroke(u * .12f))
    else { drawLine(Color(0xFF4A4F60), top, c - Offset(0f, u * .4f), u * .07f) }
    val ring = if (jungle) Color(0xFFB98352) else Color(0xFFC8D0E0)
    drawCircle(Color.Black.copy(alpha = .25f), u * .42f, c + Offset(u * .05f, u * .07f), style = Stroke(u * .16f))
    drawCircle(Brush.linearGradient(listOf(lerp(ring, Color.White, .5f), ring, lerp(ring, Color.Black, .35f)), c - Offset(u * .4f, u * .4f), c + Offset(u * .4f, u * .4f)), u * .42f, c, style = Stroke(u * .16f))
    if (held) drawCircle(Color(0xFFFFE27A), u * .62f, c, style = Stroke(u * .06f), alpha = .8f)
    if (!jungle) drawRoundRect(Color(0xFFFFC21A), c - Offset(u * .14f, u * .62f), Size(u * .28f, u * .2f), CornerRadius(u * .05f))
    else for (k in listOf(-1f, 1f)) drawOval(Color(0xFF6CC25C), Offset(c.x + k * u * .3f - u * .18f, c.y - u * .62f), Size(u * .36f, u * .18f))
}

private fun DrawScope.drawSwingStar(c: Offset, r: Float, t: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x77FFE27A), Color.Transparent), c, r * 2f), r * 2f, c)
    rotate(sin(t * 2f) * 15f, c) { val p = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .48f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFC21A)), c.y - r, c.y + r)); drawPath(p, Color(0xFFC88A10), style = Stroke(r * .1f)) }
}

private fun DrawScope.drawSwingRing(c: Offset, u: Float, t: Float) {
    val k = .5f + .5f * sin(t * 5f)
    drawOval(Color(0xFF7FE3FF), Offset(c.x - u * .5f, c.y - u * 1.1f), Size(u, u * 2.2f), style = Stroke(u * .26f), alpha = .3f + .2f * k)
    drawOval(Brush.verticalGradient(listOf(Color.White, Color(0xFF5AC8FA)), c.y - u * 1.1f, c.y + u * 1.1f), Offset(c.x - u * .5f, c.y - u * 1.1f), Size(u, u * 2.2f), style = Stroke(u * .12f))
}

private fun DrawScope.drawSwingBouncer(c: Offset, u: Float, jungle: Boolean, age: Float) {
    val k = if (age < .3f) sin(age / .3f * PI.toFloat()) else 0f; val a = (1f - (age - .8f) / .4f).coerceIn(0f, 1f)
    if (jungle) { drawRect(Color(0xFFF2E6C8), Offset(c.x - u * .25f, c.y - u * 1.0f), Size(u * .5f, u * 1.0f), alpha = a)
        drawArc(Brush.verticalGradient(listOf(Color(0xFFFF7A6B), Color(0xFFD8452E)), c.y - u * 1.9f, c.y - u * .9f), 180f, 180f, true, Offset(c.x - u * 1.2f, c.y - u * (1.9f - k * .3f)), Size(u * 2.4f, u * (1.8f - k * .5f)), alpha = a)
        for (d in listOf(-.5f, .1f, .6f)) drawCircle(Color.White, u * .14f, Offset(c.x + d * u, c.y - u * 1.5f + k * u * .2f), alpha = a) }
    else { for (s in listOf(-1f, 1f)) drawLine(Color(0xFF5A6070), Offset(c.x + s * u * 1.2f, c.y), Offset(c.x + s * u * 1.2f, c.y - u * 1.3f), u * .1f, alpha = a)
        val p = Path().apply { moveTo(c.x - u * 1.4f, c.y - u * 1.3f); quadraticTo(c.x, c.y - u * (1.3f - k * .6f), c.x + u * 1.4f, c.y - u * 1.3f); lineTo(c.x + u * 1.2f, c.y - u * 1.6f); lineTo(c.x - u * 1.2f, c.y - u * 1.6f); close() }
        drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFFF6B6B), Color.White, Color(0xFFFF6B6B), Color.White, Color(0xFFFF6B6B)), c.x - u * 1.4f, c.x + u * 1.4f), alpha = a) }
}

private fun DrawScope.drawSwingFinish(p: Offset, u: Float, t: Float, ink: TextMeasurer) {
    for (s in listOf(-1f, 1f)) { drawRect(Brush.horizontalGradient(listOf(Color(0xFFFFF1D6), Color(0xFFD9C2A0)), p.x + s * u * 2f - u * .2f, p.x + s * u * 2f + u * .2f), Offset(p.x + s * u * 2f - u * .2f, p.y - u * 7f), Size(u * .4f, u * 7f)) }
    val banner = Path().apply { moveTo(p.x - u * 2.4f, p.y - u * 7.4f); lineTo(p.x + u * 2.4f, p.y - u * 7.4f + sin(t * 3f) * u * .1f); lineTo(p.x + u * 2.4f, p.y - u * 6.2f); lineTo(p.x - u * 2.4f, p.y - u * 6.2f + sin(t * 3f + 1f) * u * .1f); close() }
    drawPath(banner, Brush.horizontalGradient(listOf(Color(0xFFFF5A7A), Color(0xFFFFB14A)), p.x - u * 2.4f, p.x + u * 2.4f))
    readableText(ink, "Finish", Offset(p.x, p.y - u * 6.8f), u * .7f, Color.White)
    for (k in 0 until 8) { val c = if (k % 2 == 0) Color.White else Color(0xFF3F1B45); drawRect(c, Offset(p.x - u * 2f + k * u * .5f, p.y - u * .3f), Size(u * .5f, u * .3f)) }
}

/** The hero: a kid in a blue suit, a red cape and goggles. Hangs from the rope, stretches out in flight, flails on the way down. */
private fun DrawScope.drawSwingHero(c: Offset, u: Float, s: SwingState, hook: Offset?, extension: Float, t: Float, alpha: Float) {
    val r = u * .5f
    val ang = if (hook != null) atan2(hook.y - c.y, hook.x - c.x) * 180f / PI.toFloat() + 90f else (atan2(-s.vy, s.vx) * 180f / PI.toFloat()).let { (it * .45f).coerceIn(-50f, 50f) }
    val falling = hook == null && s.vy < -9f
    rotate(ang, c) {
        // Cape flutters behind.
        val flap = sin(t * 18f) * r * .2f
        drawPath(Path().apply { moveTo(c.x - r * .45f, c.y - r * .5f); quadraticTo(c.x - r * 1.6f, c.y + flap, c.x - r * 1.9f, c.y + r * .7f + flap); lineTo(c.x - r * .7f, c.y + r * .6f); close() }, Brush.horizontalGradient(listOf(Color(0xFFB71C1C), Color(0xFFE53935)), c.x - r * 1.9f, c.x), alpha = alpha)
        // Use the same local coordinates for the glove and the line. Rotation places
        // the hook straight above the hero, while the wrist stays clear of the face.
        val grip = c + Offset(.86f, -1.48f) * r
        if (hook != null) {
            val anchor = c - Offset(0f, (hook - c).getDistance())
            val end = grip + (anchor - grip) * extension
            drawLine(Color(0xFF3F1B45), grip, end, r * .25f, StrokeCap.Round, alpha = .8f * alpha)
            drawLine(Color(0xFFFFF4DE), grip, end, r * .13f, StrokeCap.Round, alpha = alpha)
        }
        val blue = Color(0xFF2E5AAC)
        val boot = Color(0xFFFFC21A)
        val tuck = (abs(s.vx) / 19f).coerceIn(0f, 1f)
        for (side in -1..1 step 2) {
            val k = side.toFloat()
            val bend = if (hook != null) .12f + tuck * .25f else .16f + .12f * sin(t * 7f + k)
            val hip = c + Offset(.2f * k, .38f) * r
            val knee = hip + Offset(.12f * k + bend, .46f) * r
            val foot = knee + Offset(.1f * k - bend * 1.5f, .44f - bend * .56f) * r
            drawLine(blue, hip, knee, r * .32f, StrokeCap.Round, alpha = alpha)
            drawLine(blue, knee, foot, r * .26f, StrokeCap.Round, alpha = alpha)
            drawLine(boot, foot, foot + Offset(.17f, .03f) * r, r * .31f, StrokeCap.Round, alpha = alpha)
        }
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A8CE8), Color(0xFF2E5AAC)), c.y - r * .6f, c.y + r * .6f), c - Offset(r * .5f, r * .6f), Size(r, r * 1.2f), CornerRadius(r * .4f), alpha = alpha)
        drawCircle(Color(0xFFFFC21A), r * .18f, c + Offset(0f, -r * .1f), alpha = alpha)
        for (side in -1..1 step 2) {
            val k = side.toFloat()
            val shoulder = c + Offset(.36f * k, -.36f) * r
            val wrist = when {
                hook != null && side == 1 -> grip
                hook != null -> c + Offset(-1.13f, .16f + .18f * sin(t * 6f)) * r
                falling -> c + Offset(k * (1f + .16f * sin(t * 16f)), -1.1f) * r
                side == 1 -> c + Offset(1.33f, -.52f + .09f * sin(t * 7f)) * r
                else -> c + Offset(-1.1f, .2f) * r
            }
            val elbow = if (hook != null && side == 1) c + Offset(.87f, -.81f) * r
                else (shoulder + wrist) * .5f + Offset(k * .12f, .16f) * r
            drawLine(blue, shoulder, elbow, r * .32f, StrokeCap.Round, alpha = alpha)
            drawLine(blue, elbow, wrist, r * .25f, StrokeCap.Round, alpha = alpha)
            drawCircle(Color(0xFF502D47), r * .23f, wrist, alpha)
            drawCircle(boot, r * .17f, wrist, alpha)
        }
        // Head with goggles.
        val hc = c - Offset(0f, r * 1.05f)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE3C8), Color(0xFFF2B58A)), hc - Offset(r * .15f, r * .15f), r * .7f), r * .55f, hc, alpha = alpha)
        drawArc(Color(0xFF5A3A22), 180f, 180f, true, hc - Offset(r * .56f, r * .6f), Size(r * 1.12f, r * .9f), alpha = alpha)
        drawRoundRect(Color(0xFF3F1B45), hc + Offset(-r * .5f, -r * .2f), Size(r * 1.0f, r * .14f), CornerRadius(r * .07f), alpha = alpha)
        for (k in listOf(-1f, 1f)) { drawCircle(Color(0xFF3F1B45), r * .2f, hc + Offset(k * r * .2f + r * .1f, -r * .12f), alpha = alpha); drawCircle(Color(0xFF9DE7FF), r * .14f, hc + Offset(k * r * .2f + r * .1f, -r * .12f), alpha = alpha); drawCircle(Color.White, r * .05f, hc + Offset(k * r * .2f + r * .06f, -r * .17f), alpha = alpha) }
        if (falling) drawOval(Color(0xFF6A2A3A), Offset(hc.x + r * .05f, hc.y + r * .18f), Size(r * .2f, r * .2f), alpha = alpha)
        else drawArc(Color(0xFF6A2A3A), 10f, 160f, false, Offset(hc.x - r * .1f, hc.y + r * .1f), Size(r * .4f, r * .25f), style = Stroke(r * .08f, cap = StrokeCap.Round), alpha = alpha)
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawSwingDemo(ink: TextMeasurer, t: Float, x: Float, y: Float, vx: Float, vy: Float, hook: Boolean, jungle: Boolean = false, stars: Boolean = true) {
    val st = SwingRules.new(if (jungle) 2 else 1, false, 1).copy(x = x, y = y, vx = vx, vy = vy)
    val r = SwingRun(st)
    val s2 = if (hook) r.target()?.let { st.copy(hook = it.id, rope = hypot(it.x - x, it.y - y)) } ?: st else st
    val v = SwingView(s2.x).also { it.time = t; it.shootAt = -1f }
    drawSwingScene(SwingRun(s2), v, Look.dark, ink, false, 999f, 0f)
}

internal val SwingHeroCover: DrawScope.(TextMeasurer) -> Unit = { ink -> clipRect { drawSwingDemo(ink, 1f, 14f, 8f, 8f, 4f, true) } }

internal val SwingHeroGuide = arcadeGuide(
    GuidePage("Hold to swing", "Hold anywhere to shoot a rope to the hook ahead, then swing on it.", 2.6f) { t, ink ->
        val k = (t % 2.6f) / 2.6f; val a = -1.1f + k * 2.2f; drawSwingDemo(ink, t, 16f + sin(a) * 6f, 13f - cos(a) * 6f, 8f, 0f, true); drawFinger(Offset(size.width * .7f, size.height * .75f), size.width * .1f, 1f, true) },
    GuidePage("Let go to fly", "Let go near the top of the swing to sail far. Then hold again for the next hook.", 2.6f) { t, ink ->
        val k = t % 2.6f; drawSwingDemo(ink, t, 14f + k * 6f, 9f + 4f * k - 2.4f * k * k, 8f, 4f - k * 4f, false) },
    GuidePage("Stars and rings", "Catch stars on the way. A blue ring gives a burst of speed.", 2.6f) { t, ink -> drawSwingDemo(ink, t, 26f + (t % 2.6f) * 3f, 7f, 9f, 0f, false, true) },
    GuidePage("Mind the ground", "Touch the ground and a bouncy awning throws you back up. In Endless, the run ends.", 2.6f) { t, ink ->
        val k = t % 2.6f; drawSwingDemo(ink, t, 20f + k * 4f, (1.2f + 6f * abs(sin(k * 1.4f))), 6f, 0f, false, true) }
)

private suspend fun swingWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
