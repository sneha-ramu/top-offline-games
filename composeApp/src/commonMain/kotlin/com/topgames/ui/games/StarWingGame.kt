package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.positionChange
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
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val WING_OWN = "star_blaster_wing__own"
@Serializable private data class WingOwn(val slow: Boolean = false)
private val WingGiftTints = listOf(Color(0xFFFF9A3C), Color(0xFF44D3F2), Color(0xFFFFD84A))
private val WingGiftWords = listOf("Power up!", "Shield full", "Star burst!")

private class WingView {
    val dust = Motes(260); val path = Path(); var time = 0f; var scroll = 0f; var shake = 0f; var flash = 0f; var keyX = 0; var keyY = 0; var shots = 0; var bossIn = 0f
    fun step(dt: Float) { time += dt; scroll += dt; shake = max(0f, shake - dt * 3f); flash = max(0f, flash - dt * 2.5f); bossIn = min(1f, bossIn + dt); dust.step(dt) }
}

@Composable
internal fun StarWingGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { StarWingBoard(game, state, store, endless) }
}

@Composable
private fun StarWingBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<WingState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && it.wave < Wing.waves(it)) }
    var run by remember(session) { mutableStateOf(WingRun(saved ?: Wing.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(WING_OWN), WingOwn.serializer()) ?: WingOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { WingView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.score) }; var wave by remember(session) { mutableIntStateOf(run.wave) }; var shield by remember(session) { mutableIntStateOf(run.shield) }; var left by remember(session) { mutableFloatStateOf(1f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { wave; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun keep(o: WingOwn) { own = o; store.saveGameJson(WING_OWN, session, GameSaveJson.encodeToString(WingOwn.serializer(), o)) }
    fun load(s: WingState) { run = WingRun(s); score = s.score; wave = s.wave; shield = s.shield; finished = false; view.dust.clear(); clock.pause() }
    fun boom(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) = repeat(n) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; val v = power * (.3f + r.nextFloat()); view.dust.add(x, y, cos(a) * v, sin(a) * v, .05f + .1f * r.nextFloat(), .35f + .4f * r.nextFloat(), colors[r.nextInt(colors.size)], 0f, -.04f, kind = if (it % 3 == 0) 1 else 0, spin = 500f) }

    fun react() {
        for (e in run.events) when (e.event) {
            WingEvent.SHOT -> { view.shots++; if (view.shots % 2 == 0) store.playClip("wing_shot.wav", if (run.power > 2) 2 else 0, .22f) }
            WingEvent.HIT -> { store.playClip("wing_tick.wav", 0, .35f); boom(e.x, e.y, 3, listOf(Color.White, Color(0xFFBFF4FF)), 2f) }
            WingEvent.POP -> { score = run.score; store.playClip("wing_pop.wav", listOf(0, 2, 4, 5, 7)[run.kills % 5], .6f); boom(e.x, e.y, 14, WingFoeTints[e.kind!!.ordinal], 4f); view.dust.add(e.x, e.y, 0f, 0f, .3f, .3f, Color.White, 0f, 3.5f, kind = 2) }
            WingEvent.BOSS_HIT -> { store.playClip("wing_tick.wav", -4, .4f); boom(e.x + (view.dust.rng.nextFloat() - .5f) * 2f, e.y + .6f, 3, listOf(Color.White, Color(0xFFFFC2E6)), 3f) }
            WingEvent.BOSS_DOWN -> { score = run.score; view.shake = 1f; view.flash = 1f; store.playClip("wing_boom.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); repeat(4) { boom(e.x + (it - 1.5f), e.y, 20, listOf(Color(0xFFFFD84A), Color(0xFFFF7AC8), Color.White, Color(0xFF9B7BFF)), 7f) }; shout("Boss beaten!") }
            WingEvent.GIFT -> store.playClip("arcade_hop.wav", 5, .4f)
            WingEvent.POWER, WingEvent.SHIELD, WingEvent.BURST -> { val g = e.gift!!.ordinal; store.playClip(if (e.event == WingEvent.BURST) "wing_boom.wav" else "wing_power.wav", 0, .7f); shield = run.shield; shout(WingGiftWords[g]); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); boom(e.x, e.y, 16, listOf(WingGiftTints[g], Color.White), 5f); if (e.event == WingEvent.BURST) { view.flash = .8f; view.dust.add(e.x, e.y, 0f, 0f, .4f, .6f, Color(0xFFFFE38A), 0f, 16f, kind = 2) } }
            WingEvent.OUCH -> { shield = run.shield; view.shake = .6f; store.playClip("wing_ouch.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); boom(e.x, e.y, 10, listOf(Color(0xFF8CEBFF), Color.White), 4f) }
            WingEvent.DAZED -> { shield = run.shield; view.shake = 1f; store.playClip("wing_ouch.wav", -3, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Shield back up"); boom(e.x, e.y, 18, listOf(Color(0xFF8CEBFF), Color.White, Color(0xFFFFD84A)), 5f) }
            WingEvent.SHIELD_BACK -> { shield = run.shield; store.playClip("wing_power.wav", 7, .3f) }
            WingEvent.WAVE -> { wave = run.wave; store.playClip("arcade_flag.wav", 3, .5f); if (run.wave > 0) shout("Wave ${run.wave + 1}") }
            WingEvent.BOSS -> { wave = run.wave; view.bossIn = 0f; store.playClip("wing_alarm.wav", 0, .7f); shout("A big one!") }
            WingEvent.FOE_SHOT -> store.playClip("wing_blip.wav", 0, .25f)
            WingEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Sector clear!"); val s = run.toState(); scope.launch { delay(1200); store.recordVaultWin(game, s.score, "Level $level clear!", Wing.stars(s.knocks)) } }
            WingEvent.OVER -> { finished = true; view.shake = 1f; store.playClip("wing_boom.wav", -3, .8f); boom(e.x, e.y, 30, listOf(Color(0xFFFFD84A), Color(0xFFFF7A5C), Color.White), 6f); val p = run.score; store.updateVaultBestScore(game, p); scope.launch { delay(1200); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well flown!", "${grouped(p)} points, ${run.wave} " + (if (run.wave == 1) "wave" else "waves") + " cleared." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
        val all = run.foes.size; left = if (all == 0) 1f else run.foes.count { !it.alive } / all.toFloat()
    }
    clock.pace = if (own.slow) .78f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }, onPause = { view.keyX = 0; view.keyY = 0 }) {
        if (view.keyX != 0 || view.keyY != 0) run.move(view.keyX * 9f / 120f, view.keyY * 9f / 120f); run.step(1f / 120f) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; view.scroll += dt * .3f; true } }

    ArcadeTable(tall = .56f..0.71f, wide = .58f..0.71f,
        top = { m, wide -> val w = "Wave ${min(wave + 1, run.total)}" + if (endless) "" else " of ${run.total}"
            if (endless) GoalCard(m, if (wide) w else "$w  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) score / best.toFloat() else null, "$shield", "shield", low = shield <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  $w", if (wide) w else grouped(score), (wave + left) / run.total, "$shield", "shield", low = shield <= 1) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) Wing.new(1, true, Random.nextInt(1, 1_000_000)) else Wing.new(level, false, 0)) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { clock.go(); view.keyX = if (d) -1 else if (view.keyX < 0) 0 else view.keyX; true }; in RightKeys -> { clock.go(); view.keyX = if (d) 1 else if (view.keyX > 0) 0 else view.keyX; true }
                in UpKeys -> { clock.go(); view.keyY = if (d) -1 else if (view.keyY < 0) 0 else view.keyY; true }; in DownKeys -> { clock.go(); view.keyY = if (d) 1 else if (view.keyY > 0) 0 else view.keyY; true }; else -> false } }
            .semantics { contentDescription = "Your ship in space, firing by itself. Drag anywhere to steer it, away from the round pink shots" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); d.consume(); val u = size.width / Wing.W; if (!finished) clock.go(); var last = d.position
                while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; val p = c.position; if (!finished) run.move((p.x - last.x) / u * 1.15f, (p.y - last.y) / u * 1.15f); last = p; c.consume(); if (!c.pressed) break } } }
        ) {
            Canvas(Modifier.fillMaxSize()) { run.h = size.height / (size.width / Wing.W); clock.frame; drawWingField(run, view, clock, dark) }
            StartCard(clock, "Drag to fly", "It fires by itself", show = !finished, at = BiasAlignment(0f, .1f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private val WingFoeTints = listOf(listOf(Color(0xFFFFD84A), Color(0xFF3A2A1A), Color.White), listOf(Color(0xFF5FE08C), Color(0xFFB8FFF0), Color.White), listOf(Color(0xFFB07CFF), Color(0xFFFF8AD8), Color.White), listOf(Color(0xFFFF6FA8), Color(0xFFFFD0E4), Color.White), listOf(Color(0xFFFF7AC8), Color(0xFF9B7BFF), Color.White))

private fun DrawScope.drawWingField(r: WingRun, v: WingView, clock: GameClock, dark: Boolean) {
    val u = size.width / Wing.W; val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val shake = if (v.shake > 0f) Offset(sin(t * 70f) * v.shake * u * .12f, cos(t * 63f) * v.shake * u * .1f) else Offset.Zero
    drawWingSpace(dark, v.scroll, u, t, v.path)
    translate(shake.x, shake.y) {
        for (d in r.drops) drawWingGift(d.gift, Offset(d.x * u, d.y * u), u, d.age)
        for (f in r.foes) if (f.alive && f.mode > 0) { val c = Offset((f.px + (f.x - f.px) * k) * u, (f.py + (f.y - f.py) * k) * u); if (f.kind == WingKind.BOSS) drawWingBoss(c, u, t, f.hp / f.most.toFloat(), f.hurt > 0f, f.hp < f.most / 2) else drawWingFoe(f.kind, c, u, t + f.slotX, f.hurt > 0f, if (f.mode == 3) (f.x - f.px) * 40f else 0f, f.hp < f.most, v.path) }
        for (s in r.shots) { val c = Offset((s.px + (s.x - s.px) * k) * u, (s.py + (s.y - s.py) * k) * u)
            if (s.mine) { drawRoundRect(Color(0xFF7BE7FF).copy(alpha = .35f), c - Offset(u * .14f, u * .42f), Size(u * .28f, u * .84f), CornerRadius(u * .14f)); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFA6F0FF)), c.y - u * .3f, c.y + u * .3f), c - Offset(u * .06f, u * .3f), Size(u * .12f, u * .6f), CornerRadius(u * .06f)) }
            else { val p = .85f + .15f * sin(t * 14f + s.x); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF5FB8).copy(alpha = .5f), Color.Transparent), c, u * .55f), u * .55f, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFF8AD0), Color(0xFFD62A8A)), c - Offset(u * .06f, u * .06f), u * .28f), u * .22f * p, c); drawCircle(Color.White, u * .3f * p, c, style = Stroke(u * .035f), alpha = .6f) } }
        v.dust.each { m -> val c = Offset(m.x * u, m.y * u); when (m.kind) { 1 -> rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u * .5f), Size(m.r * 2 * u, m.r * u), alpha = 1f - m.k) }; 2 -> drawCircle(m.color, m.r * u, c, style = Stroke(u * .12f * (1 - m.k)), alpha = 1f - m.k); else -> drawCircle(m.color, m.r * u, c, alpha = 1f - m.k) } }
        if (!r.over) { val c = Offset((r.px + (r.x - r.px) * k) * u, (r.py + (r.y - r.py) * k) * u); val blink = (r.safe > 0f && (t * 12f).toInt() % 2 == 0) || r.dazed > 0f && (t * 8f).toInt() % 2 == 0
            // A stable centre mark stays visible through invulnerability flashes.
            drawWingShip(c, u, r.bank, t, r.shield, r.power, if (blink) .67f else 1f, r.dazed > 0f)
            if (r.safe > 0f || r.dazed > 0f) {
                drawCircle(Color(0xFF93F8FF), .68f * u, c, style = Stroke(.045f * u))
                drawCircle(Color.White, .075f * u, c)
            }
        }
    }
    r.boss?.let { b -> val w = size.width * .7f; val x = (size.width - w) / 2; val y = u * .45f; drawRoundRect(Color.Black, Offset(x, y), Size(w, u * .32f), CornerRadius(u * .16f), alpha = .45f); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFF7AC8), Color(0xFFFFB35C))), Offset(x, y), Size(w * b.hp / b.most.toFloat(), u * .32f), CornerRadius(u * .16f)); drawRoundRect(Color.White, Offset(x, y), Size(w, u * .32f), CornerRadius(u * .16f), style = Stroke(u * .04f), alpha = .7f) }
    if (v.flash > 0f) drawRect(Color.White, alpha = v.flash * .35f)
}

