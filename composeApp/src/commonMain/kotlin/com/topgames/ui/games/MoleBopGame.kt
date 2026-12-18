package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Where a hole lies on the board, in pixels, and how big it looks there. */
private class MoleSpot(val c: Offset, val rx: Float)

/** A mallet swing at a place, a hat in flight, a ring on the grass. */
private class MoleMallet(val at: Offset, val size: Float, var age: Float = 0f, val hit: Boolean)
private class MoleHat(var x: Float, var y: Float, var vx: Float, var vy: Float, var turn: Float, val size: Float, var age: Float = 0f)

private class MoleView {
    val motes = Motes(220); var time = 0f; var shake = 0f
    val mallets = ArrayList<MoleMallet>(); val hats = ArrayList<MoleHat>()
    /** When each hole was last bopped, for the squash, by hole id. */
    val squash = HashMap<Int, Float>()
    /** Carrots pulled from the bed, with when, so they can fly off. */
    val pulled = ArrayList<Pair<Int, Float>>()
    fun step(dt: Float) {
        time += dt; motes.step(dt); shake = max(0f, shake - dt * 4f)
        mallets.forEach { it.age += dt }; mallets.removeAll { it.age > .42f }
        hats.forEach { it.age += dt; it.vy += 2400f * dt * (it.size / 60f); it.x += it.vx * dt; it.y += it.vy * dt; it.turn += 540f * dt }; hats.removeAll { it.age > 1.2f }
    }
    val busy get() = mallets.isNotEmpty() || hats.isNotEmpty() || motes.busy
}

@Composable
internal fun MoleBopGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MoleBopBoard(game, state, store, endless) }
}

