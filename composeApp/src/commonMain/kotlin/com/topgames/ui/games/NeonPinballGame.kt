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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PIN_OWN = "pinball_neon__own"
@Serializable private data class PinOwn(val slow: Boolean = false)

/** Each table's own colours: rails, a second colour for rubbers and lamps, and a third for bumper caps. */
private class PinTheme(val rail: Color, val accent: Color, val cap: Color, val dayTop: Color, val dayFoot: Color, val nightTop: Color, val nightFoot: Color)
private val PinThemes = listOf(
    PinTheme(Color(0xFF39D9FF), Color(0xFFFF5FB8), Color(0xFFFFD84A), Color(0xFFE6F0FF), Color(0xFFF7DDF2), Color(0xFF0B0E30), Color(0xFF261046)),
    PinTheme(Color(0xFF3FE0B0), Color(0xFFB8F24A), Color(0xFF5AB8FF), Color(0xFFE2FAF2), Color(0xFFD8EEFF), Color(0xFF04202A), Color(0xFF0C2E3E)),
    PinTheme(Color(0xFFFF8A3C), Color(0xFFFF4F86), Color(0xFFFFE07A), Color(0xFFFFF0E0), Color(0xFFFFDCE4), Color(0xFF2A0A1A), Color(0xFF3E1020))
)

private class PinView {
    val motes = Motes(260); var time = 0f; var shake = 0f; var flash = 0f
    val bump = FloatArray(4); val sling = FloatArray(2); val lane = FloatArray(3); var scoop = 0f; var ramp = 0f
    var keyL = false; var keyR = false; var keyPull = false; var touchL = false; var touchR = false; var touchAny = false
    val pops = ArrayList<Triple<Offset, String, Float>>()
    fun step(dt: Float) { time += dt; motes.step(dt); shake = max(0f, shake - dt * 3f); flash = max(0f, flash - dt * 2f); scoop = max(0f, scoop - dt * 2f); ramp = max(0f, ramp - dt * .8f)
        for (i in bump.indices) bump[i] = max(0f, bump[i] - dt * 5f); for (i in sling.indices) sling[i] = max(0f, sling[i] - dt * 5f); for (i in lane.indices) lane[i] = max(0f, lane[i] - dt * 2f)
        for (i in pops.indices) pops[i] = pops[i].copy(third = pops[i].third + dt); pops.removeAll { it.third > 1f } }
}

@Composable
internal fun NeonPinballGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NeonPinballBoard(game, state, store, endless) }
}

