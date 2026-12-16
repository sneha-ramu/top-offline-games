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
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class TowerView {
    val dust = Motes(200); val path = Path(); var time = 0f; var cam = -1f; var glow = 0f; var glowStreak = 0; var squash = 0f; var shake = 0f
    fun step(dt: Float, r: TowerRun) { time += dt; glow = max(0f, glow - dt * 1.6f); squash = max(0f, squash - dt * 5f); shake = max(0f, shake - dt * 3f); dust.step(dt); val want = r.top; cam = if (cam < 0f) want else cam + (want - cam) * min(1f, dt * 3.5f) }
}

@Composable
internal fun SkyTowerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SkyTowerBoard(game, state, store, endless) }
}

@Composable
private fun SkyTowerBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<TowerState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && Tower.built(it) < Tower.goal(level)) }
    var run by remember(session) { mutableStateOf(TowerRun(saved ?: Tower.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { TowerView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var built by remember(session) { mutableIntStateOf(run.built) }; var perfects by remember(session) { mutableIntStateOf(run.perfects) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { built; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(900); if (cheer == s) cheer = null } }
    fun load(s: TowerState) { run = TowerRun(s); built = run.built; perfects = s.perfects; finished = false; view.cam = -1f; view.dust.clear(); clock.pause() }
    fun sparkle(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) = repeat(n) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; val v = power * (.4f + r.nextFloat()); view.dust.add(x, y, cos(a) * v, sin(a) * v + 1.5f, .05f + .08f * r.nextFloat(), .5f + .4f * r.nextFloat(), colors[r.nextInt(colors.size)], -6f, -.04f, kind = 1, spin = 300f) }

    fun react() {
        for (e in run.events) when (e.event) {
            TowerEvent.DROP -> store.playClip("arcade_hop.wav", -4, .3f)
            TowerEvent.LAND -> { built = run.built; view.squash = 1f; store.playClip("tower_thud.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); for (s in listOf(-1f, 1f)) repeat(4) { view.dust.add(e.x + s * e.w / 2, e.y, s * (1f + view.dust.rng.nextFloat() * 1.5f), .6f, .1f, .5f, Color.White.copy(alpha = .8f), -1f, .2f) }
                if (endless && run.built % 10 == 0) shout("${run.built} floors!") }
            TowerEvent.PERFECT -> { perfects = run.perfects; view.glow = 1f; view.glowStreak = e.count; store.playClip("marimba_win_note.wav", listOf(0, 2, 4, 7, 9, 12, 14, 16)[min(7, e.count - 1)], .7f); sparkle(e.x, e.y + Tower.FLOOR, 10, listOf(Color.White, Color(0xFFFFE58A)), 3f); shout(if (e.count > 1) "Perfect × ${e.count}" else "Perfect!") }
            TowerEvent.GROW -> { store.playClip("arcade_gem.wav", 0, .6f); sparkle(e.x - e.w / 2, e.y + Tower.FLOOR * .5f, 8, listOf(Color(0xFF8CF5FF), Color.White), 3f); sparkle(e.x + e.w / 2, e.y + Tower.FLOOR * .5f, 8, listOf(Color(0xFF8CF5FF), Color.White), 3f) }
            TowerEvent.CUT -> store.playClip("tower_cut.wav", 0, .55f)
            TowerEvent.MISS -> { view.shake = .7f; store.playClip("arcade_poof.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (!endless) shout("Missed, here is another") }
            TowerEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Topped out!"); repeat(3) { sparkle(e.x + (it - 1) * 1.5f, e.y + 1f, 16, listOf(Color(0xFFFFD84A), Color(0xFFFF8AD8), Color(0xFF8CF5FF), Color.White), 6f) }
                val s = run.toState(); scope.launch { delay(1200); store.recordVaultWin(game, s.points, "${run.built} floors high!", Tower.stars(s.misses)) } }
            TowerEvent.OVER -> { finished = true; val n = run.built; store.updateVaultBestScore(game, n); scope.launch { delay(1200); store.recordVaultLoss(game, if (n > best && best > 0) "A new best tower!" else "What a tower!", "$n " + (if (n == 1) "floor" else "floors") + " high, ${run.perfects} perfect." + if (best > n) " Your best is $best." else "") } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt, run) }) { run.step(1f / Tower.HZ) }

    fun drop() { if (finished) return; if (clock.waiting) { clock.go(); return }; run.drop(); react() }
    val goal = Tower.goal(level)
    ArcadeTable(wide = .6f..0.9f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Floors" else "Floors  ·  Best ${max(best, built)}", "$built", if (best > 0) built / best.toFloat() else null, "$perfects", "perfect")
            else GoalCard(m, if (wide) "Level $level  ·  floors" else "Level $level", if (wide) "$built of $goal" else "Floor $built of $goal", built / goal.toFloat(), "$perfects", "perfect") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) Tower.new(1, true, Random.nextInt(1, 1_000_000)) else Tower.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in DownKeys) { if (d) drop(); true } else false }
            .semantics { contentDescription = "A tower of $built floors. A new floor swings above it; tap to drop it straight onto the top" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); drop() } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawTowerScene(run, view, clock, dark) }
            StartCard(clock, "Tap to start", "Then tap to drop each floor", show = !finished, at = BiasAlignment(0f, .94f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun towerFace(hue: Float, dark: Boolean) = Color.hsl(hue, .55f, if (dark) .52f else .64f)

private fun DrawScope.drawTowerScene(r: TowerRun, v: TowerView, clock: GameClock, dark: Boolean) {
    val u = size.width / Tower.W; val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val view = size.height / u; val cam = if (v.cam < 0f) r.top else v.cam
    // The tower top sits a little below the middle; at the start the ground stays in sight.
    val bottom = max(-1.2f, cam - view * .42f)
    fun sy(y: Float) = size.height - (y - bottom) * u
    val sh = if (v.shake > 0f) sin(t * 50f) * v.shake * u * .1f else 0f
    drawTowerSky(dark, bottom, view, u, t, ::sy)
    towerShift(sh, 0f) {
        drawTowerGround(dark, u, t, sy(0f))
        // Floors, from the ground up, each with a lit front, a top and a shaded side.
        val first = max(0, ((bottom - 1f) / Tower.FLOOR).toInt()); val n = r.floors.size / 2
        for (i in first until n) { val y = i * Tower.FLOOR; if (sy(y + Tower.FLOOR) > size.height + u) continue
            val sq = if (i == n - 1) v.squash * .08f else 0f
            drawTowerFloor(r.left(i) * u, r.right(i) * u, sy(y + Tower.FLOOR * (1f - sq)), sy(y), if (i == 0) -1f else r.hue(i), dark, u, i, i == n - 1, t) }
        if (v.glow > 0f) { val i = n - 1; val l = r.left(i) * u; val rr = r.right(i) * u; val top = sy((i + 1) * Tower.FLOOR); val a = v.glow; drawRoundRect(Color.White, Offset(l - u * .15f * (1 - a), top - u * .15f * (1 - a)), Size(rr - l + u * .3f * (1 - a), Tower.FLOOR * u + u * .3f * (1 - a)), CornerRadius(u * .15f), style = Stroke(u * .12f * a), alpha = a)
            drawRect(Color(0xFFFFF4B0), Offset(l, top), Size(rr - l, Tower.FLOOR * u), alpha = .35f * a) }
        for (c in r.chips) { val cx = (c.px + (c.x - c.px) * k) * u; val cy = sy(c.py + (c.y - c.py) * k); rotate(c.pa + (c.angle - c.pa) * k, Offset(cx, cy)) { drawTowerFloor(cx - c.w * u / 2, cx + c.w * u / 2, cy - Tower.FLOOR * u / 2, cy + Tower.FLOOR * u / 2, c.hue, dark, u, 99, false, t, alpha = (1f - (c.age - 2.5f).coerceAtLeast(0f))) } }
        // The swinging floor on its crane rope.
        if (!r.done && !r.over) {
            val x = (r.px + (r.x - r.px) * k) * u; val fall = r.pfall + (r.fall - r.pfall) * k; val yb = sy(r.top + Tower.HANG - fall); val yt = yb - Tower.FLOOR * u; val hook = Offset(x, yt - u * .35f)
            val anchor = Offset(size.width / 2, -u * 2f)
            if (!r.falling) { drawLine(Color(0xFF4A3A5A), anchor, hook, u * .07f); drawLine(Color.White, anchor + Offset(u * .03f, 0f), hook + Offset(u * .03f, 0f), u * .02f, alpha = .35f)
                drawArc(Color(0xFF6A6A7A), 0f, 180f, false, hook - Offset(u * .22f, 0f), Size(u * .44f, u * .4f), style = Stroke(u * .08f)); drawLine(Color(0xFF6A6A7A), hook + Offset(-u * .2f, u * .2f), Offset(x - r.width * u * .35f, yt), u * .04f); drawLine(Color(0xFF6A6A7A), hook + Offset(u * .2f, u * .2f), Offset(x + r.width * u * .35f, yt), u * .04f) }
            // Where it will land.
            if (!r.falling) { val a = r.floors[r.floors.size - 2] * u; val b = r.floors[r.floors.size - 1] * u; val l = max(a, x - r.width * u / 2); val rr = min(b, x + r.width * u / 2); if (rr > l) drawRect(Color.White, Offset(l, sy(r.top) - u * .06f), Size(rr - l, u * .06f), alpha = .5f) }
            drawTowerFloor(x - r.width * u / 2, x + r.width * u / 2, yt, yb, r.hue(r.built + 1), dark, u, r.built + 1, true, t)
        }
        v.dust.each { m -> val c = Offset(m.x * u, sy(m.y)); if (m.kind == 1) rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u), Size(m.r * 2 * u, m.r * 2 * u), alpha = 1f - m.k) } else drawCircle(m.color, m.r * u, c, alpha = (1f - m.k) * .8f) }
    }
}

