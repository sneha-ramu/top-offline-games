package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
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

private class PlaneView { val motes = Motes(240); var time = 0f; var camX = -999f; var bumpAt = -9f; var foldAt = -9f; var trail = ArrayList<Offset>(); var planeSize = 1.3f
    fun step(dt: Float) { time += dt; motes.step(dt) } }

@Composable
internal fun PaperPlaneGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PaperPlaneBoard(game, state, store, endless) }
}

@Composable
private fun PaperPlaneBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<PlaneState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(PlaneRun(saved ?: PlaneRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { PlaneView() }; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var metres by remember(session) { mutableIntStateOf(run.state.x.toInt()) }; var stars by remember(session) { mutableIntStateOf(run.state.stars) }; var sheets by remember(session) { mutableIntStateOf(run.state.sheets) }; var round by remember(session) { mutableIntStateOf(0) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { metres / 5; stars; sheets; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; planeWait(ms); if (cheer == s) cheer = null } }
    val goal = PlaneRules.goal(level).toInt()

    fun react() {
        val rng = view.motes.rng
        for (e in run.events) when (e.event) {
            PlaneEvent.WARM -> store.playClip("plane_warm.wav", 0, .35f)
            PlaneEvent.STAR -> { store.playClip("sky_star.wav", min(8, e.count % 9), .38f); repeat(8) { val a = rng.nextFloat() * 6.283f; view.motes.add(e.x, e.y, cos(a) * 2.5f, sin(a) * 2.5f, .07f, .45f, Color(0xFFFFE27A), 0f, kind = 1) } }
            PlaneEvent.CHECK -> if (e.count > 0) store.playClip("plane_flag.wav", 0, .35f)
            PlaneEvent.BUMP, PlaneEvent.FLOOR -> { view.bumpAt = view.time; view.trail.clear(); store.playClip("plane_bump.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (e.count == PlaneRules.CAT) store.playClip("plane_cat.wav", 0, .4f)
                repeat(10) { view.motes.add(e.x, e.y, (rng.nextFloat() - .5f) * 5f, rng.nextFloat() * 4f, .1f, .8f, Color(0xFFF4EEDC), -9f, kind = 2, spin = (rng.nextFloat() - .5f) * 12f) }
                if (!run.over) { view.foldAt = view.time; scope.launch { planeWait(250); store.playClip("plane_fold.wav", 0, .45f) }
                    shout(when (e.count) { PlaneRules.CAT -> "The cat batted it!"; PlaneRules.FAN -> "Caught by the fan!"; -1 -> "Touched down! Fold again"; else -> "Bump! Fold again" }, 1100) } }
            PlaneEvent.BREEZE -> shout("A breeze carries you on", 1300)
            PlaneEvent.FAR -> { shout("${e.count} m!", 900); store.playEffect(FoleyEffect.CANDY_CHIME, min(8, e.count / 100)) }
            PlaneEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal m! Level $level done!", 1500)
                val s = run.toState(); scope.launch { planeWait(1400); store.recordVaultWin(game, s.x.toInt() + s.stars * 10, "Level $level done!", when (s.fails) { 0 -> 3; 1, 2 -> 2; else -> 1 }) } }
            PlaneEvent.OVER -> { finished = true; val s = run.toState(); val score = s.far.toInt(); store.updateVaultBestScore(game, score); shout("Out of paper!", 1200)
                scope.launch { planeWait(1500); store.recordVaultLoss(game, if (score > best && best > 0) "A new best!" else "Out of paper", "You glided $score m and caught ${s.stars} stars." + if (best > score) " Your best is $best m." else "") } }
            PlaneEvent.STALL -> Unit
        }
        run.events.clear()
    }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt); val s = run.state
        // Keep the trail and follow point in metres. A redraw or window resize is not a physics tick.
        view.camX = if (view.camX < -900f || abs(s.x - view.camX) > 25f) s.x
            else followArcadeCamera(view.camX, s.x, dt, 9f)
        val point = Offset(s.x, s.y)
        if (view.trail.isEmpty() || (view.trail.last() - point).getDistance() > .3f) {
            view.trail += point
            if (view.trail.size > 26) view.trail.removeAt(0)
        }
        if (s.x.toInt() != metres) metres = s.x.toInt(); if (s.stars != stars) stars = s.stars; if (s.sheets != sheets) sheets = s.sheets
        if (run.wasWarm && view.motes.rng.nextFloat() < .4f) view.motes.add(s.x + (view.motes.rng.nextFloat() - .5f) * 2f, s.y - 1f, 0f, 2.5f, .06f, .6f, Color(0xFFFFC27A), kind = 3)
    }) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() }
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; val t0 = view.time; while (view.time - t0 < 1.6f) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    ArcadeTable(tall = .78f..1.1f, wide = 1.3f..1.9f,
        top = { m, _ -> if (endless) GoalCard(m, "Endless  ·  Best ${max(best, metres)} m", "$metres m", if (best > 0) min(1f, metres / best.toFloat()) else null, "$sheets", if (sheets == 1) "sheet left" else "sheets left", low = sheets == 1)
            else GoalCard(m, "Level $level  ·  Glide $goal m", "$metres m", min(1f, metres / goal.toFloat()), "$stars", "stars") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = PlaneRun(PlaneRules.new(level, endless, Random.nextInt(1, 1_000_000))); metres = 0; stars = 0; sheets = PlaneRules.SHEETS; round++; view.camX = -999f; view.trail.clear(); view.bumpAt = -9f; view.foldAt = -9f; view.motes.clear(); clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in UpKeys) { if (d && !finished) clock.go(); run.lift = d && !finished; true } else false }
            .semantics { contentDescription = "Paper Plane. Hold to lift the nose and climb, let go to dip and speed up. $metres metres, $stars stars." }
            .pointerInput(session) { awaitEachGesture {
                awaitFirstDown().consume(); if (!finished) { clock.go(); run.lift = true }
                while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break; e.changes.forEach { it.consume() } }
                run.lift = false
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawPlaneScene(run, view, dark, ink, endless, goal.toFloat(), best.toFloat()) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Hold to climb", "Let go to glide down", show = !finished, at = BiasAlignment(0f, .35f))
            LevelGoalRibbon(if (endless) "Endless · Three sheets of paper. How far?" else "Level $level · Glide $goal m to the goal", "$level/$endless/$round", gone = !clock.waiting, icon = Icons.Rounded.Air)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private class PlaneRoom(val wall: Color, val wall2: Color, val trim: Color, val floor: Color, val floor2: Color)
private fun planeRoom(room: Int, dark: Boolean): PlaneRoom = when (room) {
    0 -> if (dark) PlaneRoom(Color(0xFF233A48), Color(0xFF2A4555), Color(0xFF15252E), Color(0xFF5A3E2A), Color(0xFF4A3222)) else PlaneRoom(Color(0xFFBFE3DA), Color(0xFFCDEBE3), Color(0xFFFFF8EC), Color(0xFFC8945E), Color(0xFFB58250))
    1 -> if (dark) PlaneRoom(Color(0xFF3A3450), Color(0xFF433C5C), Color(0xFF221E30), Color(0xFF3E4A5E), Color(0xFF323C4E)) else PlaneRoom(Color(0xFFFFF0C8), Color(0xFFFFF6DC), Color(0xFFFFFFFF), Color(0xFFDDE4EE), Color(0xFFB8C4D6))
    else -> if (dark) PlaneRoom(Color(0xFF101A3A), Color(0xFF26305E), Color(0xFF203A2E), Color(0xFF2E5A3A), Color(0xFF244A30)) else PlaneRoom(Color(0xFF8ED0F4), Color(0xFFD8F0FA), Color(0xFF7ABE6A), Color(0xFF74C25E), Color(0xFF5EAE4E))
}

private fun DrawScope.drawPlaneScene(r: PlaneRun, v: PlaneView, dark: Boolean, ink: TextMeasurer, endless: Boolean, goal: Float, best: Float) {
    val s = r.state; val u = size.height / 13.4f; val wideM = size.width / u
    val cam = (if (v.camX < -900f) s.x else v.camX) - wideM * .3f
    fun at(x: Float, y: Float) = Offset((x - cam) * u, size.height - (y + .9f) * u)
    val floorY = at(0f, 0f).y; val ceilY = at(0f, PlaneRules.CEIL).y
    // Rooms: each stretch of wall drawn in its room's colours, with a door frame where one room meets the next.
    val first = floor(cam / PlaneRules.CHUNK).toInt(); val last = floor((cam + wideM) / PlaneRules.CHUNK).toInt()
    for (n in first..last) { val x0 = n * PlaneRules.CHUNK; val room = PlaneRules.room(x0); val c = planeRoom(room, dark)
        val left = at(x0, 0f).x; val right = at(x0 + PlaneRules.CHUNK, 0f).x
        clipRect(max(0f, left), 0f, min(size.width, right + 1f), size.height) { drawPlaneRoom(room, c, n, left, right, floorY, ceilY, u, dark, v.time, cam) } }
    for (n in first..last + 1) { val x0 = n * PlaneRules.CHUNK; if (n % 3 == 0 && n > 0) drawPlaneDoor(at(x0, 0f).x, floorY, ceilY, u, PlaneRules.room(x0 - 1f) == 2 || PlaneRules.room(x0) == 2, dark) }
    // Paper flags, distance and goal.
    for (n in max(1, first)..last + 1) { val p = at(n * PlaneRules.CHUNK, 0f); drawPlaneFlag(p, u, v.time, n, n * PlaneRules.CHUNK <= s.check, ink) }
    if (!endless && goal < cam + wideM + 4f) drawPlaneGoal(at(goal, 0f), u, ceilY, v.time, ink)
    if (endless && best > 30f && best in cam - 2f..cam + wideM + 2f) { val p = at(best, 0f); drawLine(Color(0xFFFFD54A), p, Offset(p.x, ceilY), u * .07f, alpha = .7f); readableText(ink, "Best", Offset(p.x, ceilY + u * .8f), u * .5f, Color(0xFFFFE89A)) }
    // Warm air and fan wind behind everything else.
    val things = r.near(cam, wideM + 4f)
    for (t in things) { if (t.x1 < cam - 2f || t.x0 > cam + wideM + 2f) continue
        when (t.kind) {
            PlaneRules.VENT -> drawPlaneWarm(at(t.x0, 0f), at(t.x1, PlaneRules.CEIL), u, v.time, PlaneRules.inside(t.x0), dark)
            PlaneRules.FAN -> drawPlaneWind(at(t.x0, t.y0), at(t.x1, 0f), u, v.time)
        } }
    for (t in things) { if (t.x1 < cam - 2f || t.x0 > cam + wideM + 2f) continue
        val indoor = PlaneRules.inside(t.x0)
        when (t.kind) {
            PlaneRules.FLOOR_THING -> drawPlaneFloorThing(at(t.x0, t.y1), at(t.x1, 0f), u, indoor, t.id, dark)
            PlaneRules.HANG -> drawPlaneHang(at(t.x0, t.y0), at(t.x1, PlaneRules.CEIL), u, indoor, t.id, v.time, dark)
            PlaneRules.SHELF -> drawPlaneShelf(at(t.x0, t.y1), at(t.x1, t.y0), u, indoor, t.id, ceilY)
            PlaneRules.FAN -> drawPlaneFan(at(t.cx, t.y0 + .7f), (t.x1 - t.x0) * u, u, v.time, ceilY)
            PlaneRules.CAT -> drawPlaneCat(at(t.x0, t.y1), at(t.x1, 0f), u, indoor, r.pawUp(t, s.time), ((s.time + t.id * .37f) % 2.6f), s.x - t.cx, v.time, dark)
            PlaneRules.STAR -> if (!r.isTaken(t.id)) drawPlaneStar(at(t.x0, t.y0 + sin(v.time * 3f + t.id) * .08f), u * .3f, v.time + t.id)
        } }
    // Motes: stars burst, paper bits, warm sparkles.
    v.motes.each { mo -> val p = at(mo.x, mo.y); when (mo.kind) {
        1 -> drawCircle(mo.color, mo.r * u * (1f - mo.k * .5f), p, alpha = 1f - mo.k)
        2 -> rotate(mo.age * mo.spin * 57f, p) { drawRect(mo.color, p - Offset(u * .1f, u * .07f), Size(u * .2f, u * .14f), alpha = 1f - mo.k) }
        else -> drawCircle(mo.color, mo.r * u, p, alpha = (1f - mo.k) * .6f) } }
    // Air trail and the plane.
    val p = at(s.x, s.y)
    for ((i, q) in v.trail.withIndex()) {
        if (i % 2 == 0) drawCircle(Color.White, u * .05f, at(q.x, q.y), alpha = .45f * i / v.trail.size)
    }
    val fold = ((v.time - v.foldAt) / .45f).coerceIn(0f, 1f)
    val blink = s.safe > 0f && sin(v.time * 28f) < 0f
    drawPaperPlane(p, u * v.planeSize * (.4f + .6f * fold), s.pitch, if (blink) .45f else 1f, r.lift, v.time)
    // A soft vignette at the top and bottom edges.
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .12f), Color.Transparent), 0f, u * 1.2f), size = Size(size.width, u * 1.2f))
}