@Composable
private fun NeonPinballBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<PinState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(PinRun(saved ?: Pin.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(PIN_OWN), PinOwn.serializer()) ?: PinOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { PinView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.score) }
    var ballNo by remember(session) { mutableIntStateOf(run.ball) }; var left by remember(session) { mutableIntStateOf(run.left) }; var extra by remember(session) { mutableIntStateOf(run.extra) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; ballNo; left; run.toState() }
    fun shout(s: String, ms: Long = 1200) { scope.launch { cheer = s; pinWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: PinOwn) { own = o; store.saveGameJson(PIN_OWN, session, GameSaveJson.encodeToString(PinOwn.serializer(), o)) }
    fun sparks(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) { val r = view.motes.rng; repeat(n) { val a = r.nextFloat() * 6.283f; val v = power * (.3f + r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v, .04f + .04f * r.nextFloat(), .3f + .35f * r.nextFloat(), colors[r.nextInt(colors.size)], 4f) } }
    fun pop(x: Float, y: Float, w: String) { if (view.pops.size < 8) view.pops += Triple(Offset(x, y), w, 0f) }
    fun load(s: PinState) { run = PinRun(s); score = s.score; ballNo = s.ball; left = s.left; extra = s.extra; finished = false; view.motes.clear(); view.pops.clear(); clock.pause() }
    val theme = PinThemes[run.table.id]

    fun react() {
        for (e in run.events) when (e.event) {
            PinEvent.FLIP -> { store.playClip("pin_flip.wav", if (e.tag == 0) 0 else 1, .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            PinEvent.BUMP -> { if (view.bump[e.tag] < .5f) { store.playClip("pin_bump.wav", listOf(0, 4, 7, 12)[e.tag], .45f); sparks(e.x, e.y, 8, listOf(theme.cap, Color.White, theme.accent), 3f); pop(e.x, e.y - .7f, if (run.multiball) "+200" else "+100") }; view.bump[e.tag] = 1f }
            PinEvent.SLING -> { view.sling[e.tag] = 1f; store.playClip("pin_sling.wav", 0, .4f) }
            PinEvent.DROP -> { store.playClip("pin_drop.wav", e.tag, .45f); sparks(e.x, e.y, 6, listOf(theme.accent, Color.White), 2f); pop(e.x, e.y, "+250") }
            PinEvent.BANK -> { store.playClip("pin_bank.wav", 0, .5f); shout("Bank down! +${grouped(2000 * min(5, e.count))}") }
            PinEvent.LOCK -> shout("Lock is lit", 1300)
            PinEvent.LANE -> { view.lane[e.tag] = 1f; store.playClip("pin_lane.wav", e.tag * 2, .35f) }
            PinEvent.LANES -> { store.playClip("pin_bank.wav", 5, .5f); shout("Bonus ×${e.count}") }
            PinEvent.ORBIT -> { store.playClip("pin_lane.wav", 7, .4f); pop(e.x + .6f, e.y, "+500") }
            PinEvent.SCOOP -> { view.scoop = 1f; store.playClip("pin_scoop.wav", 0, .5f); pop(e.x, e.y - .6f, "+1,000") }
            PinEvent.KICK -> store.playClip("pin_sling.wav", -5, .35f)
            PinEvent.MULTI -> { view.flash = 1f; store.playClip("pin_multi.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Multiball!", 1600) }
            PinEvent.LAUNCH -> store.playClip("pin_launch.wav", 0, .3f + .4f * e.count / 100f)
            PinEvent.SAVED -> { store.playClip("jet_pickup.wav", 0, .5f); shout("Ball saved!") }
            PinEvent.DRAIN -> { store.playClip("pin_drain.wav", 0, .5f); view.shake = .5f }
            PinEvent.BONUS -> if (!finished) shout("Bonus ${grouped(e.count)}", 1300)
            PinEvent.EXTRA -> { extra = run.extra; shout("Extra ball", 1400) }
            PinEvent.LIFE -> { left = run.left; store.playClip("jet_pickup.wav", 3, .5f); shout("Extra ball!") }
            PinEvent.NEW_BALL -> { ballNo = run.ball; left = run.left; store.playClip("rock_wave.wav", 0, .35f); if (e.count > 1) shout(if (!endless && run.extra > 0) "Extra ball" else "Ball ${e.count}", 1000) }
            PinEvent.RAMP -> { view.ramp = 1f; store.playClip("pin_launch.wav", 7, .45f); val sup = e.count % 3 == 0; pop(e.x, e.y - .5f, if (sup) "+2,500" else "+750")
                if (sup) { store.playClip("pin_bank.wav", 7, .5f); shout("Super ramp! +2,500", 1300); view.flash = .5f } }
            PinEvent.RAMP_OUT -> { store.playClip("pin_tock.wav", -3, .3f); sparks(e.x, e.y, 6, listOf(theme.rail, Color.White), 2f) }
            PinEvent.NUDGE -> store.playClip("pin_sling.wav", -8, .2f)
            PinEvent.WALL -> store.playClip("pin_tock.wav", 0, min(.35f, .08f + e.count * .012f))
            PinEvent.CLEAR -> { finished = true; view.flash = .8f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Goal reached!", 1500)
                val s = run.toState(); scope.launch { pinWait(1600); store.recordVaultWin(game, s.score, "Goal reached!", Pin.stars(s.ball, s.extra)) } }
            PinEvent.OVER -> { finished = true; val p = run.score; store.updateVaultBestScore(game, p); scope.launch { pinWait(1200); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Game over", "${grouped(p)} points on ${run.table.name}." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
        if (run.score != score) score = run.score
    }
    fun sync() { val l = view.keyL || view.touchL; val r = view.keyR || view.touchR; if (finished) { run.press(0, false); run.press(1, false); run.pulling = false; return }
        if (l != run.holdLeft) run.press(0, l); if (r != run.holdRight) run.press(1, r); run.pulling = view.keyPull || (view.touchAny && run.onPlunger) }
    clock.pace = if (own.slow) .75f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }, onPause = { view.keyL = false; view.keyR = false; view.keyPull = false; view.touchL = false; view.touchR = false; view.touchAny = false; sync() }) { sync(); run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; true } }

    GameTable(ratio = { Pin.W / Pin.H },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) run.table.name else "${run.table.name}  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) min(1f, score / best.toFloat()) else null, "$left", if (left == 1) "ball" else "balls", low = left <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Score ${grouped(run.goal)} points", grouped(score), min(1f, score / run.goal.toFloat()), if (extra > 0) "+$extra" else "$ballNo", if (extra > 0) "extra" else "ball", low = extra > 0) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(Pin.new(level, endless, Random.nextInt(1, 1_000_000))) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) {
                in LeftKeys, Key.Z, Key.ShiftLeft -> { if (d) clock.go(); view.keyL = d; sync(); true }
                in RightKeys, Key.M, Key.Slash, Key.ShiftRight -> { if (d) clock.go(); view.keyR = d; sync(); true }
                Key.Spacebar, Key.Enter, Key.DirectionDown, Key.S -> { if (d) clock.go(); view.keyPull = d; sync(); true }
                else -> false } }
            .semantics { contentDescription = "Pinball table ${run.table.name}. Touch the left or right half to flip that flipper. With a ball on the plunger, hold and let go to launch. Score $score" }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); var l = false; var r = false; var any = false
                for (c in e.changes) { if (c.pressed) { any = true; if (c.position.x < size.width / 2) l = true else r = true }; if (c.changedToDown() && !finished) clock.go(); c.consume() }
                view.touchL = l; view.touchR = r; view.touchAny = any; sync() } } }
        ) {
            val tid = run.table.id
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { val u = size.width / Pin.W; drawPinTable(Pin.table(tid), PinThemes[tid], u, dark, ink) }
            Canvas(Modifier.fillMaxSize()) { clock.frame; val u = size.width / Pin.W; drawPinScene(run, view, clock, PinThemes[run.table.id], u, dark, ink) }
            StartCard(clock, "Hold, then let go", "Touch left or right to flip", show = !finished, at = BiasAlignment(0f, .05f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** Draws a rail along [s] as a lit tube: a soft glow at night, a glossy plastic tube by day. */
private fun DrawScope.pinRail(a: Offset, b: Offset, w: Float, c: Color, dark: Boolean) {
    if (dark) { drawLine(c, a, b, w * 3.2f, StrokeCap.Round, alpha = .14f); drawLine(c, a, b, w * 1.8f, StrokeCap.Round, alpha = .3f); drawLine(c, a, b, w, StrokeCap.Round); drawLine(Color.White, a, b, w * .35f, StrokeCap.Round, alpha = .8f) }
    else { drawLine(Color.Black, a + Offset(0f, w * .5f), b + Offset(0f, w * .5f), w * 1.1f, StrokeCap.Round, alpha = .15f); drawLine(lerp(c, Color.Black, .15f), a, b, w * 1.15f, StrokeCap.Round); drawLine(c, a, b, w * .85f, StrokeCap.Round); drawLine(Color.White, a - Offset(w * .12f, w * .14f), b - Offset(w * .12f, w * .14f), w * .28f, StrokeCap.Round, alpha = .7f) }
}

/** The fixed parts of a table, drawn once: playfield, artwork, rails, slingshots, bumper bases, the scoop and the apron. */
private fun DrawScope.drawPinTable(t: PinTable, th: PinTheme, u: Float, dark: Boolean, ink: TextMeasurer) {
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    drawRect(Brush.verticalGradient(if (dark) listOf(th.nightTop, th.nightFoot) else listOf(th.dayTop, th.dayFoot)))
    // Painted playfield: a broad sheen of light across the glass, big soft colour fields, and stripes that lead down to the flippers.
    drawCircle(SafeBrush.radialGradient(listOf(th.rail.copy(alpha = if (dark) .16f else .2f), Color.Transparent), o(2.4f, 4.6f), u * 5f), u * 5f, o(2.4f, 4.6f))
    drawCircle(SafeBrush.radialGradient(listOf(th.accent.copy(alpha = if (dark) .16f else .18f), Color.Transparent), o(7.2f, 11.5f), u * 5f), u * 5f, o(7.2f, 11.5f))
    for (sgn in listOf(-1f, 1f)) for (k in 0..2) { val p = Path(); val x0 = 4.625f + sgn * (1.4f + k * .55f); p.moveTo(x0 * u, 11.4f * u); p.lineTo((x0 + sgn * .3f) * u, 11.4f * u); p.lineTo((4.625f + sgn * (.25f + k * .5f)) * u, 15.6f * u); p.lineTo((4.625f + sgn * (.05f + k * .5f)) * u, 15.6f * u); p.close()
        drawPath(p, if (k == 1) th.accent else th.rail, alpha = if (dark) .1f else .12f) }
    // Artwork under the glass: soft rings round the bumpers, a big emblem in the middle, sparkles.
    val mid = o(4.625f, 10.4f)
    for (i in 0 until 4) drawCircle(th.rail, u * (1.2f + i * .7f), mid, alpha = if (dark) .1f else .14f, style = Stroke(u * .05f))
    when (t.id) {
        0 -> { val p = Path(); for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val r = if (i % 2 == 0) 1.3f else .55f; val q = mid + Offset(cos(a), sin(a)) * (r * u); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
            drawPath(p, th.accent, alpha = if (dark) .22f else .25f); drawPath(p, th.accent, alpha = .5f, style = Stroke(u * .04f)) }
        1 -> for (k in 0..2) { val p = Path(); for (i in 0..20) { val x = 2.6f + i * .2f; val q = o(x, 9.8f + k * .5f + .18f * sin(x * 3f)); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, th.accent, alpha = .45f, style = Stroke(u * .08f, cap = StrokeCap.Round)) }
        else -> { val p = Path(); p.moveTo(mid.x, mid.y - u * 1.4f); p.cubicTo(mid.x + u * 1.2f, mid.y - u * .2f, mid.x + u * .8f, mid.y + u * 1f, mid.x, mid.y + u * 1.1f); p.cubicTo(mid.x - u * .8f, mid.y + u * 1f, mid.x - u * 1.2f, mid.y - u * .2f, mid.x, mid.y - u * 1.4f); p.close()
            drawPath(p, th.accent, alpha = if (dark) .22f else .25f); drawPath(p, th.cap, alpha = .5f, style = Stroke(u * .04f)) }
    }
    for (i in 0 until 36) { val c = o(.5f + 8.2f * scatter(i, 81), 1f + 15f * scatter(i, 82)); drawCircle(if (dark) Color.White else th.rail, u * (.02f + .03f * scatter(i, 83)), c, alpha = .5f) }
    // The ramp's shadow on the playfield.
    translate(u * .16f, u * .26f) { drawPath(pinRampPath(t, u), Color.Black, alpha = if (dark) .3f else .12f, style = Stroke(u * .74f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    // Glass edge: the playfield darkens a touch toward its sides.
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = if (dark) .3f else .08f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = if (dark) .3f else .08f))))
    boardWords(ink, t.name.uppercase(), o(4.625f, 12.3f), u * .42f / density, th.rail.copy(alpha = if (dark) .55f else .6f), FontWeight.Black)
    // Shooter lane floor.
    drawRect(Color.Black, o(8.95f, 6.6f), Size(.75f * u, 12f * u), alpha = if (dark) .3f else .08f)
    // Bumper bases and the scoop.
    for (b in t.rounds) if (b.kind == 1) { drawCircle(Color.Black, b.r * 1.25f * u, o(b.x, b.y + .12f), alpha = .2f); drawCircle(th.rail, b.r * 1.2f * u, o(b.x, b.y), alpha = if (dark) .35f else .5f) }
    val sc = t.scoop; drawCircle(Color.Black, sc.r * 1.1f * u, o(sc.x, sc.y), alpha = .7f); drawCircle(th.rail, sc.r * 1.3f * u, o(sc.x, sc.y), style = Stroke(u * .07f), alpha = .8f)
    // Slingshots: a coloured body with a rubber along the kicking face.
    for (sgn in listOf(1f, -1f)) { val x = { v: Float -> if (sgn > 0) v else 9.25f - v }; val p = Path(); p.moveTo(x(1.65f) * u, 12.4f * u); p.lineTo(x(1.65f) * u, 13.7f * u); p.lineTo(x(2.35f) * u, 14.35f * u); p.close()
        drawPath(p, Brush.verticalGradient(listOf(th.accent, lerp(th.accent, Color.Black, .3f)), 12.4f * u, 14.35f * u)) }
    for (s in t.segs) if (s.kind == 0 || s.kind == 1) pinRail(o(s.ax, s.ay), o(s.bx, s.by), u * (if (s.kind == 1) .13f else .15f), if (s.kind == 1) Color.White else th.rail, dark)
    for (s in t.segs) if (s.kind == 2) drawLine(if (dark) Color.White else Color(0xFF8A8A9A), o(s.ax, s.ay), o(s.bx, s.by), u * .07f, StrokeCap.Round, alpha = .7f)
    for (b in t.rounds) if (b.kind == 0) { drawCircle(Color.White, b.r * 1.6f * u, o(b.x, b.y)); drawCircle(th.rail, b.r * 1.6f * u, o(b.x, b.y), style = Stroke(u * .03f)) }
    // Flipper pivots' little lanes and the apron over the drain.
    val ap = Path(); ap.moveTo(0f, 17.55f * u); ap.lineTo(3.2f * u, 17.55f * u); ap.quadraticTo(4.625f * u, 17.25f * u, 6.05f * u, 17.55f * u); ap.lineTo(8.95f * u, 17.55f * u); ap.lineTo(8.95f * u, size.height); ap.lineTo(0f, size.height); ap.close()
    drawPath(ap, Brush.verticalGradient(if (dark) listOf(Color(0xFF2A2350), Color(0xFF15102E)) else listOf(Color(0xFFFFF8EE), Color(0xFFEADFD0)), 17.2f * u, size.height))
    drawPath(ap, th.rail, style = Stroke(u * .05f), alpha = .8f)
}

private fun DrawScope.drawPinFlipper(side: Int, up: Float, th: PinTheme, u: Float, dark: Boolean) {
    val px = if (side == 0) Pin.LX else Pin.RX; val (tx, ty) = Pin.flipperTip(side, up); val a = Offset(px * u, Pin.FY * u); val b = Offset(tx * u, ty * u)
    val dir = (b - a) / (b - a).getDistance(); val nrm = Offset(-dir.y, dir.x); val r0 = Pin.FR * u; val r1 = Pin.FR * .7f * u
    val p = Path(); p.moveTo((a + nrm * r0).x, (a + nrm * r0).y); p.lineTo((b + nrm * r1).x, (b + nrm * r1).y); p.lineTo((b - nrm * r1).x, (b - nrm * r1).y); p.lineTo((a - nrm * r0).x, (a - nrm * r0).y); p.close()
    translate(0f, u * .1f) { drawPath(p, Color.Black, alpha = .25f); drawCircle(Color.Black, r0, a, alpha = .25f); drawCircle(Color.Black, r1, b, alpha = .25f) }
    val body = if (dark) Color(0xFFF2F4FF) else Color.White
    drawPath(p, body); drawCircle(body, r0, a); drawCircle(body, r1, b)
    // The coloured rubber ring.
    drawPath(p, th.accent, style = Stroke(u * .06f, join = StrokeJoin.Round)); drawCircle(th.accent, r1, b, style = Stroke(u * .06f)); drawCircle(th.accent, r0, a, style = Stroke(u * .06f))
    drawCircle(th.rail, r0 * .45f, a)
}

/** A chrome ball: sky above its horizon and the table below it reflected in the steel, a dark rim, and a hot highlight. [lift] raises it on the ramp. */
private fun DrawScope.drawPinBall(c: Offset, u: Float, dark: Boolean, th: PinTheme = PinThemes[0], lift: Float = 0f) {
    val r = Pin.R * u * (1f + .16f * lift)
    drawCircle(Color.Black, r * (1f + .1f * lift), c + Offset(r * (.25f + .9f * lift), r * (.35f + 1.3f * lift)), alpha = .28f - .1f * lift)
    if (dark) drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent), c, r * 1.9f), r * 1.9f, c)
    val floor = lerp(if (dark) th.nightFoot else th.dayFoot, th.rail, .35f)
    drawCircle(Brush.verticalGradient(0f to Color(0xFFFDFEFF), .38f to Color(0xFFC4CCDC), .5f to Color(0xFF4A5064), .56f to lerp(Color(0xFF2E3242), floor, .35f), 1f to lerp(Color(0xFFB8C0D0), floor, .55f), startY = c.y - r, endY = c.y + r), r, c)
    // A coloured streak of the table's lights in the steel, and the curve darkening toward the rim.
    drawArc(th.accent, 200f, 50f, false, c - Offset(r * .72f, r * .72f), Size(r * 1.44f, r * 1.44f), alpha = .55f, style = Stroke(r * .14f, cap = StrokeCap.Round))
    drawCircle(SafeBrush.radialGradient(.55f to Color.Transparent, 1f to Color(0xFF10131E).copy(alpha = .6f), center = c, radius = r), r, c)
    drawOval(Color.White, Offset(c.x - r * .58f, c.y - r * .66f), Size(r * .52f, r * .34f), alpha = .95f)
    drawCircle(Color.White, r * .09f, c + Offset(r * .42f, r * .4f), alpha = .7f)
}

