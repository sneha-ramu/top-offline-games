package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class HopFalling(val x: Float, val y: Float, val w: Float, val at: Float)

private class HopView {
    val motes = Motes(260); var time = 0f; var cam = -99f; var landAt = -9f; var face = 1f
    val squash = HashMap<Int, Float>(); val falling = ArrayList<HopFalling>(); var gustAt = -9f; var lastHop = 0
    fun step(dt: Float) { time += dt; motes.step(dt); falling.removeAll { time - it.at > 1.4f } }
}

@Composable
internal fun SkyHopperGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SkyHopperBoard(game, state, store, endless) }
}

@Composable
private fun SkyHopperBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<SkyHopState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(HopRun(saved ?: HopRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { HopView() }; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var height by remember(session) { mutableIntStateOf(run.state.top.toInt()) }; var stars by remember(session) { mutableIntStateOf(run.state.stars) }; var round by remember(session) { mutableIntStateOf(0) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { height / 5; stars; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; hopWait(ms); if (cheer == s) cheer = null } }
    val goal = HopRules.goal(level).toInt()

    fun react() {
        val rng = view.motes.rng
        for (e in run.events) when (e.event) {
            HopEvent.HOP -> { store.playClip("sky_hop.wav", (view.lastHop++ % 3) - 1, .32f); view.landAt = view.time; view.squash[e.count] = view.time
                repeat(5) { view.motes.add(e.x + (rng.nextFloat() - .5f) * .6f, e.y, (rng.nextFloat() - .5f) * 2.4f, -rng.nextFloat() * 1.2f, .14f + rng.nextFloat() * .1f, .5f, Color.White, 0f, .3f, kind = 0) } }
            HopEvent.SPRING -> { store.playClip("sky_spring.wav", 0, .5f); view.landAt = view.time; view.squash[e.count] = view.time; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); shout("Boing!", 700) }
            HopEvent.CRUMBLE -> { store.playClip("sky_snap.wav", 0, .5f); view.landAt = view.time; run.plats.getOrNull(e.count)?.let { view.falling += HopFalling(e.x, e.y, it.w, view.time) }
                repeat(8) { view.motes.add(e.x + (rng.nextFloat() - .5f), e.y, (rng.nextFloat() - .5f) * 4f, -rng.nextFloat() * 3f, .06f, .7f, Color(0xFFB98A52), -9f, kind = 1) } }
            HopEvent.STAR -> { store.playClip("sky_star.wav", min(8, e.count % 9), .42f); repeat(10) { val a = rng.nextFloat() * 6.283f; view.motes.add(e.x, e.y, cos(a) * 3f, sin(a) * 3f, .08f, .5f, Color(0xFFFFE27A), 0f, kind = 2) } }
            HopEvent.BALLOON -> { store.playClip("sky_balloon.wav", 0, .45f); shout("Up, up and away!", 1100) }
            HopEvent.POP -> store.playClip("sky_pop.wav", 0, .45f)
            HopEvent.MILESTONE -> { shout("${e.count} m!", 900); store.playEffect(FoleyEffect.CANDY_CHIME, min(8, e.count / 50)) }
            HopEvent.BREEZE -> { store.playClip("sky_gust.wav", 0, .3f); view.gustAt = view.time }
            HopEvent.RESCUE -> { store.playClip("sky_gust.wav", 0, .5f); view.gustAt = view.time; haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Whoosh! The wind lifts you", 1300) }
            HopEvent.FALL -> store.playClip("sky_fall.wav", 0, .45f)
            HopEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal m! Level $level done!", 1500)
                val s = run.toState(); scope.launch { hopWait(1400); store.recordVaultWin(game, s.top.toInt() + s.stars * 10, "Level $level done!", when (s.fails) { 0 -> 3; 1, 2 -> 2; else -> 1 }) } }
            HopEvent.OVER -> { finished = true; val s = run.toState(); val score = s.top.toInt(); store.updateVaultBestScore(game, score); shout("Down you go!", 1200)
                scope.launch { hopWait(1500); store.recordVaultLoss(game, if (score > best && best > 0) "A new best!" else "A long way down", "You climbed $score m and caught ${s.stars} stars." + if (best > score) " Your best is $best m." else "") } }
        }
        run.events.clear()
    }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt); val s = run.state
        val t = s.cam; view.cam = if (view.cam < -50f) t else view.cam + (t - view.cam) * min(1f, dt * 10f)
        if (abs(s.vx) > .4f) view.face = if (s.vx > 0f) 1f else -1f
        if (s.top.toInt() != height) height = s.top.toInt(); if (s.stars != stars) stars = s.stars
    }) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() }
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; val t0 = view.time; while (view.time - t0 < 1.6f) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    ArcadeTable(tall = .56f..0.72f, wide = .6f..0.78f,
        top = { m, _ -> if (endless) GoalCard(m, "Endless  ·  Best ${max(best, height)} m", "$height m", if (best > 0) min(1f, height / best.toFloat()) else null, "$stars", "stars")
            else GoalCard(m, "Level $level  ·  Climb to $goal m", "$height m", min(1f, height / goal.toFloat()), "$stars", "stars") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = HopRun(HopRules.new(level, endless, Random.nextInt(1, 1_000_000))); height = 0; stars = 0; round++; view.cam = -99f; view.motes.clear(); clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { run.push = if (d) -1 else if (run.push == -1) 0 else run.push; if (d) clock.go(); true }; in RightKeys -> { run.push = if (d) 1 else if (run.push == 1) 0 else run.push; if (d) clock.go(); true }; Key.Spacebar -> { if (d) clock.go(); true }; else -> false } }
            .semantics { contentDescription = "Sky Hopper. Drag left and right to steer the hopper as it bounces up the clouds. $height metres, $stars stars." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); clock.go()
                val u = size.width / HopRules.WIDE; val x0 = d.position.x; val from = run.state.x
                // The hopper follows the finger's sideways movement, a little more than one to one.
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break
                    if (!finished) run.aim = HopRules.wrap(from + (c.position.x - x0) / u * 1.25f) }
                // Let go: the hopper keeps only its own drift, so lifting the finger never flicks it.
                run.aim = null
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawHopScene(run, view, dark, ink, endless, goal.toFloat(), best.toFloat(), clock.waiting && !clock.ran) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Tap to start", "Drag left and right to steer", show = !finished, at = BiasAlignment(0f, .1f))
            LevelGoalRibbon(if (endless) "Endless · How high can you hop?" else "Level $level · Climb to $goal m", "$level/$endless/$round", gone = !clock.waiting, icon = Icons.Rounded.Cloud)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** The sky's colours climb from morning blue through golden afternoon and sunset to a starry night, then round again. */