private fun DrawScope.drawPlaneRoom(room: Int, c: PlaneRoom, n: Int, left: Float, right: Float, floorY: Float, ceilY: Float, u: Float, dark: Boolean, t: Float, cam: Float) {
    val w = right - left
    if (room == 2) {
        // Garden: sky, sun or moon, clouds, a far hedge and fence, lawn.
        drawRect(Brush.verticalGradient(listOf(c.wall, c.wall2), 0f, floorY), Offset(left, 0f), Size(w, floorY))
        if (dark) for (k in 0 until 14) drawCircle(Color.White, u * .05f, Offset(left + w * scatter(n * 31 + k, 4), floorY * .6f * scatter(n * 31 + k, 5)), alpha = .5f + .4f * sin(t * 2f + k))
        if (n % 3 == 1) { val sc = Offset(left + w * .5f, ceilY + u * 2f); drawCircle(SafeBrush.radialGradient(listOf(if (dark) Color(0x44FFF4C8) else Color(0x88FFF3B0), Color.Transparent), sc, u * 3f), u * 3f, sc); drawCircle(if (dark) Color(0xFFFFF6DA) else Color(0xFFFFE27A), u * .9f, sc) }
        for (k in 0..1) drawPuffCloud(Offset(left + w * (.25f + .5f * k) + sin(t * .2f + k) * u, ceilY + u * (1.5f + k * 1.2f)), u * .7f, Color.White.copy(alpha = if (dark) .08f else .8f))
        val hedge = if (dark) Color(0xFF1A3A2A) else Color(0xFF4F9A50)
        for (k in 0..7) drawCircle(hedge, u * 1.3f, Offset(left + w * k / 7f, floorY - u * 2.6f))
        drawRect(hedge, Offset(left, floorY - u * 2.6f), Size(w, u * 2.6f))
        val fence = if (dark) Color(0xFF6A5A48) else Color(0xFFF2E2C2)
        var fx = left + u * .2f; while (fx < right) { drawPath(Path().apply { moveTo(fx, floorY); lineTo(fx, floorY - u * 2f); lineTo(fx + u * .25f, floorY - u * 2.35f); lineTo(fx + u * .5f, floorY - u * 2f); lineTo(fx + u * .5f, floorY); close() }, fence); fx += u * .8f }
        drawRect(fence, Offset(left, floorY - u * 1.6f), Size(w, u * .18f)); drawRect(fence, Offset(left, floorY - u * .7f), Size(w, u * .18f))
        drawRect(Brush.verticalGradient(listOf(c.floor, c.floor2), floorY, size.height), Offset(left, floorY), Size(w, size.height - floorY))
        for (k in 0 until 12) { val gx = left + w * scatter(n * 17 + k, 9); drawLine(c.floor2, Offset(gx, floorY + u * .1f), Offset(gx + u * .1f, floorY - u * .25f), u * .06f) }
        for (k in 0 until 5) { val fx2 = left + w * scatter(n * 13 + k, 12); val col = listOf(Color(0xFFFF8FB1), Color(0xFFFFE15A), Color(0xFFB07BFF))[k % 3]; drawCircle(col, u * .12f, Offset(fx2, floorY - u * .15f), alpha = if (dark) .5f else 1f) }
        return
    }
    // Indoors: wallpaper, a window or two, a picture, skirting, floor and the ceiling.
    drawRect(c.wall, Offset(left, ceilY), Size(w, floorY - ceilY))
    if (room == 0) { var sx = left; var k = 0; while (sx < right) { if (k % 2 == 0) drawRect(c.wall2, Offset(sx, ceilY), Size(u * .5f, floorY - ceilY)); sx += u * .5f; k++ }
        for (k2 in 0 until 6) for (j in 0 until 5) drawCircle(c.trim, u * .06f, Offset(left + w * (k2 + .5f) / 6f, ceilY + (floorY - ceilY) * (j + .5f) / 5f), alpha = .35f) }
    else { val tile = u * .7f; var ty = floorY - u * 6f; while (ty < floorY - u * 1.2f) { var tx = left; while (tx < right) { drawRect(c.wall2, Offset(tx + u * .03f, ty + u * .03f), Size(tile - u * .06f, tile - u * .06f)); tx += tile }; ty += tile }
        drawRect(if (dark) Color(0xFF5A4E70) else Color(0xFF8FC6E8), Offset(left, floorY - u * 6f - u * .2f), Size(w, u * .2f)) }
    // Window with curtains and a view of sky.
    val wx = left + w * (if (n % 2 == 0) .35f else .62f); val wy = ceilY + u * 2.2f; val ww = u * 4f; val wh = u * 4.2f
    drawRoundRect(c.trim, Offset(wx - u * .25f, wy - u * .25f), Size(ww + u * .5f, wh + u * .5f), CornerRadius(u * .2f))
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0E1236), Color(0xFF28306A)) else listOf(Color(0xFF7CC4F0), Color(0xFFD8F0FA)), wy, wy + wh), Offset(wx, wy), Size(ww, wh))
    if (dark) drawCircle(Color(0xFFFFF6DA), u * .4f, Offset(wx + ww * .7f, wy + wh * .3f)) else drawPuffCloud(Offset(wx + ww * .4f, wy + wh * .35f), u * .35f, Color.White)
    drawLine(c.trim, Offset(wx + ww / 2, wy), Offset(wx + ww / 2, wy + wh), u * .14f); drawLine(c.trim, Offset(wx, wy + wh / 2), Offset(wx + ww, wy + wh / 2), u * .14f)
    val curtain = if (room == 0) Color(0xFFE8857A) else Color(0xFF7FB3E0)
    for (sd in listOf(-1f, 1f)) { val cx = if (sd < 0) wx - u * .6f else wx + ww - u * .3f
        drawPath(Path().apply { moveTo(cx, wy - u * .5f); lineTo(cx + u * .9f, wy - u * .5f); quadraticTo(cx + u * .5f, wy + wh * .6f, cx + u * .9f, wy + wh + u * .3f); lineTo(cx, wy + wh + u * .3f); close() }, curtain, alpha = if (dark) .6f else 1f) }
    drawRect(c.trim, Offset(wx - u * .7f, wy - u * .7f), Size(ww + u * 1.4f, u * .16f))
    // A picture frame.
    val px = left + w * (if (n % 2 == 0) .78f else .15f); val py = ceilY + u * 2.8f
    drawRect(Color(0xFFB98352), Offset(px, py), Size(u * 2f, u * 1.5f)); drawRect(if (dark) Color(0xFF2E3A5A) else Color(0xFFFFF4DE), Offset(px + u * .2f, py + u * .2f), Size(u * 1.6f, u * 1.1f))
    drawPath(Path().apply { moveTo(px + u * .2f, py + u * 1.3f); lineTo(px + u * .8f, py + u * .6f); lineTo(px + u * 1.2f, py + u * 1f); lineTo(px + u * 1.5f, py + u * .7f); lineTo(px + u * 1.8f, py + u * 1.3f); close() }, Color(0xFF6CC25C))
    // Skirting, floor boards or tiles, ceiling with a cornice.
    drawRect(c.trim, Offset(left, floorY - u * .4f), Size(w, u * .4f))
    drawRect(Brush.verticalGradient(listOf(c.floor, c.floor2), floorY, size.height), Offset(left, floorY), Size(w, size.height - floorY))
    if (room == 0) { var bx = left - ((cam * u) % (u * 2.2f)); while (bx < right) { drawLine(c.floor2, Offset(bx, floorY), Offset(bx - u * .4f, size.height), u * .05f); bx += u * 2.2f } }
    else { var bx = left - ((cam * u) % (u * 1.2f)); var k = 0; while (bx < right) { if (k % 2 == 0) drawRect(c.floor2, Offset(bx, floorY), Size(u * 1.2f, size.height - floorY), alpha = .5f); bx += u * 1.2f; k++ } }
    drawRect(if (dark) Color(0xFF0E1420) else Color(0xFFF6F0E4), Offset(left, 0f), Size(w, ceilY))
    drawRect(c.trim, Offset(left, ceilY - u * .1f), Size(w, u * .3f))
    drawRect(Color.Black.copy(alpha = .08f), Offset(left, ceilY + u * .2f), Size(w, u * .15f))
}