/** The ramp's centre line, smoothed through its points. */
private fun pinRampPath(t: PinTable, u: Float): Path {
    val p = Path(); val q = t.ramp; p.moveTo(q[0].first * u, q[0].second * u)
    for (i in 1 until q.size - 1) { val m = ((q[i].first + q[i + 1].first) / 2) to ((q[i].second + q[i + 1].second) / 2); p.quadraticTo(q[i].first * u, q[i].second * u, m.first * u, m.second * u) }
    p.lineTo(q.last().first * u, q.last().second * u); return p
}

/** The ramp: a raised lane of tinted plastic between chrome rails, its entry plate, and lights that chase up it. */
private fun DrawScope.drawPinRamp(t: PinTable, th: PinTheme, u: Float, dark: Boolean, time: Float, lit: Float) {
    val p = pinRampPath(t, u); val cap = StrokeCap.Round; val join = StrokeJoin.Round
    drawPath(p, if (dark) Color(0xFF8A93A8) else Color(0xFF6A7088), style = Stroke(u * .74f, cap = cap, join = join))
    drawPath(p, Color(0xFFE8EDF8), style = Stroke(u * .64f, cap = cap, join = join))
    val bed = lerp(if (dark) th.nightTop else th.dayTop, th.accent, if (dark) .35f else .5f)
    drawPath(p, bed, alpha = .93f, style = Stroke(u * .52f, cap = cap, join = join))
    drawPath(p, Color.White, alpha = if (dark) .12f else .3f, style = Stroke(u * .16f, cap = cap, join = join))
    if (lit > 0f) drawPath(p, th.accent, alpha = .45f * lit, style = Stroke(u * .52f, cap = cap, join = join))
    // Chasing lights along the lane.
    val n = 16; val head = (time * 1.6f) % 1f
    for (i in 1 until n) { val k = i / n.toFloat(); val (x, y) = t.rampAt(k); val (x2, y2) = t.rampAt(k + .01f); val a = atan2(y2 - y, x2 - x)
        val near = 1f - min(1f, (((head - k) % 1f + 1f) % 1f) * 5f); val on = max(.18f, max(near, lit))
        val c = Offset(x * u, y * u); val f = Offset(cos(a), sin(a)) * (u * .11f); val nn = Offset(-f.y, f.x)
        val cp = Path(); cp.moveTo((c + f).x, (c + f).y); cp.lineTo((c - f + nn).x, (c - f + nn).y); cp.lineTo((c - f * .3f).x, (c - f * .3f).y); cp.lineTo((c - f - nn).x, (c - f - nn).y); cp.close()
        drawPath(cp, if (dark) lerp(th.cap, Color.White, .3f) else Color.White, alpha = on) }
    // The entry plate.
    val m = Offset(t.ramp[0].first * u, t.ramp[0].second * u)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF4F6FC), Color(0xFF7A8296)), m.y + u * .1f, m.y + u * .42f), m + Offset(-u * .42f, u * .1f), Size(u * .84f, u * .32f), CornerRadius(u * .1f))
    drawRoundRect(Color(0xFF3A3F52), m + Offset(-u * .42f, u * .1f), Size(u * .84f, u * .32f), CornerRadius(u * .1f), alpha = .6f, style = Stroke(u * .025f))
}