private fun hopSky(alt: Float, dark: Boolean): List<Color> {
    val bands = listOf(
        listOf(Color(0xFF6EC6F2), Color(0xFFA8DDF6), Color(0xFFE4F6F5)), listOf(Color(0xFF5FAEE8), Color(0xFFF6D28A), Color(0xFFFFE9C2)),
        listOf(Color(0xFF6A5FB8), Color(0xFFE98FA8), Color(0xFFFFC98A)), listOf(Color(0xFF1C2260), Color(0xFF3B3B8E), Color(0xFF7B5FA8))
    )
    val k = (alt / 160f).coerceAtLeast(0f); val i = floor(k).toInt(); val f = (k - i).let { it * it * (3 - 2 * it) }
    val a = bands[i % 4]; val b = bands[(i + 1) % 4]
    val mixed = a.indices.map { lerp(a[it], b[it], f) }
    return if (dark) mixed.map { lerp(it, Color(0xFF0B1030), .55f) } else mixed
}

private fun DrawScope.drawHopScene(r: HopRun, v: HopView, dark: Boolean, ink: TextMeasurer, endless: Boolean, goal: Float, best: Float, intro: Boolean, grow: Boolean = true) {
    val s = r.state; val u = size.width / HopRules.WIDE; val cam = if (v.cam < -50f) s.cam else v.cam
    val bottom = cam - 1f
    fun sy(y: Float) = size.height - (y - bottom) * u
    fun sx(x: Float) = x * u
    val viewTop = bottom + size.height / u
    if (grow) r.ensure(viewTop + 2f)
    // Sky and far things that slide by slower than the platforms.
    val sky = hopSky(cam, dark)
    drawRect(Brush.verticalGradient(sky, 0f, size.height))
    val night = max(0f, 1f - abs((cam.coerceAtLeast(0f) % 640f) / 160f - 3f))
    val starry = if (dark) 1f else night
    if (starry > 0f) for (k in 0 until 40) { val yy = (scatter(k, 3) * size.height + cam * u * .05f) % size.height; drawCircle(Color.White, u * (.02f + .03f * scatter(k, 4)), Offset(size.width * scatter(k, 2), yy), alpha = starry * (.4f + .5f * abs(sin(v.time + k)))) }
    // Sun or moon, staying put as you climb.
    val orb = Offset(size.width * .8f, size.height * .14f)
    if (dark || night > .5f) { drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF4C8), Color.Transparent), orb, u * 2f), u * 2f, orb); drawCircle(Color(0xFFFFF6DA), u * .6f, orb) }
    else { drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FFF3B0), Color.Transparent), orb, u * 2.4f), u * 2.4f, orb); drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFD06A)), orb.y - u * .7f, orb.y + u * .7f), u * .7f, orb) }
    // Far cloud banks at two depths.
    for (layer in 0..1) { val par = if (layer == 0) .25f else .5f; val gap = if (layer == 0) 7f else 5f; val first = floor((bottom * par) / gap).toInt() - 1
        for (i in first..first + (size.height / u / gap).toInt() + 3) { val wy = i * gap; val yy = size.height - (wy - bottom * par) * u; val xx = size.width * scatter(i, 51 + layer) + sin(v.time * .1f + i) * u * .5f
            drawPuffCloud(Offset(xx, yy), u * (if (layer == 0) .45f else .7f), Color.White.copy(alpha = (if (dark) .07f else .35f) * (1f - night * .7f) * (if (layer == 0) .7f else 1f))) } }
    // Birds and far balloons drift across.
    if (!dark && night < .5f) for (k in 0..1) { val bx = ((v.time * (.8f + k * .3f) * u + size.width * scatter(k + 7, 61)) % (size.width * 1.3f)) - size.width * .15f; val by = size.height * (.25f + .2f * k) + sin(v.time * 2f + k) * u * .2f; val flap = sin(v.time * 9f + k) * u * .12f
        drawLine(Color(0xFF3F4A6A), Offset(bx - u * .25f, by - flap), Offset(bx, by), u * .05f, StrokeCap.Round); drawLine(Color(0xFF3F4A6A), Offset(bx + u * .25f, by - flap), Offset(bx, by), u * .05f, StrokeCap.Round) }
    // Green hills at the very bottom of the climb.
    if (bottom < 12f) { val gy = sy(0f); val hill = Path()
        drawRidge(0f, gy + u * .4f, u * 1.6f, if (dark) Color(0xFF2D5A44) else Color(0xFF8ED27A), if (dark) Color(0xFF1E3D2E) else Color(0xFF5DAE4E), hill, 20) { x -> .5f + .5f * sin(x / size.width * 6f + 1f) }
        drawRect(if (dark) Color(0xFF1E3D2E) else Color(0xFF5DAE4E), Offset(0f, gy + u * .4f), Size(size.width, size.height)) }
    // Height marks every ten metres, the goal and the best.
    val m0 = max(10, (floor(bottom / 10f).toInt() + 1) * 10)
    var m = m0; while (m < viewTop) { val yy = sy(m.toFloat()); for (k in 0 until 10) drawLine(Color.White, Offset(k * size.width / 10f + u * .1f, yy), Offset(k * size.width / 10f + u * .45f, yy), u * .03f, alpha = .3f)
        readableText(ink, "$m m", Offset(u * .7f, yy - u * .3f), u * .32f, Color.White, alpha = .85f); m += 10 }
    if (!endless && goal in bottom..viewTop + 2f) drawHopGoal(sy(goal), u, v.time, ink)
    if (endless && best > 20f && best in bottom..viewTop) { val yy = sy(best); drawLine(Color(0xFFFFD54A), Offset(0f, yy), Offset(size.width, yy), u * .06f, alpha = .8f); readableText(ink, "Best", Offset(size.width - u * .9f, yy - u * .35f), u * .36f, Color(0xFFFFE89A)) }
    // Platforms, with whatever sits on them.
    for (p in r.plats) { if (p.y < bottom - 2f) continue; if (p.y > viewTop + 2f) break
        if (r.isBroken(p.id)) continue
        val px = p.xAt(s.time); val sq = v.squash[p.id]?.let { v.time - it }?.takeIf { it < .3f }?.let { sin(it / .3f * PI.toFloat()) * (1f - it / .3f) } ?: 0f
        for (wrapShift in listOf(-HopRules.WIDE, 0f, HopRules.WIDE)) { val cx = sx(px + wrapShift); if (cx < -u * 2f || cx > size.width + u * 2f) continue
            drawHopPlat(Offset(cx, sy(p.y) + sq * u * .12f), p, u, v.time, if (p.spring) v.squash[p.id]?.let { v.time - it } else null)
            if (p.star && !r.isTaken(p.id)) drawHopStar(Offset(cx, sy(p.y + 1.1f) + sin(v.time * 3f + p.id) * u * .08f), u * .32f, v.time + p.id)
            if (p.balloon && !r.isTaken(p.id)) drawHopBalloon(Offset(cx, sy(p.y + 1.6f) + sin(v.time * 2f + p.id) * u * .1f), u * .42f, v.time) } }
    for (f in v.falling) { val a = v.time - f.at; val yy = sy(f.y) + a * a * u * 9f; rotate(a * 70f, Offset(sx(f.x), yy)) { drawHopTwig(Offset(sx(f.x), yy), f.w, u, 1f - (a / 1.4f), true) } }
    // Puffs and bits behind the hopper.
    v.motes.each { mo -> val p = Offset(sx(mo.x), sy(mo.y)); when (mo.kind) {
        0 -> drawCircle(Color.White, mo.r * u * (1f + mo.k), p, alpha = (1f - mo.k) * .8f)
        1 -> drawLine(Color(0xFFB98A52), p, p + Offset(u * .12f, u * .04f), u * .04f, alpha = 1f - mo.k)
        else -> drawHopTwinkle(p, mo.r * u * 2f * (1f - mo.k), 1f - mo.k) } }
    // The wind that lifts you after a fall.
    val ga = v.time - v.gustAt
    if (ga < 1.2f) for (k in 0 until 6) { val yy = size.height * (1f - ga / 1.2f) + k * u * .9f - u * 2f; val xx = size.width * (.15f + .14f * k); drawLine(Color.White, Offset(xx, yy + u * 1.2f), Offset(xx + sin(k + ga * 6f) * u * .2f, yy), u * .08f, StrokeCap.Round, alpha = (1f - ga / 1.2f) * .7f) }
    // The hopper, also drawn on the far side when near an edge, so going off one side looks right.
    val hy = sy(s.y)
    for (wrapShift in listOf(-HopRules.WIDE, 0f, HopRules.WIDE)) { val hx = sx(s.x + wrapShift); if (hx < -u * 1.5f || hx > size.width + u * 1.5f) continue
        drawHopper(Offset(hx, hy), u, s, v, if (s.safe > 0f && sin(v.time * 30f) < 0f) .45f else if (intro) .9f else 1f) }
}