private fun DrawScope.drawPlaneDoor(x: Float, floorY: Float, ceilY: Float, u: Float, garden: Boolean, dark: Boolean) {
    val frame = if (dark) Color(0xFF5A4636) else Color(0xFFF6EAD6)
    drawRect(frame, Offset(x - u * .35f, ceilY), Size(u * .7f, floorY - ceilY))
    drawRect(Color.Black.copy(alpha = .12f), Offset(x + u * .35f, ceilY), Size(u * .15f, floorY - ceilY))
    if (garden) for (k in 0 until 3) drawCircle(Color(0xFF6CC25C), u * .3f, Offset(x + (k - 1) * u * .3f, ceilY + u * (.4f + k * .3f)))
}

private fun DrawScope.drawPlaneFlag(p: Offset, u: Float, t: Float, n: Int, passed: Boolean, ink: TextMeasurer) {
    drawLine(Color(0xFF8A5A32), p, p - Offset(0f, u * 1.8f), u * .07f, StrokeCap.Round)
    val wave = sin(t * 5f + n) * u * .08f; val col = if (passed) Color(0xFF5AD17A) else Color(0xFFFFFFFF)
    drawPath(Path().apply { moveTo(p.x, p.y - u * 1.8f); lineTo(p.x + u * .9f, p.y - u * 1.55f + wave); lineTo(p.x, p.y - u * 1.3f); close() }, col)
    drawPath(Path().apply { moveTo(p.x, p.y - u * 1.8f); lineTo(p.x + u * .9f, p.y - u * 1.55f + wave); lineTo(p.x, p.y - u * 1.3f); close() }, Color(0xFF8A7A62), style = Stroke(u * .03f))
    readableText(ink, "${(n * PlaneRules.CHUNK).toInt()} m", p + Offset(0f, u * .45f), u * .34f, Color.White)
}