@Composable
private fun MoleBopBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<MoleState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(MoleRun(saved ?: MoleRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { MoleView() }; val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var shown by remember(session) { mutableStateOf(run.state) }; var round by remember(session) { mutableIntStateOf(0) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { shown.bopped; shown.carrots; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; moleWait(ms); if (cheer == s) cheer = null } }
    val goal = MoleRules.goal(level)

    fun spots() = moleSpots(run.state.holes.size, boardSize.width, boardSize.height)
    fun react() {
        val sp = spots()
        for (e in run.events) {
            val spot = sp.getOrNull(e.hole); val hole = run.state.holes.getOrNull(e.hole)
            when (e.event) {
                MoleEvent.UP -> store.playClip("mole_up.wav", if (e.count == MoleRules.BUNNY) 3 else Random.nextInt(-1, 2), .32f)
                MoleEvent.BOP, MoleEvent.GOLD -> {
                    store.playClip("mole_bop.wav", min(7, e.count / 3), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (e.event == MoleEvent.GOLD) store.playClip("mole_gold.wav", 0, .45f)
                    if (spot != null) { hole?.let { view.squash[it.id] = view.time }
                        val head = spot.c - Offset(0f, spot.rx * 1.05f)
                        sparks.burst(head, if (e.event == MoleEvent.GOLD) Color(0xFFFFD54A) else Color(0xFFFFF1B8), spot.rx * .5f, if (e.event == MoleEvent.GOLD) 14 else 8)
                        sparks.say("+${e.points}", head - Offset(0f, spot.rx * .5f), if (e.event == MoleEvent.GOLD) Color(0xFFFFE27A) else Color.White, e.points >= 40)
                        val rng = view.motes.rng; repeat(6) { val a = PI.toFloat() + rng.nextFloat() * PI.toFloat(); view.motes.add(spot.c.x, spot.c.y, cos(a) * spot.rx * 3f, sin(a) * spot.rx * 3.5f, spot.rx * (.05f + rng.nextFloat() * .05f), .45f, Color(0xFF8A5A32), spot.rx * 14f, kind = 1) } }
                }
                MoleEvent.HAT_OFF -> { store.playClip("mole_clonk.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (spot != null) { hole?.let { view.squash[it.id] = view.time }; view.hats += MoleHat(spot.c.x, spot.c.y - spot.rx * 1.45f, (if (Random.nextBoolean()) 1f else -1f) * spot.rx * 3.2f, -spot.rx * 7f, 0f, spot.rx)
                        sparks.burst(spot.c - Offset(0f, spot.rx * 1.4f), Color(0xFFFFE27A), spot.rx * .4f, 6) } }
                MoleEvent.BUNNY -> { store.playClip("mole_bunny.wav", 0, .55f); view.shake = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (spot != null) sparks.say(if (endless) "Not the bunny! −1 carrot" else "Not the bunny!", spot.c - Offset(0f, spot.rx * 2.2f), Color(0xFFFFB8C8)) }
                MoleEvent.WHIFF -> store.playClip("mole_whiff.wav", 0, .4f)
                MoleEvent.AWAY -> store.playClip("mole_away.wav", 0, .3f)
                MoleEvent.COMBO -> { shout("Combo ${e.count}!  ×${MoleRules.multiplier(e.count)}", 1100); store.playEffect(FoleyEffect.CANDY_CHIME, min(8, e.count / 5)) }
                MoleEvent.CARROT -> { view.pulled += (MoleRules.CARROTS - 1 - e.count).coerceAtLeast(0) to view.time }
                MoleEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal moles bopped!", 1500)
                    val s = run.toState(); scope.launch { moleWait(1300); store.recordVaultWin(game, s.score, "Level $level done!", MoleRules.stars(s)) } }
                MoleEvent.OVER -> { finished = true; val s = run.toState(); store.updateVaultBestScore(game, s.score); shout("Out of carrots!", 1400)
                    scope.launch { moleWait(1400); store.recordVaultLoss(game, if (s.score > best && best > 0) "A new best!" else "Out of carrots", "You bopped ${s.bopped} moles for ${s.score} points. Best combo ${s.bestCombo}.") } }
            }
        }
        run.events.clear(); shown = run.state
    }

    fun tapAt(p: Offset) {
        if (finished) return
        if (clock.waiting) { clock.go(); return }
        val sp = spots(); val holes = run.state.holes
        var pick = -1; var near = Float.MAX_VALUE
        for (i in sp.indices) { val h = holes[i]; if (!MoleRules.bopable(h)) continue; val s = sp[i]; val up = MoleRules.up(h)
            val head = s.c - Offset(0f, s.rx * .8f * up); val d = min((p - head).getDistance(), (p - s.c).getDistance() * 1.1f)
            if (d < s.rx * 1.2f && d < near) { near = d; pick = i } }
        if (pick < 0) for (i in sp.indices) { val d = (p - sp[i].c).getDistance(); if (d < sp[i].rx * 1.1f && d < near) { near = d; pick = i } }
        val hit = pick >= 0 && MoleRules.bopable(holes[pick])
        val rx = sp.getOrNull(pick)?.rx ?: sp.firstOrNull()?.rx ?: 40f
        view.mallets += MoleMallet(if (hit) sp[pick].c - Offset(0f, sp[pick].rx * .95f * MoleRules.up(holes[pick])) else p, rx, hit = hit)
        run.bop(pick); react()
    }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt) }) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() }
    // Bits still flying after the end keep moving.
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; while (view.busy) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    val s = shown
    ArcadeTable(tall = .66f..0.9f, wide = 1.2f..1.6f,
        top = { m, _ -> if (endless) GoalCard(m, "Endless  ·  Best ${max(best, s.score)}", "${s.score}", null, "${s.carrots}", "carrots", low = s.carrots <= 1)
            else GoalCard(m, "Level $level  ·  Bop $goal moles", "${s.bopped} / $goal", s.bopped / goal.toFloat(), "×${MoleRules.multiplier(s.combo)}", "combo") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = MoleRun(MoleRules.new(level, endless, Random.nextInt(1, 1_000_000))); shown = run.state; round++; view.motes.clear(); view.pulled.clear(); clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Mole Bop garden. Tap a mole to bop it back into its hole. Leave the bunny be. ${s.bopped} moles bopped, ${s.score} points." }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent()
                for (c in ev.changes) { if (c.pressed && !c.previousPressed) tapAt(c.position); c.consume() } } } }
        ) {
            Canvas(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }) { clock.frame
                drawMoleScene(run.state.holes, view, dark, endless, run.state.carrots, if (clock.waiting && !clock.ran) 0f else 1f) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Tap to start", "Bop the moles, not the bunny", show = !finished, at = BiasAlignment(0f, .25f))
            LevelGoalRibbon(if (endless) "Endless · Keep your carrots safe" else "Level $level · Bop $goal moles, not the bunny", "$level/$endless/$round", gone = !clock.waiting, icon = Icons.Rounded.Grass)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

// ==================== LAYOUT ====================

private fun moleSpots(n: Int, w: Float, h: Float): List<MoleSpot> {
    val wide = w > h * 1.1f
    val (rows, cols) = when (n) { 6 -> if (wide) 2 to 3 else 3 to 2; 9 -> 3 to 3; else -> if (wide) 3 to 4 else 4 to 3 }
    val top = h * (if (wide) .40f else .34f); val bottom = h * (if (wide) .80f else .83f)
    val out = ArrayList<MoleSpot>(n)
    for (r in 0 until rows) {
        val k = if (rows == 1) 1f else r / (rows - 1f); val near = .8f + .2f * k
        val y = top + (bottom - top) * k
        val cell = w / (cols + .35f) * (.86f + .14f * k)
        val rx = min(cell * .34f, (bottom - top) / rows * .5f) * near
        for (c in 0 until cols) out += MoleSpot(Offset(w / 2 + (c - (cols - 1) / 2f) * cell, y), rx)
    }
    return out
}

// ==================== DRAWING ====================

private val MoleSoil = Color(0xFF9A6538); private val MoleSoilDark = Color(0xFF5E3A1E)

/** The whole garden with its holes and whatever is in them. [show] fades the critters in at the start. */
private fun DrawScope.drawMoleScene(holes: List<MoleHole>, v: MoleView, dark: Boolean, endless: Boolean, carrots: Int, show: Float) {
    val sh = if (v.shake > 0f) Offset(sin(v.time * 70f) * v.shake * size.width * .008f, 0f) else Offset.Zero
    translate(sh.x, sh.y) {
        drawMoleGarden(dark, v.time, endless, carrots, v)
        val sp = moleSpots(holes.size, size.width, size.height)
        for (i in sp.indices) drawMoleHole(sp[i], holes[i], v, dark, show)
        v.motes.each { m -> drawCircle(m.color, m.r * (1f - m.k * .4f), Offset(m.x, m.y), alpha = 1f - m.k) }
        for (hat in v.hats) rotate(hat.turn, Offset(hat.x, hat.y)) { drawMoleHardHat(Offset(hat.x, hat.y), hat.size * 1.25f, 1f - (hat.age / 1.2f).coerceIn(0f, 1f) * .6f) }
        for (m in v.mallets) drawMoleMallet(m)
    }
}

/** Sky, hedge, fence and a striped lawn, with a few flowers, and butterflies by day or fireflies by night. */
private fun DrawScope.drawMoleGarden(dark: Boolean, t: Float, endless: Boolean, carrots: Int, v: MoleView?) {
    val w = size.width; val h = size.height; val wide = w > h * 1.1f
    val skyEnd = h * (if (wide) .26f else .2f)
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF141A3E), Color(0xFF2E3570), Color(0xFF52508C)) else listOf(Color(0xFF7CC8F0), Color(0xFFB8E4F7), Color(0xFFE9F7F2)), 0f, skyEnd * 1.2f), size = Size(w, skyEnd * 1.2f))
    if (dark) { for (k in 0 until 26) drawCircle(Color.White, h * .0022f * (1f + scatter(k, 4)), Offset(w * scatter(k, 1), skyEnd * .8f * scatter(k, 2)), alpha = .35f + .5f * abs(sin(t * (.6f + scatter(k, 3)) + k)))
        val mc = Offset(w * .82f, skyEnd * .34f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF4C8), Color.Transparent), mc, h * .09f), h * .09f, mc); drawCircle(Color(0xFFFFF4D6), h * .032f, mc); drawCircle(Color(0xFF2E3570), h * .028f, mc + Offset(h * .014f, -h * .008f)) }
    else { val sc = Offset(w * .84f, skyEnd * .32f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FFF3B0), Color.Transparent), sc, h * .1f), h * .1f, sc); drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFD86A)), sc.y - h * .035f, sc.y + h * .035f), h * .035f, sc) }
    for (k in 0..2) { val cx = ((scatter(k, 9) * w + t * (8f + k * 5f) * w / 400f) % (w * 1.4f)) - w * .2f; drawPuffCloud(Offset(cx, skyEnd * (.25f + .18f * k)), h * (.022f + .006f * k), Color.White.copy(alpha = if (dark) .16f else .9f)) }
    // Far hills.
    val hills = Path()
    drawRidge(0f, skyEnd * 1.02f, skyEnd * .3f, if (dark) Color(0xFF2E4D52) else Color(0xFF9ED29A), if (dark) Color(0xFF223A40) else Color(0xFF7DBE7C), hills, 18) { x -> .5f + .5f * sin(x / w * 7f + 1.3f) * sin(x / w * 3f) }
    // A hedge, then a picket fence along the back of the lawn.
    val hedgeTop = skyEnd * .9f; val lawnTop = skyEnd * 1.18f
    drawRect(if (dark) Color(0xFF1E3B2C) else Color(0xFF3E8F4E), Offset(0f, hedgeTop + h * .02f), Size(w, lawnTop - hedgeTop))
    var bx = 0f; var bi = 0; while (bx < w + h * .05f) { val r = h * (.028f + .012f * scatter(bi, 5)); drawCircle(if (dark) Color(0xFF244634) else Color(0xFF4CA35A), r, Offset(bx, hedgeTop + h * .03f)); drawCircle(if (dark) Color(0xFF2D5640) else Color(0xFF63B86C), r * .55f, Offset(bx - r * .3f, hedgeTop + h * .02f)); bx += r * 1.3f; bi++ }
    val pw = h * .028f; var px = pw * .4f; val fenceTop = hedgeTop + h * .025f
    drawRect(if (dark) Color(0xFF9C98B8) else Color(0xFFF4EFE6), Offset(0f, fenceTop + h * .018f), Size(w, h * .009f)); drawRect(if (dark) Color(0xFF9C98B8) else Color(0xFFF4EFE6), Offset(0f, fenceTop + h * .042f), Size(w, h * .009f))
    while (px < w) { val p = Path().apply { moveTo(px, lawnTop); lineTo(px, fenceTop + pw * .4f); lineTo(px + pw * .35f, fenceTop); lineTo(px + pw * .7f, fenceTop + pw * .4f); lineTo(px + pw * .7f, lawnTop); close() }
        drawPath(p, if (dark) Color(0xFFB6B2D0) else Color.White); drawLine(if (dark) Color(0xFF7C789A) else Color(0xFFD9D0C2), Offset(px + pw * .62f, fenceTop + pw * .45f), Offset(px + pw * .62f, lawnTop), pw * .12f); px += pw * 1.15f }
    // Lawn with mowing stripes and a soft light from the upper left.
    val lawn = if (dark) listOf(Color(0xFF2C5A3A), Color(0xFF1C3D29)) else listOf(Color(0xFF8BD06A), Color(0xFF5DAE4E))
    drawRect(Brush.verticalGradient(lawn, lawnTop, h), Offset(0f, lawnTop), Size(w, h - lawnTop))
    val stripes = 7; for (k in 0 until stripes) if (k % 2 == 0) { val x0 = w * k / stripes; val p = Path().apply { moveTo(x0 + (w / 2 - x0) * .25f, lawnTop); lineTo(x0 + w / stripes + (w / 2 - x0 - w / stripes) * .25f, lawnTop); lineTo(x0 + w / stripes - (w / 2 - x0 - w / stripes) * .15f, h); lineTo(x0 - (w / 2 - x0) * .15f, h); close() }; drawPath(p, Color.White, alpha = if (dark) .03f else .07f) }
    drawRect(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .04f else .16f), Color.Transparent), Offset(w * .15f, lawnTop), w * .9f), Offset(0f, lawnTop), Size(w, h - lawnTop))
    // Flowers and clover scattered on the grass, nodding a little in the breeze.
    for (k in 0 until 26) { val fx = w * scatter(k, 21); val fy = lawnTop + (h - lawnTop) * (.04f + .94f * scatter(k, 22)); val r = h * (.006f + .004f * scatter(k, 23)); val sway = sin(t * 1.6f + k) * r * .4f
        if (k % 3 == 0) { val col = listOf(Color(0xFFFFFFFF), Color(0xFFFFD54A), Color(0xFFFF8FB8), Color(0xFFB79BFF))[k % 4]
            drawLine(if (dark) Color(0xFF1C3D29) else Color(0xFF3E8F3E), Offset(fx, fy + r * 2f), Offset(fx + sway, fy), r * .35f)
            for (p in 0 until 5) { val a = p * 1.2566f + t * .2f; drawCircle(col, r * .62f, Offset(fx + sway + cos(a) * r * .7f, fy + sin(a) * r * .7f), alpha = if (dark) .6f else 1f) }
            drawCircle(Color(0xFFFFB627), r * .45f, Offset(fx + sway, fy)) }
        else drawCircle(if (dark) Color(0xFF3B7048) else Color(0xFF4E9E45), r * .9f, Offset(fx, fy), alpha = .7f) }
    // The bed along the front: carrots to keep in Endless, a row of tulips in the levels.
    val bedTop = h * .9f
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A5A32), Color(0xFF5E3A1E)), bedTop, h), Offset(w * .04f, bedTop), Size(w * .92f, h * .12f), CornerRadius(h * .03f))
    drawRoundRect(Color(0xFFB98352), Offset(w * .04f, bedTop), Size(w * .92f, h * .012f), CornerRadius(h * .006f), alpha = .8f)
    if (endless) for (k in 0 until MoleRules.CARROTS) {
        val cx = w * (.18f + .64f * k / (MoleRules.CARROTS - 1f)); val cy = bedTop + h * .035f; val r = h * .022f
        val gone = k >= carrots
        val pulled = v?.pulled?.lastOrNull { it.first == k }?.let { v.time - it.second }
        if (!gone) drawMoleCarrot(Offset(cx, cy), r, t + k, 0f)
        else if (pulled != null && pulled < .9f) drawMoleCarrot(Offset(cx + pulled * r * 4f, cy - sin(pulled / .9f * PI.toFloat()) * r * 5f - pulled * r * 2f), r, t, (1f - pulled / .9f))
        else { drawOval(Color(0xFF3A2210), Offset(cx - r * .7f, cy - r * .1f), Size(r * 1.4f, r * .5f)); drawCircle(Color(0xFF9A6538), r * .14f, Offset(cx + r * .8f, cy + r * .1f)) }
    } else for (k in 0 until 9) { val cx = w * (.1f + .8f * k / 8f); val cy = bedTop + h * .03f; val r = h * .014f; val sway = sin(t * 1.4f + k * .7f) * r * .3f; val col = listOf(Color(0xFFFF6B8B), Color(0xFFFFC94A), Color(0xFFB98BFF))[k % 3]
        drawLine(Color(0xFF3E8F3E), Offset(cx, cy + r * 2.2f), Offset(cx + sway, cy), r * .3f); drawOval(Color(0xFF4CA35A), Offset(cx - r * 1.1f, cy + r * 1.1f), Size(r * .9f, r * .45f))
        val tulip = Path().apply { moveTo(cx + sway - r * .7f, cy - r * .9f); lineTo(cx + sway - r * .35f, cy - r * .4f); lineTo(cx + sway, cy - r * 1f); lineTo(cx + sway + r * .35f, cy - r * .4f); lineTo(cx + sway + r * .7f, cy - r * .9f); quadraticTo(cx + sway + r * .8f, cy + r * .4f, cx + sway, cy + r * .4f); quadraticTo(cx + sway - r * .8f, cy + r * .4f, cx + sway - r * .7f, cy - r * .9f); close() }
        drawPath(tulip, col, alpha = if (dark) .8f else 1f); drawPath(tulip, Color.White, alpha = .25f, style = Stroke(r * .12f)) }
    // Something alive in the air.
    if (!dark) for (k in 0..1) { val bx2 = w * (.5f + .42f * sin(t * (.23f + k * .1f) + k * 2f)); val by = lawnTop + (h - lawnTop) * (.1f + .05f * sin(t * .7f + k)) - h * .04f; val flap = abs(sin(t * 14f + k)); val r = h * .011f; val col = if (k == 0) Color(0xFFFFB627) else Color(0xFF9BD1FF)
        drawOval(col, Offset(bx2 - r * (1f + .1f), by - r * .8f), Size(r * flap.coerceAtLeast(.25f), r * 1.3f)); drawOval(col, Offset(bx2 + r * .1f, by - r * .8f), Size(r * flap.coerceAtLeast(.25f), r * 1.3f)); drawLine(Color(0xFF3F1B45), Offset(bx2, by - r * .7f), Offset(bx2, by + r * .4f), r * .25f) }
    else for (k in 0 until 9) { val fx = w * scatter(k, 31) + sin(t * .5f + k) * w * .04f; val fy = lawnTop + (h - lawnTop) * scatter(k, 32) * .8f + cos(t * .4f + k * 2f) * h * .02f; val glow = .4f + .6f * abs(sin(t * 1.3f + k * 1.7f))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FFF59A), Color.Transparent), Offset(fx, fy), h * .02f), h * .02f, Offset(fx, fy), alpha = glow); drawCircle(Color(0xFFFFF7B8), h * .003f, Offset(fx, fy), alpha = glow) }
}