/** Space: soft nebulae, a far planet and three layers of stars drifting down at their own speeds. Lighter at day. */
private fun DrawScope.drawWingSpace(dark: Boolean, scroll: Float, u: Float, t: Float, path: Path) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF070A22), Color(0xFF15124A), Color(0xFF2A1652)) else listOf(Color(0xFF3A3F9E), Color(0xFF6A5BC0), Color(0xFFC890C8))))
    for (i in 0..3) { val c = Offset(w * (.2f + .6f * scatter(i, 61)) + sin(t * .05f + i) * u, ((h * scatter(i, 62) + scroll * u * .25f) % (h * 1.6f)) - h * .3f); val rr = u * (4f + 3f * scatter(i, 63)); val col = listOf(Color(0xFFFF7AC8), Color(0xFF7BD8FF), Color(0xFFB98CFF), Color(0xFFFFB35C))[i]
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = if (dark) .22f else .30f), Color.Transparent), c, rr), rr, c) }
    // A far planet with a ring.
    val p = Offset(w * .78f, ((h * .22f + scroll * u * .12f) % (h * 1.5f)) - h * .15f); val pr = u * 1.5f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD9A8), Color(0xFFE88A6A), Color(0xFF6A3A6A)), p - Offset(pr * .4f, pr * .4f), pr * 1.8f), pr, p)
    rotate(-18f, p) { drawOval(Color(0xFFFFE6C4), p - Offset(pr * 1.9f, pr * .38f), Size(pr * 3.8f, pr * .76f), style = Stroke(u * .1f), alpha = .7f) }
    for ((layer, speed) in listOf(0 to .6f, 1 to 1.4f, 2 to 3.2f)) { val n = 26 - layer * 6; for (i in 0 until n) { val sx = scatter(i, 70 + layer) * w; val sy = (scatter(i, 73 + layer) * h + scroll * u * speed) % h; val rr = u * (.025f + .035f * layer + .02f * scatter(i, 76)); val tw = .55f + .45f * sin(t * (2f + scatter(i, 77) * 3f) + i)
        if (layer == 2) drawLine(Color.White, Offset(sx, sy - u * .25f), Offset(sx, sy), rr * 1.4f, alpha = .35f * tw) ; drawCircle(Color.White, rr, Offset(sx, sy), alpha = (.45f + .25f * layer) * tw) } }
}

