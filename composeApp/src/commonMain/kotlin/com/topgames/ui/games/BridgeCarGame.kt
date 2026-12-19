package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class BridgeView { val dust = Motes(160); val path = Path(); var time = 0f; var shake = 0f; var joy = 0f; var fear = 0f; var motor = 0f
    fun step(dt: Float) { time += dt; dust.step(dt); shake = max(0f, shake - dt * 2.5f); if (joy > 0f) joy += dt; if (fear > 0f) fear += dt; motor -= dt } }

@Composable
internal fun BridgeCarGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BridgeCarBoard(game, state, store, endless) }
}

@Composable
private fun BridgeCarBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<BridgeCarState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var progress by remember(session) { mutableStateOf(saved ?: BridgeCar.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var run by remember(session) { mutableStateOf(BridgeRun(BridgeCar.level(progress))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { BridgeView() }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var phase by remember(session) { mutableIntStateOf(0) }; var hint by remember(session) { mutableStateOf(false) }; var usedHint by remember(session) { mutableStateOf(false) }
    var ink by remember(session) { mutableStateOf(1f) }; var way by remember(session) { mutableStateOf(0f) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var board by remember { mutableStateOf(Size.Zero) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }
    LaunchedEffect(session) { delay(300); clock.go() }
    fun fresh(p: BridgeCarState) { progress = p; run = BridgeRun(BridgeCar.level(p)); phase = 0; ink = 1f; view.joy = 0f; view.fear = 0f; view.dust.clear() }

    fun react() {
        val u = min(board.width / BridgeCar.W, board.height / BridgeCar.H); val ox = (board.width - u * BridgeCar.W) / 2; val oy = (board.height - u * BridgeCar.H) / 2
        fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        for (e in run.events) when (e.event) {
            BridgeEvent.DRAWN -> { phase = 1; store.playClip("doggy_whoosh.wav", 0, .4f) }
            BridgeEvent.LAND -> { store.playClip("beam_thunk.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); repeat(10) { val a = view.dust.rng.nextFloat() * 3.14f + 3.14f; view.dust.add(e.x + (view.dust.rng.nextFloat() - .5f) * 2f, e.y + .2f, cos(a) * 1.4f, sin(a) * 1.2f, .12f, .7f, if (dark) Color(0xFF8A7A9A) else Color(0xFFD9C4A0), -1f, .25f) } }
            BridgeEvent.GO -> { phase = 2; store.playClip("car_motor.wav", 0, .35f); view.motor = .9f }
            BridgeEvent.BUMP -> store.playClip("arcade_bump.wav", Random.nextInt(-2, 3), .25f)
            BridgeEvent.WIN -> { phase = 3; view.joy = .01f; store.playClip("arcade_flag.wav", 0, .7f); store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val c = at(run.level.flagX, run.level.groundAt(run.level.flagX) - 2f); sparks.burst(c, Color(0xFFFFD54A), u, 18, 1.4f); sparks.burst(c, Color(0xFFFF7AA8), u, 12, 1.2f)
                if (endless) { val n = progress.crossed + 1; store.updateVaultBestScore(game, n); shout("Across! Here comes the next gap"); scope.launch { delay(1900); fresh(progress.copy(crossed = n, tries = 0)) } }
                else { finished = true; val stars = min(if (usedHint) 2 else 3, BridgeCar.stars(run.length, run.level)); shout(if (stars == 3) "Perfect bridge!" else "Made it!"); scope.launch { delay(1500); store.recordVaultWin(game, 100 + stars * 50, "Made it across!", stars) } } }
            BridgeEvent.FALL, BridgeEvent.FLIP, BridgeEvent.STUCK -> { phase = 4; view.fear = .01f; view.shake = if (e.event == BridgeEvent.FALL) .8f else .4f; store.playClip(if (e.event == BridgeEvent.FALL) "tug_splash.wav" else "arcade_bump.wav", -3, .6f)
                if (e.event == BridgeEvent.FALL) sparks.burst(at(e.x, BridgeCar.H - .6f), Color(0xFF8FD3FF), u, 16, 1.3f)
                val why = when (e.event) { BridgeEvent.FALL -> "Splash! Draw again"; BridgeEvent.FLIP -> "Tipped over! Draw again"; else -> "Stuck! Draw again" }
                if (endless) { finished = true; val n = progress.crossed; store.updateVaultBestScore(game, n); scope.launch { delay(1500); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Oh no", "You crossed $n " + (if (n == 1) "gap" else "gaps") + "." + if (best > n) " Your best is $best." else "") } }
                else { shout(why); scope.launch { delay(1800); fresh(progress.copy(tries = progress.tries + 1)) } } }
        }
        run.events.clear()
        // Match the axle midpoint used by BridgeRun for the finish line.
        val carCentre = (run.cx[0] + run.cx[1]) * .5f
        way = ((carCentre - run.level.carX) / (run.level.flagX - run.level.carX)).coerceIn(0f, 1f)
        if (run.driving && !run.over && view.motor <= 0f) { view.motor = .95f; store.playClip("car_motor.wav", 0, .3f) }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }) { run.step(1f / BridgeCar.HZ) }

    val lv = run.level
    ArcadeTable(tall = .62f..0.80f, wide = .62f..1.0f,
        top = { m, wide -> GoalCard(m, if (endless) "Gaps crossed  ·  Best ${max(best, progress.crossed)}" else "Level $level  ·  ${lv.name}",
            when (phase) { 0 -> if (wide) "Draw" else "Draw a bridge"; 1 -> "Building"; 2 -> "Off it goes!"; 3 -> "Across!"; else -> "Oh no" },
            if (phase == 0) ink else way, if (phase == 0) "${(ink * 100).toInt()}%" else "${(way * 100).toInt()}%", if (phase == 0) "ink" else "there", low = phase == 0 && ink < .2f) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Draw again", ready = !finished && phase != 3 && phase != 4) { store.playTap(); fresh(progress) } },
            { if (!endless) ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint, ready = phase == 0 && !finished) { store.playTap(); hint = !hint; if (hint) usedHint = true } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && phase == 0) }) }
    ) { _ ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A little car on one side of a gap and a flag on the other. Draw one line to make a bridge; the car drives off when it settles" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished || run.drawn) return@awaitEachGesture
                val drawing = run
                val u = min(size.width / BridgeCar.W, size.height / BridgeCar.H); val ox = (size.width - u * BridgeCar.W) / 2; val oy = (size.height - u * BridgeCar.H) / 2
                fun put(p: Offset) { if (run.draw((p.x - ox) / u, (p.y - oy) / u)) { ink = run.inkLeft / run.inkMax; if (Random.nextInt(4) == 0) store.playClip("doggy_pen.wav", Random.nextInt(4), .18f) } }
                clock.go(); put(d.position); d.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    if (drawing !== run) return@awaitEachGesture
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    put(c.position)
                    c.consume()
                    if (!c.pressed) break
                }
                if (run.ink.size < 2 || run.length < .36f) {
                    // A single tap is not a bridge. Leave the car waiting for a usable stroke.
                    run = BridgeRun(run.level)
                    ink = 1f
                    store.showToast("Drag from one ring to the other")
                } else run.finish()
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { board = size; clock.frame; drawBridgeScene(run, view, clock, dark, hint) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Gap ${progress.crossed + 1}: draw a bridge to the flag" else "Join the two rings to cross", "$level/$endless/${progress.crossed}", gone = run.ink.isNotEmpty(), icon = Icons.Rounded.DirectionsCar)
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawBridgeScene(r: BridgeRun, v: BridgeView, clock: GameClock, dark: Boolean, hint: Boolean) {
    val u = min(size.width / BridgeCar.W, size.height / BridgeCar.H); val ox = (size.width - u * BridgeCar.W) / 2; val oy = (size.height - u * BridgeCar.H) / 2
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time; val sh = if (v.shake > 0f) sin(t * 40f) * v.shake * u * .05f else 0f
    fun at(x: Float, y: Float) = Offset(ox + x * u + sh, oy + y * u)
    drawBridgeSky(dark, u, oy, t)
    drawBridgeRiver(dark, u, oy, t)
    for (land in r.level.lands) drawBridgeLand(land, ::at, u, dark, v.path)
    val lv = r.level
    if (!r.drawn && lv.known.size >= 2) {
        val radius = u * (.32f + .045f * sin(t * 4f))
        for (end in listOf(lv.known.first(), lv.known.last())) {
            val pin = at(end.first, end.second)
            val joined = r.ink.any { (x, y) -> (at(x, y) - pin).getDistance() <= radius }
            if (joined) drawCircle(Color(0x6611A183), radius * 1.6f, pin)
            drawCircle(if (joined) Color(0xFF087262) else Color(0x963B2855), radius, pin)
            drawCircle(Color(0xFFFFE995), radius * .77f, pin, style = Stroke(.08f * u))
            drawCircle(Color.White, .10f * u, pin)
        }
    }
    drawBridgeFlag(at(lv.flagX, lv.groundAt(lv.flagX)), u, t, dark, v.joy)
    if (hint && !r.drawn) { val p = lv.known; for (j in 1 until p.size) drawLine(Color.White, at(p[j - 1].first, p[j - 1].second), at(p[j].first, p[j].second), u * .12f, StrokeCap.Round, alpha = .45f + .2f * sin(t * 4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .28f, u * .2f))) }
    // The beam: a pencil line while drawing, then a wooden plank.
    v.path.rewind()
    if (!r.drawn) { r.ink.forEachIndexed { i, (x, y) -> val p = at(x, y); if (i == 0) v.path.moveTo(p.x, p.y) else v.path.lineTo(p.x, p.y) }
        drawPath(v.path, Color.Black, style = Stroke(u * BridgeCar.LINE * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .15f)
        drawPath(v.path, if (dark) Color(0xFFF2E9FF) else Color(0xFF3B2A20), style = Stroke(u * BridgeCar.LINE * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (r.ink.isNotEmpty()) { val p = at(r.ink.last().first, r.ink.last().second); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = .6f), Color.Transparent), p, u * .7f), u * .7f, p) } }
    else { val a = r.pangle + (r.angle - r.pangle) * k; val cx = r.pbx + (r.bx - r.pbx) * k; val cy = r.pby + (r.by - r.pby) * k; val pts = r.local.indices.map { val (x, y) = r.world(it, a, cx, cy); at(x, y) }; drawBridgeBeam(pts, u, dark, v.path) }
    drawBridgeCarBody(r, ::at, u, k, dark, if (v.joy > 0f) 2 else if (v.fear > 0f) 3 else if (r.driving) 1 else 0, t)
    v.dust.each { m -> drawCircle(m.color, m.r * u, at(m.x, m.y), alpha = (1f - m.k) * .7f) }
}

private fun DrawScope.drawBridgeSky(dark: Boolean, u: Float, oy: Float, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1A1E4A), Color(0xFF3B3470), Color(0xFF7A5A86)) else listOf(Color(0xFF7FC6F0), Color(0xFFBFE6F7), Color(0xFFFFF0D6))))
    val orb = Offset(w * .8f, oy + u * 1.8f)
    if (dark) { for (i in 0 until 40) drawCircle(Color.White, u * (.02f + .03f * scatter(i, 3)), Offset(scatter(i, 4) * w, scatter(i, 5) * h * .55f), alpha = (.3f + .5f * scatter(i, 6)) * (.7f + .3f * sin(t * 2f + i))); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF2C8), Color.Transparent), orb, u * 2f), u * 2f, orb); drawCircle(Color(0xFFFFF2C8), u * .7f, orb) }
    else { drawCircle(SafeBrush.radialGradient(listOf(Color(0xAAFFF6C8), Color.Transparent), orb, u * 3f), u * 3f, orb); drawCircle(Color(0xFFFFF0A8), u * .75f, orb) }
    for (i in 0 until 3) drawPuffCloud(Offset(((scatter(i, 7) * w + t * u * .18f * (i + 1)) % (w + u * 4)) - u * 2, oy + u * (1.2f + i * 1.1f)), u * (.5f + .2f * i), if (dark) Color(0xFF8A7AB8).copy(alpha = .3f) else Color.White.copy(alpha = .85f))
    // Far hills in two rows.
    val p = Path()
    drawRidge(t * 2f, oy + u * 7.0f, u * 1.6f, if (dark) Color(0xFF433E7A) else Color(0xFFB4D8C8), if (dark) Color(0xFF2E2A5A) else Color(0xFF9CC8B4), p) { x -> (.5f + .5f * sin(x / u * .5f)) * (.6f + .4f * sin(x / u * .17f + 1f)) }
    drawRidge(0f, oy + u * 8.2f, u * 1.2f, if (dark) Color(0xFF3A4A6A) else Color(0xFF8EC48A), if (dark) Color(0xFF2A3654) else Color(0xFF74AE70), p) { x -> (.5f + .5f * sin(x / u * .7f + 2f)) * (.7f + .3f * sin(x / u * .23f)) }
}