private fun DrawScope.drawPlaneGoal(p: Offset, u: Float, ceilY: Float, t: Float, ink: TextMeasurer) {
    val cols = listOf(Color(0xFFFF6B6B), Color(0xFFFFB14A), Color(0xFFFFE15A), Color(0xFF6BD68A), Color(0xFF5AB8FF), Color(0xFFB07BFF))
    val top = ceilY + u * .6f
    for (k in 0 until 9) { val fx = p.x - u * 3f + k * u * .75f; val fy = top + u * .35f * sin(k / 8f * PI.toFloat()); val sw = sin(t * 3f + k) * u * .05f
        drawPath(Path().apply { moveTo(fx, fy); lineTo(fx + u * .6f, fy); lineTo(fx + u * .3f + sw, fy + u * .7f); close() }, cols[k % cols.size]) }
    // A cosy landing basket with a cushion.
    drawPath(Path().apply { moveTo(p.x - u * 1.6f, p.y - u * 1.5f); lineTo(p.x + u * 1.6f, p.y - u * 1.5f); lineTo(p.x + u * 1.25f, p.y); lineTo(p.x - u * 1.25f, p.y); close() }, Brush.verticalGradient(listOf(Color(0xFFD9A56E), Color(0xFF9A6A3A)), p.y - u * 1.5f, p.y))
    for (k in 0 until 5) drawLine(Color(0xFF7A4E2A), Offset(p.x - u * 1.5f + k * u * .75f, p.y - u * 1.5f), Offset(p.x - u * 1.2f + k * u * .6f, p.y), u * .05f, alpha = .6f)
    drawOval(Color(0xFFFF8FA8), Offset(p.x - u * 1.4f, p.y - u * 1.9f), Size(u * 2.8f, u * .7f))
    readableText(ink, "Goal", Offset(p.x, p.y - u * 3f), u * .7f, Color(0xFFFFF1D6))
}