/** The ship: white hull, glass dome, warm wing tips, a flickering flame; a glassy shield bubble with three pips. */
internal fun DrawScope.drawWingShip(c: Offset, u: Float, bank: Float, t: Float, shield: Int, power: Int, alpha: Float, dazed: Boolean) {
    val r = u * Wing.SHIP_R; val lean = bank * r * .25f
    val fl = 1f + .25f * sin(t * 40f) + .15f * sin(t * 23f)
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .32f, r * .78f); drawOval(Brush.verticalGradient(listOf(Color.White, Color(0xFF7BE7FF), Color(0xFF4B6BFF).copy(alpha = 0f)), e.y, e.y + r * .9f * fl), Offset(e.x - r * .14f, e.y), Size(r * .28f, r * .9f * fl), alpha = alpha) }
    val hull = Path(); hull.moveTo(c.x + lean * .4f, c.y - r * 1.15f); hull.cubicTo(c.x + r * .42f, c.y - r * .7f, c.x + r * .4f, c.y + r * .4f, c.x + r * .3f, c.y + r * .85f); hull.lineTo(c.x - r * .3f, c.y + r * .85f); hull.cubicTo(c.x - r * .4f, c.y + r * .4f, c.x - r * .42f, c.y - r * .7f, c.x + lean * .4f, c.y - r * 1.15f); hull.close()
    for (s in listOf(-1f, 1f)) { val wing = Path(); val span = r * (1.15f + s * bank * .18f); wing.moveTo(c.x + s * r * .25f, c.y - r * .1f); wing.lineTo(c.x + s * span, c.y + r * .45f); wing.quadraticTo(c.x + s * span * 1.02f, c.y + r * .75f, c.x + s * span * .8f, c.y + r * .72f); wing.lineTo(c.x + s * r * .25f, c.y + r * .6f); wing.close()
        drawPath(wing, Brush.horizontalGradient(if (s < 0) listOf(Color(0xFFFF7A5C), Color(0xFFFFB38A), Color(0xFFE9EEF8)) else listOf(Color(0xFFC7CFE2), Color(0xFFFF9A6A), Color(0xFFD94A3A)), c.x - span, c.x + span), alpha = alpha)
        drawPath(wing, Color(0xFF3A2E5A), style = Stroke(u * .03f), alpha = .4f * alpha)
        if (power >= 4) drawRoundRect(Color(0xFF7BE7FF), Offset(c.x + s * span * .78f - u * .05f, c.y + r * .1f), Size(u * .1f, r * .45f), CornerRadius(u * .05f), alpha = alpha) }
    drawPath(hull, Brush.horizontalGradient(listOf(Color.White, Color(0xFFE6EBF6), Color(0xFF9AA6C6)), c.x - r * .42f, c.x + r * .42f), alpha = alpha)
    drawPath(hull, Color(0xFF3A2E5A), style = Stroke(u * .03f), alpha = .45f * alpha)
    drawLine(Color(0xFF4B6BFF), Offset(c.x, c.y + r * .2f), Offset(c.x, c.y + r * .8f), u * .09f, alpha = alpha)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFF8CEBFF), Color(0xFF2A6AD8)), c + Offset(lean * .3f - r * .08f, -r * .62f), r * .5f), c + Offset(lean * .3f - r * .19f, -r * .78f), Size(r * .38f, r * .62f), alpha = alpha)
    drawOval(Color.White, c + Offset(lean * .3f - r * .12f, -r * .7f), Size(r * .1f, r * .22f), alpha = .8f * alpha)
    if (shield > 0) { val sr = r * 1.55f; val pulse = .5f + .5f * sin(t * 3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFF7BE7FF).copy(alpha = .10f + .06f * shield), Color(0xFFB8F4FF).copy(alpha = .35f)), c, sr), sr, c, alpha = alpha); drawCircle(Color(0xFFB8F4FF), sr, c, style = Stroke(u * (.03f + .015f * shield)), alpha = (.35f + .2f * pulse) * alpha)
        for (i in 0 until 3) drawCircle(if (i < shield) Color(0xFF8CEBFF) else Color.White.copy(alpha = .25f), u * .09f, c + Offset((i - 1) * u * .3f, r * 1.75f), alpha = alpha) }
    if (dazed) for (i in 0 until 3) { val a = t * 5f + i * 2.09f; drawCircle(Color(0xFFFFE27A), u * .1f, c + Offset(cos(a) * r * .9f, -r * 1.3f + sin(a) * r * .3f)) }
}