private fun DrawScope.drawBridgeRiver(dark: Boolean, u: Float, oy: Float, t: Float) {
    val top = oy + u * 11.6f; val w = size.width
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2A4A7A), Color(0xFF15264A)) else listOf(Color(0xFF6FC6E8), Color(0xFF2E86C1)), top, size.height), Offset(0f, top), Size(w, size.height - top))
    for (j in 0 until 3) { val y = top + u * (.15f + j * .4f); var x = -u + ((t * u * (.4f + j * .2f)) % (u * 1.4f)); while (x < w) { drawArc(Color.White.copy(alpha = .35f - j * .08f), 200f, 140f, false, Offset(x, y), Size(u * .7f, u * .2f), style = Stroke(u * .04f, cap = StrokeCap.Round)); x += u * 1.4f } }
}

/** Earth in layers under a grassy top. */
private fun DrawScope.drawBridgeLand(land: BridgeLand, at: (Float, Float) -> Offset, u: Float, dark: Boolean, p: Path) {
    p.rewind(); land.poly.forEachIndexed { i, (x, y) -> val q = at(x, y); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
    val top = land.top.minOf { it.second }; val y0 = at(0f, top).y
    val earth = if (dark) listOf(Color(0xFF6A4E5E), Color(0xFF4A3646), Color(0xFF33243A)) else listOf(Color(0xFFD9A86A), Color(0xFFB57A45), Color(0xFF8A5530))
    drawPath(p, Brush.verticalGradient(earth, y0, size.height))
    clipPath(p) {
        for (j in 0 until 7) { val y = y0 + u * (.6f + j * .75f); drawLine(Color.Black.copy(alpha = .10f), Offset(0f, y), Offset(size.width, y + u * .12f), u * .16f) ; drawLine(Color.White.copy(alpha = .08f), Offset(0f, y + u * .16f), Offset(size.width, y + u * .28f), u * .05f) }
        for (j in 0 until 18) { val a = at(land.top.first().first + scatter(j, 71) * (land.top.last().first - land.top.first().first), top + .8f + scatter(j, 72) * 4f); drawOval(Color.Black.copy(alpha = .12f), Offset(a.x, a.y), Size(u * (.2f + .3f * scatter(j, 73)), u * .14f)) }
        val side = Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .18f), Color.Transparent), at(land.top.first().first, 0f).x, at(land.top.first().first, 0f).x + u * .5f)
        drawRect(side, Offset(at(land.top.first().first, 0f).x, y0), Size(u * .5f, size.height))
    }
    // Grass along the top.
    val g = Path(); land.top.forEachIndexed { i, (x, y) -> val q = at(x, y); if (i == 0) g.moveTo(q.x, q.y) else g.lineTo(q.x, q.y) }
    val grass = if (dark) Color(0xFF3A7A5A) else Color(0xFF6CC85A)
    drawPath(g, lerp(grass, Color.Black, .25f), style = Stroke(u * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(g, grass, style = Stroke(u * .24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(g, lerp(grass, Color.White, .35f), style = Stroke(u * .06f, cap = StrokeCap.Round), alpha = .8f)
    val (x0, _) = land.top.first(); val x1 = land.top.last().first; var x = x0 + .2f; var i = 0
    while (x < x1 - .1f) { val q = at(x, land.groundY(x)); drawLine(grass, q, q + Offset(-u * .06f, -u * .22f), u * .05f, StrokeCap.Round); drawLine(grass, q, q + Offset(u * .08f, -u * .18f), u * .05f, StrokeCap.Round)
        if (i % 5 == 2) { drawCircle(if (i % 2 == 0) Color(0xFFFFE07A) else Color.White, u * .07f, q + Offset(0f, -u * .2f)) }; x += .45f + scatter(i, 74) * .3f; i++ }
}

private fun BridgeLand.groundY(x: Float): Float { val seg = top.zipWithNext().firstOrNull { x >= it.first.first && x <= it.second.first } ?: return top.first().second; val k = (x - seg.first.first) / (seg.second.first - seg.first.first).coerceAtLeast(1e-4f); return seg.first.second + (seg.second.second - seg.first.second) * k }

/** The drawn beam as a wooden plank with joints and nails. */
private fun DrawScope.drawBridgeBeam(pts: List<Offset>, u: Float, dark: Boolean, p: Path) {
    if (pts.size < 2) return
    p.rewind(); pts.forEachIndexed { i, q -> if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
    val wood = if (dark) Color(0xFFB0805A) else Color(0xFFD9A066)
    drawPath(p, Color.Black, style = Stroke(u * BridgeCar.LINE * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .2f)
    drawPath(p, lerp(wood, Color.Black, .45f), style = Stroke(u * BridgeCar.LINE * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, wood, style = Stroke(u * BridgeCar.LINE * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, lerp(wood, Color.White, .35f), style = Stroke(u * BridgeCar.LINE * .5f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .7f)
    var walked = 0f; var next = u * .7f
    for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; val d = hypot(b.x - a.x, b.y - a.y); while (walked + d >= next) { val f = (next - walked) / d; val q = a + (b - a) * f; val n = Offset(-(b.y - a.y) / d, (b.x - a.x) / d) * (u * BridgeCar.LINE * .95f)
        drawLine(lerp(wood, Color.Black, .4f), q - n, q + n, u * .035f); next += u * .7f }; walked += d }
    for (q in listOf(pts.first(), pts.last())) { drawCircle(Color(0xFF5A5A6A), u * .07f, q); drawCircle(Color.White.copy(alpha = .6f), u * .025f, q - Offset(u * .02f, u * .02f)) }
}

private fun DrawScope.drawBridgeFlag(foot: Offset, u: Float, t: Float, dark: Boolean, joy: Float) {
    val top = foot - Offset(0f, u * 2.4f)
    drawLine(Color.Black.copy(alpha = .2f), foot + Offset(u * .06f, 0f), top + Offset(u * .06f, u * .06f), u * .1f)
    drawLine(if (dark) Color(0xFFCFD6E6) else Color(0xFFF4F6FA), foot, top, u * .08f, StrokeCap.Round)
    drawCircle(Color(0xFFFFC94A), u * .1f, top)
    val cols = 5; val rows = 3; val fw = u * 1.4f; val fh = u * .9f; val speed = if (joy > 0f) 9f else 4f
    for (cI in 0 until cols) for (rI in 0 until rows) { val x0 = cI / cols.toFloat(); val x1 = (cI + 1) / cols.toFloat(); fun wave(x: Float) = sin(t * speed - x * 5f) * u * .1f * x
        val p = Path().apply { moveTo(top.x + x0 * fw, top.y + u * .08f + rI * fh / rows + wave(x0)); lineTo(top.x + x1 * fw, top.y + u * .08f + rI * fh / rows + wave(x1)); lineTo(top.x + x1 * fw, top.y + u * .08f + (rI + 1) * fh / rows + wave(x1)); lineTo(top.x + x0 * fw, top.y + u * .08f + (rI + 1) * fh / rows + wave(x0)); close() }
        drawPath(p, if ((cI + rI) % 2 == 0) Color(0xFF2A2340) else Color.White) }
}

/**
 * The little car: a round red runabout with a bear cub at the wheel. [mood] 0 waiting, 1 driving, 2 cheering, 3 scared.
 */
private fun DrawScope.drawBridgeCarBody(r: BridgeRun, at: (Float, Float) -> Offset, u: Float, k: Float, dark: Boolean, mood: Int, t: Float) {
    fun pt(i: Int) = at(r.lx[i] + (r.cx[i] - r.lx[i]) * k, r.ly[i] + (r.cy[i] - r.ly[i]) * k)
    val w0 = pt(0); val w1 = pt(1); val t0 = pt(2); val t1 = pt(3); val mid = (w0 + w1) / 2f; val ang = atan2(w1.y - w0.y, w1.x - w0.x) * 57.3f; val wr = BridgeCar.WHEEL * u
    val upLen = hypot((t0.x + t1.x) / 2 - mid.x, (t0.y + t1.y) / 2 - mid.y)
    drawCarBody(mid, ang, u, wr, upLen, dark, mood, t)
    for (w in listOf(w0, w1)) drawBridgeWheel(w, wr, r.roll * 57.3f)
}

private fun DrawScope.drawCarBody(mid: Offset, ang: Float, u: Float, wr: Float, upLen: Float, dark: Boolean, mood: Int, t: Float) {
    rotate(ang, mid) {
        val base = mid.y - wr * .2f; val red = Color(0xFFE8455C)
        // The bear cub at the wheel.
        val head = Offset(mid.x - u * .05f, base - upLen - u * .1f + (if (mood == 2) sin(t * 10f) * u * .05f else 0f)); val fur = Color(0xFFC98A52)
        for (s in listOf(-1f, 1f)) drawCircle(fur, u * .12f, head + Offset(s * u * .2f, -u * .2f))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE6B27A), fur), head - Offset(u * .08f, u * .08f), u * .4f), u * .28f, head)
        drawOval(Color(0xFFF6DDB8), Offset(head.x - u * .02f, head.y - u * .02f), Size(u * .26f, u * .18f))
        drawCircle(Color(0xFF2A1A10), u * .045f, head + Offset(u * .1f, u * .03f))
        when (mood) { 2 -> { drawArc(Color(0xFF2A1A10), 200f, 140f, false, head + Offset(-u * .1f, -u * .1f), Size(u * .12f, u * .08f), style = Stroke(u * .03f)); drawLine(fur, head + Offset(u * .2f, u * .1f), head + Offset(u * .4f, -u * .35f), u * .1f, StrokeCap.Round) }
            3 -> { drawCircle(Color.White, u * .07f, head + Offset(-u * .04f, -u * .06f)); drawCircle(Color(0xFF2A1A10), u * .035f, head + Offset(-u * .04f, -u * .06f)) }
            else -> drawCircle(Color(0xFF2A1A10), u * .035f, head + Offset(-u * .04f, -u * .06f)) }
        // Windscreen and body.
        val glass = Path().apply { moveTo(mid.x + u * .05f, base - upLen * .55f); lineTo(mid.x + u * .3f, base - upLen * .55f); lineTo(mid.x + u * .12f, base - upLen - u * .05f); lineTo(mid.x + u * .05f, base - upLen - u * .05f); close() }
        drawPath(glass, Color(0xFFBFE8FF).copy(alpha = .75f)); drawPath(glass, Color.White, style = Stroke(u * .03f))
        val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(mid.x - u * .82f, base - upLen * .62f, mid.x + u * .82f, base + wr * .25f, CornerRadius(u * .26f))) }
        drawPath(body, Color.Black.copy(alpha = .2f), style = Stroke(u * .06f))
        drawPath(body, Brush.verticalGradient(listOf(lerp(red, Color.White, .3f), red, lerp(red, Color.Black, .3f)), base - upLen * .62f, base + wr * .25f))
        drawLine(Color.White.copy(alpha = .6f), Offset(mid.x - u * .6f, base - upLen * .52f), Offset(mid.x + u * .5f, base - upLen * .52f), u * .05f, StrokeCap.Round)
        drawRoundRect(Color(0xFFFFE07A), Offset(mid.x + u * .66f, base - upLen * .38f), Size(u * .14f, u * .12f), CornerRadius(u * .05f))
        if (dark) drawPath(Path().apply { moveTo(mid.x + u * .8f, base - upLen * .32f); lineTo(mid.x + u * 2.8f, base - upLen * .9f); lineTo(mid.x + u * 2.8f, base + u * .3f); close() }, Brush.horizontalGradient(listOf(Color(0xFFFFF0B0).copy(alpha = .35f), Color.Transparent), mid.x + u * .8f, mid.x + u * 2.8f))
        drawRoundRect(Color(0xFF3A2A40), Offset(mid.x - u * .86f, base - upLen * .2f), Size(u * .1f, u * .16f), CornerRadius(u * .04f))
    }
}

private fun DrawScope.drawBridgeWheel(c: Offset, r: Float, turn: Float) {
    drawCircle(Color(0xFF2A2430), r, c); drawCircle(Color(0xFF4A4250), r * .82f, c, style = Stroke(r * .08f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF2F4F8), Color(0xFF9AA4B4)), c - Offset(r * .15f, r * .15f), r * .6f), r * .5f, c)
    rotate(turn, c) { for (j in 0 until 4) drawLine(Color(0xFF6A7080), c, c + Offset(cos(j * PI.toFloat() / 2) * r * .45f, sin(j * PI.toFloat() / 2) * r * .45f), r * .12f, StrokeCap.Round) }
    drawCircle(Color(0xFFE8455C), r * .14f, c)
}