private fun DrawScope.drawMoleCarrot(c: Offset, r: Float, t: Float, lift: Float) {
    val sway = sin(t * 1.8f) * r * .12f
    for (k in -1..1) drawLine(Color(0xFF3FA046), c, c + Offset(k * r * .45f + sway, -r * 1.15f + abs(k) * r * .2f), r * .22f, StrokeCap.Round)
    drawCircle(Color(0xFF63C25F), r * .18f, c + Offset(sway, -r * 1.1f))
    if (lift > 0f) { val p = Path().apply { moveTo(c.x - r * .38f, c.y); lineTo(c.x + r * .38f, c.y); lineTo(c.x, c.y + r * 1.6f); close() }; drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFFFA040), Color(0xFFE0661A)), c.x - r * .4f, c.x + r * .4f)) }
    drawOval(Brush.verticalGradient(listOf(Color(0xFFFFA54A), Color(0xFFE87420)), c.y - r * .2f, c.y + r * .25f), Offset(c.x - r * .42f, c.y - r * .2f), Size(r * .84f, r * .45f))
}

/** One hole: a mound of soil, the dark hole, what is coming out of it, then the front lip of soil over its lower part. */
private fun DrawScope.drawMoleHole(spot: MoleSpot, hole: MoleHole, v: MoleView, dark: Boolean, show: Float) {
    val c = spot.c; val rx = spot.rx; val ry = rx * .36f
    val mound = Rect(c.x - rx * 1.38f, c.y - ry * 1.3f, c.x + rx * 1.38f, c.y + ry * 1.9f)
    drawOval(Color.Black.copy(alpha = .18f), Offset(mound.left + rx * .06f, mound.top + ry * .5f), mound.size)
    drawOval(Brush.verticalGradient(listOf(Color(0xFFC08A56), MoleSoil, MoleSoilDark), mound.top, mound.bottom), mound.topLeft, mound.size)
    drawOval(SafeBrush.radialGradient(listOf(Color(0xFF1A0C04), Color(0xFF2E1A0C), Color(0xFF4A2C16)), c + Offset(0f, ry * .2f), rx), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
    // The critter, seen only above the middle line of the hole or inside it.
    val up = MoleRules.up(hole) * show
    if (hole.kind != MoleRules.NONE && up > .01f) {
        val clip = Path().apply { addRect(Rect(c.x - rx * 2.6f, c.y - rx * 5f, c.x + rx * 2.6f, c.y)); addOval(Rect(c.x - rx, c.y - ry, c.x + rx, c.y + ry)) }
        val rising = hole.hit < 0f && hole.t < MoleRules.RISE
        val e = if (rising) moleBack(up) else up
        val sq = v.squash[hole.id]?.let { v.time - it }?.takeIf { it < .35f }
        val sy = if (sq != null) 1f - .22f * sin(sq / .35f * PI.toFloat()) * (1f - sq / .35f * .6f) else 1f
        clipPath(clip) { scale(2f - sy, sy, c + Offset(0f, ry)) { drawMoleCritter(c, rx, hole, e, v.time) } }
        // The lip of soil in front, then the paws resting on it.
        drawMoleLip(c, rx, ry, mound)
        if (e > .8f && hole.kind != MoleRules.BUNNY) { val pk = ((e - .8f) / .2f).coerceIn(0f, 1f); val col = when (hole.kind) { MoleRules.GOLD -> Color(0xFFF3C14A); else -> Color(0xFFE8A79A) }
            for (s in listOf(-1f, 1f)) { val pc = c + Offset(s * rx * .42f, ry * .55f - pk * ry * .2f); drawOval(lerp(col, Color.Black, .25f), Offset(pc.x - rx * .17f, pc.y - ry * .3f + rx * .02f), Size(rx * .34f, ry * .7f), alpha = pk)
                drawOval(col, Offset(pc.x - rx * .17f, pc.y - ry * .35f), Size(rx * .34f, ry * .7f), alpha = pk); for (k in -1..1) drawLine(Color(0xFF7A4A3A), pc + Offset(k * rx * .07f, -ry * .05f), pc + Offset(k * rx * .07f, ry * .2f), rx * .02f, alpha = pk * .7f) } }
        if (hole.kind == MoleRules.BUNNY && e > .8f) for (s in listOf(-1f, 1f)) { val pc = c + Offset(s * rx * .36f, ry * .4f); drawOval(Color(0xFFF7F1EA), Offset(pc.x - rx * .15f, pc.y - ry * .3f), Size(rx * .3f, ry * .65f)); drawOval(Color(0xFFFFC8D4), Offset(pc.x - rx * .06f, pc.y - ry * .1f), Size(rx * .12f, ry * .25f)) }
        // Dizzy stars round a bopped head.
        if (hole.hit >= 0f && hole.hit < MoleRules.DIZZY + .1f) { val head = c - Offset(0f, rx * 1.55f)
            for (k in 0 until 3) { val a = v.time * 7f + k * 2.094f; val p = head + Offset(cos(a) * rx * .6f, sin(a) * rx * .16f); drawMoleStar(p, rx * .14f, Color(0xFFFFE27A)) } }
    } else drawMoleLip(c, rx, ry, mound)
}

private fun moleBack(k: Float): Float { val c1 = 1.9f; val c3 = c1 + 1f; val x = k - 1f; return 1f + c3 * x * x * x + c1 * x * x }

private fun DrawScope.drawMoleLip(c: Offset, rx: Float, ry: Float, mound: Rect) {
    val p = Path().apply { moveTo(c.x - rx, c.y); arcTo(Rect(c.x - rx, c.y - ry, c.x + rx, c.y + ry), 180f, -180f, false); lineTo(mound.right, mound.center.y); arcTo(mound, 0f, 180f, false); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFB47C48), MoleSoil, MoleSoilDark), c.y, mound.bottom))
    drawArc(Color(0xFFD9A56E), 20f, 140f, false, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2), style = Stroke(rx * .05f), alpha = .8f)
    // Crumbs and a few blades of grass round the rim.
    for (k in 0 until 5) { val a = (200f + k * 35f) * PI.toFloat() / 180f; val p2 = Offset(c.x + cos(a) * rx * 1.3f, mound.center.y + sin(a) * (mound.height / 2f) * .9f)
        drawLine(Color(0xFF4E9E45), p2, p2 + Offset(rx * .05f * (k - 2), -rx * .2f), rx * .05f, StrokeCap.Round) }
    drawCircle(Color(0xFF7A4E2A), rx * .07f, Offset(c.x + rx * .9f, c.y + ry * 1.25f)); drawCircle(Color(0xFFC08A56), rx * .05f, Offset(c.x - rx * .8f, c.y + ry * 1.35f))
}