/** Critters: a striped bee, a saucer with a little pilot, a purple crab with a cannon, a pink dart. Hurt ones flash white. */
private fun DrawScope.drawWingFoe(kind: WingKind, c: Offset, u: Float, t: Float, hurt: Boolean, tilt: Float, cracked: Boolean, path: Path) = rotate(tilt.coerceIn(-30f, 30f), c) {
    val r = kind.r * u; val flash = if (hurt) .65f else 0f
    fun tone(col: Color) = lerp(col, Color.White, flash)
    drawOval(Color.Black, Offset(c.x - r * .8f, c.y + r * .9f), Size(r * 1.6f, r * .4f), alpha = .12f)
    when (kind) {
        WingKind.BEE -> { val flap = sin(t * 30f); for (s in listOf(-1f, 1f)) drawOval(Color.White.copy(alpha = .7f), Offset(c.x + s * r * .2f - (if (s < 0) r * .9f else 0f), c.y - r * (.9f + .2f * flap)), Size(r * .9f, r * .6f))
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(tone(Color(0xFFFFF0A0)), tone(Color(0xFFFFC82E)), tone(Color(0xFFD48A10))), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
            for (j in -1..1) drawArc(tone(Color(0xFF3A2A1A)), 20f, 140f, false, Offset(c.x - r * .9f, c.y - r * .1f + j * r * .42f - r * .5f), Size(r * 1.8f, r * 1.1f), style = Stroke(r * .2f), alpha = .8f)
            wingEyes(c - Offset(0f, r * .3f), r * .55f, hurt) }
        WingKind.SAUCER -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFB8FFF0).copy(alpha = .6f)), c - Offset(r * .2f, r * .6f), r), Offset(c.x - r * .55f, c.y - r * .95f), Size(r * 1.1f, r * .95f)); wingEyes(c - Offset(0f, r * .45f), r * .4f, hurt)
            drawOval(Brush.verticalGradient(listOf(tone(Color(0xFFB4F7C4)), tone(Color(0xFF3FBF6C)), tone(Color(0xFF1E7A4A))), c.y - r * .3f, c.y + r * .45f), Offset(c.x - r * 1.15f, c.y - r * .3f), Size(r * 2.3f, r * .75f))
            for (j in 0..4) drawCircle(if ((t * 4f).toInt() % 5 == j) Color(0xFFFFE27A) else Color.White, r * .09f, Offset(c.x - r * .8f + j * r * .4f, c.y + r * .08f), alpha = .9f) }
        WingKind.CRAB -> { for (s in listOf(-1f, 1f)) { drawLine(tone(Color(0xFF7A4ED8)), c + Offset(s * r * .7f, 0f), c + Offset(s * r * 1.15f, -r * .5f), r * .2f, StrokeCap.Round); drawArc(tone(Color(0xFFB07CFF)), if (s < 0) 120f else -60f, 240f, true, c + Offset(s * r * 1.15f - r * .32f, -r * .95f), Size(r * .64f, r * .64f)) }
            drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(tone(Color(0xFFE2CCFF)), tone(Color(0xFFA06CF2)), tone(Color(0xFF5A2E9E))), c - Offset(r * .3f, r * .4f), r * 1.5f), Offset(c.x - r, c.y - r * .75f), Size(r * 2f, r * 1.5f))
            drawRoundRect(tone(Color(0xFF4A2A7A)), Offset(c.x - r * .16f, c.y + r * .5f), Size(r * .32f, r * .5f), CornerRadius(r * .1f))
            for (j in -1..1) { val e = c + Offset(j * r * .45f, -r * .2f - (if (j == 0) r * .15f else 0f)); drawCircle(Color.White, r * .2f, e); drawCircle(Color(0xFF2B1A40), r * .1f, e + Offset(0f, r * .04f)) }
            if (cracked) drawLine(Color(0xFF2B1A40), c + Offset(-r * .5f, -r * .6f), c + Offset(-r * .1f, r * .1f), r * .06f, alpha = .6f) }
        WingKind.DART -> { path.rewind(); path.moveTo(c.x, c.y + r * 1.25f); path.cubicTo(c.x + r * 1.1f, c.y + r * .1f, c.x + r * .8f, c.y - r * .9f, c.x, c.y - r * .7f); path.cubicTo(c.x - r * .8f, c.y - r * .9f, c.x - r * 1.1f, c.y + r * .1f, c.x, c.y + r * 1.25f); path.close()
            drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(tone(Color(0xFFFFD0E4)), tone(Color(0xFFFF6FA8)), tone(Color(0xFFB02A6A))), c - Offset(r * .3f, r * .3f), r * 1.6f)); for (s in listOf(-1f, 1f)) drawLine(tone(Color(0xFFB02A6A)), c + Offset(s * r * .5f, -r * .5f), c + Offset(s * r * 1.0f, -r * 1.05f), r * .16f, StrokeCap.Round)
            val e = c + Offset(0f, r * .1f); drawCircle(Color.White, r * .32f, e); drawCircle(Color(0xFF2B1A40), r * .17f, e + Offset(0f, r * .08f)); drawCircle(Color.White, r * .06f, e + Offset(-r * .05f, 0f)) }
        else -> {}
    }
}

