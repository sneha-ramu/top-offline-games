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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Each level's stack shades from one colour to another and back; a sky to match; the plate shape. */
private class SmashLook(val a: Color, val b: Color, val skyTop: Color, val skyFoot: Color, val ball: Color, val petal: Float)
private val SmashLooks = listOf(
    SmashLook(Color(0xFFFF5C8A), Color(0xFFFFB347), Color(0xFFFFE3EC), Color(0xFFFFF4D6), Color(0xFF5B6CFF), .0f),
    SmashLook(Color(0xFF34D1BF), Color(0xFF3A86FF), Color(0xFFDDF8F3), Color(0xFFE2ECFF), Color(0xFFFF6B35), .12f),
    SmashLook(Color(0xFFB15CFF), Color(0xFFFF6FD8), Color(0xFFF0E4FF), Color(0xFFFFE4F6), Color(0xFF16C79A), .06f),
    SmashLook(Color(0xFFFFC93C), Color(0xFF7BD389), Color(0xFFFFF6D6), Color(0xFFE6F8E6), Color(0xFFE63946), .16f),
    SmashLook(Color(0xFF4CC9F0), Color(0xFFB5179E), Color(0xFFE0F6FF), Color(0xFFF7E0F2), Color(0xFFFFB703), .09f)
)
private val SmashDark = Color(0xFF232330)

private class SmashShard(val depth: Float, val a0: Float, val color: Color, var dx: Float, var dy: Float, val vx: Float, var vy: Float, var turn: Float, val spin: Float) { var age = 0f }
private class SmashView {
    val motes = Motes(260); var time = 0f; var top = 0f; var hit = 0f; var crack = 0f; var flash = 0f; var bob = 0f; var won = 0f
    val shards = ArrayList<SmashShard>()
}

@Composable
internal fun BallSmashGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BallSmashBoard(game, state, store, endless) }
}