/** A mole, a hard-hat mole, a golden mole or the bunny, standing [e] of the way out of its hole at [c]. */
private fun DrawScope.drawMoleCritter(c: Offset, rx: Float, hole: MoleHole, e: Float, t: Float) {
    val bunny = hole.kind == MoleRules.BUNNY
    val w = rx * (if (bunny) 1.2f else 1.3f); val tall = rx * 1.7f
    val bob = if (e >= 1f && hole.hit < 0f) sin(t * 5f + hole.id) * rx * .03f else 0f
    val top = c.y + ry(rx) - e * tall + bob
    val bottom = c.y + rx * .9f
    val base = when (hole.kind) { MoleRules.GOLD -> Color(0xFFE9B23A); MoleRules.BUNNY -> Color(0xFFF2ECE4); MoleRules.HAT -> Color(0xFF8C5E3C); else -> Color(0xFF9A6A45) }
    val light = lerp(base, Color.White, if (bunny) .7f else .35f); val deep = lerp(base, Color.Black, if (bunny) .18f else .38f)
    val bodyRect = RoundRect(c.x - w / 2, top, c.x + w / 2, bottom, CornerRadius(w / 2, w / 2), CornerRadius(w / 2, w / 2), CornerRadius(w * .2f), CornerRadius(w * .2f))
    val hit = hole.hit >= 0f; val sneaky = !hit && hole.t > MoleRules.RISE + hole.stay
    val head = Offset(c.x, top + w * .42f)
    if (bunny) {
        // Long ears first, behind the head; they flop when the bunny is bopped.
        val flop = if (hit) min(1f, hole.hit / .15f) else 0f
        for (s in listOf(-1f, 1f)) { val ang = s * (8f + 6f * sin(t * 2f + s) + flop * 62f)
            rotate(ang, head + Offset(s * w * .18f, -w * .25f)) { val ec = head + Offset(s * w * .18f, -w * .75f)
                drawOval(Brush.horizontalGradient(listOf(light, base, deep), ec.x - w * .16f, ec.x + w * .16f), Offset(ec.x - w * .15f, ec.y - w * .5f), Size(w * .3f, w * 1.0f))
                drawOval(Color(0xFFFFB7C9), Offset(ec.x - w * .07f, ec.y - w * .38f), Size(w * .14f, w * .76f)) } }
    }
    val body = Path().apply { addRoundRect(bodyRect) }
    drawPath(body, SafeBrush.radialGradient(listOf(light, base, deep), Offset(c.x - w * .22f, top + w * .3f), w * 1.15f))
    drawPath(body, Color.Black.copy(alpha = .25f), style = Stroke(rx * .035f))
    // Belly.
    drawOval(lerp(base, Color.White, if (bunny) .9f else .45f), Offset(c.x - w * .3f, top + w * .78f), Size(w * .6f, tall * .7f), alpha = .8f)
    if (!bunny) for (k in -1..1) drawLine(deep, head + Offset(k * w * .08f, -w * .44f), head + Offset(k * w * .12f, -w * .6f), rx * .04f, StrokeCap.Round)
    if (hole.kind == MoleRules.GOLD) { for (k in 0 until 3) { val a = t * 2f + k * 2.1f; drawMoleStar(head + Offset(cos(a) * w * .55f, sin(a) * w * .5f - w * .1f), rx * .09f * (.6f + .4f * sin(t * 6f + k)), Color.White) }
        drawOval(Color.White.copy(alpha = .35f), Offset(c.x - w * .32f, top + w * .12f), Size(w * .22f, w * .4f)) }
    // Face.
    val ew = w * .13f; val eyeY = head.y - w * .04f; val blink = !hit && ((t + hole.id * .37f) % 3.1f) < .12f
    for (s in listOf(-1f, 1f)) { val ec = Offset(c.x + s * w * .19f, eyeY)
        when {
            hit -> { // Swirly eyes, dizzy but fine.
                val sp = Path(); for (k in 0..18) { val a = k * .7f + t * 9f; val rr = ew * (k / 18f); val p = ec + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) sp.moveTo(p.x, p.y) else sp.lineTo(p.x, p.y) }
                drawCircle(Color.White, ew * 1.05f, ec); drawPath(sp, Color(0xFF3F1B45), style = Stroke(rx * .03f)) }
            blink || sneaky && s > 0f -> drawArc(Color(0xFF2A1A12), 200f, 140f, false, ec - Offset(ew, ew * .5f), Size(ew * 2, ew * 1.2f), style = Stroke(rx * .045f, cap = StrokeCap.Round))
            else -> { drawOval(Color.White, Offset(ec.x - ew, ec.y - ew * 1.2f), Size(ew * 2, ew * 2.4f)); val look = sin(t * .9f + hole.id) * ew * .2f
                drawCircle(Color(0xFF2A1A12), ew * .68f, ec + Offset(look, ew * .15f)); drawCircle(Color.White, ew * .26f, ec + Offset(look - ew * .22f, -ew * .2f)) }
        }
        drawCircle(Color(0xFFFF8FA8), w * .09f, Offset(c.x + s * w * .3f, eyeY + w * .2f), alpha = .45f)
    }
    // Nose, mouth and teeth.
    val nose = Offset(c.x, eyeY + w * .2f)
    if (!bunny) { drawOval(Brush.verticalGradient(listOf(Color(0xFFFFA3B8), Color(0xFFE5607E)), nose.y - w * .09f, nose.y + w * .09f), Offset(nose.x - w * .12f, nose.y - w * .09f), Size(w * .24f, w * .18f)); drawOval(Color.White.copy(alpha = .7f), Offset(nose.x - w * .07f, nose.y - w * .06f), Size(w * .08f, w * .05f)) }
    else drawPath(Path().apply { moveTo(nose.x - w * .07f, nose.y - w * .04f); lineTo(nose.x + w * .07f, nose.y - w * .04f); lineTo(nose.x, nose.y + w * .04f); close() }, Color(0xFFFF8FA8))
    val my = nose.y + w * .13f
    if (hit && bunny) drawOval(Color(0xFF6A2A3A), Offset(c.x - w * .06f, my - w * .02f), Size(w * .12f, w * .12f))
    else if (sneaky && !bunny) { drawArc(Color(0xFF4A2618), 10f, 160f, false, Offset(c.x - w * .14f, my - w * .1f), Size(w * .28f, w * .16f), style = Stroke(rx * .03f)); drawOval(Color(0xFFFF6B8B), Offset(c.x - w * .05f, my + w * .02f), Size(w * .1f, w * .1f)) }
    else { drawArc(Color(0xFF4A2618), 20f, 140f, false, Offset(c.x - w * .12f, my - w * .1f), Size(w * .12f, w * .1f), style = Stroke(rx * .028f, cap = StrokeCap.Round)); drawArc(Color(0xFF4A2618), 20f, 140f, false, Offset(c.x, my - w * .1f), Size(w * .12f, w * .1f), style = Stroke(rx * .028f, cap = StrokeCap.Round))
        drawRoundRect(Color.White, Offset(c.x - w * .055f, my), Size(w * .05f, w * .07f), CornerRadius(w * .015f)); drawRoundRect(Color.White, Offset(c.x + w * .005f, my), Size(w * .05f, w * .07f), CornerRadius(w * .015f)) }
    // Whiskers.
    for (s in listOf(-1f, 1f)) for (k in -1..1) drawLine(Color(0xFF3F2A20).copy(alpha = .55f), nose + Offset(s * w * .16f, k * w * .03f), nose + Offset(s * w * .42f, k * w * .07f - w * .02f), rx * .016f)
    if (bunny) { val fl = head + Offset(w * .28f, -w * .42f); for (p in 0 until 5) { val a = p * 1.2566f; drawCircle(Color(0xFFFFD54A), w * .05f, fl + Offset(cos(a) * w * .055f, sin(a) * w * .055f)) }; drawCircle(Color(0xFFFF8A3D), w * .035f, fl) }
    if (hole.kind == MoleRules.HAT && hole.hp > 1) drawMoleHardHat(Offset(c.x, top + w * .05f), w, 1f)
}