private fun DrawScope.wingEyes(c: Offset, r: Float, hurt: Boolean) { for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .55f, 0f); if (hurt) drawLine(Color(0xFF2B1A40), e - Offset(r * .25f, 0f), e + Offset(r * .25f, 0f), r * .14f, StrokeCap.Round) else { drawCircle(Color.White, r * .38f, e); drawCircle(Color(0xFF2B1A40), r * .2f, e + Offset(0f, r * .08f)); drawCircle(Color.White, r * .07f, e + Offset(-r * .06f, 0f)) } } }

/** The boss: a big round mother ship with a glass dome, a sleepy-cross face, side pods and lights. */
private fun DrawScope.drawWingBoss(c: Offset, u: Float, t: Float, hp: Float, hurt: Boolean, angry: Boolean) {
    val r = u * 1.9f; val flash = if (hurt) .5f else 0f; fun tone(col: Color) = lerp(col, Color.White, flash)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF7AC8).copy(alpha = .25f), Color.Transparent), c, r * 1.8f), r * 1.8f, c)
    for (s in listOf(-1f, 1f)) { val pc = c + Offset(s * r * 1.05f, r * .25f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(tone(Color(0xFFD8C8FF)), tone(Color(0xFF7A5AD8)), tone(Color(0xFF3A2A7A))), pc - Offset(r * .1f, r * .15f), r * .6f), r * .42f, pc); drawCircle(if (angry) Color(0xFFFF5F8A) else Color(0xFFFFE27A), r * .12f, pc + Offset(0f, r * .12f)) }
    drawOval(Brush.verticalGradient(listOf(tone(Color(0xFFFFB8E0)), tone(Color(0xFFE0569E)), tone(Color(0xFF7A2A6A))), c.y - r * .5f, c.y + r * .6f), Offset(c.x - r * 1.05f, c.y - r * .45f), Size(r * 2.1f, r * 1.05f))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFB8E8FF).copy(alpha = .7f)), c - Offset(r * .2f, r * .7f), r * .8f), Offset(c.x - r * .62f, c.y - r * 1.05f), Size(r * 1.24f, r * .95f))
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .26f, -r * .55f); drawCircle(Color.White, r * .16f, e); drawCircle(Color(0xFF2B1A40), r * .09f, e + Offset(0f, r * .03f)); if (angry) drawLine(Color(0xFF2B1A40), e + Offset(-s * r * .2f, -r * .24f), e + Offset(s * r * .12f, -r * .15f), r * .06f, StrokeCap.Round) }
    drawArc(Color(0xFF2B1A40), 20f, 140f, false, c + Offset(-r * .16f, -r * .42f), Size(r * .32f, r * .18f), style = Stroke(r * .05f, cap = StrokeCap.Round))
    for (j in 0..6) drawCircle(if (((t * 5f).toInt() + j) % 3 == 0) Color(0xFFFFE27A) else Color.White, r * .06f, Offset(c.x - r * .8f + j * r * .267f, c.y + r * .22f), alpha = .9f)
    for (j in 0..2) { val a = sin(t * 3f + j) * 8f; rotate(a, c + Offset((j - 1) * r * .5f, r * .5f)) { drawRoundRect(tone(Color(0xFF9A3A7A)), c + Offset((j - 1) * r * .5f - r * .08f, r * .5f), Size(r * .16f, r * .45f), CornerRadius(r * .08f)) } }
}