private fun DrawScope.drawHopGoal(y: Float, u: Float, t: Float, ink: TextMeasurer) {
    val cols = listOf(Color(0xFFFF6B6B), Color(0xFFFFB14A), Color(0xFFFFE15A), Color(0xFF6BD68A), Color(0xFF5AB8FF), Color(0xFFB07BFF))
    for ((i, c) in cols.withIndex()) drawLine(c, Offset(0f, y + i * u * .09f), Offset(size.width, y + i * u * .09f + sin(t * 2f + i) * u * .02f), u * .09f, alpha = .85f)
    for (k in listOf(.08f, .92f)) { val fx = size.width * k; drawLine(Color(0xFF8A5A32), Offset(fx, y), Offset(fx, y - u * 1.4f), u * .07f, StrokeCap.Round)
        val wave = sin(t * 5f + k * 9f) * u * .08f; drawPath(Path().apply { moveTo(fx, y - u * 1.4f); lineTo(fx + u * .7f * (if (k < .5f) 1f else -1f), y - u * 1.2f + wave); lineTo(fx, y - u * 1.0f); close() }, Color(0xFFFF5A7A)) }
    readableText(ink, "Goal", Offset(size.width / 2, y - u * .45f), u * .5f, Color(0xFFFFF1D6))
}