private fun DrawScope.towerShift(x: Float, y: Float, block: DrawScope.() -> Unit) { drawContext.transform.translate(x, y); block(); drawContext.transform.translate(-x, -y) }

/** One floor: a front with windows, a top and a side for depth. The ground plate (hue < 0) is stone. */
private fun DrawScope.drawTowerFloor(l: Float, r: Float, top: Float, bottom: Float, hue: Float, dark: Boolean, u: Float, seed: Int, lit: Boolean, t: Float, alpha: Float = 1f) {
    val a = alpha.coerceIn(0f, 1f); if (a <= 0f || r - l < 1f) return
    val face = if (hue < 0f) (if (dark) Color(0xFF6E6A86) else Color(0xFFB9B2C8)) else towerFace(hue, dark)
    val d = u * .32f; val h = bottom - top
    // Side and top for depth, lit from the upper left.
    val side = Path().apply { moveTo(r, top); lineTo(r + d, top - d * .7f); lineTo(r + d, bottom - d * .7f); lineTo(r, bottom); close() }
    drawPath(side, lerp(face, Color.Black, .32f), alpha = a)
    val lid = Path().apply { moveTo(l, top); lineTo(l + d, top - d * .7f); lineTo(r + d, top - d * .7f); lineTo(r, top); close() }
    drawPath(lid, lerp(face, Color.White, .35f), alpha = a)
    drawRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .12f), face, lerp(face, Color.Black, .12f)), top, bottom), Offset(l, top), Size(r - l, h), alpha = a)
    drawLine(lerp(face, Color.Black, .35f), Offset(l, bottom), Offset(r, bottom), u * .05f, alpha = a)
    drawLine(Color.White, Offset(l, top + u * .03f), Offset(r, top + u * .03f), u * .03f, alpha = .5f * a)
    if (hue < 0f) { for (x in generateSequence(l + u * .5f) { it + u * 1.0f }.takeWhile { it < r - u * .3f }) drawLine(lerp(face, Color.Black, .2f), Offset(x, top + u * .1f), Offset(x, bottom - u * .1f), u * .04f, alpha = a); return }
    // Windows on a grid that belongs to the whole tower, so a cut floor shows cut windows.
    val gap = u * .62f; var x = (kotlin.math.ceil((l + u * .12f) / gap) * gap)
    while (x + u * .36f < r - u * .1f) { val on = dark && scatter(seed * 31 + (x / gap).toInt(), 7) > .3f
        val wc = if (on) Color(0xFFFFE08A) else if (dark) lerp(face, Color(0xFF1A1840), .6f) else lerp(Color(0xFFBFE6FF), face, .25f)
        drawRoundRect(wc, Offset(x, top + h * .24f), Size(u * .36f, h * .48f), CornerRadius(u * .07f), alpha = a)
        if (!on) drawLine(Color.White, Offset(x + u * .08f, top + h * .3f), Offset(x + u * .2f, top + h * .3f), u * .04f, alpha = .6f * a) else drawRoundRect(Color(0xFFFFF4C8), Offset(x, top + h * .24f), Size(u * .36f, h * .48f), CornerRadius(u * .07f), style = Stroke(u * .03f), alpha = .6f * a)
        x += gap }
}