// ==================== COVER AND GUIDE ====================

internal val BridgeCarCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val u = s / 7f; val ox = size.width / 2 - u * 3.5f; val oy = size.height / 2 - u * 2.6f
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    val p = Path()
    drawBridgeLand(BridgeLand(listOf(-.4f to 3.6f, 2.4f to 3.6f)), ::at, u, false, p); drawBridgeLand(BridgeLand(listOf(4.6f to 3.2f, 7.4f to 3.2f)), ::at, u, false, p)
    drawBridgeBeam(listOf(at(1.9f, 3.45f), at(3.5f, 3.3f), at(5.1f, 3.05f)), u, false, p)
    drawCarBody(at(3.4f, 3.0f), -6f, u, BridgeCar.WHEEL * u, .62f * u, false, 1, 0f); drawBridgeWheel(at(2.8f, 3.05f), BridgeCar.WHEEL * u, 0f); drawBridgeWheel(at(4.0f, 2.95f), BridgeCar.WHEEL * u, 30f)
    drawBridgeFlag(at(6.6f, 3.2f), u, 0f, false, 0f)
}

private fun DrawScope.bridgeDemo(t: Float, lv: BridgeLevel = BridgeCar.made[0]): Pair<Float, Offset> {
    val u = min(size.width / BridgeCar.W, size.height / BridgeCar.H); val o = Offset((size.width - u * BridgeCar.W) / 2, (size.height - u * BridgeCar.H) / 2)
    drawBridgeSky(Look.dark, u, o.y, t); drawBridgeRiver(Look.dark, u, o.y, t); val p = Path(); for (l in lv.lands) drawBridgeLand(l, { x, y -> o + Offset(x * u, y * u) }, u, Look.dark, p)
    drawBridgeFlag(o + Offset(lv.flagX * u, lv.groundAt(lv.flagX) * u), u, t, Look.dark, 0f); return u to o
}