private fun DrawScope.drawHopPlat(c: Offset, p: HopPlat, u: Float, t: Float, springAge: Float?) {
    val w = p.w * u
    when (p.kind) {
        HopRules.CLOUD, HopRules.MOVER -> {
            val tint = if (p.kind == HopRules.MOVER) Color(0xFFFFE4F0) else Color.White
            drawOval(Color.Black.copy(alpha = .1f), Offset(c.x - w * .5f, c.y + u * .12f), Size(w, u * .3f))
            if (p.kind == HopRules.MOVER) for (s in listOf(-1f, 1f)) { val flap = sin(t * 10f + p.id) * .5f + .5f
                drawOval(Color(0xFFFFFFFF), Offset(c.x + s * w * .5f - (if (s < 0) u * .55f else 0f), c.y - u * .45f - flap * u * .2f), Size(u * .55f, u * (.25f + .2f * flap)), alpha = .95f) }
            val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - w * .5f, c.y - u * .28f, c.x + w * .5f, c.y + u * .2f, CornerRadius(u * .24f)))
                addOval(androidx.compose.ui.geometry.Rect(Offset(c.x - w * .32f, c.y - u * .2f), u * .3f)); addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + w * .02f, c.y - u * .3f), u * .38f)); addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + w * .3f, c.y - u * .18f), u * .26f)) }
            drawPath(body, Brush.verticalGradient(listOf(tint, lerp(tint, Color(0xFFB9CCEB), .55f)), c.y - u * .65f, c.y + u * .2f))
            drawPath(body, Color(0xFF8FA6CE), style = Stroke(u * .03f), alpha = .5f)
            drawCircle(Color.White, u * .1f, Offset(c.x + w * .0f, c.y - u * .5f), alpha = .9f)
            if (p.spring) drawHopSpring(Offset(c.x, c.y - u * .26f), u, springAge)
        }
        HopRules.BRANCH -> {
            drawRoundRect(Color.Black.copy(alpha = .12f), Offset(c.x - w * .5f, c.y + u * .06f), Size(w, u * .26f), CornerRadius(u * .13f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98352), Color(0xFF8A5A32), Color(0xFF5E3A1E)), c.y - u * .16f, c.y + u * .16f), Offset(c.x - w * .5f, c.y - u * .16f), Size(w, u * .32f), CornerRadius(u * .16f))
            for (k in 0 until 4) { val bx = c.x - w * .38f + k * w * .25f; drawLine(Color(0xFF5E3A1E), Offset(bx, c.y - u * .05f), Offset(bx + u * .2f, c.y + u * .02f), u * .03f, alpha = .6f) }
            drawCircle(Color(0xFF7A4E2A), u * .13f, Offset(c.x + w * .5f - u * .1f, c.y)); drawCircle(Color(0xFFD9A56E), u * .08f, Offset(c.x + w * .5f - u * .1f, c.y))
            for (k in listOf(-1f, 1f)) { val lc = Offset(c.x + k * w * .36f, c.y - u * .24f); rotate(k * 30f + sin(t * 2f + p.id) * 6f, lc) { drawOval(Brush.verticalGradient(listOf(Color(0xFF8BD06A), Color(0xFF4CA35A)), lc.y - u * .14f, lc.y + u * .14f), Offset(lc.x - u * .26f, lc.y - u * .13f), Size(u * .52f, u * .26f)) } }
        }
        else -> drawHopTwig(c, p.w, u, 1f, false)
    }
}