private fun DrawScope.drawPlaneWarm(a: Offset, b: Offset, u: Float, t: Float, indoor: Boolean, dark: Boolean) {
    val l = a.x; val r = b.x; val w = r - l
    drawRect(Brush.verticalGradient(listOf(Color(0x00FFB070), Color(0x33FFB070), Color(0x55FFB070)), b.y, a.y), Offset(l, b.y), Size(w, a.y - b.y))
    for (k in 0 until 5) { val lx = l + w * (k + .5f) / 5f; val path = Path(); var first = true; var y = a.y - u * 1f
        while (y > b.y + u) { val xx = lx + sin(y / u * 1.3f + t * 4f + k) * u * .18f; if (first) { path.moveTo(xx, y); first = false } else path.lineTo(xx, y); y -= u * .3f }
        drawPath(path, Color(0xFFFFE0B8), style = Stroke(u * .05f, cap = StrokeCap.Round), alpha = .5f) }
    if (indoor) {
        // A radiator under the warm air.
        val ry = a.y - u * 1.4f
        drawRoundRect(Color.Black.copy(alpha = .1f), Offset(l + u * .25f, ry + u * .1f), Size(w - u * .3f, u * 1.3f), CornerRadius(u * .15f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD8DCE6)), ry, a.y), Offset(l + u * .15f, ry), Size(w - u * .3f, u * 1.3f), CornerRadius(u * .15f))
        var fx = l + u * .4f; while (fx < r - u * .3f) { drawLine(Color(0xFFB8BCC8), Offset(fx, ry + u * .2f), Offset(fx, ry + u * 1.1f), u * .07f); fx += u * .35f }
        drawRoundRect(Color(0xFFFF8A3A), Offset(l + u * .25f, ry - u * .12f), Size(u * .3f, u * .14f), CornerRadius(u * .05f))
    } else {
        // Sunny paving stones.
        var fx = l; var k = 0; while (fx < r) { drawRoundRect(if (k % 2 == 0) Color(0xFFF2D6A6) else Color(0xFFE8C48E), Offset(fx + u * .05f, a.y - u * .2f), Size(u * .9f, u * .3f), CornerRadius(u * .08f), alpha = if (dark) .6f else 1f); fx += u; k++ }
    }
}

private fun DrawScope.drawPlaneWind(a: Offset, b: Offset, u: Float, t: Float) {
    val l = a.x; val w = b.x - l
    drawRect(Brush.verticalGradient(listOf(Color(0x449DD7FF), Color(0x009DD7FF)), a.y, b.y), Offset(l, a.y), Size(w, b.y - a.y))
    for (k in 0 until 4) { val x = l + w * (k + .5f) / 4f; val off = ((t * 3f + k * .37f) % 1f) * (b.y - a.y)
        val y = a.y + off; drawLine(Color.White, Offset(x, y), Offset(x, y + u * .7f), u * .06f, StrokeCap.Round, alpha = .5f)
        drawLine(Color.White, Offset(x - u * .15f, y + u * .5f), Offset(x, y + u * .7f), u * .06f, StrokeCap.Round, alpha = .5f); drawLine(Color.White, Offset(x + u * .15f, y + u * .5f), Offset(x, y + u * .7f), u * .06f, StrokeCap.Round, alpha = .5f) }
}

/** Top-left of the box is [a], bottom-right [b] (on the floor). */
private fun DrawScope.drawPlaneFloorThing(a: Offset, b: Offset, u: Float, indoor: Boolean, id: Int, dark: Boolean) {
    val w = b.x - a.x; val h = b.y - a.y; val shade = if (dark) .3f else 0f
    drawOval(Color.Black.copy(alpha = .15f), Offset(a.x - u * .2f, b.y - u * .15f), Size(w + u * .4f, u * .3f))
    if (indoor) when (id % 3) {
        0 -> { // A plant in a pot.
            val pot = a.y + h * .55f; drawPath(Path().apply { moveTo(a.x + w * .1f, pot); lineTo(b.x - w * .1f, pot); lineTo(b.x - w * .22f, b.y); lineTo(a.x + w * .22f, b.y); close() }, lerp(Color(0xFFE07A4A), Color.Black, shade))
            drawRect(lerp(Color(0xFFC8643A), Color.Black, shade), Offset(a.x + w * .05f, pot - u * .1f), Size(w * .9f, u * .25f))
            for (k in 0 until 7) { val ang = -PI.toFloat() / 2 + (k - 3) * .38f; val base = Offset(a.x + w / 2, pot); val tip = base + Offset(cos(ang) * (pot - a.y) * .9f, sin(ang) * (pot - a.y))
                drawPath(Path().apply { moveTo(base.x, base.y); quadraticTo((base.x + tip.x) / 2 + u * .3f, (base.y + tip.y) / 2, tip.x, tip.y); quadraticTo((base.x + tip.x) / 2 - u * .3f, (base.y + tip.y) / 2, base.x, base.y) }, lerp(if (k % 2 == 0) Color(0xFF4CAF50) else Color(0xFF7ED957), Color.Black, shade)) } }
        1 -> { // A little table with a lamp and a mug.
            val top = a.y + h * .4f; drawRoundRect(lerp(Color(0xFFB98352), Color.Black, shade), Offset(a.x - u * .1f, top), Size(w + u * .2f, u * .25f), CornerRadius(u * .08f))
            for (lx in listOf(a.x + u * .12f, b.x - u * .22f)) drawRect(lerp(Color(0xFF8A5A32), Color.Black, shade), Offset(lx, top), Size(u * .12f, b.y - top))
            drawLine(Color(0xFF6A6A7A), Offset(a.x + w * .4f, top), Offset(a.x + w * .4f, a.y + h * .15f), u * .07f)
            drawPath(Path().apply { moveTo(a.x + w * .4f - u * .45f, a.y + h * .2f); lineTo(a.x + w * .4f + u * .45f, a.y + h * .2f); lineTo(a.x + w * .4f + u * .3f, a.y); lineTo(a.x + w * .4f - u * .3f, a.y); close() }, Color(0xFFFFD98A))
            drawRoundRect(Color(0xFF5AB8FF), Offset(b.x - w * .35f, top - u * .4f), Size(u * .3f, u * .4f), CornerRadius(u * .06f)) }
        else -> { // A stack of cushions on a footstool.
            drawRoundRect(lerp(Color(0xFF7A5AB8), Color.Black, shade), Offset(a.x, b.y - h * .35f), Size(w, h * .35f), CornerRadius(u * .2f))
            val cols = listOf(Color(0xFFFF8FA8), Color(0xFFFFE15A), Color(0xFF6BD68A), Color(0xFF5AB8FF)); var cy = b.y - h * .35f; var k = 0
            while (cy > a.y + u * .2f) { val ch = min(u * .6f, cy - a.y); drawRoundRect(lerp(cols[k % 4], Color.Black, shade), Offset(a.x + u * .05f * (k % 2), cy - ch), Size(w - u * .1f, ch), CornerRadius(u * .25f)); cy -= ch; k++ } }
    } else when (id % 2) {
        0 -> { // A round bush with berries.
            val g = lerp(Color(0xFF3E9A55), Color.Black, shade)
            for ((dx, dy, rr) in listOf(Triple(.25f, .6f, .35f), Triple(.75f, .6f, .35f), Triple(.5f, .35f, .42f), Triple(.5f, .75f, .4f))) drawCircle(g, w * rr, Offset(a.x + w * dx, a.y + h * dy))
            drawRect(g, Offset(a.x, a.y + h * .6f), Size(w, h * .4f))
            for (k in 0 until 5) drawCircle(Color(0xFFFF5A6A), u * .09f, Offset(a.x + w * scatter(id + k, 3), a.y + h * (.3f + .5f * scatter(id + k, 4)))) }
        else -> { // A bird bath on a pillar.
            drawRect(lerp(Color(0xFFD8D4CC), Color.Black, shade), Offset(a.x + w * .35f, a.y + u * .4f), Size(w * .3f, h - u * .4f))
            drawRoundRect(lerp(Color(0xFFE8E4DC), Color.Black, shade), Offset(a.x - u * .1f, a.y), Size(w + u * .2f, u * .5f), CornerRadius(u * .2f))
            drawOval(Color(0xFF7FD0F0), Offset(a.x + u * .1f, a.y + u * .05f), Size(w - u * .2f, u * .2f)) }
    }
}