private fun ry(rx: Float) = rx * .36f

private fun DrawScope.drawMoleHardHat(c: Offset, w: Float, alpha: Float) {
    val dome = Path().apply { moveTo(c.x - w * .5f, c.y + w * .12f); cubicTo(c.x - w * .5f, c.y - w * .42f, c.x + w * .5f, c.y - w * .42f, c.x + w * .5f, c.y + w * .12f); close() }
    drawPath(dome, Brush.verticalGradient(listOf(Color(0xFFFFE680), Color(0xFFFFC21A), Color(0xFFDB8E00)), c.y - w * .32f, c.y + w * .12f), alpha = alpha)
    drawRoundRect(Color(0xFFE0A000), Offset(c.x - w * .62f, c.y + w * .06f), Size(w * 1.24f, w * .12f), CornerRadius(w * .06f), alpha = alpha)
    drawRoundRect(Color(0xFFFFE680), Offset(c.x - w * .58f, c.y + w * .065f), Size(w * 1.16f, w * .035f), CornerRadius(w * .02f), alpha = alpha * .8f)
    drawRoundRect(Color(0xFFFFF4C0), Offset(c.x - w * .05f, c.y - w * .3f), Size(w * .1f, w * .36f), CornerRadius(w * .05f), alpha = alpha * .7f)
    drawArc(Color.White, 200f, 50f, false, Offset(c.x - w * .38f, c.y - w * .26f), Size(w * .76f, w * .6f), style = Stroke(w * .04f, cap = StrokeCap.Round), alpha = alpha * .7f)
}