/** A lamp set into the playfield: dark glass when off, lit colour with a hot centre and a glow when on. */
private fun DrawScope.pinInsert(p: Path, c: Offset, s: Float, col: Color, on: Float, dark: Boolean) {
    if (on > .05f) drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .5f * on), Color.Transparent), c, s * 1.6f), s * 1.6f, c)
    drawPath(p, lerp(col, Color.Black, if (dark) .55f else .2f), alpha = if (dark) .6f else .4f)
    if (on > .05f) { drawPath(p, col, alpha = on); drawPath(p, SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .75f * on), Color.Transparent), c, s * .7f)) }
    drawPath(p, Color.White, alpha = if (dark) .3f else .55f, style = Stroke(s * .08f, join = StrokeJoin.Round))
}

private fun DrawScope.pinArrow(c: Offset, dir: Float, s: Float, col: Color, on: Float, dark: Boolean) {
    val f = Offset(cos(dir), sin(dir)) * s; val n = Offset(-f.y, f.x); val p = Path()
    val tip = c + f * .6f; val l = c - f * .45f + n * .55f; val notch = c - f * .1f; val rr = c - f * .45f - n * .55f
    p.moveTo(tip.x, tip.y); p.lineTo(l.x, l.y); p.lineTo(notch.x, notch.y); p.lineTo(rr.x, rr.y); p.close()
    pinInsert(p, c, s, col, on, dark)
}