@Composable
private fun BallSmashBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<SmashState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(SmashRun(saved ?: SmashRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { SmashView().also { it.top = run.state.top.toFloat() } }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var top by remember(session) { mutableIntStateOf(run.state.top) }; var points by remember(session) { mutableIntStateOf(run.state.points) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { top; points; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; smashWait(ms); if (cheer == s) cheer = null } }
    val total = SmashRules.plates(level)
    val look = SmashLooks[if (endless) 0 else (level - 1) % SmashLooks.size]

    fun react() {
        for (e in run.events) when (e.event) {
            SmashEvent.SMASH -> { view.hit = 1f
                val p = run.plate(e.plate); val turn = SmashRules.turnOf(p, run.spin, run.state.time); val rng = view.motes.rng; val col = smashColour(look, e.plate)
                for (k in 0 until SmashRules.SLICES) { val a = (k + .5f) * SmashRules.ARC + turn; val rad = a * PI.toFloat() / 180f
                    view.shards += SmashShard(e.plate.toFloat(), k * SmashRules.ARC + turn, if (p.slices[k] == 1) SmashDark else col, 0f, 0f, cos(rad) * (1.1f + rng.nextFloat() * .9f), -(.2f + rng.nextFloat() * .6f) + sin(rad) * .3f, 0f, (rng.nextFloat() - .5f) * 300f) }
                if (view.shards.size > 160) repeat(view.shards.size - 160) { view.shards.removeAt(0) }
                store.playClip(if (run.hot) "smash_hot.wav" else "smash_break.wav", min(9, (e.count - 1) / 3), .42f); if (e.count % 3 == 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            SmashEvent.FEVER -> { store.playClip("smash_fever.wav", 0, .55f); shout("White hot!", 900); view.flash = 1f }
            SmashEvent.COOL -> {}
            SmashEvent.DARK -> { view.crack = 1f; store.playClip("smash_dark.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (!endless) shout("Dark plate!", 1200) }
            SmashEvent.WON -> { finished = true; view.won = .001f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Level $level smashed!", 1500)
                repeat(70) { val rng = view.motes.rng; val a = -PI.toFloat() * rng.nextFloat(); val v = 1.5f + rng.nextFloat() * 2.5f; view.motes.add(0f, -.6f, cos(a) * v, sin(a) * v * 1.2f, .035f + .03f * rng.nextFloat(), 1.5f, listOf(look.a, look.b, look.ball, Color.White)[it % 4], 3f, kind = 2, spin = 500f) }
                val s = run.toState(); scope.launch { smashWait(1500); store.recordVaultWin(game, s.points, "Level $level smashed!", if (s.fails == 0) 3 else if (s.fails <= 2) 2 else 1) } }
            SmashEvent.OVER -> { finished = true; val n = run.state.points; store.updateVaultBestScore(game, n); scope.launch { smashWait(1400); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Dark plate", "You smashed ${run.state.top} plates for $n points." + if (best > n) " Your best is $best." else "") } }
        }
        run.events.clear(); top = run.state.top; points = run.state.points
    }

    fun stepView(dt: Float) {
        view.time += dt; view.motes.step(dt); view.hit = max(0f, view.hit - dt * 9f); view.crack = max(0f, view.crack - dt * 1.8f); view.flash = max(0f, view.flash - dt * 2f)
        if (view.won > 0f) view.won += dt
        view.top += (run.state.top - view.top) * min(1f, dt * 14f)
        view.bob = if (run.holding) max(0f, view.bob - dt * 8f) else (view.bob + dt * 2.6f) % 1f
        for (s in view.shards) { s.age += dt; s.vy += 3.5f * dt; s.dx += s.vx * dt; s.dy += s.vy * dt; s.turn += s.spin * dt }; view.shards.removeAll { it.age > .8f }
        if (run.hot && !finished) repeat(3) { val rng = view.motes.rng; view.motes.add((rng.nextFloat() - .5f) * .12f, -.3f, (rng.nextFloat() - .5f) * .3f, -1.2f - rng.nextFloat(), .05f + rng.nextFloat() * .05f, .35f, listOf(Color(0xFFFFF2B0), Color(0xFFFFA63A), Color(0xFFFF5A1F))[rng.nextInt(3)], 0f, kind = 0) }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> stepView(dt) }) { if (!finished) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() } }

    ArcadeTable(tall = .5f..0.8f, wide = .5f..0.7f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", if (best > 0) min(1f, points / best.toFloat()) else null, "$top", "plates")
            else GoalCard(m, "Level $level", "Smash to the bottom", min(1f, top / total.toFloat()), "${max(0, total - top)}", "to go") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = SmashRun(SmashRules.new(level, endless, Random.nextInt(1, 1_000_000))); view.top = 0f; view.shards.clear(); view.motes.clear(); top = 0; points = 0; clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in DownKeys) { if (d) clock.go(); run.holding = d && !finished; true } else false }
            .semantics { contentDescription = "Ball smash. Hold to smash the ball down through the turning plates; let go before a dark plate comes under it. $top of $total plates smashed." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); clock.go(); if (!finished) run.holding = true
                try {
                    while (true) {
                        val finger = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        if (!finger.pressed || finger.isConsumed) break
                        finger.consume()
                    }
                } finally {
                    run.holding = false
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawSmashScene(run, view, look, dark, endless, level) }
            StartCard(clock, "Hold to smash", "Let go on dark", show = !finished && !clock.ran, at = BiasAlignment(0f, -.45f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

private fun smashColour(look: SmashLook, i: Int): Color { val t = (i % 24) / 24f; return lerp(look.a, look.b, (1f - cos(t * 2 * PI.toFloat())) / 2f) }

// ==================== DRAWING ====================

private class SmashFrame(val cx: Float, val y0: Float, val r: Float, val pole: Float, val k: Float, val deep: Float, val sp: Float, val top: Float, val petal: Float) {
    fun y(depth: Float) = y0 + (depth - top) * sp
    fun rad(a: Float, base: Float) = base * (1f - petal * (.5f - .5f * cos((a * PI.toFloat() / 180f) * SmashRules.SLICES)))
    fun at(a: Float, rad: Float, depth: Float, drop: Float = 0f): Offset { val t = a * PI.toFloat() / 180f; return Offset(cx + cos(t) * rad, y(depth) + sin(t) * rad * k + drop) }
}

private fun DrawScope.smashFrame(top: Float, petal: Float): SmashFrame {
    val r = min(size.width * .42f, size.height * .19f); val deep = r * .2f
    return SmashFrame(size.width / 2, size.height * .4f, r, r * .17f, .4f, deep, deep * 1.02f, top, petal)
}

private fun DrawScope.drawSmashScene(r: SmashRun, v: SmashView, look: SmashLook, dark: Boolean, endless: Boolean, level: Int) {
    val f = smashFrame(v.top, look.petal); val s = r.state
    val skyTop = if (dark) lerp(look.skyTop, Color(0xFF0C0A1E), .86f) else look.skyTop; val skyFoot = if (dark) lerp(look.skyFoot, Color(0xFF1C1030), .8f) else look.skyFoot
    drawRect(Brush.verticalGradient(listOf(skyTop, skyFoot)))
    // Big soft rings of light behind the stack, turning slowly.
    for (q in 0 until 3) drawCircle(lerp(look.a, look.b, q / 2f), size.width * (.35f + q * .18f), Offset(size.width / 2, size.height * .42f), style = Stroke(size.width * .05f), alpha = if (dark) .07f else .1f)
    if (v.flash > 0f || r.hot) drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFFFF8A2A).copy(alpha = .35f * max(v.flash, if (r.hot) .6f + .2f * sin(v.time * 12f) else 0f))), Offset(size.width / 2, size.height / 2), size.maxDimension * .7f))
    val goalAt = if (endless) Int.MAX_VALUE else SmashRules.plates(level)
    val first = s.top; val last = min(goalAt, first + ((size.height - f.y0) / f.sp).toInt() + 2)
    // The pole runs down behind everything; plates from the bottom up so each covers the one below.
    drawRect(Brush.horizontalGradient(listOf(Color(0xFFDADCE8), Color.White, Color(0xFF9EA2B8)), f.cx - f.pole, f.cx + f.pole), Offset(f.cx - f.pole, f.y(first - 2.2f)), Size(f.pole * 2, size.height))
    for (i in last downTo first) drawSmashPlate(r.plate(i), i, f, SmashRules.turnOf(r.plate(i), r.spin, s.time), look, if (i == first) v.crack else 0f, top = i == first)
    for (sh in v.shards) drawSmashShard(sh, f)
    // The ball bobs on the top plate, and dives into it while held.
    val br = f.r * .2f; val bounce = if (r.holding || r.done) 0f else abs(sin(v.bob * PI.toFloat())) * f.r * .55f + v.crack * f.r * .6f
    val c = Offset(f.cx, f.y(v.top) + (f.r + f.pole) / 2 * f.k - br - bounce + v.hit * br * .3f)
    v.motes.each { m -> val p = Offset(f.cx + m.x * f.r, c.y + m.y * f.r); when (m.kind) {
        2 -> rotate(m.turn, p) { drawRect(m.color, p - Offset(m.r * f.r, m.r * f.r * .5f), Size(m.r * f.r * 2, m.r * f.r), alpha = 1f - m.k * m.k) }
        else -> drawCircle(m.color, m.r * f.r * (1f - m.k * .5f), p, alpha = (1f - m.k) * .85f) } }
    if (!r.over) {
        val sq = if (r.holding) .18f else (1f - min(1f, bounce / (f.r * .1f))) * .22f; val w = br * (1f + sq); val h = br * (1f - sq)
        val col = if (r.hot) Color(0xFFFFE9C2) else look.ball
        if (r.hot) drawCircle(SafeBrush.radialGradient(listOf(Color(0xAAFFB347), Color.Transparent), c, br * 3f), br * 3f, c)
        val bc = Offset(c.x, c.y + (br - h))
        drawOval(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .6f), col, lerp(col, Color.Black, .35f)), bc - Offset(w * .35f, h * .4f), w * 1.5f), bc - Offset(w, h), Size(w * 2, h * 2))
        drawCircle(Color.White, br * .24f, bc - Offset(w * .35f, h * .4f), alpha = .85f)
    }
    drawSmashHeat(r, v, look)
}