private fun DrawScope.drawHopTwig(c: Offset, pw: Float, u: Float, alpha: Float, broken: Boolean) {
    val w = pw * u
    for (k in 0..2) { val off = (k - 1) * u * .07f; drawLine(Color(0xFFD9B27A), Offset(c.x - w * .5f, c.y + off), Offset(c.x + w * .5f, c.y - off * .5f), u * .1f, StrokeCap.Round, alpha = alpha) }
    drawLine(Color(0xFF9A6E3E), Offset(c.x - w * .45f, c.y + u * .05f), Offset(c.x + w * .45f, c.y + u * .05f), u * .04f, alpha = alpha * .7f)
    if (!broken) for (k in listOf(-.15f, .2f)) drawLine(Color(0xFF6E4A24), Offset(c.x + w * k, c.y - u * .1f), Offset(c.x + w * k + u * .06f, c.y + u * .1f), u * .03f, alpha = alpha)
    drawOval(Color(0xFFD08A3A), Offset(c.x - w * .3f, c.y - u * .24f), Size(u * .3f, u * .16f), alpha = alpha * .9f)
}

private fun DrawScope.drawHopSpring(base: Offset, u: Float, age: Float?) {
    val stretch = if (age != null && age < .4f) 1f + .8f * sin(age / .4f * PI.toFloat()) * (1f - age / .4f) else 1f
    val h = u * .45f * stretch
    val p = Path(); for (k in 0..6) { val x = base.x + (if (k % 2 == 0) -1f else 1f) * u * .16f; val y = base.y - h * k / 6f; if (k == 0) p.moveTo(base.x - u * .16f, base.y) else p.lineTo(x, y) }
    drawPath(p, Color(0xFF7A8496), style = Stroke(u * .07f, cap = StrokeCap.Round)); drawPath(p, Color(0xFFDCE2EC), style = Stroke(u * .03f, cap = StrokeCap.Round))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF8A80), Color(0xFFD32F2F)), base.y - h - u * .12f, base.y - h + u * .02f), Offset(base.x - u * .3f, base.y - h - u * .12f), Size(u * .6f, u * .14f), CornerRadius(u * .07f))
}