private fun DrawScope.drawPlaneHang(a: Offset, b: Offset, u: Float, indoor: Boolean, id: Int, t: Float, dark: Boolean) {
    val w = b.x - a.x; val cx = a.x + w / 2
    if (indoor) {
        val sway = sin(t * 1.4f + id) * u * .05f
        drawLine(Color(0xFF4A4A5A), Offset(cx, b.y), Offset(cx + sway, a.y + u * .2f), u * .06f)
        val shade = Path().apply { moveTo(cx + sway - w * .2f, a.y - u * .7f); lineTo(cx + sway + w * .2f, a.y - u * .7f); lineTo(cx + sway + w * .55f, a.y); lineTo(cx + sway - w * .55f, a.y); close() }
        drawPath(shade, Brush.verticalGradient(listOf(Color(0xFF5AB8A0), Color(0xFF2E8A78)), a.y - u * .7f, a.y))
        drawCircle(SafeBrush.radialGradient(listOf(Color(if (dark) 0x88FFE7A0 else 0x55FFE7A0), Color.Transparent), Offset(cx + sway, a.y + u * .2f), u * 2f), u * 2f, Offset(cx + sway, a.y + u * .2f))
        drawCircle(Color(0xFFFFF1B8), u * .2f, Offset(cx + sway, a.y + u * .05f))
    } else {
        // A leafy branch reaching down from a tree above.
        val wood = if (dark) Color(0xFF4A3424) else Color(0xFF8A5A32)
        drawPath(Path().apply { moveTo(a.x - u * .3f, b.y); quadraticTo(cx + u * .4f, (a.y + b.y) / 2, cx, a.y + u * .3f) }, wood, style = Stroke(u * .3f, cap = StrokeCap.Round))
        val g = if (dark) Color(0xFF2E6A44) else Color(0xFF4CAF50); val deep = if (dark) Color(0xFF1F4A30) else Color(0xFF2E7D32)
        val sway = sin(t * 1.1f + id) * u * .08f
        // Three leafy bunches along the branch, each a soft clump of leaves, wider than tall.
        for (k in 0 until 3) { val f = .3f + k * .33f
            val p = Offset(a.x - u * .3f + (cx - a.x + u * .3f) * f + (if (k % 2 == 0) -1f else 1f) * u * .35f + sway * f, b.y + (a.y + u * .4f - b.y) * f)
            val r = u * (.55f + .12f * k)
            drawOval(deep, Offset(p.x - r * 1.25f, p.y - r * .55f), Size(r * 2.5f, r * 1.35f))
            drawCircle(g, r * .7f, Offset(p.x - r * .55f, p.y - r * .05f)); drawCircle(g, r * .78f, Offset(p.x + r * .4f, p.y - r * .15f))
            drawCircle(lerp(g, Color.White, .18f), r * .5f, Offset(p.x - r * .05f, p.y - r * .42f))
            for (l in 0 until 3) { val lx = p.x + (l - 1) * r * .7f; val ly = p.y + r * .55f
                rotate((l - 1) * 25f, Offset(lx, ly)) { drawOval(deep, Offset(lx - u * .08f, ly - u * .05f), Size(u * .16f, u * .3f)) } } }
        drawCircle(Color(0xFFFF8FB1), u * .14f, Offset(cx + u * .15f + sway, a.y + u * .35f)); drawCircle(Color(0xFFFFE08A), u * .05f, Offset(cx + u * .15f + sway, a.y + u * .35f))
    }
}