/** The sky darkens as the tower climbs: city air, clouds and birds, then high blue, then stars. */
private fun DrawScope.drawTowerSky(dark: Boolean, bottom: Float, view: Float, u: Float, t: Float, sy: (Float) -> Float) {
    val mid = bottom + view / 2; val k = (mid / 55f).coerceIn(0f, 1f)
    val top = if (dark) lerp(Color(0xFF1A1F4E), Color(0xFF05061A), k) else lerp(Color(0xFF6CC2F2), Color(0xFF1C1A5A), k * k)
    val low = if (dark) lerp(Color(0xFF4A3F7E), Color(0xFF15123A), k) else lerp(Color(0xFFDDF2FB), Color(0xFF5A4AA8), k * k)
    drawRect(Brush.verticalGradient(listOf(top, low)))
    val stars = if (dark) .9f else ((mid - 30f) / 20f).coerceIn(0f, 1f)
    if (stars > 0f) for (i in 0 until 50) { val x = scatter(i, 3) * size.width; val y = (scatter(i, 4) * size.height * 1.3f + mid * u * .15f) % size.height; drawCircle(Color.White, u * (.03f + .05f * scatter(i, 5)), Offset(x, y), alpha = stars * (.4f + .5f * (.5f + .5f * sin(t * 2f + i)))) }
    // Clouds, birds, a balloon and a far planet, each at its own height.
    for (i in 0 until 14) { val y = 6f + i * 3.6f + scatter(i, 11) * 2f; val s = sy(y); if (s < -u * 3 || s > size.height + u * 3) continue; val x = ((scatter(i, 12) * 14f + t * (.25f + .2f * scatter(i, 13))) % 16f - 3f) * u; drawPuffCloud(Offset(x, s), u * (.9f + .6f * scatter(i, 14)), if (dark) Color(0xFF7270B0).copy(alpha = .55f) else Color.White.copy(alpha = .9f)) }
    for (f in 0 until 4) { val y = 14f + f * 7f; val s = sy(y); if (s < -u * 2 || s > size.height + u * 2) continue; val x0 = ((t * 1.2f + f * 5f) % 18f - 4f) * u
        for (b in 0 until 5) { val bx = x0 - (b / 2) * u * .7f * (if (b % 2 == 0) 1 else 1); val by = s + (b + 1) / 2 * u * .35f * (if (b % 2 == 0) 1 else -1) * .8f; val fl = sin(t * 9f + b) * u * .12f; val p = Path(); p.moveTo(bx - u * .28f, by - fl); p.quadraticTo(bx - u * .12f, by - u * .08f, bx, by); p.quadraticTo(bx + u * .12f, by - u * .08f, bx + u * .28f, by - fl); drawPath(p, if (dark) Color(0xFFCFC8F0) else Color(0xFF3A3050), style = Stroke(u * .06f, cap = StrokeCap.Round)) } }
    run { val s = sy(38f); if (s > -u * 3 && s < size.height + u * 3) { val c = Offset(size.width * .78f + sin(t * .3f) * u * .5f, s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF9AB0), Color(0xFFE5486A)), c - Offset(u * .3f, u * .3f), u * 1.2f), u * .85f, c); for (j in -1..1) drawLine(Color(0xFFFFE0E8), c + Offset(j * u * .3f, -u * .8f), c + Offset(j * u * .45f, u * .75f), u * .05f, alpha = .6f); drawLine(Color(0xFF6A4A3A), c + Offset(-u * .3f, u * .75f), c + Offset(-u * .2f, u * 1.3f), u * .03f); drawLine(Color(0xFF6A4A3A), c + Offset(u * .3f, u * .75f), c + Offset(u * .2f, u * 1.3f), u * .03f); drawRoundRect(Color(0xFF9A6A3A), c + Offset(-u * .25f, u * 1.3f), Size(u * .5f, u * .35f), CornerRadius(u * .06f)) } }
    run { val s = sy(62f); if (s > -u * 4 && s < size.height + u * 4) { val c = Offset(size.width * .25f, s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB8E0FF), Color(0xFF4A78D8), Color(0xFF1A2A6A)), c - Offset(u * .6f, u * .6f), u * 2.4f), u * 1.6f, c); rotate(-15f, c) { drawOval(Color(0xFFDDE8FF), c - Offset(u * 2.4f, u * .45f), Size(u * 4.8f, u * .9f), style = Stroke(u * .1f), alpha = .7f) } } }
}