internal val BridgeCarGuide = arcadeGuide(
    GuidePage("Draw a bridge", "Draw one line across the gap. When you lift your finger, it turns into a wooden beam.", 3f) { t, _ ->
        val (u, o) = bridgeDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val lv = BridgeCar.made[0]; val a = lv.known[0]; val b = lv.known[1]; val k = min(1f, t / 1.5f); val tip = at(a.first + (b.first - a.first) * k, a.second + (b.second - a.second) * k)
        if (t < 1.6f) { drawLine(if (Look.dark) Color(0xFFF2E9FF) else Color(0xFF3B2A20), at(a.first, a.second), tip, u * .28f, StrokeCap.Round); drawFinger(tip, size.width * .16f, 1f, true) } else drawBridgeBeam(listOf(at(a.first, a.second), at(b.first, b.second)), u, Look.dark, Path())
        drawCarBody(at(lv.carX, lv.groundAt(lv.carX) - BridgeCar.WHEEL), 0f, u, BridgeCar.WHEEL * u, .62f * u, Look.dark, 0, t); for (dx in listOf(-.62f, .62f)) drawBridgeWheel(at(lv.carX + dx, lv.groundAt(lv.carX) - BridgeCar.WHEEL), BridgeCar.WHEEL * u, 0f)
    },
    GuidePage("The car drives itself", "Once the beam settles, the car sets off. Get it to the flag.", 3f) { t, _ ->
        val (u, o) = bridgeDemo(t)
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val lv = BridgeCar.made[0]; val a = lv.known[0]; val b = lv.known[1]; drawBridgeBeam(listOf(at(a.first, a.second), at(b.first, b.second)), u, Look.dark, Path())
        val x = lv.carX + (lv.flagX - lv.carX) * min(1f, t / 2.6f); val y = lv.groundAt(x).let { if (x in 4.8f..6.6f) a.second - BridgeCar.LINE else it } - BridgeCar.WHEEL
        drawCarBody(at(x, y), 0f, u, BridgeCar.WHEEL * u, .62f * u, Look.dark, if (t > 2.6f) 2 else 1, t); for (dx in listOf(-.62f, .62f)) drawBridgeWheel(at(x + dx, y), BridgeCar.WHEEL * u, t * 300f)
    },
    GuidePage("Short beams, more stars", "A short, neat bridge earns three stars. A beam in the air just falls.", 3f) { t, _ ->
        val (u, o) = bridgeDemo(t, BridgeCar.made[2])
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val lv = BridgeCar.made[2]; drawBridgeBeam(lv.known.map { at(it.first, it.second) }, u, Look.dark, Path())
        for (i in 0 until 3) drawCandyStarSmall(at(4.6f + i * 1.2f, 3f), u * .45f * (if (t > .4f + i * .3f) 1f else 0f), t + i)
    },
    GuidePage("Stuck? Ask for a hint", "Hint shows a bridge that works, for at most two stars. Endless brings gap after gap.", 3f) { t, _ ->
        val (u, o) = bridgeDemo(t, BridgeCar.made[3])
        fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val p = BridgeCar.made[3].known; for (j in 1 until p.size) drawLine(Color.White, at(p[j - 1].first, p[j - 1].second), at(p[j].first, p[j].second), u * .12f, StrokeCap.Round, alpha = .5f + .3f * sin(t * 4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .28f, u * .2f)))
    }
)

private fun DrawScope.drawCandyStarSmall(c: Offset, r: Float, t: Float) {
    if (r <= .5f) return
    val p = Path(); for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) r else r * .45f; val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF3A8), Color(0xFFFFC21A)), c.y - r, c.y + r)); drawPath(p, Color(0xFFB8860B), style = Stroke(r * .14f, join = StrokeJoin.Round))
}
