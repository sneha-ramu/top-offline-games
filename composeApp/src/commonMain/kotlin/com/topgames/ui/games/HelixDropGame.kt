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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Each level its own colours: sky top and foot, pole, plate top and side, ball, and the ball's splash. */
private class HelixLook(val top: Color, val foot: Color, val pole: Color, val plate: Color, val side: Color, val ball: Color, val splat: Color)
private val HelixLooks = listOf(
    HelixLook(Color(0xFF8FD3FF), Color(0xFFFFD6E8), Color(0xFFFFFFFF), Color(0xFF3E7BFA), Color(0xFF2551C4), Color(0xFFFFC23A), Color(0xFFFFA81E)),
    HelixLook(Color(0xFFFFE29A), Color(0xFFFFA9A0), Color(0xFFFFF6EC), Color(0xFF13B59A), Color(0xFF0B806C), Color(0xFFFF5D8F), Color(0xFFE23F72)),
    HelixLook(Color(0xFFC7B8FF), Color(0xFF8BE3E0), Color(0xFFF4F0FF), Color(0xFFFF8A3D), Color(0xFFC85A16), Color(0xFF6E5BFF), Color(0xFF5440E6)),
    HelixLook(Color(0xFFB6F0C2), Color(0xFFFFF0A8), Color(0xFFFFFFFF), Color(0xFFB23ADB), Color(0xFF7E1EA3), Color(0xFF29C46B), Color(0xFF14A555)),
    HelixLook(Color(0xFFFFC2D6), Color(0xFFB6D8FF), Color(0xFFFFF8FB), Color(0xFF2CB3E8), Color(0xFF1580AE), Color(0xFFFF7A2E), Color(0xFFE85A10)),
    HelixLook(Color(0xFFFFD0A6), Color(0xFFD7B6FF), Color(0xFFFFFAF2), Color(0xFF3FBF5A), Color(0xFF268A3C), Color(0xFFE8388A), Color(0xFFC21C6C))
)
private val HelixRed = Color(0xFFF2293A)

private class HelixShard(val ring: Int, val a0: Float, val red: Boolean, val look: Int, var dx: Float, var dy: Float, val vx: Float, var vy: Float, var turn: Float, val spin: Float) { var age = 0f }
private class HelixSplat(val ring: Int, val at: Float, val size: Float, val seed: Int, val look: Int) { var age = 0f }
private class HelixView {
    val motes = Motes(220); var time = 0f; var cam = -1f; var camTo = -1f; var squash = 0f; var shown = 0f; var burst = 0f; var burstAt = Offset.Zero
    var drag = 0f; var keyTurn = 0f; var won = 0f
    val shards = ArrayList<HelixShard>(); val splats = ArrayList<HelixSplat>()
    val gone = HashSet<Int>()
}

@Composable
internal fun HelixDropGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HelixDropBoard(game, state, store, endless) }
}