private fun DrawScope.drawTowerGround(dark: Boolean, u: Float, t: Float, g: Float) {
    if (g > size.height + u * 4) return
    val w = size.width
    // A far city, then a park and a street.
    for (i in 0 until 12) { val bw = u * (.9f + .8f * scatter(i, 41)); val bh = u * (1.5f + 3.5f * scatter(i, 42)); val x = i * w / 11f - bw / 2; drawRect(if (dark) Color(0xFF2C2A5A) else Color(0xFFB9C9E6), Offset(x, g - bh), Size(bw, bh))
        for (j in 0 until (bh / (u * .6f)).toInt()) for (q in 0..1) if (scatter(i * 13 + j * 2 + q, 43) > .5f) drawRect(if (dark) Color(0xFFFFD98A).copy(alpha = .8f) else Color.White.copy(alpha = .5f), Offset(x + bw * (.2f + .4f * q), g - bh + u * .3f + j * u * .6f), Size(bw * .2f, u * .22f)) }
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E5A3A), Color(0xFF1A3A26)) else listOf(Color(0xFF8FD47A), Color(0xFF5DAE5A)), g, size.height), Offset(0f, g), Size(w, size.height - g))
    drawRect(if (dark) Color(0xFF3A3A4A) else Color(0xFF8A8A9A), Offset(0f, g + u * .6f), Size(w, u * .7f)); for (i in 0 until 12) drawRect(Color.White.copy(alpha = .7f), Offset(i * w / 11f, g + u * .92f), Size(u * .5f, u * .07f))
    for (i in 0 until 6) { val x = w * (.08f + .17f * i); if (abs(x - w / 2) < u * 2.3f) continue; drawRect(Color(0xFF7A5A3A), Offset(x - u * .06f, g - u * .7f), Size(u * .12f, u * .7f)); drawCircle(if (dark) Color(0xFF2E6A42) else Color(0xFF4CAF50), u * .45f, Offset(x, g - u * .9f)); drawCircle(Color.White, u * .14f, Offset(x - u * .14f, g - u * 1.05f), alpha = .25f) }
}