/** One plate: petal slices with a lit top and a deep rim; dark slices glossy black; the last plate gold. */
private fun DrawScope.drawSmashPlate(p: SmashPlate, i: Int, f: SmashFrame, turn: Float, look: SmashLook, crack: Float, top: Boolean) {
    val steps = 6; val col = smashColour(look, i)
    fun sliceColours(k: Int): Pair<Color, Color> = when { p.goal -> (if (k % 2 == 0) Color(0xFFFFD34A) else Color(0xFFFFF1B0)) to Color(0xFFC08A12); p.slices[k] == 1 -> lerp(SmashDark, Color(0xFFFF3B3B), crack * .6f) to Color(0xFF0E0E16); else -> col to lerp(col, Color.Black, .32f) }
    for (pass in 0..1) for (k in 0 until SmashRules.SLICES) {
        val a0 = k * SmashRules.ARC + turn; val a1 = a0 + SmashRules.ARC; val m = (((a0 + a1) / 2) % 360f + 360f) % 360f; val front = m < 180f
        if ((pass == 0) == front) continue
        val (topCol, sideCol) = sliceColours(k)
        if (front) { val side = Path()
            for (q in 0..steps) { val a = a0 + (a1 - a0) * q / steps; val pt = f.at(a, f.rad(a, f.r), i.toFloat()); if (q == 0) side.moveTo(pt.x, pt.y) else side.lineTo(pt.x, pt.y) }
            for (q in steps downTo 0) { val a = a0 + (a1 - a0) * q / steps; val pt = f.at(a, f.rad(a, f.r), i.toFloat(), f.deep); side.lineTo(pt.x, pt.y) }; side.close()
            drawPath(side, lerp(sideCol, Color.Black, .12f - .12f * sin(m * PI.toFloat() / 180f)))
            drawPath(side, Color.Black, style = Stroke(1f), alpha = .12f) }
        if (top) { val face = Path()
            for (q in 0..steps) { val a = a0 + (a1 - a0) * q / steps; val pt = f.at(a, f.rad(a, f.r), i.toFloat()); if (q == 0) face.moveTo(pt.x, pt.y) else face.lineTo(pt.x, pt.y) }
            for (q in steps downTo 0) { val a = a0 + (a1 - a0) * q / steps; val pt = f.at(a, f.pole, i.toFloat()); face.lineTo(pt.x, pt.y) }; face.close()
            drawPath(face, lerp(topCol, Color.White, .18f + .1f * sin(m * PI.toFloat() / 180f)))
            if (p.slices[k] == 1 && !p.goal) { val g = f.at((a0 + a1) / 2, f.r * .7f, i.toFloat()); drawCircle(Color.White, f.r * .05f, g, alpha = .3f) }
            drawPath(face, Color.Black, style = Stroke(1f), alpha = .1f) }
        if (top && pass == 0 && k == SmashRules.SLICES - 1) {
            // The pole pokes up through the top plate, in front of its back half.
            drawRect(Brush.horizontalGradient(listOf(Color(0xFFDADCE8), Color.White, Color(0xFF9EA2B8)), f.cx - f.pole, f.cx + f.pole), Offset(f.cx - f.pole, f.y(i - 2.2f)), Size(f.pole * 2, f.y(i.toFloat()) - f.y(i - 2.2f)))
            drawOval(Color(0xFFEDEFF7), Offset(f.cx - f.pole, f.y(i - 2.2f) - f.pole * f.k), Size(f.pole * 2, f.pole * 2 * f.k))
        }
    }
}