private fun DrawScope.drawWingGift(g: WingGift, c: Offset, u: Float, age: Float) {
    val col = WingGiftTints[g.ordinal]; val r = u * .42f * (1f + .06f * sin(age * 6f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .55f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .6f), col, lerp(col, Color.Black, .3f)), c - Offset(r * .3f, r * .35f), r * 1.5f), r, c); drawCircle(Color.White, r, c, style = Stroke(u * .05f))
    val p = Path(); val k = r * .5f
    when (g) {
        WingGift.POWER -> for (j in 0..1) { p.rewind(); p.moveTo(c.x - k, c.y + k * .1f + j * k * .7f - k * .35f); p.lineTo(c.x, c.y - k * .6f + j * k * .7f - k * .35f); p.lineTo(c.x + k, c.y + k * .1f + j * k * .7f - k * .35f); drawPath(p, Color.White, style = Stroke(u * .08f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        WingGift.SHIELD -> { p.moveTo(c.x, c.y - k); p.lineTo(c.x + k * .85f, c.y - k * .6f); p.quadraticTo(c.x + k * .8f, c.y + k * .6f, c.x, c.y + k); p.quadraticTo(c.x - k * .8f, c.y + k * .6f, c.x - k * .85f, c.y - k * .6f); p.close(); drawPath(p, Color.White) }
        WingGift.BURST -> { for (i in 0 until 10) { val a = i * .628f - 1.5708f; val d = if (i % 2 == 0) k * 1.05f else k * .45f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, Color.White) }
    }
    drawCircle(Color.White, r * .2f, c - Offset(r * .4f, r * .45f), alpha = .6f)
}

// ==================== COVER AND GUIDE ====================

internal val StarWingCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f, h * .86f) / 5.4f; val path = Path(); val cx = w / 2
    drawWingFoe(WingKind.CRAB, Offset(cx - u * 1.6f, h * .24f), u, 1f, false, 0f, false, path); drawWingFoe(WingKind.BEE, Offset(cx + u * .2f, h * .17f), u, 2f, false, 0f, false, path); drawWingFoe(WingKind.SAUCER, Offset(cx + u * 1.9f, h * .27f), u, 0f, false, 0f, false, path)
    for (i in 0..2) { val y = h * (.62f - i * .13f); drawRoundRect(Color(0xFF7BE7FF).copy(alpha = .4f), Offset(cx - u * .16f, y - u * .4f), Size(u * .32f, u * .8f), CornerRadius(u * .16f)); drawRoundRect(Color.White, Offset(cx - u * .07f, y - u * .28f), Size(u * .14f, u * .56f), CornerRadius(u * .07f)) }
    drawCircle(Color(0xFFFFD84A), u * .12f, Offset(cx + u * .2f, h * .17f)); for (i in 0 until 8) { val a = i * .785f; drawLine(Color(0xFFFFE27A), Offset(cx + u * .2f, h * .17f) + Offset(cos(a), sin(a)) * (u * .5f), Offset(cx + u * .2f, h * .17f) + Offset(cos(a), sin(a)) * (u * .8f), u * .07f, StrokeCap.Round) }
    drawWingShip(Offset(cx, h * .8f), u * 1.05f, -.2f, .3f, 3, 3, 1f, false)
}