// ==================== COVER AND GUIDE ====================

internal val SkyTowerCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f, h * .86f) / 6f; val cx = w / 2; val base = h * .9f
    drawPuffCloud(Offset(cx - u * 2.2f, h * .35f), u * .7f, Color.White.copy(alpha = .9f))
    val widths = listOf(3.6f, 3.6f, 3.3f, 3.3f, 3.0f); var l = cx - u * 1.8f
    for ((i, fw) in widths.withIndex()) { val off = listOf(0f, 0f, .15f, .15f, .3f)[i] * u; drawTowerFloor(l + off, l + off + fw * u, base - (i + 1) * u * .8f, base - i * u * .8f, 200f + i * 22f, false, u, i, true, 0f) }
    val top = base - widths.size * u * .8f; drawTowerFloor(cx - u * .9f, cx + u * 2.1f, top - u * 1.9f, top - u * 1.1f, 310f, false, u, 9, true, 0f)
    drawLine(Color(0xFF4A3A5A), Offset(cx + u * .6f, top - u * 3.6f), Offset(cx + u * .6f, top - u * 2.25f), u * .08f)
    rotate(25f, Offset(cx + u * 2.4f, top + u * .2f)) { drawTowerFloor(cx + u * 2.1f, cx + u * 2.6f, top - u * .2f, top + u * .6f, 200f + 88f, false, u, 5, true, 0f) }
}