private fun DrawScope.drawMoleStar(c: Offset, r: Float, col: Color) {
    val p = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .45f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
    drawPath(p, col); drawPath(p, Color(0xFFB07A10), style = Stroke(r * .15f), alpha = .6f)
}

/** The soft squeaky mallet: it rises a touch, swings down onto the spot, and fades. */
private fun DrawScope.drawMoleMallet(m: MoleMallet) {
    val a = m.age; val swing = if (a < .05f) -38f - 10f * (a / .05f) else if (a < .1f) -48f + 56f * ((a - .05f) / .05f) else 8f - 8f * min(1f, (a - .1f) / .08f)
    val fade = 1f - ((a - .22f) / .2f).coerceIn(0f, 1f); val s = m.size
    val pivot = m.at + Offset(s * 1.5f, s * 1.2f)
    if (m.hit && a > .09f) { val k = ((a - .09f) / .3f).coerceIn(0f, 1f); drawCircle(Color.White, s * (.4f + k * .9f), m.at, style = Stroke(s * .08f * (1f - k)), alpha = (1f - k) * .8f) }
    rotate(swing, pivot) {
        val head = m.at
        drawLine(Color(0xFF8A5A32), pivot, head + Offset(s * .1f, s * .1f), s * .16f, StrokeCap.Round, alpha = fade)
        drawLine(Color(0xFFC08A56), pivot - Offset(s * .03f, s * .03f), head + Offset(s * .07f, s * .07f), s * .06f, StrokeCap.Round, alpha = fade)
        rotate(45f, head) {
            drawRoundRect(Color.Black.copy(alpha = .25f), head - Offset(s * .52f, s * .3f) + Offset(s * .04f, s * .05f), Size(s * 1.04f, s * .6f), CornerRadius(s * .26f), alpha = fade)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF8A80), Color(0xFFE53935), Color(0xFFB71C1C)), head.y - s * .3f, head.y + s * .3f), head - Offset(s * .52f, s * .3f), Size(s * 1.04f, s * .6f), CornerRadius(s * .26f), alpha = fade)
            for (k in listOf(-1f, 1f)) drawRect(Color(0xFFFFD54A), head + Offset(k * s * .3f - s * .05f, -s * .3f), Size(s * .1f, s * .6f), alpha = fade)
            drawRoundRect(Color.White.copy(alpha = .55f), head - Offset(s * .4f, s * .24f), Size(s * .6f, s * .1f), CornerRadius(s * .05f), alpha = fade)
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawMoleDemo(t: Float, n: Int, holes: Map<Int, MoleHole>, mallet: Pair<Int, Float>? = null, endless: Boolean = false, carrots: Int = 5) {
    val v = MoleView().also { it.time = t }
    val list = List(n) { holes[it] ?: MoleHole() }
    drawMoleGarden(Look.dark, t, endless, carrots, null)
    val sp = moleSpots(n, size.width, size.height)
    for (i in sp.indices) drawMoleHole(sp[i], list[i], v, Look.dark, 1f)
    if (mallet != null) { val (i, age) = mallet; val s = sp[i]; drawMoleMallet(MoleMallet(s.c - Offset(0f, s.rx * .95f), s.rx, age, true)) }
}