private fun DrawScope.drawSmashShard(s: SmashShard, f: SmashFrame) {
    val fade = (1f - s.age / .8f).coerceIn(0f, 1f); if (fade <= 0f) return
    val a0 = s.a0; val a1 = a0 + SmashRules.ARC; val off = Offset(s.dx * f.r, s.dy * f.r); val p = Path()
    for (q in 0..4) { val a = a0 + (a1 - a0) * q / 4; val pt = f.at(a, f.rad(a, f.r), s.depth) + off; if (q == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
    for (q in 4 downTo 0) { val pt = f.at(a0 + (a1 - a0) * q / 4, f.pole * 1.4f, s.depth) + off; p.lineTo(pt.x, pt.y) }; p.close()
    val c = f.at((a0 + a1) / 2, f.r * .6f, s.depth) + off
    rotate(s.turn, c) { drawPath(p, s.color, alpha = fade); drawPath(p, Color.White, style = Stroke(2f), alpha = fade * .35f) }
}

/** The fever bar down the right edge, with a little flame at its top. */
private fun DrawScope.drawSmashHeat(r: SmashRun, v: SmashView, look: SmashLook) {
    val u = min(size.width, size.height * .5f) / 10f; val x = size.width - u * .85f; val y0 = size.height * .3f; val h = size.height * .32f; val w = u * .32f
    drawRoundRect(Color.Black.copy(alpha = .18f), Offset(x - w / 2, y0), Size(w, h), CornerRadius(w / 2))
    val k = r.state.heat; if (k > 0f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFF7A2E), Color(0xFFFF3B5C)), y0 + h * (1f - k), y0 + h), Offset(x - w / 2, y0 + h * (1f - k)), Size(w, h * k), CornerRadius(w / 2), alpha = if (r.hot) .75f + .25f * sin(v.time * 14f) else 1f)
    val c = Offset(x, y0 - u * .45f); val fl = Path().apply { moveTo(c.x, c.y - u * .4f); cubicTo(c.x + u * .32f, c.y - u * .05f, c.x + u * .3f, c.y + u * .3f, c.x, c.y + u * .3f); cubicTo(c.x - u * .3f, c.y + u * .3f, c.x - u * .32f, c.y - u * .05f, c.x, c.y - u * .4f); close() }
    drawPath(fl, if (k > 0f) Color(0xFFFF7A2E) else Color.Black.copy(alpha = .2f)); drawCircle(Color(0xFFFFE27A), u * .12f, c + Offset(0f, u * .12f), alpha = if (k > 0f) 1f else .3f)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawSmashDemo(t: Float, turn: Float, plates: List<SmashPlate>, top: Float, look: SmashLook, hold: Boolean, hot: Boolean = false, heat: Float = 0f) {
    val f0 = smashFrame(top, look.petal); val f = SmashFrame(f0.cx, size.height * .42f, f0.r, f0.pole, f0.k, f0.deep, f0.sp, top, look.petal)
    drawRect(Brush.verticalGradient(listOf(if (Look.dark) lerp(look.skyTop, Color(0xFF0C0A1E), .86f) else look.skyTop, if (Look.dark) lerp(look.skyFoot, Color(0xFF1C1030), .8f) else look.skyFoot)))
    val first = floor(top).toInt().coerceAtLeast(0)
    drawRect(Brush.horizontalGradient(listOf(Color(0xFFDADCE8), Color.White, Color(0xFF9EA2B8)), f.cx - f.pole, f.cx + f.pole), Offset(f.cx - f.pole, f.y(first - 2.2f)), Size(f.pole * 2, size.height))
    for (i in min(plates.size - 1, first + 30) downTo first) drawSmashPlate(plates[i], i, f, turn + plates[i].offset, look, 0f, top = i == first)
    val br = f.r * .2f; val b = if (hold) 0f else abs(sin(t * 2.6f * PI.toFloat())) * f.r * .55f
    val c = Offset(f.cx, f.y(top) + (f.r + f.pole) / 2 * f.k - br - b); val col = if (hot) Color(0xFFFFE9C2) else look.ball
    if (hot) drawCircle(SafeBrush.radialGradient(listOf(Color(0xAAFFB347), Color.Transparent), c, br * 3f), br * 3f, c)
    drawCircle(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .6f), col, lerp(col, Color.Black, .35f)), c - Offset(br * .35f, br * .4f), br * 1.5f), br, c)
    if (heat > 0f) { val w = size.width * .03f; drawRoundRect(Color(0xFFFF7A2E), Offset(size.width * .92f - w / 2, size.height * .62f - size.height * .3f * heat), Size(w, size.height * .3f * heat), CornerRadius(w / 2)) }
}
private fun smashDemo(n: Int, dark: (Int) -> IntArray) = List(n) { i -> SmashPlate(dark(i), i * 7f, 1f) }
private val SmashDemoPlates = smashDemo(40) { i -> IntArray(SmashRules.SLICES) { k -> if (i % 4 == 2 && (k == 2 || k == 3)) 1 else 0 } }