private fun DrawScope.pinLamp(c: Offset, s: Float, col: Color, on: Float, dark: Boolean) { val p = Path(); p.addOval(androidx.compose.ui.geometry.Rect(c, s)); pinInsert(p, c, s, col, on, dark) }

private fun DrawScope.drawPinScene(r: PinRun, v: PinView, clock: GameClock, th: PinTheme, u: Float, dark: Boolean, ink: TextMeasurer) {
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    val t = v.time; val k = if (clock.waiting) 1f else clock.blend; val tb = r.table
    val sh = if (v.shake > 0f) Offset(0f, sin(t * 60f) * v.shake * u * .06f) else Offset.Zero
    translate(sh.x, sh.y) {
        // Inserts: arrows up into the ramp and the scoop, a lamp in front of each drop target, and a ring of lamps round the centre.
        val chase = (t * 5f).toInt()
        val mouth = tb.ramp[0]; val superNext = r.ramps % 3 == 2
        for (i in 0..2) pinArrow(o(mouth.first, mouth.second + .78f + i * .44f), -PI.toFloat() / 2, u * .34f, if (superNext) th.cap else th.rail, if (superNext) (if ((chase + i) % 3 == 0) 1f else .55f) else if ((chase / 2 + i) % 3 == 2) .8f else .1f, dark)
        val sc = tb.scoop
        for (i in 0..1) pinArrow(o(sc.x, sc.y + 1.05f + i * .42f), -PI.toFloat() / 2, u * .3f, th.accent, if (r.lockLit) (if ((chase + i) % 2 == 0) 1f else .4f) else .08f, dark)
        for (s in tb.segs) if (s.kind == 3) { val mx = (s.ax + s.bx) / 2; val my = (s.ay + s.by) / 2; var nx = -(s.by - s.ay); var ny = s.bx - s.ax; val l = hypot(nx, ny); nx /= l; ny /= l
            if ((4.625f - mx) * nx + (10.5f - my) * ny < 0f) { nx = -nx; ny = -ny }
            pinLamp(o(mx + nx * .5f, my + ny * .5f), u * .12f, th.cap, if ((r.drops shr s.tag) and 1 == 1) 1f else .06f, dark) }
        for (j in 0 until 14) { val a = -PI.toFloat() / 2 + j * 2 * PI.toFloat() / 14; val x = 4.625f + cos(a) * 1.5f; val y = 10.45f + sin(a) * 1.5f
            if (tb.segs.any { it.kind == 3 && hypot((it.ax + it.bx) / 2 - x, (it.ay + it.by) / 2 - y) < .5f }) continue
            val on = if (r.multiball) (if ((chase + j) % 3 == 0) 1f else .3f) else if (r.saver > 0f) .45f + .3f * sin(t * 4f + j) else if ((chase / 2) % 14 == j) .7f else .1f
            pinLamp(o(x, y), u * .1f, if (j % 2 == 0) th.rail else th.accent, on, dark) }
        // Lamps: top lanes, the bonus multiplier, the lock at the scoop and the ball saver.
        for (zn in tb.zones) when (zn.kind) {
            0 -> { val lit = (r.lanes shr zn.tag) and 1 == 1; val c = o(zn.x, zn.y + .1f)
                if (lit) drawCircle(SafeBrush.radialGradient(listOf(th.cap.copy(alpha = .7f), Color.Transparent), c, u * .7f), u * .7f, c)
                drawCircle(if (lit) th.cap else th.cap.copy(alpha = .25f), u * .2f, c); drawCircle(Color.White, u * .2f, c, alpha = if (lit) .9f else .4f, style = Stroke(u * .03f))
                if (v.lane[zn.tag] > 0f) drawCircle(Color.White, u * (.2f + .5f * (1f - v.lane[zn.tag])), c, alpha = v.lane[zn.tag], style = Stroke(u * .04f)) }
            2 -> { val c = o(zn.x, zn.y); val glow = if (r.lockLit) .55f + .45f * sin(t * 6f) else 0f
                if (glow > 0f) { drawCircle(SafeBrush.radialGradient(listOf(th.accent.copy(alpha = .8f * glow), Color.Transparent), c, u * 1.1f), u * 1.1f, c); boardWords(ink, "LOCK", c + Offset(0f, u * .75f), u * .2f / density, th.accent, alpha = glow) }
                if (v.scoop > 0f) drawCircle(Color.White, u * (.4f + .6f * (1f - v.scoop)), c, alpha = v.scoop, style = Stroke(u * .05f)) }
            else -> {}
        }
        for (m in 2..5) { val c = o(4.625f + (m - 3.5f) * .75f, 14.2f); val lit = r.mult >= m
            drawRoundRect(if (lit) th.cap else th.cap.copy(alpha = .2f), c - Offset(u * .3f, u * .2f), Size(u * .6f, u * .4f), CornerRadius(u * .2f))
            boardWords(ink, "×$m", c, u * .2f / density, if (lit) Color(0xFF3A2A10) else Color.White.copy(alpha = .6f)) }
        if (r.saver > 0f) { val on = r.saver > 2f || sin(t * 20f) > 0f; val c = o(4.625f, 16.85f); drawRoundRect(if (on) Color(0xFF7DF9B0) else Color(0xFF7DF9B0).copy(alpha = .3f), c - Offset(u * .45f, u * .16f), Size(u * .9f, u * .32f), CornerRadius(u * .16f))
            boardWords(ink, "SAVE", c, u * .17f / density, Color(0xFF0E3A26)) }
        // Drop targets: upright and lit, or dropped flat.
        for (s in tb.segs) if (s.kind == 3) { val down = (r.drops shr s.tag) and 1 == 1; val a = o(s.ax, s.ay); val b = o(s.bx, s.by); val m = (a + b) / 2f; val d = (b - a) * .44f
            if (down) drawLine(th.accent, m - d, m + d, u * .08f, StrokeCap.Round, alpha = .4f)
            else { drawLine(Color.Black, m - d + Offset(0f, u * .1f), m + d + Offset(0f, u * .1f), u * .3f, StrokeCap.Round, alpha = .3f); drawLine(lerp(th.accent, Color.Black, .3f), m - d, m + d, u * .3f, StrokeCap.Round)
                drawLine(th.accent, m - d, m + d, u * .22f, StrokeCap.Round); drawLine(Color.White, m - d * .8f, m + d * .8f, u * .07f, StrokeCap.Round, alpha = .85f) } }
        // Bumper caps, which jump and flash when struck.
        for (b in tb.rounds) if (b.kind == 1) { val f = v.bump[b.tag]; val c = o(b.x, b.y); val rr = b.r * u * (1f + .12f * f)
            if (f > 0f || dark) drawCircle(SafeBrush.radialGradient(listOf(th.cap.copy(alpha = .3f + .5f * f), Color.Transparent), c, rr * 2.2f), rr * 2.2f, c)
            drawCircle(SafeBrush.radialGradient(listOf(Color.White, th.cap, lerp(th.cap, th.accent, .6f)), c - Offset(rr * .3f, rr * .3f), rr * 1.3f), rr * .82f, c)
            drawCircle(th.accent, rr * .82f, c, style = Stroke(u * .06f)); drawCircle(Color.White, rr * .3f, c - Offset(rr * .22f, rr * .25f), alpha = .8f)
            for (i in 0 until 6) { val a = i * PI.toFloat() / 3 + t * .5f; drawCircle(if ((i + (t * 4f).toInt()) % 2 == 0 || f > 0f) Color.White else th.accent, u * .045f, c + Offset(cos(a), sin(a)) * (rr * .95f)) } }
        for (i in 0..1) if (v.sling[i] > 0f) { val x0 = if (i == 0) 1.65f else 9.25f - 1.65f; val x1 = if (i == 0) 2.35f else 9.25f - 2.35f; drawLine(Color.White, o(x0, 12.4f), o(x1, 14.35f), u * .3f, StrokeCap.Round, alpha = .5f * v.sling[i]) }
        // The plunger.
        val tip = Pin.TIP_Y + r.pull * .8f; val pl = o(Pin.LANE_X, tip)
        for (i in 0 until 6) { val y = tip + .05f + i * (18f - tip) / 6f; drawLine(Color(0xFFB8BED0), o(9.05f, y), o(9.6f, y + .08f), u * .05f, StrokeCap.Round) }
        drawRoundRect(Brush.verticalGradient(listOf(th.accent, lerp(th.accent, Color.Black, .35f)), pl.y, pl.y + u * .3f), pl - Offset(u * .3f, 0f), Size(u * .6f, u * .26f), CornerRadius(u * .1f))
        // Balls, with a short trail when fast.
        val now = r.balls; val was = r.was
        for ((i, b) in now.withIndex()) { val p = was.getOrNull(i); val x = if (p != null && now.size == was.size) p.x + (b.x - p.x) * k else b.x; val y = if (p != null && now.size == was.size) p.y + (b.y - p.y) * k else b.y
            val sp = hypot(b.vx, b.vy); if (sp > 9f) for (j in 1..3) drawCircle(if (dark) th.rail else Color.White, Pin.R * u * (1f - j * .2f), o(x - b.vx * .012f * j, y - b.vy * .012f * j), alpha = .18f * (4 - j) / 3f)
            if (b.hold > 0f) continue
            drawPinBall(o(x, y), u, dark, th) }
        // The ramp over the table, and any ball riding up it.
        drawPinRamp(tb, th, u, dark, t, v.ramp)
        for ((i, b) in now.withIndex()) { if (b.ramp == 0 || b.hold <= 0f) continue; val p = was.getOrNull(i); val hd = if (p != null && p.ramp > 0 && now.size == was.size) p.hold + (b.hold - p.hold) * k else b.hold
            val q = (1f - hd / tb.rampTime).coerceIn(0f, 1f); val (x, y) = tb.rampAt(q); drawPinBall(o(x, y), u, dark, th, lift = sin(q * PI.toFloat()).coerceAtLeast(.25f)) }
        drawPinFlipper(0, r.leftUp, th, u, dark); drawPinFlipper(1, r.rightUp, th, u, dark)
        v.motes.each { m -> drawCircle(m.color, m.r * u * (1f - .5f * m.k), o(m.x, m.y), alpha = 1f - m.k) }
        for ((p, w, age) in v.pops) { val grow = if (age < .15f) .5f + age / .15f * .65f else 1.15f - kotlin.math.min(.15f, age - .15f); val rise = 1f - (1f - kotlin.math.min(1f, age)).let { it * it }
            boardWords(ink, w, o(p.x, p.y - .2f - rise * 1f), 14f * grow, Color.White, shadow = true, outline = Color(0xD0160C26), alpha = ((1f - age) * 1.6f).coerceIn(0f, 1f)) }
        if (r.onPlunger && r.pull > 0f) { val c = o(Pin.LANE_X, 15.6f); drawRoundRect(Color.Black, c - Offset(u * .12f, u * 1.2f), Size(u * .24f, u * 1.2f), CornerRadius(u * .12f), alpha = .3f); drawRoundRect(th.cap, c - Offset(u * .12f, u * 1.2f * r.pull), Size(u * .24f, u * 1.2f * r.pull), CornerRadius(u * .12f)) }
    }
    if (v.flash > 0f) drawRect(th.accent, alpha = v.flash * .2f)
}