private fun DrawScope.drawHopStar(c: Offset, r: Float, t: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FFE27A), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    rotate(sin(t * 2f) * 12f, c) {
        val p = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .48f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFC21A)), c.y - r, c.y + r)); drawPath(p, Color(0xFFC88A10), style = Stroke(r * .1f))
        drawCircle(Color.White, r * .14f, c - Offset(r * .25f, r * .3f), alpha = .8f) }
}

private fun DrawScope.drawHopTwinkle(c: Offset, r: Float, a: Float) { if (r <= 0f) return; drawLine(Color(0xFFFFF1A8), c - Offset(r, 0f), c + Offset(r, 0f), r * .25f, StrokeCap.Round, alpha = a); drawLine(Color(0xFFFFF1A8), c - Offset(0f, r), c + Offset(0f, r), r * .25f, StrokeCap.Round, alpha = a) }

private fun DrawScope.drawHopBalloon(c: Offset, r: Float, t: Float) {
    val sway = sin(t * 2f) * r * .15f
    drawPath(Path().apply { moveTo(c.x, c.y + r * 1.15f); quadraticTo(c.x + sway + r * .3f, c.y + r * 1.8f, c.x - sway, c.y + r * 2.6f) }, Color(0xFF6A6A7A), style = Stroke(r * .05f))
    drawOval(SafeBrush.radialGradient(listOf(Color(0xFFFF9AA2), Color(0xFFE53950), Color(0xFFA81F35)), c - Offset(r * .35f, r * .4f), r * 1.4f), Offset(c.x - r * .85f, c.y - r), Size(r * 1.7f, r * 2.1f))
    drawPath(Path().apply { moveTo(c.x - r * .15f, c.y + r * 1.2f); lineTo(c.x + r * .15f, c.y + r * 1.2f); lineTo(c.x, c.y + r * 1.05f); close() }, Color(0xFFA81F35))
    drawOval(Color.White.copy(alpha = .55f), Offset(c.x - r * .55f, c.y - r * .7f), Size(r * .35f, r * .6f))
}