internal val BallSmashCover: DrawScope.(TextMeasurer) -> Unit = { _ -> drawSmashDemo(0f, 20f, SmashDemoPlates, 0f, SmashLooks[0], hold = false) }

internal val BallSmashGuide = arcadeGuide(
    GuidePage("Hold to smash", "Hold anywhere and the ball smashes down through the plates. Let go and it bounces.", 3f) { t, _ ->
        val hold = (t % 3f) < 1.8f; drawSmashDemo(t, t * 80f, SmashDemoPlates, if (hold) (t % 3f) * 3f else 5.4f, SmashLooks[1], hold)
        drawFinger(Offset(size.width * .7f, size.height * .82f), size.width * .16f, 1f, hold)
    },
    GuidePage("Let go before dark", "Dark slices will not break. Let go before one turns under the ball.", 3f) { t, _ ->
        val plates = smashDemo(20) { i -> IntArray(SmashRules.SLICES) { k -> if (k in 1..3) 1 else 0 } }
        drawSmashDemo(t, t * 90f + 200f, plates, 0f, SmashLooks[2], hold = false)
    },
    GuidePage("Fever melts all", "Keep smashing without letting go and the bar fills. White hot, the ball breaks dark plates too.", 3f) { t, _ ->
        val plates = smashDemo(60) { i -> IntArray(SmashRules.SLICES) { k -> if (k in 2..4) 1 else 0 } }; val k = (t % 3f) / 3f
        drawSmashDemo(t, t * 80f, plates, k * 14f, SmashLooks[3], hold = true, hot = k > .4f, heat = min(1f, k * 2.5f))
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun smashWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