internal val MoleBopCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    drawMoleDemo(1.3f, 6, mapOf(0 to MoleHole(MoleRules.MOLE, .5f, 2f, id = 1), 3 to MoleHole(MoleRules.BUNNY, .5f, 2f, id = 2), 4 to MoleHole(MoleRules.HAT, .5f, 2f, 2, id = 3), 2 to MoleHole(MoleRules.MOLE, .5f, 2f, 1, .2f, id = 4)), 2 to .2f)
}

internal val MoleBopGuide = arcadeGuide(
    GuidePage("Bop the moles", "Moles pop out of their holes. Tap one while it is up to bop it back down.", 2.4f) { t, _ ->
        val k = t % 2.4f; val up = MoleHole(MoleRules.MOLE, k.coerceAtMost(1.2f), 2f, id = 1, hit = if (k > 1.2f) k - 1.2f else -1f)
        drawMoleDemo(t, 6, mapOf(2 to up)); if (k > .7f && k < 1.5f) { val s = moleSpots(6, size.width, size.height)[2]; drawFinger(s.c - Offset(0f, s.rx * .6f), s.rx * 1.1f, 1f, k > 1.1f) }
        if (k > 1.15f && k < 1.6f) drawMoleMallet(MoleMallet(moleSpots(6, size.width, size.height)[2].let { it.c - Offset(0f, it.rx * .95f) }, moleSpots(6, size.width, size.height)[2].rx, k - 1.15f, true))
    },
    GuidePage("Leave the bunny be", "The bunny is a friend. Bopping it breaks your combo, and in Endless it takes a carrot.", 2.4f) { t, _ ->
        val k = t % 2.4f; drawMoleDemo(t, 6, mapOf(1 to MoleHole(MoleRules.BUNNY, min(k, 1.9f), 1.6f, id = 2), 4 to MoleHole(MoleRules.MOLE, (k + .8f) % 2.4f, 1.4f, id = 3)))
    },
    GuidePage("Keep a combo", "Bop moles one after another without a slip. Five in a row doubles the points.", 2.4f) { t, _ ->
        val k = t % 2.4f; val holes = HashMap<Int, MoleHole>(); for (i in 0 until 3) { val st = i * .7f; if (k > st) holes[i * 2 % 6 + (i / 2)] = MoleHole(MoleRules.MOLE, min(k - st, .5f), 2f, id = i, hit = if (k - st > .5f) k - st - .5f else -1f) }
        drawMoleDemo(t, 6, holes)
    },
    GuidePage("Hats and gold", "A mole in a hard hat needs two bops. A golden mole is quick, and worth five.", 2.4f) { t, _ ->
        val k = t % 2.4f; drawMoleDemo(t, 6, mapOf(0 to MoleHole(MoleRules.HAT, .5f, 3f, if (k < 1.2f) 2 else 1, id = 1), 5 to MoleHole(MoleRules.GOLD, .5f, 3f, id = 2)), if (k > 1.1f && k < 1.5f) 0 to k - 1.1f else null)
    }
)

/** Waits on the screen's own frames, so the result shows after the picture, never before it. */
private suspend fun moleWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