/** The hopper: a round little sprout with big eyes. It stretches as it rises, squashes as it lands and throws its arms up as it falls. */
private fun DrawScope.drawHopper(c: Offset, u: Float, s: SkyHopState, v: HopView, alpha: Float) {
    val r = u * .42f; val land = (v.time - v.landAt).let { if (it < .22f) sin(it / .22f * PI.toFloat()) * (1f - it / .22f) else 0f }
    val stretch = (s.vy / HopRules.JUMP).coerceIn(-1f, 1.6f)
    val sy = 1f + .12f * max(0f, stretch) - .25f * land; val sxs = 1f - .08f * max(0f, stretch) + .22f * land
    val falling = s.vy < -4f && s.balloon <= 0f
    if (s.balloon > 0f) drawHopBalloon(c - Offset(r * .3f * v.face, r * 3.6f), u * .42f, v.time)
    drawOval(Color.Black.copy(alpha = .12f * alpha), Offset(c.x - r * .8f, c.y + r * .9f), Size(r * 1.6f, r * .3f))
    scale(sxs, sy, c + Offset(0f, r)) {
        // Arms: up when falling, out when rising.
        val armA = if (falling) -1f else .35f
        for (k in listOf(-1f, 1f)) drawLine(Color(0xFF3FA07A), c + Offset(k * r * .8f, 0f), c + Offset(k * r * 1.25f, r * armA * .8f - if (falling) r * .3f else 0f), r * .22f, StrokeCap.Round, alpha = alpha)
        // Feet.
        for (k in listOf(-1f, 1f)) drawOval(Color(0xFFFF9A4A), Offset(c.x + k * r * .45f - r * .28f, c.y + r * .72f), Size(r * .56f, r * .3f), alpha = alpha)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFB8F5C8), Color(0xFF5FD39A), Color(0xFF2E9A6A)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c, alpha = alpha)
        drawOval(Color(0xFFE8FFF0), Offset(c.x - r * .55f, c.y + r * .05f), Size(r * 1.1f, r * .8f), alpha = alpha * .8f)
        // Sprout on top.
        val sc = c - Offset(0f, r * .95f); val wag = sin(v.time * 6f) * 10f
        drawLine(Color(0xFF3F8A3E), sc, sc - Offset(0f, r * .35f), r * .09f, StrokeCap.Round, alpha = alpha)
        for (k in listOf(-1f, 1f)) rotate(k * (35f + wag * k), sc - Offset(0f, r * .35f)) { drawOval(Color(0xFF7ED957), Offset(sc.x - r * .02f + (if (k < 0) -r * .45f else 0f), sc.y - r * .5f), Size(r * .45f, r * .25f), alpha = alpha) }
        // Face looks where it is going.
        val look = v.face * r * .12f
        for (k in listOf(-1f, 1f)) { val ec = c + Offset(k * r * .36f + look, -r * .15f)
            drawOval(Color.White, Offset(ec.x - r * .24f, ec.y - r * .3f), Size(r * .48f, r * .6f), alpha = alpha)
            drawCircle(Color(0xFF203040), r * .16f, ec + Offset(look * .6f, if (falling) -r * .08f else r * .04f), alpha = alpha); drawCircle(Color.White, r * .06f, ec + Offset(look * .6f - r * .06f, -r * .06f), alpha = alpha) }
        for (k in listOf(-1f, 1f)) drawCircle(Color(0xFFFF8FA8), r * .14f, c + Offset(k * r * .62f + look, r * .2f), alpha = alpha * .5f)
        if (falling) drawOval(Color(0xFF6A2A3A), Offset(c.x - r * .1f + look, c.y + r * .2f), Size(r * .2f, r * .24f), alpha = alpha)
        else drawArc(Color(0xFF6A2A3A), 10f, 160f, false, Offset(c.x - r * .22f + look, c.y + r * .05f), Size(r * .44f, r * .3f), style = Stroke(r * .08f, cap = StrokeCap.Round), alpha = alpha)
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawHopDemo(ink: TextMeasurer, t: Float, x: Float, y: Float, vy: Float, plats: List<HopPlat>, balloon: Float = 0f, cam: Float = 0f) {
    val r = HopRun(SkyHopState(x = x, y = y, vy = vy, cam = cam, balloon = balloon, time = t, seed = 3)); r.plats.clear(); r.plats.addAll(plats.sortedBy { it.y })
    val v = HopView().also { it.time = t; it.cam = cam; it.face = 1f }
    drawHopScene(r, v, Look.dark, ink, true, 999f, 0f, false, grow = false)
}