private fun DrawScope.towerDemo(t: Float, floors: Int): Float { val u = size.width / Tower.W; val view = size.height / u; drawTowerSky(Look.dark, -1f, view, u, t) { y -> size.height - (y + 1f) * u }; drawTowerGround(Look.dark, u, t, size.height - u); return u }

internal val SkyTowerGuide = arcadeGuide(
    GuidePage("Tap to drop", "A floor swings from the crane. Tap and it drops straight down onto the tower.", 3f) { t, _ ->
        val u = towerDemo(t, 3); val g = size.height - u; for (i in 0..2) drawTowerFloor(3f * u, 7f * u, g - (i + 1) * u * .9f, g - i * u * .9f, 200f + i * 20f, Look.dark, u, i, true, t)
        val x = if (t < 1.4f) 5f + 3f * sin(t * 2.2f) else 5f + 3f * sin(1.4f * 2.2f); val fall = if (t < 1.4f) 0f else min(2.6f, (t - 1.4f) * (t - 1.4f) * 18f); val top = g - 3 * u * .9f - (2.6f - fall) * u
        if (t < 1.4f) drawLine(Color(0xFF4A3A5A), Offset(size.width / 2, 0f), Offset(x * u, top - u * .9f), u * .07f); drawTowerFloor((x - 2f) * u, (x + 2f) * u, top - u * .9f, top, 260f, Look.dark, u, 4, true, t)
        drawFinger(Offset(size.width * .8f, size.height * .45f), size.width * .16f, 1f, t in 1.3f..1.6f)
    },
    GuidePage("The edge is cut off", "Whatever hangs over the edge falls away, so the next floor is a little narrower.", 3f) { t, _ ->
        val u = towerDemo(t, 3); val g = size.height - u; for (i in 0..2) drawTowerFloor(3f * u, 7f * u, g - (i + 1) * u * .9f, g - i * u * .9f, 200f + i * 20f, Look.dark, u, i, true, t)
        val top = g - 3 * u * .9f; drawTowerFloor(4.2f * u, 7f * u, top - u * .9f, top, 260f, Look.dark, u, 4, true, t); val q = (t - .3f).coerceAtLeast(0f); rotate(q * 90f, Offset(7.6f * u, top - u * .45f + q * q * u * 4f)) { drawTowerFloor(7f * u, 8.2f * u, top - u * .9f + q * q * u * 4f, top + q * q * u * 4f, 260f, Look.dark, u, 4, true, t) }
    },
    GuidePage("Perfect drops grow back", "Land right on top for a perfect glow. Three in a row and the floor grows wider again.", 3f) { t, _ ->
        val u = towerDemo(t, 3); val g = size.height - u; for (i in 0..3) { val w = if (i == 3 && t > 1.5f) 3.6f else 3f; drawTowerFloor((5f - w / 2) * u, (5f + w / 2) * u, g - (i + 1) * u * .9f, g - i * u * .9f, 200f + i * 20f, Look.dark, u, i, true, t) }
        val a = (1f - abs(t - 1.5f)).coerceIn(0f, 1f); drawRoundRect(Color.White, Offset(3.3f * u, g - 4 * u * .9f), Size(3.4f * u, u * .9f), CornerRadius(u * .15f), style = Stroke(u * .12f * a), alpha = a)
    },
    GuidePage("Up past the clouds", "Each level is a height to reach. In Endless, build until a floor misses.", 3f) { t, _ ->
        val u = size.width / Tower.W; val view = size.height / u; val b = 10f + t * 6f; drawTowerSky(Look.dark, b, view, u, t) { y -> size.height - (y - b) * u }
        for (i in 0..14) { val y = size.height - ((i * Tower.FLOOR) - b + 12f) * u; drawTowerFloor(3.2f * u, 6.8f * u, y - Tower.FLOOR * u, y, 200f + i * 9f, Look.dark, u, i, true, t) }
    }
)