private fun DrawScope.drawPlaneShelf(a: Offset, b: Offset, u: Float, indoor: Boolean, id: Int, ceilY: Float) {
    val w = b.x - a.x
    if (!indoor) for (x in listOf(a.x + u * .2f, b.x - u * .2f)) drawLine(Color(0xFFB8A07A), Offset(x, a.y), Offset(x, ceilY - u), u * .05f)
    drawRoundRect(Color.Black.copy(alpha = .12f), Offset(a.x + u * .08f, a.y + u * .1f), Size(w, b.y - a.y), CornerRadius(u * .08f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD9A56E), Color(0xFF9A6A3A)), a.y, b.y), a, Size(w, b.y - a.y), CornerRadius(u * .08f))
    if (indoor) { for (x in listOf(a.x + u * .3f, b.x - u * .45f)) drawPath(Path().apply { moveTo(x, b.y); lineTo(x + u * .15f, b.y); lineTo(x + u * .15f, b.y + u * .5f); close() }, Color(0xFF6A6A7A))
        // Books.
        var bx = a.x + u * .15f; var k = 0; val cols = listOf(Color(0xFFE53950), Color(0xFF3F7FD8), Color(0xFFFFC21A), Color(0xFF4CAF50), Color(0xFF9A6AD8))
        while (bx < b.x - u * .5f && k < 7) { val bw = u * (.18f + .08f * scatter(id + k, 2)); val bh = u * (.6f + .3f * scatter(id + k, 3))
            if (k == 4) rotate(18f, Offset(bx, a.y)) { drawRect(cols[(id + k) % 5], Offset(bx, a.y - bh), Size(bw, bh)) } else drawRect(cols[(id + k) % 5], Offset(bx, a.y - bh), Size(bw, bh))
            drawRect(Color.White.copy(alpha = .4f), Offset(bx, a.y - bh * .7f), Size(bw, u * .05f)); bx += bw + u * .03f; k++ } }
    else { // A bird house on the plank.
        val hx = a.x + w * .55f; drawRect(Color(0xFFE07A4A), Offset(hx, a.y - u * .7f), Size(u * .7f, u * .7f)); drawPath(Path().apply { moveTo(hx - u * .1f, a.y - u * .7f); lineTo(hx + u * .35f, a.y - u * 1.1f); lineTo(hx + u * .8f, a.y - u * .7f); close() }, Color(0xFF8A3A2A)); drawCircle(Color(0xFF3F1B45), u * .12f, Offset(hx + u * .35f, a.y - u * .4f)) }
}

private fun DrawScope.drawPlaneFan(c: Offset, w: Float, u: Float, t: Float, ceilY: Float) {
    drawLine(Color(0xFF6A6A7A), Offset(c.x, ceilY), c, u * .1f)
    drawRoundRect(Color(0xFF8A8A9A), Offset(c.x - u * .35f, c.y - u * .25f), Size(u * .7f, u * .4f), CornerRadius(u * .15f))
    // Blades seen from the side: their width swings as they turn.
    for (k in 0 until 3) { val ang = t * 14f + k * 2.094f; val reach = cos(ang) * w * .5f; val depth = sin(ang)
        val col = lerp(Color(0xFFB98352), Color(0xFF7A4E2A), (depth + 1f) / 2f)
        drawRoundRect(col, Offset(min(c.x, c.x + reach), c.y + u * .05f), Size(abs(reach).coerceAtLeast(u * .1f), u * .18f), CornerRadius(u * .08f)) }
    drawCircle(Color(0xFFFFF1B8), u * .18f, c + Offset(0f, u * .3f))
}

/** A cat on a box or fence post. It watches the plane and now and then bats a paw up. */
private fun DrawScope.drawPlaneCat(a: Offset, b: Offset, u: Float, indoor: Boolean, paw: Boolean, phase: Float, look: Float, t: Float, dark: Boolean) {
    val w = b.x - a.x; val cx = a.x + w / 2
    // What it sits on.
    if (indoor) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE8C48E), Color(0xFFC89A5E)), a.y, b.y), a, Size(w, b.y - a.y), CornerRadius(u * .1f)); drawLine(Color(0xFFB0844A), Offset(a.x, a.y + u * .4f), Offset(b.x, a.y + u * .4f), u * .05f) }
    else { drawRect(Brush.horizontalGradient(listOf(Color(0xFFF2E2C2), Color(0xFFD8C4A0)), a.x + w * .25f, b.x - w * .25f), Offset(a.x + w * .25f, a.y), Size(w * .5f, b.y - a.y)); drawRect(Color(0xFFE8D4B0), Offset(a.x, a.y), Size(w, u * .25f)) }
    val fur = if (dark) Color(0xFFE09A5A) else Color(0xFFF0A860); val stripe = Color(0xFFC87A3A)
    val body = Offset(cx, a.y - u * .55f)
    // Tail swishing.
    drawPath(Path().apply { moveTo(body.x + u * .5f, body.y + u * .3f); quadraticTo(body.x + u * 1.3f, body.y + u * .2f + sin(t * 3f) * u * .3f, body.x + u * 1.1f, body.y - u * .6f + sin(t * 3f + 1f) * u * .3f) }, fur, style = Stroke(u * .18f, cap = StrokeCap.Round))
    drawOval(fur, Offset(body.x - u * .6f, body.y - u * .45f), Size(u * 1.2f, u * 1f))
    for (k in 0..2) drawLine(stripe, Offset(body.x + u * (.0f + k * .2f), body.y - u * .4f), Offset(body.x + u * (.1f + k * .2f), body.y - u * .1f), u * .06f, StrokeCap.Round)
    val head = Offset(body.x - u * .35f, body.y - u * .65f)
    // Ears, head, face turned toward the plane.
    for (sd in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(head.x + sd * u * .15f, head.y - u * .3f); lineTo(head.x + sd * u * .38f, head.y - u * .6f); lineTo(head.x + sd * u * .4f, head.y - u * .1f); close() }, fur)
    drawCircle(fur, u * .42f, head)
    val gaze = (-look / 4f).coerceIn(-1f, 1f) * u * .06f
    for (sd in listOf(-1f, 1f)) { drawOval(Color(0xFFFFF6C8), Offset(head.x + sd * u * .17f - u * .1f - gaze, head.y - u * .12f), Size(u * .2f, u * .22f)); drawOval(Color(0xFF203040), Offset(head.x + sd * u * .17f - u * .04f - gaze * 1.5f, head.y - u * .1f), Size(u * .08f, u * .18f)) }
    drawPath(Path().apply { moveTo(head.x - u * .06f, head.y + u * .1f); lineTo(head.x + u * .06f, head.y + u * .1f); lineTo(head.x, head.y + u * .17f); close() }, Color(0xFFFF8FA8))
    for (sd in listOf(-1f, 1f)) for (k in 0..1) drawLine(Color.White, Offset(head.x + sd * u * .15f, head.y + u * .16f), Offset(head.x + sd * u * .55f, head.y + u * (.08f + k * .12f)), u * .02f, alpha = .8f)
    // The paw: a soft bat upward, or tucked in.
    val swing = if (paw) sin((phase / .8f).coerceIn(0f, 1f) * PI.toFloat()) else 0f
    val pawTip = Offset(head.x - u * .15f, a.y - u * .1f - swing * u * 2.8f)
    if (swing > .05f) { drawLine(fur, Offset(head.x - u * .1f, body.y), pawTip, u * .26f, StrokeCap.Round); drawCircle(Color.White, u * .17f, pawTip); for (k in -1..1) drawCircle(Color(0xFFFF8FA8), u * .04f, pawTip + Offset(k * u * .07f, -u * .07f)) }
    else drawOval(Color.White, Offset(head.x - u * .35f, a.y - u * .18f), Size(u * .32f, u * .2f))
}