@Composable
private fun HelixDropBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<HelixState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(HelixRun(saved ?: HelixRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { HelixView().also { v -> v.cam = run.state.y; v.camTo = run.state.y } }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var passed by remember(session) { mutableIntStateOf(run.state.passed) }; var points by remember(session) { mutableIntStateOf(run.state.points) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { passed; points; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; helixWait(ms); if (cheer == s) cheer = null } }
    val total = HelixRules.rings(level)
    val lookOf = { i: Int -> if (endless) (i / 12) % HelixLooks.size else (level - 1) % HelixLooks.size }

    fun breakRing(i: Int, smash: Boolean) {
        if (!view.gone.add(i)) return
        val r = run.ring(i); val rng = view.motes.rng; val turn = run.state.turn + r.spin * run.state.time
        for (k in 0 until HelixRules.SLICES) { if (r.slices[k] == 1) continue
            val a = (k + .5f) * HelixRules.ARC + turn; val rad = a * PI.toFloat() / 180f; val p = if (smash) 1.6f else 1f
            view.shards += HelixShard(i, k * HelixRules.ARC + turn, r.slices[k] == 2, lookOf(i), 0f, 0f, cos(rad) * (.9f + rng.nextFloat() * .8f) * p, -(.6f + rng.nextFloat() * .9f) * p + sin(rad) * .4f, 0f, (rng.nextFloat() - .5f) * 260f) }
    }

    fun react() {
        for (e in run.events) when (e.event) {
            HelixEvent.BOUNCE -> { view.squash = 1f; store.playClip("helix_bounce.wav", min(6, e.count % 7), .42f); if (view.splats.size > 40) view.splats.removeAt(0); view.splats += HelixSplat(e.ring, e.at, .7f + view.motes.rng.nextFloat() * .5f, view.motes.rng.nextInt(1000), lookOf(e.ring)) }
            HelixEvent.PASS -> { breakRing(e.ring, false); store.playClip("helix_pass.wav", min(9, e.count - 1), .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (e.count >= 2) shout("+${e.count}", 500) }
            HelixEvent.FIRE -> { store.playClip("helix_fire.wav", 0, .5f); shout("On fire!", 900) }
            HelixEvent.SMASH -> { breakRing(e.ring, true); view.squash = 1f; store.playClip("helix_smash.wav", 0, .65f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Smash!", 800) }
            HelixEvent.BURST -> { view.burst = 1f; store.playClip("helix_burst.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                repeat(26) { val rng = view.motes.rng; val a = rng.nextFloat() * 6.283f; val v = 1.5f + rng.nextFloat() * 3f; view.motes.add(0f, run.state.y, cos(a) * v * .35f, sin(a) * v * .25f - 1.2f, .03f + .04f * rng.nextFloat(), .6f + .4f * rng.nextFloat(), HelixLooks[lookOf(e.ring)].ball, 6f, kind = 1) }
                if (!endless) shout("Red slice!", 1400) }
            HelixEvent.WON -> { finished = true; view.won = .001f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Level $level done!", 1500)
                repeat(60) { val rng = view.motes.rng; val a = -PI.toFloat() * rng.nextFloat(); val v = 2f + rng.nextFloat() * 3f; view.motes.add(0f, run.state.y, cos(a) * v * .4f, sin(a) * v * .5f - 1f, .03f + .03f * rng.nextFloat(), 1.4f, HelixLooks[it % HelixLooks.size].plate, 3f, kind = 2, spin = 500f) }
                val s = run.toState(); scope.launch { helixWait(1500); store.recordVaultWin(game, s.points, "Level $level done!", if (s.fails == 0) 3 else if (s.fails <= 2) 2 else 1) } }
            HelixEvent.OVER -> { finished = true; val n = run.state.points; store.updateVaultBestScore(game, n); scope.launch { helixWait(1400); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Red slice", "You dropped through ${run.state.passed} rings for $n points." + if (best > n) " Your best is $best." else "") } }
        }
        run.events.clear(); passed = run.state.passed; points = run.state.points
    }

    fun stepView(dt: Float) {
        view.time += dt; view.motes.step(dt); view.squash = max(0f, view.squash - dt * 6f); view.burst = max(0f, view.burst - dt * 2.2f)
        if (view.won > 0f) view.won += dt
        // The camera only ever follows the ball down, a little behind it.
        val y = run.state.y; if (y > view.camTo) view.camTo = y; if (run.state.vy < 0f && y < view.camTo - 1.2f) view.camTo = y + .4f
        view.cam += (view.camTo - view.cam) * min(1f, dt * 7f)
        view.shown += (passed - view.shown) * min(1f, dt * 6f)
        for (s in view.shards) { s.age += dt; s.vy += 3.2f * dt; s.dx += s.vx * dt; s.dy += s.vy * dt; s.turn += s.spin * dt }; view.shards.removeAll { it.age > 1.1f }
        for (s in view.splats) s.age += dt
        if (run.state.streak >= 2 && !finished) repeat(if (run.fire) 3 else 1) { val rng = view.motes.rng; view.motes.add((rng.nextFloat() - .5f) * .1f, run.state.y + .02f, (rng.nextFloat() - .5f) * .2f, -.6f - rng.nextFloat() * .6f, .05f + rng.nextFloat() * .05f, .35f + rng.nextFloat() * .2f, if (run.fire) listOf(Color(0xFFFFE27A), Color(0xFFFF9A2E), Color(0xFFFF4A1E))[rng.nextInt(3)] else Color.White, -1f, kind = 0) }
        if (view.keyTurn != 0f && !finished) run.turn(view.keyTurn * 210f * dt)
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> stepView(dt) }) { if (!finished) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() } }

    ArcadeTable(tall = .5f..0.8f, wide = .5f..0.7f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", if (best > 0) min(1f, points / best.toFloat()) else null, "$passed", "rings")
            else GoalCard(m, "Level $level", "Drop to the bottom", min(1f, passed / total.toFloat()), "${max(0, total - passed)}", "to go") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = HelixRun(HelixRules.new(level, endless, Random.nextInt(1, 1_000_000))); view.gone.clear(); view.shards.clear(); view.splats.clear(); view.motes.clear(); view.cam = run.state.y; view.camTo = run.state.y; passed = 0; points = 0; clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { view.keyTurn = if (d) -1f else 0f; if (d) clock.go(); true }; in RightKeys -> { view.keyTurn = if (d) 1f else 0f; if (d) clock.go(); true }; else -> false } }
            .semantics { contentDescription = "Helix drop. A ball bounces on a tower of rings; drag sideways to turn the tower and bring a gap under the ball. Keep it off the red slices. $passed rings passed." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); clock.go(); var last = d.position.x
                while (true) {
                    val finger = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                    if (finger.isConsumed) break
                    val dx = finger.position.x - last
                    last = finger.position.x
                    if (!finished && dx != 0f) run.turn(-dx / size.width * 330f)
                    finger.consume()
                    if (!finger.pressed) break
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawHelixScene(run, view, lookOf, dark, ink, endless, level) }
            StartCard(clock, "Drag to turn", "Find the gaps", show = !finished && !clock.ran, at = BiasAlignment(0f, .62f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** Where things go: the tower's middle, ring size, squash of the ellipse, plate depth and ring spacing, all in pixels. */
private class HelixFrame(val cx: Float, val top: Float, val r: Float, val pole: Float, val k: Float, val deep: Float, val sp: Float, val cam: Float) {
    fun y(depth: Float) = top + (depth - cam) * sp
    fun at(a: Float, rad: Float, depth: Float, drop: Float = 0f): Offset { val t = a * PI.toFloat() / 180f; return Offset(cx + cos(t) * rad, y(depth) + sin(t) * rad * k + drop) }
}

private fun DrawScope.helixFrame(cam: Float): HelixFrame {
    val r = min(size.width * .43f, size.height * .2f); val sp = max(r * .95f, size.height / 5.6f)
    return HelixFrame(size.width / 2, size.height * .3f, r, r * .2f, .34f, r * .13f, sp, cam)
}

private fun DrawScope.drawHelixScene(r: HelixRun, v: HelixView, lookOf: (Int) -> Int, dark: Boolean, ink: TextMeasurer, endless: Boolean, level: Int) {
    val s = r.state; val f0 = helixFrame(v.cam)
    // Near the bottom the camera stops, so the goal plate sits low on the screen rather than over empty sky.
    val f = if (endless) f0 else helixFrame(min(v.cam, HelixRules.rings(level) - (size.height * .76f - f0.top) / f0.sp))
    val first = floor(f.cam - f.top / f.sp).toInt() - 1; val last = floor(f.cam + (size.height - f.top) / f.sp).toInt() + 1
    val look = HelixLooks[lookOf(max(0, floor(s.y).toInt()))]
    drawHelixSky(look, dark, v.cam, v.time)
    val foot = s.y + HelixRules.BALL
    fun shows(i: Int) = i >= 0 && i !in v.gone && !(i < foot - .001f) && !r.smashed(i)
    val goalAt = if (endless) Int.MAX_VALUE else HelixRules.rings(level)
    // Back halves, then the pole, then front halves: the tower reads as round.
    for (i in last downTo first) if (shows(i) && i <= goalAt) drawHelixRing(r.ring(i), i, f, s.turn + r.ring(i).spin * s.time, HelixLooks[lookOf(i)], v, back = true)
    val poleTop = max(0f, f.y(-.6f)); val poleFoot = if (endless) size.height else min(size.height, f.y(goalAt.toFloat()) + f.deep)
    if (poleFoot > poleTop) {
        drawRect(Brush.horizontalGradient(listOf(lerp(look.pole, Color.Black, .18f), look.pole, lerp(look.pole, Color.Black, .05f), lerp(look.pole, Color.Black, .3f)), f.cx - f.pole, f.cx + f.pole), Offset(f.cx - f.pole, poleTop), Size(f.pole * 2, poleFoot - poleTop))
        drawRect(Color.White, Offset(f.cx - f.pole * .55f, poleTop), Size(f.pole * .18f, poleFoot - poleTop), alpha = .35f)
    }
    for (i in last downTo first) if (shows(i) && i <= goalAt) drawHelixRing(r.ring(i), i, f, s.turn + r.ring(i).spin * s.time, HelixLooks[lookOf(i)], v, back = false)
    // Pieces of rings the ball went through.
    for (sh in v.shards) drawHelixShard(sh, f, HelixLooks[sh.look])
    // The ball, squashed a little as it lands, with its trail.
    val mid = (f.r + f.pole) / 2; val br = f.sp * HelixRules.BALL * 1.05f
    v.motes.each { m -> val c = Offset(f.cx + m.x * f.r, f.y(m.y) + mid * f.k - br); when (m.kind) {
        0 -> drawCircle(m.color, m.r * f.r * (1f - m.k * .6f), c, alpha = (1f - m.k) * .8f)
        2 -> rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * f.r, m.r * f.r * .5f), Size(m.r * f.r * 2, m.r * f.r), alpha = 1f - m.k * m.k) }
        else -> drawCircle(m.color, m.r * f.r, c, alpha = 1f - m.k) } }
    if (!r.over || v.burst > .5f) {
        val c = Offset(f.cx, f.y(s.y) + mid * f.k)
        val sq = v.squash * .28f; val w = br * (1f + sq); val h = br * (1f - sq)
        drawOval(Color.Black, Offset(c.x - br * .9f, f.y(floor(foot + .001f)) + mid * f.k - br * .2f), Size(br * 1.8f, br * .4f), alpha = .12f)
        val col = if (r.fire) Color(0xFFFF6A2A) else look.ball
        val bc = Offset(c.x, c.y + (br - h))
        drawOval(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .65f), col, lerp(col, Color.Black, .35f)), bc - Offset(w * .35f, h * .4f), w * 1.5f), bc - Offset(w, h), Size(w * 2, h * 2))
        drawCircle(Color.White, br * .22f, bc - Offset(w * .35f, h * .42f), alpha = .8f)
        if (r.fire) drawCircle(SafeBrush.radialGradient(listOf(Color(0x66FFB040), Color.Transparent), bc, br * 2.4f), br * 2.4f, bc)
    }
    if (v.burst > 0f) { val c = Offset(f.cx, f.y(s.y) + mid * f.k); drawCircle(look.ball, br * (1f + (1f - v.burst) * 3f), c, style = Stroke(br * .3f * v.burst), alpha = v.burst) }
    drawHelixProgress(r, v, f, look, ink, endless, level)
}

private fun DrawScope.drawHelixSky(look: HelixLook, dark: Boolean, cam: Float, t: Float) {
    val top = if (dark) lerp(look.top, Color(0xFF0E1030), .78f) else look.top; val foot = if (dark) lerp(look.foot, Color(0xFF1A1236), .74f) else look.foot
    drawRect(Brush.verticalGradient(listOf(top, foot)))
    // Soft lights drifting up past the tower as it falls.
    for (i in 0 until 14) { val x = size.width * scatter(i, 41); val y = ((scatter(i, 42) * 1.4f - cam * .07f * (1f + scatter(i, 43))) % 1.4f + 1.4f) % 1.4f - .2f; val rr = size.width * (.03f + .07f * scatter(i, 44))
        drawCircle(Color.White, rr, Offset(x + sin(t * .4f + i) * rr * .3f, y * size.height), alpha = if (dark) .06f else .22f) }
    if (dark) for (i in 0 until 30) drawCircle(Color.White, 1.5f + 2f * scatter(i, 45), Offset(size.width * scatter(i, 46), size.height * ((scatter(i, 47) - cam * .02f) % 1f + 1f) % 1f), alpha = .35f + .3f * sin(t * 2f + i))
}

/** One ring: each slice a wedge of plate with a lit top and a darker rim; red slices glossy; the goal a round plate. */
private fun DrawScope.drawHelixRing(ring: HelixRing, i: Int, f: HelixFrame, turn: Float, look: HelixLook, v: HelixView, back: Boolean) {
    val steps = 6
    for (k in 0 until HelixRules.SLICES) {
        val t = ring.slices[k]; if (t == 1) continue
        val a0 = k * HelixRules.ARC + turn; val a1 = a0 + HelixRules.ARC
        val m = (((a0 + a1) / 2) % 360f + 360f) % 360f; val front = m < 180f
        if (front == back) continue
        val red = t == 2
        val topCol = when { ring.goal -> if (k % 2 == 0) Color(0xFFFFD34A) else Color(0xFFFFF2B8); red -> HelixRed; else -> look.plate }
        val sideCol = when { ring.goal -> Color(0xFFC8921A); red -> Color(0xFFA0101E); else -> look.side }
        val light = .12f * sin(m * PI.toFloat() / 180f)
        if (front) {
            val side = Path(); for (q in 0..steps) { val p = f.at(a0 + (a1 - a0) * q / steps, f.r, i.toFloat()); if (q == 0) side.moveTo(p.x, p.y) else side.lineTo(p.x, p.y) }
            for (q in steps downTo 0) { val p = f.at(a0 + (a1 - a0) * q / steps, f.r, i.toFloat(), f.deep); side.lineTo(p.x, p.y) }; side.close()
            drawPath(side, lerp(sideCol, Color.Black, .1f - light))
        }
        val top = Path(); for (q in 0..steps) { val p = f.at(a0 + (a1 - a0) * q / steps, f.r, i.toFloat()); if (q == 0) top.moveTo(p.x, p.y) else top.lineTo(p.x, p.y) }
        for (q in steps downTo 0) { val p = f.at(a0 + (a1 - a0) * q / steps, f.pole, i.toFloat()); top.lineTo(p.x, p.y) }; top.close()
        drawPath(top, lerp(topCol, Color.White, light.coerceAtLeast(0f) * 1.2f))
        if (red) { val g = f.at((a0 + a1) / 2, f.r * .72f, i.toFloat()); drawCircle(Color.White, f.r * .05f, g, alpha = .35f) }
        drawPath(top, Color.Black, style = Stroke(1.2f), alpha = .08f)
    }
    if (!back) for (s in v.splats) if (s.ring == i) { val a = s.at + turn; val m = ((a % 360f) + 360f) % 360f
        val c = f.at(a, (f.r + f.pole) / 2, i.toFloat()); val rr = f.r * .1f * s.size * (1f - .5f * (1f - min(1f, s.age * 8f)))
        drawOval(look.splat, Offset(c.x - rr, c.y - rr * f.k * 1.4f), Size(rr * 2, rr * 2 * f.k * 1.4f), alpha = if (m < 180f || true) .85f else 0f)
        for (q in 0 until 4) { val ang = scatter(s.seed, q) * 6.283f; val d = rr * (1.1f + .5f * scatter(s.seed, q + 9)); drawCircle(look.splat, rr * .22f, c + Offset(cos(ang) * d, sin(ang) * d * f.k * 1.4f), alpha = .85f) } }
}

private fun DrawScope.drawHelixShard(s: HelixShard, f: HelixFrame, look: HelixLook) {
    val a0 = s.a0; val a1 = a0 + HelixRules.ARC; val fade = (1f - s.age / 1.1f).coerceIn(0f, 1f); if (fade <= 0f) return
    val off = Offset(s.dx * f.r, s.dy * f.r); val p = Path()
    for (q in 0..4) { val pt = f.at(a0 + (a1 - a0) * q / 4, f.r, s.ring.toFloat()) + off; if (q == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
    for (q in 4 downTo 0) { val pt = f.at(a0 + (a1 - a0) * q / 4, f.pole * 1.6f, s.ring.toFloat()) + off; p.lineTo(pt.x, pt.y) }; p.close()
    val c = f.at((a0 + a1) / 2, (f.r + f.pole) / 2, s.ring.toFloat()) + off
    rotate(s.turn, c) { drawPath(p, if (s.red) HelixRed else look.plate, alpha = fade); drawPath(p, Color.White, style = Stroke(2f), alpha = fade * .4f) }
}

/** Level number to next, with the bar filling as rings go by; in Endless, the ring count. */
private fun DrawScope.drawHelixProgress(r: HelixRun, v: HelixView, f: HelixFrame, look: HelixLook, ink: TextMeasurer, endless: Boolean, level: Int) {
    val u = min(size.width, size.height * .5f) / 10f; val y = u * .75f; val w = min(size.width * .56f, u * 6f); val x0 = size.width / 2 - w / 2
    val dot = u * .38f; val col = lerp(look.plate, Color.Black, .1f)
    if (endless) { boardWords(ink, "${r.state.passed}", Offset(size.width / 2, y), (u / density) * .6f, Color.White, shadow = true); return }
    drawRoundRect(Color.Black.copy(alpha = .16f), Offset(x0, y - u * .14f), Size(w, u * .28f), CornerRadius(u * .14f))
    val k = (v.shown / HelixRules.rings(level)).coerceIn(0f, 1f)
    if (k > 0f) drawRoundRect(Color.White, Offset(x0, y - u * .14f), Size(w * k, u * .28f), CornerRadius(u * .14f))
    for ((cx, n, on) in listOf(Triple(x0, level, true), Triple(x0 + w, level + 1, r.done))) {
        drawCircle(Color.Black.copy(alpha = .15f), dot * 1.1f, Offset(cx, y + u * .05f)); drawCircle(if (on) col else Color.White, dot, Offset(cx, y))
        boardWords(ink, "$n", Offset(cx, y), (u / density) * .36f, if (on) Color.White else col)
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawHelixDemo(t: Float, turn: Float, rings: List<HelixRing>, ballY: Float, look: HelixLook, cam: Float = 0f, fire: Boolean = false) {
    drawHelixSky(look, Look.dark, cam, t)
    val r = min(size.width * .36f, size.height * .2f); val f = HelixFrame(size.width / 2, size.height * .3f, r, r * .2f, .34f, r * .13f, r * 1.1f, cam); val v = HelixView()
    for ((i, ring) in rings.withIndex().reversed()) drawHelixRing(ring, i, f, turn, look, v, back = true)
    drawRect(Brush.horizontalGradient(listOf(lerp(look.pole, Color.Black, .18f), look.pole, lerp(look.pole, Color.Black, .3f)), f.cx - f.pole, f.cx + f.pole), Offset(f.cx - f.pole, 0f), Size(f.pole * 2, size.height))
    for ((i, ring) in rings.withIndex().reversed()) drawHelixRing(ring, i, f, turn, look, v, back = false)
    val br = f.sp * HelixRules.BALL * 1.05f; val c = Offset(f.cx, f.y(ballY) + (f.r + f.pole) / 2 * f.k); val col = if (fire) Color(0xFFFF6A2A) else look.ball
    if (fire) for (q in 1..5) drawCircle(listOf(Color(0xFFFFE27A), Color(0xFFFF9A2E), Color(0xFFFF4A1E))[q % 3], br * (1f - q * .14f), c - Offset(0f, q * br * .7f), alpha = .7f - q * .1f)
    drawCircle(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .65f), col, lerp(col, Color.Black, .35f)), c - Offset(br * .35f, br * .4f), br * 1.5f), br, c)
}

private fun helixDemoRing(vararg s: Int) = HelixRing(s, 0f)
private val HelixDemoRings = listOf(helixDemoRing(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0), helixDemoRing(0, 0, 2, 0, 0, 0, 1, 1, 0, 0, 0, 0), helixDemoRing(0, 1, 1, 0, 0, 2, 2, 0, 0, 0, 0, 0), helixDemoRing(0, 0, 0, 0, 1, 1, 0, 0, 0, 2, 0, 0))

internal val HelixDropCover: DrawScope.(TextMeasurer) -> Unit = { _ -> drawHelixDemo(0f, 20f, HelixDemoRings, .55f, HelixLooks[0]) }

internal val HelixDropGuide = arcadeGuide(
    GuidePage("Drag to turn", "The ball bounces by itself. Drag sideways to turn the tower under it.", 3f) { t, _ ->
        val k = (sin(t * 2.1f) + 1f) / 2f; drawHelixDemo(t, -10f + k * 60f, HelixDemoRings, .8f - .5f * kotlin.math.abs(sin(t * 3.2f)) - .13f, HelixLooks[1])
        drawFinger(Offset(size.width * (.3f + .4f * k), size.height * .78f), size.width * .16f, 1f, true)
    },
    GuidePage("Drop through gaps", "Line a gap up with the ball and it falls to the ring below.", 3f) { t, _ ->
        val fall = (t % 3f) / 3f; drawHelixDemo(t, 270f + 90f - 315f + 30f, HelixDemoRings, -.15f + fall * 1.2f, HelixLooks[2], cam = fall * .8f)
    },
    GuidePage("Never on red", "Red slices burst the ball. In a level you simply try that ring again.", 3f) { t, _ ->
        val f = (t % 3f); drawHelixDemo(t, 15f, HelixDemoRings.drop(1), if (f < 1f) -.6f + f * .47f else -.13f, HelixLooks[3])
        if (f > 1f) { val c = Offset(size.width / 2, size.height * .3f + min(size.width * .36f, size.height * .2f) * .2f); drawCircle(HelixRed, size.width * .05f * (f - .6f) * 2f, c, style = Stroke(size.width * .015f), alpha = (3f - f) / 2f) }
    },
    GuidePage("Fall far, catch fire", "Drop through three rings without a bounce and the ball smashes whatever it lands on.", 3f) { t, _ ->
        val f = (t % 3f) / 3f; drawHelixDemo(t, 270f + 90f - 315f + 30f, HelixDemoRings, -.15f + f * 3.4f, HelixLooks[4], cam = f * 2.6f, fire = f > .6f)
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun helixWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