private fun DrawScope.wingDemo(t: Float): Float { val u = size.width / Wing.W; drawWingSpace(Look.dark, t * .8f, u, t, Path()); return u }

internal val StarWingGuide = arcadeGuide(
    GuidePage("Drag to fly", "Slide anywhere and the ship follows. It fires by itself, so just steer.", 3.2f) { t, _ ->
        val u = wingDemo(t); val x = 5f + 2.6f * sin(t * 1.96f); val sy = size.height - u * 2.4f; drawWingShip(Offset(x * u, sy), u, cos(t * 1.96f) * .8f, t, 3, 2, 1f, false)
        for (i in 0..4) { val y = sy - u * (1f + ((t * 9f + i * 1.6f) % 8f)); val bx = 5f + 2.6f * sin((t - (sy - y) / u / 19f) * 1.96f); drawRoundRect(Color.White, Offset(bx * u - u * .06f, y), Size(u * .12f, u * .55f), CornerRadius(u * .06f)) }
        drawFinger(Offset(x * u + u * .5f, sy + u * 1.4f), size.width * .16f, 1f, true)
    },
    GuidePage("Dodge the pink shots", "Some critters drop slow, round shots. Slip past them, or let your shield take one.", 3.4f) { t, _ ->
        val u = wingDemo(t); val path = Path(); drawWingFoe(WingKind.CRAB, Offset(size.width / 2, u * 2.2f), u, t, false, 0f, false, path); val sy = size.height - u * 2.4f
        for (i in 0..2) { val q = ((t + i * 1.1f) % 3.3f) / 3.3f; val c = Offset(size.width / 2 + (i - 1) * u * .6f * q * 3f, u * 2.8f + (sy - u * 2.8f) * q); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFF8AD0), Color(0xFFD62A8A)), c, u * .28f), u * .22f, c) }
        val x = 5f + (if ((t % 3.3f) < 1.7f) 2.4f else -2.4f) * easeIn(t % 1.7f, 0f, .6f); drawWingShip(Offset(x * u, sy), u, 0f, t, 2, 1, 1f, false)
    },
    GuidePage("Catch the gifts", "Orange powers up your guns, blue fills the shield, and a gold star bursts every critter.", 3.6f) { t, _ ->
        val u = wingDemo(t); val n = (t / 1.2f).toInt().coerceAtMost(2); val q = (t % 1.2f) / 1.2f; val sy = size.height - u * 2.4f
        if (q < .8f) drawWingGift(WingGift.entries[n], Offset(size.width / 2, u * 2f + (sy - u * 2.6f) * q / .8f), u * 1.3f, t)
        else repeat(10) { val a = it * .628f; drawCircle(WingGiftTints[n], u * .1f, Offset(size.width / 2, sy - u * .5f) + Offset(cos(a), sin(a)) * (u * 3f * (q - .8f) * 5f), alpha = 1f - (q - .8f) * 5f) }
        drawWingShip(Offset(size.width / 2, sy), u, 0f, t, if (n == 1 && q > .8f) 3 else 1, if (n == 0 && q > .8f) 4 else 1, 1f, false)
    },
    GuidePage("Clear every wave", "A big one waits every fifth level. Your shield grows back, and a level is never lost.", 3f) { t, _ ->
        val u = wingDemo(t); drawWingBoss(Offset(size.width / 2 + sin(t) * u * 1.5f, u * 3.2f), u, t, 1f - t / 3f, (t * 6f).toInt() % 4 == 0, t > 1.5f); drawWingShip(Offset(size.width / 2 + sin(t * 1.3f) * u * 2f, size.height - u * 2.4f), u, cos(t * 1.3f) * .5f, t, 3, 3, 1f, false)
        for (i in 0..3) { val y = size.height - u * (3.5f + ((t * 9f + i * 1.7f) % 7f)); drawRoundRect(Color.White, Offset(size.width / 2 + sin(t * 1.3f) * u * 2f - u * .06f, y), Size(u * .12f, u * .55f), CornerRadius(u * .06f)) }
    }
)