private val HopDemoPlats = listOf(HopPlat(0, 5f, 0f, 12f, HopRules.BRANCH, false, false, false), HopPlat(1, 3f, 3f, 2f, HopRules.CLOUD, false, true, false), HopPlat(2, 7f, 5.8f, 2f, HopRules.BRANCH, false, false, false),
    HopPlat(3, 4.5f, 8.6f, 2f, HopRules.CLOUD, true, false, false), HopPlat(4, 7.5f, 11.6f, 1.6f, HopRules.TWIG, false, false, false), HopPlat(5, 2.5f, 13.5f, 2f, HopRules.MOVER, false, true, false, .8f, 1.5f, 0f))

internal val SkyHopperCover: DrawScope.(TextMeasurer) -> Unit = { ink -> clipRect { drawHopDemo(ink, 1f, 4.6f, 4.9f, 5f, HopDemoPlats, cam = .7f) } }

internal val SkyHopperGuide = arcadeGuide(
    GuidePage("Bounce on clouds", "The hopper bounces by itself on every cloud and branch it lands on.", 2.2f) { t, ink ->
        val k = (t % 1.1f) / 1.1f; val y = 3f + 3.8f * sin(k * PI.toFloat()); drawHopDemo(ink, t, 3f, y, cos(k * PI.toFloat()) * 10f, HopDemoPlats) },
    GuidePage("Drag to steer", "Drag left and right. Off one side, you come back in at the other.", 3f) { t, ink ->
        val k = t % 3f; val x = 5f + sin(k / 3f * 2f * PI.toFloat()) * 3f; drawHopDemo(ink, t, x, 4f + 2f * abs(sin(k * 3f)), 2f, HopDemoPlats)
        drawFinger(Offset(size.width * (.5f + sin(k / 3f * 2f * PI.toFloat()) * .3f), size.height * .85f), size.width * .12f, 1f, true) },
    GuidePage("Springs and twigs", "A spring throws you high. A dry twig holds only once, then falls.", 2.4f) { t, ink ->
        val k = t % 2.4f; drawHopDemo(ink, t, 4.5f, 8.6f + 6f * sin(min(1f, k / 1.2f) * PI.toFloat() / 2f), 10f, HopDemoPlats, cam = 2f + k * 2f) },
    GuidePage("Stars and balloons", "Catch stars on the way. A balloon carries you up for a while.", 2.4f) { t, ink ->
        drawHopDemo(ink, t, 3f, 6f + (t % 2.4f) * 2f, 6f, HopDemoPlats + HopPlat(6, 6.5f, 8f, 2f, HopRules.CLOUD, false, false, true), balloon = 1f, cam = 1f) }
)

private suspend fun hopWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