// ==================== COVER AND GUIDE ====================

/** A corner of the table for the guide pages, scaled so [units] across fill the page. */
private fun DrawScope.pinDemo(x0: Float, y0: Float, units: Float, block: DrawScope.(u: Float) -> Unit) {
    val u = size.width / units; val th = PinThemes[0]
    clipRect { translate(-x0 * u, -y0 * u) { drawRect(Brush.verticalGradient(if (Look.dark) listOf(th.nightTop, th.nightFoot) else listOf(th.dayTop, th.dayFoot)), Offset(x0 * u, y0 * u), Size(size.width, size.height))
        for (s in Pin.table(0).segs) if (s.kind != 3) pinRail(Offset(s.ax * u, s.ay * u), Offset(s.bx * u, s.by * u), u * .15f, if (s.kind == 1) Color.White else th.rail, Look.dark)
        block(u) } }
}

internal val NeonPinballCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2; val th = PinThemes[0]; val dark = Look.dark
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(bh * .12f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) { translate(x0, y0) {
        val u = bh / 5f
        drawRect(Brush.verticalGradient(if (dark) listOf(th.nightTop, th.nightFoot) else listOf(th.dayTop, th.dayFoot)), size = Size(bw, bh))
        // Glowing rails: the dome over the top and the two guides that lead down to the flippers.
        val rails = listOf(listOf(Offset(bw * .06f, bh * .5f), Offset(bw * .2f - u * .1f, bh * .78f)), listOf(Offset(bw * .94f, bh * .5f), Offset(bw * .8f + u * .1f, bh * .79f)))
        for (glow in listOf(true, false)) {
            drawArc(th.rail, 180f, 180f, false, Offset(bw * .06f, bh * .06f), Size(bw * .88f, bh * 1.1f), alpha = if (glow) .25f else 1f, style = Stroke(u * (if (glow) .32f else .1f), cap = StrokeCap.Round))
            for (r in rails) drawLine(th.rail, r[0], r[1], u * (if (glow) .32f else .1f), StrokeCap.Round, alpha = if (glow) .25f else 1f) }
        // Three top-lane lamps, two of them lit.
        for (k in 0..2) { val c = Offset(bw * (.42f + k * .08f), bh * .14f); if (k < 2) drawCircle(th.accent, u * .2f, c, alpha = .35f); drawCircle(if (k < 2) th.accent else th.rail.copy(alpha = .3f), u * .09f, c) }
        for ((i, x) in listOf(.3f, .55f, .8f).withIndex()) { val c = Offset(bw * x, bh * (if (i == 1) .55f else .3f)); val rr = u * .5f
            drawCircle(SafeBrush.radialGradient(listOf(th.cap.copy(alpha = .5f), Color.Transparent), c, rr * 2f), rr * 2f, c)
            drawCircle(SafeBrush.radialGradient(listOf(Color.White, th.cap, lerp(th.cap, th.accent, .6f)), c - Offset(rr * .3f, rr * .3f), rr * 1.3f), rr * .82f, c); drawCircle(th.accent, rr * .82f, c, style = Stroke(u * .06f)) }
        val fl = Offset(bw * .2f, bh * .86f); val fr = Offset(bw * .8f, bh * .86f)
        drawLine(Color.White, fl, fl + Offset(u * 1.2f, -u * .3f), u * .3f, StrokeCap.Round); drawLine(th.accent, fl, fl + Offset(u * 1.2f, -u * .3f), u * .3f, StrokeCap.Round, alpha = .35f)
        drawLine(Color.White, fr, fr + Offset(-u * 1.2f, u * .35f), u * .3f, StrokeCap.Round); drawLine(th.accent, fr, fr + Offset(-u * 1.2f, u * .35f), u * .3f, StrokeCap.Round, alpha = .35f)
        val bc = Offset(bw * .46f, bh * .68f); drawPinBall(bc, u * 1.4f, dark, th)
        for (j in 1..3) drawCircle(th.rail, Pin.R * u * 1.4f * (1f - j * .2f), bc + Offset(u * .25f * j, u * .3f * j), alpha = .25f)
    } }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(bh * .12f), style = Stroke(bh * .015f), alpha = .6f)
}