private fun DrawScope.drawPlaneStar(c: Offset, r: Float, t: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x77FFE27A), Color.Transparent), c, r * 2f), r * 2f, c)
    rotate(sin(t * 2f) * 15f, c) { val p = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .48f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFC21A)), c.y - r, c.y + r)); drawPath(p, Color(0xFFC88A10), style = Stroke(r * .1f)) }
}

/** A folded paper plane seen from the side, nose to the right, tilted by its pitch. */
private fun DrawScope.drawPaperPlane(c: Offset, s: Float, pitch: Float, alpha: Float, lifting: Boolean, t: Float) {
    val wob = sin(t * 7f) * .02f
    rotate(-(pitch + wob) * 57.3f, c) {
        drawOval(Color.Black.copy(alpha = .12f * alpha), Offset(c.x - s * .6f, c.y + s * .45f), Size(s * 1.2f, s * .14f))
        // Far wing, body, near wing with a crease and a stripe.
        drawPath(Path().apply { moveTo(c.x + s * .75f, c.y); lineTo(c.x - s * .7f, c.y - s * .38f); lineTo(c.x - s * .45f, c.y - s * .05f); close() }, Color(0xFFD9D4C8), alpha = alpha)
        drawPath(Path().apply { moveTo(c.x + s * .75f, c.y); lineTo(c.x - s * .6f, c.y + s * .05f); lineTo(c.x - s * .5f, c.y + s * .25f); close() }, Color(0xFFE8E2D4), alpha = alpha)
        drawPath(Path().apply { moveTo(c.x + s * .75f, c.y); lineTo(c.x - s * .75f, c.y - s * (if (lifting) .12f else .05f)); lineTo(c.x - s * .45f, c.y + s * .12f); close() }, Brush.linearGradient(listOf(Color.White, Color(0xFFF2EDE0)), Offset(c.x - s * .7f, c.y - s * .1f), Offset(c.x + s * .7f, c.y + s * .1f)), alpha = alpha)
        // A soft grey edge so the white paper reads on pale walls.
        drawPath(Path().apply { moveTo(c.x + s * .75f, c.y); lineTo(c.x - s * .75f, c.y - s * (if (lifting) .12f else .05f)); lineTo(c.x - s * .45f, c.y + s * .12f); close() }, Color(0xFF8A8478), alpha = .55f * alpha, style = Stroke(s * .03f, join = StrokeJoin.Round))
        drawLine(Color(0xFFBFB8A8), Offset(c.x + s * .72f, c.y), Offset(c.x - s * .55f, c.y + s * .06f), s * .025f, alpha = alpha)
        drawLine(Color(0xFFFF6B6B), Offset(c.x - s * .35f, c.y - s * .02f), Offset(c.x - s * .6f, c.y - s * .07f), s * .06f, StrokeCap.Round, alpha = alpha)
        drawLine(Color(0xFF5AB8FF), Offset(c.x - s * .3f, c.y + s * .06f), Offset(c.x - s * .55f, c.y + s * .03f), s * .06f, StrokeCap.Round, alpha = alpha)
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawPlaneDemo(ink: TextMeasurer, t: Float, x: Float, y: Float, pitch: Float, level: Int = 6, lift: Boolean = false, plane: Float = 1.3f) {
    val r = PlaneRun(PlaneRules.new(level, false, 1).copy(x = x, y = y, pitch = pitch, time = t, check = floor(x / PlaneRules.CHUNK) * PlaneRules.CHUNK)); r.lift = lift
    val v = PlaneView().also { it.time = t; it.foldAt = -9f; it.planeSize = plane }
    drawPlaneScene(r, v, Look.dark, ink, false, 9999f, 0f)
}

internal val PaperPlaneCover: DrawScope.(TextMeasurer) -> Unit = { ink -> clipRect { drawPlaneDemo(ink, 1.2f, 37f, 7.5f, .15f, lift = true, plane = 2.3f) } }

internal val PaperPlaneGuide = arcadeGuide(
    GuidePage("Hold to climb", "Hold anywhere to lift the nose. You climb, but slow down.", 2.4f) { t, ink ->
        val k = (t % 2.4f) / 2.4f; drawPlaneDemo(ink, t, 34f + k * 6f, 5f + k * 2.5f, .35f, lift = true); drawFinger(Offset(size.width * .7f, size.height * .75f), size.width * .1f, 1f, true) },
    GuidePage("Let go to glide", "Let go and the nose dips: you sink, but pick up speed.", 2.4f) { t, ink ->
        val k = (t % 2.4f) / 2.4f; drawPlaneDemo(ink, t, 34f + k * 9f, 8f - k * 2.5f, -.17f) },
    GuidePage("Ride the warm air", "Warm air over radiators and sunny stones lifts you up. Slow down in it to rise more.", 2.4f) { t, ink ->
        val r = PlaneRun(PlaneRules.new(6, false, 1)); val vent = r.chunk(1).first { it.kind == PlaneRules.VENT }; val k = (t % 2.4f) / 2.4f
        drawPlaneDemo(ink, t, vent.x0 - 1f + k * (vent.x1 - vent.x0 + 2f), 3f + k * 4f, .2f) },
    GuidePage("Mind the fans and the cat", "A fan blows you down and the cat likes to bat at planes. A bump folds a new plane at the last flag.", 2.6f) { t, ink ->
        drawPlaneDemo(ink, t, 93f + (t % 2.6f) * 3f, 6.5f, 0f, level = 14) }
)

private suspend fun planeWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