internal val NeonPinballGuide = arcadeGuide(
    GuidePage("Flip with both thumbs", "Touch the left half for the left flipper and the right half for the right one. Hold to keep it up.", 3f) { t, _ -> pinDemo(1.4f, 12.2f, 6.5f) { u ->
        val th = PinThemes[0]; val upL = t % 1.5f in .6f..1f; drawPinFlipper(0, if (upL) Pin.UP else Pin.REST, th, u, Look.dark); drawPinFlipper(1, if (t % 1.5f > 1.1f) Pin.UP else Pin.REST, th, u, Look.dark)
        val q = (t % 1.5f) / 1.5f; drawPinBall(Offset((3.4f + q * .3f) * u, (if (q < .45f) 13f + q * 5f else 15.2f - (q - .45f) * 9f) * u), u, Look.dark)
        drawFinger(Offset(2.6f * u, 17.4f * u), u * 1.2f, 1f, upL) } },
    GuidePage("Pull and let go", "With a ball on the plunger, hold anywhere to pull it back. Let go to launch. Longer pulls fly further.", 3f) { t, _ -> pinDemo(4.2f, 13.6f, 6.2f) { u ->
        val q = t % 3f; val pull = if (q < 1.6f) min(1f, q / 1.4f) else 0f; val by = if (q < 1.6f) Pin.TIP_Y - Pin.R + pull * .8f else Pin.TIP_Y - Pin.R - (q - 1.6f) * 9f
        for (i in 0 until 5) { val y = Pin.TIP_Y + pull * .8f + .05f + i * .2f; drawLine(Color(0xFFB8BED0), Offset(9.05f * u, y * u), Offset(9.6f * u, (y + .08f) * u), u * .05f, StrokeCap.Round) }
        // The plunger tip, pulled down with the spring.
        drawRoundRect(Color(0xFFFF5A8A), Offset(9.0f * u, (Pin.TIP_Y + pull * .8f) * u), Size(.6f * u, .22f * u), CornerRadius(.08f * u))
        drawRoundRect(Color.White, Offset(9.06f * u, (Pin.TIP_Y + pull * .8f + .03f) * u), Size(.48f * u, .06f * u), CornerRadius(.03f * u), alpha = .6f)
        drawPinBall(Offset(Pin.LANE_X * u, by * u), u, Look.dark); drawFinger(Offset(6.6f * u, 17.2f * u), u * .8f, 1f, q < 1.6f) } },
    GuidePage("Bumpers, targets, lanes", "Pop bumpers kick the ball away. Knock down the whole bank of targets, and roll through all three top lanes to raise the bonus.", 3f) { t, _ -> pinDemo(1.4f, 1.2f, 7.4f) { u ->
        val th = PinThemes[0]; for (b in Pin.table(0).rounds) if (b.kind == 1) { val c = Offset(b.x * u, b.y * u); val f = if (((t * 2f).toInt() % 3) == b.tag) 1f else 0f
            drawCircle(SafeBrush.radialGradient(listOf(th.cap.copy(alpha = .3f + .5f * f), Color.Transparent), c, b.r * u * 2.2f), b.r * u * 2.2f, c); drawCircle(th.cap, b.r * u * .82f, c); drawCircle(th.accent, b.r * u * .82f, c, style = Stroke(u * .06f)) }
        for (i in 0..2) { val lit = (t * 1.2f).toInt() % 4 > i; drawCircle(if (lit) th.cap else th.cap.copy(alpha = .25f), u * .2f, Offset((3.6f + i * 1.2f) * u, 2.25f * u)) } } },
    GuidePage("Lock lit, then multiball", "A full bank of targets lights the lock. Send a ball into the scoop and two more join in. Keep them all alive!", 3f) { t, _ -> pinDemo(3.2f, 2.2f, 6.4f) { u ->
        val th = PinThemes[0]; val sc = Pin.table(0).scoop; val c = Offset(sc.x * u, sc.y * u); val glow = .55f + .45f * sin(t * 6f)
        drawCircle(SafeBrush.radialGradient(listOf(th.accent.copy(alpha = .8f * glow), Color.Transparent), c, u * 1.1f), u * 1.1f, c); drawCircle(Color.Black, sc.r * 1.1f * u, c, alpha = .7f)
        for (i in 0..2) { val q = ((t / 3f) + i * .33f) % 1f; drawPinBall(c + Offset(-u * q * 2.2f, u * q * 3.6f), u, Look.dark) } } },
    GuidePage("Shoot the ramp", "Send the ball up the ramp on the right for 750. It rides over the table and drops back to your left flipper. Every third ramp is a super ramp!", 3f) { t, _ -> pinDemo(.4f, 2.4f, 8.4f) { u ->
        val th = PinThemes[0]; val tb = Pin.table(0); drawPinRamp(tb, th, u, Look.dark, t, 0f); val q = (t % 3f) / 3f
        if (q < .25f) drawPinBall(Offset(tb.ramp[0].first * u, (tb.ramp[0].second + 2.4f - q / .25f * 2.4f) * u), u, Look.dark, th)
        else { val k = (q - .25f) / .75f; val (x, y) = tb.rampAt(k); drawPinBall(Offset(x * u, y * u), u, Look.dark, th, lift = sin(k * PI.toFloat()).coerceAtLeast(.25f)) } } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun pinWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
